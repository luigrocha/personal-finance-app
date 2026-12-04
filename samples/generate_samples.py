#!/usr/bin/env python3
"""Generate SYNTHETIC credit-card statement PDFs for demoing the import feature.

Everything here is invented: the holder is "Demo User", card numbers are the
placeholder 4000 XXXX XXXX 0000 and every merchant is fictitious. The layouts
only mimic the *text structure* of real statements (Santander Brasil, Nubank,
Diners Club Ecuador) so the backend parsers can be exercised end to end.

Usage:
    pip install reportlab          # (--break-system-packages on some distros)
    python samples/generate_samples.py [output_dir]

Each statement is reconciled before writing: previous balance + movements must
equal the statement total, otherwise the script aborts.
"""
from __future__ import annotations

import os
import sys
from decimal import Decimal
from pathlib import Path

from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen import canvas

D = Decimal

# --------------------------------------------------------------------------- fonts
# A Unicode TTF lets us print characters such as "−" (U+2212) and "•" exactly as
# the real layouts do. Falls back to Helvetica with ASCII substitutes.
_FONT_CANDIDATES = [
    ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"),
    ("/usr/share/fonts/TTF/DejaVuSans.ttf", "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"),
    ("/Library/Fonts/Arial Unicode.ttf", "/Library/Fonts/Arial Unicode.ttf"),
    ("C:/Windows/Fonts/arial.ttf", "C:/Windows/Fonts/arialbd.ttf"),
]
FONT, FONT_BOLD, UNICODE = "Helvetica", "Helvetica-Bold", False
for regular, bold in _FONT_CANDIDATES:
    if os.path.exists(regular) and os.path.exists(bold):
        pdfmetrics.registerFont(TTFont("Body", regular))
        pdfmetrics.registerFont(TTFont("Body-Bold", bold))
        FONT, FONT_BOLD, UNICODE = "Body", "Body-Bold", True
        break


def txt(s: str) -> str:
    if UNICODE:
        return s
    return s.replace("\u2212", "-").replace("\u2022", "*")


# --------------------------------------------------------------------------- helpers
def br(value: Decimal) -> str:
    """Format as Brazilian/Ecuadorian decimal: 3456.78 -> '3.456,78'."""
    sign = "-" if value < 0 else ""
    integer, frac = f"{abs(value):.2f}".split(".")
    groups = []
    while integer:
        groups.insert(0, integer[-3:])
        integer = integer[:-3]
    return f"{sign}{'.'.join(groups)},{frac}"


class Page:
    """Tiny line-oriented writer so pdftotext output stays one line per row."""

    def __init__(self, path: Path, title: str):
        self.c = canvas.Canvas(str(path), pagesize=A4, invariant=1)
        self.c.setTitle(title)
        self.c.setAuthor("personal-finance-app sample generator (synthetic data)")
        self.width, self.height = A4
        self.y = self.height - 60

    def line(self, text: str = "", size: float = 10, bold: bool = False, gap: float = 16, right: str | None = None):
        if self.y < 60:
            self.c.showPage()
            self.y = self.height - 60
        self.c.setFont(FONT_BOLD if bold else FONT, size)
        self.c.drawString(50, self.y, txt(text))
        if right is not None:
            self.c.drawRightString(self.width - 50, self.y, txt(right))
        self.y -= gap

    def rule(self):
        self.c.setLineWidth(0.5)
        self.c.line(50, self.y + 10, self.width - 50, self.y + 10)
        self.y -= 6

    def footer(self):
        self.c.setFont(FONT, 7)
        self.c.drawString(50, 30, txt("DOCUMENTO SINTÉTICO / SYNTHETIC SAMPLE - dados fictícios para demonstração"))

    def save(self):
        self.footer()
        self.c.save()


def check(name: str, previous: Decimal, movements: list[Decimal], total: Decimal):
    computed = previous + sum(movements, D("0"))
    if computed != total:
        raise SystemExit(f"[{name}] reconciliation failed: {previous} + {sum(movements)} = {computed} != {total}")
    print(f"[{name}] reconciled: {previous} + ({sum(movements)}) = {total}")


