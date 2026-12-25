// node comprobar.js: checks the page with the page's own code (its notes, its chords, its calendar, its songs) against JPL's orbits, Kepler's table and arithmetic
const fs = require('fs'), path = require('path'), here = f => fs.readFileSync(path.join(__dirname, f), 'utf8'), page = here('index.html'), cut = (a, b) => { const i = page.indexOf(a), j = page.indexOf(b, i); if (i < 0 || j < 0) throw new Error('falta en la página: ' + (i < 0 ? a : b)); return page.slice(i, j); };
const K = new Function('const TAU = 2 * Math.PI, mod = (a, b = 1200) => ((a % b) + b) % b;' + cut('/* ---------- The six notes', "/* ---------- The clock's face") + cut('const DO =', 'const SIGN') + cut('const range =', '\n{') + cut('const SONGS =', 'function card') + cut('const worse =', 'const slowly') + cut('const HIGHER', 'const PIPES') + ';return { MODEL, CHORDS, RANK, NAMES, NOTE, DO, SONGS, note, notes, fit, offAt, PIANO, dayOf, civil, say, lag, range, moon, search, worse, hertz }')();
let bad = 0; const say = (ok, what) => { if (!ok) bad++; console.log(ok ? 'bien' : 'MAL ', what); }, run = g => { let r; do r = g.next(); while (!r.done); return r.value; }, text = page.slice(0, page.indexOf('<script>')).replace(/<[^>]+>/g, '').replace(/\s+/g, ' '), says = s => text.includes(s) || page.includes(s);

// 1. The notes, against the orbits of the JPL (referencia.json: 400 moments taken at random from 3995 BC to 3000)
const ref = JSON.parse(here('referencia.json')), far = Array(6).fill(0); ref.dias.forEach((t, k) => K.notes(t).forEach((v, i) => { far[i] = Math.max(far[i], Math.abs(v - ref.notas[k][i])); }));
say(Math.max(...far) < .3, `notas contra el JPL, lo más que se separan en centésimas de semitono: ${K.NAMES.map((n, i) => n + ' ' + far[i].toFixed(2)).join(', ')}`);

// 2. The nearest pure chord: against trying every root, a hundredth of a cent at a time; and what a piano's own chord is off
const MODES = [[0, 1200 * Math.log2(5 / 4), 1200 * Math.log2(3 / 2)], [0, 1200 * Math.log2(6 / 5), 1200 * Math.log2(3 / 2)]], gap = (a, b) => { const d = (((a - b) % 1200) + 1200) % 1200; return Math.min(d, 1200 - d); };
const slow = n => { let best = 1e9; for (const m of MODES) for (let r = 0; r < 1200; r += .05) { let w = 0; for (const v of n) { w = Math.max(w, Math.min(gap(v, r + m[0]), gap(v, r + m[1]), gap(v, r + m[2]))); if (w >= best) break; } best = Math.min(best, w); } return best; };
let worst = 0; for (let k = 0; k < 60; k++) { const n = K.notes(ref.dias[k * 6]); worst = Math.max(worst, Math.abs(slow(n) - K.fit(n).off)); } for (const c of K.CHORDS.slice(0, 20)) { const n = K.notes(c[0]); worst = Math.max(worst, Math.abs(slow(n) - K.fit(n).off)); } say(worst < .03, `el acorde más cercano, contra probarlos todos: se separan ${worst.toFixed(3)}`);
say(Math.abs(K.fit([0, 400, 700]).off - K.PIANO) < 1e-6 && Math.abs(K.fit([0, 300, 700]).off - K.PIANO) < 1e-6 && K.PIANO.toFixed(1) === '7.8', `un acorde de piano, mayor o menor, se aparta del puro ${K.PIANO.toFixed(2)}`);

