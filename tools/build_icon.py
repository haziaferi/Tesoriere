"""Draws the placeholder monogram (SPEC R16 App icon) for both apps and the store listing.

    python tools/build_icon.py

The mark is the one of design/mockups/mockup.css: an ink square with the cut top-right corner and a T in the page
colour. Writes:
- Android: the adaptive icon's layers as vectors, in R149's light and dark colours, with a one-colour layer for
  themed icons;
- Windows: the installer's .ico and the running window's PNG ladder, each size drawn on its own pixel grid. Both carry
  a thin edge in the page colour, so the ink square shows on a dark taskbar;
- fastlane/metadata/android/en-US/images/icon.png, 512 px.

Needs Pillow; runs on a developer's PC only, and the files it writes are committed.
"""
import re
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "androidApp/src/main/res"
DESKTOP = ROOT / "desktopApp"
SIZES = (16, 20, 24, 32, 40, 48, 64, 128, 256)
OVER = 8  # each pixel is drawn 8 x 8 and averaged

CUT = 0.2  # of the square's side, as .cut-s on the 40 px mark
CAP, WIDTH, STROKE = 0.5, 0.42, 0.11  # the T's height, width and stroke, of the side


def colours(theme):
    """--ink and --page of a theme, read from the mockups' stylesheet (R149)."""
    css = (ROOT / "design/mockups/mockup.css").read_text(encoding="utf-8")
    block = re.search(r':root\[data-theme="%s"\] \{(.*?)\}' % theme, css, re.S).group(1)
    return tuple(re.search(r"--%s: (#[0-9a-f]{6});" % name, block).group(1) for name in ("ink", "page"))


def mark(x, y, side, snap=lambda v: v):
    """The square's and the T's corners, for a square of [side] at [x], [y]."""
    cut, cap, width, stroke = (snap(side * v) for v in (CUT, CAP, WIDTH, STROKE))
    square = [(x, y), (x + side - cut, y), (x + side, y + cut), (x + side, y + side), (x, y + side)]
    left, top, stem = x + (side - width) / 2, y + snap((side - cap) / 2), x + (side - stroke) / 2
    right, bottom = left + width, top + cap
    t = [(left, top), (right, top), (right, top + stroke), (stem + stroke, top + stroke), (stem + stroke, bottom),
         (stem, bottom), (stem, top + stroke), (left, top + stroke)]
    return square, t


def raster(size, ink, page):
    """The Windows icon at [size]: every straight edge on a whole pixel, with the edge line around the square."""
    edge = max(1, round(size / 32))
    side = size - 2 * edge
    cut, cap, width, stroke = round(side * CUT), round(side * CAP), round(side * WIDTH), max(2, round(side * STROKE))
    # what is centred in the square has its side's parity, so the margins are whole pixels too
    width, stroke = width + (side - width) % 2, stroke + (side - stroke) % 2
    square, _ = mark(edge, edge, side, lambda v: max(1, round(v)))
    top, left, stem = edge + (side - cap) // 2, edge + (side - width) // 2, edge + (side - stroke) // 2
    t = [(left, top, left + width, top + stroke), (stem, top, stem + stroke, top + cap)]
    outer = [(0, 0), (size - cut - edge / 2, 0), (size, cut + edge / 2), (size, size), (0, size)]

    big = Image.new("RGBA", (size * OVER, size * OVER), page + "00")
    draw = ImageDraw.Draw(big)
    for shape, colour in ((outer, page), (square, ink)):
        # Pillow fills a polygon's last row and column too, so both are pulled in by one sub-pixel
        right, bottom = (max(p[i] for p in shape) for i in (0, 1))
        draw.polygon([(px * OVER - (px == right), py * OVER - (py == bottom)) for px, py in shape], fill=colour)
    for x0, y0, x1, y1 in t:
        draw.rectangle((x0 * OVER, y0 * OVER, x1 * OVER - 1, y1 * OVER - 1), fill=page)
    return big.resize((size, size), Image.BOX)


def path(points):
    return "M" + "L".join("%g,%g" % (round(px, 2), round(py, 2)) for px, py in points) + "z"


def vector(paths, note):
    body = "\n".join('    <path\n        android:fillColor="%s"%s\n        android:pathData="%s" />' % (
        colour, '\n        android:fillType="evenOdd"' if d.count("M") > 1 else "", d) for colour, d in paths)
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- %s Written by tools/build_icon.py. -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp"\n    android:height="108dp"\n    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
            "%s\n</vector>\n") % (note, body)


def write(path_, text):
    path_.parent.mkdir(parents=True, exist_ok=True)
    path_.write_text(text, encoding="utf-8", newline="\n")
    print("wrote", path_.relative_to(ROOT).as_posix())


def android():
    # 46 dp: the square's corners stay inside the 66 dp circle every launcher mask keeps
    square, t = mark(31, 31, 46)
    write(RES / "drawable/ic_launcher_foreground.xml",
          vector([("@color/ic_launcher_ink", path(square)), ("@color/ic_launcher_background", path(t))],
                 "The placeholder monogram (SPEC R16): an ink square with the cut corner and a T."))
    write(RES / "drawable/ic_launcher_monochrome.xml",
          vector([("#ff000000", path(square) + path(t))], "The monogram in one colour, its T left open, for themed icons."))
    for theme, folder in (("light", "values"), ("dark", "values-night")):
        ink, page = colours(theme)
        write(RES / folder / "ic_launcher_background.xml",
              '<?xml version="1.0" encoding="utf-8"?>\n<!-- R149\'s ink and page, %s. Written by tools/build_icon.py. -->\n<resources>\n'
              '    <color name="ic_launcher_background">%s</color>\n    <color name="ic_launcher_ink">%s</color>\n</resources>\n'
              % (theme, page, ink))
    write(RES / "mipmap-anydpi-v26/ic_launcher.xml",
          '<?xml version="1.0" encoding="utf-8"?>\n<!-- Written by tools/build_icon.py. -->\n'
          '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
          '    <background android:drawable="@color/ic_launcher_background" />\n'
          '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
          '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n</adaptive-icon>\n')


def windows():
    ink, page = colours("light")
    frames = [raster(s, ink, page) for s in SIZES]
    ladder = DESKTOP / "src/main/resources/icon"
    ladder.mkdir(parents=True, exist_ok=True)
    for size, frame in zip(SIZES, frames):
        frame.save(ladder / ("win-%d.png" % size), optimize=True)
    ico = DESKTOP / "icon/tesoriere.ico"
    ico.parent.mkdir(parents=True, exist_ok=True)
    frames[-1].save(ico, format="ICO", sizes=[(s, s) for s in SIZES], append_images=frames[:-1])
    kept = Image.open(ico).info["sizes"]
    assert kept == {(s, s) for s in SIZES}, kept
    print("wrote", ico.relative_to(ROOT).as_posix(), "and", len(frames), "PNGs")


def listing():
    """The launcher icon as a listing shows it: full square, no mask, 512 px."""
    ink, page = colours("light")
    square, t = mark(31 - 18, 31 - 18, 46)  # the 72 dp a launcher shows, of the 108
    k = 512 * 4 / 72
    big = Image.new("RGB", (2048, 2048), page)
    draw = ImageDraw.Draw(big)
    for shape, colour in ((square, ink), (t, page)):
        draw.polygon([(px * k, py * k) for px, py in shape], fill=colour)
    out = ROOT / "fastlane/metadata/android/en-US/images/icon.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    big.resize((512, 512), Image.BOX).save(out, optimize=True)
    print("wrote", out.relative_to(ROOT).as_posix())


if __name__ == "__main__":
    android()
    windows()
    listing()
