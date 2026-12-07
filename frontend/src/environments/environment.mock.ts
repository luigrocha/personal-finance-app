import { Environment } from './environment.model';

/** `ng serve --configuration mock`: no backend needed, synthetic in-memory data. */
export const environment: Environment = {
  production: false,
  apiBaseUrl: '/api/v1',
  authBaseUrl: '',
  useMocks: true,
};
