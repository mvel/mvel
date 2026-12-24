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

import com.github.javaparser.ast.type.PrimitiveType.Primitive;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.MVELBuilder;
import org.mvel3.Type;
import org.mvel3.test.res.Foo;
import org.mvel3.test.res.Person;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mvel3.test.KnownIssues.assumeCompiledLambdasWork;

class MVELTranspilerTest implements TranspilerTest {

    // To switch between JavaParser and ANTLR4 parsers. This will be removed once ANTLR4 is the only parser.
    @BeforeAll
    static void enableAntlrParser() {
    }

    @Test
    void testAssignmentIncrement() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "i += 10;",
             "i += 10;");
    }

    @Test
    void testPostfixIncrement() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "i++;",
             MVELBuilder.CONTEXT_NAME + ".put(\"i\", ++i);");
    }

    @Test
    void testPrefixIncrement() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "++i;",
             MVELBuilder.CONTEXT_NAME + ".put(\"i\", ++i);");
    }

    @Test
    void testPostfixDecrement() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "i--;",
             MVELBuilder.CONTEXT_NAME + ".put(\"i\", --i);");
    }

    @Test
    void testPrefixDecrement() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "--i;",
             MVELBuilder.CONTEXT_NAME + ".put(\"i\", --i);");
    }

    @Test
    void testPostfixIncrementInReturn() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "return i++;",
             "return org.mvel3.MvelRuntime.postIncrementMap(" + MVELBuilder.CONTEXT_NAME + ", \"i\", i);");
    }

    @Test
    void testPrefixIncrementInReturn() {
        test(ctx -> ctx.addDeclaration("i", Integer.class),
             "return ++i;",
             "return org.mvel3.MvelRuntime.putMap(" + MVELBuilder.CONTEXT_NAME + ", \"i\", ++i);");
    }

    @Test
    void testInlineCast1() {
        test(ctx -> ctx.addDeclaration("l", List.class),
             "l#ArrayList#removeRange(0, 10);",
             "((ArrayList)l).removeRange(0, 10);");
    }

    @Test
    void testInlineCast2() {
        test(ctx -> ctx.addDeclaration("l", List.class),
             "l#java.util.ArrayList#removeRange(0, 10);",
             "((java.util.ArrayList)l).removeRange(0, 10);");
    }

    @Test
    void testInlineCast3() {
        test(ctx -> ctx.addDeclaration("l", List.class),
             "l#ArrayList#[0];",
             "((ArrayList)l).get(0);");
    }

    @Test
    void testInlineCoercion4() {
        test(ctx -> {
            ctx.addDeclaration("l", Long.class);
            ctx.addImport(java.util.Date.class.getCanonicalName());},
             "var x = l#Date#;",
             "var x = new java.util.Date(l);");
    }

    @Test
    void testInlineCoercion5() {
        test(ctx -> {
                 ctx.addDeclaration("l", Long.class);
                 ctx.addImport(java.util.Date.class.getCanonicalName());},
             "var x = l#Date#getTime();",
             "var x = new java.util.Date(l).getTime();");
    }


    @Test
    void testAssignmentIncrementInFieldWithPrimitive() {
        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.age += 10;",
             "p.setAge(p.getAge() + 10);");
    }


    @Test
    void testConvertPropertyToAccessor() {
        String expectedJavaCode = "$p.getParent().getParent().getName();";

        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.parent.getParent().name;",
             expectedJavaCode);

        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.getParent().parent.name;",
             expectedJavaCode);

        test(ctx ->
                 ctx.addDeclaration("$p", Person.class),
             "$p.parent.parent.name;",
             expectedJavaCode);

        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.getParent().getParent().getName();",
             expectedJavaCode);
    }

    @Test
    void testConvertPropertyToAccessorForEach() {
        // The city rewrite wouldn't work, if it didn't know the generics
        test(ctx -> {ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("results", List.class, "<String>");},
             "for(var a: $p.addresses){\n" +
             "  results.add(a.city);\n" +
             "}\n",
             "for (var a : $p.getAddresses()) {\n" +
             "  results.add(a.getCity());\n" +
             "}\n");
    }

    @Test
    void testGenericsOnListAccess() {
        // The city rewrite wouldn't work, if it didn't know the generics
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "var x = $p.addresses[0].city + $p.addresses[1].city;",
             "var x = $p.getAddresses().get(0).getCity() + $p.getAddresses().get(1).getCity();");
    }

    @Test
    void testConvertIfConditionAndStatements() {
        String expectedJavaCode =  "if ($p.getAddresses() != null) {\n" +
                "  results.add($p.getName());\n" +
                "} else {\n" +
                "results.add($p.getAge());\n" +
                "}\n";

        test(ctx -> {ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("results", List.class, "<Object>");},
             "if($p.addresses != null){\n" +
                     "  results.add($p.name);\n" +
                     "} else {\n " +
                     "  results.add($p.age);" +
                     "}",
             expectedJavaCode);
    }

    @Test
    void testPrimitiveWithBigDecimal() {
        for(Primitive p : CoerceRewriter.DECIMAL_PRIMITIVES) {
            test("var x = 10B * " + p.toBoxedType() + ".MAX_VALUE;",
                 "var x = BigDecimal.valueOf(10)." +
                 "multiply(BigDecimal.valueOf(" + p.toBoxedType() + ".MAX_VALUE), MathContext.DECIMAL128);");
        }
    }

    @Test
    void testBoxTypeWithBigDecimalAndIntegerValue() {
        for(Primitive p : CoerceRewriter.DECIMAL_PRIMITIVES) {
            String value = (p == Primitive.CHAR) ? "'9'" : "\"9\"";
            test("var x = 10B * " + p.toBoxedType() + ".valueOf(" + value + ");",
                 "var x = BigDecimal.valueOf(10).multiply(BigDecimal.valueOf(" + p.toBoxedType() + ".valueOf(" + value + ")), MathContext.DECIMAL128);");
        }
    }

    @Test
    void testBoxTypeWithBigDecimalAndDecimalValue() {
        for(Primitive p : CoerceRewriter.DECIMAL_ONLY_PRIMITIVES) {
            test("var x = 10.1B * " + p.toBoxedType() + ".valueOf(\"10.2\");",
                 "var x = new BigDecimal(\"10.1\").multiply(BigDecimal.valueOf(" + p.toBoxedType() + ".valueOf(\"10.2\")), MathContext.DECIMAL128);");
        }
    }

    @Test
    void testBoxTypeWithBigInteger() {
        for(Primitive p : CoerceRewriter.INTEGER_PRIMITIVES) {
            String value = (p == Primitive.CHAR) ? "'9'" : "\"9\"";
            test(ctx -> {},
                 "var x = 10I * " + p.toBoxedType() + ".valueOf(" + value + ");",
                 "var x = BigInteger.valueOf(10).multiply(BigInteger.valueOf(" + p.toBoxedType() + ".valueOf(" + value + ")));");
        }
    }

    @Test
    void testPrimitiveWithBigInteger() {
        for(Primitive p : CoerceRewriter.INTEGER_PRIMITIVES) {
            test(ctx -> {},
                 "var x = 10I * " + p.toBoxedType() + ".MAX_VALUE;",
                 "var x = BigInteger.valueOf(10).multiply( BigInteger.valueOf(" + p.toBoxedType() + ".MAX_VALUE));");
        }
    }

    @Test // I changed this, to avoid implicit narrowing (mdp)
    void testPromoteBigDecimalToIntValueInsideIf() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("$m", BigDecimal.class);
             },
             "if($p.isEvenInt($p.salary.intValue()) && $p.isEvenInt($m.intValue())){}\n",
             "if($p.isEvenInt($p.getSalary().intValue()) && $p.isEvenInt($m.intValue())) {}\n");
    }

    @Test
    // I changed this, to avoid implicit narrowing (mdp)
    void testPromoteBigDecimalToIntValueInsideIfWithStaticMethod() {
        test(ctx -> {
                 ctx.addDeclaration("$m", BigDecimal.class);
                 ctx.addDeclaration("$p", Person.class);
                 ctx.addStaticImport(Person.class.getCanonicalName() + ".isEven");
             },
             "if(isEven($p.salary.intValue()) && isEven($m.intValue())){} ",
             "    if (isEven($p.getSalary().intValue()) && isEven($m.intValue())) {}\n");
    }


    @Test
    void testConvertPropertyToAccessorWhile() {
        String expectedJavaCode =  "while ($p.getAddresses() != null) {\n" +
                "  results.add($p.getName());\n" +
                "}\n";

        test(ctx -> {ctx.addDeclaration("$p", Person.class);
                     ctx.addDeclaration("results", List.class, "<String>");},
             "while($p.addresses != null){" +
                     "  results.add($p.name);\n" +
                     "}",
             expectedJavaCode);
    }

    @Test
    void testConvertPropertyToAccessorDoWhile() {
        String expectedJavaCode =  "do {\n" +
                "  results.add($p.getName());\n" +
                "} while ($p.getAddresses() != null);\n";

        test(ctx -> {
            ctx.addDeclaration("$p", Person.class);
            ctx.addDeclaration("results", List.class, "<String>");
             },
             "do {\n" +
                     "  results.add($p.name);\n" +
                     "} while($p.addresses != null);",
             expectedJavaCode);
    }

    @Test
    void testConvertPropertyToAccessorFor() {
        String expectedJavaCode =  "for (int i = 0; i < $p.getAddresses(); i++) {\n" +
                "  results.add($p.getName());\n" +
                "}";

        test(ctx -> {ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("results", List.class, "<String>");},
             "for(int i = 0; i < $p.addresses; i++) {\n" +
                     "  results.add($p.name);\n" +
                     "} ",
             expectedJavaCode);
    }

    @Test
    void testConvertPropertyToAccessorSwitch() {
        String expectedJavaCode =
                "        switch($p.getName()) {\n" +
                "            case \"Luca\":\n" +
                "                results.add($p.getName());\n" +
                "}";

        test(ctx -> {ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("results", List.class, "<String>");},
                     "        switch($p.name) {\n" +
                     "            case \"Luca\":\n" +
                     "                results.add($p.name);\n" +
                     "}",
             expectedJavaCode);
    }

    @Test
    void testAccessorInArguments() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "insert(\"Modified person age to 1 for: \" + $p.name);",
             "insert(\"Modified person age to 1 for: \" + $p.getName());");
    }

    @Test
    void testEnumField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "int key = $p.gender.getKey();",
             "int key = $p.getGender().getKey();");
    }

    @Test
    void testEnumConstant() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "int key = Gender.FEMALE.getKey();",
             "int key = Gender.FEMALE.getKey();");
    }

    @Test
    void testPublicField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.parentPublic.getParent().name;",
             "$p.parentPublic.getParent().getName();");

        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.getParent().parentPublic.name;",
             "$p.getParent().parentPublic.getName();");
    }

    @Test
    void testStaticdMethod() {
        System.out.println("string");
        test("System.out.println(\"Hello World\");",
             "System.out.println(\"Hello World\");");
    }

    @Test
    void testStringLength() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.name.length;",
             "$p.getName().length();");
    }

    @Test
    void testAssignment() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "Person np = $p; np = $p;",
             "Person np = $p; np = $p;");
    }

    @Test
    void testAssignmentUndeclared() {
        // This use to test that it wuold add in a type declaration.
        // However this functionality has been dropped. Users must declare type of use 'var', for the first time a var is used.
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "var np = $p;",
             "var np = $p;");
    }

    @Test
    void testSetter() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.name = \"Luca\";",
             "$p.setName(\"Luca\");");
    }

    @Test
    void testBoxingSetter() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.ageAsInteger = 20;",
             "$p.setAgeAsInteger(20);");
    }

    @Test
    void testSetterBigDecimal() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.salary = $p.salary + 50000;",
             "$p.setSalary($p.getSalary().add(BigDecimal.valueOf(50000), MathContext.DECIMAL128));");
    }

    @Test
    void testSetterBigDecimalConstant() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.salary = 50000;",
             "$p.setSalary(BigDecimal.valueOf(50000));");
    }

    @Test
    void testSetterBigDecimalConstantFromLong() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.salary = 50000L;", // notice it trims the trailing L
             "$p.setSalary(new BigDecimal(\"50000\"));");
    }

    @Test
    void testSetterCoerceToStringWithBigDecimal() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.name = BigDecimal.valueOf(1);",
             "$p.setName(java.util.Objects.toString(BigDecimal.valueOf(1), null));");
    }

    @Test
    void testSetterCoerceToStringWithBigDecimal2() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.salary = \"10.50\";",
             "$p.setSalary(new BigDecimal(\"10.50\"));");
    }

    @Test
    void testSetterStringWithBigDecimalFromField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.name = $p.salary;",
             "$p.setName(java.util.Objects.toString($p.getSalary(), null));");
    }

    @Test
    void testSetterStringWithBigDecimalFromVariable() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("$m", BigDecimal.class);
             },
             "$p.name = $m;",
             "$p.setName(java.util.Objects.toString($m, null));");
    }

    @Test
    void testSetterWithBigDecimalFromBigDecimalLiteral() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
             },
             "$p.name = 10000B;",
             "$p.setName(java.util.Objects.toString(BigDecimal.valueOf(10000), null));");
    }

    @Test
    void testSetterStringWithBigIntegerFromBigDecimalLiteral() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
             },
             "$p.name = 10000I;",
             "$p.setName(java.util.Objects.toString(BigInteger.valueOf(10000), null));");
    }

    @Test
    void testSetterStringWithBigDecimalFromBigDecimalConstant() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
             },
             "$p.name = BigDecimal.ZERO;",
             "$p.setName(java.util.Objects.toString(BigDecimal.ZERO, null));");
    }

    @Test
    void testSetterStringWithNull() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
             },
             "$p.name = null;",
             "$p.setName(null);");
    }

    @Test
    void testSetterBigDecimalConstantModify() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify ( $p )  { salary = 50000; }",
             "{$p.setSalary(BigDecimal.valueOf(50000)); update($p);}",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testSetterBigDecimalLiteralModify() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify ( $p )  { salary = 50000B; }",
             "{$p.setSalary(BigDecimal.valueOf(50000)); update($p);}",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testSetterBigDecimalLiteralModifyNegative() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify ( $p )  { salary = -50000B; }",
             "{$p.setSalary(BigDecimal.valueOf(-50000)); update($p);}",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testSetterBigDecimalLiteralModifyNot() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "var n = ~10I;",
             "var n = BigInteger.valueOf(10).not();");
    }

    @Test
    void testBigDecimalModulo() {
        test(ctx -> ctx.addDeclaration("$b1", BigDecimal.class),
             "java.math.BigDecimal result = $b1 % 2;",
             "java.math.BigDecimal result = $b1.remainder(BigDecimal.valueOf(2), MathContext.DECIMAL128);");
    }

    @Test
    void testBigDecimalModuloPromotion() {
        test("BigDecimal result = 12 % 10;",
             "BigDecimal result = BigDecimal.valueOf(12 % 10);");
    }

    @Test
    void testBigDecimalModuloWithOtherBigDecimal() {
        test(ctx -> {
                 ctx.addDeclaration("$b1", BigDecimal.class);
                 ctx.addDeclaration("$b2", BigDecimal.class);
             },
             "java.math.BigDecimal result = $b1 % $b2;",
             "java.math.BigDecimal result = $b1.remainder($b2, MathContext.DECIMAL128);");
    }

    @Test
    void testBigDecimalModuloOperationSumMultiply() {
        test(ctx -> {
                 ctx.addDeclaration("bd1", BigDecimal.class);
                 ctx.addDeclaration("bd2", BigDecimal.class);
                 ctx.addDeclaration("$p", Person.class);
             },
             "$p.salary = $p.salary + (bd1.multiply(bd2));",
             "$p.setSalary($p.getSalary().add(bd1.multiply(bd2), MathContext.DECIMAL128));\n");
    }

    @Test
    void testDoNotConvertAdditionInStringConcatenation() {
        test(ctx -> {ctx.addDeclaration("$p", Person.class); ctx.addDeclaration("list", List.class);},
                          "     list.add(\"before \" + $p + \", money = \" + $p.salary); " +
                          "     modify ( $p )  { " +
                          "      salary = 50000; " +
                          "}  " +
                          "     list.add(\"after \" + $p + \", money = \" + $p.salary); ",
                         "      list.add(\"before \" + $p + \", money = \" + $p.getSalary()); " +
                         "      {$p.setSalary(BigDecimal.valueOf(50000)); update($p);}" +
                         "      list.add(\"after \" + $p + \", money = \" + $p.getSalary()); ",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p", "list"));
    }

    @Test
    void testBigIntegerOperatorsWithDeclareRewrite() {
        for(String op : new String[] {"+", "-", "*", "/"} ) {
            String method = null;

            switch (op) {
                case "+" : method = "add"; break;
                case "-" : method = "subtract"; break;
                case "*" : method = "multiply"; break;
                case "/" : method = "divide"; break;
            }

            test(ctx -> ctx.addDeclaration("p", Person.class),
                 "var x = 10" + op + "p.ageAsBigInteger;",
                 "var x = new BigInteger(\"10\")." + method + "(p.getAgeAsBigInteger());"
                );

        }
    }

    @Test
    void testBigIntegerAssignOperatorsWithFieldAccessRewrite() {
        for(String op : new String[] {"+", "-", "*", "/"} ) {
            String method = null;

            switch (op) {
                case "+" : method = "add"; break;
                case "-" : method = "subtract"; break;
                case "*" : method = "multiply"; break;
                case "/" : method = "divide"; break;
            }

            test(ctx -> {
                     ctx.addDeclaration("p", Person.class);
                 },
                 "p.ageAsBigInteger " + op + "= 10;",
                 "p.setAgeAsBigInteger( p.getAgeAsBigInteger()." + method + "(new BigInteger(\"10\")));"
                );

        }
    }

    @Test
    void testBigIntegerAssignOperatorsWithMapRewrite() {
        for(String op : new String[] {"+", "-", "*", "/"} ) {
            String method = null;

            switch (op) {
                case "+" : method = "add"; break;
                case "-" : method = "subtract"; break;
                case "*" : method = "multiply"; break;
                case "/" : method = "divide"; break;
            }

            test(ctx -> {
                     ctx.addDeclaration("p", Person.class);
                 },
                 "p.bigIntegerMap[\"k1\"] " + op + "= 10;",
                 "p.getBigIntegerMap().put( \"k1\", p.getBigIntegerMap().get(\"k1\")." +
                 method + "(new BigInteger(\"10\")));"
                );

        }
    }

    @Test
    void testBigIntegerAssignOperatorsWithVarRewrite() {
        for(String op : new String[] {"+", "-", "*", "/"} ) {
            String method = null;

            switch (op) {
                case "+" : method = "add"; break;
                case "-" : method = "subtract"; break;
                case "*" : method = "multiply"; break;
                case "/" : method = "divide"; break;
            }

            test(ctx -> {
                     ctx.addDeclaration("b", BigDecimal.class);
                 },
                 "b " + op + "= 10;",
                 "b = b." + method + "(BigDecimal.valueOf(10), MathContext.DECIMAL128);"
                );

        }
    }

    @Test
    void testBigDecimalOperatorsWithRewrite() {
        for(String op : new String[] {"+", "-", "*", "/"} ) {
            String method = null;

            switch (op) {
                case "+" : method = "add"; break;
                case "-" : method = "subtract"; break;
                case "*" : method = "multiply"; break;
                case "/" : method = "divide"; break;
            }

            test(ctx -> {
                     ctx.addDeclaration("p", Person.class);
                 },
                 "var x = 10" + op + "p.salary;",
                 "var x = BigDecimal.valueOf(10)." + method + "(p.getSalary(), MathContext.DECIMAL128);"
                );
        }
    }

    @Test
    void testDeclationExpressionBigIntegerLiteral() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
             },
             "$p.ageAsBigInteger = 10000I;",
             "$p.setAgeAsBigInteger(BigInteger.valueOf(10000));");
    }

    @Test
    void testDeclationExpressionWithBigIntegerLiteral1() {
        test(ctx -> {
                 ctx.addDeclaration("p", Person.class);
             },
             "var x = 10*p.parentPublic.ageAsBigInteger;",
             "var x = new BigInteger(\"10\").multiply(p.parentPublic.getAgeAsBigInteger());"
             );

        test(ctx -> {
                 ctx.addDeclaration("p", Person.class);
             },
             "var x = p.parentPublic.ageAsBigInteger*10;",
             "var x = p.parentPublic.getAgeAsBigInteger().multiply(new BigInteger(\"10\"));"
            );
    }

    @Test
    void testDeclationExpressionWithBigIntegerLiteral2() {
        test(ctx -> {
                 ctx.addDeclaration("p", Person.class);
             },
             "var x = (10+10)*p.parentPublic.ageAsBigInteger;",
             "var x = BigInteger.valueOf(10 + 10).multiply(p.parentPublic.getAgeAsBigInteger());"
            );

        test(ctx -> {
                 ctx.addDeclaration("p", Person.class);
             },
             "var x = p.parentPublic.ageAsBigInteger*(10+10);",
             "var x = p.parentPublic.getAgeAsBigInteger().multiply(BigInteger.valueOf(10+10));"
            );
    }

    @Test
    void testDeclationExpressionWithBigIntegerLiteral3() {
        test(ctx -> {
                 ctx.addDeclaration("p", Person.class);
             },
             "var x = 10I*p.parentPublic.ageAsBigInteger;",
             "var x = BigInteger.valueOf(10).multiply(p.parentPublic.getAgeAsBigInteger());"
            );

        test(ctx -> {
                 ctx.addDeclaration("p", Person.class);
             },
             "var x = p.parentPublic.ageAsBigInteger*10I;",
             "var x = p.parentPublic.getAgeAsBigInteger().multiply(BigInteger.valueOf(10));"
            );
    }

    @Test
    void testSetterPublicField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.nickName = \"Luca\";",
             "$p.nickName = \"Luca\";");
    }

    @Test
    void testInitializerArrayAccess() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "var l = new ArrayList(); " +
                     "l.add(\"first\"); " +
                     "System.out.println(l[0]);",
             "var l = new ArrayList(); " +
                     "l.add(\"first\"); " +
                     "System.out.println(l.get(0));");
    }


    @Test
    void testMapGet() {
        test(ctx -> ctx.addDeclaration("m", Map.class),
             "m[\"key\"];",
             "" +
                     "m.get(\"key\");\n" +
                     "");
    }

    @Test
    void testMapGetAsField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.items[\"key3\"];",
             "$p.getItems().get(\"key3\");");
    }

    @Test
    void testMapGetInMethodCall() {
        test(ctx -> ctx.addDeclaration("m", Map.class),
             "System.out.println(m[\"key\"]);",
             "System.out.println(m.get(\"key\"));");
    }




    @Test
    void testMapSet() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.items[\"key3\"] = \"value3\";",
             "$p.getItems().put(\"key3\", \"value3\");");
    }

    @Test
    void testListSet() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.streets[2] = \"value3\";",
             "$p.getStreets().set(2, \"value3\");");
    }

    @Test
    void testArraySet() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.roads[2] = \"value3\";",
             "$p.getRoads()[2] = \"value3\";");
    }

    @Test
    void testMapSetWithVariable() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "String key3 = \"key3\";\n" +
                     "$p.items[key3] = \"value3\";",
             "String key3 = \"key3\";\n" +
                     "$p.getItems().put(key3, \"value3\");");
    }

    @Test
    void testMapSetWithConstant() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.items[\"key3\"] = \"value3\";",
             "$p.getItems().put(\"key3\", \"value3\");");
    }

    @Test
    void testMapSetWithVariableCoercionString() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.items[\"key\"] = 2;",
             "$p.getItems().put(\"key\", String.valueOf(2));");
    }

    @Test
    void testMapPutWithVariableCoercionString() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.items[\"key\"] = 2;",
             "$p.getItems().put(\"key\", String.valueOf(2));");
    }

    @Test
    void testMapSetWithMapGetAsValueAndTypeParameterCoercion() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("s", String.class);
                 ctx.addDeclaration("map", Map.class, "<String, Integer>");
             },
             "$p.items[\"key4\"] = map[s];",
             "$p.getItems().put(\"key4\", java.util.Objects.toString(map.get(s), null));");
    }

    @Test
    void testMapSetWithMapGetAsValueAndTypeParameterCoercionAndCompoundOperator() {

        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("s", String.class);
                 ctx.addDeclaration("map", Map.class, "<String, Integer>");
             },
             "$p.items[\"key4\"] += map[s];",
             "$p.getItems().put(\"key4\", $p.getItems().get(\"key4\") + map.get(s));");
    }

    @Test
    void testVariableAssignmentWithCoercion() {
        test(ctx -> {
                 ctx.addDeclaration("s", String.class);
                 ctx.addDeclaration("map", Map.class, "<String, Integer>");
             },
             "s = map[s];",
             "s = java.util.Objects.toString(map.get(s), null);");
    }

    @Test
    void testMapSetToNewMap() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
                     "Map<String, String> newhashmap = new HashMap<>();\n" +
                     "$p.items = newhashmap;\n",
                     "Map<String, String> newhashmap = new HashMap<>(); \n" +
                     "$p.setItems(newhashmap);");
    }

    @Test
    void testInitializerMap() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
                     "var m = new HashMap();\n" +
                     "m.put(\"key\", 2);\n" +
                     "System.out.println(m[\"key\"]);",
                     "var  m = new HashMap();\n" +
                     "m.put(\"key\", 2);\n" +
                     "System.out.println(m.get(\"key\"));");
    }

    @Test
    void testMixArrayMap() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),

                     "    var m = new HashMap<String, List>();\n" +
                     "    var l = new ArrayList<String>();\n" +
                     "    l.add(\"first\");\n" +
                     "    m.put(\"content\", l);\n" +
                     "    System.out.println(m[\"content\"][0]);\n" +
                     "    l.add(m[\"content\"][0]);",

                     "    var m = new HashMap<String, List>();\n" +
                     "    var l = new ArrayList<String>();\n" +
                     "    l.add(\"first\");\n" +
                     "    m.put(\"content\", l);\n" +
                     "    System.out.println(m.get(\"content\").get(0));\n" +
                     "    l.add(m.get(\"content\").get(0));");
    }

    @Test
    void testBigDecimal() {
        test(
                     "    BigDecimal sum = 0;\n" +
                     "    BigDecimal money = 10;\n" +
                     "    sum += money;\n" +
                     "    sum -= money;",

                     "   BigDecimal sum = BigDecimal.valueOf(0);\n" +
                     "   BigDecimal money =  BigDecimal.valueOf(10);\n" +
                     "   sum = sum.add(money, MathContext.DECIMAL128);\n" +
                     "   sum = sum.subtract(money, MathContext.DECIMAL128);");
    }

    @Test
    public void bigDecimalLessThan() {
        test("    BigDecimal zero = 0;\n" +
             "    BigDecimal ten = 10;\n" +
             "    if(zero < ten) {}",
             "BigDecimal zero = BigDecimal.valueOf(0);\n" +
             "    BigDecimal ten = BigDecimal.valueOf(10);\n" +
             "    if ((zero == null || ten == null ? false : zero.compareTo(ten) < 0)) {}");
    }

    @Test
    public void bigDecimalLessThanOrEqual() {
        test("BigDecimal zero = 0;\n" +
             "    BigDecimal ten = 10;\n" +
             "    if(zero <= ten) {}",
             "BigDecimal zero = BigDecimal.valueOf(0);\n" +
             "    BigDecimal ten = BigDecimal.valueOf(10);\n" +
             "    if ((zero == null || ten == null ? false : zero.compareTo(ten) <= 0)) {}");
    }

    @Test
    public void bigDecimalGreaterThan() {
        test("BigDecimal zero = 0;\n" +
             "    BigDecimal ten = 10;\n" +
             "    if(zero > ten) {}",
             "BigDecimal zero = BigDecimal.valueOf(0);\n" +
             "    BigDecimal ten = BigDecimal.valueOf(10);\n" +
             "    if ((zero == null || ten == null ? false : zero.compareTo(ten) > 0)) {}");
    }

    @Test
    public void bigDecimalGreaterThanOrEqual() {
        test("BigDecimal zero = 0;\n" +
             "    BigDecimal ten = 10;\n" +
             "    if(zero >= ten) {}",
             "BigDecimal zero = BigDecimal.valueOf(0);\n" +
             "    BigDecimal ten = BigDecimal.valueOf(10);\n" +
             "    if ((zero == null || ten == null ? false : zero.compareTo(ten) >= 0)) {}");
    }

    @Test
    public void bigDecimalEquals() {
        test("    BigDecimal zero = 0;\n" +
                     "    if(zero == 23) {}\n",
             "BigDecimal zero = BigDecimal.valueOf(0);\n" +
                     "    if (zero.compareTo(BigDecimal.valueOf(23)) == 0) {}");
    }

    @Test
    public void bigDecimalNotEquals() {
        test("BigDecimal zero = 0;\n" +
                     "    if(zero != 23) {}",
             "BigDecimal zero = BigDecimal.valueOf(0);\n" +
                     "    if (zero.compareTo(BigDecimal.valueOf(23)) != 0) {}");
    }

    @Test
    void testBigDecimalCompoundOperatorOnField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.salary += 50000B;",
             "$p.setSalary($p.getSalary().add(BigDecimal.valueOf(50000), MathContext.DECIMAL128));");
    }

    @Test
    void testBigDecimalCompoundOperatorWithOnField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p.salary += $p.salary;",
             "$p.setSalary($p.getSalary().add($p.getSalary(), MathContext.DECIMAL128));");
    }

    @Test
    void testBigDecimalArithmetic() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "java.math.BigDecimal operation = $p.salary + $p.salary;",
             "java.math.BigDecimal operation = $p.getSalary().add($p.getSalary(), MathContext.DECIMAL128);");
    }

    @Test
    void testBigDecimalArithmeticWithConversionIntegerLiteral() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "java.math.BigDecimal operation = $p.salary + 10B;",
             "java.math.BigDecimal operation = $p.getSalary().add(BigDecimal.valueOf(10), MathContext.DECIMAL128);");
    }

    @Test
    void testBigDecimalArithmeticWithConversionDecimalLiteral() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "java.math.BigDecimal operation = $p.salary + 10.0B;",
             "java.math.BigDecimal operation = $p.getSalary().add(new BigDecimal(\"10.0\"), MathContext.DECIMAL128);");
    }

    @Test
    void testBigDecimalArithmeticWithConversionFromInteger() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "java.math.BigDecimal operation = $p.salary + 10;",
             "java.math.BigDecimal operation = $p.getSalary().add(BigDecimal.valueOf(10), MathContext.DECIMAL128);");
    }

    @Test
    void testBigDecimalPromotionAllFourOperations() {

        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "    BigDecimal result = 0B;" +
                     "    result += 50000;\n" +
                     "    result -= 10000;\n" +
                     "    result /= 10;\n" +
                     "    result *= 10;\n" +
                     "    result *= $p.salary;\n" +
                     "    $p.salary = result;",
             "BigDecimal result = BigDecimal.valueOf(0);\n" +
                     "        result = result.add(BigDecimal.valueOf(50000), MathContext.DECIMAL128);\n" +
                     "        result = result.subtract(BigDecimal.valueOf(10000), MathContext.DECIMAL128);\n" +
                     "        result = result.divide(BigDecimal.valueOf(10), MathContext.DECIMAL128);\n" +
                     "        result = result.multiply(BigDecimal.valueOf(10), MathContext.DECIMAL128);\n" +
                     "        result = result.multiply($p.getSalary(), MathContext.DECIMAL128);\n" +
                     "        $p.setSalary(result);");
    }

    @Test
    void testPromotionOfIntToBigDecimal() {
        test( "    BigDecimal result = 0B;" +
                     "    int anotherVariable = 20;" +
                     "    result += anotherVariable;",
             "BigDecimal result = BigDecimal.valueOf(0);\n" +
                     "     int anotherVariable = 20;\n" +
                     "     result = result.add(BigDecimal.valueOf(anotherVariable), MathContext.DECIMAL128);");
    }

    @Test
    void testPromotionOfIntToBigDecimalOnField() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
                     "    int anotherVariable = 20;" +
                     "    $p.salary += anotherVariable;",
             "" +
                     "        int anotherVariable = 20;\n" +
                     "        $p.setSalary($p.getSalary().add(BigDecimal.valueOf(anotherVariable), MathContext.DECIMAL128));\n" +
                     "");
    }

    @Test
    void testModify() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify ( $p )  { name = \"Luca\"; age = 35; }",
             "{$p.setName(\"Luca\");\n $p.setAge(35); update($p);}\n",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testModifyMap() {
        test(ctx -> {ctx.addDeclaration("$p", Person.class); ctx.addDeclaration("$p2", Person.class);},
             "modify ( $p )  { items = $p2.items; }",
             "{$p.setItems($p2.getItems()); update($p);}\n",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p", "$p2"));
    }

    @Test
    void testModifySemiColon() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify($p) { setAge(1); }",
             "{ $p.setAge(1); update($p);}",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testModifyWithAssignment() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify($p) { age = $p.age+1; }",
             "{ $p.setAge($p.getAge() + 1); update($p);}",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testModifyWithMethodCall() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify($p) { addresses.clear(); }",
             "{ $p.getAddresses().clear(); update($p);}",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testAddCastToMapGet() {
        test(ctx -> ctx.addDeclaration("map", Map.class, "<String, java.util.Map>"),
             "Map pMap = map.get(\"whatever\");",
             "Map pMap = map.get(\"whatever\");");
    }

    @Test
    void testAddCastToMapGetOfDeclaration() {
        test(ctx -> {
                 ctx.addDeclaration("map", Map.class, "<String, java.util.Map>");
                 ctx.addDeclaration("$p", Person.class);
             },
             "Map pMap = map.get( $p.name );",
             "Map pMap = map.get($p.getName() );");
    }

    @Test
    void testSimpleVariableDeclaration() {
        test("int i;",
             "int i;");
    }

    @Test
    void testModifyInsideIfBlock() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
                     "         if ($p.getParent() != null) {\n" +
                     "              $p.setName(\"with_parent\");\n" +
                     "         } else {\n" +
                         "         modify ($p) {\n" +
                         "            name = \"without_parent\";" +
                         "         }\n" +
                     "         }" +
                     "      ",
                     "  if ($p.getParent() != null) { " +
                     "      $p.setName(\"with_parent\"); " +
                     "  } else {\n " +
                     "      {\n" +
                     "          $p.setName(\"without_parent\"); update($p);\n" +
                     "      }" +
                     "  }\n",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testModifyOrdering() {
        test(ctx -> ctx.addDeclaration("$person", Person.class),
                     "        Address $newAddress = new Address();\n" +
                     "        $newAddress.setCity( \"Brno\" );\n" +
                     "        insert( $newAddress );\n" +
                     "        modify( $person ) {\n" +
                     "          setAddress( $newAddress );\n" +
                     "        }",
             "Address $newAddress = new Address(); " +
             "$newAddress.setCity(\"Brno\"); " +
             "insert($newAddress);\n" +
             "{  $person.setAddress($newAddress);" +
             "  update($person);}\n");
    }

    @Test
    void testSetterOnVarRewrite() {
        test(
             "    Person p = new Person(\"yoda\");\n" +
             "    p.age = 100; \n",
             "    Person p = new Person(\"yoda\");\n" +
             "    p.setAge(100); \n"
            );
    }

    @Test
    void testSetterOnInferredVarRewrite() {
        test("    var p = new Person(\"yoda\");\n" +
                "    p.age = 100; \n",
                "    var p = new Person(\"yoda\");\n" +
                "    p.setAge(100); \n"
            );
    }

    @Test
    void testSetterOnMethodReturnRewrite() {
        test(
                "new Person(\"yoda\").age = 100;\n",
                "new Person(\"yoda\").setAge(100);\n"
            );
    }

    @Test
    void testGetterRewriteOnAssign() {
        test(
                "    var p = new Person(\"yoda\");\n" +
                "    p.age = 100; \n" +
                "    int a = p.age; \n",
                "    var p = new Person(\"yoda\");\n" +
                "    p.setAge(100); \n" +
                "    int a = p.getAge();\n"
            );
    }

    @Test
    void testGetterRewriteInArgument() {
        test( "    var p = new Person(\"yoda\");\n" +
                "    p.age = 100; \n" +
                "    System.out.println(p.age); \n",
                "    var p = new Person(\"yoda\");\n" +
                "    p.setAge(100); \n" +
                "    System.out.println(p.getAge()); \n"
            );
    }

    @Test
    void testGetterRewriteInsideLogicalNot() {
        test( "    var p = new Person(\"yoda\");\n" +
                "    boolean b = !(p.age > 18); \n",
                "    var p = new Person(\"yoda\");\n" +
                "    boolean b = !(p.getAge() > 18);\n"
            );
    }

    @Test
    void testGetterRewriteInsideUnaryMinus() {
        test( "    var p = new Person(\"yoda\");\n" +
                "    int x = -p.age; \n",
                "    var p = new Person(\"yoda\");\n" +
                "    int x = -p.getAge();\n"
            );
    }

    public static Person createPerson(String name) {
        return new Person(name);
    }

    @Test
    public void forIterationWithSubtype() {
        // this wouldn't rewrite the property accessor if it didn't know the generics.
        test(ctx -> ctx.addDeclaration("$people", List.class, "<Person>"),
             "    for (var p : $people ) {\n" +
             "        System.out.println(\"Person's salary: \" + p.salary );\n" +
             "}",
             "    for (var p : $people) {\n" +
             "        System.out.println(\"Person's salary: \" + p.getSalary() );\n" +
             "    }\n"
            );
    }

    @Test
    public void forIterationWithSubtype2() {
        // this wouldn't rewrite the property accessor if it didn't know the generics.
        test(ctx -> ctx.addDeclaration("$people", List.class, "<Person>"),
             "    for (var p : $people ) {\n" +
             "        System.out.println(\"Person's salary: \" + p.salary );\n" +
             "    }\n",
             "    for (var p : $people) {\n" +
             "        System.out.println(\"Person's salary: \" + p.getSalary() );\n" +
             "    }\n"
            );
    }

    @Test
    public void forIterationWithSubtypeNested() {
        // this wouldn't rewrite the property accessor if it didn't know the generics.
        test(ctx -> {
                 ctx.addDeclaration("$people", List.class, "<Person>");
                 ctx.addDeclaration("$addresses", List.class, "<Address>");
             },
                     "for (var p : $people ) {\n" +
                     "       System.out.println(\"Simple statement\");\n" +
                     "       for (var a : $addresses ) {\n" +
                     "           System.out.println(\"Person's salary: \" + p.salary + \" address's City: \" + a.city);\n" +
                     "       }\n" +
                     "}",
                     "for (var p : $people) {\n" +
                     "           System.out.println(\"Simple statement\");\n" +
                     "           for (var a : $addresses) {\n" +
             "           System.out.println(\"Person's salary: \" + p.getSalary() + \" address's City: \" + a.getCity());\n" +
                     "            }\n" +
                     "}"
        );
    }

    @Test
    void testMultiLineStringLiteral() {
        test("String s = \"\"\"\n string content\n \"\"\";",
             "String s = \"\"\"\n string content\n \"\"\";");
    }

    @Test
    void testCreateVariableCoerceRewrite() {
        test( "int a = \"5\";",
              "int a =  Integer.parseInt(\"5\");");
    }

    @Test
    void testCreateArrayWithArgCoercionRewrite() {
        test( "int[] a = new int[] {\"3\"};",
              "int[] a = new int[] {Integer.parseInt(\"3\")};");
    }

    @Test
    void testCreateMultiDimensionalArrayWithArgCoercionRewrite() {
        test( "int[][] x = new int[][] {{\"3\"}, {\"3\"}};",
              "int[][] x = new int[][] { { Integer.parseInt(\"3\") }, { Integer.parseInt(\"3\") } };");
    }
    @Test
    void testNameExprWithStringConcatenationNoRewrite() {
        test( "String a = \"Jonny\" + 5 + \"Is Alive\";",
              "String a = \"Jonny\" + 5 + \"Is Alive\";");
    }

    @Test
    void testNameExprWithStringConcatenationNoRewrite2() {
        test( "String a = \"5\" + 5;",
              "String a = \"5\" + 5;");
    }

    @Test
    void testNameExprWithStringConcatenationNoRewrite3() {
        test( "int a = \"5\" + 5;",
              "int a = Integer.parseInt(\"5\" + 5);");
    }

    @Test
    void testNameExprAssignOperatorNoRewrite() {
        test( "int a = 5;" +
              "a = 6;",
              "int a = 5;" +
              "a = 6;");
    }

    @Test
    void testNameExprAssignOperatorCoerceRewrite() {
        test( "int a = 5;" +
              "a = \"6\";",
              "int a = 5;" +
              "a = Integer.parseInt(\"6\");");
    }


    @Test
    void testNameExprAssignOperatorCoerceRewriteKeepLong() {
        test( "Long a = 5;" +
              "a = \"6\";",
              "Long a = 5;" +
              "a = Long.valueOf(\"6\");");
    }


    @Test
    void testNameExprBigDecimalAssignOperatorCoerceLiteralRewrite() {
        test( "BigDecimal bd = 10B;" +
              "bd = 20.0;",
              "BigDecimal bd = BigDecimal.valueOf(10);" +
              "bd = new BigDecimal(\"20.0\");");
    }

    @Test
    void testNameExprBigDecimalAssignOperatorCoerceIntVarRewrite() {
        test( "int x = 20; BigDecimal bd = 10.2B;" +
              "bd = x;",
              "int x = 20; BigDecimal bd = new BigDecimal(\"10.2\");" +
              "bd = BigDecimal.valueOf(x);");
    }

    @Test
    void testNameExprBigIntegerAssignOperatorCoerceOverloadRewrite() {
        test( "BigDecimal bd = 10B;" +
              "bd += 20;",
              "BigDecimal bd = BigDecimal.valueOf(10);bd = bd.add(BigDecimal.valueOf(20), MathContext.DECIMAL128);");
    }

    @Test
    void testNameExprBigDecimalAssignOperatorCoerceTwiceOverloadRewrite() {
        test( "BigDecimal bd = 10B;" +
              "bd += 20 + 20 + 40B;",
              "BigDecimal bd = BigDecimal.valueOf(10);" +
              "bd = bd.add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), " +
              "                                            MathContext.DECIMAL128);");
    }

    @Test
    void testNameExprMapBigDecimalAssignOperatorCoerceOverloadRewrite() {
        test( "Map<String, BigDecimal> map = new HashMap<>();map[\"bd\"] = 10B;"  +
              "map[\"bd\"] += 20 + 20 + 40B;",
              "Map<String, BigDecimal> map = new HashMap<>();map.put(\"bd\", BigDecimal.valueOf(10));"  +
              "map.put(\"bd\", map.get(\"bd\").add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), MathContext.DECIMAL128));");
    }

    @Test
    void testNameExprMapBigDecimalArrayAssignOperatorCoerceOverloadRewrite() {
        test( "BigDecimal[] map = new BigDecimal[] {10B};"  +
              "map[2] += 20 + 20 + 40B;",
              "BigDecimal[] map = new BigDecimal[] {BigDecimal.valueOf(10)};"  +
              "map[2] = map[2].add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), MathContext.DECIMAL128);");
    }

    @Test
    void testNameExprArrayAssignOperatorNoRewrite() {
        test( "int[] a = new int[] {3};" +
              "a[0] = 5;",
              "int[] a = new int[] {3};" +
              "a[0] = 5;");
    }

    @Test
    void testNameExprArrayAssignOperatorCoerceRewrite() {
        test( "int[] a = new int[] {3};" +
              "a[0] = \"5\";",
              "int[] a = new int[] {3};" +
              "a[0] = Integer.parseInt(\"5\");");
    }

    @Test
    void testNameExprMapAssignOperatorNoRewrite() {
        test( ctx -> ctx.addDeclaration("map", Map.class, "<String, Integer>"),
              "map[\"key1\"] = 5;",
              "map.put(\"key1\", 5);");
    }

    @Test
    void testNameExprMapAssignOperatorCoerceRewrite() {
        test( ctx -> ctx.addDeclaration("map", Map.class, "<String, Integer>"),
              "map[\"key1\"] = \"5\";",
              "map.put(\"key1\", Integer.valueOf(\"5\"));");
    }

    @Test
    void testNameExprCompoundOperatorNoRewrite() {
        test( "var a = 5;" +
              "a += 5;",
              "var a = 5;" +
              "a += 5;");
    }

    @Test
    void testNameExprCompoundOperatorCoerceRewrite() {
        test( "var a = 5;" +
              "a += \"5\";",
              "var a = 5;" +
              "a += Integer.parseInt(\"5\");");
    }

    @Test
    void testNameExprArrayCompoundOperatorNoRewrite() {
        test( "int[] a = new int[] {3};" +
              "a[0] += 5;",
              "int[] a = new int[] {3};" +
              "a[0] += 5;");
    }

    @Test
    void testNameExprArrayCompoundOperatorCoerceRewrite() {
        test( "int[] a = new int[] {3};" +
              "a[0] += \"5\";",
              "int[] a = new int[] {3};" +
              "a[0] += Integer.parseInt(\"5\");");
    }

    @Test
    void testNameExprMultiDimArrayAssignNoRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "int[][] x = new int[3][3];x[2][2] = 5;",
              "int[][] x = new int[3][3];x[2][2] = 5;");
    }

    @Test
    void testNameExprMultiDimArrayAssignCompoundNorewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "int[][] x = new int[3][3];x[2][2] += 5;",
              "int[][] x = new int[3][3];x[2][2] += 5;");
    }

    @Test
    void testNameExprMultiDimArrayAssignCoerceRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "int[][] x = new int[3][3];x[2][2] = \"5\";",
              "int[][] x = new int[3][3];x[2][2] = Integer.parseInt(\"5\");");
    }

    @Test
    void testNameExprMultiDimArrayAssignCompoundCoercerewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "int[][] x = new int[3][3];x[2][2] += \"5\";",
              "int[][] x = new int[3][3];x[2][2] += Integer.parseInt(\"5\");");
    }

    @Test
    void testFieldAccessorAssignOperatorNoRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicAge = 5;",
              "p.publicAge = 5;");
    }

    @Test
    void testFieldAccessorAssignOperatorCoerce() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicAge = \"5\";",
              "p.publicAge = Integer.parseInt(\"5\");");
    }

    @Test
    void testFieldAccessorCompoundOperatorNoRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicAge += 5;",
              "p.publicAge += 5;");
    }

    @Test
    void testFieldAccessorCompoundOperatorCoerce() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.age += \"5\";",
              "p.setAge(p.getAge() + Integer.parseInt(\"5\"));");
    }

    @Test
    public void tesFieldAccessorBigDecimalAssignOperatorCoerceLiteralRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicBigDec = 10B;" +
              "p.publicBigDec = 20;",
              "p.publicBigDec = BigDecimal.valueOf(10);" +
              "p.publicBigDec = BigDecimal.valueOf(20);");
    }

    @Test
    void testFieldAccessorBigDecimalAssignOperatorCoerceIntVarRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "int x = 20; p.publicBigDec = 10B;" +
              "p.publicBigDec = x;",
              "int x = 20; p.publicBigDec = BigDecimal.valueOf(10);" +
              "p.publicBigDec = BigDecimal.valueOf(x);");
    }

    @Test
    void testFieldAccessorBigIntegerAssignOperatorCoerceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicBigDec = 10B;" +
              "p.publicBigDec += 20;",
              "p.publicBigDec = BigDecimal.valueOf(10);p.publicBigDec = p.publicBigDec.add(BigDecimal.valueOf(20), MathContext.DECIMAL128);");
    }

    @Test
    void testFieldAccessorBigDecimalAssignOperatorCoerceTwiceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicBigDec = 10B;" +
              "p.publicBigDec += 20 + 20 + 40B;",
              "p.publicBigDec = BigDecimal.valueOf(10);" +
              "p.publicBigDec = p.publicBigDec.add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), " +
              "                                            MathContext.DECIMAL128);");
    }

    @Test
    void testFieldAccessorMapBigDecimalAssignOperatorCoerceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicMapBigDec[\"bd\"] = 10B;"  +
              "p.publicMapBigDec[\"bd\"] += 20 + 20 + 40B;",
              "p.publicMapBigDec.put(\"bd\", BigDecimal.valueOf(10));"  +
              "p.publicMapBigDec.put(\"bd\", p.publicMapBigDec.get(\"bd\").add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), MathContext.DECIMAL128));");
    }

    @Test
    void testFieldAccessorMapBigDecimalArrayAssignOperatorCoerceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicArrayBigDec = new BigDecimal[] {10B};"  +
              "p.publicArrayBigDec[2] += 20 + 20 + 40B;",
              "p.publicArrayBigDec = new BigDecimal[] {BigDecimal.valueOf(10)};"  +
              "p.publicArrayBigDec[2] = p.publicArrayBigDec[2].add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), MathContext.DECIMAL128);");
    }

    @Test
    void testFieldAccessExprArrayAssignOperatorNoRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicIntArray[0] = 5;",
              "p.publicIntArray[0] = 5;");
    }

    @Test
    void testFieldAccessExprArrayAssignOperatorCoerceRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicIntArray[0] = \"5\";",
              "p.publicIntArray[0] = Integer.parseInt(\"5\");");
    }
    @Test
    void testFieldAccessExprArrayCompoundOperatorNoRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicIntArray[0] += 5;",
              "p.publicIntArray[0] += 5;");
    }

    @Test
    void testFieldAccessArrayCompoundOperatorCoercionRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicIntArray[0] += \"5\";",
              "p.publicIntArray[0] += Integer.parseInt(\"5\");");
    }


    @Test
    void testPropertyAccessorMapAssignOperatorPutRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.prices[\"key1\"] = 5;",
              "p.getPrices().put(\"key1\", 5);");
    }

    @Test
    void testPropertyAccessorMapAssignOperatorPutCoerceRewrite() {
        // coerces with valueOf instead of partInt, as it's coercing to Integer instead of int.
        // this is due to generics.
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.prices[\"key1\"] = \"5\";",
              "p.getPrices().put(\"key1\", Integer.valueOf(\"5\"));");
    }

    @Test
    void testPropertyAccessorMapCompoundOperatorRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.prices[\"key1\"] += 5;",
              "p.getPrices().put(\"key1\", p.getPrices().get(\"key1\") + 5);");
    }

    @Test
    void testPropertyAccessorMapCompoundOperatorCoerceRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.prices[\"key1\"] += \"5\";",
              "p.getPrices().put(\"key1\", p.getPrices().get(\"key1\") + Integer.valueOf(\"5\"));");
    }

    @Test
    void testPropertyAccessorAssigndOperatorWithSetterRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.age = 5;",
              "p.setAge(5);");
    }


    @Test
    void testPropertyAccessorAssigndOperatorWithSetterRewriteCoerce() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.age = \"5\";",
              "p.setAge(Integer.parseInt(\"5\"));");
    }

    @Test
    void testPropertyAccessorCompoundOperatorSetterRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.age += 5;",
              "p.setAge( p.getAge() + 5);");
    }


    @Test
    public void tesPropertyAccessorBigDecimalAssignOperatorCoerceLiteralRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.salary = 10B;" +
              "p.salary = 20;",
              "p.setSalary( BigDecimal.valueOf(10));" +
              "p.setSalary(BigDecimal.valueOf(20));");
    }

    @Test
    void testPropertyAccessorBigDecimalAssignOperatorCoerceIntVarRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "int x = 20; p.salary = 10B;" +
              "p.salary = x;",
              "int x = 20; p.setSalary(BigDecimal.valueOf(10));" +
              "p.setSalary(BigDecimal.valueOf(x));");
    }

    @Test
    void testPropertyAccessorBigIntegerAssignOperatorCoerceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.salary = 10B;" +
              "p.salary += 20;",
              "p.setSalary(BigDecimal.valueOf(10));p.setSalary(p.getSalary().add(BigDecimal.valueOf(20), MathContext.DECIMAL128));");
    }

    @Test
    void testPropertyAccessorBigDecimalAssignOperatorCoerceTwiceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.salary = 10B;" +
              "p.salary += 20 + 20 + 40B;",
              "p.setSalary(BigDecimal.valueOf(10));" +
              "p.setSalary(p.getSalary().add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), " +
              "                                            MathContext.DECIMAL128));");
    }

    @Test
    void testPropertyAccessorMapBigDecimalAssignOperatorCoerceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.bigDecimalMap[\"bd\"] = 10.0B;"  +
              "p.bigDecimalMap[\"bd\"] += 20 + 20 + 40.0B;",
              "p.getBigDecimalMap().put(\"bd\", new BigDecimal(\"10.0\"));"  +
              "p.getBigDecimalMap().put(\"bd\", p.getBigDecimalMap().get(\"bd\").add(BigDecimal.valueOf(20 + 20).add(new BigDecimal(\"40.0\"), " +
              "MathContext.DECIMAL128), MathContext.DECIMAL128));");
    }

    @Test
    void testPropertyAccessorMapBigDecimalArrayAssignOperatorCoerceOverloadRewrite() {
        test( ctx -> ctx.addDeclaration("p", Person.class),
              "p.publicArrayBigDec = new BigDecimal[] {10B};"  +
              "p.publicArrayBigDec[2] += 20 + 20 + 40B;",
              "p.publicArrayBigDec = new BigDecimal[] {BigDecimal.valueOf(10)};"  +
              "p.publicArrayBigDec[2] = p.publicArrayBigDec[2].add(BigDecimal.valueOf(20 + 20).add(BigDecimal.valueOf(40), MathContext.DECIMAL128), " +
              "MathContext.DECIMAL128);");
    }

    @Test
    void testStringToPrimitiveCoercion() {
        for (Primitive p : CoerceRewriter.DECIMAL_PRIMITIVES) {
            String v = "";
            if (p == Primitive.CHAR) {
                continue;
            }
            switch (p) {
                //case CHAR: v += Character.MAX_VALUE; break;
                case SHORT: v += Short.MAX_VALUE; break;
                case INT: v += Integer.MAX_VALUE; break;
                case LONG: v += Long.MAX_VALUE; break;
                case FLOAT: v += Float.MAX_VALUE; break;
                case DOUBLE: v += Double.MAX_VALUE; break;
            }

            // Test coerces to Number object wrapper
            test( p.toBoxedType() + " x = 0; x += \"" + v +"\";",
                  p.toBoxedType() + " x = 0; x += " + p.toBoxedType() + ".valueOf(\"" + v + "\");");

            // Test coerces to primitive
            String primName = p.name().toLowerCase();
            String parseName = "parse" +primName.substring(0, 1).toUpperCase() +  primName.substring(1);

            test( primName + " x = 0; x += \"" + v +"\";",
                  primName + " x = 0; x += " + p.toBoxedType() + "." + parseName + "(\"" + v + "\");");
        }

        // Now test Char. Note this always only cerces to char, not Character. The following will not compile:
        // Character x = Character.valueOf("a".charAt(0)); x += Character.valueOf("a".charAt(0));
        test( "char x = 0; x += \"" + Character.MAX_VALUE + "\";",
              "char x = 0; x += \"" + Character.MAX_VALUE + "\".charAt(0);");

        test( "Character x = 0; x += \"" + Character.MAX_VALUE + "\";",
              "Character x = 0; x += \"" + Character.MAX_VALUE + "\".charAt(0);");
    }

    @Test
    void testStringNumberPlusBinaryExpressionNoRewrite() {
        test("int x = 5; String y = \"6\"; var z = x + y;",
             "int x = 5; String y = \"6\"; var z = x + y;");
    }

    @Test
    void testStringNumberPlusBinaryExpressionRewrite() {
        test("int x = 5; String y = \"6\"; int z = x + y;",
             "int x = 5; String y = \"6\"; int z = Integer.parseInt(x + y);");
    }

    @Test
    void testStringNumberTimesBinaryExpressionRewrite() {
        test("int x = 5; String y = \"6\"; var z = x * y#int#;",
             "int x = 5; String y = \"6\"; var z = x * Integer.parseInt(y);");
    }

    @Test
    void testStringNumberTimesBinaryExpressionRewriteAsVarVersion() {
        test("int x = 5; String y = \"6\"; int z = x * y#int#;",
             "int x = 5; String y = \"6\"; int z = x * Integer.parseInt(y);");
    }

    @Test
    void testBinaryExpressionAsArgs() {
        test(ctx -> ctx.addDeclaration("p", Person.class),
             "int x = 5; String y = \"6\"; p.setAge(x * y#int#);",
             "int x = 5; String y = \"6\"; p.setAge(x * Integer.parseInt(y));");
    }

    @Test
    void testVarArgCoercionNumbersThenVarArgStrings() {
        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.process2(\"1\", \"2\", \"3\", \"4\", \"5\");",
             "p.process2(Integer.parseInt(\"1\"), Integer.parseInt(\"2\"), Integer.parseInt(\"3\"), \"4\", \"5\");");

        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.process2(\"1\", \"2\", \"3\", 4, 5);",
             "p.process2(Integer.parseInt(\"1\"), Integer.parseInt(\"2\"), Integer.parseInt(\"3\"), String.valueOf(4), String.valueOf(5));");

        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.process2(\"1\", \"2\", \"3\");",
             "p.process2(Integer.parseInt(\"1\"), Integer.parseInt(\"2\"), Integer.parseInt(\"3\"));");

        try {
            test(ctx -> ctx.addDeclaration("p", Person.class),
                 "p.process2(\"1\", \"2\");",
                 "p.process2(Integer.parseInt(\"1\"), Integer.parseInt(\"2\"));");
            fail("There is no such method, so it should not attempt coercion and the test should fail");
        } catch (AssertionError e) {
            // swallow
        }
    }

    @Test
    void testVarArgCoercionStringsThenVarArgNumbers() {
        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.process1(1, 2, 3, 4, 5);",
             "p.process1(String.valueOf(1), String.valueOf(2), String.valueOf(3), 4, 5);");

        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.process1(1, 2, 3, \"4\", \"5\");",
             "p.process1(String.valueOf(1), String.valueOf(2), String.valueOf(3), Integer.parseInt(\"4\"), Integer.parseInt(\"5\"));");

        test(ctx -> ctx.addDeclaration("p", Person.class),
             "p.process1(1, 2, 3);",
             "p.process1(String.valueOf(1), String.valueOf(2), String.valueOf(3));");

        try {
            test(ctx -> ctx.addDeclaration("p", Person.class),
                 "p.process1(1, 2);",
                 "p.process1(String.valueOf(1), String.valueOf(2));");
            fail("There is no such method, so it should not attempt coercion and the test should fail");
        } catch (AssertionError e) {
            // swallow
        }
    }

    @Test
    public void tesWith() {
        test(ctx -> ctx.addDeclaration("foo", Foo.class),
             "with (foo) { countTest += 5; } return foo;",
             "{ foo.setCountTest(foo.getCountTest() + 5);} return foo;",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("foo"));
    }

    @Test
    void testCompactWithStandalone() {
        test(ctx -> ctx.addDeclaration("foo", Foo.class),
             "foo{countTest = 5};",
             "{ foo.setCountTest(5); }",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("foo"));
    }

    @Test
    void testCompactWithStandaloneMultipleAssignments() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "$p{name = \"Luca\", age = 35};",
             "{ $p.setName(\"Luca\"); $p.setAge(35); }",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testCompactWithStandaloneEval() {
        Person person = new Person("John");
        person.setAge(20);
        java.util.Set<String> imports = new java.util.HashSet<>();
        imports.add(Person.class.getCanonicalName());
        Evaluator<Map<String, Object>, Void, String> evaluator =
                new MVEL().compileMapBlock("$p{name = \"Luca\", age = 35};\n return null;",
                                           String.class, imports,
                                           Map.of("$p", Type.type(Person.class)));
        Map<String, Object> vars = new java.util.HashMap<>();
        vars.put("$p", person);
        evaluator.eval(vars);
        assertThat(person.getName()).isEqualTo("Luca");
        assertThat(person.getAge()).isEqualTo(35);
    }

    @Test
    void testCompactWithInlineMethodArg() {
        test(ctx -> {
                 ctx.addDeclaration("$p", Person.class);
                 ctx.addDeclaration("list", java.util.List.class);
             },
             "list.add($p{name = \"Luca\", age = 35});",
             "{ $p.setName(\"Luca\"); $p.setAge(35); list.add($p); }",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p", "list"));
    }

    @Test
    void testModifyWithMethod() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify($p) { setCanDrink(true); }",
             "{ $p.setCanDrink(true); update($p); }",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    @Test
    void testModifyWithLambda() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "modify($p) {  setCanDrinkLambda(() -> true); }",
             "{ $p.setCanDrinkLambda(() -> true); update($p); }",
             result ->assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$p"));
    }

    public static class Fact {
        String result;

        public String getResult() {
            return result;
        }

        public void setResult(String result) {
            this.result = result;
        }
    }

    @Test
    void testNestedModify() {
        test(ctx -> ctx.addDeclaration("$fact", Fact.class),
             "    if ($fact.getResult() != null) {\n" +
             "        $fact.setResult(\"OK\");\n" +
             "    } else {\n" +
             "        modify ($fact) {\n" +
             "            setResult(\"FIRST\");\n" +
             "        }\n" +
             "    }",
             " \n" +
             "    if ($fact.getResult() != null) { \n" +
             "      $fact.setResult(\"OK\"); \n" +
             "    } else { \n" +
             "    { \n" +
             "        $fact.setResult(\"FIRST\"); \n" +
             "        update($fact); \n" +
             "        } \n" +
             "   } \n" +
             " \n",
             result -> assertThat(allUsedBindings(result)).containsExactlyInAnyOrder("$fact"));
    }

    @Test
    void testMultiLineStringLiteralSimple() {
        test("java.lang.String s = \"\"\"\n" +
             "                      Pikachu\n" +
             "                      Is\n" +
             "                      Yellow\n" +
             "                      \"\"\"; " +
             "",
             "java.lang.String s = \"\"\"\n" +
             "                      Pikachu\n" +
             "                      Is\n" +
             "                      Yellow\n" +
             "                      \"\"\"; " +
             "");
    }

    @Test
    void testMultiLineStringLiteralAsMethodCallExpr() {
        test("java.lang.String s = \"\"\"\n" +
             "                      Charmander\n" +
             "                      Is\n" +
             "                      Red\n" +
             "                      \"\"\"" +
             ".formatted(2); " +
             "        " +
             "",
             "java.lang.String s = \"\"\"\n" +
             "                      Charmander\n" +
             "                      Is\n" +
             "                      Red\n" +
             "                      \"\"\"" +
             ".formatted(2); " +
             "");
    }

    @Test
    void testMultiLineStringWithStringCharacterInside() {
        test(" java.lang.String s = \"\"\"\n" +
             "                      Bulbasaur\n" +
             "                      Is\n" +
             "                      \"Green\"\n" +
             "                      \"\"\";\n" +
             "",
             " java.lang.String s = \"\"\"\n" +
             "                      Bulbasaur\n" +
             "                      Is\n" +
             "                      \"Green\"\n" +
             "                      \"\"\";\n" +
             "");
    }

    // -------------------------------------------------------------------------
    // for-each — ported from MVEL2 foreach colon syntax to Java for-each
    // -------------------------------------------------------------------------

    @Test
    void testForEachWithoutComment() {
        test("for ( var item : 10 ) {\n" +
             "}",
             "for (var item : 10) {\n" +
             "}");
    }

    @Test
    void testForEachWithLineComment() {
        test("for ( var item : 10 ) {\n" +
             "  // a comment\n" +
             "}",
             "for (var item : 10) {\n" +
             "  // a comment\n" +
             "}");
    }

    @Test
    void testForEachWithQuoteInLineComment() {
        test("for ( var item : 10 ) {\n" +
             "  // The ' character causes issues\n" +
             "}",
             "for (var item : 10) {\n" +
             "  // The ' character causes issues\n" +
             "}");
    }


