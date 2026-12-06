import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { Goal, GoalInput } from '../models';

/** Savings goals (`/goals`), with progress computed by the server. */
@Injectable({ providedIn: 'root' })
export class GoalsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  list(): Observable<Goal[]> {
    return this.http.get<Goal[]>(`${this.baseUrl}/goals`);
  }

  create(goal: GoalInput): Observable<Goal> {
    return this.http.post<Goal>(`${this.baseUrl}/goals`, goal);
  }

  update(id: number, goal: GoalInput): Observable<Goal> {
    return this.http.put<Goal>(`${this.baseUrl}/goals/${id}`, goal);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/goals/${id}`);
  }

  /** Manual contribution in the goal's currency; negative = withdrawal. */
  contribute(id: number, amount: number): Observable<Goal> {
    return this.http.post<Goal>(`${this.baseUrl}/goals/${id}/contributions`, { amount });
  }
}
