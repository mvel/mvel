package org.mvel3.oopath;

public final class OOPath {

    private OOPath() {}

    @SuppressWarnings({"unchecked", "varargs"})
    public static <A> PathBuilder1<A> query(A... v) {
        return new PathBuilder1<>(new java.util.ArrayList<>());
    }
}
