package com.lingying.digitalhuman.tmpfeaturelimit;

import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Objects;

/**
 * 判断接口调用是否算“成功”，用于成功后扣次。
 */
public final class TmpFeatureLimitResultSupport {

    private TmpFeatureLimitResultSupport() {
    }

    public static boolean isBusinessSuccess(Object result) {
        if (result instanceof R<?> response) {
            return Objects.equals(ResultCodeEnum.SUCCESS.getCode(), response.getCode());
        }
        return true;
    }

    public static boolean isReactiveStream(Object result) {
        return result instanceof Flux<?> || result instanceof Mono<?>;
    }

    public static <T> Flux<T> wrapFlux(Flux<T> flux, Runnable onSuccess) {
        return flux.doOnComplete(onSuccess);
    }

    public static <T> Mono<T> wrapMono(Mono<T> mono, Runnable onSuccess) {
        return mono.doOnSuccess(value -> onSuccess.run());
    }

    public static Object wrapReactiveIfNeeded(Object result, Runnable onSuccess) {
        if (result instanceof Flux<?> flux) {
            return wrapFlux((Flux<Object>) flux, onSuccess);
        }
        if (result instanceof Mono<?> mono) {
            return wrapMono((Mono<Object>) mono, onSuccess);
        }
        return result;
    }
}
