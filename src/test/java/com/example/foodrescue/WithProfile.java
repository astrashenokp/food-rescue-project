package com.example.foodrescue;

import org.springframework.security.test.context.support.WithSecurityContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@WithSecurityContext(factory = WithProfileSecurityContextFactory.class)
public @interface WithProfile {

    String username();

    String role();

    String profileId() default "";

    String userId();
}
