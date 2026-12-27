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

package org.mvel3;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.PackageDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.Name;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.bytecode.DirectBytecode;
import org.mvel3.javacompiler.KieMemoryCompiler;
import org.mvel3.javacompiler.KieMemoryCompilerException;
import org.mvel3.lambdaextractor.ArtifactRef;
import org.mvel3.lambdaextractor.LambdaArtifactLoader;
import org.mvel3.lambdaextractor.LambdaCatalog;
import org.mvel3.lambdaextractor.LambdaKey;
import org.mvel3.lambdaextractor.LambdaRuntime;
import org.mvel3.lambdaextractor.LambdaUtils;
import org.mvel3.parser.printer.PrintUtil;
import org.mvel3.transpiler.EvalPre;
import org.mvel3.transpiler.LastValue;
import org.mvel3.transpiler.MVELToJavaRewriter;
import org.mvel3.transpiler.MVELTranspiler;
import org.mvel3.transpiler.Reachability;
import org.mvel3.transpiler.TranspiledResult;
import org.mvel3.transpiler.context.Declaration;
import org.mvel3.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.mvel3.transpiler.MVELTranspiler.handleParserResult;

public class MVELCompiler {

    static {
        com.github.javaparser.ast.visitor.CloneVisitor.setFactory(org.mvel3.parser.ast.visitor.MvelCloneVisitor::new);
        com.github.javaparser.ast.visitor.EqualsVisitor.setFactory(org.mvel3.parser.ast.visitor.MvelEqualsVisitor::new);
        com.github.javaparser.ast.visitor.HashCodeVisitor.setFactory(org.mvel3.parser.ast.visitor.MvelHashCodeVisitor::new);
        com.github.javaparser.symbolsolver.javaparsermodel.TypeExtractor.setFactory(MvelTypeExtractor::new);
    }

    private static final Logger log = LoggerFactory.getLogger(MVELCompiler.class);



    /**
     * Process-wide counter of actual MVEL compile invocations (i.e. paths that
     * called {@code KieMemoryCompiler.compile} or {@code compileAndPersist} for
     * a NEW lambda, not reuse-from-disk).
     * <p>
     * Test-only instrumentation. NOT part of the long-term public compiler API.
     */
    private static final java.util.concurrent.atomic.AtomicInteger COMPILE_INVOCATIONS =
            new java.util.concurrent.atomic.AtomicInteger();

    public static int compileInvocationCount() { return COMPILE_INVOCATIONS.get(); }
    public static void resetCompileInvocationCountForTests() { COMPILE_INVOCATIONS.set(0); }
    /** Package-private: used by {@link MVELBatchCompiler} when its bulk compile runs. */
    static void bumpCompileInvocationCount() { COMPILE_INVOCATIONS.incrementAndGet(); }

    public record TranspiledSource(String fqn, String javaSource) {}

    public <T, K, R> Evaluator<T, K, R> compile(CompilerParameters<T, K, R> info) {
        CompilationUnit unit = compileNoLoad(info);
        try {
            return compileEvaluator(unit, info);
        } catch (KieMemoryCompilerException e) {
            String expression = info.expression() != null ? info.expression() : "";
            String cleaned = org.mvel3.transpiler.SourcePositionMap.cleanJavacErrors(e.getMessage());
            if (cleaned.contains("does not exist")) {
                cleaned = "Cannot resolve type — " + cleaned;
            }
            throw new MVELCompilationException(
                    "Compilation failed: " + cleaned,
                    expression, 0, 0, e.getMessage(), e);
        }
    }

    public <T, K, R> TranspiledSource transpileToSource(CompilerParameters<T, K, R> info) {
        CompilationUnit unit = compileNoLoad(info);
        String fqn = evaluatorFullQualifiedName(unit);
        String source = PrintUtil.printNode(unit);
        return new TranspiledSource(fqn, source);
    }

    public <T, K, R> CompilationUnit transpileToCompilationUnit(CompilerParameters<T, K, R> info) {
        return compileNoLoad(info);
    }

