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
    return f"{pre}€{s}"


MONTH = lambda: t("December 2026", "dicembre 2026")
CATS = [  # name en, name it, spent, plan
    ("Groceries", "Spesa", 212.40, 300), ("Household", "Casa", 96.10, 80), ("Eating out", "Ristoranti", 58.50, 50),
    ("Transport", "Trasporti", 41.00, 60), ("Health", "Salute", 12.00, 40), ("Gifts", "Regali", 0.00, 30),
]
PLACES = [("this", "This month", "Questo mese"), ("ledger", "Ledger", "Registro"), ("plan", "Plan", "Piano"),
          ("reports", "Reports", "Resoconti")]


def doc(body, cls=""):
    body = re.sub(r'class="(%s)([ "])' % DRAWN, r'data-drawn class="\1\2', body)
    body = body.replace('class="primary', 'data-primary class="primary')  # the screen's declared primary action
    return (f'<!doctype html><html lang="{LANG}"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">'
            f'<link rel="stylesheet" href="../mockup.css"></head><body class="{cls}">{body}</body></html>')


# shared pieces ------------------------------------------------------------------------------------------------------

def bottom_nav(on):
    links = "".join(f'<a class="{"on cut-s" if k == on else ""}" href="#" data-purpose="place/{k}"'
                    f'{" data-drawn" if k == on else ""}>{t(en, it)}</a>' for k, en, it in PLACES)
    return f'<nav class="bottom" data-ctx="nav" data-text-scale="fixed">{links}</nav>'


def rail(on):
    links = "".join(f'<a class="{"on cut-s" if k == on else ""}" href="#" data-purpose="place/{k}"'
                    f'{" data-drawn" if k == on else ""}>{t(en, it)}</a>' for k, en, it in PLACES)
    return (f'<nav class="rail" data-ctx="nav" data-text-scale="fixed"><div class="mono"><div class="mark cut-s" data-drawn>T</div></div>{links}'
            f'<div class="gap"></div><a class="corner" href="#" data-purpose="settings/open">{t("Settings", "Impostazioni")}</a></nav>')


def phone_head(title, sub=None, left=None, right=None):
    l = (f'<button class="quiet" data-purpose="{left[1]}">{left[0]}</button>') if left else ""
    r = (f'<button class="quiet" data-purpose="{right[1]}">{right[0]}</button>') if right else ""
    # one header shape on every screen: the title row and the line under it are always there, so the header keeps one
    # height and the title one place whether or not a screen has a subtitle or a Close
    return (f'<header class="bar-top three rule-b" data-ctx="top"><span class="hl">{l}</span><h1 class="title">{title}</h1>'
            f'<span class="hr">{r}</span><div class="small hsub">{sub or ""}</div></header>')


def pc_top(title, sub=None, right=""):
    return (f'<div class="top" data-ctx="top"><h1 class="title">{title}</h1><div class="small hsub">{sub or ""}</div>'
            f'<div class="tact">{right}</div></div>')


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
            f'<div class="small">{t("Savings", "Risparmi")}</div><div class="fig" data-text-scale="fixed">{eur(4820)}</div>'
            f'<div class="small">{t("€610.00 held in 2 goals", "€610,00 messi da parte in 2 obiettivi")} · '
            f'{t("covers about 52 days", "copre circa 52 giorni")}</div></section>')


def inbox(waiting=3, refused=0, receipts=True):
    """[waiting]: receipts ready to review; [refused]: files not taken (R30), with their own row; [receipts] False in a
    Profile that does not hold the receipt folder (R28, R112), which shows no receipts row at all."""
    w = t(f"{waiting} receipts waiting", f"{waiting} scontrini in attesa") if waiting != 1 else t("1 receipt waiting", "1 scontrino in attesa")
    rec = (f'<div class="row rule-b head"><div><div class="strong">{w}</div>'
           f'<div class="small">{t("From Chatelaine, last on 12 December", "Da Chatelaine, l’ultimo del 12 dicembre")}</div></div>'
           f'<button class="secondary" data-purpose="inbox/receipts">{t("Review", "Rivedi")}</button></div>') if receipts else ""
    if refused:
        rec += (f'<div class="row rule-b head"><div><div class="strong">{t(f"{refused} files not taken", f"{refused} file non presi")}</div>'
                f'<div class="small">{t("They stay in the folder; nothing was recorded from them.", "Restano nella cartella; non è stato registrato nulla.")}</div></div>'
                f'<button class="secondary" data-purpose="inbox/refused">{t("Show", "Mostra")}</button></div>')
    return (f'<div data-ctx="inbox">{rec}'
            f'<div class="row rule-b head"><div><div class="strong">{t("Bank statement", "Estratto conto")}</div>'
            f'<div class="small">{t("Last imported for November", "Ultimo importato: novembre")}</div></div>'
            f'<button class="secondary" data-purpose="inbox/statement">{t("Import", "Importa")}</button></div></div>')


ADD = lambda: f'<button class="primary cut" data-drawn data-purpose="payment/add">{t("Add payment", "Aggiungi pagamento")}</button>'


def phone_frame(head, main, action="", place=None, strip=None):
    """One phone layout for every screen: the status bar's room, the header, the content, then the bottom bar on a
    place screen or a strip of the same height holding the task's own controls, then the action in one fixed spot,
    then the gesture bar's room. Nothing tappable sits in either system band."""
    mid = bottom_nav(place) if place else f'<div class="strip rule-t" data-ctx="strip">{strip or ""}</div>'
    dock = f'<div class="dock fixed-dock" data-ctx="dock">{action}</div>'
    return (f'<div class="phone"><div class="sys-top" aria-hidden="true"><span>12:30</span></div>{head}'
            f'<main class="list">{main}</main>{mid}{dock}<div class="sys-bottom" aria-hidden="true"><i></i></div></div>')


# screens: each returns (phone body, pc body) -------------------------------------------------------------------------

def recent():
    rows = [("Coop · Via Roma", t("12 Dec · receipt", "12 dic · scontrino"), -48.70),
            ("Ikea San Giuliano", t("11 Dec", "11 dic"), -120.00),
            ("Trattoria Da Gino", t("10 Dec", "10 dic"), -42.00),
            ("Esselunga", t("9 Dec · receipt and bank", "9 dic · scontrino e banca"), -38.20)]
    return (f'<div class="sec"><span>{t("Latest in the ledger", "Ultimi nel registro")}</span></div>'
            + "".join(f'<div class="row tap rule-b" role="button" data-row data-purpose="entry/open"><div class="line2">'
                      f'<span class="strong">{p}</span><span class="num">{eur(v, True)}</span></div><div class="small">{d}</div></div>'
                      for p, d, v in rows))


