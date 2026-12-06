import { HttpInterceptorFn } from '@angular/common/http';
import { mockBackendInterceptor, preloadMockBackend } from '../app/core/interceptors/mock-backend.interceptor';

// Mock build only: fetch the in-memory backend chunk while the app boots.
preloadMockBackend();

export const EXTRA_INTERCEPTORS: HttpInterceptorFn[] = [mockBackendInterceptor];
