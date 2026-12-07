package dev.luigrocha.finance.space;

import java.util.Arrays;
import java.util.List;

/**
 * Areas of a space that a member can be allowed to see or change (ADR 0011). The eight data sections can be
 * overridden per member; {@link #MEMBERS} follows the role only.
 */
public enum Section {
    /** Resumen y proyección. */
    DASHBOARD,
    /** Movimientos y bandeja "Por revisar". */
    TRANSACTIONS,
    /** Importar facturas. */
    IMPORT,
    /** Presupuestos y reglas de categoría. */
    BUDGETS,
    /** Pagos programados y registro de pagos. */
    PAYMENTS,
    /** Patrimonio y metas. */
    ASSETS,
    /** Recurrentes y viajes. */
    PLANNING,
    /** Crear y editar cuentas. */
    ACCOUNTS,
    /** Miembros y permisos (role only, never overridden). */
    MEMBERS;

    /** The sections a per-member override may change. */
    public static final List<Section> DATA = Arrays.stream(values()).filter(Section::overridable).toList();

    public boolean overridable() {
        return this != MEMBERS;
    }
}
