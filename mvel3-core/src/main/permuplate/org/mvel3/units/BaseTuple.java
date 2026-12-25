package org.mvel3.units;

import org.mvel.permuplate.Permute;
import org.mvel.permuplate.PermuteBody;
import org.mvel.permuplate.PermuteDeclr;
import org.mvel.permuplate.PermuteExtendsChain;
import org.mvel.permuplate.PermuteParam;
import org.mvel.permuplate.PermuteTypeParam;
import org.mvel.permuplate.PermuteValue;

public abstract class BaseTuple implements Reifiable {
    protected int size;
    protected String signatureKey = "";

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(int index) {
        throw new IndexOutOfBoundsException(index);
    }

    public <T> T get(String name) {
        if (name == null || name.length() != 1) {
            throw new IllegalArgumentException("Invalid tuple field name: " + name);
        }
        int index = name.charAt(0) - 'a';
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("No field '" + name + "' in Tuple" + size);
        }
        return get(index);
    }

    @SuppressWarnings("unchecked")
    public <T> void set(int index, T t) {
        throw new IndexOutOfBoundsException(index);
    }

    public int size() {
        return size;
    }

    @SuppressWarnings({"unchecked", "varargs"})
    public <T> T as(T... v) {
        Class<T> clazz = (Class<T>) v.getClass().getComponentType();
        try {
            Object[] args = new Object[size()];
            for (int i = 0; i < size(); i++) {
                args[i] = get(i);
            }
            for (java.lang.reflect.Constructor<?> ctor : clazz.getDeclaredConstructors()) {
                if (ctor.getParameterCount() == size()) {
                    ctor.setAccessible(true);
                    return (T) ctor.newInstance(args);
                }
            }
            throw new IllegalArgumentException(
                    "No constructor with " + size() + " parameters found on " + clazz.getName());
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("as() projection failed for " + clazz.getName(), e);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BaseTuple t)) return false;
        if (size != t.size) return false;
        for (int i = 0; i < size; i++) {
            if (!java.util.Objects.equals(get(i), t.get(i))) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        Object[] args = new Object[size];
        for (int i = 0; i < size; i++) args[i] = get(i);
        return java.util.Objects.hash(args);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < size; i++) {
            if (i > 0) sb.append(", ");
            sb.append((Object) get(i));
        }
        sb.append(")");
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    public static <T extends BaseTuple> T withKey(T tuple, String key) {
        tuple.signatureKey = key != null ? key : "";
        return tuple;
    }

    @SuppressWarnings("unchecked")
    static <F> F unchecked(Object o) {
        return (F) o;
    }

    public static class Tuple0 extends BaseTuple {
        public Tuple0() {
            this.size = 0;
        }

        @Override
        public <T> T get(int index) {
            throw new IndexOutOfBoundsException(index);
        }

        @Override
        public <T> void set(int index, T t) {
            throw new IndexOutOfBoundsException(index);
        }
    }

    @Permute(varName = "i", from = "2", to = "8", className = "Tuple${i}",
             inline = true, keepTemplate = true)
    @PermuteExtendsChain
    public static class Tuple1<
            @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A>
            extends BaseTuple {

        @PermuteDeclr(type = "${alpha(i)}", name = "${lower(i)}")
        protected A a;

        @PermuteValue(index = 0, value = "${i}")
        public Tuple1() {
            this.size = 1;
        }

        @PermuteValue(index = 1, value = "${i}")
        public Tuple1(
                @PermuteParam(varName = "k", from = "1", to = "${i}",
                              type = "${alpha(k)}", name = "${lower(k)}") A a) {
            this.a = a;
            this.size = 1;
        }

        @PermuteDeclr(type = "${alpha(i)}", name = "get${alpha(i)}")
        public A getA() {
            return a;
        }

        @PermuteDeclr(type = "", name = "set${alpha(i)}")
        public void setA(@PermuteDeclr(type = "${alpha(i)}", name = "${lower(i)}") A a) {
            this.a = a;
        }

        @PermuteBody(body = "{ if (index == ${i-1}) return unchecked(${lower(i)}); return super.get(index); }")
        @Override
        public <T> T get(int index) {
            if (index == 0)
                return unchecked(a);
            return super.get(index);
        }

        @PermuteBody(body = "{ if (index == ${i-1}) { ${lower(i)} = unchecked(t); return; } super.set(index, t); }")
        @Override
        public <T> void set(int index, T t) {
            if (index == 0) {
                a = unchecked(t);
                return;
            }
            super.set(index, t);
        }

        @PermuteBody(body = "{ return fn.apply(${typeArgList(1, i, 'lower')}); }")
        public <R> R map(
                @PermuteDeclr(type = "Function${i}<${typeArgList(1, i, 'alpha')}, R>", name = "fn")
                Function1<A, R> fn) {
            return fn.apply(a);
        }

        @PermuteBody(body = "{ return pred.test(${typeArgList(1, i, 'lower')}); }")
        public boolean test(
                @PermuteDeclr(type = "Predicate${i}<${typeArgList(1, i, 'alpha')}>", name = "pred")
                Predicate1<A> pred) {
            return pred.test(a);
        }

        @PermuteBody(body = "{ consumer.accept(${typeArgList(1, i, 'lower')}); }")
        public void apply(
                @PermuteDeclr(type = "Consumer${i}<${typeArgList(1, i, 'alpha')}>", name = "consumer")
                Consumer1<A> consumer) {
            consumer.accept(a);
        }

    }
}
