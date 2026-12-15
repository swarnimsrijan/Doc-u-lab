package com.doculab.document_service.service.impl;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SlugTest {

    @Test
    void slugKeepsOnlySafeCharacters() {
        assertThat(DocumentServiceImpl.slug("Sneaky Pickle 42")).isEqualTo("sneaky-pickle-42");
        assertThat(DocumentServiceImpl.slug("../../etc/passwd\r\n")).isEqualTo("etc-passwd");
        assertThat(DocumentServiceImpl.slug("日本語")).isEqualTo("document");
        assertThat(DocumentServiceImpl.slug("x".repeat(200))).hasSize(80);
    }
}
