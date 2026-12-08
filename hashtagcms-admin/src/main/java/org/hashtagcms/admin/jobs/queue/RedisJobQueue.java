package org.hashtagcms.admin.jobs.queue;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;

/**
 * {@code htcms.jobs.driver=redis}: jobs wait in Redis, laid out like Laravel's Redis queue.
 *
 * <ul>
 *   <li>{@code <queue>}: list of jobs ready to run.</li>
 *   <li>{@code <queue>:delayed}: sorted set of jobs to run later (score = due time, ms).</li>
 *   <li>{@code <queue>:reserved}: sorted set of running jobs (score = lease end, ms). A job whose
 *       lease ends (its server died) goes back to the ready list.</li>
 * </ul>
 *
 * <p>Uses the CMS's Redis connection ({@code htcms.redis.enabled=true}, {@code spring.data.redis.*}).
 * Every server can queue; each server with {@code htcms.jobs.consume=true} runs jobs.</p>
 */
public class RedisJobQueue extends PollingJobQueue {

    /** Moves due delayed jobs and expired reservations to the ready list, then reserves one ready job. */
    private static final DefaultRedisScript<String> POP = new DefaultRedisScript<>("""
            local function migrate(from, to, now)
              local due = redis.call('zrangebyscore', from, '-inf', now, 'LIMIT', 0, 100)
              for _, member in ipairs(due) do
                redis.call('zrem', from, member)
                redis.call('rpush', to, member)
              end
            end
            migrate(KEYS[2], KEYS[1], ARGV[1])
            migrate(KEYS[3], KEYS[1], ARGV[1])
            local job = redis.call('lpop', KEYS[1])
            if job then
              redis.call('zadd', KEYS[3], ARGV[2], job)
            end
            return job
            """, String.class);

    /** Takes a job off the reserved set and puts it on the delayed set. */
    private static final DefaultRedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            redis.call('zrem', KEYS[1], ARGV[1])
            return redis.call('zadd', KEYS[2], ARGV[2], ARGV[1])
            """, Long.class);

    /** Renews a lease only while the job is still reserved. */
    private static final DefaultRedisScript<Long> EXTEND = new DefaultRedisScript<>(
            "return redis.call('zadd', KEYS[1], 'XX', ARGV[2], ARGV[1])", Long.class);

    private final StringRedisTemplate redis;
    private final String ready;
    private final String delayed;
    private final String reserved;

    public RedisJobQueue(StringRedisTemplate redis, String queue, int threads, Duration pollInterval, Duration heartbeat) {
        super(threads, pollInterval, heartbeat);
        this.redis = redis;
        String name = queue == null || queue.isBlank() ? "htcms:jobs" : queue.trim();
        this.ready = name;
        this.delayed = name + ":delayed";
        this.reserved = name + ":reserved";
    }

    @Override
    public String driver() {
        return "redis";
    }

    static String member(String type, String jobId) {
        return type + "|" + jobId;
    }

    @Override
    protected void send(String type, String jobId, Duration delay) {
        String member = member(type, jobId);
        if (delay.isZero() || delay.isNegative()) {
            redis.opsForList().rightPush(ready, member);
        } else {
            redis.opsForZSet().add(delayed, member, System.currentTimeMillis() + delay.toMillis());
        }
    }

    @Override
    protected Reserved reserve() {
        long now = System.currentTimeMillis();
        String member = redis.execute(POP, List.of(ready, delayed, reserved),
                String.valueOf(now), String.valueOf(now + lease().toMillis()));
        if (member == null || member.isEmpty()) return null;
        int bar = member.indexOf('|');
        if (bar <= 0) {
            redis.opsForZSet().remove(reserved, member);
            return null;
        }
        return new Reserved(member.substring(0, bar), member.substring(bar + 1), member);
    }

    @Override
    protected void extend(Reserved job) {
        redis.execute(EXTEND, List.of(reserved), (String) job.handle(),
                String.valueOf(System.currentTimeMillis() + lease().toMillis()));
    }

    @Override
    protected void delete(Reserved job) {
        redis.opsForZSet().remove(reserved, job.handle());
    }

    @Override
    protected void release(Reserved job, Duration delay) {
        redis.execute(RELEASE, List.of(reserved, delayed), (String) job.handle(),
                String.valueOf(System.currentTimeMillis() + Math.max(0, delay.toMillis())));
    }
}
