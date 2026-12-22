"""Writes studworks/ldraw_colours.txt: every colour LDraw knows (its LDConfig.ldr), as code, RGB and s or t (solid or
see-through), so a set's colours the palette lacks come in as the nearest one it has.

    python tools/ldraw_colours.py CACHE   (the library's complete.zip)
"""
import re
import sys
import zipfile

z = zipfile.ZipFile(sys.argv[1])
name = next(n for n in z.namelist() if n.lower().endswith("ldconfig.ldr"))
out = []
for line in z.read(name).decode("utf-8", "replace").splitlines():
    m = re.match(r"0 !COLOUR \S+\s+CODE\s+(\d+)\s+VALUE\s+#(\w{6})\s+EDGE\s+\S+(.*)", line)
    if m and int(m[1]) not in (16, 24):
        out.append(f"{m[1]} {m[2]} {'t' if 'ALPHA' in m[3] else 's'}")
open("src/main/resources/studworks/ldraw_colours.txt", "w", encoding="utf-8", newline="\n").write("\n".join(out) + "\n")
print(len(out), "colours")
