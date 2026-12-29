#!/usr/bin/env python3
"""The places of the clock: src/placetab.h from tools/cities.txt and the IANA
time zone database, and tests/placeref.h, what Python's own reading of that
database says the offsets are, to check ours against.

    gen_places.py ZONEINFO

ZONEINFO is where the zone files are, in the short form (zic -b slim) that
Python's tzdata package has them in, and Debian's /usr/share/zoneinfo not:
    pip install --target DIR tzdata; gen_places.py DIR/tzdata/zoneinfo
By hand, when there is a new tzdata or a new city; what it writes is kept.
The rules are taken from the line of text every zone file ends in, a POSIX
TZ string ("CET-1CEST,M3.5.0,M10.5.0/3"): what holds from the last change
on. Where the changes are still written out one by one for years to come
(Gaza: summer time stops for Ramadan) they are written out here too.
"""
import datetime
import os
import re
import struct
import sys
import unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if len(sys.argv) != 2:
    sys.exit(__doc__)
ZONEINFO = sys.argv[1]
EPOCH = 946684800                        # 2000-01-01, UNIX time
FROM = datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc).timestamp()

# The countries, as short as they are said.
COUNTRY = {
    'AD': 'Andorra', 'AE': 'Emiratos Árabes', 'AF': 'Afganistán', 'AG': 'Antigua y Barbuda', 'AI': 'Anguila',
    'AL': 'Albania', 'AM': 'Armenia', 'AO': 'Angola', 'AQ': 'Antártida', 'AR': 'Argentina', 'AS': 'Samoa Americana',
    'AT': 'Austria', 'AU': 'Australia', 'AW': 'Aruba', 'AX': 'Islas Åland', 'AZ': 'Azerbaiyán', 'BA': 'Bosnia',
    'BB': 'Barbados', 'BD': 'Bangladés', 'BE': 'Bélgica', 'BF': 'Burkina Faso', 'BG': 'Bulgaria', 'BH': 'Baréin',
    'BI': 'Burundi', 'BJ': 'Benín', 'BL': 'San Bartolomé', 'BM': 'Bermudas', 'BN': 'Brunéi', 'BO': 'Bolivia',
    'BQ': 'Caribe neerlandés', 'BR': 'Brasil', 'BS': 'Bahamas', 'BT': 'Bután', 'BW': 'Botsuana', 'BY': 'Bielorrusia',
    'BZ': 'Belice', 'CA': 'Canadá', 'CC': 'Islas Cocos', 'CD': 'R. D. del Congo', 'CF': 'Centroáfrica',
    'CG': 'Congo', 'CH': 'Suiza', 'CI': 'Costa de Marfil', 'CK': 'Islas Cook', 'CL': 'Chile', 'CM': 'Camerún',
    'CN': 'China', 'CO': 'Colombia', 'CR': 'Costa Rica', 'CU': 'Cuba', 'CV': 'Cabo Verde', 'CW': 'Curazao',
    'CX': 'Isla de Navidad', 'CY': 'Chipre', 'CZ': 'Chequia', 'DE': 'Alemania', 'DJ': 'Yibuti', 'DK': 'Dinamarca',
    'DM': 'Dominica', 'DO': 'Rep. Dominicana', 'DZ': 'Argelia', 'EC': 'Ecuador', 'EE': 'Estonia', 'EG': 'Egipto',
    'EH': 'Sáhara Occidental', 'ER': 'Eritrea', 'ES': 'España', 'ET': 'Etiopía', 'FI': 'Finlandia', 'FJ': 'Fiyi',
    'FK': 'Islas Malvinas', 'FM': 'Micronesia', 'FO': 'Islas Feroe', 'FR': 'Francia', 'GA': 'Gabón',
    'GB': 'Reino Unido', 'GD': 'Granada', 'GE': 'Georgia', 'GF': 'Guayana Francesa', 'GG': 'Guernesey',
    'GH': 'Ghana', 'GI': 'Gibraltar', 'GL': 'Groenlandia', 'GM': 'Gambia', 'GN': 'Guinea', 'GP': 'Guadalupe',
    'GQ': 'Guinea Ecuatorial', 'GR': 'Grecia', 'GS': 'Georgia del Sur', 'GT': 'Guatemala', 'GU': 'Guam',
    'GW': 'Guinea-Bisáu', 'GY': 'Guyana', 'HK': 'China', 'HN': 'Honduras', 'HR': 'Croacia', 'HT': 'Haití',
    'HU': 'Hungría', 'ID': 'Indonesia', 'IE': 'Irlanda', 'IL': 'Israel', 'IM': 'Isla de Man', 'IN': 'India',
    'IO': 'Océano Índico', 'IQ': 'Irak', 'IR': 'Irán', 'IS': 'Islandia', 'IT': 'Italia', 'JE': 'Jersey',
    'JM': 'Jamaica', 'JO': 'Jordania', 'JP': 'Japón', 'KE': 'Kenia', 'KG': 'Kirguistán', 'KH': 'Camboya',
    'KI': 'Kiribati', 'KM': 'Comoras', 'KN': 'San Cristóbal', 'KP': 'Corea del Norte', 'KR': 'Corea del Sur',
    'KW': 'Kuwait', 'KY': 'Islas Caimán', 'KZ': 'Kazajistán', 'LA': 'Laos', 'LB': 'Líbano', 'LC': 'Santa Lucía',
    'LI': 'Liechtenstein', 'LK': 'Sri Lanka', 'LR': 'Liberia', 'LS': 'Lesoto', 'LT': 'Lituania', 'LU': 'Luxemburgo',
    'LV': 'Letonia', 'LY': 'Libia', 'MA': 'Marruecos', 'MC': 'Mónaco', 'MD': 'Moldavia', 'ME': 'Montenegro',
    'MF': 'San Martín', 'MG': 'Madagascar', 'MH': 'Islas Marshall', 'MK': 'Macedonia del Norte', 'ML': 'Mali',
    'MM': 'Birmania', 'MN': 'Mongolia', 'MO': 'China', 'MP': 'Marianas del Norte', 'MQ': 'Martinica',
    'MR': 'Mauritania', 'MS': 'Montserrat', 'MT': 'Malta', 'MU': 'Mauricio', 'MV': 'Maldivas', 'MW': 'Malaui',
    'MX': 'México', 'MY': 'Malasia', 'MZ': 'Mozambique', 'NA': 'Namibia', 'NC': 'Nueva Caledonia', 'NE': 'Níger',
    'NF': 'Isla Norfolk', 'NG': 'Nigeria', 'NI': 'Nicaragua', 'NL': 'Países Bajos', 'NO': 'Noruega', 'NP': 'Nepal',
    'NR': 'Nauru', 'NU': 'Niue', 'NZ': 'Nueva Zelanda', 'OM': 'Omán', 'PA': 'Panamá', 'PE': 'Perú',
    'PF': 'Polinesia Francesa', 'PG': 'Papúa N. Guinea', 'PH': 'Filipinas', 'PK': 'Pakistán', 'PL': 'Polonia',
    'PM': 'San Pedro y Miquelón', 'PN': 'Islas Pitcairn', 'PR': 'Puerto Rico', 'PS': 'Palestina', 'PT': 'Portugal',
    'PW': 'Palaos', 'PY': 'Paraguay', 'QA': 'Catar', 'RE': 'Reunión', 'RO': 'Rumanía', 'RS': 'Serbia', 'RU': 'Rusia',
    'UA': 'Ucrania', 'RW': 'Ruanda', 'SA': 'Arabia Saudí', 'SB': 'Islas Salomón', 'SC': 'Seychelles', 'SD': 'Sudán',
    'SE': 'Suecia', 'SG': 'Singapur', 'SH': 'Santa Elena', 'SI': 'Eslovenia', 'SJ': 'Svalbard', 'SK': 'Eslovaquia',
    'SL': 'Sierra Leona', 'SM': 'San Marino', 'SN': 'Senegal', 'SO': 'Somalia', 'SR': 'Surinam', 'SS': 'Sudán del Sur',
    'ST': 'Santo Tomé', 'SV': 'El Salvador', 'SX': 'San Martín', 'SY': 'Siria', 'SZ': 'Esuatini',
    'TC': 'Turcas y Caicos', 'TD': 'Chad', 'TF': 'Tierras Australes', 'TG': 'Togo', 'TH': 'Tailandia',
    'TJ': 'Tayikistán', 'TK': 'Tokelau', 'TL': 'Timor Oriental', 'TM': 'Turkmenistán', 'TN': 'Túnez', 'TO': 'Tonga',
    'TR': 'Turquía', 'TT': 'Trinidad y Tobago', 'TV': 'Tuvalu', 'TW': 'Taiwán', 'TZ': 'Tanzania', 'UG': 'Uganda',
    'UM': 'Estados Unidos', 'US': 'Estados Unidos', 'UY': 'Uruguay', 'UZ': 'Uzbekistán', 'VA': 'Vaticano',
    'VC': 'San Vicente', 'VE': 'Venezuela', 'VG': 'Islas Vírgenes', 'VI': 'Islas Vírgenes', 'VN': 'Vietnam',
    'VU': 'Vanuatu', 'WF': 'Wallis y Futuna', 'WS': 'Samoa', 'YE': 'Yemen', 'YT': 'Mayotte', 'ZA': 'Sudáfrica',
    'ZM': 'Zambia', 'ZW': 'Zimbabue',
}
# And in English, where the database's own list of them (iso3166.tab) says it
# at more length, or as nobody does.
IN_ENGLISH = {
    'AE': 'UAE', 'AG': 'Antigua and Barbuda', 'AS': 'American Samoa', 'BA': 'Bosnia', 'BL': 'Saint Barthélemy',
    'BQ': 'Dutch Caribbean', 'CC': 'Cocos Islands', 'CD': 'DR Congo', 'CG': 'Congo', 'CI': 'Ivory Coast',
    'CZ': 'Czechia', 'GB': 'United Kingdom', 'GS': 'South Georgia', 'HK': 'China', 'IO': 'Indian Ocean',
    'KN': 'Saint Kitts', 'KP': 'North Korea', 'KR': 'South Korea', 'LC': 'Saint Lucia', 'MF': 'Saint Martin',
    'MM': 'Myanmar', 'MO': 'China', 'MP': 'Northern Marianas', 'PM': 'St Pierre and Miquelon',
    'PN': 'Pitcairn Islands', 'SH': 'Saint Helena', 'SJ': 'Svalbard', 'ST': 'São Tomé', 'SX': 'Saint Martin',
    'SZ': 'Eswatini', 'TC': 'Turks and Caicos', 'TF': 'French Southern Lands', 'TT': 'Trinidad and Tobago',
    'UM': 'United States', 'VC': 'Saint Vincent', 'VG': 'Virgin Islands', 'VI': 'Virgin Islands',
    'WF': 'Wallis and Futuna', 'WS': 'Samoa',
}
# Where the hours are written out of twelve: what the CLDR (48) has first.
TWELVE = set("""
    AE AG AL AR AS AU BB BD BH BM BN BO BS BT CA CL CO CR CU CY DJ DM DO DZ EC EG EH ER ET FJ FM GD GH GM GR GT GU GY
    HK HN IN IQ JM JO KH KI KN KP KR KW KY LB LC LR LS LY MH MO MP MR MW MX MY NA NI NZ OM PA PE PG PH PK PR PS PW PY
    QA SA SB SD SG SL SO SS SV SY SZ TC TD TN TO TT TW UM US UY VC VE VG VI VU WS YE ZM""".split())


