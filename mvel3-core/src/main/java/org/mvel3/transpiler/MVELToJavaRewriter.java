package org.mvel3.transpiler;

import com.github.javaparser.ast.AccessSpecifier;
import com.github.javaparser.ast.DataKey;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.Position;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.ArrayAccessExpr;
import com.github.javaparser.ast.expr.ArrayCreationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.AssignExpr.Operator;
import com.github.javaparser.ast.expr.BinaryExpr;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.ConditionalExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.EnclosedExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LiteralStringValueExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.InstanceOfExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NullLiteralExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.PatternExpr;
import com.github.javaparser.ast.expr.SimpleName;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.UnaryExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.ForEachStmt;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.CatchClause;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ForStmt;
import com.github.javaparser.ast.stmt.LabeledStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.SwitchStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.PrimitiveType.Primitive;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.VarType;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.Solver;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedTypeParameterDeclaration;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.resolution.types.ResolvedTypeVariable;
import com.github.javaparser.utils.Pair;
import org.mvel3.MVELBuilder;
import org.mvel3.MVELCompilationException;
import org.mvel3.MvelRuntime;
import org.mvel3.operator.OperatorDescriptor;
import org.mvel3.operator.OperatorRegistry;
import org.mvel3.parser.ast.expr.AbstractContextStatement;
import org.mvel3.parser.ast.expr.BareSuffixExpr;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.CompactWithExpression;
import org.mvel3.parser.ast.expr.HashTagExpr;
import org.mvel3.parser.ast.expr.InfixOperatorExpr;
import org.mvel3.parser.ast.expr.InlineCastExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
import org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr;
import org.mvel3.parser.ast.expr.NullSafeMethodCallExpr;
import org.mvel3.parser.antlr4.mveltojavaparser.expressions.PowerExpressionConverter;
import org.mvel3.transpiler.context.Declaration;
import org.mvel3.transpiler.context.TranspilerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.mvel3.transpiler.MVELTranspiler.handleParserResult;

public class MVELToJavaRewriter {

    private static final Logger logger = LoggerFactory.getLogger(MVELToJavaRewriter.class);

    public static class LanguageFeatures {
        public boolean autoWrapPrimitiveWithMethod = true;
    }

    private LanguageFeatures languageFeatures = new LanguageFeatures();

    private ResolvedType stringType;

    private ResolvedType mapType;

    private ResolvedType listType;

    private MethodUsage mapPut;

    private MethodUsage listSet;

    private ResolvedType contextObjectType;

    private ResolvedType rootObjectType;

    Map<Expression, ResolvedType>    knownResolvedTypes = new IdentityHashMap<>();


    private CoerceRewriter coercer;

    private OverloadRewriter overloader;
    private int withTempCounter;
    /** Marks the two sides of a compound assignment in the expression that computes the new value. */
    private static final DataKey<Boolean> OLD_VALUE = new DataKey<>() { };
    private static final DataKey<Boolean> OPERAND   = new DataKey<>() { };
    /** Marks an assignment whose target, as it was written, does more than read. Getters may be called again. */
    private static final DataKey<Boolean> HAS_EFFECT = new DataKey<>() { };
    /** Whether an assignment becomes a call of the setter only, as its caller sees to the value. */
    private boolean assignPlainly;

    private Map<String, Type> declaredVars;
    private final Set<String> modifiedContextVars = new java.util.LinkedHashSet<>();

    // Every variable the code declares, also those that are out of scope by now.
    private final Set<String> allDeclaredVars = new java.util.LinkedHashSet<>();

    public Set<String> getDeclaredVars() {
        return allDeclaredVars;
    }

    /** Whether the name stands for a variable from outside, and not for one that a class in the script declares. */
    private boolean isInput(String name) {
        return context.getInputs().contains(name)
               && (declaredOutside == null || declaredVars.get(name) == declaredOutside.get(name));
    }

    /** Within a class that the script declares: the variables around it. */
    private Map<String, Type> declaredOutside;

    private void declare(String name, Type type) {
        declaredVars.put(name, type);
        allDeclaredVars.add(name);
    }

    /** What the given code declares is forgotten after it. */
    private void inNewScope(Runnable code) {
        Map<String, Type> outer = declaredVars;
        declaredVars = new java.util.LinkedHashMap<>(outer);
        try {
            code.run();
        } finally {
            declaredVars = outer;
        }
    }

    /** The methods that the code can call by their name alone, as it is in a class that has them. */
    private Set<String> ownMethods = Set.of();
    /** Whether there is a superclass whose methods the solver does not know. */
    private boolean hasUnknownMethods;

    private void rewriteClassBody(NodeList<BodyDeclaration<?>> members, NodeList<Parameter> components, List<ClassOrInterfaceType> parents,
                                  NodeList<EnumConstantDeclaration> constants) {
        Set<String> outerMethods      = ownMethods;
        boolean     outerHasUnknown   = hasUnknownMethods;
        boolean     isOutermost       = declaredOutside == null;
        if (isOutermost) {declaredOutside = declaredVars;}
        ownMethods = new java.util.HashSet<>(outerMethods);
        ownMethods.addAll(List.of("equals", "hashCode", "toString", "getClass", "notify", "notifyAll", "wait"));
        Map<String, Type> fields = new java.util.LinkedHashMap<>();
        if (!constants.isEmpty()) {
            ownMethods.addAll(List.of("name", "ordinal", "compareTo", "getDeclaringClass", "values", "valueOf"));
            constants.forEach(constant -> fields.put(constant.getNameAsString(), new VarType()));
        }
        for (ClassOrInterfaceType parent : parents) {
            try {
                var type = parent.resolve().asReferenceType();
                type.getAllMethods().forEach(method -> ownMethods.add(method.getName()));
                type.getTypeDeclaration().get().getAllFields().forEach(field -> fields.put(field.getName(), new VarType()));
            } catch (RuntimeException e) {
                hasUnknownMethods = true;
            }
        }
        components.forEach(component -> {
            fields.put(component.getNameAsString(), component.getType());
            ownMethods.add(component.getNameAsString());
        });
        for (BodyDeclaration<?> member : members) {
            if (member instanceof MethodDeclaration method) {
                ownMethods.add(method.getNameAsString());
            } else if (member instanceof FieldDeclaration field) {
                field.getVariables().forEach(variable -> fields.put(variable.getNameAsString(), variable.getType()));
            }
        }
        inNewScope(() -> {
            declaredVars.putAll(fields); // not variables that the evaluator reports
            for (EnumConstantDeclaration constant : constants) {
                rewriteAll(constant.getArguments());
                if (!constant.getClassBody().isEmpty()) {
                    rewriteClassBody(constant.getClassBody(), new NodeList<>(), List.of(), new NodeList<>());
                }
            }
            for (BodyDeclaration<?> member : members) {
                inNewScope(() -> {
                    if (member instanceof CallableDeclaration<?> callable) {
                        callable.getParameters().forEach(parameter -> declaredVars.put(parameter.getNameAsString(), parameter.getType()));
                    } else if (member instanceof CompactConstructorDeclaration) {
                        components.forEach(component -> declaredVars.put(component.getNameAsString(), component.getType()));
                    }
                    rewriteChildren(member);
                });
            }
        });
        ownMethods        = outerMethods;
        hasUnknownMethods = outerHasUnknown;
        if (isOutermost) {declaredOutside = null;}
    }

    private void rewriteAll(NodeList<? extends Node> nodes) {
        // The list must be cloned, because nodes are replaced as the tree is processed.
        new ArrayList<Node>(nodes).forEach(this::rewriteNode);
    }

    public Set<String> getModifiedContextVars() {
        return modifiedContextVars;
    }

    private TranspilerContext context;

    private MethodUsage mapGetMethod;
    private MethodUsage listGetMethod;

    Expression mathContext;

    NameExpr     withContextName;
    ResolvedType withContextType;
    boolean isModifyWithContext;

    public MVELToJavaRewriter(TranspilerContext context) {
        this.context = context;
        Solver solver = context.getFacade().getSymbolSolver();
        coercer = context.getCoercer();
        overloader = context.getOverloader();

        declaredVars = new java.util.LinkedHashMap<>();

        stringType = solver.classToResolvedType(String.class);
        mapType = solver.classToResolvedType(Map.class);
        listType = solver.classToResolvedType(List.class);

        mathContext = handleParserResult(context.getParser().parseExpression("MathContext.DECIMAL128"));

        if (!context.getEvaluatorInfo().withDeclaration().type().isVoid()) {
            Class cls = context.getEvaluatorInfo().withDeclaration().type().getClazz();
            try {
                rootObjectType = solver.classToResolvedType(cls);
            } catch (Exception e) {
                throw new IllegalStateException("The root '" + cls + "' object must be of a Pojo Class", e);
            }
        }

        Class cls = context.getEvaluatorInfo().contextDeclaration().type().getClazz();
        try {
            contextObjectType = solver.classToResolvedType(cls);
        } catch (Exception e) {
            throw new IllegalStateException("The context '" + cls + "' object must be of a Pojo Class", e);
        }

        ResolvedReferenceTypeDeclaration m = mapType.asReferenceType().getTypeDeclaration().get();
        mapGetMethod = findGetterSetter("get", "", 1, m);

        ResolvedReferenceTypeDeclaration l = listType.asReferenceType().getTypeDeclaration().get();
        listGetMethod = findGetterSetter("get", "", 1, l);
    }

