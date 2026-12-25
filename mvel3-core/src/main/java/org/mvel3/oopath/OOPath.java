package org.mvel3.oopath;

public final class OOPath {

    private OOPath() {}

    @SuppressWarnings({"unchecked", "varargs"})
    public static <A> PathBuilders.PathBuilder1<A> query(A... v) {
        return new PathBuilders.PathBuilder1<>(new java.util.ArrayList<>());
    }
}