def degrees(s):
    """"+4024-00341" or "+682730+0202640" -> hundredths of a degree."""
    out = []
    for p in re.match(r'([+-]\d+)([+-]\d+)$', s).groups():
        d, whole = p[1:], 2 if len(out) == 0 else 3
        v = int(d[:whole]) + int(d[whole:whole + 2]) / 60 + (int(d[whole + 2:]) / 3600 if len(d) > whole + 2 else 0)
        out.append(round(100 * (-v if p[0] == '-' else v)))
    return out


def zone_file(zone):
    """Its changes, as (UNIX time, offset, summer), and its last line."""
    b = open(os.path.join(ZONEINFO, zone), 'rb').read()

    def head(at):
        return struct.unpack('>6l', b[at + 20:at + 44])
    isut, isstd, leap, times, types, chars = head(0)
    at = 44 + times * 5 + types * 6 + chars + leap * 8 + isstd + isut
    isut, isstd, leap, times, types, chars = head(at)
    at += 44
    when = struct.unpack('>%dq' % times, b[at:at + 8 * times])
    which = b[at + 8 * times:at + 9 * times]
    kinds = [struct.unpack('>lBB', b[at + 9 * times + 6 * i:at + 9 * times + 6 * i + 6]) for i in range(types)]
    return [(t, kinds[k][0], kinds[k][1]) for t, k in zip(when, which)], b.rstrip(b'\n').split(b'\n')[-1].decode()


