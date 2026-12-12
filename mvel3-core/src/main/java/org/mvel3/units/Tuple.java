package org.mvel3.units;

public sealed interface Tuple extends Reifiable permits Tuple2, Tuple3, Tuple4, Tuple5, Tuple6, Tuple7, Tuple8 {
    int arity();

    Object component(int index);

    String signatureKey();
}
