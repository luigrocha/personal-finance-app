import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { DashboardOverview, MonthSummary, Projection, TrendPoint, YearMonth } from '../models';

@Injectable({ providedIn: 'root' })
export class DashboardApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  month(month: YearMonth): Observable<MonthSummary> {
    return this.http.get<MonthSummary>(this.space.url('/dashboard/month'), { params: { month } });
  }

  /** "Normal month": averages over the last `months` billing months. */
  overview(months = 4): Observable<DashboardOverview> {
    return this.http.get<DashboardOverview>(this.space.url('/dashboard/overview'), { params: { months } });
  }

  trend(months = 12): Observable<TrendPoint[]> {
    return this.http.get<TrendPoint[]>(this.space.url('/dashboard/trend'), { params: { months } });
  }

  /** Expected liquid balance for the next `days` days (7..365). */
  projection(days = 90): Observable<Projection> {
    return this.http.get<Projection>(this.space.url('/dashboard/projection'), { params: { days } });
  }
}
