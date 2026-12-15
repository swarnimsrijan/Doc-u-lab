package com.doculab.comment_service.service;

import com.doculab.comment_service.dto.responses.CommentNode;
import com.doculab.comment_service.entity.Comment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Builds the reply tree from a flat list of a document's comments. */
public final class CommentTree {

    private CommentTree() {}

    /** Roots and replies are oldest first. Deleted comments without live replies are left out. */
    public static List<CommentNode> build(List<Comment> comments) {
        Map<UUID, List<Comment>> children = new HashMap<>();
        List<Comment> roots = new ArrayList<>();
        for (Comment c : comments) {
            if (c.getParentId() == null) {
                roots.add(c);
            } else {
                children.computeIfAbsent(c.getParentId(), k -> new ArrayList<>()).add(c);
            }
        }
        return nodes(roots, children);
    }

    private static List<CommentNode> nodes(List<Comment> level, Map<UUID, List<Comment>> children) {
        List<CommentNode> result = new ArrayList<>();
        level.stream().sorted(Comparator.comparing(Comment::getCreatedAt)).forEach(c -> {
            List<CommentNode> replies = nodes(children.getOrDefault(c.getCommentId(), List.of()), children);
            if (c.isDeleted() && replies.isEmpty()) {
                return;
            }
            result.add(toNode(c, replies));
        });
        return result;
    }

    public static CommentNode toNode(Comment c, List<CommentNode> replies) {
        boolean deleted = c.isDeleted();
        return new CommentNode(
                c.getCommentId(),
                c.getParentId(),
                deleted ? null : c.getCommenterId(),
                c.getType(),
                c.getSegmentId(),
                c.getTargetUserId(),
                deleted ? null : c.getText(),
                deleted,
                !deleted && c.getUpdatedAt().isAfter(c.getCreatedAt()),
                c.getCreatedAt(),
                c.getUpdatedAt(),
                replies);
    }
}
