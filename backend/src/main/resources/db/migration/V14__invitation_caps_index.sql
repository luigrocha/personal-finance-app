-- Daily invitation caps (security review 2, N4): count a user's invitations of the last 24 hours, and the pending
-- invitations a member sent (revoked when they lose the right to grant them, N2). Portable (PostgreSQL / H2).
CREATE INDEX ix_space_invitation_created_by ON space_invitation (created_by, created_at);
