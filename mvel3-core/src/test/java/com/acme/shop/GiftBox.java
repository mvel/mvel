package com.acme.shop;

/** The compiler adds put(Object) and an Object getContent(), which lead to these. */
public class GiftBox extends Box<OrderLine> {
    @Override
    public OrderLine getContent() {
        return super.getContent();
    }

    @Override
    public void put(OrderLine content) {
        super.put(content);
    }
}
