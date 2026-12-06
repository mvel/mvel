package org.mvel3.tck;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.Evaluator;
import org.mvel3.MVEL;
import org.mvel3.Type;
import org.mvel3.compat.mvel2.res.Base;
import org.mvel3.compat.mvel2.res.Cheese;
import org.mvel3.compat.mvel2.res.KnowledgeHelperFixer;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class StringTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteral(ExecutionMode mode) {
        assertEval(mode, "\"hello world\"", "hello world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatenation(ExecutionMode mode) {
        assertEval(mode, "\"hello\" + \" \" + \"world\"", "hello world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatWithVariable(ExecutionMode mode) {
        assertEval(mode, "\"hello \" + name", Map.of("name", "world"), "hello world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringConcatWithNumber(ExecutionMode mode) {
        assertEval(mode, "\"value: \" + 42", "value: 42");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithNewline(ExecutionMode mode) {
        Object result = eval(mode, "\"hello\\nworld\"", new HashMap<>());
        assertThat(result).isEqualTo("hello\nworld");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithTab(ExecutionMode mode) {
        Object result = eval(mode, "\"a\\tb\"", new HashMap<>());
        assertThat(result).isEqualTo("a\tb");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithEscapedQuote(ExecutionMode mode) {
        Object result = eval(mode, "\"say \\\"hi\\\"\"", new HashMap<>());
        assertThat(result).isEqualTo("say \"hi\"");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringLiteralWithBackslash(ExecutionMode mode) {
        Object result = eval(mode, "\"a\\\\b\"", new HashMap<>());
        assertThat(result).isEqualTo("a\\b");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void semicolonInStringLiteralIsNotBlock(ExecutionMode mode) {
        assertEval(mode, "\"hello; world\"", "hello; world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void semicolonInStringConcatenation(ExecutionMode mode) {
        assertEval(mode, "\"a; b\" + \"c; d\"", "a; bc; d");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void octalEscape(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED does not process Java escape sequences");
        assertEval(mode, "\"\\344\"", "\344");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void octalEscapeBel(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED does not process Java escape sequences");
        assertEval(mode, "\"\\7\"", "\7");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void octalEscapeOverflow(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED does not process Java escape sequences");
        assertEval(mode, "\"\\777\"", "\777");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void unicodeEscape(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED does not process Java escape sequences");
        assertEval(mode, "\"\\uFFFF::\"", "\uFFFF::");
    }

    // --- from ArithmeticAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void booleanStrAppend(ExecutionMode mode) {
        assertEval(mode, "\"foo\" + true", "footrue");
    }

    @Disabled("Mvel3 doesn't support single quotes string literals")
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringAppendSingleQuote(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("c", "cat");
        assertEval(mode, "c + 'bar'", vars, "catbar");
    }

    // --- from CoreStringAdaptedTest ---

    public interface Services {
        String A_CONST = "Hello World";
        void log(String text);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void bracketInString(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        assertThat(mode.eval("System.out.println(\"1)your guess was:\"); return null;", Set.of(), new HashMap<>())).isNull();
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void nesting(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("new String(new String(new String(\"foo\")))", Set.of(), new HashMap<>())).isEqualTo("foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void edson(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        assertThat(mode.eval("ArrayList<String> strings = new ArrayList<String>(); "
                + "strings.add(new String(\"foo\")); return strings.get(0);",
                Set.of("java.util.ArrayList"), new HashMap<>())).isEqualTo("foo");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringIndex(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        assertThat(mode.eval("String s = \"foobar\"; return s.charAt(4) == 'a';", Set.of(), new HashMap<>())).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void stringEscape(ExecutionMode mode) {
        List<?> result = (List<?>) mode.eval("[\"a\\\"b\"]", Set.of(), new HashMap<>());
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).isEqualTo("a\"b");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void concatWithLineBreaks(ExecutionMode mode) {
        assertThat(mode.eval("\"foo\"+\n\"bar\"", Set.of(), new HashMap<>())).isEqualTo("foobar");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comaProblemStrikesBack(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        Base a = new Base();
        Map<String, Object> variables = new HashMap<>();
        variables.put("a", a);
        mode.eval("a.explanation = \"There is a coma, in here\"; return null;", Set.of(), variables);
        assertThat(a.data).isEqualTo("There is a coma, in here");
    }

    @Test
    void stringConcatenationWithServices() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("$sb", Type.type(String.class));
        types.put("$av", Type.type(double.class));
        types.put("$pr", Type.type(double.class));
        types.put("services", Type.type(Services.class));
        new MVEL().compileMapBlock(
                "services.log((String) \"Drop +5%: \"+$sb+\" avg: $\"+$av+\" price: $\"+$pr ); return null;",
                Object.class, Set.of(), types);
    }

    @Test
    void stringConcatenation2WithServices() {
        Map<String, Type<?>> types = new HashMap<>();
        types.put("$cheese", Type.type(Cheese.class));
        types.put("services", Type.type(Services.class));
        new MVEL().compileMapBlock(
                "services.log( $cheese + \" some string \" ); return null;",
                Object.class, Set.of(), types);
    }

    @Test
    void stringConcatenation3WithServices() {
        List<String> logged = new ArrayList<>();
        Services services = logged::add;
        Map<String, Type<?>> types = new HashMap<>();
        types.put("$sb", Type.type(String.class));
        types.put("$av", Type.type(double.class));
        types.put("$pr", Type.type(double.class));
        types.put("services", Type.type(Services.class));
        Map<String, Object> vars = new HashMap<>();
        vars.put("services", services);
        vars.put("$sb", "RHT");
        vars.put("$av", 15.0);
        vars.put("$pr", 10.0);
        String expr = "services.log($av + \"Drop +5%: \"+$sb+\" avg: $\"+String.valueOf($av)+\" price: $\"+$pr ); return null;";
        Evaluator<Map<String, Object>, Void, Object> compiled = new MVEL().compileMapBlock(expr, Object.class, Set.of(), types);
        compiled.eval(vars);
        assertThat(logged).containsExactly("15.0Drop +5%: RHT avg: $15.0 price: $10.0");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void randomExpression7(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertThat(mode.eval("\"foobar\".toUpperCase()", Set.of(), new HashMap<>())).isEqualTo("FOOBAR");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void randomExpression8(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        assertThat(mode.eval("\"someString\".intern(); return \"someString\".hashCode() == \"someString\".hashCode();", Set.of(), new HashMap<>()))
                .isEqualTo(true);
    }

    @Test
    void randomSomething() {
        org.mvel3.compat.mvel2.res.Foo foo = new org.mvel3.compat.mvel2.res.Foo();
        foo.setName("foo1");
        org.mvel3.compat.mvel2.res.Foo foo2 = new org.mvel3.compat.mvel2.res.Foo();
        foo2.setName("foo2");
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapExpression("foo.getName().toUpperCase()", Object.class, Set.of(),
                        Map.of("foo", Type.type(org.mvel3.compat.mvel2.res.Foo.class)));
        assertThat(evaluator.eval(Map.of("foo", foo))).isEqualTo("FOO1");
        assertThat(evaluator.eval(Map.of("foo", foo2))).isEqualTo("FOO2");
    }

    @Test
    void jira96() {
        Evaluator<Map<String, Object>, Void, Object> evaluator =
                new MVEL().compileMapExpression("fooString[0].toUpperCase()", Object.class, Set.of(),
                        Map.of("fooString", Type.type(String[].class)));
        assertThat(evaluator.eval(Map.of("fooString", new String[]{"abc"}))).isEqualTo("ABC");
    }

    @Disabled("pre-existing: Unsolved symbol Character — FQCN resolution")
    @Test
    void jira122() {
        Evaluator<Map<String, Object>, Void, Object> evaluator = new MVEL().compileMapBlock(
                "System.out.println(\">\"+java.lang.Character.toLowerCase(name.charAt(0))); "
                        + "return java.lang.Character.toLowerCase(name.charAt(0)) == 'a';",
                Object.class, Set.of(), Map.of("name", Type.type(String.class)));
        assertThat(evaluator.eval(Map.of("name", "Adam"))).isEqualTo(true);
        assertThat(evaluator.eval(Map.of("name", "Adam"))).isEqualTo(true);
    }

    @Disabled("pre-existing: Unsolved symbol Character — FQCN resolution")
    @Test
    void jira122b() {
        Evaluator<Map<String, Object>, Void, Object> evaluator = new MVEL().compileMapBlock(
                "System.out.println(\">\"+java.lang.Character.toLowerCase(name.charAt(0))); "
                        + "return java.lang.Character.toLowerCase(name.charAt(0)) == 'a';",
                Object.class, Set.of(), Map.of("name", Type.type(String.class)));
        assertThat(evaluator.eval(Map.of("name", "Adam"))).isEqualTo(true);
        assertThat(evaluator.eval(Map.of("name", "Adam"))).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void jira183(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        String exp1 = "int end = \"attribute\".indexOf(\"@\");  if(end == -1)"
                + " { end = \"attribute\".length(); } return \"attribute\".substring(0, end);";
        assertThat(mode.eval(exp1, Set.of(), new HashMap<>())).isEqualTo("attribute");
        String exp2 = "int end = \"attribute\".indexOf(\"@\");  if(end == -1)"
                + " { end = \"attribute\".length(); } return \"attribute\".substring(0, end);";
        assertThat(mode.eval(exp2, Set.of(), new HashMap<>())).isEqualTo("attribute");
    }

    // --- from CommentParsingAdaptedTest ---

    @Test
    void okQuoteComment() {
        new MVEL().compileMapBlock("// ' this is OK!\nreturn 0;", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// ' this is OK!\nreturn 0;\n", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// ' this is OK!\nif(1==1) { return 1; } else { return 0; }", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void okDblQuoteComment() {
        new MVEL().compileMapBlock("// \" this is OK!\nreturn 0;", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// \" this is OK!\nreturn 0;\n", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
        new MVEL().compileMapBlock("// \" this is OK!\nif(1==1) { return 1; } else { return 0; }", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void ifComment() {
        new MVEL().compileMapBlock("if(1 == 1) {\n" +
                "  // Quote & Double-quote seem to break this expression\n" +
                "  return 1;\n} else { return 0; }", Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void ifQuoteCommentBug() {
        new MVEL().compileMapBlock("if(1 == 1) {\n" + "  // ' seems to break this expression\n" + "  return 1;\n} else { return 0; }",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void ifDblQuoteCommentBug() {
        new MVEL().compileMapBlock("if(1 == 1) {\n" + "  // \" seems to break this expression\n" + "  return 1;\n} else { return 0; }",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void forEachQuoteCommentBug() {
        new MVEL().compileMapBlock("for (int item = 0; item < 10; item++) {\n" + "  // The ' character causes issues\n" + "}\nreturn null;",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void forEachDblQuoteCommentBug() {
        new MVEL().compileMapBlock("for (int item = 0; item < 10; item++) {\n" + "  // The \" character causes issues\n" + "}\nreturn null;",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void forEachCommentOK() {
        new MVEL().compileMapBlock("for (int item = 0; item < 10; item++) {\n" + "  // The quote & double quote characters cause issues\n" + "}\nreturn null;",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void elseIfCommentBugPreCompiled() {
        new MVEL().compileMapBlock("// This is never true\n" + "if (1==0) {\n"
                + "  // Never reached\n" + "  return null;\n" + "}\n"
                + "// This is always true...\n" + "else if (1==1) {"
                + "  System.out.println(\"Got here!\"); return null;" + "} else { return null; }\n",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    @Test
    void elseIfCommentBugEvaluated() {
        new MVEL().compileMapBlock("// This is never true\n" + "if (1==0) {\n" + "  // Never reached\n" + "  return null;\n" + "}\n"
                + "// This is always true...\n" + "else if (1==1) {"
                + "  System.out.println(\"Got here!\"); return null;" + "} else { return null; }\n",
                Object.class, new HashSet<>(), new java.util.LinkedHashMap<>());
    }

    private static final KnowledgeHelperFixer fixer = new KnowledgeHelperFixer();

    @Test
    void singleLineCommentSlash() {
        String result = fixer.fix("        //System.out.println( \"help\" );\r\n      " +
                "  System.out.println( \"help\" );  \r\n     list.add( $person );");
        assertEquals("        //System.out.println( \"help\" );\r\n        System.out.println( \"help\" );  \r\n   " +
                        "  list.add( $person );",
                result);
    }

    @Test
    void singleLineCommentHash() {
        String result = fixer.fix("        #System.out.println( \"help\" );\r\n    " +
                "    System.out.println( \"help\" );  \r\n     list.add( $person );");
        assertEquals("        #System.out.println( \"help\" );\r\n        System.out.println( \"help\" );  \r\n    " +
                        " list.add( $person );",
                result);
    }

    @Test
    void multiLineCommentFixer() {
        String result = fixer.fix("        /*System.out.println( \"help\" );\r\n*/    " +
                "   System.out.println( \"help\" );  \r\n     list.add( $person );");
        assertEquals("        /*System.out.println( \"help\" );\r\n*/       System.out.println( \"help\" );  \r\n    " +
                        " list.add( $person );",
                result);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comments(ExecutionMode mode) {
        assertEquals(10, mode.eval("// This is a comment\n5 + 5", Set.of(), new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comments2(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation");
        assertEquals(20, mode.eval("10 + 10 // This is a comment\n", Set.of(), new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comments3(ExecutionMode mode) {
        assertEquals(30, mode.eval("/* This is a test of\r\n" + "MVEL's support for\r\n" +
                "multi-line comments\r\n" + "*/\r\n 15 + 15", Set.of(), new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comments4(ExecutionMode mode) {
        org.junit.jupiter.api.Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "block syntax");
        assertEquals(((10 + 20) * 2) - 10,
                mode.eval("/** This is a fun test script **/\r\n" +
                        "var a = 10;\r\n" +
                        "/**\r\n* Here is a useful variable\r\n*/\r\n" +
                        "var b = 20; // set b to 20\r\n" +
                        "return ((a + b) * 2) - 10;\r\n" +
                        "// last comment\n", Set.of(), new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void comments5(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new org.mvel3.Foo());
        assertEquals("dog", mode.eval("foo./*Hey!*/name", getImports(), vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void multiLineCommentInList(ExecutionMode mode) {
        Set<String> imports = new HashSet<>();
        imports.add(org.mvel3.Foo.class.getCanonicalName());
        assertEquals(Arrays.asList(new Integer[]{10, 20}),
                mode.eval("[ 10, 20 /* ... */ ]", imports, new HashMap<>()));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void inExpressionComment(ExecutionMode mode) {
        mode.eval("new String /*XXX*/(\"foo\")", Set.of(), new HashMap<>());
        mode.eval("new String/*XXX*/(\"foo\")", Set.of(), new HashMap<>());
    }

    @Disabled("pre-existing: Unsolved symbol Arrays in COMPILED, block syntax in INTERPRETED")
    @Test
    void comments6() {
        ExecutionMode mode = ExecutionMode.COMPILED;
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
        assertEquals("[1, 2, 3, 4, 5, 6, 7, 8, 9, 10]", mode.eval(ex, Set.of(), new HashMap<>()));
    }

    // --- from I18nAdaptedTest ---

    @Disabled("windows-encoding: KieMemoryCompiler mangles non-ASCII identifiers on Windows (MVEL3 bug)")
    @Test
    void i18nProperties() {
        I18nPerson p = new I18nPerson();
        p.set\u540D\u79F0("\u675C\u752B");
        p.set\u30D5\u30E9\u30B0(true);
        Map<String, Object> variables = new HashMap<>();
        variables.put("\u4EBA", p);
        assertThat((Boolean) new MVEL().executeExpression("\u4EBA.\u540D\u79F0 == \"\u675C\u752B\"", Set.of(), variables)).isTrue();
        assertThat((Boolean) new MVEL().executeExpression("\u4EBA.\u30D5\u30E9\u30B0 == true", Set.of(), variables)).isTrue();
    }

    public static class I18nPerson {
        private String \u540D\u79F0;
        private boolean \u30D5\u30E9\u30B0;

        public String get\u540D\u79F0() { return \u540D\u79F0; }
        public void set\u540D\u79F0(String \u540D\u79F0) { this.\u540D\u79F0 = \u540D\u79F0; }
        public boolean is\u30D5\u30E9\u30B0() { return \u30D5\u30E9\u30B0; }
        public void set\u30D5\u30E9\u30B0(boolean \u30D5\u30E9\u30B0) { this.\u30D5\u30E9\u30B0 = \u30D5\u30E9\u30B0; }
    }

    // --- from StringConcatWithHashAdaptedTest ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void concatWithHash(ExecutionMode mode) {
        Map<String, Object> props = new HashMap<>();
        props.put("number1", Integer.valueOf(0));
        props.put("number2", Integer.valueOf(1));
        props.put("foo", "bar");
        Map<String, Object> vars = new HashMap<>();
        vars.put("props", props);
        assertEquals("01", mode.eval("\"\" + props[\"number1\"] + props[\"number2\"]", Set.of(), vars));
        assertEquals("0bar", mode.eval("\"\" + props[\"number1\"] + props[\"foo\"]", Set.of(), vars));
        assertEquals("barbar", mode.eval("\"bar\" + props[\"foo\"]", Set.of(), vars));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void concatWithStringCoercion(ExecutionMode mode) {
        Map<String, Object> props = new HashMap<>();
        props.put("number1", Integer.valueOf(0));
        props.put("number2", Integer.valueOf(1));
        props.put("foo", "bar");
        Map<String, Object> vars = new HashMap<>();
        vars.put("props", props);
        assertEquals("01", mode.eval("\"\" + props[\"number1\"] + props[\"number2\"]", Set.of(), vars));
        assertEquals("0bar", mode.eval("\"\" + props[\"number1\"] + props[\"foo\"]", Set.of(), vars));
        assertEquals("barbar", mode.eval("\"bar\" + props[\"foo\"]", Set.of(), vars));
    }
}
