package org.mvel3.parser;

import java.io.IOException;

public class StringProvider implements Provider {
    private String str;
    private int pos = 0;
    private final int len;

    public StringProvider(final String str) {
        this.str = str;
        this.len = str.length();
    }

    @Override
    public int read(final char[] aDest, final int nOfs, final int nLen) throws IOException {
        final int left = len - pos;
        if (left <= 0) {
            return -1;
        }
        int charsRead = aDest.length - nOfs;
        if (nLen < charsRead) {
            charsRead = nLen;
        }
        if (left < charsRead) {
            charsRead = left;
        }
        str.getChars(pos, pos + charsRead, aDest, nOfs);
        pos += charsRead;
        return charsRead;
    }

    @Override
    public void close() {
        str = null;
    }
}
