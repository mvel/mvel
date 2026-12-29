package com.acme.shop;

/** Has put(Object) by inheritance and put(String) beside it. Nothing is overridden. */
public class Letterbox extends HiddenLetterbox {
    public void put(String letter) {}

    public void putAll(java.util.ArrayList<String> letters) {}
}

class HiddenLetterbox {
    public void put(Object letter) {}

    public void putAll(java.util.List<String> letters) {}
}