// === #622: Array type [T] and literal-to-array conversion ===


    @Test
    void testMvelArrayTypePrimitiveDeclaration() {
        test("[int] x = [1, 2, 3];",
             "int[] x = new int[] { 1, 2, 3 };");
    }


    @Test
    void testMvelArrayTypeReferenceDeclaration() {
        test("[String] x = [\"a\", \"b\"];",
             "String[] x = new String[] { \"a\", \"b\" };");
    }


    @Test
    void testJavaArrayTypeLiteralConversion() {
        test("String[] x = [\"a\", \"b\"];",
             "String[] x = new String[] { \"a\", \"b\" };");
    }


    @Test
    void testMvelArrayTypeEmptyLiteral() {
        test("[int] x = [];",
             "int[] x = new int[] {};");
    }


// === #622 Batch 3: var[] common denominator inference ===

    @Test
    void testVarArrayInferInt() {
        test("var[] x = [1, 2, 3];",
             "int[] x = new int[] { 1, 2, 3 };");
    }

    @Test
    void testVarArrayInferString() {
        test("var[] x = [\"a\", \"b\"];",
             "String[] x = new String[] { \"a\", \"b\" };");
    }

    @Test
    void testVarArrayInferWideningIntDouble() {
        test("var[] x = [1, 2.5];",
             "double[] x = new double[] { 1, 2.5 };");
    }

    @Test
    void testVarArrayInferEmpty() {
        test("var[] x = [];",
             "Object[] x = new Object[] {};");
    }


