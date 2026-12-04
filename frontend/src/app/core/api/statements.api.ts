import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { ImportableInstitution, StatementSummary } from '../models';

@Injectable({ providedIn: 'root' })
export class StatementsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  list(accountId?: number | null): Observable<StatementSummary[]> {
    let params = new HttpParams();
    if (accountId != null) {
      params = params.set('accountId', accountId);
    }
    return this.http.get<StatementSummary[]>(`${this.baseUrl}/statements`, { params });
  }

  import(file: File, institution: ImportableInstitution, accountId: number): Observable<StatementSummary> {
    const body = new FormData();
    body.append('file', file, file.name);
    body.append('institution', institution);
    body.append('accountId', String(accountId));
    return this.http.post<StatementSummary>(`${this.baseUrl}/statements/import`, body);
  }
}