def this_month():
    total = (f'<div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span>'
             f'<span>{eur(420)} {t("of", "di")} {eur(560)}</span></div>')
    phone = phone_frame(phone_head(t("This month", "Questo mese"), MONTH(), right=(t("Settings", "Impostazioni"), "settings/open")),
                        savings_panel() + inbox() + total + cat_rows(), ADD(), place="this")
    pc = (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:400px minmax(0,1fr)">'
          f'<div class="col list">{savings_panel()}{inbox()}{recent()}</div>'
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
            out.append(f'<div class="row line2" role="button" data-row data-purpose="line/move" style="min-height:44px;padding:12px 16px">'
                       f'<span>{n}</span><span class="num">{eur(v)} <span class="caret">›</span></span></div>')
    out.append(
        f'<div class="ask" data-ctx="ask"><div class="strong">{t("Pet food", "Cibo animali")} · {eur(31.77)}</div>'
        f'<div class="small">{t("New in Chatelaine, with no category of this name here. Its 2 lines are in no category yet.", "Nuova in Chatelaine, qui non c’è una categoria con questo nome. Le sue 2 righe non hanno ancora categoria.")}</div>'
        f'<div class="acts"><button class="secondary" data-purpose="link/add">{t("Add as a category", "Aggiungi come categoria")}</button>'
        f'<button class="secondary" data-purpose="link/existing">{t("Link to a category", "Collega a una categoria")}</button></div></div>')
    for n, v in [(t("Dry food, 2 kg", "Crocchette, 2 kg"), 24.90), (t("Treats", "Snack"), 6.87)]:
        out.append(f'<div class="row line2" role="button" data-row data-purpose="line/move" style="min-height:44px;padding:12px 16px">'
                   f'<span>{n}</span><span class="num">{eur(v)} <span class="caret">›</span></span></div>')
    return "".join(out)


def receipt_card():
    return (f'<section class="receipt cut row" data-drawn data-ctx="receipt" style="padding:16px">'
            f'<div class="small">{t("Saturday 12 December", "sabato 12 dicembre")}</div>'
            f'<div class="title">Coop · Via Roma</div><div class="fig" data-text-scale="fixed">{eur(48.70)}</div>'
            f'<div class="small">{t("8 lines from 3 Chatelaine categories", "8 righe da 3 categorie di Chatelaine")}</div></section>')


def review_dock():
    src = (f'<button class="field" data-purpose="source/pick"><span><span class="small">{t("From", "Da")}</span><br>'
           f'{t("Savings", "Risparmi")}</span><span class="caret">▾</span></button>')
    conf = f'<button class="primary off" aria-disabled="true" data-purpose="receipt/confirm">{t("Record", "Registra")} {eur(48.70)}</button>'
    note = f'<div class="small" style="margin-bottom:8px">{t("Pet food needs a category before this can be recorded.", "Cibo animali ha bisogno di una categoria prima di registrare.")}</div>'
    return src, conf, note


def files_by_cat():
    rows = [(t("Groceries", "Spesa"), 11.58), (t("Household", "Casa"), 5.35),
            (t("Pet food: no category yet", "Cibo animali: ancora senza categoria"), 31.77)]
    return (f'<div style="background:var(--surface)"><div class="sec"><span>{t("Records as", "Si registra come")}</span>'
            f'<span>{eur(48.70)}</span></div>'
            + "".join(f'<div class="row rule-b line2"><span>{n}</span><span class="num">{eur(v)}</span></div>' for n, v in rows)
            + '</div>')


def receipt_review(dialog=False):
    src, conf, note = review_dock()
    head = phone_head(t("Receipt 1 of 3", "Scontrino 1 di 3"), t("From Chatelaine · 2 more waiting", "Da Chatelaine · altri 2 in attesa"), left=(t("Close", "Chiudi"), "close/review"), right=(t("Later", "Dopo"), "close/later"))
    phone = phone_frame(head, receipt_card() + receipt_lines(), note.replace('margin-bottom:8px', 'margin:0 0 4px') + conf,
                        strip=src)
    pc = (f'{rail("this")}<main>{pc_top(t("Receipt 1 of 3", "Scontrino 1 di 3"), t("From Chatelaine", "Da Chatelaine"), f"""<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/review">{t("Close", "Chiudi")}</button><button class="quiet" data-purpose="close/later">{t("Later", "Dopo")}</button>{conf}</div>""")}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 360px">'
          f'<div class="col list" style="background:var(--surface)">{receipt_card()}{receipt_lines()}</div>'
          f'<div class="col" data-ctx="dock" style="gap:16px;overflow:hidden"><div class="list" style="flex:1 1 0;min-height:0;display:flex;flex-direction:column;gap:16px">{src}{files_by_cat()}</div>{note}</div></div></main>')
    if dialog:
        d = (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true">'
             f'<h2 class="title">{t("Close this receipt?", "Chiudere questo scontrino?")}</h2>'
             f'<p style="margin-top:8px">{t("Your change here will be lost: 1 line moved to another category. The receipt stays waiting.", "La modifica andrà persa: 1 riga spostata in un’altra categoria. Lo scontrino resta in attesa.")}</p>'
             f'<div class="acts"><button class="primary cut" data-drawn data-purpose="dialog/stay">{t("Stay in the review", "Resta nella revisione")}</button>'
             f'<button class="quiet" style="align-self:flex-start" data-purpose="close/discard">{t("Close and lose the changes", "Chiudi e perdi le modifiche")}</button></div></div></div>')
        phone, pc = phone + d, pc + d
    return phone, pc


def bank(on, date, payee, amt, status, extra="", pair_hand=False, kind="", filed=None, reason=None, remove=False):
    """One statement row. [filed]: the category an outflow to record is filed under (R107), or "" for none yet, shown
    as the field that opens the category picker; None for a row that files nothing (money in, recorded, a pair).
    [reason]: a row left unticked, set aside with this reason (R154), or "" for none yet. [remove]: a row added by
    hand (R152), whose status line has Remove where a bank row's has Pair by hand."""
    if kind == "pair":  # a suggested or pending pair: nothing to tick until the suggestion is turned down (R107)
        tk = '<span class="tick none" aria-hidden="true"></span>'
    else:
        tk = (f'<span class="tick{" on" if on else ""}{" dup" if kind == "dup" else ""}" role="checkbox" '
              f'data-purpose="row/tick"><i></i></span>')
    ph = (f'<button class="quiet" data-purpose="pair/hand">{t("Pair by hand", "Abbina a mano")}</button>'
          if pair_hand else "")
    if remove:  # one family with File incomplete's Remove: each takes back what was added on its own line
        ph = f'<button class="quiet" data-purpose="remove/row">{t("Remove", "Rimuovi")}</button>'
    # the field opens the category picker, so it shares the picker's family (one family is told apart by its labels)
    fl = (f'<button class="field" style="margin-top:8px" data-purpose="pick/row-category"><span>{filed or t("File under…", "Archivia in…")}</span>'
          f'<span class="caret">▾</span></button>') if filed is not None else ""
    if reason is not None:  # the reason's field opens the reasons' picker, in the pickers' family as the category's
        fl = (f'<button class="field" style="margin-top:8px" data-purpose="pick/reason"><span>{reason or t("Why is it left out?", "Perché resta fuori?")}</span>'
              f'<span class="caret">▾</span></button>')
    return (f'<div class="rule-b" data-row><div class="bank">{tk}<div class="body">'
            f'<div class="line2"><span class="strong">{payee}</span><span class="num">{eur(amt, True)}</span></div>'
            f'<div class="line2"><span class="small">{date} · {status}</span>{ph}</div>{fl}</div></div>{extra}</div>')


STATEMENT_FILE = "movimenti-dicembre.csv"  # the statement's line names its file: a statement names no bank (R103)
STATEMENT_LINE = lambda: t(f"{STATEMENT_FILE} · 1–14 December · 6 rows", f"{STATEMENT_FILE} · 1°–14 dicembre · 6 righe")


def statement_rows(filed=True):
    """[filed] False: the Farmacia row is ticked with no category yet, which keeps Record off (R107)."""
    sugg = (f'<div class="sugg" data-ctx="sugg"><div class="small">{t("Suggested receipt", "Scontrino suggerito")}</div>'
            f'<div class="line2"><span class="strong">Coop · Via Roma, {t("12 Dec", "12 dic")}</span><span class="num">{eur(-48.70)}</span></div>'
            f'<div class="small">{t("Groceries, Household, Pet food · pairing records it now, as one payment", "Spesa, Casa, Cibo animali · abbinare lo registra subito, come un solo pagamento")}</div>'
            f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
            f'<button class="secondary" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')
    diff = (f'<div class="diff" data-ctx="diff"><div><span>{t("Pairs with the Esselunga receipt of 9 Dec, €38.60", "Si abbina allo scontrino Esselunga del 9 dic, €38,60")}</span></div>'
            f'<div class="line2" style="margin-top:8px;align-items:center"><span class="small">{t("Difference", "Differenza")} {eur(-0.40)}</span>'
            f'<button class="field" style="width:auto;min-width:168px" data-purpose="diff/file"><span>{t("File under…", "Archivia in…")}</span><span class="caret">▾</span></button></div>'
            # the pair's own choices, as a suggestion's: Pair stays off until the difference is filed (R39, R118)
            f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
            f'<button class="secondary off" aria-disabled="true" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')
    return "".join([
        bank(False, t("14 Dec", "14 dic"), "COOP VIA ROMA 0412", -48.70, t("Pair suggested", "Abbinamento suggerito"), sugg, kind="pair"),
        bank(False, t("10 Dec", "10 dic"), "ESSELUNGA MI 22", -38.20, t("Pair: file the difference to record it", "Abbinamento: archivia la differenza per registrarlo"), diff, kind="pair"),
        bank(True, t("9 Dec", "9 dic"), "FARMACIA CENTRALE", -12.00, t("To record", "Da registrare"), pair_hand=True, filed=t("Health", "Salute") if filed else ""),
        bank(True, t("7 Dec", "7 dic"), "ATM MILANO", -39.00, t("To record", "Da registrare"), pair_hand=True, filed=t("Transport", "Trasporti")),
        bank(True, t("5 Dec", "5 dic"), "BONIFICO DA M. ROSSI", 40.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito")),
        bank(False, t("1 Dec", "1° dic"), "AFFITTO DICEMBRE", -650.00, t("Recorded already: tick only to record it again", "Già registrato: spunta solo per registrarlo di nuovo"), kind="dup"),
    ])


def import_summary():
    rows = [(t("To record, ticked", "Da registrare, spuntate"), "3"), (t("Money out", "In uscita"), eur(51.00)),
            (t("Money in, to Savings", "In entrata, nei Risparmi"), eur(40.00)),
            (t("Pairs waiting for you", "Abbinamenti in attesa"), "2"), (t("Recorded already", "Già registrate"), "1")]
    return (f'<div class="sec"><span>{t("This statement", "Questo estratto")}</span></div>'
            + "".join(f'<div class="row rule-b line2"><span>{a}</span><span class="num">{b}</span></div>' for a, b in rows))


def statement_import():
    head = phone_head(t("Bank statement", "Estratto conto"), STATEMENT_LINE(),
                      left=(t("Close", "Chiudi"), "close/import"))
    conf = f'<button class="primary cut" data-drawn data-purpose="import/confirm">{t("Record 3 rows: €51.00 out, €40.00 in", "Registra 3 righe: €51,00 escono, €40,00 entrano")}</button>'
    strip = f'<div class="small">{t("3 ticked · 2 pairs waiting for you · 1 recorded already", "3 spuntate · 2 abbinamenti in attesa · 1 già registrata")}</div>'
    phone = phone_frame(head, statement_rows(), conf, strip=strip)
    # Close top right on the PC, as R16's "Close on a review" row says (R107)
    top = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/import">{t("Close", "Chiudi")}</button>{conf}</div>'
    pc = (f'{rail("this")}<main>{pc_top(t("Bank statement", "Estratto conto"), STATEMENT_LINE(), top)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 360px"><div class="col list" style="background:var(--surface)">{statement_rows()}</div>'
          f'<div class="col" style="background:var(--surface);align-self:start">{import_summary()}</div></div></main>')
    return phone, pc


def split_parts(filed=False):
    """[filed]: the whole 120.00 in parts, Gifts 50.00, so no remainder row (R23)."""
    parts = [(t("Household", "Casa"), 70.00), (t("Gifts", "Regali"), 50.00 if filed else 30.00)]
    rows = "".join(
        f'<div class="row rule-b" data-row style="display:flex;gap:12px;align-items:center">'
        f'<button class="field" style="flex:1" data-purpose="part/category"><span>{c}</span><span class="caret">▾</span></button>'
        f'<button class="field" style="width:128px;justify-content:flex-end" data-purpose="part/amount"><span class="num">{eur(v)}</span></button></div>'
        for c, v in parts)
    rem = (f'<div class="row rule-b line2" data-row><span class="strong">{t("Left to file", "Da archiviare")}</span>'
           f'<span class="num">{eur(20.00)}</span></div>')
    add = f'<div class="row"><button class="secondary" data-purpose="part/add">{t("Add a part", "Aggiungi una parte")}</button></div>'
    return rows + ("" if filed else rem) + add


def split_card():
    return (f'<section class="panel cut row" data-drawn data-ctx="payment" style="padding:16px">'
            f'<div class="small">{t("Friday 11 December · from Savings", "venerdì 11 dicembre · dai Risparmi")}</div>'
            f'<div class="title">Ikea San Giuliano</div><div class="fig" data-text-scale="fixed">{eur(120.00)}</div></section>')


def pay_fields():
    rows = [(t("Date", "Data"), t("Friday 11 December", "venerdì 11 dicembre"), "pay/date"),
            (t("Payee", "Beneficiario"), "Ikea San Giuliano", "pay/payee"),
            (t("From", "Da"), t("Savings", "Risparmi"), "pay/source"),
            (t("Bank row", "Riga bancaria"), t("none, entered by hand", "nessuna, inserito a mano"), "")]
    out = []
    for lbl, val, pur in rows:
        if pur:
            out.append(f'<div class="row rule-b"><div class="small">{lbl}</div><button class="field" data-purpose="{pur}">'
                       f'<span>{val}</span><span class="caret">▾</span></button></div>')
        else:
            out.append(f'<div class="row rule-b"><div class="small">{lbl}</div><div>{val}</div></div>')
    return "".join(out)


def split_save(on=False):
    """Save stays off while a remainder is left (R23); [on] once all is filed."""
    if on:
        return f'<button class="primary cut" data-purpose="split/save">{t("Save payment, €120.00", "Salva pagamento, €120,00")}</button>'
    return f'<button class="primary off" aria-disabled="true" data-purpose="split/save">{t("Save payment, €120.00", "Salva pagamento, €120,00")}</button>'


def split_note():
    return t("€20.00 is in no category yet. Give it to a part to save.", "€20,00 non sono ancora in una categoria. Assegnali a una parte per salvare.")


def split_editor(failed=False):
    """[failed]: all 120.00 filed and Saved, the write not stored: the strip (phone) or the parts' top (PC) says so."""
    note_ = "" if failed else split_note()
    save = (f'<div class="small" style="margin:0 0 4px">{note_}</div>' if note_ else "") + split_save(on=failed)
    head = phone_head(t("Split the payment", "Dividi il pagamento"), t("Ikea San Giuliano · 11 December", "Ikea San Giuliano · 11 dicembre"), left=(t("Close", "Chiudi"), "close/split"))
    sec = f'<div class="sec"><span>{t("Parts", "Parti")}</span><span>{eur(120)} {t("in all", "in tutto")}</span></div>'
    note = SAVE_FAILED() if failed else t("€100.00 in categories · €20.00 left to file", "€100,00 in categorie · €20,00 da archiviare")
    phone = phone_frame(head, split_card() + sec + split_parts(failed), save,
                        strip=f'<div class="small"{" data-ctx=\"save-failed\"" if failed else ""}>{note}</div>')
    if failed:
        sec = f'<div class="row rule-b small" data-ctx="save-failed">{SAVE_FAILED()}</div>' + sec
    pc = (f'{rail("ledger")}<main>{pc_top(t("Split the payment", "Dividi il pagamento"), None, f"""<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/split">{t("Close", "Chiudi")}</button>{split_save(on=failed)}</div>""")}'
          f'<div class="cols" style="grid-template-columns:360px minmax(0,1fr)"><div class="col">{split_card()}{pay_fields()}</div>'
          f'<div class="col" style="background:var(--surface)">{sec}{split_parts(failed)}{f"""<div class="row small">{note_}</div>""" if note_ else ""}</div></div></main>')
    return phone, pc


def first_body():
    return (f'<div class="mark big cut" data-drawn>T</div>'
            f'<h1 class="fig" data-text-scale="fixed" style="margin-top:24px">Tesoriere</h1>'
            f'<p style="margin-top:8px;max-width:34em">{t("Savings, categories and the receipts Chatelaine sends, kept on this device.", "Risparmi, categorie e gli scontrini che manda Chatelaine, tenuti su questo dispositivo.")}</p>'
            f'<div style="display:flex;flex-direction:column;gap:16px;margin-top:32px" data-ctx="choices">'
            f'<button class="choice" data-purpose="start/empty"><span class="strong">{t("Start empty", "Inizia da zero")}</span><br>'
            f'<span class="small">{t("Set your Savings and categories by hand.", "Imposta a mano Risparmi e categorie.")}</span></button>'
            f'<button class="choice" data-purpose="start/import"><span class="strong">{t("Import a Sci-Fin backup", "Importa un backup di Sci-Fin")}</span><br>'
            f'<span class="small">{t("Brings over your ledger, categories, goals and settings.", "Porta registro, categorie, obiettivi e impostazioni.")}</span></button></div>'
            f'<div class="line2" style="margin-top:32px;align-items:center" data-ctx="lang"><span class="small">'
            f'{t("Language: English, as the device", "Lingua: italiano, come il dispositivo")}</span>'
            f'<button class="quiet" data-purpose="language/change">{t("Change", "Cambia")}</button></div>')


FIRST_BODY = lambda: first_body()


def first_run():
    body = first_body()
    phone = (f'<div class="phone"><div class="sys-top" aria-hidden="true"><span>12:30</span></div>'
             f'<div style="flex:1;padding:24px 16px;display:flex;flex-direction:column;justify-content:flex-end">{body}</div>'
             f'<div class="sys-bottom" aria-hidden="true"><i></i></div></div>')
    pc = f'<div style="display:flex;justify-content:center;padding-top:96px"><div style="width:480px">{body}</div></div>'
    return phone, pc


def ledger_rows(pick=False):
    days = [
        (t("Saturday 12 December", "sabato 12 dicembre"), [
            ("Coop · Via Roma", t("Groceries, Household, Pet food · receipt", "Spesa, Casa, Cibo animali · scontrino"), -48.70),
            (t("To goal: Holiday", "All’obiettivo: Vacanze"), t("Moved from Savings", "Spostati dai Risparmi"), -100.00)]),
        (t("Friday 11 December", "venerdì 11 dicembre"), [
            ("Ikea San Giuliano", t("Household, Gifts", "Casa, Regali"), -120.00)]),
        (t("Thursday 10 December", "giovedì 10 dicembre"), [
            ("Trattoria Da Gino", t("Eating out", "Ristoranti"), -42.00)]),
        (t("Wednesday 9 December", "mercoledì 9 dicembre"), [
            ("Esselunga", t("Groceries, difference · receipt and bank", "Spesa, differenza · scontrino e banca"), -38.20)]),
        (t("Saturday 5 December", "sabato 5 dicembre"), [
            ("Acme Srl", t("Income: salary, logged by hand", "Entrata: stipendio, inserita a mano"), 1850.00)]),
        # a card charge imported from Sci-Fin: one part in no category (R135); a payment entered here always has one (R21, R23)
        (t("Tuesday 1 December", "martedì 1° dicembre"), [
            ("Orbita card", t("Uncategorised", "Senza categoria"), -40.00)]),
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
    phone = phone_frame(phone_head(t("Ledger", "Registro"), MONTH(), right=(t("Search", "Cerca"), "ledger/search")),
                        ledger_rows(), ADD(), place="ledger")
    detail = (f'{split_card()}<div class="sec"><span>{t("Parts", "Parti")}</span></div>'
              f'<div class="row rule-b line2"><span>{t("Household", "Casa")}</span><span class="num">{eur(70)}</span></div>'
              f'<div class="row rule-b line2"><span>{t("Gifts", "Regali")}</span><span class="num">{eur(50)}</span></div>'
              f'<div class="row" style="display:flex;gap:8px"><button class="secondary" data-purpose="entry/split">{t("Split", "Dividi")}</button>'
              f'<button class="secondary" data-purpose="entry/edit">{t("Edit", "Modifica")}</button></div>')
    pc = (f'{rail("ledger")}<main>{pc_top(t("Ledger", "Registro"), MONTH(), f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="ledger/search">{t("Search", "Cerca")}</button>{ADD()}</div>')}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 400px"><div class="col list" style="background:var(--surface)">{ledger_rows(True)}</div>'
          f'<div class="col" data-ctx="detail">{detail}</div></div></main>')
    return phone, pc


def plan_parts():
    cats = "".join(f'<div class="row rule-b line2" role="button" data-row data-purpose="category/edit" style="min-height:48px"><span class="strong">{t(en, it)}</span>'
                   f'<span class="num">{eur(p)}<span class="small"> /{t("month", "mese")}</span> <span class="caret">›</span></span></div>' for en, it, _, p in CATS)
    goals = "".join(f'<div class="row tap rule-b" role="button" data-row data-purpose="goal/open"><div class="line2"><span class="strong">{n}</span>'
                    f'<span class="num">{eur(s)} <span class="small">{t("of", "di")} {eur(g)}</span></span></div>{bar(s, g)}'
                    f'<div class="small" style="margin-top:4px">{w}</div></div>'
                    for n, s, g, w in [(t("Holiday", "Vacanze"), 400, 1200, t("€100.00 a month, until August", "€100,00 al mese, fino ad agosto")),
                                       (t("New laptop", "Portatile nuovo"), 210, 900, t("€60.00 a month, until December 2027", "€60,00 al mese, fino a dicembre 2027"))])
    rec = "".join(f'<div class="row tap rule-b line2" role="button" data-row data-purpose="recurring/open"><span><span class="strong">{n}</span><br>'
                  f'<span class="small">{d}</span></span><span class="num">{eur(v)}</span></div>'
                  for n, d, v in [(t("Rent", "Affitto"), t("due 1 January · monthly", "scade il 1° gennaio · mensile"), 650),
                                  (t("Phone", "Telefono"), t("due 18 December · monthly", "scade il 18 dicembre · mensile"), 12),
                                  (t("Car insurance", "Assicurazione auto"), t("due 3 March · yearly, €38.50 a month", "scade il 3 marzo · annuale, €38,50 al mese"), 462)])
    sec = lambda a, b, p, lbl: (f'<div class="sec" style="align-items:center"><span>{a}</span>'
                                f'<button class="quiet" data-purpose="{p}">{lbl}</button></div>')
    return (sec(t("Categories", "Categorie"), "", "add/category", t("Add", "Aggiungi")) + cats,
            sec(t("Goals", "Obiettivi"), "", "add/goal", t("Add", "Aggiungi")) + goals,
            sec(t("Recurring expenses", "Spese ricorrenti"), "", "add/recurring", t("Add", "Aggiungi")) + rec)


def plan():
    c, g, r = plan_parts()
    new = f'<button class="primary cut" data-purpose="month/new">{t("Start January", "Inizia gennaio")}</button>'
    phone = phone_frame(phone_head(t("Plan", "Piano"), MONTH()), c + g + r, new, place="plan")
    pc = (f'{rail("plan")}<main>{pc_top(t("Plan", "Piano"), MONTH(), new)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)">'
          f'<div class="col list" style="background:var(--surface)">{c}</div>'
          f'<div class="col list" style="background:var(--surface)">{g}{r}</div></div></main>')
    return phone, pc


def reports_parts():
    figs = (f'<div class="row" style="display:flex;gap:16px" data-ctx="figs">'
            f'<div class="panel" data-drawn style="flex:1;padding:12px"><div class="small">{t("Coverage", "Copertura")}</div>'
            f'<div class="title">{t("52 days", "52 giorni")}</div><div class="small">{t("of Savings at recent spending", "di Risparmi alla spesa recente")}</div></div>'
            f'<div class="panel" data-drawn style="flex:1;padding:12px"><div class="small">{t("Age of money", "Età del denaro")}</div>'
            f'<div class="title">{t("34 days", "34 giorni")}</div><div class="small">{t("days a euro waits before it is spent; 29 three months ago", "giorni prima che un euro venga speso; 29 tre mesi fa")}</div></div></div>')
    srt = sorted(CATS, key=lambda c: -c[2])
    top = srt[0][2]
    bars = "".join(f'<div class="row" data-row style="padding:8px 16px"><div class="line2"><span>{t(en, it)}</span><span class="num">{eur(s)}</span></div>'
                   f'<div class="track" style="background:transparent;margin-top:4px"><div class="bar" style="width:{s / top * 100:.1f}%;height:16px"></div></div></div>'
                   for en, it, s, _ in srt if s > 0)
    spend = f'<div class="sec"><span>{t("Spending in December", "Spese di dicembre")}</span><span>{eur(420)}</span></div>{bars}'
    ie = (f'<div class="sec"><span>{t("Income and expenses", "Entrate e uscite")}</span></div>'
          + "".join(f'<div class="row rule-b line2"><span>{m}</span><span class="num">{eur(i, True)} / {eur(-e)}</span></div>'
                    for m, i, e in [(t("December, so far", "dicembre, finora"), 1850, 420), (t("November", "novembre"), 1850, 1512),
                                    (t("October", "ottobre"), 1850, 1630), (t("September", "settembre"), 1850, 1488),
                                    (t("August", "agosto"), 1850, 1702), (t("July", "luglio"), 1850, 1395)]))
    return figs, spend, ie


def reports():
    figs, spend, ie = reports_parts()
    month = f'<button class="quiet" data-purpose="report/month">{t("Change month", "Cambia mese")}</button>'
    phone = phone_frame(phone_head(t("Reports", "Resoconti"), MONTH(), right=(t("Change month", "Cambia mese"), "report/month")),
                        figs + spend + ie, "", place="reports")
    pc = (f'{rail("reports")}<main>{pc_top(t("Reports", "Resoconti"), MONTH(), month)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr);align-items:start"><div class="col" style="background:var(--surface)">{spend}</div>'
          f'<div class="col">{figs}{ie}</div></div></main>')
    return phone, pc


PHONE_FOLDER = "Documents/Chatelaine"  # Android: the document tree's path after its volume
WIN_FOLDER = "D:\\Sync\\Chatelaine"  # Windows: the folder's path as Windows writes it


def settings_parts(folder=PHONE_FOLDER, receipts=True):
    """[receipts] False in a Profile while another one holds the receipt folder (R28, R112): no receipts section."""
    def s(lbl, val, p):
        return (f'<button class="set rule-b" data-row data-purpose="setting/{p.split("/")[0]}"><span class="strong">{lbl}</span>'
                f'<span class="small" style="text-align:right;overflow-wrap:anywhere;min-width:0">{val} ›</span></button>')
    accent = (f'<div class="set rule-b" data-row><span class="strong">{t("Accent", "Colore")}</span>'
              f'<span class="seg" role="radiogroup"><span class="on" role="radio" data-purpose="accent/steel">{t("Steel", "Acciaio")}</span>'
              f'<span role="radio" data-purpose="accent/mauve">{t("Mauve", "Malva")}</span></span></div>')
    look = (f'<div class="sec">{t("Look and language", "Aspetto e lingua")}</div>'
            + s(t("Theme", "Tema"), t("As the device", "Come il dispositivo"), "theme/pick") + accent
            + s(t("Language", "Lingua"), t("English, as the device", "Italiano, come il dispositivo"), "language/change"))
    rec = (f'<div class="sec">{t("Chatelaine receipts", "Scontrini di Chatelaine")}</div>'
           + s(t("Receipt folder", "Cartella scontrini"), folder, "receipts/folder")
           + s(t("Pick up receipts", "Raccogli scontrini"), t("When the app opens", "All’apertura dell’app"), "receipts/pickup")
           + s(t("Category links", "Collegamenti categorie"), t("8 linked", "8 collegate"), "receipts/links").replace('class="set rule-b"', 'class="set rule-b open"')) if receipts else ""
    rest = (f'<div class="sec">{t("Your data", "I tuoi dati")}</div>'
            + s(t("Backup and automatic copies", "Backup e copie automatiche"), t("Weekly, last on 7 Dec", "Settimanale, l’ultimo il 7 dic"), "backup/open")
            + s(t("App lock", "Blocco app"), t("Off", "No"), "lock/open")
            + s(t("Profiles", "Profili"), t("Off", "No"), "profiles/open")
            + s(t("Trash", "Cestino"), t("3 items", "3 elementi"), "trash/open")
            + s(t("Science topics", "Argomenti scientifici"), t("Off", "No"), "science/open"))
    return look, rec, rest


def settings():
    look, rec, rest = settings_parts()
    phone = phone_frame(phone_head(t("Settings", "Impostazioni"), None),
                        look + rec + rest, "", strip="")
    links = "".join(f'<div class="row rule-b line2" role="button" data-row data-purpose="link/change"><span>{a}</span><span class="small">→ {b} ›</span></div>'
                    for a, b in [(t("Groceries", "Spesa"), t("Groceries", "Spesa")), (t("Cleaning", "Pulizie"), t("Household", "Casa")),
                                 (t("Pet food", "Cibo animali"), t("Pet food", "Cibo animali")),
                                 (t("Cleaning products", "Detersivi"), t("Household", "Casa")), (t("Pharmacy", "Farmacia"), t("Health", "Salute")),
                                 (t("Presents", "Regali"), t("Gifts", "Regali")), (t("Fruit and veg", "Frutta e verdura"), t("Groceries", "Spesa")),
                                 (t("Bakery", "Panetteria"), t("Groceries", "Spesa"))])
    look, rec, rest = settings_parts(WIN_FOLDER)
    pc = (f'{rail("")}<main>{pc_top(t("Settings", "Impostazioni"))}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)"><div class="col list" style="background:var(--surface)">{look}{rec}{rest}</div>'
          f'<div class="col" style="background:var(--surface)" data-ctx="links"><div class="sec">{t("Category links: Chatelaine → Tesoriere", "Collegamenti: Chatelaine → Tesoriere")}</div>{links}</div></div></main>')
    return phone, pc


def entry_fields(amount_=23.40, source=None):
    # Payment only in phase 2: the Payment/Income switch waits for phase 2b's Income screens
    amount = (f'<div class="row"><div class="small">{t("Amount", "Importo")}</div>'
              f'<div class="fig" data-text-scale="fixed" style="border-bottom:2px solid var(--ink);padding-bottom:4px">{eur(amount_)}</div></div>')
    rows = [(t("Payee", "Beneficiario"), "Farmacia Centrale", "entry/payee"),
            (t("Date", "Data"), t("Today, Wednesday 2 December", "Oggi, mercoledì 2 dicembre"), "entry/date"),
            (t("Category", "Categoria"), t("Health", "Salute"), "entry/category"),
            (t("From", "Da"), source or t("Savings", "Risparmi"), "entry/source")]
    kind = ""
    fields = "".join(f'<div class="row"><div class="small">{lbl}</div><button class="field" data-purpose="{pur}">'
                     f'<span>{val}</span><span class="caret">▾</span></button></div>' for lbl, val, pur in rows)
    split = (f'<div class="row"><button class="secondary" data-purpose="entry/split">'
             f'{t("Split across categories", "Dividi tra più categorie")}</button></div>')
    return kind + amount + fields + split


SAVE_FAILED = lambda: t("This could not be saved. Nothing was recorded. Try again.",
                        "Non è stato possibile salvare. Non è stato registrato nulla. Riprova.")


def add_payment(failed=False):
    """[failed]: the write did not land; the form keeps what was typed and the strip says so until the next Save."""
    save = f'<button class="primary cut" data-purpose="entry/save">{t("Save payment, €23.40", "Salva pagamento, €23,40")}</button>'
    head = phone_head(t("New payment", "Nuovo pagamento"), t("Logged by hand, into December", "Inserito a mano, a dicembre"), left=(t("Close", "Chiudi"), "close/entry"))
    note = SAVE_FAILED() if failed else t("Health this month, with this payment: €35.40 of €40.00", "Salute questo mese, con questo pagamento: €35,40 di €40,00")
    phone = phone_frame(head, entry_fields(), save,
                        strip=f'<div class="small"{" data-ctx=\"save-failed\"" if failed else ""}>{note}</div>')
    top = (f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/entry">'
           f'{t("Close", "Chiudi")}</button>{save}</div>')
    pc = (f'{rail("this")}<main>{pc_top(t("New payment", "Nuovo pagamento"), None, top)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 400px">'
          f'<div class="col list" style="background:var(--surface)">'
          f'{f"""<div class="row rule-b small" data-ctx="save-failed">{SAVE_FAILED()}</div>""" if failed else ""}{entry_fields()}</div>'
          f'<div class="col" style="background:var(--surface);align-self:start"><div class="sec"><span>'
          f'{t("Health this month", "Salute questo mese")}</span></div>'
          f'<div class="row line2"><span>{t("Spent, with this payment", "Speso, con questo pagamento")}</span>'
          f'<span class="num">{eur(35.40)} <span class="small">{t("of", "di")} {eur(40)}</span></span></div>'
          f'<div class="row">{bar(35.40, 40)}</div></div></div></main>')
    return phone, pc


# second set (phase 2 plan, Task 5): the pickers and steps the first set's buttons lead to ---------------------------

CLOSE = lambda p: (t("Close", "Chiudi"), p)
LAST = {}  # the last task screen's pieces, for its PC version beside the screen it came from


def task(title, line, body, action="", strip=None, rail="this", pc_body=None, left=True, right=None, close="close/task"):
    """A task screen: on the phone the one frame with Close, the strip and the action spot; on the PC the rail and
    the header, with Close and the action at the top right, as the first set's task screens."""
    LAST.clear()
    LAST.update(title=title, line=line, body=pc_body if pc_body is not None else body, action=action, close=close)
    phone = phone_frame(phone_head(title, line, left=CLOSE(close) if left else None, right=right), body, action,
                        strip=strip)
    acts = f'<button class="quiet" data-purpose="{close}">{t("Close", "Chiudi")}</button>' if left else ""
    if right:
        acts += f'<button class="quiet" data-purpose="{right[1]}">{right[0]}</button>'
    pc = (f'{rail_nav(rail)}<main>{pc_top(title, line, f"""<div class="head" style="gap:16px">{acts}{action}</div>""")}'
          f'<div class="cols" style="grid-template-columns:minmax(0,560px)"><div class="col list" style="background:var(--surface)">'
          f'{pc_body if pc_body is not None else body}</div></div></main>')
    return phone, pc


def rail_nav(on):
    return rail(on)


def opt(label, sub=None, on=False, purpose="pick/option", end=None):
    """One choice in a picker: tapping it picks it and closes; the current one sits on the selected colour."""
    s = f'<div class="small">{sub}</div>' if sub else ""
    e = f'<span class="num">{end}</span>' if end else ""
    return (f'<div class="row tap rule-b{" sel" if on else ""}" role="button" data-row data-purpose="{purpose}"'
            f'{" aria-current=\"true\"" if on else ""}><div class="line2"><span class="strong">{label}</span>{e}</div>{s}</div>')


def cat_options(current=None):
    return "".join(opt(t(en, it), f'{eur(s)} {t("of", "di")} {eur(p)} {t("this month", "questo mese")}', on=(en == current),
                       purpose="pick/category") for en, it, s, p in CATS)


def new_category_row():
    return (f'<div class="row rule-b"><button class="secondary" data-purpose="category/new">'
            f'{t("New category", "Nuova categoria")}</button></div>')


def pick_category():
    body = new_category_row() + cat_options("Household")
    return task(t("Category", "Categoria"), t("Part of Ikea San Giuliano, €70.00", "Parte di Ikea San Giuliano, €70,00"),
                body, rail="ledger")


def move_line():
    note = (f'<div class="row rule-b small">{t("Moves this line on this receipt only. Groceries from Chatelaine keeps its link.", "Sposta la riga solo in questo scontrino. Spesa di Chatelaine resta collegata come prima.")}</div>')
    return task(t("Move a line", "Sposta una riga"), t("Parmesan · €6.90 · now in Groceries", "Parmigiano · €6,90 · ora in Spesa"),
                note + cat_options("Groceries"))  # no New category inside a review (R33 drops it on Close)


def link_category():
    note = (f'<div class="row rule-b small">{t("Pet food from Chatelaine goes into the category you pick, on this receipt and the next ones. You can change it in the settings.", "Cibo animali di Chatelaine va nella categoria che scegli, in questo scontrino e nei prossimi. Puoi cambiarlo nelle impostazioni.")}</div>')
    return task(t("Link Pet food", "Collega Cibo animali"), t("A Chatelaine category with 2 lines on this receipt", "Di Chatelaine · 2 righe in questo scontrino"),
                note + cat_options())


def add_chatelaine_category():
    # the name is Chatelaine's and the plan 0.00 (R114), so both are shown, not edited
    body = (f'<div class="row rule-b"><div class="small">{t("Name", "Nome")}</div><div class="strong">{t("Pet food", "Cibo animali")}</div></div>'
            f'<div class="row rule-b"><div class="small">{t("Plan per month", "Piano al mese")}</div><div class="num">{eur(0)}</div></div>'
            f'<div class="row small">{t("Pet food from Chatelaine will be filed here, on this receipt and the next ones.", "Cibo animali di Chatelaine verrà archiviata qui, in questo scontrino e nei prossimi.")}</div>')
    act = f'<button class="primary cut" data-drawn data-purpose="category/add">{t("Add Pet food", "Aggiungi Cibo animali")}</button>'
    return task(t("Add a category", "Aggiungi una categoria"), t("From Chatelaine", "Da Chatelaine"), body, act)


def file_difference():
    return task(t("File the difference", "Archivia la differenza"),
                t("−€0.40 · Esselunga, 9 Dec", "−€0,40 · Esselunga, 9 dic"),
                cat_options(), rail="this")  # no New category in the import for v1


def pick_source():
    body = (opt(t("Savings", "Risparmi"), eur(4820), on=True, purpose="pick/source")
            + f'<div class="sec">{t("Goals", "Obiettivi")}</div>'
            + opt(t("Holiday", "Vacanze"), t("€400.00 saved", "€400,00 messi da parte"), purpose="pick/source")
            + opt(t("New laptop", "Portatile nuovo"), t("€210.00 saved", "€210,00 messi da parte"), purpose="pick/source"))
    return task(t("From", "Da"), t("Where the €48.70 comes from", "Da dove vengono i €48,70"), body)


def pick_date():
    days = "".join(f'<span class="{"day on" if d == 11 else "day"}" role="button" data-purpose="pick/day">{d}</span>' for d in range(1, 32))
    heads = "".join(f'<span class="dow">{d}</span>' for d in t("M T W T F S S", "L M M G V S D").split())
    grid = (f'<div class="row line2"><button class="quiet" data-purpose="month/prev">{t("November", "novembre")}</button>'
            f'<span class="strong">{MONTH()}</span><button class="quiet" data-purpose="month/next">{t("January", "gennaio")}</button></div>'
            f'<div class="cal">{heads}<span class="day pad"></span>{days}</div>'
            f'<div class="row"><button class="secondary" data-purpose="pick/today">{t("Today, Wednesday 2 December", "Oggi, mercoledì 2 dicembre")}</button></div>')
    return task(t("Date", "Data"), t("Ikea San Giuliano · now Friday 11 December", "Ikea San Giuliano · ora venerdì 11 dicembre"), grid, rail="ledger")


def payee():
    field = (f'<div class="row"><div class="small">{t("Payee", "Beneficiario")}</div><div class="field" data-drawn>'
             f'<span>Farm</span></div></div><div class="sec">{t("Used before", "Già usati")}</div>')
    rows = "".join(opt(n, d, purpose="pick/payee") for n, d in [("Farmacia Centrale", t("Health · last on 9 December", "Salute · l’ultimo il 9 dicembre")),
                                                              ("Farmacia Sant’Ambrogio", t("Health · last on 2 November", "Salute · l’ultimo il 2 novembre"))])
    act = f'<button class="primary cut" data-drawn data-purpose="payee/use">{t("Use “Farm”", "Usa “Farm”")}</button>'
    return task(t("Payee", "Beneficiario"), t("Who was paid", "Chi è stato pagato"), field + rows, act)


def typing():
    """Add payment with the amount being typed: the system keyboard takes the bottom band and the action sits on it."""
    phone_head_ = phone_head(t("New payment", "Nuovo pagamento"), t("Logged by hand, into December", "Inserito a mano, a dicembre"), left=CLOSE("close/entry"))
    save = f'<button class="primary cut" data-drawn data-purpose="entry/save">{t("Save payment, €23.40", "Salva pagamento, €23,40")}</button>'
    body = (f'<div class="row"><div class="small">{t("Amount", "Importo")}</div>'
            f'<div class="fig" data-text-scale="fixed" style="border-bottom:2px solid var(--accent);padding-bottom:4px">{t("23.40", "23,40")}</div></div>')
    phone = (f'<div class="phone"><div class="sys-top" aria-hidden="true"><span>12:30</span></div>{phone_head_}'
             f'<main class="list">{body}</main><div class="dock fixed-dock" data-ctx="dock">{save}</div>'
             f'<div class="sys-kbd" aria-hidden="true">{t("system keyboard", "tastiera di sistema")}</div></div>')
    _, pc = add_payment()
    return phone, pc


def scifin_password():
    body = (f'<div class="row"><div class="small">{t("Password of the backup", "Password del backup")}</div>'
            f'<div class="field" data-drawn><span>••••••••</span></div>'
            f'<div class="small" style="margin-top:8px">{t("That password does not open this file. Nothing was imported. Try again.", "Questa password non apre il file. Non è stato importato nulla. Riprova.")}</div></div>')
    act = f'<button class="primary cut" data-drawn data-purpose="scifin/open">{t("Open the backup", "Apri il backup")}</button>'
    return task(t("Import a Sci-Fin backup", "Importa un backup di Sci-Fin"), "sci-fin-backup-2026-12-01.json", body, act, rail="")


def scifin_review():
    counts = [(t("Savings", "Risparmi"), eur(4820)), (t("Goals", "Obiettivi"), "2"), (t("Categories", "Categorie"), "6"),
              (t("Recurring expenses", "Spese ricorrenti"), "3"), (t("Accounts", "Conti"), "0"), (t("Ledger rows", "Righe del registro"), "412")]
    head = (f'<div class="sec"><span>{t("Profile “Main”, arrives as a new Profile", "Profilo “Main”, arriva come nuovo Profilo")}</span></div>'
            + "".join(f'<div class="row rule-b line2"><span>{a}</span><span class="num">{b}</span></div>' for a, b in counts))
    ask = (f'<div class="sec"><span>{t("A category for each recurring expense", "Una categoria per ogni spesa ricorrente")}</span></div>'
           f'<div class="row small">{t("Sci-Fin kept none. Each one’s payments go into the category you give it from now on.", "Sci-Fin non le teneva. I pagamenti di ognuna vanno da ora nella categoria che le dai.")}</div>')
    rec = "".join(f'<div class="row rule-b"><div class="line2"><span class="strong">{n}</span><span class="num">{eur(v)}</span></div>'
                  f'<button class="field" style="margin-top:8px" data-purpose="scifin/category"><span>{c}</span><span class="caret">▾</span></button></div>'
                  for n, v, c in [(t("Rent", "Affitto"), 650, t("Housing", "Abitazione")), (t("Phone", "Telefono"), 12, t("Phone", "Telefono")),
                                  (t("Car insurance", "Assicurazione auto"), 462, t("Pick or create a category", "Scegli o crea una categoria"))])
    note = f'<div class="small" style="margin:0 0 4px">{t("Car insurance needs a category before this can be imported.", "Assicurazione auto ha bisogno di una categoria prima di importare.")}</div>'
    act = f'<button class="primary off" aria-disabled="true" data-purpose="scifin/confirm">{t("Import 1 Profile", "Importa 1 Profilo")}</button>'
    return task(t("Import a Sci-Fin backup", "Importa un backup di Sci-Fin"), t("Schema 10 · exported 1 December", "Schema 10 · esportato il 1° dicembre"),
                head + ask + rec, note + act, rail="")


def scifin_refused():
    body = (f'<div class="row"><div class="title">{t("This backup is from a newer Sci-Fin", "Questo backup viene da un Sci-Fin più recente")}</div>'
            f'<p style="margin-top:8px">{t("Its schema is 11; Tesoriere reads Sci-Fin backups up to schema 10. Nothing was imported.", "Il suo schema è 11; Tesoriere legge i backup di Sci-Fin fino allo schema 10. Non è stato importato nulla.")}</p></div>')
    act = f'<button class="secondary" data-purpose="scifin/other">{t("Pick another file", "Scegli un altro file")}</button>'
    return task(t("Import a Sci-Fin backup", "Importa un backup di Sci-Fin"), "sci-fin-backup-2027-03-04.json", body, act, rail="")


def choice_page(title, line, options, current, purpose):
    return task(title, line, "".join(opt(o, on=(i == current), purpose=purpose) for i, o in enumerate(options)), rail="")


def pick_language():
    return choice_page(t("Language", "Lingua"), t("The words of the app; what you typed stays as typed", "Le parole dell’app; ciò che hai scritto resta com’è"),
                       [t("As the device: English", "Come il dispositivo: italiano"), "English", "Italiano"], 0, "pick/language")


def pick_theme():
    return choice_page(t("Theme", "Tema"), t("Light or dark", "Chiaro o scuro"),
                       [t("As the device", "Come il dispositivo"), t("Light", "Chiaro"), t("Dark", "Scuro")], 0, "pick/theme")


def pick_month():
    months = [(t("December 2026, so far", "dicembre 2026, finora"), 420), (t("November 2026", "novembre 2026"), 1512),
              (t("October 2026", "ottobre 2026"), 1630), (t("September 2026", "settembre 2026"), 1488)]
    body = "".join(opt(m, t(f"{eur(v)} spent", f"{eur(v)} spesi"), on=(i == 0), purpose="pick/month") for i, (m, v) in enumerate(months))
    return task(t("Month", "Mese"), t("For the reports", "Per i resoconti"), body, rail="reports")


def category_detail():
    rows = [("Coop · Via Roma", t("12 Dec · receipt", "12 dic · scontrino"), -11.58), ("Esselunga", t("9 Dec · receipt and bank", "9 dic · scontrino e banca"), -38.20)]
    body = (f'<div class="row"><div class="line2"><span class="strong">{t("Spent", "Speso")}</span><span class="num">{eur(212.40)} '
            f'<span class="small">{t("of", "di")} {eur(300)}</span></span></div>{bar(212.40, 300)}</div>'
            f'<div class="sec"><span>{t("In December", "A dicembre")}</span></div>'
            + "".join(f'<div class="row tap rule-b" role="button" data-row data-purpose="entry/open"><div class="line2"><span class="strong">{p}</span>'
                      f'<span class="num">{eur(v, True)}</span></div><div class="small">{d}</div></div>' for p, d, v in rows))
    body += f'<div class="row"><button class="secondary" data-purpose="category/change">{t("Edit", "Modifica")}</button></div>'
    return task(t("Groceries", "Spesa"), MONTH(), body, rail="this")


def entry_detail():
    body = (split_card() + f'<div class="sec"><span>{t("Parts", "Parti")}</span></div>'
            f'<div class="row rule-b line2"><span>{t("Household", "Casa")}</span><span class="num">{eur(70)}</span></div>'
            f'<div class="row rule-b line2"><span>{t("Gifts", "Regali")}</span><span class="num">{eur(50)}</span></div>'
            + "".join(f'<div class="row rule-b"><div class="small">{a}</div><div>{b}</div></div>' for a, b in [
                (t("Date", "Data"), t("Friday 11 December", "venerdì 11 dicembre")), (t("From", "Da"), t("Savings", "Risparmi")),
                (t("Bank row", "Riga bancaria"), t("none, entered by hand", "nessuna, inserito a mano"))])
            + f'<div class="row" style="display:flex;gap:8px"><button class="secondary" data-purpose="entry/split">{t("Split", "Dividi")}</button>'
            f'<button class="secondary" data-purpose="entry/edit">{t("Edit", "Modifica")}</button></div>'
            + f'<div class="row"><button class="quiet" style="margin-left:-8px" data-purpose="trash/move">{t("Move to the Trash", "Sposta nel Cestino")}</button></div>')
    return task(t("Payment", "Pagamento"), t("Ikea San Giuliano · 11 December", "Ikea San Giuliano · 11 dicembre"), body, rail="ledger")


def pair_by_hand():
    # R37: a bank row of 9 December meets receipts of that day or up to 3 days before it
    head = (f'<div class="row rule-b small">{t("Receipts from 6 to 9 December whose total is within €0.50 come first; any receipt can be picked.", "Prima gli scontrini dal 6 al 9 dicembre con un totale entro €0,50; si può scegliere qualsiasi scontrino.")}</div>')
    # R37's range first, then every other receipt newest first (the owner's default)
    rows = [("Farmacia Centrale", t("9 Dec · waiting", "9 dic · in attesa"), -12.00, True),
            ("Coop · Via Roma", t("12 Dec · waiting", "12 dic · in attesa"), -48.70, False),
            ("Farmacia Centrale", t("2 Dec · recorded", "2 dic · registrato"), -12.40, False)]
    body = head + "".join(opt(p, d, on=on, purpose="pair/pick", end=eur(v, True)) for p, d, v, on in rows)
    act = f'<button class="primary cut" data-drawn data-purpose="pair/confirm">{t("Pair with Farmacia Centrale, 9 Dec", "Abbina a Farmacia Centrale, 9 dic")}</button>'
    return task(t("Pair by hand", "Abbina a mano"), t("FARMACIA CENTRALE · 9 Dec · −€12.00", "FARMACIA CENTRALE · 9 dic · −€12,00"), body, act)


def ledger_search():
    field = (f'<div class="row"><div class="field" data-drawn><span>coop</span></div></div>'
             f'<div class="sec"><span>{t("2 found, in every month", "2 trovati, in tutti i mesi")}</span></div>')
    rows = "".join(f'<div class="row tap rule-b" role="button" data-row data-purpose="entry/open"><div class="line2"><span class="strong">{p}</span>'
                   f'<span class="num">{eur(v, True)}</span></div><div class="small">{d}</div></div>'
                   for p, d, v in [("Coop · Via Roma", t("12 Dec · receipt", "12 dic · scontrino"), -48.70),
                                   ("Coop · Via Roma", t("28 Nov · receipt and bank", "28 nov · scontrino e banca"), -61.15)])
    return task(t("Search", "Cerca"), t("Payee, category or amount", "Beneficiario, categoria o importo"), field + rows, rail="ledger")


TRASH_ROW = lambda: f'<div class="row rule-t" data-row><button class="quiet" style="margin-left:-8px" data-purpose="trash/move">{t("Move to the Trash", "Sposta nel Cestino")}</button></div>'


def edit_category():
    body = (f'<div class="row"><div class="small">{t("Name", "Nome")}</div><button class="field" data-purpose="category/name"><span>{t("Groceries", "Spesa")}</span></button></div>'
            f'<div class="row"><div class="small">{t("Plan per month", "Piano al mese")}</div><button class="field" data-purpose="category/plan"><span class="num">{eur(300)}</span></button></div>')
    act = f'<button class="primary cut" data-drawn data-purpose="category/save">{t("Save Groceries", "Salva Spesa")}</button>'
    body += TRASH_ROW()
    return task(t("Category", "Categoria"), t("Spent in December: €212.40", "Speso a dicembre: €212,40"), body, act, rail="plan")


def edit_field(label, value, purpose, pick=False):
    """One field of an editor; the arrow only where a tap opens a choice."""
    caret = '<span class="caret">▾</span>' if pick else ""
    return f'<div class="row"><div class="small">{label}</div><button class="field" data-purpose="{purpose}"><span>{value}</span>{caret}</button></div>'


def side_by_side(a, b):
    return f'<div style="display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr)">{a}{b}</div>'


def edit_goal():
    seg = (f'<div class="row"><div class="small">{t("Plan it by", "Pianifica in base a")}</div><span class="seg wide" role="radiogroup">'
           f'<span class="on" role="radio" data-purpose="goal/by-date">{t("A date", "Una data")}</span>'
           f'<span role="radio" data-purpose="goal/by-amount">{t("A monthly amount", "Un importo al mese")}</span></span></div>')
    name = edit_field(t("Name", "Nome"), t("Holiday", "Vacanze"), "goal/name")
    target = edit_field(t("Target", "Importo da raggiungere"), eur(1200), "goal/target")
    saved = edit_field(t("Saved so far", "Messi da parte finora"), eur(400), "goal/saved")
    by = edit_field(t("By", "Entro"), t("August 2027", "agosto 2027"), "goal/date", pick=True)
    note = f'<div class="row small">{t("€100.00 a month, until August 2027. If you change what is saved so far, the difference comes out of Savings or goes back to it.", "€100,00 al mese, fino ad agosto 2027. Se cambi quanto hai messo da parte finora, la differenza esce dai Risparmi o ci torna.")}</div>'
    act = f'<button class="primary cut" data-drawn data-purpose="goal/save">{t("Save Holiday", "Salva Vacanze")}</button>'
    return task(t("Goal", "Obiettivo"), t("Money set aside out of Savings", "Soldi presi dai Risparmi e messi da parte"), name + target + saved + seg + by + note + TRASH_ROW(), act, rail="plan",
                pc_body=name + side_by_side(target, saved) + seg + by + note + TRASH_ROW())


def edit_recurring():
    name = edit_field(t("Name", "Nome"), t("Car insurance", "Assicurazione auto"), "recurring/name")
    amount = edit_field(t("Amount", "Importo"), eur(462), "recurring/amount")
    every = edit_field(t("Every", "Ogni"), t("Year, on the same date", "Anno, alla stessa data"), "recurring/cadence", pick=True)
    due = edit_field(t("Next due", "Prossima scadenza"), t("3 March 2027", "3 marzo 2027"), "recurring/due", pick=True)
    cat = edit_field(t("Category", "Categoria"), t("Transport", "Trasporti"), "recurring/category", pick=True)
    note = f'<div class="row small">{t("Sets aside €38.50 a month in Transport until it is due.", "Mette da parte €38,50 al mese in Trasporti fino alla scadenza.")}</div>'
    act = f'<button class="primary cut" data-drawn data-purpose="recurring/save">{t("Save Car insurance", "Salva Assicurazione auto")}</button>'
    return task(t("Recurring expense", "Spesa ricorrente"), t("A cost known in advance", "Un costo noto in anticipo"), name + amount + every + due + cat + note + TRASH_ROW(), act, rail="plan",
                pc_body=name + side_by_side(amount, due) + every + cat + note + TRASH_ROW())


def set_savings():
    body = (f'<div class="row"><div class="small">{t("Savings", "Risparmi")}</div>'
            f'<div class="fig" data-text-scale="fixed" style="border-bottom:2px solid var(--ink);padding-bottom:4px">{eur(4820)}</div></div>'
            f'<div class="row small">{t("The money you have, not set aside in a goal. Changing it later logs the change in the ledger.", "I soldi che hai e che non hai messo da parte in un obiettivo. Se li cambi dopo, la modifica resta scritta nel registro.")}</div>')
    act = f'<button class="primary cut" data-drawn data-purpose="savings/save">{t("Set Savings, €4,820.00", "Imposta i Risparmi, €4.820,00")}</button>'
    return task(t("Savings", "Risparmi"), t("Not set yet", "Non ancora impostati"), body, act)


def this_month_empty():
    panel = (f'<section class="panel cut row" data-drawn data-ctx="savings" style="padding:16px">'
             f'<div class="small">{t("Savings", "Risparmi")}</div><div class="title">{t("Not set yet", "Non ancora impostati")}</div>'
             f'<div style="margin-top:12px"><button class="secondary" data-purpose="savings/set">{t("Set Savings", "Imposta i Risparmi")}</button></div></section>')
    empty = (f'<div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span></div>'
             f'<div class="row small">{t("No categories yet: add them in Plan.", "Ancora nessuna categoria: aggiungile in Piano.")}</div>')
    inbox_ = (f'<div class="row rule-b head"><div><div class="strong">{t("Chatelaine receipts", "Scontrini di Chatelaine")}</div>'
              f'<div class="small">{t("No receipt folder chosen", "Nessuna cartella scontrini scelta")}</div></div>'
              f'<button class="secondary" data-purpose="receipts/folder">{t("Choose", "Scegli")}</button></div>')
    phone = phone_frame(phone_head(t("This month", "Questo mese"), MONTH(), right=(t("Settings", "Impostazioni"), "settings/open")),
                        panel + inbox_ + empty, ADD(), place="this")
    pc = (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:400px minmax(0,1fr)"><div class="col list">{panel}{inbox_}</div>'
          f'<div class="col list" style="background:var(--surface)">{empty}</div></div></main>')
    return phone, pc


def folder_unreachable():
    def row(folder):
        return (f'<div class="row rule-b head"><div><div class="strong">{t("Receipt folder not found", "Cartella scontrini non trovata")}</div>'
                f'<div class="small" style="overflow-wrap:anywhere">{t(f"{folder} is gone or no longer allowed. No receipt was recorded.", f"{folder} non c’è più o non è più consentita. Nessuno scontrino è stato registrato.")}</div></div>'
                f'<button class="secondary" data-purpose="receipts/folder">{t("Choose again", "Scegli di nuovo")}</button></div>')
    inbox_ = row(PHONE_FOLDER)
    phone = phone_frame(phone_head(t("This month", "Questo mese"), MONTH(), right=(t("Settings", "Impostazioni"), "settings/open")),
                        savings_panel() + inbox_ + cat_rows(CATS[:3]), ADD(), place="this")
    inbox_ = row(WIN_FOLDER)
    pc = (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:400px minmax(0,1fr)"><div class="col list">{savings_panel()}{inbox_}</div>'
          f'<div class="col list" style="background:var(--surface)">{cat_rows()}</div></div></main>')
    return phone, pc


def receipts_refused():
    rows = [("chatelaine-receipt-rc-31.json", t("Needs a newer Tesoriere: format 2", "Serve un Tesoriere più recente: formato 2")),
            ("chatelaine-receipt-rc-32.json", t("In USD; this Profile is in EUR", "In USD; questo Profilo è in EUR")),
            ("note.json", t("Cannot be read", "Non si può leggere"))]
    body = (f'<div class="row small">{t("These files stay in the folder and nothing was recorded from them.", "Questi file restano nella cartella e non è stato registrato nulla.")}</div>'
            + "".join(f'<div class="row rule-b"><div class="strong" style="overflow-wrap:anywhere">{n}</div><div class="small">{r}</div></div>' for n, r in rows))
    return task(t("Files not taken", "File non presi"), t("3 of the receipt folder’s files", "3 file della cartella scontrini"), body, rail="this")


def category_links():
    links = "".join(f'<div class="row rule-b line2" role="button" data-row data-purpose="link/change"><span>{a}</span><span class="small">→ {b} ›</span></div>'
                    for a, b in [(t("Groceries", "Spesa"), t("Groceries", "Spesa")), (t("Cleaning", "Pulizie"), t("Household", "Casa")),
                                 (t("Pet food", "Cibo animali"), t("Pet food", "Cibo animali")), (t("Pharmacy", "Farmacia"), t("Health", "Salute"))])
    note = f'<div class="row small">{t("A change files the next receipts; receipts recorded before stay as they are.", "Una modifica vale per i prossimi scontrini; quelli già registrati restano com’erano.")}</div>'
    return task(t("Category links", "Collegamenti categorie"), t("Chatelaine → Tesoriere", "Chatelaine → Tesoriere"), note + links, rail="")


def close_many():
    """R33's dialog when the review holds changes of several kinds."""
    phone, pc = receipt_review()
    d = (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true">'
         f'<h2 class="title">{t("Close this receipt?", "Chiudere questo scontrino?")}</h2>'
         f'<p style="margin-top:8px">{t("Your changes here will be lost: 2 lines moved to another category, the source changed to Holiday, Pet food added as a category. The receipt stays waiting.", "Le modifiche andranno perse: 2 righe spostate in un’altra categoria, la fonte cambiata in Vacanze, Cibo animali aggiunta come categoria. Lo scontrino resta in attesa.")}</p>'
         f'<div class="acts"><button class="primary cut" data-drawn data-purpose="dialog/stay">{t("Stay in the review", "Resta nella revisione")}</button>'
         f'<button class="quiet" style="align-self:flex-start" data-purpose="close/discard">{t("Close and lose the changes", "Chiudi e perdi le modifiche")}</button></div></div></div>')
    return phone + d, pc + d


def new_month():
    phone, pc = plan()
    d = (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true">'
         f'<h2 class="title">{t("Start January?", "Iniziare gennaio?")}</h2>'
         f'<p style="margin-top:8px">{t("December stays as it is. January starts with every category at €0.00 spent and the same plans; Rent, €650.00, is due on 1 January.", "Dicembre resta com’è. Gennaio inizia con ogni categoria a €0,00 spesi e gli stessi piani; Affitto, €650,00, scade il 1° gennaio.")}</p>'
         f'<div class="acts"><button class="primary cut" data-drawn data-purpose="month/start">{t("Start January", "Inizia gennaio")}</button>'
         f'<button class="quiet" style="align-self:flex-start" data-purpose="month/not-yet">{t("Not yet", "Non ancora")}</button></div></div></div>')
    return phone + d, pc + d


NOTICES = {  # name: (title en, title it, body en, body it, action en, action it, purpose); R144, R145, the desktop's one instance
    "moved": ("Your data file was damaged", "Il file dei dati era danneggiato",
              "Tesoriere set it aside as tesoriere-damaged-2026-12-02.db and started with an empty file. Nothing was deleted. Restore your latest backup to bring your data back.",
              "Tesoriere l’ha messo da parte come tesoriere-damaged-2026-12-02.db ed è partito con un file vuoto. Non è stato cancellato nulla. Ripristina il tuo ultimo backup per riavere i dati.",
              "Restore a backup", "Ripristina un backup", "notice/restore"),
    "not-moved": ("Your data file is damaged", "Il file dei dati è danneggiato",
                  "Tesoriere could not set it aside, so it did not open it. Nothing was deleted. Make room on the device or move the file yourself, then open Tesoriere again.",
                  "Tesoriere non è riuscito a metterlo da parte, quindi non l’ha aperto. Non è stato cancellato nulla. Libera spazio sul dispositivo o sposta tu il file, poi riapri Tesoriere.",
                  "Try again", "Riprova", "notice/retry"),
    "no-space": ("Not enough free space", "Spazio libero insufficiente",
                 "Before this update Tesoriere keeps a copy of your data, and there is no room for it. Your data is as it was. Free some space, then try again.",
                 "Prima di questo aggiornamento Tesoriere tiene una copia dei tuoi dati, e non c’è spazio. I tuoi dati sono com’erano. Libera un po’ di spazio, poi riprova.",
                 "Try again", "Riprova", "notice/retry"),
    "newer": ("Your data is from a newer Tesoriere", "I tuoi dati vengono da un Tesoriere più recente",
              "It was saved by a version that writes schema 3; this one reads up to schema 2. Nothing was changed. Install the newer Tesoriere.",
              "Sono stati salvati da una versione che scrive lo schema 3; questa legge fino allo schema 2. Non è stato cambiato nulla. Installa il Tesoriere più recente.",
              "Close", "Chiudi", "notice/close"),
    "update-failed": ("The update of your data did not finish", "L’aggiornamento dei dati non è finito",
                      "Your data is as it was before, and a copy is kept beside it. Tesoriere will try again when it opens next.",
                      "I tuoi dati sono come prima, e una copia è tenuta accanto. Tesoriere riproverà alla prossima apertura.",
                      "Try again", "Riprova", "notice/retry"),
    "not-read": ("Tesoriere could not read your data", "Tesoriere non è riuscito a leggere i dati",
                 "The file is in place and nothing was changed. Restart the device, then open Tesoriere again.",
                 "Il file è al suo posto e non è stato cambiato nulla. Riavvia il dispositivo, poi riapri Tesoriere.",
                 "Try again", "Riprova", "notice/retry"),
    "busy": ("Tesoriere is already open", "Tesoriere è già aperto",
             "Another Tesoriere window is using your data. Close it first, then open Tesoriere here.",
             "Un’altra finestra di Tesoriere sta usando i tuoi dati. Chiudila prima, poi apri Tesoriere qui.",
             "Close", "Chiudi", "notice/close"),
}


def notice(key):
    te, ti, be, bi, ae, ai, purpose = NOTICES[key]
    body = (f'<div class="mark big cut" data-drawn>T</div><h1 class="title" style="margin-top:24px">{t(te, ti)}</h1>'
            f'<p style="margin-top:8px;max-width:34em">{t(be, bi)}</p>'
            f'<div style="margin-top:32px"><button class="primary cut" data-drawn data-purpose="{purpose}">{t(ae, ai)}</button></div>')
    phone = (f'<div class="phone"><div class="sys-top" aria-hidden="true"><span>12:30</span></div>'
             f'<div style="flex:1;padding:24px 16px;display:flex;flex-direction:column;justify-content:flex-end" data-ctx="notice">{body}</div>'
             f'<div class="sys-bottom" aria-hidden="true"><i></i></div></div>')
    pc = f'<div style="display:flex;justify-content:center;padding-top:96px"><div style="width:480px" data-ctx="notice">{body}</div></div>'
    return phone, pc


def this_month_quiet():
    """This month with the folder chosen and nothing waiting, and coverage not known yet."""
    panel = (f'<section class="panel cut row" data-drawn data-ctx="savings" style="padding:16px">'
             f'<div class="small">{t("Savings", "Risparmi")}</div><div class="fig" data-text-scale="fixed">{eur(4820)}</div>'
             f'<div class="small">{t("€610.00 held in 2 goals", "€610,00 messi da parte in 2 obiettivi")}</div></section>')
    inbox_ = (f'<div data-ctx="inbox"><div class="row rule-b head"><div><div class="strong">{t("No receipts waiting", "Nessuno scontrino in attesa")}</div>'
              f'<div class="small">{t("From Chatelaine, last on 12 December", "Da Chatelaine, l’ultimo del 12 dicembre")}</div></div></div>'
              f'<div class="row rule-b head"><div><div class="strong">{t("Bank statement", "Estratto conto")}</div>'
              f'<div class="small">{t("Last imported for November", "Ultimo importato: novembre")}</div></div>'
              f'<button class="secondary" data-purpose="inbox/statement">{t("Import", "Importa")}</button></div></div>')
    total = (f'<div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span>'
             f'<span>{eur(420)} {t("of", "di")} {eur(560)}</span></div>')
    phone = phone_frame(phone_head(t("This month", "Questo mese"), MONTH(), right=(t("Settings", "Impostazioni"), "settings/open")),
                        panel + inbox_ + total + cat_rows(), ADD(), place="this")
    pc = (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:400px minmax(0,1fr)"><div class="col list">{panel}{inbox_}{recent()}</div>'
          f'<div class="col list" style="background:var(--surface)">{total}{cat_rows()}</div></div></main>')
    return phone, pc


def reports_early():
    """Reports before there is spending enough to tell coverage."""
    figs = (f'<div class="row" style="display:flex;gap:16px" data-ctx="figs">'
            f'<div class="panel" data-drawn style="flex:1;padding:12px"><div class="small">{t("Coverage", "Copertura")}</div>'
            f'<div class="title">{t("Not yet", "Non ancora")}</div><div class="small">{t("shown once there is spending to compare Savings with", "compare quando c’è una spesa con cui confrontare i Risparmi")}</div></div>'
            f'<div class="panel" data-drawn style="flex:1;padding:12px"><div class="small">{t("Age of money", "Età del denaro")}</div>'
            f'<div class="title">{t("3 days", "3 giorni")}</div><div class="small">{t("days a euro waits before it is spent", "giorni prima che un euro venga speso")}</div></div></div>')
    spend = (f'<div class="sec"><span>{t("Spending in December", "Spese di dicembre")}</span><span>{eur(12)}</span></div>'
             f'<div class="row" data-row style="padding:8px 16px"><div class="line2"><span>{t("Health", "Salute")}</span><span class="num">{eur(12)}</span></div>'
             f'<div class="track" style="background:transparent;margin-top:4px"><div class="bar" style="width:100%;height:16px"></div></div></div>')
    month = f'<button class="quiet" data-purpose="report/month">{t("Change month", "Cambia mese")}</button>'
    phone = phone_frame(phone_head(t("Reports", "Resoconti"), MONTH(), right=(t("Change month", "Cambia mese"), "report/month")),
                        figs + spend, "", place="reports")
    pc = (f'{rail("reports")}<main>{pc_top(t("Reports", "Resoconti"), MONTH(), month)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr);align-items:start"><div class="col" style="background:var(--surface)">{spend}</div>'
          f'<div class="col">{figs}</div></div></main>')
    return phone, pc


def plan_cadences():
    """Plan's recurring expenses, one per cadence, so each due line is worded (R60, R62)."""
    rows = [(t("Cleaner", "Pulizie"), t("due Friday 18 December · weekly", "scade venerdì 18 dicembre · settimanale"), 40),
            (t("Swimming", "Piscina"), t("due Monday 21 December · every 2 weeks", "scade lunedì 21 dicembre · ogni 2 settimane"), 25),
            (t("Allowance", "Paghetta"), t("due 15 December · on the 1st and the 15th", "scade il 15 dicembre · il 1° e il 15"), 20),
            (t("Rent", "Affitto"), t("due 1 January · monthly", "scade il 1° gennaio · mensile"), 650),
            (t("Streaming", "Streaming"), t("due 28 December · every 30 days", "scade il 28 dicembre · ogni 30 giorni"), 9),
            (t("Water bill", "Bolletta dell’acqua"), t("due 10 February · every 2 months, €21.00 a month", "scade il 10 febbraio · ogni 2 mesi, €21,00 al mese"), 42),
            (t("Car insurance", "Assicurazione auto"), t("due 3 March · yearly, €38.50 a month", "scade il 3 marzo · annuale, €38,50 al mese"), 462)]
    rec = "".join(f'<div class="row tap rule-b line2" role="button" data-row data-purpose="recurring/open"><span><span class="strong">{n}</span><br>'
                  f'<span class="small">{d}</span></span><span class="num">{eur(v)}</span></div>' for n, d, v in rows)
    body = (f'<div class="sec" style="align-items:center"><span>{t("Recurring expenses", "Spese ricorrenti")}</span>'
            f'<button class="quiet" data-purpose="add/recurring">{t("Add", "Aggiungi")}</button></div>' + rec)
    new = f'<button class="primary cut" data-purpose="month/new">{t("Start January", "Inizia gennaio")}</button>'
    phone = phone_frame(phone_head(t("Plan", "Piano"), MONTH()), body, new, place="plan")
    pc = (f'{rail("plan")}<main>{pc_top(t("Plan", "Piano"), MONTH(), new)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr)"><div class="col list" style="background:var(--surface)">{body}</div></div></main>')
    return phone, pc


def pick_cadence():
    opts = [(t("Every week", "Ogni settimana"), None), (t("Every 2 weeks", "Ogni 2 settimane"), None),
            (t("Twice a month, on two days you pick", "Due volte al mese, in due giorni che scegli"), None),
            (t("Every month, on the same date", "Ogni mese, alla stessa data"), None), (t("Every 30 days", "Ogni 30 giorni"), None),
            (t("Every 2 months, on the same date", "Ogni 2 mesi, alla stessa data"), None), (t("Every 60 days", "Ogni 60 giorni"), None),
            (t("Every year, on the same date", "Ogni anno, alla stessa data"), None), (t("Every 365 days", "Ogni 365 giorni"), None)]
    body = "".join(opt(o, s, on=(i == 7), purpose="pick/cadence") for i, (o, s) in enumerate(opts))
    return task(t("Every", "Ogni"), t("How often Car insurance is due", "Ogni quanto scade Assicurazione auto"), body, rail="plan")


# PC versions of the second set: on Windows, density and fit to the screen come first and the layout need not mirror
# the phone. A picker or an editor opens as a panel beside the screen it came from, which stays in view; the panel's own action, when it has one, is the screen's one primary action for as long as it is open.

def side(title=None, line=None, body=None, action=None, close=None):
    """The panel beside a PC screen, from the last task screen's pieces unless given."""
    title = title or LAST["title"]
    line = LAST["line"] if line is None else line
    body = LAST["body"] if body is None else body
    action = LAST["action"] if action is None else action
    close = close or LAST["close"]
    act = f'<div class="side-act" data-ctx="dock">{action}</div>' if action else ""
    return (f'<div class="col side" data-ctx="panel"><div class="side-head"><div><div class="title">{title}</div>'
            f'<div class="small">{line or ""}</div></div><button class="quiet" data-purpose="{close}">{t("Close", "Chiudi")}</button></div>'
            f'<div class="list side-body">{body}</div>{act}</div>')


def has_action():
    return bool(LAST["action"])


def pc_split(panel):
    save = split_save()
    sec = f'<div class="sec"><span>{t("Parts", "Parti")}</span><span>{eur(120)} {t("in all", "in tutto")}</span></div>'
    return (f'{rail("ledger")}<main>{pc_top(t("Split the payment", "Dividi il pagamento"), None, f"""<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/split">{t("Close", "Chiudi")}</button>{"" if has_action() else save}</div>""")}'
            f'<div class="cols" style="grid-template-columns:300px minmax(0,1fr) 380px"><div class="col list">{split_card()}{pay_fields()}</div>'
            f'<div class="col list" style="background:var(--surface)">{sec}{split_parts()}</div>{panel}</div></main>')


def pc_receipt(panel, asking=False):
    """[asking]: the panel is the open answer to the unlinked category's ask, so the ask's two choices step aside."""
    _, conf, _ = review_dock()
    lines = receipt_lines()
    if asking:
        lines = re.sub(r'<div class="acts"><button class="secondary" data-purpose="link/add">.*?</div>', '', lines, count=1)
    top = (f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/review">{t("Close", "Chiudi")}</button>'
           f'<button class="quiet" data-purpose="close/later">{t("Later", "Dopo")}</button>{"" if has_action() else conf}</div>')
    return (f'{rail("this")}<main>{pc_top(t("Receipt 1 of 3", "Scontrino 1 di 3"), t("From Chatelaine", "Da Chatelaine"), top)}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 420px">'
            f'<div class="col list" style="background:var(--surface)">{receipt_card()}{lines}</div>{panel}</div></main>')


def pc_statement(panel):
    conf = f'<button class="primary cut" data-drawn data-purpose="import/confirm">{t("Record 3 rows: €51.00 out, €40.00 in", "Registra 3 righe: €51,00 escono, €40,00 entrano")}</button>'
    top = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/import">{t("Close", "Chiudi")}</button>{"" if has_action() else conf}</div>'
    return (f'{rail("this")}<main>{pc_top(t("Bank statement", "Estratto conto"), STATEMENT_LINE(), top)}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 440px"><div class="col list" style="background:var(--surface)">{statement_rows()}</div>'
            f'{panel}</div></main>')


def pc_add_payment(panel):
    save = f'<button class="primary cut" data-purpose="entry/save">{t("Save payment, €23.40", "Salva pagamento, €23,40")}</button>'
    top = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/entry">{t("Close", "Chiudi")}</button>{"" if has_action() else save}</div>'
    return (f'{rail("this")}<main>{pc_top(t("New payment", "Nuovo pagamento"), None, top)}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 420px">'
            f'<div class="col list" style="background:var(--surface)">{entry_fields()}</div>{panel}</div></main>')


def pc_settings(panel):
    look, rec, rest = settings_parts(WIN_FOLDER)
    return (f'{rail("")}<main>{pc_top(t("Settings", "Impostazioni"))}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 440px"><div class="col list" style="background:var(--surface)">{look}{rec}{rest}</div>'
            f'{panel}</div></main>')


def pc_reports(panel):
    figs, spend, ie = reports_parts()
    return (f'{rail("reports")}<main>{pc_top(t("Reports", "Resoconti"), MONTH())}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr) 340px">'
            f'<div class="col" style="background:var(--surface);align-self:start">{spend}</div><div class="col">{figs}{ie}</div>{panel}</div></main>')


def pc_plan(panel, recurring=None):
    c, g, r = plan_parts()
    new = f'<button class="primary cut" data-purpose="month/new">{t("Start January", "Inizia gennaio")}</button>'
    return (f'{rail("plan")}<main>{pc_top(t("Plan", "Piano"), MONTH(), "" if panel else new)}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr) 400px">'
            f'<div class="col list" style="background:var(--surface)">{c}</div>'
            f'<div class="col list" style="background:var(--surface)">{g}{recurring or r}</div>{panel}</div></main>')


def pc_this_month(panel):
    total = (f'<div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span>'
             f'<span>{eur(420)} {t("of", "di")} {eur(560)}</span></div>')
    return (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), "" if has_action() else ADD())}'
            f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr) 400px">'
            f'<div class="col list">{savings_panel()}{inbox()}</div>'
            f'<div class="col list" style="background:var(--surface)">{total}{cat_rows()}</div>{panel}</div></main>')


