// Speelt de tablet na. De regels zijn die van Dienst.java en Kern.java; instellingen en beheerpagina komen uit de app zelf (velden.js, beheer.html).
const $ = (s) => document.querySelector(s), SNEL = 10;
const maak = (soort, o = {}, ...k) => { const e = Object.assign(document.createElement(soort), o); e.append(...k); return e; };
const basis = () => Object.fromEntries(VELDEN.map((v) => [v.sleutel, v.sleutel === 'urls' ? 'https://demo.example/huis\nhttps://demo.example/klok' : v.sleutel === 'beheer' ? true : v.basis]));
let I = basis();
const T = { nu: 0, laatst: 0, gezien: -1e9, donkerSinds: 0, glad: -1, voor: true, slaap: false, rust: false, pauze: false, film: false, uit: false, weg: 0, er: true, nr: 0, los: null, in: true };

// --- rekenwerk uit Kern.java
const helderheid = (lux, min, max) => { if (max < min) max = min; return Math.round(min + (max - min) * Math.min(1, Math.log10(1 + Math.max(0, lux)) / Math.log10(401))); };
const tijd = (s) => { const m = /^([01]?\d|2[0-3]):([0-5]\d)$/.exec(s.trim()); return m ? m[1] * 60 + +m[2] : -1; };
const nacht = (van, tot, nu) => { const a = tijd(van), b = tijd(tot); if (a < 0 || b < 0 || a === b) return false; return a < b ? nu >= a && nu < b : nu >= a || nu < b; };
const drempel = (g) => 20 * 0.025 ** ((g - 1) / 99);

const lux = () => Math.round(401 ** ($('#lux').value / 100) - 1), accu = () => +$('#accu').value, laadt = () => $('#laadt').checked;
const klok = () => { const m = +$('#uur').value; return String(m / 60 | 0).padStart(2, '0') + ':' + String(m % 60).padStart(2, '0'); };
const isNacht = () => nacht(I.nachtVan, I.nachtTot, +$('#uur').value), donker = () => I.donkerUit && lux() < I.donkerLux, accuLaag = () => !laadt() && accu() < I.accuLaag;
const mag = () => !donker() && (!isNacht() || I.nachtWek);
const kijkt = () => I.camera && T.voor && !T.pauze && (!T.slaap || I.kijkUit && (laadt() || accu() >= 20));
const helder = () => { let max = I.dimMax, min = Math.min(I.dimMin, max); if (isNacht()) { max = Math.min(max, I.nachtMax); min = Math.min(min, max); } return I.dim && T.glad >= 0 ? helderheid(T.glad, min, max) : max; };
const urls = () => I.urls.split('\n').map((u) => u.trim()).filter((u) => /^https?:\/\/[^\s/]+/i.test(u));
const namen = () => urls().map((u, i) => { const p = new URL(u); return (i + 1) + ' ' + (p.pathname.length < 2 ? p.host : p.pathname.slice(1)); });

const wek = () => { Object.assign(T, { laatst: T.nu, slaap: false, rust: false, donkerSinds: 0 }); toon(); };
const slaap = (zelf) => { if (!T.voor || T.pauze) return; T.slaap = true; T.rust = zelf; toon(); };
const voorgrond = (v) => { Object.assign(T, { voor: v, laatst: T.nu, glad: -1, slaap: false, rust: false, uit: false, film: false }); $('#inst').hidden = true; toon(); };
const geraakt = () => { T.laatst = T.nu; };

function tik(dt) {
  T.nu += dt;
  if (T.er && kijkt() && (I.gezicht || 12 >= drempel(I.gevoelig))) { // cameraZag
    const stil = T.nu - T.gezien; T.gezien = T.nu;
    if (T.slaap && T.rust && stil > 60) T.rust = false;
    if (T.slaap) { if (!T.rust && mag()) wek(); } else if (mag()) T.laatst = T.nu;
  }
  if (T.voor && !T.pauze && !T.slaap && $('#inst').hidden) {
    T.glad = T.glad < 0 ? lux() : T.glad + (lux() - T.glad) * 0.6;
    if (donker()) T.donkerSinds ||= T.nu; else T.donkerSinds = 0;
    if (I.uitNa > 0 && T.nu - T.laatst > I.uitNa) slaap(false);
    else if (T.donkerSinds && T.nu - T.donkerSinds >= I.donkerNa && T.nu - T.laatst > 10) slaap(false);
  } else if (T.voor && T.slaap && !T.rust && I.donkerUit && T.donkerSinds && lux() > 2 * I.donkerLux + 1 && (!isNacht() || I.nachtWek)) wek();
  if (!T.voor && T.uit && I.terug && T.nu - T.weg >= 5) { Object.assign(T, { voor: true, uit: false, film: false, slaap: true, rust: true }); }
  toon();
}

