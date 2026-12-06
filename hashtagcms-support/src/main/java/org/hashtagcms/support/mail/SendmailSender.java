package org.hashtagcms.support.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.SimpleMailMessage;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Sends a plain-text message through the server's sendmail program ({@code sendmail -t -i}), the way PHP's mail()
 * does. The fallback when SMTP is not set up. Header values are stripped of line breaks, so a value cannot add
 * headers or recipients.
 */
@Slf4j
public class SendmailSender {

    public static final String DEFAULT_PATH = "/usr/sbin/sendmail";

    private static final long TIMEOUT_SECONDS = 30;

    private final String path;

    public SendmailSender(String path) {
        this.path = path == null || path.isBlank() ? DEFAULT_PATH : path.trim();
    }

    public String path() {
        return path;
    }

    /** Whether the sendmail program exists here and can be run. */
    public boolean available() {
        Path p = Path.of(path);
        return Files.isRegularFile(p) && Files.isExecutable(p);
    }

    /** Sends the message; false when sendmail is missing or fails (the reason is logged). */
    public boolean send(SimpleMailMessage message) {
        if (!available()) {
            return false;
        }
        try {
            Process process = new ProcessBuilder(path, "-t", "-i").redirectErrorStream(true).start();
            try (OutputStream in = process.getOutputStream()) {
                in.write(render(message).getBytes(StandardCharsets.UTF_8));
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                log.error("sendmail ({}) did not finish within {} seconds", path, TIMEOUT_SECONDS);
                return false;
            }
            if (process.exitValue() != 0) {
                String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                log.error("sendmail ({}) failed with exit code {}: {}", path, process.exitValue(), out);
                return false;
            }
            return true;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.error("sendmail ({}) could not be run: {}", path, e.getMessage());
            return false;
        }
    }

    /** The message as sendmail -t reads it: headers, a blank line, then the body. */
    static String render(SimpleMailMessage message) {
        StringBuilder sb = new StringBuilder();
        if (message.getFrom() != null) sb.append("From: ").append(header(message.getFrom())).append("\r\n");
        if (message.getTo() != null) sb.append("To: ").append(header(String.join(", ", message.getTo()))).append("\r\n");
        sb.append("Subject: ").append(header(message.getSubject())).append("\r\n");
        sb.append("MIME-Version: 1.0\r\n");
        sb.append("Content-Type: text/plain; charset=UTF-8\r\n");
        sb.append("Content-Transfer-Encoding: 8bit\r\n\r\n");
        sb.append(message.getText() == null ? "" : message.getText().replace("\r\n", "\n").replace("\n", "\r\n"));
        sb.append("\r\n");
        return sb.toString();
    }

    private static String header(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim();
    }
}
