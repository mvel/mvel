package org.mvel3.eventmatcher.trie;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;

public class ByteTrie {

    private final Map<String, TrieNode> fieldRoots = new HashMap<>();

    public void addExact(String fieldPath, String value, int ruleIndex) {
        TrieNode root   = fieldRoots.computeIfAbsent(fieldPath, k -> new TrieNode());
        TrieNode target = insertKey(root, value.getBytes(StandardCharsets.UTF_8));
        target.addExactRule(ruleIndex);
    }

    public void addPrefix(String fieldPath, String prefix, int ruleIndex) {
        TrieNode root   = fieldRoots.computeIfAbsent(fieldPath, k -> new TrieNode());
        TrieNode target = insertKey(root, prefix.getBytes(StandardCharsets.UTF_8));
        target.addPrefixRule(ruleIndex);
    }

    private TrieNode insertKey(TrieNode node, byte[] key) {
        int pos = 0;
        while (pos < key.length) {
            byte     first = key[pos];
            TrieNode child = node.getChild(first);

            if (child == null) {
                TrieNode leaf = new TrieNode(Arrays.copyOfRange(key, pos, key.length));
                node.putChild(first, leaf);
                return leaf;
            }

            int matchLen = commonPrefixLength(child.label, key, pos);

            if (matchLen == child.label.length) {
                pos += matchLen;
                node = child;
            } else {
                TrieNode split          = new TrieNode(Arrays.copyOfRange(child.label, 0, matchLen));
                byte[]   childRemainder = Arrays.copyOfRange(child.label, matchLen, child.label.length);
                child.label = childRemainder;
                split.putChild(childRemainder[0], child);
                node.putChild(first, split);

                if (pos + matchLen == key.length) {
                    return split;
                }
                TrieNode leaf = new TrieNode(Arrays.copyOfRange(key, pos + matchLen, key.length));
                split.putChild(key[pos + matchLen], leaf);
                return leaf;
            }
        }
        return node;
    }

    private int commonPrefixLength(byte[] label, byte[] key, int keyOffset) {
        int maxLen = Math.min(label.length, key.length - keyOffset);
        for (int i = 0; i < maxLen; i++) {
            if (label[i] != key[keyOffset + i]) {return i;}
        }
        return maxLen;
    }

    public void matchInto(String fieldPath, byte[] bytes, BitSet target) {
        TrieNode root = fieldRoots.get(fieldPath);
        if (root == null) {return;}
        walkForMatch(root, bytes, target);
    }

    /**
     * Cheap selectivity estimate: returns the number of prefix rules at the root
     * (always match), or -1 if a deeper trie path exists for the first byte
     * (meaning full matching is needed and static selectivity should be used).
     */
    public int estimateSelectivity(String fieldPath, byte[] bytes) {
        TrieNode root = fieldRoots.get(fieldPath);
        if (root == null) {return 0;}
        int prefixAtRoot = root.prefixRuleCount();
        if (bytes.length == 0) {return prefixAtRoot;}
        if (!root.hasChildPath(bytes[0])) {return prefixAtRoot;}
        return -1;
    }


    private void walkForMatch(TrieNode node, byte[] key, BitSet target) {
        int pos = 0;
        while (true) {
            node.collectPrefixRules(target);

            if (pos == key.length) {
                node.collectExactRules(target);
                return;
            }

            TrieNode child = node.getChild(key[pos]);
            if (child == null) {return;}

            byte[] label = child.label;
            if (key.length - pos < label.length) {return;}
            for (int i = 0; i < label.length; i++) {
                if (label[i] != key[pos + i]) {return;}
            }

            pos += label.length;
            node = child;
        }
    }

    public boolean containsMatch(String fieldPath, byte[] bytes, int ruleIndex) {
        TrieNode root = fieldRoots.get(fieldPath);
        if (root == null) {return false;}
        return walkForContains(root, bytes, ruleIndex);
    }

    private boolean walkForContains(TrieNode node, byte[] key, int ruleIndex) {
        int pos = 0;
        while (true) {
            if (node.hasPrefixRule(ruleIndex)) {return true;}

            if (pos == key.length) {
                return node.hasExactRule(ruleIndex);
            }

            TrieNode child = node.getChild(key[pos]);
            if (child == null) {return false;}

            byte[] label = child.label;
            if (key.length - pos < label.length) {return false;}
            for (int i = 0; i < label.length; i++) {
                if (label[i] != key[pos + i]) {return false;}
            }

            pos += label.length;
            node = child;
        }
    }
}
