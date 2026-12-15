package com.doculab.comment_service.service;

import com.doculab.comment_service.dto.responses.CommentNode;
import com.doculab.comment_service.entity.Comment;
import com.doculab.comment_service.enums.CommentType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CommentTreeTest {

    private int clock;

    private Comment comment(Comment parent, String text) {
        Comment c = new Comment();
        c.setCommentId(UUID.randomUUID());
        c.setParentId(parent == null ? null : parent.getCommentId());
        c.setCommenterId(UUID.randomUUID());
        c.setType(CommentType.DOUBT);
        c.setText(text);
        Instant t = Instant.parse("2026-01-01T00:00:00Z").plusSeconds(clock++);
        c.setCreatedAt(t);
        c.setUpdatedAt(t);
        return c;
    }

    @Test
    void buildsNestedRepliesOldestFirst() {
        Comment c1 = comment(null, "comment1");
        Comment r1 = comment(c1, "reply1");
        Comment r11 = comment(r1, "reply1.1");
        Comment r111 = comment(r11, "reply1.1.1");
        Comment r12 = comment(r1, "reply1.2");
        Comment r2 = comment(c1, "reply2");
        Comment c2 = comment(null, "comment2");

        List<CommentNode> tree = CommentTree.build(List.of(r12, c2, r111, r2, c1, r11, r1));

        assertThat(tree).extracting(CommentNode::text).containsExactly("comment1", "comment2");
        CommentNode first = tree.get(0);
        assertThat(first.replies()).extracting(CommentNode::text).containsExactly("reply1", "reply2");
        assertThat(first.replies().get(0).replies()).extracting(CommentNode::text).containsExactly("reply1.1", "reply1.2");
        assertThat(first.replies().get(0).replies().get(0).replies()).extracting(CommentNode::text).containsExactly("reply1.1.1");
    }

    @Test
    void deletedCommentWithRepliesStaysAsPlaceholderWithoutAuthorOrText() {
        Comment root = comment(null, "secret");
        root.setDeletedAt(Instant.now());
        comment(root, "reply");
        Comment reply = comment(root, "still here");

        CommentNode node = CommentTree.build(List.of(root, reply)).get(0);

        assertThat(node.deleted()).isTrue();
        assertThat(node.text()).isNull();
        assertThat(node.commenterId()).isNull();
        assertThat(node.replies()).extracting(CommentNode::text).containsExactly("still here");
    }

    @Test
    void deletedLeavesAreDropped() {
        Comment root = comment(null, "root");
        Comment gone = comment(root, "gone");
        gone.setDeletedAt(Instant.now());

        assertThat(CommentTree.build(List.of(root, gone)).get(0).replies()).isEmpty();
    }

    @Test
    void editedFlag() {
        Comment c = comment(null, "x");
        assertThat(CommentTree.toNode(c, List.of()).edited()).isFalse();
        c.setUpdatedAt(c.getCreatedAt().plusSeconds(5));
        assertThat(CommentTree.toNode(c, List.of()).edited()).isTrue();
    }
}
