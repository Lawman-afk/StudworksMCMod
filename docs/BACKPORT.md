# The 26.1.2 port

This branch is made from main (Minecraft 26.3) by `tools/backport/port.py`: it reads each of main's files at the commit in
`tools/backport/base.txt`, renames what 26.1.2 names otherwise and writes the result here; `tools/backport/manual.txt` lists
the files edited by hand here (`--sync` merges main's changes into them). The build files are this branch's own.

    python tools/backport/port.py --sync <main's full hash>

then `python tools/backport/errs.py <compile log>` sorts what is left; run the Lab (`./gradlew runLab`, its `Lab check:`
lines), and commit.
