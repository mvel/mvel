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

package org.mvel3.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.resolution.types.ResolvedType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.mvel3.Address;
import org.mvel3.ClassManager;
import org.mvel3.Gender;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.MVELCompiler;
import org.mvel3.Person;
import org.mvel3.TranspilerTest.BaseExecutorClass;
import org.mvel3.Type;
import org.mvel3.parser.MvelParser;
import org.mvel3.parser.ast.expr.BigDecimalLiteralExpr;
import org.mvel3.parser.ast.expr.BigIntegerLiteralExpr;
import org.mvel3.parser.ast.expr.DrlNameExpr;
import org.mvel3.parser.ast.expr.HalfBinaryExpr;
import org.mvel3.parser.ast.expr.InlineCastExpr;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpression;
import org.mvel3.parser.ast.expr.ListCreationLiteralExpressionElement;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpression;
import org.mvel3.parser.ast.expr.MapCreationLiteralExpressionKeyValuePair;
import org.mvel3.parser.ast.expr.ModifyStatement;
import org.mvel3.parser.ast.expr.NullSafeFieldAccessExpr;
import org.mvel3.parser.ast.expr.NullSafeMethodCallExpr;
import org.mvel3.parser.ast.visitor.MvelExpressions;
import org.mvel3.parser.ast.expr.WithStatement;
import org.mvel3.transpiler.MVELTranspiler;
import org.mvel3.transpiler.TranspiledResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test class for type resolution with mvel3 custom AST nodes, without rewriting.
 * Note: DrlxExpression specific nodes (PointFreeExpr, HalfPointFreeExpr) are tested in TypeResolveTestDrlxExpression
 */
class TypeResolveTest {

    // At the moment, I want to test legacy JavaParser first to check how type resolution works with custom AST nodes.
    @BeforeAll
    public static void chooseParser() {
//        MvelParser.Factory.USE_ANTLR = false;
        MvelParser.Factory.USE_ANTLR = true;
    }

    @BeforeAll
    public static void disableRewrite() {
        MVELTranspiler.ENABLE_REWRITE = false;
    }

    @AfterAll
    public static void restoreRewrite() {
        MVELTranspiler.ENABLE_REWRITE = true;
    }

    private CompilationUnit  transpileWithoutRewrite(Consumer<MVELBuilder<Map<String, Object>, Void,Object>> contextUpdater,
                       String inputExpression) {
        MVELBuilder.ContentBuilder<Map<String, Object>, Void, Object> contentBuilder = MVEL.map().<Object>out(Type.OBJECT);

        MVELBuilder<Map<String, Object>, Void, Object> mvelBuilder;
        if (inputExpression.indexOf(';') > 0 || inputExpression.contains("{")) {
            mvelBuilder = contentBuilder.block(inputExpression);
        } else {
            mvelBuilder = contentBuilder.expression(inputExpression);
        }

        mvelBuilder.classManager(new ClassManager())
                .classLoader(ClassLoader.getSystemClassLoader())
                .generatedSuperName(BaseExecutorClass.class.getName());

        Set<String> imports = new HashSet<>();
        imports.add(List.class.getCanonicalName());
        imports.add(java.util.ArrayList.class.getCanonicalName());
        imports.add(java.util.HashMap.class.getCanonicalName());
        imports.add(Map.class.getCanonicalName());
        imports.add(BigDecimal.class.getCanonicalName());
        imports.add(BigInteger.class.getCanonicalName());
        imports.add(Address.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
        imports.add(Gender.class.getCanonicalName());

        mvelBuilder.imports(imports) ;

        contextUpdater.accept(mvelBuilder);

        TranspiledResult compiled = new MVELCompiler().transpile(mvelBuilder.build());
        return compiled.getUnit();
    }

    protected BlockStmt getFirstMethodBody(CompilationUnit unit) {
        return unit.getType(0).getMember(0).asMethodDeclaration().getBody().get();
    }

    @Test
    void testString() {
        // plain Java. Rewrite doesn't matter here
        String input = "{ String str = \"Hello\";\n" +
                "return str.length(); }";

        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, input);
        BlockStmt body = getFirstMethodBody(unit);

        // "str" is the return expression
        NameExpr nameExpr = body.getStatement(1).asReturnStmt().getExpression().get().asMethodCallExpr().getScope().get().asNameExpr();

        ResolvedType resolvedType = nameExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.lang.String");
    }