    private void rewriteNode(Node node) {

        try {
        switch (node.getClass().getSimpleName())  {
            case "BigDecimalLiteralExpr" : {
                BigDecimalLiteralExpr n = (BigDecimalLiteralExpr) node;
                context.getUnit().addImport("java.math.BigDecimal");
                String value = n.getValue();
                NodeList<Expression> arg = new NodeList<>();
                if (value.indexOf('.') < 0 && !isTooLongForAnInt(value)) {
                    arg.add(new LongLiteralExpr(n.getTokenRange().get(), value));
                    Node mce = new MethodCallExpr(n.getTokenRange().get(), new NameExpr("BigDecimal"), null,
                                                  new SimpleName(n.getTokenRange().get(),"valueOf"), arg);
                    node.replace(mce);
                } else {
                    arg.add(new StringLiteralExpr(value.replace("_", "")));

                    Node oce = new ObjectCreationExpr(n.getTokenRange().get(), null,
                                                      new ClassOrInterfaceType("BigDecimal"), null, arg, null);
                    node.replace(oce);
                }
                break;
            }
            case "BigIntegerLiteralExpr" : {
                BigIntegerLiteralExpr n = (BigIntegerLiteralExpr) node;
                context.getUnit().addImport("java.math.BigInteger");
                NodeList<Expression> arg = new NodeList<>();
                String value = n.getValue();
                if (isTooLongForAnInt(value)) {
                    arg.add(new StringLiteralExpr(value.replace("_", "")));
                    node.replace(new ObjectCreationExpr(n.getTokenRange().get(), null,
                                                        new ClassOrInterfaceType(null, "java.math.BigInteger"), null, arg, null));
                    break;
                }
                arg.add(new IntegerLiteralExpr(n.getTokenRange().get(),  value));
                Node mce = new MethodCallExpr(n.getTokenRange().get(), new NameExpr("BigInteger"),  null,
                                              new SimpleName(n.getTokenRange().get(),"valueOf"), arg);
                node.replace(mce);
                break;
            }

            case "BareSuffixExpr" : {
                BareSuffixExpr bareSuffix = (BareSuffixExpr) node;
                String unitName = bareSuffix.getUnitName().asString();
                String numericValue = extractNumericText(bareSuffix.getNumericLiteral());
                MethodCallExpr unitCall = new MethodCallExpr(
                        bareSuffix.getTokenRange().orElse(null),
                        null, null,
                        new SimpleName(unitName),
                        NodeList.nodeList(new StringLiteralExpr(numericValue)));
                node.replace(unitCall);
                break;
            }
            case "HashTagExpr" : {
                HashTagExpr hashTag = (HashTagExpr) node;
                String tag = hashTag.getTag().asString();

                // Priority 0: Shadow access — check BEFORE rewriteNode(inner)
                if (tryShadowAccess(hashTag, tag, node)) {
                    break;
                }

                rewriteNode(hashTag.getExpression());
                Expression argExpr = extractHashTagArg(hashTag.getExpression());

                // Qualified hash tag: expression#provider.setName(args) → FuzzyOps.evaluate(expr, provider, "setName", args...)
                if (hashTag.getQualifier() != null) {
                    context.getUnit().addImport("org.mvel3.imperfect.fuzzy.FuzzyOps");
                    NodeList<Expression> evalArgs = new NodeList<>();
                    evalArgs.add(hashTag.getExpression().clone());
                    evalArgs.add(new NameExpr(hashTag.getQualifier()));
                    evalArgs.add(new StringLiteralExpr(tag));
                    if (hashTag.getArguments() != null) {
                        for (Expression arg : hashTag.getArguments()) {
                            evalArgs.add(arg.clone());
                        }
                    }
                    MethodCallExpr evalCall = new MethodCallExpr(
                        hashTag.getTokenRange().orElse(null),
                        new NameExpr("FuzzyOps"), null,
                        new SimpleName("evaluate"),
                        evalArgs);
                    node.replace(evalCall);
                    break;
                }

                // Precedence: currency exchange wins over standard method call when inner type is Quantity<Currency>
                boolean isCurrencyExchange = false;
                ResolvedType currencyResolvedType = null;
                if (context.getResolvedStaticMethods().containsKey(tag)) {
                    try {
                        ResolvedType innerType = hashTag.getExpression().calculateResolvedType();
                        String innerDesc = innerType.describe();
                        if (isCurrencyQuantityType(innerDesc)) {
                            @SuppressWarnings("unchecked")
                            Set<ResolvedMethodDeclaration> tagMethods = (Set<ResolvedMethodDeclaration>) context.getResolvedStaticMethods().get(tag);
                            if (tagMethods != null) {
                                for (ResolvedMethodDeclaration rmd : tagMethods) {
                                    String retDesc = rmd.getReturnType().describe();
                                    if (isCurrencyQuantityType(retDesc)) {
                                        isCurrencyExchange = true;
                                        currencyResolvedType = innerType;
                                        break;
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        // Type resolution failed — fall through to standard hash-tag handling
                    }
                }

                if (isCurrencyExchange) {
                    // Same-currency # is a no-op — check if inner expression uses the same alias
                    Expression innerExpr = hashTag.getExpression();
                    if (innerExpr instanceof MethodCallExpr && ((MethodCallExpr) innerExpr).getNameAsString().equals(tag)) {
                        isCurrencyExchange = false;
                    }
                }

                if (isCurrencyExchange) {
                    java.util.Optional<String> providerVar = context.getExchangeRateProviderVar();
                    if (providerVar.isEmpty()) {
                        throw new RuntimeException("Cross-currency conversion requires an ExchangeRateProvider in scope. "
                            + "Declare a variable of type ExchangeRateProvider in your context.");
                    }
                    // Generate: CurrencyOps.convert(innerExpr, TAG.INSTANCE, providerVar)
                    String upperTag = tag.toUpperCase();
                    context.getUnit().addImport("org.mvel3.units.currency." + upperTag);
                    context.getUnit().addImport("org.mvel3.units.currency.CurrencyOps");
                    FieldAccessExpr targetUnit = new FieldAccessExpr(
                            new NameExpr(upperTag), "INSTANCE");
                    MethodCallExpr convertCall = new MethodCallExpr(
                            hashTag.getTokenRange().orElse(null),
                            new NameExpr("CurrencyOps"), null,
                            new SimpleName("convert"),
                            NodeList.nodeList(hashTag.getExpression().clone(), targetUnit, new NameExpr(providerVar.get())));
                    knownResolvedTypes.put(convertCall, currencyResolvedType);
                    node.replace(convertCall);
                } else {
                    boolean isFuzzy = false;
                    if (!context.getResolvedStaticMethods().containsKey(tag)) {
                        try {
                            ResolvedType innerType = hashTag.getExpression().calculateResolvedType();
                            String innerDesc = innerType.describe();
                            if (innerDesc.startsWith("org.mvel3.units.Quantity") && !isCurrencyQuantityType(innerDesc)) {
                                java.util.Optional<String> providerVar = context.getFuzzySetProviderVar();
                                if (providerVar.isPresent()) {
                                    isFuzzy = true;
                                    context.getUnit().addImport("org.mvel3.imperfect.fuzzy.FuzzyOps");
                                    MethodCallExpr evalCall = new MethodCallExpr(
                                        hashTag.getTokenRange().orElse(null),
                                        new NameExpr("FuzzyOps"), null,
                                        new SimpleName("evaluate"),
                                        NodeList.nodeList(
                                            hashTag.getExpression().clone(),
                                            new NameExpr(providerVar.get()),
                                            new StringLiteralExpr(tag)));
                                    node.replace(evalCall);
                                }
                            }
                        } catch (Exception e) {
                            // Type resolution failed — fall through to standard method call
                        }
                    }
                    if (!isFuzzy) {
                        NodeList<Expression> callArgs = new NodeList<>();
                        callArgs.add(argExpr);
                        if (hashTag.getArguments() != null) {
                            for (Expression htArg : hashTag.getArguments()) {
                                callArgs.add(htArg.clone());
                            }
                        }
                        MethodCallExpr unitCall = new MethodCallExpr(
                                hashTag.getTokenRange().orElse(null),
                                null, null,
                                new SimpleName(tag),
                                callArgs);
                        node.replace(unitCall);
                    }
                }
                break;
            }
            case "DoubleLiteralExpr" : {
                DoubleLiteralExpr doubleLit = (DoubleLiteralExpr) node;
                String text = doubleLit.getValue();
                char lastChar = text.charAt(text.length() - 1);
                if ((lastChar == 'd' || lastChar == 'D' || lastChar == 'f' || lastChar == 'F')
                        && context.getResolvedStaticMethods().containsKey(String.valueOf(lastChar))) {
                    String numericPart = text.substring(0, text.length() - 1);
                    MethodCallExpr suffixCall = new MethodCallExpr(
                            doubleLit.getTokenRange().orElse(null),
                            null, null,
                            new SimpleName(String.valueOf(lastChar)),
                            NodeList.nodeList(new StringLiteralExpr(numericPart)));
                    node.replace(suffixCall);
                }
                break;
            }
            case "LongLiteralExpr" : {
                LongLiteralExpr longLit = (LongLiteralExpr) node;
                String text = longLit.getValue();
                char lastChar = text.charAt(text.length() - 1);
                if ((lastChar == 'l' || lastChar == 'L')
                        && context.getResolvedStaticMethods().containsKey(String.valueOf(lastChar))) {
                    String numericPart = text.substring(0, text.length() - 1);
                    MethodCallExpr suffixCall = new MethodCallExpr(
                            longLit.getTokenRange().orElse(null),
                            null, null,
                            new SimpleName(String.valueOf(lastChar)),
                            NodeList.nodeList(new StringLiteralExpr(numericPart)));
                    node.replace(suffixCall);
                }
                break;
            }
            case "ListCreationLiteralExpression" : {
                ListCreationLiteralExpression listExpr = (ListCreationLiteralExpression) node;
                NodeList<Expression> elements = listExpr.getExpressions();

                // Check if empty list
                if (elements.isEmpty()) {
                    // Replace with Collections.emptyList()
                    MethodCallExpr emptyList = new MethodCallExpr(
                        listExpr.getTokenRange().orElse(null),
                        new FieldAccessExpr(
                            new FieldAccessExpr(
                                new NameExpr("java"),
                                "util"
                            ),
                            "Collections"
                        ),
                        null,
                        new SimpleName("emptyList"),
                        new NodeList<>()
                    );
                    emptyList.setData(LIST_LITERAL, true);
                    node.replace(emptyList);
                } else {
                    // Extract the actual values from ListCreationLiteralExpressionElement wrappers
                    NodeList<Expression> actualValues = new NodeList<>();
                    for (Expression expr : elements) {
                        if (expr instanceof ListCreationLiteralExpressionElement) {
                            ListCreationLiteralExpressionElement element =
                                (ListCreationLiteralExpressionElement) expr;
                            rewriteNode(element.getValue());
                            actualValues.add(element.getValue());
                        } else {
                            rewriteNode(expr);
                            actualValues.add(expr);
                        }
                    }

                    MethodCallExpr asList = new MethodCallExpr(
                        listExpr.getTokenRange().orElse(null),
                        new FieldAccessExpr(
                            new FieldAccessExpr(
                                new NameExpr("java"),
                                "util"
                            ),
                            "Arrays"
                        ),
                        null,
                        new SimpleName("asList"),
                        actualValues
                    );
                    ObjectCreationExpr arrayList = new ObjectCreationExpr(
                        null,
                        new ClassOrInterfaceType(null, "java.util.ArrayList"),
                        NodeList.nodeList(asList)
                    );
                    arrayList.setData(LIST_LITERAL, true);
                    node.replace(arrayList);
                    if (isUsedDirectly(arrayList)) {
                        Type type = elementTypeOf(asList.getArguments());
                        if (type != null) {arrayList.getType().setTypeArguments(type);}
                    }
                }
                break;
            }
            case "MapCreationLiteralExpression" : {
                MapCreationLiteralExpression mapExpr = (MapCreationLiteralExpression) node;

                // Process key/value expressions (e.g. enum | enum → EnumSet) before Map.of() conversion
                try {
                    rewriteChildren(mapExpr);
                } catch (IllegalStateException e) {
                    // JavaParser type solver limitation with Map.of() and parameterized EnumSet keys
                }

                maybeCoerceMapEnumKeys(mapExpr);

                NodeList<Expression> entries = mapExpr.getExpressions();

                // Check if empty map
                if (entries.isEmpty()) {
                    // Replace with Collections.emptyMap()
                    MethodCallExpr emptyMap = new MethodCallExpr(
                        mapExpr.getTokenRange().orElse(null),
                        new FieldAccessExpr(
                            new FieldAccessExpr(
                                new NameExpr("java"),
                                "util"
                            ),
                            "Collections"
                        ),
                        null,
                        new SimpleName("emptyMap"),
                        new NodeList<>()
                    );
                    emptyMap.setData(MAP_LITERAL, true);
                    node.replace(emptyMap);
                } else {
                    // Extract keys and values from MapCreationLiteralExpressionKeyValuePair wrappers
                    NodeList<Expression> keysAndValues = new NodeList<>();
                    for (Expression expr : entries) {
                        if (expr instanceof MapCreationLiteralExpressionKeyValuePair) {
                            // Unwrap the entry to get key and value
                            MapCreationLiteralExpressionKeyValuePair entry =
                                (MapCreationLiteralExpressionKeyValuePair) expr;
                            keysAndValues.add(entry.getKey());
                            keysAndValues.add(entry.getValue());
                        } else {
                            // Shouldn't happen, but handle gracefully
                            keysAndValues.add(expr);
                        }
                    }

                    // Replace with Map.of(key1, value1, key2, value2, ...)
                    MethodCallExpr mapOf = new MethodCallExpr(
                        mapExpr.getTokenRange().orElse(null),
                        new FieldAccessExpr(
                            new FieldAccessExpr(
                                new NameExpr("java"),
                                "util"
                            ),
                            "Map"
                        ),
                        null,
                        new SimpleName("of"),
                        keysAndValues
                    );
                    mapOf.setData(MAP_LITERAL, true);
                    node.replace(mapOf);
                }
                break;
            }
            case "NullSafeFieldAccessExpr" : {
                NullSafeFieldAccessExpr nullSafeExpr = (NullSafeFieldAccessExpr) node;
                Expression scope = nullSafeExpr.getScope();
                String fieldName = nullSafeExpr.getName().asString();

                // Rewrite the scope first
                rewriteNode(scope);
                Expression rewrittenScope = nullSafeExpr.getScope();

                Expression replacement = wrapNullSafe(
                    rewrittenScope,
                    safeScope -> buildFieldAccessExpression(safeScope, fieldName, nullSafeExpr)
                );

                node.replace(needsParentheses(node) ? new EnclosedExpr(replacement) : replacement);
                break;
            }
            case "NullSafeMethodCallExpr" : {
                NullSafeMethodCallExpr nullSafeExpr = (NullSafeMethodCallExpr) node;
                Expression scope = nullSafeExpr.getScope().orElse(null);
                String methodName = nullSafeExpr.getName().asString();
                NodeList<Expression> arguments = nullSafeExpr.getArguments();

                if (scope != null) {
                    // Rewrite the scope first
                    rewriteNode(scope);
                    Expression rewrittenScope = nullSafeExpr.getScope().orElse(null);

                    // Clone arguments and rewrite them once, reuse clones when building the method call
                    List<Expression> preparedArgs = new ArrayList<>();
                    for (Expression arg : arguments) {
                        Expression clonedArg = arg.clone();
                        rewriteNode(clonedArg);
                        preparedArgs.add(clonedArg);
                    }

                    Expression replacement = wrapNullSafe(
                        rewrittenScope,
                        safeScope -> {
                            NodeList<Expression> argsForCall = new NodeList<>();
                            for (Expression preparedArg : preparedArgs) {
                                argsForCall.add(preparedArg.clone());
                            }
                            MethodCallExpr methodCall = new MethodCallExpr(
                                safeScope,
                                methodName
                            );
                            methodCall.setArguments(argsForCall);
                            nullSafeExpr.getTypeArguments().ifPresent(typeArgs -> {
                                NodeList<Type> clonedTypeArgs = new NodeList<>();
                                typeArgs.forEach(arg -> clonedTypeArgs.add(arg.clone()));
                                methodCall.setTypeArguments(clonedTypeArgs);
                            });
                            return methodCall;
                        }
                    );

                    node.replace(needsParentheses(node) ? new EnclosedExpr(replacement) : replacement);
                } else {
                    throw new IllegalStateException("NullSafeMethodCallExpr should always have a scope");
                }
                break;
            }
            case "ModifyStatement" :
                isModifyWithContext = true;
            case "WithStatement" : {
                AbstractContextStatement modifyStmt = (AbstractContextStatement) node;
                Expression target = modifyStmt.getTarget();

                NameExpr nameExpr;
                ResolvedType preResolvedType = null;
                if (!(target instanceof NameExpr)) {
                    try {
                        preResolvedType = target.calculateResolvedType();
                    } catch (Exception | StackOverflowError ignored) {
                    }
                }

                BlockStmt blockStmt = new BlockStmt();
                modifyStmt.replace(blockStmt);

                if (target instanceof NameExpr ne) {
                    nameExpr = ne;
                    target.setParentNode(blockStmt);
                } else {
                    String tempName = "__with" + (++withTempCounter);
                    nameExpr = new NameExpr(tempName);
                    VariableDeclarationExpr varDecl;
                    if (preResolvedType != null) {
                        varDecl = new VariableDeclarationExpr(
                                new com.github.javaparser.ast.type.ClassOrInterfaceType(null, preResolvedType.describe()), tempName);
                    } else {
                        varDecl = new VariableDeclarationExpr(
                                new VarType(), tempName);
                    }
                    varDecl.getVariable(0).setInitializer(target.clone());
                    blockStmt.addStatement(new ExpressionStmt(varDecl));
                }

                expandContextBlock(nameExpr, preResolvedType,
                        modifyStmt.getExpressions().stream().map(n -> (Statement) n).toList(),
                        blockStmt, isModifyWithContext);
                break;
            }
            case "CompactWithExpression" : {
                CompactWithExpression compactWith = (CompactWithExpression) node;
                NameExpr targetName = compactWith.getTarget();

                List<Statement> expandedStmts = new ArrayList<>();
                for (AssignExpr assignment : compactWith.getAssignments()) {
                    expandedStmts.add(new ExpressionStmt(assignment));
                }

                Node parent = compactWith.getParentNode().orElse(null);
                if (parent instanceof ExpressionStmt) {
                    BlockStmt blockStmt = new BlockStmt();
                    parent.replace(blockStmt);
                    targetName.setParentNode(blockStmt);
                    expandContextBlock(targetName, expandedStmts, blockStmt, false);
                } else if (parent instanceof ReturnStmt returnStmt) {
                    BlockStmt blockStmt = new BlockStmt();
                    returnStmt.replace(blockStmt);
                    targetName.setParentNode(blockStmt);
                    expandContextBlock(targetName, expandedStmts, blockStmt, false);
                    blockStmt.addStatement(new ReturnStmt(new NameExpr(targetName.getNameAsString())));
                } else {
                    Node current = parent;
                    while (current != null && !(current instanceof ExpressionStmt)) {
                        current = current.getParentNode().orElse(null);
                    }
                    if (current instanceof ExpressionStmt enclosingStmt) {
                        BlockStmt blockStmt = new BlockStmt();
                        enclosingStmt.replace(blockStmt);
                        targetName.setParentNode(blockStmt);
                        expandContextBlock(targetName, expandedStmts, blockStmt, false);
                        compactWith.replace(new NameExpr(targetName.getNameAsString()));
                        blockStmt.addStatement(enclosingStmt);
                        rewriteNode(enclosingStmt);
                    }
                }
                break;
            }
            case "UnaryExpr":
                UnaryExpr unaryExpr = (UnaryExpr) node;
                if (unaryExpr.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
                    rewriteNode(unaryExpr.getExpression());
                    try {
                        ResolvedType operandType = unaryExpr.getExpression().calculateResolvedType();
                        if (operandType.isReferenceType()) {
                            String typeName = operandType.describe();
                            int genIdx = typeName.indexOf('<');
                            String rawName = genIdx > 0 ? typeName.substring(0, genIdx) : typeName;
                            String simpleName = rawName.substring(rawName.lastIndexOf('.') + 1);
                            for (com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration m : operandType.asReferenceType().getAllMethods()) {
                                if (m.getName().equals("not") && m.isStatic() && m.getNumberOfParams() == 1) {
                                    context.getUnit().addImport(rawName);
                                    MethodCallExpr notCall = new MethodCallExpr("not", unaryExpr.getExpression().clone());
                                    notCall.setScope(new NameExpr(simpleName));
                                    unaryExpr.replace(notCall);
                                    break;
                                }
                            }
                        }
                    } catch (Exception e) {
                        // Type resolution failed — leave !expr for Java boolean handling
                    }
                } else if ((unaryExpr.getOperator() == UnaryExpr.Operator.MINUS ||
                     unaryExpr.getOperator() == UnaryExpr.Operator.PLUS) &&
                    (unaryExpr.getExpression() instanceof BigDecimalLiteralExpr ||
                     unaryExpr.getExpression() instanceof BigIntegerLiteralExpr)) {
                    LiteralStringValueExpr lit = (LiteralStringValueExpr) unaryExpr.getExpression();
                    lit.setValue(unaryExpr.getOperator().asString() + lit.getValue().substring(0, lit.getValue().length()));
                    rewriteNode(unaryExpr.getExpression());
                    unaryExpr.replace(unaryExpr.getExpression());
                } else if (unaryExpr.getOperator() == UnaryExpr.Operator.BITWISE_COMPLEMENT &&
                           unaryExpr.getExpression() instanceof BigIntegerLiteralExpr) {
                    rewriteNode(unaryExpr.getExpression());
                    Expression     expr = unaryExpr.getExpression();
                    MethodCallExpr not  = new MethodCallExpr(expr, "not");
                    Node           p    = unaryExpr.getParentNode().get();
                    unaryExpr.replace(not);
                } else if (unaryExpr.getOperator() == UnaryExpr.Operator.BITWISE_COMPLEMENT &&
                           unaryExpr.getExpression() instanceof BigDecimalLiteralExpr) {
                    throw new UnsupportedOperationException("BigDecimals cannot use bitwise compliment operators");
                } else if (unaryExpr.getOperator() == UnaryExpr.Operator.BITWISE_COMPLEMENT) {
                    rewriteNode(unaryExpr.getExpression());
                    ResolvedType operandType = typeOrNull(unaryExpr.getExpression());
                    if (operandType != null && "java.math.BigInteger".equals(operandType.describe())) {
                        unaryExpr.replace(new MethodCallExpr(unaryExpr.getExpression(), "not"));
                    }
                } else if (isIncrementOrDecrement(unaryExpr.getOperator()) && rewriteIncrement(unaryExpr)) {
                    break;
                } else {
                    // No literal-folding special-case applies — recurse so the operand's children
                    // (NameExpr→ctx, FieldAccessExpr→getter, etc.) still get rewritten.
                    rewriteNode(unaryExpr.getExpression());

                    if (unaryExpr.getOperator() == UnaryExpr.Operator.MINUS && isBigNumber(unaryExpr.getExpression())) {
                        unaryExpr.replace(new MethodCallExpr(unaryExpr.getExpression(), "negate"));
                        break;
                    }
                    if (unaryExpr.getOperator() == UnaryExpr.Operator.MINUS && canBeNumber(unaryExpr.getExpression(), typeOrNull(unaryExpr.getExpression()))
                        && isObject(typeOrNull(unaryExpr.getExpression()))) {
                        unaryExpr.replace(calculateAtRuntime("negate", true, unaryExpr.getExpression()));
                        break;
                    }

                    if (isIncrementOrDecrement(unaryExpr.getOperator()) &&
                        unaryExpr.getExpression().isNameExpr()) {
                        String name = unaryExpr.getExpression().asNameExpr().getNameAsString();
                        if (isInput(name)) {
                            wrapUnaryWithContextWriteBack(unaryExpr, name);
                        }
                    }
                }
                break;
            case "DrlNameExpr":
            case "NameExpr": {
                NameExpr nameExpr = (NameExpr) node;
                String   name     = nameExpr.getNameAsString();

                if (withContextName != null && withContextType != null && withContextType.isReferenceType() && !name.equals(withContextName.getNameAsString())
                    && !declaredVars.containsKey(name) && !context.getEvaluatorInfo().allVars().containsKey(name)) {
                    rewriteNameToScope(new NameExpr(withContextName.getNameAsString()), withContextType, nameExpr, true);
                    break;
                }

                if (context.getEvaluatorInfo().withDeclaration().type().isVoid()) {
                    // root not set, cannot rewrite
                    break;
                }

                if (context.getEvaluatorInfo().contextDeclaration().name().equals(name)) {
                    // do not rewrite if using the context variable
                    break;
                }

                if (declaredVars.containsKey(name)) {
                    // do not rewrite if this is a declared variable
                    break;
                }

                rewriteNameToScope(new NameExpr(context.getEvaluatorInfo().withDeclaration().name()), rootObjectType,
                                          nameExpr, true);
                break;
            }
            case "FieldAccessExpr":
                if (!maybeRewriteToClass((FieldAccessExpr) node)) {
                    node = maybeRewriteToGetter((FieldAccessExpr) node);
                }
                break;
            case "InstanceOfExpr":
                rewriteChildren(node);
                rewriteInstanceOf((InstanceOfExpr) node);
                break;
            case "InlineCastExpr":
                processInlineCastExpr((InlineCastExpr) node);
                break;
            case "CastExpr":
                processCastExpr((CastExpr) node);
                break;
            case "AssignExpr":
                processAssignExpr((AssignExpr) node);
                break;
            case "ArrayAccessExpr":
                rewriteArrayAccessExpr((ArrayAccessExpr) node);
                break;
            case "RangeExpr":
                rewriteRangeExpr((org.mvel3.parser.ast.expr.RangeExpr) node);
                break;
            case "TupleExpr":
                rewriteTupleExpr((org.mvel3.parser.ast.expr.TupleExpr) node);
                break;
            case "TupleType":
                rewriteTupleType((org.mvel3.parser.ast.type.TupleType) node);
                break;
            case "FromEndExpr":
            case "EndPositionExpr":
                break;
            case "InfixOperatorExpr": {
                InfixOperatorExpr infixExpr = (InfixOperatorExpr) node;
                if ("in".equals(infixExpr.getOperator().getIdentifier()) && !infixExpr.isImperfect()
                        && infixExpr.getRight() instanceof org.mvel3.parser.ast.expr.RangeExpr) {
                    rewriteNode(infixExpr.getLeft());
                    rewriteInOperatorWithRange(infixExpr);
                    break;
                }
                rewriteNode(infixExpr.getLeft());
                rewriteNode(infixExpr.getRight());
                infixExpr.getArguments().forEach(this::rewriteNode);
                rewriteInfixOperator(infixExpr);
                break;
            }
            case "BinaryExpr": {
                BinaryExpr binExpr = (BinaryExpr) node;
                if (binExpr.getOperator() == BinaryExpr.Operator.BINARY_OR) {
                    Expression enumSetExpr = tryRewriteEnumOrChain(binExpr);
                    if (enumSetExpr != null) {
                        binExpr.replace(enumSetExpr);
                        break;
                    }
                }

                rewriteNode(binExpr.getLeft());
                rewriteNode(binExpr.getRight());
                processBinaryExpr(binExpr);
                break;
            }
            case "ArrayCreationExpr":
                ArrayCreationExpr arrayCreationExpr = (ArrayCreationExpr) node;
                if (arrayCreationExpr.getInitializer().isPresent()) {
                    ArrayInitializerExpr initExpr = ((ArrayCreationExpr) node).getInitializer().get();
                    rewriteNode(initExpr);
                    ResolvedType resolvedType = arrayCreationExpr.getElementType().resolve();
                    rewriteArrayInitializer(resolvedType, initExpr);
                }
                break;
            case "MethodCallExpr":
                MethodCallExpr methodCall = (MethodCallExpr) node;

                MethodCallExpr methodCallExpr = (MethodCallExpr) node;
                // Only the methods of MvelIterable tell the types of the parameters of these lambdas.
                if (methodCall.getScope().isPresent() && !UNTYPED_METHODS.contains(methodCall.getNameAsString())
                    && !ADDING_METHODS.contains(methodCall.getNameAsString())) {
                    castToElements(methodCall.getScope().get());
                }
                boolean isBridged = withContextName == null && bridgeToMvelIterable(methodCall);
                methodCallExpr.getArguments().stream().forEach( a -> rewriteNode(a));

                if (methodCall.getScope().isEmpty() && (ownMethods.contains(methodCall.getNameAsString()) || hasUnknownMethods)) {
                    break; // of the class that the code is in
                }

                // This attempts to only rewrite methods that are not called against a variable
                if (!methodCallExpr.hasScope() && !methodCallExpr.getNameAsString().contains(".")) {
                    if (withContextName == null) {
                        methodCall = (MethodCallExpr) rewriteMethodToContextObject(methodCallExpr);
                    } else {
                        methodCall.setScope(new NameExpr(methodCallExpr.getTokenRange().get(),
                                                         new SimpleName(methodCallExpr.getTokenRange().get(),
                                                                        withContextName.getNameAsString())));
                    }
                }

                if (methodCall.getScope().isPresent()) {
                    Expression scope = methodCall.getScope().get();
                    if (withContextName != null &&
                        scope.isNameExpr() ) {

                        scope = rewriteNameToScope(new NameExpr(withContextName.getNameAsString()), withContextType,
                                                   scope.asNameExpr(), true);
                    } else if (!isBridged) {
                        rewriteNode(methodCall.getScope().get());
                        scope = methodCall.getScope().get();
                    }

                    if (ObjectArrayMethodRewriter.isObjectArrayStream(scope)
                            && ObjectArrayMethodRewriter.isRecognizedMethod(methodCall.getNameAsString())) {
                        ResolvedType chainScopeType = ObjectArrayMethodRewriter.resolveStreamRootArrayType(scope);
                        if (chainScopeType != null && chainScopeType.isArray()) {
                            Expression rewritten = ObjectArrayMethodRewriter.chainOnStream(
                                    methodCall, scope, chainScopeType.asArrayType().getComponentType());
                            methodCall.replace(rewritten);
                            break;
                        }
                    }

                    if (PrimitiveArrayMethodRewriter.isStreamExpression(scope)
                            && PrimitiveArrayMethodRewriter.isRecognizedMethod(methodCall.getNameAsString())) {
                        Expression rewritten = PrimitiveArrayMethodRewriter.chainOnStream(
                                methodCall, scope);
                        methodCall.replace(rewritten);
                        break;
                    }

                    try {
                        ResolvedType scopeType = scope.calculateResolvedType();

                        if (scopeType.isArray() && scopeType.asArrayType().getComponentType().isPrimitive()) {
                            Optional<Expression> rewritten = PrimitiveArrayMethodRewriter.tryRewrite(
                                    methodCall, scope, scopeType, context);
                            if (rewritten.isPresent()) {
                                methodCall.replace(rewritten.get());
                                break;
                            }
                        } else if (scopeType.isArray() && !scopeType.asArrayType().getComponentType().isPrimitive()) {
                            Optional<Expression> rewritten = ObjectArrayMethodRewriter.tryRewrite(
                                    methodCall, scope, scopeType, context);
                            if (rewritten.isPresent()) {
                                methodCall.replace(rewritten.get());
                                break;
                            }
                        }

                        if (languageFeatures.autoWrapPrimitiveWithMethod && scopeType.isPrimitive()) {
                            Expression staticDispatch = tryPrimitiveStaticDispatch(
                                    scopeType.asPrimitive(), methodCall, scope);
                            if (staticDispatch != null) {
                                methodCall.replace(staticDispatch);
                                break;
                            }
                            MethodCallExpr wrapperMethodCall = new MethodCallExpr(new NameExpr(scopeType.asPrimitive().getBoxTypeClass().getSimpleName()),
                                                                                  "valueOf");
                            methodCall.removeScope();
                            methodCall.setScope(wrapperMethodCall);

                            wrapperMethodCall.addArgument(scope);
                        }

                        if (shouldBridgeToMvelIterable(scopeType, methodCall.getNameAsString(), methodCall.getArguments().size())) {
                            setMvelIterableScope(methodCall, scope);
                        }
                    } catch (RuntimeException e) {
                        // FQCN scope, unresolvable method reference, or type inference failure — leave as-is for javac
                    }
                }

                if (methodCall.containsData(PowerExpressionConverter.IS_POWER)) {
                    refuse(OperandRules.powerProblem(operandClass(methodCall.getArgument(0)), operandClass(methodCall.getArgument(1))), methodCall);
                }
                if (methodCall.getNameAsString().equals("pow") && methodCall.getScope().filter(s -> s.toString().equals("Math")).isPresent()) {
                    for (Expression argument : new ArrayList<>(methodCall.getArguments())) {
                        ResolvedType type = typeOrNull(argument);
                        if (type != null && (isBigInteger(type) || type.describe().equals("java.math.BigDecimal"))) {
                            argument.replace(new MethodCallExpr(new EnclosedExpr(argument.clone()), "doubleValue"));
                        }
                    }
                }

                maybeCoerceArguments(methodCall);
                break;
            case "VariableDeclarationExpr":
                new ArrayList<>(((VariableDeclarationExpr) node).getVariables()).forEach(this::rewriteDeclarator);
                break;
            case "LambdaExpr": {
                com.github.javaparser.ast.expr.LambdaExpr lambdaExpr = (com.github.javaparser.ast.expr.LambdaExpr) node;
                inNewScope(() -> {
                    lambdaExpr.getParameters().forEach(param -> declaredVars.put(param.getNameAsString(), param.getType()));
                    rewriteChildren(lambdaExpr);
                });
                break;
            }
            case "ExpressionStmt": {
                ExpressionStmt statement = (ExpressionStmt) node;
                if (statement.getExpression() instanceof SwitchExpr switchExpr && !hasValue(switchExpr, isResult(statement))) {
                    SwitchStmt switchStmt = new SwitchStmt(switchExpr.getSelector(), switchExpr.getEntries());
                    switchStmt.setTokenRange(switchExpr.getTokenRange().orElse(null));
                    statement.replace(switchStmt);
                    rewriteNode(switchStmt);
                    break;
                }
                rewriteChildren(node);
                break;
            }
            // The parser adds the body of these statements before their header, so rewriteChildren would come to the
            // body before it knows the variables of the header.
            case "ForStmt": {
                ForStmt forStmt = (ForStmt) node;
                inNewScope(() -> {
                    rewriteAll(forStmt.getInitialization());
                    forStmt.getCompare().ifPresent(this::rewriteNode);
                    rewriteAll(forStmt.getUpdate());
                    rewriteNode(forStmt.getBody());
                });
                break;
            }
            case "ForEachStmt": {
                ForEachStmt forEachStmt = (ForEachStmt) node;
                rewriteNode(forEachStmt.getIterable());
                castToElements(forEachStmt.getIterable());
                inNewScope(() -> {
                    rewriteNode(forEachStmt.getVariable());
                    rewriteNode(forEachStmt.getBody());
                });
                break;
            }
            case "TryStmt": {
                TryStmt tryStmt = (TryStmt) node;
                inNewScope(() -> {
                    rewriteAll(tryStmt.getResources());
                    rewriteNode(tryStmt.getTryBlock());
                });
                rewriteAll(tryStmt.getCatchClauses());
                tryStmt.getFinallyBlock().ifPresent(this::rewriteNode);
                break;
            }
            case "CatchClause": {
                CatchClause catchClause = (CatchClause) node;
                inNewScope(() -> {
                    declaredVars.put(catchClause.getParameter().getNameAsString(), catchClause.getParameter().getType());
                    rewriteNode(catchClause.getBody());
                });
                break;
            }
            case "ObjectCreationExpr": {
                ObjectCreationExpr creation = (ObjectCreationExpr) node;
                creation.getScope().ifPresent(this::rewriteNode);
                rewriteAll(creation.getArguments());
                creation.getAnonymousClassBody().ifPresent(body -> rewriteClassBody(body, new NodeList<>(), List.of(creation.getType()), new NodeList<>()));
                break;
            }
            case "ClassOrInterfaceDeclaration": {
                ClassOrInterfaceDeclaration type = (ClassOrInterfaceDeclaration) node;
                List<ClassOrInterfaceType> parents = new ArrayList<>(type.getExtendedTypes());
                parents.addAll(type.getImplementedTypes());
                rewriteClassBody(type.getMembers(), new NodeList<>(), parents, new NodeList<>());
                break;
            }
            case "RecordDeclaration": {
                RecordDeclaration type = (RecordDeclaration) node;
                rewriteClassBody(type.getMembers(), type.getParameters(), type.getImplementedTypes(), new NodeList<>());
                break;
            }
            case "EnumDeclaration": {
                EnumDeclaration type = (EnumDeclaration) node;
                rewriteClassBody(type.getMembers(), new NodeList<>(), type.getImplementedTypes(), type.getEntries());
                break;
            }
            case "BlockStmt":
            case "SwitchStmt":
            case "SwitchExpr":
                Node scope = node;
                inNewScope(() -> rewriteChildren(scope));
                break;
            case "TypePatternExpr": {
                TypePatternExpr pattern = (TypePatternExpr) node;
                declaredVars.put(pattern.getNameAsString(), pattern.getType());
                break;
            }
            case "ThrowStmt":
                rewriteChildren(node);
                rewriteThrow((com.github.javaparser.ast.stmt.ThrowStmt) node);
                break;
            default:
                rewriteChildren(node);
                break;
        }

        } catch (com.github.javaparser.resolution.UnsolvedSymbolException e) {
            // FQCN (e.g. java.lang.Math.abs) — leave as-is for javac
        } catch (IllegalStateException e) {
            if (e.getMessage() == null || !e.getMessage().startsWith("Equivalent types")) {
                throw e;
            }
            // JavaParser type solver bug: Map.of() with parameterized EnumSet keys triggers
            // "Equivalent types" ISE during type inference. The generated Java is correct.
        }

    }

    /** Converts the numbers in <code>{1, 2L}</code> to the type of the elements. */
    private void rewriteArrayInitializer(ArrayType type, ArrayInitializerExpr initializer) {
        try {
            rewriteArrayInitializer(type.getElementType().resolve(), initializer);
        } catch (UnsupportedOperationException | com.github.javaparser.resolution.UnsolvedSymbolException e) {
            // a type that is only known later: left as it is for javac
        }
    }

    private void rewriteDeclarator(VariableDeclarator declr) {
        declare(declr.getNameAsString(), declr.getType());
        rewriteNode(declr.getType());

        if (declr.getInitializer().isPresent()) {
            Expression initializer = declr.getInitializer().get();
            Type declaredType = declr.getType();

            if (declaredType.isArrayType() && initializer instanceof ListCreationLiteralExpression listLiteral) {
                ArrayType arrType = declaredType.asArrayType();
                if (arrType.getComponentType() instanceof VarType) {
                    Type inferred = inferElementType(listLiteral);
                    arrType = new ArrayType(inferred);
                    declr.setType(arrType);
                }
                convertListLiteralToArray(declr, arrType, listLiteral);
            } else if (declaredType.isClassOrInterfaceType()
                    && "MvelIterable".equals(declaredType.asClassOrInterfaceType().getNameAsString())) {
                convertToMvelIterable(declr, declaredType.asClassOrInterfaceType(), initializer);
            } else if (declaredType.isClassOrInterfaceType()
                    && initializer instanceof MapCreationLiteralExpression
                    && MAP_TYPES.containsKey(declaredType.asClassOrInterfaceType().getNameAsString())) {
                rewriteNode(initializer);
                String mapClass = MAP_TYPES.get(declaredType.asClassOrInterfaceType().getNameAsString());
                declr.setInitializer(new ObjectCreationExpr(null,
                        new ClassOrInterfaceType(null, mapClass).setDiamondOperator(),
                        NodeList.nodeList(declr.getInitializer().get())));
            } else if (declaredType.isClassOrInterfaceType()
                    && initializer instanceof ListCreationLiteralExpression listLiteral
                    && isCollectionTargetType(declaredType.asClassOrInterfaceType())) {
                convertListLiteralToCollection(declr, declaredType.asClassOrInterfaceType(), listLiteral);
            } else {
                rewriteNode(initializer);
                if (declaredType.isVarType()) {
                    rememberElements(declr.getNameAsString(), declaredType, declr.getInitializer().get());
                }
                if (declaredType.isArrayType() && declr.getInitializer().get() instanceof ArrayInitializerExpr elements) {
                    rewriteArrayInitializer(declaredType.asArrayType(), elements);
                }
            }

            initializer = declr.getInitializer().get(); // get again, incase it was written

            Type type = declr.getType();
            if (initializer instanceof MethodCallExpr mce
                    && mce.getNameAsString().equals("of")
                    && type.isClassOrInterfaceType()) {
                ClassOrInterfaceType cit = type.asClassOrInterfaceType();
                String typeName = cit.getNameAsString();
                if (typeName.matches("Tuple[2-8]") && cit.getTypeArguments().isPresent()) {
                    StringBuilder key = new StringBuilder("(");
                    NodeList<Type> typeArgs = cit.getTypeArguments().get();
                    for (int i = 0; i < typeArgs.size(); i++) {
                        if (i > 0) key.append(", ");
                        key.append(typeArgs.get(i).asString());
                    }
                    key.append(")");
                    int arity = Integer.parseInt(typeName.substring(5));
                    if (mce.getArguments().size() > arity) {
                        mce.getArguments().set(arity, new StringLiteralExpr(key.toString()));
                    } else {
                        mce.addArgument(new StringLiteralExpr(key.toString()));
                    }
                }
            }

            // Don't coerce 'var' types, as they will be assigned to what ever the return type is
            if (!(initializer instanceof TextBlockLiteralExpr) &&
                !(type.isClassOrInterfaceType() && type.asClassOrInterfaceType().getNameAsString().equals("var"))) {
                try {
                    ResolvedType initType = initializer.calculateResolvedType();
                    ResolvedType targetType = declr.getType().resolve();
                    Expression   result     = coercer.convertNumber(initType, initializer, targetType);
                    if (result == null) {
                        result = coercer.coerce(initType, initializer, targetType);
                    }
                    if (result != null) {
                        declr.setInitializer(result);
                    }
                } catch (UnsupportedOperationException | IllegalStateException | com.github.javaparser.resolution.MethodAmbiguityException
                         | com.github.javaparser.resolution.logic.ConflictingGenericTypesException e) {
                    // unresolvable method reference, ambiguous generated stream call, a lambda that returns something else
                    // than declared or a switch without a value — leave as-is for javac, which reports what is wrong
                }
            }
        }
    }

    private boolean tryShadowAccess(HashTagExpr hashTag, String tag, Node node) {
        Expression inner         = hashTag.getExpression();
        Expression receiverExpr  = null;
        String     propertyName  = null;
        Class<?>   receiverClass = null;

        if (inner instanceof FieldAccessExpr) {
            FieldAccessExpr fa = (FieldAccessExpr) inner;
            receiverExpr = fa.getScope();
            propertyName = fa.getNameAsString();
            try {
                ResolvedType receiverType = receiverExpr.calculateResolvedType();
                if (receiverType.isReferenceType()) {
                    String qname = receiverType.asReferenceType().getQualifiedName();
                    receiverClass = resolveClassByName(qname);
                }
            } catch (Exception e) {
                return false;
            }
        } else if (inner instanceof NameExpr) {
            propertyName = ((NameExpr) inner).getNameAsString();
            if (contextObjectType != null) {
                receiverExpr  = new NameExpr(context.getEvaluatorInfo().contextDeclaration().name());
                receiverClass = context.getEvaluatorInfo().contextDeclaration().type().getClazz();
            }
        }

        if (receiverExpr == null || propertyName == null || receiverClass == null) {return false;}

        org.mvel3.shadow.ShadowSchema schema = null;
        if (context.getShadowRegistry() != null) {
            schema = context.getShadowRegistry().schemaFor(receiverClass);
        }
        if (schema == null && receiverClass.isAnnotationPresent(org.mvel3.shadow.Imperfect.class)) {
            schema = org.mvel3.shadow.ShadowSchema.fromClass(receiverClass);
        }

        if (schema == null || !schema.hasDimension(tag)) {return false;}
        if (!schema.hasProperty(propertyName)) {return false;}

        int      dimIdx  = schema.dimensionIndex(tag);
        int      propIdx = schema.propertyIndex(propertyName);
        Class<?> dimType = schema.dimensionType(dimIdx);

        context.recordShadowFingerprint(receiverClass.getName(), schema.fingerprint());
        context.getUnit().addImport(dimType.getCanonicalName());

        boolean isShadowed = org.mvel3.shadow.Shadowed.class.isAssignableFrom(receiverClass);

        if (!isShadowed && context.getShadowRegistry() == null) {
            throw new IllegalStateException(
                    "Shadow access on " + receiverClass.getSimpleName() + "." + propertyName + "#" + tag +
                    " requires either 'implements Shadowed' on " + receiverClass.getSimpleName() +
                    " or a ShadowRegistry via .shadowRegistry()");
        }

        Expression shadowExpr;
        if (isShadowed) {
            shadowExpr = new MethodCallExpr(receiverExpr.clone(), "shadow");
        } else {
            context.getUnit().addImport(org.mvel3.shadow.ShadowRegistry.class.getCanonicalName());
            shadowExpr = new MethodCallExpr(new NameExpr("__shadowRegistry"), "get",
                                            NodeList.nodeList(receiverExpr.clone()));
        }

        NodeList<Expression> dimPropArgs = NodeList.nodeList(
                new IntegerLiteralExpr(String.valueOf(dimIdx)),
                new IntegerLiteralExpr(String.valueOf(propIdx)));

        boolean isScalar = schema.isScalar(dimIdx);
        org.mvel3.util.ScalarTypeInfo scalarInfo = isScalar ? schema.scalarInfo(dimIdx) : null;

        if (isScalar && scalarInfo.lane() == org.mvel3.util.ScalarTypeInfo.PrimitiveLane.DOUBLE) {
            java.util.Optional<com.github.javaparser.ast.Node> parentOpt = node.getParentNode();
            if (parentOpt.isPresent() && parentOpt.get() instanceof BinaryExpr parentBinary) {
                BinaryExpr.Operator parentOp = parentBinary.getOperator();
                boolean isComparison = parentOp == BinaryExpr.Operator.LESS
                        || parentOp == BinaryExpr.Operator.GREATER
                        || parentOp == BinaryExpr.Operator.LESS_EQUALS
                        || parentOp == BinaryExpr.Operator.GREATER_EQUALS
                        || parentOp == BinaryExpr.Operator.EQUALS
                        || parentOp == BinaryExpr.Operator.NOT_EQUALS;

                if (isComparison && parentBinary.getLeft() == node) {
                    rewriteNode(parentBinary.getRight());
                    boolean rhsIsNumeric = false;
                    try {
                        ResolvedType rhsType = parentBinary.getRight().calculateResolvedType();
                        String rhsDesc = rhsType.describe();
                        rhsIsNumeric = rhsType.isPrimitive() || java.util.Set.of("java.lang.Double", "java.lang.Float", "java.lang.Integer", "java.lang.Long", "java.lang.Short", "java.lang.Byte").contains(rhsDesc);
                    } catch (Exception ignored) {}
                    if (rhsIsNumeric) {
                        NodeList<Expression> isSetArgs = NodeList.nodeList(new IntegerLiteralExpr(String.valueOf(dimIdx)), new IntegerLiteralExpr(String.valueOf(propIdx)));
                        NodeList<Expression> getScalarArgs = NodeList.nodeList(new IntegerLiteralExpr(String.valueOf(dimIdx)), new IntegerLiteralExpr(String.valueOf(propIdx)));
                        MethodCallExpr isSetCall = new MethodCallExpr(shadowExpr.clone(), "isSet", isSetArgs);
                        MethodCallExpr getScalarCall = new MethodCallExpr(shadowExpr.clone(), "getScalarDouble", getScalarArgs);
                        BinaryExpr scalarComparison = new BinaryExpr(getScalarCall, parentBinary.getRight().clone(), parentOp);
                        BinaryExpr guarded = new BinaryExpr(isSetCall, new EnclosedExpr(scalarComparison), BinaryExpr.Operator.AND);
                        parentBinary.replace(new EnclosedExpr(guarded));
                        return true;
                    }
                }
            }
        }

        MethodCallExpr shadowGet = new MethodCallExpr(shadowExpr, "get", dimPropArgs);
        CastExpr cast = new CastExpr(
                new ClassOrInterfaceType(null, dimType.getSimpleName()), shadowGet);
        EnclosedExpr enclosed = new EnclosedExpr(cast);
        node.replace(enclosed);
        return true;
    }

    private Class<?> resolveClassByName(String qualifiedName) {
        ClassLoader cl = context.getEvaluatorInfo().classLoader();
        try {
            return Class.forName(qualifiedName, false, cl);
        } catch (ClassNotFoundException e) {
            int lastDot = qualifiedName.lastIndexOf('.');
            while (lastDot > 0) {
                String attempt = qualifiedName.substring(0, lastDot) + "$" + qualifiedName.substring(lastDot + 1);
                try {
                    return Class.forName(attempt, false, cl);
                } catch (ClassNotFoundException ignored) {
                    lastDot = qualifiedName.lastIndexOf('.', lastDot - 1);
                }
            }
            return null;
        }
    }


    private void rewriteArrayInitializer(ResolvedType elementType, ArrayInitializerExpr initExpr) {
        for (int i = 0; i < initExpr.getValues().size(); i++) {
            Expression expr = initExpr.getValues().get(i);
            if (expr.isArrayInitializerExpr()) {
                // it's nested array
                rewriteArrayInitializer(elementType, expr.asArrayInitializerExpr());
            } else {
                ResolvedType exprType = expr.calculateResolvedType();
                Expression coerced = coercer.convertNumber(exprType, expr, elementType);
                if (coerced != null) {
                    initExpr.getValues().set(i, coerced);
                } else if (!isAssignableBy(elementType, exprType)) {
                    coerced = coercer.coerce(exprType, expr, elementType);
                    if ( coerced != null) {
                        initExpr.getValues().set(i, coerced);
                    } else {
                        throw new RuntimeException("Cannot be cast or coerced: " + expr);
                    }
                }

            }
        }
    }


    private void convertListLiteralToArray(VariableDeclarator declr, ArrayType arrayType, ListCreationLiteralExpression listExpr) {
        declr.setInitializer(buildArrayCreationFromLiteral(arrayType, listExpr));
    }


    private ArrayCreationExpr buildArrayCreationFromLiteral(ArrayType arrayType, ListCreationLiteralExpression listExpr) {
        Type                 elementType = arrayType.getComponentType();
        NodeList<Expression> elements    = listExpr.getExpressions();

        NodeList<Expression> values = new NodeList<>();
        for (Expression expr : elements) {
            if (expr instanceof ListCreationLiteralExpressionElement elem) {
                Expression value = elem.getValue();
                if (value instanceof ListCreationLiteralExpression innerList && elementType.isArrayType()) {
                    values.add(buildArrayCreationFromLiteral(elementType.asArrayType(), innerList));
                } else {
                    rewriteNode(value);
                    values.add(value);
                }
            } else {
                rewriteNode(expr);
                values.add(expr);
            }
        }

        ArrayInitializerExpr initExpr = new ArrayInitializerExpr(values);
        return new ArrayCreationExpr(elementType, new NodeList<>(new com.github.javaparser.ast.ArrayCreationLevel()), initExpr);
    }

    /** The classes for map literals that are declared as something other than Map. */
    private static final Map<String, String> MAP_TYPES = Map.of(
            "HashMap", "java.util.HashMap", "LinkedHashMap", "java.util.LinkedHashMap",
            "TreeMap", "java.util.TreeMap", "SortedMap", "java.util.TreeMap", "NavigableMap", "java.util.TreeMap");

    private static final Map<String, String> COLLECTION_TYPE_MAP =

            Map.ofEntries(
                    Map.entry("List", "org.mvel3.units.ReifiableArrayList"),
                    Map.entry("ArrayList", "org.mvel3.units.ReifiableArrayList"),
                    Map.entry("LinkedList", "org.mvel3.units.ReifiableLinkedList"),
                    Map.entry("Set", "org.mvel3.units.ReifiableHashSet"),
                    Map.entry("HashSet", "org.mvel3.units.ReifiableHashSet"),
                    Map.entry("SortedSet", "org.mvel3.units.ReifiableTreeSet"),
                    Map.entry("NavigableSet", "org.mvel3.units.ReifiableTreeSet"),
                    Map.entry("TreeSet", "org.mvel3.units.ReifiableTreeSet"),
                    Map.entry("Queue", "java.util.ArrayDeque"),
                    Map.entry("Deque", "java.util.ArrayDeque"),
                    Map.entry("Collection", "org.mvel3.units.ReifiableArrayList"),
                    Map.entry("Iterable", "org.mvel3.units.ReifiableArrayList")
                         );

    private static boolean isCollectionTargetType(ClassOrInterfaceType cit) {
        return COLLECTION_TYPE_MAP.containsKey(cit.getNameAsString());
    }

    private static final Set<String> MVEL_ITERABLE_METHODS = Set.of(
            "filter", "map", "flatMap",
            "take", "drop", "takeWhile", "dropWhile",
            "distinct", "peek",
            "toList", "toSet",
            "findFirst", "findLast",
            "count",
            "any", "all", "none",
            "reduce", "fold",
            "memoize"
                                                                   );

    /** On the type of a variable: what the list literal that it was declared with holds, as in <code>var q = [1, 2]</code>. */
    private static final DataKey<Type> ELEMENTS = new DataKey<>() { };

    /** The methods that need no types, as they take any object or return nothing from the list. */
    private static final Set<String> UNTYPED_METHODS = Set.of("size", "isEmpty", "clear", "contains", "containsAll", "indexOf",
            "lastIndexOf", "equals", "hashCode", "toString", "remove", "removeAll", "retainAll");

    private static final Set<String> ADDING_METHODS = Set.of("add", "addAll", "addFirst", "addLast", "set", "replaceAll");

    /**
     * Remembers the type of the elements of <code>var q = [1, 2]</code>. The variable itself is a raw list, to which
     * anything can be added. If the code does add something else, the type is not known.
     */
    private void rememberElements(String name, Type variableType, Expression list) {
        if (!(list instanceof ObjectCreationExpr creation) || !list.containsData(LIST_LITERAL)) {return;}
        Type elements = elementTypeOf(creation.getArgument(0).asMethodCallExpr().getArguments());
        if (elements == null) {return;}
        Node code = list;
        while (code.getParentNode().isPresent() && !(code instanceof com.github.javaparser.ast.body.MethodDeclaration)) {
            code = code.getParentNode().get();
        }
        boolean isChanged = code.findFirst(MethodCallExpr.class, call -> isName(call.getScope().orElse(null), name)
                                    && ADDING_METHODS.contains(call.getNameAsString())
                                    && !(call.getNameAsString().matches("add|set") && isOf(call.getArguments().getLast().orElse(null), elements)))
                                .isPresent()
                            || code.findFirst(AssignExpr.class, assign -> assign.getTarget() != list && assign.getValue() != list
                                    && (isName(assign.getTarget(), name) || assign.getTarget() instanceof ArrayAccessExpr element
                                        && isName(element.getName(), name) && !isOf(assign.getValue(), elements)))
                                   .isPresent();
        if (!isChanged) {variableType.setData(ELEMENTS, elements);}
    }

    private static boolean isName(Expression expr, String name) {
        return expr instanceof NameExpr nameExpr && nameExpr.getNameAsString().equals(name);
    }

    private static boolean isOf(Expression value, Type type) {
        Type found = value == null ? null : elementTypeOf(List.of(value)); // a NodeList would take it out of its place
        return found != null && (found.equals(type) || type.asString().equals("Number") && isNumberName(found.asString()));
    }

    private static boolean isNumberName(String name) {
        return name.matches("Integer|Long|Double|Float|Short|Byte|Number|java\\.math\\.Big(Decimal|Integer)");
    }

    /** The type that all the elements have, <code>Number</code> for different numbers, or null if it is not known. */
    private static Type elementTypeOf(List<Expression> elements) {
        Set<String> names = new java.util.LinkedHashSet<>();
        for (Expression element : elements) {
            ResolvedType type = typeOrNull(element);
            if (type == null || !type.isPrimitive() && !type.isReferenceType()
                || type.isReferenceType() && !type.asReferenceType().typeParametersValues().isEmpty()) {
                return null;
            }
            String name = type.isPrimitive() ? type.asPrimitive().getBoxTypeQName() : type.describe();
            names.add(name.startsWith("java.lang.") ? name.substring("java.lang.".length()) : name);
        }
        if (names.size() == 1) {
            String name = names.iterator().next();
            return name.equals("Object") ? null : new ClassOrInterfaceType(null, name);
        }
        if (names.isEmpty()) {return null;}
        return names.stream().allMatch(MVELToJavaRewriter::isNumberName) ? new ClassOrInterfaceType(null, "Number")
               : names.stream().allMatch(name -> isNumberName(name) || name.matches("String|Boolean|Character")) ? new ClassOrInterfaceType(null, "Object")
               : null;
    }

    /** Casts the name of a variable with a list literal to a list with the type of the elements. */
    private void castToElements(Expression list) {
        Type type     = list instanceof NameExpr name ? declaredVars.get(name.getNameAsString()) : null;
        Type elements = type != null && type.containsData(ELEMENTS) ? type.getData(ELEMENTS) : null;
        if (elements != null) {
            ClassOrInterfaceType listType = new ClassOrInterfaceType(null, new SimpleName("java.util.ArrayList"), NodeList.nodeList(elements.clone()));
            Node parent = list.getParentNode().orElseThrow();
            EnclosedExpr cast = new EnclosedExpr();
            parent.replace(list, cast);
            cast.setInner(new CastExpr(listType, list));
        }
    }

    /**
     * Gives the methods of MvelIterable to any other collection: <code>people.map(...)</code> becomes
     * <code>MvelIterable.from(people).map(...)</code>.
     *
     * @return whether that has been done, in which case the scope is rewritten already
     */
    private boolean bridgeToMvelIterable(MethodCallExpr methodCall) {
        Expression scope = methodCall.getScope().orElse(null);
        if (scope == null || !MVEL_ITERABLE_METHODS.contains(methodCall.getNameAsString())
            || methodCall.getArguments().stream().noneMatch(Expression::isLambdaExpr)) {
            return false;
        }
        ResolvedType type = scope instanceof ListCreationLiteralExpression ? listType : typeOrNull(scope);
        if (type == null && scope instanceof MethodCallExpr before && MVEL_ITERABLE_METHODS.contains(before.getNameAsString())) {
            rewriteNode(scope); // people.filter(...) has a type only once it is bridged itself
            scope = methodCall.getScope().get();
            type  = typeOrNull(scope);
            if (type != null && shouldBridgeToMvelIterable(type, methodCall.getNameAsString(), methodCall.getArguments().size())) {
                setMvelIterableScope(methodCall, scope);
            }
            return true;
        }
        if (type == null || !shouldBridgeToMvelIterable(type, methodCall.getNameAsString(), methodCall.getArguments().size())) {
            return false;
        }
        boolean isLiteral = scope instanceof ListCreationLiteralExpression;
        rewriteNode(scope);
        scope = methodCall.getScope().get();
        if (isLiteral && scope instanceof ObjectCreationExpr list && list.getArguments().size() == 1) {
            scope = list.getArgument(0); // Arrays.asList(...), which has the type of the elements
            Type elements = elementTypeOf(scope.asMethodCallExpr().getArguments());
            if (elements != null) {
                scope.asMethodCallExpr().setTypeArguments(elements);
            }
        }
        setMvelIterableScope(methodCall, scope);
        return true;
    }

    private void setMvelIterableScope(MethodCallExpr methodCall, Expression iterable) {
        context.getUnit().addImport("org.mvel3.collections.MvelIterable");
        MethodCallExpr fromCall = new MethodCallExpr(new NameExpr("MvelIterable"), "from");
        methodCall.setScope(fromCall);
        fromCall.addArgument(iterable);
    }

    private boolean shouldBridgeToMvelIterable(ResolvedType scopeType, String methodName, int argumentCount) {
        if (!scopeType.isReferenceType() || !MVEL_ITERABLE_METHODS.contains(methodName)) {
            return false;
        }
        try {
            Class<?> scopeClass = Class.forName(
                    scopeType.asReferenceType().getQualifiedName(), false,
                    context.getEvaluatorInfo().classLoader());
            return Iterable.class.isAssignableFrom(scopeClass)
                   && !org.mvel3.collections.MvelIterable.class.isAssignableFrom(scopeClass)
                   && !hasOwnMethod(scopeClass, methodName, argumentCount);
        } catch (ClassNotFoundException e) {
            return false;
        }
    }


    /** The type's own method comes first, such as Queue.peek() before MvelIterable.peek(Consumer). */
    private static boolean hasOwnMethod(Class<?> type, String name, int argumentCount) {
        for (java.lang.reflect.Method method : type.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == argumentCount) {
                return true;
            }
        }
        return false;
    }

    private void convertListLiteralToCollection(VariableDeclarator declr, ClassOrInterfaceType targetType, ListCreationLiteralExpression listExpr) {
        declr.setInitializer(buildCollectionFromLiteral(targetType, listExpr));
        String implClass = COLLECTION_TYPE_MAP.get(targetType.getNameAsString());
        if (implClass.startsWith("org.mvel3.units.Reifiable")) {
            ClassOrInterfaceType reifiableType = new ClassOrInterfaceType(null, implClass);
            targetType.getTypeArguments().ifPresent(reifiableType::setTypeArguments);
            declr.setType(reifiableType);
        }
    }


    private Expression buildCollectionFromLiteral(ClassOrInterfaceType targetType, ListCreationLiteralExpression listExpr) {
        String               implClass = COLLECTION_TYPE_MAP.get(targetType.getNameAsString());
        NodeList<Expression> elements  = listExpr.getExpressions();

        NodeList<Expression> actualValues = new NodeList<>();
        for (Expression expr : elements) {
            if (expr instanceof ListCreationLiteralExpressionElement elem) {
                rewriteNode(elem.getValue());
                actualValues.add(elem.getValue());
            } else {
                rewriteNode(expr);
                actualValues.add(expr);
            }
        }

        MethodCallExpr asList = new MethodCallExpr(
                listExpr.getTokenRange().orElse(null),
                new FieldAccessExpr(
                        new FieldAccessExpr(new NameExpr("java"), "util"),
                        "Arrays"
                ),
                null,
                new SimpleName("asList"),
                actualValues
        );

        boolean isReifiable = implClass.startsWith("org.mvel3.units.Reifiable");
        if (isReifiable) {
            String               signatureKey = buildSignatureKey(targetType);
            NodeList<Expression> ctorArgs     = new NodeList<>();
            ctorArgs.add(new StringLiteralExpr(signatureKey));
            ctorArgs.add(asList);
            return new ObjectCreationExpr(
                    null,
                    new ClassOrInterfaceType(null, implClass),
                    ctorArgs
            );
        } else {
            return new ObjectCreationExpr(
                    null,
                    new ClassOrInterfaceType(null, implClass),
                    NodeList.nodeList(asList)
            );
        }
    }

    private static String buildSignatureKey(ClassOrInterfaceType targetType) {
        StringBuilder key = new StringBuilder(targetType.getNameAsString());
        if (targetType.getTypeArguments().isPresent()) {
            NodeList<Type> typeArgs = targetType.getTypeArguments().get();
            key.append("<");
            for (int i = 0; i < typeArgs.size(); i++) {
                if (i > 0) {key.append(", ");}
                key.append(typeArgs.get(i).asString());
            }
            key.append(">");
        }
        return key.toString();
    }

    private void convertToMvelIterable(VariableDeclarator declr, ClassOrInterfaceType cit, Expression initializer) {
        boolean nonEmpty = cit.getAnnotations().stream()
                .anyMatch(a -> a.getNameAsString().equals("NonEmptyConstraint"));
        cit.getAnnotations().removeIf(a -> a.getNameAsString().equals("NonEmptyConstraint"));

        if (initializer instanceof ListCreationLiteralExpression listLiteral) {
            NodeList<Expression> values = extractListLiteralValues(listLiteral);
            setMvelIterableFactory(declr, values);
        } else if (initializer instanceof ArrayInitializerExpr arrayInit) {
            NodeList<Expression> values = new NodeList<>();
            for (Expression expr : arrayInit.getValues()) {
                rewriteNode(expr);
                values.add(expr);
            }
            setMvelIterableFactory(declr, values);
        } else {
            rewriteNode(initializer);
        }

        if (nonEmpty) {
            wrapWithNonEmptyGuard(declr, cit);
        }
    }

    private NodeList<Expression> extractListLiteralValues(ListCreationLiteralExpression listExpr) {
        NodeList<Expression> values = new NodeList<>();
        for (Expression expr : listExpr.getExpressions()) {
            if (expr instanceof ListCreationLiteralExpressionElement elem) {
                rewriteNode(elem.getValue());
                values.add(elem.getValue());
            } else {
                rewriteNode(expr);
                values.add(expr);
            }
        }
        return values;
    }

    private void setMvelIterableFactory(VariableDeclarator declr, NodeList<Expression> values) {
        if (values.isEmpty()) {
            declr.setInitializer(new MethodCallExpr(new NameExpr("MvelIterable"), "empty"));
        } else {
            declr.setInitializer(new MethodCallExpr(new NameExpr("MvelIterable"), "of", values));
        }
    }

    private void wrapWithNonEmptyGuard(VariableDeclarator declr, ClassOrInterfaceType cit) {
        Expression init = declr.getInitializer().orElseThrow();
        String elementTypeName = cit.getTypeArguments()
                .filter(ta -> !ta.isEmpty())
                .map(ta -> ta.get(0).asString())
                .orElse("?");
        int line = declr.getTokenRange().map(tr -> tr.getBegin().getRange().map(r -> r.begin.line).orElse(0)).orElse(0);
        int col = declr.getTokenRange().map(tr -> tr.getBegin().getRange().map(r -> r.begin.column).orElse(0)).orElse(0);
        MethodCallExpr guard = new MethodCallExpr(
                new NameExpr("MvelIterables"), "requireNonEmpty",
                NodeList.nodeList(init,
                        new StringLiteralExpr("{" + elementTypeName + "+}"),
                        new StringLiteralExpr(declr.getNameAsString()),
                        new IntegerLiteralExpr(String.valueOf(line)),
                        new IntegerLiteralExpr(String.valueOf(col))));
        declr.setInitializer(guard);
    }


    private Type inferElementType(ListCreationLiteralExpression listExpr) {
        NodeList<Expression> elements = listExpr.getExpressions();
        if (elements.isEmpty()) {
            return new ClassOrInterfaceType(null, "Object");
        }

        List<ResolvedType> resolvedTypes = new ArrayList<>();
        boolean            hasNull       = false;
        for (Expression expr : elements) {
            Expression value = expr instanceof ListCreationLiteralExpressionElement elem ? elem.getValue() : expr;
            try {
                resolvedTypes.add(value.calculateResolvedType());
            } catch (RuntimeException e) {
                return new ClassOrInterfaceType(null, "Object");
            }
        }

        for (ResolvedType rt : resolvedTypes) {
            if (!rt.isPrimitive()) {
                if (rt.isNull()) {
                    hasNull = true;
                }
            }
        }

        boolean allPrimitive = resolvedTypes.stream().allMatch(ResolvedType::isPrimitive);

        if (allPrimitive && !hasNull) {
            return primitiveCommonDenominator(resolvedTypes);
        }

        if (hasNull || resolvedTypes.stream().anyMatch(ResolvedType::isPrimitive)) {
            return new ClassOrInterfaceType(null, "Object");
        }

        // All reference types — find common supertype
        // Simple heuristic: if all same type, use it; otherwise Object
        String  firstName = resolvedTypes.get(0).describe();
        boolean allSame   = resolvedTypes.stream().allMatch(rt -> rt.describe().equals(firstName));
        if (allSame) {
            ResolvedType rt = resolvedTypes.get(0);
            String typeName = rt.describe();
            if (typeName.startsWith("java.lang.")) {
                typeName = typeName.substring("java.lang.".length());
            }
            return new ClassOrInterfaceType(null, typeName);
        }
        return new ClassOrInterfaceType(null, "Object");
    }

    private Type primitiveCommonDenominator(List<ResolvedType> types) {
        // JLS §5.1.2 widening order: byte → short → int → long → float → double
        //                              char → int
        // boolean does not widen — mixed with other primitives → box to Object
        int widest = -1; // 0=byte, 1=short, 2=char, 3=int, 4=long, 5=float, 6=double
        for (ResolvedType rt : types) {
            ResolvedPrimitiveType prim = rt.asPrimitive();
            int rank = switch (prim) {
                case BOOLEAN -> -1;
                case BYTE -> 0;
                case SHORT -> 1;
                case CHAR -> 2;
                case INT -> 3;
                case LONG -> 4;
                case FLOAT -> 5;
                case DOUBLE -> 6;
            };
            if (rank == -1) {
                return new ClassOrInterfaceType(null, "Object");
            }
            if (rank > widest) {
                widest = rank;
            } else if (widest <= 2 && rank <= 2 && widest != rank) {
                // char vs byte or char vs short → int
                widest = 3;
            }
        }
        PrimitiveType.Primitive prim = switch (widest) {
            case 0 -> PrimitiveType.Primitive.BYTE;
            case 1 -> PrimitiveType.Primitive.SHORT;
            case 2 -> PrimitiveType.Primitive.CHAR;
            case 3 -> PrimitiveType.Primitive.INT;
            case 4 -> PrimitiveType.Primitive.LONG;
            case 5 -> PrimitiveType.Primitive.FLOAT;
            case 6 -> PrimitiveType.Primitive.DOUBLE;
            default -> throw new IllegalStateException("Unexpected widening rank: " + widest);
        };
        return new PrimitiveType(prim);
    }


    private void maybeCoerceArguments(MethodCallExpr methodCall) {
        if (methodCall.getArguments().isEmpty()) {
            // no arguments to coerce
            return;
        }

        // Get the Method declaration and it's resolved types.
        // @TODO this currently does not work for method calls without scopes, i.e. member methods or static methods (mdp)
        ResolvedType                          scope         = null;
        ResolvedType                          resolvedScope = null;
        Collection<ResolvedMethodDeclaration> methods;
        if (methodCall.getScope().isPresent()) {
            try {
                scope         = context.getFacade().getType(methodCall.getScope().get());
                resolvedScope = methodCall.getScope().get().calculateResolvedType();
                methods       = scope.asReferenceType().getAllMethods();
            } catch (RuntimeException e) {
                return; // the solver does not know the type, as after a lambda with several returns: left to javac
            }
        } else {
            // static methods
            methods = (Collection<ResolvedMethodDeclaration>) context.getResolvedStaticMethods().get(methodCall.getNameAsString());
        }

        if (methods == null || methods.isEmpty()) {
            throw new RuntimeException("No method candidates were found for method call '" + methodCall.getNameAsString() + "'");
        }

        List<ResolvedType> argTypes = Arrays.asList(new ResolvedType[methodCall.getArguments().size()]);
        for (int i = 0; i < methodCall.getArguments().size(); i++) {
            Expression arg = methodCall.getArguments().get(i);
            if (arg instanceof MethodReferenceExpr) {
                argTypes.set(i, null);
            } else {
                try {
                    argTypes.set(i, arg.calculateResolvedType());
                } catch (Exception e) {
                    argTypes.set(i, null);
                }
            }
        }

        class Holder {
            private int coercionCount;
            ResolvedMethodDeclaration methodDeclr;

            List<Expression> newArgs;

            public Holder(ResolvedMethodDeclaration methodDeclr, List<Expression> newArgs, int coercionCount) {
                this.methodDeclr   = methodDeclr;
                this.newArgs       = newArgs;
                this.coercionCount = coercionCount;
            }
        }

        List<Holder> candidates = new ArrayList<>();

        // This will record all candidate methods that require one ore more coercions.
        // It will then select the candidate with the least number of coercions
        for (ResolvedMethodDeclaration methodDeclr : methods) {
            // Find the method with same name and number of arguments
            // Then find the first subset of those, that all arguments either match or
            // can be coerced

            boolean isVariadic     = false;
            int     declrParamSize = methodDeclr.getNumberOfParams();
            int     callArgSize    = methodCall.getArguments().size();
            if (declrParamSize > 0) {
                if (methodDeclr.getName().startsWith("process")) {
                    logger.debug("methodDeclr: {}", methodDeclr);
                }
                isVariadic     = methodDeclr.getLastParam().getType().isArray();
                declrParamSize = isVariadic ? methodDeclr.getNumberOfParams() - 1 : methodDeclr.getNumberOfParams();
            }

            if (((isVariadic && declrParamSize <= callArgSize) || declrParamSize == callArgSize) &&
                methodDeclr.getName().equals(methodCall.getNameAsString())) {
                // copy the list of original args, coerced ones will replace this.
                // only when we have a full match of args, will it replace the coerced ones in the methodCall
                List<Expression> newArgs = new ArrayList<>(methodCall.getArguments());

                int coercionCount = 0;
                // check each arg, see if not assignable, see it can coerce.
                for (int i = 0; i < declrParamSize; i++) {
                    coercionCount += matchCandidateParams(methodCall, methodDeclr, resolvedScope, i, i + 1, argTypes, newArgs);
                }
                if (isVariadic) {
                    // process the vararg
                    coercionCount += matchCandidateParams(methodCall, methodDeclr, resolvedScope, declrParamSize, callArgSize, argTypes, newArgs);
                }
                if (coercionCount > 0) {
                    candidates.add(new Holder(methodDeclr, newArgs, coercionCount));
                } else if (coercionCount == 0) {
                    // no coercions needed, this is the selected and no other candidates are irrrelevant, so clear and break
                    candidates.clear();
                    break;
                }
            }
        }

        // There are coercion candidates, find the best one and apply it's coercions
        if (!candidates.isEmpty()) {
            Holder bestMatch = candidates.get(0);
            for (Holder candidate : candidates) {
                if (candidate.coercionCount < bestMatch.coercionCount) {
                    bestMatch = candidate;
                }
            }

            // We have a matched method name and matched arguments, use this one.
            for (int j = 0; j < bestMatch.newArgs.size(); j++) {
                if (bestMatch.newArgs.get(j) != methodCall.getArgument(j)) {
                    // the arg was replaced via coercion, replace it in the actual methodCall
                    methodCall.setArgument(j, bestMatch.newArgs.get(j));
                }
            }
        }
    }


    private void maybeCoerceMapEnumKeys(MapCreationLiteralExpression mapExpr) {
        boolean hasEnumSetKey  = false;
        boolean hasBareEnumKey = false;
        for (Expression expr : mapExpr.getExpressions()) {
            if (expr instanceof MapCreationLiteralExpressionKeyValuePair entry) {
                Expression key = entry.getKey();
                if (key instanceof MethodCallExpr mce
                    && mce.getNameAsString().equals("of")
                    && mce.getScope().isPresent()
                    && mce.getScope().get().toString().equals("EnumSet")) {
                    hasEnumSetKey = true;
                } else {
                    try {
                        ResolvedType keyType = key.calculateResolvedType();
                        if (isEnum(keyType)) {
                            hasBareEnumKey = true;
                        }
                    } catch (Exception e) {
                        // unresolvable key — skip
                    }
                }
            }
        }
        if (!hasBareEnumKey) {
            return;
        }
        if (!hasEnumSetKey) {
            // No EnumSet sibling — check method parameter type as fallback
            Node parent = mapExpr.getParentNode().orElse(null);
            if (parent instanceof MethodCallExpr methodCall) {
                int argIndex = -1;
                for (int i = 0; i < methodCall.getArguments().size(); i++) {
                    if (methodCall.getArgument(i) == mapExpr) {
                        argIndex = i;
                        break;
                    }
                }
                if (argIndex >= 0) {
                    try {
                        ResolvedType scopeType = methodCall.getScope().isPresent()
                                                 ? context.getFacade().getType(methodCall.getScope().get()) : null;
                        if (scopeType != null) {
                            for (var m : scopeType.asReferenceType().getAllMethods()) {
                                if (m.getName().equals(methodCall.getNameAsString())
                                    && m.getNumberOfParams() == methodCall.getArguments().size()) {
                                    ResolvedType pType = m.getParam(argIndex).getType();
                                    if (pType.isReferenceType()
                                        && pType.asReferenceType().getQualifiedName().equals("java.util.Map")) {
                                        List<ResolvedType> typeArgs = pType.asReferenceType().typeParametersValues();
                                        if (typeArgs.size() >= 1 && typeArgs.get(0).isReferenceType()
                                            && typeArgs.get(0).asReferenceType().getQualifiedName().equals("java.util.EnumSet")) {
                                            hasEnumSetKey = true;
                                            break;
                                        }
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        // can't resolve — skip
                    }
                }
            }
            if (!hasEnumSetKey) {
                return;
            }
        }
        for (Expression expr : mapExpr.getExpressions()) {
            if (expr instanceof MapCreationLiteralExpressionKeyValuePair entry) {
                Expression key = entry.getKey();
                try {
                    ResolvedType keyType = key.calculateResolvedType();
                    if (isEnum(keyType)) {
                        MethodCallExpr enumSetOf = new MethodCallExpr(
                                new NameExpr("EnumSet"), "of", new NodeList<>(key.clone()));
                        entry.setKey(enumSetOf);
                    }
                } catch (Exception e) {
                    // unresolvable — skip
                }
            }
        }
    }

    private Expression tryPrimitiveStaticDispatch(ResolvedPrimitiveType primitiveType,
                                                  MethodCallExpr methodCall,
                                                  Expression scope) {
        Class<?> wrapperClass = primitiveType.getBoxTypeClass();
        String   methodName   = methodCall.getNameAsString();
        String   staticName   = methodName.equals("compareTo") ? "compare" : methodName;

        ResolvedReferenceTypeDeclaration wrapperDecl;
        try {
            ResolvedType wrapperType = context.getFacade().getSymbolSolver()
                                              .classToResolvedType(wrapperClass);
            wrapperDecl = wrapperType.asReferenceType().getTypeDeclaration().get();
        } catch (Exception e) {
            return null;
        }

        for (MethodUsage candidate : wrapperDecl.getAllMethods()) {
            if (!candidate.getName().equals(staticName)) {continue;}
            if (!candidate.getDeclaration().isStatic()) {continue;}
            if (candidate.getNoParams() != methodCall.getArguments().size() + 1) {continue;}

            ResolvedType firstParam = candidate.getParamType(0);
            if (firstParam.isPrimitive() && firstParam.asPrimitive() == primitiveType) {
                NodeList<Expression> args = new NodeList<>();
                args.add(scope.clone());
                methodCall.getArguments().forEach(a -> args.add(a.clone()));
                return new MethodCallExpr(
                        new NameExpr(wrapperClass.getSimpleName()), staticName, args);
            }
        }
        return null;
    }


    private int matchCandidateParams(MethodCallExpr methodCall, ResolvedMethodDeclaration methodDeclr, ResolvedType resolvedScope, int startIndex, int endIndex, List<ResolvedType> argTypes, List<Expression> newArgs) {
        ResolvedType paramType = methodDeclr.getParam(startIndex).getType();

        if (startIndex == methodDeclr.getNumberOfParams() - 1 && paramType.isArray()) {
            // if vararg then unwrap to the component type
            paramType = paramType.asArrayType().getComponentType();
        }


        if (paramType.isTypeVariable()) {
            paramType = getActualResolvedTypeForTypeParameter(paramType, resolvedScope);
        }

        int coercionCount = 0;
        for (int i = startIndex; i < endIndex; i++) {
            if (argTypes.get(i) == null) {
                continue;
            }
            if (!isAssignableBy(paramType, argTypes.get(i))) {
                // else try coercion
                Expression result = coercer.coerce(argTypes.get(i), methodCall.getArguments().get(i), paramType);
                if (result == null) {
                    // cannot be assiged and also cannot be coerced, so the method does not match.
                    return -1;
                }
                coercionCount++;
                newArgs.set(i, result);
            }
        }
        return coercionCount;
    }

    private static ResolvedType getActualResolvedTypeForTypeParameter(ResolvedType paramType, ResolvedType resolvedScope) {
        if (!paramType.isTypeVariable()) {
            throw new RuntimeException("Check paramType isTypeVariable before calling this method");
        }
        ResolvedTypeVariable typeVariable = paramType.asTypeVariable();
        String typeName = typeVariable.asTypeParameter().getName();
        for ( Pair<ResolvedTypeParameterDeclaration, ResolvedType> pair : resolvedScope.asReferenceType().getTypeParametersMap() ) {
            if (typeName.equals(pair.a.asTypeParameter().getName())) {
                paramType = pair.b;
                break;
            }
        }
        return paramType;
    }

    private Expression processInlineCastExpr(InlineCastExpr node) {
        Expression expr;

        if (node.getExpression() instanceof ListCreationLiteralExpression listLiteral) {
            Type castType = node.getType();
            if (castType.isArrayType()) {
                ArrayCreationExpr arrayExpr = buildArrayCreationFromLiteral(castType.asArrayType(), listLiteral);
                node.replace(arrayExpr);
                return arrayExpr;
            } else if (castType.isClassOrInterfaceType() && isCollectionTargetType(castType.asClassOrInterfaceType())) {
                Expression collExpr = buildCollectionFromLiteral(castType.asClassOrInterfaceType(), listLiteral);
                node.replace(collExpr);
                return collExpr;
            }
        }

        rewriteNode(node.getExpression());

        // This is assuming the name used is a reference type. What if it was a primitive or an array? // @TODO support other ResolvedTypes (mdp)
        ResolvedType targetType = context.getFacade().convertToUsage(node.getType());

        ResolvedType sourceType = node.getExpression().calculateResolvedType();
        if (isAssignableBy(sourceType, targetType)) { // in casting the source and target are reversed
            CastExpr newNode = new CastExpr(node.getTokenRange().get(), node.getType(), node.getExpression());
            EnclosedExpr enclosure = new EnclosedExpr(node.getTokenRange().get(), newNode);
            node.replace(enclosure);
            expr = newNode;
        } else {
            // else try coercion
            Expression result = coercer.coerce(sourceType, node.getExpression(), targetType);
            if (result == null) {
                throw new RuntimeException("Cannot be cast or coerced: " + node);
            }
            expr = result;

            node.replace(expr);
        }

        return expr;
    }

    private void processCastExpr(CastExpr node) {
        rewriteNode(node.getExpression());

        org.mvel3.trait.MetaModel metaModel = context.getEvaluatorInfo().metaModel();
        if (metaModel != null) {
            String                         typeName = node.getType().asString();
            org.mvel3.trait.TypeDescriptor td       = metaModel.getType(typeName);
            if (td != null) {
                MethodCallExpr proxyCall = new MethodCallExpr(
                        new NameExpr("org.mvel3.trait.TraitProxy"), "create",
                        new NodeList<>(
                                new FieldAccessExpr(new com.github.javaparser.ast.expr.ThisExpr(), "__metaModel"),
                                new com.github.javaparser.ast.expr.StringLiteralExpr(typeName),
                                node.getExpression().clone()));

                if (td.javaType() != null) {
                    CastExpr castProxy = new CastExpr(node.getType().clone(), proxyCall);
                    node.replace(castProxy);
                } else {
                    com.github.javaparser.ast.type.ClassOrInterfaceType traitViewType = com.github.javaparser.StaticJavaParser.parseClassOrInterfaceType("org.mvel3.trait.TraitView");
                    CastExpr castToView = new CastExpr(traitViewType, proxyCall);

                    EnclosedExpr wrappedCast = new EnclosedExpr(castToView);
                    Node accessNode = findPropertyAccessParent(node);
                    if (accessNode instanceof FieldAccessExpr fae) {
                        String propName = fae.getNameAsString();
                        MethodCallExpr getCall = new MethodCallExpr(wrappedCast, "get",
                                                                    new NodeList<>(new com.github.javaparser.ast.expr.StringLiteralExpr(propName)));
                        fae.replace(getCall);
                    } else if (accessNode instanceof MethodCallExpr mce && mce.getArguments().isEmpty()) {
                        String propName = mce.getNameAsString();
                        MethodCallExpr getCall = new MethodCallExpr(wrappedCast, "get",
                                                                    new NodeList<>(new com.github.javaparser.ast.expr.StringLiteralExpr(propName)));
                        mce.replace(getCall);
                    } else {
                        node.replace(castToView);
                    }
                }
                return;
            }
        }

        if (isIntersectionAutoCast(node)) {
            fixIntersectionCastType(node);
            return;
        }

        ResolvedType targetType = context.getFacade().convertToUsage(node.getType());
        ResolvedType sourceType;
        try {
            sourceType = node.getExpression().calculateResolvedType();
        } catch (com.github.javaparser.resolution.MethodAmbiguityException e) {
            return; // javac knows which of the methods it is, as belief(T) or belief(EnumSet<T>)
        } catch (com.github.javaparser.resolution.logic.ConflictingGenericTypesException e) {
            return; // javac reports what is wrong with the lambda
        }

        if (targetType.isReferenceType() && sourceType.describe().equals("java.lang.Object")
            && targetType.asReferenceType().getTypeDeclaration().isPresent()) {
            var decl = targetType.asReferenceType().getTypeDeclaration().get();
            if (decl.isInterface() && !targetType.describe().startsWith("java.") && !targetType.describe().startsWith("javax.")) {
                MethodCallExpr autoCastCall = new MethodCallExpr(
                        new NameExpr("org.mvel3.trait.TraitProxy"), "autoCast",
                        new NodeList<>(
                                new com.github.javaparser.ast.expr.ClassExpr(node.getType().clone()),
                                node.getExpression().clone()));
                CastExpr castProxy = new CastExpr(node.getType().clone(), autoCastCall);
                node.replace(castProxy);
                return;
            }
        }

        if (sourceType.isPrimitive() && targetType.isPrimitive()) {
            return;
        }

        if (sourceType.isReferenceType() || (targetType.isPrimitive() && !sourceType.isPrimitive())) {
            Expression result = coercer.coerce(sourceType, node.getExpression(), targetType);
            if (result != null) {
                node.replace(result);
                return;
            }
        }
    }

    private static boolean isIntersectionAutoCast(CastExpr node) {
        if (!(node.getExpression() instanceof MethodCallExpr inner)) return false;
        if (!inner.getNameAsString().equals("autoCast")) return false;
        if (inner.getScope().isEmpty()) return false;
        String scope = inner.getScope().get().toString();
        if (!scope.contains("TraitProxy")) return false;
        return inner.getArguments().size() == 2 && inner.getArguments().get(0) instanceof ArrayCreationExpr;
    }

    private void fixIntersectionCastType(CastExpr node) {
        Node parent = node.getParentNode().orElse(null);
        if (parent instanceof EnclosedExpr) {
            parent = parent.getParentNode().orElse(null);
        }
        if (!(parent instanceof MethodCallExpr parentMethod)) return;
        if (parentMethod.getScope().isEmpty()) return;
        String methodName = parentMethod.getNameAsString();
        MethodCallExpr autoCast = (MethodCallExpr) node.getExpression();
        ArrayCreationExpr classArray = (ArrayCreationExpr) autoCast.getArguments().get(0);
        if (classArray.getInitializer().isEmpty()) return;
        for (Expression classExpr : classArray.getInitializer().get().getValues()) {
            if (!(classExpr instanceof com.github.javaparser.ast.expr.ClassExpr ce)) continue;
            try {
                ResolvedType candidateType = context.getFacade().convertToUsage(ce.getType());
                if (!candidateType.isReferenceType()) continue;
                var typeDecl = candidateType.asReferenceType().getTypeDeclaration().orElse(null);
                if (typeDecl == null) continue;
                for (var method : typeDecl.getDeclaredMethods()) {
                    if (method.getName().equals(methodName) || method.getName().equals("get" + capitalize(methodName))) {
                        node.setType(ce.getType().clone());
                        return;
                    }
                }
                for (var method : candidateType.asReferenceType().getAllMethods()) {
                    if (method.getName().equals(methodName)) {
                        node.setType(ce.getType().clone());
                        return;
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static Node findPropertyAccessParent(Node node) {
        Node current = node;
        while (true) {
            Node parent = current.getParentNode().orElse(null);
            if (parent == null) {return null;}
            if (parent instanceof EnclosedExpr) {
                current = parent;
                continue;
            }
            if (parent instanceof FieldAccessExpr fae && fae.getScope() == current) {return fae;}
            if (parent instanceof MethodCallExpr mce && mce.getScope().isPresent() && mce.getScope().get() == current) {
                return mce;
            }
            return null;
        }
    }


    public boolean isPublicField(ResolvedReferenceTypeDeclaration d, String name) {
        for (ResolvedFieldDeclaration f : d.getAllFields()) {
            if (f.accessSpecifier() == AccessSpecifier.PUBLIC && f.getName().equals(name)) {
                return true;
            }
        }

        return false;
    }

    private Expression rewriteNameToScope(NameExpr scope, ResolvedType scopeType, NameExpr nameExpr, boolean rewriteAfterRewrite) {
        String name = nameExpr.getNameAsString();
        Expression expr = nameExpr;
        if (scopeType != null) {
            ResolvedReferenceTypeDeclaration d = scopeType.asReferenceType().getTypeDeclaration().get();
            FieldAccessExpr fieldAccessExpr = new FieldAccessExpr(scope, name);

            if (isPublicField(d, name)) {
                // public field exists, so use that.
                nameExpr.replace(fieldAccessExpr);
                expr = fieldAccessExpr;
            } else {
                // temporary swap, or type and thus method resolving will not work
                nameExpr.replace(fieldAccessExpr);

                Node result = maybeRewriteToGetter(fieldAccessExpr);
                if (result != null) {
                    expr = (Expression) result;
                } else {
                    // no getter either, so revert
                    fieldAccessExpr.replace(nameExpr);
                }
            }
        }

        if (rewriteAfterRewrite && expr != nameExpr) { // reprocess if it was rewritten
            rewriteNode(expr);
        }

        return expr;
    }

    private Expression rewriteMethodToContextObject(MethodCallExpr methodCallExpr) {
        Expression expr = methodCallExpr;
        if (rootObjectType != null) {
            // clone this, so we can try and resolve it against the root pattern as scope.
            // Note if this is a static import, the root will take priority.
            MethodCallExpr cloned = methodCallExpr.clone();
            cloned.setScope(new NameExpr(context.getEvaluatorInfo().withDeclaration().name()));

            methodCallExpr.replace(cloned); // temporary swap, so type resolving works
            MethodUsage methodUsage = null;
            try {
                methodUsage = context.getFacade().solveMethodAsUsage(cloned);
            } catch (RuntimeException e) {
                // swallow, we check null anyway. I's dumb this is a runtime exception, as no solving is valid.
            }

            if (methodUsage != null) {
                expr = cloned;
            } else {
                // swap back again.
                cloned.replace(methodCallExpr);
            }
        }

        return expr;
    }

    private void expandContextBlock(NameExpr contextName, List<? extends Statement> statements,
                                    BlockStmt outputBlock, boolean addUpdateCall) {
        expandContextBlock(contextName, null, statements, outputBlock, addUpdateCall);
    }

    private void expandContextBlock(NameExpr contextName, ResolvedType preResolvedType,
                                    List<? extends Statement> statements,
                                    BlockStmt outputBlock, boolean addUpdateCall) {
        NameExpr     outerName = withContextName;
        ResolvedType outerType = withContextType;
        withContextName = contextName;
        if (preResolvedType != null) {
            withContextType = preResolvedType;
        } else {
            try {
                withContextType = contextName.calculateResolvedType();
            } catch (Exception | StackOverflowError ignored) {
                withContextType = null;
            }
        }
        statements.forEach(s -> outputBlock.addStatement(s));
        outputBlock.getStatements().forEach(this::rewriteNode);
        if (addUpdateCall && context.getEvaluatorInfo().generatedSuperName() != null) {
            outputBlock.addStatement(
                    new MethodCallExpr("update", new NameExpr(contextName.getNameAsString())));
        }
        withContextName = outerName;
        withContextType = outerType;
    }

    /** Whether an assignment to the name in a with-block goes to the object, and not to a variable. */
    private boolean isSetOnContext(String name) {
        if (withContextName == null) {
            return false;
        }
        if (withContextType == null || !withContextType.isReferenceType() || isAssignableBy(mapType, withContextType)
            || !declaredVars.containsKey(name) && !context.getEvaluatorInfo().allVars().containsKey(name)) {
            return true;
        }
        ResolvedReferenceTypeDeclaration type = withContextType.asReferenceType().getTypeDeclaration().orElse(null);
        return type == null || isField(type, name) || findGetterSetter("set", name, 1, type) != null;
    }

    private static boolean isField(ResolvedReferenceTypeDeclaration type, String name) {
        try {
            return type.getField(name).accessSpecifier() == AccessSpecifier.PUBLIC || isDeclaredInScript(type);
        } catch (UnsolvedSymbolException e) {
            return false;
        }
    }

    /**
     * Declares a variable that gets its first value inside an expression, as in <code>if ((x = next()) > 3)</code>,
     * before the statement.
     */
    private void declareBefore(AssignExpr assign, String name) {
        Node node = assign;
        while (!(node instanceof Statement) || node.getParentNode().orElse(null) instanceof LabeledStmt) {
            node = node.getParentNode().orElse(null);
            if (node == null || node instanceof LambdaExpr) {throw notDeclared(name);}
        }
        Node parent = node.getParentNode().orElse(null);
        if (parent instanceof LambdaExpr || parent instanceof SwitchEntry entry && entry.getParentNode().orElse(null) instanceof SwitchExpr) {
            throw notDeclared(name);
        }
        ResolvedType type = typeOrNull(assign.getValue());
        Type declared = type == null || type.isNull() ? handleParserResult(context.getParser().parseType("Object"))
                                                      : handleParserResult(context.getParser().parseType(type.describe()));
        declare(name, declared);
        ExpressionStmt declaration = new ExpressionStmt(new VariableDeclarationExpr(new VariableDeclarator(declared.clone(), name)));
        if (parent instanceof BlockStmt block) {
            block.getStatements().addBefore(declaration, (Statement) node);
        } else if (parent instanceof SwitchEntry entry && entry.getType() == SwitchEntry.Type.STATEMENT_GROUP) {
            entry.getStatements().addBefore(declaration, (Statement) node);
        } else {
            asBlock((Statement) node).getStatements().addFirst(declaration);
        }
    }

    private static RuntimeException notDeclared(String name) {
        return new IllegalArgumentException(RuleChecker.notDeclared(name));
    }

    private static BlockStmt asBlock(Statement stmt) {
        if (stmt.getParentNode().orElse(null) instanceof SwitchEntry entry) {
            entry.setType(SwitchEntry.Type.BLOCK);
        }
        BlockStmt block = new BlockStmt();
        stmt.replace(block);
        block.addStatement(stmt);
        return block;
    }

    private void processAssignExpr(AssignExpr node) {
        if (withContextName == null
                && node.getOperator() == AssignExpr.Operator.ASSIGN
                && node.getTarget().isNameExpr()
                && node.getParentNode().isPresent()
                && node.getParentNode().get() instanceof com.github.javaparser.ast.stmt.ExpressionStmt) {
            String varName = node.getTarget().asNameExpr().getNameAsString();
            if (!declaredVars.containsKey(varName)) {
                Type newType = new VarType();
                declare(varName, newType);
                rewriteNode(node.getValue());
                rememberElements(varName, newType, node.getValue());
                VariableDeclarator newDeclr = new VariableDeclarator(
                        node.getValue().isNullLiteralExpr() ? new ClassOrInterfaceType(null, "Object") : new VarType(),
                        varName, node.getValue());
                Statement stmt = (Statement) node.getParentNode().get();
                Node      parent = stmt.getParentNode().orElse(null);
                if (parent instanceof LambdaExpr) { // x -> y = x
                    node.replace(node.getValue());
                    return;
                }
                VariableDeclarationExpr newDeclrExpr = new VariableDeclarationExpr(newDeclr);
                node.replace(newDeclrExpr);
                if (!(parent instanceof BlockStmt || parent instanceof SwitchEntry entry && entry.getType() == SwitchEntry.Type.STATEMENT_GROUP)) {
                    asBlock(stmt); // Java allows no declaration as the only statement of an if
                }
                return;
            }
        }

        AssignExpr assignExpr = node;
        if (changesOrCalls(assignExpr.getTarget())) {
            assignExpr.setData(HAS_EFFECT, true);
        }

        if (assignExpr.getTarget().isNameExpr()
                && assignExpr.getValue() instanceof ListCreationLiteralExpression listLiteral) {
            Type targetType = declaredVars.get(assignExpr.getTarget().asNameExpr().getNameAsString());
            if (targetType != null && targetType.isArrayType()) {
                ArrayCreationExpr arrayExpr = buildArrayCreationFromLiteral(targetType.asArrayType(), listLiteral);
                assignExpr.setValue(arrayExpr);
                return;
            }
        }

        rewriteNode(assignExpr.getValue());

        if (withContextName != null) {
            if (assignExpr.getTarget().isNameExpr() && isSetOnContext(assignExpr.getTarget().asNameExpr().getNameAsString())) {
                FieldAccessExpr fieldAccesss = new FieldAccessExpr(withContextName.getTokenRange().orElse(null),
                                                                   new NameExpr(withContextName.getNameAsString()), null,
                                                                   new SimpleName(assignExpr.getTarget().getTokenRange().orElse(null), ((NameExpr)assignExpr.getTarget()).getNameAsString()));
                assignExpr.getTarget().replace(fieldAccesss);
            }
        }

        Expression target = assignExpr.getTarget();
        boolean isOwnerRewritten = false;

        if (target instanceof FieldAccessExpr property && !isTypeName(property.getScope())) {
            rewriteNode(property.getScope());
            isOwnerRewritten = true;
            ResolvedType owner = typeOrNull(property.getScope());
            if (owner != null && isAssignableBy(mapType, owner)) { // stock.apples is stock["apples"]
                target = new ArrayAccessExpr(property.getScope(), new StringLiteralExpr(property.getNameAsString()));
                assignExpr.setTarget(target);
            }
        }

        if (target instanceof ArrayAccessExpr) {
            ArrayAccessExpr arrayAccessor = (ArrayAccessExpr) target;
            if (!isOwnerRewritten) {
                rewriteNode(arrayAccessor.getName());
            }

            ResolvedType array = arrayAccessor.getName().calculateResolvedType();

            if (arrayAccessor.getIndex() instanceof org.mvel3.parser.ast.expr.RangeExpr rangeExpr) {
                rewriteSliceAssign(assignExpr, arrayAccessor, rangeExpr, array);
                return;
            }

            if (!assignPlainly) { // whose caller has done this
                rewriteIndex(arrayAccessor, array);
            }

            boolean isMap = isAssignableBy(mapType, array);
            boolean isList = isAssignableBy(listType, array);
            MethodUsage putSet = getPutSet(isMap, isList);

            Expression value = assignExpr.getValue();
            int paramIndex = 1;

            Supplier<MethodCallExpr>  methodCallSupplier = () -> {
                if (array.isArray()) {
                    return null;
                }

                MethodUsage m;
                if (isMap) {
                    m = mapGetMethod;
                } else {
                    m = listGetMethod;
                }

                return new MethodCallExpr(m.getName(), arrayAccessor.getIndex());
            };

            rewriteAssign(putSet, methodCallSupplier,
                          value, paramIndex, arrayAccessor.getName(), assignExpr, target,
                          (v) -> new Expression[] {arrayAccessor.getIndex(), v});

        } else if (target instanceof  FieldAccessExpr) {
            FieldAccessExpr fieldAccessor = (FieldAccessExpr) target;
            if (!isOwnerRewritten) {
                rewriteNode(fieldAccessor.getScope());
            }

            Expression value = assignExpr.getValue();

            MethodUsage setter = getMethod("set", fieldAccessor, 1);
            int paramIndex = 0;

            Supplier<MethodCallExpr>  methodCallSupplier = () -> {
                MethodUsage methodUsage = getMethod("get", fieldAccessor, 0);
                return methodUsage != null ? new MethodCallExpr(methodUsage.getName()) : null;
            };

            rewriteAssign(setter, methodCallSupplier, value, paramIndex, ((FieldAccessExpr) target).getScope(), assignExpr, target,
                          (v) -> new Expression[] {v});
        } else if (target instanceof NameExpr){
            NameExpr nameExpr = (NameExpr) target;

            // If this updates a var that exists in the context, make sure the result is assigned back there too.
            if (isInput(nameExpr.getNameAsString())) {
                Declaration<?> ctxDeclr = context.getEvaluatorInfo().contextDeclaration();
                Class ctxClass = ctxDeclr.type().getClazz();
                if (ctxDeclr.type().getClazz().isAssignableFrom(Map.class)) {
                    boolean blockMode = context.getEvaluatorInfo().contentType() == org.mvel3.ContentType.BLOCK;

                    if (blockMode && assignExpr.getParentNode().get() instanceof ExpressionStmt) {
                        modifiedContextVars.add(nameExpr.getNameAsString());
                    } else if (assignExpr.getParentNode().get() instanceof ExpressionStmt) {
                        // This is its own statement, so no need to wrap the assignment and return the new value
                        // a  = 5 becomes context.put("a", a = 5);
                        MethodCallExpr putMethod = new MethodCallExpr(new NameExpr(new SimpleName(ctxDeclr.name())), "put");
                        assignExpr.replace(putMethod);
                        putMethod.setArguments(NodeList.nodeList(new StringLiteralExpr(nameExpr.getNameAsString()),
                                                                 assignExpr));
                    } else {
                        // This assigment is part of some expression, so wrap the asssignment and return the new value
                        // return a = 5 becomes return org.mvel3.MvelRuntime.putMap(context, "a", a = 5);
                        Expression scope = handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));

                        MethodCallExpr putMethod = new MethodCallExpr( scope,"putMap");
                        assignExpr.replace(putMethod);
                        putMethod.addArgument(new NameExpr(context.getEvaluatorInfo().contextDeclaration().name()));
                        putMethod.addArgument(new StringLiteralExpr(nameExpr.getNameAsString()));
                        putMethod.addArgument(assignExpr);
                    }
                } else if (ctxClass.isAssignableFrom(List.class)) {
                    if (assignExpr.getParentNode().get() instanceof ExpressionStmt) {
                        // This is its own statement, so no need to wrap the assignment and return the new value
                        // a = 5 becomes context.set(i, a = 5);
                        MethodCallExpr setMethod = new MethodCallExpr(new NameExpr(new SimpleName(ctxDeclr.name())), "set");
                        assignExpr.replace(setMethod);
                        setMethod.setArguments(NodeList.nodeList(new IntegerLiteralExpr(context.getEvaluatorInfo().indexOf(nameExpr.getNameAsString())),
                                                                 assignExpr));
                    } else {
                        // This assigment is part of some expression, so wwrap the asssignment and return the new value
                        // return a = 5 becomes return org.mvel3.MvelRuntime.setList(context, 3, a = 5);
                        Expression scope = handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));

                        MethodCallExpr setMethod = new MethodCallExpr( scope,"setList");
                        assignExpr.replace(setMethod);
                        setMethod.addArgument(MVELBuilder.CONTEXT_NAME);
                        setMethod.addArgument(new IntegerLiteralExpr(context.getEvaluatorInfo().indexOf(nameExpr.getNameAsString())));
                        setMethod.addArgument(assignExpr);
                    }
                } else {
                    // pojo
                    // @TOOD I need to call the generated method below. But ideally only if it's part of some parent.
                    addSetterMethod(nameExpr);
                    MethodCallExpr setMethod = new MethodCallExpr(MVELBuilder.CONTEXT_NAME + nameExpr.getNameAsString());
                    assignExpr.replace(setMethod);
                    setMethod.addArgument(new NameExpr(ctxDeclr.name()));
                    setMethod.addArgument(assignExpr);
                }
            } else if (!declaredVars.containsKey(nameExpr.getNameAsString())) {
                Declaration<?> ctxDeclr = context.getEvaluatorInfo().contextDeclaration();
                boolean isBlock = context.getEvaluatorInfo().contentType() == org.mvel3.ContentType.BLOCK;
                boolean isMap   = !ctxDeclr.type().isVoid() && ctxDeclr.type().getClazz().isAssignableFrom(Map.class);
                if (!isBlock && isMap) {
                    String varName = nameExpr.getNameAsString();
                    Node parent = assignExpr.getParentNode().orElse(null);
                    if (parent instanceof ReturnStmt returnStmt) {
                        BlockStmt block = new BlockStmt();
                        returnStmt.replace(block);
                        Type objType = handleParserResult(context.getParser().parseType("Object"));
                        VariableDeclarator varDecl = new VariableDeclarator(objType, varName, assignExpr.getValue().clone());
                        block.addStatement(new ExpressionStmt(new VariableDeclarationExpr(varDecl)));
                        MethodCallExpr putCall = new MethodCallExpr(new NameExpr(new SimpleName(ctxDeclr.name())), "put");
                        putCall.addArgument(new StringLiteralExpr(varName));
                        putCall.addArgument(new NameExpr(varName));
                        block.addStatement(new ExpressionStmt(putCall));
                        block.addStatement(new ReturnStmt(new NameExpr(varName)));
                        declare(varName, new VarType());
                        return;
                    } else if (parent instanceof ExpressionStmt exprStmt) {
                        BlockStmt block = new BlockStmt();
                        exprStmt.replace(block);
                        Type objType = handleParserResult(context.getParser().parseType("Object"));
                        VariableDeclarator varDecl = new VariableDeclarator(objType, varName, assignExpr.getValue().clone());
                        block.addStatement(new ExpressionStmt(new VariableDeclarationExpr(varDecl)));
                        MethodCallExpr putCall = new MethodCallExpr(new NameExpr(new SimpleName(ctxDeclr.name())), "put");
                        putCall.addArgument(new StringLiteralExpr(varName));
                        putCall.addArgument(new NameExpr(varName));
                        block.addStatement(new ExpressionStmt(putCall));
                        declare(varName, new VarType());
                        return;
                    }
                }
                if (assignExpr.getOperator() == AssignExpr.Operator.ASSIGN && !(assignExpr.getParentNode().orElse(null) instanceof ExpressionStmt)) {
                    declareBefore(assignExpr, nameExpr.getNameAsString());
                    if (!isBlock && isMap) {
                        MethodCallExpr put = new MethodCallExpr(handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName())), "putMap");
                        assignExpr.replace(put);
                        put.addArgument(new NameExpr(ctxDeclr.name()));
                        put.addArgument(new StringLiteralExpr(nameExpr.getNameAsString()));
                        put.addArgument(assignExpr);
                    }
                    return;
                }
            }

            Expression value = assignExpr.getValue();
            rewriteAssign(null, () -> null,value, -1, null, assignExpr, target,
                          (v) -> new Expression[] {v});
        } else if (target instanceof HashTagExpr hashTag) {
            processShadowAssign(assignExpr, hashTag);
        }
    }

    private void processShadowAssign(AssignExpr assignExpr, HashTagExpr hashTag) {
        String tag = hashTag.getTag().getIdentifier();
        Expression inner = hashTag.getExpression();
        Expression receiverExpr = null;
        String propertyName = null;
        Class<?> receiverClass = null;

        if (inner instanceof FieldAccessExpr fa) {
            receiverExpr = fa.getScope();
            propertyName = fa.getNameAsString();
            try {
                ResolvedType receiverType = receiverExpr.calculateResolvedType();
                if (receiverType.isReferenceType()) {
                    String qname = receiverType.asReferenceType().getQualifiedName();
                    receiverClass = resolveClassByName(qname);
                }
            } catch (Exception e) {
                throw new RuntimeException("Cannot resolve receiver type for shadow write: " + inner, e);
            }
        } else if (inner instanceof NameExpr nameExpr) {
            propertyName = nameExpr.getNameAsString();
            if (contextObjectType != null) {
                receiverExpr = new NameExpr(context.getEvaluatorInfo().contextDeclaration().name());
                receiverClass = context.getEvaluatorInfo().contextDeclaration().type().getClazz();
            } else {
                throw new RuntimeException(
                        "Shadow write '" + propertyName + "#" + tag +
                        "' requires a POJO evaluation context — use 'receiver." + propertyName + "#" + tag + "' syntax instead.");
            }
        } else {
            throw new RuntimeException("Invalid shadow assignment target: " + inner);
        }

        if (receiverClass == null) {
            throw new RuntimeException("Cannot resolve receiver type for shadow write: " + inner);
        }

        org.mvel3.shadow.ShadowSchema schema = null;
        if (context.getShadowRegistry() != null) {
            schema = context.getShadowRegistry().schemaFor(receiverClass);
        }
        if (schema == null && receiverClass.isAnnotationPresent(org.mvel3.shadow.Imperfect.class)) {
            schema = org.mvel3.shadow.ShadowSchema.fromClass(receiverClass);
        }

        if (schema == null) {
            throw new RuntimeException("No shadow schema for " + receiverClass.getSimpleName() +
                    " — annotate with @Imperfect or register a ShadowSchema via .shadowRegistry()");
        }
        if (!schema.hasDimension(tag)) {
            throw new RuntimeException("Unknown dimension tag '" + tag + "' on " + receiverClass.getSimpleName());
        }
        if (!schema.hasProperty(propertyName)) {
            throw new RuntimeException("Unknown property '" + propertyName + "' on " + receiverClass.getSimpleName());
        }

        int dimIdx = schema.dimensionIndex(tag);
        int propIdx = schema.propertyIndex(propertyName);
        Class<?> dimType = schema.dimensionType(dimIdx);

        context.recordShadowFingerprint(receiverClass.getName(), schema.fingerprint());
        rewriteNode(receiverExpr);

        boolean isShadowed = org.mvel3.shadow.Shadowed.class.isAssignableFrom(receiverClass);
        if (!isShadowed && context.getShadowRegistry() == null) {
            throw new IllegalStateException(
                    "Shadow write on " + receiverClass.getSimpleName() + "." + propertyName + "#" + tag +
                    " requires either 'implements Shadowed' on " + receiverClass.getSimpleName() +
                    " or a ShadowRegistry via .shadowRegistry()");
        }

        Expression shadowExpr;
        if (isShadowed) {
            shadowExpr = new MethodCallExpr(receiverExpr.clone(), "shadow");
        } else {
            context.getUnit().addImport(org.mvel3.shadow.ShadowRegistry.class.getCanonicalName());
            shadowExpr = new MethodCallExpr(new NameExpr("__shadowRegistry"), "get",
                    NodeList.nodeList(receiverExpr.clone()));
        }

        Expression rhsValue = assignExpr.getValue();

        if (assignExpr.getOperator() != Operator.ASSIGN) {
            // Compound assignment: build (DimType) shadow.get(dimIdx, propIdx) as left operand
            context.getUnit().addImport(dimType.getCanonicalName());
            MethodCallExpr getCall = new MethodCallExpr(shadowExpr.clone(), "get",
                    NodeList.nodeList(new IntegerLiteralExpr(String.valueOf(dimIdx)),
                                     new IntegerLiteralExpr(String.valueOf(propIdx))));
            CastExpr castGet = new CastExpr(
                    new ClassOrInterfaceType(null, dimType.getSimpleName()), getCall);
            EnclosedExpr leftExpr = new EnclosedExpr(castGet);

            ResolvedType leftType;
            try {
                leftType = new com.github.javaparser.resolution.model.typesystem.ReferenceTypeImpl(
                        context.getTypeSolver().solveType(dimType.getCanonicalName()));
            } catch (Exception e) {
                throw new RuntimeException("Cannot resolve dimension type " + dimType.getSimpleName(), e);
            }
            ResolvedType rightType = rhsValue.calculateResolvedType();

            Expression overloaded = overloader.overload(leftType, leftExpr, rhsValue,
                    getOperator(assignExpr), rightType);
            if (overloaded != null) {
                rhsValue = overloaded;
            } else {
                throw new RuntimeException(dimType.getSimpleName() + " does not support operator " +
                        getOperator(assignExpr) + " — no convention method found for compound assignment");
            }
        }

        MethodCallExpr setCall = new MethodCallExpr(shadowExpr, "set",
                NodeList.nodeList(new IntegerLiteralExpr(String.valueOf(dimIdx)),
                                 new IntegerLiteralExpr(String.valueOf(propIdx)),
                                 rhsValue));
        assignExpr.replace(setCall);
    }

    private static boolean isIncrementOrDecrement(UnaryExpr.Operator op) {
        return op == UnaryExpr.Operator.PREFIX_INCREMENT ||
               op == UnaryExpr.Operator.POSTFIX_INCREMENT ||
               op == UnaryExpr.Operator.PREFIX_DECREMENT ||
               op == UnaryExpr.Operator.POSTFIX_DECREMENT;
    }

    /**
     * Rewrites ++ and -- where Java has no variable to apply them to: a property, a list element or a map entry, which
     * have a getter and a setter, and a BigDecimal or BigInteger.
     *
     * @return false if Java can do it by itself, after the operand has been rewritten as usual
     */
    private boolean rewriteIncrement(UnaryExpr unaryExpr) {
        Expression operand = unaryExpr.getExpression();
        while (operand instanceof EnclosedExpr enclosed) {
            operand = enclosed.getInner();
        }
        boolean onlyReads = !changesOrCalls(operand);

        if (operand instanceof NameExpr nameExpr) {
            NameExpr owner = ownerOf(nameExpr);
            if (owner == null) {
                return isCalculated(nameExpr) && addOne(unaryExpr, nameExpr);
            }
            FieldAccessExpr property = new FieldAccessExpr(owner, nameExpr.getNameAsString());
            unaryExpr.setExpression(property);
            operand = property;
        }

        Expression   target;
        ResolvedType targetType;
        if (operand instanceof FieldAccessExpr property) {
            rewriteNode(property.getScope());
            target     = property.getScope();
            targetType = typeOrNull(target);
            if (targetType == null || targetType.isArray() || isTypeName(target)) {
                return false;
            }
            if (isAssignableBy(mapType, targetType)) {
                ArrayAccessExpr entry = new ArrayAccessExpr(target.clone(), new StringLiteralExpr(property.getNameAsString()));
                unaryExpr.setExpression(entry);
                operand = entry;
                target  = entry.getName();
            }
        } else if (operand instanceof ArrayAccessExpr element) {
            rewriteNode(element.getName());
            target     = element.getName();
            targetType = typeOrNull(target);
            if (targetType != null && targetType.isArray() && isCalculated(element)) {
                rewriteNode(element.getIndex());
                return addOne(unaryExpr, element);
            }
            if (targetType == null || !isAssignableBy(mapType, targetType) && !isAssignableBy(listType, targetType)) {
                return false;
            }
        } else {
            return false;
        }

        MethodUsage getter = null;
        if (operand instanceof FieldAccessExpr property) {
            try {
                getter = getMethod("get", property, 0);
            } catch (UnsolvedSymbolException e) {
                return false;
            }
            if (getter == null) { // a public field
                return isBigNumber(property) && addOne(unaryExpr, property);
            }
        }

        if (isStatement(unaryExpr) && onlyReads) {
            return addOne(unaryExpr, operand);
        }
        incrementWithHelper(unaryExpr, operand, target, getter);
        return true;
    }

    /** a++ becomes a += 1, and that becomes what it always does. */
    /** Whether Java has no ++ for it. */
    private static boolean isCalculated(Expression number) {
        ResolvedType type = typeOrNull(number);
        return isBigNumber(number) || isObject(type) && canBeNumber(number, type);
    }

    private boolean addOne(UnaryExpr unaryExpr, Expression operand) {
        AssignExpr assignExpr = new AssignExpr(operand.clone(), new IntegerLiteralExpr("1"),
                                               isIncrement(unaryExpr) ? AssignExpr.Operator.PLUS : AssignExpr.Operator.MINUS);
        if (isStatement(unaryExpr)) {
            unaryExpr.replace(assignExpr);
        } else if (unaryExpr.getOperator().isPrefix()) {
            unaryExpr.replace(isLambdaBody(unaryExpr) ? assignExpr : new EnclosedExpr(assignExpr));
        } else {
            // The arguments are evaluated from left to right, so the first has the old value.
            MethodCallExpr before = new MethodCallExpr(runtimeName(), "before", NodeList.nodeList(operand.clone(), assignExpr));
            unaryExpr.replace(before);
        }
        processAssignExpr(assignExpr);
        return true;
    }

    private Expression runtimeName() {
        return handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));
    }

    /**
     * Where the value is used, or where the target may only be evaluated once:
     * <code>person.age++</code> becomes
     * <code>MvelRuntime.postUpdate(person, __o -> __o.getAge(), (__o, __v) -> __o.setAge(__v + 1))</code>.
     */
    private void incrementWithHelper(UnaryExpr unaryExpr, Expression operand, Expression target, MethodUsage getter) {
        boolean isPostfix   = unaryExpr.getOperator().isPostfix();
        boolean isElement   = operand instanceof ArrayAccessExpr;
        // A lambda like "p -> p.age++" may have to be void, for which its body must be a statement.
        boolean isBody      = isLambdaBody(unaryExpr);
        boolean isUsed      = !isStatement(unaryExpr) && !isBody;
        Expression index    = null;
        MethodCallExpr read;

        if (isElement) {
            rewriteIndex((ArrayAccessExpr) operand, target.calculateResolvedType());
            index = ((ArrayAccessExpr) operand).getIndex();
            read  = new MethodCallExpr(target.clone(), "get", NodeList.nodeList(index.clone()));
        } else {
            read = new MethodCallExpr(target.clone(), getter.getName());
        }
        Expression evaluatedOnce  = target.clone();
        Expression evaluatedIndex = isElement ? index.clone() : null;

        ResolvedType ownerType = typeOrNull(target);
        ResolvedType indexType = isElement ? typeOrNull(index) : null;

        // Let the assignment find the setter and the conversions, in the place where the types can be resolved.
        // In a lambda that is void there can be no parentheses around the call.
        Node       parent = unaryExpr.getParentNode().orElseThrow();
        Expression place  = isBody ? read : new EnclosedExpr(read);
        unaryExpr.replace(place);
        ResolvedType valueType = typeOrNull(read);

        AssignExpr assignExpr = new AssignExpr(operand.clone(), new IntegerLiteralExpr("1"),
                                               isIncrement(unaryExpr) ? AssignExpr.Operator.PLUS : AssignExpr.Operator.MINUS);
        read.replace(assignExpr);
        assignPlainly = true;
        try {
            processAssignExpr(assignExpr);
        } finally {
            assignPlainly = false;
        }
        MethodCallExpr write = (isBody ? ((ExpressionStmt) parent).getExpression() : place.asEnclosedExpr().getInner()).asMethodCallExpr();
        Expression     value = write.getArguments().getLast().orElseThrow();
        for (MethodCallExpr call : value.findAll(MethodCallExpr.class, read::equals)) {
            call.replace(new NameExpr("__v"));
        }
        read.setScope(new NameExpr("__o"));
        write.setScope(new NameExpr("__o"));

        MethodCallExpr helper = new MethodCallExpr(runtimeName(), isPostfix ? "postUpdate" : "preUpdate");
        helper.addArgument(evaluatedOnce);
        if (isElement) {
            helper.addArgument(evaluatedIndex);
            read.setArgument(0, new NameExpr("__k"));
            write.setArgument(0, new NameExpr("__k"));
            helper.addArgument(lambda(read, "__o", "__k"));
            helper.addArgument(lambda(write, "__o", "__k", "__v"));
        } else {
            helper.addArgument(lambda(read, "__o"));
            helper.addArgument(lambda(write, "__o", "__v"));
        }

        Map<String, ResolvedType> types = new HashMap<>();
        types.put("__o", ownerType);
        types.put("__k", indexType);
        types.put("__v", valueType);
        declareTypes(helper, types);

        if (isBody) {
            ((ExpressionStmt) parent).setExpression(helper);
        } else if (isUsed && valueType != null && (valueType.isPrimitive() || valueType.isReferenceType())) {
            // The cast tells the solver, which cannot infer it from the lambdas, what type this has.
            place.replace(new EnclosedExpr(new CastExpr(resolvedTypeToType(valueType), helper)));
        } else {
            place.replace(helper);
        }
    }

    private static LambdaExpr lambda(Expression body, String... names) {
        NodeList<Parameter> parameters = new NodeList<>();
        for (String name : names) {
            parameters.add(new Parameter(new com.github.javaparser.ast.type.UnknownType(), name));
        }
        return new LambdaExpr(parameters, new ExpressionStmt(body), names.length > 1);
    }

    /**
     * Gives the parameters of the helper's lambdas their types, so that they need not be inferred. A lambda with a type
     * that cannot be written, such as one with a wildcard or a class that is not public, is left as it is.
     *
     * @param types the types by the name of the parameter
     */
    private void declareTypes(MethodCallExpr helper, Map<String, ResolvedType> types) {
        for (Expression argument : helper.getArguments()) {
            if (argument instanceof LambdaExpr lambda && lambda.getParameters().getFirst().filter(p -> p.getNameAsString().equals("__o")).isPresent()) {
                List<Type> declared = lambda.getParameters().stream().map(p -> referenceTypeOrNull(types.get(p.getNameAsString()))).toList();
                if (declared.stream().allMatch(java.util.Objects::nonNull)) {
                    for (int i = 0; i < declared.size(); i++) {
                        lambda.getParameter(i).setType(declared.get(i));
                    }
                    lambda.setEnclosingParameters(true);
                }
            }
        }
    }

    private Type referenceTypeOrNull(ResolvedType type) {
        if (type == null || type.isNull() || type.isVoid()) {
            return null;
        }
        if (type.isPrimitive()) {
            return new ClassOrInterfaceType(null, type.asPrimitive().getBoxTypeQName());
        }
        ResolvedType element = type;
        while (element.isArray()) {
            element = element.asArrayType().getComponentType();
        }
        if (!element.isPrimitive() && !isPublic(element)) {
            return null;
        }
        return handleParserResult(context.getParser().parseType(type.describe()));
    }

    private static boolean isPublic(ResolvedType type) {
        if (!type.isReferenceType()) { // a type variable, or a wildcard
            return false;
        }
        for (var declaration = type.asReferenceType().getTypeDeclaration().orElse(null); declaration != null;
                 declaration = declaration.containerType().orElse(null)) {
            if (!(declaration instanceof com.github.javaparser.resolution.declarations.HasAccessSpecifier access)
                || access.accessSpecifier() != com.github.javaparser.ast.AccessSpecifier.PUBLIC) {
                return false;
            }
        }
        return type.asReferenceType().typeParametersValues().stream().allMatch(MVELToJavaRewriter::isPublic);
    }

    /** The object that a bare name is a property of: the target of a with block, or the root object. */
    private NameExpr ownerOf(NameExpr nameExpr) {
        String name = nameExpr.getNameAsString();
        if (isSetOnContext(name)) {
            return new NameExpr(withContextName.getNameAsString());
        }
        if (declaredVars.containsKey(name) || context.getInputs().contains(name)) {
            return null;
        }
        if (rootObjectType != null && !context.getEvaluatorInfo().contextDeclaration().name().equals(name)
            && hasProperty(rootObjectType, name)) {
            return new NameExpr(context.getEvaluatorInfo().withDeclaration().name());
        }
        return null;
    }

    /** Whether it is all that a lambda does, as in <code>p -> p.age++</code>. */
    private static boolean isLambdaBody(Expression expr) {
        return expr.getParentNode().orElse(null) instanceof ExpressionStmt statement
               && statement.getParentNode().orElse(null) instanceof LambdaExpr;
    }

    /** Whether nothing uses the value. For the body of a lambda that is not known. */
    private boolean isStatement(Expression expr) {
        Node parent = expr.getParentNode().orElse(null);
        return parent instanceof ExpressionStmt statement
               && !(parent.getParentNode().orElse(null) instanceof LambdaExpr)
               && !isResult(statement)
               || parent instanceof ForStmt forStmt && forStmt.getCompare().orElse(null) != expr;
    }

    /** Whether the value of the last statement is the result of the whole code. */
    private boolean isResult(Statement statement) {
        if (context.getResultBody() == null || withContextName != null) {
            return false;
        }
        return LastValue.isLast(statement, context.getResultBody());
    }

    /**
     * Whether a switch with rules that stands as a statement is to be a switch expression in Java. That one has to give
     * a value for everything, so the switch only is one if its value is the result of the code, or if a rule gives
     * something that cannot be a statement.
     */
    private boolean hasValue(SwitchExpr switchExpr, boolean isResult) {
        boolean isExhaustive = false;
        for (SwitchEntry entry : switchExpr.getEntries()) {
            isExhaustive |= entry.isDefault() || entry.getLabels().isEmpty()
                            || entry.getLabels().stream().anyMatch(Expression::isPatternExpr);
            for (Statement statement : entry.getStatements()) {
                if (statement instanceof BlockStmt block) {
                    boolean yields = block.findFirst(com.github.javaparser.ast.stmt.YieldStmt.class).isPresent();
                    if (yields) {
                        return true;
                    }
                    if (!(block.getStatements().getLast().orElse(null) instanceof com.github.javaparser.ast.stmt.ThrowStmt)) {
                        return false;
                    }
                } else if (statement instanceof ExpressionStmt outcome) {
                    Expression expr = outcome.getExpression();
                    if (!expr.isAssignExpr() && !expr.isMethodCallExpr() && !expr.isObjectCreationExpr()
                        && !(expr instanceof UnaryExpr unary && isIncrementOrDecrement(unary.getOperator()))
                        && !(expr instanceof NullSafeMethodCallExpr)) {
                        return true;
                    }
                    ResolvedType type = typeOrNull(expr);
                    if (type != null && type.isVoid()) {
                        return false;
                    }
                }
            }
        }
        return isResult && (isExhaustive || namesEveryConstant(switchExpr));
    }

    private static boolean namesEveryConstant(SwitchExpr switchExpr) {
        ResolvedType type = typeOrNull(switchExpr.getSelector());
        if (type == null || !type.isReferenceType()) {
            return false;
        }
        ResolvedReferenceTypeDeclaration declaration = type.asReferenceType().getTypeDeclaration().orElse(null);
        return declaration != null && declaration.isEnum()
               && declaration.asEnum().getEnumConstants().size()
                  == switchExpr.getEntries().stream().mapToInt(entry -> entry.getLabels().size()).sum();
    }

    private static boolean changesOrCalls(Expression expr) {
        return expr.findFirst(Expression.class, e -> e instanceof MethodCallExpr || e instanceof NullSafeMethodCallExpr
                                                     || e instanceof ObjectCreationExpr || e instanceof AssignExpr
                                                     || e instanceof UnaryExpr unary && isIncrementOrDecrement(unary.getOperator())).isPresent();
    }

    private static boolean isIncrement(UnaryExpr unaryExpr) {
        return unaryExpr.getOperator() == UnaryExpr.Operator.POSTFIX_INCREMENT
               || unaryExpr.getOperator() == UnaryExpr.Operator.PREFIX_INCREMENT;
    }

    private static boolean isBigNumber(Expression expr) {
        ResolvedType type = typeOrNull(expr);
        return type != null && (type.describe().equals("java.math.BigDecimal") || type.describe().equals("java.math.BigInteger"));
    }

    private static ResolvedType typeOrNull(Expression expr) {
        try {
            return expr.calculateResolvedType();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void wrapUnaryWithContextWriteBack(UnaryExpr unaryExpr, String name) {
        Declaration<?> ctxDeclr = context.getEvaluatorInfo().contextDeclaration();
        Class<?> ctxClass = ctxDeclr.type().getClazz();

        boolean isPostfix = unaryExpr.getOperator() == UnaryExpr.Operator.POSTFIX_INCREMENT
                         || unaryExpr.getOperator() == UnaryExpr.Operator.POSTFIX_DECREMENT;
        boolean isIncrement = unaryExpr.getOperator() == UnaryExpr.Operator.POSTFIX_INCREMENT
                           || unaryExpr.getOperator() == UnaryExpr.Operator.PREFIX_INCREMENT;

        if (ctxClass.isAssignableFrom(Map.class)) {
            if (unaryExpr.getParentNode().get() instanceof ExpressionStmt) {
                ensurePrefixForm(unaryExpr);
                MethodCallExpr putMethod = new MethodCallExpr(new NameExpr(new SimpleName(ctxDeclr.name())), "put");
                unaryExpr.replace(putMethod);
                putMethod.setArguments(NodeList.nodeList(new StringLiteralExpr(name), unaryExpr));
            } else if (isPostfix) {
                Expression scope = handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));
                String helperName = isIncrement ? "postIncrementMap" : "postDecrementMap";
                MethodCallExpr helper = new MethodCallExpr(scope, helperName);
                unaryExpr.replace(helper);
                helper.addArgument(new NameExpr(context.getEvaluatorInfo().contextDeclaration().name()));
                helper.addArgument(new StringLiteralExpr(name));
                helper.addArgument(unaryExpr); // changes the variable, and is the value before that
            } else {
                ensurePrefixForm(unaryExpr);
                Expression scope = handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));
                MethodCallExpr putMethod = new MethodCallExpr(scope, "putMap");
                unaryExpr.replace(putMethod);
                putMethod.addArgument(new NameExpr(context.getEvaluatorInfo().contextDeclaration().name()));
                putMethod.addArgument(new StringLiteralExpr(name));
                putMethod.addArgument(unaryExpr);
            }
        } else if (ctxClass.isAssignableFrom(List.class)) {
            if (unaryExpr.getParentNode().get() instanceof ExpressionStmt) {
                ensurePrefixForm(unaryExpr);
                MethodCallExpr setMethod = new MethodCallExpr(new NameExpr(new SimpleName(ctxDeclr.name())), "set");
                unaryExpr.replace(setMethod);
                setMethod.setArguments(NodeList.nodeList(new IntegerLiteralExpr(context.getEvaluatorInfo().indexOf(name)),
                                                         unaryExpr));
            } else if (isPostfix) {
                Expression scope = handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));
                String helperName = isIncrement ? "postIncrementList" : "postDecrementList";
                MethodCallExpr helper = new MethodCallExpr(scope, helperName);
                unaryExpr.replace(helper);
                helper.addArgument(MVELBuilder.CONTEXT_NAME);
                helper.addArgument(new IntegerLiteralExpr(context.getEvaluatorInfo().indexOf(name)));
                helper.addArgument(unaryExpr); // changes the variable, and is the value before that
            } else {
                ensurePrefixForm(unaryExpr);
                Expression scope = handleParserResult(context.getParser().parseExpression(MvelRuntime.class.getCanonicalName()));
                MethodCallExpr setMethod = new MethodCallExpr(scope, "setList");
                unaryExpr.replace(setMethod);
                setMethod.addArgument(MVELBuilder.CONTEXT_NAME);
                setMethod.addArgument(new IntegerLiteralExpr(context.getEvaluatorInfo().indexOf(name)));
                setMethod.addArgument(unaryExpr);
            }
        }
    }

