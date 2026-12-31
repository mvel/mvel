package org.mvel3.eventmatcher.trie;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

class TrieNode<R> {
    final Map<Byte, TrieNode<R>> children = new HashMap<>();
    final Set<R> exactRules = new HashSet<>();
    final Set<R> prefixRules = new HashSet<>();

    TrieNode<R> getOrCreate(byte b) {
        return children.computeIfAbsent(b, k -> new TrieNode<>());
    }

    TrieNode<R> get(byte b) {
        return children.get(b);
    }
}
