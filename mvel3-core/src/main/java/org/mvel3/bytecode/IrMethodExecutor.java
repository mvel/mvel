package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.lang.invoke.MethodHandle;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

public final class IrMethodExecutor {

    private final IrRuntime runtime;


    public IrMethodExecutor(IrRuntime runtime) {
        this.runtime = runtime;
    }

    public IrRuntime runtime() { return runtime; }

    static IrInstance asIrInstance(Object obj) {
        if (obj instanceof IrInstance inst) {return inst;}
        if (obj instanceof IrInstanceHolder h) {return h.irInstance();}
        return null;
    }


    public Object eval(Ir.Expr e) {
        if (e instanceof Ir.Const c) {
            if (c.value instanceof Type t && "java/lang/Class".equals(c.type.getInternalName())) {
                if (!runtime.classes().containsKey(t.getInternalName())) {
                    return runtime.resolveType(t);
                }
            }
            return c.value;
        } else if (e instanceof Ir.LocalLoad l) {
            return runtime.frame()[l.local.slot];
        } else if (e instanceof Ir.LocalStore s) {
            Object value = eval(s.value);
            runtime.frame()[s.local.slot] = value;
            return value;
        } else if (e instanceof Ir.LocalInc i) {
            int current = (int) runtime.frame()[i.local.slot];
            int updated = current + i.delta;
            runtime.frame()[i.local.slot] = updated;
            return i.post ? current : updated;
        } else if (e instanceof Ir.Binary b) {
            return evalBinary(b);
        } else if (e instanceof Ir.Unary u) {
            return evalUnary(u);
        } else if (e instanceof Ir.Compare cmp) {
            return evalCompare(cmp);
        } else if (e instanceof Ir.And a) {
            return toBoolean(eval(a.left)) && toBoolean(eval(a.right));
        } else if (e instanceof Ir.Or o) {
            return toBoolean(eval(o.left)) || toBoolean(eval(o.right));
        } else if (e instanceof Ir.Not n) {
            return !toBoolean(eval(n.operand));
        } else if (e instanceof Ir.Conditional c) {
            return toBoolean(eval(c.condition)) ? eval(c.whenTrue) : eval(c.whenFalse);
        } else if (e instanceof Ir.Cast c) {
            return evalCast(eval(c.operand), c.operand.type, c.type);
        } else if (e instanceof Ir.Call call) {
            return evalCall(call);
        } else if (e instanceof Ir.New n) {
            return evalNew(n);
        } else if (e instanceof Ir.FieldLoad f) {
            return evalFieldLoad(f);
        } else if (e instanceof Ir.FieldStore f) {
            return evalFieldStore(f);
        } else if (e instanceof Ir.ArrayLoad a) {
            return java.lang.reflect.Array.get(eval(a.array), ((Number) eval(a.index)).intValue());
        } else if (e instanceof Ir.ArrayStore a) {
            Object array = eval(a.array);
            int index = ((Number) eval(a.index)).intValue();
            Object value = eval(a.value);
            java.lang.reflect.Array.set(array, index, coerceForArray(array.getClass().getComponentType(), value));
            return value;
        } else if (e instanceof Ir.ArrayLength a) {
            return java.lang.reflect.Array.getLength(eval(a.array));
        } else if (e instanceof Ir.NewArray n) {
            return evalNewArray(n);
        } else if (e instanceof Ir.ArrayInit a) {
            return evalArrayInit(a);
        } else if (e instanceof Ir.InstanceOf i) {
            return evalInstanceOf(i);
        } else if (e instanceof Ir.Concat c) {
            return evalConcat(c);
        } else if (e instanceof Ir.Seq s) {
            return evalSeq(s);
        } else if (e instanceof Ir.Dynamic d) {
            return evalDynamic(d);
        }
        throw new UnsupportedOperationException("Unsupported expression: " + e.getClass().getSimpleName());
    }

    public Signal exec(Ir.Stmt s) {
        if (s instanceof Ir.Block b) {
            return execBlock(b);
        } else if (s instanceof Ir.ExprStmt e) {
            eval(e.expr);
            return Signal.NORMAL;
        } else if (s instanceof Ir.LocalDecl d) {
            if (d.init != null) {
                runtime.frame()[d.local.slot] = eval(d.init);
            }
            return Signal.NORMAL;
        } else if (s instanceof Ir.Return r) {
            return Signal.returning(r.value != null ? eval(r.value) : null);
        } else if (s instanceof Ir.Group g) {
            for (Ir.Stmt member : g.statements) {
                Signal signal = exec(member);
                if (!signal.isNormal()) return signal;
            }
            return Signal.NORMAL;
        } else if (s instanceof Ir.If i) {
            return toBoolean(eval(i.condition)) ? exec(i.thenStmt) : (i.elseStmt != null ? exec(i.elseStmt) : Signal.NORMAL);
        } else if (s instanceof Ir.Loop l) {
            return execLoop(l);
        } else if (s instanceof Ir.Labeled l) {
            Signal signal = exec(l.body);
            if (signal instanceof Signal.Breaking br && br.target() == l.target) {
                return Signal.NORMAL;
            }
            return signal;
        } else if (s instanceof Ir.Break b) {
            return Signal.breaking(b.target, null);
        } else if (s instanceof Ir.Continue c) {
            return Signal.continuing(c.target);
        } else if (s instanceof Ir.Throw t) {
            Object exception = eval(t.exception);
            if (exception instanceof RuntimeException re) throw re;
            if (exception instanceof Error err) throw err;
            if (exception instanceof Throwable th) throw new RuntimeException(th);
            throw new RuntimeException("Not a Throwable: " + exception);
        } else if (s instanceof Ir.LocalClass) {
            return Signal.NORMAL;
        } else if (s instanceof Ir.Try t) {
            return execTry(t);
        } else if (s instanceof Ir.Switch sw) {
            return execSwitch(sw);
        } else if (s instanceof Ir.Synchronized sy) {
            synchronized (eval(sy.lock)) {
                runtime.frame()[sy.lockTemp.slot] = eval(sy.lock);
                return execBlock(sy.body);
            }
        }
        throw new UnsupportedOperationException("Unsupported statement: " + s.getClass().getSimpleName());
    }

    public Signal execBlock(Ir.Block body) {
        for (Ir.Stmt s : body.statements) {
            Signal signal = exec(s);
            if (!signal.isNormal()) return signal;
        }
        return Signal.NORMAL;
    }

    // --- arithmetic ---

