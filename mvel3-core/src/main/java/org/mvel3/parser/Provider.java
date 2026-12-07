package org.mvel3.parser;

import java.io.IOException;

/**
 * Abstract interface for reading from a stream.
 * The buffering should be done internally.
 */
public interface Provider extends java.io.Closeable {
    int read(char[] aDest, int nOfs, int nLen) throws IOException;
}
