export interface Environment {
  production: boolean;
  /** Base URL of the REST API, e.g. `http://localhost:8080/api/v1`. */
  apiBaseUrl: string;
  /**
   * Origin of the backend for the browser-level login redirect (`/oauth2/authorization/google`).
   * Empty string = same origin as the app (nginx proxies `/oauth2` and `/login/oauth2`).
   */
  authBaseUrl: string;
  /** When true, an HTTP interceptor answers every API call with synthetic fixtures. */
  useMocks: boolean;
}
