package com.lingying.digitalhuman.web.config;

import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.domain.R;
import org.jetbrains.annotations.NotNull;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 统一接口响应
 *
 * @since: 2026/4/29
 */
@RestControllerAdvice(basePackages = "com.lingying.digitalhuman.web.controller")
public class GlobalResponseAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, @NotNull Class converterType) {
        Class<?> returnClass = returnType.getParameterType();
        if (R.class.isAssignableFrom(returnClass)) {
            return false;
        }
        if (reactor.core.publisher.Flux.class.isAssignableFrom(returnType.getParameterType())) {
            return false;
        }
        // SSE 流式接口不能包装为统一 R 响应
        if (SseEmitter.class.isAssignableFrom(returnClass)) {
            return false;
        }
        return true;
    }


    @Override
    public Object beforeBodyWrite(Object body, @NotNull MethodParameter returnType, @NotNull MediaType selectedContentType, Class<? extends HttpMessageConverter<?>> selectedConverterType, ServerHttpRequest request, ServerHttpResponse response) {

        if (body instanceof String) {
            return JSON.toJSONString(R.ok(body));
        }

        return R.ok(body);
    }
}
