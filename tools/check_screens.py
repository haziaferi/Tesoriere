"""SPEC R16's gates over rendered design-pass mockups (probes written by render_screens.py).

Ported from Chatelaine's tools/check_screens.py (its SPEC R96). Changed for Tesoriere (R16): text contrast at
borrowed_axes.TEXT_FLOOR (7:1, 4.5:1 for large text), and the 40 dp target floor on the Windows probes as well as the
phone's; and R14's not-stock score per screen, reported and never a gate. No valence colour and no grading word
(R10, R11) are checked by hand.

    python tools/check_screens.py RENDERS_DIR
    python tools/check_screens.py --selftest

Per probe: look-alikes (borrowed_axes.look_alikes) and text contrast (text_contrast_fails, on text in view only: none
clipped away by an overflow ancestor or outside the viewport), in every theme; targets
under 40 dp and the not-stock score, light theme only. Over each platform's probes (phone with phone, Windows with
Windows, light theme only, as sizes do not change with the theme): size outliers (size_outliers). Prints one line per
finding and one not-stock line per screen, then "look-alikes N, size outliers N, contrast fails N, targets under 40 dp
N"; exits 1 when any N > 0.
"""
import json, shutil, sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import borrowed_axes as ba  # noqa: E402

SUMMARY = "look-alikes {}, size outliers {}, contrast fails {}, targets under 40 dp {}"


def platform(name):
    return "phone" if "phone" in name.lower() else "windows"


def small_targets(probe, floor=ba.FLOOR_DP):
    """Targets whose hit box is under the floor on its shorter side."""
    return [e for e in probe["elements"] if ba.is_target(e) and ba.on_screen(probe, e) and min(e["w"], e["h"]) < floor - 1e-6]


def check(renders_dir, out=print):
    """Runs the checks; returns the four counts (look-alikes, size outliers, contrast fails, small targets)."""
    probes = {p.relative_to(renders_dir).with_suffix("").as_posix(): json.loads(p.read_text(encoding="utf-8"))
              for p in sorted(Path(renders_dir).rglob("*.json")) if p.name != "rendered.json"}
    looks = contrast = small = 0
    for name, probe in probes.items():
        for kind, a, b in ba.look_alikes(probe):
            out("look-alike (%s) on %s: %s / %s" % (kind, name, a, b))
            looks += 1
        for text, ratio, need in ba.text_contrast_fails(probe, floor=ba.TEXT_FLOOR):
            out("contrast on %s: %r %.2f:1, needs %.1f:1" % (name, text, ratio, need))
            contrast += 1
        if probe.get("theme", "light") == "light":
            for e in small_targets(probe):
                out("target under %d dp on %s: %s %.0fx%.0f" % (ba.FLOOR_DP, name, e.get("id") or e["tag"], e["w"], e["h"]))
                small += 1
            drawn = probe.get("stock") or []
            out("not-stock on %s: %s" % (name, "%.2f over %d drawn shapes" % (ba.not_stock(drawn), len(drawn)) if drawn
                                         else "none marked data-drawn"))
    sizes = 0
    for plat in ("phone", "windows"):
        names = [n for n, p in probes.items() if platform(n) == plat and p.get("theme", "light") == "light"]
        for line in ba.size_outliers([probes[n] for n in names], names):
            out("size: " + line)
            sizes += 1
    out(SUMMARY.format(looks, sizes, contrast, small))
    return looks, sizes, contrast, small


PAGE = """<!doctype html><html><head><style>
body{margin:0;background:#fff;color:#111;font:16px sans-serif}
button{font:16px sans-serif;color:#111;background:#e8e8e8;border:0;border-radius:8px;height:48px;min-width:64px;margin:8px}
</style></head><body>%s</body></html>"""

