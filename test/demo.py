"""Haalt de instellingenlijst en de beheerpagina uit de app naar docs/demo, zodat de demo nooit achterloopt."""
import json, re
src = open('app/src/nl/damver/kiosk/Inst.java').read()
blok = src[src.index('VELDEN = {'):src.index('\n  };')]
velden = []
for r in re.findall(r'^    ((?:new Veld|aan|schuif|getal|tekst)\(.*\)),$', blok, re.M):
    f, d = r.split('(', 1)
    a = json.loads('[' + d[:-1] + ']')
    if f == 'aan': g, s, b, n, u = a; x = dict(soort='aan', basis=b, min=0, max=0)
    elif f in ('schuif', 'getal'): g, s, b, lo, hi, n, u = a; x = dict(soort=f, basis=b, min=lo, max=hi)
    elif f == 'tekst': g, s, so, b, n, u = a; x = dict(soort=so, basis=b, min=0, max=0)
    else: g, s, so, b, lo, hi, n, u, *k = a; x = dict(soort=so, basis=b, min=lo, max=hi, keuzes=k)
    velden.append(dict(groep=g, sleutel=s, naam=n, uitleg=u, **{'keuzes': [], **x}))
assert len(velden) == len(re.findall(r'^    \w', blok, re.M)), 'een instelling niet herkend'
scherm = open('app/src/nl/damver/kiosk/InstScherm.java').read()
delen = json.loads('[' + re.search(r'DELEN = \{(.*?)\};', scherm, re.S)[1].replace('{', '[').replace('}', ']') + ']')
versie = open('VERSIE').read().strip()
open('docs/demo/velden.js', 'w').write('// Gemaakt door test/demo.py uit de app; niet met de hand aanpassen.\nconst VERSIE = %s, DELEN = %s, VELDEN = %s;\n' % tuple(json.dumps(x, ensure_ascii=False, separators=(',', ':')) for x in (versie, delen, velden)))
b = open('app/res/raw/beheer.html').read()
assert b.count('<script>\n') == 1
open('docs/demo/beheer.html', 'w').write(b.replace('<script>\n', '<script>window.fetch = (p, o) => parent.nepTablet(p, o);</script>\n<script>\n').replace('<title>', '<meta name="robots" content="noindex"><title>'))
for f in ('docs/index.html',):
    s = open(f).read(); s = re.sub(r'(<span id="versie">)[^<]*', r'\g<1>' + versie, s); s, n = re.subn(r'releases/[^"]*\.apk', f'releases/download/v{versie}/damver-kiosk-{versie}.apk', s); assert n == 1, 'downloadlink niet gevonden'; open(f, 'w').write(s)
print('demo:', len(velden), 'instellingen')
