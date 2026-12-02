"""Writes Tesoriere's first-version screen mockups (SPEC R16) in English and Italian, phone and Windows.

    python design/mockups/make_mockups.py

Writes design/mockups/en/*.html and design/mockups/it/*.html, each linking ../mockup.css. Render and gate them with
tools/render_screens.py and tools/check_screens.py. Every figure, store and line is invented sample data.
"""
import re
from pathlib import Path

DRAWN = "secondary|field|choice|track|bar|seg|sugg|ask|diff|panel|receipt|primary|tick"  # shapes the not-stock score reads
HERE = Path(__file__).resolve().parent
LANG = "en"


def t(en, it):
    return en if LANG == "en" else it


def eur(v, sign=False):
    s = f"{abs(v):,.2f}"
    if LANG == "it":
        s = s.replace(",", "_").replace(".", ",").replace("_", ".")
    pre = ("+" if v > 0 else "−" if v < 0 else "") if sign else ("−" if v < 0 else "")
    return f"{pre}€{s}" if LANG == "en" else f"{pre}{s} €"


MONTH = lambda: t("December 2026", "dicembre 2026")
CATS = [  # name en, name it, spent, plan
    ("Groceries", "Spesa", 212.40, 300), ("Household", "Casa", 96.10, 80), ("Eating out", "Ristoranti", 58.50, 50),
    ("Transport", "Trasporti", 41.00, 60), ("Health", "Salute", 12.00, 40), ("Gifts", "Regali", 0.00, 30),
]
PLACES = [("this", "This month", "Questo mese"), ("ledger", "Ledger", "Registro"), ("plan", "Plan", "Piano"),
          ("reports", "Reports", "Resoconti")]


def doc(body, cls=""):
    body = re.sub(r'class="(%s)([ "])' % DRAWN, r'data-drawn class="\1\2', body)
    return (f'<!doctype html><html lang="{LANG}"><head><meta charset="utf-8">'
            f'<link rel="stylesheet" href="../mockup.css"></head><body class="{cls}">{body}</body></html>')


# shared pieces ------------------------------------------------------------------------------------------------------

def bottom_nav(on):
    links = "".join(f'<a class="{"on cut-s" if k == on else ""}" href="#" data-purpose="place/{k}"'
                    f'{" data-drawn" if k == on else ""}>{t(en, it)}</a>' for k, en, it in PLACES)
    return f'<nav class="bottom" data-ctx="nav">{links}</nav>'


def rail(on):
    links = "".join(f'<a class="{"on cut-s" if k == on else ""}" href="#" data-purpose="place/{k}"'
                    f'{" data-drawn" if k == on else ""}>{t(en, it)}</a>' for k, en, it in PLACES)
    return (f'<nav class="rail" data-ctx="nav"><div class="mono"><div class="mark cut-s" data-drawn>T</div></div>{links}'
            f'<div class="gap"></div><a class="corner" href="#" data-purpose="settings/open">{t("Settings", "Impostazioni")}</a></nav>')


def phone_head(title, sub=None, left=None, right=None):
    l = (f'<button class="quiet" data-purpose="{left[1]}">{left[0]}</button>') if left else ""
    r = (f'<button class="quiet" data-purpose="{right[1]}">{right[0]}</button>') if right else ""
    s = f'<div class="small">{sub}</div>' if sub else ""
    return f'<header class="head rule-b" data-ctx="top">{l}<div style="flex:1">{s}<h1 class="title">{title}</h1></div>{r}</header>'


def pc_top(title, sub=None, right=""):
    s = f'<div class="small">{sub}</div>' if sub else ""
    return f'<div class="top" data-ctx="top"><div>{s}<h1 class="title">{title}</h1></div>{right}</div>'


def bar(spent, plan):
    if plan <= 0:
        return '<div class="track"></div>'
    if spent <= plan:
        return f'<div class="track"><div class="bar" style="width:{spent / plan * 100:.1f}%"></div></div>'
    return (f'<div class="track"><div class="bar over" style="width:100%"><span class="in" style="width:'
            f'{plan / spent * 100:.1f}%"></span></div></div>')


