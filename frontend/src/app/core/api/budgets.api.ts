import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { Budget, Category } from '../models';

@Injectable({ providedIn: 'root' })
export class BudgetsApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  list(): Observable<Budget[]> {
    return this.http.get<Budget[]>(this.space.url('/budgets'));
  }

  upsert(category: Category, monthlyLimit: number): Observable<Budget> {
    return this.http.put<Budget>(this.space.url(`/budgets/${category}`), { monthlyLimit });
  }
}
