import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { Trip, TripExpense, TripExpenseInput, TripInput } from '../models';

/** Trips with a budget per line and their expenses (`/trips`). */
@Injectable({ providedIn: 'root' })
export class TripsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  list(): Observable<Trip[]> {
    return this.http.get<Trip[]>(`${this.baseUrl}/trips`);
  }

  create(trip: TripInput): Observable<Trip> {
    return this.http.post<Trip>(`${this.baseUrl}/trips`, trip);
  }

  update(id: number, trip: TripInput): Observable<Trip> {
    return this.http.put<Trip>(`${this.baseUrl}/trips/${id}`, trip);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/trips/${id}`);
  }

  expenses(id: number): Observable<TripExpense[]> {
    return this.http.get<TripExpense[]>(`${this.baseUrl}/trips/${id}/expenses`);
  }

  /** Logs an expense; returns the trip with its updated progress. */
  addExpense(id: number, expense: TripExpenseInput): Observable<Trip> {
    return this.http.post<Trip>(`${this.baseUrl}/trips/${id}/expenses`, expense);
  }

  deleteExpense(id: number, expenseId: number): Observable<Trip> {
    return this.http.delete<Trip>(`${this.baseUrl}/trips/${id}/expenses/${expenseId}`);
  }
}
