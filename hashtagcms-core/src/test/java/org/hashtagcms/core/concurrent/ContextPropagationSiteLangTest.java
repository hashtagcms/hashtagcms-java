package org.hashtagcms.core.concurrent;

import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.eloquent.scope.SiteScope;
import org.hashtagcms.support.concurrent.ParallelTasks;
import org.hashtagcms.support.config.MultiThreadingConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Many "requests" for different sites and languages hand work to the shared executor (and to
 * ParallelTasks) at the same time: every task must see its own request's site, language,
 * locale and user, never another request's, and a task with no request falls back to the
 * defaults (site 1, language 1).
 */
class ContextPropagationSiteLangTest {

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
        LocaleContextHolder.resetLocaleContext();
        SecurityContextHolder.clearContext();
    }

    private static ExecutorService executor(boolean virtual) {
        MultiThreadingConfig config = new MultiThreadingConfig();
        ReflectionTestUtils.setField(config, "threadPoolSize", 4);
        ReflectionTestUtils.setField(config, "virtual", virtual);
        return config.executorService();
    }

    /** Simulates one request: session site/lang, locale and user bound to the current thread. */
    private static void bindRequest(long siteId, long langId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(SiteScope.SESSION_ATTRIBUTE, siteId);
        session.setAttribute("lang_id", langId);
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        LocaleContextHolder.setLocale(Locale.forLanguageTag("x-s" + siteId));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user" + siteId, null, List.of()));
    }

    private static String seen(long expectedSite) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return SiteScope.currentSiteId() + "/" + LangScope.currentLangId() + "/"
                + LocaleContextHolder.getLocale().toLanguageTag() + "/" + (auth == null ? "-" : auth.getName());
    }

    private static String expected(long site) {
        return site + "/" + (site + 100) + "/x-s" + site + "/user" + site;
    }

    @Test
    void virtualThreadExecutorKeepsEachRequestsSiteAndLanguage() throws Exception {
        runConcurrentRequests(executor(true));
    }

    @Test
    void platformThreadExecutorKeepsEachRequestsSiteAndLanguage() throws Exception {
        runConcurrentRequests(executor(false));
    }

    private void runConcurrentRequests(ExecutorService executor) throws Exception {
        int requests = 12;
        int tasksPerRequest = 20;
        CountDownLatch start = new CountDownLatch(1);
        ConcurrentLinkedQueue<String> mismatches = new ConcurrentLinkedQueue<>();
        List<Thread> threads = new ArrayList<>();
        try {
            for (int r = 1; r <= requests; r++) {
                long site = r;
                Thread t = Thread.ofPlatform().start(() -> {
                    try {
                        bindRequest(site, site + 100);
                        start.await();
                        List<Callable<String>> tasks = new ArrayList<>();
                        for (int i = 0; i < tasksPerRequest; i++) {
                            tasks.add(() -> {
                                Thread.sleep(1); // let tasks of different requests interleave
                                return seen(site);
                            });
                        }
                        for (Future<String> f : executor.invokeAll(tasks)) {
                            if (!expected(site).equals(f.get())) {
                                mismatches.add("request " + site + " saw " + f.get());
                            }
                        }
                    } catch (Exception e) {
                        mismatches.add("request " + site + " failed: " + e);
                    } finally {
                        clear();
                    }
                });
                threads.add(t);
            }
            start.countDown();
            for (Thread t : threads) {
                t.join();
            }
            assertThat(mismatches).isEmpty();

            // No request on the submitting thread: the task sees none either (defaults), even on a reused thread.
            assertThat(executor.submit(() -> seen(0)).get()).isEqualTo("1/1/" + Locale.getDefault().toLanguageTag() + "/-");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void parallelTasksKeepTheCallersSiteAndLanguage() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ConcurrentLinkedQueue<String> mismatches = new ConcurrentLinkedQueue<>();
        List<Thread> threads = new ArrayList<>();
        for (int r = 1; r <= 6; r++) {
            long site = r;
            threads.add(Thread.ofPlatform().start(() -> {
                try {
                    bindRequest(site, site + 100);
                    start.await();
                    List<Callable<String>> tasks = new ArrayList<>();
                    for (int i = 0; i < 10; i++) {
                        tasks.add(() -> seen(site));
                    }
                    for (var result : ParallelTasks.runAll(tasks, true, 3)) {
                        if (!expected(site).equals(result.get())) {
                            mismatches.add("request " + site + " saw " + result.get());
                        }
                    }
                } catch (Exception e) {
                    mismatches.add("request " + site + " failed: " + e);
                } finally {
                    clear();
                }
            }));
        }
        start.countDown();
        for (Thread t : threads) {
            t.join();
        }
        assertThat(mismatches).isEmpty();
    }

    @Test
    void parallelTasksRunSequentiallyWhenAskedAndKeepOrderAndErrors() {
        List<Callable<Integer>> tasks = List.of(() -> 1, () -> { throw new IllegalStateException("boom"); }, () -> 3);
        for (boolean parallel : new boolean[]{true, false}) {
            var results = ParallelTasks.runAll(tasks, parallel, 2);
            assertThat(results.get(0).value()).isEqualTo(1);
            assertThat(results.get(1).ok()).isFalse();
            assertThat(results.get(1).error()).hasMessage("boom");
            assertThat(results.get(2).value()).isEqualTo(3);
        }
    }
}
