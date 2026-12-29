package com.acme.shop;

import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.TreeMap;

/** Two methods that look the same to a script, as it sees both parameters as a List. */
public class Archive {
    public void save(ArrayList<Order> orders) {}

    public void save(LinkedList<Order> orders) {}

    public LinkedHashSet<String> getNumbers() {
        return new LinkedHashSet<>();
    }

    public java.util.ArrayDeque<Order> getQueue() {
        return new java.util.ArrayDeque<>();
    }

    public TreeMap<String, Order> getByNumber() {
        return new TreeMap<>();
    }

    public Class<?>[] getTypes() {
        return new Class<?>[0];
    }

    public void setLimit(int limit) {}

    public void setLimit(String limit) {}

    public class Shelf {
        public Shelf(String name) {}
    }

    public Shelf getShelf() {
        return new Shelf("A");
    }

    public Deque<Order> queue() {
        return getQueue();
    }

    public static Object anonymous() {
        return new Object() {};
    }

    public static Object local() {
        class Local {}
        return new Local();
    }
}
