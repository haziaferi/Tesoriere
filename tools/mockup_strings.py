"""Lists every visible text of the design pass's mockups, English beside Italian (SPEC R07, R16).

    python tools/mockup_strings.py            # writes design/mockups/strings.tsv
    python tools/mockup_strings.py --selftest

The English and Italian pages come from one generator (design/mockups/make_mockups.py), so their text nodes stand in
the same order: the n-th text of design/mockups/en/<page>.html is the n-th of design/mockups/it/<page>.html. Each row
of strings.tsv is one such pair: page, en, it. A page whose two languages hold a different number of texts stops the
run, since its pairs could no longer be trusted. The app's string catalogue is checked against this file
(ui/.../text/StringsTest.kt), so no visible word reaches the app without having been in a mockup the owner saw (R13).
"""
import sys
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MOCKUPS = ROOT / "design" / "mockups"
SKIP = {"style", "script", "head", "title"}


class Texts(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.out, self.skip = [], 0

    def handle_starttag(self, tag, attrs):
        if tag in SKIP:
            self.skip += 1

    def handle_endtag(self, tag):
        if tag in SKIP and self.skip:
            self.skip -= 1

    def handle_data(self, data):
        text = " ".join(data.split())
        if text and not self.skip:
            self.out.append(text)


def texts(html):
    p = Texts()
    p.feed(html)
    return p.out


def pairs(en_html, it_html, page):
    en, it = texts(en_html), texts(it_html)
    if len(en) != len(it):
        raise SystemExit(f"{page}: {len(en)} English texts against {len(it)} Italian; the pairs cannot be trusted")
    return list(zip(en, it))


def clean(s):
    return s.replace("\t", " ")


def main():
    rows = []
    for en_page in sorted((MOCKUPS / "en").glob("*.html")):
        it_page = MOCKUPS / "it" / en_page.name
        if not it_page.exists():
            raise SystemExit(f"{en_page.name}: no Italian page")
        for en, it in pairs(en_page.read_text(encoding="utf-8"), it_page.read_text(encoding="utf-8"), en_page.stem):
            rows.append(f"{en_page.stem}\t{clean(en)}\t{clean(it)}")
    out = MOCKUPS / "strings.tsv"
    out.write_text("page\ten\tit\n" + "\n".join(rows) + "\n", encoding="utf-8", newline="\n")
    print(f"wrote {len(rows)} rows to {out.relative_to(ROOT).as_posix()}")


def selftest():
    a = '<html><head><style>p{}</style></head><body><h1>This month</h1><p>3 receipts <b>waiting</b></p></body></html>'
    b = '<html><head><style>p{}</style></head><body><h1>Questo mese</h1><p>3 scontrini <b>in attesa</b></p></body></html>'
    assert pairs(a, b, "t") == [("This month", "Questo mese"), ("3 receipts", "3 scontrini"), ("waiting", "in attesa")]
    try:
        pairs(a, "<p>uno</p>", "t")
    except SystemExit:
        pass
    else:
        raise AssertionError("a count mismatch must stop the run")
    print("ok")


if __name__ == "__main__":
    selftest() if "--selftest" in sys.argv else main()
