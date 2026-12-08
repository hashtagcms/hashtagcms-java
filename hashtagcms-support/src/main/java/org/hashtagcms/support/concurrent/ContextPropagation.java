package org.hashtagcms.support.concurrent;

import io.micrometer.context.ContextExecutorService;
import io.micrometer.context.ContextRegistry;
import io.micrometer.context.ContextSnapshot;
import io.micrometer.context.ContextSnapshotFactory;
import org.springframework.context.i18n.LocaleContextThreadLocalAccessor;
import org.springframework.web.context.request.RequestAttributesThreadLocalAccessor;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;

/**
 * Carries the caller's context into tasks that run on another thread.
 *
 * <p>The current site and language are read from the request (session {@code admin_site_id},
 * {@code lang_id}, and so on) through {@code RequestContextHolder}, and the signed-in user
 * through {@code SecurityContextHolder}. Those are thread-locals, so a task on another
 * (virtual) thread would otherwise see no request and fall back to site 1 / language 1.
 * Everything that hands work to another thread wraps it here, so the task sees the same
 * request attributes, locale and security context as the code that submitted it.</p>
 *
 * <p>Only use this for work the caller waits for (or that finishes inside the request).
 * Work that outlives the response must copy the values it needs instead: the servlet
 * request is recycled once the response is sent.</p>
 */
public final class ContextPropagation {

    private static final ContextSnapshotFactory FACTORY;

    static {
        ContextRegistry registry = ContextRegistry.getInstance();
        // Spring Security registers its own accessor through ServiceLoader; Spring's web and
        // locale accessors are not registered by default.
        registerIfMissing(registry, RequestAttributesThreadLocalAccessor.KEY, new RequestAttributesThreadLocalAccessor());
        registerIfMissing(registry, LocaleContextThreadLocalAccessor.KEY, new LocaleContextThreadLocalAccessor());
        FACTORY = ContextSnapshotFactory.builder().contextRegistry(registry).clearMissing(true).build();
    }

    private ContextPropagation() {
    }

    private static void registerIfMissing(ContextRegistry registry, Object key,
                                          io.micrometer.context.ThreadLocalAccessor<?> accessor) {
        boolean present = registry.getThreadLocalAccessors().stream().anyMatch(a -> a.key().equals(key));
        if (!present) {
            registry.registerThreadLocalAccessor(accessor);
        }
    }

    /** A snapshot of the current thread's context. */
    public static ContextSnapshot capture() {
        return FACTORY.captureAll();
    }

    /** Runs {@code task} with the context of the thread that calls this method. */
    public static Runnable wrap(Runnable task) {
        return capture().wrap(task);
    }

    /** Runs {@code task} with the context of the thread that calls this method. */
    public static <T> Callable<T> wrap(Callable<T> task) {
        return capture().wrap(task);
    }

    /** An executor whose tasks run with the context of the thread that submitted them. */
    public static ExecutorService wrap(ExecutorService executor) {
        return ContextExecutorService.wrap(executor, ContextPropagation::capture);
    }
}
