package com.acme.shop;

import java.math.BigDecimal;

public record OrderLine(String article, int quantity, BigDecimal price) {}
