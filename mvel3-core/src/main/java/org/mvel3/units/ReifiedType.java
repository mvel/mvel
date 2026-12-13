package org.mvel3.units;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ReifiedType {

    private static final Map<String, Class<?>> PRIMITIVE_TYPES;
    private static final Map<String, Class<?>> WELL_KNOWN_TYPES;

    static {
        Map<String, Class<?>> prims = new HashMap<>();
        prims.put("int", int.class);
        prims.put("long", long.class);
        prims.put("double", double.class);
        prims.put("float", float.class);
        prims.put("short", short.class);
        prims.put("byte", byte.class);
        prims.put("char", char.class);
        prims.put("boolean", boolean.class);
        PRIMITIVE_TYPES = Collections.unmodifiableMap(prims);

        Map<String, Class<?>> known = new HashMap<>(prims);
        for (Class<?> c : new Class<?>[]{ String.class, Integer.class, Long.class, Double.class,
                Float.class, Short.class, Byte.class, Character.class, Boolean.class,
                Object.class, Number.class, Comparable.class,
                java.util.List.class, java.util.ArrayList.class, java.util.LinkedList.class,
                java.util.Map.class, java.util.HashMap.class, java.util.LinkedHashMap.class,
                java.util.Set.class, java.util.HashSet.class, java.util.LinkedHashSet.class, java.util.TreeSet.class,
                java.util.Collection.class, java.util.Queue.class, java.util.Deque.class,
                java.math.BigDecimal.class, java.math.BigInteger.class }) {
            known.put(c.getSimpleName(), c);
        }
        WELL_KNOWN_TYPES = Collections.unmodifiableMap(known);
    }

    private final String signatureKey;
    private final Class<?> rawType;
    private final List<ReifiedType> typeArgs;
    private final boolean tuple;

    private ReifiedType(String signatureKey, Class<?> rawType, List<ReifiedType> typeArgs, boolean tuple) {
        this.signatureKey = signatureKey;
        this.rawType = rawType;
        this.typeArgs = typeArgs;
        this.tuple = tuple;
    }

    public static ReifiedType parse(String signatureKey, ClassLoader cl) {
        if (signatureKey == null || signatureKey.isEmpty()) {
            throw new IllegalArgumentException("Signature key must not be null or empty");
        }
        Parser parser = new Parser(signatureKey.trim(), cl);
        ReifiedType result = parser.parseType();
        return new ReifiedType(signatureKey, result.rawType, result.typeArgs, result.tuple);
    }

    public Class<?> rawType() {
        return rawType;
    }

    public List<ReifiedType> typeArgs() {
        return typeArgs;
    }

    public ReifiedType typeArg(int index) {
        if (index < 0 || index >= typeArgs.size()) {
            throw new IndexOutOfBoundsException("Type arg index " + index + ", arity " + typeArgs.size());
        }
        return typeArgs.get(index);
    }

    public int arity() {
        return typeArgs.size();
    }

    public String signatureKey() {
        return signatureKey;
    }

    public boolean isTuple() {
        return tuple;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ReifiedType that)) return false;
        return Objects.equals(rawType, that.rawType) && typeArgs.equals(that.typeArgs) && tuple == that.tuple;
    }

    @Override
    public int hashCode() {
        return Objects.hash(rawType, typeArgs, tuple);
    }

    @Override
    public String toString() {
        return signatureKey;
    }

    private static Class<?> resolveClass(String name, ClassLoader cl) {
        Class<?> known = WELL_KNOWN_TYPES.get(name);
        if (known != null) {
            return known;
        }
        try {
            return Class.forName("java.lang." + name, false, cl);
        } catch (ClassNotFoundException e) {
            // fall through
        }
        try {
            return Class.forName("java.util." + name, false, cl);
        } catch (ClassNotFoundException e) {
            // fall through
        }
        try {
            return Class.forName(name, false, cl);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("Cannot resolve type: " + name);
        }
    }

    private static final class Parser {
        private final String input;
        private final ClassLoader cl;
        private int pos;

        Parser(String input, ClassLoader cl) {
            this.input = input;
            this.cl = cl;
            this.pos = 0;
        }

        ReifiedType parseType() {
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == '(') {
                return parseTuple();
            }
            return parseGenericOrSimple();
        }

        private ReifiedType parseTuple() {
            pos++; // skip '('
            List<ReifiedType> components = parseTypeList(')');
            expect(')');
            return new ReifiedType(null, null, List.copyOf(components), true);
        }

        private ReifiedType parseGenericOrSimple() {
            String name = parseName();
            Class<?> rawType = resolveClass(name, cl);
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == '<') {
                pos++; // skip '<'
                List<ReifiedType> args = parseTypeList('>');
                expect('>');
                return new ReifiedType(null, rawType, List.copyOf(args), false);
            }
            return new ReifiedType(null, rawType, List.of(), false);
        }

        private List<ReifiedType> parseTypeList(char terminator) {
            java.util.ArrayList<ReifiedType> args = new java.util.ArrayList<>();
            skipWhitespace();
            if (pos < input.length() && input.charAt(pos) == terminator) {
                return args;
            }
            args.add(parseType());
            while (pos < input.length()) {
                skipWhitespace();
                if (pos < input.length() && input.charAt(pos) == ',') {
                    pos++; // skip ','
                    skipWhitespace();
                    args.add(parseType());
                } else {
                    break;
                }
            }
            return args;
        }

        private String parseName() {
            skipWhitespace();
            int start = pos;
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '$') {
                    pos++;
                } else {
                    break;
                }
            }
            if (pos == start) {
                throw new IllegalArgumentException("Expected type name at position " + pos + " in: " + input);
            }
            return input.substring(start, pos);
        }

        private void expect(char c) {
            skipWhitespace();
            if (pos >= input.length() || input.charAt(pos) != c) {
                throw new IllegalArgumentException(
                        "Expected '" + c + "' at position " + pos + " in: " + input);
            }
            pos++;
        }

        private void skipWhitespace() {
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
                pos++;
            }
        }
    }
}
