import { AccessLevel, CurrentUser, Member, MemberUpdate, MyPermissions, ProblemDetail, Section, SpaceRole } from '../models';
import { DATA_SECTIONS, atLeast, effectiveLevels, grantableRoles, normalizeOverrides } from '../permissions/permission-model';
import { DEMO_USER, DemoMember } from './fixtures';

/** What a space-scoped route needs (ADR 0011): any of `sections` at `level`, or only being a member. */
export type Requirement = { sections: Section[]; level: AccessLevel } | 'member';

const ALL_DATA: Section[] = [...DATA_SECTIONS];
const req = (level: AccessLevel, ...sections: Section[]): Requirement => ({ sections, level });

/**
 * The same table as the backend's `@RequiresPermission` annotations (docs/api-contract.md, "Permissions (v1.8)").
 * `path` is relative to the space (`/transactions/12`); undefined means "no such route" (404 elsewhere).
 */
export function requirementOf(method: string, path: string): Requirement | undefined {
  const read = method === 'GET';
  const first = path.split('/')[1] ?? '';
  switch (first) {
    case 'me':
      return 'member';
    case 'members':
      return method === 'DELETE' ? 'member' : read ? req('VIEW', 'MEMBERS') : req('EDIT', 'MEMBERS');
    case 'invitations':
    case 'audit':
      return read ? req('VIEW', 'MEMBERS') : req('EDIT', 'MEMBERS');
    case 'accounts':
      return read ? req('VIEW', ...ALL_DATA) : req('EDIT', 'ACCOUNTS');
    case 'assets':
      return read ? req('VIEW', 'ASSETS', 'PAYMENTS', 'DASHBOARD') : req('EDIT', 'ASSETS');
    case 'goals':
      return read ? req('VIEW', 'ASSETS') : req('EDIT', 'ASSETS');
    case 'budgets':
    case 'category-rules':
      return read ? req('VIEW', 'BUDGETS') : req('EDIT', 'BUDGETS');
    case 'dashboard': {
      const view = path.split('/')[2];
      if (view === 'month') return req('VIEW', 'DASHBOARD', 'BUDGETS', 'PAYMENTS', 'ASSETS');
      if (view === 'overview') return req('VIEW', 'DASHBOARD', 'ASSETS');
      if (view === 'projection') return req('VIEW', 'DASHBOARD', 'PAYMENTS');
      return req('VIEW', 'DASHBOARD');
    }
    case 'scheduled-payments':
      return read ? req('VIEW', 'PAYMENTS', 'DASHBOARD') : req('EDIT', 'PAYMENTS');
    case 'payment-records':
      return read ? req('VIEW', 'PAYMENTS') : req('EDIT', 'PAYMENTS');
    case 'recurring':
    case 'trips':
      return read ? req('VIEW', 'PLANNING') : req('EDIT', 'PLANNING');
    case 'statements':
      return read ? req('VIEW', 'IMPORT', 'TRANSACTIONS') : req('EDIT', 'IMPORT');
    case 'transactions':
      if (path === '/transactions/review/count') return req('VIEW', 'TRANSACTIONS', 'DASHBOARD');
      return read ? req('VIEW', 'TRANSACTIONS') : req('EDIT', 'TRANSACTIONS');
    default:
      return undefined;
  }
}

export function problem(status: number, title: string, detail: string): { status: number; body: ProblemDetail } {
  return { status, body: { type: 'about:blank', title, status, detail } };
}

/** Members of one mock space and their permissions, with the same invariants as the backend's MemberService. */
export class MockMembers {
  private readonly members: DemoMember[];
  private nextId: number;

  constructor(members: DemoMember[], spaceId: number) {
    this.members = structuredClone(members);
    this.nextId = spaceId * 100 + 50;
  }

  /** A new space: its creator (the demo user by default) as its only OWNER. */
  static ownedByDemoUser(spaceId: number, user: CurrentUser = DEMO_USER): MockMembers {
    return new MockMembers(
      [{ memberId: spaceId * 100, userId: user.id, displayName: user.displayName, email: user.email ?? '', role: 'OWNER', overrides: {}, accountScope: 'ALL', accountIds: [] }],
      spaceId,
    );
  }

  /** The member id of a user (undefined if not a member). */
  memberOfUser(userId: number): number | undefined {
    return this.members.find((m) => m.userId === userId)?.memberId;
  }

  find(memberId: number): DemoMember | undefined {
    return this.members.find((m) => m.memberId === memberId);
  }

  /** `GET /me` for any member: phase 5 can show the demo as another persona. */
  permissionsOf(memberId: number): MyPermissions | undefined {
    const m = this.find(memberId);
    return m && { memberId: m.memberId, role: m.role, effective: effectiveLevels(m.role, m.overrides), accountScope: m.accountScope, accountIds: [...m.accountIds] };
  }