// 3. The chords: those the search found with the orbits of the JPL (acordes.json), in the page, and what the text says of them
const found = JSON.parse(here('acordes.json')), good = found.filter(c => c.off <= K.PIANO), at = (y, m, d) => K.dayOf(y, m, d), day = c => K.say(c.jd ?? c[0]);
worst = 0; for (const c of found) worst = Math.max(worst, Math.abs(K.offAt(c.jd) - c.off)); say(found.length === K.CHORDS.length && worst < .1 && found.every(c => (K.offAt(c.jd) <= K.PIANO) === (c.off <= K.PIANO)), `los ${found.length} de menos de una décima de semitono, con las notas de la página: se separan ${worst.toFixed(3)} como mucho y son los mismos ${good.length} los que pasan`);
say(good.length === 20 && good.filter(c => c.jd < at(1619, 1, 1)).length === 17 && says('Son veinte veces') && says('diecisiete ya habían pasado'), 'veinte del 3993 a. C. al 3000, diecisiete antes de 1619');
const best = good.reduce((a, b) => a.off < b.off ? a : b), next = good.find(c => c.jd > at(2026, 12, 25)); say(day(best) === '21 de octubre del 120 a. C.' && says('Destaca la del 21 de octubre del 120 antes de Cristo'), `la más pura, ${day(best)}: ${best.off}`);
const edges = jd => { let a = jd, b = jd; while (K.offAt(a) <= K.PIANO) a -= .001; while (K.offAt(b) <= K.PIANO) b += .001; return [a, b]; }, long = good.map(c => { const [a, b] = edges(c.jd); return (b - a) * 24; }), clock = jd => (((jd - K.lag(2000 + (jd - 2451545) / 365.25) + .5) % 1) * 24 + 2) % 24;
say(Math.min(...long) > 6.9 && Math.max(...long) < 13.5 && Math.abs(long.reduce((a, b) => a + b) / 24 - 8) < .1 && says('entre siete y trece horas') && says('ocho días en siete mil años'), `duran entre ${Math.min(...long).toFixed(1)} y ${Math.max(...long).toFixed(1)} horas; sumados, ${(long.reduce((a, b) => a + b) / 24).toFixed(2)} días`);
const [in75, out75] = edges(next.jd); say(day(next) === '12 de septiembre de 2075' && K.say(in75) === '11 de septiembre de 2075' && clock(in75) > 19.5 && clock(in75) < 20 && clock(out75) > 3.5 && clock(out75) < 4, `la próxima, ${day(next)}; en España, de las ${clock(in75).toFixed(1)} a las ${clock(out75).toFixed(1)} horas`);
say(good.filter(c => { const s = new Set(c.tones.filter((_, i) => i !== 4)); return s.size < 3; }).length === 17, 'sin Venus se caen diecisiete de los veinte');

// 4. Kepler's life, and whoever lives now
const born = at(1571, 12, 27) + .55, life = run(K.search(born, at(1630, 11, 15), 200)); say(K.say(life.jd) === '1 de mayo de 1578' && life.off - K.PIANO < 1 && life.off > K.PIANO, `el mejor de la vida de Kepler, ${K.say(life.jd)}: ${life.off.toFixed(2)}, y le faltó ${(life.off - K.PIANO).toFixed(2)}`);
say(K.offAt(born).toFixed(0) === '92' && K.worse(K.offAt(born)) === 63 && says('desafinaba 92 centésimas') && says('63 suenan peor'), `el día que nació: ${K.offAt(born).toFixed(1)}, y de cada 100 días ${K.worse(K.offAt(born))} suenan peor`);
const now = run(K.search(at(1905, 1, 1), at(2026, 12, 27), 200)), ours = run(K.search(at(1946, 1, 1), at(2026, 12, 27), 200)), older = run(K.search(at(1945, 1, 1), at(1946, 1, 1), 200)), after = run(K.search(at(2017, 6, 1), at(2026, 12, 27), 200)), later = run(K.search(at(2026, 12, 27), at(2076, 1, 1), ours.off, true));
say(now.off > life.off, `el mejor de 1905 a hoy, ${K.say(now.jd)}: ${now.off.toFixed(2)}; nadie que viva hoy ha tenido uno como el suyo`);
say(K.say(ours.jd) === '29 de mayo de 2017' && older.off < ours.off && after.off > ours.off && K.say(later.jd) === '27 de enero de 2052', `el de los nacidos entre 1946 y mayo de 2017, ${K.say(ours.jd)}: ${ours.off.toFixed(2)}; lo supera el del ${K.say(later.jd)}: ${later.off.toFixed(2)}`);

// 5. How often a day is worse: the page's hundred steps, against six thousand days taken at random
let seed = 27; const chance = () => (seed = (seed * 48271) % 2147483647) / 2147483647, many = Array.from({ length: 6000 }, () => K.offAt(at(1500, 1, 1) + chance() * 365250)).sort((a, b) => a - b); worst = 0; for (let q = 5; q < 100; q += 5) worst = Math.max(worst, Math.abs(many[q * 60] - K.RANK[q])); say(worst < 3, `un día cualquiera desafina ${many[3000].toFixed(0)}; los cien escalones se separan ${worst.toFixed(1)} como mucho`);

// 6. The calendar: days that are known, and there and back
const known = [[-4712, 1, 1, -.5], [1582, 10, 4, 2299159.5], [1582, 10, 15, 2299160.5], [2000, 1, 1, 2451544.5], [1571, 12, 27, 2295225.5], [1572, 1, 6, 2295225.5 + 0]]; say(known.slice(0, 5).every(([y, m, d, jd]) => K.dayOf(y, m, d) === jd), 'días julianos que se conocen: el primero de todos, el salto de 1582 y el 1 de enero de 2000');
let back = true; for (let t = 263000.5; t < 2816788; t += 997) { const c = K.civil(t + .5 + K.lag(2000 + (t - 2451545) / 365.25)); if (K.dayOf(c.y, c.m, c.d) !== t) back = false; } say(back, 'ida y vuelta por el calendario durante siete mil años');
const gregorian = new Date((K.dayOf(1571, 12, 27) + .5 - 2440587.5) * 864e5); say(gregorian.getUTCMonth() === 0 && gregorian.getUTCDate() === 6 && says('nació el día de Reyes'), 'el 27 de diciembre de 1571 de su calendario es el 6 de enero del de ahora');

