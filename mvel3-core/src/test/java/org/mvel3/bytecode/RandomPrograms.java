/*
 * Copyright 2026 Red Hat, Inc. and/or its affiliates.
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

package org.mvel3.bytecode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Makes up programs for a {@link DepotRun}. They make no sense, but they mix number types, boxing, evaluation
 * order, jumps out of {@code finally}, switches and resources in ways nobody would think of writing down.
 *
 * <p>The same seed gives the same program. Most are valid Java, and all of them end: a loop counts with a
 * variable that the rest of the program does not know about.
 */
final class RandomPrograms {

    private static final String[] NUMBERS = {"int", "long", "double", "float", "short", "byte", "char", "Integer", "Long", "Character", "Double", "Short", "Byte"};
    private static final String[] TYPES = {"int", "int", "int", "long", "double", "float", "short", "byte", "char", "boolean", "boolean",
                                           "String", "String", "Integer", "Long", "Character", "Double", "Object", "Boolean", "Short"};
    private static final String[] SMALL = {"int", "short", "byte", "char", "Integer"};

    private static final Map<String, String[]> LITERALS = Map.ofEntries(
            Map.entry("int", new String[] {"0", "1", "2", "7", "-1", "31", "33", "127", "128", "255", "-128", "32768", "65535", "Integer.MAX_VALUE", "Integer.MIN_VALUE", "1_000"}),
            Map.entry("long", new String[] {"0L", "1L", "-1L", "63L", "4294967296L", "Long.MIN_VALUE", "0xFFL"}),
            Map.entry("double", new String[] {"0.0", "-0.0", "2.5", "1e10", "-1e300", "Double.NaN", "3.99", "0.1"}),
            Map.entry("float", new String[] {"0f", "2.5f", "-0f", "1e20f", "0.1f"}),
            Map.entry("short", new String[] {"(short) 5", "(short) 70000", "(short) -1"}),
            Map.entry("byte", new String[] {"(byte) 5", "(byte) 200", "(byte) -1"}),
            Map.entry("char", new String[] {"'a'", "'z'", "'0'", "(char) 98"}),
            Map.entry("boolean", new String[] {"true", "false"}),
            Map.entry("String", new String[] {"\"\"", "\"a\"", "\"Aa\"", "\"BB\"", "\"xyz\"", "sku", "depot.name"}),
            Map.entry("Integer", new String[] {"Integer.valueOf(5)", "Integer.valueOf(1000)", "picked.get(0)", "depot.staff"}),
            Map.entry("Long", new String[] {"Long.valueOf(5L)", "weight"}),
            Map.entry("Character", new String[] {"Character.valueOf('q')"}),
            Map.entry("Double", new String[] {"Double.valueOf(1.5)"}),
            Map.entry("Boolean", new String[] {"Boolean.TRUE", "Boolean.valueOf(\"x\")"}),
            Map.entry("Short", new String[] {"Short.valueOf((short) 3)"}),
            Map.entry("Byte", new String[] {"Byte.valueOf((byte) 3)"}),
            Map.entry("Object", new String[] {"depot.name", "\"o\"", "5", "'c'", "2.5", "skus.size()"}));

    private final Random random;
    /** The variables that can be used here, with their types; the innermost block first. */
    private final Deque<Map<String, String>> scopes = new ArrayDeque<>();
    private final Deque<String> labels = new ArrayDeque<>();
    private int names;
    private int loops;
    private int switches;
    /** What the switch expression around this has to yield, or null outside of one. */
    private String yields;
    /** How many more statements may hold others. */
    private int budget = 5;

    private RandomPrograms(long seed) {
        random = new Random(seed);
    }

    static String program(long seed) {
        return new RandomPrograms(seed).program();
    }

    private String program() {
        scopes.push(new LinkedHashMap<>(Map.of("onHand", "int")));
        scopes.peek().put("price", "double");
        scopes.peek().put("sku", "String");
        StringBuilder text = new StringBuilder();
        for (int i = 1 + random.nextInt(3); i > 0; i--) {
            text.append(statement(2));
        }
        text.append("return \"\"");
        scopes.peek().forEach((name, type) -> text.append(type.endsWith("[]") ? "" : " + \"|\" + " + name));
        return text.append(";").toString();
    }

    // ------------------------------------------------------------------------------------ statements

    private String block(int depth) {
        scopes.push(new LinkedHashMap<>());
        StringBuilder text = new StringBuilder("{ ");
        for (int i = 1 + random.nextInt(3); i > 0; i--) {
            text.append(statement(depth));
        }
        if (chance(10)) {
            text.append(jump());
        }
        scopes.pop();
        return text.append("} ").toString();
    }