// === #622 Batch 4: Collection type mapping and AssignExpr ===


    @Test
    void testSetLiteralConversion() {
        test("Set<String> x = [\"a\", \"b\"];",
             "org.mvel3.units.ReifiableHashSet<String> x = new org.mvel3.units.ReifiableHashSet(\"Set<String>\", java.util.Arrays.asList(\"a\", \"b\"));");
    }


    @Test
    void testArrayAssignExprConversion() {
        test("[int] x = [1, 2]; x = [3, 4];",
             "int[] x = new int[] { 1, 2 };\nx = new int[] { 3, 4 };");
    }


// === #622 Batch 5: Inline cast and E2E ===


    @Test
    void testInlineCastToSetConversion() {
        test("var x = [\"a\", \"b\"]#Set#;",
             "var x = new org.mvel3.units.ReifiableHashSet(\"Set\", java.util.Arrays.asList(\"a\", \"b\"));");
    }


// === #623: Collection methods on primitive arrays ===

    @Test
    void testIntArrayFilter() {
        test("int[] a = [1, 2, 3, 4, 5]; int[] b = a.filter(x -> x > 3);",
             "int[] a = new int[] { 1, 2, 3, 4, 5 };\nint[] b = java.util.Arrays.stream(a).filter(x -> x > 3).toArray();");
    }

    @Test
    void testIntArrayMap() {
        test("int[] a = [1, 2, 3]; int[] b = a.map(x -> x * 2);",
             "int[] a = new int[] { 1, 2, 3 };\nint[] b = java.util.Arrays.stream(a).map(x -> x * 2).toArray();");
    }

    @Test
    void testIntArraySum() {
        test("int[] a = [1, 2, 3]; int b = a.sum();",
             "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).sum();");
    }

    @Test
    void testIntArrayForEach() {
        test("int[] a = [1, 2, 3]; a.forEach(x -> System.out.println(x));",
             "int[] a = new int[] { 1, 2, 3 };\njava.util.Arrays.stream(a).forEach(x -> System.out.println(x));");
    }

    @Test
    void testIntArrayMin() {
        test("int[] a = [1, 2, 3]; int b = a.min();",
             "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).min().orElseThrow();");
    }

    @Test
    void testIntArrayMax() {
        test("int[] a = [1, 2, 3]; int b = a.max();",
             "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).max().orElseThrow();");
    }

    @Test
    void testIntArrayAverage() {
        test("int[] a = [1, 2, 3]; double b = a.average();",
             "int[] a = new int[] { 1, 2, 3 };\ndouble b = java.util.Arrays.stream(a).average().orElseThrow();");
    }

    @Test
    void testIntArrayCount() {
        test("int[] a = [1, 2, 3]; long b = a.count();",
             "int[] a = new int[] { 1, 2, 3 };\nlong b = java.util.Arrays.stream(a).count();");
    }

    @Test
    void testIntArraySorted() {
        test("int[] a = [3, 1, 2]; int[] b = a.sorted();",
             "int[] a = new int[] { 3, 1, 2 };\nint[] b = java.util.Arrays.stream(a).sorted().toArray();");
    }

    @Test
    void testIntArrayDistinct() {
        test("int[] a = [1, 1, 2]; int[] b = a.distinct();",
             "int[] a = new int[] { 1, 1, 2 };\nint[] b = java.util.Arrays.stream(a).distinct().toArray();");
    }

    @Test
    void testIntArrayReduce() {
        test("int[] a = [1, 2, 3]; int b = a.reduce(0, (x, y) -> x + y);",
             "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).reduce(0, (x, y) -> x + y);");
    }

    @Test
    void testIntArrayAnyMatch() {
        test("int[] a = [1, 2, 3]; boolean b = a.anyMatch(x -> x > 2);",
             "int[] a = new int[] { 1, 2, 3 };\nboolean b = java.util.Arrays.stream(a).anyMatch(x -> x > 2);");
    }

    @Test
    void testIntArrayAllMatch() {
        test("int[] a = [1, 2, 3]; boolean b = a.allMatch(x -> x > 0);",
             "int[] a = new int[] { 1, 2, 3 };\nboolean b = java.util.Arrays.stream(a).allMatch(x -> x > 0);");
    }

    @Test
    void testIntArrayNoneMatch() {
        test("int[] a = [1, 2, 3]; boolean b = a.noneMatch(x -> x < 0);",
             "int[] a = new int[] { 1, 2, 3 };\nboolean b = java.util.Arrays.stream(a).noneMatch(x -> x < 0);");
    }

    @Test
    void testLongArraySum() {
        test("long[] a = new long[] {1L, 2L, 3L}; long b = a.sum();",
             "long[] a = new long[] { 1L, 2L, 3L };\nlong b = java.util.Arrays.stream(a).sum();");
    }

    @Test
    void testDoubleArrayFilter() {
        test("double[] a = new double[] {1.0, 2.5, 3.7}; double[] b = a.filter(x -> x > 2.0);",
             "double[] a = new double[] { 1.0, 2.5, 3.7 };\ndouble[] b = java.util.Arrays.stream(a).filter(x -> x > 2.0).toArray();");
    }