FIXTURES = {
    # two purposes in one bar with the same chrome: one look-alike
    "alike": '<div data-ctx="bar"><button data-purpose="search/clear">Clear</button>'
             '<button data-purpose="tag/add">Tag</button></div>',
    # one purpose at 48, 48 and 44 px: the 44 px one is off the median
    "sizes": '<div data-ctx="a"><button data-purpose="tag/add">Tag</button></div>'
             '<div data-ctx="b"><button data-purpose="tag/add">Tag</button></div>'
             '<div data-ctx="c"><button data-purpose="tag/add" style="height:44px">Tag</button></div>',
    "clean": '<div data-ctx="bar"><button data-purpose="tag/add">Tag</button></div>'
             '<p>Fabric scissors</p>',
    # pale text in a dark box that clips at 100 px: a line wholly below it is out of view and not measured
    "clipped": '<div style="height:100px;overflow:hidden;background:#111;color:#eee">'
               '<p style="margin:0;height:100px">In view</p><p style="margin:0">Scrolled away</p></div>',
    # a dim line half in view is measured against the dark box behind its visible half, and fails there
    "partly": '<div style="height:110px;overflow:hidden;background:#111;color:#eee">'
              '<p style="margin:0;height:100px">In view</p><p style="margin:0;line-height:20px;color:#555">Half shown</p></div>',
    # a fixed bar inside a scrolling box is not clipped by it: its pale text is in view and fails
    "fixed": '<div style="height:100px;overflow:auto"><p style="margin:0">In list</p>'
             '<div style="position:fixed;left:0;top:600px;width:412px;height:80px"><p style="color:#bbb">Fixed bar</p></div></div>',
    # an absolute line whose positioned ancestor is outside the scrolling box escapes it, and fails
    "escaping": '<div style="height:100px;overflow:hidden"><p style="margin:0">In box</p>'
                '<span style="position:absolute;top:400px;left:0;color:#ccc">Escaping line</span></div>',
    # the same line with the box itself positioned stays clipped by it, out of view and not measured
    "held": '<div style="position:relative;height:100px;overflow:hidden"><p style="margin:0">In box</p>'
            '<span style="position:absolute;top:400px;left:0;color:#ccc">Held line</span></div>',
    # a fixed line inside a transformed scrolling box is held by it, out of view and not measured
    "transformed": '<div style="transform:translateX(0);height:100px;overflow:hidden"><p style="margin:0">In box</p>'
                   '<span style="position:fixed;top:400px;left:0;color:#ccc">Held fixed line</span></div>',
    # the same with the box moved by the translate property alone, which also holds a fixed line
    "translated": '<div style="translate:0 0;height:100px;overflow:hidden"><p style="margin:0">In box</p>'
                  '<span style="position:fixed;top:400px;left:0;color:#ccc">Held fixed line</span></div>',
}
EXPECTED = {"alike": (1, 0, 0, 0), "sizes": (0, 1, 0, 0), "clean": (0, 0, 0, 0), "clipped": (0, 0, 0, 0), "partly": (0, 0, 1, 0),
            "fixed": (0, 0, 1, 0), "escaping": (0, 0, 1, 0), "held": (0, 0, 0, 0), "transformed": (0, 0, 0, 0),
            "translated": (0, 0, 0, 0)}

# declarations that make a box hold the fixed elements inside it, and some that look as if they might
HOLDING = ["", "transform:translateX(0)", "translate:0 0", "rotate:0deg", "scale:1", "filter:blur(0)", "backdrop-filter:blur(0)",
           "perspective:10px", "container-type:size", "container-type:inline-size", "content-visibility:auto",
           "content-visibility:hidden", "contain:paint", "contain:layout", "contain:size", "contain:style", "contain:content",
           "contain:strict", "will-change:transform", "will-change:translate", "will-change:rotate", "will-change:scale",
           "will-change:perspective", "will-change:filter", "will-change:backdrop-filter", "will-change:contain",
           "will-change:opacity"]


def holding_mismatches(rs, folder):
    """The declarations of HOLDING where the probe and the browser disagree on whether the box holds a fixed element."""
    page = folder / "holding.html"
    page.write_text(PAGE % "".join('<div style="margin-left:50px;height:20px;%s"><i style="position:fixed;left:0">x</i></div>' % d
                                   for d in HOLDING), encoding="utf-8")
    pairs = rs.hb.evaluate(page, "(()=>{" + rs.HOLDS + "return [...document.querySelectorAll('div')].map("
                           "d=>[d.firstChild.getBoundingClientRect().left>=50,holdsFixed(getComputedStyle(d))])})()", *rs.PHONE)
    assert len(pairs) == len(HOLDING)
    return [d or "none" for d, (browser, probe) in zip(HOLDING, pairs) if browser != probe]


def selftest():
    import render_screens as rs
    root = Path(__file__).resolve().parent.parent / "design" / "renders" / ".selftest"
    shutil.rmtree(root, ignore_errors=True)
    ok = True
    try:
        for key, body in FIXTURES.items():
            src = root / "src" / key
            src.mkdir(parents=True)
            (src / ("phone-%s.html" % key)).write_text(PAGE % body, encoding="utf-8")
            rs.render(src, root / "out" / key, themes=("light",))
            got = check(root / "out" / key, out=lambda s: None)
            good = got == EXPECTED[key]
            ok &= good
            print(("ok  " if good else "FAIL"), key, got, "expected", EXPECTED[key])
        wrong = holding_mismatches(rs, root)
        ok &= not wrong
        print("FAIL" if wrong else "ok  ", "holding", "the browser disagrees on " + ", ".join(wrong) if wrong else "as the browser")
    finally:
        shutil.rmtree(root, ignore_errors=True)
    print("selftest passed" if ok else "selftest FAILED")
    return ok


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(0 if selftest() else 1)
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    sys.exit(1 if any(check(Path(sys.argv[1]))) else 0)
