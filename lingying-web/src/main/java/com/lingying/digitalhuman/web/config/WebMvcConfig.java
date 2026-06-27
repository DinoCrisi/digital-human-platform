package com.lingying.digitalhuman.web.config;

import cn.dev33.satoken.filter.SaServletFilter;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.util.SaResult;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * WebMvc 配置：拦截器、跨域、过滤器
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${spring.profiles.active:prod}")
    private String activeProfile;

    /**
     * 1. 注册 Sa-Token 全局过滤器 (Spring Boot 3 强制建议)
     */
    @Bean
    public SaServletFilter getSaServletFilter() {
        return new SaServletFilter()
                .addInclude("/**")
                .addExclude("/favicon.ico", "/doc.html", "/webjars/**", "/v3/api-docs/**")
                .setAuth(obj -> {
                    // 这里可以做一些前置校验
                })
                .setError(e -> {
                    return SaResult.error(e.getMessage());
                });
    }

    /**
     * 2. 注册 Sa-Token 路由拦截器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        // 注册 ClientId 拦截器
        registry.addInterceptor(new ClientIdInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns(getIgnorePaths());

        // 核心修复：使用匿名内部类包装 SaInterceptor，放行 ASYNC 类型的请求
        registry.addInterceptor(new HandlerInterceptor() {

                    // 原始的 SaToken 拦截逻辑
                    private final SaInterceptor delegate = new SaInterceptor(handler -> {
                        // ---- 开发环境特供：自动登录逻辑 ----
                        if ("dev".equals(activeProfile)) {
                            if (!StpUtil.isLogin()) {
                                StpUtil.logout();
                                StpUtil.login(1);
                                System.out.println(">>> [Dev Mode] 自动注入默认用户会话, ID: 1");
                            }
                            return;
                        }
                        // ---- 路由权限校验 ----
                        StpUtil.checkLogin();
                    });

                    @Override
                    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
                        // 【核心修复】：如果是 Tomcat 异步请求超时引起的内部重发，直接放行，避免丢失 SaToken 上下文
                        if (DispatcherType.ASYNC.equals(request.getDispatcherType())) {
                            return true;
                        }
                        // 正常的请求走 SaToken 鉴权
                        return delegate.preHandle(request, response, handler);
                    }
                })
                .addPathPatterns("/**")
                .excludePathPatterns(getIgnorePaths());
    }

    /**
     * 3. 配置跨域处理 (CORS)
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowCredentials(true)
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("*");
    }

    /**
     * 定义放行的白名单路径
     */
    private List<String> getIgnorePaths() {
        return List.of(
                "/auth/login",
                "/auth/code",
                "/favicon.ico",
                "/error", // 拦截器将直接忽略 /error 转发，避免报错
                "/static/**",
                "/doc.html",
                "/webjars/**",
                "/v3/api-docs/**",
                "/swagger-resources/**",
                "/duix/**"
        );
    }

    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        // 1. 解决超时问题：将异步请求（如 SSE Flux）的超时时间设置为 5 分钟 (300,000 毫秒)
        configurer.setDefaultTimeout(300000L);

        // 2. 解决日志警告问题：配置专门的异步线程池，替换掉性能极差的默认 SimpleAsyncTaskExecutor
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(20);
        executor.setMaxPoolSize(100);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("sse-async-");
        executor.initialize();
        configurer.setTaskExecutor(executor);
    }
}