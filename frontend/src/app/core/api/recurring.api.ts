import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { CurrencyCode, DecisionInput, RecurringDecision, RecurringReport } from '../models';

/** Charges that repeat every month, detected from the card transactions. */
@Injectable({ providedIn: 'root' })
export class RecurringApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  report(months = 6): Observable<RecurringReport> {
    return this.http.get<RecurringReport>(this.space.url('/recurring'), { params: { months } });
  }

  decide(input: DecisionInput): Observable<RecurringDecision> {
    return this.http.put<RecurringDecision>(this.space.url('/recurring/decisions'), input);
  }

  undecide(key: string, currency: CurrencyCode): Observable<void> {
    return this.http.delete<void>(this.space.url('/recurring/decisions'), { params: { key, currency } });
  }
}