    private Object evalBinary(Ir.Binary b) {
        Object left = eval(b.left);
        Object right = eval(b.right);
        int sort = b.type.getSort();
        return switch (sort) {
            case Type.INT -> intBinaryOp(b.op, ((Number) left).intValue(), ((Number) right).intValue());
            case Type.LONG -> longBinaryOp(b.op, ((Number) left).longValue(), ((Number) right).longValue());
            case Type.FLOAT -> floatBinaryOp(b.op, ((Number) left).floatValue(), ((Number) right).floatValue());
            case Type.DOUBLE -> doubleBinaryOp(b.op, ((Number) left).doubleValue(), ((Number) right).doubleValue());
            default -> throw new UnsupportedOperationException("Binary on sort " + sort);
        };
    }

    private static int intBinaryOp(Ir.BinaryOp op, int a, int b) {
        return switch (op) {
            case ADD -> a + b;
            case SUB -> a - b;
            case MUL -> a * b;
            case DIV -> a / b;
            case REM -> a % b;
            case AND -> a & b;
            case OR -> a | b;
            case XOR -> a ^ b;
            case SHL -> a << b;
            case SHR -> a >> b;
            case USHR -> a >>> b;
        };
    }

    private static long longBinaryOp(Ir.BinaryOp op, long a, long b) {
        return switch (op) {
            case ADD -> a + b;
            case SUB -> a - b;
            case MUL -> a * b;
            case DIV -> a / b;
            case REM -> a % b;
            case AND -> a & b;
            case OR -> a | b;
            case XOR -> a ^ b;
            case SHL -> a << (int) b;
            case SHR -> a >> (int) b;
            case USHR -> a >>> (int) b;
        };
    }

    private static float floatBinaryOp(Ir.BinaryOp op, float a, float b) {
        return switch (op) {
            case ADD -> a + b;
            case SUB -> a - b;
            case MUL -> a * b;
            case DIV -> a / b;
            case REM -> a % b;
            default -> throw new UnsupportedOperationException("Float binary op: " + op);
        };
    }

    private static double doubleBinaryOp(Ir.BinaryOp op, double a, double b) {
        return switch (op) {
            case ADD -> a + b;
            case SUB -> a - b;
            case MUL -> a * b;
            case DIV -> a / b;
            case REM -> a % b;
            default -> throw new UnsupportedOperationException("Double binary op: " + op);
        };
    }

    // --- unary ---

    private Object evalUnary(Ir.Unary u) {
        Object operand = eval(u.operand);
        int sort = u.type.getSort();
        return switch (u.op) {
            case NEG -> switch (sort) {
                case Type.INT -> -((Number) operand).intValue();
                case Type.LONG -> -((Number) operand).longValue();
                case Type.FLOAT -> -((Number) operand).floatValue();
                case Type.DOUBLE -> -((Number) operand).doubleValue();
                default -> throw new UnsupportedOperationException("NEG on sort " + sort);
            };
            case BIT_NOT -> switch (sort) {
                case Type.INT -> ~((Number) operand).intValue();
                case Type.LONG -> ~((Number) operand).longValue();
                default -> throw new UnsupportedOperationException("BIT_NOT on sort " + sort);
            };
        };
    }

    // --- compare ---

    @SuppressWarnings("unchecked")
    private boolean evalCompare(Ir.Compare cmp) {
        Object left = eval(cmp.left);
        Object right = eval(cmp.right);

        if (cmp.op == Ir.CompareOp.EQ || cmp.op == Ir.CompareOp.NE) {
            boolean eq;
            if (isReferenceType(cmp.left.type)) {
                eq = left == right;
            } else if (cmp.left.type.getSort() == Type.DOUBLE) {
                eq = ((Number) left).doubleValue() == ((Number) right).doubleValue();
            } else if (cmp.left.type.getSort() == Type.FLOAT) {
                eq = ((Number) left).floatValue() == ((Number) right).floatValue();
            } else {
                eq = left != null && left.equals(right);
            }
            return cmp.op == Ir.CompareOp.EQ ? eq : !eq;
        }

        int leftSort = cmp.left.type.getSort();
        if (leftSort == Type.DOUBLE) {
            double l = ((Number) left).doubleValue(), r = ((Number) right).doubleValue();
            return switch (cmp.op) {
                case LT -> l < r; case LE -> l <= r; case GT -> l > r; case GE -> l >= r;
                case EQ, NE -> throw new AssertionError();
            };
        } else if (leftSort == Type.FLOAT) {
            float l = ((Number) left).floatValue(), r = ((Number) right).floatValue();
            return switch (cmp.op) {
                case LT -> l < r; case LE -> l <= r; case GT -> l > r; case GE -> l >= r;
                case EQ, NE -> throw new AssertionError();
            };
        }
        int cmpResult;
        if (leftSort == Type.INT || leftSort == Type.BYTE || leftSort == Type.CHAR || leftSort == Type.SHORT || leftSort == Type.BOOLEAN) {
            cmpResult = Integer.compare(((Number) left).intValue(), ((Number) right).intValue());
        } else if (leftSort == Type.LONG) {
            cmpResult = Long.compare(((Number) left).longValue(), ((Number) right).longValue());
        } else {
            cmpResult = ((Comparable<Object>) left).compareTo(right);
        }

        return switch (cmp.op) {
            case LT -> cmpResult < 0;
            case LE -> cmpResult <= 0;
            case GT -> cmpResult > 0;
            case GE -> cmpResult >= 0;
            case EQ, NE -> throw new AssertionError();
        };
    }

    private static boolean isReferenceType(Type t) {
        return t.getSort() == Type.OBJECT || t.getSort() == Type.ARRAY;
    }

    // --- cast ---

    private Object evalCast(Object value, Type from, Type to) {
        int fromSort = from.getSort();
        int toSort = to.getSort();

        if (fromSort == toSort) return value;

        // boxing: primitive → wrapper
        if (isPrimitive(fromSort) && toSort == Type.OBJECT) return value;

        // unboxing: wrapper → primitive
        if (fromSort == Type.OBJECT && isPrimitive(toSort)) {
            return unbox(value, toSort);
        }

        // numeric widening/narrowing between primitives
        if (isPrimitive(fromSort) && isPrimitive(toSort)) {
            return numericCast(value, fromSort, toSort);
        }

        // reference cast (checkcast)
        if (toSort == Type.OBJECT || toSort == Type.ARRAY) {
            return value;
        }

        return value;
    }

    private static boolean isPrimitive(int sort) {
        return sort >= Type.BOOLEAN && sort <= Type.DOUBLE;
    }

