package com.doculab.events;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainEventTest {

    @Test
    void buildsWithDefaults() {
        UUID doc = UUID.randomUUID();
        DomainEvent e = DomainEvent.builder().topic("document.shared").key(doc).data(Map.of("a", 1)).build();
        assertThat(e.key()).isEqualTo(doc.toString());
        assertThat(e.version()).isEqualTo(1);
        assertThat(e.actorId()).isNull();
    }

    @Test
    void rejectsBadTopicsKeysVersionsAndMissingData() {
        assertThatThrownBy(() -> DomainEvent.builder().topic("Document Shared").key("k").data(1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DomainEvent.builder().topic("noarea").key("k").data(1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DomainEvent.builder().topic("a.b").key(" ").data(1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DomainEvent.builder().topic("a.b").key("k").version(0).data(1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DomainEvent.builder().topic("a.b").key("k").build())
                .isInstanceOf(NullPointerException.class);
    }
}
