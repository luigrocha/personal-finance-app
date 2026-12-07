import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { Category, ReviewCount, ReviewInput, Transaction, TransactionFilter } from '../models';

@Injectable({ providedIn: 'root' })
export class TransactionsApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  list(filter: TransactionFilter = {}): Observable<Transaction[]> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filter)) {
      if (value !== null && value !== undefined && value !== '') {
        params = params.set(key, value);
      }
    }
    return this.http.get<Transaction[]>(this.space.url('/transactions'), { params });
  }

  updateCategory(id: number, category: Category): Observable<Transaction> {
    return this.http.patch<Transaction>(this.space.url(`/transactions/${id}`), { category });
  }

  /** How many transactions wait in the "Por revisar" inbox. */
  reviewCount(): Observable<ReviewCount> {
    return this.http.get<ReviewCount>(this.space.url('/transactions/review/count'));
  }

  /** Confirms transactions in bulk; with a category, sets it first (and learns a rule when asked). */
  review(input: ReviewInput): Observable<Transaction[]> {
    return this.http.post<Transaction[]>(this.space.url('/transactions/review'), input);
  }
}
