package com.bytedesk.core.exception.handler;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(annotations = StringCodeExceptionHandler.Enabled.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class StringCodeExceptionHandler extends ApiExceptionAdvice {

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Enabled {
    }
}