def beside(fn, caller):
    """A second-set screen: its phone version as written, its PC version as [caller] with the panel beside it."""
    def make():
        phone, _ = fn()
        return phone, caller(side())
    return make


def pc_ledger_search():
    phone, _ = ledger_search()
    search = (f'<div class="row"><div class="field" data-drawn><span>coop</span></div></div>'
              f'<div class="sec"><span>{t("2 found, in every month", "2 trovati, in tutti i mesi")}</span></div>')
    rows = "".join(f'<div class="row tap rule-b" role="button" data-row data-purpose="entry/open"{" style=background:var(--selected)" if i == 0 else ""}>'
                   f'<div class="line2"><span class="strong">{p}</span><span class="num">{eur(v, True)}</span></div><div class="small">{d}</div></div>'
                   for i, (p, d, v) in enumerate([("Coop · Via Roma", t("12 Dec · receipt", "12 dic · scontrino"), -48.70),
                                                  ("Coop · Via Roma", t("28 Nov · receipt and bank", "28 nov · scontrino e banca"), -61.15)]))
    detail = (f'<section class="receipt cut row" data-drawn style="padding:16px"><div class="small">{t("Saturday 12 December · 18:42", "sabato 12 dicembre · 18:42")}</div>'
              f'<div class="title">Coop · Via Roma</div><div class="fig" data-text-scale="fixed">{eur(48.70)}</div></section>'
              f'<div class="sec"><span>{t("Parts", "Parti")}</span></div>'
              + "".join(f'<div class="row rule-b line2"><span>{a}</span><span class="num">{eur(v)}</span></div>'
                        for a, v in [(t("Groceries", "Spesa"), 11.58), (t("Household", "Casa"), 5.35), (t("Pet food", "Cibo animali"), 31.77)]))
    pc = (f'{rail("ledger")}<main>{pc_top(t("Search", "Cerca"), t("Payee, category or amount", "Beneficiario, categoria o importo"), f"""<button class="quiet" data-purpose="close/task">{t("Close", "Chiudi")}</button>""")}'
           f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 400px"><div class="col list" style="background:var(--surface)">{search}{rows}</div>'
           f'<div class="col" data-ctx="detail">{detail}</div></div></main>')
    return phone, pc


