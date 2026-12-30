package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.test.res.Address;
import org.mvel3.test.res.Bar;
import org.mvel3.test.res.Base;
import org.mvel3.test.res.Cheese;
import org.mvel3.Evaluator;
import org.mvel3.test.res.Foo;
import org.mvel3.MVEL;
import org.mvel3.test.res.Account;
import org.mvel3.test.res.Person;
import org.mvel3.test.res.SampleBean;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
import org.mvel3.test.res.NumberHolder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.mvel3.Type;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssignmentTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentReturnsValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("stock", 0);
        Object result = eval(mode, "stock = 5", vars);
        assertThat(result).isEqualTo(5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentMutatesMap(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("stock", 0);
        eval(mode, "stock = 5", vars);
        assertThat(vars.get("stock")).isEqualTo(5);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentCreatesNewVariable(ExecutionMode mode) {
        Map<String, Object> vars   = new HashMap<>();
        Object              result = eval(mode, "stock = 10", vars);
        assertThat(result).isEqualTo(10);
        assertThat(vars.get("stock")).isEqualTo(10);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void variableAssignmentWithExpression(ExecutionMode mode) {
        Map<String, Object> vars   = new HashMap<>(Map.of("itemCount", 3, "batchSize", 4));
        Object              result = eval(mode, "totalItems = itemCount + batchSize", vars);
        assertThat(result).isEqualTo(7);
        assertThat(vars.get("totalItems")).isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundAddAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("stock", 10));
        assertThat(eval(mode, "{ stock += 5; stock; }", vars)).isEqualTo(15);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundSubtractAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("stock", 10));
        assertThat(eval(mode, "{ stock -= 3; stock; }", vars)).isEqualTo(7);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundMultiplyAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("stock", 4));
        assertThat(eval(mode, "{ stock *= 3; stock; }", vars)).isEqualTo(12);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseAndAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("permissions", 0xFF));
        assertThat(eval(mode, "{ permissions &= 0x0F; permissions; }", vars)).isEqualTo(0x0F);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseOrAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("permissions", 0x0F));
        assertThat(eval(mode, "{ permissions |= 0xF0; permissions; }", vars)).isEqualTo(0xFF);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundBitwiseXorAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("permissions", 0xFF));
        assertThat(eval(mode, "{ permissions ^= 0x0F; permissions; }", vars)).isEqualTo(0xF0);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundStringConcatAssignment(ExecutionMode mode) {

        Map<String, Object> vars = new HashMap<>(Map.of("label", "aisle"));
        assertThat(eval(mode, "{ label += \" seven\"; label; }", vars)).isEqualTo("aisle seven");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundDivideAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 20));
        assertThat(eval(mode, "{ stock /= 4; stock; }", vars)).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void compoundModuloAssignment(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 10));
        assertThat(eval(mode, "{ stock %= 3; stock; }", vars)).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preIncrement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 5));
        assertThat(eval(mode, "++stock", vars)).isEqualTo(6);
        assertThat(vars.get("stock")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preDecrement(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 5));
        assertThat(eval(mode, "--stock", vars)).isEqualTo(4);
        assertThat(vars.get("stock")).isEqualTo(4);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postIncrementReturnsOldValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 5));
        assertThat(eval(mode, "stock++", vars)).isEqualTo(5);
        assertThat(vars.get("stock")).isEqualTo(6);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postDecrementReturnsOldValue(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 5));
        assertThat(eval(mode, "stock--", vars)).isEqualTo(5);
        assertThat(vars.get("stock")).isEqualTo(4);
    }
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementInExpression(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("stock", 5));
        assertThat(eval(mode, "{ int previousStock = stock++; previousStock + stock; }", vars)).isEqualTo(11);
    }
