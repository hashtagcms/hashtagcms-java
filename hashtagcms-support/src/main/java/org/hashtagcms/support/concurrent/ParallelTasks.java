package org.hashtagcms.support.concurrent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;

/**
 * Runs a batch of independent tasks and waits for all of them: in parallel on virtual threads
 * (at most {@code maxParallel} at once), or one after the other when {@code parallel} is false
 * (SQLite takes one writer at a time, so its callers pass false).
 *
 * <p>Each task runs with the caller's request, locale and security context
 * ({@link ContextPropagation}). Results come back in the order of the tasks. A failing task
 * does not stop the others; its exception is rethrown by {@link Result#get()}.</p>
 */
public final class ParallelTasks {

    private ParallelTasks() {
    }

    /** The outcome of one task. */
    public record Result<T>(T value, Exception error) {
        public T get() throws Exception {
            if (error != null) {
                throw error;
            }
            return value;
        }

        public boolean ok() {
            return error == null;
        }
    }

    public static <T> List<Result<T>> runAll(List<? extends Callable<T>> tasks, boolean parallel, int maxParallel) {
        List<Result<T>> results = new ArrayList<>(tasks.size());
        if (!parallel || tasks.size() < 2) {
            for (Callable<T> task : tasks) {
                results.add(call(task));
            }
            return results;
        }
        Semaphore permits = new Semaphore(Math.max(1, maxParallel));
        try (ExecutorService threads = Executors.newThreadPerTaskExecutor(
                Thread.ofVirtual().name("htcms-parallel-", 0).factory())) {
            List<Future<Result<T>>> futures = new ArrayList<>(tasks.size());
            for (Callable<T> task : tasks) {
                Callable<T> withContext = ContextPropagation.wrap(task);
                futures.add(threads.submit(() -> {
                    permits.acquire();
                    try {
                        return call(withContext);
                    } finally {
                        permits.release();
                    }
                }));
            }
            for (Future<Result<T>> f : futures) {
                try {
                    results.add(f.get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    results.add(new Result<>(null, e));
                } catch (ExecutionException e) {
                    Exception cause = e.getCause() instanceof Exception ex ? ex : e;
                    results.add(new Result<>(null, cause));
                }
            }
        }
        return results;
    }

    private static <T> Result<T> call(Callable<T> task) {
        try {
            return new Result<>(task.call(), null);
        } catch (Exception e) {
            return new Result<>(null, e);
        }
    }
}
