package org.mvel3.repl.kernel;

public final class KernelProtocol {

    private KernelProtocol() {}

    public static final String JSONRPC = "2.0";

    public static final int PARSE_ERROR = -32700;
    public static final int INVALID_REQUEST = -32600;
    public static final int METHOD_NOT_FOUND = -32601;
    public static final int EXECUTION_ERROR = -32000;
}
