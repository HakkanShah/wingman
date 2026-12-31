"""Run before each commit that changes docs/. Puts a mark of the contents behind each style and script the website
loads, so that a browser never mixes the new page with a file it kept from before. --check only looks."""
import hashlib, pathlib, re, sys

DOCS = pathlib.Path(__file__).resolve().parent / 'docs'
old = []


def stamp(page, kinds):
    f = DOCS / page; s = f.read_text()
    new = re.sub(rf'(assets/[\w-]+\.(?:{kinds}))(?:\?v=\w+)?(?=[\'"])', lambda m: f"{m[1]}?v={hashlib.sha256((DOCS / m[1]).read_bytes()).hexdigest()[:8]}", s)
    if new != s:
        old.append(page)
        if '--check' not in sys.argv: f.write_text(new)


# What a script loads first, because that changes the script.
stamp('assets/alive.js', 'bin|mp3|js')
stamp('index.html', 'css|js|jpg')
print('stamped: ' + ', '.join(old) if old else 'up to date')
sys.exit('--check' in sys.argv and bool(old))
