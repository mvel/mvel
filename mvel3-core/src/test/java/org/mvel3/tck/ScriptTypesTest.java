package org.mvel3.tck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.MVEL;
import org.mvel3.Mode;
import org.mvel3.transpiler.context.Declaration;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Enums, interfaces, and types inside a class, that a script declares, in both modes. They work as in Java: an enum has
 * <code>values()</code> and <code>ordinal()</code>, a lambda implements an interface with one method, and an inner class
 * uses the fields of the object around it. {@link ScriptClassTest} shows classes and records.
 */
public class ScriptTypesTest {

    private static Object eval(Mode mode, String script) {
        Map<String, Object> values = new HashMap<>();
        values.put("weight", 12);
        return MVEL.<Object>map(Declaration.of("weight", int.class)).out(Object.class).block(script)
                   .imports(Set.of("java.util.*", "java.util.function.*", "java.util.stream.*"))
                   .compile(mode).eval(values);
    }

    private static void refused(Mode mode, String script, String... messages) {
        assertThatThrownBy(() -> eval(mode, script)).as("%s: %s", mode, script)
                .satisfies(e -> assertThat(messages).anySatisfy(message -> assertThat(allMessages(e)).contains(message)));
    }

    private static String allMessages(Throwable e) {
        return e == null ? "" : e.getMessage() + "\n" + allMessages(e.getCause());
    }

