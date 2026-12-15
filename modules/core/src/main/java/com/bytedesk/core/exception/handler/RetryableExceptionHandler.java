package com.bytedesk.core.exception.handler;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(annotations = RetryableExceptionHandler.Enabled.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RetryableExceptionHandler extends ApiExceptionAdvice {

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Enabled {
    }

    @Override
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, Object>> invalid(Exception exception) {
        return ResponseEntity.badRequest().body(body("BAD_REQUEST", "请求参数有误", false));
    }

    @Override
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> unexpected(Exception exception) {
        return ResponseEntity.internalServerError().body(body("INTERNAL_ERROR",
                exception.getMessage() == null ? "服务器内部错误" : exception.getMessage(), false));
    }

    @Override
    protected Map<String, Object> body(String code, String message, boolean retryable) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("code", code);
        result.put("message", message);
        result.put("retryable", retryable);
        return result;
    }
}