def pc_entry_detail():
    phone, _ = entry_detail()
    _, pc = ledger()
    trash = f'<div class="row"><button class="quiet" style="margin-left:-8px" data-purpose="trash/move">{t("Move to the Trash", "Sposta nel Cestino")}</button></div>'
    return phone, pc.replace('</div></div></main>', trash + '</div></div></main>', 1) if pc.endswith('</div></div></main>') else pc


def pc_category_detail():
    phone, _ = category_detail()
    body = LAST["body"]
    pc = (f'{rail("this")}<main>{pc_top(t("Groceries", "Spesa"), MONTH(), f"""<button class="quiet" data-purpose="close/task">{t("Close", "Chiudi")}</button>""")}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 440px">'
          f'<div class="col list" style="background:var(--surface)"><div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span>'
          f'<span>{eur(420)} {t("of", "di")} {eur(560)}</span></div>{cat_rows()}</div>'
          f'<div class="col list" data-ctx="detail" style="background:var(--surface)">{body}</div></div></main>')
    return phone, pc


def pc_two(fn, rail_on, left, right_extra=""):
    """A task screen whose PC version is two columns: [left] beside the screen's own body."""
    def make():
        phone, _ = fn()
        acts = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="{LAST["close"]}">{t("Close", "Chiudi")}</button>{LAST["action"]}</div>'
        pc = (f'{rail_nav(rail_on)}<main>{pc_top(LAST["title"], LAST["line"], acts)}'
              f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)"><div class="col list" style="background:var(--surface)">{left()}</div>'
              f'<div class="col list" style="background:var(--surface)">{LAST["body"]}{right_extra}</div></div></main>')
        return phone, pc
    return make


def over_first_run(fn, info=True):
    """A Sci-Fin step on the PC: a dialog over the first-run screen it was opened from, sized to its content."""
    def make():
        phone, _ = fn()
        _, pc = first_run()
        action = LAST["action"].replace('class="secondary"', 'class="primary cut" data-drawn')
        acts = (f'<div class="acts">{action}'
                f'<button class="quiet" style="align-self:flex-start" data-purpose="{LAST["close"]}">{t("Close", "Chiudi")}</button></div>')
        d = (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true" style="max-width:520px">'
             f'<h2 class="title">{LAST["title"]}</h2><div class="small" style="overflow-wrap:anywhere">{LAST["line"]}</div>'
             f'{backup_brings() if info else ""}{LAST["body"]}{acts}</div></div>')
        return phone, pc + d
    return make


def backup_brings():
    rows = [(t("Exported", "Esportato"), t("1 December 2026", "1° dicembre 2026")),
            (t("Encrypted", "Cifrato"), t("yes, with a password", "sì, con una password"))]
    return (f'<div class="sec"><span>{t("The backup", "Il backup")}</span></div>'
            + "".join(f'<div class="row rule-b line2"><span>{a}</span><span class="num" style="overflow-wrap:anywhere">{b}</span></div>' for a, b in rows)
            + f'<div class="row small">{t("Each Sci-Fin Profile in it arrives as a new Profile here; nothing is merged into this one.", "Ogni Profilo di Sci-Fin nel file arriva qui come nuovo Profilo; non viene unito nulla a questo.")}</div>')


def scifin_expenses_left():
    return LAST["body"].split(f'<div class="sec"><span>{t("A category for each recurring expense", "Una categoria per ogni spesa ricorrente")}</span></div>')[0]


def pc_scifin_review():
    phone, _ = scifin_review()
    head = scifin_expenses_left()
    rest = LAST["body"][len(head):]
    acts = (f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/task">{t("Close", "Chiudi")}</button>'
            f'<button class="primary off" aria-disabled="true" data-purpose="scifin/confirm">{t("Import 1 Profile", "Importa 1 Profilo")}</button></div>')
    note = f'<div class="row small">{t("Car insurance needs a category before this can be imported.", "Assicurazione auto ha bisogno di una categoria prima di importare.")}</div>'
    pc = (f'{rail("")}<main>{pc_top(LAST["title"], LAST["line"], acts)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)"><div class="col list" style="background:var(--surface)">{head}</div>'
          f'<div class="col list" style="background:var(--surface)">{rest}{note}</div></div></main>')
    return phone, pc


def pc_ledger_labels():
    phone, _ = ledger_labels()
    rows = [f'<div class="row rule-b line2" data-row><span class="strong">{t(en, it)}</span><span class="small">{t("written by the app", "scritto dall’app")}</span></div>'
            for en, it in LABELS]
    half = (len(rows) + 1) // 2
    pc = (f'{rail("ledger")}<main>{pc_top(t("Ledger", "Registro"), t("Rows the app writes itself", "Righe che l’app scrive da sé"))}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)"><div class="col list" style="background:var(--surface)">{"".join(rows[:half])}</div>'
          f'<div class="col list" style="background:var(--surface)">{"".join(rows[half:])}</div></div></main>')
    return phone, pc


def pc_plan_cadences():
    phone, _ = plan_cadences()
    c, g, _ = plan_parts()
    body = phone.split('<main class="list">')[1].split('</main>')[0]
    new = f'<button class="primary cut" data-purpose="month/new">{t("Start January", "Inizia gennaio")}</button>'
    pc = (f'{rail("plan")}<main>{pc_top(t("Plan", "Piano"), MONTH(), new)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)">'
          f'<div class="col list" style="background:var(--surface)">{c}{g}</div><div class="col list" style="background:var(--surface)">{body}</div></div></main>')
    return phone, pc


LABELS = [  # StoredLabels (shared/.../model/StoredLabels.kt): stored in English, shown in the active language (R07)
    ("Correction", "Correzione"), ("Starting balance", "Saldo iniziale"), ("Auto-deposit", "Deposito automatico"),
    ("Payday", "Giorno di paga"), ("Savings", "Risparmi"), ("Goal deleted — returned to Savings", "Obiettivo eliminato — restituito ai Risparmi"),
    ("Recurring sweep", "Accantonamento ricorrente"), ("Deletion reversal", "Storno per eliminazione"),
    ("Edit reconciliation", "Riconciliazione per modifica"), ("Account closed", "Conto chiuso"), ("Opening balance", "Saldo di apertura"),
    ("Paid off", "Saldato"), ("Increased", "Aumentato"), ("Loan", "Prestito"), ("Loan payment", "Rata del prestito"),
    ("Savings goal", "Obiettivo di risparmio"), ("Loan finished", "Prestito estinto"),
    ("Payment from a deleted goal", "Pagamento da un obiettivo eliminato"), ("Payment to a deleted account", "Pagamento a un conto eliminato"),
    ("Restored from the Trash", "Ripristinato dal Cestino"), ("Statement entry", "Voce dell’estratto"),
]


def ledger_labels():
    """The words the app itself writes into the ledger, as rows would show them (R07: stored in English, shown in the
    active language). One row per label, so the owner reads every one."""
    rows = "".join(f'<div class="row rule-b" data-row><div class="line2"><span class="strong">{t(en, it)}</span>'
                   f'<span class="num">{eur(-10 - i, True)}</span></div><div class="small">{t("written by the app", "scritto dall’app")}</div></div>'
                   for i, (en, it) in enumerate(LABELS))
    return task(t("Ledger", "Registro"), t("Rows the app writes itself", "Righe che l’app scrive da sé"), rows, rail="ledger", left=False)


# third set (phase 2 plan, PR D): what Tasks 12–14 found no mockup for ------------------------------------------------

def dialog(title, body, primary, primary_purpose, quiet, quiet_purpose):
    return (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true">'
            f'<h2 class="title">{title}</h2><p style="margin-top:8px">{body}</p>'
            f'<div class="acts"><button class="primary cut" data-drawn data-purpose="{primary_purpose}">{primary}</button>'
            f'<button class="quiet" style="align-self:flex-start" data-purpose="{quiet_purpose}">{quiet}</button></div></div></div>')


def goal_short():
    """R54: a payment from a Goal holding less than its total; Save asks first, and Savings pays the rest."""
    src = t("Holiday", "Vacanze")
    fields = entry_fields(450, src)
    save = f'<button class="primary cut" data-purpose="entry/save">{t("Save payment, €450.00", "Salva pagamento, €450,00")}</button>'
    head = phone_head(t("New payment", "Nuovo pagamento"), t("Logged by hand, into December", "Inserito a mano, a dicembre"), left=CLOSE("close/entry"))
    phone = phone_frame(head, fields, save,
                        strip=f'<div class="small">{t("Health this month, with this payment: €462.00 of €40.00", "Salute questo mese, con questo pagamento: €462,00 di €40,00")}</div>')
    pc = (f'{rail("this")}<main>{pc_top(t("New payment", "Nuovo pagamento"), None, f"""<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/entry">{t("Close", "Chiudi")}</button>{save}</div>""")}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 420px"><div class="col list" style="background:var(--surface)">{fields}</div></div></main>')
    d = dialog(t("Holiday holds €400.00", "Vacanze contiene €400,00"),
               t("This payment takes all of it, and the other €50.00 comes from Savings.", "Questo pagamento lo prende tutto, e gli altri €50,00 vengono dai Risparmi."),
               t("Take €50.00 from Savings", "Prendi €50,00 dai Risparmi"), "goal-short/save",
               t("Change the payment", "Modifica il pagamento"), "goal-short/change")
    return phone + d, pc + d


def first_run_chosen():
    """First run once a language is picked by hand: the line names it, no longer 'as the device'."""
    phone, pc = first_run()
    old = t("Language: English, as the device", "Lingua: italiano, come il dispositivo")
    new = t("Language: English", "Lingua: italiano")
    return phone.replace(old, new), pc.replace(old, new)


def first_run_language():
    """Change on first run opens the language picker: a task screen on the phone, a panel beside first run on the PC."""
    phone, _ = pick_language()
    _, pc = first_run()
    pc = (f'<div style="display:grid;grid-template-columns:minmax(0,1fr) 420px;min-height:100%">'
          f'<div style="display:flex;justify-content:center;padding-top:96px"><div style="width:480px">{FIRST_BODY()}</div></div>{side()}</div>')
    return phone, pc


REFUSALS = {  # SciFinRefusal: (title en, title it, line en, line it)
    "not-a-backup": ("This is not a Sci-Fin backup", "Questo non è un backup di Sci-Fin",
                     "Tesoriere cannot read it as a backup file. Nothing was imported.",
                     "Tesoriere non riesce a leggerlo come file di backup. Non è stato importato nulla."),
    "other-app": ("This backup is from another app", "Questo backup viene da un’altra app",
                  "It was not made by Sci-Fin. Nothing was imported.",
                  "Non è stato creato da Sci-Fin. Non è stato importato nulla."),
    "newer-format": ("This backup is locked in a newer way", "Questo backup è cifrato in un modo più recente",
                     "Its encryption is newer than this Tesoriere can open. Nothing was imported.",
                     "La sua cifratura è più recente di quella che questo Tesoriere sa aprire. Non è stato importato nulla."),
    "damaged": ("This backup is damaged", "Questo backup è danneggiato",
                "Part of it cannot be read, so none of it was imported. Export a new backup from Sci-Fin.",
                "Una parte non si legge, quindi non è stato importato nulla. Esporta un nuovo backup da Sci-Fin."),
}


def scifin_refusal(kind):
    te, ti, le, li = REFUSALS[kind]
    body = f'<div class="row"><div class="title">{t(te, ti)}</div><p style="margin-top:8px">{t(le, li)}</p></div>'
    act = f'<button class="secondary" data-purpose="scifin/other">{t("Pick another file", "Scegli un altro file")}</button>'
    return task(t("Import a Sci-Fin backup", "Importa un backup di Sci-Fin"), "sci-fin-backup-2026-12-01.json", body, act, rail="")


def scifin_card():
    """R139: a card whose payoff rows need a payoff category, beside the recurring expenses' ask."""
    phone, pc = scifin_review()
    card = (f'<div class="sec"><span>{t("A category for each card’s payments", "Una categoria per i pagamenti di ogni carta")}</span></div>'
            f'<div class="row small">{t("Sci-Fin paid Orbita card off with no category. Its payments go into the category you give it, so what the card paid counts once.", "Sci-Fin saldava Orbita card senza categoria. I suoi pagamenti vanno nella categoria che le dai, così ciò che la carta ha pagato conta una volta sola.")}</div>'
            f'<div class="row rule-b"><div class="line2"><span class="strong">Orbita card</span><span class="num">{eur(40)}</span></div>'
            f'<button class="field" style="margin-top:8px" data-purpose="scifin/card-category"><span>{t("Pick or create a category", "Scegli o crea una categoria")}</span><span class="caret">▾</span></button></div>')
    old_note = t("Car insurance needs a category before this can be imported.", "Assicurazione auto ha bisogno di una categoria prima di importare.")
    new_note = t("Car insurance and Orbita card need a category before this can be imported.", "Assicurazione auto e Orbita card hanno bisogno di una categoria prima di importare.")
    anchor = '<div class="dock'
    phone = phone.replace(old_note, new_note)
    i = phone.find("</main>")
    phone = phone[:i] + card + phone[i:] if i >= 0 else phone
    pc = pc.replace(old_note, new_note)
    j = pc.rfind(f'<div class="row small">{new_note}</div>')
    pc = pc[:j] + card + pc[j:] if j >= 0 else pc
    return phone, pc


def scifin_pick_category():
    """The category picker of the import review: the backup's own categories, by name only; New category at the top."""
    body = new_category_row() + "".join(opt(t(en, it), purpose="scifin/pick-category") for en, it, *_ in CATS)
    return task(t("Category", "Categoria"), t("For Car insurance, €462.00 a year · in Profile “Main”", "Per Assicurazione auto, €462,00 all’anno · nel Profilo “Main”"),
                body, rail="")


def scifin_new_category():
    """New category from the import review: a name only (R137), created in the Profile being imported."""
    body = (f'<div class="row"><div class="small">{t("Name", "Nome")}</div><div class="field" data-drawn><span>{t("Insurance", "Assicurazioni")}</span></div></div>'
            f'<div class="row small">{t("It is created in Profile “Main” as it arrives, with a plan of €0.00.", "Viene creata nel Profilo “Main” al suo arrivo, con un piano di €0,00.")}</div>')
    act = f'<button class="primary cut" data-drawn data-purpose="category/add">{t("Add Insurance", "Aggiungi Assicurazioni")}</button>'
    return task(t("New category", "Nuova categoria"), t("For Car insurance", "Per Assicurazione auto"), body, act, rail="")


def pc_scifin_beside(fn):
    """A step opened from the import review: the review stays in view with the panel beside it."""
    def make():
        phone, _ = fn()
        panel = side()
        _, review = pc_scifin_review()
        review = review.replace('grid-template-columns:minmax(0,1fr) minmax(0,1fr)"', 'grid-template-columns:minmax(0,1fr) minmax(0,1fr) 400px"', 1)
        review = review[:review.rfind("</div></main>")] + panel + "</div></main>"
        return phone, review
    return make


# fourth set (PR E): what Tasks 15–17 found no mockup for, drafted on the builder's defaults ---------------------------

def this_month_with(inbox_html):
    """This month as the first set draws it, with [inbox_html] in place of the inbox."""
    total = (f'<div class="sec"><span>{t("Spent against plan", "Speso rispetto al piano")}</span>'
             f'<span>{eur(420)} {t("of", "di")} {eur(560)}</span></div>')
    phone = phone_frame(phone_head(t("This month", "Questo mese"), MONTH(), right=(t("Settings", "Impostazioni"), "settings/open")),
                        savings_panel() + inbox_html + total + cat_rows(), ADD(), place="this")
    pc = (f'{rail("this")}<main>{pc_top(t("This month", "Questo mese"), MONTH(), ADD())}'
          f'<div class="cols" style="grid-template-columns:400px minmax(0,1fr)">'
          f'<div class="col list">{savings_panel()}{inbox_html}{recent()}</div>'
          f'<div class="col list" style="background:var(--surface)">{total}{cat_rows()}</div></div></main>')
    return phone, pc


def this_month_refused():
    """R30: files not taken have their own row under the receipts, opening the list of them (`receipts-refused`)."""
    return this_month_with(inbox(waiting=1, refused=3))


def this_month_other_profile():
    """R28, R112: a Profile while another one holds the receipt folder shows no receipts row."""
    return this_month_with(inbox(receipts=False))


def settings_other_profile():
    """R28, R112: the same Profile's settings have no Chatelaine receipts section."""
    look, rec, rest = settings_parts(receipts=False)
    phone = phone_frame(phone_head(t("Settings", "Impostazioni"), None), look + rec + rest, "", strip="")
    pc = (f'{rail("")}<main>{pc_top(t("Settings", "Impostazioni"))}'
          f'<div class="cols" style="grid-template-columns:minmax(0,560px)"><div class="col list" style="background:var(--surface)">{look}{rec}{rest}</div></div></main>')
    return phone, pc


def line_row(n, v):
    return (f'<div class="row line2" role="button" data-row data-purpose="line/move" style="min-height:44px;padding:12px 16px">'
            f'<span>{n}</span><span class="num">{eur(v)} <span class="caret">›</span></span></div>')


def line_group(name, lines, note=""):
    return (f'<div class="group rule-t"><span>{name}</span><span class="num">{eur(sum(v for _, v in lines))}</span></div>'
            + note + "".join(line_row(n, v) for n, v in lines))


def answer_note(text, change=False):
    """R114's notes, under the group they speak of; Change answers the Chatelaine category again."""
    act = (f'<div class="acts"><button class="quiet" data-purpose="answer/change">{t("Change", "Cambia")}</button></div>'
           if change else "")
    return f'<div class="note-l" data-ctx="note"><div class="small">{text}</div>{act}</div>'


def ask_box(name, text, amount=None):
    head = f'{name} · {eur(amount)}' if amount is not None else name
    return (f'<div class="ask" data-ctx="ask"><div class="strong">{head}</div><div class="small">{text}</div>'
            f'<div class="acts"><button class="secondary" data-purpose="link/add">{t("Add as a category", "Aggiungi come categoria")}</button>'
            f'<button class="secondary" data-purpose="link/existing">{t("Link to a category", "Collega a una categoria")}</button></div></div>')


def rv_card(day, store, total, sub):
    return (f'<section class="receipt cut row" data-drawn data-ctx="receipt" style="padding:16px">'
            f'<div class="small">{day}</div><div class="title">{store}</div><div class="fig" data-text-scale="fixed">{eur(total)}</div>'
            f'<div class="small">{sub}</div></section>')


def rv_records(rows, total):
    return (f'<div style="background:var(--surface)"><div class="sec"><span>{t("Records as", "Si registra come")}</span>'
            f'<span>{eur(total)}</span></div>'
            + "".join(f'<div class="row rule-b line2"><span>{n}</span><span class="num">{eur(v)}</span></div>' for n, v in rows) + '</div>')


def record_button(total, on=True):
    return (f'<button class="primary {"cut" if on else "off"}"{" data-drawn" if on else " aria-disabled=\"true\""} '
            f'data-purpose="receipt/confirm">{t("Record", "Registra")} {eur(total)}</button>')


def rv_screen(card, lines, conf, records, note="", source=None, box="", title=None, phone_line=None, pc_line=None, later=True):
    """A receipt review as `receipt-review` draws it; [box] (a pair offered, R114) sits under the card on the phone and
    at the top of the right column on the PC."""
    title = title or t("Receipt 1 of 3", "Scontrino 1 di 3")
    phone_line = t("From Chatelaine · 2 more waiting", "Da Chatelaine · altri 2 in attesa") if phone_line is None else phone_line
    pc_line = t("From Chatelaine", "Da Chatelaine") if pc_line is None else pc_line
    src = (f'<button class="field" data-purpose="source/pick"><span><span class="small">{t("From", "Da")}</span><br>'
           f'{source or t("Savings", "Risparmi")}</span><span class="caret">▾</span></button>')
    head = phone_head(title, phone_line, left=CLOSE("close/review"), right=(t("Later", "Dopo"), "close/later") if later else None)
    phone = phone_frame(head, card + box + lines, (f'<div class="small" style="margin:0 0 4px">{note}</div>' if note else "") + conf, strip=src)
    later_b = f'<button class="quiet" data-purpose="close/later">{t("Later", "Dopo")}</button>' if later else ""
    top = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/review">{t("Close", "Chiudi")}</button>{later_b}{conf}</div>'
    pc = (f'{rail("this")}<main>{pc_top(title, pc_line, top)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 360px">'
          f'<div class="col list" style="background:var(--surface)">{card}{lines}</div>'
          f'<div class="col" data-ctx="dock" style="gap:16px;overflow:hidden"><div class="list" style="flex:1 1 0;min-height:0;display:flex;flex-direction:column;gap:16px">'
          f'{box}{src}{records}</div>{f"""<div class="small" style="margin-bottom:8px">{note}</div>""" if note else ""}</div></div></main>')
    return phone, pc


def coop_groups():
    """The Coop receipt with Pet food answered: three groups, Record on."""
    g = [(t("Groceries", "Spesa"), [(t("Milk, 1 l", "Latte, 1 l"), 1.29), (t("Pasta, 500 g", "Pasta, 500 g"), 0.99),
                                    (t("Tomatoes", "Pomodori"), 2.40), (t("Parmesan", "Parmigiano"), 6.90)]),
         (t("Household", "Casa"), [(t("Washing-up liquid", "Detersivo piatti"), 2.15), (t("Bin bags", "Sacchi"), 3.20)]),
         (t("Pet food", "Cibo animali"), [(t("Dry food, 2 kg", "Crocchette, 2 kg"), 24.90), (t("Treats", "Snack"), 6.87)])]
    return "".join(line_group(n, ls) for n, ls in g), rv_records([(n, sum(v for _, v in ls)) for n, ls in g], 48.70)


