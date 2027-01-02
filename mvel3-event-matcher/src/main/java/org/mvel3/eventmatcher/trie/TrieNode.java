package org.mvel3.eventmatcher.trie;

import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

class TrieNode {
    private static final byte[] EMPTY = new byte[0];

    byte[] label;
    private TrieNode[]          ascii;
    private Map<Byte, TrieNode> overflow;
    private BitSet              exactRules;
    private BitSet              prefixRules;

    TrieNode() {
        this.label = EMPTY;
    }

    TrieNode(byte[] label) {
        this.label = label;
    }

    TrieNode getChild(byte b) {
        if (b >= 0) {
            return ascii == null ? null : ascii[b];
        }
        return overflow == null ? null : overflow.get(b);
    }

    void putChild(byte b, TrieNode child) {
        if (b >= 0) {
            if (ascii == null) {ascii = new TrieNode[128];}
            ascii[b] = child;
        } else {
            if (overflow == null) {overflow = new HashMap<>();}
            overflow.put(b, child);
        }
    }

    void addExactRule(int ruleIndex) {
        if (exactRules == null) {exactRules = new BitSet();}
        exactRules.set(ruleIndex);
    }

    void addPrefixRule(int ruleIndex) {
        if (prefixRules == null) {prefixRules = new BitSet();}
        prefixRules.set(ruleIndex);
    }

    boolean hasExactRule(int ruleIndex) {
        return exactRules != null && exactRules.get(ruleIndex);
    }

    boolean hasPrefixRule(int ruleIndex) {
        return prefixRules != null && prefixRules.get(ruleIndex);
    }

    void collectExactRules(BitSet target) {
        if (exactRules != null) {target.or(exactRules);}
    }

    void collectPrefixRules(BitSet target) {
        if (prefixRules != null) {target.or(prefixRules);}
    }

    int prefixRuleCount() {
        return prefixRules == null ? 0 : prefixRules.cardinality();
    }

    boolean hasChildPath(byte b) {
        if (b >= 0) {
            return ascii != null && ascii[b] != null;
        }
        return overflow != null && overflow.containsKey(b);
    }

}
