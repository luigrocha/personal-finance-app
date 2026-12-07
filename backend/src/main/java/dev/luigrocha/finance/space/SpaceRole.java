package dev.luigrocha.finance.space;

/** Role of a member inside a space. Phase 2 only creates OWNER members; the rest are enforced in phase 3. */
public enum SpaceRole {
    OWNER,
    ADMIN,
    EDITOR,
    VIEWER
}
