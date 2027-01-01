package org.mvel3.interpreter;

import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.mvel3.CompilerParameters;
import org.mvel3.ContextType;
import org.mvel3.Evaluator;
import org.mvel3.MVELBuilder;
import org.mvel3.MVELCompiler;
import org.mvel3.Type;
import org.mvel3.imperfect.fuzzy.FuzzySetProvider;
import org.mvel3.parser.antlr4.Antlr4MvelParser;
import org.mvel3.parser.antlr4.Mvel3Parser;
import org.mvel3.parser.antlr4.Mvel3ToJavaParserVisitor;
import org.mvel3.bytecode.BytecodeCompiler;
import org.mvel3.bytecode.IrMethodExecutor;
import org.mvel3.bytecode.IrRuntime;
import org.mvel3.bytecode.Signal;
import org.mvel3.bytecode.UnsupportedConstructException;
import org.mvel3.bytecode.ir.Ir;
import org.mvel3.transpiler.RuleChecker;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class InterpretedEvaluator<C, W, O> implements Evaluator<C, W, O> {

    private ParseTree         tree;
    private final String            expression;
    private final Set<String>       imports;
    private FuzzySetProvider        fuzzySetProvider;

    public InterpretedEvaluator(String expression) {
        this(expression, Set.of());
    }

    public InterpretedEvaluator(String expression, Set<String> imports) {
        this.expression = expression;
        this.imports    = imports;
        this.tree       = Antlr4MvelParser.parseExpressionAsAntlrAST(expression);
    }

    public InterpretedEvaluator<C, W, O> withFuzzySetProvider(FuzzySetProvider provider) {
        this.fuzzySetProvider = provider;
        return this;
    }

    private org.mvel3.shadow.ShadowRegistry shadowRegistry;
    private org.mvel3.trait.MetaModel       metaModel;


    public InterpretedEvaluator<C, W, O> withShadowRegistry(org.mvel3.shadow.ShadowRegistry registry) {
        this.shadowRegistry = registry;
        return this;
    }

    public InterpretedEvaluator<C, W, O> withMetaModel(org.mvel3.trait.MetaModel metaModel) {
        this.metaModel = metaModel;
        return this;
    }

    private List<? extends Declaration<?>> variableDeclarations = List.of();

    public InterpretedEvaluator<C, W, O> withDeclarations(List<? extends Declaration<?>> declarations) {
        this.variableDeclarations = declarations;
        return this;
    }

    private ContextType contextType;
    private Set<String> usedNames;

    /** Sets how the variables are read from the context. By default it is a map. */
    public InterpretedEvaluator<C, W, O> withContextType(ContextType contextType) {
        this.contextType = contextType;
        if (contextType == ContextType.LIST || contextType == ContextType.POJO) {
            usedNames = new HashSet<>();
            collectNames(tree, usedNames);
        }
        return this;
    }

    private static void collectNames(ParseTree node, Set<String> names) {
        if (node instanceof TerminalNode) {
            names.add(node.getText());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectNames(node.getChild(i), names);
        }
    }

    private Class<?> outType;

    public InterpretedEvaluator<C, W, O> withOutType(Class<?> outType) {
        this.outType = outType;
        return this;
    }

    private ClassLoader classLoader;

    public InterpretedEvaluator<C, W, O> withClassLoader(ClassLoader classLoader) {
        this.classLoader = classLoader;
        return this;
    }

    /** The classes that the script declares, by their declaration. */
    private final Map<ParserRuleContext, Class<?>> classes = new IdentityHashMap<>();

    /** The additions with a String, which add texts also if both values are null. */
    private Set<Object> textAdditions = Set.of();

    private org.mvel3.ClassFilter               classFilter;
    private org.mvel3.operator.OperatorRegistry operators;

    private CompilerParameters<C, W, O> compilerParameters;
    private volatile List<Ir.ClassDef> cachedIr;
    private volatile Ir.MethodDef cachedEvalMethod;
    private volatile Map<String, Integer> varSlots;
    private static final Map<IrRuntime.CallSiteKey, java.lang.invoke.MethodHandle> SHARED_HANDLE_CACHE = new ConcurrentHashMap<>();
    private static final AtomicInteger IR_EVAL_COUNT = new AtomicInteger();
    private static final AtomicInteger FALLBACK_COUNT = new AtomicInteger();

    public static int irEvalCount() { return IR_EVAL_COUNT.get(); }
    public static int irFallbackCount() { return FALLBACK_COUNT.get(); }
    public static void resetCountersForTests() { IR_EVAL_COUNT.set(0); FALLBACK_COUNT.set(0); }

    public InterpretedEvaluator<C, W, O> withClassFilter(org.mvel3.ClassFilter classFilter) {
        this.classFilter = classFilter;
        return this;
    }

    public InterpretedEvaluator<C, W, O> withOperators(org.mvel3.operator.OperatorRegistry operators) {
        this.operators = operators;
        if (operators != null && !operators.isEmpty()) { // which names are operators decides what (Price) near + 1 is
            this.tree = Antlr4MvelParser.parseExpressionAsAntlrAST(expression, name -> operators.get(name) != null);
        }
        return this;
    }

    public InterpretedEvaluator<C, W, O> withCompilerParameters(CompilerParameters<C, W, O> params) {
        this.compilerParameters = params;
        return this;
    }

    /**
     * Checks what compiled mode checks when it compiles, once everything is configured.
     *
     * @param hasRoot   whether a name can also be a property of a root object
     * @param hasResult whether the value of the last statement is the result
     * @throws org.mvel3.MVELCompilationException if Java does not allow what the script does
     * @throws org.mvel3.ClassFilterException if the script names a class that the filter rejects
     * @throws IllegalStateException          if the script uses an operator that is not registered
     */
    public InterpretedEvaluator<C, W, O> validate(Set<String> staticImports, boolean hasRoot, boolean hasResult) {
        EvalContext types = new EvalContext(new HashMap<>(), List.of(), imports);
        if (classLoader != null) {types.withClassLoader(classLoader);}
        Set<String> variables = new HashSet<>();
        variableDeclarations.forEach(d -> variables.add(d.name()));
        Set<String> plainImports = new HashSet<>(imports);
        plainImports.removeAll(staticImports);
        new InterpreterValidator(types, variables, classFilter, operators).validate(tree, plainImports, staticImports);
        // Without any declaration the names are only known when the evaluator gets its variables.
        boolean hasVariables = variableDeclarations.stream().anyMatch(d -> !d.type().isVoid());
        checkRules(staticImports, !hasRoot && hasVariables, hasResult);
        return this;
    }

    private void checkRules(Set<String> staticImports, boolean areNamesKnown, boolean hasResult) {
        Node      code  = new Mvel3ToJavaParserVisitor().visit(tree);
        BlockStmt block = code instanceof BlockStmt statements ? statements
                          : new BlockStmt(NodeList.nodeList(hasResult ? new ReturnStmt((Expression) code) : new ExpressionStmt((Expression) code)));
        Map<String, Type<?>> inputs = new HashMap<>();
        variableDeclarations.forEach(d -> inputs.put(d.name(), d.type()));
        textAdditions = RuleChecker.check(block, expression, inputs, RuleChecker.Names.of(imports, staticImports, classLoader, metaModel == null),
                          areNamesKnown, hasResult);
    }

    @Override
    @SuppressWarnings("unchecked")
    public O eval(C context) {
        if (contextType != ContextType.LIST && contextType != ContextType.POJO) {
            return evalVariables((Map<String, Object>) context);
        }
        Map<String, Object> vars = readVariables(context);
        Map<String, Object> before = new HashMap<>(vars);
        try {
            return evalVariables(vars);
        } finally {
            writeBack(context, before, vars);
        }
    }

    private boolean isUsed(Declaration<?> declaration) {
        // a provider is used without being named
        return usedNames.contains(declaration.name())
               || FuzzySetProvider.class.isAssignableFrom(declaration.type().getClazz());
    }

    private Map<String, Object> readVariables(C context) {
        Map<String, Object> vars = new HashMap<>();
        for (int i = 0; i < variableDeclarations.size(); i++) {
            Declaration<?> declaration = variableDeclarations.get(i);
            if (declaration.type().isVoid() || !isUsed(declaration)) {continue;}
            vars.put(declaration.name(), contextType == ContextType.LIST
                                         ? ((List<?>) context).get(i)
                                         : new ReflectivePropertyResolver().resolve(context, declaration.name()));
        }
        return vars;
    }

    @SuppressWarnings("unchecked")
    private void writeBack(C context, Map<String, Object> before, Map<String, Object> vars) {
        for (int i = 0; i < variableDeclarations.size(); i++) {
            String name = variableDeclarations.get(i).name();
            if (!before.containsKey(name) || before.get(name) == vars.get(name)) {continue;}
            if (contextType == ContextType.LIST) {
                ((List<Object>) context).set(i, vars.get(name));
            } else {
                String setter = "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                MethodInvoker.invoke(context, setter, new Object[]{vars.get(name)});
            }
        }
    }

    @SuppressWarnings("unchecked")
    private O evalVariables(Map<String, Object> vars) {
        for (Declaration<?> decl : variableDeclarations) {
            Class<?> declaredType = decl.type().getClazz();
            if (declaredType != null && declaredType.isInterface() && !declaredType.getPackageName().startsWith("java.")) {
                Object value = vars.get(decl.name());
                if (value instanceof Map) {
                    Object proxied = org.mvel3.trait.TraitProxy.autoCast(declaredType, value);
                    if (proxied != null) {
                        vars.put(decl.name(), proxied);
                    }
                }
            }
        }
        EvalContext evalCtx = new EvalContext(vars,
                                              List.of(new MapPropertyResolver(), new ReflectivePropertyResolver()), imports);
        for (Declaration<?> decl : variableDeclarations) {
            evalCtx.setVariableType(decl.name(), decl.type().getClazz());
            evalCtx.setTypeText(decl.name(), decl.type().getGenerics());
        }
        if (classLoader != null) {
            evalCtx.withClassLoader(classLoader);
        }
        evalCtx.withClassFilter(classFilter).withOperators(operators).withClasses(classes).withTextAdditions(textAdditions);
        if (fuzzySetProvider != null) {
            evalCtx.withFuzzySetProvider(fuzzySetProvider);
        }
        if (shadowRegistry != null) {
            evalCtx.withShadowRegistry(shadowRegistry);
        }
        if (metaModel != null) {
            evalCtx.withMetaModel(metaModel);
        }
        // Try IR path first if CompilerParameters are available (MAP context only — LIST/POJO eval signatures differ)
        if (compilerParameters != null && contextType != ContextType.LIST && contextType != ContextType.POJO) {
            try {
                Object irResult = irEval(vars);
                IR_EVAL_COUNT.incrementAndGet();
                return (O) ((irResult instanceof Number || irResult instanceof Character) && outType != null ? Conversions.assign(irResult, outType) : irResult);
            } catch (UnsupportedOperationException | UnsupportedConstructException e) {
                FALLBACK_COUNT.incrementAndGet();
                // fall through to old interpreter
            }
        }

        // The variables that a script declares stay in it. Only the assignment of a single expression adds one to the context.
        boolean isExpression = tree instanceof Mvel3Parser.MvelStartContext start && start.mvelExpression() != null;
        Object  result;
        try {
            result = new Mvel3InterpreterVisitor(expression).evaluate(tree, isExpression ? EvalContext.transparent(evalCtx) : new EvalContext(evalCtx));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) { // a checked exception that the script throws and does not catch
            throw new InterpreterException(e.getMessage(), 0, 0, expression, null, e);
        }
        return (O) ((result instanceof Number || result instanceof Character) && outType != null ? Conversions.assign(result, outType) : result);
    }

    private Object irEval(Map<String, Object> vars) {
        if (cachedIr == null) {
            buildIrCache();
        }
        IrRuntime runtime = new IrRuntime(cachedEvalMethod.firstFreeSlot,
                classLoader != null ? classLoader : getClass().getClassLoader(), SHARED_HANDLE_CACHE);
        for (Ir.ClassDef cls : cachedIr) {
            runtime.classes().put(cls.name, cls);
        }
        for (Map.Entry<String, Integer> entry : varSlots.entrySet()) {
            String name = entry.getKey();
            int slot = entry.getValue();
            if (MVELBuilder.CONTEXT_NAME.equals(name)) {
                runtime.frame()[slot] = vars;
            } else {
                runtime.frame()[slot] = vars.get(name);
            }
        }
        if (operators != null) {
            runtime.setEvaluatorField("__operators", operators);
        }
        if (metaModel != null) {
            runtime.setEvaluatorField("__metaModel", metaModel);
        }
        Signal signal = new IrMethodExecutor(runtime).execBlock(cachedEvalMethod.body);
        if (signal instanceof Signal.Returning r) {
            return r.value();
        }
        return null;
    }

    private synchronized void buildIrCache() {
        if (cachedIr != null) return;
        com.github.javaparser.ast.CompilationUnit unit = new MVELCompiler().transpileToCompilationUnit(compilerParameters);
        List<Ir.ClassDef> irClasses = BytecodeCompiler.buildIr(unit,
                classLoader != null ? classLoader : getClass().getClassLoader(), null);
        Ir.ClassDef mainClass = irClasses.get(0);
        Ir.MethodDef evalMethod = null;
        for (Ir.MethodDef m : mainClass.methods) {
            if ("eval".equals(m.name) || m.name.startsWith("eval")) {
                evalMethod = m;
                break;
            }
        }
        if (evalMethod == null) {
            throw new UnsupportedOperationException("No eval method found in IR");
        }
        Map<String, Integer> slots = new HashMap<>();
        for (Ir.Local param : evalMethod.params) {
            slots.put(param.name, param.slot);
        }
        this.varSlots = slots;
        this.cachedEvalMethod = evalMethod;
        this.cachedIr = irClasses;
    }
}
