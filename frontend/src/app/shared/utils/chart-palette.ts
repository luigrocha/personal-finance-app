/**
 * Categorical series colours (validated colour-blind-safe order, light/dark
 * steps of the same hues). Always assign in this fixed order — never cycle.
 */
export const SERIES_COLORS = {
  light: ['#257de0', '#f47230', '#00b894', '#f2a600'],
  dark: ['#338ced', '#e76624', '#00a888', '#d28e05'],
} as const;

export function seriesColors(dark: boolean): readonly string[] {
  return dark ? SERIES_COLORS.dark : SERIES_COLORS.light;
}