    private String jump() {
        if (!labels.isEmpty() && chance(30)) {
            return "break " + labels.peek() + "; ";
        }
        if (loops > 0 && chance(70)) {
            return oneOf("break; ", "continue; ");
        }
        if (switches > 0 && chance(50)) {
            return "break; ";
        }
        String type = yields;
        return chance(70) ? (type != null ? "yield " + value(type, 1) : "return " + value(oneOf(TYPES), 1)) + "; " : "throw new IllegalStateException(" + value("String", 1) + "); ";
    }

    private String statement(int depth) {
        if (depth <= 0 || budget-- <= 0 || chance(45)) {
            return simpleStatement();
        }
        int inner = depth - 1;
        switch (random.nextInt(9)) {
            case 0:
            case 1:
                return "if (" + value("boolean", 2) + ") " + block(inner) + (chance(50) ? "else " + block(inner) : "");
            case 2:
                return countedLoop(inner);
            case 3: {
                String count = "l" + names++;
                String body = loopBody(inner);
                return "int " + count + " = 0; " + (chance(50) ? "while (" + count + "++ < 3) " + body : "do " + body + "while (" + count + "++ < 2); ");
            }
            case 4: {
                String type = oneOf("String", "int");
                String each = "v" + names++;
                scopes.push(new LinkedHashMap<>(Map.of(each, type)));
                String body = loopBody(inner);
                scopes.pop();
                return "for (" + type + " " + each + " : " + (type.equals("String") ? "skus" : oneOf("picked", "new int[] {1, 2}")) + ") " + body;
            }
            case 5:
                return switchStatement(inner);
            case 6:
                return tryStatement(inner);
            case 7: {
                String door = "d" + names++;
                return "try (Door " + door + " = new Door(\"" + oneOf("a", "b", "bad") + door + "\")) " + block(inner)
                       + (chance(40) ? "catch (RuntimeException x" + names + ") { Depot.book(x" + names++ + ".getMessage(), 0); } " : "");
            }
            default:
                return chance(50) ? "synchronized (depot) " + block(inner) : block(inner);
        }
    }

    private String countedLoop(int depth) {
        String count = "l" + names++;
        boolean labelled = chance(30);
        if (labelled) {
            labels.push("L" + count);
        }
        String loop = "for (int " + count + " = 0; " + count + " < 3; " + count + "++) " + loopBody(depth);
        return labelled ? labels.pop() + ": " + loop : loop;
    }

    private String loopBody(int depth) {
        int around = switches;
        switches = 0;
        loops++;
        String body = block(depth);
        loops--;
        switches = around;
        return body;
    }

    private String switchStatement(int depth) {
        boolean onText = chance(40);
        List<String> cases = new ArrayList<>(onText ? List.of("\"a\"", "\"Aa\"", "\"BB\"", "\"str\"", "\"\"") : List.of("0", "1", "5", "97", "100", "3"));
        Collections.shuffle(cases, random);
        StringBuilder text = new StringBuilder("switch (" + (onText ? value("String", 2) : value(oneOf("int", "char", "byte", "Integer"), 2)) + ") { ");
        switches++;
        int count = 1 + random.nextInt(4);
        int defaultAt = chance(60) ? random.nextInt(count) : -1;
        for (int i = 0; i < count; i++) {
            if (i == defaultAt) {
                text.append("default: ").append(block(depth)).append(chance(60) ? "break; " : "");
            }
            text.append("case ").append(cases.get(i)).append(": ").append(block(depth)).append(chance(60) ? "break; " : "");
        }
        switches--;
        return text.append("} ").toString();
    }

    /** Nothing in it can jump out of it, so that a loop or label around it does not count. */
    private String switchExpression(String type, int depth) {
        String selector = value(oneOf("int", "char", "Integer"), depth);
        int aroundLoops = loops;
        int aroundSwitches = switches;
        String aroundYields = yields;
        List<String> aroundLabels = new ArrayList<>(labels);
        loops = 0;
        switches = 0;
        yields = type;
        labels.clear();
        List<String> cases = new ArrayList<>(List.of("0", "1", "5", "97", "3"));
        Collections.shuffle(cases, random);
        StringBuilder text = new StringBuilder("switch (" + selector + ") { ");
        text.append("case ").append(cases.get(0)).append(", ").append(cases.get(1)).append(" -> ").append(value(type, depth)).append("; ");
        if (chance(50)) {
            scopes.push(new LinkedHashMap<>());
            text.append("case ").append(cases.get(2)).append(" -> { ").append(statement(1)).append("yield ").append(value(type, depth)).append("; } ");
            scopes.pop();
        }
        text.append("default -> ").append(chance(10) ? "throw new IllegalStateException(\"none\")" : value(type, depth)).append("; }");
        loops = aroundLoops;
        switches = aroundSwitches;
        yields = aroundYields;
        labels.addAll(aroundLabels);
        return "(" + text + ")";
    }