    private static Object unbox(Object value, int targetSort) {
        if (value == null) throw new NullPointerException("Cannot unbox null");
        Number n = (value instanceof Character c) ? (int) c : (Number) value;
        return switch (targetSort) {
            case Type.BOOLEAN -> (boolean) (Boolean) value;
            case Type.BYTE -> n.byteValue();
            case Type.CHAR -> (char) n.intValue();
            case Type.SHORT -> n.shortValue();
            case Type.INT -> n.intValue();
            case Type.LONG -> n.longValue();
            case Type.FLOAT -> n.floatValue();
            case Type.DOUBLE -> n.doubleValue();
            default -> value;
        };
    }

    private static Object numericCast(Object value, int fromSort, int toSort) {
        if (toSort == Type.BOOLEAN) {
            if (value instanceof Boolean) {return value;}
            return ((Number) value).intValue() != 0;
        }
        Number n = (value instanceof Character c) ? (int) c : (Number) value;
        return switch (toSort) {
            case Type.BYTE -> n.byteValue();
            case Type.CHAR -> (char) n.intValue();
            case Type.SHORT -> n.shortValue();
            case Type.INT -> n.intValue();
            case Type.LONG -> n.longValue();
            case Type.FLOAT -> n.floatValue();
            case Type.DOUBLE -> n.doubleValue();
            default -> value;
        };
    }

    static boolean toBoolean(Object value) {
        if (value instanceof Boolean b) return b;
        if (value instanceof Number n) return n.intValue() != 0;
        return value != null;
    }

    // --- call, new, fields ---

    private Object evalCall(Ir.Call call) {
        if (call.kind != Ir.CallKind.STATIC && call.receiver != null) {
            Object receiver = eval(call.receiver);
            IrInstance irInst = asIrInstance(receiver);
            if (irInst != null) {
                return evalCallOnInstance(call, irInst);
            }
            if (receiver instanceof ScriptLambdaProxy proxy) {
                Ir.MethodDef defaultMethod = resolveInterfaceMethod(proxy.samInterfaceName, call.name, call.descriptor);
                if (defaultMethod != null) {
                    return invokeIrMethod(defaultMethod, proxy, evalArgs(call.args));
                }
                return proxy.invoke(evalArgs(call.args));
            }
            if (call.kind == Ir.CallKind.SPECIAL && "<init>".equals(call.name)
                    && runtime.classes().containsKey(call.owner)) {
                return evalSuperConstructor(call, receiver);
            }
            if ("clone".equals(call.name) && receiver != null && receiver.getClass().isArray()) {
                return java.util.Arrays.copyOf((Object[]) receiver, java.lang.reflect.Array.getLength(receiver));
            }
            if (receiver instanceof Type && "desiredAssertionStatus".equals(call.name)) {
                return true;
            }
            try {
                MethodHandle handle = runtime.resolveMethod(call.owner, call.name, call.descriptor);
                Object[] evalArgs = evalArgs(call.args);
                Object[] allArgs = new Object[evalArgs.length + 1];
                allArgs[0] = receiver;
                System.arraycopy(evalArgs, 0, allArgs, 1, evalArgs.length);
                coerceArgsForHandle(handle, allArgs);
                return handle.invokeWithArguments(allArgs);
            } catch (Throwable t) {
                if (t instanceof RuntimeException re) throw re;
                if (t instanceof Error err) throw err;
                throw new CheckedExceptionWrapper(t);
            }
        }
        if (call.kind == Ir.CallKind.STATIC) {
            Ir.ClassDef scriptClass = runtime.classes().get(call.owner);
            if (scriptClass != null) {
                ensureClassInitialized(scriptClass);
                Ir.MethodDef method = findMethodInClass(scriptClass, call.name, call.descriptor);
                if (method != null) {
                    return invokeIrStaticMethod(method, evalArgs(call.args));
                }
            }
        }
        if ("java/lang/Enum".equals(call.owner) && "valueOf".equals(call.name)) {
            Object[] evalArgs = evalArgs(call.args);
            if (evalArgs[0] instanceof Type enumType) {
                return evalEnumValueOf(enumType.getInternalName(), (String) evalArgs[1]);
            }
        }
        try {
            MethodHandle handle = runtime.resolveMethod(call.owner, call.name, call.descriptor);
            Object[] evalArgs = evalArgs(call.args);
            coerceArgsForHandle(handle, evalArgs);
            return handle.invokeWithArguments(evalArgs);
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new CheckedExceptionWrapper(t);
        }
    }

    private Object evalCallOnInstance(Ir.Call call, IrInstance instance) {
        if ("<init>".equals(call.name)) {
            if (runtime.classes().containsKey(call.owner) || "java/lang/Enum".equals(call.owner)) {
                return evalSuperConstructor(call, instance);
            }
            return null;
        }
        Ir.MethodDef method;
        if (call.kind == Ir.CallKind.SPECIAL) {
            Ir.ClassDef ownerDef = runtime.classes().get(call.owner);
            method = ownerDef != null ? findMethodInClass(ownerDef, call.name, call.descriptor) : null;
        } else {
            Ir.ClassDef ownerDef = runtime.classes().get(call.owner);
            if (ownerDef != null) {
                Ir.MethodDef ownerMethod = findMethodInClass(ownerDef, call.name, call.descriptor);
                if (ownerMethod != null && (ownerMethod.access & Opcodes.ACC_PRIVATE) != 0) {
                    method = ownerMethod;
                } else {
                    method = resolveVirtualMethod(instance.classDef(), call.name, call.descriptor);
                }
            } else {
                method = resolveVirtualMethod(instance.classDef(), call.name, call.descriptor);
            }
        }
        if (method != null) {
            return invokeIrMethod(method, instance, evalArgs(call.args));
        }
        for (String iface : instance.classDef().interfaces) {
            Ir.MethodDef ifaceMethod = resolveInterfaceMethod(iface, call.name, call.descriptor);
            if (ifaceMethod != null) {
                return invokeIrMethod(ifaceMethod, instance, evalArgs(call.args));
            }
        }
        if ((instance.classDef().access & Opcodes.ACC_ENUM) != 0) {
            Object enumResult = evalEnumMethod(call, instance);
            if (enumResult != ENUM_NOT_HANDLED) return enumResult;
        }
        throw new UnsupportedOperationException("Method not found: " + call.name + call.descriptor
                + " on " + instance.classDef().name);
    }

    private static final Object ENUM_NOT_HANDLED = new Object();

