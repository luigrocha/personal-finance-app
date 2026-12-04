# 2. Strategy pattern for bank statement PDF parsing

Date: 2026-12-04

## Status

Accepted

## Context

Statements arrive as PDFs from different institutions (Santander Brasil, Nubank, Diners Club
Ecuador) with completely different layouts, languages (pt-BR, es-EC), date formats (`dd/MM`,
`15 OUT`, `19/NOV/2026`), installment notations (`02/06`, `Parcela 2/3`, `(6/12)`) and currencies.
Banks also change layouts without notice. Open Finance APIs are not available for every account
(notably the Ecuadorian card), so PDFs are the common denominator.

## Decision

- Extract plain text with **Apache PDFBox** once, independently of the bank.
- Define a `StatementParser` interface (`supports(institution)`, `parse(text) → ParsedStatement`)
  with one implementation per institution/layout, registered as Spring beans and selected by a
  `ParserRegistry` (Strategy pattern).
- Parsers only turn text into a neutral `ParsedStatement` (header + lines + warnings).
  Categorization (rules engine), **reconciliation** (`previous balance + movements = total`) and
  persistence are shared steps after parsing.
- Each parser is tested against a **synthetic** sample PDF in `samples/`.

## Consequences

- Adding a bank is one new class plus a fixture (Open/Closed); see `CONTRIBUTING.md`.
- Reconciliation detects silent parser breakage when a bank changes its layout
  (`reconciled: false` + warnings instead of wrong numbers).
- Regex-over-text parsing is brittle to layout changes by design; the mitigation is the
  reconciliation check and per-bank tests. Scanned (image-only) PDFs are out of scope (no OCR).
- Unknown layouts fail fast with `422 Unsupported statement layout`.
