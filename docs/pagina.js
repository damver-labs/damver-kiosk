const $ = (s) => document.querySelector(s), stil = matchMedia('(prefers-reduced-motion: reduce)').matches;

// Zelfde regel als Kern.helderheid in de app: 5% in het donker, 100% vanaf 400 lux, logaritmisch.
const helder = (lux) => Math.round(5 + 95 * Math.min(1, Math.log10(1 + lux) / Math.log10(401)));
const lux = $('#lux'), wie = $('#wie'), glas = $('#proef'); let er = true;
const toon = () => {
  const l = Math.round(401 ** (lux.value / 100) - 1), h = helder(l);
  glas.style.setProperty('--licht', er ? 0.12 + 0.88 * h / 100 : 0);
  $('#uitslag').textContent = er ? `${l} lux in de kamer, scherm op ${h}%` : 'Twee minuten niemand gezien, scherm uit';
  wie.textContent = er ? 'Loop weg' : 'Kom binnen'; wie.setAttribute('aria-pressed', er);
};
lux.addEventListener('input', () => { er = true; toon(); }); wie.addEventListener('click', () => { er = !er; toon(); }); toon();

// Vaste tablet naast de uitleg
const beelden = document.querySelectorAll('.stapel img'), stappen = [...document.querySelectorAll('.stappen li')];
const kies = new IntersectionObserver((l) => l.forEach((x) => { if (x.isIntersecting) beelden.forEach((b, i) => b.classList.toggle('aan', i === stappen.indexOf(x.target))); }), { rootMargin: '-50% 0px -50% 0px' });
stappen.forEach((s) => kies.observe(s));

// Binnenkomen, per onderdeel na elkaar
const zie = new IntersectionObserver((l) => l.forEach((x) => { if (x.isIntersecting) { x.target.classList.add('er'); zie.unobserve(x.target); } }), { rootMargin: '0px 0px -8% 0px' });
document.querySelectorAll('.belofte > h2, .belofte > p, .paar li, .paar > div:last-child, .vast, .stappen h3, .stappen p, .camera div > *, .links > *, .apparaat dl div, .vragen h2, summary, .download > *:not(ol), .download li').forEach((e) => {
  e.classList.add('in'); e.style.setProperty('--na', Math.min([...e.parentElement.children].indexOf(e), 6) * 70 + 'ms'); zie.observe(e);
});

// Op een breed scherm blijft er altijd een antwoord staan
document.querySelectorAll('summary').forEach((s) => s.addEventListener('click', (e) => { if (s.parentElement.open && innerWidth >= 900) e.preventDefault(); }));

// Wat de app van een camerabeeld overhoudt: 32 bij 24 vakjes met alleen licht en donker
const oog = $('#oog'), o = oog.getContext('2d'), klein = Object.assign(document.createElement('canvas'), { width: 32, height: 24 }), k = klein.getContext('2d', { willReadFrequently: true });
const teken = (t) => {
  const x = 16 + Math.sin(t / 2600) * 9, s = Math.sin(t / 210), r = (a, b, c, d, g) => { k.fillStyle = `rgb(${g},${g},${g})`; k.fillRect(a, b, c, d); };
  r(0, 0, 32, 24, 92); r(0, 18, 32, 6, 60); r(3, 3, 8, 10, 168); r(6.6, 3, .8, 10, 110); r(23, 6, 6, 13, 44); r(23, 11, 6, .7, 90);
  k.fillStyle = 'rgb(206,206,206)'; k.beginPath(); k.arc(x, 6 + Math.abs(s) * .3, 2.1, 0, 7); k.fill();
  r(x - 2.6, 8.4, 5.2, 7.2, 24); r(x - 3.6 + s * .6, 9, 1.2, 6, 36); r(x + 2.4 - s * .6, 9, 1.2, 6, 36); r(x - 2 + s * 1.2, 15.4, 1.7, 7, 18); r(x + .3 - s * 1.2, 15.4, 1.7, 7, 18);
  const p = k.getImageData(0, 0, 32, 24).data; o.fillStyle = '#1a1a1f'; o.fillRect(0, 0, 640, 480);
  for (let i = 0; i < 768; i++) { const g = p[i * 4]; o.fillStyle = `rgb(${g},${g},${g})`; o.fillRect(i % 32 * 20 + 1, (i >> 5) * 20 + 1, 18, 18); }
};
teken(1800);
if (!stil) { let laatst = 0, bezig = false; const loop = (t) => { if (!bezig) return; if (t - laatst > 90) { teken(t); laatst = t; } requestAnimationFrame(loop); };
  new IntersectionObserver(([x]) => { if (x.isIntersecting !== bezig) { bezig = x.isIntersecting; if (bezig) requestAnimationFrame(loop); } }).observe(oog); }
