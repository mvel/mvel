package org.mvel3.eventmatcher.trie;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class TrieNode<R> {
    @SuppressWarnings("unchecked")
    private final TrieNode<R>[] ascii = new TrieNode[128];
    private Map<Byte, TrieNode<R>> overflow;
    final Set<R> exactRules = new HashSet<>();
    final Set<R> prefixRules = new HashSet<>();

    TrieNode<R> getOrCreate(byte b) {
        if (b >= 0) {
            TrieNode<R> child = ascii[b];
            if (child == null) {
                child = new TrieNode<>();
                ascii[b] = child;
            }
            return child;
        }
        if (overflow == null) {
            overflow = new HashMap<>();
        }
        return overflow.computeIfAbsent(b, k -> new TrieNode<>());
    }

    TrieNode<R> get(byte b) {
        if (b >= 0) {
            return ascii[b];
        }
        return overflow == null ? null : overflow.get(b);
    }
}
