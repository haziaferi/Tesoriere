"""Screen axes for scoring Tesoriere's mockups in the design pass (SPEC R16, R14).

Ported 2026-12-01 from Chatelaine's tools/borrowed_axes.py, a sibling app (same type family, shapes and spacing
rhythm). Changed from the source: this header, a floor parameter on text_contrast_fails with Tesoriere's TEXT_FLOOR
(R16: 7:1, 4.5:1 for large text), and not_stock() at the end, from SisyphusFit's vl_run.py. The axis catalogue these
were chosen from stays outside the repository; design/axis-recommendations-2026-12-01.md lists the choice.
Chatelaine's rule numbers in the comments (R96) are Chatelaine's, not Tesoriere's. purpose(), tier(), TARGET_CLS and
TARGET_CTX name Chatelaine's mockup classes: a Tesoriere mockup states each control's purpose in markup
(data-purpose="family/action"), which purpose() reads first, and marks controls with role="button" where they are not
native; tier() then gives every target tier 2 (hit box only).

Inputs: a PNG render and a DOM probe JSON per screen, as written by tools/render_screens.py: a viewport
and elements with tag, cls, x, y, w, h, control, text, fs (font px), fw, color, bg, bc, bw, bs, radius, row, inList,
ctx (the part of the screen it belongs to), and for text boxes lh (line height) and words.
A private catalogue outside the repository records where each axis function comes from. Constants are the source's
unless a comment says why they changed.
Standard library only (no Pillow): a small PNG reader replaces PIL, and FIND_EDGES is reimplemented.

    python tools/borrowed_axes.py --selftest
"""
import json, math, re, struct, sys, unicodedata, zlib
from statistics import median

FLOOR_DP = 40  # owner's target floor (sources used 42 or 48)


# Inputs

