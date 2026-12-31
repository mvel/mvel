package org.mvel3.eventmatcher.trie;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ByteTrie<R> {

    private final Map<String, TrieNode<R>> fieldRoots = new HashMap<>();

    public void addExact(String fieldPath, String value, R rule) {
        TrieNode<R> root = fieldRoots.computeIfAbsent(fieldPath, k -> new TrieNode<>());
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        TrieNode<R> node = root;
        for (byte b : bytes) {
            node = node.getOrCreate(b);
        }
        node.exactRules.add(rule);
    }

    public void addPrefix(String fieldPath, String prefix, R rule) {
        TrieNode<R> root = fieldRoots.computeIfAbsent(fieldPath, k -> new TrieNode<>());
        byte[] bytes = prefix.getBytes(StandardCharsets.UTF_8);
        TrieNode<R> node = root;
        for (byte b : bytes) {
            node = node.getOrCreate(b);
        }
        node.prefixRules.add(rule);
    }

    public Set<R> match(String fieldPath, String value) {
        TrieNode<R> root = fieldRoots.get(fieldPath);
        if (root == null) return Set.of();

        Set<R> result = new HashSet<>();
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        TrieNode<R> node = root;

        for (byte b : bytes) {
            if (node == null) break;
            result.addAll(node.prefixRules);
            node = node.get(b);
        }

        if (node != null) {
            result.addAll(node.prefixRules);
            result.addAll(node.exactRules);
        }

        return result;
    }

    public boolean containsMatch(String fieldPath, String value, R rule) {
        return containsMatch(fieldPath, value.getBytes(StandardCharsets.UTF_8), rule);
    }

    public boolean containsMatch(String fieldPath, byte[] bytes, R rule) {
        TrieNode<R> root = fieldRoots.get(fieldPath);
        if (root == null) {return false;}

        TrieNode<R> node = root;

        for (byte b : bytes) {
            if (node == null) {break;}
            if (node.prefixRules.contains(rule)) {return true;}
            node = node.get(b);
        }

        if (node != null) {
            return node.prefixRules.contains(rule) || node.exactRules.contains(rule);
        }
        return false;
    }

    public void matchInto(String fieldPath, byte[] bytes, Set<R> target) {
        TrieNode<R> root = fieldRoots.get(fieldPath);
        if (root == null) return;

        TrieNode<R> node = root;

        for (byte b : bytes) {
            if (node == null) break;
            target.addAll(node.prefixRules);
            node = node.get(b);
        }

        if (node != null) {
            target.addAll(node.prefixRules);
            target.addAll(node.exactRules);
        }
    }
}
