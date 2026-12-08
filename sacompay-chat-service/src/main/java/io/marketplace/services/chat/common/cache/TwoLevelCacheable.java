package io.marketplace.services.chat.common.cache;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TwoLevelCacheable {
    String name();

    String key();

    String l1Ttl() default "";

    String l2Ttl() default "";
}