function waarom() {
  if (!$('#inst').hidden) return 'Je bent in de instellingen. Alles wat je hier wijzigt, geldt meteen.';
  if (!T.voor) return T.uit ? (I.terug ? 'Scherm uit. Het dashboard gaat zo weer klaarstaan.' : 'Scherm uit.') : 'Een andere app in beeld. De kiosk laat je met rust.';
  if (T.pauze) return 'Pauze: de app doet even niets.';
  if (T.slaap) return 'Scherm uit. ' + (T.rust ? 'Het dashboard staat klaar. Tik erop of druk op de aan-uitknop.' : !I.camera || !I.kijkUit ? 'Tik erop om het aan te zetten.' : donker() ? 'Het is donker. Maak licht of tik erop.' : !mag() ? 'Het is nacht, dus alleen aan met een tik.' : 'Kom binnen, dan gaat het aan.');
  let t = 'Scherm op ' + helder() + '%' + (isNacht() ? ', het is nacht' : '') + '. ', over = [];
  if (I.uitNa > 0) over.push(I.uitNa - (T.nu - T.laatst));
  if (T.donkerSinds) over.push(Math.max(I.donkerNa - (T.nu - T.donkerSinds), 10 - (T.nu - T.laatst)));
  const s = Math.max(0, Math.round(Math.min(...over)));
  return t + (!over.length ? 'Het blijft aan.' : T.er && T.laatst === T.nu ? 'Het blijft aan zolang er iemand is.' : 'Gaat uit over ' + s + ' seconden.');
}
const zet = (e, k, w) => { if (e[k] !== w) e[k] = w; };
function toon() {
  const dicht = T.slaap || T.uit;
  $('#zwart').classList.toggle('uit', dicht); $('#stage').inert = dicht;
  $('#stage').style.filter = T.voor && !T.pauze && $('#inst').hidden ? `brightness(${(0.14 + 0.86 * helder() / 100).toFixed(2)})` : '';
  zet($('#thuis'), 'hidden', T.voor || T.film); zet($('#film'), 'hidden', !T.film);
  zet($('#accubalk'), 'hidden', !(T.voor && accuLaag() && !T.pauze)); zet($('#accubalk'), 'textContent', `Accu nog ${accu()}%. Leg de tablet aan de lader.`);
  zet($('#wie'), 'textContent', T.er ? 'Loop weg' : 'Kom binnen'); $('#wie').setAttribute('aria-pressed', T.er);
  zet($('#o-lux'), 'textContent', lux() + ' lux'); zet($('#o-uur'), 'textContent', klok()); zet($('#o-accu'), 'textContent', accu() + '%');
  $('#wissel').disabled = urls().length < 2;
  const k = $('#dash').contentDocument?.getElementById('tijd'); if (k) zet(k, 'textContent', klok());
  zet($('#waarom'), 'textContent', waarom());
}

// --- dashboard in beeld
let vorig = '';
function laad() {
  const u = urls(); if (T.nr >= u.length) T.nr = 0;
  const doel = T.los || u[T.nr] || '', n = /^https:\/\/demo\.example\/(huis|klok)$/.exec(doel);
  $('#melding').hidden = !!n; $('#melding').textContent = doel ? 'Op een echte tablet opent hier ' + doel : 'Vul bij de instellingen een dashboard in.';
  if (n && vorig !== n[1]) { vorig = n[1]; $('#dash').src = n[1] + '.html'; }
  toon();
}
const kies = (n) => { const a = urls().length; if (!a) return; T.nr = (n + a) % a; T.los = null; laad(); };
const stel = () => { if (!T.voor) voorgrond(true); wek(); $('#inst').hidden = false; menu(); toon(); };

