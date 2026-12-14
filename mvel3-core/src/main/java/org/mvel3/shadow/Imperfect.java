package org.mvel3.shadow;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Imperfect {
    boolean certainty() default false;
    boolean probability() default false;
    Class<?>[] dimensions() default {};
}
