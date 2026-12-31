package org.mvel3.repl;

public interface ShellCommandOutput {
    void println(String text);
    void printError(String text);
    void reset();
    void exit();
}