// === #623: Chained collection methods ===

    @Test
    void testIntArrayFilterMapChain() {
        test("int[] a = [1, 2, 3, 4, 5]; int[] b = a.filter(x -> x > 2).map(x -> x * 10);",
             "int[] a = new int[] { 1, 2, 3, 4, 5 };\nint[] b = java.util.Arrays.stream(a).filter(x -> x > 2).map(x -> x * 10).toArray();");
    }

    @Test
    void testIntArrayFilterSumChain() {
        test("int[] a = [1, 2, 3, 4, 5]; int b = a.filter(x -> x > 2).sum();",
             "int[] a = new int[] { 1, 2, 3, 4, 5 };\nint b = java.util.Arrays.stream(a).filter(x -> x > 2).sum();");
    }

    @Test
    void testIntArrayFilterSortedMapChain() {
        test("int[] a = [3, 1, 4, 1, 5]; int[] b = a.filter(x -> x > 1).sorted().map(x -> x * 2);",
             "int[] a = new int[] { 3, 1, 4, 1, 5 };\nint[] b = java.util.Arrays.stream(a).filter(x -> x > 1).sorted().map(x -> x * 2).toArray();");
    }

// === #623: Widened primitive array types ===

    @Test
    void testShortArrayFilter() {
        test("short[] a = new short[] {1, 2, 3, 4, 5}; int[] b = a.filter(x -> x > 3);",
             "short[] a = new short[] { 1, 2, 3, 4, 5 };\nint[] b = java.util.stream.IntStream.range(0, a.length).map(i__ -> a[i__]).filter(x -> x > 3).toArray();");
    }

    @Test
    void testByteArraySum() {
        test("byte[] a = new byte[] {1, 2, 3}; int b = a.sum();",
             "byte[] a = new byte[] { 1, 2, 3 };\nint b = java.util.stream.IntStream.range(0, a.length).map(i__ -> a[i__]).sum();");
    }

    @Test
    void testFloatArrayFilter() {
        test("float[] a = new float[] {1.0f, 2.5f, 3.7f}; double[] b = a.filter(x -> x > 2.0);",
             "float[] a = new float[] { 1.0f, 2.5f, 3.7f };\ndouble[] b = java.util.stream.IntStream.range(0, a.length).mapToDouble(i__ -> a[i__]).filter(x -> x > 2.0).toArray();");
    }

    @Test
    void testCharArrayFilter() {
        test("char[] a = new char[] {'a', 'b', 'c'}; int[] b = a.filter(x -> x > 'a');",
             "char[] a = new char[] { 'a', 'b', 'c' };\nint[] b = java.util.stream.IntStream.range(0, a.length).map(i__ -> a[i__]).filter(x -> x > 'a').toArray();");
    }

    @Test
    void testUnrecognizedMethodOnPrimitiveArrayFallsThrough() {
        test("int[] a = [1, 2, 3]; a.clone();",
             "int[] a = new int[] { 1, 2, 3 };\na.clone();");
    }

