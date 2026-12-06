import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { DashboardOverview, MonthSummary, TrendPoint, YearMonth } from '../models';

@Injectable({ providedIn: 'root' })
export class DashboardApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);

  month(month: YearMonth): Observable<MonthSummary> {
    return this.http.get<MonthSummary>(`${this.baseUrl}/dashboard/month`, { params: { month } });
  }

  /** "Normal month": averages over the last `months` billing months. */
  overview(months = 4): Observable<DashboardOverview> {
    return this.http.get<DashboardOverview>(`${this.baseUrl}/dashboard/overview`, { params: { months } });
  }

  trend(months = 12): Observable<TrendPoint[]> {
    return this.http.get<TrendPoint[]>(`${this.baseUrl}/dashboard/trend`, { params: { months } });
  }
}
