import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { PayInput, PaymentRecord, YearMonth } from '../models';

/** v1.2 payment register: "mark as paid", undo and CSV export. */
@Injectable({ providedIn: 'root' })
export class PaymentRecordsApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  /** Absolute URL of the CSV export of the active space (all records, newest first). */
  exportUrl(): string {
    return this.space.url('/payment-records/export.csv');
  }

  /** Records of `month` (`YYYY-MM`); the backend defaults to the current month. */
  list(month?: YearMonth): Observable<PaymentRecord[]> {
    const params = month ? new HttpParams().set('month', month) : undefined;
    return this.http.get<PaymentRecord[]>(this.space.url('/payment-records'), { params });
  }

  /** Marks a scheduled payment as paid (or income as received). `409` if already paid for that period. */
  pay(scheduledPaymentId: number, body: PayInput = {}): Observable<PaymentRecord> {
    return this.http.post<PaymentRecord>(this.space.url(`/scheduled-payments/${scheduledPaymentId}/pay`), body);
  }

  /** Undoes a payment record; the backend reverts any asset adjustment. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(this.space.url(`/payment-records/${id}`));
  }

  /** The register as CSV text (`period,paid_on,name,type,amount,currency`). */
  exportCsv(): Observable<string> {
    return this.http.get(this.exportUrl(), { responseType: 'text' });
  }
}
