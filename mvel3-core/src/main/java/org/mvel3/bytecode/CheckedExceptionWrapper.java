package org.mvel3.bytecode;

final class CheckedExceptionWrapper extends RuntimeException {
    CheckedExceptionWrapper(Throwable cause) { super(cause); }
}
