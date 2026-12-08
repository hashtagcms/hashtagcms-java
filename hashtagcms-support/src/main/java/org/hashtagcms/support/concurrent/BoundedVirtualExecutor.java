package org.hashtagcms.support.concurrent;

import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * One virtual thread per task, with at most {@code maxConcurrent} tasks running at once.
 *
 * <p>Virtual threads are cheap, so there is no pool to size; the limit only stops a burst of
 * page modules from asking the database pool for more connections than it has. A task that
 * has to wait parks its virtual thread, which costs no platform thread.</p>
 */
public class BoundedVirtualExecutor extends AbstractExecutorService {

    private final ExecutorService delegate;
    private final Semaphore permits;

    public BoundedVirtualExecutor(String namePrefix, int maxConcurrent) {
        ThreadFactory factory = Thread.ofVirtual().name(namePrefix, 0).factory();
        this.delegate = Executors.newThreadPerTaskExecutor(factory);
        this.permits = maxConcurrent > 0 ? new Semaphore(maxConcurrent) : null;
    }

    @Override
    public void execute(Runnable command) {
        if (permits == null) {
            delegate.execute(command);
            return;
        }
        delegate.execute(() -> {
            try {
                permits.acquire();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for an executor slot", e);
            }
            try {
                command.run();
            } finally {
                permits.release();
            }
        });
    }

    @Override
    public void shutdown() {
        delegate.shutdown();
    }

    @Override
    public List<Runnable> shutdownNow() {
        return delegate.shutdownNow();
    }

    @Override
    public boolean isShutdown() {
        return delegate.isShutdown();
    }

    @Override
    public boolean isTerminated() {
        return delegate.isTerminated();
    }

    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        return delegate.awaitTermination(timeout, unit);
    }
}
