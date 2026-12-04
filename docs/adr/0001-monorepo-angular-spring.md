# 1. Monorepo with Angular frontend and Spring Boot backend

Date: 2026-12-04

## Status

Accepted

## Context

The app has a single web client and a single API, developed by one person, and they share an API
contract (`docs/api-contract.md`) that changes often during the MVP. The author's core stack is
Java/Spring Boot and Angular, and the project doubles as a public portfolio piece where reviewers
should be able to read, build and run everything from one place.

## Decision

Keep `backend/` (Spring Boot 3, Java 21, Maven) and `frontend/` (Angular, standalone components +
signals) in one Git repository, each with its own build and Dockerfile, orchestrated by a root
`docker-compose.yml`, `Makefile` and a single GitHub Actions pipeline with one job per part.

## Consequences

- One PR can change the contract, backend and frontend atomically; no version skew.
- One `docker compose up` gives a reviewer the full system.
- CI runs both builds even if only one side changed (acceptable at this size; path filters can be
  added later).
- If the parts ever need independent release cadences or teams, they can be split with
  `git subtree split` without rewriting history.