def pair_offer(diff=False):
    """R114, R118: a payment recorded from a bank row first, offered as this receipt's pair; Record stays on."""
    if not diff:
        return (f'<div class="sugg" data-ctx="sugg" style="margin:8px 16px"><div class="small">{t("Bank row to pair", "Riga bancaria da abbinare")}</div>'
                f'<div class="line2"><span class="strong">COOP VIA ROMA 0412, {t("14 Dec", "14 dic")}</span><span class="num">{eur(-48.70)}</span></div>'
                f'<div class="small">{t("Groceries, from the bank · pairing records it now, as one payment", "Spesa, dalla banca · abbinare lo registra subito, come un solo pagamento")}</div>'
                f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
                f'<button class="secondary" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')
    return (f'<div class="diff" data-ctx="diff" style="margin:8px 16px"><div class="small">{t("Bank row to pair", "Riga bancaria da abbinare")}</div>'
            f'<div><span>{t("Pairs with the bank row COOP VIA ROMA 0412 of 14 Dec, €49.00", "Si abbina alla riga bancaria COOP VIA ROMA 0412 del 14 dic, €49,00")}</span></div>'
            f'<div class="line2" style="margin-top:8px;align-items:center"><span class="small">{t("Difference", "Differenza")} {eur(0.30, True)}</span>'
            f'<button class="field" style="width:auto;min-width:168px" data-purpose="diff/file"><span>{t("File under…", "Archivia in…")}</span><span class="caret">▾</span></button></div>'
            f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
            f'<button class="secondary off" aria-disabled="true" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')


def receipt_pair_available(diff=False):
    lines, records = coop_groups()
    return rv_screen(receipt_card(), lines, record_button(48.70), records, box=pair_offer(diff))


def receipt_notes():
    """R114's notes: names differ, rename in Chatelaine, a category added, and an unlinked category whose one line was
    moved by hand (Record on, nothing linked)."""
    card = rv_card(t("Thursday 10 December", "giovedì 10 dicembre"), "Carrefour Express", 18.57,
                   t("6 lines from 5 Chatelaine categories", "6 righe da 5 categorie di Chatelaine"))
    groceries = [(t("2 × Milk, 1 l", "2 × Latte, 1 l"), 2.58), (t("Bread", "Pane"), 1.90)]
    household = [(t("Sponges", "Spugne"), 1.99), (t("Basil seeds", "Semi di basilico"), 2.40)]
    gifts = [(t("Tulips", "Tulipani"), 6.50)]
    pets = [(t("Treats", "Snack"), 3.20)]
    lines = (line_group(t("Groceries", "Spesa"), groceries)
             + line_group(t("Household", "Casa"), household,
                          answer_note(t("Called Cleaning in Chatelaine; linked here to Household.", "In Chatelaine si chiama Pulizie; qui è collegata a Casa.")))
             + line_group(t("Gifts", "Regali"), gifts,
                          answer_note(t("Flowers is linked to Gifts. Rename it Gifts in Chatelaine so the names match.",
                                        "Fiori è collegata a Regali. Rinominala Regali in Chatelaine perché i nomi coincidano."), change=True))
             + line_group(t("Pet food", "Cibo animali"), pets,
                          answer_note(t("Pet food added as a category.", "Cibo animali aggiunta come categoria."), change=True))
             + ask_box(t("Garden", "Giardino"),
                       t("New in Chatelaine, with no category of this name here. Its line is in a category on this receipt; nothing is linked.",
                         "Nuova in Chatelaine, qui non c’è una categoria con questo nome. La sua riga ha una categoria in questo scontrino; non viene collegato nulla.")))
    records = rv_records([(t("Groceries", "Spesa"), 4.48), (t("Household", "Casa"), 4.39), (t("Gifts", "Regali"), 6.50),
                          (t("Pet food", "Cibo animali"), 3.20)], 18.57)
    return rv_screen(card, lines, record_button(18.57), records)


def receipt_two_unlinked():
    card = rv_card(t("Saturday 12 December", "sabato 12 dicembre"), "Coop · Via Roma", 52.20,
                   t("9 lines from 4 Chatelaine categories", "9 righe da 4 categorie di Chatelaine"))
    lines = (receipt_lines()
             + ask_box(t("Garden", "Giardino"), t("New in Chatelaine, with no category of this name here. Its line is in no category yet.",
                                                  "Nuova in Chatelaine, qui non c’è una categoria con questo nome. La sua riga non ha ancora categoria."), 3.50)
             + line_row(t("Basil plant", "Piantina di basilico"), 3.50))
    records = rv_records([(t("Groceries", "Spesa"), 11.58), (t("Household", "Casa"), 5.35),
                          (t("Pet food: no category yet", "Cibo animali: ancora senza categoria"), 31.77),
                          (t("Garden: no category yet", "Giardino: ancora senza categoria"), 3.50)], 52.20)
    note = t("Pet food and Garden need a category before this can be recorded.", "Cibo animali e Giardino hanno bisogno di una categoria prima di registrare.")
    return rv_screen(card, lines, record_button(52.20, on=False), records, note=note)


def receipt_goal_short():
    """R54, R115: Record from a Goal holding less than the receipt asks first, as Save does on a payment (`goal-short`)."""
    lines, records = coop_groups()
    phone, pc = rv_screen(receipt_card(), lines, record_button(48.70), records, source=t("Christmas", "Natale"))
    d = dialog(t("Christmas holds €30.00", "Natale contiene €30,00"),
               t("This payment takes all of it, and the other €18.70 comes from Savings.", "Questo pagamento lo prende tutto, e gli altri €18,70 vengono dai Risparmi."),
               t("Take €18.70 from Savings", "Prendi €18,70 dai Risparmi"), "goal-short/save",
               t("Change the payment", "Modifica il pagamento"), "goal-short/change")
    return phone + d, pc + d


def stay_dialog(title, body, quiet, quiet_purpose):
    return dialog(title, body, t("Stay in the review", "Resta nella revisione"), "dialog/stay", quiet, quiet_purpose)


def receipt_close_link():
    """R33's dialog naming a link made and categories added."""
    phone, pc = receipt_review()
    d = stay_dialog(t("Close this receipt?", "Chiudere questo scontrino?"),
                    t("Your changes here will be lost: Pet food linked to Groceries, Garden and Flowers added as categories. The receipt stays waiting.",
                      "Le modifiche andranno perse: Cibo animali collegata a Spesa, Giardino e Fiori aggiunte come categorie. Lo scontrino resta in attesa."),
                    t("Close and lose the changes", "Chiudi e perdi le modifiche"), "close/discard")
    return phone + d, pc + d


def receipt_close_source():
    """R33's dialog for one change that is not a line: the source."""
    lines, records = coop_groups()
    phone, pc = rv_screen(receipt_card(), lines, record_button(48.70), records, source=t("Holiday", "Vacanze"))
    d = stay_dialog(t("Close this receipt?", "Chiudere questo scontrino?"),
                    t("Your change here will be lost: the source changed to Holiday. The receipt stays waiting.",
                      "La modifica andrà persa: la fonte cambiata in Vacanze. Lo scontrino resta in attesa."),
                    t("Close and lose the changes", "Chiudi e perdi le modifiche"), "close/discard")
    return phone + d, pc + d


def receipt_later():
    """R16: Later, like Close, warns first when the review holds changes."""
    phone, pc = receipt_review()
    d = stay_dialog(t("Leave this receipt for later?", "Lasciare questo scontrino per dopo?"),
                    t("Your change here will be lost: 1 line moved to another category. The receipt stays waiting.",
                      "La modifica andrà persa: 1 riga spostata in un’altra categoria. Lo scontrino resta in attesa."),
                    t("Later, and lose the changes", "Dopo, e perdi le modifiche"), "close/later-discard")
    return phone + d, pc + d


def move_line_unlinked():
    note = (f'<div class="row rule-b small">{t("Moves this line on this receipt only. Pet food from Chatelaine stays unlinked.", "Sposta la riga solo in questo scontrino. Cibo animali di Chatelaine resta senza collegamento.")}</div>')
    return task(t("Move a line", "Sposta una riga"), t("Dry food, 2 kg · €24.90 · in no category yet", "Crocchette, 2 kg · €24,90 · senza categoria"),
                note + cat_options())


def pair_waiting_review():
    """R40 by hand with a waiting receipt: its review opens, and Record records it and pairs it."""
    card = rv_card(t("Wednesday 9 December", "mercoledì 9 dicembre"), "Farmacia Centrale", 12.00,
                   t("2 lines from 1 Chatelaine category", "2 righe da 1 categoria di Chatelaine"))
    lines = line_group(t("Health", "Salute"), [(t("Plasters", "Cerotti"), 4.50), (t("Ibuprofen", "Ibuprofene"), 7.50)])
    line = t("To pair with FARMACIA CENTRALE, 9 Dec", "Da abbinare a FARMACIA CENTRALE, 9 dic")
    return rv_screen(card, lines, record_button(12.00), rv_records([(t("Health", "Salute"), 12.00)], 12.00),
                     title=t("Receipt", "Scontrino"), phone_line=line, pc_line=line, later=False)


def statement_screen(rows, strip, conf, summary, note="", line=None):
    """The import review as `statement-import` draws it; [note] says what keeps Record off (R16 Bottom action)."""
    line = line or STATEMENT_LINE()
    head = phone_head(t("Bank statement", "Estratto conto"), line, left=(t("Close", "Chiudi"), "close/import"))
    phone = phone_frame(head, rows, (f'<div class="small" style="margin:0 0 4px">{note}</div>' if note else "") + conf,
                        strip=f'<div class="small">{strip}</div>')
    srows = "".join(f'<div class="row rule-b line2"><span>{a}</span><span class="num">{b}</span></div>' for a, b in summary)
    # Close top right on the PC, as R16's "Close on a review" row says (R107)
    top = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/import">{t("Close", "Chiudi")}</button>{conf}</div>'
    pc = (f'{rail("this")}<main>{pc_top(t("Bank statement", "Estratto conto"), line, top)}'
          f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 360px"><div class="col list" style="background:var(--surface)">{rows}</div>'
          f'<div class="col" style="background:var(--surface);align-self:start"><div class="sec"><span>{t("This statement", "Questo estratto")}</span></div>'
          f'{srows}{f"""<div class="row small">{note}</div>""" if note else ""}</div></div></main>')
    return phone, pc


def statement_beside(rows, conf, line):
    """The PC review with a panel beside it, in place of the summary; the panel's action, when it has one, stands for
    Record while it is open."""
    def caller(panel):
        top = (f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/import">{t("Close", "Chiudi")}</button>'
               f'{"" if has_action() else conf}</div>')
        return (f'{rail("this")}<main>{pc_top(t("Bank statement", "Estratto conto"), line, top)}'
                f'<div class="cols" style="grid-template-columns:minmax(0,1fr) 440px"><div class="col list" style="background:var(--surface)">{rows}</div>'
                f'{panel}</div></main>')
    return caller


S_TICKED = lambda: t("To record, ticked", "Da registrare, spuntate")
S_OUT = lambda: t("Money out", "In uscita")
S_IN = lambda: t("Money in, to Savings", "In entrata, nei Risparmi")
S_PAIRS = lambda: t("Pairs waiting for you", "Abbinamenti in attesa")
S_DONE = lambda: t("Recorded already", "Già registrate")
TO_RECORD = lambda: t("To record", "Da registrare")
DUP = lambda: t("Recorded already: tick only to record it again", "Già registrato: spunta solo per registrarlo di nuovo")


def statement_filing():
    """R107: a ticked outflow with no category keeps Record off, and the note above it says so."""
    # its own purpose: off, with the Italian label on two lines, it is taller than the Record that is on
    conf = (f'<button class="primary off" aria-disabled="true" data-purpose="import/confirm-off">'
            f'{t("Record 3 rows: €51.00 out, €40.00 in", "Registra 3 righe: €51,00 escono, €40,00 entrano")}</button>')
    return statement_screen(statement_rows(filed=False),
                            t("3 ticked · 2 pairs waiting for you · 1 recorded already", "3 spuntate · 2 abbinamenti in attesa · 1 già registrata"),
                            conf, [(S_TICKED(), "3"), (S_OUT(), eur(51.00)), (S_IN(), eur(40.00)), (S_PAIRS(), "2"), (S_DONE(), "1")],
                            note=t("1 row needs a category before this can be recorded.", "1 riga ha bisogno di una categoria prima di registrare."))


def statement_pick_category():
    """The category of a bank row to record: the picker with no New category."""
    return task(t("Category", "Categoria"), t("FARMACIA CENTRALE · 9 Dec · −€12.00", "FARMACIA CENTRALE · 9 dic · −€12,00"),
                cat_options("Health"), rail="this")