    @Test
    void testCast() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("l", List.class),
                                                       "{ ((ArrayList)l).removeRange(0, 10); }");
        BlockStmt body = getFirstMethodBody(unit);

        // (ArrayList)l
        CastExpr castExpr = body.getStatement(1).asBlockStmt().getStatement(0).asExpressionStmt().getExpression()
                .asMethodCallExpr().getScope().get().asEnclosedExpr().getInner().asCastExpr();

        ResolvedType resolvedType = castExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.util.ArrayList");
    }

    @Test
    void testInlineCast() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("l", List.class),
                                            "{ l#ArrayList#removeRange(0, 10); }");
        BlockStmt body = getFirstMethodBody(unit);

        // "l#ArrayList#"
        InlineCastExpr inlineCastExpr = MvelExpressions.asInlineCastExpr(body.getStatement(1).asBlockStmt().getStatement(0).asExpressionStmt().getExpression()
                .asMethodCallExpr().getScope().get());

        ResolvedType resolvedType = inlineCastExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.util.ArrayList");
    }

    @Test
    void testFullyQualifiedInlineCast() {
        // FullyQualifiedInlineCast is not actually created. We will eventually remove the class
    }

    @Disabled("HalfBinaryExpr rewriting is not yet implemented. Also not parsed by ANTLR yet.")
    @Test
    void testHalfBinaryExpr() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("value", Integer.class),
                                                       "{ return value > 1 && < 5; }");
        BlockStmt body = getFirstMethodBody(unit);

        HalfBinaryExpr halfBinaryExpr = body.findFirst(HalfBinaryExpr.class)
                .orElseThrow(() -> new AssertionError("Missing HalfBinaryExpr"));

        ResolvedType resolvedType = halfBinaryExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("boolean");
    }

    @Test
    void testBigDecimalLiteral() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, "{ return 10.5B; }");
        BlockStmt body = getFirstMethodBody(unit);

        ReturnStmt returnStmt = body.findFirst(ReturnStmt.class)
                .orElseThrow(() -> new AssertionError("Missing return statement"));
        BigDecimalLiteralExpr bigDecimalLiteral = MvelExpressions.asBigDecimalLiteralExpr(returnStmt.getExpression()
                .orElseThrow(() -> new AssertionError("Return without expression")));

        ResolvedType resolvedType = bigDecimalLiteral.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.math.BigDecimal");
    }

    @Test
    void testBigIntegerLiteral() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, "{ return 10I; }");
        BlockStmt body = getFirstMethodBody(unit);

        ReturnStmt returnStmt = body.findFirst(ReturnStmt.class)
                .orElseThrow(() -> new AssertionError("Missing return statement"));
        BigIntegerLiteralExpr bigIntegerLiteral = MvelExpressions.asBigIntegerLiteralExpr(returnStmt.getExpression()
                .orElseThrow(() -> new AssertionError("Return without expression")));

        ResolvedType resolvedType = bigIntegerLiteral.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.math.BigInteger");
    }

    @Test
    void testDrlNameExpr() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("person", Person.class),
                                                       "{ return person; }");
        BlockStmt body = getFirstMethodBody(unit);

        ReturnStmt returnStmt = body.findFirst(ReturnStmt.class)
                .orElseThrow(() -> new AssertionError("Missing return statement"));
        Expression expression = returnStmt.getExpression()
                .orElseThrow(() -> new AssertionError("Return without expression"));

        assertThat(expression).isInstanceOf(DrlNameExpr.class);
        DrlNameExpr drlNameExpr = (DrlNameExpr) expression;
        assertThat(drlNameExpr.getBackReferencesCount()).isZero();

        ResolvedType resolvedType = drlNameExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Person.class.getCanonicalName());
    }

    @Test
    void testListCreationLiteralExpression() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, "{ return [1, 2, 3]; }");
        BlockStmt body = getFirstMethodBody(unit);

        Expression expression = body.getStatement(0).asReturnStmt().getExpression()
                .orElseThrow(() -> new AssertionError("Return without expression"));
        assertThat(expression).isInstanceOf(ListCreationLiteralExpression.class);

        ResolvedType resolvedType = expression.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.util.List<int>");
    }

    @Test
    void testListCreationLiteralExpressionElement() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, "{ return [\"a\"]; }");
        BlockStmt body = getFirstMethodBody(unit);

        ListCreationLiteralExpression listLiteral = body.findFirst(ListCreationLiteralExpression.class)
                .orElseThrow(() -> new AssertionError("Missing ListCreationLiteralExpression"));
        ListCreationLiteralExpressionElement element = MvelExpressions.asListCreationLiteralExpressionElement(listLiteral.getExpressions().get(0));

        ResolvedType resolvedType = element.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.lang.String");
    }

    @Test
    void testMapCreationLiteralExpression() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, "{ return [\"a\": 1, \"b\": 2]; }");
        BlockStmt body = getFirstMethodBody(unit);

        Expression expression = body.getStatement(0).asReturnStmt().getExpression()
                .orElseThrow(() -> new AssertionError("Return without expression"));
        assertThat(expression).isInstanceOf(MapCreationLiteralExpression.class);

        ResolvedType resolvedType = expression.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.util.Map<java.lang.String, int>");
    }

    @Test
    void testMapCreationLiteralExpressionKeyValuePair() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> {}, "{ return [\"a\": \"b\"]; }");
        BlockStmt body = getFirstMethodBody(unit);

        MapCreationLiteralExpression mapLiteral = body.findFirst(MapCreationLiteralExpression.class)
                .orElseThrow(() -> new AssertionError("Missing MapCreationLiteralExpression"));
        MapCreationLiteralExpressionKeyValuePair entry = MvelExpressions.asMapCreationLiteralExpressionKeyValuePair(mapLiteral.getExpressions().get(0));

        ResolvedType resolvedType = entry.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo("java.util.Map.Entry<K, V>");
    }

    // Useful to debug how type resolution works with FieldAccessExpr
    @Test
    void testFieldAccessExpr() {

        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("person", Person.class),
                                                       "{ return person.address == null; }");
        BlockStmt body = getFirstMethodBody(unit);

        FieldAccessExpr fieldAccessExpr = body.findFirst(FieldAccessExpr.class)
                .orElseThrow(() -> new AssertionError("Missing FieldAccessExpr"));

        ResolvedType resolvedType = fieldAccessExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Address.class.getCanonicalName());
    }

    @Disabled("Need some enhancements in javaparser TypeExtractor")
    @Test
    void testNullSafeFieldAccessExpr() {

        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("person", Person.class),
                                                                      "{ return person!.address == null; }");
        BlockStmt body = getFirstMethodBody(unit);

        NullSafeFieldAccessExpr nullSafeFieldAccessExpr = body.findFirst(NullSafeFieldAccessExpr.class)
                .orElseThrow(() -> new AssertionError("Missing NullSafeFieldAccessExpr"));

        ResolvedType resolvedType = nullSafeFieldAccessExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Address.class.getCanonicalName());
    }

    // Useful to debug how type resolution works with MethodCallExpr
    @Test
    void testMethodCallExpr() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("person", Person.class),
                                                       "{ return person.getAddress(); }");
        BlockStmt body = getFirstMethodBody(unit);

        MethodCallExpr methodCallExpr = body.findAll(MethodCallExpr.class)
                .stream()
                .filter(m -> m.getName().asString().equals("getAddress"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing MethodCallExpr"));

        ResolvedType resolvedType = methodCallExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Address.class.getCanonicalName());
    }

    @Disabled("Need some enhancements in javaparser TypeExtractor")
    @Test
    void testNullSafeMethodCallExpr() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("person", Person.class),
                                                                      "{ return person!.getAddress(); }");
        BlockStmt body = getFirstMethodBody(unit);

        NullSafeMethodCallExpr nullSafeMethodCallExpr = body.findFirst(NullSafeMethodCallExpr.class)
                .orElseThrow(() -> new AssertionError("Missing NullSafeMethodCallExpr"));

        ResolvedType resolvedType = nullSafeMethodCallExpr.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Address.class.getCanonicalName());
    }

    @Test
    void testModifyStatement() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("$p", Person.class),
                                                       "{ modify($p) { setAge(1); } }");
        BlockStmt body = getFirstMethodBody(unit);

        ModifyStatement modifyStatement = body.findFirst(ModifyStatement.class)
                .orElseThrow(() -> new AssertionError("Missing ModifyStatement"));

        // Test the modify expression (the object being modified)
        Expression target = modifyStatement.getTarget();
        assertThat(target).isInstanceOf(NameExpr.class);

        ResolvedType resolvedType = target.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Person.class.getCanonicalName());
    }

    @Test
    void testWithStatement() {
        CompilationUnit unit = transpileWithoutRewrite(ctx -> ctx.addDeclaration("$p", Person.class),
                                                       "{ with($p) { setAge(1); } }");
        BlockStmt body = getFirstMethodBody(unit);

        WithStatement withStatement = body.findFirst(WithStatement.class)
                .orElseThrow(() -> new AssertionError("Missing WithStatement"));

        // Test the with expression (the object in the with context)
        Expression target = withStatement.getTarget();
        assertThat(target).isInstanceOf(NameExpr.class);

        ResolvedType resolvedType = target.calculateResolvedType();
        assertThat(resolvedType.describe()).isEqualTo(Person.class.getCanonicalName());
    }
}
