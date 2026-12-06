package dev.luigrocha.finance.asset;

/** How quickly an asset can be turned into cash; {@code DEBT} marks liabilities. */
public enum Liquidity {
    HIGH,
    MEDIUM,
    LOW,
    VESTING,
    DEBT
}
