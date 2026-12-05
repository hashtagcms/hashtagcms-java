package org.hashtagcms.admin.jobs;

import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads and writes {@code background_jobs}: each job's status, progress and results. Kept
 * in the database so any server can report on a job and a retry can resume it.
 */
@org.springframework.stereotype.Component
public class BackgroundJobStore {

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };
    private static final TypeReference<List<Map<String, Object>>> LIST = new TypeReference<>() { };
    private static final int MAX_MESSAGE = 2000;

    private final JdbcTemplate jdbc;

    public BackgroundJobStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void create(String id, String type, Map<String, Object> payload, int totalSteps, Long createdBy) {
        Timestamp now = now();
        jdbc.update("INSERT INTO background_jobs (id, job_type, status, payload, step, total_steps, attempts,"
                        + " created_by, created_at, updated_at) VALUES (?, ?, ?, ?, 0, ?, 0, ?, ?, ?)",
                id, type, BackgroundJob.QUEUED, write(payload), totalSteps, createdBy, now, now);
    }

    public Optional<BackgroundJob> find(String id) {
        if (id == null) return Optional.empty();
        List<BackgroundJob> rows = jdbc.query("SELECT * FROM background_jobs WHERE id = ?", this::map, id);
        return rows.stream().findFirst();
    }

    /** Marks a new attempt as started and returns the job as it now stands. */
    public BackgroundJob beginAttempt(String id) {
        Timestamp now = now();
        jdbc.update("UPDATE background_jobs SET status = ?, attempts = attempts + 1,"
                        + " started_at = COALESCE(started_at, ?), updated_at = ? WHERE id = ?",
                BackgroundJob.PROCESSING, now, now, id);
        return find(id).orElseThrow(() -> new IllegalStateException("Background job vanished: " + id));
    }

    public void saveProgress(String id, int step, String stepName, String stepMessage, List<Map<String, Object>> results) {
        jdbc.update("UPDATE background_jobs SET step = ?, step_name = ?, step_message = ?, results = ?,"
                        + " updated_at = ? WHERE id = ?",
                step, truncate(stepName, 100), truncate(stepMessage, 255), write(results), now(), id);
    }

    public void complete(String id, List<Map<String, Object>> results) {
        Timestamp now = now();
        jdbc.update("UPDATE background_jobs SET status = ?, results = ?, message = NULL, finished_at = ?,"
                        + " updated_at = ? WHERE id = ?",
                BackgroundJob.COMPLETED, write(results), now, now, id);
    }

    /** The attempt failed and another will follow. */
    public void retrying(String id, String message) {
        jdbc.update("UPDATE background_jobs SET status = ?, message = ?, updated_at = ? WHERE id = ?",
                BackgroundJob.RETRYING, truncate(message, MAX_MESSAGE), now(), id);
    }

    public void fail(String id, String message) {
        Timestamp now = now();
        jdbc.update("UPDATE background_jobs SET status = ?, message = ?, finished_at = ?, updated_at = ? WHERE id = ?",
                BackgroundJob.FAILED, truncate(message, MAX_MESSAGE), now, now, id);
    }

    /** Deletes finished jobs last updated before {@code cutoff}; returns how many. */
    public int deleteFinishedBefore(Instant cutoff) {
        return jdbc.update("DELETE FROM background_jobs WHERE status IN (?, ?) AND updated_at < ?",
                BackgroundJob.COMPLETED, BackgroundJob.FAILED, Timestamp.from(cutoff));
    }

    /**
     * The job as the admin's status endpoints return it: {@code job_id}, {@code type},
     * {@code status}, {@code attempts}, the payload's fields (ids, tables), {@code progress},
     * {@code results}, {@code message} and the timestamps.
     */
    public static Map<String, Object> toStatus(BackgroundJob job) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("job_id", job.id());
        status.put("type", job.type());
        status.put("status", job.status());
        status.put("attempts", job.attempts());
        job.payload().forEach((key, value) -> {
            if (!"user_id".equals(key)) status.putIfAbsent(key, value);
        });
        if (job.step() > 0 || job.totalSteps() > 0) {
            Map<String, Object> progress = new LinkedHashMap<>();
            progress.put("step", job.stepName());
            progress.put("step_index", job.step());
            progress.put("total_steps", job.totalSteps());
            progress.put("message", job.stepMessage());
            status.put("progress", progress);
        }
        if (!job.results().isEmpty()) status.put("results", job.results());
        if (job.message() != null) status.put("message", job.message());
        if (job.createdAt() != null) status.put("created_at", job.createdAt().toString());
        if (job.startedAt() != null) status.put("started_at", job.startedAt().toString());
        if (job.finishedAt() != null) status.put("finished_at", job.finishedAt().toString());
        return status;
    }

    private BackgroundJob map(ResultSet rs, int rowNum) throws SQLException {
        return new BackgroundJob(
                rs.getString("id"),
                rs.getString("job_type"),
                rs.getString("status"),
                read(rs.getString("payload"), MAP, Map.of()),
                rs.getInt("step"),
                rs.getInt("total_steps"),
                rs.getString("step_name"),
                rs.getString("step_message"),
                read(rs.getString("results"), LIST, List.of()),
                rs.getString("message"),
                rs.getInt("attempts"),
                instant(rs.getTimestamp("created_at")),
                instant(rs.getTimestamp("started_at")),
                instant(rs.getTimestamp("finished_at")));
    }

    private static Instant instant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private static Timestamp now() {
        return Timestamp.from(Instant.now());
    }

    private static String write(Object value) {
        return value == null ? null : JSON.writeValueAsString(value);
    }

    private static <T> T read(String json, TypeReference<T> type, T fallback) {
        if (json == null || json.isBlank()) return fallback;
        try {
            return JSON.readValue(json, type);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
