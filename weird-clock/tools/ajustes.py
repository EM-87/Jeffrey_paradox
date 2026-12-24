"""ajustes.py <repo> <date in Spanish> <version> : docs/AJUSTES.md, made from the code — a row for each key of Prefs."""
import glob, os, re, sys
repo, date, version = sys.argv[1:4]
A = os.path.join(repo, "weird-clock/app/src"); J = os.path.join(A, "main/java/com/em87/weirdclock"); T = os.path.join(A, "test/java/com/em87/weirdclock")
read = lambda p: open(p, encoding="utf-8").read()
named = lambda p: set(re.findall(r'\bPrefs\.([A-Z0-9_]+)', read(p)))
literal = lambda p: named(p) | set(re.findall(r'"(pref_[a-z0-9_]+)"', read(p)))
main = {os.path.basename(p)[:-3]: named(p) for p in sorted(glob.glob(J + "/*.kt")) if not p.endswith("/Prefs.kt")}
tests = {os.path.basename(p)[:-3]: literal(p) for p in sorted(glob.glob(T + "/*.kt"))}
xml = "".join(read(p) for p in glob.glob(A + "/main/res/xml/*.xml"))
rows = []
for name, key in re.findall(r'const val ([A-Z0-9_]+) = "(pref_[a-z0-9_]+)"', read(J + "/Prefs.kt")):
    rows.append((key, "sí" if 'android:key="%s"' % key in xml else "no", [n for n, t in main.items() if name in t or key in t], sum(1 for t in tests.values() if name in t or key in t)))
none = [r[0] for r in rows if r[3] == 0]
print("""# Ajustes de Weird Clock: quién los lee y qué pruebas los nombran

Generado del código el %s (versión %s). Una fila por clave de `Prefs`:
si sale en las pantallas de Ajustes, qué archivos de la app la leen, y en cuántos archivos de prueba aparece.
Una prueba que la nombra no garantiza que pruebe todos sus cruces; una sin ninguna es un hueco seguro.

Claves: %d. Sin ninguna prueba que las nombre: %d.

| Clave | En Ajustes | La leen | Pruebas |
| --- | --- | --- | --- |""" % (date, version, len(rows), len(none)))
for key, shown, who, n in rows: print("| `%s` | %s | %s | %d |" % (key, shown, ", ".join(who) or "—", n))
print("\n## Sin ninguna prueba que las nombre\n")
for key in none: print("- `%s`" % key)
