package org.mvel3.eventmatcher.trie;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class TrieNode<R> {
    private static final byte[] EMPTY = new byte[0];

    byte[] label;
    @SuppressWarnings("unchecked")
    private TrieNode<R>[] ascii;
    private Map<Byte, TrieNode<R>> overflow;
    private Set<R> exactRules;
    private Set<R> prefixRules;

    TrieNode() {
        this.label = EMPTY;
    }

    TrieNode(byte[] label) {
        this.label = label;
    }

    TrieNode<R> getChild(byte b) {
        if (b >= 0) {
            return ascii == null ? null : ascii[b];
        }
        return overflow == null ? null : overflow.get(b);
    }

    @SuppressWarnings("unchecked")
    void putChild(byte b, TrieNode<R> child) {
        if (b >= 0) {
            if (ascii == null) ascii = new TrieNode[128];
            ascii[b] = child;
        } else {
            if (overflow == null) overflow = new HashMap<>();
            overflow.put(b, child);
        }
    }

    void addExactRule(R rule) {
        if (exactRules == null) exactRules = new HashSet<>();
        exactRules.add(rule);
    }

    void addPrefixRule(R rule) {
        if (prefixRules == null) prefixRules = new HashSet<>();
        prefixRules.add(rule);
    }

    boolean hasExactRule(R rule) {
        return exactRules != null && exactRules.contains(rule);
    }

    boolean hasPrefixRule(R rule) {
        return prefixRules != null && prefixRules.contains(rule);
    }

    void collectExactRules(Set<R> target) {
        if (exactRules != null) target.addAll(exactRules);
    }

    void collectPrefixRules(Set<R> target) {
        if (prefixRules != null) target.addAll(prefixRules);
    }
}