# --------------------------------------------------------------------------- Santander
def santander(out: Path):
    previous = D("2100.00")
    total = D("3456.78")
    payment = ("02/11", "PAGAMENTO DE FATURA", None, D("-2100.00"))
    purchases = [
        ("05/11", "MERCADO EXEMPLO LTDA", None, D("412.35")),
        ("07/11", "POSTO COMBUSTIVEL DEMO", None, D("210.00")),
        ("09/06", "LOJA ONLINE FICTICIA", "06/06", D("129.90")),
        ("10/11", "FARMACIA MODELO", None, D("87.40")),
        ("12/07", "ELETRO DEMO S.A.", "05/10", D("389.90")),
        ("14/11", "RESTAURANTE SABOR TESTE", None, D("156.80")),
        ("18/11", "STREAMING EXEMPLO", None, D("39.90")),
        ("20/11", "MOVEIS FICTICIOS", "01/03", D("450.00")),
        ("22/11", "APP TRANSPORTE DEMO", None, D("64.30")),
        ("25/11", "SUPERMERCADO AMOSTRA", None, D("598.12")),
        ("28/09", "AGENCIA VIAGEM DEMO", "03/04", D("886.76")),
    ]
    charges = [
        ("26/11", "IOF COMPRA INTERNACIONAL", None, D("12.45")),
        ("30/11", "JUROS DE MORA", None, D("18.90")),
    ]
    check("santander", previous, [payment[3]] + [p[3] for p in purchases + charges], total)

    p = Page(out, "Fatura Santander (exemplo sintético)")
    p.line("Santander", size=18, bold=True, gap=26)
    p.line("Olá, Demo! Esta é a fatura do seu cartão SANTANDER UNIQUE 4000 XXXX XXXX 0000", size=11, gap=22)
    p.line("Titular: DEMO USER")
    p.line(f"Total a Pagar R$ {br(total)}", size=13, bold=True, gap=20)
    p.line("Vencimento 07/12/2026", bold=True)
    p.line("Data de fechamento 30/11/2026", gap=24)
    p.line("Resumo da fatura", bold=True, gap=18)
    p.rule()
    p.line(f"Saldo anterior R$ {br(previous)}")
    p.line(f"Pagamentos e créditos R$ {br(payment[3])}")
    p.line(f"Compras, parcelas e encargos R$ {br(sum(x[3] for x in purchases + charges))}")
    p.line(f"Total a Pagar R$ {br(total)}", bold=True, gap=24)

    p.line("Detalhamento da fatura", bold=True, gap=18)
    p.rule()
    p.line("Data Descrição Parcela Valor (R$)", size=9, bold=True)

    def row(r):
        date, desc, inst, value = r
        return f"{date} {desc}" + (f" {inst}" if inst else "") + f" {br(value)}"

    p.line("Pagamentos e demais créditos", bold=True)
    p.line(row(payment))
    p.line("Compras e parcelamentos", bold=True)
    for r in purchases:
        p.line(row(r))
    p.line("Encargos", bold=True)
    for r in charges:
        p.line(row(r))
    p.rule()
    p.line(f"Total a Pagar R$ {br(total)}", bold=True)
    p.save()


# --------------------------------------------------------------------------- Nubank
def nubank(out: Path):
    previous = D("900.00")
    payment = D("-900.00")
    total = D("1234.56")
    items = [
        ("15 OUT", "Mercado Exemplo - Parcela 2/3", D("99.98")),
        ("18 OUT", "Padaria Ficticia", D("32.50")),
        ("22 OUT", "Transporte Demo", D("45.90")),
        ("28 OUT", "Livraria Amostra", D("120.00")),
        ("02 NOV", "Restaurante Teste", D("210.40")),
        ("05 NOV", "Assinatura Musica Demo", D("21.90")),
        ("09 NOV", "Loja Roupas Exemplo - Parcela 1/4", D("187.50")),
        ("12 NOV", "Farmacia Ficticia", D("64.23")),
        ("14 NOV", "Supermercado Modelo", D("452.15")),
    ]
    check("nubank", previous, [payment] + [i[2] for i in items], total)

    p = Page(out, "Fatura Nubank (exemplo sintético)")
    p.line("nu", size=22, bold=True, gap=30)
    p.line(f"Olá, Demo. Esta é a sua fatura de novembro, no valor de R$ {br(total)}", size=11, gap=22)
    p.line("Data de vencimento: 23 NOV 2026", bold=True)
    p.line("Período vigente: 13 OUT a 13 NOV", gap=24)
    p.line("Resumo da fatura atual", bold=True, gap=18)
    p.rule()
    p.line(f"Fatura anterior R$ {br(previous)}")
    p.line(f"Pagamento recebido \u2212R$ {br(abs(payment))}")
    p.line(f"Total de compras de todos os cartões R$ {br(sum(i[2] for i in items))}")
    p.line(f"Total a pagar R$ {br(total)}", bold=True, gap=24)
    p.line("TRANSAÇÕES DE 13 OUT A 13 NOV", bold=True, gap=18)
    p.rule()
    p.line("Demo User \u2022\u2022\u2022\u2022 0000", bold=True)
    for date, desc, value in items:
        p.line(f"{date} \u2022\u2022\u2022\u2022 0000 {desc} R$ {br(value)}")
    p.line("Pagamentos e Financiamentos", bold=True)
    p.line(f"03 NOV Pagamento em 03 NOV \u2212R$ {br(abs(payment))}")
    p.save()


