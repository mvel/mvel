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
        char c, prevCode = 0;

        for (int i = 0; i < ca.length && res.length() < 4 && (c = ca[i]) != ','; i++) {
            if (c < 'A' || c > 'Z') {
                continue;
            }
            char m = MAP[c - 'A'];
            if (m != '0') {
                // Adjacent letters with the same code are coded only once,
                // e.g. the C, K and S in "Jackson" all map to '2'.
                if (m != prevCode) {
                    res.append(m);
                }
                prevCode = m;
            } else if (c != 'H' && c != 'W') {
                // A vowel separates two same-code consonants, so both are
                // coded; H and W do not.
                prevCode = 0;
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
