"""Renders design-pass mockups: a PNG and a DOM probe per page and theme, for check_screens.py (SPEC R16).

Ported from Chatelaine's tools/render_screens.py (its SPEC R96). Changed for Tesoriere: each probe also
holds "stock", the shapes of the elements marked data-drawn (cards, rows, buttons, bars), for the not-stock score
of R14 (borrowed_axes.not_stock).

    python tools/render_screens.py SRC_DIR OUT_DIR [--themes light,dark]

Every *.html in SRC_DIR is drawn at its viewport: a name holding "phone" at 412 x 915, one holding "windows" at
1280 x 800, or 1920 x 1080 when it also holds "wide". The theme is set with data-theme on <html>. A page whose text
and local stylesheets are unchanged since its last render is skipped, so a stopped run resumes.

Markup the probe reads: data-purpose="<family>/<action>" on what the user acts on, data-row on list rows,
data-ctx on regions (a bar, a dialog), class "list" on the scrolling list, role="button" (or checkbox, tab,
switch, link) on anything tapped that is not a native control, and data-drawn on every drawn shape that carries the
look (not the page itself). Each element also gets "clip", the viewport cut by every ancestor whose overflow is not
visible and that holds it: a fixed element is held only by an ancestor with a transform (or translate, rotate,
scale), a filter, a perspective or containment, an absolute one only from its positioned ancestor up, as the browser
clips them; an ancestor drawn as display:contents has no box and clips nothing. With text of its own it also gets
"tbox", the box of that text, so the contrast check measures only text in view.

One browser stays open for the whole run (~/.claude/tools/headless_browser.py).
"""
import hashlib, json, os, re, sys
from pathlib import Path

sys.path.insert(0, os.path.expanduser("~/.claude/tools"))
import headless_browser as hb  # noqa: E402

sys.path.insert(0, str(Path(__file__).resolve().parent))
import borrowed_axes as ba  # noqa: E402

PHONE, WINDOWS, WIDE = (412, 915), (1280, 800), (1920, 1080)

# whether an ancestor holds a fixed element, from its computed style; check_screens.py --selftest compares it with the browser
HOLDS = r"""const set=v=>v!==undefined&&v!=='none'&&v!=='';
const holdsFixed=s=>set(s.transform)||set(s.translate)||set(s.rotate)||set(s.scale)||set(s.filter)||set(s.backdropFilter)||set(s.perspective)
 ||/paint|layout|strict|content/.test(s.contain)||['auto','hidden'].includes(s.contentVisibility)
 ||/transform|translate|rotate|scale|perspective|filter|contain/.test(s.willChange);"""

PROBE = r"""(()=>{const out=[],rows=[...document.querySelectorAll('[data-row]')];
const roles=['button','checkbox','tab','switch','link','menuitem','option'];
""" + HOLDS + r"""
const clip=el=>{let c=[0,0,innerWidth,innerHeight],mode=getComputedStyle(el).position;for(let a=el.parentElement;a;a=a.parentElement){const s=getComputedStyle(a);
 if(s.display==='contents')continue;const chain=mode==='fixed'?holdsFixed(s):mode==='absolute'?(s.position!=='static'||holdsFixed(s)):true;if(!chain)continue;
 if(s.overflowX!=='visible'||s.overflowY!=='visible'){const q=a.getBoundingClientRect();c=[Math.max(c[0],q.left),Math.max(c[1],q.top),Math.min(c[2],q.right),Math.min(c[3],q.bottom)]}
 mode=s.position}return c};
const tbox=el=>{let b=null;const rg=document.createRange();for(const n of el.childNodes){if(n.nodeType!==3||!n.textContent.trim())continue;
 rg.selectNodeContents(n);const q=rg.getBoundingClientRect();if(q.width<=0||q.height<=0)continue;
 b=b?[Math.min(b[0],q.left),Math.min(b[1],q.top),Math.max(b[2],q.right),Math.max(b[3],q.bottom)]:[q.left,q.top,q.right,q.bottom]}return b};
for(const el of [document.body,...document.body.querySelectorAll('*')]){const r=el.getBoundingClientRect();if(r.width<1||r.height<1)continue;
 const cs=getComputedStyle(el);if(cs.visibility==='hidden'||cs.display==='none')continue;
 const tag=el.tagName.toLowerCase(),cls=typeof el.className==='string'?el.className:'';
 if(['script','style','link','meta'].includes(tag))continue;
 const own=[...el.childNodes].filter(n=>n.nodeType===3).map(n=>n.textContent.trim()).join(' ').trim();
 const row=el.closest('[data-row]'),cx=el.parentElement&&el.parentElement.closest('[data-ctx]');
 const native=['button','input','textarea','select','a'].includes(tag);
 out.push({tag,cls,id:el.id||'',purpose:el.dataset.purpose||'',x:r.x,y:r.y,w:r.width,h:r.height,
  control:native||roles.includes(el.getAttribute('role')),
  text:own||(['input','textarea'].includes(tag)?(el.value||el.placeholder||''):''),
  fs:parseFloat(cs.fontSize),fw:cs.fontWeight,lh:parseFloat(cs.lineHeight)||parseFloat(cs.fontSize)*1.2,
  color:cs.color,bg:cs.backgroundColor,bc:cs.borderTopColor,bw:parseFloat(cs.borderTopWidth),bs:cs.borderTopStyle,
  radius:cs.borderTopLeftRadius,row:row?rows.indexOf(row):-1,inList:!!el.closest('.list'),
  ctx:cx?cx.dataset.ctx:'',words:undefined,clip:clip(el),tbox:own?tbox(el):null})}
return {viewport:[innerWidth,innerHeight],elements:out}})()"""