def cat_rows(cats=CATS):
    out = []
    for en, it, s, p in cats:
        out.append(f'<div class="row tap rule-b" role="button" data-row data-purpose="category/open">'
                   f'<div class="line2"><span class="strong">{t(en, it)}</span><span class="num">{eur(s)} '
                   f'<span class="small">{t("of", "di")} {eur(p)}</span></span></div>{bar(s, p)}</div>')
    return "".join(out)


def savings_panel():
    return (f'<section class="panel cut row" data-drawn data-ctx="savings" style="padding:16px">'
            f'<div class="small">{t("Savings", "Risparmi")}</div><div class="fig">{eur(4820)}</div>'
            f'<div class="small">{t("€610.00 held in 2 goals", "610,00 € messi da parte in 2 obiettivi")} · '
            f'{t("covers about 52 days", "copre circa 52 giorni")}</div></section>')


def inbox():
    return (f'<div data-ctx="inbox">'
            f'<div class="row rule-b head"><div><div class="strong">{t("3 receipts waiting", "3 scontrini in attesa")}</div>'
            f'<div class="small">{t("From Chatelaine, last on 12 December", "Da Chatelaine, l’ultimo del 12 dicembre")}</div></div>'
            f'<button class="secondary" data-purpose="receipts/review">{t("Review", "Rivedi")}</button></div>'
            f'<div class="row rule-b head"><div><div class="strong">{t("Bank statement", "Estratto conto")}</div>'
            f'<div class="small">{t("Last imported for November", "Ultimo importato: novembre")}</div></div>'
            f'<button class="quiet" data-purpose="statement/import">{t("Import", "Importa")}</button></div></div>')


ADD = lambda: f'<button class="primary cut" data-drawn data-purpose="payment/add">{t("Add payment", "Aggiungi pagamento")}</button>'


# screens: each returns (phone body, pc body) -------------------------------------------------------------------------

def this_month():
    total = (f'<div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span>'
             f'<span>{eur(420)} {t("of", "di")} {eur(560)}</span></div>')
    phone = (f'<div class="phone">{phone_head(t("This month", "Questo mese"), MONTH(), right=(t("Settings", "Impostazioni"), "settings/open"))}'
             f'<main class="list">{savings_panel()}{inbox()}{total}{cat_rows()}</main>'
             f'<div class="dock" data-ctx="dock">{ADD()}</div>{bottom_nav("this")}</div>')
    pc = (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:400px minmax(0,640px)">'
          f'<div class="col">{savings_panel()}{inbox()}</div>'
          f'<div class="col list" style="background:var(--surface)">{total}{cat_rows()}</div></div></main>')
    return phone, pc


def receipt_lines():
    groups = [
        (t("Groceries", "Spesa"), [(t("Milk, 1 l", "Latte, 1 l"), 1.29), (t("Pasta, 500 g", "Pasta, 500 g"), 0.99),
                                   (t("Tomatoes", "Pomodori"), 2.40), (t("Parmesan", "Parmigiano"), 6.90)]),
        (t("Household", "Casa"), [(t("Washing-up liquid", "Detersivo piatti"), 2.15), (t("Bin bags", "Sacchi"), 3.20)]),
    ]
    out = []
    for name, lines in groups:
        out.append(f'<div class="group rule-t"><span>{name}</span><span class="num">{eur(sum(v for _, v in lines))}</span></div>')
        for i, (n, v) in enumerate(lines):
            out.append(f'<div class="row line2" role="button" data-row data-purpose="line/move" style="min-height:44px;padding:10px 16px">'
                       f'<span>{n}</span><span class="num">{eur(v)}</span></div>')
    out.append(
        f'<div class="ask" data-ctx="ask"><div class="strong">{t("Pet food", "Cibo animali")} · {eur(31.77)}</div>'
        f'<div class="small">{t("New in Chatelaine, with no category of this name here. Its 2 lines are in no category yet.", "Nuova in Chatelaine, qui non c’è una categoria con questo nome. Le sue 2 righe non hanno ancora categoria.")}</div>'
        f'<div class="acts"><button class="secondary" data-purpose="link/add">{t("Add as a category", "Aggiungi come categoria")}</button>'
        f'<button class="secondary" data-purpose="link/existing">{t("Link to a category", "Collega a una categoria")}</button></div></div>')
    for n, v in [(t("Dry food, 2 kg", "Crocchette, 2 kg"), 24.90), (t("Treats", "Snack"), 6.87)]:
        out.append(f'<div class="row line2" role="button" data-row data-purpose="line/move" style="min-height:44px;padding:10px 16px">'
                   f'<span>{n}</span><span class="num">{eur(v)}</span></div>')
    return "".join(out)


