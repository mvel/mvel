package org.mvel3.bytecode;

import org.mvel3.bytecode.ir.Ir;

public sealed interface Signal {

    Signal NORMAL = new Normal();

    boolean isNormal();

    static Signal breaking(Ir.JumpTarget target, Object value) { return new Breaking(target, value); }
    static Signal breaking(Ir.JumpTarget target) { return new Breaking(target, null); }
    static Signal continuing(Ir.JumpTarget target) { return new Continuing(target); }
    static Signal returning(Object value) { return new Returning(value); }

    record Normal() implements Signal {
        @Override public boolean isNormal() { return true; }
    }

    record Breaking(Ir.JumpTarget target, Object value) implements Signal {
        @Override public boolean isNormal() { return false; }
    }

    record Continuing(Ir.JumpTarget target) implements Signal {
        @Override public boolean isNormal() { return false; }
    }

    record Returning(Object value) implements Signal {
        @Override public boolean isNormal() { return false; }
    }
}
