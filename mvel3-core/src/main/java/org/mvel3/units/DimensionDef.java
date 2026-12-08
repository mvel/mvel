package org.mvel3.units;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DimensionDef {
    Class<? extends Dimension>[] numerator();
    Class<? extends Dimension>[] denominator() default {};
}