// --- Increment/decrement mutation (from PropertyAccessTest) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postIncrementMutatesVariable(ExecutionMode mode) {
        assertEval(mode, "var stock = 1; stock++; return stock;", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void postDecrementMutatesVariable(ExecutionMode mode) {
        assertEval(mode, "var stock = 2; stock--; return stock;", 1);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preIncrementLocalVarReturn(ExecutionMode mode) {
        assertEval(mode, "var stock = 1; return ++stock;", 2);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void preDecrementLocalVarReturn(ExecutionMode mode) {
        assertEval(mode, "var stock = 2; return --stock;", 1);
    }


// --- Deep assignment (from PropertyAccessTest) ---

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAssignment(ExecutionMode mode) {
        Map<String, Object> vars   = new HashMap<>(Map.of("foo", new Foo()));
        Object              result = eval(mode, "foo.bar.assignTest = \"crap\"; return foo.bar.assignTest;", vars);
        assertThat(result).isEqualTo("crap");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void deepPropertyAssignmentInt(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("foo", new Foo()));
        eval(mode, "foo.bar.age = 21; return null;", vars);
        assertThat(((Foo) vars.get("foo")).getBar().getAge()).isEqualTo(21);
    }


    private static Set<String> getTypesTestImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add("java.math.BigInteger");
        imports.add("java.text.SimpleDateFormat");
        imports.add(Address.class.getCanonicalName());
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        imports.add(Base.class.getCanonicalName());
        imports.add(Cheese.class.getCanonicalName());
        imports.add(Person.class.getCanonicalName());
        imports.add(SampleBean.class.getCanonicalName());
        return imports;
    }

    private static Object executeExpression(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, getTypesTestImports(), vars);
    }

    @Test
    void multiVarDeclarationWithReturn() {
        String expr = "var label = \"Warehouse\"; int shelfNumber = 7; return shelfNumber;";
        assertThat(executeExpression(expr, Collections.emptyMap())).isEqualTo(7);
    }

    @Test
    void fieldCoercion1() {
        Map<String, Object> vars = new HashMap<>();
        Foo                 foo  = new Foo();
        vars.put("foo", foo);
        executeExpression("foo.bar.assignTest = \"12\"; return foo.bar.assignTest;", vars);
        assertThat(foo.getBar().getAssignTest()).isEqualTo("12");
    }

    @Test
    void setCoercion() {
        Map<String, Object> vars = new HashMap<>();
        Foo                 foo  = new Foo();
        vars.put("foo", foo);
        executeExpression("foo.name = \"12\"; return foo.name;", vars);
        assertThat(foo.getName()).isEqualTo("12");
    }

    @Test
    void setAccessorOverloadedEqualsStrictMode2() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("foo", new Foo());
        executeExpression("foo.aValue = \"bar\"; return foo.aValue;", vars);
    }

    @Test
    void bigDecimalAssignment() {
        String expr   = "BigDecimal price = new BigDecimal(\"5\"); return price;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isEqualTo(new BigDecimal("5"));
        assertThat(result).isInstanceOf(BigDecimal.class);
    }

    @Test
    void collectionVariableAssignment() {
        String expr   = "java.util.Collection categories = new ArrayList(); categories = new java.util.HashSet(); return categories;";
        Object result = executeExpression(expr, Collections.emptyMap());
        assertThat(result).isInstanceOf(java.util.HashSet.class);
    }

    private static final Set<String> COMPOUND_ASSIGN_IMPORTS = Set.of(
            BigDecimal.class.getCanonicalName(),
            NumberHolder.class.getCanonicalName());

    private Map<String, Object> createCompoundAssignVarMap() {
        Map<String, Object> varMap = new HashMap<>();
        NumberHolder        holder = new NumberHolder();
        holder.setIntPrimitive(120);
        holder.setBigDecimal(new BigDecimal("120"));
        varMap.put("holder", holder);
        varMap.put("myIntValue", 10);
        varMap.put("myBigDecimalValue", 10);
        return varMap;
    }

    private static Object runCompoundAssign(String expression, Map<String, Object> vars) {
        return new MVEL().executeExpression(expression, COMPOUND_ASSIGN_IMPORTS, vars);
    }

    private void assertCompoundInt(String op, String operand, int expected) {
        Map<String, Object> varMap = createCompoundAssignVarMap();
        Object              result = runCompoundAssign("holder.intPrimitive " + op + " " + operand + "; return holder.intPrimitive;", varMap);
        assertThat(result).isEqualTo(expected);
        assertThat(((NumberHolder) varMap.get("holder")).getIntPrimitive()).isEqualTo(expected);
    }

    private void assertCompoundBigDecimal(String op, String operand, String expected) {
        Map<String, Object> varMap = createCompoundAssignVarMap();
        Object              result = runCompoundAssign("holder.bigDecimal " + op + " " + operand + "; return holder.bigDecimal;", varMap);
        assertThat((BigDecimal) result).isEqualByComparingTo(new BigDecimal(expected));
        assertThat(((NumberHolder) varMap.get("holder")).getBigDecimal()).isEqualByComparingTo(new BigDecimal(expected));
    }

    @Test
    void simpleIntAddNum() {
        Map<String, Object> varMap = new HashMap<>();
        varMap.put("simpleInteger", Integer.valueOf(120));
        Object result = runCompoundAssign("simpleInteger += 10", varMap);
        assertThat(result).isEqualTo(130);
        assertThat(varMap.get("simpleInteger")).isEqualTo(130);
    }

    @Test
    void intAddNum() {assertCompoundInt("+=", "10", 130);}

    @Test
    void intSubNum() {assertCompoundInt("-=", "10", 110);}

    @Test
    void intMultNum() {assertCompoundInt("*=", "10", 1200);}

    @Test
    void intDivNum() {assertCompoundInt("/=", "10", 12);}

    @Test
    void intAddVar() {assertCompoundInt("+=", "myIntValue", 130);}

    @Test
    void intSubVar() {assertCompoundInt("-=", "myIntValue", 110);}

    @Test
    void intMultVar() {assertCompoundInt("*=", "myIntValue", 1200);}

    @Test
    void intDivVar() {assertCompoundInt("/=", "myIntValue", 12);}

    @Test
    void bigDecimalAddNum() {assertCompoundBigDecimal("+=", "10", "130");}

    @Test
    void bigDecimalSubNum() {assertCompoundBigDecimal("-=", "10", "110");}

    @Test
    void bigDecimalMultNum() {assertCompoundBigDecimal("*=", "10", "1200");}

    @Test
    void bigDecimalDivNum() {assertCompoundBigDecimal("/=", "10", "12");}

    @Test
    void bigDecimalAddVar() {assertCompoundBigDecimal("+=", "myBigDecimalValue", "130");}

    @Test
    void bigDecimalSubVar() {assertCompoundBigDecimal("-=", "myBigDecimalValue", "110");}

    @Test
    void bigDecimalMultVar() {assertCompoundBigDecimal("*=", "myBigDecimalValue", "1200");}

    @Test
    void bigDecimalDivVar() {assertCompoundBigDecimal("/=", "myBigDecimalValue", "12");}

    @Test
    void bigDecimalAddNumStrictType() {assertCompoundBigDecimal("+=", "10", "130");}

    @Test
    void bigDecimalAddVarStrictType() {assertCompoundBigDecimal("+=", "myBigDecimalValue", "130");}

    // --- from ArithmeticAdaptedTest ---

    static Map<String, Object> createTestMap() {
        return org.mvel3.test.res.TestFixtures.createTestMap();
    }

    @Test
    void shiftRightAssign() {
        assertThat(executeExpression("var shelfCode = 5; return shelfCode >>= 2;", Collections.emptyMap())).isEqualTo(5 >> 2);
    }

    @Test
    void shiftLeftAssign() {
        assertThat(executeExpression("var binCode = 10; return binCode <<= 2;", Collections.emptyMap())).isEqualTo(10 << 2);
    }

    @Test
    void unsignedShiftRightAssign() {
        assertThat(executeExpression("var zoneCode = -5; return zoneCode >>>= 2;", Collections.emptyMap())).isEqualTo(-5 >>> 2);
    }

    @Test
    void deepAssignmentIncrement() {
        assertThat(executeExpression("foo.countTest += 5; if (foo.countTest == 5) { foo.countTest = 0; return true; } else { foo.countTest = 0; return false; }", createTestMap())).isEqualTo(true);
    }

    @Test
    void operativeAssignMod() {
        assertThat(executeExpression("int stock = 5; stock %= 2; return stock;", Collections.emptyMap())).isEqualTo(1);
    }

    @Test
    void operativeAssignDiv() {
        assertThat(executeExpression("int stock = 10; stock /= 2; return stock;", Collections.emptyMap())).isEqualTo(5);
    }

    @Test
    void operativeAssignShiftLeft() {
        assertThat(executeExpression("int flags = 5; flags <<= 2; return flags;", Collections.emptyMap())).isEqualTo(20);
    }

    @Test
    void operativeAssignShiftRight() {
        assertThat(executeExpression("int flags = 5; flags >>= 2; return flags;", Collections.emptyMap())).isEqualTo(1);
    }

    @Test
    void operativeAssignUnsignedShiftRight() {
        assertThat(executeExpression("int flags = -5; flags >>>= 2; return flags;", Collections.emptyMap())).isEqualTo(-5 >>> 2);
    }

    @Test
    void assignPlus() {
        assertThat(executeExpression("var stock = 5; stock += 4; return stock + 1;", Collections.emptyMap())).isEqualTo(10);
    }

    @Test
    void assignPlusCompound() {
        assertThat(executeExpression("var stock = 5; stock += 4; return stock += 1;", Collections.emptyMap())).isEqualTo(10);
    }

    @Test
    void assignDiv() {
        assertThat(executeExpression("var stock = 20; return (stock /= 10);", Collections.emptyMap())).isEqualTo(2);
    }

    @Test
    void assignMult() {
        assertThat(executeExpression("var stock = 6; stock *= 6; return stock;", Collections.emptyMap())).isEqualTo(36);
    }

    @Test
    void assignSub() {
        assertThat(executeExpression("var stock = 15; stock -= 4; return stock;", Collections.emptyMap())).isEqualTo(11);
    }

    @Test
    void assignSubNeg() {
        assertThat(executeExpression("var stock = 5; return stock =- 100;", Collections.emptyMap())).isEqualTo(-100);
    }


