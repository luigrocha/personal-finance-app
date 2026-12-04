import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { ScheduledPayment, ScheduledPaymentInput } from '../models';

@Injectable({ providedIn: 'root' })
export class ScheduledPaymentsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);
  private readonly url = `${this.baseUrl}/scheduled-payments`;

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
