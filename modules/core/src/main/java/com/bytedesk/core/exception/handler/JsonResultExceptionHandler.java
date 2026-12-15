package com.bytedesk.core.exception.handler;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.bytedesk.core.exception.ApiException;
import com.bytedesk.core.utils.JsonResult;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestControllerAdvice(annotations = JsonResultExceptionHandler.Enabled.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class JsonResultExceptionHandler {

    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Enabled {
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<JsonResult<Map<String, String>>> api(ApiException exception) {
        return ResponseEntity.status(exception.status())
                .body(JsonResult.error(exception.getMessage(), exception.status(),
                        Map.of("errorCode", exception.code())));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<JsonResult<Boolean>> invalid(Exception exception) {
        return ResponseEntity.badRequest().body(JsonResult.error("请求格式或参数不合法", 400));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<JsonResult<Boolean>> unexpected(Exception exception) {
        // 仅记录简单类名会丢失根因（如具体的约束名 / 违反的 SQL），排障时必须能看到完整堆栈
        log.error("Request failed ({})", exception.getClass().getName(), exception);
        return ResponseEntity.internalServerError().body(JsonResult.error("服务处理失败，请稍后重试", 500));
    }
}
