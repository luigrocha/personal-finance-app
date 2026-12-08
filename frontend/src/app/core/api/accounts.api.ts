import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../config/api-base-url';
import { SpaceService } from '../services/space.service';
import { Account, AccountInput, CurrentUser } from '../models';

@Injectable({ providedIn: 'root' })
export class AccountsApi {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = inject(API_BASE_URL);
  private readonly space = inject(SpaceService);

  me(): Observable<CurrentUser> {
    return this.http.get<CurrentUser>(`${this.baseUrl}/me`);
  }

  list(): Observable<Account[]> {
    return this.http.get<Account[]>(this.space.url('/accounts'));
  }

  /** `POST /accounts` (ACCOUNTS EDIT). */
  create(account: AccountInput): Observable<Account> {
    return this.http.post<Account>(this.space.url('/accounts'), account);
  }
}
