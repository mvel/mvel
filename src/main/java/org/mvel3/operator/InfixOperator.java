package org.mvel3.operator;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface InfixOperator {
    String value();
    boolean imperfect() default false;
    Lifecycle lifecycle() default Lifecycle.AUTO;
}
