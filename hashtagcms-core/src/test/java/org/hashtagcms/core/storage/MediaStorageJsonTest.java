package org.hashtagcms.core.storage;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Lottie uploads must be JSON. */
class MediaStorageJsonTest {

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void objectsAndArraysAreJson() {
        assertThatCode(() -> MediaStorageService.assertJson(b("{\"v\":\"5.7\"}"))).doesNotThrowAnyException();
        assertThatCode(() -> MediaStorageService.assertJson(b("\n  [1,2]"))).doesNotThrowAnyException();
        assertThatCode(() -> MediaStorageService.assertJson(b("﻿{}"))).doesNotThrowAnyException();
    }

    @Test
    void anythingElseIsRefused() {
        assertThatThrownBy(() -> MediaStorageService.assertJson(b("<html><script>x</script>"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MediaStorageService.assertJson(b("   "))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MediaStorageService.assertJson(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
