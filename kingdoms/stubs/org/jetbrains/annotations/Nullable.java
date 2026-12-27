package org.jetbrains.annotations;

import java.lang.annotation.*;

// только для компиляции кода War n Taxes, в jar не попадает
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD, ElementType.FIELD, ElementType.PARAMETER, ElementType.LOCAL_VARIABLE, ElementType.TYPE_USE})
public @interface Nullable {
    String value() default "";
}