    // ---- enums

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anEnumHasTheMethodsOfAnyEnum(Mode mode) {
        assertThat(eval(mode, """
                enum Priority { LOW, HIGH }
                return List.of(Priority.HIGH.ordinal(), Priority.LOW.name(), Priority.values().length,
                               Priority.valueOf("HIGH") == Priority.HIGH, Priority.LOW.compareTo(Priority.HIGH), "" + Priority.LOW);
                """)).isEqualTo(List.of(1, "LOW", 2, true, -1, "LOW"));
        refused(mode, "enum Priority { LOW, HIGH } return Priority.valueOf(\"URGENT\");", "No enum constant");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anEnumWithFieldsConstructorsAndMethods(Mode mode) {
        assertThat(eval(mode, """
                enum Parcel {
                    LETTER(1), BOX(20);
                    private final int limit;
                    Parcel(int limit) { this.limit = limit; }
                    static Parcel of(int weight) {
                        for (Parcel parcel : values()) { if (weight <= parcel.limit) { return parcel; } }
                        return null;
                    }
                }
                return Parcel.of(weight).name() + Parcel.of(1).limit;
                """)).isEqualTo("BOX1");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aConstantOfAnEnumCanHaveItsOwnMethods(Mode mode) {
        assertThat(eval(mode, """
                enum Discount {
                    NONE { int apply(int price) { return price; } },
                    HALF { int apply(int price) { return price / 2; } };
                    abstract int apply(int price);
                }
                return Discount.NONE.apply(10) + Discount.HALF.apply(10);
                """)).isEqualTo(15);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anEnumInASwitchAndInCollections(Mode mode) {
        assertThat(eval(mode, """
                enum Light { RED, AMBER, GREEN }
                String advice = switch (Light.AMBER) { case RED -> "stop"; case AMBER -> "slow"; case GREEN -> "go"; };
                Map<Light, Integer> seconds = new EnumMap<>(Light.class);
                seconds.put(Light.GREEN, 30);
                seconds.put(Light.RED, 20);
                return advice + seconds + Stream.of(Light.values()).filter(light -> light != Light.RED).toList();
                """)).isEqualTo("slow{RED=20, GREEN=30}[AMBER, GREEN]");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anEnumIsRefusedWhereJavaRefusesIt(Mode mode) {
        refused(mode, "enum Light { RED, RED } return 1;", "RED is already defined", "two fields RED");
        refused(mode, "enum Light { RED } return new Light();", "may not be instantiated", "it is an enum", "not assignable to integer");
        refused(mode, "enum Light { RED } class Lamp extends Light { } return 1;", "cannot inherit", "cannot be extended", "local enum");
        refused(mode, "enum Light { RED } Light.RED = null; return 1;", "final variable RED", "cannot assign to Light.RED");
        refused(mode, "enum Light { RED } return Light.RED == 1;", "Incomparable types", "local enum");
        refused(mode, "int seconds = 9; enum Light { RED; int time() { return seconds; } } return 1;", "static context", "variable of the method around an enum");
    }

    // ---- interfaces

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aClassAndALambdaImplementAnInterfaceOfTheScript(Mode mode) {
        assertThat(eval(mode, """
                interface Tax { double of(double price); }
                class Vat implements Tax { public double of(double price) { return price * 0.2; } }
                Tax vat = new Vat();
                Tax flat = price -> 3.0;
                Tax none = new Tax() { public double of(double price) { return 0; } };
                return vat.of(100) + flat.of(100) + none.of(100);
                """)).isEqualTo(23.0);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anInterfaceWithConstantsAndDefaultPrivateAndStaticMethods(Mode mode) {
        assertThat(eval(mode, """
                interface Greeter {
                    String END = "!";
                    String name();
                    default String greet() { return hello() + name() + END; }
                    private String hello() { return "Hello "; }
                    static Greeter of(String name) { return () -> name; }
                }
                record Guest(String name) implements Greeter { }
                return Greeter.of("Ann").greet() + new Guest("Bob").greet() + Greeter.END;
                """)).isEqualTo("Hello Ann!Hello Bob!!");
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anInterfaceWithATypeParameterAndOneThatExtendsIt(Mode mode) {
        assertThat(eval(mode, """
                interface Rule<T> { boolean allows(T value); default Rule<T> not() { return value -> !allows(value); } }
                interface WeightRule extends Rule<Integer> { }
                WeightRule light = kilos -> kilos < 10;
                return List.of(light.allows(weight), light.not().allows(weight));
                """)).isEqualTo(List.of(false, true));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anInterfaceIsRefusedWhereJavaRefusesIt(Mode mode) {
        refused(mode, "interface Tax { int of(int price); } class Vat implements Tax { } return new Vat();", "does not override", "does not implement", "does not have");
        refused(mode, "interface Tax { int of(int price); } return new Tax();", "cannot be instantiated", "it is an interface", "creation of an abstract");
        refused(mode, "interface Tax { } class Vat extends Tax { } return 1;", "no interface expected", "is an interface", "breaks a rule", "superclass");
        refused(mode, "class Tax { } class Vat implements Tax { } return 1;", "interface expected", "is not an interface", "breaks a rule");
        refused(mode, "interface Tax { int RATE = 20; } Tax.RATE = 5; return 1;", "final variable RATE", "Illegal field modifiers", "final field");
    }

    // ---- types inside a class

    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticTypesInsideAClass(Mode mode) {
        assertThat(eval(mode, """
                class Order {
                    enum State { OPEN, PAID }
                    record Line(String product, int price) { }
                    interface Check { boolean test(Order order); }
                    static class Builder {
                        private final Order order = null;
                        int count;
                        Builder add() { count++; return this; }
                    }
                    State state = State.OPEN;
                    List<Line> lines = List.of(new Line("tea", 4), new Line("cup", 6));
                    int total() { return lines.stream().mapToInt(line -> line.price()).sum(); }
                }
                Order.Check isOpen = order -> order.state == Order.State.OPEN;
                Order.Line first = new Order().lines.get(0);
                return List.of(new Order().total(), isOpen.test(new Order()), first.product(), new Order.Builder().add().add().count);
                """)).isEqualTo(List.of(10, true, "tea", 2));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anInnerClassUsesTheObjectAroundIt(Mode mode) {
        assertThat(eval(mode, """
                class Account {
                    int balance = 100;
                    class Card {
                        int limit = balance / 2;
                        void pay(int amount) { balance -= amount; }
                        Account account() { return Account.this; }
                    }
                    Card card() { return new Card(); }
                }
                Account account = new Account();
                Account.Card card = account.card();
                card.pay(30);
                account.new Card().pay(5);
                return List.of(account.balance, card.limit, card.account() == account);
                """)).isEqualTo(List.of(65, 50, true));
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void anInnerClassForTheNodesOfATree(Mode mode) {
        assertThat(eval(mode, """
                class Tree {
                    private Node root;
                    private class Node { int value; Node next = root; Node(int value) { this.value = value; } }
                    void add(int value) { root = new Node(value); }
                    int sum() { int sum = 0; for (Node node = root; node != null; node = node.next) { sum += node.value; } return sum; }
                }
                Tree tree = new Tree();
                tree.add(3);
                tree.add(4);
                return tree.sum();
                """)).isEqualTo(7);
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void aTypeInsideAClassIsRefusedWhereJavaRefusesIt(Mode mode) {
        refused(mode, "class Order { static class Line { } } return new Order.Item();", "class Item", "class Order.Item", "unresolved");
        refused(mode, "class Order { class Line { } } return new Order.Line();", "enclosing instance", "An object of Order is needed", "from a static context");
        refused(mode, "class Order { int id; static class Line { int order() { return id; } } } return 1;", "static context");
        if (mode != Mode.BYTECODE) {
            refused(mode, "sealed interface Shape permits Circle { } record Circle(int radius) implements Shape { } return 1;", "sealed");
        }
    }

    @ParameterizedTest
    @EnumSource(Mode.class)
    void staticCodeOfATypeRunsWhenTheTypeIsFirstUsed(Mode mode) {
        assertThat(eval(mode, """
                class Log { static StringBuilder text = new StringBuilder(); }
                class Rates { static int vat = 20; static { Log.text.append("loaded "); } }
                Log.text.append("start ");
                int vat = Rates.vat;
                return Log.text.append(vat).toString();
                """)).isEqualTo("start loaded 20");
    }
}
