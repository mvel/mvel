package org.mvel3.transpiler;

import org.junit.jupiter.api.Test;
import org.mvel3.TranspilerTest;

class CollectionTargetTypeTranspilerTest implements TranspilerTest {

    @Test
    void linkedListTargetType() {
        test(ctx -> {
                 ctx.addImport("java.util.LinkedList");
                 ctx.addImport("org.mvel3.units.ReifiableLinkedList");
             }, "LinkedList<String> x = [\"a\", \"b\"]; x;",
             "LinkedList<String> x = new org.mvel3.units.ReifiableLinkedList(\"LinkedList<String>\", java.util.Arrays.asList(\"a\", \"b\")); x;");
    }

    @Test
    void treeSetTargetType() {
        test(ctx -> {
                 ctx.addImport("java.util.TreeSet");
                 ctx.addImport("org.mvel3.units.ReifiableTreeSet");
             }, "TreeSet<String> x = [\"b\", \"a\"]; x;",
             "TreeSet<String> x = new org.mvel3.units.ReifiableTreeSet(\"TreeSet<String>\", java.util.Arrays.asList(\"b\", \"a\")); x;");
    }

    @Test
    void hashSetTargetType() {
        test(ctx -> {
                 ctx.addImport("java.util.HashSet");
                 ctx.addImport("org.mvel3.units.ReifiableHashSet");
             }, "HashSet<String> x = [\"a\", \"b\"]; x;",
             "HashSet<String> x = new org.mvel3.units.ReifiableHashSet(\"HashSet<String>\", java.util.Arrays.asList(\"a\", \"b\")); x;");
    }

    @Test
    void setTargetTypePreservesInsertionOrder() {
        test(ctx -> {
                 ctx.addImport("java.util.Set");
             }, "Set<String> x = [\"a\", \"b\"]; x;",
             "Set<String> x = new java.util.LinkedHashSet(java.util.Arrays.asList(\"a\", \"b\")); x;");
    }

    @Test
    void listTargetTypeProducesReifiable() {
        test(ctx -> {
                 ctx.addImport("org.mvel3.units.ReifiableArrayList");
             }, "List<String> x = [\"a\", \"b\"]; x;",
             "List<String> x = new org.mvel3.units.ReifiableArrayList(\"List<String>\", java.util.Arrays.asList(\"a\", \"b\")); x;");
    }

    @Test
    void arrayListTargetTypeProducesReifiable() {
        test(ctx -> {
                 ctx.addImport("org.mvel3.units.ReifiableArrayList");
             }, "ArrayList<String> x = [\"a\", \"b\"]; x;",
             "ArrayList<String> x = new org.mvel3.units.ReifiableArrayList(\"ArrayList<String>\", java.util.Arrays.asList(\"a\", \"b\")); x;");
    }
}
