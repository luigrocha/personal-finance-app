import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Member, MemberUpdate } from '../models';
import { SpaceService } from '../services/space.service';

/** Members of the active space and their permissions (v1.8). */
@Injectable({ providedIn: 'root' })
export class MembersApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  list(): Observable<Member[]> {
    return this.http.get<Member[]>(this.space.url('/members'));
  }

  update(memberId: number, changes: MemberUpdate): Observable<Member> {
    return this.http.patch<Member>(this.space.url(`/members/${memberId}`), changes);
  }

  /** Removes a member; with your own member id, leaves the space. */
  remove(memberId: number): Observable<void> {
    return this.http.delete<void>(this.space.url(`/members/${memberId}`));
  }
}