// === #623: Primitive value static dispatch ===

    @Test
    void testPrimitiveIntToString() {
        test(ctx -> ctx.addDeclaration("x", int.class),
             "x.toString();",
             "Integer.toString(x);");
    }

    @Test
    void testPrimitiveIntHashCode() {
        test(ctx -> ctx.addDeclaration("x", int.class),
             "x.hashCode();",
             "Integer.hashCode(x);");
    }

    @Test
    void testPrimitiveIntCompareTo() {
        test(ctx -> ctx.addDeclaration("x", int.class),
             "x.compareTo(10);",
             "Integer.compare(x, 10);");
    }

    @Test
    void testPrimitiveDoubleToString() {
        test(ctx -> ctx.addDeclaration("x", double.class),
             "x.toString();",
             "Double.toString(x);");
    }

    @Test
    void testPrimitiveIntByteValueFallsBackToBoxing() {
        test(ctx -> ctx.addDeclaration("x", int.class),
             "x.byteValue();",
             "Integer.valueOf(x).byteValue();");
    }

// === #623: E2E compile-and-execute ===

    @Test
    void testIntArrayFilterCompileAndExecute() {
        assumeCompiledLambdasWork();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "int[] a = [1, 2, 3, 4, 5]; return a.filter(x -> x > 3);",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat((int[]) result).containsExactly(4, 5);
    }

    @Test
    void testIntArraySumCompileAndExecute() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "int[] a = [1, 2, 3, 4, 5]; return a.sum();",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isEqualTo(15);
    }

    @Test
    void testIntArrayFilterMapChainCompileAndExecute() {
        assumeCompiledLambdasWork();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "int[] a = [1, 2, 3, 4, 5]; return a.filter(x -> x > 2).map(x -> x * 10);",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isInstanceOf(int[].class);
        assertThat((int[]) result).containsExactly(30, 40, 50);
    }

    @Test
    void testPrimitiveStaticDispatchCompileAndExecute() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "int x = 42; return x.toString();",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isEqualTo("42");
    }


