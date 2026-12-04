export interface Environment {
  production: boolean;
  /** Base URL of the REST API, e.g. `http://localhost:8080/api/v1`. */
  apiBaseUrl: string;
  /** When true, an HTTP interceptor answers every API call with synthetic fixtures. */
  useMocks: boolean;
}
