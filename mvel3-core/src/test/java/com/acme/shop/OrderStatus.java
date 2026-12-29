package com.acme.shop;

/** Notes in a system property that it was initialised, as code that looks at it here would initialise it. */
public enum OrderStatus {
    OPEN, SHIPPED;

    public static final String INITIALISED = "com.acme.shop.OrderStatus.initialised";

    static {
        System.setProperty("com.acme.shop.OrderStatus.initialised", "true");
    }
}
