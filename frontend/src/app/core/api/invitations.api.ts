import { HttpClient, HttpContext, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { QUIET_ERRORS } from '../interceptors/error.interceptor';
import { AuditEvent, Invitation, InvitationCreate, InvitationPreview, Space } from '../models';
import { SpaceService } from '../services/space.service';

/** Invitations and the audit log (v1.9, ADR 0013). */
@Injectable({ providedIn: 'root' })
export class InvitationsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);
  private readonly space = inject(SpaceService);

  /** Pending invitations plus the recent ones of the active space, newest first. */
  list(): Observable<Invitation[]> {
    return this.http.get<Invitation[]>(this.space.url('/invitations'));
  }

  /** The response carries the link (shown once: only its hash is stored). */
  create(invitation: InvitationCreate): Observable<Invitation> {
    return this.http.post<Invitation>(this.space.url('/invitations'), invitation);
  }

  revoke(id: number): Observable<void> {
    return this.http.delete<void>(this.space.url(`/invitations/${id}`));
  }

  /** "Historial": newest first; `before` is the id of the last entry already shown. */
  audit(limit = 20, before?: number): Observable<AuditEvent[]> {
    let params = new HttpParams().set('limit', limit);
    if (before !== undefined) params = params.set('before', before);
    return this.http.get<AuditEvent[]>(this.space.url('/audit'), { params });
  }

  /**
   * The invitee's side: not under a space. The token goes in the body, never in a URL (access logs, security
   * review 2, N6). Errors are shown by the page itself (no snackbar).
   */
  preview(token: string): Observable<InvitationPreview> {
    return this.http.post<InvitationPreview>(`${this.baseUrl}/invitations/preview`, { token }, { context: quiet() });
  }

  accept(token: string): Observable<Space> {
    return this.http.post<Space>(`${this.baseUrl}/invitations/accept`, { token }, { context: quiet() });
  }
}

function quiet(): HttpContext {
  return new HttpContext().set(QUIET_ERRORS, true);
}
