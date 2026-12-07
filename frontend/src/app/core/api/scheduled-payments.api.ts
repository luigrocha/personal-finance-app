import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { ScheduledPayment, ScheduledPaymentInput } from '../models';

@Injectable({ providedIn: 'root' })
export class ScheduledPaymentsApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);
  /** Read at call time: it follows the active space. */
  private get url(): string {
    return this.space.url('/scheduled-payments');
  }

  list(): Observable<ScheduledPayment[]> {
    return this.http.get<ScheduledPayment[]>(this.url);
  }

  create(payment: ScheduledPaymentInput): Observable<ScheduledPayment> {
    return this.http.post<ScheduledPayment>(this.url, payment);
  }

  update(id: number, payment: ScheduledPaymentInput): Observable<ScheduledPayment> {
    return this.http.put<ScheduledPayment>(`${this.url}/${id}`, payment);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.url}/${id}`);
  }
}
