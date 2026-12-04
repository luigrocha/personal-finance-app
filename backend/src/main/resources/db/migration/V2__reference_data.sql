-- Reference data. All values are synthetic.

INSERT INTO app_user (id, name, email, base_currency) VALUES (1, 'Demo User', 'demo@example.com', 'BRL');

-- Categorization rules: evaluated by descending priority, first match wins (case-insensitive regex).
INSERT INTO category_rule (pattern, category, priority) VALUES
    ('\b(JUROS|IOF|ANUIDADE|MULTA|ENCARGOS|INTERES|COMISION)\b', 'FEES_INTEREST', 100),
    ('AMAZON|SHOPEE|MERCADO\s?LIVRE|MERCADOLIVRE|TIKTOK|TEMU|ALIEXPRESS|SHEIN', 'ONLINE_SHOPPING', 50),
    ('\bUBER\b|99APP|\b99\s?POP\b|CABIFY', 'TRANSPORT', 50),
    ('IFOOD|RESTAURANTE|\bBAR\b|LANCHONETE|PIZZARIA|BURGER|CAFETERIA', 'DINING_OUT', 50),
    ('NETFLIX|SPOTIFY|\bVIVO\b|\bCLARO\b|DISNEY|HBO|YOUTUBE|APPLE\.COM|GOOGLE\s?ONE', 'SUBSCRIPTIONS', 50),
    ('SUPERMERCADO|HORTIFRUTI|SACOLAO|PAO DE ACUCAR|CARREFOUR|ZONA SUL|SUPERMAXI|MEGAMAXI', 'GROCERIES', 50),
    ('DROGARIA|DROGASIL|FARMACIA|PACHECO|RAIA|FYBECA', 'HEALTH', 50),
    ('\bC&A\b|RENNER|\bZARA\b|RIACHUELO|HERING|CENTAURO', 'CLOTHING', 50),
    ('\bLIGHT\b|NATURGY|CEDAE|EMPRESA ELECTRICA', 'UTILITIES', 50),
    ('LATAM|\bGOL\b|\bAZUL\b|AIRBNB|BOOKING|AVIANCA|HOTEL', 'TRAVEL', 50),
    ('UDEMY|COURSERA|ALURA|LIVRARIA', 'EDUCATION', 40),
    ('BARBEARIA|SALAO|BOTICARIO|NATURA', 'PERSONAL_CARE', 40);

-- Monthly budgets (BRL) for the demo user.
INSERT INTO budget (user_id, category, monthly_limit, currency) VALUES
    (1, 'ONLINE_SHOPPING', 300.00, 'BRL'),
    (1, 'CLOTHING',        300.00, 'BRL'),
    (1, 'GROCERIES',       800.00, 'BRL'),
    (1, 'DINING_OUT',      900.00, 'BRL'),
    (1, 'TRANSPORT',       450.00, 'BRL'),
    (1, 'SUBSCRIPTIONS',   700.00, 'BRL');
