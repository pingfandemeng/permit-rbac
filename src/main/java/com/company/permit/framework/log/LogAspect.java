package com.company.permit.framework.log;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.permit.framework.util.IpUtils;
import com.company.permit.framework.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LogAspect {

    private static final Set<String> SENSITIVE = new HashSet<>();

    static {
        SENSITIVE.add("password");
        SENSITIVE.add("oldPassword");
        SENSITIVE.add("newPassword");
        SENSITIVE.add("confirmPassword");
        SENSITIVE.add("token");
        SENSITIVE.add("captcha");
        SENSITIVE.add("captchaCode");
        SENSITIVE.add("appSecret");
        SENSITIVE.add("secret");
        // 参数配置可能包含默认密码；正常修改路径会用 LogChangeContext 提供已脱敏的前后值。
        SENSITIVE.add("configValue");
    }

    private final OperLogWriter operLogWriter;

    @Around("@annotation(operLog)")
    public Object around(ProceedingJoinPoint point, Log operLog) throws Throwable {
        long start = System.currentTimeMillis();
        LogChangeContext.clear();
        OperLogBO bo = new OperLogBO();
        bo.setTitle(operLog.title());
        bo.setOperType(operLog.operType().getCode());
        bo.setMethod(point.getSignature().getDeclaringTypeName() + "." + point.getSignature().getName());
        bo.setOperName(SecurityUtils.getUsername());
        bo.setTraceId(TraceIdHolder.get());
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        HttpServletRequest request = null;
        if (attrs != null) {
            request = attrs.getRequest();
            bo.setOperIp(IpUtils.getIp(request));
        }
        try {
            Object result = point.proceed();
            bo.setStatus("0");
            return result;
        } catch (Throwable ex) {
            bo.setStatus("1");
            bo.setErrorMsg(StrUtil.sub(ex.getMessage(), 0, 1800));
            throw ex;
        } finally {
            bo.setOperParam(buildParams(point));
            bo.setCostTime(System.currentTimeMillis() - start);
            try {
                operLogWriter.writeAsync(bo);
            } catch (Exception e) {
                log.warn("写入操作日志失败", e);
            } finally {
                LogChangeContext.clear();
            }
        }
    }

    private String buildParams(ProceedingJoinPoint point) {
        try {
            Map<String, Object> map = new LinkedHashMap<>();
            LogChangeContext.Change change = LogChangeContext.get();
            if (change != null) {
                map.put("before", change.getBefore());
                map.put("after", change.getAfter());
            } else {
                MethodSignature signature = (MethodSignature) point.getSignature();
                String[] names = signature.getParameterNames();
                Object[] args = point.getArgs();
                if (names != null) {
                    for (int i = 0; i < names.length && i < args.length; i++) {
                        Object arg = args[i];
                        if (arg instanceof HttpServletRequest || arg instanceof HttpServletResponse || arg instanceof MultipartFile) {
                            continue;
                        }
                        map.put(names[i], mask(arg));
                    }
                }
            }
            String json = JSONUtil.toJsonStr(map);
            if (json != null && json.length() > 2000) {
                json = StrUtil.sub(json, 0, 2000);
            }
            return json;
        } catch (Exception e) {
            return "";
        }
    }

    private Object mask(Object arg) {
        if (arg == null) {
            return null;
        }
        try {
            String json = JSONUtil.toJsonStr(arg);
            if (json != null && json.trim().startsWith("[")) {
                return maskNode(JSONUtil.parseArray(json));
            }
            return maskNode(JSONUtil.parseObj(json));
        } catch (Exception e) {
            return String.valueOf(arg);
        }
    }

    private Object maskNode(Object node) {
        if (node instanceof JSONObject) {
            JSONObject obj = (JSONObject) node;
            for (String key : new ArrayList<>(obj.keySet())) {
                if (SENSITIVE.contains(key)) {
                    obj.put(key, "******");
                } else {
                    obj.put(key, maskNode(obj.get(key)));
                }
            }
            return obj;
        }
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.size(); i++) {
                array.put(i, maskNode(array.get(i)));
            }
            return array;
        }
        return node;
    }
}