# --------------------------------------------------------------------------- Diners Ecuador
def diners(out: Path):
    previous = D("640.00")
    payment = ("05/11", "SU PAGO GRACIAS", None, D("-640.00"), None)
    # (date, description, (n, total) installment, installment value, pending balance)
    items = [
        ("22/05", "ALMACEN ELECTRONICO DEMO", (6, 12), D("62.16"), D("372.96")),
        ("25/10", "FARMACIA EJEMPLO", None, D("23.75"), None),
        ("30/10", "SUPERMERCADO FICTICIO", None, D("85.40"), None),
        ("03/11", "RESTAURANTE MUESTRA", None, D("48.90"), None),
        ("08/10", "LIBRERIA DEMO", (2, 3), D("40.00"), D("40.00")),
        ("12/11", "GASOLINERA EJEMPLO", None, D("30.00"), None),
        ("19/11", "INTERESES FINANCIAMIENTO", None, D("4.82"), None),
    ]
    total = D("295.03")
    for _, desc, inst, value, pending in items:
        if inst and value * (inst[1] - inst[0]) != pending:
            raise SystemExit(f"[diners] pending balance mismatch for {desc}")
    check("diners-ec", previous, [payment[3]] + [i[3] for i in items], total)

    p = Page(out, "Estado de cuenta Diners Club Ecuador (ejemplo sintético)")
    p.line("Diners Club", size=18, bold=True, gap=26)
    p.line("ESTADO DE CUENTA - DEMO USER", size=11, bold=True)
    p.line("Tarjeta: 4000 XXXX XXXX 0000   Moneda: USD")
    p.line("FECHA DE CORTE: 19/NOV/2026", bold=True)
    p.line("Fecha máxima de pago: 04 DIC 2026", bold=True, gap=24)
    p.line("RESUMEN", bold=True, gap=18)
    p.rule()
    p.line(f"SALDO ANTERIOR {br(previous)}")
    p.line(f"PAGOS / CRÉDITOS {br(payment[3])}")
    p.line(f"CONSUMOS Y CARGOS {br(sum(i[3] for i in items))}")
    p.line(f"VALOR TOTAL A PAGAR {br(total)}", bold=True)
    p.line(f"PAGO MÍNIMO {br(D('45.00'))}", gap=24)
    p.line("DETALLE DE MOVIMIENTOS", bold=True, gap=18)
    p.rule()
    p.line("FECHA DESCRIPCIÓN (CUOTA) VALOR SALDO PENDIENTE", size=9, bold=True)
    p.line(f"{payment[0]} {payment[1]} {br(payment[3])}")
    for date, desc, inst, value, pending in items:
        if inst:
            p.line(f"{date} {desc} ({inst[0]}/{inst[1]}) {br(value)} {br(pending)}")
        else:
            p.line(f"{date} {desc} {br(value)}")
    p.save()


def main():
    out_dir = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parent
    out_dir.mkdir(parents=True, exist_ok=True)
    santander(out_dir / "santander-example.pdf")
    nubank(out_dir / "nubank-example.pdf")
    diners(out_dir / "diners-ec-example.pdf")
    print(f"Samples written to {out_dir} (font: {FONT})")


if __name__ == "__main__":
    main()
