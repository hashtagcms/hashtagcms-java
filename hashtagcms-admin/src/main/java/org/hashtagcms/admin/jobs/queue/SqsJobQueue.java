package org.hashtagcms.admin.jobs.queue;

import org.hashtagcms.core.storage.AwsSigV4Signer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code htcms.jobs.driver=sqs}: jobs wait in an Amazon SQS queue (or an SQS-compatible one such
 * as ElasticMQ or LocalStack), like Laravel's {@code sqs} connection.
 *
 * <p>Talks to SQS's JSON API with Java's {@link HttpClient} and the same SigV4 signer the S3
 * storage driver uses, so it needs no AWS SDK. A worker long-polls for one message, keeps it
 * invisible while the job runs ({@code ChangeMessageVisibility} every heartbeat), deletes it when
 * the job is finished, and makes it visible again after the retry delay when it should be retried.
 * A job whose server dies reappears when the visibility timeout ({@code heartbeat × 4}) ends.</p>
 *
 * <p>Settings: {@code htcms.jobs.sqs.queue-url} (required), {@code region} (read from the queue URL
 * when blank), {@code access-key}, {@code secret-key}, {@code session-token} (default to the
 * {@code AWS_*} environment variables), {@code endpoint} (default: the queue URL's host),
 * {@code wait-seconds} (long poll, 0 to 20).</p>
 */
public class SqsJobQueue extends PollingJobQueue {

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final Pattern REGION_IN_HOST = Pattern.compile("sqs[.-]([a-z0-9-]+)\\.amazonaws\\.com");
    /** SQS limits: DelaySeconds up to 15 minutes, VisibilityTimeout up to 12 hours. */
    static final long MAX_DELAY_SECONDS = 900;
    static final long MAX_VISIBILITY_SECONDS = 43_200;
    private static final Set<String> RESTRICTED = Set.of("host", "content-length", "connection", "expect", "upgrade");

    private final String queueUrl;
    private final URI endpoint;
    private final String sessionToken;
    private final int waitSeconds;
    private final AwsSigV4Signer signer;
    private final HttpClient http;

    public SqsJobQueue(String queueUrl, String region, String accessKey, String secretKey, String sessionToken,
                       String endpoint, int waitSeconds, int threads, Duration pollInterval, Duration heartbeat,
                       HttpClient http) {
        super(threads, pollInterval, heartbeat);
        if (queueUrl == null || queueUrl.isBlank()) {
            throw new IllegalStateException("htcms.jobs.driver=sqs needs htcms.jobs.sqs.queue-url (env HTCMS_JOBS_SQS_QUEUE_URL)");
        }
        this.queueUrl = queueUrl.trim();
        URI queue = URI.create(this.queueUrl);
        this.endpoint = endpoint != null && !endpoint.isBlank()
                ? URI.create(endpoint.trim().replaceAll("/+$", "") + "/")
                : URI.create(queue.getScheme() + "://" + queue.getRawAuthority() + "/");
        String resolvedRegion = region != null && !region.isBlank() ? region.trim() : regionOf(queue.getHost());
        this.sessionToken = sessionToken == null ? "" : sessionToken.trim();
        this.waitSeconds = Math.max(0, Math.min(20, waitSeconds));
        this.signer = new AwsSigV4Signer(accessKey, secretKey, resolvedRegion, "sqs");
        this.http = http != null ? http : HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    /** {@code sqs.eu-west-1.amazonaws.com} gives {@code eu-west-1}; anything else gives {@code us-east-1}. */
    static String regionOf(String host) {
        if (host != null) {
            Matcher m = REGION_IN_HOST.matcher(host);
            if (m.find()) return m.group(1);
        }
        return "us-east-1";
    }

    @Override
    public String driver() {
        return "sqs";
    }

    @Override
    protected void send(String type, String jobId, Duration delay) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("QueueUrl", queueUrl);
        body.put("MessageBody", JSON.writeValueAsString(Map.of("type", type, "id", jobId)));
        long seconds = Math.min(MAX_DELAY_SECONDS, Math.max(0, delay.toSeconds()));
        if (seconds > 0) body.put("DelaySeconds", seconds);
        call("SendMessage", body, Duration.ofSeconds(30));
    }

    @Override
    protected Reserved reserve() throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("QueueUrl", queueUrl);
        body.put("MaxNumberOfMessages", 1);
        body.put("WaitTimeSeconds", waitSeconds);
        body.put("VisibilityTimeout", visibility(lease()));
        JsonNode answer = call("ReceiveMessage", body, Duration.ofSeconds(waitSeconds + 30L));
        JsonNode messages = answer.path("Messages");
        if (!messages.isArray() || messages.isEmpty()) return null;
        JsonNode message = messages.get(0);
        String receipt = message.path("ReceiptHandle").asString();
        JsonNode job;
        try {
            job = JSON.readTree(message.path("Body").asString());
        } catch (RuntimeException e) {
            job = null;
        }
        String type = job == null ? "" : job.path("type").asString();
        String id = job == null ? "" : job.path("id").asString();
        if (type.isBlank() || id.isBlank()) {
            // Not one of ours: drop it rather than receive it forever.
            deleteMessage(receipt);
            return null;
        }
        return new Reserved(type, id, receipt);
    }

    @Override
    protected void extend(Reserved job) throws IOException {
        changeVisibility((String) job.handle(), visibility(lease()));
    }

    @Override
    protected void delete(Reserved job) throws IOException {
        deleteMessage((String) job.handle());
    }

    @Override
    protected void release(Reserved job, Duration delay) throws IOException {
        changeVisibility((String) job.handle(), Math.min(MAX_VISIBILITY_SECONDS, Math.max(0, delay.toSeconds())));
    }

    private long visibility(Duration duration) {
        return Math.min(MAX_VISIBILITY_SECONDS, Math.max(1, duration.toSeconds()));
    }

    private void deleteMessage(String receipt) throws IOException {
        call("DeleteMessage", Map.of("QueueUrl", queueUrl, "ReceiptHandle", receipt), Duration.ofSeconds(30));
    }

    private void changeVisibility(String receipt, long seconds) throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("QueueUrl", queueUrl);
        body.put("ReceiptHandle", receipt);
        body.put("VisibilityTimeout", seconds);
        call("ChangeMessageVisibility", body, Duration.ofSeconds(30));
    }

    /** One signed call to SQS's JSON API ({@code X-Amz-Target: AmazonSQS.<action>}). */
    JsonNode call(String action, Map<String, Object> body, Duration timeout) throws IOException {
        byte[] payload = JSON.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Host", endpoint.getRawAuthority());
        headers.put("Content-Type", "application/x-amz-json-1.0");
        headers.put("X-Amz-Target", "AmazonSQS." + action);
        if (!sessionToken.isEmpty()) headers.put("X-Amz-Security-Token", sessionToken);
        String path = endpoint.getRawPath() == null || endpoint.getRawPath().isEmpty() ? "/" : endpoint.getRawPath();
        Map<String, String> signed = signer.sign("POST", path, Map.of(), headers, payload, Instant.now());
        HttpRequest.Builder request = HttpRequest.newBuilder(endpoint)
                .timeout(timeout)
                .POST(HttpRequest.BodyPublishers.ofByteArray(payload));
        signed.forEach((name, value) -> {
            if (!RESTRICTED.contains(name.toLowerCase(java.util.Locale.ROOT))) request.header(name, value);
        });
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("SQS " + action + " interrupted", e);
        }
        if (response.statusCode() / 100 != 2) {
            throw new IOException("SQS " + action + " failed (HTTP " + response.statusCode() + "): " + response.body());
        }
        String text = response.body();
        return text == null || text.isBlank() ? JSON.createObjectNode() : JSON.readTree(text);
    }
}
