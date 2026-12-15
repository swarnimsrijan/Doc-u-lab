package com.doculab.document_service.content;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class MemeNameGeneratorTest {

    @RepeatedTest(20)
    void nameIsAdjectiveNounAndTwoDigitNumber() {
        String[] parts = new MemeNameGenerator().next().split(" ");

        assertThat(parts).hasSize(3);
        assertThat(MemeNameGenerator.ADJECTIVES).contains(parts[0]);
        assertThat(MemeNameGenerator.NOUNS).contains(parts[1]);
        assertThat(Integer.parseInt(parts[2])).isBetween(10, 99);
    }

    @Test
    void sameSeedGivesSameName() {
        assertThat(new MemeNameGenerator(new Random(7)).next()).isEqualTo(new MemeNameGenerator(new Random(7)).next());
    }
}
