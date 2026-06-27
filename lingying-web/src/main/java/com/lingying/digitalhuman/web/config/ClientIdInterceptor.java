package com.lingying.digitalhuman.web.config;

import com.alibaba.fastjson.JSON;
import com.lingying.digitalhuman.common.domain.R;
import com.lingying.digitalhuman.common.utils.BaseContextHandler;
import com.lingying.digitalhuman.web.utils.SecurityUtils;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class ClientIdInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {

        // 【核心修复】：放行异步调度，防止 SSE 超时重分发时重复拦截
        if (DispatcherType.ASYNC.equals(request.getDispatcherType())) {
            return true;
        }

        // 1. 从 Header 中获取 Client-Id
        String clientId = request.getHeader("Client-Id");

        // SSE 建连放行必填校验，但若带了 Client-Id 则写入上下文，与 getSseId() 规则对齐
        if (request.getRequestURI().contains("/api/sse")) {
            if (clientId != null && !clientId.isEmpty()) {
                SecurityUtils.setClientId(clientId);
            }
            return true;
        }

        // 2. 简单的逻辑校验
        if (clientId == null || clientId.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(JSON.toJSONString(R.fail("请求头没有携带ClientId")));
            return false; // 停止请求继续向下传递
        }

        // 3. 将其存入 Request 作用域
        request.setAttribute("validatedClientId", clientId);
        SecurityUtils.setClientId(clientId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        BaseContextHandler.clear();
    }
}