import { Environment } from './environment.model';

/** `ng serve` (default): talks to a Spring Boot backend running locally. */
export const environment: Environment = {
  production: false,
  apiBaseUrl: 'http://localhost:8080/api/v1',
  authBaseUrl: 'http://localhost:8080',
  useMocks: false,
};