def viewport(name):
    n = name.lower()
    if "phone" in n:
        return PHONE
    if "windows" in n:
        return WIDE if "wide" in n else WINDOWS
    raise SystemExit("no viewport for %s: its name must hold 'phone' or 'windows'" % name)


def stylesheets(src, folder):
    """Local stylesheets the page links, so a changed tokens.css renders the page again."""
    for href in re.findall(r"""<link[^>]+href=["']([^"':]+\.css)["']""", src):
        p = (folder / href).resolve()
        if p.is_file():
            yield p


def fingerprint(page):
    src = page.read_text(encoding="utf-8")
    h = hashlib.sha256(src.encode("utf-8"))
    h.update(PROBE.encode("utf-8"))  # a changed probe renders every page again
    for css in sorted(stylesheets(src, page.parent)):
        h.update(css.read_bytes())
    return src, h.hexdigest()


def themed(src, folder, theme):
    """The page with data-theme on <html> and a <base> at its own folder, so its links still resolve from the cache."""
    base = '<base href="%s/">' % folder.resolve().as_uri()
    src = re.sub(r"<html\b", '<html data-theme="%s"' % theme, src, count=1) if "<html" in src \
        else '<html data-theme="%s">%s</html>' % (theme, src)
    return re.sub(r"<head>", "<head>" + base, src, count=1) if "<head>" in src else base + src


def render(src_dir, out_dir, themes=("light", "dark")):
    """Renders every page of src_dir into out_dir; returns the names rendered (skipped ones left out)."""
    src_dir, out_dir = Path(src_dir), Path(out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    seen_file = out_dir / "rendered.json"
    seen = json.loads(seen_file.read_text(encoding="utf-8")) if seen_file.exists() else {}
    done = []
    for page in sorted(src_dir.glob("*.html")):
        w, h = viewport(page.stem)
        src, digest = fingerprint(page)
        for theme in themes:
            name = "%s-%s" % (page.stem, theme)
            if seen.get(name) == digest and (out_dir / (name + ".png")).exists() and (out_dir / (name + ".json")).exists():
                continue
            html = themed(src, page.parent, theme)
            hb.screenshot(html, str(out_dir / (name + ".png")), w, h)
            probe = hb.evaluate(html, PROBE, w, h)
            probe["page"], probe["theme"] = page.name, theme
            probe["stock"] = hb.evaluate(html, ba.STOCK_JS % json.dumps("[data-drawn]"), w, h)
            (out_dir / (name + ".json")).write_text(json.dumps(probe), encoding="utf-8")
            seen[name] = digest
            seen_file.write_text(json.dumps(seen, indent=1, sort_keys=True), encoding="utf-8")  # saved per page: a stop resumes
            done.append(name)
    return done


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    themes = ("light", "dark")
    for a in sys.argv[1:]:
        if a.startswith("--themes="):
            themes = tuple(a.split("=", 1)[1].split(","))
    if "--themes" in sys.argv:
        i = sys.argv.index("--themes")
        themes = tuple(sys.argv[i + 1].split(","))
        args = [a for a in args if a != sys.argv[i + 1]]
    if len(args) != 2:
        print(__doc__)
        sys.exit(2)
    names = render(args[0], args[1], themes)
    print("rendered %d page(s) into %s" % (len(names), args[1]))
