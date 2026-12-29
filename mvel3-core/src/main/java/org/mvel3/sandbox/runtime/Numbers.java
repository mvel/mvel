package org.mvel3.sandbox.runtime;

import java.util.Arrays;

/** The elements of a stream of numbers, when all of them are needed. */
final class Numbers {

    private final Meter meter;
    long[] data = new long[10];
    int    size;

    Numbers(Meter meter) {
        this.meter = meter;
        meter.object(14);
    }

    void add(long number) {
        if (size == data.length) {
            long capacity = data.length + (data.length >> 1) + 1L;
            meter.memory(capacity > Integer.MAX_VALUE - 8 ? Long.MAX_VALUE : 16 + 8 * capacity);
            meter.bulk(size);
            data = Arrays.copyOf(data, (int) capacity);
        }
        data[size++] = number;
    }

    /** @param isDouble whether these are the bits of a {@code double} */
    void sort(boolean isDouble) {
        meter.steps(size);
        meter.memory(32 + 24L * size);
        if (!isDouble) {
            Arrays.sort(data, 0, size);
            return;
        }
        double[] numbers = new double[size];
        for (int i = 0; i < size; i++) {numbers[i] = Double.longBitsToDouble(data[i]);}
        Arrays.sort(numbers);
        for (int i = 0; i < size; i++) {data[i] = Double.doubleToRawLongBits(numbers[i]);}
    }
}