// --- from CoreMiscAdaptedTest ---

    @Test
    void useOfVarKeyword() {
        Evaluator<Map<String, Object>, Void, String> eval = new MVEL().compileMapBlock(
                "var skuCode = \"SKU-12345\"; return skuCode;",
                String.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo("SKU-12345");
    }

    @Test
    void assignExpressionWithParens() {
        Evaluator<Map<String, Object>, Void, Integer> eval = new MVEL().compileMapBlock(
                "var totalItems = (10) + (5); return totalItems;",
                Integer.class, Set.of(), Map.of());
        assertThat(eval.eval(Map.of())).isEqualTo(15);
    }

    @Test
    void duplicateVariableDeclaration() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock(
                "String sku = \"abc\"; Integer sku = new Integer(10); return sku;",
                Object.class, Set.of(), Map.of()))
                .isInstanceOf(Exception.class);
    }

// --- from FailureAdaptedTest ---

    @Test
    void invalidCompoundOperatorThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapBlock("stock = 0; stock =+++ 5;", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void emptyAssignmentThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("item = ", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    @Test
    void undefinedVarsInListLiteralThrows() {
        assertThatThrownBy(() -> new MVEL().compileMapExpression("crate = [1,1,qq,zz]", Object.class, Set.of(), Collections.emptyMap()))
                .isInstanceOf(Exception.class);
    }

    // ++ and -- on a property, a list element or a map entry, where Java has only get and set.

    private static Person employee(int age) {
        Person person = new Person("Ann");
        person.setAge(age);
        return person;
    }

    private static final Map<String, Type<?>> STAFF = Map.of(
            "employee", Type.type(Person.class),
            "stock", Type.type(Map.class, "<String, Integer>"),
            "scores", Type.type(List.class, "<Integer>"));

    private static Map<String, Object> staff() {
        return new HashMap<>(Map.of("employee", employee(41),
                                    "stock", new HashMap<>(Map.of("apples", 3)),
                                    "scores", new ArrayList<>(List.of(7, 8))));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aBirthday_incrementsAProperty(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ employee.age++; employee.age; }", STAFF, vars)).isEqualTo(42);
        assertThat(eval(mode, "{ ++employee.age; employee.age; }", STAFF, vars)).isEqualTo(43);
        assertThat(eval(mode, "{ employee.age--; --employee.age; employee.age; }", STAFF, vars)).isEqualTo(41);
        assertThat(((Person) vars.get("employee")).getAge()).isEqualTo(41);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfAProperty_hasTheOldOrTheNewValue(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ int before = employee.age++; before; }", STAFF, vars)).isEqualTo(41);
        assertThat(eval(mode, "{ int after = ++employee.age; after; }", STAFF, vars)).isEqualTo(43);
        assertThat(eval(mode, "employee.age-- * 100 + employee.age", STAFF, vars)).isEqualTo(4342);
        assertThat(eval(mode, "--employee.age == 41", STAFF, vars)).isEqualTo(true);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfAPropertyInALoop(ExecutionMode mode) {
        assertThat(eval(mode, "{ for (int i = 0; i < 3; i++, employee.age++) { } employee.age; }", STAFF, staff())).isEqualTo(44);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfABigDecimalProperty(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        ((Person) vars.get("employee")).setSalary(new BigDecimal("99.5"));
        assertThat(eval(mode, "{ employee.salary++; employee.salary; }", STAFF, vars)).isEqualTo(new BigDecimal("100.5"));
        assertThat(eval(mode, "{ var before = employee.salary--; before; }", STAFF, vars)).isEqualTo(new BigDecimal("100.5"));
        assertThat(((Person) vars.get("employee")).getSalary()).isEqualTo(new BigDecimal("99.5"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfABigDecimalVariable(ExecutionMode mode) {
        assertThat(eval(mode, "{ var price = 2.5B; price++; ++price; price; }", new HashMap<>())).isEqualTo(new BigDecimal("4.5"));
        assertThat(eval(mode, "{ var price = 2.5B; var before = price++; before; }", new HashMap<>())).isEqualTo(new BigDecimal("2.5"));
        assertThat(eval(mode, "{ var price = 2.5B; var after = --price; after; }", new HashMap<>())).isEqualTo(new BigDecimal("1.5"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfAMapEntryAndAListElement(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ stock[\"apples\"]++; stock[\"apples\"]; }", STAFF, vars)).isEqualTo(4);
        assertThat(eval(mode, "{ int before = stock[\"apples\"]--; before; }", STAFF, vars)).isEqualTo(4);
        assertThat(eval(mode, "{ scores[1]++; ++scores[1]; }", STAFF, vars)).isEqualTo(10);
        assertThat(vars.get("stock")).isEqualTo(Map.of("apples", 3));
        assertThat(vars.get("scores")).isEqualTo(List.of(7, 10));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementReadsWhatItChangesOnlyOnce(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ int i = 0; scores[i++]++; i; }", STAFF, vars)).isEqualTo(1);
        assertThat(vars.get("scores")).isEqualTo(List.of(8, 8));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfAnArrayElement(ExecutionMode mode) {
        assertThat(eval(mode, "{ int[] visits = {1, 2}; visits[1]++; ++visits[1]; visits[1]; }", new HashMap<>())).isEqualTo(4);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void incrementOfAPropertyInsideWith(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        eval(mode, "{ with (employee) { age++; } }", STAFF, vars);
        assertThat(((Person) vars.get("employee")).getAge()).isEqualTo(42);
    }

    // Assigning again to a variable that is already there, however it was declared.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void theSecondOfTwoDeclaredVariables_isAssigned(ExecutionMode mode) {
        assertThat(eval(mode, "{ int width = 1, height = 2; height = 5; width + height; }")).isEqualTo(6);
        assertThat(eval(mode, "{ char next, last = '?'; last = 'x'; next = last; next; }")).isEqualTo('x');
    }

    // An assignment has a value: the one that was assigned.

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aLastAssignment_isTheResult(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ employee.age = 50; }", STAFF, vars)).isEqualTo(50);
        assertThat(eval(mode, "{ employee.age += 5; }", STAFF, vars)).isEqualTo(55);
        assertThat(eval(mode, "{ employee.name = \"Zoe\"; }", STAFF, vars)).isEqualTo("Zoe");
        assertThat(eval(mode, "{ scores[1] = 5; }", STAFF, vars)).isEqualTo(5);
        assertThat(eval(mode, "{ scores[1] += 5; }", STAFF, vars)).isEqualTo(10);
        assertThat(eval(mode, "{ stock[\"apples\"] = 9; }", STAFF, vars)).isEqualTo(9);
        assertThat(eval(mode, "{ stock[\"pears\"] = 1; }", STAFF, vars)).isEqualTo(1);
        assertThat(vars.get("scores")).isEqualTo(List.of(7, 10));
        assertThat(vars.get("stock")).isEqualTo(Map.of("apples", 9, "pears", 1));
        assertThat(((Person) vars.get("employee")).getAge()).isEqualTo(55);
        assertThat(((Person) vars.get("employee")).getName()).isEqualTo("Zoe");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anAssignmentIsAnExpression(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "employee.age = 50", STAFF, vars)).isEqualTo(50);
        assertThat(eval(mode, "(employee.age = 50) + 1", STAFF, vars)).isEqualTo(51);
        assertThat(eval(mode, "{ var age = employee.age = 60; age; }", STAFF, vars)).isEqualTo(60);
        assertThat(eval(mode, "{ var last = scores[1] = 5; last; }", STAFF, vars)).isEqualTo(5);
        assertThat(eval(mode, "{ scores[0] = scores[1] = 3; scores; }", STAFF, vars)).isEqualTo(List.of(3, 3));
        assertThat(eval(mode, "{ if ((employee.age += 5) > 64) { return \"retired\"; } return \"working\"; }", STAFF, vars))
                .isEqualTo("retired");
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anAssignmentHasTheTypeOfItsTarget(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ employee.salary = 5; }", STAFF, vars)).isEqualTo(new BigDecimal("5"));
        assertThat(eval(mode, "{ employee.salary += 0.5; }", STAFF, vars)).isEqualTo(new BigDecimal("5.5"));
        assertThat(eval(mode, "{ var raise = employee.salary = 7; raise; }", STAFF, vars)).isEqualTo(new BigDecimal("7"));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void aCompoundAssignment_evaluatesItsTargetOnce(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ int i = 0; scores[i++] += 5; i; }", STAFF, vars)).isEqualTo(1);
        assertThat(vars.get("scores")).isEqualTo(List.of(12, 8));
        assertThat(eval(mode, "{ int i = 0; int bonus = 1; bonus++; scores[i++] *= bonus; i; }", STAFF, vars)).isEqualTo(1);
        assertThat(vars.get("scores")).isEqualTo(List.of(24, 8));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anEntryOfAMap_isAssignedAsAProperty(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        assertThat(eval(mode, "{ stock.pears = 9; stock.pears; }", STAFF, vars)).isEqualTo(9);
        assertThat(eval(mode, "{ stock.pears += 2; stock.pears; }", STAFF, vars)).isEqualTo(11);
        assertThat(eval(mode, "{ stock.apples++; stock.apples; }", STAFF, vars)).isEqualTo(4);
        assertThat(eval(mode, "{ stock.size = 7; stock.size; }", STAFF, vars)).isEqualTo(7);
        assertThat(vars.get("stock")).isEqualTo(Map.of("apples", 4, "pears", 11, "size", 7));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anAssignmentInALambda(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        Map<String, Type<?>> types = new HashMap<>(STAFF);
        types.put("team", Type.type(List.class, "<" + Person.class.getCanonicalName() + ">"));
        vars.put("team", List.of(employee(20), employee(30)));
        assertThat(eval(mode, "{ team.forEach(p -> p.age = 40); team[1].age; }", types, vars)).isEqualTo(40);
        assertThat(eval(mode, "team.stream().map(p -> p.age = 25).toList()", types, vars)).isEqualTo(List.of(25, 25));
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anErrorInASetter_isReported(ExecutionMode mode) {
        Map<String, Object> vars = new HashMap<>(Map.of("account", new Account()));
        Map<String, Type<?>> types = Map.of("account", Type.type(Account.class));
        assertThatThrownBy(() -> eval(mode, "{ account.limit = -5; }", types, vars))
                .hasStackTraceContaining("a limit cannot be negative");
        assertThat(eval(mode, "{ account.limit = 5; account.limit; }", types, vars)).isEqualTo(5);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anIndex_canBeAnyExpression(ExecutionMode mode) {
        assertThat(eval(mode, "scores[employee.age - 41]", STAFF, staff())).isEqualTo(7);
        assertThat(eval(mode, "{ scores[employee.age - 41] = 5; scores[0]; }", STAFF, staff())).isEqualTo(5);
        assertThat(eval(mode, "{ scores[employee.age - 41]++; scores[0]; }", STAFF, staff())).isEqualTo(8);
        assertThat(eval(mode, "{ scores[^1] = 5; scores[scores.size() - 1]; }", STAFF, staff())).isEqualTo(5);
        assertThat(eval(mode, "{ int[] marks = {1, 2}; marks[^1] = 5; marks[$ - 2] = 4; marks[0] + marks[1]; }")).isEqualTo(9);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anAssignmentInAnAnonymousClass(ExecutionMode mode) {
        Map<String, Object> vars = staff();
        eval(mode, "{ Runnable birthday = new Runnable() { public void run() { employee.age = 50; } }; birthday.run(); }", STAFF, vars);
        assertThat(((Person) vars.get("employee")).getAge()).isEqualTo(50);
    }

    /** An input changes as soon as it is incremented, and so does what was passed in for it. */
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void anIncrementedInputChangesAtOnce(ExecutionMode mode) {
        assertThat(eval(mode, "{ int first = ticket++; int second = ticket++; first * 1000 + second; }", vars("ticket", 7))).isEqualTo(7008);
        assertThat(eval(mode, "Math.max(ticket++, ticket++)", vars("ticket", 7))).isEqualTo(8);
        assertThat(eval(mode, "ticket-- * 10 + ticket", vars("ticket", 7))).isEqualTo(76);

        Map<String, Object> vars = vars("ticket", 7);
        eval(mode, "{ for (; ticket < 10; ticket++) { } }", vars);
        assertThat(vars.get("ticket")).isEqualTo(10);

        vars = vars("ticket", 7);
        assertThat(eval(mode, "{ int waiting = 0; while (ticket++ < 10) { waiting++; } waiting; }", vars)).isEqualTo(3);
        assertThat(vars.get("ticket")).isEqualTo(11);
    }

    private static Map<String, Object> vars(String name, Object value) {
        return new HashMap<>(Map.of(name, value));
    }

    @ParameterizedTest
    @EnumSource(org.mvel3.Mode.class)
    void anIncrementedInputFromAListChangesAtOnce(org.mvel3.Mode mode) {
        List<Object> values = new ArrayList<>(List.of(7, 2.5));
        var next = MVEL.<Object>list(org.mvel3.transpiler.context.Declaration.of("ticket", int.class),
                                     org.mvel3.transpiler.context.Declaration.of("price", double.class))
                       .out(Object.class).block("price++; return ticket++ * 10 + ticket++ + price-- + price;").compile(mode);
        assertThat(next.eval(values)).isEqualTo(84.0);
        assertThat(values).containsExactly(9, 2.5);
    }

    /** As in Java: first the place that is assigned, then the value. */
    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void thePlaceIsEvaluatedBeforeTheValue(ExecutionMode mode) {
        assertThat(eval(mode, "{ int[] shelf = {1, 2, 3}; int at = 0; shelf[at++] = shelf[at] + 10; shelf[0]; }", new HashMap<>())).isEqualTo(12);
        assertThat(eval(mode, "{ int[] shelf = {1, 2, 3}; int at = 0; shelf[at] = at = 2; shelf[0] * 10 + shelf[2]; }", new HashMap<>())).isEqualTo(23);
        assertThat(eval(mode, "{ int stock = 1; stock += stock++ * 2 + stock; stock; }", new HashMap<>())).isEqualTo(5);
        assertThat(eval(mode, "{ int[] shelf = {1, 2, 3}; shelf[0] += shelf[0] = 7; shelf[0]; }", new HashMap<>())).isEqualTo(8);
    }
}