    private String tryStatement(int depth) {
        String text = "try " + block(depth);
        boolean caught = chance(70);
        if (caught) {
            String thrown = "x" + names++;
            text += "catch (" + oneOf("RuntimeException", "IllegalStateException", "ArithmeticException | NullPointerException", "Exception") + " " + thrown
                    + ") { Depot.book(" + thrown + ".getClass().getSimpleName(), 0); " + (chance(40) ? jump() : "") + "} ";
        }
        return !caught || chance(50) ? text + "finally " + block(depth) : text;
    }

    private String simpleStatement() {
        switch (random.nextInt(9)) {
            case 0:
            case 1: {
                String type = oneOf(TYPES);
                String value = value(type, 2);
                return (chance(15) ? "var" : type) + " " + declare(type) + " = " + value + "; ";
            }
            case 2: {
                String text = " = {" + value("int", 1) + ", " + value("int", 1) + "}; ";
                return "int[] " + declare("int[]") + text;
            }
            case 3: {
                String array = variable("int[]");
                return array == null ? book() : array + "[" + value("int", 1) + " & 1] " + oneOf("=", "+=", "-=") + " " + value("int", 2) + "; ";
            }
            case 4:
                return variable("String") + " += " + value(oneOf(TYPES), 2) + "; ";
            case 5:
                return oneOf("depot.bays", "Depot.gates", "depot.shelves[1]") + " " + oneOf("=", "+=", "*=") + " " + value("int", 2) + "; ";
            case 6: {
                String boxed = variable("Integer");
                return boxed == null ? book() : boxed + oneOf("++", "--", " += 2") + "; ";
            }
            case 7: {
                // set on both ways, so that a lambda may use it
                String type = oneOf("int", "String");
                String name = "f" + names++;
                return "final " + type + " " + name + "; if (" + value("boolean", 2) + ") { " + name + " = " + value(type, 1) + "; } else { " + name + " = " + value(type, 1)
                       + "; } Supplier<Object> s" + name + " = () -> " + name + "; Depot.book(\"\" + s" + name + ".get(), 0); ";
            }
            default: {
                String type = oneOf("int", "String", "long", "char", "boolean", "double");
                String name = variable(type);
                return name == null ? book() : name + " = " + value(type, 2) + "; ";
            }
        }
    }

    private String book() {
        return "Depot.book(" + value("String", 1) + ", " + value("int", 2) + "); ";
    }

    // ----------------------------------------------------------------------------------- expressions

    /** An expression that can be assigned to a variable of the type. */
    private String value(String type, int depth) {
        if (depth <= 0 || chance(15)) {
            String name = chance(70) ? variable(type) : null;
            return name != null ? name : oneOf(LITERALS.get(type));
        }
        int inner = depth - 1;
        if (chance(12)) {
            return "(" + value("boolean", inner) + " ? " + value(type, inner) + " : " + value(type, inner) + ")";
        }
        if (chance(3)) {
            return switchExpression(type, inner);
        }
        if (chance(4)) {
            return "Depot.same(" + value(type, inner) + ")";
        }
        String name = variable(type);
        if (name != null && chance(4)) {
            return "(" + name + " = " + value(type, inner) + ")";
        }
        switch (type) {
            case "int":
                return integer(name, inner);
            case "long":
                return oneOf("(" + value("long", inner) + " " + oneOf("+", "-", "*", "/", "%", "&", "|", "^") + " " + value(oneOf("long", "int", "char", "Long"), inner) + ")",
                             "(" + value("long", inner) + " " + oneOf("<<", ">>", ">>>") + " " + value(oneOf("int", "long", "byte"), inner) + ")",
                             cast("long", oneOf("int", "double", "float"), inner), "(~" + value("long", inner) + ")");
            case "double":
                return oneOf("(" + value("double", inner) + " " + oneOf("+", "-", "*", "/", "%") + " " + value(oneOf(NUMBERS), inner) + ")",
                             cast("double", oneOf(NUMBERS), inner), name == null ? "0.5" : "(" + name + oneOf("++", "--", " += 1", " *= 2") + ")");
            case "float":
                return oneOf("(" + value("float", inner) + " " + oneOf("+", "-", "*", "/", "%") + " " + value(oneOf("float", "int", "long", "char", "Integer"), inner) + ")",
                             cast("float", oneOf(NUMBERS), inner));
            case "short":
            case "byte":
            case "char":
                return name == null || chance(50) ? cast(type, oneOf("int", "long", "double", "char"), inner)
                                                  : "(" + name + (chance(50) ? oneOf("++", "--") : oneOf(" += ", " -= ", " *= ", " <<= ", " ^= ") + value("int", inner)) + ")";
            case "boolean":
                return truth(inner);
            case "String":
                return text(inner);
            case "Object":
                return chance(40) ? "(" + value("boolean", inner) + " ? " + value(oneOf(TYPES), inner) + " : " + value(oneOf(TYPES), inner) + ")"
                                  : cast("Object", oneOf("String", "Integer", "int", "char"), inner);
            default:
                return oneOf(LITERALS.get(type));
        }
    }

