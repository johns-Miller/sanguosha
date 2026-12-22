package com.sgs.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 静态资源 / 路由不存在（如浏览器请求了一个已不存在的 assets/xxx.css）。
     * 这类请求的 Accept 常被协商成 text/css，若再走 JSON 序列化会因「预置 Content-Type 无转换器」报错。
     * 这里直接返回 404 且不写响应体，彻底绕开内容协商与消息转换。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Void> handleNoResource(NoResourceFoundException e) {
        return ResponseEntity.notFound().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResult<Void>> handleIllegal(IllegalArgumentException e) {
        return json(ApiResult.fail(e.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResult<Void>> handleState(IllegalStateException e) {
        return json(ApiResult.fail(e.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<Void>> handleOther(Exception e) {
        log.error("未处理异常", e);
        return json(ApiResult.fail("服务器内部错误：" + e.getMessage()));
    }

    /**
     * 统一以 JSON 输出。显式指定 Content-Type，避免响应类型被请求的 Accept 头
     * （如 text/css）预置后，找不到能把 {@link ApiResult} 写成该类型的转换器。
     * 仍返回 HTTP 200、由 body.code 表达业务结果，与前端 axios 拦截器的判断保持一致。
     */
    private ResponseEntity<ApiResult<Void>> json(ApiResult<Void> body) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}