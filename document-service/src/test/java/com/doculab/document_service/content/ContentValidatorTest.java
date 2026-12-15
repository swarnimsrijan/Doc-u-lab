package com.doculab.document_service.content;

import com.doculab.document_service.enums.DocumentType;
import com.doculab.document_service.exceptions.ApiException;
import com.doculab.document_service.support.TestProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContentValidatorTest {

    private final ContentValidator validator = new ContentValidator(new ObjectMapper(), TestProperties.properties(1024));

    private void assertInvalid(DocumentType type, String content) {
        assertThatThrownBy(() -> validator.validate(type, content))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode()).isEqualTo("INVALID_CONTENT");
    }

    @ParameterizedTest
    @EnumSource(DocumentType.class)
    void emptyContentForEveryTypeIsValid(DocumentType type) {
        assertThatCode(() -> validator.validate(type, type.emptyContent())).doesNotThrowAnyException();
    }

    @Test
    void json() {
        assertThatCode(() -> validator.validate(DocumentType.JSON, "{\"blocks\":[{\"id\":\"b1\"}]}")).doesNotThrowAnyException();
        assertInvalid(DocumentType.JSON, "{\"a\":");
        assertInvalid(DocumentType.JSON, "{} {}");
        assertInvalid(DocumentType.JSON, "   ");
    }

    @Test
    void yaml() {
        assertThatCode(() -> validator.validate(DocumentType.YAML, "a: 1\nb: [x, y]\n---\nc: 2\n")).doesNotThrowAnyException();
        assertInvalid(DocumentType.YAML, "a: [unclosed");
        assertInvalid(DocumentType.YAML, "a: 1\na: 2\n");
    }

    @Test
    void yamlRefusesArbitraryTypeTags() {
        assertInvalid(DocumentType.YAML, "!!javax.script.ScriptEngineManager [!!java.net.URLClassLoader [[!!java.net.URL [\"http://127.0.0.1/\"]]]]");
    }

    @Test
    void yamlAliasBombIsRejected() {
        StringBuilder bomb = new StringBuilder("a: &a [x,x,x,x,x,x,x,x,x]\n");
        for (char c = 'b'; c <= 'j'; c++) {
            String prev = String.valueOf((char) (c - 1));
            bomb.append(c).append(": &").append(c).append(" [*").append(prev).append(",*").append(prev)
                    .append(",*").append(prev).append(",*").append(prev).append(",*").append(prev)
                    .append(",*").append(prev).append(",*").append(prev).append("]\n");
        }
        assertInvalid(DocumentType.YAML, bomb.toString());
    }

    @Test
    void xml() {
        assertThatCode(() -> validator.validate(DocumentType.XML, "<doc><p a=\"1\">hi</p></doc>")).doesNotThrowAnyException();
        assertInvalid(DocumentType.XML, "<doc><p></doc>");
        assertInvalid(DocumentType.XML, "not xml");
    }

    @Test
    void xmlExternalEntitiesAndDoctypesAreRejected() {
        assertInvalid(DocumentType.XML,
                "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><x>&e;</x>");
        assertInvalid(DocumentType.XML,
                "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY a \"aaaa\"><!ENTITY b \"&a;&a;&a;\">]><x>&b;</x>");
    }

    @Test
    void markdownAndMermaidAcceptAnyText() {
        assertThatCode(() -> validator.validate(DocumentType.MARKDOWN, "# Title\n<script>x</script>")).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(DocumentType.MERMAID, "graph TD; A-->B")).doesNotThrowAnyException();
    }

    @Test
    void contentOverTheByteLimitIs413() {
        String big = "é".repeat(600); // 1200 bytes in UTF-8, over the 1024 limit

        assertThatThrownBy(() -> validator.validate(DocumentType.MARKDOWN, big))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).getStatus().value()).isEqualTo(413));
    }
}
