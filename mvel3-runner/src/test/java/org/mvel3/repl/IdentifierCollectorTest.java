package org.mvel3.repl;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class IdentifierCollectorTest {

    private final IdentifierCollector collector = new IdentifierCollector();

    @Test
    void collectsReferencedVariable() {
        Set<String> refs = collector.collect("x + 1", Set.of("x", "y"));
        assertThat(refs).containsExactly("x");
    }

    @Test
    void excludesDeclaredVariableName() {
        Set<String> refs = collector.collect("var total = price * quantity",
                Set.of("total", "price", "quantity"));
        assertThat(refs).containsExactlyInAnyOrder("price", "quantity");
        assertThat(refs).doesNotContain("total");
    }

    @Test
    void excludesTypedDeclaration() {
        Set<String> refs = collector.collect("int sum = a + b",
                Set.of("sum", "a", "b"));
        assertThat(refs).containsExactlyInAnyOrder("a", "b");
        assertThat(refs).doesNotContain("sum");
    }

    @Test
    void excludesDoubleDeclaration() {
        Set<String> refs = collector.collect("double rate = base * 1.1",
                Set.of("rate", "base"));
        assertThat(refs).containsExactly("base");
    }

    @Test
    void ignoresUnknownIdentifiers() {
        Set<String> refs = collector.collect("Math.max(x, y)",
                Set.of("x"));
        assertThat(refs).containsExactly("x");
        assertThat(refs).doesNotContain("Math", "max", "y");
    }

    @Test
    void emptyInputReturnsEmpty() {
        Set<String> refs = collector.collect("", Set.of("x"));
        assertThat(refs).isEmpty();
    }

    @Test
    void noKnownNamesReturnsEmpty() {
        Set<String> refs = collector.collect("x + y", Set.of());
        assertThat(refs).isEmpty();
    }

    @Test
    void expressionWithMultipleReferences() {
        Set<String> refs = collector.collect("salary * taxRate + bonus",
                Set.of("salary", "taxRate", "bonus", "deduction"));
        assertThat(refs).containsExactlyInAnyOrder("salary", "taxRate", "bonus");
    }

    @Test
    void stringLiteralsNotCollected() {
        Set<String> refs = collector.collect("\"salary\" + salary",
                Set.of("salary"));
        assertThat(refs).containsExactly("salary");
    }

    @Test
    void commentsNotCollected() {
        Set<String> refs = collector.collect("x + 1 // uses y",
                Set.of("x", "y"));
        assertThat(refs).containsExactly("x");
    }

    @Test
    void customTypeDeclaration() {
        Set<String> refs = collector.collect("Employee emp = manager",
                Set.of("emp", "manager"));
        assertThat(refs).containsExactly("manager");
    }

    @Test
    void expressionOnly() {
        Set<String> refs = collector.collect("price * quantity",
                Set.of("price", "quantity"));
        assertThat(refs).containsExactlyInAnyOrder("price", "quantity");
    }

    @Test
    void reassignmentCollectsBothSides() {
        Set<String> refs = collector.collect("x = y + z",
                Set.of("x", "y", "z"));
        assertThat(refs).containsExactlyInAnyOrder("x", "y", "z");
    }
}
