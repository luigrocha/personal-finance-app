import { HttpInterceptorFn } from '@angular/common/http';
import { mockBackendInterceptor } from '../app/core/interceptors/mock-backend.interceptor';

export const EXTRA_INTERCEPTORS: HttpInterceptorFn[] = [mockBackendInterceptor];
