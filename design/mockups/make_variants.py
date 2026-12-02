"""Three ways to keep the phone's action button in one spot on every screen (owner, 2026-12-02), each drawn on a place
screen (This month) and two task screens (receipt review, statement import).

    python design/mockups/make_variants.py

Writes design/mockups/variants/phone-v<N>-<screen>.html (English). Render and gate them like the screens.
  v1  the bottom bar shows on every screen; the action sits just above it everywhere.
  v2  the action sits at the very bottom on every screen; the bar, or on a task screen a strip of that task's
      controls with the bar's height, sits just above it.
  v3  the action is the centre of the bottom bar; on a task screen the bar's other slots hold that task's controls.
"""
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import make_mockups as m  # noqa: E402

m.LANG = "en"
t, eur = m.t, m.eur


def screens():
    tm_main = (m.savings_panel() + m.inbox()
               + f'<div class="sec"><span>Spent against plan</span><span>{eur(420)} of {eur(560)}</span></div>' + m.cat_rows())
    src, conf, note = m.review_dock()
    rv_main = m.receipt_card() + m.receipt_lines()
    st_main = m.statement_rows()
    add = m.ADD()
    rec = '<button class="primary cut" data-purpose="import/confirm">Record 3 rows: €51.00 out, €40.00 in</button>'
    return {
        "this-month": dict(head=m.phone_head("This month", m.MONTH(), right=("Settings", "settings/open")), main=tm_main,
                           action=add, short=add, place="this", strip="", note=""),
        "receipt-review": dict(head=m.phone_head("Receipt 1 of 3", None, left=("Close", "close/review"), right=("Later", "close/later")),
                               main=rv_main, action=conf, short=conf, place="this", strip=src, note=note),
        "statement-import": dict(head=m.phone_head("Bank statement", "ING · 1–14 December · 6 rows", left=("Close", "close/import")),
                                 main=st_main, action=rec,
                                 short='<button class="primary cut" data-purpose="import/confirm">Record 3 rows</button>',
                                 place="this", strip='<div class="small strip-text">3 ticked: €51.00 out, €40.00 in · 2 pairs waiting</div>',
                                 note=""),
    }


def v1(s):
    note = f'<div class="small" style="margin-bottom:8px">{s["note"][s["note"].find(">") + 1:s["note"].rfind("<")]}</div>' if s["note"] else ""
    strip = f'<div style="margin-bottom:8px">{s["strip"]}</div>' if s["strip"] else ""
    return (f'<div class="phone">{s["head"]}<main class="list">{s["main"]}</main>'
            f'<div class="dock rule-t fixed-dock" data-ctx="dock">{note}{strip}{s["action"]}</div>{m.bottom_nav(s["place"])}</div>')


def v2(s):
    if s["strip"] or s["note"]:
        mid = f'<div class="strip rule-t" data-ctx="strip">{s["strip"]}</div>'
    else:
        mid = m.bottom_nav(s["place"]).replace('class="bottom"', 'class="bottom strip-nav"')
    return (f'<div class="phone">{s["head"]}<main class="list">{s["main"]}</main>{mid}'
            f'<div class="dock fixed-dock" data-ctx="dock">{s["action"]}</div></div>')


def v3(s):
    places = [(k, en) for k, en, _ in m.PLACES]
    if s["place"] and not s["strip"] and not s["note"]:
        left = "".join(f'<a href="#" class="{"on cut-s" if k == s["place"] else ""}" data-purpose="place/{k}">{en}</a>' for k, en in places[:2])
        right = "".join(f'<a href="#" data-purpose="place/{k}">{en}</a>' for k, en in places[2:])
    else:
        left = '<span></span><span></span>'
        right = f'<span class="slot">{s["strip"]}</span>'
    return (f'<div class="phone">{s["head"]}<main class="list">{s["main"]}</main>'
            f'<nav class="v3bar" data-ctx="nav" data-text-scale="fixed">{left}<span class="centre">{s["short"]}</span>{right}</nav></div>')


def main():
    out = HERE / "variants"
    out.mkdir(exist_ok=True)
    n = 0
    for name, s in screens().items():
        for vn, fn in (("v1", v1), ("v2", v2), ("v3", v3)):
            (out / f"phone-{vn}-{name}.html").write_text(m.doc(fn(s)), encoding="utf-8")
            n += 1
    print("wrote", n, "pages")


if __name__ == "__main__":
    main()