def statement_paired():
    """After Pair and Not this: a paired row, a suggestion turned down, a recurring expense's row; parts at zero left out.
    The row turned down stays ticked and asks its category, so no row is left unticked without a reason (R154)."""
    rows = "".join([
        bank(False, t("14 Dec", "14 dic"), "COOP VIA ROMA 0412", -48.70, t("Paired: recorded as one payment", "Abbinato: registrato come un solo pagamento"), kind="pair"),
        bank(True, t("10 Dec", "10 dic"), "ESSELUNGA MI 22", -38.20, TO_RECORD(), pair_hand=True, filed=""),
        bank(True, t("9 Dec", "9 dic"), "FARMACIA CENTRALE", -12.00, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
        bank(False, t("8 Dec", "8 dic"), "TIM S.P.A.", -29.90, t("Recurring expense, paid already: tick only to record it again", "Spesa ricorrente, già pagata: spunta solo per registrarla di nuovo")),
        bank(True, t("7 Dec", "7 dic"), "ATM MILANO", -39.00, TO_RECORD(), pair_hand=True, filed=t("Transport", "Trasporti")),
        bank(False, t("1 Dec", "1° dic"), "AFFITTO DICEMBRE", -650.00, DUP(), kind="dup"),
    ])
    # its own purpose: the Italian label fits one line, so it is shorter than the off Record of `statement-filing`
    conf = (f'<button class="primary off" aria-disabled="true" data-purpose="import/confirm-off-paired">'
            f'{t("Record 3 rows: €89.20 out", "Registra 3 righe: €89,20 escono")}</button>')
    return statement_screen(rows, t("3 ticked · 1 recorded already", "3 spuntate · 1 già registrata"), conf,
                            [(S_TICKED(), "3"), (S_OUT(), eur(89.20)), (t("Paired", "Abbinate"), "1"), (S_DONE(), "1")],
                            note=t("1 row needs a category before this can be recorded.", "1 riga ha bisogno di una categoria prima di registrare."))


def statement_pair_refused():
    """R119: a pair refused for a category deleted since, and a pair that can no longer be recorded."""
    sugg = (f'<div class="sugg" data-ctx="sugg"><div class="small">{t("Suggested receipt", "Scontrino suggerito")}</div>'
            f'<div class="line2"><span class="strong">Coop · Via Roma, {t("12 Dec", "12 dic")}</span><span class="num">{eur(-48.70)}</span></div>'
            f'<div class="small">{t("Groceries, Household, Pet food · pairing records it now, as one payment", "Spesa, Casa, Cibo animali · abbinare lo registra subito, come un solo pagamento")}</div>'
            f'<div style="margin-top:8px">{t("Household was deleted since: pick a category for its €5.35.", "Casa è stata eliminata: scegli una categoria per i suoi €5,35.")}</div>'
            f'<button class="field" style="margin-top:8px" data-purpose="pair/replace"><span>{t("File under…", "Archivia in…")}</span><span class="caret">▾</span></button>'
            f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
            f'<button class="secondary off" aria-disabled="true" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')
    gone = f'<div class="sugg" data-ctx="gone">{t("This pair can no longer be recorded.", "Questo abbinamento non si può più registrare.")}</div>'
    rows = "".join([
        bank(False, t("14 Dec", "14 dic"), "COOP VIA ROMA 0412", -48.70, t("Pair suggested", "Abbinamento suggerito"), sugg, kind="pair"),
        bank(True, t("10 Dec", "10 dic"), "ESSELUNGA MI 22", -38.20, TO_RECORD(), gone, pair_hand=True, filed=""),
        bank(True, t("9 Dec", "9 dic"), "FARMACIA CENTRALE", -12.00, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
        bank(True, t("7 Dec", "7 dic"), "ATM MILANO", -39.00, TO_RECORD(), pair_hand=True, filed=t("Transport", "Trasporti")),
        bank(True, t("5 Dec", "5 dic"), "BONIFICO DA M. ROSSI", 40.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito")),
        bank(False, t("1 Dec", "1° dic"), "AFFITTO DICEMBRE", -650.00, DUP(), kind="dup"),
    ])
    # the row whose pair is gone stays ticked and asks its category (R154); its own purpose, as the Italian label wraps
    # taller than the off Record of `statement-filing`
    conf = (f'<button class="primary off" aria-disabled="true" data-purpose="import/confirm-off-gone">'
            f'{t("Record 4 rows: €89.20 out, €40.00 in", "Registra 4 righe: €89,20 escono, €40,00 entrano")}</button>')
    return statement_screen(rows, t("4 ticked · 1 pair waiting for you · 1 recorded already", "4 spuntate · 1 abbinamento in attesa · 1 già registrata"), conf,
                            [(S_TICKED(), "4"), (S_OUT(), eur(89.20)), (S_IN(), eur(40.00)), (S_PAIRS(), "1"), (S_DONE(), "1")],
                            note=t("1 row needs a category before this can be recorded.", "1 riga ha bisogno di una categoria prima di registrare."))


def statement_nothing():
    """The same statement a second time (R26): every row recorded already, nothing to record."""
    rows = "".join(bank(False, d, p, v, DUP(), kind="dup") for d, p, v in [
        (t("14 Dec", "14 dic"), "COOP VIA ROMA 0412", -48.70), (t("10 Dec", "10 dic"), "ESSELUNGA MI 22", -38.20),
        (t("9 Dec", "9 dic"), "FARMACIA CENTRALE", -12.00), (t("7 Dec", "7 dic"), "ATM MILANO", -39.00),
        (t("5 Dec", "5 dic"), "BONIFICO DA M. ROSSI", 40.00), (t("1 Dec", "1° dic"), "AFFITTO DICEMBRE", -650.00)])
    conf = f'<button class="primary off" aria-disabled="true" data-purpose="import/confirm">{t("Nothing to record", "Niente da registrare")}</button>'
    return statement_screen(rows, t("6 recorded already", "6 già registrate"), conf, [(S_DONE(), "6")])


def statement_no_rows():
    """A file that gives no bank row (R103, R105): one page, as the Sci-Fin import's refusals."""
    body = (f'<div class="row"><div class="title">{t("No bank rows found", "Nessuna riga bancaria trovata")}</div>'
            f'<p style="margin-top:8px">{t("Tesoriere reads CSV statements with a date and an amount column, and OFX statements. Nothing was recorded.", "Tesoriere legge estratti CSV con una colonna di data e una di importo, ed estratti OFX. Non è stato registrato nulla.")}</p></div>')
    act = f'<button class="secondary" data-purpose="statement/other">{t("Pick another file", "Scegli un altro file")}</button>'
    return task(t("Bank statement", "Estratto conto"), "movimenti.pdf", body, act, rail="this", close="close/import")


def over_this_month(fn):
    """A short prompt on the PC: a dialog over This month, where the import was opened."""
    def make():
        phone, _ = fn()
        _, pc = this_month()
        action = LAST["action"].replace('class="secondary"', 'class="primary cut" data-drawn')
        acts = (f'<div class="acts">{action}'
                f'<button class="quiet" style="align-self:flex-start" data-purpose="{LAST["close"]}">{t("Close", "Chiudi")}</button></div>')
        d = (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true" style="max-width:520px">'
             f'<h2 class="title">{LAST["title"]}</h2><div class="small" style="overflow-wrap:anywhere">{LAST["line"]}</div>'
             f'{LAST["body"]}{acts}</div></div>')
        return phone, pc + d
    return make


def pair_by_hand_empty():
    return task(t("Pair by hand", "Abbina a mano"), t("ATM MILANO · 7 Dec · −€39.00", "ATM MILANO · 7 dic · −€39,00"),
                f'<div class="row small">{t("No receipts to pair with.", "Nessuno scontrino da abbinare.")}</div>')


# fifth set (Task 17c): the statement checks, R150–R154 and R107's move into a Goal ---------------------------------
# Two invented statements. `conto-dicembre.csv` gives a balance column and no account number, so the review asks which
# bank account it is (R151); its balances add up. `estratto-novembre.csv` names its bank account above the header and
# gives an opening and a closing balance, and breaks at ATM MILANO by 10.00 (R150). "Bank account" / "conto bancario"
# throughout, as the app's own Accounts (cards and loans, R89) are "Conti" in Italian; "set aside" is "escluso" in
# Italian, as "messi da parte" already names money held in a Goal.

D_FILE = "conto-dicembre.csv"
D_LINE = lambda n=7: t(f"{D_FILE} · 1–12 December · {n} rows", f"{D_FILE} · 1°–12 dicembre · {n} righe")
N_FILE = "estratto-novembre.csv"
N_LINE = lambda n=5: t(f"{N_FILE} · 3–27 November · {n} rows", f"{N_FILE} · 3–27 novembre · {n} righe")
ASIDE = lambda: t("Set aside", "Esclusa")
REASONS = lambda: [(t("Between my own accounts", "Tra i miei conti"), t("To or from another account of yours", "Da o verso un altro tuo conto")),
                   (t("Not mine", "Non è mia"), t("Someone else’s, on a shared account", "Di un’altra persona, su un conto condiviso")),
                   (t("Already counted", "Già contata"), t("You recorded it another way", "L’hai registrata in un altro modo")),
                   (t("Other", "Altro"), t("Anything else, with a note", "Qualsiasi altra cosa, con una nota"))]


def record(n, out=0, inn=0, aside=0, on=True, purpose="import/confirm"):
    """Record names the count, then the money out, in and set aside that are not zero (R107)."""
    parts = ([t(f"{eur(out)} out", f"{eur(out)} escono")] if out else []) + ([t(f"{eur(inn)} in", f"{eur(inn)} entrano")] if inn else []) \
        + ([t(f"{eur(aside)} set aside", f"{eur(aside)} esclusi")] if aside else [])
    label = t(f"Record {n} rows: ", f"Registra {n} righe: ") + ", ".join(parts)
    if on:
        return f'<button class="primary cut" data-drawn data-purpose="{purpose}">{label}</button>'
    return f'<button class="primary off" aria-disabled="true" data-purpose="{purpose}">{label}</button>'


def d_rows(giro="aside", bar="paired", prelievo=None, sdd=None):
    """The December statement, newest first. [giro]: GIROCONTO "aside" (set aside, reason given), "open" (unticked, no
    reason yet) or "other" (set aside as Other). [bar]: BAR CENTRALE "paired" or "pair" (suggested, R153).
    [prelievo]: what the withdrawal is filed as; a move into the Cash goal by default (R107). [sdd]: when given, an
    ADDEBITO SDD of -€25.00 on 9 Dec set aside with that reason."""
    into = prelievo if prelievo is not None else t("Into Cash, to spend later", "In Contanti, da spendere poi")
    if bar == "pair":
        box = (f'<div class="sugg" data-ctx="sugg"><div class="small">{t("Suggested payment, logged by you", "Pagamento suggerito, inserito da te")}</div>'
               f'<div class="line2"><span class="strong">Bar Centrale, {t("10 Dec", "10 dic")}</span><span class="num">{eur(-1.20)}</span></div>'
               f'<div class="small">{t("Eating out · pairing makes them one payment", "Ristoranti · abbinarli ne fa un solo pagamento")}</div>'
               f'<div class="acts"><button class="quiet" data-purpose="pair/reject">{t("Not this", "Non questo")}</button>'
               f'<button class="secondary" data-purpose="pair/accept">{t("Pair", "Abbina")}</button></div></div>')
        b = bank(False, t("12 Dec", "12 dic"), "BAR CENTRALE", -1.20, t("Pair suggested", "Abbinamento suggerito"), box, kind="pair")
    else:
        b = bank(False, t("12 Dec", "12 dic"), "BAR CENTRALE", -1.20, t("Paired: recorded as one payment", "Abbinato: registrato come un solo pagamento"), kind="pair")
    # Other names its note as the user typed it
    reason = {"aside": REASONS()[0][0], "open": "", "other": t("Other: Loan to my brother", "Altro: Prestito a mio fratello")}[giro]
    g = bank(False, t("11 Dec", "11 dic"), "GIROCONTO", -500.00, ASIDE() if giro != "open" else t("Left unticked", "Non spuntata"), reason=reason)
    return "".join([b, g,
        bank(True, t("10 Dec", "10 dic"), "PRELIEVO BANCOMAT", -100.00, TO_RECORD(), pair_hand=True, filed=into),
        bank(True, t("9 Dec", "9 dic"), "BONIFICO DA M. ROSSI", 40.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito"))]
        + ([bank(False, t("9 Dec", "9 dic"), "ADDEBITO SDD", -25.00, ASIDE(), reason=sdd)] if sdd else []) + [
        bank(True, t("8 Dec", "8 dic"), "FARMACIA CENTRALE", -12.00, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
        bank(True, t("7 Dec", "7 dic"), "ATM MILANO", -39.00, TO_RECORD(), pair_hand=True, filed=t("Transport", "Trasporti")),
        bank(False, t("1 Dec", "1° dic"), "AFFITTO DICEMBRE", -650.00, DUP(), kind="dup")])


D_STRIP = lambda pairs=0: t(f"4 ticked{' · 1 pair waiting for you' if pairs else ''} · 1 set aside · 1 recorded already",
                            f"4 spuntate{' · 1 abbinamento in attesa' if pairs else ''} · 1 esclusa · 1 già registrata")
S_ASIDE = lambda: t("Set aside", "Escluse")


def d_summary(aside=500.00, paired=True, goals=False):
    s = [(S_TICKED(), "4"), (S_OUT(), eur(151.00))]
    if goals:
        s.append((t("Of it, moved into goals", "Di cui spostati negli obiettivi"), eur(100.00)))
    s.append((S_IN(), eur(40.00)))
    if aside:
        s.append((S_ASIDE(), eur(aside)))
    s += ([(t("Paired", "Abbinate"), "1")] if paired else [(S_PAIRS(), "1")]) + [(S_DONE(), "1")]
    return s


def account_ask():
    """R151: a CSV with balances and no account number asks once which bank account it is."""
    opts = (opt(t("Current account", "Conto corrente"), t("Last statement to 30 Nov, €2,400.00", "Ultimo estratto al 30 nov, €2.400,00"), purpose="account/pick")
            + opt(t("Joint account", "Conto cointestato"), t("Last statement to 31 Oct, €310.00", "Ultimo estratto al 31 ott, €310,00"), purpose="account/pick"))
    return (f'<div class="ask" data-ctx="ask"><div class="strong">{t("Which bank account is this?", "Di quale conto bancario è?")}</div>'
            f'<div class="small">{t("The file gives balances but no account number. Files with the same columns will be matched to your answer.", "Il file dà i saldi ma nessun numero di conto. I file con le stesse colonne verranno abbinati alla tua risposta.")}</div>'
            f'<div style="margin-top:8px">{opts}</div>'
            f'<div class="acts"><button class="secondary" data-purpose="account/new">{t("New bank account", "Nuovo conto bancario")}</button></div></div>')


def statement_account():
    """R151: the question sits above the rows; Record stays on, and unanswered nothing is compared or kept."""
    return statement_screen(account_ask() + d_rows(), D_STRIP(), record(4, 151.00, 40.00, 500.00, purpose="import/confirm-aside"),
                            d_summary(), line=D_LINE())


def statement_account_new():
    body = (f'<div class="row"><div class="small">{t("Name", "Nome")}</div><div class="field" data-drawn><span>{t("Household account", "Conto di casa")}</span></div></div>'
            f'<div class="row small">{t("Shown only in Tesoriere. Its closing balance is kept to check the next statement.", "Si vede solo in Tesoriere. Il saldo finale viene conservato per controllare il prossimo estratto.")}</div>')
    act = f'<button class="primary cut" data-drawn data-purpose="account/save">{t("Use this name", "Usa questo nome")}</button>'
    return task(t("New bank account", "Nuovo conto bancario"), D_FILE, body, act, rail="this", close="close/account")


def acct_line(name):
    """R151: the bank account the statement is of, with Change; shown whenever it has one."""
    return (f'<div class="row rule-b line2" style="align-items:center"><span class="small">{t("Bank account", "Conto bancario")}: '
            f'<span class="strong">{name}</span></span>'
            f'<button class="quiet" data-purpose="account/change">{t("Change", "Cambia")}</button></div>')


def between_note(higher=False):
    """R150: a difference from the previous statement is a note that can be dismissed; Record stays on. [higher]: the
    statement starts higher than the last one ended, which money that came in between may explain."""
    text = (t("The last statement of Current account ended on 30 Nov at €2,400.00; this one starts from €2,410.00, €10.00 more. Money that came in between the two statements may explain it.",
              "L’ultimo estratto di Conto corrente finiva il 30 nov a €2.400,00; questo parte da €2.410,00, €10,00 in più. Il denaro entrato tra i due estratti può spiegarlo.")
            if higher else
            t("The last statement of Current account ended on 30 Nov at €2,400.00; this one starts from €2,390.00, €10.00 less. Payments you logged by hand may explain it.",
              "L’ultimo estratto di Conto corrente finiva il 30 nov a €2.400,00; questo parte da €2.390,00, €10,00 in meno. I pagamenti inseriti a mano possono spiegarlo."))
    note = (f'<div class="note-l" data-ctx="note" style="margin-top:8px"><div class="small">{text}</div>'
            f'<div class="acts"><button class="quiet" data-purpose="note/dismiss">{t("Dismiss", "Ignora")}</button></div></div>')
    return acct_line(t("Current account", "Conto corrente")) + note


def statement_between():
    return statement_screen(between_note() + d_rows(), D_STRIP(), record(4, 151.00, 40.00, 500.00, purpose="import/confirm-aside"),
                            d_summary(), line=D_LINE())


def statement_set_aside():
    """R154: GIROCONTO left unticked with no reason keeps Record off, and the note above it says so."""
    return statement_screen(d_rows(giro="open"), t("4 ticked · 1 left unticked · 1 recorded already", "4 spuntate · 1 non spuntata · 1 già registrata"),
                            record(4, 151.00, 40.00, on=False, purpose="import/confirm-reason"),
                            d_summary(aside=0), note=t("1 row left unticked needs a reason before this can be recorded.", "1 riga non spuntata ha bisogno di un motivo prima di registrare."),
                            line=D_LINE())


def set_aside_reason():
    body = (f'<div class="row rule-b small">{t("A row set aside moves no money. Its reason is kept, and the row comes back set aside on a later statement.", "Una riga esclusa non sposta denaro. Il motivo viene conservato, e la riga torna esclusa in un estratto successivo.")}</div>'
            + "".join(opt(a, b, purpose="pick/why") for a, b in REASONS()))
    return task(t("Why is it left out?", "Perché resta fuori?"), t("GIROCONTO · 11 Dec · −€500.00", "GIROCONTO · 11 dic · −€500,00"), body, close="close/reason")


def set_aside_note():
    """R154: Other needs a note before the row can be set aside."""
    body = (opt(REASONS()[3][0], REASONS()[3][1], on=True, purpose="pick/why")
            + f'<div class="row"><div class="small">{t("Note", "Nota")}</div><div class="field" data-drawn><span>{t("Loan to my brother", "Prestito a mio fratello")}</span></div></div>')
    act = f'<button class="primary cut" data-drawn data-purpose="aside/save">{t("Set aside €500.00", "Escludi €500,00")}</button>'
    return task(t("Why is it left out?", "Perché resta fuori?"), t("GIROCONTO · 11 Dec · −€500.00", "GIROCONTO · 11 dic · −€500,00"), body, act, close="close/reason")


def statement_set_aside_before():
    """R154, R26: a later, overlapping export; the row set aside arrives set aside, its reason kept, unticked."""
    rows = "".join([
        bank(False, t("12 Dec", "12 dic"), "BAR CENTRALE", -1.20, DUP(), kind="dup"),
        bank(False, t("11 Dec", "11 dic"), "GIROCONTO", -500.00, t("Set aside before: tick to record it", "Esclusa in precedenza: spunta per registrarla"), reason=REASONS()[0][0]),
        bank(False, t("9 Dec", "9 dic"), "BONIFICO DA M. ROSSI", 40.00, DUP(), kind="dup"),
        bank(False, t("7 Dec", "7 dic"), "ATM MILANO", -39.00, DUP(), kind="dup")])
    conf = f'<button class="primary off" aria-disabled="true" data-purpose="import/confirm">{t("Nothing to record", "Niente da registrare")}</button>'
    return statement_screen(rows, t("1 set aside before · 3 recorded already", "1 esclusa in precedenza · 3 già registrate"), conf,
                            [(t("Set aside before", "Escluse in precedenza"), "1"), (S_DONE(), "3")],
                            line=t("conto-settimana.csv · 7–13 December · 4 rows", "conto-settimana.csv · 7–13 dicembre · 4 righe"))


def statement_goal():
    """R107: PRELIEVO moved into the Cash goal, as cash to spend later; every row settled, Record names all three."""
    return statement_screen(d_rows(), D_STRIP(), record(4, 151.00, 40.00, 500.00, purpose="import/confirm-aside"),
                            d_summary(goals=True), line=D_LINE())


def pick_target():
    """The row's picker: categories first, then the Goals it can be moved into instead (R107, R54)."""
    goals = (f'<div class="sec">{t("Or move it into a goal, to spend later", "Oppure spostalo in un obiettivo, da spendere poi")}</div>'
             + opt(t("Cash", "Contanti"), t("€20.00 held · counts in no spending now", "€20,00 messi da parte · non contano nella spesa ora"), on=True, purpose="pick/goal")
             + opt(t("Holiday", "Vacanze"), t("€400.00 held", "€400,00 messi da parte"), purpose="pick/goal"))
    return task(t("File under", "Archivia in"), t("PRELIEVO BANCOMAT · 10 Dec · −€100.00", "PRELIEVO BANCOMAT · 10 dic · −€100,00"),
                cat_options() + goals, rail="this", close="close/task")


def statement_pair_logged():
    """R153: a payment logged by hand suggested as its bank row's pair, as a receipt's payment is (R118)."""
    return statement_screen(d_rows(bar="pair"), D_STRIP(pairs=1), record(4, 151.00, 40.00, 500.00, purpose="import/confirm-aside"),
                            d_summary(paired=False), line=D_LINE())


def pair_by_hand_logged():
    """R40, R153: Pair by hand lists receipts and payments logged by hand, those near the row's day first."""
    head = f'<div class="row rule-b small">{t("Those near this row’s day come first; any of them can be picked.", "Prima quelli vicini al giorno della riga; se ne può scegliere uno qualsiasi.")}</div>'
    logged = [("Farmacia Centrale", t("6 Dec · Health", "6 dic · Salute"), -11.50, True), ("Edicola Duomo", t("5 Dec · Household", "5 dic · Casa"), -4.00, False)]
    rec = [("Farmacia Centrale", t("2 Dec · recorded", "2 dic · registrato"), -12.40, False)]
    body = (head + f'<div class="sec">{t("Logged by you", "Inseriti da te")}</div>' + "".join(opt(p, d, on=on, purpose="pair/pick", end=eur(v, True)) for p, d, v, on in logged)
            + f'<div class="sec">{t("Receipts", "Scontrini")}</div>' + "".join(opt(p, d, on=on, purpose="pair/pick", end=eur(v, True)) for p, d, v, on in rec))
    act = f'<button class="primary cut" data-drawn data-purpose="pair/confirm">{t("Pair with Farmacia Centrale, 6 Dec", "Abbina a Farmacia Centrale, 6 dic")}</button>'
    return task(t("Pair by hand", "Abbina a mano"), t("FARMACIA CENTRALE · 8 Dec · −€12.00", "FARMACIA CENTRALE · 8 dic · −€12,00"), body, act)


def n_rows(state="break", tim=None):
    """The November statement, newest first. [state]: "break" (the box under ATM MILANO), "added" (the missing row
    added by hand, R152) or "aside" (the difference set aside as File incomplete, R154). [tim]: when given, TIM S.P.A.
    set aside with that reason, a plain row with no recurring expense behind it (R154)."""
    box = ""
    if state == "break":
        box = (f'<div class="diff" data-ctx="diff"><div class="strong">{t("The balances break here", "Qui i saldi non tornano")}</div>'
               f'<div class="small">{t("After this row the file says €931.80; its rows make €941.80. €10.00 went out that the file does not list.", "Dopo questa riga il file dice €931,80; le sue righe fanno €941,80. Sono usciti €10,00 che il file non elenca.")}</div>'
               f'<div class="acts" style="display:flex;gap:8px;flex-wrap:wrap;margin-top:8px"><button class="secondary" data-purpose="break/add">{t("Add the missing row", "Aggiungi la riga mancante")}</button>'
               f'<button class="quiet" data-purpose="break/aside">{t("Set aside as file incomplete", "Escludi come file incompleto")}</button></div></div>')
    elif state == "aside":
        box = (f'<div class="note-l" data-ctx="note" style="margin-left:48px"><div class="small">'
               f'{t("€10.00 missing here, set aside as file incomplete: Export cut short", "€10,00 mancanti qui, esclusi come file incompleto: Esportazione troncata")}</div>'
               f'<div class="acts"><button class="quiet" data-purpose="remove/aside">{t("Remove", "Rimuovi")}</button></div></div>')
    tim_row = (bank(False, t("27 Nov", "27 nov"), "TIM S.P.A.", -29.90, ASIDE(), reason=tim) if tim else
               bank(False, t("27 Nov", "27 nov"), "TIM S.P.A.", -29.90, t("Recurring expense, paid already: tick only to record it again", "Spesa ricorrente, già pagata: spunta solo per registrarla di nuovo")))
    rows = [tim_row, bank(True, t("18 Nov", "18 nov"), "BONIFICO DA M. ROSSI", 60.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito"))]
    if state == "added":
        # its category a live field, and Remove, which takes it out and brings the break back
        rows.append(bank(True, t("6 Nov", "6 nov"), "Parcheggio Duomo", -10.00, t("Added by hand · to record", "Aggiunta a mano · da registrare"),
                         filed=t("Transport", "Trasporti"), remove=True))
    rows += [bank(True, t("6 Nov", "6 nov"), "ATM MILANO", -3.50, TO_RECORD(), box, pair_hand=True, filed=t("Transport", "Trasporti")),
             bank(True, t("4 Nov", "4 nov"), "FARMACIA CENTRALE", -42.30, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
             bank(True, t("3 Nov", "3 nov"), "COOP VIA ROMA 0412", -12.40, TO_RECORD(), pair_hand=True, filed=t("Groceries", "Spesa"))]
    return "".join(rows)


N_STRIP = lambda n=4: t(f"{n} ticked · 1 recorded already", f"{n} spuntate · 1 già registrata")
N_BREAK_NOTE = lambda: t("The balances break at ATM MILANO by €10.00: add the missing row or set it aside first.",
                         "Ad ATM MILANO i saldi non tornano per €10,00: aggiungi la riga mancante o escludila prima.")


def statement_balance_break():
    """R150: the first row where the balances break, with R152's and R154's ways to account for it; Record off."""
    return statement_screen(n_rows(), N_STRIP(), record(4, 58.20, 60.00, on=False, purpose="import/confirm-break"),
                            [(S_TICKED(), "4"), (S_OUT(), eur(58.20)), (S_IN(), eur(60.00)), (t("Difference in the file", "Differenza nel file"), eur(10.00)), (S_DONE(), "1")],
                            note=N_BREAK_NOTE(), line=N_LINE())


def missing_row():
    """R152: a row the file lacks, at the place of the break; marked as added by hand, with no bank keys. Its amount
    prefilled with the whole difference, under the switch set to money out."""
    return add_row_form(-10.00, "Parcheggio Duomo", ("Transport", "Trasporti"), K_MISSING(10.00))


def statement_missing_added():
    """R152: with the row added the file adds up, and Record names it with the others."""
    return statement_screen(n_rows("added"), N_STRIP(5), record(5, 68.20, 60.00),
                            [(S_TICKED(), "5"), (S_OUT(), eur(68.20)), (S_IN(), eur(60.00)), (t("Added by hand", "Aggiunte a mano"), "1"), (S_DONE(), "1")],
                            line=N_LINE())


def statement_close_typed():
    """R16: closing a statement that holds typed work warns first, with R33's dialog."""
    phone, pc = statement_missing_added()
    d = stay_dialog(t("Close this statement?", "Chiudere questo estratto?"),
                    t("Your change here will be lost: 1 row added by hand.",
                      "La modifica andrà persa: 1 riga aggiunta a mano."),
                    t("Close and lose the changes", "Chiudi e perdi le modifiche"), "close/discard")
    return phone + d, pc + d


def file_incomplete():
    """R154, R150: the difference set aside as File incomplete, which needs a note."""
    body = (f'<div class="row rule-b small">{t("The €10.00 is kept with this statement as missing from the file. It moves no money.", "I €10,00 restano con questo estratto come mancanti dal file. Non spostano denaro.")}</div>'
            f'<div class="row"><div class="small">{t("Note", "Nota")}</div><div class="field" data-drawn><span>{t("Export cut short", "Esportazione troncata")}</span></div></div>')
    act = f'<button class="primary cut" data-drawn data-purpose="break/aside-save">{t("Set aside €10.00", "Escludi €10,00")}</button>'
    return task(t("File incomplete", "File incompleto"), t("€10.00 missing at ATM MILANO, 6 Nov", "€10,00 mancanti ad ATM MILANO, 6 nov"), body, act, close="close/aside")


def statement_file_incomplete():
    return statement_screen(n_rows("aside"), t("4 ticked · €10.00 set aside · 1 recorded already", "4 spuntate · €10,00 esclusi · 1 già registrata"),
                            record(4, 58.20, 60.00, 10.00, purpose="import/confirm-aside"),
                            [(S_TICKED(), "4"), (S_OUT(), eur(58.20)), (S_IN(), eur(60.00)), (S_ASIDE(), eur(10.00)), (S_DONE(), "1")], line=N_LINE())


def statement_no_balance():
    """R150: a file that gives no balance says so in one line, and nothing is checked."""
    line = f'<div class="row rule-b small">{t("This file gives no balance, so its rows are not checked against one.", "Questo file non dà saldi, quindi le righe non vengono controllate.")}</div>'
    conf = f'<button class="primary cut" data-drawn data-purpose="import/confirm">{t("Record 3 rows: €51.00 out, €40.00 in", "Registra 3 righe: €51,00 escono, €40,00 entrano")}</button>'
    return statement_screen(line + statement_rows(), t("3 ticked · 2 pairs waiting for you · 1 recorded already", "3 spuntate · 2 abbinamenti in attesa · 1 già registrata"),
                            conf, [(S_TICKED(), "3"), (S_OUT(), eur(51.00)), (S_IN(), eur(40.00)), (S_PAIRS(), "2"), (S_DONE(), "1")])


# the owner's answers to Task 17c's open decisions, the recommended choice of each --------------------------------

def missing_payee():
    """B1: the added row's Payee field opens Add payment's payee picker: the text typed, then payees used before."""
    field = (f'<div class="row"><div class="small">{t("Payee", "Beneficiario")}</div><div class="field" data-drawn>'
             f'<span>Parch</span></div></div><div class="sec">{t("Used before", "Già usati")}</div>')
    rows = "".join(opt(n, d, purpose="pick/payee") for n, d in [
        ("Parcheggio Duomo", t("Transport · last on 2 October", "Trasporti · l’ultimo il 2 ottobre")),
        ("Parcheggio Stazione", t("Transport · last on 14 September", "Trasporti · l’ultimo il 14 settembre"))])
    act = f'<button class="primary cut" data-drawn data-purpose="payee/use">{t("Use “Parch”", "Usa “Parch”")}</button>'
    return task(t("Payee", "Beneficiario"), t("Who was paid", "Chi è stato pagato"), field + rows, act, close="close/payee")


def n_rows_in():
    """D: the November statement breaking at ATM MILANO the other way: the file says €10.00 more than its rows."""
    box = (f'<div class="diff" data-ctx="diff"><div class="strong">{t("The balances break here", "Qui i saldi non tornano")}</div>'
           f'<div class="small">{t("After this row the file says €951.80; its rows make €941.80. €10.00 came in that the file does not list.", "Dopo questa riga il file dice €951,80; le sue righe fanno €941,80. Sono entrati €10,00 che il file non elenca.")}</div>'
           f'<div class="acts" style="display:flex;gap:8px;flex-wrap:wrap;margin-top:8px"><button class="secondary" data-purpose="break/add">{t("Add the missing row", "Aggiungi la riga mancante")}</button>'
           f'<button class="quiet" data-purpose="break/aside">{t("Set aside as file incomplete", "Escludi come file incompleto")}</button></div></div>')
    return "".join([bank(False, t("27 Nov", "27 nov"), "TIM S.P.A.", -29.90, t("Recurring expense, paid already: tick only to record it again", "Spesa ricorrente, già pagata: spunta solo per registrarla di nuovo")),
                    bank(True, t("18 Nov", "18 nov"), "BONIFICO DA M. ROSSI", 60.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito")),
                    bank(True, t("6 Nov", "6 nov"), "ATM MILANO", -3.50, TO_RECORD(), box, pair_hand=True, filed=t("Transport", "Trasporti")),
                    bank(True, t("4 Nov", "4 nov"), "FARMACIA CENTRALE", -42.30, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
                    bank(True, t("3 Nov", "3 nov"), "COOP VIA ROMA 0412", -12.40, TO_RECORD(), pair_hand=True, filed=t("Groceries", "Spesa"))])


def statement_break_in():
    """D: the break line for money in; the note under Record is the approved one, which names no direction."""
    return statement_screen(n_rows_in(), N_STRIP(), record(4, 58.20, 60.00, on=False, purpose="import/confirm-break"),
                            [(S_TICKED(), "4"), (S_OUT(), eur(58.20)), (S_IN(), eur(60.00)), (t("Difference in the file", "Differenza nel file"), eur(10.00)), (S_DONE(), "1")],
                            note=N_BREAK_NOTE(), line=N_LINE())


def missing_row_in():
    """D1: the add-row form for money in has no File under: the row goes to Savings, as every money-in row does; the
    switch set to money in, the direction of the break."""
    return add_row_form(10.00, "Rimborso cena", None, K_MISSING(10.00))


def statement_account_shown():
    """E1: balances agree with the last statement, so no note; the bank account line stays, with Change."""
    return statement_screen(acct_line(t("Current account", "Conto corrente")) + d_rows(), D_STRIP(), D_REC(), d_summary(), line=D_LINE())


F_LINE = lambda: t("conto-dicembre.csv · 1–12 December · 9 rows", "conto-dicembre.csv · 1°–12 dicembre · 9 righe")


def f_rows():
    """F1: every count at 2: two rows added by hand, two left unticked, two set aside here, two set aside before."""
    added = t("Added by hand · to record", "Aggiunta a mano · da registrare")
    before = t("Set aside before: tick to record it", "Esclusa in precedenza: spunta per registrarla")
    return "".join([
        bank(True, t("12 Dec", "12 dic"), "Parcheggio Duomo", -10.00, added, filed=t("Transport", "Trasporti"), remove=True),
        bank(True, t("12 Dec", "12 dic"), "Edicola Duomo", -4.00, added, filed=t("Household", "Casa"), remove=True),
        bank(False, t("11 Dec", "11 dic"), "GIROCONTO", -500.00, t("Left unticked", "Non spuntata"), reason=""),
        bank(False, t("11 Dec", "11 dic"), "BONIFICO A L. BIANCHI", -80.00, t("Left unticked", "Non spuntata"), reason=""),
        bank(False, t("10 Dec", "10 dic"), "GIROCONTO RISPARMIO", -200.00, ASIDE(), reason=REASONS()[0][0]),
        bank(False, t("9 Dec", "9 dic"), "ADDEBITO SDD", -25.00, ASIDE(), reason=REASONS()[2][0]),
        bank(True, t("8 Dec", "8 dic"), "FARMACIA CENTRALE", -12.00, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
        bank(False, t("5 Dec", "5 dic"), "GIROCONTO", -300.00, before, reason=REASONS()[0][0]),
        bank(False, t("3 Dec", "3 dic"), "GIROCONTO", -300.00, before, reason=REASONS()[0][0]),
        bank(False, t("1 Dec", "1° dic"), "AFFITTO DICEMBRE", -650.00, DUP(), kind="dup")])


F_STRIP = lambda: t("3 ticked · 2 left unticked · 2 set aside · 2 set aside before · 1 recorded already",
                    "3 spuntate · 2 non spuntate · 2 escluse · 2 escluse in precedenza · 1 già registrata")
F_SUMMARY = lambda: [(S_TICKED(), "3"), (S_OUT(), eur(26.00)), (S_ASIDE(), eur(225.00)), (t("Set aside before", "Escluse in precedenza"), "2"),
                     (t("Added by hand", "Aggiunte a mano"), "2"), (S_DONE(), "1")]


def statement_plurals():
    """F1: the count forms for 2 in the strip, the note above Record and the summary."""
    # its own purpose: the Italian label fits one line, so it is shorter than the off Record of `statement-set-aside`
    return statement_screen(f_rows(), F_STRIP(), record(3, 26.00, aside=225.00, on=False, purpose="import/confirm-reason-two"), F_SUMMARY(),
                            note=t("2 rows left unticked need a reason before this can be recorded.", "2 righe non spuntate hanno bisogno di un motivo prima di registrare."),
                            line=F_LINE())


def close_warning(screen, body):
    """R16: Close over a statement holding typed work warns first, with R33's dialog naming [body]."""
    phone, pc = screen()
    d = stay_dialog(t("Close this statement?", "Chiudere questo estratto?"), body,
                    t("Close and lose the changes", "Chiudi e perdi le modifiche"), "close/discard")
    return phone + d, pc + d


def statement_plurals_close():
    """F1: the close warning's count form for 2 rows added by hand."""
    return close_warning(statement_plurals, t("Your changes here will be lost: 2 rows added by hand.", "Le modifiche andranno perse: 2 righe aggiunte a mano."))


def statement_between_higher():
    """G1: the statement starts higher than the last one ended: the difference named as "more", and a closing
    sentence of its own, as payments logged by hand cannot explain money that came in."""
    return statement_screen(between_note(higher=True) + d_rows(), D_STRIP(), D_REC(), d_summary(), line=D_LINE())


def statement_set_aside_other():
    """H1: GIROCONTO set aside as Other, its field naming the reason and the note as typed."""
    return statement_screen(d_rows(giro="other"), D_STRIP(), D_REC(), d_summary(), line=D_LINE())


def statement_close_note():
    """I1: closing with a typed note (Other's) warns first, in the approved pattern."""
    return close_warning(statement_set_aside_other, t("Your change here will be lost: 1 row set aside with a note.", "La modifica andrà persa: 1 riga esclusa con una nota."))


def statement_close_account():
    """I1: closing after naming a new bank account warns first, as R33 names categories added."""
    return close_warning(lambda: statement_screen(acct_line(t("Household account", "Conto di casa")) + d_rows(), D_STRIP(), D_REC(), d_summary(), line=D_LINE()),
                         t("Your change here will be lost: Household account added as a bank account.", "La modifica andrà persa: conto bancario aggiunto: Conto di casa."))


def statement_close_incomplete():
    """I1: closing with the difference set aside as file incomplete warns first, naming the money."""
    return close_warning(statement_file_incomplete, t("Your change here will be lost: €10.00 set aside as file incomplete.",
                                                      "La modifica andrà persa: €10,00 esclusi come file incompleto."))


def statement_close_notes():
    """I1: the close warning's count form for 2 rows set aside with a note, over the December statement with GIROCONTO
    and ADDEBITO SDD each set aside as Other with its note."""
    other = (t("Other: Loan to my brother", "Altro: Prestito a mio fratello"), t("Other: Shared dinner", "Altro: Cena condivisa"))
    return close_warning(lambda: statement_screen(d_rows(giro="other", sdd=other[1]),
                                                  t("4 ticked · 2 set aside · 1 recorded already", "4 spuntate · 2 escluse · 1 già registrata"),
                                                  record(4, 151.00, 40.00, 525.00, purpose="import/confirm-aside"), d_summary(aside=525.00), line=D_LINE(8)),
                         t("Your changes here will be lost: 2 rows set aside with a note.", "Le modifiche andranno perse: 2 righe escluse con una nota."))


def statement_close_joined():
    """I1: what Close would lose joined into one list, as R33's, over the November statement with its missing row added
    by hand and TIM S.P.A. set aside as Other with a note."""
    rows = n_rows("added", tim=t("Other: Loan to my brother", "Altro: Prestito a mio fratello"))
    return close_warning(lambda: statement_screen(rows, t("5 ticked · 1 set aside", "5 spuntate · 1 esclusa"),
                                                  record(5, 68.20, 60.00, 29.90, purpose="import/confirm-aside"),
                                                  [(S_TICKED(), "5"), (S_OUT(), eur(68.20)), (S_IN(), eur(60.00)), (S_ASIDE(), eur(29.90)),
                                                   (t("Added by hand", "Aggiunte a mano"), "1")], line=N_LINE()),
                         t("Your changes here will be lost: 1 row added by hand, 1 row set aside with a note.",
                           "Le modifiche andranno perse: 1 riga aggiunta a mano, 1 riga esclusa con una nota."))


def statement_close_joined_account():
    """I1: the joined list with a new bank account, over statement-rest-aside with its bank account line: in English the
    account comes second to last, in Italian last, so its "conto bancario aggiunto: <nome>" ends the sentence."""
    return close_warning(lambda: statement_rest_aside(acct_line(t("Household account", "Conto di casa"))),
                         t("Your changes here will be lost: 1 row added by hand, Household account added as a bank account, €4.00 set aside as file incomplete.",
                           "Le modifiche andranno perse: 1 riga aggiunta a mano, €4,00 esclusi come file incompleto, conto bancario aggiunto: Conto di casa."))


D_REC = lambda: record(4, 151.00, 40.00, 500.00, purpose="import/confirm-aside")
N_REC = lambda: record(4, 58.20, 60.00, on=False, purpose="import/confirm-break")
N_BESIDE = lambda rows_fn: (lambda p: statement_beside(rows_fn(), N_REC(), N_LINE())(p))


# several rows at one balance break (K1, L1, M1, N1, O2) ----------------------------------------------------------
# The amount is a field, prefilled with what is left of the break, with a line under it (K1); a Money out | Money in
# switch above it, set to the direction of what is left (O2); the box says what is left once a row is added (L1) and
# offers Add another row (M1); an amount past the break is allowed, its excess left to add the other way (N1).

WHERE = lambda: t("Where the balances break, at ATM MILANO, 6 Nov", "Dove i saldi non tornano, ad ATM MILANO, 6 nov")
ADDED = lambda: t("Added by hand · to record", "Aggiunta a mano · da registrare")
BREAK_NOTE = lambda v: t(f"The balances break at ATM MILANO by {eur(v)}: add the missing row or set it aside first.",
                         f"Ad ATM MILANO i saldi non tornano per {eur(v)}: aggiungi la riga mancante o escludila prima.")
LEFT = lambda: t("Left to add", "Da aggiungere")
PARCHEGGIO = ("Parcheggio Duomo", -6.00, ("Transport", "Trasporti"))
EDICOLA = ("Edicola Duomo", -4.00, ("Household", "Casa"))
OTTICA = ("Ottica Brera", -50.00, ("Health", "Salute"))
RIMBORSO = ("Rimborso cena", 40.00, None)

# K1: the line under the amount, from what is left (missing here) and what the amount leaves
K_MISSING = lambda v: t(f"{eur(v)} missing here", f"{eur(v)} mancanti qui")
K_LEFT = lambda v, rest: t(f"{eur(v)} missing here · {eur(rest)} left to add", f"{eur(v)} mancanti qui · {eur(rest)} da aggiungere")
K_OVER = lambda v, more: t(f"{eur(v)} missing here · {eur(more)} more: add the money in next",
                           f"{eur(v)} mancanti qui · {eur(more)} in più: aggiungi poi l’entrata")
# L1: the box's line once a row is added, while part is left or the rows went past the break; M1: its button
L_LEFT = lambda added, rest: t(f"{eur(added)} added by hand · {eur(rest)} left to add", f"{eur(added)} aggiunti a mano · {eur(rest)} da aggiungere")
L_OVER = lambda added, more: t(f"{eur(added)} added by hand · {eur(more)} more than is missing: add the money that came in",
                               f"{eur(added)} aggiunti a mano · {eur(more)} in più di quanto manca: aggiungi il denaro entrato")
ANOTHER = lambda: t("Add another row", "Aggiungi un’altra riga")
# past a break of money in, the money out comes next
K_OVER_OUT = lambda v, more: t(f"{eur(v)} missing here · {eur(more)} more: add the money out next",
                               f"{eur(v)} mancanti qui · {eur(more)} in più: aggiungi poi l’uscita")
L_OVER_OUT = lambda added, more: t(f"{eur(added)} added by hand · {eur(more)} more than is missing: add the money that went out",
                                   f"{eur(added)} aggiunti a mano · {eur(more)} in più di quanto manca: aggiungi il denaro uscito")


def break_box(line, add_label):
    """The break's box, as approved, with its line and its add button given."""
    return (f'<div class="diff" data-ctx="diff"><div class="strong">{t("The balances break here", "Qui i saldi non tornano")}</div>'
            f'<div class="small">{line}</div>'
            f'<div class="acts" style="display:flex;gap:8px;flex-wrap:wrap;margin-top:8px"><button class="secondary" data-purpose="break/add">{add_label}</button>'
            f'<button class="quiet" data-purpose="break/aside">{t("Set aside as file incomplete", "Escludi come file incompleto")}</button></div></div>')


def n3_rows(added=(), box="", after=""):
    """The November statement, newest first, with [added] rows (payee, amount, (category en, it) or None for money
    in) above ATM MILANO, the newest added on top, each with Remove (C1); [box] under ATM MILANO; [after] a note in
    its place (File incomplete for what is left)."""
    rows = [bank(False, t("27 Nov", "27 nov"), "TIM S.P.A.", -29.90, t("Recurring expense, paid already: tick only to record it again", "Spesa ricorrente, già pagata: spunta solo per registrarla di nuovo")),
            bank(True, t("18 Nov", "18 nov"), "BONIFICO DA M. ROSSI", 60.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito"))]
    for payee, amt, cat in added:
        rows.append(bank(True, t("6 Nov", "6 nov"), payee, amt, ADDED(), filed=t(*cat) if cat else None, remove=True))
    rows += [bank(True, t("6 Nov", "6 nov"), "ATM MILANO", -3.50, TO_RECORD(), box + after, pair_hand=True, filed=t("Transport", "Trasporti")),
             bank(True, t("4 Nov", "4 nov"), "FARMACIA CENTRALE", -42.30, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
             bank(True, t("3 Nov", "3 nov"), "COOP VIA ROMA 0412", -12.40, TO_RECORD(), pair_hand=True, filed=t("Groceries", "Spesa"))]
    return "".join(rows)


def add_row_form(v, payee, cat, line):
    """Add the missing row (R152): the Money out | Money in switch, set to the direction of [v] (O2); the amount as Add
    payment's field, [v] typed or prefilled with what is left, and [line] under it (K1); the day, the payee, the
    category of money out, or for money in the line saying it goes to Savings (D1); the note and Add this row."""
    seg = (f'<div class="row"><span class="seg" role="radiogroup">'
           f'<span class="{"on" if v < 0 else ""}" role="radio" data-purpose="missing/out">{t("Money out", "In uscita")}</span>'
           f'<span class="{"on" if v > 0 else ""}" role="radio" data-purpose="missing/in">{t("Money in", "In entrata")}</span></span></div>')
    amount = (f'<div class="row"><div class="small">{t("Amount", "Importo")}</div>'
              f'<div class="fig" role="button" data-purpose="missing/amount" data-text-scale="fixed" style="border-bottom:2px solid var(--ink);padding-bottom:4px">{eur(v, v > 0)}</div>'
              f'<div class="small" style="margin-top:4px">{line}</div></div>')
    rows = [(t("Day", "Giorno"), t("Friday 6 November", "venerdì 6 novembre"), "missing/date"),
            (t("Payee", "Beneficiario"), payee, "missing/payee")]
    if cat:
        rows.append((t("File under", "Archivia in"), t(*cat), "missing/category"))
    fields = "".join(f'<div class="row"><div class="small">{a}</div><button class="field" data-purpose="{p}"><span>{b}</span><span class="caret">▾</span></button></div>'
                     for a, b, p in rows)
    if not cat:
        fields += f'<div class="row rule-b small">{t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito")}</div>'
    note = f'<div class="row small">{t("Marked as added by hand. When its bank row comes in a later statement, it is offered as its pair.", "Segnata come aggiunta a mano. Quando la sua riga bancaria arriva in un estratto successivo, viene proposta come abbinamento.")}</div>'
    act = f'<button class="primary cut" data-drawn data-purpose="break/save">{t("Add this row", "Aggiungi questa riga")}</button>'
    return task(t("Add the missing row", "Aggiungi la riga mancante"), WHERE(), seg + amount + fields + note, act, close="close/missing")


N3_OPEN = lambda: n3_rows(box=break_box(t("After this row the file says €931.80; its rows make €941.80. €10.00 went out that the file does not list.",
                                          "Dopo questa riga il file dice €931,80; le sue righe fanno €941,80. Sono usciti €10,00 che il file non elenca."),
                                        t("Add the missing row", "Aggiungi la riga mancante")))
PART_ROWS = lambda: n3_rows([PARCHEGGIO], break_box(L_LEFT(6.00, 4.00), ANOTHER()))
OVER_ROWS = lambda: n3_rows([OTTICA], break_box(L_OVER(50.00, 40.00), ANOTHER()))
PART_REC = lambda: record(5, 64.20, 60.00, on=False, purpose="import/confirm-break")
OVER_REC = lambda: record(5, 108.20, 60.00, on=False, purpose="import/confirm-break")
B_OPEN = lambda p: statement_beside(N3_OPEN(), N_REC(), N_LINE())(p)
B_PART = lambda p: statement_beside(PART_ROWS(), PART_REC(), N_LINE())(p)
B_OVER = lambda p: statement_beside(OVER_ROWS(), OVER_REC(), N_LINE())(p)


def statement_part():
    """L1, M1: one -€6.00 row at a -€10.00 break: the box keeps its title, says what is left, and offers Add another
    row and File incomplete; the note above Record names what is still missing; Record off."""
    return statement_screen(PART_ROWS(), N_STRIP(5), PART_REC(),
                            [(S_TICKED(), "5"), (S_OUT(), eur(64.20)), (S_IN(), eur(60.00)), (t("Difference in the file", "Differenza nel file"), eur(10.00)),
                             (t("Added by hand", "Aggiunte a mano"), "1"), (LEFT(), eur(-4.00, True)), (S_DONE(), "1")],
                            note=BREAK_NOTE(4.00), line=N_LINE())


def statement_covered():
    """-€6.00 and -€4.00 cover the break: no box, as statement-missing-added; Record on."""
    return statement_screen(n3_rows([EDICOLA, PARCHEGGIO]), N_STRIP(6), record(6, 68.20, 60.00),
                            [(S_TICKED(), "6"), (S_OUT(), eur(68.20)), (S_IN(), eur(60.00)), (t("Added by hand", "Aggiunte a mano"), "2"), (S_DONE(), "1")],
                            line=N_LINE())


def rest_aside_form():
    """M1: File incomplete for what is left only, the approved panel with €4.00."""
    body = (f'<div class="row rule-b small">{t("The €4.00 is kept with this statement as missing from the file. It moves no money.", "I €4,00 restano con questo estratto come mancanti dal file. Non spostano denaro.")}</div>'
            f'<div class="row"><div class="small">{t("Note", "Nota")}</div><div class="field" data-drawn><span>{t("Export cut short", "Esportazione troncata")}</span></div></div>')
    act = f'<button class="primary cut" data-drawn data-purpose="break/aside-save">{t("Set aside €4.00", "Escludi €4,00")}</button>'
    return task(t("File incomplete", "File incompleto"), t("€4.00 missing at ATM MILANO, 6 Nov", "€4,00 mancanti ad ATM MILANO, 6 nov"), body, act, close="close/aside")


def statement_rest_aside(above=""):
    """-€6.00 added and the €4.00 left set aside as File incomplete: the break is covered, Record on. [above]: a line
    above the rows, the bank account's."""
    after = (f'<div class="note-l" data-ctx="note" style="margin-left:48px"><div class="small">'
             f'{t("€4.00 missing here, set aside as file incomplete: Export cut short", "€4,00 mancanti qui, esclusi come file incompleto: Esportazione troncata")}</div>'
             f'<div class="acts"><button class="quiet" data-purpose="remove/aside">{t("Remove", "Rimuovi")}</button></div></div>')
    return statement_screen(above + n3_rows([PARCHEGGIO], after=after), t("5 ticked · €4.00 set aside · 1 recorded already", "5 spuntate · €4,00 esclusi · 1 già registrata"),
                            record(5, 64.20, 60.00, 4.00, purpose="import/confirm-aside"),
                            [(S_TICKED(), "5"), (S_OUT(), eur(64.20)), (S_IN(), eur(60.00)), (t("Added by hand", "Aggiunte a mano"), "1"), (S_ASIDE(), eur(4.00)), (S_DONE(), "1")],
                            line=N_LINE())


def statement_over():
    """N1: a -€50.00 row at a -€10.00 break: the box says €40.00 more than is missing and asks for the money that came
    in; Record off, its note naming the €40.00."""
    return statement_screen(OVER_ROWS(), N_STRIP(5), OVER_REC(),
                            [(S_TICKED(), "5"), (S_OUT(), eur(108.20)), (S_IN(), eur(60.00)), (t("Difference in the file", "Differenza nel file"), eur(10.00)),
                             (t("Added by hand", "Aggiunte a mano"), "1"), (LEFT(), eur(40.00, True)), (S_DONE(), "1")],
                            note=BREAK_NOTE(40.00), line=N_LINE())


def statement_mixed_covered():
    """N1: -€50.00 out and +€40.00 in cover the break; Record on, naming both."""
    return statement_screen(n3_rows([RIMBORSO, OTTICA]), N_STRIP(6), record(6, 108.20, 100.00),
                            [(S_TICKED(), "6"), (S_OUT(), eur(108.20)), (S_IN(), eur(100.00)), (t("Added by hand", "Aggiunte a mano"), "2"), (S_DONE(), "1")],
                            line=N_LINE())


def over_out_rows():
    """The November statement breaking by €10.00 of money in at ATM MILANO, with +€50.00 added by hand: €40.00 past the
    break, so the money out comes next."""
    rows = [bank(False, t("27 Nov", "27 nov"), "TIM S.P.A.", -29.90, t("Recurring expense, paid already: tick only to record it again", "Spesa ricorrente, già pagata: spunta solo per registrarla di nuovo")),
            bank(True, t("18 Nov", "18 nov"), "BONIFICO DA M. ROSSI", 60.00, t("Money in, to Savings, not income", "Entrata nei Risparmi, non reddito")),
            bank(True, t("6 Nov", "6 nov"), "Rimborso cena", 50.00, ADDED(), remove=True),
            bank(True, t("6 Nov", "6 nov"), "ATM MILANO", -3.50, TO_RECORD(), break_box(L_OVER_OUT(50.00, 40.00), ANOTHER()), pair_hand=True, filed=t("Transport", "Trasporti")),
            bank(True, t("4 Nov", "4 nov"), "FARMACIA CENTRALE", -42.30, TO_RECORD(), pair_hand=True, filed=t("Health", "Salute")),
            bank(True, t("3 Nov", "3 nov"), "COOP VIA ROMA 0412", -12.40, TO_RECORD(), pair_hand=True, filed=t("Groceries", "Spesa"))]
    return "".join(rows)


def statement_over_out():
    """Past a break of money in: +€50.00 at a +€10.00 break asks for the money that went out; Record off."""
    return statement_screen(over_out_rows(), N_STRIP(5), record(5, 58.20, 110.00, on=False, purpose="import/confirm-break"),
                            [(S_TICKED(), "5"), (S_OUT(), eur(58.20)), (S_IN(), eur(110.00)), (t("Difference in the file", "Differenza nel file"), eur(10.00)),
                             (t("Added by hand", "Aggiunte a mano"), "1"), (LEFT(), eur(-40.00, True)), (S_DONE(), "1")],
                            note=BREAK_NOTE(40.00), line=N_LINE())


# the phone list scrolled just enough to show the whole break box, as the owner reviewed these screens
SCROLL_TO_BREAK = {"statement-part", "statement-over", "statement-over-out"}


# sixth set (Task 17b): what the second set left open ----------------------------------------------------------------

def edit_payment(category=None, why=None):
    """Edit on a payment: Add payment's form, filled in. [why], under the [category], says why Save is off."""
    title, line = t("Edit the payment", "Modifica il pagamento"), t("Trattoria Da Gino · 10 December", "Trattoria Da Gino · 10 dicembre")
    rows = [(t("Payee", "Beneficiario"), "Trattoria Da Gino", "entry/payee"), (t("Date", "Data"), t("Thursday 10 December", "giovedì 10 dicembre"), "entry/date"),
            (t("Category", "Categoria"), category or t("Eating out", "Ristoranti"), "entry/category"), (t("From", "Da"), t("Savings", "Risparmi"), "entry/source")]
    note = lambda c: f'<div class="small" data-ctx="save-off" style="margin-top:8px">{why}</div>' if why and c == "entry/category" else ""
    fields = (f'<div class="row"><div class="small">{t("Amount", "Importo")}</div>'
              f'<div class="fig" data-text-scale="fixed" style="border-bottom:2px solid var(--ink);padding-bottom:4px">{eur(42)}</div></div>'
              + "".join(f'<div class="row"><div class="small">{a}</div><button class="field" data-purpose="{c}"><span>{b}</span><span class="caret">▾</span></button>{note(c)}</div>' for a, b, c in rows)
              + f'<div class="row"><button class="secondary" data-purpose="entry/split">{t("Split across categories", "Dividi tra più categorie")}</button></div>')
    off = 'class="primary off" aria-disabled="true"' if why else 'class="primary cut"'
    save = f'<button {off} data-purpose="entry/save">{t("Save payment, €42.00", "Salva pagamento, €42,00")}</button>'
    phone = phone_frame(phone_head(title, line, left=CLOSE("close/entry")), fields, save,
                        strip=f'<div class="small">{t("Eating out this month, with this payment: €58.50 of €50.00", "Ristoranti questo mese, con questo pagamento: €58,50 di €50,00")}</div>')
    top = f'<div class="head" style="gap:16px"><button class="quiet" data-purpose="close/entry">{t("Close", "Chiudi")}</button>{save}</div>'
    pc = (f'{rail("ledger")}<main>{pc_top(title, line, top)}<div class="cols" style="grid-template-columns:minmax(0,1fr) 400px">'
          f'<div class="col list" style="background:var(--surface)">{fields}</div>'
          f'<div class="col" style="background:var(--surface);align-self:start"><div class="sec"><span>{t("Eating out this month", "Ristoranti questo mese")}</span></div>'
          f'<div class="row line2"><span>{t("Spent, with this payment", "Speso, con questo pagamento")}</span>'
          f'<span class="num">{eur(58.50)} <span class="small">{t("of", "di")} {eur(50)}</span></span></div><div class="row">{bar(58.50, 50)}</div></div></div></main>')
    return phone, pc


def edit_payment_split():
    """The amount changed under a split: its parts no longer come to it, and Save waits for them."""
    return edit_payment(t("Eating out and Gifts", "Ristoranti e Regali"),
                        t("The split comes to €50.00, not €42.00. Change its parts to save.", "La somma fa €50,00, non €42,00. Correggi le sue parti per salvare."))


def edit_payment_category_gone():
    """The payment's category went to the Trash since: one has to be picked before Save."""
    return edit_payment(t("Uncategorised", "Senza categoria"), t("Pick a category to save.", "Scegli una categoria per salvare."))


def trash_category_only():
    """The only category there is, in use: nothing can take its place until another is added."""
    note = (f'<div class="row rule-b small">{t("Household is in use and it is your only category. Add another one in Plan first, to take its place.", "Casa è l’unica categoria presente ed è in uso. Prima di poterla eliminare devi almeno aggiungerne un’altra, da Piano.")}</div>')
    act = f'<button class="primary off" aria-disabled="true" data-purpose="trash/confirm">{t("Move Household to the Trash", "Sposta Casa nel Cestino")}</button>'
    return task(t("Another category", "Un’altra categoria"), t("Before Household goes to the Trash", "Prima di spostare Casa nel Cestino"), note, act, rail="plan")


def only_household(caller):
    """[caller] while Household is the only category there is."""
    def make(panel):
        kept, CATS[:] = CATS[:], [c for c in CATS if c[0] == "Household"]
        try:
            return caller(panel)
        finally:
            CATS[:] = kept
    return make


def edit_recurring_twice():
    """A new expense, twice a month: the two days stand as two fields where Next due stands for the other cadences."""
    name = edit_field(t("Name", "Nome"), t("Cleaning", "Pulizie"), "recurring/name")
    amount = edit_field(t("Amount, each time", "Importo, ogni volta"), eur(20), "recurring/amount")
    every = edit_field(t("Every", "Ogni"), t("Month, on two days you pick", "Mese, in due giorni che scegli"), "recurring/cadence", pick=True)
    days = side_by_side(edit_field(t("First day", "Primo giorno"), t("Day 1", "Giorno 1"), "recurring/day-1", pick=True),
                        edit_field(t("Second day", "Secondo giorno"), t("Day 15", "Giorno 15"), "recurring/day-2", pick=True))
    cat = edit_field(t("Category", "Categoria"), t("Household", "Casa"), "recurring/category", pick=True)
    note = f'<div class="row small">{t("€40.00 a month. Next due 15 December, then 1 January.", "€40,00 al mese. Scade il 15 dicembre, poi il 1° gennaio.")}</div>'
    act = f'<button class="primary cut" data-drawn data-purpose="recurring/save">{t("Save Cleaning", "Salva Pulizie")}</button>'
    return task(t("Recurring expense", "Spesa ricorrente"), t("A cost known in advance", "Un costo noto in anticipo"), name + amount + every + days + cat + note, act, rail="plan")


def pick_due_day():
    days = "".join(f'<span class="day taken">{d}</span>' if d == 1 else f'<span class="{"day on" if d == 15 else "day"}" role="button" data-purpose="pick/day">{d}</span>' for d in range(1, 32))
    body = (f'<div class="row small">{t("Tap a day to pick it. Day 1 is already the first day.", "Tocca un giorno per sceglierlo. Il giorno 1 è già il primo.")}</div>'
            f'<div class="cal">{days}</div>'
            f'<div class="row small">{t("In a month without this day, the last day of the month counts.", "Nei mesi senza questo giorno vale l’ultimo del mese.")}</div>')
    return task(t("Second day", "Secondo giorno"), t("Of every month, for Cleaning", "Di ogni mese, per Pulizie"), body, rail="plan")


def trash_ask(title, body, give, give_purpose, keep, stay):
    """A delete that leaves money to place: give it back, leave it, or do not delete."""
    return (f'<div class="scrim" data-ctx="dialog"><div class="dialog cut" data-drawn role="dialog" aria-modal="true"><h2 class="title">{title}</h2>'
            f'<p style="margin-top:8px">{body}</p><div class="acts"><button class="primary cut" data-drawn data-purpose="{give_purpose}">{give}</button>'
            f'<button class="secondary" data-purpose="trash/keep">{keep}</button>'
            f'<button class="quiet" style="align-self:flex-start;margin-left:-8px" data-purpose="trash/stay">{stay}</button></div></div></div>')


def over(fn, caller, ask):
    def make():
        phone, _ = fn()
        pc = caller(side())
        return phone + ask(), pc + ask()
    return make


GOAL_TRASH = lambda: trash_ask(t("Move Holiday to the Trash?", "Spostare Vacanze nel Cestino?"),
                               t("It holds €400.00. Return it to Savings, or it goes to the Trash with the goal and no longer counts. The Trash keeps it for 30 days.",
                                 "Contiene €400,00. Riportali nei Risparmi, altrimenti vanno nel Cestino con l’obiettivo e non contano più. Il Cestino lo tiene per 30 giorni."),
                               t("Move it, return €400.00", "Sposta e riporta €400,00"), "trash/return",
                               t("Move it with its €400.00", "Sposta con i suoi €400,00"), t("Keep Holiday", "Tieni Vacanze"))
RECURRING_TRASH = lambda: trash_ask(t("Move Car insurance to the Trash?", "Spostare Assicurazione auto nel Cestino?"),
                                    t("€346.50 is set aside for 3 March. Returned to Savings, it counts as −€346.50 in Transport for December. Otherwise it stays counted as spent. The Trash keeps the expense for 30 days.",
                                      "Per il 3 marzo sono stati messi da parte €346,50. Se li riporti nei Risparmi, contano come −€346,50 in Trasporti a dicembre. Altrimenti restano contati come spesi. Il Cestino tiene la spesa per 30 giorni."),
                                    t("Move it, return €346.50", "Sposta e riporta €346,50"), "trash/return",
                                    t("Move it, leave €346.50 as spent", "Sposta e lascia €346,50 come spesi"), t("Keep Car insurance", "Tieni Assicurazione auto"))


def trash_category():
    """A category that recurring expenses file under: they need another one before it goes (R123). A tap picks, the button moves."""
    note = (f'<div class="row rule-b small">{t("Car insurance, €38.50 a month, goes into the category you pick from now on. What was already spent stays in Transport. The Trash keeps Transport for 30 days.", "Assicurazione auto, €38,50 al mese, va da ora in poi nella categoria che scegli. Quanto hai già speso resta in Trasporti. Il Cestino tiene Trasporti per 30 giorni.")}</div>')
    opts = "".join(opt(t(en, it), f'{eur(s)} {t("of", "di")} {eur(p)} {t("in December", "a dicembre")}', on=en == "Household", purpose="trash/replace") for en, it, s, p in CATS if en != "Transport")
    act = f'<button class="primary cut" data-drawn data-purpose="trash/confirm">{t("Move Transport to the Trash", "Sposta Trasporti nel Cestino")}</button>'
    return task(t("Another category", "Un’altra categoria"), t("For Car insurance, before Transport goes to the Trash", "Per Assicurazione auto, prima di spostare Trasporti nel Cestino"), note + opts, act, rail="plan")


def set_savings_failed():
    """The write did not land: the line stands beside the button just pressed, as on Add payment."""
    set_savings()
    was = dict(LAST)
    phone, _ = task(was["title"], was["line"], was["body"], was["action"], strip=f'<div class="small" data-ctx="save-failed">{SAVE_FAILED()}</div>')
    LAST["action"] = f'<div class="small" data-ctx="save-failed" style="margin-bottom:12px">{SAVE_FAILED()}</div>' + was["action"]
    return phone, None


def pc_this_month_unset(panel):
    """This month beside the form that gives Savings its first figure: the card has none yet."""
    unset = (f'<section class="panel cut row" data-drawn data-ctx="savings" style="padding:16px"><div class="small">{t("Savings", "Risparmi")}</div>'
             f'<div class="title">{t("Not set yet", "Non ancora impostati")}</div></section>')
    return pc_this_month(panel).replace(savings_panel(), unset, 1)


def change_savings():
    body = (f'<div class="row"><div class="small">{t("Savings", "Risparmi")}</div>'
            f'<div class="fig" data-text-scale="fixed" style="border-bottom:2px solid var(--ink);padding-bottom:4px">{eur(5000)}</div></div>'
            f'<div class="row small">{t("The money you have, not set aside in a goal. Adds a correction of +€180.00 to the ledger.", "I soldi che hai e che non hai messo da parte in un obiettivo. Aggiunge al registro una correzione di +€180,00.")}</div>')
    act = f'<button class="primary cut" data-drawn data-purpose="savings/save">{t("Set Savings, €5,000.00", "Imposta i Risparmi, €5.000,00")}</button>'
    return task(t("Savings", "Risparmi"), t("Now €4,820.00", "Ora €4.820,00"), body, act)


def this_month_change():
    """The way to change Savings once set: one quiet button on its panel."""
    b = f'<div style="margin-top:4px;margin-left:-8px"><button class="quiet" data-purpose="savings/change">{t("Change Savings", "Modifica i Risparmi")}</button></div></section>'
    phone, pc = this_month()
    return phone.replace("</section>", b, 1), pc.replace("</section>", b, 1)


def detail_source(line_en, line_it, card, parts, value_en, value_it):
    """A payment's detail with its bank row worded for one that came from a receipt or a statement."""
    body = (card + f'<div class="sec"><span>{t("Parts", "Parti")}</span></div>'
            + "".join(f'<div class="row rule-b line2"><span>{a}</span><span class="num">{eur(v)}</span></div>' for a, v in parts)
            + "".join(f'<div class="row rule-b"><div class="small">{a}</div><div>{b}</div></div>' for a, b in [
                (t("From", "Da"), t("Savings", "Risparmi")), (t("Bank row", "Riga bancaria"), t(value_en, value_it))])
            + f'<div class="row" style="display:flex;gap:8px"><button class="secondary" data-purpose="entry/split">{t("Split", "Dividi")}</button>'
            f'<button class="secondary" data-purpose="entry/edit">{t("Edit", "Modifica")}</button></div>' + TRASH_ROW())
    return task(t("Payment", "Pagamento"), t(line_en, line_it), body, rail="ledger")


def money_card(when, who, amount):
    return (f'<section class="panel cut row" data-drawn data-ctx="payment" style="padding:16px"><div class="small">{when}</div>'
            f'<div class="title">{who}</div><div class="fig" data-text-scale="fixed">{eur(amount)}</div></section>')


detail_bank = lambda: detail_source("Esselunga · 9 December", "Esselunga · 9 dicembre",
                                    money_card(t("Wednesday 9 December · from Savings", "mercoledì 9 dicembre · dai Risparmi"), "Esselunga", 38.20),
                                    [(t("Groceries", "Spesa"), 38.20)], "ESSELUNGA MILANO, 10 Dec", "ESSELUNGA MILANO, 10 dic")
detail_receipt = lambda: detail_source("Coop · Via Roma · 12 December", "Coop · Via Roma · 12 dicembre",
                                       money_card(t("Saturday 12 December · from Savings", "sabato 12 dicembre · dai Risparmi"), "Coop · Via Roma", 48.70),
                                       [(t("Groceries", "Spesa"), 43.35), (t("Household", "Casa"), 5.35)], "not matched yet", "non ancora abbinata")

NOTICES["unreadable"] = ("A data file was damaged", "Un file dei dati era danneggiato",
                         "Tesoriere kept the damaged file and deleted nothing, but its note of which file and when can no longer be read. If your figures are not what you expect, restore your latest backup.",
                         "Tesoriere ha conservato il file danneggiato e non ha cancellato nulla, ma la nota che indicava quale file e in che data non si legge più. Se le cifre non sono quelle che ti aspetti, ripristina il tuo ultimo backup.",
                         "Continue", "Continua", "notice/continue")


def notice_unreadable():
    """Continue, since nothing may be missing; the backup the text names is one tap away."""
    more = f'<div style="margin:16px 0 0 -8px"><button class="quiet" data-purpose="notice/restore-instead">{t("Restore a backup", "Ripristina un backup")}</button></div>'
    return tuple(re.sub('(data-purpose="notice/continue">[^<]*</button></div>)', lambda m: m[1] + more, s) for s in notice("unreadable"))


def on_row(caller, en, it):
    """[caller] with the row whose editor is open on the selected colour."""
    def make(panel):
        s = caller(panel)
        i = s.index(f'<span class="strong">{t(en, it)}</span>')
        j = s.rindex('class="row ', 0, i)
        return s[:j] + 'class="row sel ' + s[j + len('class="row '):]
    return make


# seventh set (Task 17b): what building the editors asked for --------------------------------------------------------

UNSAVED = lambda: dialog(t("Close without saving?", "Chiudere senza salvare?"),
                         t("What you changed here is not saved yet.", "Quello che hai modificato qui non è ancora salvato."),
                         t("Keep editing", "Continua a modificare"), "dialog/stay", t("Close and lose the changes", "Chiudi e perdi le modifiche"), "close/discard")


def month_difference(more):
    """An edit that changes what the month, already counted, takes (R65): the difference is asked, never moved on its own."""
    def make():
        phone, pc = plan()
        body = (t("December is already counted with the old details. With the new ones, Phone takes €3.00 more from Savings, on 18 December.",
                  "Dicembre è già contato con i dati di prima. Con quelli nuovi, Telefono prende €3,00 in più dai Risparmi, il 18 dicembre.") if more else
                t("December is already counted with the old details. With the new ones, Phone takes €3.00 less from Savings, on 18 December.",
                  "Dicembre è già contato con i dati di prima. Con quelli nuovi, Telefono prende €3,00 in meno dai Risparmi, il 18 dicembre."))
        act = t("Take €3.00 from Savings", "Prendi €3,00 dai Risparmi") if more else t("Return €3.00 to Savings", "Riporta €3,00 nei Risparmi")
        d = dialog(t("Change December too?", "Cambiare anche dicembre?"), body, act, "month/difference", t("Leave December as it is", "Lascia dicembre com’è"), "month/leave")
        return phone + d, pc + d
    return make


SAVE_OFF = lambda purpose: f'<button class="primary off" aria-disabled="true" data-purpose="{purpose}">{t("Save", "Salva")}</button>'


def new_category():
    body = edit_field(t("Name", "Nome"), "&nbsp;", "category/name") + edit_field(t("Plan per month", "Piano al mese"), "&nbsp;", "category/plan")
    return task(t("New category", "Nuova categoria"), None, body, SAVE_OFF("category/save"), rail="plan")


def new_goal():
    """With no target there is nothing to plan by: the date and the monthly amount come once one is typed (R55)."""
    name = edit_field(t("Name", "Nome"), "&nbsp;", "goal/name")
    target = edit_field(t("Target", "Importo da raggiungere"), "&nbsp;", "goal/target")
    saved = edit_field(t("Saved so far", "Messi da parte finora"), "&nbsp;", "goal/saved")
    note = (f'<div class="row small">{t("Without a target, the goal has no date and no monthly amount.", "Senza un importo da raggiungere, l’obiettivo non ha una data né un importo al mese.")}</div>'
            f'<div class="row small">{t("What you have saved so far comes out of Savings.", "Quanto hai messo da parte finora esce dai Risparmi.")}</div>')
    return task(t("Goal", "Obiettivo"), t("Money set aside out of Savings", "Soldi presi dai Risparmi e messi da parte"), name + target + saved + note, SAVE_OFF("goal/save"), rail="plan",
                pc_body=name + side_by_side(target, saved) + note)


def edit_goal_amount():
    seg = (f'<div class="row"><div class="small">{t("Plan it by", "Pianifica in base a")}</div><span class="seg wide" role="radiogroup">'
           f'<span role="radio" data-purpose="goal/by-date">{t("A date", "Una data")}</span>'
           f'<span class="on" role="radio" data-purpose="goal/by-amount">{t("A monthly amount", "Un importo al mese")}</span></span></div>')
    name = edit_field(t("Name", "Nome"), t("New laptop", "Portatile nuovo"), "goal/name")
    target = edit_field(t("Target", "Importo da raggiungere"), eur(900), "goal/target")
    saved = edit_field(t("Saved so far", "Messi da parte finora"), eur(210), "goal/saved")
    amount = edit_field(t("Each month", "Ogni mese"), eur(60), "goal/monthly")
    note = (f'<div class="row small">{t("€60.00 a month, until December 2027. If you change what is saved so far, the difference comes out of Savings or goes back to it.", "€60,00 al mese, fino a dicembre 2027. Se cambi quanto hai messo da parte finora, la differenza esce dai Risparmi o ci torna.")}</div>')
    act = f'<button class="primary cut" data-drawn data-purpose="goal/save">{t("Save New laptop", "Salva Portatile nuovo")}</button>'
    return task(t("Goal", "Obiettivo"), t("Money set aside out of Savings", "Soldi presi dai Risparmi e messi da parte"), name + target + saved + seg + amount + note + TRASH_ROW(), act, rail="plan",
                pc_body=name + side_by_side(target, saved) + seg + amount + note + TRASH_ROW())


def pick_goal_month():
    """A goal's date is a month: each says what it asks a month (R55)."""
    months = [(t("January 2027", "gennaio 2027"), 800), (t("February 2027", "febbraio 2027"), 400), (t("March 2027", "marzo 2027"), 266.67), (t("April 2027", "aprile 2027"), 200),
              (t("May 2027", "maggio 2027"), 160), (t("June 2027", "giugno 2027"), 133.34), (t("July 2027", "luglio 2027"), 114.29), (t("August 2027", "agosto 2027"), 100)]
    body = "".join(opt(m, t(f"{eur(v)} a month", f"{eur(v)} al mese"), on=(v == 100), purpose="pick/month") for m, v in months)
    return task(t("By", "Entro"), t("For Holiday", "Per Vacanze"), body, rail="plan")


def recurring_form(name, amount, every, due, cat, note):
    """A new expense whose next due date is the one field the cadence asks for."""
    a = edit_field(t("Name", "Nome"), name, "recurring/name")
    b = edit_field(t("Amount", "Importo"), amount, "recurring/amount")
    c = edit_field(t("Every", "Ogni"), every, "recurring/cadence", pick=True)
    e = edit_field(t("Next due", "Prossima scadenza"), due, "recurring/due", pick=True)
    f = edit_field(t("Category", "Categoria"), cat, "recurring/category", pick=True)
    n = f'<div class="row small">{note}</div>' if note else ""
    act = f'<button class="primary cut" data-drawn data-purpose="recurring/save">{t("Save", "Salva")} {name}</button>' if name != "&nbsp;" else SAVE_OFF("recurring/save")
    return task(t("Recurring expense", "Spesa ricorrente"), t("A cost known in advance", "Un costo noto in anticipo"), a + b + c + e + f + n, act, rail="plan",
                pc_body=a + side_by_side(b, e) + c + f + n)


new_recurring = lambda: recurring_form("&nbsp;", "&nbsp;", t("Month, on the same date", "Mese, alla stessa data"), t("12 December 2026", "12 dicembre 2026"), "&nbsp;", "")
new_recurring_week = lambda: recurring_form(t("Swimming", "Piscina"), eur(25), t("Week", "Settimana"), t("15 December 2026", "15 dicembre 2026"), t("Health", "Salute"),
                                            t("Next due 15 December, then 22 December.", "Scade il 15 dicembre, poi il 22 dicembre."))


def pick_due_day_first():
    days = "".join(f'<span class="day taken">{d}</span>' if d == 15 else f'<span class="{"day on" if d == 1 else "day"}" role="button" data-purpose="pick/day">{d}</span>' for d in range(1, 32))
    body = (f'<div class="row small">{t("Tap a day to pick it. Day 15 is already the second day.", "Tocca un giorno per sceglierlo. Il giorno 15 è già il secondo.")}</div>'
            f'<div class="cal">{days}</div>'
            f'<div class="row small">{t("In a month without this day, the last day of the month counts.", "Nei mesi senza questo giorno vale l’ultimo del mese.")}</div>')
    return task(t("First day", "Primo giorno"), t("Of every month, for Cleaning", "Di ogni mese, per Pulizie"), body, rail="plan")


def trash_category_many():
    """The same question when more than one thing files under it, or an account does."""
    note = (f'<div class="row rule-b small">{t("Everything that files under Household goes into the category you pick from now on. What was already spent stays in Household. The Trash keeps Household for 30 days.", "Da ora in poi tutto quello che va in Casa passa alla categoria che scegli. Quanto hai già speso resta in Casa. Il Cestino tiene Casa per 30 giorni.")}</div>')
    opts = "".join(opt(t(en, it), f'{eur(s)} {t("of", "di")} {eur(p)} {t("in December", "a dicembre")}', purpose="trash/replace") for en, it, s, p in CATS if en != "Household")
    act = f'<button class="primary off" aria-disabled="true" data-purpose="trash/confirm">{t("Move Household to the Trash", "Sposta Casa nel Cestino")}</button>'
    return task(t("Another category", "Un’altra categoria"), t("Before Household goes to the Trash", "Prima di spostare Casa nel Cestino"), note + opts, act, rail="plan")


def plan_cadences_days():
    """The due lines of the cadences counted in days (R60), beside those of `plan-cadences`."""
    rows = [(t("Water bill", "Bolletta dell’acqua"), t("due 10 February · every 60 days, €21.00 a month", "scade il 10 febbraio · ogni 60 giorni, €21,00 al mese"), 42),
            (t("Car insurance", "Assicurazione auto"), t("due 3 March · every 365 days, €38.50 a month", "scade il 3 marzo · ogni 365 giorni, €38,50 al mese"), 462)]
    return task(t("Plan", "Piano"), MONTH(), "".join(
        f'<div class="row rule-b line2" data-row><span><span class="strong">{n}</span><br><span class="small">{d}</span></span><span class="num">{eur(v)}</span></div>' for n, d, v in rows), rail="plan")


def ledger_named():
    """The ledger's rows that carry a goal's or an account's name."""
    names = [t("Toward Holiday", "Verso Vacanze"), t("Spent from Holiday", "Speso da Vacanze"), t("Payment to Visa", "Pagamento a Visa"), t("Visa payment", "Pagamento Visa")]
    return task(t("Ledger", "Registro"), MONTH(), "".join(f'<div class="row rule-b" data-row><span class="strong">{n}</span></div>' for n in names), rail="ledger")


def remove_labels():
    """What a screen reader says on the two Remove buttons of the statement import."""
    names = [t("Remove the note, €40.00 missing", "Rimuovi la nota, mancano €40,00"), t("Remove the added row, €12.00", "Rimuovi la riga aggiunta, €12,00")]
    return task(t("Bank statement", "Estratto conto"), None, "".join(f'<div class="row rule-b" data-row>{n}</div>' for n in names), rail="this")


LINKED = lambda kind, name, owed, kept=True: (
    t(f"The {kind[0]} {name[0]}, with {owed} still owed, goes to the Trash with it.", f"Con la spesa va nel Cestino anche {kind[1]} {name[1]}, con {owed} ancora da pagare.")
    + (t(" The Trash keeps both for 30 days.", " Il Cestino tiene tutto per 30 giorni.") if kept else ""))


def trash_linked(due):
    """An expense that pays a loan or a card takes it along (R66): the question names it and what is still owed, also when nothing is set aside."""
    def make():
        phone, pc = plan()
        if due:
            ask = trash_ask(t("Move Visa payment to the Trash?", "Spostare Pagamento Visa nel Cestino?"),
                            t("€60.00 is set aside for 20 December. Returned to Savings, it counts as −€60.00 in Household for December. Otherwise it stays counted as spent. The Trash keeps the expense for 30 days. ",
                              "Per il 20 dicembre sono stati messi da parte €60,00. Se li riporti nei Risparmi, contano come −€60,00 in Casa a dicembre. Altrimenti restano contati come spesi. Il Cestino tiene la spesa per 30 giorni. ")
                            + LINKED(("card", "la carta"), ("Visa", "Visa"), eur(120), kept=False),
                            t("Move it, return €60.00", "Sposta e riporta €60,00"), "trash/return", t("Move it, leave €60.00 as spent", "Sposta e lascia €60,00 come spesi"),
                            t("Keep Visa payment", "Tieni Pagamento Visa"))
        else:
            ask = dialog(t("Move Car payment to the Trash?", "Spostare Rata auto nel Cestino?"), LINKED(("loan", "il prestito"), ("Car loan", "Prestito auto"), eur(4000)),
                         t("Move to the Trash", "Sposta nel Cestino"), "trash/confirm", t("Keep Car payment", "Tieni Rata auto"), "trash/stay")
        return phone + ask, pc + ask
    return make


def source_gone(what):
    """A payment whose goal or account was deleted (R54): moving it to the Trash, or changing its money, says first what moves instead."""
    def make():
        goal = t("The goal it came from was deleted", "L’obiettivo da cui veniva è stato eliminato")
        back = t("€30.00 goes back to Savings instead.", "€30,00 tornano invece nei Risparmi.")
        out = t("€15.00 comes out of Savings instead.", "€15,00 escono invece dai Risparmi.")
        account = (t("The account it was charged to was deleted", "Il conto a cui era addebitato è stato eliminato"),
                   t("It is no longer in the app, so its balance does not change.", "Non è più nell’app, quindi il suo saldo non cambia."))
        if what == "edit":
            phone, pc = edit_payment()
            d = dialog(goal, back, t("Save payment, €42.00", "Salva pagamento, €42,00"), "entry/save", t("Change the payment", "Modifica il pagamento"), "goal-short/change")
        else:
            phone, pc = entry_detail()[0], pc_entry_detail()[1]
            title, body = {"goal": (goal, back), "refund": (goal, out), "account": account}[what]
            d = dialog(title, body, t("Move to the Trash", "Sposta nel Cestino"), "trash/confirm", t("Keep the payment", "Tieni il pagamento"), "trash/stay")
        return phone + d, pc + d
    return make


SCREENS = {"this-month": this_month, "receipt-review": receipt_review,
           "receipt-close": lambda: receipt_review(dialog=True), "statement-import": statement_import,
           "split-editor": split_editor, "add-payment": add_payment, "first-run": first_run, "ledger": ledger, "plan": plan, "reports": reports,
           "settings": settings,
           # second set (Task 5); on the PC each opens beside the screen it came from
           "pick-category": beside(pick_category, pc_split), "move-line": beside(move_line, pc_receipt),
           "link-category": beside(link_category, lambda panel: pc_receipt(panel, asking=True)), "add-chatelaine-category": beside(add_chatelaine_category, lambda panel: pc_receipt(panel, asking=True)),
           "file-difference": beside(file_difference, pc_statement), "pick-source": beside(pick_source, pc_receipt),
           "pick-date": beside(pick_date, pc_add_payment), "payee": beside(payee, pc_add_payment), "add-payment-typing": typing,
           "pair-by-hand": beside(pair_by_hand, pc_statement),
           "scifin-password": over_first_run(scifin_password), "scifin-review": pc_scifin_review,
           "scifin-refused": over_first_run(scifin_refused, info=False),
           "pick-language": beside(pick_language, pc_settings), "pick-theme": beside(pick_theme, pc_settings),
           "pick-month": beside(pick_month, pc_reports),
           "category-detail": pc_category_detail, "entry-detail": pc_entry_detail, "ledger-search": pc_ledger_search,
           "edit-category": beside(edit_category, on_row(pc_plan, "Groceries", "Spesa")), "edit-goal": beside(edit_goal, on_row(pc_plan, "Holiday", "Vacanze")),
           "edit-recurring": beside(edit_recurring, on_row(pc_plan, "Car insurance", "Assicurazione auto")), "set-savings": beside(set_savings, pc_this_month_unset),
           "this-month-empty": this_month_empty, "folder-unreachable": folder_unreachable,
           "receipts-refused": beside(receipts_refused, pc_this_month),
           "category-links": beside(category_links, pc_settings), "receipt-close-many": close_many, "new-month": new_month,
           "ledger-labels": pc_ledger_labels,
           "this-month-quiet": this_month_quiet, "reports-early": reports_early, "plan-cadences": pc_plan_cadences,
           "pick-cadence": beside(pick_cadence, pc_plan),
           **{f"notice-{k}": (lambda k=k: notice(k)) for k in NOTICES if k != "unreadable"}, "notice-unreadable": notice_unreadable,
           # third set (PR D)
           "goal-short": goal_short, "first-run-chosen": first_run_chosen, "first-run-language": first_run_language,
           **{f"scifin-refused-{k}": over_first_run(lambda k=k: scifin_refusal(k), info=False) for k in REFUSALS},
           "scifin-card": scifin_card, "scifin-pick-category": pc_scifin_beside(scifin_pick_category),
           "scifin-new-category": pc_scifin_beside(scifin_new_category),
           # fourth set (PR E). Its statement pages draw a sample Profile with no payment logged by hand: Farmacia
           # Centrale's 12.00 of 6 December would otherwise be suggested as the 9 Dec row's pair (R153), which
           # statement-pair-logged draws instead
           "this-month-refused": this_month_refused, "this-month-other-profile": this_month_other_profile,
           "settings-other-profile": settings_other_profile,
           "receipt-pair-available": receipt_pair_available, "receipt-pair-difference": lambda: receipt_pair_available(diff=True),
           "receipt-notes": receipt_notes, "receipt-two-unlinked": receipt_two_unlinked, "receipt-goal-short": receipt_goal_short,
           "receipt-close-link": receipt_close_link, "receipt-close-source": receipt_close_source, "receipt-later": receipt_later,
           "move-line-unlinked": beside(move_line_unlinked, pc_receipt), "pair-waiting-review": pair_waiting_review,
           "statement-filing": statement_filing, "statement-pick-category": beside(statement_pick_category, pc_statement),
           "statement-paired": statement_paired, "statement-pair-refused": statement_pair_refused,
           "statement-nothing": statement_nothing, "statement-no-rows": over_this_month(statement_no_rows),
           "pair-by-hand-empty": beside(pair_by_hand_empty, pc_statement),
           # sixth set (Task 17b)
           "edit-payment": edit_payment, "edit-recurring-twice": beside(edit_recurring_twice, pc_plan), "pick-due-day": beside(pick_due_day, pc_plan),
           "trash-goal": over(edit_goal, on_row(pc_plan, "Holiday", "Vacanze"), GOAL_TRASH), "trash-recurring": over(edit_recurring, on_row(pc_plan, "Car insurance", "Assicurazione auto"), RECURRING_TRASH),
           "trash-category": beside(trash_category, on_row(pc_plan, "Transport", "Trasporti")),
           "set-savings-save-failed": beside(set_savings_failed, pc_this_month_unset),
           "this-month-change": this_month_change, "change-savings": beside(change_savings, pc_this_month),
           "entry-detail-bank": detail_bank, "entry-detail-receipt": detail_receipt,
           # seventh set (Task 17b): what building the editors asked for
           "edit-close": over(edit_goal, on_row(pc_plan, "Holiday", "Vacanze"), UNSAVED),
           "month-difference": month_difference(True), "month-difference-less": month_difference(False),
           "new-category": beside(new_category, pc_plan), "new-goal": beside(new_goal, pc_plan), "edit-goal-amount": beside(edit_goal_amount, on_row(pc_plan, "New laptop", "Portatile nuovo")),
           "pick-goal-month": beside(pick_goal_month, on_row(pc_plan, "Holiday", "Vacanze")),
           "new-recurring": beside(new_recurring, pc_plan), "new-recurring-week": beside(new_recurring_week, pc_plan),
           "pick-due-day-first": beside(pick_due_day_first, pc_plan), "trash-category-many": beside(trash_category_many, on_row(pc_plan, "Household", "Casa")),
           "plan-cadences-days": plan_cadences_days, "ledger-named": ledger_named, "remove-labels": remove_labels,
           # eighth set (Task 17b): what the review of the editors found unasked
           "trash-recurring-linked": trash_linked(False), "trash-recurring-linked-due": trash_linked(True),
           "trash-payment-goal-gone": source_gone("goal"), "trash-payment-refund": source_gone("refund"),
           "trash-payment-account-gone": source_gone("account"), "edit-payment-goal-gone": source_gone("edit"),
           # ninth set (Task 17b): why a button waits, asked for by the last check before the merge
           "edit-payment-split": edit_payment_split, "edit-payment-category-gone": edit_payment_category_gone,
           "trash-category-only": beside(trash_category_only, only_household(on_row(pc_plan, "Household", "Casa"))),
           # fifth set: a save that did not land
           "add-payment-save-failed": lambda: add_payment(failed=True), "split-editor-save-failed": lambda: split_editor(failed=True),
           # fifth set (Task 17c)
           "statement-account": statement_account,
           "statement-account-new": beside(statement_account_new, lambda p: statement_beside(account_ask() + d_rows(), D_REC(), D_LINE())(p)),
           "statement-between": statement_between,
           "statement-set-aside": statement_set_aside,
           "statement-set-aside-reason": beside(set_aside_reason, lambda p: statement_beside(
               d_rows(giro="open"), record(4, 151.00, 40.00, on=False, purpose="import/confirm-reason"), D_LINE())(p)),
           "statement-set-aside-note": beside(set_aside_note, lambda p: statement_beside(d_rows(giro="open"), D_REC(), D_LINE())(p)),
           "statement-set-aside-before": statement_set_aside_before,
           "statement-goal": statement_goal,
           "statement-pick-target": beside(pick_target, lambda p: statement_beside(d_rows(), D_REC(), D_LINE())(p)),
           "statement-pair-logged": statement_pair_logged,
           "pair-by-hand-logged": beside(pair_by_hand_logged, lambda p: statement_beside(d_rows(), D_REC(), D_LINE())(p)),
           "statement-balance-break": statement_balance_break,
           "statement-missing-row": beside(missing_row, lambda p: statement_beside(n_rows(), N_REC(), N_LINE())(p)),
           "statement-missing-added": statement_missing_added,
           "statement-close-typed": statement_close_typed,
           "statement-file-incomplete-note": beside(file_incomplete, lambda p: statement_beside(n_rows(), N_REC(), N_LINE())(p)),
           "statement-file-incomplete": statement_file_incomplete,
           "statement-no-balance": statement_no_balance,
           # the owner's answers to Task 17c's open decisions; C1's Remove is drawn on statement-missing-added
           "statement-missing-payee": beside(missing_payee, N_BESIDE(n_rows)),  # B1
           "statement-break-in": statement_break_in,  # D
           "statement-missing-row-in": beside(missing_row_in, N_BESIDE(n_rows_in)),  # D1
           "statement-account-shown": statement_account_shown,  # E1
           "statement-plurals": statement_plurals, "statement-plurals-close": statement_plurals_close,  # F1
           "statement-between-higher": statement_between_higher,  # G1
           "statement-set-aside-other": statement_set_aside_other,  # H1
           "statement-close-note": statement_close_note, "statement-close-account": statement_close_account,  # I1
           "statement-close-incomplete": statement_close_incomplete, "statement-close-notes": statement_close_notes,
           "statement-close-joined": statement_close_joined,  # I1's approved warnings
           "statement-close-joined-account": statement_close_joined_account,
           # several rows at one break: the first row typed over to -€6.00 (K1); what is left (L1, M1);
           # the next form prefilled with it; covered by two rows, or by one row and File incomplete for the rest
           "statement-missing-part": beside(lambda: add_row_form(-6.00, PARCHEGGIO[0], PARCHEGGIO[2], K_LEFT(10.00, 4.00)), B_OPEN),
           "statement-part": statement_part,
           "statement-missing-next": beside(lambda: add_row_form(-4.00, EDICOLA[0], EDICOLA[2], K_MISSING(4.00)), B_PART),
           "statement-covered": statement_covered,
           "statement-rest-aside-note": beside(rest_aside_form, B_PART),
           "statement-rest-aside": statement_rest_aside,
           # N1: a row past the break, then the money in prefilled with the excess; O2: money in added first
           "statement-missing-over": beside(lambda: add_row_form(-50.00, OTTICA[0], OTTICA[2], K_OVER(10.00, 40.00)), B_OPEN),
           "statement-over": statement_over,
           "statement-missing-in-next": beside(lambda: add_row_form(40.00, RIMBORSO[0], None, K_MISSING(40.00)), B_OVER),
           "statement-mixed-covered": statement_mixed_covered,
           "statement-missing-in-first": beside(lambda: add_row_form(40.00, RIMBORSO[0], None, K_LEFT(10.00, 50.00)), B_OPEN),
           # past a break of money in, the money out comes next
           "statement-missing-over-out": beside(lambda: add_row_form(50.00, RIMBORSO[0], None, K_OVER_OUT(10.00, 40.00)), N_BESIDE(n_rows_in)),
           "statement-over-out": statement_over_out}


def main():
    global LANG
    n = 0
    for LANG in ("en", "it"):
        out = HERE / LANG
        out.mkdir(exist_ok=True)
        for name, fn in SCREENS.items():
            phone, pc = fn()
            if name in SCROLL_TO_BREAK:
                phone += "<script>document.querySelector('[data-ctx=diff]').scrollIntoView({block:'nearest'})</script>"
            (out / f"phone-{name}.html").write_text(doc(phone), encoding="utf-8")
            (out / f"windows-{name}.html").write_text(doc(pc, "pc" if pc.startswith("<nav") else ""), encoding="utf-8")
            n += 2
    print("wrote", n, "pages")


if __name__ == "__main__":
    main()
