package com.acme.shop;

import java.math.BigDecimal;

@FunctionalInterface
public interface PriceRule {
    BigDecimal apply(BigDecimal price);

    default PriceRule twice() {
        return p -> apply(apply(p));
    }
}
