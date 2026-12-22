package org.mvel3.units;

import org.mvel3.collections.MvelIterable;

import java.util.Collection;
import java.util.HashSet;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public class ReifiableHashSet<T> extends HashSet<T> implements MvelIterable<T>, Reifiable {

    private final String signatureKey;

    public ReifiableHashSet(String signatureKey) {
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    public ReifiableHashSet(String signatureKey, Collection<? extends T> c) {
        super(c);
        java.util.Objects.requireNonNull(signatureKey, "signatureKey");
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableHashSet<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableHashSet<>(signatureKey, c);
    }

    @Override
    public ReifiableArrayList<T> filter(Predicate<T> p)                  {return EagerCollectionOps.filter(this, signatureKey, p);}

    @Override
    public <R> ReifiableArrayList<R> map(Function<T, R> f)               {return EagerCollectionOps.map(this, f);}

    @Override
    public <R> ReifiableArrayList<R> flatMap(Function<T, Iterable<R>> f) {return EagerCollectionOps.flatMap(this, f);}

    @Override
    public ReifiableArrayList<T> take(int n)                             {return EagerCollectionOps.take(this, signatureKey, n);}

    @Override
    public ReifiableArrayList<T> drop(int n)                             {return EagerCollectionOps.drop(this, signatureKey, n);}

    @Override
    public ReifiableArrayList<T> takeWhile(Predicate<T> p)               {return EagerCollectionOps.takeWhile(this, signatureKey, p);}

    @Override
    public ReifiableArrayList<T> dropWhile(Predicate<T> p)               {return EagerCollectionOps.dropWhile(this, signatureKey, p);}

    @Override
    public ReifiableArrayList<T> distinct()                              {return EagerCollectionOps.distinct(this, signatureKey);}

    @Override
    public ReifiableArrayList<T> peek(Consumer<T> a)                     {return EagerCollectionOps.peek(this, signatureKey, a);}

    @Override
    public java.util.stream.Stream<T> stream()                           {return super.stream();}

}