$('#dash').addEventListener('load', () => { // dezelfde bewegingen als op de tablet
  const d = $('#dash').contentDocument; if (!d) return; let t, b, rol = 0, rust = 0;
  const los = () => clearTimeout(t);
  d.addEventListener('pointerdown', (e) => { geraakt(); if (e.clientX > d.documentElement.clientWidth - 64 && e.clientY < 64) t = setTimeout(stel, 2000); });
  for (const n of ['pointerup', 'pointercancel']) d.addEventListener(n, los);
  d.addEventListener('touchstart', (e) => { const a = [...e.touches]; los(); if (a.length >= 3 + I.vingers) t = setTimeout(stel, 2000); b = a.length === 2 ? { t: e.timeStamp, p: a.map((x) => [x.clientX, x.clientY]) } : null; }, { passive: true });
  d.addEventListener('touchend', (e) => {
    los(); if (!b) return; const a = [...e.touches, ...e.changedTouches].sort((x, y) => x.identifier - y.identifier), c = b; b = null; if (a.length !== 2) return;
    const dx = a.map((x, i) => x.clientX - c.p[i][0]), dy = a.map((x, i) => x.clientY - c.p[i][1]), min = Math.min(...dx.map(Math.abs)), max = Math.max(...dx.map(Math.abs));
    if (e.timeStamp - c.t > 700 || dx[0] * dx[1] <= 0 || min < d.documentElement.clientWidth * 0.12 || min < max * 0.6 || Math.max(...dy.map(Math.abs)) > max / 2) return;
    kies(T.nr + (dx[0] < 0 ? 1 : -1));
  });
  d.addEventListener('wheel', (e) => { if (Math.abs(e.deltaX) < 2 * Math.abs(e.deltaY)) return; e.preventDefault(); if (e.timeStamp < rust) return; rol += e.deltaX; if (Math.abs(rol) > 120) { kies(T.nr + Math.sign(rol)); rol = 0; rust = e.timeStamp + 900; } }, { passive: false });
  toon();
});

// --- instellingen op de tablet
let deel = 'Dashboard', meldT;
const meld = (t) => { const m = $('#toast'); m.textContent = t; m.hidden = false; clearTimeout(meldT); meldT = setTimeout(() => m.hidden = true, 3500); };
function na(v) { if (v.sleutel === 'urls') laad(); if (v.sleutel === 'stand') maat(); toon(); }
function zetten(v, w) { // zelfde controles als Inst.zet
  if (v.soort === 'aan') { I[v.sleutel] = !!w; return ''; }
  if (typeof v.basis === 'number') { const n = Number(w); if (String(w).trim() === '' || !Number.isInteger(n)) return v.naam + ': vul een getal in'; if (n < v.min || n > v.max) return `${v.naam}: kies ${v.min} tot en met ${v.max}`; I[v.sleutel] = n; return ''; }
  w = String(w).trim(); if (v.soort === 'tijd' && w && tijd(w) < 0) return v.naam + ': gebruik uu:mm';
  if (v.sleutel === 'urls' && w.split('\n').some((r) => r.trim() && !/^https?:\/\/[^\s/]+/i.test(r.trim()))) return 'Een adres begint met http:// of https://';
  I[v.sleutel] = w; return '';
}
function veld(v) {
  const w = I[v.sleutel], naam = maak('span', {}, v.naam.replace(' (%)', ''), ...(v.uitleg ? [maak('small', { textContent: v.uitleg })] : [])), id = 'v-' + v.sleutel;
  const wijzig = (e, x) => { const f = zetten(v, x); if (f) { meld(f); if (e) e.value = I[v.sleutel]; } na(v); };
  if (v.soort === 'keuze') { const d = maak('div', { className: 'deel vol' }, ...v.keuzes.map((k, i) => maak('button', { type: 'button', textContent: k, ariaPressed: String(i === w), onclick: (e) => { wijzig(null, i); [...d.children].forEach((b) => b.ariaPressed = String(b === e.currentTarget)); } }))); d.setAttribute('role', 'group'); d.setAttribute('aria-label', v.naam); return maak('div', { className: 'rij' }, naam, d); }
  const rij = maak('label', { className: 'rij', htmlFor: id }, naam);
  if (v.soort === 'aan') rij.append(maak('input', { id, type: 'checkbox', checked: w, onchange: (e) => wijzig(null, e.target.checked) }));
  else if (v.soort === 'schuif') { const g = maak('b', { className: 'geelt', textContent: w + (v.naam.includes('%') ? '%' : '') }); g.style.color = '#ffd60a'; rij.append(g, maak('input', { id, type: 'range', className: 'vol', min: v.min, max: v.max, value: w, oninput: (e) => { g.textContent = e.target.value + (v.naam.includes('%') ? '%' : ''); wijzig(null, e.target.value); } })); }
  else if (v.soort === 'regels') rij.append(maak('textarea', { id, rows: 2, className: 'vol', value: w, spellcheck: false, onchange: (e) => wijzig(e.target, e.target.value) }));
  else rij.append(maak('input', { id, type: { getal: 'number', tijd: 'time', geheim: 'password' }[v.soort] || 'text', autocomplete: 'off', className: v.soort === 'getal' || v.soort === 'tijd' ? '' : 'vol', value: w, onchange: (e) => wijzig(e.target, e.target.value) }));
  return rij;
}
const rij = (t, u, r) => maak('div', { className: 'rij' }, maak('span', {}, t, maak('small', { textContent: u })), ...(r ? [r] : []));
function menu() {
  const d = DELEN.find((x) => x[0] === deel), vel = maak('div', { className: 'vel' }, maak('h3', { textContent: d[0] }), maak('p', { textContent: d[1] }));
  for (const g of d.slice(2)) vel.append(maak('div', { className: 'blok' }, ...VELDEN.filter((v) => v.groep === g).map(veld)));
  const goed = () => maak('b', { textContent: '✓ Goed' });
  if (deel === 'Toestemmingen') vel.append(maak('div', { className: 'blok' }, rij('Camera, microfoon en meldingen', 'Om te zien of er iemand is en om te melden dat de app draait.', goed()), rij('Over andere apps openen', 'Voor vanzelf terugkomen en starten.', goed()), rij('Geen accubeperking', 'Zo laat Android de app draaien.', goed())));
  if (deel === 'App en pincode') vel.append(maak('div', { className: 'blok' }, rij('Versie ' + VERSIE, 'Gratis te gebruiken, zonder garantie.'), rij('Alles van deze app wissen', 'In de demo begin je zo opnieuw.', maak('button', { type: 'button', className: 'geel', textContent: 'Wissen', onclick: () => { I = basis(); T.nr = 0; T.los = null; deel = 'Dashboard'; menu(); maat(); laad(); meld('De demo begint opnieuw'); } }))));
  const nav = maak('nav', { ariaLabel: 'Instellingen' }, ...DELEN.map((x) => { const b = maak('button', { type: 'button', textContent: x[0], onclick: () => { deel = x[0]; menu(); $('#inst [aria-current]').focus(); } }); if (x[0] === deel) b.setAttribute('aria-current', 'true'); return b; }));
  const x = $('#inst nav')?.scrollLeft;
  $('#inst').replaceChildren(maak('div', { className: 'zij' }, maak('h2', { textContent: 'Damver Kiosk' }), maak('small', { textContent: `Licht: ${lux()} lux\nAccu: ${accu()}%` }), nav, maak('button', { type: 'button', className: 'geel', textContent: 'Naar het dashboard', onclick: () => { $('#inst').hidden = true; wek(); } })), vel);
  if (x) nav.scrollLeft = x;
}

