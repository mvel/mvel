package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;
import org.objectweb.asm.Type;

import java.lang.invoke.MethodHandle;

public final class IrMethodExecutor {

    private final IrRuntime runtime;

    public IrMethodExecutor(IrRuntime runtime) {
        this.runtime = runtime;
    }

    public IrRuntime runtime() { return runtime; }

    public Object eval(Ir.Expr e) {
        if (e instanceof Ir.Const c) {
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
            boolean eq = isReferenceType(cmp.left.type) ? left == right : left != null && left.equals(right);
            return cmp.op == Ir.CompareOp.EQ ? eq : !eq;
        }

        int cmpResult;
        int leftSort = cmp.left.type.getSort();
        if (leftSort == Type.INT || leftSort == Type.BYTE || leftSort == Type.CHAR || leftSort == Type.SHORT || leftSort == Type.BOOLEAN) {
            cmpResult = Integer.compare(((Number) left).intValue(), ((Number) right).intValue());
        } else if (leftSort == Type.LONG) {
            cmpResult = Long.compare(((Number) left).longValue(), ((Number) right).longValue());
        } else if (leftSort == Type.FLOAT) {
            cmpResult = Float.compare(((Number) left).floatValue(), ((Number) right).floatValue());
        } else if (leftSort == Type.DOUBLE) {
            cmpResult = Double.compare(((Number) left).doubleValue(), ((Number) right).doubleValue());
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
        try {
            MethodHandle handle = runtime.resolveMethod(call.owner, call.name, call.descriptor);
            Object[] evalArgs = evalArgs(call.args);
            if (call.kind == Ir.CallKind.STATIC) {
                return handle.invokeWithArguments(evalArgs);
            } else {
                Object receiver = eval(call.receiver);
                Object[] allArgs = new Object[evalArgs.length + 1];
                allArgs[0] = receiver;
                System.arraycopy(evalArgs, 0, allArgs, 1, evalArgs.length);
                return handle.invokeWithArguments(allArgs);
            }
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new RuntimeException(t);
        }
    }

    private Object evalNew(Ir.New n) {
        try {
            MethodHandle handle = runtime.resolveConstructor(n.owner, n.descriptor);
            Object[] evalArgs = evalArgs(n.args);
            return handle.invokeWithArguments(evalArgs);
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new RuntimeException(t);
        }
    }

    private Object evalFieldLoad(Ir.FieldLoad f) {
        try {
            MethodHandle handle = runtime.resolveFieldGetter(f.owner, f.name);
            if (f.receiver == null) {
                return handle.invoke();
            } else {
                return handle.invoke(eval(f.receiver));
            }
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new RuntimeException(t);
        }
    }

    private Object evalFieldStore(Ir.FieldStore f) {
        try {
            MethodHandle handle = runtime.resolveFieldSetter(f.owner, f.name);
            Object value = eval(f.value);
            if (f.receiver == null) {
                handle.invoke(value);
            } else {
                handle.invoke(eval(f.receiver), value);
            }
            return value;
        } catch (Throwable t) {
            if (t instanceof RuntimeException re) throw re;
            if (t instanceof Error err) throw err;
            throw new RuntimeException(t);
        }
    }

    private Object[] evalArgs(java.util.List<Ir.Expr> args) {
        Object[] result = new Object[args.size()];
        for (int i = 0; i < args.size(); i++) {
            result[i] = eval(args.get(i));
        }
        return result;
    }
}