def hms(s):
    """"-1:30" -> minutes."""
    neg = s.startswith('-')
    p = [int(x) for x in s.lstrip('+-').split(':')] + [0, 0]
    v = p[0] * 60 + p[1]
    return -v if neg else v


def rule_of(tz):
    """A TZ string -> standard minutes east, and the rule or None: when
    summer time starts and ends, (month, week, day, minutes) in the time of
    before it, and how much it is."""
    name = r'(?:<[^>]+>|[A-Za-z]+)'
    m = re.match('(%s)([-+0-9:]+)(?:(%s)([-+0-9:]+)?(?:,(.*))?)?$' % (name, name), tz)
    std = -hms(m.group(2))
    if not m.group(3):
        return std, None
    summer = -hms(m.group(4)) if m.group(4) else std + 60
    ends = []
    for part in m.group(5).split(','):
        day, _, at = part.partition('/')
        mo, wk, wd = (int(x) for x in day[1:].split('.'))
        ends.append((mo, wk, wd, hms(at) if at else 120))
    on, off = ends
    if summer < std:                     # Ireland, whose winter is the exception
        std, summer, on, off = summer, std, off, on
    return std, (on, off, summer - std)


def plain(s, english=0):
    """What it is put in order by: without accents or signs, but for the
    Spanish letter that has one."""
    out = ''
    for c in unicodedata.normalize('NFC', s.lower()):
        if c == 'ñ' and not english:
            out += 'n~'
        elif c == 'ø':
            out += 'o'
        elif c != "'":
            out += unicodedata.normalize('NFD', c)[0]
    return out


