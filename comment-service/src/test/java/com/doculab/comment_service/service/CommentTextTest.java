package com.doculab.comment_service.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommentTextTest {

    @Test
    void findsMentionsButNotEmailsOrPartsOfWords() {
        assertThat(CommentText.mentions("@Alice can you check? cc @bob_2, @alice again. mail me@example.com or x@yz"))
                .containsExactly("alice", "bob_2");
        assertThat(CommentText.mentions("@ab too short, @this_name_is_way_too_long_for_a_user ignored")).isEmpty();
        assertThat(CommentText.mentions("(@carol) and @dave.")).containsExactly("carol", "dave");
        assertThat(CommentText.mentions(null)).isEmpty();
    }

    @Test
    void capsMentions() {
        String many = String.join(" ", java.util.stream.IntStream.range(0, 30).mapToObj(i -> "@user" + i).toList());
        assertThat(CommentText.mentions(many)).hasSize(CommentText.MAX_MENTIONS);
    }

    @Test
    void excerptsAreShortAndFlat() {
        assertThat(CommentText.excerpt("  line one\n\n line   two ")).isEqualTo("line one line two");
        String cut = CommentText.excerpt("x".repeat(1000));
        assertThat(cut).hasSize(CommentText.EXCERPT_LENGTH).endsWith("…");
        // An emoji at the cut is dropped whole, not split into half a surrogate pair.
        String emoji = CommentText.excerpt("x".repeat(CommentText.EXCERPT_LENGTH - 2) + "😀" + "y".repeat(10));
        assertThat(emoji).doesNotContain("\uD83D").endsWith("…");
        assertThat(CommentText.excerpt(null)).isEmpty();
    }
}
