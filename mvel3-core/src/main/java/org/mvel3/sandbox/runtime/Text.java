package org.mvel3.sandbox.runtime;

/** Builds a text, and charges each part before it is added. */
final class Text {

    private final Meter         meter;
    private final StringBuilder builder = new StringBuilder();

    Text(Meter meter) {
        this.meter = meter;
        meter.object(4);
    }

    Text add(String part) {
        meter.bulk(part.length());
        meter.memory(8L * part.length()); // two bytes for each character, in the builder, in what it had before it grew, and in the result
        builder.append(part);
        return this;
    }

    @Override
    public String toString() {
        return builder.toString();
    }
}
