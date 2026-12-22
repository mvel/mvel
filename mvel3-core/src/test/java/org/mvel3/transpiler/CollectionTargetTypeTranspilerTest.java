package org.mvel3.transpiler;

import org.junit.jupiter.api.Test;

class CollectionTargetTypeTranspilerTest implements TranspilerTest {

    @Test
    void linkedListTargetType() {
        test(ctx -> {
                 ctx.addImport("java.util.LinkedList");
                 ctx.addImport("org.mvel3.units.ReifiableLinkedList");
             }, "LinkedList<String> x = [\"a\", \"b\"]; x;",
             "org.mvel3.units.ReifiableLinkedList<String> x = new org.mvel3.units.ReifiableLinkedList(\"LinkedList<String>\", java.util.Arrays.asList(\"a\", \"b\"));x;");
    }

    @Test
    void treeSetTargetType() {
        test(ctx -> {
                 ctx.addImport("java.util.TreeSet");
                 ctx.addImport("org.mvel3.units.ReifiableTreeSet");
             }, "TreeSet<String> x = [\"b\", \"a\"]; x;",
             "org.mvel3.units.ReifiableTreeSet<String> x = new org.mvel3.units.ReifiableTreeSet(\"TreeSet<String>\", java.util.Arrays.asList(\"b\", \"a\"));x;");
    }

    @Test
    void hashSetTargetType() {
        test(ctx -> {
                 ctx.addImport("java.util.HashSet");
                 ctx.addImport("org.mvel3.units.ReifiableHashSet");
             }, "HashSet<String> x = [\"a\", \"b\"]; x;",
             "org.mvel3.units.ReifiableHashSet<String> x = new org.mvel3.units.ReifiableHashSet(\"HashSet<String>\", java.util.Arrays.asList(\"a\", \"b\"));x;");
    }

    @Test
    void setTargetTypePreservesInsertionOrder() {
        test(ctx -> {
                 ctx.addImport("java.util.Set");
             }, "Set<String> x = [\"a\", \"b\"]; x;",
             "org.mvel3.units.ReifiableHashSet<String> x = new org.mvel3.units.ReifiableHashSet(\"Set<String>\", java.util.Arrays.asList(\"a\", \"b\"));x;");
    }

    @Test
    void listTargetTypeProducesReifiable() {
        test(ctx -> {
                 ctx.addImport("org.mvel3.units.ReifiableArrayList");
             }, "List<String> x = [\"a\", \"b\"]; x;",
             "org.mvel3.units.ReifiableArrayList<String> x = new org.mvel3.units.ReifiableArrayList(\"List<String>\", java.util.Arrays.asList(\"a\", \"b\"));x;");
    }

    @Test
    void arrayListTargetTypeProducesReifiable() {
        test(ctx -> {
                 ctx.addImport("org.mvel3.units.ReifiableArrayList");
             }, "ArrayList<String> x = [\"a\", \"b\"]; x;",
             "org.mvel3.units.ReifiableArrayList<String> x = new org.mvel3.units.ReifiableArrayList(\"ArrayList<String>\", java.util.Arrays.asList(\"a\", \"b\"));x;");
    }
}