// === #645: Collection methods on object arrays ===

    @Test
    void testStringArrayFilter() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String[] b = a.filter(x -> x.startsWith(\"A\"));",
             "String[] b = java.util.Arrays.stream(a).filter(x -> x.startsWith(\"A\")).toArray(String[]::new);");
    }

    @Test
    void testStringArraySorted() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String[] b = a.sorted();",
             "String[] b = java.util.Arrays.stream(a).sorted().toArray(String[]::new);");
    }

    @Test
    void testStringArrayDistinct() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String[] b = a.distinct();",
             "String[] b = java.util.Arrays.stream(a).distinct().toArray(String[]::new);");
    }

    @Test
    void testStringArrayCount() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "long b = a.count();",
             "long b = java.util.Arrays.stream(a).count();");
    }

    @Test
    void testStringArrayForEach() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "a.forEach(x -> System.out.println(x));",
             "java.util.Arrays.stream(a).forEach(x -> System.out.println(x));");
    }

    @Test
    void testStringArrayMin() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String b = a.min();",
             "String b = java.util.Arrays.stream(a).min(java.util.Comparator.naturalOrder()).orElseThrow();");
    }

    @Test
    void testStringArrayMax() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String b = a.max();",
             "String b = java.util.Arrays.stream(a).max(java.util.Comparator.naturalOrder()).orElseThrow();");
    }

    @Test
    void testStringArrayReduce() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String b = a.reduce(\"\", (x, y) -> x + y);",
             "String b = java.util.Arrays.stream(a).reduce(\"\", (x, y) -> x + y);");
    }

    @Test
    void testStringArrayAnyMatch() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "boolean b = a.anyMatch(x -> x.isEmpty());",
             "boolean b = java.util.Arrays.stream(a).anyMatch(x -> x.isEmpty());");
    }

    @Test
    void testStringArrayFilterSortedChain() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "String[] b = a.filter(x -> x.length() > 2).sorted();",
             "String[] b = java.util.Arrays.stream(a).filter(x -> x.length() > 2).sorted().toArray(String[]::new);");
    }

    @Test
    void testStringArrayFilterCountChain() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "long b = a.filter(x -> x.startsWith(\"A\")).count();",
             "long b = java.util.Arrays.stream(a).filter(x -> x.startsWith(\"A\")).count();");
    }

    @Test
    void testUnrecognizedMethodOnObjectArrayFallsThrough() {
        test(ctx -> ctx.addDeclaration("a", String[].class),
             "a.clone();",
             "a.clone();");
    }