  allows(memberId: number, requirement: Requirement): boolean {
    const p = this.permissionsOf(memberId);
    if (!p) return false;
    return requirement === 'member' || requirement.sections.some((s) => atLeast(p.effective[s], requirement.level));
  }

  list(): Member[] {
    return this.members.map((m) => this.dto(m));
  }

  update(actorId: number, memberId: number, body: MemberUpdate, spaceAccountIds: number[]): { status: number; body: unknown } {
    const actor = this.permissionsOf(actorId);
    const target = this.find(memberId);
    if (!actor || !target) return problem(404, 'Not Found', `Member ${memberId} not found`);
    if (target.role === 'OWNER' && actor.role !== 'OWNER') return problem(403, 'Forbidden', 'Only an owner can change an owner');
    if (actorId === memberId && actor.role !== 'OWNER') return problem(403, 'Forbidden', 'Only an owner can change their own permissions');
    const role: SpaceRole = body.role ?? target.role;
    if (role !== target.role) {
      if (!grantableRoles(actor.role, actor.effective).includes(role)) return problem(403, 'Forbidden', `You cannot grant the ${role} role`);
      if (target.role === 'OWNER' && this.owners() <= 1) return problem(409, 'Conflict', 'A space needs at least one owner');
    }
    if (role === 'OWNER') {
      if ((body.overrides && Object.keys(body.overrides).length) || body.accountScope === 'SELECTED') {
        return problem(400, 'Bad Request', 'An owner always has full access');
      }
      Object.assign(target, { role, overrides: {}, accountScope: 'ALL', accountIds: [] });
      return { status: 200, body: this.dto(target) };
    }
    let overrides = target.overrides;
    if (body.overrides) {
      for (const [section, level] of Object.entries(body.overrides) as [Section, AccessLevel][]) {
        if (section === 'MEMBERS') return problem(400, 'Bad Request', 'MEMBERS follows the role');
        if (!atLeast(actor.effective[section], level)) return problem(403, 'Forbidden', `You cannot grant ${level} on ${section}`);
      }
      overrides = body.overrides;
    }
    let scope = target.accountScope;
    let accountIds = target.accountIds;
    if (body.accountScope || body.accountIds) {
      scope = body.accountScope ?? target.accountScope;
      if (scope === 'ALL') {
        if (actor.accountScope !== 'ALL') return problem(403, 'Forbidden', 'You cannot grant access to every account');
        accountIds = [];
      } else {
        accountIds = [...new Set(body.accountIds ?? [])];
        const hidden = accountIds.find((id) => !spaceAccountIds.includes(id) || (actor.accountScope === 'SELECTED' && !actor.accountIds.includes(id)));
        if (hidden !== undefined) return problem(404, 'Not Found', `Account ${hidden} not found`);
      }
    }
    const resulting = effectiveLevels(role, normalizeOverrides(role, overrides));
    const above = actor.role === 'OWNER' ? undefined : (Object.keys(resulting) as Section[]).find((s) => !atLeast(actor.effective[s], resulting[s]));
    if (above) return problem(403, 'Forbidden', `You cannot leave a member with ${resulting[above]} on ${above}`);
    Object.assign(target, { role, overrides: normalizeOverrides(role, overrides), accountScope: scope, accountIds });
    return { status: 200, body: this.dto(target) };
  }

  remove(actorId: number, memberId: number): { status: number; body: unknown } {
    const actor = this.permissionsOf(actorId);
    const target = this.find(memberId);
    if (!actor || !target) return problem(404, 'Not Found', `Member ${memberId} not found`);
    const self = actorId === memberId;
    if (!self && !atLeast(actor.effective.MEMBERS, 'EDIT')) return problem(403, 'Forbidden', 'You cannot remove other members');
    if (!self && target.role === 'OWNER' && actor.role !== 'OWNER') return problem(403, 'Forbidden', 'Only an owner can remove an owner');
    if (target.role === 'OWNER' && this.owners() <= 1) return problem(409, 'Conflict', 'A space needs at least one owner');
    this.members.splice(this.members.indexOf(target), 1);
    return { status: 204, body: null };
  }

  /** Test/dev helper (invitations are phase 4). */
  add(member: Omit<DemoMember, 'memberId'>): number {
    const memberId = this.nextId++;
    this.members.push({ ...member, memberId });
    return memberId;
  }

  private owners(): number {
    return this.members.filter((m) => m.role === 'OWNER').length;
  }

  private dto(m: DemoMember): Member {
    return {
      memberId: m.memberId,
      userId: m.userId,
      displayName: m.displayName,
      email: m.email,
      avatarUrl: null,
      role: m.role,
      overrides: { ...m.overrides },
      accountScope: m.accountScope,
      accountIds: [...m.accountIds],
      effective: effectiveLevels(m.role, m.overrides),
    };
  }
}
