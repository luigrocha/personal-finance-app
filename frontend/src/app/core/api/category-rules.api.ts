import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { CategoryRule, NewCategoryRule } from '../models';

@Injectable({ providedIn: 'root' })
export class CategoryRulesApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  list(): Observable<CategoryRule[]> {
    return this.http.get<CategoryRule[]>(this.space.url('/category-rules'));
  }

  create(rule: NewCategoryRule): Observable<CategoryRule> {
    return this.http.post<CategoryRule>(this.space.url('/category-rules'), rule);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(this.space.url(`/category-rules/${id}`));
  }
}
