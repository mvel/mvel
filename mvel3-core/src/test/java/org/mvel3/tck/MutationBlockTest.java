package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Base;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.MyEnum;
import org.mvel3.test.res.Thing;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.WithTests;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public class MutationBlockTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compactWithReturnsSameObject(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = eval(mode, "foo{name = \"alice\"}", vars);
        assertThat(result).isSameAs(foo);
        assertThat(foo.getName()).isEqualTo("alice");
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compactWithMultipleProperties(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        Object result = eval(mode, "foo{name = \"bob\", countTest = 42}", vars);
        assertThat(foo.getName()).isEqualTo("bob");
        assertThat(foo.getCountTest()).isEqualTo(42);
        assertThat(result).isSameAs(foo);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void modifyExecutesBodyStatements(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, 
                "{ modify (foo) { foo.setName(\"carol\"); foo.setCountTest(99); } }", vars);
        assertThat(foo.getName()).isEqualTo("carol");
        assertThat(foo.getCountTest()).isEqualTo(99);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withExecutesBodyStatements(ExecutionMode mode) {

        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, 
                "{ with (foo) { foo.setName(\"dave\"); foo.setCountTest(77); } }", vars);
        assertThat(foo.getName()).isEqualTo("dave");
        assertThat(foo.getCountTest()).isEqualTo(77);
    }

    // --- modify: bare names refer to the target, as in with (dual-mode) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void modifyBareNameFieldAssignment(ExecutionMode mode) {
        Foo foo = new Foo();
        eval(mode, "{ modify (foo) { name = \"bob\"; countTest = 42; } }", new HashMap<>(Map.of("foo", foo)));
        assertThat(foo.getName()).isEqualTo("bob");
        assertThat(foo.getCountTest()).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void modifyBareMethodCalls(ExecutionMode mode) {
        Foo foo = new Foo();
        eval(mode, "{ modify (foo) { setName(\"alice\"); setCountTest(foo.getCountTest() + 1); } }", new HashMap<>(Map.of("foo", foo)));
        assertThat(foo.getName()).isEqualTo("alice");
        assertThat(foo.getCountTest()).isEqualTo(1);
    }

    // --- with: bare-name property assignment (dual-mode) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withBareNameFieldAssignment(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo) { aValue = \"hello\"; bValue = \"world\"; } }", vars);
        assertThat(foo.aValue).isEqualTo("hello");
        assertThat(foo.bValue).isEqualTo("world");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withBareNameSetterCall(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo) { setName(\"alice\"); } }", vars);
        assertThat(foo.getName()).isEqualTo("alice");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withBareNamePropertyViaSetter(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo) { name = \"bob\"; countTest = 42; } }", vars);
        assertThat(foo.getName()).isEqualTo("bob");
        assertThat(foo.getCountTest()).isEqualTo(42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withCompoundAssignment(ExecutionMode mode) {
        Foo foo = new Foo();
        foo.setCountTest(10);
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo) { countTest += 5; } }", vars);
        assertThat(foo.getCountTest()).isEqualTo(15);
    }

    // --- with: dotted expression target (dual-mode) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withDottedExpressionTarget(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo.bar) { name = \"nested\"; } }", vars);
        assertThat(foo.getBar().getName()).isEqualTo("nested");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withDottedExpressionTargetMethodCall(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo.bar) { setName(\"via-method\"); } }", vars);
        assertThat(foo.getBar().getName()).isEqualTo("via-method");
    }

    // --- with: nested (dual-mode) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void withNestedBlocks(ExecutionMode mode) {
        Foo foo = new Foo();
        Map<String, Object> vars = new HashMap<>(Map.of("foo", foo));
        eval(mode, "{ with (foo) { name = \"outer\"; } with (foo.bar) { name = \"inner\"; } }", vars);
        assertThat(foo.getName()).isEqualTo("outer");
        assertThat(foo.getBar().getName()).isEqualTo("inner");
    }

    // --- from ArithmeticAdaptedTest ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }

    @Test
    void deepAssignmentWithBlock() {
        assertThat(new MVEL().executeExpression("with (foo) { countTest += 5; }; if (foo.countTest == 5) { foo.countTest = 0; return true; } else { foo.countTest = 0; return false; }", getImports(), createTestMap())).isEqualTo(true);
    }

    // --- from WithAdaptedTest ---

    private static final Set<String> WITH_IMPORTS = Set.of(
            Foo.class.getCanonicalName(),
            Base.class.getCanonicalName());

    private static Object runWith(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, WITH_IMPORTS, vars);
    }

    private static Object runWith(String expression) {
        return runWith(expression, new HashMap<>());
    }

    private static Map<String, Object> fooVars() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        return vars;
    }

    @Test
    void withBlockBasic() {
        Map<String, Object> vars = fooVars();
        assertThat(runWith("with (foo) { aValue = \"One\"; bValue = \"Two\"; } return foo.aValue + foo.bValue;", vars))
                .isEqualTo("OneTwo");
    }

    @Test
    void withCapturedVariableAssignment() {
        Map<String, Object> vars = fooVars();
        vars.put("value", "captured");
        runWith("with (foo) { aValue = value; } return null;", vars);
        assertThat(((Foo) vars.get("foo")).aValue).isEqualTo("captured");
    }

    @Test
    void withChainedCompoundAssignment() {
        Map<String, Object> vars = fooVars();
        assertThat(runWith("with (foo) { aValue = \"One\"; bValue = \"Two\"; } "
                       + "with (foo) { aValue += \"One\"; bValue += \"Two\"; } "
                       + "return foo.aValue + foo.bValue;", vars))
                .isEqualTo("OneOneTwoTwo");
    }

    @Test
    void withChainedArithmeticAssignment() {
        Map<String, Object> vars = fooVars();
        assertThat(runWith("with (foo) { countTest += 5; } with (foo) { countTest *= 2; } "
                       + "return foo.countTest;", vars))
                .isEqualTo(10);
    }

    @Test
    void withMultiplePropertiesReturnObject() {
        Map<String, Object> vars = fooVars();
        Object result = runWith("with (foo) { countTest += 5; aValue = \"Hello\"; bValue = \"Goodbye\"; } "
                            + "with (foo) { countTest *= 2; } "
                            + "return foo;", vars);
        assertThat(result).isInstanceOf(Foo.class);
        Foo foo = (Foo) result;
        assertThat(foo.getCountTest()).isEqualTo(10);
        assertThat(foo.aValue).isEqualTo("Hello");
        assertThat(foo.bValue).isEqualTo("Goodbye");
    }

    @Test
    void withSetterAndFieldAssignment() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { setName(\"poopy\"); aValue = \"bar\"; } return null;", vars);
        Foo f = (Foo) vars.get("foo");
        assertThat(f.getName()).isEqualTo("poopy");
        assertThat(f.aValue).isEqualTo("bar");
    }

    @Test
    void withChainedTargets() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { setName(\"poopy\"); aValue = \"bar\"; } "
            + "var fooBar = foo.bar; with (fooBar) { setName(\"foobie\"); } return null;", vars);
        Foo f = (Foo) vars.get("foo");
        assertThat(f.getName()).isEqualTo("poopy");
        assertThat(f.aValue).isEqualTo("bar");
        assertThat(f.getBar().getName()).isEqualTo("foobie");
    }

    @Test
    void withChainedTargetsAndMethodCall() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { setName(\"poopy\"); aValue = \"bar\"; } "
            + "var fooBar = foo.bar; with (fooBar) { setName(\"foobie\"); } "
            + "foo.toUC(\"doopy\"); return null;", vars);
        Foo f = (Foo) vars.get("foo");
        assertThat(f.getName()).isEqualTo("poopy");
        assertThat(f.aValue).isEqualTo("bar");
        assertThat(f.getBar().getName()).isEqualTo("foobie");
        assertThat(f.register).isEqualTo("doopy");
    }

    @Test
    void withChainedTargetsAndMethodCallAlternate() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { setName(\"poopy\"); aValue = \"bar\"; } "
            + "var fooBar = foo.bar; with (fooBar) { setName(\"foobie\"); } "
            + "foo.toUC(\"doopy\"); return null;", vars);
        Foo f = (Foo) vars.get("foo");
        assertThat(f.getName()).isEqualTo("poopy");
        assertThat(f.aValue).isEqualTo("bar");
        assertThat(f.getBar().getName()).isEqualTo("foobie");
        assertThat(f.register).isEqualTo("doopy");
    }

    @Test
    void withNewObjectSetName() {
        assertThat(runWith("Foo f = new Foo(); with (f) { setName(\"bar\"); } return f.getName();"))
                .isEqualTo("bar");
    }

    @Test
    void withSetterAndFieldAssignmentRerun() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { setName(\"poopy\"); aValue = \"bar\"; } return null;", vars);
        Foo f = (Foo) vars.get("foo");
        assertThat(f.getName()).isEqualTo("poopy");
        assertThat(f.aValue).isEqualTo("bar");
    }

    @Test
    void inlineWithImpliedThis() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { aValue = \"hello\"; } return null;", vars);
        assertThat(((Foo) vars.get("foo")).aValue).isEqualTo("hello");
    }

    @Test
    void singleMethodCall() {
        Base b = new Base();
        Map<String, Object> vars = new HashMap<>();
        vars.put("base", b);
        runWith("with (base) { populate(); } return null;", vars);
        assertThat(b.barfoo).isEqualTo("sarah");
    }

    @Test
    void withMultipleMethodCalls() {
        Map<String, Object> vars = fooVars();
        runWith("with (foo) { setName(\"foo\"); setBar(null); } return null;", vars);
    }


    @Test
    void withNewExpression() {
        Object result = runWith("with (new Foo()) { aValue = \"hello\"; bValue = \"world\"; } return null;");
    }

    @Test
    void staticClassImportViaFactoryAndWithModification() {
        Set<String> imp = Set.of(WithTests.Person.class.getCanonicalName());
        Map<String, Object> vars = new HashMap<>();
        vars.put("p", new WithTests.Person("tom"));
        assertThat(new MVEL().executeExpression(
                "p.setAge(20); with (p) { age = p.age + 1; } return p.age;",
                imp, vars))
                .isEqualTo(21);
    }

    @Test
    void executeCoercionTwice() {
        Map<String, Object> vars = fooVars();
        vars.put("$value", 5L);
        runWith("with (foo) { countTest = (int)(long) $value; } return null;", vars);
        assertThat(((Foo) vars.get("foo")).getCountTest()).isEqualTo(5);
        runWith("with (foo) { countTest = (int)(long) $value; } return null;", vars);
        assertThat(((Foo) vars.get("foo")).getCountTest()).isEqualTo(5);
    }

    @Test
    void executeCoercionTwice2() {
        Map<String, Object> vars = fooVars();
        vars.put("$value", 5L);
        runWith("with (foo) { countTest = (int)(long) $value; } return null;", vars);
        assertThat(((Foo) vars.get("foo")).getCountTest()).isEqualTo(5);
        runWith("with (foo) { countTest = (int)(long) $value; } return null;", vars);
        assertThat(((Foo) vars.get("foo")).getCountTest()).isEqualTo(5);
    }

    @Test
    void nestedWithInList() {
        Set<String> imp = Set.of(WithTests.Recipient.class.getCanonicalName());
        Map<String, Object> vars = new HashMap<>();
        vars.put("r1", new WithTests.Recipient());
        vars.put("r2", new WithTests.Recipient());
        new MVEL().executeExpression(
                "with (r1) { name = \"userName1\"; email = \"user1@domain.com\"; } "
                + "with (r2) { name = \"userName2\"; email = \"user2@domain.com\"; } "
                + "return null;",
                imp, vars);
        WithTests.Recipient expected1 = new WithTests.Recipient();
        expected1.setName("userName1");
        expected1.setEmail("user1@domain.com");
        WithTests.Recipient expected2 = new WithTests.Recipient();
        expected2.setName("userName2");
        expected2.setEmail("user2@domain.com");
        assertThat(vars.get("r1")).isEqualTo(expected1);
        assertThat(vars.get("r2")).isEqualTo(expected2);
    }

    @Test
    void nestedWithInComplexGraph3() {
        Set<String> imp = Set.of(
                WithTests.Recipient.class.getCanonicalName(),
                WithTests.Recipients.class.getCanonicalName(),
                WithTests.EmailMessage.class.getCanonicalName());
        Map<String, Object> vars = new HashMap<>();
        vars.put("msg", new WithTests.EmailMessage());
        vars.put("recips", new WithTests.Recipients());
        vars.put("rc1", new WithTests.Recipient());
        vars.put("rc2", new WithTests.Recipient());
        new MVEL().executeExpression(
                "with (rc1) { name = \"user1\"; email = \"user1@domain.com\"; } "
                + "with (rc2) { name = \"user2\"; email = \"user2@domain.com\"; } "
                + "recips.addRecipient(rc1); recips.addRecipient(rc2); "
                + "with (msg) { recipients = recips; from = \"from@domain.com\"; } "
                + "return null;",
                imp, vars);
        WithTests.Recipients recipients = new WithTests.Recipients();
        WithTests.Recipient r1 = new WithTests.Recipient();
        r1.setName("user1"); r1.setEmail("user1@domain.com");
        recipients.addRecipient(r1);
        WithTests.Recipient r2 = new WithTests.Recipient();
        r2.setName("user2"); r2.setEmail("user2@domain.com");
        recipients.addRecipient(r2);
        WithTests.EmailMessage expected = new WithTests.EmailMessage();
        expected.setRecipients(recipients);
        expected.setFrom("from@domain.com");
        assertThat(vars.get("msg")).isEqualTo(expected);
    }

    @Test
    void inlineWithLiteral() {
        assertThat(runWith("\"foo\".toString()")).isEqualTo("foo");
    }

    @Test
    void inlineWithLiteral2() {
        assertThat(runWith("\"foo\".toString().toString().toString()")).isEqualTo("foo");
    }

    @Test
    void withAndEnumInPackageImport() {
        Set<String> imp = Set.of(
                MyEnum.class.getCanonicalName(),
                Thing.class.getCanonicalName());
        Thing thing = new Thing("xxx");
        Map<String, Object> vars = new HashMap<>();
        vars.put("thing", thing);
        new MVEL().executeExpression(
                "with (thing) { myEnum = MyEnum.FULL_DOCUMENTATION; } return null;",
                imp, vars);
        assertThat(thing.getMyEnum()).isEqualTo(MyEnum.FULL_DOCUMENTATION);
    }





// --- from CoreMiscAdaptedTest ---

@Test
void withInsideBlock() {
    Evaluator<Map<String, Object>, Void, Boolean> eval = new MVEL().compileMapBlock(
            "var f = new Foo(); f.setBoolTest(true); return f.isBoolTest();",
            Boolean.class,
            Set.of(Foo.class.getCanonicalName()),
            Map.of());
    assertThat(eval.eval(Map.of())).isTrue();
}
}