    @SuppressWarnings("unchecked")
    public static <T> T resolveEvaluator(ClassManager classManager, String fqn) {
        Class<T> clazz = classManager.getClass(fqn);
        try {
            return (T) clazz.getConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            throw new RuntimeException("Failed to instantiate evaluator: " + fqn, e);
        }
    }

    public <T, K, R> TranspiledResult transpile(CompilerParameters<T, K, R> info) {
        return transpile(info, false);
    }

    private <T, K, R> TranspiledResult transpile(CompilerParameters<T, K, R> info, boolean returnsLastValue) {
        EvalPre  evalPre;
        if ( info.contextDeclaration().type().isVoid()) {
            evalPre = (evalInfo, context, statements) -> statements;
        } else {
            switch (info.contextDeclaration().type().getClazz().getSimpleName()) {
                case "Map":
                    evalPre = (evalInfo, context, statements) -> {
                        NodeList tempStmts = new NodeList<Statement>();

                        context.getInputs().stream().forEach(var -> {
                            Declaration declr = evalInfo.allVars().get(var);

                            MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(evalInfo.contextDeclaration().name()),
                                                                               "get", NodeList.nodeList(new StringLiteralExpr(declr.name())));
                            Type castType = handleParserResult(context.getParser().parseType(declr.type().getCanonicalGenericsName()));
                            CastExpr castExpr = new CastExpr(castType.clone(),
                                                             methodCallExpr);

                            VariableDeclarator varDeclr = new VariableDeclarator(castType, declr.name());
                            varDeclr.setInitializer(castExpr);
                            VariableDeclarationExpr varDeclExpr = new VariableDeclarationExpr(varDeclr);

                            tempStmts.add(new ExpressionStmt(varDeclExpr));
                        });

                        tempStmts.addAll(statements);

                        return tempStmts;
                    };
                    break;
                case "List":
                    evalPre = (evalInfo, context, statements) -> {
                        NodeList tempStmts = new NodeList<Statement>();

                        for (int i = 0; i < evalInfo.variableDeclarations().size(); i++) {
                            Declaration declr = evalInfo.variableDeclarations().get(i);
                            if (context.getInputs().contains(declr.name())) {
                                MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(evalInfo.contextDeclaration().name()), "get", NodeList.nodeList(new IntegerLiteralExpr(i)));
                                CastExpr castExpr = new CastExpr(handleParserResult(context.getParser().parseType(declr.type().getCanonicalGenericsName())),
                                                                 methodCallExpr);

                                Type               castType = handleParserResult(context.getParser().parseType(declr.type().getCanonicalGenericsName()));
                                VariableDeclarator varDeclr = new VariableDeclarator(castType, declr.name());
                                varDeclr.setInitializer(castExpr);
                                VariableDeclarationExpr varDeclExpr = new VariableDeclarationExpr(varDeclr);

                                tempStmts.add(new ExpressionStmt(varDeclExpr));
                            }
                        }

                        tempStmts.addAll(statements);

                        return tempStmts;
                    };
                    break;
                default: // pojo
                    evalPre = (evalInfo, context, statements) -> {
                        NodeList tempStmts = new NodeList<Statement>();
                        context.getInputs().stream().forEach(var -> {
                            Declaration declr = evalInfo.allVars().get(var);

                            ResolvedType                     resolvedType = context.getFacade().getSymbolSolver().classToResolvedType(info.contextDeclaration().type().getClazz());
                            ResolvedReferenceTypeDeclaration d            = resolvedType.asReferenceType().getTypeDeclaration().get();

                            MethodUsage method = MVELToJavaRewriter.findGetterSetter("get", declr.name(), 0, d);

                            MethodCallExpr methodCallExpr = new MethodCallExpr(new NameExpr(info.contextDeclaration().name()), method.getName());

                            Type targetType = handleParserResult(context.getParser().parseType(declr.type().getCanonicalGenericsName()));

                            VariableDeclarator varDeclr = new VariableDeclarator(targetType, declr.name());
                            varDeclr.setInitializer(methodCallExpr);
                            VariableDeclarationExpr varDeclExpr = new VariableDeclarationExpr(varDeclr);

                            tempStmts.add(new ExpressionStmt(varDeclExpr));
                        });

                        tempStmts.addAll(statements);

                        return tempStmts;
                    };
            }
        }

        TranspiledResult input = MVELTranspiler.transpile(info, evalPre, returnsLastValue);

        return input;
    }

    private <T, K, R> CompilationUnit compileNoLoad(CompilerParameters<T, K, R> info) {
        TranspiledResult input = transpile(info, true);

        if (info.contentType() == ContentType.BLOCK) {
            injectBlockReturn(input.getBlock(), info);
        }

        fixVoidReturns(input.getBlock());
        convertReturns(input.getBlock(), input.getTranspilerContext(), info.outType());
        org.mvel3.transpiler.MVELToJavaRewriter.finishCollectionLiterals(input.getBlock());

        java.util.Set<String> modifiedVars = input.getTranspilerContext().getModifiedContextVars();
        if (!modifiedVars.isEmpty()) {
            wrapBodyInTryFinally(input.getBlock(), input.getTranspilerContext().getInputs().size(),
                    info.contextDeclaration().name(), modifiedVars);
        }

        org.mvel3.transpiler.CapturedVariables.rewrite(input.getBlock());

        CompilationUnit unit = new CompilationUnitGenerator(input.getTranspilerContext().getParser()).createCompilationUnit(input, info);

        importBigNumber(unit, "BigDecimal");
        importBigNumber(unit, "BigInteger");

        ClassFilterValidator.validate(unit, info.classFilter(), info.classLoader());

        return unit;
    }

    static <T, K, R> void injectBlockReturn(com.github.javaparser.ast.stmt.BlockStmt body, CompilerParameters<T, K, R> evalInfo) {
        NodeList<Statement> stmts = body.getStatements();

        if (stmts.isEmpty()) {
            body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(new com.github.javaparser.ast.expr.NullLiteralExpr()));
            return;
        }

        Statement last = stmts.get(stmts.size() - 1);
        while (last != null && last.isBlockStmt()) {
            com.github.javaparser.ast.stmt.BlockStmt innerBlock = last.asBlockStmt();
            stmts.remove(stmts.size() - 1);
            stmts.addAll(innerBlock.getStatements());
            last = stmts.isEmpty() ? null : stmts.get(stmts.size() - 1);
        }

        if (last == null) {
            body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(new com.github.javaparser.ast.expr.NullLiteralExpr()));
            return;
        }

        stripUnreachable(body);
        last = stmts.get(stmts.size() - 1);

        if (Reachability.isEnd(last)) {
            return;
        }

        if (evalInfo.outType().isVoid()) {
            body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(new com.github.javaparser.ast.expr.NullLiteralExpr()));
        } else if (last.isExpressionStmt()) {
            com.github.javaparser.ast.expr.Expression expr = last.asExpressionStmt().getExpression();
            if (expr.isVariableDeclarationExpr()) {
                String varName = expr.asVariableDeclarationExpr().getVariable(0).getNameAsString();
                body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(new NameExpr(varName)));
            } else if (expr.isAssignExpr() && expr.asAssignExpr().getTarget().isNameExpr()) {
                String varName = expr.asAssignExpr().getTarget().asNameExpr().getNameAsString();
                body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(new NameExpr(varName)));
            } else if (isVoidExpression(expr)) {
                body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(new com.github.javaparser.ast.expr.NullLiteralExpr()));
            } else {
                last.replace(new com.github.javaparser.ast.stmt.ReturnStmt(expr));
            }
        } else {
            String value = LastValue.store(body, MVELCompiler::isVoidExpression);
            body.addStatement(new com.github.javaparser.ast.stmt.ReturnStmt(
                    value == null ? new com.github.javaparser.ast.expr.NullLiteralExpr() : new NameExpr(value)));
        }
    }

    private static boolean isVoidExpression(com.github.javaparser.ast.expr.Expression expr) {
        try {
            return expr.calculateResolvedType().isVoid();
        } catch (Exception e) {
            return expr.isMethodCallExpr() && isVoidWhateverTheOverload(expr.asMethodCallExpr());
        }
    }

    /** For a call that cannot be resolved, as the type of one of its arguments, such as a lambda, is not known. */
    private static boolean isVoidWhateverTheOverload(MethodCallExpr call) {
        try {
            var methods = call.getScope().orElseThrow().calculateResolvedType().asReferenceType().getAllMethods().stream()
                              .filter(m -> m.getName().equals(call.getNameAsString()) && m.getNumberOfParams() == call.getArguments().size())
                              .toList();
            return !methods.isEmpty() && methods.stream().allMatch(m -> m.getReturnType().isVoid());
        } catch (Exception e) {
            return false;
        }
    }

    static void fixVoidReturns(com.github.javaparser.ast.stmt.BlockStmt body) {
        body.findAll(com.github.javaparser.ast.stmt.ReturnStmt.class).stream()
            .filter(ret -> ret.getExpression().isEmpty() && isReturnOf(body, ret))
            .forEach(ret -> ret.setExpression(new com.github.javaparser.ast.expr.NullLiteralExpr()));
        NodeList<Statement> stmts = body.getStatements();
        for (int i = 0; i < stmts.size(); i++) {
            Statement stmt = stmts.get(i);
            if (stmt.isReturnStmt()) {
                com.github.javaparser.ast.stmt.ReturnStmt ret = stmt.asReturnStmt();
                if (ret.getExpression().isPresent() && isVoidExpression(ret.getExpression().get())) {
                    com.github.javaparser.ast.expr.Expression expr = ret.getExpression().get();
                    stmts.set(i, new ExpressionStmt(expr));
                    stmts.add(i + 1, new com.github.javaparser.ast.stmt.ReturnStmt(new com.github.javaparser.ast.expr.NullLiteralExpr()));
                    i++;
                }
            }
        }
    }


    /** Converts the numbers that the code returns, if the result is declared as another numeric type or as a String. */
    private static void convertReturns(com.github.javaparser.ast.stmt.BlockStmt body, org.mvel3.transpiler.context.TranspilerContext<?, ?, ?> context, org.mvel3.Type<?> outType) {
        if (outType.isVoid() || outType.getClazz() == Object.class) {return;}
        Class<?>     type   = outType.getClazz();
        boolean      isConverted = type == String.class || type == Character.class || Number.class.isAssignableFrom(type) && type.getName().startsWith("java.");
        ResolvedType target      = isConverted ? context.getFacade().getSymbolSolver().classToResolvedType(type) : null;
        body.findAll(com.github.javaparser.ast.stmt.ReturnStmt.class, ret -> ret.getExpression().isPresent() && isReturnOf(body, ret)).forEach(ret -> {
            com.github.javaparser.ast.expr.Expression expr = ret.getExpression().orElseThrow();
            if (LastValue.isStored(expr)) {
                ret.setExpression(new MethodCallExpr(new NameExpr("org.mvel3.MvelRuntime"), "convert", NodeList.nodeList(expr,
                        new com.github.javaparser.ast.expr.ClassExpr(new com.github.javaparser.ast.type.ClassOrInterfaceType(null, type.getCanonicalName())))));
                if (outType.getGenerics() != null && !outType.getGenerics().isEmpty()) {
                    ret.setExpression(new CastExpr(handleParserResult(context.getParser().parseType(outType.getCanonicalGenericsName())),
                                                   ret.getExpression().get()));
                }
                return;
            }
            if (target == null) {return;}
            ResolvedType source;
            try {
                source = expr.calculateResolvedType();
            } catch (RuntimeException e) {
                return; // left to javac
            }
            com.github.javaparser.ast.expr.Expression converted = context.getCoercer().convertNumber(source, expr, target);
            if (converted == null && org.mvel3.transpiler.CoerceRewriter.isNumber(source)) {
                converted = context.getCoercer().coerce(source, expr, target);
            }
            if (converted != null) {
                ret.setExpression(converted);
            }
        });
    }

    /** Whether it returns from the code itself, and not from a lambda or a method of a class in it. */
    private static boolean isReturnOf(com.github.javaparser.ast.stmt.BlockStmt code, com.github.javaparser.ast.stmt.ReturnStmt ret) {
        com.github.javaparser.ast.Node node = ret;
        while (node != null && node != code) {
            if (node instanceof com.github.javaparser.ast.expr.LambdaExpr || node instanceof com.github.javaparser.ast.body.BodyDeclaration) {
                return false;
            }
            node = node.getParentNode().orElse(null);
        }
        return true;
    }

    /** Imports the class if a literal such as <code>5B</code>, or a sum with one, uses it and the script does not import it. */
    private static void importBigNumber(CompilationUnit unit, String name) {
        boolean isImported = unit.getImports().stream()
                                 .anyMatch(i -> !i.isStatic() && i.getName().getIdentifier().equals(name));
        boolean isUsed = !isImported
                         && (!unit.findAll(NameExpr.class, n -> n.getNameAsString().equals(name)).isEmpty()
                             || !unit.findAll(com.github.javaparser.ast.type.ClassOrInterfaceType.class,
                                              t -> t.getNameAsString().equals(name) && t.getScope().isEmpty()).isEmpty());
        if (isUsed) {
            unit.addImport("java.math." + name);
        }
    }

    static void stripUnreachable(com.github.javaparser.ast.stmt.BlockStmt block) {
        NodeList<Statement> stmts = block.getStatements();
        for (int i = 0; i < stmts.size(); i++) {
            Statement stmt = stmts.get(i);
            if (stmt.isBlockStmt()) {
                stripUnreachable(stmt.asBlockStmt());
            }
            if (Reachability.isEnd(stmt)) {
                while (stmts.size() > i + 1) {
                    stmts.remove(stmts.size() - 1);
                }
                break;
            }
        }
    }


    private <C, W, O> Evaluator<C, W, O> compileEvaluator(CompilationUnit unit, CompilerParameters<C, W, O> info) {
        String javaFQN = evaluatorFullQualifiedName(unit);
        ClassManager clsManager = info.classManager();
        if (clsManager == null) {
            clsManager = new ClassManager();
        }

        if (LambdaRuntime.isPersistenceEnabled()) {
            // return the new class name
            javaFQN = compileEvaluatorClassWithPersistence(clsManager, info.classLoader(), unit, javaFQN);
        } else {
            compileEvaluatorClass(clsManager, info.classLoader(), unit, javaFQN);
        }

        Class<Evaluator<C, W, O>> evaluatorDefinition = clsManager.getClass(javaFQN);

        Evaluator<C, W, O> evaluator;
        java.util.List<Class<?>> ctorTypes = new java.util.ArrayList<>();
        java.util.List<Object> ctorArgs = new java.util.ArrayList<>();
        if (info.operatorRegistry() != null && info.operatorRegistry().hasManagedOperators()) {
            ctorTypes.add(org.mvel3.operator.OperatorRegistry.class);
            ctorArgs.add(info.operatorRegistry());
        }
        if (info.shadowRegistry() != null) {
            ctorTypes.add(org.mvel3.shadow.ShadowRegistry.class);
            ctorArgs.add(info.shadowRegistry());
        }
        if (info.metaModel() != null) {
            ctorTypes.add(org.mvel3.trait.MetaModel.class);
            ctorArgs.add(info.metaModel());
        }
        if (ctorTypes.isEmpty()) {
            evaluator = createEvaluatorInstance(evaluatorDefinition);
        } else {
            try {
                java.lang.reflect.Constructor<Evaluator<C, W, O>> ctor =
                    (java.lang.reflect.Constructor<Evaluator<C, W, O>>) evaluatorDefinition.getConstructor(ctorTypes.toArray(Class[]::new));
                evaluator = ctor.newInstance(ctorArgs.toArray());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        return evaluator;
    }

    public Method getMethod(Class contextClass, String var)  {
        Method method = null;
        try {
            String getterName = "get" + StringUtils.ucFirst(var);
            method = contextClass.getMethod(getterName);
        } catch (NoSuchMethodException e) {
            // swallow
        }

        try {
            method = contextClass.getMethod(var);
        } catch (NoSuchMethodException e) {
            // swallow
        }

        return method;
    }


    record LambdaRegistration(int physicalId, String newFqn) {}

    static LambdaRegistration registerAndRename(CompilationUnit unit, String currentFqn) {
        return registerAndRename(unit, currentFqn, LambdaRuntime.getInstance().catalog());
    }

    static LambdaRegistration registerAndRename(CompilationUnit unit, String currentFqn, LambdaCatalog catalog) {
        MethodDeclaration methodDeclaration = unit.findFirst(MethodDeclaration.class).orElseThrow();
        LambdaKey lambdaKey = LambdaUtils.createLambdaKeyFromMethodDeclaration(methodDeclaration);
        int physicalId = catalog.register(lambdaKey).physicalId();
        String oldClassName = currentFqn.substring(currentFqn.lastIndexOf('.') + 1);
        String newClassName = oldClassName + "_" + physicalId;
        ClassOrInterfaceDeclaration classOrInterfaceDeclaration = unit.findFirst(ClassOrInterfaceDeclaration.class).orElseThrow();
        classOrInterfaceDeclaration.setName(newClassName);
        classOrInterfaceDeclaration.getConstructors().forEach(c -> c.setName(newClassName));
        String newFqn = currentFqn.substring(0, currentFqn.lastIndexOf('.') + 1) + newClassName;
        return new LambdaRegistration(physicalId, newFqn);
    }

    static String evaluatorFullQualifiedName(CompilationUnit evaluatorCompilationUnit) {
        ClassOrInterfaceDeclaration evaluatorClass = evaluatorCompilationUnit
                .findFirst(ClassOrInterfaceDeclaration.class)
                .orElseThrow(() -> new RuntimeException("class expected"));

        String evaluatorClassName = evaluatorClass.getNameAsString();
        Name packageName = evaluatorCompilationUnit.getPackageDeclaration().map(PackageDeclaration::getName)
                .orElseThrow(() -> new RuntimeException("No package in template"));
        return String.format("%s.%s", packageName, evaluatorClassName);
    }

    private <T> T createEvaluatorInstance(Class<T> evaluatorDefinition) {
        T evaluator;
        try {
            evaluator = (T) evaluatorDefinition.getConstructor().newInstance();
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
        return evaluator;
    }

    private <T> T createEvaluatorInstance(Class<T> evaluatorDefinition, org.mvel3.operator.OperatorRegistry registry) {
        T evaluator;
        try {
            evaluator = (T) evaluatorDefinition.getConstructor(org.mvel3.operator.OperatorRegistry.class).newInstance(registry);
        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
            throw new RuntimeException(e);
        }
        return evaluator;
    }

    private void compileEvaluatorClass(ClassManager classManager, ClassLoader classLoader, CompilationUnit compilationUnit, String javaFQN) {
        if (compileStraightToBytecode(classManager, classLoader, compilationUnit, javaFQN) != null) {
            COMPILE_INVOCATIONS.incrementAndGet();
            return;
        }
        Map<String, String> sources = Collections.singletonMap(
                javaFQN,
                PrintUtil.printNode(compilationUnit)
        );
        KieMemoryCompiler.compile(classManager, sources, classLoader);
        DirectBytecode.compiledByJavacInstead();
        COMPILE_INVOCATIONS.incrementAndGet();
    }

    /**
     * Compiles the unit without printing it as Java and without javac.
     *
     * @return the classes that were defined, or null if that way of compiling is off, the unit holds
     *         something the bytecode backend cannot compile yet, or the JVM refuses what the backend
     *         produced; the caller then compiles the unit with javac
     */
    static Map<String, byte[]> compileStraightToBytecode(ClassManager classManager, ClassLoader classLoader, CompilationUnit compilationUnit, String javaFQN) {
        if (DirectBytecode.mode() == DirectBytecode.Mode.OFF) {
            return null;
        }
        String sourceFile = javaFQN.substring(javaFQN.lastIndexOf('.') + 1) + ".mvel";
        Map<String, byte[]> classes = DirectBytecode.compile(compilationUnit, classLoader, sourceFile);
        if (classes == null) {
            return null;
        }
        try {
            classManager.define(classes);
            // A class that is not hidden is verified when it is first used. Use it now, while javac can
            // still take over.
            for (String name : classes.keySet()) {
                Class<?> defined = classManager.getClass(name);
                if (defined != null && !defined.isHidden()) {
                    Class.forName(defined.getName(), true, defined.getClassLoader());
                }
            }
            return classes;
        } catch (LinkageError | ClassNotFoundException e) {
            classManager.discard(classes);
            LinkageError error = e instanceof LinkageError ? (LinkageError) e : new LinkageError(e.getMessage(), e);
            DirectBytecode.rejectedByJvm(error);
            if (DirectBytecode.mode() == DirectBytecode.Mode.REQUIRE) {
                throw error;
            }
            log.warn("The JVM refused the bytecode generated for {}; compiling it with javac instead", javaFQN, e);
            return null;
        }
    }

    private String compileEvaluatorClassWithPersistence(ClassManager classManager, ClassLoader classLoader, CompilationUnit compilationUnit, String javaFQN) {
        LambdaRegistration reg = registerAndRename(compilationUnit, javaFQN);
        int physicalId = reg.physicalId();
        String newJavaFQN = reg.newFqn();

        LambdaRuntime rt = LambdaRuntime.getInstance();
        if (rt.persistenceManager().artifactExists(physicalId)) {
            ArtifactRef ref = rt.persistenceManager().artifactFor(physicalId).orElseThrow();
            log.info("Reading the persisted lambda class {}", newJavaFQN);
            try {
                LambdaArtifactLoader.loadOrDefinePersistedClass(classManager, ref);
            } catch (Exception e) {
                throw new RuntimeException("Failed to load persisted lambda class from " + ref.classFile(), e);
            }
        } else {
            log.info("Persisting lambda class {}", newJavaFQN);
            List<Path> persistedFiles;
            Map<String, byte[]> direct = compileStraightToBytecode(classManager, classLoader, compilationUnit, newJavaFQN);
            if (direct != null) {
                persistedFiles = KieMemoryCompiler.persist(direct, rt.config().persistenceRoot());
            } else {
                String newSource = PrintUtil.printNode(compilationUnit);
                Map<String, String> sources = Collections.singletonMap(newJavaFQN, newSource);
                persistedFiles = KieMemoryCompiler.compileAndPersist(classManager, sources, classLoader, null, rt.config().persistenceRoot());
                DirectBytecode.compiledByJavacInstead();
            }
            COMPILE_INVOCATIONS.incrementAndGet();
            // There may be more files: those of the classes nested in the evaluator.
            String fileName = newJavaFQN.substring(newJavaFQN.lastIndexOf('.') + 1) + ".class";
            Path classFile = persistedFiles.stream().filter(file -> file.endsWith(fileName)).findFirst().orElseThrow();
            rt.persistenceManager().attachArtifact(physicalId, new ArtifactRef(newJavaFQN, classFile));
        }

        return newJavaFQN;
    }

    private static void wrapBodyInTryFinally(com.github.javaparser.ast.stmt.BlockStmt body, int extractionCount, String ctxName, java.util.Set<String> modifiedVars) {
        java.util.List<Statement> allStmts = new java.util.ArrayList<>(body.getStatements());
        java.util.List<Statement> extraction = new java.util.ArrayList<>(allStmts.subList(0, extractionCount));
        java.util.List<Statement> bodyStmts = new java.util.ArrayList<>(allStmts.subList(extractionCount, allStmts.size()));
        body.getStatements().clear(); // first, as it takes the parent from the statements

        com.github.javaparser.ast.stmt.BlockStmt finallyBlock = new com.github.javaparser.ast.stmt.BlockStmt();
        for (String varName : modifiedVars) {
            com.github.javaparser.ast.expr.MethodCallExpr putCall = new com.github.javaparser.ast.expr.MethodCallExpr(new NameExpr(ctxName), "put");
            putCall.addArgument(new com.github.javaparser.ast.expr.StringLiteralExpr(varName));
            putCall.addArgument(new NameExpr(varName));
            finallyBlock.addStatement(new ExpressionStmt(putCall));
        }

        com.github.javaparser.ast.stmt.BlockStmt tryBody = new com.github.javaparser.ast.stmt.BlockStmt(new NodeList<>(bodyStmts));
        com.github.javaparser.ast.stmt.TryStmt tryStmt = new com.github.javaparser.ast.stmt.TryStmt(tryBody, new NodeList<>(), finallyBlock);

        extraction.forEach(body::addStatement);
        body.addStatement(tryStmt);
    }
}
