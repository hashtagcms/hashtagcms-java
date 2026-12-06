package org.hashtagcms.support.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mail.SimpleMailMessage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The sendmail fallback (PHP mail()): pipes the message to sendmail -t -i, with no header injection. */
class SendmailSenderTest {

    @TempDir
    Path dir;

    private SimpleMailMessage message(String subject) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom("no-reply@site.test");
        m.setTo("u@test.com");
        m.setSubject(subject);
        m.setText("line one\nline two");
        return m;
    }

    @Test
    void sendsThroughTheProgram() throws Exception {
        Path out = dir.resolve("out.eml");
        Path script = dir.resolve("sendmail");
        Files.writeString(script, "#!/bin/sh\necho \"$@\" > " + dir.resolve("args") + "\ncat > " + out + "\n");
        Files.setPosixFilePermissions(script, Set.of(java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE));

        assertThat(new SendmailSender(script.toString()).send(message("Reset"))).isTrue();

        assertThat(Files.readString(dir.resolve("args")).trim()).isEqualTo("-t -i");
        String eml = Files.readString(out);
        assertThat(eml).contains("To: u@test.com\r\n", "Subject: Reset\r\n", "\r\n\r\nline one");
    }

    @Test
    void aMissingProgramIsNotSent() {
        assertThat(new SendmailSender(dir.resolve("nope").toString()).send(message("x"))).isFalse();
    }

    @Test
    void aFailingProgramIsNotSent() throws Exception {
        Path script = dir.resolve("sendmail");
        Files.writeString(script, "#!/bin/sh\ncat > /dev/null\nexit 3\n");
        script.toFile().setExecutable(true);
        assertThat(new SendmailSender(script.toString()).send(message("x"))).isFalse();
    }

    @Test
    void headerValuesCannotAddHeaders() {
        String eml = SendmailSender.render(message("Hi\r\nBcc: evil@x.test"));
        assertThat(eml).contains("Subject: Hi Bcc: evil@x.test\r\n").doesNotContain("\r\nBcc:");
    }
}
