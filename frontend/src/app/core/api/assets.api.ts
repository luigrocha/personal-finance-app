import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { SpaceService } from '../services/space.service';
import { Asset, AssetInput } from '../models';

/** Assets and debts used for net worth (`/assets`). */
@Injectable({ providedIn: 'root' })
export class AssetsApi {
  private readonly http = inject(HttpClient);
  private readonly space = inject(SpaceService);

  list(): Observable<Asset[]> {
    return this.http.get<Asset[]>(this.space.url('/assets'));
  }

  create(asset: AssetInput): Observable<Asset> {
    return this.http.post<Asset>(this.space.url('/assets'), asset);
  }

  update(id: number, asset: AssetInput): Observable<Asset> {
    return this.http.put<Asset>(this.space.url(`/assets/${id}`), asset);
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(this.space.url(`/assets/${id}`));
  }
}
