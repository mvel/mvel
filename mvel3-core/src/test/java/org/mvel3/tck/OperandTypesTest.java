package org.mvel3.tck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.Type;
import org.mvel3.transpiler.context.Declaration;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Which types an operator takes, with the stock of a shop. What makes no sense, such as a text compared with a date, is
 * refused before the script runs, as in Java. What MVEL allows beyond Java is that texts and numbers can be compared,
 * and that dates and other values with an order can.
 */
public class OperandTypesTest {

    public static class Product {
        public String  name       = "Lamp";
        public String  shelf;
        public int     stock      = 3;
        public Boolean isReserved = null;
        public Boolean isOnSale   = true;
    }

    private static Object eval(Mode mode, String script) {
        Map<String, Object> values = new HashMap<>();
        values.put("product", new Product());
        values.put("delivery", LocalDate.of(2026, 5, 1));
        values.put("counts", new ArrayList<>(List.of(3, 1, 2)));
        values.put("names", new ArrayList<>(List.of("Lamp", "Desk")));
        return MVEL.<Object>map(Declaration.of("product", Product.class), Declaration.of("delivery", LocalDate.class),
                                Declaration.of("counts", Type.type(List.class, "<Integer>")),
                                Declaration.of("names", Type.type(List.class, "<String>"))).out(Object.class)
                   .block(script).imports(Set.of("java.util.*", "java.util.stream.*", "java.time.LocalDate", "java.time.DayOfWeek")).compile(mode).eval(values);
    }

    private static void check(Mode mode, String script, Object expected) {
        assertThat(eval(mode, script)).as("%s: %s", mode, script).isEqualTo(expected);
    }

    private static void refused(Mode mode, String script, String... messages) {
        assertThatThrownBy(() -> eval(mode, script)).as("%s: %s", mode, script)
                                                    .satisfies(e -> assertThat(messages).anySatisfy(message -> assertThat(allMessages(e)).contains(message)));
    }

    private static String allMessages(Throwable e) {
        return e == null ? "" : e.getMessage() + "\n" + allMessages(e.getCause());
    }


    // ---- Types that do not match

