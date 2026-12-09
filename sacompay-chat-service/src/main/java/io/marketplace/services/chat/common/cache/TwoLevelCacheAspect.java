package io.marketplace.services.chat.common.cache;

import io.marketplace.services.chat.config.CachePolicyProperties;
import io.marketplace.services.chat.config.CachePolicyProperties.Ttl;
import io.marketplace.services.chat.config.CacheProperties;
import io.marketplace.services.chat.service.cache.TwoLevelCacheService;
import io.marketplace.services.chat.utils.Json;

import lombok.RequiredArgsConstructor;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.Environment;
import org.springframework.expression.spel.standard.SpelExpressionParser;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.type.TypeFactory;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

@Aspect
@RequiredArgsConstructor
public class TwoLevelCacheAspect {
    private final TwoLevelCacheService twoLevelCacheService;
    private final CacheProperties cacheProperties;
    private final CachePolicyProperties cachePolicyProperties;
    private final Json json;
    private final Environment environment;
    private final SpelExpressionParser expressions = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameters = new DefaultParameterNameDiscoverer();

    @Around("@annotation(spec)")
    public Object cached(ProceedingJoinPoint call, TwoLevelCacheable spec) throws Throwable {
        if (!cacheProperties.enabled()) {
            return call.proceed();
        }
        Method method =
                AopUtils.getMostSpecificMethod(
                        ((MethodSignature) call.getSignature()).getMethod(),
                        call.getTarget().getClass());
        if (method.getReturnType() == void.class || spec.name().isBlank()) {
            throw new IllegalArgumentException("Cache requires a name and a return value");
        }
        MethodBasedEvaluationContext context =
                new MethodBasedEvaluationContext(
                        call.getTarget(), method, call.getArgs(), parameters);
        Object value = expressions.parseExpression(spec.key()).getValue(context);
        if (value == null) {
            throw new IllegalArgumentException("Cache key must not be null");
        }
        Ttl override = cachePolicyProperties.policies().get(spec.name());
        Duration l1 =
                ttl(
                        override == null ? null : override.l1Ttl(),
                        spec.l1Ttl(),
                        cacheProperties.l1Ttl());
        Duration l2 =
                ttl(
                        override == null ? null : override.l2Ttl(),
                        spec.l2Ttl(),
                        cacheProperties.l2Ttl());
        JavaType type =
                javaType(ResolvableType.forMethodReturnType(method, call.getTarget().getClass()));
        boolean optional = method.getReturnType() == Optional.class;
        if (optional) {
            type = type.containedTypeOrUnknown(0);
        }
        try {
            Object result =
                    twoLevelCacheService.getOrLoad(
                            spec.name(),
                            value,
                            type,
                            l1,
                            l2,
                            () -> {
                                try {
                                    Object loaded = call.proceed();
                                    return optional ? ((Optional<?>) loaded).orElse(null) : loaded;
                                } catch (RuntimeException | Error e) {
                                    throw e;
                                } catch (Throwable e) {
                                    throw new OriginFailure(e);
                                }
                            });
            return optional ? Optional.ofNullable(result) : result;
        } catch (OriginFailure e) {
            throw e.getCause();
        }
    }

    private Duration ttl(Duration override, String annotation, Duration fallback) {
        Duration result =
                override != null
                        ? override
                        : annotation.isBlank()
                                ? fallback
                                : DurationStyle.detectAndParse(
                                        environment.resolveRequiredPlaceholders(annotation));
        if (result.isNegative() || result.isZero() || result.toMillis() == 0) {
            throw new IllegalArgumentException("Cache TTL must be at least one millisecond");
        }
        return result;
    }

    private JavaType javaType(ResolvableType type) {
        Class<?> raw = type.resolve();
        if (raw == null) {
            throw new IllegalArgumentException("Cached methods require a resolved DTO return type");
        }
        TypeFactory factory = json.mapper.getTypeFactory();
        if (type.isArray()) {
            return factory.constructArrayType(javaType(type.getComponentType()));
        }
        if (!type.hasGenerics()) {
            return factory.constructType(raw);
        }
        return factory.constructParametricType(
                raw,
                Arrays.stream(type.getGenerics()).map(this::javaType).toArray(JavaType[]::new));
    }

    private static final class OriginFailure extends RuntimeException {
        OriginFailure(Throwable cause) {
            super(cause);
        }
    }
}
