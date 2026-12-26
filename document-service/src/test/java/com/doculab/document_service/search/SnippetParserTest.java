package com.doculab.document_service.search;

import com.doculab.document_service.dto.responses.SnippetPart;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SnippetParserTest {

    static SnippetPart plain(String text) {
        return SnippetPart.builder().text(text).match(false).build();
    }

    static SnippetPart hit(String text) {
        return SnippetPart.builder().text(text).match(true).build();
    }

    @Test
    void splitsMatchesFromPlainText() {
        assertThat(SnippetParser.parse("ship the \u0002café\u0003 \u0002rollout\u0003 soon"))
                .containsExactly(plain("ship the "), hit("café"), plain(" "), hit("rollout"), plain(" soon"));
    }

    @Test
    void restoresLessThanSigns() {
        assertThat(SnippetParser.parse("\uE000note>x\uE000/note> \u0002hit\u0003"))
                .containsExactly(plain("<note>x</note> "), hit("hit"));
    }

    @Test
    void textWithoutMarkersOrEmpty() {
        assertThat(SnippetParser.parse("<b>no html is interpreted</b>")).containsExactly(plain("<b>no html is interpreted</b>"));
        assertThat(SnippetParser.parse("")).isEmpty();
        assertThat(SnippetParser.parse(null)).isEmpty();
    }
}
