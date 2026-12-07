import { Environment } from './environment.model';

/** Production: served by nginx, which proxies `/api` to the backend container. */
export const environment: Environment = {
  production: true,
  apiBaseUrl: '/api/v1',
  authBaseUrl: '',
  useMocks: false,
};