// --- de echte beheerpagina praat met deze nagespeelde tablet
const zeg = (t) => {
  meld('“' + t + '”'); if (T.voor && T.slaap && !T.rust && mag()) wek(); T.laatst = T.nu;
  const s = window.speechSynthesis, v = s?.getVoices().find((x) => x.lang.startsWith('nl') && x.localService); // alleen stemmen op dit apparaat zelf, dan gaat de tekst nergens heen
  if (v) { const u = new SpeechSynthesisUtterance(t); u.voice = v; u.lang = v.lang; s.speak(u); }
};
function doe(wat, w) {
  const geen = T.voor && !T.pauze ? '' : 'Het dashboard staat niet in beeld, dus dit doe ik nu niet.', adres = /^https?:\/\/[^\s/]+/i.test(w);
  if (wat === 'pauze') { T.pauze = w === 'ON'; if (T.pauze) T.slaap = T.rust = false; T.laatst = T.nu; toon(); return ''; }
  if (wat === 'spreek') { if (w.trim()) zeg(w.trim()); return ''; }
  if (wat === 'geluid') return !w || w === 'stop' ? '' : adres ? 'In de demo speelt geen geluid.' : 'Een adres begint met http:// of https://';
  if (geen) return geen;
  if (wat === 'scherm') { if (w === 'ON') wek(); else slaap(true); return ''; }
  if (wat === 'herlaad') { T.los = null; vorig = ''; laad(); return ''; }
  if (wat === 'pagina') { if (!adres) return 'Een adres begint met http:// of https://'; wek(); T.los = w; laad(); return ''; }
  if (wat === 'dashboard') { const n = namen().indexOf(w); if (n < 0) return 'onbekend dashboard'; wek(); kies(n); return ''; }
  return 'onbekende opdracht';
}
window.nepTablet = async (pad, o) => {
  const b = o && typeof o.body === 'string' ? JSON.parse(o.body) : null, j = (x, status = 200) => new Response(JSON.stringify(x), { status }), a = (x) => x ? 'ON' : 'OFF';
  if (pad === '/in') { T.in = b.pin === '1234'; return j({}, T.in ? 200 : 403); }
  if (!T.in) return j({}, 401);
  if (pad === '/uit') { T.in = false; return j({}); }
  if (pad === '/nieuw') return j({ fout: 'Bijwerken kan alleen op een echte tablet.' });
  if (pad === '/camera.jpg') return kijkt() ? fetch('../camera.webp') : j({}, 404);
  if (pad === '/doe') return j({ fout: doe(b.wat, b.waarde) });
  if (pad === '/inst' && !b) return j({ velden: VELDEN, waarden: I });
  if (pad === '/inst') { const f = VELDEN.filter((v) => v.sleutel in b && !['beheer', 'camAfstand'].includes(v.sleutel)).map((v) => zetten(v, b[v.sleutel])).filter(Boolean); maat(); laad(); if (!$('#inst').hidden) menu(); return j({ fout: f.join('\n') }); }
  return j({ naam: I.naam, scherm: a(T.voor && !T.slaap), voor: a(T.voor), aanwezig: a(T.nu - T.gezien < 30), licht: lux(), helderheid: helder(), accu: accu(), laadt: a(laadt()), pauze: a(T.pauze), mqtt: I.mqtt ? 'niet in de demo' : 'uit', versie: VERSIE, bijwerken: '', camAfstand: I.camAfstand, dashboards: namen(), dashboard: namen()[T.nr] ?? null, stemmen: [] });
};