    private static void ensurePrefixForm(UnaryExpr unaryExpr) {
        if (unaryExpr.getOperator() == UnaryExpr.Operator.POSTFIX_INCREMENT) {
            unaryExpr.setOperator(UnaryExpr.Operator.PREFIX_INCREMENT);
        } else if (unaryExpr.getOperator() == UnaryExpr.Operator.POSTFIX_DECREMENT) {
            unaryExpr.setOperator(UnaryExpr.Operator.PREFIX_DECREMENT);
        }
    }

    private void rewriteAssign(MethodUsage setter, Supplier<MethodCallExpr> getterFunction,
                               Expression value, int paramIndex, Expression scope,
                               AssignExpr assignExpr, Expression target, Function<Expression, Expression[]> getArgs) {
        // Below uses target/value as well as left and right as var names.
        // This is because  it starts as an AssignExpression, which is target/value.
        // However, a compound operator will requiet a sub-part to be rewritten as
        // a BinaryExpression. At this point the target/value maps as target == left and value == right.
        // Once rewritten it maps right back to value again.

        boolean isCompound   = assignExpr.getOperator() != Operator.ASSIGN;
        boolean evaluateOnce = isCompound && assignExpr.containsData(HAS_EFFECT);

        ResolvedType targetType;
        if ( setter != null) {
            targetType = setter.getParamType(paramIndex);
        } else {
            targetType = target.calculateResolvedType();
        }

        // If the targetType is a generic TypeParameter, then resolve that. Within the class that declares it there is nothing to resolve.
        ResolvedType scopeType = targetType.isTypeVariable() && scope != null ? scope.calculateResolvedType() : null;
        if (scopeType != null && scopeType.isReferenceType()) {
            targetType = getActualResolvedTypeForTypeParameter(targetType, scopeType);
        }

        if (targetType.isTypeVariable() && isUsedWithoutType(scope)) {
            targetType = new com.github.javaparser.resolution.model.typesystem.ReferenceTypeImpl(context.getTypeSolver().getSolvedJavaLangObject());
        }

        ResolvedType valueType;
        try {
            valueType = value.calculateResolvedType();
        } catch (com.github.javaparser.resolution.logic.ConflictingGenericTypesException e) {
            valueType = targetType; // javac reports what is wrong with the lambda
        }
        Expression preCoercedValue = value;
        ResolvedType preCoercedType = valueType;

        boolean isUntyped = isCompound && isObject(targetType) && (setter != null ? isUsedWithoutType(scope) : isUntyped(target));
        if (isCompound) {
            refuse(OperandRules.compoundProblem(getOperator(assignExpr), isUntyped ? OperandRules.Any.class : operandClass(targetType),
                                                operandClass(value, valueType)), assignExpr);
        }

        boolean isNumeric = isCompound && (isUntyped || CoerceRewriter.isNumber(targetType)) && canBeNumber(value, valueType);
        if (isNumeric && setter == null && isJavaCompound(targetType, valueType, getOperator(assignExpr))) {
            return;
        }

        // Does anything need coercing?
        Expression coerced = isCompound ? null : coercer.convertNumber(valueType, value, targetType);
        if (coerced == null) {
            coerced = coercer.coerce(valueType, value, targetType);
        }
        if (coerced != null) {
            value = coerced;
            valueType = targetType;
        }

        if (isNumeric && !isBigResult(targetType, coerced != null ? targetType : preCoercedType)) {
            value     = preCoercedValue;
            valueType = preCoercedType;
        } else {
            isNumeric = false;
        }

        // Check this is either String assignment or numeric (which doesn't require operator overloading).
        if ( setter == null && !isNumeric && (isAssignableBy(stringType, targetType) ||
             valueType.isNumericType() && targetType.isNumericType())) {

            // If the value was coerced, then set the coerced version.
            if (assignExpr.getValue() != value) {
                assignExpr.setValue(value);
            }

            // nothing else to rewrite
            return;
        }

        ResolvedType operandType = valueType;
        ResolvedType indexType   = target instanceof ArrayAccessExpr element ? typeOrNull(element.getIndex()) : null; // before the getter takes it
        if (isCompound) {
            if (!isNumeric && !isAssignableBy(targetType, valueType)){
                // No coercion possible, but types not assignable, so this cannot progress.
                throw new RuntimeException("Invalid statement with compount operator '" + assignExpr.getOperator() + "'. " + value + " cannot be coerced or assigned to " + target);
            }

            // map target and value to the left and right of the BinaryExpr
            Expression left = target;
            Expression right = value;

            // If there is a getter, use it.
            MethodCallExpr getterExpr = getterFunction.get();
            if (getterExpr != null) {
                getterExpr.setScope(scope.clone());
                left = getterExpr;
            }
            left.setData(OLD_VALUE, true);
            right.setData(OPERAND, true);

            ResolvedType rightType = valueType;
            ResolvedType leftType = targetType;

            Expression overloaded = isNumeric ? null : overloader.overload(leftType, left, right, getOperator(assignExpr), rightType);
            if (isNumeric) {
                value = calculate(left, leftType, right, rightType, getOperator(assignExpr));
            } else if (overloaded != null) {
                value = overloaded;
            } else {
                if (isAssignableBy(stringType, leftType) && getOperator(assignExpr) == BinaryExpr.Operator.PLUS ) {
                    // if the left type is String and the operator is + then do not coerce the right to a String
                    right = preCoercedValue;
                    operandType = preCoercedType;
                    right.setData(OPERAND, true);
                }

                BinaryExpr binExpr = new BinaryExpr(left.clone(), right, getOperator(assignExpr));
                value = binExpr;
            }
            Node operation = right.getParentNode().orElse(null);
            assignExpr.setValue(value);
            assignExpr.setOperator(Operator.ASSIGN);
            right.setParentNode(operation); // which setValue took from it, as it was the value before
        }

        if (!assignPlainly && (setter != null && !isStatement(assignExpr) || evaluateOnce)
            && !(target instanceof NameExpr)) {
            assignWithHelper(assignExpr, setter, target, value, isCompound, targetType, operandType, indexType);
        } else if (setter != null) {
            MethodCallExpr method = new MethodCallExpr(setter.getName(), getArgs.apply(value));
            method.setScope(scope);
            assignExpr.replace(method);
        } else if (assignExpr.getValue() != value) {
            assignExpr.setValue(value);
        }
        value.walk(node -> {
            node.removeData(OLD_VALUE);
            node.removeData(OPERAND);
        });
    }

