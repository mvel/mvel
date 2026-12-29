package com.acme.shop;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class Order implements Comparable<Order> {
    private final Customer             customer = new Customer();
    private final ArrayList<OrderLine> lines    = new ArrayList<>();
    private       BigDecimal           discount = BigDecimal.ZERO;

    public static final int MAX_LINES = 100;
    public static       int count;

    /** A public field without a getter. */
    public       String note;
    public final String number = "4711";

    /** A public field with a getter that gives something else. */
    public String currency = "field";

    public String getCurrency() {
        return "getter";
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public Order() {}

    public Order(Customer customer, int... quantities) {}

    public BigDecimal getTotal() {
        return BigDecimal.TEN;
    }

    public Customer getCustomer() {
        return customer;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public void setDiscount(BigDecimal discount) {
        this.discount = discount;
    }

    /** More than one setter: the one for the type of the getter counts. */
    public void setDiscount(String discount) {
        this.discount = new BigDecimal(discount);
    }

    public ArrayList<OrderLine> getLines() {
        return lines;
    }

    public Map<String, ArrayList<OrderLine>> getLinesByArticle() {
        return Map.of();
    }

    public OrderLine addLine(String article, int quantity) {
        OrderLine line = new OrderLine(article, quantity, BigDecimal.ONE);
        lines.add(line);
        return line;
    }

    public void addLine(OrderLine line) {
        lines.add(line);
    }

    public boolean isActive() {
        return true;
    }

    public String getActive() {
        return "since today";
    }

    public String isUrgent() {
        return "a property only if it were a boolean";
    }

    /** Not a property, as this is no record. */
    public int size() {
        return lines.size();
    }

    public OrderStatus getStatus() {
        return OrderStatus.OPEN;
    }

    public List<Class<?>> getPlugins() {
        return List.of();
    }

    public <T extends Person> T cast(T person) {
        return person;
    }

    @Override
    public int compareTo(Order other) {
        return 0;
    }
}
