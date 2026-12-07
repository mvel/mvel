package org.mvel3.parser;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;

public class StreamProvider implements Provider {
    private Reader reader;

    public StreamProvider(final InputStream stream, final String charsetName) throws IOException {
        this(new BufferedReader(new InputStreamReader(stream, charsetName)));
    }

    public StreamProvider(final InputStream stream, final java.nio.charset.Charset charset) {
        this(new BufferedReader(new InputStreamReader(stream, charset)));
    }

    public StreamProvider(final Reader reader) {
        this.reader = reader;
    }

    @Override
    public int read(final char[] aDest, final int nOfs, final int nLen) throws IOException {
        int result = reader.read(aDest, nOfs, nLen);
        if (result == 0 && nOfs < aDest.length && nLen > 0) {
            result = -1;
        }
        return result;
    }

    @Override
    public void close() throws IOException {
        if (reader != null) {
            reader.close();
        }
    }
}
