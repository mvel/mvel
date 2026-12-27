package org.mvel3.interpreter;

/** Implemented by the objects of all classes that an interpreted script declares. See {@link InterpretedClass}. */
public interface InterpretedObject {

    /** What the generated class calls. The members are known by their number. */
    interface Code {
        /** The number of the constructor to call with super(...) or this(...), followed by the arguments for it. */
        Object[] superArguments(int constructor, Object[] args);

        /** Runs the initializers of the fields and the initializer blocks. */
        void initialize(Object self);

        Object call(Object self, int member, Object[] args);
    }
}
