.PHONY: help up down logs dev-db backend-test frontend-test test samples

MVN := $(shell [ -x backend/mvnw ] && echo ./mvnw || echo mvn)
PYTHON ?= python3

help: ## Show available targets
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  %-15s %s\n", $$1, $$2}'

up: ## Build and start the full stack (db + backend + frontend)
	@test -f .env || cp .env.example .env
	docker compose up -d --build

down: ## Stop the stack (keeps the database volume)
	docker compose down

logs: ## Follow logs of all services
	docker compose logs -f

dev-db: ## Start only PostgreSQL for local development
	docker compose -f docker-compose.dev.yml up -d

backend-test: ## Run backend unit + integration tests
	cd backend && $(MVN) -B verify

frontend-test: ## Run frontend lint + unit tests (headless)
	cd frontend && npm ci && npm run lint && npm test -- --watch=false

test: backend-test frontend-test ## Run all tests

samples: ## Regenerate the synthetic statement PDFs in samples/
	$(PYTHON) samples/generate_samples.py
