package com.lingying.digitalhuman.idempotent;


import com.lingying.digitalhuman.common.exception.IdempotentException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

@Aspect
@Order(1) // 确保在事务注解之前执行 (@Transactional 的 order 默认是最低优先级)
public class IdempotentAspect {

    private final RedissonClient redissonClient;
    private final IdempotentProperties properties;

    private static final SpelExpressionParser PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    // 推荐通过构造器注入，有利于在自动配置类中进行管理
    public IdempotentAspect(RedissonClient redissonClient, IdempotentProperties properties) {
        this.redissonClient = redissonClient;
        this.properties = properties;
    }

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint joinPoint, Idempotent idempotent) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        // 1. 解析 SpEL 获取动态 Key
        String dynamicKeyValue = parseSpel(idempotent.key(), method, joinPoint.getArgs());
        if (!StringUtils.hasText(dynamicKeyValue)) {
            throw new IllegalArgumentException("Idempotent key cannot be empty after SpEL evaluation");
        }

        // 2. 计算 MD5
        String md5Hex = DigestUtils.md5DigestAsHex(dynamicKeyValue.getBytes());

        // 3. 拼接 Redis Key
        String redisKey = properties.getPrefix() +
                method.getDeclaringClass().getSimpleName() + ":" +
                method.getName() + ":" + md5Hex;

        // 4. 确定锁过期时间
        long expireTime = idempotent.expireTime() != -1 ?
                idempotent.timeUnit().toMillis(idempotent.expireTime()) :
                properties.getDefaultExpireTime();

        // 5. 尝试获取锁 (非阻塞，拿不到立刻失败)
        RLock lock = redissonClient.getLock(redisKey);
        boolean isLocked = lock.tryLock(0, expireTime, TimeUnit.MILLISECONDS);

        if (!isLocked) {
            String errorMsg = StringUtils.hasText(idempotent.message()) ?
                    idempotent.message() : properties.getDefaultMessage();
            throw new IdempotentException(errorMsg);
        }

        try {
            // 6. 执行业务逻辑
            return joinPoint.proceed();
        } finally {
            // 防刷场景：不主动释放锁，让 Redis key 到期自动销毁
            // 如果是防并发场景：可以考虑在这里 unlock
        }
    }

    private String parseSpel(String spel, Method method, Object[] args) {
        if (!StringUtils.hasText(spel)) return "";
        String[] params = NAME_DISCOVERER.getParameterNames(method);
        if (params == null || params.length == 0) return spel;

        EvaluationContext context = new StandardEvaluationContext();
        for (int i = 0; i < params.length; i++) {
            context.setVariable(params[i], args[i]);
        }
        Expression expression = PARSER.parseExpression(spel);
        Object value = expression.getValue(context);
        return value != null ? value.toString() : "";
    }
}