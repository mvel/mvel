package org.mvel3.test.res;

import java.util.ArrayList;
import java.util.List;

public class Message {
    public static final int HELLO = 0;
    public static final int GOODBYE = 1;

    private List items = new ArrayList();

    private String message;

    private int status;

    public String getMessage() {
        return this.message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public int getStatus() {
        return this.status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    public void addItem(Item item) {
        this.items.add(item);
    }

    public List getItems() {
        return items;
    }
}