    /** Whether Java itself has the compound assignment, which casts the result to the type of the target. */
    private static boolean isJavaCompound(ResolvedType target, ResolvedType value, BinaryExpr.Operator operator) {
        String targetName = unboxedName(target);
        String valueName  = unboxedName(value);
        if (targetName == null || valueName == null) {
            return false;
        }
        return target.isPrimitive() || targetName.equals(resultOf(targetName, valueName, operator));
    }

    /** Whether the calculation gives a number of the type of the target, which then is a BigDecimal or BigInteger. */
    private static boolean isBigResult(ResolvedType target, ResolvedType value) {
        return target.describe().equals("java.math.BigDecimal") && value.describe().equals("java.math.BigDecimal")
               || isBigInteger(target) && isBigInteger(value);
    }

    /** The name of the primitive type, or null for other types than the primitive ones and their wrappers. */
    private static String unboxedName(ResolvedType type) {
        String name = type.describe();
        return switch (name) {
            case "java.lang.Integer" -> "int";
            case "java.lang.Character" -> "char";
            case "java.lang.Long", "java.lang.Short", "java.lang.Byte", "java.lang.Double", "java.lang.Float" ->
                    name.substring("java.lang.".length()).toLowerCase();
            default -> type.isPrimitive() ? name : null;
        };
    }

