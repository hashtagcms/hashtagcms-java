package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.api.moduleloaders.ModuleLoader;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.api.moduleloaders.CustomModuleHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads a {@code Custom} module (PHP {@code ModuleLoader::getCustomModule}): when the module's
 * {@code data_handler} is {@code beanName@method} or {@code fully.qualified.Class@method}, the
 * method of that {@link CustomModuleHandler} bean is called with the module and its parsed
 * {@code service_params}, and its result becomes the module data. Without a handler the module
 * carries no data and the frontend component decides what to show. A missing bean or method,
 * or a handler that throws, leaves the data empty and is logged, as in PHP.
 */
@Slf4j
@Component
public class CustomModuleLoader implements ModuleLoader {

    @Autowired
    private LoadedModuleMapper mapper;

    @Autowired(required = false)
    private ApplicationContext applicationContext;

    @Override
    public LoadedModule load(Module module, ModuleLoaderContext context, Map<Long, Map<String, Object>> modulePropsMap, boolean isCacheDown) {
        final LoadedModule loadedModule = mapper.convertToLoadedModule(module);
        loadedModule.setModuleProps(modulePropsMap.get(module.getId()));
        String handler = module.getDataHandler();
        if (handler != null && handler.contains("@")) {
            loadedModule.setData(callHandler(handler.trim(), module));
        }
        return loadedModule;
    }

    /** Runs {@code target@method}; null when it can't be found or fails. */
    Object callHandler(String handler, Module module) {
        int at = handler.lastIndexOf('@');
        String target = handler.substring(0, at).trim();
        String methodName = handler.substring(at + 1).trim();
        if (target.isEmpty() || methodName.isEmpty() || applicationContext == null) {
            return null;
        }
        Object bean = findBean(target);
        if (bean == null) {
            log.info("CustomModuleLoader: no CustomModuleHandler bean '{}' for module {}", target, module.getAlias());
            return null;
        }
        Method method = findMethod(bean.getClass(), methodName);
        if (method == null) {
            log.info("CustomModuleLoader: method {} not found on {}", methodName, target);
            return null;
        }
        try {
            Map<String, String> params = parseParams(module.getServiceParams());
            return method.getParameterCount() == 2 ? method.invoke(bean, module, params)
                    : method.getParameterCount() == 1 ? method.invoke(bean, module)
                    : method.invoke(bean);
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            log.warn("CustomModuleLoader: {} failed: {}", handler, cause.getMessage());
            return null;
        }
    }

    private Object findBean(String target) {
        Object bean = null;
        if (applicationContext.containsBean(target)) {
            bean = applicationContext.getBean(target);
        } else {
            try {
                bean = applicationContext.getBean(Class.forName(target, false, getClass().getClassLoader()));
            } catch (ClassNotFoundException | BeansException e) {
                return null;
            }
        }
        // Only declared handlers: a module row can't reach any other bean.
        return bean instanceof CustomModuleHandler ? bean : null;
    }

    private static Method findMethod(Class<?> type, String name) {
        Method best = null;
        for (Method m : type.getMethods()) {
            if (!m.getName().equals(name) || m.getDeclaringClass() == Object.class) continue;
            Class<?>[] p = m.getParameterTypes();
            boolean fits = p.length == 0
                    || (p.length == 1 && p[0].isAssignableFrom(Module.class))
                    || (p.length == 2 && p[0].isAssignableFrom(Module.class) && p[1].isAssignableFrom(Map.class));
            if (fits && (best == null || m.getParameterCount() > best.getParameterCount())) {
                best = m;
            }
        }
        return best;
    }

    /** PHP {@code parse_str}: {@code a=1&b=two} into a map, values URL-decoded. */
    static Map<String, String> parseParams(String raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) return out;
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            String v = eq >= 0 ? pair.substring(eq + 1) : "";
            out.put(URLDecoder.decode(k, StandardCharsets.UTF_8), URLDecoder.decode(v, StandardCharsets.UTF_8));
        }
        return out;
    }
}