// 7. Kepler's own table (Harmonices mundi V, 4: how far each goes in a day, slowest and fastest, in seconds of arc) against the orbits in 1619
const HIS = [[106, 135], [270, 330], [1574, 2281], [3423, 3678], [5690, 5857], [9840, 23040]], sec = n => 2 ** (n / 1200) * 206264.806; worst = 0; HIS.forEach((h, i) => K.range(i, at(1619, 1, 1)).forEach((n, k) => { worst = Math.max(worst, Math.abs(h[k] / sec(n) - 1)); })); say(worst < .02 && says('ni un dos por ciento'), `su tabla falla como mucho un ${(100 * worst).toFixed(2)} por ciento`);
const e = K.range(3, at(1619, 1, 1)).map(v => K.NOTE[Math.round((((v - K.DO) % 1200) + 1200) % 1200 / 100) % 12]); say(e.join() === 'sol,sol♯' && says('sol y sol sostenido'), `la Tierra va de ${e[0]} a ${e[1]}`);
const two = K.range(3, at(1619, 1, 1)), ven = K.range(4, at(1619, 1, 1)), inside = [[3, 4], [2, 3], [5, 8], [3, 5], [4, 5], [5, 6], [1, 2]].filter(([a, b]) => { const c = 1200 * Math.log2(b / a); return c > ven[0] - two[1] && c < ven[1] - two[0]; }); say(inside.length === 2, `entre la Tierra y Venus caben ${inside.length} consonancias: ${inside.map(f => f.join('/')).join(' y ')}`);

// 8. The songs: each note's place on its staff is as many semitones up as the page says
const STEP = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 }, L = 'CDEFGAB', pitch = (g, k) => { const s = L.indexOf(g.clef) + g.at[k] - g.line, o = Math.floor(s / 7); return 12 * o + STEP[L[s - 7 * o]] - (g.flat?.includes(k) ? 1 : 0); };
say(K.SONGS.every(g => g.at.length === g.up.length && g.at.every((_, k) => pitch(g, k) - pitch(g, 0) === g.up[k])), 'las siete partituras: cada nota está en su línea');
say(K.SONGS.map(g => g.at.map((_, k) => { const s = ((L.indexOf(g.clef) + g.at[k] - g.line) % 7 + 7) % 7; return L[s] + (g.flat?.includes(k) ? 'b' : ''); }).join('')).join(' ') === 'GABAG GABbAG FGABbCBbAGF GAbG EEE CDEFGABCDECGEC GABCBAG', 'y son las del libro impreso: G A B A G, G A Bb A G, F G A Bb C…');
const turns = K.SONGS.map(g => g.period), real = [10759, 4332.6, 686.98, 365.26, 224.7, 87.969, 27.5546]; say(turns.every((p, i) => Math.abs(p / real[i] - 1) < .006), `las vueltas, en días: ${turns.map(p => p.toFixed(1)).join(', ')}`);
const top = K.SONGS.map(g => { const v = Array.from({ length: 121 }, (_, k) => g.tone(g.from + g.period * k / 120)); return v.indexOf(Math.max(...v)) / 120; }); say(top.every((p, i) => i === 4 || Math.abs(p - .5) < .09), `cada canción empieza en lo más lento y llega a lo más alto a media vuelta: ${top.map(p => p.toFixed(2)).join(' ')}`);

// 9. The octaves: what one hears stays in a choir's range, and the Earth's own note is thirty-three and a half octaves below
const hz = K.NAMES.map((_, i) => K.range(i, at(2026, 12, 27)).map(n => K.hertz(i, n))); say(hz.every(([a, b]) => a > 80 && b < 1400), `lo que se oye, en hercios: ${hz.map(([a, b]) => a.toFixed(0) + '–' + b.toFixed(0)).join(', ')}`);
const below = Math.log2((hz[3][0] + hz[3][1]) / 2 * 365.25 * 86400); say(Math.abs(below - 33.5) < .15 && says('treinta y tres octavas y media'), `la nota de la Tierra está ${below.toFixed(2)} octavas por debajo`);

// 10. The day the world began: how badly they sang, and how many turns Mercury has made since
const first = at(-3992, 7, 24) + 15.7 / 24 + K.lag(-3992); say(Math.abs(K.offAt(first) - 105.7) < 1 && says('24 de julio del 3993 a. C.'), `la tarde de la Creación desafinaban ${K.offAt(first).toFixed(0)}`); const laps = (at(1621, 1, 1) - first) / 87.969; say(Math.abs(laps / 23000 - 1) < .02, `Mercurio había dado ${laps.toFixed(0)} vueltas en 1621`);
const minutes = (at(3000, 1, 1) - at(-3992, 7, 24)); say(Math.abs(minutes / 2.5e6 - 1) < .03 && minutes / 1440 / 365.25 > 4.7 && minutes / 1440 / 365.25 < 5, `${minutes} días, a uno por minuto: ${(minutes / 1440 / 365.25).toFixed(2)} años`);
console.log(bad ? `${bad} MAL` : 'todo bien'); process.exit(bad ? 1 : 0);
