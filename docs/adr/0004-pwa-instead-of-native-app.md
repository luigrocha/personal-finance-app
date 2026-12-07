# 4. Progressive Web App instead of a native mobile app

Date: 2026-12-04

## Status

Accepted

## Context

The main usage is checking budgets and upcoming payments on the phone, and importing statements
on desktop. Building native iOS/Android apps would mean a second and third codebase, store
reviews and certificates, for a single-user tool. The team (one developer) is strongest in Angular.

## Decision

Ship the Angular app as an installable **PWA** (`@angular/service-worker`, web manifest, responsive
layout), served by nginx in the same Docker setup as the API.

## Consequences

- One codebase for desktop and mobile; installable on the home screen of Android and iOS.
- App-shell caching gives fast loads and lets the app open offline. API responses are **not** cached by the
  service worker (since the 2026-12-07 security review, ADR 0012): financial data must not outlive the session
  on a shared device, so offline the pages show the "no connection" state instead of the last data.
- Web push on iOS has restrictions, so "mobile push alerts" (roadmap) may need a fallback
  (e-mail/Telegram) or, later, a thin native wrapper (e.g. Capacitor) reusing the same code.
- No access to native-only APIs, which the app does not currently need.
