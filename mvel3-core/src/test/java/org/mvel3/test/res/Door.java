package org.mvel3.test.res;

import java.util.List;

/** A resource that writes its name into a list when it is closed. */
public class Door implements AutoCloseable {

    private final String       name;
    private final List<String> closed;

    public Door(String name, List<String> closed) {
        this.name   = name;
        this.closed = closed;
    }

    @Override
    public void close() {
        closed.add(name);
    }
}