    private String integer(String name, int depth) {
        String array = variable("int[]");
        switch (random.nextInt(12)) {
            case 0:
            case 1:
                return "(" + value(oneOf(SMALL), depth) + " " + oneOf("+", "-", "*", "/", "%", "&", "|", "^") + " " + value(oneOf(SMALL), depth) + ")";
            case 2:
                return "(" + value("int", depth) + " " + oneOf("<<", ">>", ">>>") + " " + value(oneOf("int", "long", "Integer"), depth) + ")";
            case 3:
                return cast("int", oneOf("long", "double", "float", "char", "byte"), depth);
            case 4:
                return "(-(" + value(oneOf(SMALL), depth) + "))";
            case 5:
                return "(~" + value(oneOf("int", "short"), depth) + ")";
            case 6:
                return name == null ? "3" : "(" + oneOf(name + "++", name + "--", "++" + name, "--" + name) + ")";
            case 7:
                return name == null ? "4" : "(" + name + " " + oneOf("+=", "-=", "*=", "&=", "|=", "^=", "<<=", ">>=", ">>>=") + " " + value(oneOf("int", "long", "char"), depth) + ")";
            case 8:
                return value("String", depth) + ".length()";
            case 9:
                return array == null ? "depot.shelves[" + value("int", depth) + " & 1]" : array + "[" + value("int", depth) + " & 1]";
            case 10:
                return "Depot.book(\"" + oneOf("a", "b", "c") + "\", " + value("int", depth) + ")";
            default:
                return "Math.max(" + value("int", depth) + ", " + value("int", depth) + ")";
        }
    }

    private String truth(int depth) {
        switch (random.nextInt(8)) {
            case 0:
                return "(" + value("boolean", depth) + " " + oneOf("&&", "||", "&", "|", "^") + " " + value("boolean", depth) + ")";
            case 1:
                return "(!" + value("boolean", depth) + ")";
            case 2:
                return "Depot.check(\"" + oneOf("p", "q") + "\", " + value("boolean", depth) + ")";
            case 3:
                return "(" + value("Object", depth) + " instanceof " + oneOf("String", "Integer", "Character", "Number") + ")";
            case 4:
                return "(" + value(oneOf("Object", "String"), depth) + " " + oneOf("==", "!=") + " null)";
            default:
                return "(" + value(oneOf(NUMBERS), depth) + " " + oneOf("<", "<=", ">", ">=", "==", "!=") + " " + value(oneOf("int", "long", "double", "char", "float", "byte"), depth) + ")";
        }
    }

    private String text(int depth) {
        switch (random.nextInt(6)) {
            case 0:
            case 1: {
                StringBuilder text = new StringBuilder("(" + value("String", depth));
                for (int i = 1 + random.nextInt(3); i > 0; i--) {
                    text.append(" + ").append(value(oneOf(TYPES), depth));
                }
                return text.append(")").toString();
            }
            case 2:
                return "(" + value(oneOf(TYPES), depth) + " + " + value("String", depth) + ")";
            case 3:
                return "Depot.kindOf(" + value(oneOf("int", "char", "long", "String", "Integer", "Object", "byte", "float", "double"), depth) + ")";
            case 4:
                return "String.valueOf(" + value(oneOf("int", "boolean", "char", "long", "double"), depth) + ")";
            default:
                return "Depot.count(" + (chance(50) ? value("Object", depth) + ", " : "") + value(oneOf("Object", "int", "String"), depth) + ")";
        }
    }

    private String cast(String type, String from, int depth) {
        String value = value(from, depth);
        return "(" + type + ") " + (value.startsWith("-") ? "(" + value + ")" : value);
    }

    // --------------------------------------------------------------------------------------- choices

    private String declare(String type) {
        String name = "v" + names++;
        scopes.peek().put(name, type);
        return name;
    }

    /** A variable of the type, or null if there is none. */
    private String variable(String type) {
        List<String> found = new ArrayList<>();
        scopes.forEach(scope -> scope.forEach((name, t) -> {
            if (t.equals(type)) {
                found.add(name);
            }
        }));
        return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
    }

    private String oneOf(String... choices) {
        return choices[random.nextInt(choices.length)];
    }

    private boolean chance(int percent) {
        return random.nextInt(100) < percent;
    }
}
