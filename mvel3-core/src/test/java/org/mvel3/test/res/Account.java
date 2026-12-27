package org.mvel3.test.res;

/** An account whose setter refuses some values. */
public class Account {
    private int limit;

    public int getLimit() {
        return limit;
    }

    public void setLimit(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("a limit cannot be negative");
        }
        this.limit = limit;
    }
}
