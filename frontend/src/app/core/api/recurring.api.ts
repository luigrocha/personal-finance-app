import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { CurrencyCode, DecisionInput, RecurringDecision, RecurringReport } from '../models';

/** Charges that repeat every month, detected from the card transactions. */
@Injectable({ providedIn: 'root' })
export class RecurringApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  report(months = 6): Observable<RecurringReport> {
    return this.http.get<RecurringReport>(`${this.baseUrl}/recurring`, { params: { months } });
  }

  decide(input: DecisionInput): Observable<RecurringDecision> {
    return this.http.put<RecurringDecision>(`${this.baseUrl}/recurring/decisions`, input);
  }

  undecide(key: string, currency: CurrencyCode): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/recurring/decisions`, { params: { key, currency } });
  }
}
