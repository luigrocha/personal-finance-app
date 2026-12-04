import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { CategoryRule, NewCategoryRule } from '../models';

@Injectable({ providedIn: 'root' })
export class CategoryRulesApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  list(): Observable<CategoryRule[]> {
    return this.http.get<CategoryRule[]>(`${this.baseUrl}/category-rules`);
  }

  create(rule: NewCategoryRule): Observable<CategoryRule> {
    return this.http.post<CategoryRule>(`${this.baseUrl}/category-rules`, rule);
  }
}
