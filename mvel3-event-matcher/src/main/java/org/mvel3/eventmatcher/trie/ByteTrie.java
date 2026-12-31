package org.mvel3.eventmatcher.trie;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ByteTrie<R> {

    private final Map<String, TrieNode<R>> fieldRoots = new HashMap<>();

    public void addExact(String fieldPath, String value, R rule) {
        TrieNode<R> root = fieldRoots.computeIfAbsent(fieldPath, k -> new TrieNode<>());
        TrieNode<R> target = insertKey(root, value.getBytes(StandardCharsets.UTF_8));
        target.addExactRule(rule);
    }

    public void addPrefix(String fieldPath, String prefix, R rule) {
        TrieNode<R> root = fieldRoots.computeIfAbsent(fieldPath, k -> new TrieNode<>());
        TrieNode<R> target = insertKey(root, prefix.getBytes(StandardCharsets.UTF_8));
        target.addPrefixRule(rule);
    }

    private TrieNode<R> insertKey(TrieNode<R> node, byte[] key) {
        int pos = 0;
        while (pos < key.length) {
            byte first = key[pos];
            TrieNode<R> child = node.getChild(first);

            if (child == null) {
                TrieNode<R> leaf = new TrieNode<>(Arrays.copyOfRange(key, pos, key.length));
                node.putChild(first, leaf);
                return leaf;
            }

            int matchLen = commonPrefixLength(child.label, key, pos);

            if (matchLen == child.label.length) {
                pos += matchLen;
                node = child;
            } else {
                TrieNode<R> split = new TrieNode<>(Arrays.copyOfRange(child.label, 0, matchLen));
                byte[] childRemainder = Arrays.copyOfRange(child.label, matchLen, child.label.length);
                child.label = childRemainder;
                split.putChild(childRemainder[0], child);
                node.putChild(first, split);

                if (pos + matchLen == key.length) {
                    return split;
                }
                TrieNode<R> leaf = new TrieNode<>(Arrays.copyOfRange(key, pos + matchLen, key.length));
                split.putChild(key[pos + matchLen], leaf);
                return leaf;
            }
        }
        return node;
    }

    private int commonPrefixLength(byte[] label, byte[] key, int keyOffset) {
        int maxLen = Math.min(label.length, key.length - keyOffset);
        for (int i = 0; i < maxLen; i++) {
            if (label[i] != key[keyOffset + i]) return i;
        }
        return maxLen;
    }

    public Set<R> match(String fieldPath, String value) {
        TrieNode<R> root = fieldRoots.get(fieldPath);
        if (root == null) return Set.of();
        Set<R> result = new HashSet<>();
        walkForMatch(root, value.getBytes(StandardCharsets.UTF_8), result);
        return result;
    }

    public void matchInto(String fieldPath, byte[] bytes, Set<R> target) {
        TrieNode<R> root = fieldRoots.get(fieldPath);
        if (root == null) return;
        walkForMatch(root, bytes, target);
    }

    private void walkForMatch(TrieNode<R> node, byte[] key, Set<R> target) {
        int pos = 0;
        while (true) {
            node.collectPrefixRules(target);

            if (pos == key.length) {
                node.collectExactRules(target);
                return;
            }

            TrieNode<R> child = node.getChild(key[pos]);
            if (child == null) return;

            byte[] label = child.label;
            if (key.length - pos < label.length) return;
            for (int i = 0; i < label.length; i++) {
                if (label[i] != key[pos + i]) return;
            }

            pos += label.length;
            node = child;
        }
    }

    public boolean containsMatch(String fieldPath, String value, R rule) {
        return containsMatch(fieldPath, value.getBytes(StandardCharsets.UTF_8), rule);
    }

    public boolean containsMatch(String fieldPath, byte[] bytes, R rule) {
        TrieNode<R> root = fieldRoots.get(fieldPath);
        if (root == null) return false;
        return walkForContains(root, bytes, rule);
    }

    private boolean walkForContains(TrieNode<R> node, byte[] key, R rule) {
        int pos = 0;
        while (true) {
            if (node.hasPrefixRule(rule)) return true;

            if (pos == key.length) {
                return node.hasExactRule(rule);
            }

            TrieNode<R> child = node.getChild(key[pos]);
            if (child == null) return false;

            byte[] label = child.label;
            if (key.length - pos < label.length) return false;
            for (int i = 0; i < label.length; i++) {
                if (label[i] != key[pos + i]) return false;
            }

            pos += label.length;
            node = child;
        }
    }
}
