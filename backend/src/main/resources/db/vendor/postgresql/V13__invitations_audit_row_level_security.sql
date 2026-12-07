-- Row-Level Security on the tables of V12 (ADR 0013), same safety net and same policy as V11 (ADR 0012): inside a
-- /api/v1/spaces/{spaceId}/... request only the rows of that space are visible; outside one (app.space_id unset,
-- e.g. GET /api/v1/invitations/{token} and its acceptance, which are not space-scoped) every row stays visible.
-- PostgreSQL only (db/vendor/postgresql); app_current_space_id() comes from V11.

ALTER TABLE space_invitation ENABLE ROW LEVEL SECURITY;
ALTER TABLE space_invitation FORCE ROW LEVEL SECURITY;
CREATE POLICY space_invitation_space ON space_invitation
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

ALTER TABLE audit_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_event FORCE ROW LEVEL SECURITY;
CREATE POLICY audit_event_space ON audit_event
    USING (app_current_space_id() IS NULL OR space_id = app_current_space_id());

-- Hangs from a space-scoped parent: the parent decides.
ALTER TABLE invitation_account ENABLE ROW LEVEL SECURITY;
ALTER TABLE invitation_account FORCE ROW LEVEL SECURITY;
CREATE POLICY invitation_account_space ON invitation_account
    USING (app_current_space_id() IS NULL
           OR EXISTS (SELECT 1 FROM space_invitation p WHERE p.id = invitation_account.invitation_id AND p.space_id = app_current_space_id()));
