package org.hashtagcms.admin.jobs;

import com.sun.net.httpserver.HttpServer;
import org.h2.jdbcx.JdbcDataSource;
import org.hashtagcms.admin.jobs.queue.RedisJobQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** htcms.jobs.driver: sync, redis (needs a local Redis, else skipped) and sqs (against an in-test fake SQS). */
class JobQueueDriversTest {

    private JdbcDataSource dataSource;
    private BackgroundJobStore store;
    private BackgroundJobsTest.StepsHandler handler;
    private BackgroundJobs jobs;
    private LettuceConnectionFactory redisFactory;
    private HttpServer sqs;

    @BeforeEach
    void setUp() {
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:queues_" + System.nanoTime() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        JobTables.create(dataSource);
        store = new BackgroundJobStore(new JdbcTemplate(dataSource));
        handler = new BackgroundJobsTest.StepsHandler();
    }

    @AfterEach
    void tearDown() {
        if (jobs != null) jobs.stop();
        if (redisFactory != null) redisFactory.destroy();
        if (sqs != null) sqs.stop(0);
    }

    private BackgroundJobs jobs(String driver, StringRedisTemplate redis) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (redis != null) beans.addBean("redis", redis);
        jobs = new BackgroundJobs(dataSource, store, List.of(handler), beans.getBeanProvider(StringRedisTemplate.class));
        ReflectionTestUtils.setField(jobs, "driver", driver);
        ReflectionTestUtils.setField(jobs, "pollingSeconds", 1L);
        ReflectionTestUtils.setField(jobs, "retryDelaySeconds", 0L);
        return jobs;
    }

    // ---- sync ----

    @Test
    void syncRunsTheJobBeforeEnqueueReturns() {
        String id = jobs("sync", null).enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null);
        assertThat(jobs.driver()).isEqualTo("sync");
        assertThat(jobs.status(id, null).orElseThrow().get("status")).isEqualTo(BackgroundJob.COMPLETED);
        assertThat(handler.ran).containsExactly(1, 2, 3);
    }

    @Test
    void syncRetriesAtOnceThenFailsForGood() {
        handler.failAtStep = 2;
        String id = jobs("sync", null).enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null);
        Map<String, Object> status = jobs.status(id, null).orElseThrow();
        assertThat(status.get("status")).isEqualTo(BackgroundJob.FAILED);
        assertThat(status.get("attempts")).isEqualTo(3);
        assertThat(handler.ran).containsExactly(1);
        assertThat(handler.failures).hasSize(1);
    }

    @Test
    void unknownDriverOrRedisWithoutRedisIsRefusedWithAClearMessage() {
        assertThatThrownBy(() -> jobs("rabbit", null).enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null))
                .hasMessageContaining("Unknown htcms.jobs.driver 'rabbit'");
        jobs.stop();
        assertThatThrownBy(() -> jobs("redis", null).enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null))
                .hasMessageContaining("htcms.redis.enabled=true");
    }

    // ---- redis ----

    private StringRedisTemplate redis() {
        boolean up;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", 6379), 300);
            up = true;
        } catch (Exception e) {
            up = false;
        }
        Assumptions.assumeTrue(up, "no Redis on 127.0.0.1:6379");
        // Something listens on 6379, but it may not be a Redis this test can use (another service, auth, protected
        // mode): a real PING decides, and anything but PONG skips the test instead of failing the build.
        redisFactory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 6379));
        redisFactory.afterPropertiesSet();
        String pong;
        try {
            redisFactory.start();
            try (var connection = redisFactory.getConnection()) {
                pong = connection.ping();
            }
        } catch (Exception e) {
            pong = null;
        }
        if (!"PONG".equalsIgnoreCase(pong)) {
            redisFactory.destroy();
            redisFactory = null;
        }
        Assumptions.assumeTrue("PONG".equalsIgnoreCase(pong), "Redis on 127.0.0.1:6379 does not answer PING");
        return new StringRedisTemplate(redisFactory);
    }

    @Test
    void redisRunsJobsRetriesAndEmptiesTheQueue() throws Exception {
        StringRedisTemplate redis = redis();
        String queue = "htcms-test:" + UUID.randomUUID();
        jobs("redis", redis);
        ReflectionTestUtils.setField(jobs, "redisQueue", queue);

        String ok = jobs.enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null);
        assertThat(waitForFinish(ok).get("status")).isEqualTo(BackgroundJob.COMPLETED);

        handler.failAtStep = 2;
        String bad = jobs.enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null);
        Map<String, Object> status = waitForFinish(bad);
        assertThat(status.get("status")).isEqualTo(BackgroundJob.FAILED);
        assertThat(status.get("attempts")).isEqualTo(3);

        Thread.sleep(300);
        assertThat(redis.opsForList().size(queue)).isZero();
        assertThat(redis.opsForZSet().size(queue + ":delayed")).isZero();
        assertThat(redis.opsForZSet().size(queue + ":reserved")).isZero();
    }

    @Test
    void redisHandsOutAJobAgainWhenItsLeaseRunsOut() throws Exception {
        StringRedisTemplate redis = redis();
        String queue = "htcms-test:" + UUID.randomUUID();
        // heartbeat 50 ms: lease 200 ms. No workers are started; reserve() is called by hand.
        RedisJobQueue q = new RedisJobQueue(redis, queue, 1, Duration.ofSeconds(1), Duration.ofMillis(50));
        q.push("steps", "j1", Duration.ZERO);
        Object first = ReflectionTestUtils.invokeMethod(q, "reserve");
        assertThat(first).isNotNull();
        assertThat((Object) ReflectionTestUtils.invokeMethod(q, "reserve")).isNull(); // reserved, not visible
        Thread.sleep(400); // its server "died": no heartbeat
        Object again = ReflectionTestUtils.invokeMethod(q, "reserve");
        assertThat(again).isNotNull();
        assertThat(again.toString()).contains("j1");
        redis.delete(List.of(queue, queue + ":delayed", queue + ":reserved"));
    }

    // ---- sqs ----

    @Test
    void sqsRunsJobsRetriesAndSignsEveryCall() throws Exception {
        FakeSqs fake = new FakeSqs();
        sqs = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        sqs.createContext("/", fake::handle);
        sqs.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        sqs.start();
        String queueUrl = "http://127.0.0.1:" + sqs.getAddress().getPort() + "/000000000000/htcms-jobs";

        jobs("sqs", null);
        ReflectionTestUtils.setField(jobs, "sqsQueueUrl", queueUrl);
        ReflectionTestUtils.setField(jobs, "sqsAccessKey", "AKIDEXAMPLE");
        ReflectionTestUtils.setField(jobs, "sqsSecretKey", "secret");
        ReflectionTestUtils.setField(jobs, "sqsSessionToken", "token-1");
        ReflectionTestUtils.setField(jobs, "sqsWaitSeconds", 1);

        String ok = jobs.enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null);
        assertThat(waitForFinish(ok).get("status")).isEqualTo(BackgroundJob.COMPLETED);

        handler.failAtStep = 2;
        String bad = jobs.enqueue(BackgroundJobsTest.StepsHandler.TYPE, null, Map.of(), null);
        Map<String, Object> status = waitForFinish(bad);
        assertThat(status.get("status")).isEqualTo(BackgroundJob.FAILED);
        assertThat(status.get("attempts")).isEqualTo(3);
        Thread.sleep(300);

        assertThat(fake.messages).isEmpty();
        assertThat(fake.actions).contains("SendMessage", "ReceiveMessage", "DeleteMessage", "ChangeMessageVisibility");
        assertThat(fake.authorizations).allSatisfy(a -> assertThat(a)
                .startsWith("AWS4-HMAC-SHA256 Credential=AKIDEXAMPLE/")
                .contains("/us-east-1/sqs/aws4_request")
                .contains("x-amz-security-token")
                .contains("x-amz-target"));
    }

    /** Just enough of SQS's JSON API: one queue, visibility timeouts, delays. */
    static final class FakeSqs {
        private static final ObjectMapper JSON = JsonMapper.builder().build();

        static final class Message {
            final String body;
            final String receipt = UUID.randomUUID().toString();
            volatile long visibleAt;

            Message(String body, long visibleAt) {
                this.body = body;
                this.visibleAt = visibleAt;
            }
        }

        final List<Message> messages = new CopyOnWriteArrayList<>();
        final List<String> actions = new CopyOnWriteArrayList<>();
        final List<String> authorizations = new CopyOnWriteArrayList<>();

        void handle(com.sun.net.httpserver.HttpExchange exchange) throws java.io.IOException {
            String target = exchange.getRequestHeaders().getFirst("X-Amz-Target");
            String action = target == null ? "" : target.replace("AmazonSQS.", "");
            actions.add(action);
            authorizations.add(String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")));
            JsonNode in = JSON.readTree(exchange.getRequestBody().readAllBytes());
            Map<String, Object> out = new LinkedHashMap<>();
            long now = System.currentTimeMillis();
            switch (action) {
                case "SendMessage" -> {
                    long delay = in.path("DelaySeconds").asLong(0);
                    messages.add(new Message(in.path("MessageBody").asString(), now + delay * 1000));
                    out.put("MessageId", UUID.randomUUID().toString());
                }
                case "ReceiveMessage" -> {
                    long deadline = now + in.path("WaitTimeSeconds").asLong(0) * 1000;
                    Message found = null;
                    while (found == null) {
                        synchronized (this) {
                            long t = System.currentTimeMillis();
                            for (Message m : messages) {
                                if (m.visibleAt <= t) {
                                    m.visibleAt = t + in.path("VisibilityTimeout").asLong(30) * 1000;
                                    found = m;
                                    break;
                                }
                            }
                        }
                        if (found != null || System.currentTimeMillis() >= deadline) break;
                        try {
                            Thread.sleep(50);
                        } catch (InterruptedException e) {
                            break;
                        }
                    }
                    List<Map<String, Object>> list = new ArrayList<>();
                    if (found != null) list.add(Map.of("MessageId", "m", "ReceiptHandle", found.receipt, "Body", found.body));
                    out.put("Messages", list);
                }
                case "DeleteMessage" -> messages.removeIf(m -> m.receipt.equals(in.path("ReceiptHandle").asString()));
                case "ChangeMessageVisibility" -> {
                    for (Iterator<Message> it = messages.iterator(); it.hasNext(); ) {
                        Message m = it.next();
                        if (m.receipt.equals(in.path("ReceiptHandle").asString())) {
                            m.visibleAt = System.currentTimeMillis() + in.path("VisibilityTimeout").asLong(0) * 1000;
                        }
                    }
                }
                default -> {
                    exchange.sendResponseHeaders(400, -1);
                    exchange.close();
                    return;
                }
            }
            byte[] bytes = JSON.writeValueAsString(out).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/x-amz-json-1.0");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private Map<String, Object> waitForFinish(String id) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < deadline) {
            Map<String, Object> status = jobs.status(id, null).orElseThrow();
            Object st = status.get("status");
            if (BackgroundJob.COMPLETED.equals(st) || BackgroundJob.FAILED.equals(st)) return status;
            Thread.sleep(100);
        }
        throw new AssertionError("job " + id + " did not finish: " + jobs.status(id, null));
    }
}