    private Object evalEnumMethod(Ir.Call call, IrInstance instance) {
        return switch (call.name) {
            case "ordinal" -> instance.getField("java/lang/Enum", "ordinal");
            case "name" -> instance.getField("java/lang/Enum", "name");
            case "toString" -> {
                Ir.MethodDef toStr = resolveVirtualMethod(instance.classDef(), "toString", "()Ljava/lang/String;");
                yield toStr != null ? invokeIrMethod(toStr, instance, new Object[0])
                                    : instance.getField("java/lang/Enum", "name");
            }
            case "compareTo" -> {
                Object[]   args     = evalArgs(call.args);
                IrInstance other    = asIrInstance(args[0]);
                int        thisOrd  = (int) instance.getField("java/lang/Enum", "ordinal");
                int        otherOrd = other != null ? (int) other.getField("java/lang/Enum", "ordinal") : 0;
                yield Integer.compare(thisOrd, otherOrd);
            }
            case "equals" -> {
                Object[] args = evalArgs(call.args);
                yield instance == asIrInstance(args[0]) || instance == args[0];
            }
            case "hashCode" -> System.identityHashCode(instance);
            case "getDeclaringClass", "getClass" -> Type.getObjectType(instance.classDef().name);
            default -> ENUM_NOT_HANDLED;
        };
    }

    private Object evalEnumValueOf(String enumClassName, String name) {
        Ir.ClassDef classDef = runtime.classes().get(enumClassName);
        if (classDef == null) {
            throw new IllegalArgumentException("No enum class: " + enumClassName);
        }
        ensureClassInitialized(classDef);
        for (Ir.FieldDef f : classDef.fields) {
            if ((f.access & Opcodes.ACC_ENUM) != 0 && f.name.equals(name)) {
                return runtime.getStaticField(enumClassName, name);
            }
        }
        throw new IllegalArgumentException("No enum constant " + enumClassName.replace('/', '.') + "." + name);
    }


    private static Ir.MethodDef findMethodInClass(Ir.ClassDef classDef, String name, String descriptor) {
        for (Ir.MethodDef m : classDef.methods) {
            if (m.name.equals(name) && m.descriptor.equals(descriptor) && m.body != null) return m;
        }
        return null;
    }

    private Object evalSuperConstructor(Ir.Call call, Object receiver) {
        Ir.ClassDef superDef = runtime.classes().get(call.owner);
        if (superDef == null) {
            if ("java/lang/Object".equals(call.owner)) {return null;}
            if ("java/lang/Enum".equals(call.owner) && receiver instanceof IrInstance instance) {
                Object[] args = evalArgs(call.args);
                instance.setField("java/lang/Enum", "name", args[0]);
                instance.setField("java/lang/Enum", "ordinal", args[1]);
                return null;
            }
            throw new UnsupportedOperationException("Super class not found: " + call.owner);
        }
        Ir.MethodDef ctor = findConstructor(superDef, call.descriptor);
        if (ctor == null) {
            throw new UnsupportedOperationException("Constructor not found: " + call.owner + call.descriptor);
        }
        invokeIrMethod(ctor, receiver, evalArgs(call.args));
        return null;
    }

    private Ir.MethodDef resolveVirtualMethod(Ir.ClassDef classDef, String name, String descriptor) {
        for (Ir.MethodDef m : classDef.methods) {
            if (m.name.equals(name) && m.descriptor.equals(descriptor) && m.body != null) return m;
        }
        Ir.ClassDef superDef = runtime.classes().get(classDef.superName);
        if (superDef != null) {
            return resolveVirtualMethod(superDef, name, descriptor);
        }
        return null;
    }

    private Ir.MethodDef resolveInterfaceMethod(String interfaceName, String name, String descriptor) {
        Ir.ClassDef def = runtime.classes().get(interfaceName);
        if (def == null) {return null;}
        for (Ir.MethodDef m : def.methods) {
            if (m.name.equals(name) && m.descriptor.equals(descriptor) && m.body != null) {return m;}
        }
        for (String parent : def.interfaces) {
            Ir.MethodDef found = resolveInterfaceMethod(parent, name, descriptor);
            if (found != null) {return found;}
        }
        return null;
    }


    private static Ir.MethodDef findConstructor(Ir.ClassDef classDef, String descriptor) {
        for (Ir.MethodDef m : classDef.methods) {
            if ("<init>".equals(m.name) && m.descriptor.equals(descriptor)) return m;
        }
        return null;
    }

    private Object invokeIrMethod(Ir.MethodDef method, Object receiver, Object[] args) {
        int frameSize = Math.max(method.firstFreeSlot, 1);
        for (Ir.Local p : method.params) {
            frameSize = Math.max(frameSize, p.slot + (p.type.getSize() == 2 ? 2 : 1));
        }
        IrRuntime childRuntime = childRuntime(frameSize);
        childRuntime.frame()[0] = receiver;
        int argIdx = 0;
        for (Ir.Local p : method.params) {
            if (p.slot == 0) continue;
            if (argIdx < args.length) {
                childRuntime.frame()[p.slot] = args[argIdx++];
            }
        }
        IrMethodExecutor child = new IrMethodExecutor(childRuntime);
        Signal signal = child.execBlock(method.body);
        if (signal instanceof Signal.Returning r) return r.value();
        return null;
    }

    private Object invokeIrStaticMethod(Ir.MethodDef method, Object[] args) {
        int frameSize = method.firstFreeSlot;
        for (Ir.Local p : method.params) {
            frameSize = Math.max(frameSize, p.slot + (p.type.getSize() == 2 ? 2 : 1));
        }
        IrRuntime childRuntime = childRuntime(frameSize);
        for (int i = 0; i < method.params.size(); i++) {
            childRuntime.frame()[method.params.get(i).slot] = args[i];
        }
        IrMethodExecutor child = new IrMethodExecutor(childRuntime);
        Signal signal = child.execBlock(method.body);
        if (signal instanceof Signal.Returning r) return r.value();
        return null;
    }

    private IrRuntime childRuntime(int frameSize) {
        IrRuntime child = new IrRuntime(frameSize, runtime.classLoader(), runtime.handleCache());
        child.classes().putAll(runtime.classes());
        child.shareStaticState(runtime);
        return child;
    }

    private void ensureClassInitialized(Ir.ClassDef classDef) {
        if (runtime.isClassInitialized(classDef.name)) return;
        runtime.markClassInitialized(classDef.name);
        for (Ir.FieldDef f : classDef.fields) {
            if ((f.access & 0x0008) != 0) {
                runtime.setStaticField(classDef.name, f.name, defaultValue(f.descriptor));
            }
        }
        Ir.MethodDef clinit = findMethodInClass(classDef, "<clinit>", "()V");
        if (clinit != null) {
            boolean prev = runtime.isInClassInit();
            runtime.setInClassInit(true);
            try {
                invokeIrStaticMethod(clinit, new Object[0]);
            } finally {
                runtime.setInClassInit(prev);
            }
        }
    }

