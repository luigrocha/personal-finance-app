# Contributing

Thanks for your interest! This is a portfolio project, but issues and PRs are welcome.

## Workflow

1. Open (or pick) an issue describing the problem or user story.
2. Branch from `main` using the pattern `<type>/<short-description>`:
   `feat/nubank-parser-2027-layout`, `fix/budget-expected-pace`, `docs/adr-0005`, `chore/bump-spring-boot`.
3. Commit using [Conventional Commits](https://www.conventionalcommits.org/):
   `feat(import): support Itaú statements`, `fix(dashboard): savings rate sign`, `test(rules): cover priority ties`.
   Types: `feat`, `fix`, `docs`, `test`, `refactor`, `perf`, `build`, `ci`, `chore`.
4. Make sure `make backend-test` and `make frontend-test` pass; CI runs the same checks.
5. Open a PR using the template. Keep PRs small and focused.

## Code style

- `.editorconfig` defines indentation and line endings.
- Backend: Java 21, Spring Boot conventions, constructor injection, records for DTOs.
- Frontend: Angular standalone components, signals, `ng lint` + Prettier.
- Update `docs/api-contract.md` whenever an endpoint changes, and add an ADR in
  `docs/adr/` for significant design decisions.

## Adding a bank parser

Statement parsing follows the Strategy pattern ([ADR 0002](docs/adr/0002-pdf-parsing-strategy-pattern.md)).

1. **Add the institution** to the `Institution` enum (backend) and to the contract/front-end selector.
2. **Implement the parser**: create a class implementing the `StatementParser` interface in the
   backend's parser package. It receives the text extracted by PDFBox and must:
   - say whether it `supports(institution)` (and optionally detect the layout from the text),
   - extract header data (due date, closing date, previous balance, total, currency),
   - extract each transaction line (date, description, amount, installment `n/total`, kind),
   - return warnings instead of throwing for lines it cannot understand.
3. **Register it** as a Spring `@Component`; the parser registry picks it up automatically.
4. **Reconciliation**: make sure `previous balance + movements = total` holds for your layout
   (the import is flagged `reconciled: false` otherwise).
5. **Synthetic fixture**: add a generator function to `samples/generate_samples.py` producing
   `samples/<bank>-example.pdf` with fake data only, and a parser test that imports it.
6. **Never** commit a real statement, not even redacted. Use synthetic data built from the layout.
