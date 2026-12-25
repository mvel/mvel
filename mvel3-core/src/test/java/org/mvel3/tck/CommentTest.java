package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.Foo;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommentTest implements DualModeTest {

    // --- Line comments ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void singleLineCommentBeforeExpression(ExecutionMode mode) {
        assertEquals(10, eval(mode, "// This is a comment\n5 + 5"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void trailingLineComment(ExecutionMode mode) {
        assertEquals(20, eval(mode, "10 + 10 // This is a comment\n"));
    }

    @Test
    void lineCommentContainingSingleQuote() {
        new MVEL().compileMapBlock("// ' this is OK!\nreturn 0;", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// ' this is OK!\nreturn 0;\n", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// ' this is OK!\nif(1==1) { return 1; } else { return 0; }", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void lineCommentContainingDoubleQuote() {
        new MVEL().compileMapBlock("// \" this is OK!\nreturn 0;", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// \" this is OK!\nreturn 0;\n", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// \" this is OK!\nif(1==1) { return 1; } else { return 0; }", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    // --- Block comments ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiLineBlockComment(ExecutionMode mode) {
        assertEquals(30, eval(mode, "/* This is a test of\r\n" + "MVEL's support for\r\n" +
                "multi-line comments\r\n" + "*/\r\n 15 + 15"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void mixedCommentStylesInMultiStatementCode(ExecutionMode mode) {
        assertEquals(((10 + 20) * 2) - 10,
                eval(mode, "/** This is a fun test script **/\r\n" +
                        "var a = 10;\r\n" +
                        "/**\r\n* Here is a useful variable\r\n*/\r\n" +
                        "var b = 20; // set b to 20\r\n" +
                        "return ((a + b) * 2) - 10;\r\n" +
                        "// last comment\n"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockCommentInListLiteral(ExecutionMode mode) {
        Set<String> imports = new HashSet<>();
        imports.add(Foo.class.getCanonicalName());
        assertEquals(Arrays.asList(new Integer[]{10, 20}),
                mode.eval("[ 10, 20 /* ... */ ]", imports, new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void commentsInArrayLiteral(ExecutionMode mode) {
        String ex = "//This is an array\n" +
                "var arr = new long[]{ //start of array\n" +
                "\t1,2, // one and two\n" +
                "\t3, /*three*/\n" +
                "\t4, /*four*/ 5,\n" +
                "\t6, /*six*/ 7,/*seven*/ //six & seven\n" +
                "\t8/*eight*/  ,\n" +
                "\t9,\n" +
                "\t10 //ten\n" +
                "}; //end of array\n" +
                "return java.util.Arrays.toString(arr);";
        assertEquals("[1, 2, 3, 4, 5, 6, 7, 8, 9, 10]", eval(mode, ex));
    }

    // --- Comments in expressions ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockCommentInPropertyChain(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertEquals("dog", eval(mode, "foo./*Hey!*/name", vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lineCommentInPropertyChain(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertEquals("dog", eval(mode, "foo.//Hey!\nname", vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void emptyBlockCommentInPropertyChain(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertEquals("dog", eval(mode, "foo./**/name", vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void javadocCommentInPropertyChain(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        assertEquals("dog", eval(mode, "foo./** its name */name", vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void blockCommentInConstructorCall(ExecutionMode mode) {
        eval(mode, "new String /*XXX*/(\"foo\")");
        eval(mode, "new String/*XXX*/(\"foo\")");
    }

    // --- Comments near control flow ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lineCommentInsideIfBlock(ExecutionMode mode) {
        assertEval(mode, "if(1 == 1) {\n" +
                "  // Quote & Double-quote seem to break this expression\n" +
                "  return 1;\n} else { return 0; }", 1);
    }

    @Test
    void lineCommentWithQuoteInsideIfBlock() {
        new MVEL().compileMapBlock("if(1 == 1) {\n" + "  // ' seems to break this expression\n" + "  return 1;\n} else { return 0; }",
                                             Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void lineCommentWithDoubleQuoteInsideIfBlock() {
        new MVEL().compileMapBlock("if(1 == 1) {\n" + "  // \" seems to break this expression\n" + "  return 1;\n} else { return 0; }",
                                             Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void lineCommentWithQuoteInsideForLoop() {
        new MVEL().compileMapBlock("for (int item = 0; item < 10; item++) {\n" + "  // The ' character causes issues\n" + "}\nreturn null;",
                                             Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void lineCommentWithDoubleQuoteInsideForLoop() {
        new MVEL().compileMapBlock("for (int item = 0; item < 10; item++) {\n" + "  // The \" character causes issues\n" + "}\nreturn null;",
                                             Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lineCommentWithSpecialCharsInsideForLoop(ExecutionMode mode) {
        eval(mode, "for (int item = 0; item < 10; item++) {\n" + "  // The quote & double quote characters cause issues\n" + "}\nreturn null;");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void lineCommentBetweenElseIfBranches(ExecutionMode mode) {
        eval(mode, "// This is never true\n" + "if (1==0) {\n"
                + "  // Never reached\n" + "  return null;\n" + "}\n"
                + "// This is always true...\n" + "else if (1==1) {"
                + "  System.out.println(\"Got here!\"); return null;" + "} else { return null; }\n");
    }
}
