# Studworks — Progress

Last updated: 2026-12-22 (ports, upload prepared)

| Part | State |
|---|---|
| Design (DESIGN.md) | agreed 2026-12-20 |
| Name | Studworks (the user's); clear on Modrinth and CurseForge (the user's search) |
| Project (26.3 main) | set up from Automated Chiseling's build; empty mod builds and deploys to Studwork26.3 |
| §13 step 1: brick cells, first moulds, snap placing, chunk-mesh drawing, collision | first pass done (2026-12-20): 33 moulds, 10 colours, placing/taking/turning by hand with a ghost, seams, walking on pieces; Lab 9/9 checks; 5,000 pieces cost no measurable frame time. Done since: no gaps (the user's look), the game's outline hidden on cells, studs under other cells' pieces hidden, a destroyed cell drops every piece in it (Lab 10/10). Still to do: click sounds |
| §13 step 2: LDraw import, Instruction Book, steps, ghost, callout | first pass done (2026-12-20): LDraw .ldr/.mpd and Studio .io read, sub-models, the book (import, base, steps, ghosts, callout, snapping), 64 colours with transparent ones; Lab 19/19. Not yet tried: real OMR/Studio files (the user's), the Bin handing out pieces (step 3) |
| §13 step 3: Brick Press, Plastic, palette, Brick Bin | first pass done (2026-12-20): Plastic (dried kelp, other mods' via tag), dye mixes per colour, batch costs by size, the Press (screen, x10/shift-max, hoppers), the Bin (stock by count, takes pieces/plastic/dyes, creative takes anything, gives a step's pieces making batches; G key within 16 blocks), first-pass textures; Lab 27/27. Art pass after the user's look |
| §13 step 4: off-grid connectors | jumpers, round pieces, turning on one stud, angle and stud rules, side studs, brackets, Technic (pins, axles, beams), clips and bars, hinges and turntables done |
| §13 step 5: catalogue, compat checks, ports, Lab world | done (2026-12-22) |
| Scales, miniatures, player shrinking (DESIGN §3) | pieces, builds and sets at six sizes done (2026-12-22, key B); the player's own size and "Fit to build" next |
| Ports: 26.1.2, 1.21.1, 1.20.1 | made 2026-12-22; a branch and worktree each, `tools/backport/port.py --sync` |
- 2026-12-20: dye mixes are hand-made recipes of sensible dyes (dark grey = grey dye; greys never take colourful dyes); Lab 28 of 28.
- 2026-12-20: right-click hand order fixed (book in main hand never places an off-hand piece); Lab check 29, which fails on the old code.
- 2026-12-20: step 4 first part; Lab 35 of 35. (Frame rates read ~1,650 today on both this and the last commit: the machine, not the change.)
- 2026-12-20: lag fix: cell shapes with angled pieces 16x quicker to build (Lab timing line).
- 2026-12-20: side studs; connectors in any direction; Lab 38 of 38.
- 2026-12-20: anchor key V; Lab 40 of 40.
- 2026-12-20: headlight brick modelled; side studs at LDraw's height; book item texture; Lab 41 of 41.
- 2026-12-20: seams; Lab 41 of 41. Next (agreed): slopes and brackets (non-box bodies), then catalogue growth from Rebrickable data (download needs the user's OK).
- 2026-12-20: seams off (kept); slopes (45 2x2, 45 2x1, 33 3x2, inverted 2x2 and 2x1, cheese) and brackets (1x2-1x2 down and up, 1x2-2x2 down); Lab 46 of 46. Next: grow the catalogue from Rebrickable's part counts (needs the user's OK to download), then Technic, clips/bars, hinges.
- 2026-12-20: bevels on every box edge (the seams); icons face the viewer with tilted slope faces; Lab 46 of 46.
- 2026-12-20: book starts at step 1 when placed; the Lab leaves a fresh book; Brick Bin range 8; bevels removed; Lab 46 of 46.
- 2026-12-20: Brick Bin reach = 3x3 chunks around its own (BrickBinBlockEntity.CHUNKS); Lab 47 of 47.
- 2026-12-20: catalogue +45 moulds (99), 50.7 % of set pieces covered (was 41.3 %); Lab 47 of 47.
- 2026-12-20: solid studs (studsHit), corner-aware stud rule, true-angle slope icons; Lab 50 of 50.
- 2026-12-20: +49 moulds (148): curved slopes, wedge plates, round shapes, cones, more sizes; 56.5 % of set pieces; Lab 52 of 52.
- 2026-12-20: curved slopes cut out under their high ends (as the real parts; holes with heights), cone icons tapered (no steps), ghosts drawn whole without inner faces (the corner tile looked cut); Lab 56 of 56.
- 2026-12-20: Technic first part: 32 moulds (180), joints (holes and shaft segments), real holes drawn, smooth round icons; 64.4 % of set pieces; Lab 63 of 63.
- 2026-12-20: V steps a pin or axle through every segment both ways round (an axle pin's round end can go in); Lab 64 of 64.
- 2026-12-20: clips and bars: 17 moulds (197), grips (bar, clip, bar hole); 67.1 % of set pieces; Lab 70 of 70.
- 2026-12-20: hollow studs from the part files (45 parts) drawn open and take bars; 4 new pieces (201); Lab 73 of 73.
- 2026-12-20: items drawn from the piece mesh; open-stud depths and through holes; studs stay under bars; bars never float beside pieces; picking searches every cell; Lab 76 of 76.
- 2026-12-21: the Build Lifter (lift a joined build, set it down by any piece, R and V); Lab 80 of 80.
- 2026-12-21: Build Lifter: whole models (kept with the world, sent in parts), lowest piece first; Lab 82 of 82.
- 2026-12-21: creative Build Copier (copies, sets down again and again, Shift clears); Lab 83 of 83.
- 2026-12-21: stuck pieces: neighbour cells redraw when an owner's pieces change; takes find the meant piece; out-of-step views resync; the user's Brick Lab is never replaced (fresh one beside it); Lab 87 of 87.
- 2026-12-21: hinges and turntables (10 moulds, 211); 68.7 % of set pieces, 5.6 % of sets wholly buildable; Lab 92 of 92.
- 2026-12-21: hinge brick and turntable redrawn from part-file slices; Lab 93 of 93.
- 2026-12-21: turning by hand (empty hand, 15 degrees, the side built on it too); hinge/turntable flicker fixed; Lab 96 of 96.
- 2026-12-21: hinges stop a turn early; no message without a joint; turning by a built-on piece; studs of turned pieces take pieces (true face direction); Lab 99 of 99.
- 2026-12-21: next 25 most used parts (236); 73.8 % of set pieces, 10.0 % of sets wholly buildable; Lab 103 of 103.
- 2026-12-21: half pin flicker fixed (collar outside the face, pins 0.2 thinner than holes, axle collars and stops outside); the hinge brick swings its full way again; Lab 103 of 103.
- 2026-12-21: 29 decorative parts drawn from their LDraw meshes (265); 75.1 % of set pieces, 11.0 % of sets wholly buildable; Lab 107 of 107.
- 2026-12-21: flag clips together (V which way up, R round the bar), pegs face four ways (V), axles flush in thin holes (barrel), flower stem peg 8, faces drawn once (BFC), warm-up at load; Lab 111 of 111.
- 2026-12-21: pegs (flame, horns, stems) go into clips either way round; Lab 112 of 112.
- 2026-12-21: see-through colours: per-colour opacity in the tint's alpha, inside faces drawn; Lab view trans, trans_wide; Lab 112 of 112.
- 2026-12-21: see-through inside faces set 0.5 LDU in (flicker against touching pieces); Lab 112 of 112.
- 2026-12-22: studs into round Technic holes (axle 3 with stud, half pin); overlap allowed inside a bar join; joint sweeps (Technic every way every hole, bar holes, clips); Lab 115 of 115.
- 2026-12-22: joints read from LDraw primitives (ldraw_mesh joints, Meshes.Joints, MouldShapes auto); 28 parts (293); studs fit a piece's whole grid; stud sweep; 78.5 % of pieces, 12.0 % of sets whole; Lab 116 of 116.
- 2026-12-22: -PlabViews (checks-only runs ~70 s); side-stud gaps closed on LDraw-drawn pieces; Lab 116 of 116.
- 2026-12-22: wave of 155 plain stud pieces (448); hole heights from the underside; 83.5 % of pieces, 14.4 % of sets whole; Lab 116 of 116.
- 2026-12-22: lag flying near LDraw-drawn pieces: their collision boxes snapped in the cell shape (shapes 30x quicker, worst cell 236 -> 48 boxes); Lab 116 of 116.
- 2026-12-22: wave two of plain stud pieces (737); TrueShape for LDraw-drawn pieces (curved pieces nest); tubes undrawn (35% fewer quads); 84.9 % of pieces, 15.5 % of sets whole; Lab 117 of 117.
- 2026-12-22: pieces only in their tab (own search bar), hidden from recipe viewers (c:hidden_from_recipe_viewers; JEI checked); see-through meshes not doubled; Lab 119 of 119.
- 2026-12-22: meshes keep four-sided faces (SWM3); see-through triangles drawn as three true faces; only upright tubes hidden; Lab 119 of 119.
- 2026-12-22: wave three (271 pieces, 1011 moulds): Technic beams, connectors, gears, wheels, clip and pin-hole plates, windows; Technic holes checked against the part's solid; clip bar centres per clip primitive; heavy cells re-snapped coarser; Lab 119 of 119. 89.2 % of pieces, 18.4 % of sets whole, 33.0 % at 95 %+, median set 90.0 %.
- 2026-12-22: axle holes right through the round 2x2 plate and brick; tubes open right through are Technic holes (plate 2x8, 2x4 and others); 987 of 2,626 underside tubes drawn (those with a hole above or seen from the side); a one-tube part takes a centred stud (spider on crab); trimmed studs (studa, stud10, stud15, studh) read on 6 parts; Lab 120 of 120.
- 2026-12-22: wave four (787 pieces, 1,798 moulds): 97.3 % of pieces, 41.2 % of sets whole, 77.9 % at 95 %+, median set 99.2 %; see-through gaps closed on some 60 pieces (older ones too); panes, doors and drawers checked shut in their frames; Lab 129 of 129.
- Left out of wave four (about 75): animals and other parts with no readable joint, tread links, throwing discs, launchers and gearboxes, joint bricks 48169-48172, 44225, 80431, odd seats 76798, 30139, 30042, 2498, 20512, and the huge 50450 and 4186.
- 2026-12-22: hinges, balls and doors stop where their true solids meet (90 to 135 degrees each way; box doors outward only; panes stay shut); sizes 1 to 32 studs a block for pieces, lifted builds and sets (B); big pieces drawn block by block, miniatures without hidden faces; Lab 139 of 139.
- 2026-12-22: placing beside small pieces: the ray goes past cells' rounded shapes to the ground, side aims keep their layer (488 aims round a 1x1 at every size, 52 missed before, 0 now); Plastic the same at every size; Lab 140 of 140.
- 2026-12-22: performance pass and quality check: lifted builds and sets of thousands of pieces preview smoothly (cells index their pieces, checks in slices, kept ghost meshes); creative Bin and Press lists laid out only when they change; Press colours and Bin pieces past number 255 can be chosen; piece and colour numbers fixed for good (tools/*_order.txt); shaders, Distant Horizons and a dedicated server checked; Lab 147 of 147. Before the upload: logo, page, README, ports; not looked at: bricks in Distant Horizons' far terrain.
- 2026-12-22: breaking any block near many bricks no longer stalls (the Fancy preset redraws a changed section within the frame, and every brick's faces in it were made anew): 38 ms -> 7 ms beside the 3,072-brick miniature; Lab 148 of 148, now run with Fancy's chunk builder.
- 2026-12-22: see-through bricks are see-through with shader packs (Complementary, Unbound, BSL, Bliss, Photon, Solas, MakeUp looked at; Bliss draws the one in the hand solid, its own way); Lab 148 of 148.
- 2026-12-22: ports to 26.1.2, 1.21.1 and 1.20.1 (worktrees beside main, `docs/BACKPORT.md` on each), all through the Lab.
- 2026-12-22: the page's cottage found that six windows and door frames took no brick on their outer studs (their files draw them by hand: `cutstud` in tools/pivots.txt, `tools/cut_studs.py` lists such parts; ten parts redrawn), and that a set's colours the palette lacks came in light grey (LDraw's whole list now, nearest colour; 43 is Trans-Light Blue); Lab 150 of 150.
- 2026-12-22: upload prepared: logo (one red 2x2 brick, the user's pick; examples by tools/branding/logos.py), banner, README, docs/CURSEFORGE.md, CHANGELOG, pictures from a generated world (devworld/Showcase, models by tools/showcase_sets.py).
- 2026-12-22: every version checked plain and with Distant Horizons, the ports with Complementary too, servers started, 1.20.1's release jar in a real Forge client (with Pehkui). The frame checks take out the time Java stands still to clear memory (Distant Horizons' cost, the same without bricks).
- 2026-12-22: on GitHub (Lawman-afk/StudworksMCMod, main and the three version branches); 0.1.0's jars built with the red-brick logo, ready for CurseForge.
- 2026-12-22: the page leads with what sets the mod apart (every piece, any size, sets step by step, real joints), with new pictures: all 1,798 pieces in one field, the cottage in one block and at twice its size, every colour; new banner (sizes). Coverage counted again: 97.3 % of 3,993,860 pieces, 41.2 % of 13,824 sets whole.
- 2026-12-22, 0.1.1: ten real sets from LDraw's model library built by `SetAudit` (`runShowcase -PauditSets=<folder>`): 468 of 11,811 known pieces were refused, now 1 (the file lists it twice). `SetFit`: a piece at its place in the book's set may touch the set's other pieces (server checked). A cell's collision shape is made in one go (`BrickCellBlockEntity.union`): the fire station went from 43 s to 0.8 s to place. Page and gallery show real sets (`runShowcase -PshowViews=sets`, files in run/sets, not committed).
- Loose building still refuses an axle half a stud off in its hole, and a 24-tooth gear at some tooth phases.
- 2026-12-22: page: small builds centred on their tables (pictures retaken), an importing tutorial with a picture. To consider: the book placing small sets by the stud, not the block.
