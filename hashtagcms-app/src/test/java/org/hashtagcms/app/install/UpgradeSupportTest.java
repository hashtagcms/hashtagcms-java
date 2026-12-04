package org.hashtagcms.app.install;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class UpgradeSupportTest {

    @Test
    void comparesVersionsNumericallyAndPreReleasesFirst() {
        assertThat(UpgradeSupport.compare("1.10.0", "1.9.3")).isPositive();
        assertThat(UpgradeSupport.compare("v1.2.0", "1.2.0")).isZero();
        assertThat(UpgradeSupport.compare("1.0.0-RC1", "1.0.0")).isNegative();
        assertThat(UpgradeSupport.compare("1.0", "1.0.1")).isNegative();
    }

    @Test
    void parsesTheAppJarAndItsChecksumFromARelease() {
        String json = """
                {"tag_name":"v1.2.0","assets":[
                  {"name":"hashtagcms-app-1.2.0-sources.jar","browser_download_url":"https://github.com/x/src.jar"},
                  {"name":"hashtagcms-app-1.2.0.jar","browser_download_url":"https://github.com/x/app.jar"},
                  {"name":"hashtagcms-app-1.2.0.jar.sha256","browser_download_url":"https://github.com/x/app.jar.sha256"}]}
                """;
        UpgradeSupport.Release r = UpgradeSupport.parseRelease(json, new ObjectMapper());
        assertThat(r.version()).isEqualTo("1.2.0");
        assertThat(r.jarName()).isEqualTo("hashtagcms-app-1.2.0.jar");
        assertThat(r.jarUrl()).isEqualTo("https://github.com/x/app.jar");
        assertThat(r.shaUrl()).isEqualTo("https://github.com/x/app.jar.sha256");
        assertThat(r.hasJar()).isTrue();
    }

    @Test
    void releaseWithoutChecksumHasNoInstallableJar() {
        String json = "{\"tag_name\":\"v1.2.0\",\"assets\":[{\"name\":\"hashtagcms-app-1.2.0.jar\",\"browser_download_url\":\"https://github.com/x/app.jar\"}]}";
        assertThat(UpgradeSupport.parseRelease(json, new ObjectMapper()).hasJar()).isFalse();
    }

    @Test
    void onlyGithubHttpsDownloadsAreTrusted() {
        assertThat(UpgradeSupport.isTrustedDownload("https://github.com/hashtagcms/hashtagcms-java/releases/download/v1/a.jar")).isTrue();
        assertThat(UpgradeSupport.isTrustedDownload("http://github.com/a.jar")).isFalse();
        assertThat(UpgradeSupport.isTrustedDownload("https://evil.example.com/a.jar")).isFalse();
        assertThat(UpgradeSupport.isTrustedDownload("https://github.com.evil.example/a.jar")).isFalse();
    }

    @Test
    void readsDigestFilesAndHashesFiles(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        String hex = "a".repeat(64);
        assertThat(UpgradeSupport.expectedDigest(hex + "  hashtagcms-app-1.2.0.jar\n")).isEqualTo(hex);
        assertThat(UpgradeSupport.expectedDigest("not-a-digest")).isNull();

        Path f = Files.writeString(dir.resolve("x.txt"), "abc");
        assertThat(UpgradeSupport.sha256(f)).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
