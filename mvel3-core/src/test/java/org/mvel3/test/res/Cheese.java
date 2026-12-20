package org.mvel3.test.res;

import java.util.Date;
import java.util.Objects;

public class Cheese {

    public static final String STILTON = "stilton";

    private String type;
    private int price;
    private Date useBy;

    public Cheese() {
    }

    public Cheese(String type, int price) {
        this.type = type;
        this.price = price;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public int getPrice() {
        return price;
    }

    public void setPrice(int price) {
        this.price = price;
    }

    public Date getUseBy() {
        return useBy;
    }

    public void setUseBy(Date useBy) {
        this.useBy = useBy;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Cheese cheese = (Cheese) o;
        return price == cheese.price && Objects.equals(type, cheese.type);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, price);
    }

    @Override
    public String toString() {
        return "Cheese{type='" + type + "', price=" + price + "}";
    }
}