def receipt_card():
    return (f'<section class="receipt cut row" data-drawn data-ctx="receipt" style="padding:16px">'
            f'<div class="small">{t("Saturday 12 December · 18:42", "sabato 12 dicembre · 18:42")}</div>'
            f'<div class="title">Coop · Via Roma</div><div class="fig">{eur(48.70)}</div>'
            f'<div class="small">{t("8 lines from 3 Chatelaine categories", "8 righe da 3 categorie di Chatelaine")}</div></section>')


def review_dock():
    src = (f'<button class="field" data-purpose="source/pick"><span><span class="small">{t("From", "Da")}</span><br>'
           f'{t("Savings", "Risparmi")}</span><span class="caret">▾</span></button>')
    conf = f'<button class="primary off" data-purpose="receipt/confirm">{t("Record", "Registra")} {eur(48.70)}</button>'
    note = f'<div class="small" style="margin-bottom:8px">{t("Pet food needs a category before this can be recorded.", "Cibo animali ha bisogno di una categoria prima di registrare.")}</div>'
    return src, conf, note


def receipt_review(dialog=False):
    src, conf, note = review_dock()
    head = phone_head(t("Receipt 1 of 3", "Scontrino 1 di 3"), None, left=(t("Close", "Chiudi"), "close/review"))
    phone = (f'<div class="phone">{head}<main class="list">{receipt_card()}{receipt_lines()}</main>'
             f'<div class="dock rule-t" data-ctx="dock">{note}<div style="display:flex;gap:12px"><div style="flex:1">{src}</div>'
             f'<div style="flex:1.2">{conf}</div></div></div></div>')
    pc = (f'{rail("this")}<main>{pc_top(t("Receipt 1 of 3", "Scontrino 1 di 3"), t("From Chatelaine", "Da Chatelaine"), f"""<button class="quiet" data-purpose="close/review">{t("Close", "Chiudi")}</button>""")}'
          f'<div class="cols" style="grid-template-columns:minmax(0,600px) 320px">'
          f'<div class="col list" style="background:var(--surface)">{receipt_card()}{receipt_lines()}</div>'
          f'<div class="col" data-ctx="dock" style="gap:16px">{src}<div style="flex:1"></div>{note}{conf}</div></div></main>')
    if dialog:
        d = (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog">'
             f'<h2 class="title">{t("Close this receipt?", "Chiudere questo scontrino?")}</h2>'
             f'<p style="margin-top:8px">{t("Your changes here will be lost: 1 line moved, Pet food added as a category. The receipt stays waiting.", "Le modifiche andranno perse: 1 riga spostata, Cibo animali aggiunta come categoria. Lo scontrino resta in attesa.")}</p>'
             f'<div class="acts"><button class="primary cut" data-drawn data-purpose="dialog/stay">{t("Stay in the review", "Resta nella revisione")}</button>'
             f'<button class="quiet" style="align-self:flex-start" data-purpose="close/discard">{t("Close and lose the changes", "Chiudi e perdi le modifiche")}</button></div></div></div>')
        phone, pc = phone + d, pc + d
    return phone, pc


