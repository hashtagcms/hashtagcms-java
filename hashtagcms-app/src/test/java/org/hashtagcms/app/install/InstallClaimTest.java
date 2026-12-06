package org.hashtagcms.app.install;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class InstallClaimTest {

    /** A clock the test moves by hand. */
    private static final class Hand extends Clock {
        private Instant now = Instant.parse("2026-12-06T13:00:00Z");

        void plusMinutes(long m) {
            now = now.plus(Duration.ofMinutes(m));
        }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void theFirstBrowserKeepsTheInstallEvenIfALaterOneIsFaster(@TempDir Path dir) {
        Hand clock = new Hand();
        InstallClaim claim = new InstallClaim(dir.resolve("c"), Duration.ofMinutes(30), clock);

        String first = claim.take().orElseThrow();      // 1:00 pm
        clock.plusMinutes(2);
        assertThat(claim.take()).isEmpty();              // 1:02 pm: someone else is turned away
        clock.plusMinutes(3);
        assertThat(claim.owns(first)).isTrue();          // 1:05 pm: the first browser carries on
        assertThat(claim.owns("guess")).isFalse();
        assertThat(claim.owns(null)).isFalse();
        // The file keeps only a hash, never the token.
        assertThat(Files.exists(dir.resolve("c"))).isTrue();
    }

    @Test
    void anIdleClaimLapsesAndUseKeepsItAlive(@TempDir Path dir) throws Exception {
        Hand clock = new Hand();
        InstallClaim claim = new InstallClaim(dir.resolve("c"), Duration.ofMinutes(30), clock);
        String first = claim.take().orElseThrow();
        assertThat(Files.readString(dir.resolve("c"))).doesNotContain(first);

        clock.plusMinutes(25);
        assertThat(claim.owns(first)).isTrue();          // refreshes the time
        clock.plusMinutes(25);
        assertThat(claim.take()).isEmpty();              // 25 min idle: still held
        clock.plusMinutes(31);
        String second = claim.take().orElseThrow();      // idle too long: the next visitor gets it
        assertThat(claim.owns(first)).isFalse();
        assertThat(claim.owns(second)).isTrue();
    }

    @Test
    void unlockFreesTheClaim(@TempDir Path dir) {
        InstallClaim claim = new InstallClaim(dir.resolve("c"), Duration.ofMinutes(30), Clock.systemUTC());
        String first = claim.take().orElseThrow();
        assertThat(claim.release()).isTrue();
        assertThat(claim.release()).isFalse();
        assertThat(claim.owns(first)).isFalse();
        assertThat(claim.take()).isPresent();
    }

    @Test
    void theWebAppAndTheCommandLineFindTheSameFile() {
        InstallClaim a = InstallClaim.forDatabase("jdbc:mysql://localhost/cms", "", 30);
        InstallClaim b = InstallClaim.forDatabase("jdbc:mysql://localhost/cms", null, 30);
        InstallClaim other = InstallClaim.forDatabase("jdbc:mysql://localhost/other", "", 30);
        assertThat(a.file()).isEqualTo(b.file());
        assertThat(a.file()).isNotEqualTo(other.file());
        assertThat(InstallClaim.forDatabase("x", "/tmp/my.claim", 30).file()).isEqualTo(Path.of("/tmp/my.claim"));
    }
}
