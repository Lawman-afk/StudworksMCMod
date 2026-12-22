# The 1.21.1 port

This branch is made from main (Minecraft 26.3) by `tools/backport/port.py`: it reads each of main's files at the commit in
`tools/backport/base.txt`, renames what 1.21.1 names otherwise (IMPORTS, RULES, SIGNATURES), changes what it does otherwise
(FILE_FIXES), makes 1.21.1's item models and recipes from main's, and writes the result here. 26.x's own classes that
1.21.1 lacks have stand-ins in `dev.studworks.port`.

Edited by hand here (`tools/backport/manual.txt`; `--sync` merges main's changes into them):
- `client/BrickCellModel`: 1.21.1's baked model, put in place of the blockstate's once models are baked; the cell's
  faces are found with its model data, as the model isn't told its place when asked for quads;
- `client/PieceItemRenderer`: the pieces' items are `builtin/entity`, drawn by an item renderer;
- `client/StudworksClient`: the registrations of both, and the colours;
- `client/DevRuns`, the cell's blockstate and the mod's `neoforge.mods.toml`.

To bring the branch up to a new commit of main:

    python tools/backport/port.py --sync <main's full hash>

(it needs `build/mcsrc` with 1.21.1's Blocks, Items and EntityType sources, from the build's sources jar), then
`python tools/backport/errs.py <compile log>` sorts what is left. Then run the Lab (`./gradlew runLab`, its `Lab check:`
lines), and commit.
