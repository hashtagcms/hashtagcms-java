package org.hashtagcms.support.security;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * The key that signs remember-me cookies, shared by every HashtagCMS security chain (website and admin), so one
 * cookie works for both. It is {@code htcms.security.remember-me-key} (or {@code REMEMBER_ME_KEY}); when that is not
 * set, a key generated once per JVM is used and a warning is logged once.
 */
public final class RememberMeKey {

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RememberMeKey.class);

    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile String generated;

    private RememberMeKey() {
    }

    public static String resolve(String configured) {
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        String key = generated;
        if (key == null) {
            synchronized (RememberMeKey.class) {
                key = generated;
                if (key == null) {
                    log.warn("htcms.security.remember-me-key is not set; using a key generated for this JVM run. "
                            + "Set htcms.security.remember-me-key (or REMEMBER_ME_KEY) in production so remember-me "
                            + "cookies survive restarts and aren't forgeable from the default source.");
                    byte[] bytes = new byte[32];
                    RANDOM.nextBytes(bytes);
                    key = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
                    generated = key;
                }
            }
        }
        return key;
    }
}
