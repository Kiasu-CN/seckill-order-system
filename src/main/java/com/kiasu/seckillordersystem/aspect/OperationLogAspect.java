package com.kiasu.seckillordersystem.aspect;

import com.kiasu.seckillordersystem.annotation.OperationLog;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 操作日志切面。
 *
 * <p>统一记录标记了 {@link OperationLog} 的接口调用信息。</p>
 */
@Slf4j
@Aspect
@Component
public class OperationLogAspect {

    /**
     * 环绕增强：在目标方法执行前后记录操作日志。
     *
     * @param joinPoint    当前被拦截的方法调用
     * @param operationLog 操作日志注解
     * @return 目标方法返回值
     * @throws Throwable 目标方法执行异常
     */
    @Around("@annotation(operationLog)")
    public Object recordOperationLog(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        long startTime = System.currentTimeMillis();
        HttpServletRequest request = getCurrentRequest();

        try {
            Object result = joinPoint.proceed();
            long costTime = System.currentTimeMillis() - startTime;

            log.info("operation={}, status=success, httpMethod={}, path={}, targetMethod={}, costTime={}ms",
                    operationLog.value(),
                    getHttpMethod(request),
                    getRequestPath(request),
                    getTargetMethod(joinPoint),
                    costTime);
            return result;
        } catch (Throwable throwable) {
            long costTime = System.currentTimeMillis() - startTime;

            log.warn("operation={}, status=failed, httpMethod={}, path={}, targetMethod={}, costTime={}ms, error={}",
                    operationLog.value(),
                    getHttpMethod(request),
                    getRequestPath(request),
                    getTargetMethod(joinPoint),
                    costTime,
                    throwable.getMessage());
            throw throwable;
        }
    }

    /**
     * 获取当前 HTTP 请求。
     *
     * @return 当前 HTTP 请求；非 Web 请求场景返回 null
     */
    private HttpServletRequest getCurrentRequest() {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        return attributes.getRequest();
    }

    /**
     * 获取 HTTP 请求方法。
     *
     * @param request HTTP 请求
     * @return 请求方法
     */
    private String getHttpMethod(HttpServletRequest request) {
        if (request == null) {
            return "UNKNOWN";
        }
        return request.getMethod();
    }

    /**
     * 获取请求路径。
     *
     * @param request HTTP 请求
     * @return 请求路径
     */
    private String getRequestPath(HttpServletRequest request) {
        if (request == null) {
            return "UNKNOWN";
        }
        return request.getRequestURI();
    }

    /**
     * 获取被拦截的目标方法名。
     *
     * @param joinPoint 当前被拦截的方法调用
     * @return 类名和方法名
     */
    private String getTargetMethod(ProceedingJoinPoint joinPoint) {
        return joinPoint.getSignature().getDeclaringTypeName()
                + "#"
                + joinPoint.getSignature().getName();
    }
}
