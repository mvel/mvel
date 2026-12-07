package org.mvel3.operators;

class Soundex {

    private static final char[] MAP = {
        //A   B    C    D    E    F    G    H    I    J    K    L    M
        '0', '1', '2', '3', '0', '1', '2', '0', '0', '2', '2', '4', '5',
        //N  O   P   W   R   S   T   U   V   W   X   Y   Z
        '5', '0', '1', '2', '6', '2', '3', '0', '1', '0', '2', '0', '2'
    };

    static String soundex(String s) {
        char[] ca = s.toUpperCase().toCharArray();
        StringBuilder res = new StringBuilder();
        char c, prev = '?';

        for (int i = 0; i < ca.length && res.length() < 4 && (c = ca[i]) != ','; i++) {
            if (c >= 'A' && c <= 'Z' && c != prev) {
                prev = c;
                char m = MAP[c - 'A'];
                if (m != '0') {
                    res.append(m);
                }
            }
        }

        if (res.length() == 0) {
            return null;
        }

        for (int i = res.length(); i < 4; i++) {
            res.append('0');
        }

        return res.toString();
    }
}