def statement_rows():
    def bank(on, date, payee, amt, status, extra="", pair_hand=False):
        tk = f'<span class="tick{" on" if on else ""}" role="checkbox" data-purpose="row/tick"><i></i></span>'
        ph = (f'<button class="quiet" data-purpose="pair/hand">{t("Pair by hand", "Abbina a mano")}</button>'
              if pair_hand else "")
        return (f'<div class="rule-b" data-row><div class="bank">{tk}<div class="body">'
                f'<div class="line2"><span class="strong">{payee}</span><span class="num">{eur(amt, True)}</span></div>'
                f'<div class="line2"><span class="small">{date} · {status}</span>{ph}</div></div></div>{extra}</div>')

    sugg = (f'<div class="sugg" data-ctx="sugg"><div class="small">{t("Suggested receipt", "Scontrino suggerito")}</div>'
            f'<div class="line2"><span class="strong">Coop · Via Roma, {t("12 Dec", "12 dic")}</span><span class="num">{eur(-48.70)}</span></div>'
            f'<div class="small">{t("Groceries, Household, Pet food", "Spesa, Casa, Cibo animali")}</div>'
            f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
            f'<button class="secondary" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')
    diff = (f'<div class="diff" data-ctx="diff"><div class="line2"><span>{t("Pairs with the Esselunga receipt of 9 Dec, €38.60", "Si abbina allo scontrino Esselunga del 9 dic, 38,60 €")}</span></div>'
            f'<div class="line2" style="margin-top:8px;align-items:center"><span class="small">{t("Difference", "Differenza")} {eur(-0.40)}</span>'
            f'<button class="field" style="width:auto;min-width:168px" data-purpose="diff/file"><span>{t("File under…", "Archivia in…")}</span><span class="caret">▾</span></button></div></div>')
    return "".join([
        bank(False, t("14 Dec", "14 dic"), "COOP VIA ROMA 0412", -48.70, t("Pair suggested", "Abbinamento suggerito"), sugg),
        bank(False, t("10 Dec", "10 dic"), "ESSELUNGA MI 22", -38.20, t("Pair: file the difference to record it", "Abbinamento: archivia la differenza per registrarlo"), diff),
        bank(True, t("9 Dec", "9 dic"), "FARMACIA CENTRALE", -12.00, t("To record", "Da registrare"), pair_hand=True),
        bank(True, t("7 Dec", "7 dic"), "ATM MILANO", -39.00, t("To record", "Da registrare"), pair_hand=True),
        bank(True, t("5 Dec", "5 dic"), "BONIFICO DA M. ROSSI", 40.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito")),
        bank(False, t("1 Dec", "1 dic"), "AFFITTO DICEMBRE", -650.00, t("Recorded already", "Già registrato")),
    ])


def statement_import():
    head = phone_head(t("Bank statement", "Estratto conto"), t("ING · 1–14 December · 6 rows", "ING · 1–14 dicembre · 6 righe"),
                      left=(t("Close", "Chiudi"), "close/import"))
    conf = f'<button class="primary cut" data-drawn data-purpose="import/confirm">{t("Record 3 rows: €51.00 out, €40.00 in", "Registra 3 righe: 51,00 € in uscita, 40,00 € in entrata")}</button>'
    phone = f'<div class="phone">{head}<main class="list">{statement_rows()}</main><div class="dock rule-t" data-ctx="dock">{conf}</div></div>'
    pc = (f'{rail("this")}<main>{pc_top(t("Bank statement", "Estratto conto"), t("ING · 1–14 December · 6 rows", "ING · 1–14 dicembre · 6 righe"), conf)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,760px)"><div class="col list" style="background:var(--surface)">{statement_rows()}</div></div></main>')
    return phone, pc


def split_parts():
    parts = [(t("Household", "Casa"), 70.00), (t("Gifts", "Regali"), 30.00)]
    rows = "".join(
        f'<div class="row rule-b" data-row style="display:flex;gap:12px;align-items:center">'
        f'<button class="field" style="flex:1" data-purpose="part/category"><span>{c}</span><span class="caret">▾</span></button>'
        f'<button class="field" style="width:128px;justify-content:flex-end" data-purpose="part/amount"><span class="num">{eur(v)}</span></button></div>'
        for c, v in parts)
    rem = (f'<div class="row rule-b line2" data-row><span class="strong">{t("Not assigned yet", "Non ancora assegnati")}</span>'
           f'<span class="num">{eur(20.00)}</span></div>')
    add = f'<div class="row"><button class="secondary" data-purpose="part/add">{t("Add a part", "Aggiungi una parte")}</button></div>'
    return rows + rem + add


def split_card():
    return (f'<section class="panel cut row" data-drawn data-ctx="payment" style="padding:16px">'
            f'<div class="small">{t("Friday 11 December · from Savings", "venerdì 11 dicembre · dai Risparmi")}</div>'
            f'<div class="title">Ikea San Giuliano</div><div class="fig">{eur(120.00)}</div></section>')


def split_editor():
    save = f'<button class="primary cut" data-drawn data-purpose="split/save">{t("Save, €20.00 uncategorised", "Salva, 20,00 € senza categoria")}</button>'
    head = phone_head(t("Split the payment", "Dividi il pagamento"), None, left=(t("Close", "Chiudi"), "close/split"))
    sec = f'<div class="sec"><span>{t("Parts", "Parti")}</span><span>{t("must add up to", "devono fare")} {eur(120)}</span></div>'
    phone = f'<div class="phone">{head}<main class="list">{split_card()}{sec}{split_parts()}</main><div class="dock rule-t" data-ctx="dock">{save}</div></div>'
    pc = (f'{rail("ledger")}<main>{pc_top(t("Split the payment", "Dividi il pagamento"), None, f"""<button class="quiet" data-purpose="close/split">{t("Close", "Chiudi")}</button>""")}'
          f'<div class="cols" style="grid-template-columns:360px minmax(0,520px)"><div class="col">{split_card()}</div>'
          f'<div class="col" style="background:var(--surface)">{sec}{split_parts()}<div style="flex:1"></div>'
          f'<div class="row" data-ctx="dock" style="display:flex;justify-content:flex-end">{save}</div></div></div></main>')
    return phone, pc


def first_run():
    body = (f'<div class="mark big cut" data-drawn>T</div>'
            f'<h1 class="fig" style="margin-top:24px">Tesoriere</h1>'
            f'<p style="margin-top:8px;max-width:34em">{t("Savings, categories and the receipts Chatelaine sends, kept on this device.", "Risparmi, categorie e gli scontrini che manda Chatelaine, tenuti su questo dispositivo.")}</p>'
            f'<div style="display:flex;flex-direction:column;gap:16px;margin-top:32px" data-ctx="choices">'
            f'<button class="choice" data-purpose="start/empty"><span class="strong">{t("Start empty", "Inizia da zero")}</span><br>'
            f'<span class="small">{t("Set your Savings and categories by hand.", "Imposta a mano Risparmi e categorie.")}</span></button>'
            f'<button class="choice" data-purpose="start/import"><span class="strong">{t("Import a Sci-Fin backup", "Importa un backup di Sci-Fin")}</span><br>'
            f'<span class="small">{t("Brings over your ledger, categories, goals and settings.", "Porta registro, categorie, obiettivi e impostazioni.")}</span></button></div>'
            f'<div class="line2" style="margin-top:32px;align-items:center" data-ctx="lang"><span class="small">'
            f'{t("Language: English, as the device", "Lingua: italiano, come il dispositivo")}</span>'
            f'<button class="quiet" data-purpose="language/change">{t("Change", "Cambia")}</button></div>')
    phone = f'<div style="padding:96px 24px 24px">{body}</div>'
    pc = f'<div style="display:flex;justify-content:center;padding-top:96px"><div style="width:480px">{body}</div></div>'
    return phone, pc


def ledger_rows(pick=False):
    days = [
        (t("Saturday 12 December", "sabato 12 dicembre"), [
            ("Coop · Via Roma", t("Groceries, Household, Pet food · receipt", "Spesa, Casa, Cibo animali · scontrino"), -48.70),
            (t("To goal: Holiday", "All’obiettivo: Vacanze"), t("Moved from Savings", "Spostati dai Risparmi"), -100.00)]),
        (t("Friday 11 December", "venerdì 11 dicembre"), [
            ("Ikea San Giuliano", t("Household, Gifts, Uncategorised", "Casa, Regali, Senza categoria"), -120.00)]),
        (t("Thursday 10 December", "giovedì 10 dicembre"), [
            ("Trattoria Da Gino", t("Eating out", "Ristoranti"), -42.00)]),
        (t("Wednesday 9 December", "mercoledì 9 dicembre"), [
            ("Esselunga", t("Groceries, difference · receipt and bank", "Spesa, differenza · scontrino e banca"), -38.20)]),
        (t("Saturday 5 December", "sabato 5 dicembre"), [
            ("Acme Srl", t("Income: salary, logged by hand", "Entrata: stipendio, inserita a mano"), 1850.00)]),
    ]
    out = []
    for d, rows in days:
        out.append(f'<div class="sec">{d}</div>')
        for i, (p, sub, v) in enumerate(rows):
            sel = ' style="background:var(--selected)"' if (pick and d == days[1][0]) else ""
            out.append(f'<div class="row tap rule-b" role="button" data-row data-purpose="entry/open"{sel}>'
                       f'<div class="line2"><span class="strong">{p}</span><span class="num">{eur(v, True)}</span></div>'
                       f'<div class="small">{sub}</div></div>')
    return "".join(out)


def ledger():
    phone = (f'<div class="phone">{phone_head(t("Ledger", "Registro"), MONTH(), right=(t("Search", "Cerca"), "ledger/search"))}'
             f'<main class="list">{ledger_rows()}</main><div class="dock" data-ctx="dock">{ADD()}</div>{bottom_nav("ledger")}</div>')
    detail = (f'{split_card()}<div class="sec"><span>{t("Parts", "Parti")}</span></div>'
              f'<div class="row rule-b line2"><span>{t("Household", "Casa")}</span><span class="num">{eur(70)}</span></div>'
              f'<div class="row rule-b line2"><span>{t("Gifts", "Regali")}</span><span class="num">{eur(30)}</span></div>'
              f'<div class="row rule-b line2"><span class="strong">{t("Uncategorised", "Senza categoria")}</span><span class="num">{eur(20)}</span></div>'
              f'<div class="row" style="display:flex;gap:8px"><button class="secondary" data-purpose="entry/split">{t("Split", "Dividi")}</button>'
              f'<button class="secondary" data-purpose="entry/edit">{t("Edit", "Modifica")}</button></div>')
    pc = (f'{rail("ledger")}<main>{pc_top(t("Ledger", "Registro"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:minmax(0,560px) 400px"><div class="col list" style="background:var(--surface)">{ledger_rows(True)}</div>'
          f'<div class="col" data-ctx="detail">{detail}</div></div></main>')
    return phone, pc


def plan_parts():
    cats = "".join(f'<div class="row tap rule-b line2" role="button" data-row data-purpose="category/edit"><span class="strong">{t(en, it)}</span>'
                   f'<span class="num">{eur(p)}<span class="small"> /{t("month", "mese")}</span></span></div>' for en, it, _, p in CATS[:5])
    goals = "".join(f'<div class="row tap rule-b" role="button" data-row data-purpose="goal/open"><div class="line2"><span class="strong">{n}</span>'
                    f'<span class="num">{eur(s)} <span class="small">{t("of", "di")} {eur(g)}</span></span></div>{bar(s, g)}'
                    f'<div class="small" style="margin-top:4px">{w}</div></div>'
                    for n, s, g, w in [(t("Holiday", "Vacanze"), 400, 1200, t("€100.00 a month, until August", "100,00 € al mese, fino ad agosto")),
                                       (t("New laptop", "Portatile nuovo"), 210, 900, t("€60.00 a month, until April 2028", "60,00 € al mese, fino ad aprile 2028"))])
    rec = "".join(f'<div class="row tap rule-b line2" role="button" data-row data-purpose="recurring/open"><span><span class="strong">{n}</span><br>'
                  f'<span class="small">{d}</span></span><span class="num">{eur(v)}</span></div>'
                  for n, d, v in [(t("Rent", "Affitto"), t("due 1 January · monthly", "scade il 1 gennaio · mensile"), 650),
                                  (t("Phone", "Telefono"), t("due 18 December · monthly", "scade il 18 dicembre · mensile"), 12),
                                  (t("Car insurance", "Assicurazione auto"), t("due 3 March · yearly, €38.50 a month", "scade il 3 marzo · annuale, 38,50 € al mese"), 462)])
    sec = lambda a, b, p, lbl: (f'<div class="sec" style="align-items:center"><span>{a}</span>'
                                f'<button class="quiet" data-purpose="{p}">{lbl}</button></div>')
    return (sec(t("Categories", "Categorie"), "", "add/category", t("Add", "Aggiungi")) + cats,
            sec(t("Goals", "Obiettivi"), "", "add/goal", t("Add", "Aggiungi")) + goals,
            sec(t("Recurring expenses", "Spese ricorrenti"), "", "add/recurring", t("Add", "Aggiungi")) + rec)


def plan():
    c, g, r = plan_parts()
    new = f'<button class="secondary" data-purpose="month/new">{t("Start January", "Inizia gennaio")}</button>'
    phone = (f'<div class="phone">{phone_head(t("Plan", "Piano"), MONTH())}'
             f'<main class="list">{c}{g}{r}</main><div class="dock" data-ctx="dock" style="display:flex;justify-content:flex-end">{new}</div>{bottom_nav("plan")}</div>')
    pc = (f'{rail("plan")}<main>{pc_top(t("Plan", "Piano"), MONTH(), new)}'
          f'<div class="cols" style="grid-template-columns:repeat(3,minmax(0,1fr))">'
          f'<div class="col list" style="background:var(--surface)">{c}</div><div class="col list" style="background:var(--surface)">{g}</div>'
          f'<div class="col list" style="background:var(--surface)">{r}</div></div></main>')
    return phone, pc


def reports_parts():
    figs = (f'<div class="row" style="display:flex;gap:16px" data-ctx="figs">'
            f'<div class="panel cut" data-drawn style="flex:1;padding:12px"><div class="small">{t("Coverage", "Copertura")}</div>'
            f'<div class="title">{t("52 days", "52 giorni")}</div><div class="small">{t("of Savings at recent spending", "di Risparmi alla spesa recente")}</div></div>'
            f'<div class="panel cut" data-drawn style="flex:1;padding:12px"><div class="small">{t("Age of money", "Età del denaro")}</div>'
            f'<div class="title">{t("34 days", "34 giorni")}</div><div class="small">{t("three months ago: 29", "tre mesi fa: 29")}</div></div></div>')
    srt = sorted(CATS, key=lambda c: -c[2])
    top = srt[0][2]
    bars = "".join(f'<div class="row" data-row style="padding:8px 16px"><div class="line2"><span>{t(en, it)}</span><span class="num">{eur(s)}</span></div>'
                   f'<div class="track" style="background:transparent;margin-top:4px"><div class="bar" style="width:{s / top * 100:.1f}%;height:16px"></div></div></div>'
                   for en, it, s, _ in srt if s > 0)
    spend = f'<div class="sec"><span>{t("Spending in December", "Spese di dicembre")}</span><span>{eur(420)}</span></div>{bars}'
    ie = (f'<div class="sec"><span>{t("Income and expenses", "Entrate e uscite")}</span></div>'
          + "".join(f'<div class="row rule-b line2"><span>{m}</span><span class="num">{eur(i, True)} / {eur(-e)}</span></div>'
                    for m, i, e in [(t("December, so far", "dicembre, finora"), 1850, 420), (t("November", "novembre"), 1850, 1512),
                                    (t("October", "ottobre"), 1850, 1630)]))
    return figs, spend, ie


def reports():
    figs, spend, ie = reports_parts()
    month = f'<button class="quiet" data-purpose="report/month">{t("Change month", "Cambia mese")}</button>'
    phone = (f'<div class="phone">{phone_head(t("Reports", "Resoconti"), MONTH(), right=(t("Month", "Mese"), "report/month"))}'
             f'<main class="list">{figs}{spend}{ie}</main>{bottom_nav("reports")}</div>')
    pc = (f'{rail("reports")}<main>{pc_top(t("Reports", "Resoconti"), MONTH(), month)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,560px) minmax(0,440px)"><div class="col" style="background:var(--surface)">{spend}</div>'
          f'<div class="col">{figs}{ie}</div></div></main>')
    return phone, pc


def settings_parts():
    def s(lbl, val, p):
        return (f'<button class="set rule-b" data-row data-purpose="setting/{p.split("/")[0]}"><span class="strong">{lbl}</span>'
                f'<span class="small" style="text-align:right">{val} ›</span></button>')
    accent = (f'<div class="set rule-b" data-row><span class="strong">{t("Accent", "Colore")}</span>'
              f'<span class="seg" role="radiogroup"><span class="on" role="radio" data-purpose="accent/steel">{t("Steel", "Acciaio")}</span>'
              f'<span role="radio" data-purpose="accent/mauve">{t("Mauve", "Malva")}</span></span></div>')
    look = (f'<div class="sec">{t("Look and language", "Aspetto e lingua")}</div>'
            + s(t("Theme", "Tema"), t("As the device", "Come il dispositivo"), "theme/pick") + accent
            + s(t("Language", "Lingua"), t("English, as the device", "Italiano, come il dispositivo"), "language/change"))
    rec = (f'<div class="sec">{t("Chatelaine receipts", "Scontrini di Chatelaine")}</div>'
           + s(t("Receipt folder", "Cartella scontrini"), "Documents/Chatelaine", "receipts/folder")
           + s(t("Pick up receipts", "Raccogli scontrini"), t("When the app opens", "All’apertura dell’app"), "receipts/pickup")
           + s(t("Category links", "Collegamenti categorie"), t("8 linked", "8 collegate"), "receipts/links"))
    rest = (f'<div class="sec">{t("Your data", "I tuoi dati")}</div>'
            + s(t("Backup and automatic copies", "Backup e copie automatiche"), t("Weekly, last on 7 Dec", "Settimanale, l’ultimo il 7 dic"), "backup/open")
            + s(t("App lock", "Blocco app"), t("Off", "No"), "lock/open")
            + s(t("Profiles", "Profili"), t("Off", "No"), "profiles/open")
            + s(t("Trash", "Cestino"), t("3 items", "3 elementi"), "trash/open")
            + s(t("Science topics", "Argomenti scientifici"), t("Off", "No"), "science/open"))
    return look, rec, rest


def settings():
    look, rec, rest = settings_parts()
    phone = (f'<div class="phone">{phone_head(t("Settings", "Impostazioni"), None, left=(t("Back", "Indietro"), "settings/back"))}'
             f'<main class="list">{look}{rec}{rest}</main></div>')
    links = "".join(f'<div class="row rule-b line2" data-row><span>{a}</span><span class="small">→ {b}</span></div>'
                    for a, b in [(t("Groceries", "Spesa"), t("Groceries", "Spesa")), (t("Cleaning", "Pulizie"), t("Household", "Casa")),
                                 (t("Pet food", "Cibo animali"), t("Pet food", "Cibo animali"))])
    pc = (f'{rail("")}<main>{pc_top(t("Settings", "Impostazioni"))}'
          f'<div class="cols" style="grid-template-columns:minmax(0,480px) minmax(0,440px)"><div class="col list" style="background:var(--surface)">{look}{rec}{rest}</div>'
          f'<div class="col" style="background:var(--surface)" data-ctx="links"><div class="sec">{t("Category links: Chatelaine → Tesoriere", "Collegamenti: Chatelaine → Tesoriere")}</div>{links}</div></div></main>')
    return phone, pc


SCREENS = {"this-month": this_month, "receipt-review": receipt_review,
           "receipt-close": lambda: receipt_review(dialog=True), "statement-import": statement_import,
           "split-editor": split_editor, "first-run": first_run, "ledger": ledger, "plan": plan, "reports": reports,
           "settings": settings}


def main():
    global LANG
    n = 0
    for LANG in ("en", "it"):
        out = HERE / LANG
        out.mkdir(exist_ok=True)
        for name, fn in SCREENS.items():
            phone, pc = fn()
            (out / f"phone-{name}.html").write_text(doc(phone), encoding="utf-8")
            (out / f"windows-{name}.html").write_text(doc(pc, "pc" if pc.startswith("<nav") else ""), encoding="utf-8")
            n += 2
    print("wrote", n, "pages")


if __name__ == "__main__":
    main()
