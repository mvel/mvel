package org.mvel3.trait;

public record PropertyDescriptor(String name, String typeName, Cardinality cardinality, boolean required, boolean writable) {
}