    /** The type of the result of an operation with two primitive types (JLS 5.6). */
    private static String resultOf(String left, String right, BinaryExpr.Operator operator) {
        for (String type : List.of("double", "float", "long")) {
            if (left.equals(type) || !isShift(operator) && right.equals(type)) {
                return type;
            }
        }
        return "int";
    }

    /** The value of a compound assignment to a number, cast to the type of that number. */
    private Expression calculate(Expression left, ResolvedType leftType, Expression right, ResolvedType rightType, BinaryExpr.Operator operator) {
        BinaryExpr      calculation = new BinaryExpr(left.clone(), right.isBinaryExpr() || right.isConditionalExpr() ? new EnclosedExpr(right) : right, operator);
        BinaryExprTypes types       = new BinaryExprTypes(calculation);
        types.setLeft(calculation.getLeft(), leftType);
        types.setRight(calculation.getRight(), rightType);
        String     leftName  = unboxedName(leftType);
        String     rightName = unboxedName(rightType);
        if (leftName != null && rightName != null) {
            ResolvedType result = com.github.javaparser.resolution.types.ResolvedPrimitiveType.byName(resultOf(leftName, rightName, operator));
            Expression   cast   = coercer.castNumber(result, calculation, leftType);
            return cast != null ? cast : calculation;
        }
        String helper = isObject(leftType) || isObject(rightType) ? NUMBER_METHODS.getOrDefault(operator, SHIFT_METHODS.get(operator)) : null;
        if (helper != null) {
            Expression result = calculateAtRuntime(helper, false, calculation.getLeft(), calculation.getRight());
            return isObject(leftType) && !CoerceRewriter.isNumber(leftType) ? result : CoerceRewriter.withRuntime("cast", result, leftType);
        }
        Expression rewritten = rewrite(types);
        return CoerceRewriter.withRuntime("cast", rewritten != null ? rewritten : calculation, leftType);
    }