// --- maat: op een breed scherm een tablet van 1280 bij 800, op een telefoon het smalle scherm op ware grootte
function maat() {
  const g = $('#glas'), t = g.parentElement, ruim = t.parentElement.clientWidth, smal = ruim < 620; t.style.width = '';
  let b = 1280, h = 800; if (smal) { b = ruim - 12; h = Math.min(640, Math.max(480, innerHeight * 0.72)); } else if (I.stand === 2) [b, h] = [800, 1280];
  const rand = parseFloat(getComputedStyle(t).paddingLeft) * 2, s = smal ? 1 : Math.min((ruim - rand) / b, Math.max(420, innerHeight - 330) / h);
  t.style.width = b * s + rand + 'px'; g.style.height = h * s + 'px'; Object.assign($('#stage').style, { width: b + 'px', height: h + 'px', transform: `scale(${s})` }); $('#stage').classList.toggle('smal', smal || b < 720);
}

// --- knoppen
$('#wie').onclick = () => { T.er = !T.er; tik(0); };
$('#wissel').onclick = () => { if (!T.voor) voorgrond(true); $('#inst').hidden = true; wek(); kies(T.nr + 1); };
$('#stel').onclick = stel;
$('#home').onclick = () => { if (T.slaap || T.uit) return; voorgrond(false); };
$('#power').onclick = () => { if (T.voor) { if (T.slaap) wek(); else { $('#inst').hidden = true; slaap(true); } } else { T.uit = !T.uit; T.weg = T.nu; } toon(); };
$('#zwart').onclick = () => { if (T.voor) wek(); else { T.uit = false; toon(); } };
document.querySelectorAll('[data-app]').forEach((b) => b.onclick = () => { if (b.dataset.app === 'film') { T.film = true; toon(); } else voorgrond(true); });
for (const s of ['#lux', '#uur', '#accu', '#laadt']) $(s).addEventListener('input', toon);
const tabs = [$('#t1'), $('#t2')], open = (n) => { tabs.forEach((t, i) => { t.ariaSelected = String(i === n); t.tabIndex = i === n ? 0 : -1; $('#' + t.getAttribute('aria-controls')).hidden = i !== n; }); if (n && !$('#bf').src) $('#bf').src = 'beheer.html'; };
tabs.forEach((t, i) => { t.onclick = () => open(i); t.onkeydown = (e) => { if (/^Arrow(Left|Right)$/.test(e.key)) { open(1 - i); tabs[1 - i].focus(); } }; });
addEventListener('resize', maat); maat(); laad(); setInterval(() => { if (!document.hidden) tik(0.25 * SNEL); }, 250);
