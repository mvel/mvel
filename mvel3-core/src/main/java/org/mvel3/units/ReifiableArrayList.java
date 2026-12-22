package org.mvel3.units;

import org.mvel3.collections.MvelIterable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Predicate;

public class ReifiableArrayList<T> extends ArrayList<T> implements MvelIterable<T>, Reifiable {

    private final String signatureKey;

    public ReifiableArrayList(String signatureKey) {
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    public ReifiableArrayList(String signatureKey, Collection<? extends T> c) {
        super(c);
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableArrayList<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableArrayList<>(signatureKey, c);
    }

    @Override
    public ReifiableArrayList<T> filter(Predicate<T> predicate) {return EagerCollectionOps.filter(this, signatureKey, predicate);}

    @Override
    public <R> ReifiableArrayList<R> map(java.util.function.Function<T, R> mapper) {
        return EagerCollectionOps.map(this, mapper);
    }

    @Override
    public <R> ReifiableArrayList<R> flatMap(java.util.function.Function<T, Iterable<R>> mapper) {
        return EagerCollectionOps.flatMap(this, mapper);
    }

    @Override
    public ReifiableArrayList<T> take(int n) {
        return EagerCollectionOps.take(this, signatureKey, n);
    }

    @Override
    public ReifiableArrayList<T> drop(int n) {
        return EagerCollectionOps.drop(this, signatureKey, n);
    }

    @Override
    public ReifiableArrayList<T> takeWhile(Predicate<T> predicate) {
        return EagerCollectionOps.takeWhile(this, signatureKey, predicate);
    }

    @Override
    public ReifiableArrayList<T> dropWhile(Predicate<T> predicate) {
        return EagerCollectionOps.dropWhile(this, signatureKey, predicate);
    }

    @Override
    public ReifiableArrayList<T> distinct() {
        return EagerCollectionOps.distinct(this, signatureKey);
    }

    @Override
    public ReifiableArrayList<T> peek(java.util.function.Consumer<T> action) {
        return EagerCollectionOps.peek(this, signatureKey, action);
    }


    @Override
    public java.util.stream.Stream<T> stream() {
        return super.stream();
    }


}
