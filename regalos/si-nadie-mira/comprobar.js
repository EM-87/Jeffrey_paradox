// node comprobar.js: checks the page with the page's own code (its Ring, its poem, its tune), and the sizes with the constants.
const fs = require('fs'), path = require('path'), page = fs.readFileSync(path.join(__dirname, 'index.html'), 'utf8'), TAU = 2 * Math.PI;
const cut = (a, b) => page.slice(page.indexOf(a), page.indexOf(b)), { Ring, C, N, WIDE } = new Function('TAU', cut('const WIDE', 'const minute = new Ring') + ';return { Ring, C, N, WIDE }')(TAU);
let bad = 0; const say = (ok, what) => { if (!ok) bad++; console.log(ok ? 'bien' : 'MAL ', what); };
const number = (re, of = page) => +re.exec(of)[1], near = (a, b, by) => Math.abs(a - b) <= by, gcd = (a, b) => b ? gcd(b, a % b) : a;

// 1. The sizes: a free particle on a ring of radius r comes back whole after T = 4π·m·r²/ħ
const hbar = 1.054571817e-34, h = 6.62607015e-34, e = 1.602176634e-19, me = 9.1093837015e-31, mmu = 1.883531627e-28, r = (m, T) => Math.sqrt(T * hbar / (4 * Math.PI * m)) * 1e3;
say(near(r(me, 60), number(/R_E = ([\d.]+)/), .001), `electrón, un minuto: ${(2 * r(me, 60)).toFixed(2)} mm de lado a lado`);
say(near(r(mmu, 3600), number(/R_MU = ([\d.]+)/), .001), `muón, una hora: ${(2 * r(mmu, 3600)).toFixed(2)} mm (moneda de 2 €: 25,75), y pesa ${(mmu / me).toFixed(1)} veces más`);
const field = h / e / 120 / (Math.PI * (r(me, 60) / 1e3) ** 2); say(near(field * 1e15, 20, .5), `campo para avanzar una rayita por minuto: ${(field * 1e15).toFixed(1)} fT; el de la Tierra (45 µT) es ${(45e-6 / field / 1e9).toFixed(2)} mil millones de veces mayor`);

// 2. The wave: against a sum done turn by turn, and whole at its mark every minute
const ring = new Ring(1024, 60e3, 1 / 60); ring.put(0, 0, 0); let worst = 0;
for (const t of [0, 7e3, 23e3, 60e3 * 17 + 41237]) {
  ring.wave(t); for (let j = 0; j < ring.M; j += 31) { let re = 0, im = 0; for (let n = -N; n <= N; n++) { const x = t / 60e3, p = TAU * (n * j / ring.M - n * n * x - n * x / 60), c = C[Math.abs(n)]; re += c * Math.cos(p); im += c * Math.sin(p); } worst = Math.max(worst, Math.hypot(re - ring.re[j], im - ring.im[j])); }
}
say(worst < 1e-9, `la onda es la suma de sus vueltas: diferencia máxima ${worst.toExponential(1)}`);
let marks = true; for (let k = 0; k < 60; k++) { const p = ring.places(k * 60e3); marks &&= p.length === 1 && near((p[0].at * 60 - k + 90) % 60 - 30, 0, .01); } say(marks, 'entero en su rayita los sesenta minutos de una hora');

// 3. The places at each second: as many as the arithmetic says, and thirty at the primes from 7 to 59, at 1 and at 49
const primes = []; for (let n = 2; n < 60; n++) if (primes.every(p => n % p)) primes.push(n);
const places = Array.from({ length: 60 }, (_, s) => ring.places(s * 1e3).length), theory = s => { const q = 60 / gcd(s, 60); return q % 2 ? q : q / 2; };
say(places.every((n, s) => n === theory(s)), 'sitios por segundo: ' + places.join(' '));
say(places.every((n, s) => (n === 30) === (s === 1 || s === 49 || primes.includes(s) && s > 5)), 'en treinta: los primos del 7 al 59, el 1 y el 49');
let last = 0; for (let n = 2; n <= 5000; n++) { let liars = 0; for (let k = 2; k < n && liars < 2; k++) if (gcd(k, n) === 1 && !prime(k)) liars++; if (liars < 2) last = n; } say(last === 60, `el último número con menos de dos impostores compuestos, hasta 5000: ${last}`);
function prime(k) { for (let d = 2; d * d <= k; d++) if (k % d === 0) return false; return true; }

// 3b. The hands of the waves: their drawing repeats every so many as there are places; and when it comes back upside down, none of them is its own mark
const { repeats } = new Function(cut('const HANDS', 'const ink') + ';return { repeats }')(), still = new Ring(1024, 60e3, 0); still.put(0, 0, 0);
say(places.every((n, s) => { const { d, over } = repeats(s), home = still.places(s * 1e3).some(p => near((p.at + .5) % 1, .5, .004)); return d === n && home === !over; }), 'las manecillas repiten su dibujo cada tantas como sitios hay, y del revés si ninguno es el suyo');

// 4. A look: harmless on the dot, and otherwise one place with the odds of the wave
const looks = (t, many) => Array.from({ length: many }, () => { const q = new Ring(1024, 60e3, 1 / 60); q.put(0, 0, 0); return q.look(t); });
say(looks(60e3 * 9, 300).every(p => near(p * 60, 9, 1)), 'mirado en punto sigue en su minuto');
const seen = looks(23e3, 6000), bins = new Float64Array(16), odds = new Float64Array(16); seen.forEach(p => bins[Math.floor(p * 16)]++); ring.wave(23e3); for (let i = 0; i < 1024; i++) odds[i >> 6] += (ring.re[i] ** 2 + ring.im[i] ** 2) / 1024;
const chi = bins.reduce((s, b, i) => s + (b - 6000 * odds[i]) ** 2 / (6000 * odds[i]), 0); say(chi < 45, `mirado en el segundo 23 sale con el azar de la onda: chi² ${chi.toFixed(1)} con 15 grados`);

// 5. Seventeen of everything
const poem = eval(/\[\['Si'.*?\]\]/.exec(page)[0]), tune = eval(/TUNE = (\[[\d, ]+\])/.exec(page)[1]);
say(poem.map(l => l.length).join() === '5,7,5' && primes.length === 17 && tune.length === 17, `sílabas ${poem.map(l => l.length).join('-')}, segundos primos ${primes.length}, notas ${tune.length}: «${poem.map(l => l.join('')).join(' / ')}»`);
console.log(bad ? `${bad} MAL` : 'todo bien'); process.exit(bad ? 1 : 0);