    private static Object defaultValue(String descriptor) {
        return switch (descriptor) {
            case "I", "B", "S" -> 0;
            case "J" -> 0L;
            case "F" -> 0.0f;
            case "D" -> 0.0;
            case "Z" -> false;
            case "C" -> '\0';
            default -> null;
        };
    }

    private Object evalNew(Ir.New n) {
        Ir.ClassDef classDef = runtime.classes().get(n.owner);
        if (classDef != null) {
            return evalNewScriptClass(classDef, n);
        }
        if ("java/util/EnumMap".equals(n.owner)) {
            Object[] evalArgs = evalArgs(n.args);
            if (evalArgs.length > 0 && evalArgs[0] instanceof Type) {
                return new java.util.TreeMap<>((a, b) -> {
                    if (a instanceof IrInstance ia && b instanceof IrInstance ib) {
                        Object oa = ia.getField("java/lang/Enum", "ordinal");
                        Object ob = ib.getField("java/lang/Enum", "ordinal");
                        if (oa instanceof Integer && ob instanceof Integer) return Integer.compare((int) oa, (int) ob);
                    }
                    return 0;
                });
            }
        }
        try {
            MethodHandle handle = runtime.resolveConstructor(n.owner, n.descriptor);
            Object[] evalArgs = evalArgs(n.args);
            coerceArgsForHandle(handle, evalArgs);
            return handle.invokeWithArguments(evalArgs);
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new CheckedExceptionWrapper(t);
        }
    }

    private Object evalNewScriptClass(Ir.ClassDef classDef, Ir.New n) {
        if ((classDef.access & Opcodes.ACC_ENUM) != 0 && !runtime.isInClassInit()) {
            throw new IllegalArgumentException("enum types may not be instantiated");
        }
        ensureClassInitialized(classDef);
        IrInstance   instance = new IrInstance(classDef, runtime.classes());
        Ir.MethodDef ctor     = findConstructor(classDef, n.descriptor);
        if (ctor == null) {
            throw new UnsupportedOperationException("Constructor not found: " + n.owner + n.descriptor);
        }
        invokeIrMethod(ctor, instance, evalArgs(n.args));
        return wrapWithJavaInterfaces(instance);
    }