def main():
    places, zones = [], {}
    tab = {}
    for line in open(os.path.join(ZONEINFO, 'zone.tab')):
        if not line.startswith('#'):
            f = line.rstrip('\n').split('\t')
            tab[f[2]] = (f[0], degrees(f[1]))
    english = dict(line.rstrip('\n').split('\t') for line in open(os.path.join(ZONEINFO, 'iso3166.tab'), encoding='utf-8')
                   if not line.startswith('#'))
    english.update(IN_ENGLISH)
    first = None
    for line in open(os.path.join(ROOT, 'tools/cities.txt'), encoding='utf-8'):
        line = line.rstrip('\n')
        if line.startswith('# --- up to here'):
            first = len(places)
        if not line or line.startswith('#'):
            continue
        f = line.split('|')
        if len(f) == 2:
            country, (lat, lon) = tab[f[0]]
        else:
            lat, lon, country = round(float(f[2]) * 100), round(float(f[3]) * 100), f[4]
        names = f[1].split('=')
        places.append(((names[0], names[-1]), lat, lon, f[0], country))
    for tongue in (0, 1):
        assert len({p[0][tongue] for p in places}) == len(places)

    # The rules, each once; the changes written out, where they are.
    rules, jumps = [None], []
    for p in places:
        z = p[3]
        if z in zones:
            continue
        changes, last = zone_file(z)
        std, rule = rule_of(last)
        ahead = [c for c in changes if c[0] >= FROM + 3 * 365 * 86400]
        if len(ahead) > 4:
            late = [c for c in changes if c[0] >= FROM]
            assert [c[2] for c in late] == [1 - i % 2 for i in range(len(late))]
            rule = rule + (len(jumps), len(late))
            jumps += [int(c[0]) - EPOCH for c in late]
            same = [r for r in rules if r and len(r) == 5 and
                    jumps[r[3]:r[3] + r[4]] == jumps[rule[3]:]]
            if same:
                jumps, rule = jumps[:rule[3]], same[0]
        if rule not in rules:
            rules.append(rule)
        zones[z] = (std, rules.index(rule))
    def land(c):
        return COUNTRY[c], english[c], int(c in TWELVE)
    lands = sorted({land(p[4]) for p in places}, key=lambda c: (plain(c[0]), c))

    # In each language, the order of its names, and where each letter starts.
    orders = []
    for tongue in (0, 1):
        order = sorted(range(len(places)), key=lambda i: plain(places[i][0][tongue], tongue))
        letters = {}
        for at, i in enumerate(order):
            letters.setdefault(plain(places[i][0][tongue], tongue)[0].upper(), at)
        orders.append((order, letters))
    # The tour of the world: the first of them, from west to east, with only
    # one of the Spanish.
    tour = sorted((i for i in range(first) if places[i][4] != 'ES' or i == 0), key=lambda i: places[i][2])

    version = 'unknown'
    try:
        version = open(os.path.join(ZONEINFO, 'tzdata.zi')).readline().split()[-1]
    except OSError:
        pass
    with open(os.path.join(ROOT, 'src/placetab.h'), 'w', encoding='utf-8') as f:
        w = f.write
        w('/* placetab.h: made by tools/gen_places.py from tools/cities.txt and the IANA\n'
          ' * time zone database, version %s. Not by hand. */\n\n' % version)
        w('static const struct { const char *names[LANGUAGES]; u8 twelve; } COUNTRIES[] = {\n')
        for c in lands:
            w('    {{"%s", "%s"}, %d},\n' % c)
        w('};\n\nstatic const DstRule RULES[] = {\n')
        for r in rules:
            if not r:
                w('    {0},\n')
                continue
            on, off, by = r[:3]
            at, n = r[3:] if len(r) == 5 else (0, 0)
            w('    {%d, %d, %d,  %d, %d, %d,  %d, %d,  %d,  %d, %d},\n' % (on[:3] + off[:3] + (on[3], off[3], by, at, n)))
        w('};\n\nstatic const u32 JUMPS[] = {')
        for i, j in enumerate(jumps):
            w('%s%du,' % ('\n    ' if i % 8 == 0 else ' ', j))
        w('\n};\n\nconst Place PLACES[] = {\n')
        for name, lat, lon, zone, c in places:
            std, r = zones[zone]
            w('    {{"%s", "%s"}, %d, %d, %d, %d, %d},\n' % (
                name + (lat, lon, std, r, lands.index(land(c)))))
        w('};\n')
        for (order, letters), tongue in zip(orders, ('ES', 'EN')):
            w('\nstatic const u16 ORDER_%s[] = {' % tongue)
            for i, j in enumerate(order):
                w('%s%d,' % ('\n    ' if i % 16 == 0 else ' ', j))
            w('\n};\nstatic const u16 AT_%s[] = {%s, %d};\n' % (
                tongue, ', '.join(str(v) for v in letters.values()), len(order)))
        w('\nconst u16 *const PLACE_ORDER[LANGUAGES] = {ORDER_ES, ORDER_EN};\n'
          'const char *const PLACE_LETTERS[LANGUAGES] = {"%s", "%s"};\n'
          'const u16 *const PLACE_AT[LANGUAGES] = {AT_ES, AT_EN};\n' % tuple(''.join(l) for _, l in orders))
        w('\nstatic const u8 TOUR[] = {%s};\n' % ', '.join(str(i) for i in tour))

    # What the offsets are, as Python reads them: a winter's and a summer's
    # noon of every place, and both sides of every change of every rule.
    os.environ['PYTHONTZPATH'] = ZONEINFO
    import zoneinfo
    zoneinfo.reset_tzpath([ZONEINFO])

    def offset(zone, t):
        at = datetime.datetime.fromtimestamp(t + EPOCH, zoneinfo.ZoneInfo(zone))
        return int(at.utcoffset().total_seconds() / 60)
    with open(os.path.join(ROOT, 'tests/placeref.h'), 'w', encoding='utf-8') as f:
        w = f.write
        w('/* placeref.h: made by tools/gen_places.py: offsets as Python\'s zoneinfo has\n'
          ' * them, tzdata %s. */\n\n' % version)
        jan, jul = 947894400, 963532800      # 2030-01-15 12:00 and 2030-07-15 12:00, from 2000
        w('#define REF_JAN %du\n#define REF_JUL %du\n' % (jan, jul))
        w('static const short REF_YEAR[][2] = {\n')
        for p in places:
            w('    {%d, %d},   /* %s */\n' % (offset(p[3], jan), offset(p[3], jul), p[0][0]))
        w('};\n\n/* place, UTC, minutes: the second before a change, and the change. */\n')
        w('static const struct { short place; u32 at; short is; } REF_CHANGE[] = {\n')
        done = set()
        for i, p in enumerate(places):
            std, r = zones[p[3]]
            if not r or (r, std) in done:
                continue
            done.add((r, std))
            t0 = 820540800                   # 2026-01-01, from 2000
            for year in (0, 1, 2, 3, 4, 7, 11, 13, 14, 19, 24, 33, 40):
                a = t0 + int(year * 365.25 * 86400)
                was = offset(p[3], a)
                for h in range(1, 366 * 24):
                    now = offset(p[3], a + h * 3600)
                    if now == was:
                        continue
                    lo, hi = a + (h - 1) * 3600, a + h * 3600
                    while hi - lo > 1:
                        mid = (lo + hi) // 2
                        if offset(p[3], mid) == was:
                            lo = mid
                        else:
                            hi = mid
                    w('    {%d, %du, %d}, {%d, %du, %d},\n' % (i, lo, was, i, hi, now))
                    was = now
        w('};\n')
    print('%d places, %d rules, %d written out, %d countries, tour of %d, tzdata %s' % (
        len(places), len(rules) - 1, len(jumps), len(lands), len(tour), version))


main()
