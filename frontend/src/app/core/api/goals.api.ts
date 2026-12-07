import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { Goal, GoalInput } from '../models';

/** Savings goals (`/goals`), with progress computed by the server. */
@Injectable({ providedIn: 'root' })
export class GoalsApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  list(): Observable<Goal[]> {
    return this.http.get<Goal[]>(this.space.url('/goals'));
  }

  create(goal: GoalInput): Observable<Goal> {
    return this.http.post<Goal>(this.space.url('/goals'), goal);
  }

  update(id: number, goal: GoalInput): Observable<Goal> {
    return this.http.put<Goal>(this.space.url(`/goals/${id}`), goal);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(this.space.url(`/goals/${id}`));
  }

  /** Manual contribution in the goal's currency; negative = withdrawal. */
  contribute(id: number, amount: number): Observable<Goal> {
    return this.http.post<Goal>(this.space.url(`/goals/${id}/contributions`), { amount });
  }
}