    private Object wrapWithJavaInterfaces(IrInstance instance) {
        Ir.ClassDef    classDef       = instance.classDef();
        List<Class<?>> javaInterfaces = new ArrayList<>();
        collectJavaInterfaces(classDef, javaInterfaces);
        if (javaInterfaces.isEmpty()) {
            return instance;
        }
        javaInterfaces.add(IrInstanceHolder.class);
        IrMethodExecutor executor = this;
        return Proxy.newProxyInstance(
                runtime.classLoader(),
                javaInterfaces.toArray(new Class<?>[0]),
                (proxy, method, methodArgs) -> {
                    if (method.getDeclaringClass() == IrInstanceHolder.class) {
                        return instance;
                    }
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "toString" -> executor.irToString(instance);
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == (methodArgs != null ? methodArgs[0] : null);
                            default -> throw new UnsupportedOperationException(method.getName());
                        };
                    }
                    String       methodName = method.getName();
                    String       descriptor = Type.getMethodDescriptor(method);
                    Ir.MethodDef irMethod   = executor.resolveVirtualMethod(classDef, methodName, descriptor);
                    if (irMethod == null) {
                        for (String iface : classDef.interfaces) {
                            irMethod = executor.resolveInterfaceMethod(iface, methodName, descriptor);
                            if (irMethod != null) {break;}
                        }
                    }
                    if (irMethod != null) {
                        Object[] args = methodArgs != null ? methodArgs : new Object[0];
                        return executor.invokeIrMethod(irMethod, instance, args);
                    }
                    throw new UnsupportedOperationException("Method not found: " + methodName + descriptor
                                                            + " on " + classDef.name);
                }
                                     );
    }

    private void collectJavaInterfaces(Ir.ClassDef classDef, List<Class<?>> result) {
        for (String iface : classDef.interfaces) {
            if (!runtime.classes().containsKey(iface)) {
                try {
                    result.add(runtime.resolveType(Type.getObjectType(iface)));
                } catch (Exception ignored) {
                }
            } else {
                collectJavaInterfaces(runtime.classes().get(iface), result);
            }
        }
        if (classDef.superName != null) {
            Ir.ClassDef superDef = runtime.classes().get(classDef.superName);
            if (superDef != null) {
                collectJavaInterfaces(superDef, result);
            }
        }
    }


    private Object evalFieldLoad(Ir.FieldLoad f) {
        if (f.receiver != null) {
            Object receiver = eval(f.receiver);
            IrInstance instance = asIrInstance(receiver);
            if (instance != null) {
                return instance.getField(f.owner, f.name);
            }
            if (receiver == null && runtime.hasEvaluatorField(f.name)) {
                return runtime.getEvaluatorField(f.name);
            }
            try {
                MethodHandle handle = runtime.resolveFieldGetter(f.owner, f.name);
                return handle.invoke(receiver);
            } catch (Throwable t) {
                if (t instanceof RuntimeException re) {throw re;}
                if (t instanceof Error err) {throw err;}
                throw new CheckedExceptionWrapper(t);
            }
        }
        Ir.ClassDef scriptClass = runtime.classes().get(f.owner);
        if (scriptClass != null) {
            ensureClassInitialized(scriptClass);
            return runtime.getStaticField(f.owner, f.name);
        }
        try {
            MethodHandle handle = runtime.resolveFieldGetter(f.owner, f.name);
            return handle.invoke();
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) {throw re;}
            if (t instanceof Error err) {throw err;}
            throw new CheckedExceptionWrapper(t);
        }
    }

    private Object evalFieldStore(Ir.FieldStore f) {
        Object value = eval(f.value);
        if (f.receiver != null) {
            Object receiver = eval(f.receiver);
            IrInstance instance = asIrInstance(receiver);
            if (instance != null) {
                instance.setField(f.owner, f.name, value);
                return value;
            }
            try {
                MethodHandle handle = runtime.resolveFieldSetter(f.owner, f.name);
                Object coerced = coerceForType(handle.type().lastParameterType(), value);
                handle.invoke(receiver, coerced);
                return value;
            } catch (Throwable t) {
                if (t instanceof RuntimeException re) throw re;
                if (t instanceof Error err) throw err;
                throw new CheckedExceptionWrapper(t);
            }
        }
        Ir.ClassDef scriptClass = runtime.classes().get(f.owner);
        if (scriptClass != null) {
            ensureClassInitialized(scriptClass);
            runtime.setStaticField(f.owner, f.name, value);
            return value;
        }
        try {
            MethodHandle handle = runtime.resolveFieldSetter(f.owner, f.name);
            Object coerced = coerceForType(handle.type().lastParameterType(), value);
            handle.invoke(coerced);
            return value;
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new CheckedExceptionWrapper(t);
        }
    }

    private Object[] evalArgs(java.util.List<Ir.Expr> args) {
        Object[] result = new Object[args.size()];
        for (int i = 0; i < args.size(); i++) {
            result[i] = eval(args.get(i));
        }
        return result;
    }

    // --- loop ---

    private Signal execLoop(Ir.Loop l) {
        for (Ir.Stmt init : l.init) {
            Signal s = exec(init);
            if (!s.isNormal()) return s;
        }
        while (true) {
            if (l.testFirst && l.condition != null) {
                if (!toBoolean(eval(l.condition))) break;
            }
            Signal bodySignal = exec(l.body);
            if (bodySignal instanceof Signal.Breaking br && br.target() == l.target) break;
            if (bodySignal instanceof Signal.Continuing co && co.target() == l.target) {
                // fall through to update
            } else if (!bodySignal.isNormal()) {
                return bodySignal;
            }
            for (Ir.Stmt upd : l.update) {
                exec(upd);
            }
            if (!l.testFirst && l.condition != null) {
                if (!toBoolean(eval(l.condition))) break;
            }
        }
        return Signal.NORMAL;
    }

    // --- try ---

    private Signal execTry(Ir.Try t) {
        Signal bodySignal;
        try {
            bodySignal = execBlock(t.body);
        } catch (Throwable caught) {
            Throwable actual = (caught instanceof CheckedExceptionWrapper) ? caught.getCause() : caught;
            for (Ir.Catch c : t.catches) {
                if (matchesCatch(c, actual)) {
                    runtime.frame()[c.variable.slot] = actual;
                    Signal catchSignal = execBlock(c.body);
                    if (t.finallyBlock != null) execBlock(t.finallyBlock);
                    return catchSignal;
                }
            }
            if (t.finallyBlock != null) execBlock(t.finallyBlock);
            throw caught;
        }
        if (t.finallyBlock != null) execBlock(t.finallyBlock);
        return bodySignal;
    }

    private boolean matchesCatch(Ir.Catch c, Throwable caught) {
        for (String exceptionType : c.exceptionTypes) {
            if (runtime.resolveClass(exceptionType).isInstance(caught)) return true;
        }
        return false;
    }

    // --- switch ---

    private Signal execSwitch(Ir.Switch sw) {
        int selector = ((Number) eval(sw.selector)).intValue();
        int matchedIndex = -1;
        int defaultIndex = -1;
        for (int i = 0; i < sw.cases.size(); i++) {
            Ir.SwitchCase sc = sw.cases.get(i);
            if (sc.keys.isEmpty()) {
                defaultIndex = i;
            } else {
                for (int key : sc.keys) {
                    if (key == selector) { matchedIndex = i; break; }
                }
                if (matchedIndex >= 0) break;
            }
        }
        if (matchedIndex < 0) matchedIndex = defaultIndex;
        if (matchedIndex >= 0) {
            for (int i = matchedIndex; i < sw.cases.size(); i++) {
                for (Ir.Stmt stmt : sw.cases.get(i).body) {
                    Signal signal = exec(stmt);
                    if (signal instanceof Signal.Breaking br && br.target() == sw.target) {
                        return Signal.NORMAL;
                    }
                    if (!signal.isNormal()) return signal;
                }
            }
        }
        return Signal.NORMAL;
    }

    // --- arrays ---


    private Class<?> resolveComponentType(Type elementType) {
        if (elementType.getSort() == Type.OBJECT && runtime.classes().containsKey(elementType.getInternalName())) {
            return Object.class;
        }
        return runtime.resolveType(elementType);
    }

    private Object evalNewArray(Ir.NewArray n) {
        Type elementType = n.type;
        while (elementType.getSort() == Type.ARRAY) {
            elementType = Type.getType(elementType.getDescriptor().substring(1));
        }
        Class<?> componentClass = resolveComponentType(elementType);
        if (n.dimensions.size() == 1) {
            return java.lang.reflect.Array.newInstance(componentClass, ((Number) eval(n.dimensions.get(0))).intValue());
        }
        int[] dims = new int[n.dimensions.size()];
        for (int i = 0; i < dims.length; i++) {
            dims[i] = ((Number) eval(n.dimensions.get(i))).intValue();
        }
        return java.lang.reflect.Array.newInstance(componentClass, dims);
    }

    private Object evalArrayInit(Ir.ArrayInit a) {
        Type     elementType    = Type.getType(a.type.getDescriptor().substring(1));
        Class<?> componentClass = resolveComponentType(elementType);
        Object   array          = java.lang.reflect.Array.newInstance(componentClass, a.elements.size());
        for (int i = 0; i < a.elements.size(); i++) {
            Object value = eval(a.elements.get(i));
            java.lang.reflect.Array.set(array, i, coerceForArray(componentClass, value));
        }
        return array;
    }

    private static Object coerceForArray(Class<?> componentType, Object value) {
        if (value == null) {return null;}
        if (componentType == boolean.class && value instanceof Number n) {return n.intValue() != 0;}
        if (componentType == byte.class && value instanceof Number n) {return n.byteValue();}
        if (componentType == char.class && value instanceof Number n) {return (char) n.intValue();}
        if (componentType == short.class && value instanceof Number n) {return n.shortValue();}
        return value;
    }

    private static void coerceArgsForHandle(MethodHandle handle, Object[] args) {
        java.lang.invoke.MethodType mt    = handle.type();
        int                         count = Math.min(args.length, mt.parameterCount());
        for (int i = 0; i < count; i++) {
            if (args[i] instanceof Integer n) {
                Class<?> pt = mt.parameterType(i);
                if (pt == boolean.class || pt == Boolean.class) {
                    args[i] = n != 0;
                } else if (pt == char.class || pt == Character.class) {
                    args[i] = (char) n.intValue();
                }
            }
        }
    }

    private static Object coerceForType(Class<?> targetType, Object value) {
        if (value instanceof Integer n) {
            if (targetType == boolean.class || targetType == Boolean.class) {return n != 0;}
            if (targetType == char.class || targetType == Character.class) {return (char) n.intValue();}
        }
        return value;
    }


    // --- instanceof ---

    private Object evalInstanceOf(Ir.InstanceOf i) {
        Object operand = eval(i.operand);
        String testName = i.testType.getSort() == Type.OBJECT ? i.testType.getInternalName() : null;
        boolean result;
        if (testName != null && runtime.classes().containsKey(testName)) {
            IrInstance inst = asIrInstance(operand);
            if (inst != null) {
                result = isScriptInstanceOf(inst.classDef(), testName);
            } else if (operand instanceof ScriptLambdaProxy proxy) {
                result = proxy.samInterfaceName.equals(testName);
            } else {
                result = false;
            }
        } else {
            Class<?> testClass = runtime.resolveType(i.testType);
            result = operand != null && testClass.isInstance(operand);
        }
        if (result && i.binding != null) {
            runtime.frame()[i.binding.slot] = operand;
        }
        return result;
    }

    private boolean isScriptInstanceOf(Ir.ClassDef classDef, String testName) {
        if (classDef.name.equals(testName)) return true;
        for (String iface : classDef.interfaces) {
            if (iface.equals(testName)) return true;
            Ir.ClassDef ifaceDef = runtime.classes().get(iface);
            if (ifaceDef != null && isScriptInstanceOf(ifaceDef, testName)) return true;
        }
        if (classDef.superName != null) {
            Ir.ClassDef superDef = runtime.classes().get(classDef.superName);
            if (superDef != null) return isScriptInstanceOf(superDef, testName);
        }
        return false;
    }

    // --- concat ---

    private Object evalConcat(Ir.Concat c) {
        StringBuilder sb = new StringBuilder();
        for (Ir.Expr part : c.parts) {
            Object val = eval(part);
            IrInstance concatInst = asIrInstance(val);
            if (concatInst != null) {
                val = irToString(concatInst);
            } else if (val instanceof Integer n && part.type.getSort() == Type.BOOLEAN) {
                val = n != 0;
            } else if (val instanceof Integer n && part.type.getSort() == Type.CHAR) {
                val = (char) n.intValue();
            }
            sb.append(val);
        }
        return sb.toString();
    }

    private String irToString(IrInstance instance) {
        Ir.MethodDef toString = resolveVirtualMethod(instance.classDef(), "toString", "()Ljava/lang/String;");
        if (toString != null) {
            Object result = invokeIrMethod(toString, instance, new Object[0]);
            return result != null ? result.toString() : "null";
        }
        if ((instance.classDef().access & Opcodes.ACC_ENUM) != 0) {
            Object name = instance.getField("java/lang/Enum", "name");
            return name != null ? name.toString() : "null";
        }
        return instance.classDef().name + "@" + Integer.toHexString(System.identityHashCode(instance));
    }

    // --- seq ---

    private Object evalSeq(Ir.Seq s) {
        for (Ir.Stmt stmt : s.statements) {
            Signal signal = exec(stmt);
            if (!signal.isNormal()) {
                if (signal instanceof Signal.Returning r) return r.value();
                throw new RuntimeException("Unexpected signal in Seq: " + signal);
            }
        }
        return s.result != null ? eval(s.result) : null;
    }