    @ParameterizedTest
    @EnumSource(Mode.class)
    void valuesThatAreNeverTheSame_areNotCompared(Mode mode) {
        refused(mode, "return product.isOnSale == product.stock;", "Incomparable types: Boolean and int");
        refused(mode, "return product.name == delivery;", "Incomparable types: String and LocalDate");
        refused(mode, "return product != delivery;", "Incomparable types: Product and LocalDate");
        refused(mode, "return names.get(0) == true;", "Incomparable types: String and boolean");
        refused(mode, "return names.stream().filter(name -> name == delivery).count();", "Incomparable types: String and LocalDate");
        refused(mode, "return product.stock == null;", "Incomparable types: int and null");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anOperandThatIsNull_changesNothing(Mode mode) {
        refused(mode, "Boolean isSold = null; Integer sold = null; return isSold == sold;", "Incomparable types: Boolean and Integer");
        refused(mode, "return \"x\" >= product.isReserved;", "Bad operand types for >=: String and Boolean");
        refused(mode, "Boolean isSold = null; return isSold + 1;", "Bad operand types for +: Boolean and int");
        check(mode, "return product.shelf == null;", true);
        check(mode, "return product.shelf == \"A1\";", false);
        check(mode, "Integer sold = null; return sold == 5;", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void onlyValuesWithAnOrder_areOrdered(Mode mode) {
        refused(mode, "return product.isOnSale < true;", "Bad operand types for <: Boolean and boolean");
        refused(mode, "return names > product.stock;", "Bad operand types for >: List and int");
        check(mode, "return delivery > LocalDate.of(2026, 4, 30);", true);
        check(mode, "return product.name < \"Mirror\";", true);
        refused(mode, "return \"10\" > product.stock;", "Bad operand types for >: String and int");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void onlyNumbers_areCalculatedWith(Mode mode) {
        refused(mode, "Double weight = 2.5; weight <<= \"2\"; return weight;", "Bad operand types for <<: Double and String");
        refused(mode, "return product.isOnSale * 2;", "Bad operand types for *: Boolean and int");
        refused(mode, "return delivery - 1;", "Bad operand types for -: LocalDate and int");
        refused(mode, "return 2 ** true;", "Bad operand types for **: int and boolean");
        refused(mode, "return -product.name;", "operand type", "not a number");
        refused(mode, "product.isOnSale += 1; return product;", "Bad operand types for +: Boolean and int");
        check(mode, "return product.name + delivery;", "Lamp2026-05-01"); // a text takes anything
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void onlyABoolean_isACondition(Mode mode) {
        refused(mode, "return product.isOnSale && product.stock;", "Bad operand types for &&: Boolean and int");
        refused(mode, "return !product.stock;", "operand type", "conversion");
        refused(mode, "if (product.stock) { return 1; } return 2;", "int cannot be converted to boolean", "conversion");
        refused(mode, "while (product.name) { return 1; } return 2;", "String cannot be converted to boolean", "conversion");
        refused(mode, "return product.stock ? 1 : 2;", "int cannot be converted to boolean", "conversion");
        check(mode, "return product.isOnSale && product.stock > 0;", true);
    }

    /** Neither true nor false: as in Java it is not taken for false. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void aBooleanThatIsNull_isNoCondition(Mode mode) {
        assertThatThrownBy(() -> eval(mode, "if (product.isReserved) { return 1; } return 2;")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> eval(mode, "return product.isReserved && true;")).satisfies(
                e -> assertThat(e instanceof NullPointerException ? e : e.getCause()).isInstanceOf(NullPointerException.class));
        check(mode, "return product.isReserved == true;", false);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aTextThatIsNull_isAddedAsNull(Mode mode) {
        check(mode, "return product.shelf + 1;", "null1");
        check(mode, "String row = null; String place = null; return row + place;", "nullnull");
        check(mode, "String row = null; row += null; return row;", "nullnull");
        check(mode, "Object row = null; row += product.shelf; return row;", "nullnull");
    }

    /** Every operator with every pair of types, each with a value and with null. */
    @ParameterizedTest
    @ValueSource(strings = {"==", "<", "+", "-", "&", "<<", "&&"})
    void bothModesAgreeOnEveryPairOfTypes(String operator) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("int", "7");
        values.put("Integer", "7");
        values.put("double", "1.5");
        values.put("char", "'a'");
        values.put("BigDecimal", "2B");
        values.put("boolean", "true");
        values.put("Boolean", "true");
        values.put("String", "\"5\"");
        values.put("Object", "\"5\"");
        values.put("Date", "new Date(5)");
        values.put("List", "[1]");
        List<String> differences = new ArrayList<>();
        values.forEach((left, leftValue) -> values.forEach((right, rightValue) -> {
            for (String a : left.matches("[a-z].*") ? List.of(leftValue) : List.of(leftValue, "null")) {
                String script   = left + " a = " + a + "; " + right + " b = " + rightValue + "; return a " + operator + " b;";
                String compiled = outcome(Mode.COMPILED, script);
                String other    = outcome(Mode.INTERPRETED, script);
                if (!compiled.equals(other)) {differences.add(script + " compiled: " + compiled + ", interpreted: " + other);}
            }
        }));
        assertThat(differences).isEmpty();
    }

    private static String outcome(Mode mode, String script) {
        try {
            Object result = MVEL.<Object>map(Declaration.of("unused", int.class)).out(Object.class).block(script)
                                .imports(Set.of("java.util.*", "java.math.BigDecimal")).compile(mode).eval(new HashMap<>(Map.of("unused", 1)));
            return result + (result == null ? "" : " " + result.getClass().getSimpleName());
        } catch (Exception e) {
            return "refused or failed";
        }
    }

    // ---- A List without a type

    @ParameterizedTest
    @EnumSource(Mode.class)
    void elementsOfAListWithoutAType_areCalculatedWith(Mode mode) {
        check(mode, "List sold = counts; return sold.get(0) + 1;", 4);
        check(mode, "List sold = counts; return sold[0] * 2.5;", 7.5);
        check(mode, "List sold = names; return sold.get(0) + 1;", "Lamp1");
        check(mode, "List sold = counts; int sum = 0; for (var count : sold) { sum += count; } return sum;", 6);
        check(mode, "List sold = counts; int next = sold.get(0) + 1; return next;", 4);
        check(mode, "List sold = counts; return sold.stream().map(count -> count + 1).toList();", List.of(4, 2, 3));
        check(mode, "List sold = counts; sold[0] += 10; sold[1]++; return sold;", List.of(13, 2, 2));
        check(mode, "Map sold = [\"Lamp\" : 3]; return sold.get(\"Lamp\") - 1;", 2);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void elementsOfAListWithoutAType_failWhenTheyAreNoNumbers(Mode mode) {
        assertThatThrownBy(() -> eval(mode, "List sold = [delivery]; return sold.get(0) * 2;")).isInstanceOf(RuntimeException.class);
    }

    /** Someone who writes Object says that it can be anything. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void anObject_isNotCalculatedWith(Mode mode) {
        refused(mode, "Object count = 1; return count + 1;", "Bad operand types for +: Object and int");
        check(mode, "Object count = 1; return count == 1;", true);
    }

    /** <code>|</code> makes a set of the constants of an enum, and only of those. */
    @ParameterizedTest
    @EnumSource(Mode.class)
    void constantsOfAnEnum_areCombinedToASet(Mode mode) {
        check(mode, "return DayOfWeek.MONDAY | DayOfWeek.FRIDAY | DayOfWeek.SUNDAY;", EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY));
        refused(mode, "DayOfWeek day = DayOfWeek.MONDAY; day |= DayOfWeek.FRIDAY; return day;", "Bad operand types for |: DayOfWeek and DayOfWeek");
        refused(mode, "return DayOfWeek.MONDAY | 1;", "Bad operand types for |: DayOfWeek and int");
    }

    // ---- A list of different numbers

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aListOfDifferentNumbers_isAListOfNumbers(Mode mode) {
        check(mode, "return [1, 2.5].stream().map(price -> price.intValue()).toList();", List.of(1, 2));
        check(mode, "return [1, 2.5].stream().map(price -> price * 2).toList();", List.of(2, 5.0));
        check(mode, "return [1, 2.5].stream().mapToDouble(price -> price.doubleValue()).sum();", 3.5);
        check(mode, "return [1, 2L, 3B].stream().map(price -> price.longValue()).toList();", List.of(1L, 2L, 3L));
        check(mode, "return [1, \"two\"].stream().map(value -> value.toString()).toList();", List.of("1", "two"));
    }

    @Test
    void theMessageSaysWhere() {
        assertThatThrownBy(() -> eval(Mode.COMPILED, "int a = 1;\nreturn a == product;")).hasMessageContaining("line 2, column 8");
        assertThatThrownBy(() -> eval(Mode.INTERPRETED, "int a = 1;\nreturn a == product;")).hasMessageContaining("line 2, column 8");
    }
}
