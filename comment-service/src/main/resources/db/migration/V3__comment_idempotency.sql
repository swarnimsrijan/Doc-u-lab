-- Clients that queue comments while offline send an Idempotency-Key (a UUID they generate) so a
-- retried request returns the comment it already created instead of adding a duplicate.
-- Keys are scoped to the author, so one user can't probe or collide with another's keys.
ALTER TABLE comments ADD COLUMN idempotency_key UUID;
CREATE UNIQUE INDEX ux_comments_idempotency ON comments (commenter_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