// === #645: E2E compile-and-execute for object arrays ===

    @Test
    void testStringArrayFilterCompileAndExecute() {
        assumeCompiledLambdasWork();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "String[] a = new String[] {\"Alice\", \"Bob\", \"Charlie\"}; return a.filter(x -> x.startsWith(\"A\"));",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isInstanceOf(String[].class);
        assertThat((String[]) result).containsExactly("Alice");
    }

    @Test
    void testStringArraySortedCompileAndExecute() {
        assumeCompiledLambdasWork();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "String[] a = new String[] {\"Charlie\", \"Alice\", \"Bob\"}; return a.sorted();",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isInstanceOf(String[].class);
        assertThat((String[]) result).containsExactly("Alice", "Bob", "Charlie");
    }

    @Test
    void testStringArrayFilterSortedChainCompileAndExecute() {
        assumeCompiledLambdasWork();
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapBlock(
                        "String[] a = new String[] {\"Charlie\", \"Alice\", \"Bob\", \"Anna\"}; return a.filter(x -> x.startsWith(\"A\")).sorted();",
                        Object.class, java.util.Set.of(), Map.of());
        Object result = evaluator.eval(new java.util.HashMap<>());
        assertThat(result).isInstanceOf(String[].class);
        assertThat((String[]) result).containsExactly("Alice", "Anna");
    }

