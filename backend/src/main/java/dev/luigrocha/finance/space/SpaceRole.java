package dev.luigrocha.finance.space;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.NONE;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Role of a member inside a space and its default level per {@link Section} (ADR 0011). Declared from the most to
 * the least powerful: {@link #outranks} compares by that order.
 */
public enum SpaceRole {
    OWNER(EDIT, EDIT, EDIT, EDIT, EDIT, EDIT, EDIT, EDIT),
    ADMIN(EDIT, EDIT, EDIT, EDIT, EDIT, EDIT, EDIT, EDIT),
    EDITOR(EDIT, EDIT, EDIT, EDIT, VIEW, EDIT, NONE, NONE),
    VIEWER(VIEW, NONE, VIEW, VIEW, VIEW, VIEW, NONE, NONE);

    private final Map<Section, AccessLevel> defaults;

    /** Levels for TRANSACTIONS, IMPORT, BUDGETS, PAYMENTS, ASSETS, PLANNING, ACCOUNTS, MEMBERS; DASHBOARD is VIEW. */
    SpaceRole(AccessLevel transactions, AccessLevel importing, AccessLevel budgets, AccessLevel payments,
              AccessLevel assets, AccessLevel planning, AccessLevel accounts, AccessLevel members) {
        Map<Section, AccessLevel> map = new EnumMap<>(Section.class);
        map.put(Section.DASHBOARD, VIEW);
        map.put(Section.TRANSACTIONS, transactions);
        map.put(Section.IMPORT, importing);
        map.put(Section.BUDGETS, budgets);
        map.put(Section.PAYMENTS, payments);
        map.put(Section.ASSETS, assets);
        map.put(Section.PLANNING, planning);
        map.put(Section.ACCOUNTS, accounts);
        map.put(Section.MEMBERS, members);
        this.defaults = Collections.unmodifiableMap(map);
    }

    public AccessLevel defaultLevel(Section section) {
        return defaults.get(section);
    }

    public Map<Section, AccessLevel> defaults() {
        return defaults;
    }

    /** True when this role is strictly more powerful than {@code other}. */
    public boolean outranks(SpaceRole other) {
        return ordinal() < other.ordinal();
    }

    /** The name shown to users (emails, audit summaries), in Spanish like the UI. */
    public String label() {
        return switch (this) {
            case OWNER -> "Propietario";
            case ADMIN -> "Administrador";
            case EDITOR -> "Editor";
            case VIEWER -> "Lector";
        };
    }

    /** Owners and admins manage members (an admin never touches an owner). */
    public boolean managesMembers() {
        return this == OWNER || this == ADMIN;
    }
}