def png_read(path):
    """(width, height, rows of (r, g, b) tuples) for an 8-bit RGB or RGBA PNG, not interlaced."""
    with open(path, "rb") as fh:
        data = fh.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG: %s" % path)
    pos, idat = 8, []
    while pos < len(data):
        n, typ = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        pos += 12 + n
        if typ == b"IHDR":
            w, h, depth, ctype, _, _, interlace = struct.unpack(">IIBBBBB", body[:13])
            if depth != 8 or ctype not in (2, 6) or interlace:
                raise ValueError("only 8-bit RGB/RGBA PNGs without interlacing are read: %s" % path)
        elif typ == b"IDAT":
            idat.append(body)
        elif typ == b"IEND":
            break
    bpp = 3 if ctype == 2 else 4
    raw, stride = zlib.decompress(b"".join(idat)), w * bpp
    prev, rows, i = bytearray(stride), [], 0
    for _ in range(h):
        f, line = raw[i], bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        if f == 1:
            for x in range(bpp, stride):
                line[x] = (line[x] + line[x - bpp]) & 255
        elif f == 2:
            for x in range(stride):
                line[x] = (line[x] + prev[x]) & 255
        elif f == 3:
            for x in range(stride):
                line[x] = (line[x] + ((line[x - bpp] if x >= bpp else 0) + prev[x]) // 2) & 255
        elif f == 4:
            for x in range(stride):
                a = line[x - bpp] if x >= bpp else 0
                b, c = prev[x], (prev[x - bpp] if x >= bpp else 0)
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append([tuple(line[x:x + 3]) for x in range(0, stride, bpp)])
        prev = line
    return w, h, rows


def luma(rows):
    """Pillow's convert('L'): ITU-R 601-2 in fixed point, rounded."""
    return [[(r * 19595 + g * 38470 + b * 7471 + 0x8000) >> 16 for r, g, b in row] for row in rows]


def load_probe(path):
    with open(path, encoding="utf-8") as fh:
        return json.load(fh)


def rgba(css):
    m = re.match(r"rgba?\(([^)]*)\)", css or "")
    if not m:
        return (0, 0, 0, 0)
    p = [float(v) for v in m.group(1).replace("/", ",").split(",")]
    return (p[0], p[1], p[2], p[3] if len(p) > 3 else 1.0)


def px(v):
    m = re.match(r"([\d.]+)px", v or "")
    return float(m.group(1)) if m else 0.0


def filled(e):
    return rgba(e["bg"])[3] > 0.05


def bordered(e):
    return e["bw"] > 0 and e["bs"] not in ("none", "hidden") and rgba(e["bc"])[3] > 0.05


def painted(e):
    return bool(e["text"]) or filled(e) or bordered(e)


TARGET_CLS = ("blk", "drw", "prow", "sug", "addc", "sel")  # drawn as divs or spans in the mockups, tapped like controls
TARGET_CTX = ("sugrow", "segl")  # suggestion chips and segmented choices


def is_target(e):
    return (e["control"] or any(c in e["cls"].split() for c in TARGET_CLS)
            or (e.get("ctx") in TARGET_CTX and e["tag"] == "span" and "lbl" not in e["cls"].split()))  # lbl: a label


def on_screen(probe, e):
    """Visible part of an element: inside the viewport, and inside the scrolling list for list rows."""
    w, h = probe["viewport"]
    x0, y0, x1, y1 = e["x"], e["y"], e["x"] + e["w"], e["y"] + e["h"]
    if e.get("inList"):
        lists = [l for l in probe["elements"] if "list" in l["cls"].split()]
        if lists:
            L = lists[0]
            x0, y0, x1, y1 = max(x0, L["x"]), max(y0, L["y"]), min(x1, L["x"] + L["w"]), min(y1, L["y"] + L["h"])
    x0, y0, x1, y1 = max(x0, 0), max(y0, 0), min(x1, w), min(y1, h)
    return (x0, y0, x1, y1) if x1 - x0 >= 1 and y1 - y0 >= 1 else None


# Axis 2: lines visible

def rows_visible(probe, row_cls=("ln", "it", "prow")):
    """Rows wholly inside the content area (the scrolling list, or the viewport)."""
    rows = [e for e in probe["elements"] if set(e["cls"].split()) & set(row_cls)]
    if not rows:  # a plain text box: its text lines that fit (Chatelaine's control variant)
        boxes = [e for e in probe["elements"] if e["tag"] == "textarea" and on_screen(probe, e)]
        if boxes:
            b = on_screen(probe, boxes[0])
            return min(len([t for t in boxes[0]["text"].split("\n") if t.strip()]), int((b[3] - b[1]) / boxes[0]["lh"] + 1e-6))
        return 0
    lists = [l for l in probe["elements"] if "list" in l["cls"].split()]
    top, bot = (lists[0]["y"], lists[0]["y"] + lists[0]["h"]) if lists else (0, probe["viewport"][1])
    return sum(1 for r in rows if r["y"] >= top - 0.5 and r["y"] + r["h"] <= bot + 0.5)


# Axis 3: mis-tap risk

def tier(e):
    cls = e["cls"].split()
    return 1 if "save" in cls else 3 if ({"addw", "sug", "addc"} & set(cls) or e.get("ctx") == "sugrow") else 2


def target_size_tiered(probe, floor=FLOOR_DP):
    """Target size: s = min(min(1, hit/floor)^2, min(1, vis/V)^2), T1 V = 56, T3 V = 40, T2 hit only; mean over targets.
    Floor 40 dp (owner) instead of 42. A glyph-only control (no fill, no border) is drawn as large as its font size."""
    scores = []
    for e in probe["elements"]:
        if not is_target(e) or not on_screen(probe, e):
            continue
        hit = min(e["w"], e["h"])
        vis = hit if (filled(e) or bordered(e)) else min(hit, e["fs"])
        s = min(1, hit / floor) ** 2
        V = {1: 56, 3: 40}.get(tier(e))
        if V:
            s = min(s, min(1, vis / V) ** 2)
        scores.append(s)
    return sum(scores) / len(scores) if scores else 1.0


def _gap(a, b):
    dx = max(a[0], b[0]) - min(a[2], b[2])
    dy = max(a[1], b[1]) - min(a[3], b[3])
    return dx, dy


def target_spacing(probe):
    """Target spacing: adjacent pairs (overlapping on one axis, gap < 16 dp on the other) are tight when the gap is
    under 8 dp with a T3 target in the pair, or when hit boxes overlap by more than 1 dp^2. Score 100 * (1 - tight/pairs)."""
    T = [(on_screen(probe, e), tier(e)) for e in probe["elements"] if is_target(e) and on_screen(probe, e)]
    pairs = tight = 0
    for i in range(len(T)):
        for j in range(i + 1, len(T)):
            (a, ta), (b, tb) = T[i], T[j]
            dx, dy = _gap(a, b)
            if dx < 0 and dy < 0:
                pairs += 1
                tight += (-dx) * (-dy) > 1
            elif (dx < 0 <= dy < 16) or (dy < 0 <= dx < 16):
                pairs += 1
                tight += max(dx, dy) < (8 if 3 in (ta, tb) else 0)
    return 100.0 * (1 - tight / pairs) if pairs else 100.0


def _p_in(mu, lo, hi, s):
    cdf = lambda v: 0.5 * (1 + math.erf((v - mu) / (s * math.sqrt(2))))
    return cdf(hi) - cdf(lo)


def aim_risk(probe, sigma=19.0, destructive=("x",)):
    """Aim risk: a tap aimed at a target's centre scatters as a round Gaussian (sigma 19 dp, the source's
    distracted-use value); risk = probability it lands on a destructive target. Mean over the non-destructive targets
    of the list rows (the source scored one aimed target; Chatelaine aims at every control on a line)."""
    els = [e for e in probe["elements"] if is_target(e) and on_screen(probe, e)]
    bad = [on_screen(probe, e) for e in els if set(e["cls"].split()) & set(destructive)]
    aimed = [on_screen(probe, e) for e in els if e["row"] >= 0 and not set(e["cls"].split()) & set(destructive)]
    if not aimed:
        return 0.0
    risks = []
    for a in aimed:
        cx, cy = (a[0] + a[2]) / 2, (a[1] + a[3]) / 2
        risks.append(sum(_p_in(cx, b[0], b[2], sigma) * _p_in(cy, b[1], b[3], sigma) for b in bad))
    return sum(risks) / len(risks)


# Axes 4 and 5: choices, crowding

def row_targets(probe):
    """Mean targets per list row, the owner's 'choices per line' (the source reports the max)."""
    by = {}
    for e in probe["elements"]:
        if e["row"] >= 0 and is_target(e):
            by[e["row"]] = by.get(e["row"], 0) + 1
    return sum(by.values()) / len(by) if by else 0.0


def crowding(probe):
    """Crowding: score = 1 - (targets on screen per 100 px of height) / 6."""
    n = sum(1 for e in probe["elements"] if is_target(e) and on_screen(probe, e))
    return max(0.0, 1 - (n / (probe["viewport"][1] / 100)) / 6)


# Axis 6: hierarchy

def type_role_ladder(probe, roles, pairs):
    """Type role ladder: pair (a, b) holds if min font size of role a > max font size of role b + 0.01.
    roles: name -> predicate(element); pairs: [(a, b)]. Score = share of evaluable pairs holding."""
    size = {r: [e["fs"] for e in probe["elements"] if f(e) and on_screen(probe, e)] for r, f in roles.items()}
    held = n = 0
    for a, b in pairs:
        if size.get(a) and size.get(b):
            n += 1
            held += min(size[a]) > max(size[b]) + 0.01
    return held / n if n else 1.0


def tau_b(x, y):
    """Kendall tau-b with ties."""
    c = d = tx = ty = 0
    for i in range(len(x)):
        for j in range(i + 1, len(x)):
            dx, dy = x[i] - x[j], y[i] - y[j]
            if dx == 0 and dy == 0:
                continue
            if dx == 0:
                tx += 1
            elif dy == 0:
                ty += 1
            elif dx * dy > 0:
                c += 1
            else:
                d += 1
    den = math.sqrt((c + d + tx) * (c + d + ty))
    return (c - d) / den if den else 0.0


def mass_order(probe, L, roles, ranking):
    """Visual mass follows importance, adapted: each role's visual mass is the summed |luma - ground| over the pixels its
    elements own (ground = modal of 32 luma bins; smaller boxes own their pixels over the boxes they sit in). An element
    that plays several roles (one text box holding name, count and 'about') gives each the same mass, so those roles tie.
    Kendall tau-b between importance and mass, scaled to 0..100. The source's coherence term is not ported."""
    h, w = len(L), len(L[0])
    hist = [0] * 32
    for row in L:
        for v in row:
            hist[v >> 3] += 1
    ground = hist.index(max(hist)) * 8 + 4
    owner = [[-1] * w for _ in range(h)]
    boxes = []
    for i, e in enumerate(probe["elements"]):
        b = on_screen(probe, e)
        rs = [r for r in ranking if roles[r](e)]
        if b and rs:
            boxes.append(((b[2] - b[0]) * (b[3] - b[1]), i, b, rs))
    for _, i, b, _ in sorted(boxes, reverse=True):  # big first, small boxes take their pixels over
        for y in range(int(b[1]), int(b[3])):
            orow = owner[y]
            for x in range(int(b[0]), int(b[2])):
                orow[x] = i
    emass = {}
    for y in range(h):
        for x in range(w):
            i = owner[y][x]
            if i >= 0:
                emass[i] = emass.get(i, 0) + abs(L[y][x] - ground)
    mass = {r: 0 for r in ranking}
    for _, i, _, rs in boxes:
        for r in rs:
            mass[r] += emass.get(i, 0)
    present = [r for r in ranking if mass[r] > 0]
    if len(present) < 2:
        return 100.0
    return 50.0 * (tau_b([-ranking.index(r) for r in present], [mass[r] for r in present]) + 1)


# Axis 7: harmony

def painted_leaves(probe):
    els = [(e, on_screen(probe, e)) for e in probe["elements"] if painted(e) and on_screen(probe, e)]
    out = []
    for i, (e, b) in enumerate(els):
        inner = any(j != i and c[0] >= b[0] and c[1] >= b[1] and c[2] <= b[2] and c[3] <= b[3] and c != b
                    for j, (_, c) in enumerate(els))
        if not inner:
            out.append((e, tuple(round(v) for v in b)))
    return out


def gaps_below(probe):
    """For each painted leaf with a leaf below it sharing part of its span, the vertical gap to the nearest one."""
    leaves = [b for _, b in painted_leaves(probe)]
    out = []
    for a in leaves:
        below = [b[1] for b in leaves if b[1] >= a[3] and min(a[2], b[2]) > max(a[0], b[0])]
        if below:
            out.append(min(below) - a[3])
    return out


def gap_rhythm(probe):
    """Gap rhythm: vertical gaps from each painted leaf to the nearest leaf below sharing part of its span; keep 0 < g <= 48;
    score = share on the 4 dp grid * min(1, 5 / distinct gaps)."""
    gaps = [g for g in gaps_below(probe) if 0 < g <= 48]
    if not gaps:
        return 1.0
    return sum(g % 4 == 0 for g in gaps) / len(gaps) * min(1, 5 / len(set(gaps)))


def alignment_edges(probe):
    """Alignment edges: distinct left and right edges of the painted blocks on screen (2 px rounding), minus 2."""
    leaves = [b for _, b in painted_leaves(probe)]
    return len({round(b[0] / 2) * 2 for b in leaves}) + len({round(b[2] / 2) * 2 for b in leaves}) - 2


def type_size_sprawl(probe):
    """Type size sprawl: distinct font sizes of text on screen (sprawl above 7)."""
    return len({round(e["fs"], 2) for e in probe["elements"] if e["text"] and on_screen(probe, e)})


def radius_language(probe):
    """Radius language: distinct corner radii of painted elements on screen (sprawl above 4)."""
    return len({round(px(e["radius"]), 2) for e in probe["elements"] if (filled(e) or bordered(e)) and on_screen(probe, e)})


def column_stray(probe, name_first):
    """Column stray, adapted: max - min of where each line's name starts (the source took the first text leaf; on
    Identify that is the count or 'about', so the name's first box is used). name_first: predicate for name boxes."""
    xs = {}
    for e in probe["elements"]:
        if e["row"] >= 0 and name_first(e) and on_screen(probe, e):
            xs[e["row"]] = min(xs.get(e["row"], 1e9), e["x"])
    return (max(xs.values()) - min(xs.values())) if len(xs) > 1 else 0.0


# Axis 8: consistency across phases
# SPEC R96: consistency means the same look for the same purpose. Controls with different purposes earn nothing for
# looking alike; a resemblance counts against the screen (look_alikes). So components are grouped by purpose, not by
# class: the sources grouped 'about' with the word chips because both were chips.

def purpose(e):
    """(family, action) of a tappable or chip-like element, or None. Families gather what a line's parts are about:
    keep (the tick), count (number, - and +, 'about'), name (words, adding and removing a word), and off the lines the
    list bar, Save, the tools row and the header. A stage 2 page states it in markup (data-purpose), which wins."""
    if e.get("purpose"):
        fam, _, act = e["purpose"].partition("/")
        return (fam, act or fam)
    c, ctx, t = set(e["cls"].split()), e.get("ctx"), e["text"].strip()
    if "tick" in c:
        return ("keep", "keep")
    if "num" in c:
        return ("count", "number")
    if c & {"ab", "abt"}:
        return ("count", "about")
    if "x" in c and ctx in ("ab", "ln"):  # the x beside 'about' (a word's x sits in its chip, ctx 'w')
        return ("count", "drop about")
    if ctx == "step" and e["control"]:
        return ("count", {"+": "more", "−": "less"}.get(t, t))
    if "addw" in c:
        return ("name", "add word")
    if "x" in c and ctx == "w":
        return ("name", "remove word")
    if "w" in c or "name" in c or (ctx == "w" and e["tag"] == "input"):
        return ("name", "word")
    if "sum" in c:  # a line shown as text that opens when tapped
        return ("line", "open")
    if ctx == "fam" and c & {"chip", "x"}:  # Catalogue's kind, function and pertinence chips
        return ("category", "add" if "addc" in c else "suggestion" if "sug" in c else "remove" if "x" in c else "tag")
    if "bbtn" in c:
        return ("save", "save") if "save" in c else ("list", t)
    if "tbtn" in c:
        return ("tools", t)
    if "thumb" in c:
        return ("header", "photo")
    if "icon" in c:
        return ("header", "icon")
    if e["tag"] == "textarea":  # D's plain text box: its height is the room left above the keyboard
        return ("text box", "text")
    if is_target(e):
        return ("other " + (ctx or e["tag"]), t.split("\n")[0][:20])
    return None


def kind_of(e):
    p = purpose(e)
    return "/".join(p) if p else None


def _labelled(els, e):
    """True when e carries a label longer than one glyph, its own text or a text element drawn inside it (a word
    chip holds its word in a child span)."""
    if len(e["text"].strip()) > 1:
        return True
    return any(a is not e and not a["control"] and len(a["text"].strip()) > 1 and a["x"] >= e["x"] - 0.5
               and a["y"] >= e["y"] - 0.5 and a["x"] + a["w"] <= e["x"] + e["w"] + 0.5
               and a["y"] + a["h"] <= e["y"] + e["h"] + 0.5 for a in els)


def _size_groups(probes):
    """{kind: (labelled, [(probe index, element)])}: a kind is labelled when any instance is, and its width then
    follows the label, so only its height is compared."""
    inst = {}
    for i, p in enumerate(probes):
        for e in p["elements"]:
            k = kind_of(e)
            if k and k != "text box/text" and on_screen(p, e):  # a text box fills what the keyboard leaves
                labelled, xs = inst.setdefault(k, [False, []])
                inst[k][0] = labelled or _labelled(p["elements"], e)
                xs.append((i, e))
    return {k: (lab, xs) for k, (lab, xs) in inst.items()}


def size_consistency(probes):
    """Size consistency over the phases of one flow: each instance's hit box against its kind's median, width and
    height, or height only for a labelled kind. Score = mean(max(0, 1 - rel)). Kinds are purposes (purpose()), not
    the source's class groups."""
    scores = []
    for labelled, xs in _size_groups(probes).values():
        wm, hm = median(e["w"] for _, e in xs), median(e["h"] for _, e in xs)
        for _, e in xs:
            rel = abs(e["h"] - hm) / hm
            if not labelled:
                rel = max(rel, abs(e["w"] - wm) / wm)
            scores.append(max(0.0, 1 - rel))
    return sum(scores) / len(scores) if scores else 1.0


def size_outliers(probes, names, tol=1.0):
    """SPEC R96's size check: every instance within tol px of its kind's median (height, and width for a kind without
    a label). names: one screen name per probe. Returns sorted ['kind on screen: w x h, median w x h']."""
    out = set()
    for k, (labelled, xs) in _size_groups(probes).items():
        wm, hm = median(e["w"] for _, e in xs), median(e["h"] for _, e in xs)
        for i, e in xs:
            if abs(e["h"] - hm) > tol or (not labelled and abs(e["w"] - wm) > tol):
                out.add(f"{k} on {names[i]}: {e['w']:.0f}x{e['h']:.0f}, median {wm:.0f}x{hm:.0f}")
    return sorted(out)


def token_count(probes):
    """Looks per purpose across the flow: for each purpose (purpose()), distinct heights + radii + font sizes beyond the
    first, summed; plus |vertical gaps 0 < g < 80| (spacing rhythm, as the source). Lower is more consistent. Unlike the
    source's flat count of heights, radii and sizes, two purposes sharing a height or radius earn nothing."""
    looks, gaps = {}, set()
    for p in probes:
        for e in p["elements"]:
            k = kind_of(e)
            if k and on_screen(p, e):
                s = looks.setdefault(k, (set(), set(), set()))
                s[0].add(round(e["h"]))
                s[1].add(round(px(e["radius"]), 1))
                if e["text"]:
                    s[2].add(round(e["fs"], 1))
        gaps |= {g for g in gaps_below(p) if 0 < g < 80}
    return sum(max(0, len(v) - 1) for s in looks.values() for v in s) + len(gaps)


DE_APART = 10.0  # CIEDE2000 between two fills or edges for them to read as different at a glance: the floor a colour
                 # skill uses for a fill to show against its surface
CVD = {  # Vienot, Brettel & Mollon (1999) in linear sRGB
    "protan": ((0.170556992, 0.829443014, 0.0), (0.170556991, 0.829443008, 0.0), (-0.004517144, 0.004517144, 1.0)),
    "deutan": ((0.331066083, 0.668933917, 0.0), (0.331066112, 0.668933888, 0.0), (-0.027727502, 0.027727502, 1.0)),
}


def delta_e_2000(lab1, lab2):
    """CIE dE2000 (Sharma, Wu & Dalal 2005)."""
    L1, a1, b1 = lab1
    L2, a2, b2 = lab2
    Cbar = (math.hypot(a1, b1) + math.hypot(a2, b2)) / 2
    G = 0.5 * (1 - math.sqrt(Cbar ** 7 / (Cbar ** 7 + 25 ** 7))) if Cbar > 0 else 0.0
    a1p, a2p = (1 + G) * a1, (1 + G) * a2
    C1p, C2p = math.hypot(a1p, b1), math.hypot(a2p, b2)
    hue = lambda ap, bp: 0.0 if abs(ap) < 1e-12 and abs(bp) < 1e-12 else math.degrees(math.atan2(bp, ap)) % 360
    h1p, h2p = hue(a1p, b1), hue(a2p, b2)
    dLp, dCp = L2 - L1, C2p - C1p
    if C1p * C2p < 1e-12:
        dhp = 0.0
    elif abs(h2p - h1p) <= 180:
        dhp = h2p - h1p
    else:
        dhp = h2p - h1p - 360 if h2p - h1p > 180 else h2p - h1p + 360
    dHp = 2 * math.sqrt(C1p * C2p) * math.sin(math.radians(dhp) / 2)
    Lbarp, Cbarp = (L1 + L2) / 2, (C1p + C2p) / 2
    if C1p * C2p < 1e-12:
        hbarp = h1p + h2p
    elif abs(h1p - h2p) <= 180:
        hbarp = (h1p + h2p) / 2
    else:
        hbarp = (h1p + h2p + 360) / 2 if h1p + h2p < 360 else (h1p + h2p - 360) / 2
    T = (1 - 0.17 * math.cos(math.radians(hbarp - 30)) + 0.24 * math.cos(math.radians(2 * hbarp))
         + 0.32 * math.cos(math.radians(3 * hbarp + 6)) - 0.20 * math.cos(math.radians(4 * hbarp - 63)))
    dtheta = 30 * math.exp(-(((hbarp - 275) / 25) ** 2))
    Rc = 2 * math.sqrt(Cbarp ** 7 / (Cbarp ** 7 + 25 ** 7)) if Cbarp > 0 else 0.0
    SL = 1 + 0.015 * (Lbarp - 50) ** 2 / math.sqrt(20 + (Lbarp - 50) ** 2)
    SC, SH, RT = 1 + 0.045 * Cbarp, 1 + 0.015 * Cbarp * T, -math.sin(math.radians(2 * dtheta)) * Rc
    return math.sqrt((dLp / SL) ** 2 + (dCp / SC) ** 2 + (dHp / SH) ** 2 + RT * (dCp / SC) * (dHp / SH))


def _cvd(rgb, kind):
    de = lambda c: 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055
    v = [_lin(c / 255) for c in rgb]
    return tuple(255 * de(min(1.0, max(0.0, sum(CVD[kind][i][j] * v[j] for j in range(3))))) for i in range(3))


def colour_apart(c1, c2):
    """Worst dE2000 of two sRGB colours (0-255) in normal, protan and deutan vision, as the colour skill's chart mode."""
    lab = lambda c: _lab(*(v / 255 for v in c))
    return min(delta_e_2000(lab(a), lab(b)) for a, b in [(c1, c2)] + [(_cvd(c1, k), _cvd(c2, k)) for k in CVD])


def chrome(e, surface):
    """(fill, edge, radius, height) of an element as seen on its surface: fill None when it does not show against the
    surface (dE < DE_APART), edge (style, colour) or None."""
    f = _over(rgba(e["bg"]), surface)[:3] if filled(e) else None
    if f is not None and colour_apart(f, surface[:3]) < DE_APART:
        f = None
    edge = (e["bs"], _over(rgba(e["bc"]), surface)[:3]) if bordered(e) else None
    return f, edge, px(e["radius"]), e["h"]


def looks_alike(a, b, surface):
    """Two elements look alike when nothing in their chrome tells them apart: fill, edge style and colour, corner radius
    (within 3 px) and height (within 4 px). Ink colour and label are left out: 'about' beside the word chips differed in
    both and still read as one more word to the owner."""
    fa, ea, ra, ha = chrome(a, surface)
    fb, eb, rb, hb = chrome(b, surface)
    same_fill = (fa is None and fb is None) or (fa is not None and fb is not None and colour_apart(fa, fb) < DE_APART)
    same_edge = (ea is None and eb is None) or (ea is not None and eb is not None and ea[0] == eb[0]
                                                and colour_apart(ea[1], eb[1]) < DE_APART)
    return same_fill and same_edge and abs(ra - rb) <= 3 and abs(ha - hb) <= 4


def _holder(els, e):
    """The smallest painted box around e in the same line (a chip around its x, a group's outline around its buttons),
    or None: the probe has no tree, so boxes are matched by containment."""
    best = None
    for a in els:
        if a is e or a["row"] != e["row"] or not (filled(a) or bordered(a)) or set(a["cls"].split()) & {"ln", "list"}:
            continue
        if a["x"] <= e["x"] + 0.5 and a["y"] <= e["y"] + 0.5 and a["x"] + a["w"] >= e["x"] + e["w"] - 0.5 \
                and a["y"] + a["h"] >= e["y"] + e["h"] - 0.5 and (a["w"], a["h"]) != (e["w"], e["h"]):
            if best is None or a["w"] * a["h"] < best["w"] * best["h"]:
                best = a
    return best


def label_tokens(t):
    """What a label says it does, lower case: its action symbols and its first word ('+ Add' -> {'+', 'add'}).
    Later words name places and things ('Save to Top drawer' beside the 'Top drawer' crumb is meant), and separators
    such as '›' and '·' say nothing (only maths and other symbols count: + − × ≈ ✓ ✎)."""
    toks = re.findall(r"\w+|[^\w\s]", t.lower())
    words = [w for w in toks if w[0].isalnum() or w[0] == "_"]
    return {w for w in toks if not w[0].isalnum() and unicodedata.category(w[0]) in ("Sm", "So")} | set(words[:1])


def look_alikes(probe, surface=None, skip=lambda e: False):
    """Pairs of elements with different purposes that a glance could confuse, on one screen:
    'chrome' when two parts of the same line (or of the same bar) look alike (looks_alike), each with what holds it
    (an x in a chip, a button in an outlined group: a shared outline groups, so the holder is compared too), and
    'label' when a control shares a word or symbol with another element anywhere ('+' for one more and '+' for add a
    word). Each pair of
    purposes counts once per screen, however many lines repeat it. skip: elements left out (the phone's own controls).
    Returns sorted [(kind, purpose a, purpose b)]."""
    els = [e for e in probe["elements"] if purpose(e) and not skip(e) and on_screen(probe, e)]
    if surface is None:
        root = next((e for e in probe["elements"] if filled(e)), None)
        surface = rgba(root["bg"]) if root else (255.0, 255.0, 255.0, 1.0)
    held = {id(e): _holder(probe["elements"], e) for e in els if e["row"] >= 0}

    def alike(a, b):
        if not looks_alike(a, b, surface):
            return False
        ha, hb = held.get(id(a)), held.get(id(b))
        if ha is None or hb is None:
            return ha is None and hb is None
        return looks_alike(ha, hb, surface)

    out = set()
    for i, a in enumerate(els):
        pa = purpose(a)
        for b in els[i + 1:]:
            pb = purpose(b)
            if pa[0] == pb[0]:
                continue  # one family: its members are told apart by their labels (- and +)
            key = tuple(sorted(["/".join(pa), "/".join(pb)]))
            together = (a["row"] >= 0 and a["row"] == b["row"]) or (a["row"] < 0 and b["row"] < 0
                                                                     and a.get("ctx") == b.get("ctx"))
            if together and alike(a, b):
                out.add(("chrome",) + key)
            if (a["control"] or b["control"]) and label_tokens(a["text"]) & label_tokens(b["text"]):
                out.add(("label",) + key)
    return sorted(out)


# Axis 9: calm register

def edge_density(L, ring=True):
    """Clutter: share of pixels >= 40 after PIL FIND_EDGES (kernel 8 centre, -1 around, clipped 0..255).
    ring=True copies PIL: the 1 px outer ring is left unfiltered, so a light page counts it as edges
    (+(2(W+H)-4)/(W*H)); ring=False is the corrected inner variant, the one scored."""
    h, w = len(L), len(L[0])
    n = 0
    for y in range(1, h - 1):
        r0, r1, r2 = L[y - 1], L[y], L[y + 1]
        for x in range(1, w - 1):
            v = 8 * r1[x] - (r0[x - 1] + r0[x] + r0[x + 1] + r1[x - 1] + r1[x + 1] + r2[x - 1] + r2[x] + r2[x + 1])
            n += v >= 40
    if ring:
        border = [v for v in L[0]] + [v for v in L[-1]] + [L[y][0] for y in range(1, h - 1)] + [L[y][-1] for y in range(1, h - 1)]
        return (n + sum(v >= 40 for v in border)) / (w * h)
    return n / ((w - 2) * (h - 2))


def _lin(c):
    """sRGB channel 0..1 to linear light."""
    return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4


def _lab(r, g, b):
    R, G, B = _lin(r), _lin(g), _lin(b)
    X = (0.4124 * R + 0.3576 * G + 0.1805 * B) / 0.95047
    Y = 0.2126 * R + 0.7152 * G + 0.0722 * B
    Z = (0.0193 * R + 0.1192 * G + 0.9505 * B) / 1.08883
    f = lambda t: t ** (1 / 3) if t > 0.008856 else 7.787 * t + 16 / 116
    return 116 * f(Y) - 16, 500 * (f(X) - f(Y)), 200 * (f(Y) - f(Z))


def colour_census(w, h, rows, work_max=200):
    """Colour census: box-filter to at most 200 px a side, 16 levels per channel; significant colours are
    bins with >= 0.5% of pixels; mean chroma = count-weighted CIELab chroma of the 24 commonest bins (bin value k/15)."""
    step = max(1, math.ceil(max(w, h) / work_max))
    bins = {}
    for y0 in range(0, h - step + 1, step):
        for x0 in range(0, w - step + 1, step):
            s = [0, 0, 0]
            for y in range(y0, y0 + step):
                for x in range(x0, x0 + step):
                    p = rows[y][x]
                    s[0] += p[0]; s[1] += p[1]; s[2] += p[2]
            n = step * step
            k = tuple(int(c / n / 255 * 15) for c in s)
            bins[k] = bins.get(k, 0) + 1
    total = sum(bins.values())
    significant = sum(1 for c in bins.values() if c / total >= 0.005)
    top = sorted(bins.items(), key=lambda kv: -kv[1])[:24]
    chroma = [(math.hypot(*_lab(*(v / 15 for v in k))[1:]), c) for k, c in top]
    mean_chroma = sum(ch * c for ch, c in chroma) / sum(c for _, c in chroma)
    return significant, mean_chroma


def decorations(probe):
    """Decorations: glyph labels (a symbol character, or non-alphanumeric above U+2190) + bordered
    frames + max(0, distinct fill colours - 6), on screen."""
    def glyph(t):
        return any(unicodedata.category(ch) in ("So", "Sk") or (ord(ch) > 0x2190 and not ch.isalnum()) for ch in t)
    vis = [e for e in probe["elements"] if on_screen(probe, e)]
    fills = {e["bg"] for e in vis if filled(e)}
    return sum(1 for e in vis if e["text"] and glyph(e["text"])) + sum(1 for e in vis if bordered(e)) + max(0, len(fills) - 6)


# Checks: text contrast

def _lum(c):
    return 0.2126 * _lin(c[0] / 255) + 0.7152 * _lin(c[1] / 255) + 0.0722 * _lin(c[2] / 255)


def _over(top, under):
    a = top[3]
    return tuple(top[k] * a + under[k] * (1 - a) for k in range(3)) + (1.0,)


TEXT_FLOOR = (7.0, 4.5)  # Tesoriere, owner 2026-12-01: WCAG AAA (normal, large); Chatelaine's source used (4.5, 3.0)


def text_in_view(probe, e):
    """The part of e's text a reader can see, (x0, y0, x1, y1), or None when none of it is: its text box inside the
    clip of its overflow ancestors and the viewport, as render_screens records them. A probe without them falls back
    to the element's box inside the viewport and the list (on_screen)."""
    if e.get("clip") is None:
        return on_screen(probe, e)
    x0, y0, x1, y1 = e.get("tbox") or (e["x"], e["y"], e["x"] + e["w"], e["y"] + e["h"])
    c = e["clip"]
    x0, y0, x1, y1 = max(x0, c[0]), max(y0, c[1]), min(x1, c[2]), min(y1, c[3])
    return (x0, y0, x1, y1) if x1 - x0 >= 1 and y1 - y0 >= 1 else None


def text_contrast_fails(probe, skip=lambda e: False, floor=(4.5, 3.0)):
    """Rendered text contrast: every visible text's colour (alpha composited) against its effective background
    meets 4.5:1, or 3:1 for large text (24 px, or 18.66 px at weight >= 700). Only the part of the text in view is
    measured (text_in_view): text scrolled out of its list or clipped by any overflow ancestor is not, and text
    partly in view is, against what lies behind that part. The background is the filled elements that contain it and
    come before it in document order (its ancestors, as the probe has no tree) and the text's own element, composited
    from the outermost in. Returns [(text, ratio, need)] for the failures."""
    els = probe["elements"]
    fails = []
    for i, e in enumerate(els):
        if not e["text"] or skip(e) or rgba(e["color"])[3] < 0.05:
            continue  # a fully transparent glyph is hidden on purpose (an unticked box's check)
        b = text_in_view(probe, e)
        if b is None:
            continue
        bg = (255.0, 255.0, 255.0, 1.0)
        for a in els[:i + 1]:
            if filled(a) and a["x"] <= b[0] + 0.5 and a["y"] <= b[1] + 0.5 and a["x"] + a["w"] >= b[2] - 0.5 \
                    and a["y"] + a["h"] >= b[3] - 0.5:
                bg = _over(rgba(a["bg"]), bg)
        fg = _over(rgba(e["color"]), bg)
        l1, l2 = sorted((_lum(fg), _lum(bg)), reverse=True)
        ratio = (l1 + 0.05) / (l2 + 0.05)
        large = e["fs"] >= 24 or (e["fs"] >= 18.66 and int(e["fw"]) >= 700)
        need = floor[1] if large else floor[0]
        if ratio < need - 1e-6:
            fails.append((e["text"][:20], round(ratio, 2), need))
    return fails


# Axis 10: phone and PC alike

def phone_pc_parity(phone, pc, row_cls=("ln",), parts=False):
    """Same on both sizes, adapted: elements present on one size only, by component kind (|n_phone - n_pc| / max), plus
    the share of list rows laid out differently (wrapping onto more lines on one size). The slope term does not apply."""
    def kinds(p):  # the header differs by design on the PC (photo always shown, no back arrow), so only the editor counts
        out = {}
        for e in p["elements"]:
            if e["control"] and e.get("ctx") not in ("ph-top", "pc-top", "title") and "thumb" not in e["cls"].split():
                k = tuple(sorted(e["cls"].split())) or (e["tag"],)
                out[k] = out.get(k, 0) + 1
        return out
    a, b = kinds(phone), kinds(pc)
    keys = set(a) | set(b)
    marks = sum(abs(a.get(k, 0) - b.get(k, 0)) / max(a.get(k, 0), b.get(k, 0), 1) for k in keys) / max(1, len(keys))

    def lines(p):
        rows = [e for e in p["elements"] if set(e["cls"].split()) & set(row_cls)]
        if not rows:
            return []
        base = min(r["h"] for r in rows)
        return [round(r["h"] / base) for r in rows]
    la, lb = lines(phone), lines(pc)
    # a row on one size only counts as laid out differently
    n = max(len(la), len(lb))
    wraps = (sum(x != y for x, y in zip(la, lb)) + abs(len(la) - len(lb))) / n if n else 0.0
    return (marks, wraps) if parts else marks + wraps


# Boldness (R14): measured not-stock, from SisyphusFit vl_run.py:15-18, 41-94 (2026-10-27)

M3_TOKENS = [0, 4, 8, 12, 16, 28]  # Material 3's documented corner tokens, dp; full (pill) is checked apart

STOCK_JS = r"""((sel) => {
  const out = [];
  for (const e of document.querySelectorAll(sel)) {
    const r = e.getBoundingClientRect();
    if (r.width < 4 || r.height < 4 || r.bottom < 0 || r.top > innerHeight) continue;
    const s = getComputedStyle(e);
    if (s.visibility === 'hidden' || s.display === 'none') continue;
    const bg = s.backgroundColor, bw = parseFloat(s.borderTopWidth) || 0;
    const shadow = s.boxShadow === 'none' ? '' : s.boxShadow;
    if ((bg === 'rgba(0, 0, 0, 0)' || bg === 'transparent') && !bw && !shadow) continue;   // nothing drawn
    out.push({w: r.width, h: r.height,
              radii: [s.borderTopLeftRadius, s.borderTopRightRadius, s.borderBottomRightRadius, s.borderBottomLeftRadius],
              clip: s.clipPath, mask: s.webkitMaskImage || s.maskImage || 'none', border: bw,
              insets: (shadow.match(/inset/g) || []).length});
  }
  return out;
})(%s)"""
"""Evaluate STOCK_JS % json.dumps(selector) in the page; the source listed its drawn classes, a Tesoriere mockup marks
them with data-drawn, so the default selector is '[data-drawn]'. The source cut at 780 px; this cuts at the viewport."""


def _radius(v, w, h):
    """'12px' or '12px 9px' or '50%': the corner's two radii in px."""
    parts = v.split()
    return [float(p[:-1]) / 100 * (w if i == 0 else h) if p.endswith("%") else float(p[:-2]) for i, p in
            enumerate(parts + parts[:1] if len(parts) == 1 else parts)]


def is_stock(el, tokens=M3_TOKENS):
    """Stock: no clip or mask, circular corners all within 1 px, a token radius (within 2 px) or full, at most one
    outline (inset shadows plus a border)."""
    if el["clip"] != "none" or el["mask"] != "none":
        return False
    rs = [_radius(v, el["w"], el["h"]) for v in el["radii"]]
    if any(abs(a - b) > 1 for a, b in rs):  # elliptical corner: not a token
        return False
    flat = [a for a, _ in rs]
    if max(flat) - min(flat) > 1:  # uneven corners
        return False
    r = min(flat[0], min(el["w"], el["h"]) / 2)
    full = r >= min(el["w"], el["h"]) / 2 - 1
    if not full and min(abs(r - t) for t in tokens) > 2:
        return False
    return el["insets"] + (1 if el["border"] else 0) <= 1


def not_stock(elements, tokens=M3_TOKENS):
    """1 - the share of drawn elements whose shape is stock; higher is bolder. The source combined it with a blind judged
    'character' rating (0.7 judged + 0.3 this, or half and half). For the PC build, pass the desktop framework's
    corner tokens as well: they are not listed here because they were not checked against its documentation."""
    st = [is_stock(e, tokens) for e in elements]
    return 1 - sum(st) / len(st) if st else 1.0


# Self-test: hand cases

def _el(**k):
    base = dict(tag="button", cls="", x=0, y=0, w=40, h=40, control=True, text="", fs=16, fw="400", color="rgb(0, 0, 0)",
                bg="rgba(0, 0, 0, 0)", bc="rgb(0, 0, 0)", bw=1, bs="solid", radius="10px", row=-1, inList=False)
    base.update(k)
    return base


def selftest():
    ok = True

    def check(name, got, want, tol=1e-4):
        nonlocal ok
        good = abs(got - want) <= tol
        ok &= good
        print(("ok  " if good else "FAIL"), name, round(got, 4), "expected", want)

    P = lambda els, vp=(412, 860): {"viewport": list(vp), "elements": els}
    # target size, the source's hand cases (42x42 -> 1.0, 41x41 -> 0.9529 at floor 42)
    check("r_targets 41x41 at floor 42", target_size_tiered(P([_el(w=41, h=41)]), floor=42), 0.9529)
    check("r_targets 40x40 at floor 40", target_size_tiered(P([_el()])), 1.0)
    check("r_targets 39x39 at floor 40", target_size_tiered(P([_el(w=39, h=39)])), (39 / 40) ** 2)
    # crowding hand case: 39 controls on 780 px -> 1 - 5/6
    check("crowding 39 on 780", crowding(P([_el(y=i * 10, h=5, w=5) for i in range(39)], (412, 780))), 1 - 5 / 6)
    # size consistency hand case: widths 200 and 100 (median 150) -> mean(1 - 50/150, 1 - 50/150) = 0.6667
    check("c_size 200/100", size_consistency([P([_el(cls="tick", w=200, h=40), _el(cls="tick", w=100, h=40)])]), 0.6667)
    # aim risk: aimed box far away -> 0; a destructive box of 40 dp centred on the aim with sigma 19 -> erf(20/(19 sqrt2))^2
    near = P([_el(cls="tick", row=0), _el(cls="x", row=0)])
    check("aim_risk same centre", aim_risk(near), math.erf(20 / (19 * math.sqrt(2))) ** 2)
    far = P([_el(cls="tick", row=0), _el(cls="x", row=0, x=360)])
    check("aim_risk far", aim_risk(far), 0.0, 1e-3)
    # edge density: a flat light page has no inner edges; PIL's unfiltered ring adds 2(W+H)-4 pixels
    flat = [[240] * 20 for _ in range(10)]
    check("edges flat inner", edge_density(flat, ring=False), 0.0)
    check("edges flat ring", edge_density(flat, ring=True), (2 * (20 + 10) - 4) / 200)
    # a single bright pixel in a dark field: centre 8*255 and its 8 neighbours each 0 -> only the centre counts
    dot = [[0] * 5 for _ in range(5)]
    dot[2][2] = 255
    check("edges one dot", edge_density(dot, ring=False), 1 / 9)
    # alignment: two boxes sharing left and right edges -> 0 extra edges
    al = P([_el(control=False, text="a", x=10, w=100, y=0), _el(control=False, text="b", x=10, w=100, y=60)])
    check("alignment shared", alignment_edges(al), 0)
    # gaps: leaves 40 tall at y = 0, 48, 96 -> gaps 8, 8 on the grid, 1 distinct -> 1.0
    gp = P([_el(control=False, text="a", y=0), _el(control=False, text="b", y=48), _el(control=False, text="c", y=96)])
    check("gap rhythm on grid", gap_rhythm(gp), 1.0)
    # tau-b: same order 1, reversed -1, one tie in y: c = 2, ty = 1 -> 2 / sqrt(2 * 3)
    check("tau_b same", tau_b([1, 2, 3], [1, 2, 3]), 1.0)
    check("tau_b reversed", tau_b([1, 2, 3], [3, 2, 1]), -1.0)
    check("tau_b tie", tau_b([1, 2, 3], [1, 1, 2]), 2 / math.sqrt(6))
    # a plain text box 336 px tall at 33.6 px per line shows 10 of its 12 lines
    ta = P([_el(tag="textarea", text="\n".join("line %d" % i for i in range(12)), h=336, lh=33.6, w=300)])
    check("rows in a text box", rows_visible(ta), 10)
    # census: one flat colour -> 1 significant bin, chroma of a neutral grey ~ 0
    sig, ch = colour_census(10, 10, [[(128, 128, 128)] * 10 for _ in range(10)])
    check("census grey count", sig, 1)
    check("census grey chroma", ch, 0.0, 0.01)
    # contrast: black on white is 21:1 (passes); #777 on white is 4.48:1, just under 4.5 (fails)
    page = _el(tag="div", control=False, w=400, h=400, bg="rgb(255, 255, 255)")
    check("contrast black passes", len(text_contrast_fails(P([page, _el(control=False, text="a", color="rgb(0, 0, 0)")]))), 0)
    check("contrast #777 fails", len(text_contrast_fails(P([page, _el(control=False, text="a", color="rgb(119, 119, 119)")]))), 1)
    # Tesoriere's floor: #595959 on white is 7.0:1 (passes 7), #5a5a5a is 6.9:1 (fails 7, passes 4.5)
    check("contrast 7:1 #595959 passes", len(text_contrast_fails(P([page, _el(control=False, text="a", color="rgb(89, 89, 89)")]),
                                                                 floor=TEXT_FLOOR)), 0)
    check("contrast 7:1 #5a5a5a fails", len(text_contrast_fails(P([page, _el(control=False, text="a", color="rgb(90, 90, 90)")]),
                                                                floor=TEXT_FLOOR)), 1)
    check("contrast 4.5:1 #5a5a5a passes", len(text_contrast_fails(P([page, _el(control=False, text="a", color="rgb(90, 90, 90)")]))), 0)
    # light text in a dark box that clips at y 100: wholly below it is not measured, partly in view is, against the box
    box = _el(tag="div", control=False, w=400, h=100, bg="rgb(17, 17, 17)", clip=[0, 0, 412, 860])
    pale = dict(control=False, text="a", color="rgb(238, 238, 238)", clip=[0, 0, 400, 100])
    check("contrast: clipped out is not measured", len(text_contrast_fails(P([page, box, _el(y=110, tbox=[0, 115, 30, 135], **pale)]))), 0)
    check("contrast: partly in view is measured on its box", len(text_contrast_fails(P([page, box, _el(y=90, tbox=[0, 95, 30, 115], **pale)]))), 0)
    dim = dict(pale, color="rgb(85, 85, 85)")
    check("contrast: partly in view fails on its box", len(text_contrast_fails(P([page, box, _el(y=90, tbox=[0, 95, 30, 115], **dim)]))), 1)
    # dE2000: Sharma, Wu & Dalal (2005) test pair 1 is 2.0425
    check("dE2000 Sharma pair 1", delta_e_2000((50, 2.6772, -79.7751), (50, 0, -82.7485)), 2.0425)
    # look-alikes: 'about' and a word chip with the same fill in one line -> one chrome pair; a fill 10+ apart -> none
    card = _el(tag="div", control=False, w=400, h=400, bg="rgb(255, 253, 249)")
    chip = dict(tag="span", control=False, bg="rgb(239, 233, 222)", bw=0, bs="none", row=0)
    same = P([card, _el(cls="w", **chip), _el(cls="abt", text="about", **{**chip, "tag": "button", "control": True})])
    check("look-alike: about like a word", len(look_alikes(same)), 1)
    tint = P([card, _el(cls="w", **chip), _el(cls="abt", text="about", **{**chip, "tag": "button", "control": True,
                                                                           "bg": "rgb(205, 222, 240)"})])
    check("look-alike: about tinted apart", len(look_alikes(tint)), 0)
    # a '+' for one more and a '+' for add a word share a symbol -> one label pair; the dashed edge keeps chrome apart
    plus = P([card, _el(text="+", ctx="step", row=0, x=300), _el(cls="addw", text="+", row=0, x=60, bs="dashed")])
    check("look-alike: two plus signs", len([k for k in look_alikes(plus) if k[0] == "label"]), 1)
    check("look-alike: dashed edge tells apart", len([k for k in look_alikes(plus) if k[0] == "chrome"]), 0)
    # bare buttons alike, but one sits in an outlined group and the other in a chip: the holders tell them apart
    bare = dict(bw=0, bs="none", radius="0px", row=0)
    group = _el(tag="div", control=False, cls="cnt", x=200, w=130, h=43, y=0, bs="solid", bw=1.5, radius="21px", row=0)
    held = P([card, group, _el(text="+", ctx="step", x=290, y=1, **bare),
              _el(tag="span", control=False, cls="w", x=0, w=100, h=40, bg="rgb(239, 233, 222)", bw=0, bs="none", row=0),
              _el(cls="x", text="×", ctx="w", x=60, **bare)])
    check("look-alike: holders tell apart", len([k for k in look_alikes(held) if k[0] == "chrome"]), 0)
    # not-stock: a 12 px card is stock, a pill is stock, a 20 px card is not, uneven corners are not -> 2 of 4 stock
    st = lambda r, w=200, h=80, border=0: dict(w=w, h=h, radii=r, clip="none", mask="none", border=border, insets=0)
    els = [st(["12px"] * 4), st(["40px"] * 4), st(["20px"] * 4), st(["24px", "24px", "4px", "4px"])]
    check("not_stock half", not_stock(els), 0.5)
    check("not_stock two outlines", not_stock([dict(st(["12px"] * 4, border=1), insets=1)]), 1.0)
    return ok


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(0 if selftest() else 1)
    print(__doc__)