    /**
     * Where the value is used, or where the target may only be evaluated once:
     * <code>person.age = 5</code> becomes
     * <code>MvelRuntime.assign(person, (int) (5), (__o, __v) -> __o.setAge(__v))</code>, and
     * <code>scores[i++] += 5</code> becomes
     * <code>MvelRuntime.update(scores, i++, 5, (__o, __k, __r) -> __o.get(__k) + __r, (__o, __k, __v) -> __o.set(__k, __v))</code>.
     *
     * @param value the new value; if the assignment is a compound one, it has the old value and the operand in it
     */
    private void assignWithHelper(AssignExpr assignExpr, MethodUsage setter, Expression target,
                                  Expression value, boolean isCompound, ResolvedType targetType, ResolvedType operandType,
                                  ResolvedType indexType) {
        boolean isUsed = !isStatement(assignExpr) && !isLambdaBody(assignExpr);
        Type    type   = targetType.isPrimitive() || targetType.isReferenceType() ? resolvedTypeToType(targetType) : null;
        Node    parent = assignExpr.getParentNode().orElseThrow();

        Expression owner = target instanceof ArrayAccessExpr element ? element.getName() : ((FieldAccessExpr) target).getScope();
        Expression index = target instanceof ArrayAccessExpr element ? element.getIndex() : null;

        Map<String, ResolvedType> types = new HashMap<>();
        types.put("__o", typeOrNull(owner));
        types.put("__k", indexType);
        types.put("__r", operandType);
        types.put("__v", targetType);

        MethodCallExpr helper = new MethodCallExpr(runtimeName(), isCompound ? "update" : "assign");
        parent.replace(assignExpr, helper);
        helper.addArgument(owner.clone());
        if (index != null) {
            helper.addArgument(index.clone());
        }

        Expression newValue = type == null ? value : new CastExpr(type, new EnclosedExpr(value));
        if (isCompound) {
            Expression operand = value.findFirst(Expression.class, e -> e.containsData(OPERAND)).orElseThrow();
            operand.replace(new NameExpr("__r"));
            Expression oldValue = value.findFirst(Expression.class, e -> e.containsData(OLD_VALUE)).orElseThrow();
            if (oldValue instanceof MethodCallExpr read) {
                read.setScope(new NameExpr("__o"));
                if (index != null) {
                    read.setArgument(0, new NameExpr("__k"));
                }
            } else {
                oldValue.replace(placeOf(target));
            }
            helper.addArgument(operand);
            helper.addArgument(index != null ? lambda(newValue, "__o", "__k", "__r") : lambda(newValue, "__o", "__r"));
        } else {
            helper.addArgument(newValue);
        }

        Expression write;
        if (setter != null) {
            NodeList<Expression> arguments = NodeList.nodeList(new NameExpr("__v"));
            if (index != null) {
                arguments.addFirst(new NameExpr("__k"));
            }
            write = new MethodCallExpr(new NameExpr("__o"), setter.getName(), arguments);
        } else {
            write = new AssignExpr(placeOf(target), new NameExpr("__v"), Operator.ASSIGN);
        }
        helper.addArgument(index != null ? lambda(write, "__o", "__k", "__v") : lambda(write, "__o", "__v"));
        declareTypes(helper, types);

        if (isUsed && type != null) {
            // The cast tells the solver, which cannot infer it from the lambdas, what type this has.
            Expression typed = helper.clone();
            if (targetType.isPrimitive()) {
                // What the helper returns is an object: first the wrapper, then its value.
                typed = new CastExpr(referenceTypeOrNull(targetType), typed);
            }
            helper.replace(new EnclosedExpr(new CastExpr(type.clone(), typed)));
        }
    }

    /** The field or array element of <code>__o</code> that stands for the target. */
    private static Expression placeOf(Expression target) {
        return target instanceof FieldAccessExpr property
               ? new FieldAccessExpr(new NameExpr("__o"), property.getNameAsString())
               : new ArrayAccessExpr(new NameExpr("__o"), new NameExpr("__k"));
    }

    public void addSetterMethod(NameExpr nameExpr) {
        MethodDeclaration methodDeclr = context.getClassDeclaration().addMethod(MVELBuilder.CONTEXT_NAME + nameExpr.getNameAsString());
        methodDeclr.setStatic(true);
        methodDeclr.setPublic(true);


        ResolvedType propertyResolvedType = nameExpr.calculateResolvedType();
        Type propertyType = resolvedTypeToType(propertyResolvedType);
        Type contextType = resolvedTypeToType(contextObjectType);

        Parameter c = new Parameter(contextType, MVELBuilder.CONTEXT_NAME );
        Parameter v = new Parameter(propertyType, "v" );
        methodDeclr.setParameters(NodeList.nodeList(c, v));

        methodDeclr.setType(propertyType.clone());

        ResolvedReferenceTypeDeclaration d = contextObjectType.asReferenceType().getTypeDeclaration().get();

        MethodUsage methodUsage = findGetterSetter("set", nameExpr.getNameAsString(), 1, d);

        MethodCallExpr setMethod = new MethodCallExpr(new NameExpr(new SimpleName(MVELBuilder.CONTEXT_NAME)), methodUsage.getName());
        setMethod.addArgument(new NameExpr("v"));

        ReturnStmt returnStmt = new ReturnStmt(new NameExpr("v"));

        BlockStmt blockStmt = new BlockStmt();
        blockStmt.addStatement(setMethod);
        blockStmt.addStatement(returnStmt);
        methodDeclr.setBody(blockStmt);
    }

    private MethodUsage getPutSet(boolean isMap, boolean isList) {
        MethodUsage putSet = null;
        Set<MethodUsage> methods;

        if (isMap) {
            if (mapPut != null) {
                return mapPut;
            }
            methods = mapType.asReferenceType().getTypeDeclaration().get().getAllMethods();
            for (MethodUsage m : methods) {
                if (m.getName().equals("put")) {
                    putSet = m;
                    break;
                }
            }
            return mapPut = putSet;
        } else if (isList) {
            if (listSet != null) {
                return listSet;
            }
            methods = listType.asReferenceType().getTypeDeclaration().get().getAllMethods();
            for (MethodUsage m : methods) {
                if (m.getName().equals("set")) {
                    putSet = m;
                    break;
                }
            }
            return listSet = putSet;
        }

        return null;
    }

    private static BinaryExpr.Operator getOperator(AssignExpr n) {
        return n.getOperator().toBinaryOperator().orElse(null);
    }

    public void rewriteChildren(Node n) {
        List<Node> children = n.getChildNodes();
        if (children.isEmpty()) {
            return;
        }

        // The list must be cloned, because children are replaced as the tree is processed.
        for (Node child : new ArrayList<>(children)) {
            rewriteNode( child);
        }
    }

    private static boolean isTooLongForAnInt(String digits) {
        return digits.length() > 9 && digits.matches("[+-]?[1-9][0-9_]*");
    }

    /** Expects both sides to be rewritten already. Either may be another node than it was before that. */
    private void processBinaryExpr(BinaryExpr binExpr) {
        BinaryExprTypes types = new BinaryExprTypes(binExpr);
        types.setLeft(binExpr.getLeft(), typeOfOperand(binExpr.getLeft()));
        types.setRight(binExpr.getRight(), typeOfOperand(binExpr.getRight()));

        refuse(OperandRules.problem(binExpr.getOperator(), operandClass(binExpr.getLeft(), types.getLeftType()),
                                    operandClass(binExpr.getRight(), types.getRightType())), binExpr);
        if (types.getLeftType() != null && types.getRightType() != null) {
            Expression rewritten = rewrite(types);
            if (rewritten != null) {
                binExpr.replace(rewritten);
            }
        }
    }

    private void refuse(String problem, Node node) {
        if (problem != null) {
            Position position = node.getRange().map(range -> range.begin).orElse(new Position(0, 0));
            throw new MVELCompilationException("Compilation failed: " + problem, context.getEvaluatorInfo().expression(),
                                               position.line, position.column, problem);
        }
    }

    private Class<?> operandClass(Expression operand) {
        return operandClass(operand, typeOrNull(operand));
    }

    private Class<?> operandClass(Expression operand, ResolvedType type) {
        return isObject(type) && isUntyped(operand) ? OperandRules.Any.class : operandClass(type);
    }

    /**
     * Whether what the value is, is only known when the code runs, as for an element of a <code>List</code> without a
     * type. A value that is declared as Object is not meant.
     */
    static boolean isUntyped(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {return isUntyped(enclosed.getInner());}
        if (expr instanceof MethodCallExpr call && call.getScope().isPresent()) {
            return isCalculatedAtRuntime(call) || isUsedWithoutType(call.getScope().get()) && !isMethodOfObject(call);
        }
        if (expr instanceof ArrayAccessExpr access) {return isUsedWithoutType(access.getName());}
        if (!(expr instanceof NameExpr name)) {return false;}
        Node declaration;
        try {
            declaration = name.resolve().toAst().orElse(null);
        } catch (RuntimeException e) {
            return false;
        }
        VariableDeclarator variable = declaration instanceof VariableDeclarator declarator ? declarator
                : declaration instanceof VariableDeclarationExpr all && all.getVariables().size() == 1 ? all.getVariable(0) : null;
        if (variable != null) {
            if (!variable.getType().isVarType()) {return false;}
            return variable.getInitializer().isPresent() ? isUntyped(variable.getInitializer().get())
                   : variable.getParentNode().flatMap(Node::getParentNode).orElse(null) instanceof ForEachStmt loop && isUsedWithoutType(loop.getIterable());
        }
        return declaration instanceof Parameter parameter && parameter.getType().isUnknownType()
               && parameter.getParentNode().flatMap(Node::getParentNode).orElse(null) instanceof MethodCallExpr call
               && call.getScope().isPresent() && isUsedWithoutType(call.getScope().get());
    }

    /** Whether it is a List without a type or what a method of one returns, such as its stream. */
    private static boolean isUsedWithoutType(Expression expr) {
        if (expr instanceof EnclosedExpr enclosed) {return isUsedWithoutType(enclosed.getInner());}
        ResolvedType type = typeOrNull(expr);
        if (isRaw(type)) {return true;}
        return expr instanceof MethodCallExpr call && call.getScope().isPresent() && type != null && type.isReferenceType()
               && !type.asReferenceType().typeParametersValues().isEmpty() && isUsedWithoutType(call.getScope().get());
    }

    /** Whether it is a class that has type parameters, and is used without them. */
    private static boolean isRaw(ResolvedType type) {
        return type != null && type.isReferenceType() && type.asReferenceType().isRawType();
    }

