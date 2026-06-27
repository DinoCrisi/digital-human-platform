package com.lingying.digitalhuman.tmpfeaturelimit;

import com.lingying.digitalhuman.common.enums.ResultCodeEnum;
import com.lingying.digitalhuman.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Slf4j
@Aspect
@Order(2)
@RequiredArgsConstructor
public class TmpFeatureLimitAspect {

    private final TmpFeatureLimitProperties properties;
    private final TmpFeatureLimitOperations operations;
    private final TmpFeatureLimitUserIdProvider userIdProvider;
    private final TmpFeatureLimitBypassTokenService bypassTokenService;

    @Around("@annotation(limit)")
    public Object around(ProceedingJoinPoint joinPoint, TmpFeatureLimit limit) throws Throwable {
        if (!properties.isEnabled()) {
            return joinPoint.proceed();
        }

        Long userId = userIdProvider.getCurrentUserId();
        if (userId == null) {
            return joinPoint.proceed();
        }

        String featureCode = limit.featureCode();
        operations.ensureRecord(userId, featureCode);

        if (shouldBypass(userId, featureCode)) {
            // 销售创作台链路豁免：不拦截上限，也不扣次（扣次集中在最终步骤）。
            return joinPoint.proceed();
        }

        if (!operations.hasRemaining(userId, featureCode)) {
            throw BusinessException.build(ResultCodeEnum.FEATURE_LIMIT_EXCEEDED);
        }

        if (limit.consumeMode() == ConsumeMode.CHECK_ONLY) {
            return joinPoint.proceed();
        }

        Object result = joinPoint.proceed();

        Runnable consumeOnSuccess = () -> consumeOnceQuietly(userId, featureCode);

        if (TmpFeatureLimitResultSupport.isReactiveStream(result)) {
            return TmpFeatureLimitResultSupport.wrapReactiveIfNeeded(result, consumeOnSuccess);
        }

        if (TmpFeatureLimitResultSupport.isBusinessSuccess(result)) {
            consumeOnSuccess.run();
        }
        return result;
    }

    private boolean shouldBypass(Long userId, String featureCode) {
        if (userId == null || bypassTokenService == null || !bypassTokenService.isEnabled()) {
            return false;
        }
        Object request = currentRequest();
        if (request == null) {
            return false;
        }
        String token = invokeStringMethod(request, "getHeader",
                new Class[]{String.class},
                new Object[]{TmpFeatureLimitBypassTokenService.HEADER_TOKEN});
        if (token == null || token.isBlank()) {
            return false;
        }
        String path = normalizeRequestPath(request);
        if (path == null || path.isBlank()) {
            return false;
        }
        return bypassTokenService.shouldBypass(token, userId, path, featureCode);
    }

    private static Object currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return null;
        }
        return servletAttrs.getRequest();
    }

    private static String invokeStringMethod(Object target, String methodName, Class<?>[] types, Object[] args) {
        try {
            Object value = target.getClass().getMethod(methodName, types).invoke(target, args);
            return value == null ? null : String.valueOf(value);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 统一白名单匹配路径：优先使用 servletPath；若无则使用 requestURI 去掉 contextPath 前缀。
     */
    private static String normalizeRequestPath(Object request) {
        String servletPath = invokeStringMethod(request, "getServletPath", new Class[0], new Object[0]);
        if (servletPath != null && !servletPath.isBlank()) {
            return servletPath;
        }
        String requestUri = invokeStringMethod(request, "getRequestURI", new Class[0], new Object[0]);
        if (requestUri == null || requestUri.isBlank()) {
            return requestUri;
        }
        String contextPath = invokeStringMethod(request, "getContextPath", new Class[0], new Object[0]);
        if (contextPath != null && !contextPath.isBlank() && requestUri.startsWith(contextPath)) {
            String normalized = requestUri.substring(contextPath.length());
            return normalized.isBlank() ? "/" : normalized;
        }
        return requestUri;
    }

    private void consumeOnceQuietly(Long userId, String featureCode) {
        boolean consumed = operations.tryConsumeOnce(userId, featureCode);
        if (!consumed) {
            log.warn("TmpFeatureLimit consume skipped after success: userId={}, featureCode={}",
                    userId, featureCode);
        }
    }
}
