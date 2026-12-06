package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mvel3.MVEL;
import org.mvel3.parser.MvelParser;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

class CrossPathConsistencyTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    static Set<String> imports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        return imports;
    }

    private void assertCrossPathConsistency(String expr, Map<String, Object> vars) {
        Object compiledResult = null;
        Throwable compiledException = null;
        Object interpretedResult = null;
        Throwable interpretedException = null;

        try {
            compiledResult = MVEL.COMPILED.executeExpression(expr, imports(), new HashMap<>(vars));
        } catch (Throwable t) {
            compiledException = t;
        }

        try {
            interpretedResult = MVEL.INTERPRETED.executeExpression(expr, imports(), new HashMap<>(vars));
        } catch (Throwable t) {
            interpretedException = t;
        }

        if (compiledException != null && interpretedException != null) {
            return;
        }

        if (compiledException != null || interpretedException != null) {
            fail("[%s] Paths disagree: compiled=%s, interpreted=%s",
                    expr,
                    compiledException != null ? compiledException.getClass().getSimpleName() + ": " + compiledException.getMessage() : compiledResult,
                    interpretedException != null ? interpretedException.getClass().getSimpleName() + ": " + interpretedException.getMessage() : interpretedResult);
            return;
        }

        assertThat(compiledResult)
                .as("[%s] compiled=%s, interpreted=%s", expr, compiledResult, interpretedResult)
                .isEqualTo(interpretedResult);
    }

    private void assertCrossPathConsistency(String expr) {
        assertCrossPathConsistency(expr, new HashMap<>());
    }

    // === Division ===

    @ParameterizedTest
    @ValueSource(strings = {"10.0 / 0", "10 / 0.0", "10.0 / 0.0"})
    void floatingPointDivisionByZero(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Overflow ===

    @ParameterizedTest
    @ValueSource(strings = {
            "2147483647 + 1",
            "2147483647 * 2"
    })
    void integerOverflow(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Type coercion ===

    @ParameterizedTest
    @ValueSource(strings = {
            "1 + 1.0",
            "1 + 1L",
            "null == null",
            "1 == 1.0",
            "true == true",
            "false == false",
    })
    void typeCoercion(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === String operations ===

    @ParameterizedTest
    @ValueSource(strings = {
            "\"hello\" + \" world\"",
            "\"abc\".length()",
            "\"abc\".toUpperCase()",
            "\"abc\".substring(1)",
    })
    void stringOperations(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Null comparisons ===

    @ParameterizedTest
    @ValueSource(strings = {
            "null == null",
            "null != null",
    })
    void nullComparisons(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Boolean logic ===

    @ParameterizedTest
    @ValueSource(strings = {
            "true && false",
            "true || false",
            "!true",
            "!false",
    })
    void booleanLogic(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Ternary ===

    @ParameterizedTest
    @ValueSource(strings = {
            "true ? 1 : 2",
            "false ? 1 : 2",
            "1 == 1 ? 2 == 2 ? 3 : 4 : 5",
    })
    void ternary(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Parentheses ===

    @ParameterizedTest
    @ValueSource(strings = {
            "((((((1 + 2))))))",
            "(1 + 2) * 3",
            "1 + (2 * 3)",
    })
    void parentheses(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Invalid syntax — both should throw ===

    @ParameterizedTest
    @ValueSource(strings = {
            "((",
            "1 +",
            "1 2",
    })
    void invalidSyntaxBothThrow(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Variable-based tests ===

    @ParameterizedTest
    @ValueSource(strings = {
            "x + 1",
            "x * 2",
            "x == 5",
            "x > 3",
            "x != 0",
    })
    void intVariableArithmetic(String expr) {
        assertCrossPathConsistency(expr, new HashMap<>(Map.of("x", 5)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "s.length()",
            "s.toUpperCase()",
            "s + \" world\"",
    })
    void stringVariableMethods(String expr) {
        assertCrossPathConsistency(expr, new HashMap<>(Map.of("s", "hello")));
    }

    // === Collection operations ===

    @ParameterizedTest
    @ValueSource(strings = {
            "list.size()",
            "list.isEmpty()",
            "list.get(0)",
            "list.contains(1)",
    })
    void listOperations(String expr) {
        java.util.ArrayList<Integer> list = new java.util.ArrayList<>(java.util.List.of(1, 2, 3));
        assertCrossPathConsistency(expr, new HashMap<>(Map.of("list", list)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "map.size()",
            "map.isEmpty()",
            "map.get(\"a\")",
            "map.containsKey(\"a\")",
    })
    void mapOperations(String expr) {
        java.util.HashMap<String, Integer> innerMap = new java.util.HashMap<>(Map.of("a", 1, "b", 2));
        assertCrossPathConsistency(expr, new HashMap<>(Map.of("map", innerMap)));
    }

    // === Comparison operators ===

    @ParameterizedTest
    @ValueSource(strings = {
            "1 < 2",
            "2 > 1",
            "1 <= 1",
            "1 >= 1",
            "1 < 1",
            "1 > 1",
    })
    void comparisonOperators(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Bitwise operators ===

    @ParameterizedTest
    @ValueSource(strings = {
            "5 & 3",
            "5 | 3",
            "5 ^ 3",
            "~5",
    })
    void bitwiseOperators(String expr) {
        assertCrossPathConsistency(expr);
    }

    // === Chained method calls ===

    @ParameterizedTest
    @ValueSource(strings = {
            "\"hello\".toUpperCase().toLowerCase()",
            "\"hello world\".substring(0, 5).trim()",
    })
    void chainedMethodCalls(String expr) {
        assertCrossPathConsistency(expr);
    }

}