// === #624 Lazy iterable type syntax {T} ===

    @Test
    void testMvelIterableTypeWithListLiteral() {
        test("{String} names = [\"Alice\", \"Bob\"];",
             "MvelIterable<String> names = MvelIterable.of(\"Alice\", \"Bob\");");
    }

    @Test
    void testMvelIterableTypeWithIterableLiteral() {
        test("{String} names = {\"Alice\", \"Bob\"};",
             "MvelIterable<String> names = MvelIterable.of(\"Alice\", \"Bob\");");
    }

    @Test
    void testMvelIterableTypeEmptyListLiteral() {
        test("{String} names = [];",
             "MvelIterable<String> names = MvelIterable.empty();");
    }

    @Test
    void testMvelIterableTypeEmptyIterableLiteral() {
        test("{String} names = {};",
             "MvelIterable<String> names = MvelIterable.empty();");
    }

    @Test
    void testMvelIterableTypeNonEmptyWithLiteral() {
        test("{Integer+} nums = {1, 2, 3};",
             "MvelIterable<Integer> nums = MvelIterables.requireNonEmpty(MvelIterable.of(1, 2, 3), \"{Integer+}\", \"nums\", 1, 13);");
    }

    @Test
    void testMvelIterableTypeNonEmptyWithListLiteral() {
        test("{String+} tags = [\"a\", \"b\"];",
             "MvelIterable<String> tags = MvelIterables.requireNonEmpty(MvelIterable.of(\"a\", \"b\"), \"{String+}\", \"tags\", 1, 12);");
    }

    @Test
    void testIterableMapsToReifiableArrayList() {
        test("Iterable<String> names = [\"a\", \"b\"];",
             "org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList(\"Iterable<String>\", java.util.Arrays.asList(\"a\", \"b\"));");
    }
// === #674 Collection operations via MvelIterable ===

    @Test
    void testListFilterTranspilation() {
        test("List<String> names = [\"Alice\", \"Bob\"]; names.filter(n -> n.length() > 3).toList();",
             "org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList(\"List<String>\", java.util.Arrays.asList(\"Alice\", \"Bob\")); names.filter(n -> n.length() > 3).toList();");
    }

    @Test
    void testSetFilterTranspilation() {
        test("Set<String> tags = [\"java\", \"kotlin\", \"go\"]; tags.filter(t -> t.length() > 2).toList();",
             "org.mvel3.units.ReifiableHashSet<String> tags = new org.mvel3.units.ReifiableHashSet(\"Set<String>\", java.util.Arrays.asList(\"java\", \"kotlin\", \"go\")); tags.filter(t -> t.length() > 2).toList();");
    }

    @Test
    void testListMapTranspilation() {
        test("List<String> names = [\"Alice\", \"Bob\"]; names.map(n -> n.length());",
             "org.mvel3.units.ReifiableArrayList<String> names = new org.mvel3.units.ReifiableArrayList(\"List<String>\", java.util.Arrays.asList(\"Alice\", \"Bob\")); names.map(n -> n.length());");
    }


// === List and map creation literals ===

    @Test
    void testListCreationLiteral() {
        test("var list = [1, 2, 3];",
             "var list = new java.util.ArrayList(java.util.Arrays.asList(1, 2, 3));");
    }

    @Test
    void testListCreationLiteralEmpty() {
        test("var list = [];",
             "var list = java.util.Collections.emptyList();");
    }

    @Test
    void testMapCreationLiteral() {
        test("var map = [\"a\": 1, \"b\": 2];",
             "var map = java.util.Map.of(\"a\", 1, \"b\", 2);");
    }

    @Test
    void testMapCreationLiteralEmpty() {
        test("var map = [:];",
             "var map = java.util.Collections.emptyMap();");
    }

// === Null-safe operator (?.) ===

    @Test
    void testNullSafeFieldAccess() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p?.name;",
             "return $p != null ? $p.getName() : null;");
    }

    @Test
    void testNullSafeMethodCall() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p?.getName();",
             "return $p != null ? $p.getName() : null;");
    }

    @Test
    void testNullSafeChainedMethodCall() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p?.getAddresses()?.get(0);",
             "return $p != null ? $p.getAddresses() != null ? $p.getAddresses().get(0) : null : null;");
    }

    @Test
    void testNullSafeChainedMix() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p?.addresses?.get(0);",
             "return $p != null ? $p.getAddresses() != null ? $p.getAddresses().get(0) : null : null;");
    }

// === Elvis operator (?:) ===

    @Test
    void testElvisOperator() {
        test(ctx -> ctx.addDeclaration("name", String.class),
             "return name ?: \"unknown\";",
             "return name != null ? name : \"unknown\";");
    }

    @Test
    void testElvisWithNullSafe() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p?.name ?: \"default\";",
             "return ($p != null ? $p.getName() : null) != null ? ($p != null ? $p.getName() : null) : \"default\";");
    }

// === Null-assert operator (!.) ===

    @Test
    void testNullAssertFieldAccess() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p!.name;",
             "return java.util.Objects.requireNonNull($p, \"$p\").getName();");
    }

    @Test
    void testNullAssertMethodCall() {
        test(ctx -> ctx.addDeclaration("$p", Person.class),
             "return $p!.getName();",
             "return java.util.Objects.requireNonNull($p, \"$p\").getName();");
    }

    // --- #699 External collection MvelIterable bridging ---

    @Test
    void externalListFilterBridgesToMvelIterable() {
        test(ctx -> ctx.addDeclaration("names", List.class),
             "names.filter(n -> n.length() > 3)",
             "return MvelIterable.from(names).filter(n -> n.length() > 3);");
    }

    @Test
    void externalListSizeDoesNotBridge() {
        test(ctx -> ctx.addDeclaration("names", List.class),
             "names.size()",
             "return names.size();");
    }


}