// --- dynamic (lambdas, method references) ---

    private Object evalDynamic(Ir.Dynamic d) {
        if (isLambdaMetafactory(d.bootstrap)) {
            return createLambdaProxy(d);
        }
        throw new UnsupportedOperationException("Unsupported bootstrap: " + d.bootstrap.getOwner() + "." + d.bootstrap.getName());
    }

    private static boolean isLambdaMetafactory(Handle h) {
        return "java/lang/invoke/LambdaMetafactory".equals(h.getOwner())
               && "metafactory".equals(h.getName());
    }

    private Object createLambdaProxy(Ir.Dynamic d) {
        Handle   implHandle     = (Handle) d.bootstrapArgs[1];
        Object[] capturedValues;
        try {
            capturedValues = evalArgs(d.args);
        } catch (NullPointerException npe) {
            if (implHandle.getTag() != Opcodes.H_INVOKESTATIC && implHandle.getTag() != Opcodes.H_NEWINVOKESPECIAL
                    && npe.getStackTrace().length > 0
                    && "java.util.Objects".equals(npe.getStackTrace()[0].getClassName())) {
                throw new NullPointerException("Cannot create method reference on null");
            }
            throw npe;
        }
        if (implHandle.getTag() != Opcodes.H_INVOKESTATIC && implHandle.getTag() != Opcodes.H_NEWINVOKESPECIAL
                && !implHandle.getName().startsWith("lambda$")
                && capturedValues.length > 0 && capturedValues[0] == null) {
            throw new NullPointerException("Cannot create method reference on null");
        }
        String   samTypeName    = d.type.getSort() == Type.OBJECT ? d.type.getInternalName() : null;

        Ir.ClassDef ownerClass = runtime.classes().get(implHandle.getOwner());
        if (ownerClass != null) {
            if (samTypeName != null && runtime.classes().containsKey(samTypeName)) {
                return createScriptInterfaceLambda(d.name, d.descriptor, implHandle, ownerClass, capturedValues, samTypeName);
            }
            Class<?> samInterface = runtime.resolveType(d.type);
            return createScriptLambdaProxy(implHandle, ownerClass, capturedValues, samInterface);
        }
        Class<?> samInterface = runtime.resolveType(d.type);
        return createExternalMethodRefProxy(implHandle, capturedValues, samInterface);
    }

    private Object createScriptLambdaProxy(Handle implHandle, Ir.ClassDef ownerClass,
                                           Object[] capturedValues, Class<?> samInterface) {
        if ("<init>".equals(implHandle.getName())) {
            return createScriptConstructorRefProxy(implHandle, ownerClass, capturedValues, samInterface);
        }
        Ir.MethodDef body = findMethodInClass(ownerClass, implHandle.getName(), implHandle.getDesc());
        if (body == null) {
            throw new UnsupportedOperationException(
                    "Lambda body not found: " + implHandle.getOwner() + "." + implHandle.getName() + implHandle.getDesc());
        }
        boolean          isStatic  = (implHandle.getTag() == Opcodes.H_INVOKESTATIC);
        IrMethodExecutor enclosing = this;

        return Proxy.newProxyInstance(
                runtime.classLoader(),
                new Class<?>[]{samInterface},
                (proxy, method, methodArgs) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return handleObjectMethod(proxy, method, methodArgs);
                    }
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, methodArgs);
                    }
                    Object[] samArgs = methodArgs != null ? methodArgs : new Object[0];
                    if (isStatic) {
                        Object[] allArgs = new Object[capturedValues.length + samArgs.length];
                        System.arraycopy(capturedValues, 0, allArgs, 0, capturedValues.length);
                        System.arraycopy(samArgs, 0, allArgs, capturedValues.length, samArgs.length);
                        return enclosing.invokeIrStaticMethod(body, allArgs);
                    } else if (capturedValues.length > 0) {
                        Object   receiver = capturedValues[0];
                        Object[] allArgs  = new Object[capturedValues.length - 1 + samArgs.length];
                        System.arraycopy(capturedValues, 1, allArgs, 0, capturedValues.length - 1);
                        System.arraycopy(samArgs, 0, allArgs, capturedValues.length - 1, samArgs.length);
                        return enclosing.invokeIrMethod(body, receiver, allArgs);
                    } else {
                        Object   receiver = samArgs[0];
                        Object[] allArgs  = new Object[samArgs.length - 1];
                        System.arraycopy(samArgs, 1, allArgs, 0, samArgs.length - 1);
                        return enclosing.invokeIrMethod(body, receiver, allArgs);
                    }
                }
                                     );
    }


    private Object createScriptConstructorRefProxy(Handle implHandle, Ir.ClassDef ownerClass,
                                                   Object[] capturedValues, Class<?> samInterface) {
        Ir.MethodDef     ctor      = findConstructor(ownerClass, implHandle.getDesc());
        IrMethodExecutor enclosing = this;
        return Proxy.newProxyInstance(
                runtime.classLoader(),
                new Class<?>[]{samInterface},
                (proxy, method, methodArgs) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return handleObjectMethod(proxy, method, methodArgs);
                    }
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, methodArgs);
                    }
                    Object[] samArgs = methodArgs != null ? methodArgs : new Object[0];
                    Object[] allArgs = new Object[capturedValues.length + samArgs.length];
                    System.arraycopy(capturedValues, 0, allArgs, 0, capturedValues.length);
                    System.arraycopy(samArgs, 0, allArgs, capturedValues.length, samArgs.length);
                    enclosing.ensureClassInitialized(ownerClass);
                    IrInstance instance = new IrInstance(ownerClass, enclosing.runtime.classes());
                    if (ctor != null) {
                        enclosing.invokeIrMethod(ctor, instance, allArgs);
                    }
                    return enclosing.wrapWithJavaInterfaces(instance);
                });
    }

    private Object createExternalMethodRefProxy(Handle implHandle, Object[] capturedValues, Class<?> samInterface) {
        if (implHandle.getTag() == Opcodes.H_NEWINVOKESPECIAL) {
            MethodHandle ctorHandle = runtime.resolveConstructor(implHandle.getOwner(), implHandle.getDesc());
            return Proxy.newProxyInstance(
                    runtime.classLoader(),
                    new Class<?>[]{samInterface},
                    (proxy, method, methodArgs) -> {
                        if (method.getDeclaringClass() == Object.class) {
                            return handleObjectMethod(proxy, method, methodArgs);
                        }
                        if (method.isDefault()) {return InvocationHandler.invokeDefault(proxy, method, methodArgs);}
                        Object[] samArgs = methodArgs != null ? methodArgs : new Object[0];
                        return ctorHandle.invokeWithArguments(samArgs);
                    }
                                         );
        }

        MethodHandle mh = runtime.resolveMethod(implHandle.getOwner(), implHandle.getName(), implHandle.getDesc());

        return Proxy.newProxyInstance(
                runtime.classLoader(),
                new Class<?>[]{samInterface},
                (proxy, method, methodArgs) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return handleObjectMethod(proxy, method, methodArgs);
                    }
                    if (method.isDefault()) {return InvocationHandler.invokeDefault(proxy, method, methodArgs);}
                    Object[] samArgs = methodArgs != null ? methodArgs : new Object[0];
                    Object[] allArgs = new Object[capturedValues.length + samArgs.length];
                    System.arraycopy(capturedValues, 0, allArgs, 0, capturedValues.length);
                    System.arraycopy(samArgs, 0, allArgs, capturedValues.length, samArgs.length);
                    return mh.invokeWithArguments(allArgs);
                }
                                     );
    }

    private static Object handleObjectMethod(Object proxy, java.lang.reflect.Method method, Object[] args) {
        return switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "IrLambdaProxy@" + Integer.toHexString(System.identityHashCode(proxy));
            default -> throw new UnsupportedOperationException(method.getName());
        };
    }

    // --- script-interface lambda support ---

    static final class ScriptLambdaProxy {
        final String samInterfaceName;
        final Ir.MethodDef body;
        final Object[] capturedValues;
        final boolean isStatic;
        final IrMethodExecutor enclosing;

        ScriptLambdaProxy(String samInterfaceName, Ir.MethodDef body,
                          Object[] capturedValues, boolean isStatic, IrMethodExecutor enclosing) {
            this.samInterfaceName = samInterfaceName;
            this.body = body;
            this.capturedValues = capturedValues;
            this.isStatic = isStatic;
            this.enclosing = enclosing;
        }

        Object invoke(Object[] samArgs) {
            if (isStatic) {
                Object[] allArgs = new Object[capturedValues.length + samArgs.length];
                System.arraycopy(capturedValues, 0, allArgs, 0, capturedValues.length);
                System.arraycopy(samArgs, 0, allArgs, capturedValues.length, samArgs.length);
                return enclosing.invokeIrStaticMethod(body, allArgs);
            } else {
                Object receiver = capturedValues[0];
                Object[] allArgs = new Object[capturedValues.length - 1 + samArgs.length];
                System.arraycopy(capturedValues, 1, allArgs, 0, capturedValues.length - 1);
                System.arraycopy(samArgs, 0, allArgs, capturedValues.length - 1, samArgs.length);
                return enclosing.invokeIrMethod(body, receiver, allArgs);
            }
        }
    }

    private Object createScriptInterfaceLambda(String samMethodName, String dynamicDescriptor,
                                               Handle implHandle, Ir.ClassDef ownerClass,
                                               Object[] capturedValues, String samInterfaceName) {
        Ir.MethodDef body = findMethodInClass(ownerClass, implHandle.getName(), implHandle.getDesc());
        if (body == null) {
            throw new UnsupportedOperationException(
                    "Lambda body not found: " + implHandle.getOwner() + "." + implHandle.getName() + implHandle.getDesc());
        }
        boolean isStatic = (implHandle.getTag() == Opcodes.H_INVOKESTATIC);
        return new ScriptLambdaProxy(samInterfaceName, body, capturedValues, isStatic, this);
    }

}
