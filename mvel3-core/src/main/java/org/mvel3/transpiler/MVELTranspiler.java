/*
 * Copyright 2021 Red Hat, Inc. and/or its affiliates.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.mvel3.transpiler;

import com.github.javaparser.ParseProblemException;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ClassLoaderTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import org.mvel3.CompilerParameters;
import org.mvel3.ContentType;
import org.mvel3.MVELParseException;
import org.mvel3.parser.MvelParser;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.transpiler.context.TranspilerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.github.javaparser.ParserConfiguration.LanguageLevel.JAVA_15;

public class MVELTranspiler {
    private static final Logger logger = LoggerFactory.getLogger(MVELTranspiler.class);

    // development flag. Will be added to CompilerParameters later
    public static boolean ENABLE_REWRITE = true;

    private TranspilerContext context;

    public MVELTranspiler(TranspilerContext context) {
        this.context = context;
    }

    public static <T, K, R>  TranspiledResult transpile(CompilerParameters<T, K, R> evalInfo, EvalPre evalPre) {
        return transpile(evalInfo, evalPre, false);
    }

    /** A block that is a single value needs no semicolon. */
    private BlockStmt parseValue(String content, MVELParseException error) {
        try {
            Expression value = handleParserResult(context.getParser().parseExpression(content));
            return new BlockStmt(NodeList.nodeList(new ExpressionStmt(value)));
        } catch (MVELParseException e) {
            throw error;
        }
    }

    /** @param returnsLastValue whether the caller makes the value of the last statement of a block its result */
    public static <T, K, R>  TranspiledResult transpile(CompilerParameters<T, K, R> evalInfo, EvalPre evalPre, boolean returnsLastValue) {

        TypeSolver typeSolver = new LocalEnumSolver(buildTypeSolver(evalInfo.classLoader()));
        JavaSymbolSolver solver = new JavaSymbolSolver(typeSolver);

        ParserConfiguration conf = new ParserConfiguration();
        conf.setLanguageLevel(JAVA_15);
        conf.setSymbolResolver(solver);

        MvelParser parser = MvelParser.Factory.get(conf);

        TranspilerContext context = new TranspilerContext(parser, typeSolver, evalInfo);

        MVELTranspiler mvelTranspiler = new MVELTranspiler(context);

        TranspiledResult transpiledResult =  mvelTranspiler.transpileContent(evalInfo, evalPre, returnsLastValue);

        return transpiledResult;
    }

    /**
     * Builds a TypeSolver that can see both the JRE classes (via reflection)
     * and application classes visible through the caller-supplied classLoader.
     * Falls back to the default ReflectionTypeSolver when no classLoader is
     * configured on the CompilerParameters.
     */
    static TypeSolver buildTypeSolver(ClassLoader classLoader) {
        if (classLoader == null) {
            return new ReflectionTypeSolver(false);
        }
        return new CombinedTypeSolver(new ReflectionTypeSolver(false), new ClassLoaderTypeSolver(classLoader));
    }

    public static <T> T handleParserResult(ParseResult<T> result) {
        if (result.isSuccessful()) {
            return result.getResult().get();
        } else {
            throw new ParseProblemException(result.getProblems());
        }
    }

    public <T, K, R> TranspiledBlockResult transpileContent(CompilerParameters<T, K, R> evalInfo, EvalPre evalPre) {
        return transpileContent(evalInfo, evalPre, false);
    }

    private <T, K, R> TranspiledBlockResult transpileContent(CompilerParameters<T, K, R> evalInfo, EvalPre evalPre, boolean returnsLastValue) {
        BlockStmt blockStmt;
        String content = evalInfo.expression();
        logger.debug("transpile content: {}", content);


        if (evalInfo.contentType() == ContentType.BLOCK) {
            try {
                blockStmt = handleParserResult(context.getParser().parseBlock("{" + content + "}\n"));
            } catch (MVELParseException e) {
                blockStmt = parseValue(content, e);
            }
            if (returnsLastValue) { // or a value that becomes a method call would pass as a statement
                RuleChecker.checkStatements(blockStmt, content, !evalInfo.outType().isVoid());
            }
        } else {
            Expression expr = handleParserResult(context.getParser().parseExpression(content));
            if (context.getEvaluatorInfo().outType().isVoid()) {
                ExpressionStmt exprStmt = new ExpressionStmt(expr);
                blockStmt = new  BlockStmt(NodeList.nodeList(exprStmt));
            } else {
                ReturnStmt returnStmt = new ReturnStmt(widenToNumericReturnType(expr, context.getEvaluatorInfo().outType()));
                blockStmt = new  BlockStmt(NodeList.nodeList(returnStmt));
            }
        }

        VariableAnalyser analyser = new VariableAnalyser(context.getEvaluatorInfo().allVars().keySet());
        blockStmt.accept(analyser, null);

        if (!context.getEvaluatorInfo().withDeclaration().type().isVoid() &&
            !context.getEvaluatorInfo().withDeclaration().equals(context.getEvaluatorInfo().contextDeclaration())) {
            analyser.getUsed().add(context.getEvaluatorInfo().withDeclaration().name());
        }

        analyser.getUsed().stream().forEach(v -> context.addInput(v));

        String erp = (String) context.getExchangeRateProviderVar().orElse(null);
        if (erp != null) context.addInput(erp);
        String fsp = (String) context.getFuzzySetProviderVar().orElse(null);
        if (fsp != null) context.addInput(fsp);

        CompilationUnit unit = new CompilationUnit(context.getGeneratedPackageName());
        context.setUnit(unit);

        if (context.getTypeSolver() instanceof LocalEnumSolver solver) {
            solver.addAll(blockStmt, context.getGeneratedPackageName());
        }

        evalInfo.imports().stream().forEach(s -> unit.addImport(s));

        evalInfo.staticImports().stream().forEach(s -> unit.addImport(s, true, false));

        evalInfo.operatorClasses().stream().forEach(c -> unit.addImport(c.getCanonicalName()));
        if (evalInfo.operatorRegistry() != null) {
            context.getOperatorRegistry().allDescriptors().forEach(d -> unit.addImport(d.declaringClass().getCanonicalName()));
        }

        ClassOrInterfaceDeclaration classDeclaration = unit.addClass(context.getEvaluatorInfo().generatedClassName());

        if (context.getEvaluatorInfo().generatedSuperName() != null) {
            classDeclaration.addExtendedType(context.getEvaluatorInfo().generatedSuperName());
        }

        context.setClassDeclaration(classDeclaration);

        boolean hasOperators = context.getOperatorRegistry().hasManagedOperators();
        boolean hasShadows = evalInfo.shadowRegistry() != null;
        boolean hasMetaModel = evalInfo.metaModel() != null;

        if (hasOperators || hasShadows || hasMetaModel) {
            com.github.javaparser.ast.body.ConstructorDeclaration ctor = classDeclaration.addConstructor(com.github.javaparser.ast.Modifier.Keyword.PUBLIC);

            if (hasOperators) {
                unit.addImport(org.mvel3.operator.OperatorRegistry.class.getCanonicalName());
                classDeclaration.addField("OperatorRegistry", "__operators",
                        com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                        com.github.javaparser.ast.Modifier.Keyword.FINAL);
                ctor.addParameter("OperatorRegistry", "__operators");
                ctor.getBody().addStatement(new com.github.javaparser.ast.stmt.ExpressionStmt(
                        new com.github.javaparser.ast.expr.AssignExpr(
                                new com.github.javaparser.ast.expr.FieldAccessExpr(new com.github.javaparser.ast.expr.ThisExpr(), "__operators"),
                                new com.github.javaparser.ast.expr.NameExpr("__operators"),
                                com.github.javaparser.ast.expr.AssignExpr.Operator.ASSIGN)));
            }

            if (hasShadows) {
                unit.addImport(org.mvel3.shadow.ShadowRegistry.class.getCanonicalName());
                classDeclaration.addField("ShadowRegistry", "__shadowRegistry",
                        com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                        com.github.javaparser.ast.Modifier.Keyword.FINAL);
                ctor.addParameter("ShadowRegistry", "__shadowRegistry");
                ctor.getBody().addStatement(new com.github.javaparser.ast.stmt.ExpressionStmt(
                        new com.github.javaparser.ast.expr.AssignExpr(
                                new com.github.javaparser.ast.expr.FieldAccessExpr(new com.github.javaparser.ast.expr.ThisExpr(), "__shadowRegistry"),
                                new com.github.javaparser.ast.expr.NameExpr("__shadowRegistry"),
                                com.github.javaparser.ast.expr.AssignExpr.Operator.ASSIGN)));
            }

            if (hasMetaModel) {
                unit.addImport(org.mvel3.trait.MetaModel.class.getCanonicalName());
                classDeclaration.addField("MetaModel", "__metaModel",
                        com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                        com.github.javaparser.ast.Modifier.Keyword.FINAL);
                ctor.addParameter("MetaModel", "__metaModel");
                ctor.getBody().addStatement(new com.github.javaparser.ast.stmt.ExpressionStmt(
                        new com.github.javaparser.ast.expr.AssignExpr(
                                new com.github.javaparser.ast.expr.FieldAccessExpr(new com.github.javaparser.ast.expr.ThisExpr(), "__metaModel"),
                                new com.github.javaparser.ast.expr.NameExpr("__metaModel"),
                                com.github.javaparser.ast.expr.AssignExpr.Operator.ASSIGN)));
            }
        }

        String implementedType = org.mvel3.Evaluator.class.getCanonicalName() + "<" +
                                 evalInfo.contextDeclaration().type().getCanonicalGenericsName() + ", " +
                                 evalInfo.withDeclaration().type().getCanonicalGenericsName() + ", " +
                                 evalInfo.outType().getCanonicalGenericsName() + "> ";
        logger.trace("Implemented type: {}", implementedType);
        classDeclaration.addImplementedType(implementedType);

        MethodDeclaration method = classDeclaration.addMethod(context.getEvaluatorInfo().generatedMethodName());
        method.setPublic(true);

        org.mvel3.Type outType = evalInfo.outType();
        if (!outType.isVoid()) {
            method.setType(handleParserResult(context.getParser().parseType(outType.getCanonicalGenericsName())));
        }

        method.addParameter(handleParserResult(context.getParser().parseType(evalInfo.contextDeclaration().type().getCanonicalGenericsName())), evalInfo.contextDeclaration().name());

        NodeList<Statement> tempStmts = evalPre.evalPre(evalInfo, context, blockStmt.getStatements());
        blockStmt.setStatements(tempStmts);

        if (blockStmt.getStatements().size() == 1 && blockStmt.getStatement(0).isBlockStmt()) {
            method.setBody(blockStmt.getStatement(0).asBlockStmt());
        } else {
            method.setBody(blockStmt);
        }

        logger.debug("CompilationUnit before rewriting:\n{}", PrintUtil.printNode(unit));

        context.getSymbolResolver().inject(unit);

        MVELToJavaRewriter rewriter = null;
        if (ENABLE_REWRITE) {
            if (returnsLastValue && evalInfo.contentType() == ContentType.BLOCK && !outType.isVoid()) {
                context.setResultBody(method.getBody().get());
            }
            rewriter = new MVELToJavaRewriter(context);
            rewriter.rewriteChildren(method.getBody().get());
            context.setModifiedContextVars(rewriter.getModifiedContextVars());
        }

        // Emit metadata method overrides AFTER the eval method so downstream
        // logic that calls findFirst(MethodDeclaration.class) still finds the
        // eval method. Consumers (e.g. DRLX alpha-mask construction) filter the
        // returned names against the actual settable-property set.
        emitGetReadPropertiesOverride(classDeclaration, analyser.getReadProperties());
        emitStringArrayMethod(classDeclaration, "getExpressionInputs", context.getInputs());
        java.util.Set<String> declaredVars = rewriter != null
                ? new java.util.LinkedHashSet<>(rewriter.getDeclaredVars())
                : java.util.Collections.emptySet();
        declaredVars.removeAll(context.getInputs());
        emitStringArrayMethod(classDeclaration, "getDeclaredVariables", declaredVars);
        emitGetReturnTypeOverride(classDeclaration, evalInfo.outType());

        if (context.hasShadowFingerprints()) {
            emitShadowFingerprintValidation(classDeclaration, context, unit, hasShadows);
        }

        logger.debug("Generated compilation unit:\n{}", PrintUtil.printNode(unit));

        return new TranspiledBlockResult(unit, classDeclaration, method, context);
    }

    private static void emitGetReadPropertiesOverride(
            com.github.javaparser.ast.body.ClassOrInterfaceDeclaration classDeclaration,
            java.util.Set<String> readProperties) {
        com.github.javaparser.ast.body.MethodDeclaration m = classDeclaration.addMethod("getReadProperties");
        m.setPublic(true);
        m.setType("String[]");
        m.addAnnotation("Override");
        StringBuilder body = new StringBuilder("return new String[]{");
        boolean first = true;
        for (String p : readProperties) {
            if (!first) body.append(", ");
            body.append('"').append(p.replace("\"", "\\\"")).append('"');
            first = false;
        }
        body.append("};");
        m.setBody(new com.github.javaparser.ast.stmt.BlockStmt()
                .addStatement(body.toString()));
    }

    /**
     * When {@code outType} is a wider numeric wrapper type (e.g. {@code Double})
     * wrap {@code expression} in a primitive cast so that javac can auto-box it:
     * {@code (double) expr} → valid as {@code Double} return type.
     */
    private static Expression widenToNumericReturnType(Expression expression, org.mvel3.Type<?> outType) {
        Class<?> clazz = outType.getClazz();
        PrimitiveType.Primitive primitive = null;
        if (clazz == Double.class) {
            primitive = PrimitiveType.Primitive.DOUBLE;
        } else if (clazz == Float.class) {
            primitive = PrimitiveType.Primitive.FLOAT;
        } else if (clazz == Long.class) {
            primitive = PrimitiveType.Primitive.LONG;
        }
        if (primitive == null) {
            return expression;
        }
        return new CastExpr(new PrimitiveType(primitive), expression);
    }

    private static void emitStringArrayMethod(
            com.github.javaparser.ast.body.ClassOrInterfaceDeclaration classDeclaration,
            String methodName,
            java.util.Set<String> values) {
        com.github.javaparser.ast.body.MethodDeclaration m = classDeclaration.addMethod(methodName);
        m.setPublic(true);
        m.setType("String[]");
        StringBuilder body = new StringBuilder("return new String[]{");
        boolean first = true;
        for (String v : values) {
            if (!first) body.append(", ");
            body.append('"').append(v.replace("\"", "\\\"")).append('"');
            first = false;
        }
        body.append("};");
        m.setBody(new com.github.javaparser.ast.stmt.BlockStmt()
                .addStatement(body.toString()));
    }

    private static <R> void emitGetReturnTypeOverride(
            com.github.javaparser.ast.body.ClassOrInterfaceDeclaration classDeclaration,
            org.mvel3.Type<R> outType) {
        com.github.javaparser.ast.body.MethodDeclaration m = classDeclaration.addMethod("getReturnType");
        m.setPublic(true);
        m.setType("Class<?>");
        String className = outType.getClazz().getCanonicalName();
        m.setBody(new com.github.javaparser.ast.stmt.BlockStmt()
                .addStatement("return " + className + ".class;"));
    }

    private static <T, K, R> void emitShadowFingerprintValidation(
            com.github.javaparser.ast.body.ClassOrInterfaceDeclaration classDeclaration,
            TranspilerContext<T, K, R> context,
            com.github.javaparser.ast.CompilationUnit unit,
            boolean hasShadows) {

        unit.addImport(org.mvel3.shadow.ShadowSchema.class.getCanonicalName());

        java.util.Map<String, String> fps     = context.getShadowFingerprints();
        StringBuilder                 mapInit = new StringBuilder("java.util.Map.of(");
        int                           i       = 0;
        for (java.util.Map.Entry<String, String> e : fps.entrySet()) {
            if (i > 0) {mapInit.append(", ");}
            mapInit.append("\"").append(e.getKey()).append("\", \"").append(e.getValue()).append("\"");
            i++;
        }
        mapInit.append(")");

        classDeclaration.addFieldWithInitializer(
                "java.util.Map<String, String>",
                "__shadowFingerprints",
                com.github.javaparser.StaticJavaParser.parseExpression(mapInit.toString()),
                com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
                com.github.javaparser.ast.Modifier.Keyword.STATIC,
                com.github.javaparser.ast.Modifier.Keyword.FINAL);

        com.github.javaparser.ast.expr.Expression registryArg = hasShadows
                                                                ? new com.github.javaparser.ast.expr.NameExpr("__shadowRegistry")
                                                                : new com.github.javaparser.ast.expr.NullLiteralExpr();

        com.github.javaparser.ast.stmt.ExpressionStmt validateStmt = new com.github.javaparser.ast.stmt.ExpressionStmt(
                new com.github.javaparser.ast.expr.MethodCallExpr(
                        new com.github.javaparser.ast.expr.NameExpr("ShadowSchema"),
                        "validateFingerprints",
                        com.github.javaparser.ast.NodeList.nodeList(
                                new com.github.javaparser.ast.expr.NameExpr("__shadowFingerprints"),
                                registryArg)));

        java.util.Optional<com.github.javaparser.ast.body.ConstructorDeclaration> existingCtor =
                classDeclaration.findFirst(com.github.javaparser.ast.body.ConstructorDeclaration.class);

        if (existingCtor.isPresent()) {
            existingCtor.get().getBody().addStatement(validateStmt);
        } else {
            com.github.javaparser.ast.body.ConstructorDeclaration ctor =
                    classDeclaration.addConstructor(com.github.javaparser.ast.Modifier.Keyword.PUBLIC);
            ctor.getBody().addStatement(validateStmt);
        }
    }


}
