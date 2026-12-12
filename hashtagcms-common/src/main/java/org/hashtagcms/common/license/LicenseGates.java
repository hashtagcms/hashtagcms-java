package org.hashtagcms.common.license;

import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.license.LicenseGate;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

import java.nio.charset.StandardCharsets;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;

/** Builds a {@link LicenseGate} from {@link LicenseProperties}. */
@Slf4j
final class LicenseGates {

    private LicenseGates() {
    }

    static LicenseGate build(LicenseProperties props, ResourceLoader resourceLoader, boolean warn) {
        return LicenseGate.builder()
                .licenseKey(props.getKey())
                .publicKey(loadPublicKey(props, resourceLoader, warn))
                .host(props.getHost())
                .validatePath(props.getValidatePath())
                .onlineCheck(props.isOnlineCheck())
                .failOpen(props.isFailOpen())
                .httpTimeout(Duration.ofSeconds(props.getHttpTimeoutSeconds()))
                .cacheTtl(Duration.ofHours(props.getCacheTtlHours()))
                .build();
    }

    private static RSAPublicKey loadPublicKey(LicenseProperties props, ResourceLoader resourceLoader, boolean warn) {
        try {
            Resource resource = resourceLoader.getResource(props.getPublicKeyLocation());
            if (!resource.exists()) {
                if (warn) {
                    log.warn("[license] public key not found at '{}'. Licensed add-ons need a trial or will not start.",
                            props.getPublicKeyLocation());
                }
                return null;
            }
            try (var in = resource.getInputStream()) {
                return LicenseGate.loadPublicKey(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            if (warn) {
                log.warn("[license] failed to load public key from '{}': {}", props.getPublicKeyLocation(), e.getMessage());
            }
            return null;
        }
    }
}
