package com.acme.shop;

public class Box<T> {
    private T content;

    public T getContent() {
        return content;
    }

    public void put(T content) {
        this.content = content;
    }
}
