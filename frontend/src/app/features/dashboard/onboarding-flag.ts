/**
 * Whether the first-run guide of a space was shown (`started`) or hidden (`dismissed`), per user and space. Kept
 * apart from the guide's texts (onboarding.ts) because Resumen, in the initial bundle, only needs this.
 */
export type OnboardingFlag = 'started' | 'dismissed';

/** Per user and space, versioned: one person's choice never hides the guide for someone else in the same browser. */
export function onboardingKey(userId: number, spaceId: number): string {
  return `pf.onboarding.v1:${userId}:${spaceId}`;
}

export function readOnboardingFlag(userId: number | undefined, spaceId: number | undefined): OnboardingFlag | null {
  if (userId === undefined || spaceId === undefined) return null;
  try {
    const value = localStorage.getItem(onboardingKey(userId, spaceId));
    return value === 'started' || value === 'dismissed' ? value : null;
  } catch {
    return null;
  }
}

export function writeOnboardingFlag(userId: number, spaceId: number, flag: OnboardingFlag): void {
  try {
    localStorage.setItem(onboardingKey(userId, spaceId), flag);
  } catch {
    /* storage unavailable (private mode): the choice lasts for this page */
  }
}