    private static boolean isMethodOfObject(MethodCallExpr call) {
        try {
            return !call.resolve().getReturnType().isTypeVariable();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean isCalculatedAtRuntime(Expression expr) {
        return expr instanceof MethodCallExpr call && call.getScope().filter(scope -> scope.toString().equals(ARITHMETIC)).isPresent();
    }

    private static final String ARITHMETIC = "org.mvel3.interpreter.ArithmeticOps";

    /** The class for {@link OperandRules}, or null if there is none, as for a type of the script. */
    private Class<?> operandClass(ResolvedType type) {
        if (type == null) {return null;}
        if (type.isNull()) {return OperandRules.Null.class;}
        if (type.isPrimitive()) {return org.mvel3.util.ClassUtils.convertPrimitiveNameToType(type.describe());}
        if (type.isArray()) {
            Class<?> component = operandClass(type.asArrayType().getComponentType());
            return component == null ? Object[].class : component.arrayType();
        }
        if (!type.isReferenceType()) {return null;}
        var declaration = type.asReferenceType().getTypeDeclaration().orElse(null);
        if (type.describe().startsWith(org.mvel3.units.ReifiableArrayList.class.getName())) {return List.class;}
        if (declaration != null && declaration.toAst().isPresent()) {return OperandRules.Declared.class;}
        return declaration == null ? null : resolveClassByName(type.asReferenceType().getQualifiedName());
    }

    private ResolvedType bigDecimalType() {
        return context.getFacade().getSymbolSolver().classToResolvedType(java.math.BigDecimal.class);
    }

    private static boolean isBigInteger(ResolvedType type) {
        return "java.math.BigInteger".equals(type.describe());
    }

    private static boolean isDecimal(ResolvedType type) {
        return switch (type.describe()) {
            case "java.math.BigDecimal", "double", "float", "java.lang.Double", "java.lang.Float" -> true;
            default -> false;
        };
    }

    private Expression toBigDecimal(Expression bigInteger) {
        return new MethodCallExpr(runtimeName(), "toBigDecimal", NodeList.nodeList(bigInteger.clone()));
    }

    private ResolvedType typeOfOperand(Expression operand) {
        ResolvedType known = knownResolvedTypes.remove(operand);
        if (known != null) {
            return known;
        }
        try {
            return operand.calculateResolvedType();
        } catch (IllegalStateException | UnsupportedOperationException e) { // the latter for a lambda whose method the solver does not find
            return null;
        }
    }

    public Expression rewrite(BinaryExprTypes binExprTypes) {
        Expression   left      = binExprTypes.left;
        ResolvedType leftType  = binExprTypes.leftType;
        Expression   right     = binExprTypes.right;
        ResolvedType rightType = binExprTypes.rightType;

        Expression rewritten = rewriteOperator(binExprTypes);
        return isComparison(binExprTypes.getBinaryExpr().getOperator())
               ? compareNull(binExprTypes, left, leftType, right, rightType, rewritten) : rewritten;
    }

    private static boolean isComparison(BinaryExpr.Operator op) {
        return op == BinaryExpr.Operator.EQUALS || op == BinaryExpr.Operator.NOT_EQUALS || isOrder(op);
    }

    private static boolean isOrder(BinaryExpr.Operator op) {
        return op == BinaryExpr.Operator.LESS || op == BinaryExpr.Operator.LESS_EQUALS
               || op == BinaryExpr.Operator.GREATER || op == BinaryExpr.Operator.GREATER_EQUALS;
    }

    /**
     * Lets a comparison use null where Java would unbox it: null equals only null, and it is neither less nor greater
     * than anything, so that all four order operators give false.
     *
     * @param comparison the rewritten comparison, or null if it stays as it is
     */
    private Expression compareNull(BinaryExprTypes types, Expression left, ResolvedType leftType,
                                   Expression right, ResolvedType rightType, Expression comparison) {
        BinaryExpr.Operator op = types.getBinaryExpr().getOperator();
        if (leftType == null || rightType == null || leftType.isNull() || rightType.isNull()) {
            return comparison;
        }
        boolean isChanged = types.left != left || types.right != right;
        if (comparison != null && comparison.containsData(NULL_SAFE)) {
            return comparison;
        }
        boolean isCompareTo = comparison instanceof BinaryExpr compared && compared.getLeft() instanceof MethodCallExpr call
                              && call.getNameAsString().equals("compareTo");
        boolean isUnboxed = isCompareTo || isBoxed(leftType) || isBoxed(rightType)
                            || !isOrder(op) && (isBigNumber(leftType) || isBigNumber(rightType)) // compareTo
                            || isChanged && (isAssignableBy(stringType, leftType) || isAssignableBy(stringType, rightType));
        if (!isUnboxed) {
            return comparison;
        }

        List<Expression> nullable = new ArrayList<>();
        if (!leftType.isPrimitive() && !left.isLiteralExpr()) {nullable.add(left);}
        if (!rightType.isPrimitive() && !right.isLiteralExpr()) {nullable.add(right);}
        if (nullable.isEmpty()) {
            return comparison;
        }
        if (nullable.stream().allMatch(Expression::isNameExpr)) {
            Expression value = comparison != null ? comparison
                    : new BinaryExpr(types.left.clone(), types.right.clone(), op);
            return new EnclosedExpr(guardNull(op, nullable, value));
        }
        // anything but a variable must not be evaluated twice
        if (isCompareTo && !(isPlainValue(leftType) && isPlainValue(rightType)) && isComparableObject(leftType) && isComparableObject(rightType)) {
            if (!isOrder(op)) {
                Expression isSame = new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "sameOrder", new NodeList<>(left.clone(), right.clone()));
                return op == BinaryExpr.Operator.EQUALS ? isSame : new UnaryExpr(isSame, UnaryExpr.Operator.LOGICAL_COMPLEMENT);
            }
        } else if (!isPlainValue(leftType) || !isPlainValue(rightType)) {
            return comparison;
        }
        if (isOrder(op)) {
            return new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "relational",
                    new NodeList<>(left.clone(), new StringLiteralExpr(op.asString()), right.clone()));
        }
        Expression equal = new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "equal",
                new NodeList<>(left.clone(), right.clone()));
        return op == BinaryExpr.Operator.EQUALS ? equal : new UnaryExpr(equal, UnaryExpr.Operator.LOGICAL_COMPLEMENT);
    }

    private static Expression guardNull(BinaryExpr.Operator op, List<Expression> names, Expression comparison) {
        boolean isNotEqual = op == BinaryExpr.Operator.NOT_EQUALS;
        if (isOrder(op) || names.size() == 1) {
            // x != null && y != null && x < y, or x == null || x != 1
            BinaryExpr.Operator join = isNotEqual ? BinaryExpr.Operator.OR : BinaryExpr.Operator.AND;
            Expression          test = null;
            for (Expression name : names) {
                Expression check = nullCheck(name, isNotEqual);
                test = test == null ? check : new BinaryExpr(test, check, join);
            }
            return new BinaryExpr(test, comparison, join);
        }
        Expression left  = names.get(0);
        Expression right = names.get(1);
        return new ConditionalExpr(
                new BinaryExpr(nullCheck(left, true), nullCheck(right, true), BinaryExpr.Operator.OR),
                new BinaryExpr(nullCheck(left, !isNotEqual), nullCheck(right, !isNotEqual),
                               isNotEqual ? BinaryExpr.Operator.OR : BinaryExpr.Operator.AND),
                comparison);
    }

    private static Expression nullCheck(Expression name, boolean isNull) {
        return new BinaryExpr(name.clone(), new NullLiteralExpr(),
                              isNull ? BinaryExpr.Operator.EQUALS : BinaryExpr.Operator.NOT_EQUALS);
    }

    private boolean isBoxed(ResolvedType type) {
        return type.isReferenceType()
               && (isNumericType(type) || type.asReferenceType().getQualifiedName().equals("java.lang.Boolean"));
    }

    private static boolean isBigNumber(ResolvedType type) {
        return type.isReferenceType() && Set.of("java.math.BigDecimal", "java.math.BigInteger")
                                            .contains(type.asReferenceType().getQualifiedName());
    }

    /** Whether it is a literal that is known to be a number, such as "5". */
    private static boolean isNumberText(Expression expr) {
        if (!expr.isStringLiteralExpr()) {
            return false;
        }
        try {
            new java.math.BigDecimal(expr.asStringLiteralExpr().asString());
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Whether Java can compare a big number with the other type only after converting both. */
    private static boolean needsWiderType(ResolvedType big, ResolvedType other) {
        if (!isBigNumber(big)) {
            return false;
        }
        String  name       = other.describe();
        boolean isFraction = Set.of("float", "double", "java.lang.Float", "java.lang.Double").contains(name);
        return isBigNumber(other) && !name.equals(big.describe())
               || name.equals("java.lang.Byte")
               || isFraction && big.describe().equals("java.math.BigInteger");
    }

    /** Whether values of the type can be numbers, which is only known when the code runs. */
    private static boolean isObject(ResolvedType type) {
        return type != null && type.isReferenceType()
               && Set.of("java.lang.Object", "java.lang.Number", "java.lang.Comparable", "java.io.Serializable", "java.lang.constant.Constable")
                     .contains(type.asReferenceType().getQualifiedName());
    }

    /** Whether the runtime compares values of the type as the compiled code does. */
    private boolean isPlainValue(ResolvedType type) {
        return type.isPrimitive() || isBoxed(type) || isBigNumber(type)
               || type.isReferenceType() && type.asReferenceType().getQualifiedName().equals("java.lang.String");
    }

    /** The methods of ArithmeticOps for values whose types are only known when the code runs. */
    private static final Map<BinaryExpr.Operator, String> NUMBER_METHODS = Map.of(
            BinaryExpr.Operator.PLUS, "add", BinaryExpr.Operator.MINUS, "subtract", BinaryExpr.Operator.MULTIPLY, "multiply",
            BinaryExpr.Operator.DIVIDE, "divide", BinaryExpr.Operator.REMAINDER, "modulo", BinaryExpr.Operator.BINARY_AND, "bitAnd",
            BinaryExpr.Operator.BINARY_OR, "bitOr", BinaryExpr.Operator.XOR, "bitXor");

    private static final Map<BinaryExpr.Operator, String> SHIFT_METHODS = Map.of(
            BinaryExpr.Operator.LEFT_SHIFT, "shiftLeft", BinaryExpr.Operator.SIGNED_RIGHT_SHIFT, "shiftRight",
            BinaryExpr.Operator.UNSIGNED_RIGHT_SHIFT, "unsignedShiftRight");

    private static boolean canBeNumber(Expression expr, ResolvedType type) {
        return type != null && (CoerceRewriter.isNumber(type) || isObject(type) && isUntyped(expr));
    }

    /** @param isNumber whether the result is a number, and not a text or a boolean */
    private static Expression calculateAtRuntime(String method, boolean isNumber, Expression... operands) {
        NodeList<Expression> arguments = new NodeList<>();
        for (Expression operand : operands) {arguments.add(operand.clone());}
        Expression call = new MethodCallExpr(new NameExpr(ARITHMETIC), method, arguments);
        return isNumber ? new EnclosedExpr(new CastExpr(new ClassOrInterfaceType(null, "Number"), call)) : call;
    }

    private static boolean isShift(BinaryExpr.Operator operator) {
        return operator == BinaryExpr.Operator.LEFT_SHIFT || operator == BinaryExpr.Operator.SIGNED_RIGHT_SHIFT
               || operator == BinaryExpr.Operator.UNSIGNED_RIGHT_SHIFT;
    }

    private Expression rewriteOperator(BinaryExprTypes binExprTypes) {
        if (isShift(binExprTypes.binaryExpr.getOperator()) && isBigInteger(binExprTypes.rightType)
            && unboxedName(binExprTypes.leftType) != null) { // 7 << 2I
            Expression distance = new MethodCallExpr(new EnclosedExpr(binExprTypes.right.clone()), "intValue");
            return new BinaryExpr(binExprTypes.left.clone(), distance, binExprTypes.binaryExpr.getOperator());
        }
        Expression originalLeft  = binExprTypes.left;
        Expression originalRight = binExprTypes.right;
        Expression left = binExprTypes.left;
        ResolvedType leftType = binExprTypes.leftType;

        Expression right = binExprTypes.right;
        ResolvedType rightType = binExprTypes.rightType;

        boolean isLeftTypeString = isAssignableBy(stringType, leftType);
        boolean isRightTypeString = isAssignableBy(stringType, rightType);

        if ((isLeftTypeString || isRightTypeString) &&
            (binExprTypes.getBinaryExpr().getOperator() != BinaryExpr.Operator.EQUALS &&
            binExprTypes.getBinaryExpr().getOperator() != BinaryExpr.Operator.NOT_EQUALS)) {
            if (binExprTypes.getBinaryExpr().getOperator() != BinaryExpr.Operator.PLUS) {
                return rewriteObjectRelational(binExprTypes);
            }
            return null; // becuase Java has expected behaviour for + and Strings it is left as is,
                         // nor is the behaviour of other operators changed.
                         // Unless it's an '==' operator
        }

        Expression coerced;
        BinaryExpr.Operator op = binExprTypes.getBinaryExpr().getOperator();
        if (isComparison(op) && leftType != null && rightType != null
            && (needsWiderType(leftType, rightType) || needsWiderType(rightType, leftType)
                || isObject(leftType) && isPlainValue(rightType) || isPlainValue(leftType) && isObject(rightType)
                || !isOrder(op) && isLeftTypeString && isBigNumber(rightType)
                || !isOrder(op) && isLeftTypeString && isStandardNumericType(rightType) && !isNumberText(left)
                || !isOrder(op) && isRightTypeString && isStandardNumericType(leftType) && !isNumberText(right))) {
            // the types are known only when it runs, or neither can hold the value of the other
            Expression result = isOrder(op) ? rewriteObjectRelational(binExprTypes) : rewriteReferenceEquality(binExprTypes, left, right);
            if (result != null) {
                result.setData(NULL_SAFE, true);
                return result;
            }
        }

        // A BigInteger and a number with decimals are calculated and compared as BigDecimals.
        if (isBigInteger(leftType) && isDecimal(rightType)) {
            left     = toBigDecimal(left);
            leftType = bigDecimalType();
            binExprTypes.setLeft(left, leftType);
            binExprTypes.binaryExpr.setLeft(left);
        } else if (isBigInteger(rightType) && isDecimal(leftType)) {
            right     = toBigDecimal(right);
            rightType = bigDecimalType();
            binExprTypes.setRight(right, rightType);
            binExprTypes.binaryExpr.setRight(right);
        }

        String helper = canBeNumber(left, leftType) && canBeNumber(right, rightType) && (isObject(leftType) || isObject(rightType)) ? NUMBER_METHODS.getOrDefault(op, SHIFT_METHODS.get(op)) : null;
        if (helper != null) {
            // What number it is, is only known when the code runs.
            return calculateAtRuntime(helper, CoerceRewriter.isNumber(leftType) && CoerceRewriter.isNumber(rightType)
                                              || op != BinaryExpr.Operator.PLUS && !(op == BinaryExpr.Operator.BINARY_AND
                                                 || op == BinaryExpr.Operator.BINARY_OR || op == BinaryExpr.Operator.XOR), left, right);
        }

        if (isStandardNumericType(leftType) && isStandardNumericType(rightType)) {
            // Java handles numeric promotion (int→double, etc.) automatically.
            // Don't coerce — narrowing (Double→int) causes wrong results (e.g. integer division, or 1 == 1.5).
        } else if ((coerced = coercer.coerce(rightType, right, leftType)) != null)  {
            right     = coerced;
            rightType = leftType;
            binExprTypes.setRight(right, rightType);
            binExprTypes.binaryExpr.setRight(right);
        } else if ((coerced = coercer.coerce(leftType, left, rightType)) != null)  {
            left     = coerced;
            leftType = rightType;
            binExprTypes.setLeft(left, leftType);
            binExprTypes.binaryExpr.setLeft(left);
        }

        Expression rewritten = overloader.overload(leftType, left, right, binExprTypes.binaryExpr.getOperator(), rightType);
        if (rewritten == null) {
            rewritten = rewriteReferenceEquality(binExprTypes, originalLeft, originalRight);
        }
        if (rewritten == null) {
            rewritten = rewriteObjectRelational(binExprTypes);
        }
        return rewritten;
    }


    private Expression tryRewriteEnumOrChain(BinaryExpr binExpr) {
        List<Expression> leaves = new ArrayList<>();
        collectEnumOrChainOriginals(binExpr, leaves);
        String enumTypeName = null;
        for (Expression leaf : leaves) {
            ResolvedType leafType;
            try {
                leafType = leaf.calculateResolvedType();
            } catch (Exception e) {
                return null;
            }
            if (!isEnum(leafType)) {
                return null;
            }
            String typeName = leafType.asReferenceType().getQualifiedName();
            if (enumTypeName == null) {
                enumTypeName = typeName;
            } else if (!enumTypeName.equals(typeName)) {
                return null;
            }
        }
        NodeList<Expression> cloned = new NodeList<>();
        for (Expression leaf : leaves) {
            cloned.add(leaf.clone());
        }
        return new MethodCallExpr(
                new NameExpr("EnumSet"),
                "of",
                cloned);
    }

    private void collectEnumOrChainOriginals(BinaryExpr expr, List<Expression> constants) {
        Expression left = expr.getLeft();
        if (left instanceof BinaryExpr leftBin
            && leftBin.getOperator() == BinaryExpr.Operator.BINARY_OR) {
            collectEnumOrChainOriginals(leftBin, constants);
        } else {
            constants.add(left);
        }
        constants.add(expr.getRight());
    }


    private Expression rewriteObjectRelational(BinaryExprTypes binExprTypes) {
        BinaryExpr.Operator op = binExprTypes.getBinaryExpr().getOperator();
        if (op != BinaryExpr.Operator.GREATER && op != BinaryExpr.Operator.GREATER_EQUALS
                && op != BinaryExpr.Operator.LESS && op != BinaryExpr.Operator.LESS_EQUALS) {
            return null;
        }

        ResolvedType leftType = binExprTypes.leftType;
        ResolvedType rightType = binExprTypes.rightType;
        if (leftType == null || rightType == null) {
            return null;
        }
        if (!isObject(leftType) && !isObject(rightType) && !needsWiderType(leftType, rightType) && !needsWiderType(rightType, leftType)
            && !(isComparableObject(leftType) && isComparableObject(rightType))) {
            return null;
        }

        return new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "relational",
                new NodeList<>(binExprTypes.left.clone(), new StringLiteralExpr(op.asString()), binExprTypes.right.clone()));
    }

    /** Whether it is an object, such as a String or a date, for which Java has no order operators. */
    private boolean isComparableObject(ResolvedType type) {
        if (!type.isReferenceType() || isNumericType(type)) {return false;}
        String name = type.asReferenceType().getQualifiedName();
        if (type.asReferenceType().getTypeDeclaration().filter(declaration -> declaration.isEnum()).isPresent()) {return true;}
        return !name.equals("java.lang.Boolean")
               && type.asReferenceType().getAllAncestors().stream().anyMatch(a -> a.getQualifiedName().equals("java.lang.Comparable"));
    }

    /** Marks a comparison that works for null as it is. */
    private static final com.github.javaparser.ast.DataKey<Boolean> NULL_SAFE = new com.github.javaparser.ast.DataKey<>() {};

    private Expression rewriteReferenceEquality(BinaryExprTypes binExprTypes, Expression... originalOperands) {
        BinaryExpr.Operator op = binExprTypes.getBinaryExpr().getOperator();
        if (op != BinaryExpr.Operator.EQUALS && op != BinaryExpr.Operator.NOT_EQUALS) {
            return null;
        }

        ResolvedType leftType = binExprTypes.leftType;
        ResolvedType rightType = binExprTypes.rightType;

        if ((leftType == null || leftType.isPrimitive()) && (rightType == null || rightType.isPrimitive())) {
            return null;
        }

        // Keep == when Java applies numeric promotion (e.g. Long == int). That needs both sides numeric
        // and at least one primitive; otherwise == is a reference comparison (Integer == Integer)
        // or does not compile (Object == char).
        if (isNumericType(leftType) && isNumericType(rightType)
                && (leftType.isPrimitive() || rightType.isPrimitive())) {
            return null;
        }

        Expression left = binExprTypes.left;
        Expression right = binExprTypes.right;

        if (left instanceof NullLiteralExpr || right instanceof NullLiteralExpr) {
            return null;
        }

        if (isEnum(leftType) || isEnum(rightType)) {
            return null;
        }

        // Objects.equals finds no two numbers of different types equal
        boolean isMixed = leftType != null && rightType != null
                          && (isObject(leftType) || isPlainValue(leftType)) && (isObject(rightType) || isPlainValue(rightType))
                          && (isObject(leftType) || !leftType.describe().equals(rightType.describe()));
        MethodCallExpr equalsCall = isMixed
                ? new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "equal",
                                     new NodeList<>(left.clone(), right.clone()))
                : new MethodCallExpr(new NameExpr("java.util.Objects"), "equals",
                                     new NodeList<>(left.clone(), right.clone()));

        Expression result = op == BinaryExpr.Operator.NOT_EQUALS
                            ? new UnaryExpr(equalsCall, UnaryExpr.Operator.LOGICAL_COMPLEMENT) : equalsCall;
        if (left == originalOperands[0] && right == originalOperands[1]) {
            result.setData(NULL_SAFE, true); // a coerced operand may have been unboxed
        }
        return result;
    }

    private boolean isEnum(ResolvedType type) {
        return type != null && type.isReferenceType()
                && type.asReferenceType().getTypeDeclaration().isPresent()
                && type.asReferenceType().getTypeDeclaration().get().isEnum();
    }

    private static final Set<String> NUMERIC_BOX_TYPES = Set.of(
            "java.lang.Byte", "java.lang.Short", "java.lang.Integer",
            "java.lang.Long", "java.lang.Float", "java.lang.Double",
            "java.lang.Character");

    private boolean isNumericType(ResolvedType type) {
        if (type == null) return false;
        if (type.isPrimitive()) return true;
        if (type.isReferenceType()) {
            String qname = type.asReferenceType().getQualifiedName();
            return NUMERIC_BOX_TYPES.contains(qname);
        }
        return false;
    }

    private boolean isStandardNumericType(ResolvedType type) {
        if (type == null) {return false;}
        if (type.isPrimitive()) {return type.asPrimitive().isNumeric();}
        if (type.isReferenceType()) {
            String qname = type.asReferenceType().getQualifiedName();
            return NUMERIC_BOX_TYPES.contains(qname);
        }
        return false;
    }


    public static boolean isAssignableBy(ResolvedType target, ResolvedType source) {
        if (target.isNumericType() && source.isNumericType()) {
            return true; // leave javac to pick up widenning issues
        }
        if (!source.isNull() && target.isAssignableBy(source)) {
            return true;
        }

        return false;
    }


    public static List<Expression> getArgumentsWithUnwrap(Expression e) {
        List<Expression> children = new ArrayList<>();
        if (!e.isEnclosedExpr()) {
            children.add(e);
        } else {
            // unwrap unneeded ()
            e.getChildNodes().stream()
              .map(Expression.class::cast)
              .forEach(children::add);
        }
        return children;
    }

    // Generated node may not have a parent, so temporarily add the node to its parent BlockStmt, so that maybeRewriteToGetter can resolve its type.
    private Node maybeRewriteToGetterWithParentBlockStmt(FieldAccessExpr fieldAccess, Node originalNode) {
        Optional<BlockStmt> blockStmtOpt = originalNode.findAncestor(BlockStmt.class);
        if (blockStmtOpt.isEmpty()) {
            return fieldAccess;
        }
        BlockStmt blockStmt = blockStmtOpt.get();
        ExpressionStmt tempStmt = new ExpressionStmt(fieldAccess);
        try {
            blockStmt.addStatement(tempStmt);
            return maybeRewriteToGetter(fieldAccess);
        } finally {
            blockStmt.remove(tempStmt);
        }
    }

    /** The name of a class as a value, such as <code>x = Outer.Inner</code>, stands for the class object. */
    private boolean maybeRewriteToClass(FieldAccessExpr n) {
        Node parent = n.getParentNode().orElse(null);
        boolean isValue = parent instanceof MethodCallExpr call && call.getArguments().stream().anyMatch(a -> a == n)
                          || parent instanceof VariableDeclarator declarator && declarator.getInitializer().orElse(null) == n
                          || parent instanceof AssignExpr assign && assign.getValue() == n;
        if (!isValue) {
            return false;
        }
        Expression root = n;
        while (root instanceof FieldAccessExpr access) {
            root = access.getScope();
        }
        if (!root.isNameExpr() || declaredVars.containsKey(root.asNameExpr().getNameAsString())) {
            return false;
        }
        Class<?> cls = resolveClassByName(n.toString());
        if (cls == null) {
            Class<?> outer = null;
            try {
                outer = resolveClassByName(n.getScope().calculateResolvedType().describe());
            } catch (RuntimeException | StackOverflowError e) {
                // a package or an unknown name
            }
            if (outer == null) {
                return false;
            }
            String name = n.getNameAsString();
            if (Arrays.stream(outer.getFields()).anyMatch(field -> field.getName().equals(name))) {
                return false;
            }
            cls = Arrays.stream(outer.getClasses()).filter(c -> c.getSimpleName().equals(name)).findFirst().orElse(null);
        }
        if (cls == null || cls.getCanonicalName() == null) {
            return false;
        }
        n.replace(new com.github.javaparser.ast.expr.ClassExpr(new ClassOrInterfaceType(null, cls.getCanonicalName())));
        return true;
    }

    public Node maybeRewriteToGetter(FieldAccessExpr n) {
        if (isTypeName(n.getScope())) {
            return n; // a static field or a nested type, such as Map.Entry
        }
        rewriteNode(n.getScope());

        MethodCallExpr methodCallExpr = null;

        ResolvedType type;
        try {
            type = n.getScope().calculateResolvedType();
        } catch (Exception e) {
            // It cannot be known if 'n' is a package which cannot be resolved or a package.
            // This is a ugly way to simply do nothing if it doesn't resolve and it's assumed (maybe wrongly) it was a
            // package, instead of some other failure.
            return n;
        }
        Expression arg = null;
        try {
            MethodUsage getter = null;
            if (isAssignableBy(mapType, type)) {
                getter = mapGetMethod;
                arg    = new StringLiteralExpr(n.getNameAsString());
            } else {
                getter = getMethod("get", n, 0);
            }

            methodCallExpr = createGetterMethodCallExpr(n, getter, arg);
        } catch (Exception e) {
            // as per catch above, if it's a package, it will fail.
        }

        if (methodCallExpr != null) {
            rewriteNode(methodCallExpr);
        }

        return methodCallExpr;
    }

    /** Java refuses a test that can only be false, and the test of a primitive. Here both have an answer. */
    private void rewriteInstanceOf(InstanceOfExpr instanceOf) {
        ResolvedType type = instanceOf.getExpression().calculateResolvedType();
        Class<?>     valueClass = classOf(type);
        ResolvedType testedType = context.getFacade().convertToUsage(instanceOf.getType());
        Class<?>     tested = classOf(testedType);
        // Before Java 21 a pattern could not be of a type that every value has anyway.
        boolean isAlways = instanceOf.getPattern().filter(PatternExpr::isTypePatternExpr).isPresent()
                           && (valueClass != null && tested != null ? tested.isAssignableFrom(valueClass)
                                                                    : type.describe().equals(testedType.describe()))
                           && instanceOf.getType().asString().indexOf('<') < 0;
        if (type.isPrimitive() || isAlways || !isCastPossible(valueClass, tested)) {
            Expression value = instanceOf.getExpression();
            instanceOf.setExpression(new EnclosedExpr(new CastExpr(new ClassOrInterfaceType(null, "Object"), value.clone())));
        }
    }

    private Class<?> classOf(ResolvedType type) {
        return type.isReferenceType() ? resolveClassByName(type.asReferenceType().getQualifiedName()) : null;
    }

    private static boolean isCastPossible(Class<?> from, Class<?> to) {
        if (from == null || to == null || from.isAssignableFrom(to) || to.isAssignableFrom(from)) {
            return true;
        }
        return from.isInterface() && !java.lang.reflect.Modifier.isFinal(to.getModifiers())
               || to.isInterface() && !java.lang.reflect.Modifier.isFinal(from.getModifiers());
    }

    /** Whether the expression is the name of a type, and not of a variable or property. */
    private boolean isTypeName(Expression expr) {
        String name = qualifiedName(expr);
        if (name == null) {
            return false;
        }
        String first = name.split("\\.")[0];
        if (declaredVars.containsKey(first) || context.getInputs().contains(first)
            || context.getEvaluatorInfo().allVars().containsKey(first)
            || withContextName != null && withContextName.getNameAsString().equals(first)) {
            return false;
        }
        if (rootObjectType != null && hasProperty(rootObjectType, first)) {
            return false;
        }
        if (expr instanceof NameExpr) {
            try {
                // A name that is a value resolves as one: the context, a field of the generated class.
                return !context.getFacade().solve((NameExpr) expr).isSolved()
                       && context.getFacade().getType(expr).isReferenceType();
            } catch (RuntimeException e) {
                return false;
            }
        }
        if (expr instanceof FieldAccessExpr nested && isTypeName(nested.getScope())) {
            ResolvedType outer = nested.getScope().calculateResolvedType();
            return outer.isReferenceType()
                   && outer.asReferenceType().getTypeDeclaration().map(d -> hasInternalType(d, nested.getNameAsString())).orElse(false);
        }
        return context.getTypeSolver().tryToSolveType(name).isSolved();
    }

    /** The text of a name with or without dots, or null for any other expression. */
    private static String qualifiedName(Expression expr) {
        if (expr instanceof NameExpr nameExpr) {
            return nameExpr.getNameAsString();
        }
        if (expr instanceof FieldAccessExpr access) {
            String scope = qualifiedName(access.getScope());
            return scope == null ? null : scope + "." + access.getNameAsString();
        }
        return null;
    }

    private static boolean hasInternalType(ResolvedReferenceTypeDeclaration declaration, String name) {
        try {
            return declaration.hasInternalType(name);
        } catch (UnsupportedOperationException e) {
            return false; // some type declarations do not support internal types
        }
    }

    private boolean hasProperty(ResolvedType type, String name) {
        ResolvedReferenceTypeDeclaration declaration = type.asReferenceType().getTypeDeclaration().orElse(null);
        return declaration != null && (isPublicField(declaration, name) || findGetterSetter("get", name, 0, declaration) != null);
    }

    private static MethodCallExpr createGetterMethodCallExpr(FieldAccessExpr n, MethodUsage getter, Expression arg) {
        if (getter != null) {
            MethodCallExpr methodCallExpr = new MethodCallExpr(getter.getName());
            if (arg != null) {
                methodCallExpr.addArgument(arg);
            }
            methodCallExpr.setScope(n.getScope());
            n.replace(methodCallExpr);

            return methodCallExpr;
        }
        return null;
    }

    private Expression buildFieldAccessExpression(Expression safeScope, String fieldName, Node originalNode) {
        FieldAccessExpr fieldAccess = new FieldAccessExpr(safeScope, fieldName);
        Node maybeGetter = maybeRewriteToGetterWithParentBlockStmt(fieldAccess, originalNode);
        if (maybeGetter instanceof Expression) {
            return (Expression) maybeGetter;
        }
        return fieldAccess;
    }

    /** Whether a conditional expression in place of the node would take in what follows the node. */
    private static boolean needsParentheses(Node node) {
        Node parent = node.getParentNode().orElse(null);
        return parent instanceof FieldAccessExpr
               || parent instanceof MethodCallExpr call && call.getScope().orElse(null) == node
               || parent instanceof MethodReferenceExpr
               || parent instanceof ArrayAccessExpr access && access.getName() == node
               || parent instanceof BinaryExpr
               || parent instanceof UnaryExpr
               || parent instanceof CastExpr
               || parent instanceof InstanceOfExpr
               || parent instanceof ConditionalExpr conditional && conditional.getCondition() == node;
    }

    private Expression wrapNullSafe(Expression scopeExpression, Function<Expression, Expression> onNotNull) {
        return wrapNullSafeInternal(scopeExpression.clone(), onNotNull);
    }

    private Expression wrapNullSafeInternal(Expression currentScope, Function<Expression, Expression> onNotNull) {
        if (isNullSafeConditional(currentScope)) {
            ConditionalExpr conditionalExpr = (ConditionalExpr) currentScope;
            Expression wrappedThen = wrapNullSafeInternal(conditionalExpr.getThenExpr().clone(), onNotNull);
            return new ConditionalExpr(
                conditionalExpr.getCondition().clone(),
                wrappedThen,
                conditionalExpr.getElseExpr().clone()
            );
        }

        Expression conditionScope = currentScope.clone();
        BinaryExpr condition = new BinaryExpr(
            conditionScope,
            new NullLiteralExpr(),
            BinaryExpr.Operator.NOT_EQUALS
        );
        Expression thenExpr = onNotNull.apply(currentScope);
        return new ConditionalExpr(
            condition,
            thenExpr,
            new NullLiteralExpr()
        );
    }

    private boolean isNullSafeConditional(Expression expression) {
        if (!(expression instanceof ConditionalExpr)) {
            return false;
        }
        ConditionalExpr conditionalExpr = (ConditionalExpr) expression;
        if (!isNullLiteralExpression(conditionalExpr.getElseExpr())) {
            return false;
        }
        if (!(conditionalExpr.getCondition() instanceof BinaryExpr)) {
            return false;
        }
        BinaryExpr condition = (BinaryExpr) conditionalExpr.getCondition();
        if (condition.getOperator() != BinaryExpr.Operator.NOT_EQUALS) {
            return false;
        }
        return condition.getRight() instanceof NullLiteralExpr || condition.getLeft() instanceof NullLiteralExpr;
    }

    private boolean isNullLiteralExpression(Expression expression) {
        if (expression == null) {
            return false;
        }
        if (expression.isNullLiteralExpr()) {
            return true;
        }
        if (expression instanceof EnclosedExpr) {
            return isNullLiteralExpression(((EnclosedExpr) expression).getInner());
        }
        return false;
    }

    /** Replaces the forms of an index that Java does not have: <code>scores[^1]</code> and <code>scores[$ - 1]</code>. */
    private void rewriteIndex(ArrayAccessExpr access, ResolvedType type) {
        if (access.getIndex() instanceof org.mvel3.parser.ast.expr.FromEndExpr fromEnd) {
            rewriteNode(fromEnd.getOperand());
            Expression size = type.isArray()
                    ? new FieldAccessExpr(access.getName().clone(), "length")
                    : new MethodCallExpr(access.getName().clone(), "size");
            access.setIndex(new BinaryExpr(size, fromEnd.getOperand().clone(), BinaryExpr.Operator.MINUS));
            return;
        }
        Expression index = resolveEndPositionInIndex(access.getIndex(), access.getName(), "size", type.isArray());
        if (index != access.getIndex()) {
            access.setIndex(index);
        }
        rewriteNode(access.getIndex());
    }

    public Node rewriteArrayAccessExpr(ArrayAccessExpr n) {
        if (n.getParentNode().get() instanceof AssignExpr && ((AssignExpr) n.getParentNode().get()).getTarget() == n) {
            return n;
        }

        rewriteNode(n.getName());
        castToElements(n.getName());

        ResolvedType resolvedType = n.getName().calculateResolvedType();

        if (n.getIndex() instanceof org.mvel3.parser.ast.expr.RangeExpr rangeExpr) {
            return rewriteSliceAccess(n, rangeExpr, resolvedType);
        }

        boolean isString = resolvedType.isReferenceType() &&
                           resolvedType.asReferenceType().getQualifiedName().equals("java.lang.String");
        boolean isArray = resolvedType.isArray();
        String sizeMethod = isString ? "length" : "size";

        if (n.getIndex() instanceof org.mvel3.parser.ast.expr.FromEndExpr fromEnd) {
            Expression sizeExpr = isArray
                    ? new FieldAccessExpr(n.getName().clone(), "length")
                    : new MethodCallExpr(n.getName().clone(), sizeMethod);
            rewriteNode(fromEnd.getOperand());
            Expression resolved = new BinaryExpr(sizeExpr, fromEnd.getOperand().clone(), BinaryExpr.Operator.MINUS);
            if (isArray) {
                n.setIndex(resolved);
                return null;
            }
            String         accessMethod   = isString ? "charAt" : "get";
            MethodCallExpr methodCallExpr = new MethodCallExpr(accessMethod, resolved);
            methodCallExpr.setScope(n.getName());
            n.replace(methodCallExpr);
            return methodCallExpr;
        }

        Expression index = resolveEndPositionInIndex(n.getIndex(), n.getName(), sizeMethod, isArray);
        if (index != n.getIndex()) {
            n.setIndex(index);
        }
        rewriteNode(index);
        index = n.getIndex();

        if (resolvedType.isArray()) {
            return null;
        }

        if (isString) {
            MethodCallExpr methodCallExpr = new MethodCallExpr("charAt", index);
            methodCallExpr.setScope(n.getName());
            n.replace(methodCallExpr);
            return methodCallExpr;
        }

        MethodCallExpr methodCallExpr = new MethodCallExpr("get", index);
        methodCallExpr.setScope(n.getName());

        n.replace(methodCallExpr);
        return methodCallExpr;
    }

    private Node rewriteSliceAccess(ArrayAccessExpr n, org.mvel3.parser.ast.expr.RangeExpr rangeExpr, ResolvedType resolvedType) {
        rangeExpr.getLeft().ifPresent(this::rewriteNode);
        rangeExpr.getRight().ifPresent(this::rewriteNode);
        rangeExpr.getStep().ifPresent(this::rewriteNode);

        boolean isString = resolvedType.isReferenceType() &&
                           resolvedType.asReferenceType().getQualifiedName().equals("java.lang.String");
        boolean isArray = resolvedType.isArray();

        String sizeMethod = isString ? "length" : "size";

        boolean hasLeft  = rangeExpr.getLeft().isPresent();
        boolean hasRight = rangeExpr.getRight().isPresent();
        boolean hasStep  = rangeExpr.getStep().isPresent();

        if (!hasLeft && !hasRight && !hasStep && !isString && !isArray) {
            if (context.getUnit() != null) {
                context.getUnit().addImport("java.util.ArrayList");
            }
            ObjectCreationExpr fullCopy = new ObjectCreationExpr(
                    null,
                    new ClassOrInterfaceType(null, "ArrayList").setDiamondOperator(),
                    new NodeList<>(n.getName().clone()));
            n.replace(fullCopy);
            return fullCopy;
        }

        Expression sizeExpr = isArray
                              ? new FieldAccessExpr(n.getName().clone(), "length")
                              : new MethodCallExpr(n.getName().clone(), sizeMethod);

        Expression begin = hasLeft
                           ? resolveSliceBound(rangeExpr.getLeft().get().clone(), n.getName(), sizeMethod, isArray)
                           : new IntegerLiteralExpr("0");

        Expression rawEnd;
        if (!hasRight) {
            rawEnd = sizeExpr.clone();
        } else {
            rawEnd = resolveSliceBound(rangeExpr.getRight().get().clone(), n.getName(), sizeMethod, isArray);
        }

        if (hasStep) {
            return rewriteStepSlice(n, begin, rawEnd, rangeExpr.getStep().get().clone(), rangeExpr.isInclusive(), isString);
        }

        Expression endIndex = (!hasRight || !rangeExpr.isInclusive()) ? rawEnd : inclusiveEndIndex(rawEnd);

        if (isArray) {
            MethodCallExpr copyOfRange = new MethodCallExpr(
                    new NameExpr("java.util.Arrays"), "copyOfRange",
                    new NodeList<>(n.getName().clone(), begin, endIndex));
            n.replace(copyOfRange);
            return copyOfRange;
        }

        if (isString) {
            MethodCallExpr substringCall = new MethodCallExpr(n.getName().clone(), "substring", new NodeList<>(begin, endIndex));
            n.replace(substringCall);
            return substringCall;
        } else {
            if (context.getUnit() != null) {
                context.getUnit().addImport("java.util.ArrayList");
            }
            MethodCallExpr subListCall = new MethodCallExpr(n.getName().clone(), "subList", new NodeList<>(begin, endIndex));
            ObjectCreationExpr newArrayList = new ObjectCreationExpr(
                    null,
                    new ClassOrInterfaceType(null, "ArrayList").setDiamondOperator(),
                    new NodeList<>(subListCall));
            n.replace(newArrayList);
            return newArrayList;
        }
    }

    private void rewriteSliceAssign(AssignExpr assignExpr, ArrayAccessExpr arrayAccessor,
                                    org.mvel3.parser.ast.expr.RangeExpr rangeExpr, ResolvedType resolvedType) {
        rangeExpr.getLeft().ifPresent(this::rewriteNode);
        rangeExpr.getRight().ifPresent(this::rewriteNode);

        String sizeMethod = "size";

        boolean hasLeft  = rangeExpr.getLeft().isPresent();
        boolean hasRight = rangeExpr.getRight().isPresent();

        Expression begin = hasLeft
                           ? resolveSliceBound(rangeExpr.getLeft().get().clone(), arrayAccessor.getName(), sizeMethod, false)
                           : new IntegerLiteralExpr("0");

        Expression rawEnd;
        if (!hasRight) {
            rawEnd = new MethodCallExpr(arrayAccessor.getName().clone(), sizeMethod);
        } else {
            rawEnd = resolveSliceBound(rangeExpr.getRight().get().clone(), arrayAccessor.getName(), sizeMethod, false);
        }

        Expression endIndex = (!hasRight || !rangeExpr.isInclusive()) ? rawEnd : inclusiveEndIndex(rawEnd);

        if (context.getUnit() != null) {
            context.getUnit().addImport("org.mvel3.util.MvelCollections");
        }

        MethodCallExpr sliceAssignCall = new MethodCallExpr(
                new NameExpr("MvelCollections"), "sliceAssign",
                new NodeList<>(arrayAccessor.getName().clone(), begin, endIndex, assignExpr.getValue().clone()));
        assignExpr.replace(sliceAssignCall);
    }


    private Expression inclusiveEndIndex(Expression end) {
        if (end instanceof IntegerLiteralExpr literal) {
            return new IntegerLiteralExpr(String.valueOf(Integer.parseInt(literal.getValue()) + 1));
        }
        return new BinaryExpr(end.clone(), new IntegerLiteralExpr("1"), BinaryExpr.Operator.PLUS);
    }


    private Expression resolveSliceBound(Expression expr, Expression target, String sizeMethod, boolean isArray) {
        if (expr instanceof org.mvel3.parser.ast.expr.FromEndExpr fromEnd) {
            Expression operand = fromEnd.getOperand();
            Expression size = isArray
                              ? new FieldAccessExpr(target.clone(), "length")
                              : new MethodCallExpr(target.clone(), sizeMethod);
            return new BinaryExpr(size, operand.clone(), BinaryExpr.Operator.MINUS);
        }
        if (expr instanceof org.mvel3.parser.ast.expr.EndPositionExpr) {
            return isArray
                   ? new FieldAccessExpr(target.clone(), "length")
                   : new MethodCallExpr(target.clone(), sizeMethod);
        }
        return expr;
    }


    private Expression resolveEndPositionInIndex(Expression expr, Expression target, String sizeMethod, boolean isArray) {
        if (expr instanceof org.mvel3.parser.ast.expr.EndPositionExpr) {
            return isArray
                   ? new FieldAccessExpr(target.clone(), "length")
                   : new MethodCallExpr(target.clone(), sizeMethod);
        }
        if (expr instanceof BinaryExpr bin) {
            Expression left  = resolveEndPositionInIndex(bin.getLeft(), target, sizeMethod, isArray);
            Expression right = resolveEndPositionInIndex(bin.getRight(), target, sizeMethod, isArray);
            if (left != bin.getLeft() || right != bin.getRight()) {
                return new BinaryExpr(left, right, bin.getOperator());
            }
        }
        if (expr instanceof EnclosedExpr enc) {
            Expression inner = resolveEndPositionInIndex(enc.getInner(), target, sizeMethod, isArray);
            if (inner != enc.getInner()) {
                return new EnclosedExpr(inner);
            }
        }
        return expr;
    }


    private Node rewriteStepSlice(ArrayAccessExpr n, Expression begin, Expression end, Expression step, boolean inclusive, boolean isString) {
        if (context.getUnit() != null) {
            context.getUnit().addImport("org.mvel3.util.MvelCollections");
        }
        String methodName = isString ? "sliceString" : "slice";
        MethodCallExpr sliceCall = new MethodCallExpr(
                new NameExpr("MvelCollections"), methodName,
                new NodeList<>(n.getName().clone(), begin, end, step,
                               new BooleanLiteralExpr(inclusive)));
        n.replace(sliceCall);
        return sliceCall;
    }


    private void rewriteRangeExpr(org.mvel3.parser.ast.expr.RangeExpr rangeExpr) {
        rangeExpr.getLeft().ifPresent(this::rewriteNode);
        rangeExpr.getRight().ifPresent(this::rewriteNode);
        rangeExpr.getStep().ifPresent(this::rewriteNode);
        if (rangeExpr.getLeft().isPresent() && rangeExpr.getRight().isPresent()) {
            refuse(OperandRules.rangeProblem(operandClass(rangeExpr.getLeft().get()), operandClass(rangeExpr.getRight().get())), rangeExpr);
        }

        if (rangeExpr.getParentNode().isPresent() && rangeExpr.getParentNode().get() instanceof ArrayAccessExpr) {
            return;
        }

        Expression left  = rangeExpr.getLeft().orElse(null);
        Expression right = rangeExpr.getRight().orElse(null);

        if (rangeExpr.getStep().isPresent()) {
            if (context.getUnit() != null) {
                context.getUnit().addImport("org.mvel3.units.Progression");
            }
            NodeList<Expression> args = new NodeList<>(left, right, rangeExpr.getStep().get());
            MethodCallExpr methodCall = new MethodCallExpr(
                    rangeExpr.getTokenRange().orElse(null),
                    new NameExpr("Progression"), null,
                    new SimpleName("of"), args);
            rangeExpr.replace(methodCall);
        } else if (rangeExpr.isInclusive()) {
            if (context.getUnit() != null) {
                context.getUnit().addImport("org.mvel3.units.Range");
            }
            NodeList<Expression> args = new NodeList<>(left, right);
            MethodCallExpr methodCall = new MethodCallExpr(
                    rangeExpr.getTokenRange().orElse(null),
                    new NameExpr("Range"), null,
                    new SimpleName("closed"), args);
            rangeExpr.replace(methodCall);
        } else {
            if (context.getUnit() != null) {
                context.getUnit().addImport("org.mvel3.units.Range");
            }
            NodeList<Expression> args = new NodeList<>(left, right);
            MethodCallExpr methodCall = new MethodCallExpr(
                    rangeExpr.getTokenRange().orElse(null),
                    new NameExpr("Range"), null,
                    new SimpleName("closedOpen"), args);
            rangeExpr.replace(methodCall);
        }
    }

    private void rewriteTupleExpr(org.mvel3.parser.ast.expr.TupleExpr tupleExpr) {
        tupleExpr.getElements().forEach(this::rewriteNode);

        int arity = tupleExpr.getElements().size();
        if (arity < 2 || arity > 8) {
            throw new IllegalArgumentException("Tuple arity must be between 2 and 8, got: " + arity);
        }
        String className = "Tuple" + arity;

        if (context.getUnit() != null) {
            context.getUnit().addImport("org.mvel3.units.BaseTuple." + className);
        }

        NodeList<Expression> args = new NodeList<>(tupleExpr.getElements());

        ClassOrInterfaceType type = new ClassOrInterfaceType(null, className);
        type.setTypeArguments(new NodeList<>());
        ObjectCreationExpr newExpr = new ObjectCreationExpr(null, type, args);

        String inferredKey = inferTupleSignatureKey(tupleExpr.getElements());
        if (inferredKey != null) {
            if (context.getUnit() != null) {
                context.getUnit().addImport("org.mvel3.units.BaseTuple");
            }
            MethodCallExpr withKey = new MethodCallExpr(
                    new NameExpr("BaseTuple"), new SimpleName("withKey"),
                    new NodeList<>(newExpr, new StringLiteralExpr(inferredKey)));
            tupleExpr.replace(withKey);
        } else {
            tupleExpr.replace(newExpr);
        }
    }

    private String inferTupleSignatureKey(NodeList<Expression> elements) {
        StringBuilder key = new StringBuilder("(");
        for (int i = 0; i < elements.size(); i++) {
            String typeName = inferComponentType(elements.get(i));
            if (typeName == null) {return null;}
            if (i > 0) {key.append(", ");}
            key.append(typeName);
        }
        key.append(")");
        return key.toString();
    }

    private String inferComponentType(Expression expr) {
        if (expr instanceof StringLiteralExpr) {return "String";}
        if (expr instanceof IntegerLiteralExpr) {return "Integer";}
        if (expr instanceof LongLiteralExpr) {return "Long";}
        if (expr instanceof DoubleLiteralExpr) {return "Double";}
        if (expr instanceof BooleanLiteralExpr) {return "Boolean";}
        if (expr instanceof NullLiteralExpr) {return "Object";}
        if (expr instanceof CharLiteralExpr) {return "Character";}
        if (expr instanceof NameExpr nameExpr) {
            Declaration<?> decl = context.findDeclarations(nameExpr.getNameAsString());
            if (decl != null) {
                return classToSignatureTypeName(decl.clazz());
            }
            // Variables declared in the expression are not in the context; read their declared type.
            Type declared = declaredVars.get(nameExpr.getNameAsString());
            if (declared instanceof PrimitiveType primitive) {return primitive.toBoxedType().getNameAsString();}
            if (declared instanceof ClassOrInterfaceType type) {return type.getNameAsString();}
        }
        try {
            ResolvedType resolved = expr.calculateResolvedType();
            String       desc     = resolved.describe();
            return resolvedTypeDescToSignatureName(desc);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String resolvedTypeDescToSignatureName(String desc) {
        return switch (desc) {
            case "int" -> "Integer";
            case "long" -> "Long";
            case "double" -> "Double";
            case "float" -> "Float";
            case "boolean" -> "Boolean";
            case "char" -> "Character";
            case "byte" -> "Byte";
            case "short" -> "Short";
            default -> {
                if (desc.startsWith("java.lang.")) {
                    yield desc.substring("java.lang.".length());
                }
                yield desc;
            }
        };
    }

    private static String classToSignatureTypeName(Class<?> clazz) {
        if (clazz.isPrimitive()) {
            return resolvedTypeDescToSignatureName(clazz.getName());
        }
        String name = clazz.getCanonicalName();
        if (name.startsWith("java.lang.")) {
            return name.substring("java.lang.".length());
        }
        return clazz.getSimpleName();
    }


    private void rewriteTupleType(org.mvel3.parser.ast.type.TupleType tupleType) {
        tupleType.getElementTypes().forEach(this::rewriteNode);

        int arity = tupleType.getElementTypes().size();
        if (arity < 2 || arity > 8) {
            throw new IllegalArgumentException("Tuple type arity must be between 2 and 8, got: " + arity);
        }
        String className = "Tuple" + arity;

        if (context.getUnit() != null) {
            context.getUnit().addImport("org.mvel3.units.BaseTuple." + className);
        }

        NodeList<Type>       typeArgs    = new NodeList<>(tupleType.getElementTypes());
        ClassOrInterfaceType replacement = new ClassOrInterfaceType(null, className);
        replacement.setTypeArguments(typeArgs);
        tupleType.replace(replacement);
    }


    public MethodUsage getMethod(String getterSetter, FieldAccessExpr n, int x) {
        ResolvedReferenceTypeDeclaration d;

        try {
            ResolvedType type = n.getScope().calculateResolvedType();
            if ( languageFeatures.autoWrapPrimitiveWithMethod && type.isPrimitive()) {
                type = context.getFacade().getSymbolSolver().classToResolvedType(type.asPrimitive().getBoxTypeClass());
            }

            d = type.asReferenceType().getTypeDeclaration().get();
        } catch(Exception e) {
            // scope not resolvable, most likely a package
            return null;
        }

        try {
            if (d.getField(n.getName().asString()).accessSpecifier() == AccessSpecifier.PUBLIC
                || isDeclaredInScript(d) && !(d.toAst().get() instanceof RecordDeclaration)) {
                // do not rewrite if it allows Public access.
                return null;
            }
        } catch (UnsolvedSymbolException e) {
           // swallow
        }

        try {
            if (d.hasInternalType(n.getName().asString())) {
                return null;
            }
        } catch (UnsupportedOperationException e) {
            // some type declarations don't support internalTypes()
        }

        MethodUsage candidate = findGetterSetter(getterSetter, n.getNameAsString(), x, d);
        if (candidate != null) {
            return candidate;
        }

        throw new UnsolvedSymbolException("The node has neither a public field or a getter method for : " + n);
    }

    public  static MethodUsage getMethod(String getterSetter, ResolvedType type, String name, int x) {
        ResolvedReferenceTypeDeclaration d;

        try {
            d = type.asReferenceType().getTypeDeclaration().get();
        } catch(Exception e) {
            // scope not resolvable, most likely a package
            return null;
        }

        MethodUsage candidate = findGetterSetter(getterSetter, name, x, d);
        if (candidate != null) {
            return candidate;
        }

        throw new UnsolvedSymbolException("The node has neither a public field or a getter method for : " + name);
    }

    /**
     * The script can use all members of its own classes. A type solver can also read a class from its source file, as
     * the language server does; that is not one of them.
     */
    private static boolean isDeclaredInScript(ResolvedReferenceTypeDeclaration type) {
        return type.toAst().isPresent() && type.toAst().flatMap(Node::findCompilationUnit).flatMap(CompilationUnit::getStorage).isEmpty();
    }

    public static MethodUsage findGetterSetter(String getterSetter, String name, int x, ResolvedReferenceTypeDeclaration d) {
        String is = null;
        if (getterSetter.equals("get")) {
            is = getterSetter("is", name);
        }
        String getterTarget = getterSetter(getterSetter, name);
        for (MethodUsage candidate : d.getAllMethods()) {
            String methodName = candidate.getName();
            AccessSpecifier access = candidate.getDeclaration().accessSpecifier();
            if ((access == AccessSpecifier.PUBLIC || access != AccessSpecifier.PRIVATE && isDeclaredInScript(d)) &&
                !candidate.getDeclaration().isStatic() &&
                candidate.getNoParams() == x &&
                (methodName.equals(getterTarget) || methodName.equals(name) || methodName.equals(is))) {
                return candidate;
            }
        }
        return null;
    }

    private static MethodUsage getMethod(MethodCallExpr n, String name, int x) {
        ResolvedType type = n.calculateResolvedType();
        ResolvedReferenceTypeDeclaration d = type.asReferenceType().getTypeDeclaration().get();

        for (MethodUsage candidate : d.getAllMethods()) {
            String methodName = candidate.getName();
            if (!candidate.getDeclaration().isStatic() && candidate.getNoParams() == x && methodName.equals(name)) {
                return candidate;
            }
        }

        throw new IllegalStateException("The node has neither a public field or a getter method for : " + n);
    }

    private static String getterSetter(String getterSetter, String name) {
        if ( name == null || name.isEmpty()) {
            return getterSetter;
        } else {
            return getterSetter + name.substring(0, 1).toUpperCase() + name.substring(1);
        }
    }



    public static class BinaryExprTypes {
        private BinaryExpr binaryExpr;
        ResolvedType leftType;
        ResolvedType rightType;

        Expression left;
        Expression right;

        public BinaryExprTypes(BinaryExpr binaryExpr) {
            this.binaryExpr = binaryExpr;
        }

        public BinaryExpr getBinaryExpr() {
            return binaryExpr;
        }

        public Expression getLeft() {
            return left;
        }

        public void setLeft(Expression left, ResolvedType leftType) {
            this.left = left;
            this.leftType = leftType;
        }

        public Expression getRight() {
            return right;
        }

        public void setRight(Expression right, ResolvedType rightType) {
            this.right = right;
            this.rightType = rightType;
        }

        public ResolvedType getLeftType() {
            return leftType;
        }

        public ResolvedType getRightType() {
            return rightType;
        }
    }

    Type resolvedTypeToType(ResolvedType resolved) {
        if(resolved.isPrimitive()) {
            ResolvedPrimitiveType asPrimitive = resolved.asPrimitive();
            switch(asPrimitive.describe().toLowerCase()) {
                case "byte": return new PrimitiveType(Primitive.BYTE);
                case "short": return new PrimitiveType(Primitive.SHORT);
                case "char": return new PrimitiveType(Primitive.CHAR);
                case "int": return new PrimitiveType(Primitive.INT);
                case "long": return new PrimitiveType(Primitive.LONG);
                case "boolean": return new PrimitiveType(Primitive.BOOLEAN);
                case "float": return new PrimitiveType(Primitive.FLOAT);
                case "double": return new PrimitiveType(Primitive.DOUBLE);
            }
        }
        return handleParserResult(context.getParser().parseClassOrInterfaceType(resolved.describe()));
    }


    private void rewriteInfixOperator(InfixOperatorExpr infixExpr) {
        String operatorName = infixExpr.getOperator().getIdentifier();
        OperatorRegistry registry = context.getOperatorRegistry();

        OperatorDescriptor desc;
        if (infixExpr.isImperfect()) {
            desc = registry.getImperfect(operatorName);
            if (desc == null) {
                throw new IllegalStateException(
                        "Unknown imperfect operator '~" + operatorName
                        + "'. Register an imperfect variant via MVELBuilder.addOperator().");
            }
        } else {
            desc = registry.get(operatorName);
            if (desc == null && "in".equals(operatorName) && infixExpr.getArguments().isEmpty()) {
                infixExpr.replace(new MethodCallExpr(infixExpr.getTokenRange().orElse(null), new NameExpr("org.mvel3.MvelRuntime"),
                        null, new SimpleName("in"), new NodeList<>(infixExpr.getLeft(), infixExpr.getRight())));
                return;
            }
            if (desc == null) {
                throw new IllegalStateException(
                        "Unknown operator '" + operatorName
                        + "'. Register it via MVELBuilder.addOperator().");
            }
        }

        NodeList<Expression> inlineArgs = infixExpr.getArguments();

        if (desc.lifecycle() == org.mvel3.operator.Lifecycle.MANAGED) {
            rewriteManagedInfixOperator(infixExpr, desc, inlineArgs);
        } else if (desc.isInstance()) {
            rewriteInstanceInfixOperator(infixExpr, desc, inlineArgs);
        } else {
            rewriteStaticInfixOperator(infixExpr, desc, inlineArgs);
        }
    }

    /** Java can only throw a Throwable. Anything else, such as a String, becomes the message of a RuntimeException. */
    private void rewriteThrow(com.github.javaparser.ast.stmt.ThrowStmt throwStmt) {
        Expression   thrown = throwStmt.getExpression();
        ResolvedType type;
        try {
            type = thrown.calculateResolvedType();
        } catch (RuntimeException e) {
            return; // left for javac to report
        }
        boolean isThrowable = type.isNull()
                              || type.isReferenceType()
                                 && (type.asReferenceType().getQualifiedName().equals("java.lang.Throwable")
                                     || type.asReferenceType().getAllAncestors().stream()
                                            .anyMatch(a -> a.getQualifiedName().equals("java.lang.Throwable")));
        if (!isThrowable) {
            throwStmt.setExpression(new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "toThrow", new NodeList<>(thrown.clone())));
        }
    }

    /** Marks a <code>Map.of(...)</code> that stands for a map literal. */
    private static final com.github.javaparser.ast.DataKey<Boolean> MAP_LITERAL = new com.github.javaparser.ast.DataKey<>() {};

    /** Marks a <code>Collections.emptyList()</code> or <code>new ArrayList(Arrays.asList(...))</code> that stands for a list literal. */
    private static final com.github.javaparser.ast.DataKey<Boolean> LIST_LITERAL = new com.github.javaparser.ast.DataKey<>() {};

    /**
     * Replaces the calls that stand for list and map literals. While the types are worked out, an empty list is
     * <code>Collections.emptyList()</code>, which cannot be changed, and a map is <code>Map.of</code>, which cannot
     * be changed either, does not hold null, does not keep the order and has no more than ten entries.
     */
    public static void finishCollectionLiterals(Node root) {
        for (Expression list : root.findAll(Expression.class, e -> e.containsData(LIST_LITERAL))) {
            NodeList<Expression> elements = list instanceof ObjectCreationExpr creation
                    ? creation.getArgument(0).asMethodCallExpr().getArguments() : new NodeList<>();
            boolean isTyped  = list.getParentNode().orElse(null) instanceof ForEachStmt || !elements.isEmpty() && isUsedDirectly(list);
            String  factory  = (isTyped ? "typedListOf" : "listOf") + (elements.size() == 1 ? "One" : "");
            MethodCallExpr typed = new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), factory, new NodeList<>(elements));
            if (isTyped && list instanceof ObjectCreationExpr creation) {
                // or javac finds a type that Java cannot name, such as Number & Comparable<...>
                creation.getType().getTypeArguments().filter(types -> types.size() == 1 && types.get(0).asString().matches("Number|Object"))
                        .ifPresent(types -> typed.setTypeArguments(types.get(0).clone()));
            }
            list.replace(typed);
        }
        for (MethodCallExpr mapOf : root.findAll(MethodCallExpr.class, call -> call.containsData(MAP_LITERAL))) {
            NodeList<Expression> entries = new NodeList<>();
            for (int i = 0; i + 1 < mapOf.getArguments().size(); i += 2) {
                entries.add(new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "entry",
                        new NodeList<>(mapOf.getArgument(i).clone(), mapOf.getArgument(i + 1).clone())));
            }
            mapOf.setScope(new NameExpr("org.mvel3.MvelRuntime"));
            mapOf.setName("mapOf");
            mapOf.setArguments(entries);
            mapOf.removeData(MAP_LITERAL);
        }
    }

    /**
     * Whether something of the list literal is used at once, as in <code>["a", "b"].get(0).length()</code>, which takes
     * the type of its elements. Elsewhere it is a raw list, which fits any variable or parameter.
     */
    private static boolean isUsedDirectly(Expression list) {
        Node node = list;
        while (node.getParentNode().orElse(null) instanceof EnclosedExpr enclosed) {
            node = enclosed;
        }
        Node parent = node.getParentNode().orElse(null);
        return parent instanceof MethodCallExpr call && call.getScope().orElse(null) == node && !ADDING_METHODS.contains(call.getNameAsString())
               || parent instanceof ArrayAccessExpr access && access.getName() == node
                  && !(access.getParentNode().orElse(null) instanceof AssignExpr assign && assign.getTarget() == access);
    }

    private void rewriteInOperatorWithRange(InfixOperatorExpr infixExpr) {
        org.mvel3.parser.ast.expr.RangeExpr rangeExpr = (org.mvel3.parser.ast.expr.RangeExpr) infixExpr.getRight();
        Expression                          value     = infixExpr.getLeft();
        Expression                          begin     = rangeExpr.getLeft().orElse(null);
        Expression                          end       = rangeExpr.getRight().orElse(null);

        if (context.getUnit() != null) {
            context.getUnit().addImport("org.mvel3.units.Range");
        }

        // Build Range.closed(begin, end) or Range.closedOpen(begin, end)
        String               factoryMethod = rangeExpr.isInclusive() ? "closed" : "closedOpen";
        NodeList<Expression> rangeArgs     = new NodeList<>(begin, end);
        MethodCallExpr rangeCall = new MethodCallExpr(
                infixExpr.getTokenRange().orElse(null),
                new NameExpr("Range"), null,
                new SimpleName(factoryMethod), rangeArgs);

        // Chain .contains(value)
        NodeList<Expression> containsArgs = new NodeList<>(value);
        MethodCallExpr containsCall = new MethodCallExpr(
                infixExpr.getTokenRange().orElse(null),
                rangeCall, null,
                new SimpleName("contains"), containsArgs);

        infixExpr.replace(containsCall);
    }


    private void rewriteStaticInfixOperator(InfixOperatorExpr infixExpr, OperatorDescriptor desc, NodeList<Expression> inlineArgs) {
        Expression[] args = new Expression[desc.totalParams()];
        args[desc.leftParamIndex()] = infixExpr.getLeft();
        args[desc.rightParamIndex()] = infixExpr.getRight();
        int[] argIndices = desc.argParamIndices();
        for (int i = 0; i < argIndices.length && i < inlineArgs.size(); i++) {
            args[argIndices[i]] = inlineArgs.get(i);
        }

        NodeList<Expression> methodArgs = new NodeList<>();
        for (Expression arg : args) {
            methodArgs.add(arg != null ? arg : new NullLiteralExpr());
        }

        MethodCallExpr methodCall = new MethodCallExpr(
                infixExpr.getTokenRange().orElse(null),
                new NameExpr(desc.declaringClass().getSimpleName()),
                null,
                new SimpleName(desc.methodName()),
                methodArgs);

        infixExpr.replace(methodCall);
    }

    private void rewriteManagedInfixOperator(InfixOperatorExpr infixExpr, OperatorDescriptor desc, NodeList<Expression> inlineArgs) {
        NodeList<Expression> getInstanceArgs = new NodeList<>();
        getInstanceArgs.add(new StringLiteralExpr(desc.name()));
        MethodCallExpr getInstanceCall = new MethodCallExpr(
                new NameExpr("__operators"), "getInstance", getInstanceArgs);
        CastExpr castExpr = new CastExpr(
                new ClassOrInterfaceType(desc.declaringClass().getSimpleName()),
                new EnclosedExpr(getInstanceCall));

        Expression[] evalArgs = new Expression[desc.totalParams()];
        evalArgs[desc.leftParamIndex()] = infixExpr.getLeft();
        evalArgs[desc.rightParamIndex()] = infixExpr.getRight();
        int[] argIndices = desc.argParamIndices();
        for (int i = 0; i < argIndices.length && i < inlineArgs.size(); i++) {
            evalArgs[argIndices[i]] = inlineArgs.get(i);
        }

        NodeList<Expression> methodArgs = new NodeList<>();
        for (Expression arg : evalArgs) {
            methodArgs.add(arg != null ? arg : new NullLiteralExpr());
        }

        MethodCallExpr methodCall = new MethodCallExpr(
                infixExpr.getTokenRange().orElse(null),
                new EnclosedExpr(castExpr),
                null,
                new SimpleName(desc.methodName()),
                methodArgs);

        infixExpr.replace(methodCall);
    }

    private void rewriteInstanceInfixOperator(InfixOperatorExpr infixExpr, OperatorDescriptor desc, NodeList<Expression> inlineArgs) {
        NodeList<Expression> constructorArgs = new NodeList<>();
        int[] ctorArgIndices = desc.constructorArgIndices();
        for (int i = 0; i < ctorArgIndices.length && i < inlineArgs.size(); i++) {
            constructorArgs.add(inlineArgs.get(i));
        }

        ObjectCreationExpr newExpr = new ObjectCreationExpr(
                null, new ClassOrInterfaceType(desc.declaringClass().getSimpleName()),
                constructorArgs);

        Expression[] evalArgs = new Expression[desc.totalParams()];
        evalArgs[desc.leftParamIndex()] = infixExpr.getLeft();
        evalArgs[desc.rightParamIndex()] = infixExpr.getRight();

        NodeList<Expression> methodArgs = new NodeList<>();
        for (Expression arg : evalArgs) {
            methodArgs.add(arg);
        }

        MethodCallExpr methodCall = new MethodCallExpr(
                infixExpr.getTokenRange().orElse(null),
                newExpr,
                null,
                new SimpleName(desc.methodName()),
                methodArgs);

        infixExpr.replace(methodCall);
    }

    private static String extractNumericText(Expression expr) {
        if (expr instanceof IntegerLiteralExpr) {
            return ((IntegerLiteralExpr) expr).getValue();
        } else if (expr instanceof LongLiteralExpr) {
            String text = ((LongLiteralExpr) expr).getValue();
            if (text.endsWith("L") || text.endsWith("l")) {
                return text.substring(0, text.length() - 1);
            }
            return text;
        } else if (expr instanceof DoubleLiteralExpr) {
            String text = ((DoubleLiteralExpr) expr).getValue();
            char   last = text.charAt(text.length() - 1);
            if (last == 'd' || last == 'D' || last == 'f' || last == 'F') {
                return text.substring(0, text.length() - 1);
            }
            return text;
        }
        return expr.toString();
    }

    private static Expression extractHashTagArg(Expression expr) {
        if (expr instanceof StringLiteralExpr) {
            return new StringLiteralExpr(((StringLiteralExpr) expr).getValue());
        }
        if (expr instanceof IntegerLiteralExpr || expr instanceof LongLiteralExpr || expr instanceof DoubleLiteralExpr) {
            return new StringLiteralExpr(extractNumericText(expr));
        }
        return expr;
    }

    private static final String CURRENCY_QUANTITY_PREFIX = "org.mvel3.units.Quantity<org.mvel3.units.currency.Currency>";

    private static boolean isCurrencyQuantityType(String typeDesc) {
        return typeDesc.equals(CURRENCY_QUANTITY_PREFIX)
               || typeDesc.startsWith("org.mvel3.units.Quantity<") && typeDesc.contains("org.mvel3.units.currency.Currency");
    }

}
