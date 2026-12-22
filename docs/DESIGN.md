# Studworks — Design

Status: design agreed (2026-12-20, "That all sounds great"); the project is set up, building starts with §13 step 1.
Name: **Studworks** (the user's choice, 2026-12-20), mod id `studworks`. No "LEGO" anywhere (§11).

## 1. What it is

Toy building bricks you build with at brick scale: real proportions, studs that click into the piece above, and many
moulds in many colours. What no other mod has is **instructions**:
- import a real set's building file;
- show the next step as a ghost in the world, with the step's pieces listed like a booklet's callout;
- have the **Brick Bin** make and hand out exactly the pieces that step needs.

The user's words (2026-12-19):
> "a lego mod that adds lego pieces (like a few other mods do) that can be placed at lego size on each other like you
> actually build it. The difference being we will make it really user freaindly, and add the ability to import lego set
> instructions that can be toggled to show the next lego placement step, and give you the required lego pieces for that
> step, from what we will call the lego box/pile"

> "with the brick bin, give creative players the ability to just pull the bricks out without having anything in there,
> and make it so that for survival players it isnt bricks you craft and then put in there, but materials to make those
> bricks (in batches, like 1 of whatever material (modded or unmodded im not sure) crafts 10 of the brick requested, and
> the brick bin will automatically craft the needed batches depending on the instructions given to it). Players would
> still need to be able to make bricks they want normally without a bin so they can have full freedom with it, therefore
> meaning we would need some sort of special crafter for it so that it doesnt clog recipes. This would also make it
> easier to use because the player could put in a piece number, or sort by pieces or colours. Also keep in mind that our
> piece count wont be the same as real lego since we can just recolour a brick 100 times making 100 different bricks
> with just that one mould. Something really advanced for this and difficult but needed to keep in mind is for more
> complex building techniques that dont neccasarilly follow the standard grid rules (obviously there are some that we
> just can't do, but for things like th eholes placed in ceratin bricks we can add more spots for bricks to go on them,
> and angled placements as seen in the picture are wanted as well if possible)."

The picture the user sent is a booklet step from a large set. A long run of tan plates sits at an angle across the
floor, pivoting on a round piece at one end, and the step's new pieces are outlined in red. §5 and §7 aim at exactly
that.

## 2. What exists already (research, 2026-12-19)

| Mod | What it does | What it lacks |
|---|---|---|
| Micro Bricks (CurseForge, ~49k) | studs on a 4x4x4 grid inside a block, a few brick sizes | instructions, angles, most shapes |
| Plastic Bricks (Modrinth ~5k, formerly "Lego Bricks"; last 1.21.4, 2025-03) | building bricks | instructions |
| Toy Bricks (Fabric, ModFest) | block-sized brick blocks | not brick scale |
| Brickify (CurseForge) | turns the world around you into bricks; game-style levels | a different idea |
| LittleTiles (~247k) | general small-scale building inside blocks | not bricks; shows small-scale building in blocks works |

No Minecraft mod imports a model or building steps. That is this mod's whole point, and it's what to get right first.

## 3. Scale

Real bricks, in LDraw units (LDU, 0.4 mm): a stud is 20 LDU across, a brick 24 LDU tall, a plate 8 LDU (a third of a
brick).

**Recommendation: 4 studs to a block.** At that scale:
- 1 block = 80 LDU, and one texture pixel is 5 LDU;
- a plate is 0.1 block and a brick 0.3 block;
- a minifigure-scale door (about 6 bricks) is 1.8 blocks, the player's height;
- a 32x32-stud baseplate is 8x8 blocks.

So the big sets the user means (the picture is one) come out as buildings the player can walk into, while small parts
stay readable. Micro Bricks uses the same stud size, which shows it plays well.

Everything inside the mod is kept in LDU, and imported files use LDU too, so they need no conversion. Turning LDU into
blocks is one scale number, which is what makes the size scalable.

**Built 2026-12-22 (sizes of pieces, builds and sets):** the key B steps through all six sizes of the tables below
(Shift+B the other way) for the held piece, the lifted build and a set whose base isn't placed yet. There is no
separate Model Shrinker: the Build Lifter does it (lift, B, set down; every part keeps its place in LDU). A held piece
takes the size of the piece it clicks onto; a lifted build keeps its own and stands on pieces of any other size. Not
built yet: the player's own size and "Fit to build". Plastic costs the same at every size, for good (the user, 2026-12-22: "Let's not
worry about the plastic cost, thats mainly there for substance, not for restriction").

**Scalable size (the user's suggestion, 2026-12-20: "What about making the size scalable?").** Proposed:
- **Each build has its own scale**, picked from fixed steps:

  | Studs a block | A brick | A 32x32 baseplate | Suits |
  |---|---|---|---|
  | 8 | 0.15 block | 4x4 blocks | desk models, detailed small sets |
  | 4 (default) | 0.3 block | 8x8 blocks | minifigure scale, walk-in buildings |
  | 2 | 0.6 block | 16x16 blocks | big walk-in builds |
  | 1 | 1.2 blocks | 32x32 blocks | giant builds, statues |

  Steps double, so studs always line up with block edges, and connections, ghosts and collision work the same at every
  size.
- **Smaller still: miniatures (the user, 2026-12-20: "What about even smaller as well though? like a 32x32 baseplate
  fitting in a single block?").**

  | Studs a block | A stud | A 32x32 baseplate | How it's made |
  |---|---|---|---|
  | 16 | 1 pixel | 2x2 blocks | built directly, with a zoom key (like the spyglass) for aiming |
  | 32 | half a pixel | 1 block | shrunk from a finished build |

  At 32 a block a stud is about 3 cm across, too small to aim at or to see a ghost step on. So the smallest size isn't
  built piece by piece:
  - **Shrink and grow:** a **Model Shrinker** (a tool, or a step in the Instruction Book) turns a finished, connected
    build into a miniature at 16 or 32 studs a block. It turns it back at any time, and nothing is lost: every piece
    keeps its exact place, since everything is stored in LDU.
  - So a set is built at a comfortable size, following its steps, then shrunk to a desk model: the user's 32x32
    baseplate in one block.
  - **Drawing a miniature:** a shrunk build is drawn as one cached mesh, made once when it's shrunk. Studs become small
    raised dots and hidden faces are dropped, so a 3,000-piece set in one block costs about what one detailed block
    does.
  - **Collision:** a miniature uses one simplified shape (its outline in blocks of 1/16), not every piece.
  - **Cost:** shrinking costs nothing and gives no Plastic back; the pieces are the same pieces.
  - After the user's look (2026-12-20): "That shrinking is a great idea".
- **Shrinking the player (the user, 2026-12-20: "what about the ability to shrink the player? Making it easier to build
  that way?").**
  - **You take the build's size.** The player's size follows the build's scale, so you are always minifigure-sized
    next to it:

    | Studs a block | Player size | Player height |
    |---|---|---|
    | 32 | 1/8 | 0.23 block |
    | 16 | 1/4 | 0.45 block |
    | 8 | 1/2 | 0.9 block |
    | 4 (default) | normal | 1.8 blocks |
    | 2 | 2x | 3.6 blocks |
    | 1 | 4x | 7.2 blocks |

    Bigger works the same way, for giant builds. Small builds then look and handle as the default size does: studs
    are as easy to aim at, and the ghost steps as easy to see. **The 32-studs-a-block size can then be built piece by
    piece too**, with shrinking the build (above) still there to turn a finished model into a desk piece.
  - **Everything scales together:** reach, walking, flying and jumping speed, step height, and the camera. Movement
    feels normal at any size, and you reach as far as you normally do at your size. Fall damage is off while you are
    resized (a fall off a table shouldn't hurt).
  - **How you resize:** a "Fit to build" button on the Brick Bin and in the Instruction Book sizes you to that build;
    a key cycles the sizes by hand.
  - **In survival** it works only within the Brick Bin's range, and you grow back when you leave it. That stops it
    being used to crawl through gaps or hide from mobs. A config setting allows it anywhere. Creative: anywhere, any
    time.
  - **How it's done:** Minecraft's own size attribute (1.20.5 and later: 26.3, 26.1.2, 1.21.1), from 1/16 to 16, so the
    whole range fits. Reach, movement speed, step height, jump strength and safe fall distance are attributes of their
    own, set by modifiers under the mod's id so other size mods stack cleanly. Flying speed is set separately. The
    camera's near clipping distance is fixed at 0.05 block, so at the smallest sizes the camera gets a smaller one.
  - **Forge 1.20.1 has no size attribute.** Recommendation: **Pehkui** (the standard player-size mod, with a Forge
    1.20.1 build) as a required dependency on 1.20.1 only, so shrinking works on every version. The alternative is the
    mod's own player resizing on 1.20.1 (hitbox, eyes, camera, rendering), which is a lot of work and risky alongside
    other mods.
- **Pieces carry no scale.** A piece takes the scale of whatever it clicks onto. Placed on a bare block, it takes the
  scale the player has chosen: a key cycles through the steps, and the ghost shows the result. A finished piece taken
  back fits any scale again.
- Pieces of **different scales never connect**, since the studs wouldn't fit. They can stand side by side.
- The **Instruction Book** asks for the scale when the model's base is placed; the callout, ghost and Bin work the
  same at every size.
- **Cost scales with size:** a batch costs Plastic in step with the pieces' volume. At the default scale it is the
  user's 1 Plastic for 10; at 8 studs a block one Plastic goes much further, and at 1 stud a block it takes much more.
  Then giant builds aren't free and small ones aren't punished.
- **Drawing:** the pieces are plain coloured plastic with true round studs, so they look right at every size. The
  stud's detail (its edge shading) is drawn in proportion, not as fixed pixels.
- **Limits checked in the performance test:** at 8 studs a block one block can hold a few hundred pieces, so a cell's
  mesh and collision are capped and simplified; at 1 stud a block one piece spans many cells. Both get their own
  5,000-piece test.

## 4. Pieces, moulds and colours

- **A piece = a mould + a colour.** Each mould is one item, with its colour as item data (an NBT tag on 1.20.1). So one
  2x4 brick mould in 60 colours is 60 different pieces from one model, as the user said, not 60 registered items.
- **Moulds** are numbered by the part numbers builders already know (3001 is the 2x4 brick). That is what you type to
  find a piece, and what imported files use. Part numbers are plain facts, not artwork.
- **The first catalogue: about 150-250 moulds**, chosen by counting which parts appear in the most real sets
  (Rebrickable's free data downloads). That covers the bulk of most sets: bricks, plates, tiles, slopes, round pieces,
  brackets and side-stud bricks, jumpers, hinges, clips and bars, Technic bricks and pins, and the common round and
  arch pieces. Later updates add more moulds.
- **Colours:** a palette of about 60 (the solid colours in current sets plus the transparent ones), each with its LDraw
  colour code for imports. The studs carry no logo text.
- **Models** are generated by a script from a short description of each mould: boxes, slopes, true round studs and
  tubes, as the art rules require (round parts as real prisms, no flicker, nothing smaller than a pixel). They are our
  own models, not copied geometry.

## 5. Placing and building (the "really user friendly" part)

- **Snap preview:** hold a piece and a see-through ghost shows exactly where it will go. It snaps to the nearest
  matching connection under the crosshair, so it lands where you aim. Right-click places it; left-click takes one piece
  back; middle-click picks that mould and colour.
- **Rotate:** the scroll wheel (with a modifier key) turns the piece in 90° steps. Where the connection allows turning
  (§7), finer steps of 15° are available, plus free rotation with a second key.
- **On blocks:** pieces sit on any block's top surface like on a table, so a build can start anywhere. A baseplate is
  just a big plate.
- **Undo** of the last few placements, and **pick-up of a whole connected assembly** with a modifier key (to move a
  finished car, say).
- **Walking:** the pieces are solid. The player walks on and into builds; collision follows the pieces' shapes (§8).

## 6. Instructions

**Formats.** The open LDraw format is what nearly every brick program reads and writes:
- `.ldr` and `.mpd` files: steps marked by the `STEP` command, sub-assemblies as sub-models;
- BrickLink Studio's `.io` files: a zip holding an LDraw `model.ldr`; Studio can also export `.ldr` and `.mpd`.

Where players get files:
- LDraw's **Official Model Repository**: LDraw copies of real sets, searchable by set number, free to share with credit
  (CC BY);
- designs from Rebrickable and BrickLink;
- their own models.

The mod ships **no set data at all**; the player brings the file. Official PDF instructions can't be used: they're only
pictures, and they're LEGO's copyright.

**Importing.**
- Files go in a `brick_instructions` folder in the game folder, and are picked in a screen on the **Instruction Book**
  item.
- The file is read on the client and sent to the server in small pieces. The server keeps it once in the world's data,
  and the book holds only a reference, so a big set doesn't bloat items or packets.
- Each part number and colour is matched to the catalogue. Parts the mod doesn't have yet show as a plain grey stand-in
  in the ghost, and are listed as "not in the mod yet". The step still counts as done without them, so every set can be
  built through.

**Building with it.**
- Place the book in a **Brick Bin**, or hold it, and pick where the model's base goes. A ghost of the base appears;
  click to set it, then rotate in 90° steps.
- "Next step" and "previous step" keys (and buttons in the book's screen) step through.
- The current step's new pieces show as a ghost, outlined in a colour like the booklet's red outline. Everything already
  built shows normally.
- A callout in the corner of the screen lists the step's pieces with counts, as the booklet does. Holding one of them
  makes it snap straight to its place in the ghost; a placed piece ticks off.
- Sub-assemblies (sub-models) are built in place in their final position, step by step, the way the file orders them.
- Placing a wrong piece is allowed: it's your build. The ghost just stays until the right piece is there.

## 7. Building off the grid

Plain grids can't do the picture's angled run, side studs or Technic holes. So every piece is stored with its exact
position and rotation, and placement works by **connectors**, not by a grid. Each mould lists its connectors (the
description in §4 says where):

| Connector | Examples | How it joins |
|---|---|---|
| Stud / anti-stud | top studs; tubes and walls underneath | the usual click, 90° steps |
| Single round stud | jumper plates, round 1x1 and 2x2 plates, turntables | **free rotation around that stud**: the picture's angled plates |
| Half-stud offset | jumper plates | studs between the grid's studs |
| Side studs | brackets, headlight bricks, bricks with studs on the side | building sideways and upside down (studs not on top) |
| Pin hole / pin / axle | Technic bricks with holes, pins, axles | pieces fixed through holes, the user's "holes placed in certain bricks"; pins can turn |
| Bar / clip | bars, clips, bar holders | clip on, turn around the bar |
| Hinge | hinge plates and bricks | turn around the hinge axis in steps |
| Ball joint | ball and socket pieces | turn freely in any direction (later) |

- **The angle rule:** a piece held by only one turnable connection (a single stud, a pin, a clip, a hinge) can be turned
  to any angle. If at that angle another of its connectors lands on a matching one within a small tolerance, it clicks
  there too, so a run of plates can turn on a round plate at one end and click onto a jumper at the other, as in the
  picture.
- **Overlap** gets a small tolerance, as real bricks have play. Imported steps are trusted: a piece from a file goes
  exactly where the file says.
- **Out of reach for now:**
  - flexible parts: hoses, strings, rubber bands;
  - brick bending (building under tension);
  - stickers and prints of licensed themes;
  - working gears.
  In imported sets these show as stand-ins.
- LDCad's free snap data (CC BY-SA 4.0) can check our connector descriptions against thousands of parts. If we ever
  ship any of it, it goes in a data file under its own licence with credit; our own code stays MIT.

## 8. How the pieces live in the world

- **Brick cells.** A block space that holds pieces is a hidden "brick cell" block, whose block entity keeps the pieces
  that start in that block: mould, colour, exact position, rotation. A piece that reaches into neighbouring blocks
  marks them as part of it, so they become brick cells too. This is the proven LittleTiles approach. Saving, chunk
  loading, multiplayer and pistons/explosions all go through the game's normal block rules.
- **Drawing.** Each cell's pieces are drawn into the chunk's mesh like ordinary blocks, built from the cell's data
  (NeoForge/Forge model data; each version's API is checked in its sources at setup). Thousands of pieces then cost
  what blocks cost, and shader packs, Sodium/Embeddium and Distant Horizons see them as blocks. Only the ghost and the
  callout are drawn each frame.
- **Collision and aiming** come from each cell's shape: the union of its pieces' boxes, with turned pieces
  approximated by thin slices, merged and cached. It is rebuilt only when the cell changes.
- **Performance targets:** a 5,000-piece set costs no measurable server tick when idle, and frame time is in line with
  the same number of blocks. Checked with Culprit, an FPS check per release, shader packs and Distant Horizons.

## 9. Making pieces (survival)

**Plastic** is the one material:
- the mod's own **Plastic** item, smelted from Dried Kelp, which is early, cheap and renewable;
- other mods' plastic is also accepted through a common tag (Industrial Foregoing's plastic, Mekanism's HDPE pellets,
  PneumaticCraft's plastic, and so on), which answers the user's "modded or unmodded".

**Colour** comes from dyes:
- the 16 vanilla dyes give their own colours;
- the other palette colours are mixes of the dyes a player would reach for, which the machines do for you (dark tan =
  brown + light grey, dark red = red + black; greys only ever take white, light grey, grey or black);
- 1 dye colours several batches.

**Batches:** 1 Plastic makes **10 of the chosen piece**, in the user's words, at the default scale (other scales: §3). Recommendation: that holds for every
piece up to 2x4 size, while very big moulds (large plates, baseplates) take more Plastic per batch, by their size. Then
a 32x32 baseplate doesn't cost the same as ten 1x1s.

**The Brick Press** is the special crafter, so the crafting table and JEI aren't clogged with thousands of recipes:
- a block with its own screen: the mould catalogue with pictures, a search by part number or name, filters by category
  (bricks, plates, slopes, Technic...), sorting by part or by colour, and a colour palette;
- put Plastic and dyes in, pick a mould and a colour, take batches of 10 out;
- free building: any piece in any colour, no instructions needed;
- works with hoppers and pipes (Plastic and dyes in, pieces out). JEI shows one entry explaining it rather than a
  recipe per piece.

## 10. The Brick Bin

The parts bin builders keep by their desk:
- **Storage by count, not slots:** thousands of pieces sorted by mould and colour, shown in a screen with the Press's
  search, filters and sorting. Hoppers and pipes put pieces, Plastic and dyes in.
- **Takes materials too:** Plastic and dyes, as the user asked, so a survival player feeds it materials and never
  crafts pieces one by one for a set.
- **With an Instruction Book in it:**
  - it works out each step's pieces;
  - takes what it already holds;
  - **makes the missing ones in batches** from its Plastic and dyes (as a Press would);
  - and hands the step's pieces to the player at the press of the step key, or into the slots the player opens.
  - Leftovers from a batch stay in the bin for later steps.
  - If materials run short, the screen and the callout say exactly what's missing (e.g. "3 Plastic, 1 lime dye").
- **Creative:** pull any piece in any amount from an empty bin, and each step's pieces come free.
- **Reach:** a player within a set distance of the bin (the 3x3 chunks around the bin's own, its chunk the middle: the user's choice) gets pieces from it while building
  with its book. A big build can have the bin beside it.

## 11. Name and trademark

No "LEGO" in the mod's name, items, page address or logo. From LEGO's Fair Play page:
- the word only as a description, with ®;
- never in a web address;
- never the logo;
- non-commercial only.

LEGO enforces it (Thingiverse 2019, itch.io fan-game takedowns 2024-25), and the biggest brick mod renamed itself from
"Lego Bricks" to "Plastic Bricks".

Safe:
- the brick system itself (the EU's top court ruled in 2010 that the brick's shape can't be a trademark);
- "toy bricks";
- "reads LDraw files";
- part numbers.

Minifigure-like figures are left out.

The name **Studworks** was chosen by the user (2026-12-20). Modrinth: no project of that name (search and the
`studworks` slug, 2026-12-20). CurseForge: searched by the user, all clear (2026-12-20: "I already searched curseforge for both studworks and
brickwise. Brickwise was taken, studworks was not.").

## 12. Versions

As every mod here: main NeoForge 26.3, ports to 26.1.2, 1.21.1 and Forge 1.20.1, each with its own test instance, made
by the port tools. Every feature goes to every version.

## 13. Build order (proposed)

1. Brick cells, the first ~30 moulds (bricks, plates, tiles), 10 colours, snap placing, drawing in the chunk mesh,
   collision. Check performance with a 5,000-piece test build.
2. LDraw import, the Instruction Book, steps, the ghost and callout (stand-ins for missing parts). Test with sets from
   the Official Model Repository.
3. The Brick Press and Plastic, the full palette, the Brick Bin with auto-making and creative mode.
4. Connectors off the grid: single-stud rotation, jumpers, side studs, Technic holes and pins, clips, bars and hinges.
5. The catalogue up to ~200 moulds by set frequency; shader, Distant Horizons and Create checks; ports; prepared test
   world with a set laid out to build.

## As built: §13 step 1, first pass (2026-12-20, 26.3)
- 33 moulds (11 bricks, 17 plates up to 16x16, 5 tiles) by part number, 10 colours with their LDraw codes.
- Pieces in hidden brick cells, drawn into the chunk mesh (a NeoForge custom block-state model; colour by tint index),
  studs as 12-sided posts. Bodies drawn at full size: a 0.5 LDU seam was tried and taken out after the user's look
  (2026-12-20: "the bricks don't take up the full space that they should, so theres gaps between them").
- Placing by hand: a see-through ghost in the piece's colour (red when it doesn't fit) snapped to the studs of the
  piece or block aimed at, on its top, underside or side (against a side, the nearest plate height that fits); R turns
  it; right-click places, left-click takes the piece back, pick-block gives the piece looked at.
- Checked in the Brick Lab (run/saves/brick_lab, copied to the Studwork26.3 instance as "Brick Lab"): 9 of 9 checks;
  a 5,000-piece field: 2,380 fps looking at it, 2,297 looking away (no measurable cost).

## As built: §13 step 2, first pass (2026-12-20, 26.3)
- **Reading files** (`instructions/LDrawReader`, `StudioFile`): LDraw .ldr/.mpd (FILE/NOFILE models, STEP/ROTSTEP,
  colour 16 inherited, printed/assembled part numbers fall back to their base part), and Studio .io (its locked zip
  opened with the well-known password; model.ldr inside). A sub-model's steps come before the step that places it.
  Frames: LDraw y down, part origin at its top; the mod's y up, origin at the underside: a half turn about x
  (`F = diag(1,-1,-1)`), the piece at `F (p + M (0, h, 0))` turned `F M F`. The model is set with its lowest point at
  y = 0 and its middle at x = z = 0 by whole studs.
- **Colours**: the palette grew to 64 (55 solid, 9 transparent, each with its LDraw code); colours a file names that
  the palette lacks become light grey. Transparent pieces draw see-through (their own plastic texture, translucent).
- **The Instruction Book** (`instructions/InstructionBook`, `BookData`, `Library`, `network/BookNetwork`,
  `client/BookClient`, `client/BookScreen`): right-click opens a list of the files in the game folder's
  `brick_instructions` folder (a button copies its path); the client reads the file and sends the set in 30 kB parts;
  the server keeps it once per world (by a hash of its contents) and the book names it. Right-click a block to place the
  model's base (the whole model shows faint first, R turns it); sneak + right-click picks the base up again. `]` and
  `[` step forward and back. The step's pieces still to place show as ghosts in their colours, outlined red, and a
  callout lists them with counts ("Step done!" when only the mod's missing parts are left). Holding a piece the step
  needs and aiming near its ghost snaps it exactly into place (the right colour first; another colour is allowed).
  Parts the mod lacks show as grey stand-in plates and are listed when the file is imported.
- Checked in the Lab with `tools/test_car.mpd` (a plate, a brick, a two-step roof sub-model with a turned 1x2, a
  transparent tile and a slope the mod lacks): 19 of 19 checks.

## As built: §13 step 3, first pass (2026-12-20, 26.3)
- **Plastic** (`studworks:plastic`): smelted (or smoked, faster) from Dried Kelp; the tag `studworks:plastic` also takes
  Industrial Foregoing's plastic, Mekanism's HDPE pellets, PneumaticCraft's plastic and `#c:plastics`.
- **Costs** (`make/Making`): a batch is 10 pieces; Plastic 1 a batch up to a 2x4 brick's size (24 stud-plates), more
  by size (a 16x16 plate: 11). Each palette colour's dye mix (1 to 3 vanilla dyes) is a hand-made recipe in `Making.RECIPES` (its own
  dye, darkened with black, lightened with white or light grey, nudged by a neighbouring dye); a batch takes one unit of each dye in its mix; a dye item is 4 units.
- **Materials** are taken in at once as amounts (`make/Materials`), so hoppers feed without end (256 Plastic and 256 units of each dye at most);
  breaking the block drops them back (whole dyes).
- **The Brick Press** (`make/BrickPress*`, `client/BrickPressScreen`): one input for Plastic and dyes, meters for each (after the user's look), a 64-swatch palette, a
  searchable mould grid in the chosen colour, the output; "x10" makes a batch (shift: as many as the output holds);
  the cost shows under the choice; hoppers/pipes in (Plastic, dyes) and out (pieces). Creative makes free.
- **The Brick Bin** (`make/BrickBin*`, `client/BrickBinScreen`): one slot takes in pieces (by count), Plastic and dyes;
  a searchable grid sorted by piece or colour (click a stack, right-click one); creative shows every piece, endless.
  "Get this step's pieces" (and the G key in a bin's 3x3 chunks) gives the active book's step's pieces less what the
  player carries, from the stock, making missing ones in batches (leftovers kept) and saying what's short. A creative
  player gets them with no bin near.
- Recipes: the Press (iron, a piston, plastic, a furnace), the Bin (plastic round a chest), the Instruction Book
  (a book and plastic). Textures first pass (tools/blocks_art.py), GUI textures (tools/gui.py).

## As built: §13 step 4, first part (2026-12-20, 26.3)
- **New moulds** (appended): jumper plates 1x2 (3794b) and 2x2 (87580), round plates 1x1 (4073) and 2x2 (4032), round
  bricks 1x1 (3062b) and 2x2 (3941), round tiles 1x1 (98138) and 2x2 (14769). `Mould` gained `Top` (GRID, CENTRE,
  NONE) and `Body` (BOX, ROUND); round bodies are 24-sided prisms; item models are octagons.
- **Connectors** (`Mould.studPoints()`, `holePoints()`): studs on top; holes under every grid stud, plus between four
  of them on pieces two or more studs both ways (the tubes).
- **Snapping** (`brick/Connect.onto`): on a piece's top or under it, every place where one of the held piece's holes
  (or studs, underneath) meets one of the target's studs (or holes), turned from the target by the held angle; the
  nearest the aim that fits wins (up to 16 tried). Sides and blocks keep the old lattice snapping.
- **Turning:** R a quarter turn, Shift+R 15 degrees. An angle off the quarter turns only fits where one stud holds the
  piece. **The angle rule:** if another hole comes within 8 degrees of another stud at that level, it clicks there.
- **The stud rule** (`Connect.clash`, part of `BrickWorld.blocked`): every stud under a piece's underside sits in one of
  its holes, and its own studs in the holes of what sits on them (1 LDU play); so no half-stud offsets on plain bricks.
- **Turned pieces' bodies:** exact turned boxes (`brick/Obb`) for overlap and aiming; thin slices (`Piece.bodyBoxes()`)
  for walking and for hiding covered studs; outlines follow the piece.
- Lab: an off-grid corner (x 18..26, z -9..-5) with 6 checks (jumper offset, stud rule, 30 degrees on a round plate and
  not on a brick, the angle rule clicking 30 to 37 degrees, and placing an angled plate by aiming).
- **Side studs** (second part, same day): bricks with studs on one side, 1x1 (87087), headlight (4070), 1x2 (11211),
  1x4 (30414); `Mould.sideStuds` studs on the +z face at mid-height (LDraw's -z, assumed from memory of the part files:
  check against a real file when one is at hand). `Connect` now works in any direction: a held piece goes on any studs
  pointing out of the aimed face, lying with its up along them (turnable about them), and the stud rule checks every
  stud against every underside it meets, whichever way the pieces lie. Pieces on sideways pieces' studs work the same.
- Lab: 3 more checks (a plate on four side studs, tiles on that sideways plate, no turned plate on four side studs).
- **The anchor** (after the user's word): V chooses which of the held piece's holes (or, under a piece, top studs)
  joins the stud aimed at (Shift+V back; past the last, none: the piece's middle nearest the aim, as before). A yellow
  star on the ghost's top marks it; the action bar says which. It resets when another mould is in hand.
- **The headlight brick** (4070, from LDraw's part file, read 2026-12-20): its front is set back 4 LDU above a 4 LDU lip
  at the bottom, and its side stud stands on the set-back face, so a piece on it sits sunk 4 LDU into the front
  (`Body.HEADLIGHT`, `Mould.frontInset()`). Side studs on all side-stud bricks stand 10 LDU below the top (both
  LDraw files), not at mid-height.
- **The Instruction Book's item** (`tools/book_art.py`, after the user's word, Ground Burst's Field Manual the model):
  vanilla's book shape as a building-instructions booklet: blue cover, a red 2x2 brick, a yellow stripe, white pages.
- Still to come in step 4: brackets (need bodies of more than one box), Technic holes and pins, clips and bars, hinges.

## As built: seams (2026-12-20, 26.3)
- Where two pieces meet, each face shades a 1.2 LDU strip along that edge as a rounded edge would light (its normal
  turned 45 degrees toward the edge, lit as the game lights faces: lighter facing up, darker facing down or sideways),
  with a 0.3 LDU crease at 40 % at the very edge. Researched after a darker shade and then a thin black line both
  looked wrong to the user ("That still looks bad. Can you reserach how to make it look good?"): brick renders and games
  show seams through small bevels catching light, not drawn lines. Every piece keeps its full size. A face is cut into a middle, edge strips (in runs of ~5
  LDU, dark where another body lies just past the edge and just behind the face) and corners (`PieceMesher.face`).
  Outer edges stay plain (no outlines). Dark shades are the cell's tint list's second half (`SHADE_OFFSET`).
- Cells now take as covers every other cell's piece touching theirs (not only those on their studs), and a change
  redraws the cells of every piece it touches, so seams run across block borders.
- Cost: a cell's mesh ~5x the quads where pieces meet (Lab mesh timing 38 to 199 us); frame rate unchanged.
- **Off since 2026-12-20** (`PieceMesher.SEAMS = false`; the code kept): after a darker shade, a black line and rounded-
  edge shading, the user: "Nevermind just scratch that idea for now and move on".

## As built: slopes and brackets (2026-12-20, 26.3)
- **Bodies of several solids** (`Mould.Solid`: a prism along x with a convex outline across it; a box is one with a
  rectangle outline). `Mould.boxes()` turns them into boxes (wedges as ~5 LDU steps) for walking, aiming (`PieceRay`
  box by box), overlap (`Obb.of` gives one turned box each) and cell shapes; `Mould.bounds()` for outlines; the mesher
  draws wedges as true sloped faces (`PieceMesher.Ctx.prism`).
- **Shapes** (`brick/MouldShapes`, from the LDraw files read 2026-12-20; the front toward +z): slopes 45 2x2 (3039),
  45 2x1 (3040b), 33 3x2 (3298): studs in the back row, a 4 LDU lip at the low front; inverted 45 2x2 (3660) and 2x1
  (3665): studs all over, holes only in the back row; the cheese slope (54200): 1x1, 2 plates, no studs; brackets
  1x2-1x2 down (99781; its flap 40 LDU down from the plate top) and up (99780; flap 20 up), 1x2-2x2 down (44728).
  The files' titles: 99781 is "Down", 99780 "Up".
- **LDraw origins** (`Mould.ldrawOrigin()`): slopes put their origin at the stud row (10 or 20 LDU behind the middle),
  the cheese slope at its underside; the importer uses each mould's.
- Nothing is placed on a sloped face (an aim below a piece's top on its up face places nothing). The test car's
  unknown part is now 4286 (slope 33 3x1), as 3039 is known.
- Item icons (`tools/piece_assets.py` SPECIAL): slopes as a tilted slab over steps (item models tilt in 22.5 degree
  steps: the 33 degree slope and the cheese slope show at 22.5); every icon mirrored front to back
  (`facing_viewer`) so a piece's front shows in the inventory (the user: the slopes faced away, and showed as steps).

## Bevels: tried and removed (2026-12-20)
- A 0.7 LDU 45 degree bevel on every box edge (the user's idea for seams) was built, looked at and removed at the
  user's word ("remove the bevelled edges"). Neither seams nor bevels are drawn now; the seam code stays, off.

## Catalogue (2026-12-20)
- Chosen by Rebrickable's free downloads (parts, inventories, inventory_parts, sets, part_categories; downloaded at the
  user's word to `docs/research/rebrickable/`, local; `rank.py` ranks parts by the number of sets since 2000 using
  them, minifigure and other non-brick categories left out; `cover.py` measures coverage). 24,169 sets.
- **Coverage** (share of all pieces in those sets the catalogue has): 41.3 % before this batch, **50.7 %** after (median
  set 45.7 % covered; 6.1 % of sets 90 %+). The long tail is Technic, clips and bars, hinges, curved pieces, wedge
  plates, cones and printed parts.
- **This batch (45 moulds, 99 in all)**: plates 1x5, 1x10, 1x12, 2x10, 2x12, 2x16, 3x3, 4x10, 4x12, 6x8, 6x10; bricks
  1x10, 1x12, 1x1x3, 1x2x2; tiles 1x3, 1x6, 1x8, 2x3, 2x6, the 1x2 grille tile; slopes 45 2x3 and 2x4, 33 3x1, 65
  2x1x2 and 2x2x2, 75 2x1x3, inverted 33 3x2, 30 1x2; corner plate, brick and tile; the 2x2 plate with 2 studs, the
  1x4 plate with 2 studs, the 1x3 jumper, the round 2x2 jumper; brackets 1x2-2x2 up, 1x1-1x1 down and up, 1x1-2x1 up;
  bricks with studs on 2 and 4 sides, 1x2 with studs on 2 sides, and the 1 2/3 tall 1x1 and 1x2 with side studs. Shapes
  from their LDraw files (a web-fetch agent read 26 files); the round 1x1 plate takes 85861 as another number.
- **Second batch (49 moulds, 148 in all; coverage 56.5 %, median set 52.6 %, 17.7 % of sets 75 %+)**: curved slopes
  2x1, 2x2, 3x1, 4x1, 4x1 double, the 1x2 curved-top brick; slopes 18 4x1, 4x2, 2x1x2/3, 33 3x4, 75 2x2x3; wedge plates
  3x2, 4x2 and 2x2 left and right, 2x4, plates with cut corners 2x2, 3x3, 3x6; quarter and half round tiles 1x1, half
  1x2; round corner plates 3x3, 4x4, half round 4x8; round plates 4x4, 6x6, round brick 4x4, round tile 3x3; cones 1x1,
  2x2x2, 3x3x2; brackets 1x1-2x1 down, 1x2-1x4, 1x2-2x4, 2x2-2x2 up; plates 2x14, 6x12, 6x14, 6x16, 8x16; bricks 1x16,
  2x10, 1x1x5, 1x2x5, 2x2x3, 1x2x3 (after the user's word: "The curved slopes and wedge plates, and ... longer versions
  ... similiar to ones we already have"). Two web-fetch agents read 49 LDraw files.
- **New solids** (`Mould.Solid`): upright prisms (an outline seen from above, extruded up: wedge plates, round corner
  and quarter shapes) and cones (round, radius at bottom and top: cones, and the big round plates as cylinders). Their
  boxes: bands across x (upright), three stacked squares (cones). Drawn as true faces (`Ctx.prism` both ways,
  `Ctx.cone`). Wedge plates take their studs from the part files; round shapes put studs where they fit inside.
- Icons: outlines as fine bands plus thin slabs turned to each slanted or curved edge; cones as stacked rings.
- Left out for now (uncertain shapes): 6x6 round corner plate (6003), 2x6 double rounded (18980), half round brick
  (68013), truncated cone (98100), 2x2 curved with studs (47457), the curved 1x2x1 1/3 (6091), inverted curves.
- Next: the rest of step 4 (Technic holes and pins, clips and bars, hinges): the biggest group left.

## As built: solid studs (2026-12-20, 26.3)
- Studs are solid in the fit check (`Connect.studsHit`, after `clash` in `BrickWorld.blocked`): each stud is a box
  12 across and 4 out from its base, along its direction; it may not overlap another piece's body or stud (0.5 LDU
  play), unless it sits in a hole of the underside it meets (`inHole`). Found by the user: 1x1 bricks with studs on 4
  sides went side by side with their studs in each other, and a 1x1 down bracket's flap went through one.
- The older stud rule (`seated`) now takes a piece's underside from its boxes, so a corner piece's missing quarter is
  open underneath.
- A 2x2 inverted slope sits on a 2x2 brick: its front studs fit under the slope (the earlier Lab check had it wrong).
- Lab: 3 checks (no 4-sided brick next to another or to a plain brick; no bracket flap through a side stud; two with
  their studs just touching fit).
- Slope icons: every slope a slab at its true angle (26.3 item models take any angle; 1.21.1 and 1.20.1 allow only
  22.5 degree steps: their ports will need the nearest step) over fine steps.

## As built: curved slope undersides, cone icons, ghosts (2026-12-20, 26.3)
- Curved slopes have the real parts' cut-outs under their high ends (from the LDraw bottom faces): the 2x1, 2x2 and
  3x1 one plate under the last stud, the 4x1 one plate then two, the double 4x1 one plate under its middle two. They
  sit over a step; a hole there takes a stud one or two plates up (holes carry a height).
- Cone icons are tapered (slabs on 8 sides at the true slant), never stacked rings.
- The placing ghost is drawn whole: pieces made of several solids show no lines where their solids meet.

## As built: Technic, first part (2026-12-20, 26.3)
- 32 moulds (180 in all): Technic bricks 1x1 to 1x16 with pin holes (and the 1x2 with two), studless beams 1 to 15
  holes, pins (2L, 3L, axle pin), axles 2 to 12, the bush, the axle and pin joiners. Shapes from the LDraw files.
- Joints: a Technic hole or a 20 long shaft segment, by its middle and axis (Mould.Joint). A held pin or axle goes into
  a hole on the aimed face, one segment in, the rest standing out (the anchor key picks the segment and which way round, so either end can go in); a held piece with
  holes goes onto a pin's or axle's free segment (the anchor picks the hole), turned about it by the angle keys (pins
  turn freely). Pins need round holes; axles go in round or cross holes. A segment in a hole may overlap that piece.
- Holes are cut through the bodies (each face fanned from a 16-sided rim) with their insides drawn; icons show dark
  holes (a second, darker tint) and round shafts as rings of slabs at their true angles.
- Coverage of real sets since 2000: 64.4 % of pieces (from 56.5 %), median set 57.4 %.

## As built: clips and bars (2026-12-20, 26.3)
- 17 moulds (197 in all): bars 3L, 4L and 6L with stop; plates with clips (on the side, two, vertical, on the end, on
  top), the clip tile, the ring plate; plates with handles (closed, free ends, round, on the end), the round plate with
  a bar, the plate with a bar up. Shapes from the LDraw files (read with tools/ldraw_peek.py).
- Grips (Mould.Grip): a bar stretch, a clip (or closed ring), a bar hole (hollow studs of round 1x1 plates and bricks
  and the 1x1 cone, their undersides). A clip goes onto a bar where the aim falls along it and turns about it (R); a bar
  goes into a clip at steps of 10 along it (V); a bar's end goes into a bar hole; a round plate goes onto a bar's end.
  Bodies may overlap where they join by a bar (BrickWorld.overlap, and hollow studs in Connect.studsHit).
- Clip rings reach 1.4 below the plate, as the real parts: a clip plate can't lie flat on the ground or beside a stud.
- Coverage of real sets since 2000: 67.1 % of pieces (from 64.4 %), median set 61.9 %, a quarter of sets 75 %+.

## As built: hollow studs (2026-12-20, 26.3)
- Open (hollow) studs are where the LDraw files have them (stud2, stud2a, stud6, stud17a; HollowStuds, 45 parts): side
  stud bricks, the headlight brick, brackets, jumpers, Technic bricks, cones, the round 1x1 brick, the tall bricks and
  more. Each is drawn open (a ring and its inside) and is a bar hole 6 deep: a bar's end goes in; a stud still goes
  into a piece's underside as before. Icons show their dark centres.
- New: the 1x2 rounded plate with 2 open studs, the 1x1 plate 2 plates high, the 1x1 brick with a vertical clip, the
  round 1x1 tile with a bar (201 moulds).

## As built: icons from the mesh, hole depths (2026-12-20, 26.3)
- Every piece's item draws the same mesh as the placed piece (PieceItemRenderer): icons match the world exactly.
- Open studs have their real depths (from the part files): a shallow cup (Technic bricks, jumpers, brackets), deeper
  into the body (the 1x1 side stud brick: 20, not out the back), or right through (bricks with studs on 2 or 4 sides,
  the round 1x1 brick, cones, the headlight brick, the rounded plate, the 1x1 two-plate plate). A bar goes in to the
  floor; through a hole, flush first, V for less or further out the far side; a piece with a hole right through slides
  down a bar. The round 1x1 plate's stud is solid (as the part): bars go only into its underside.
- A bar in a stud no longer hides the stud; bars and pins never float beside a piece; a thin piece is easy to take.

## As built: the Build Lifter (2026-12-21, 26.3)
- A tool (two iron ingots and plastic, crafted diagonally): right-click a piece to lift it and every piece joined to
  it (through any chain of studs in holes, pins and axles in holes, bars in clips or holes; up to 100,000 pieces, a
  whole model: after the user's word, 512 was too few); the pieces it would take are outlined first (a big build: the
  first 300 and its box). The build is kept with the world (LiftedBuilds); the tool holds its id and count; a client
  is sent a build in parts when it needs the ghost.
- The build's pieces are ordered lowest first, then up by height: V starts on the lowest piece, so by default the
  build can always go down on the ground (after the user's word).
- A big build's ghost: the 400 pieces nearest the joining piece, and a box round the whole; pieces in plain air need
  no fit check, so a whole model is quick to aim and set down.
- Right-click again to set it down: a ghost of the whole build follows the aim, placed as a held piece of the joining
  part would be (on studs, under pieces, on side studs, on clips and pins, on the ground), turned by R and Shift+R; V
  picks which of the build's pieces joins (Shift+V back). It goes down only if every piece fits (the server checks
  each, then places all). Shift+right-click in the air puts the pieces into the inventory.

## As built: the Build Copier (2026-12-21, 26.3)
- The Build Lifter's creative twin (purple brick in its sprite, epic rarity, in the creative tab only, never crafted,
  works only for players in creative): right-click a piece to copy it and all joined to it (the build stays where it
  is); every right-click sets down another copy (R, V as the Lifter); Shift+right-click anywhere clears it.

## As built: hinges and turntables (2026-12-21, 26.3)
- 10 moulds (211 in all): click hinge plates 1x2 with one or two fingers on the end, the side or the top (7- and
  9-tooth versions as one), the hinge brick base with its 1x2 and 2x2 tops, the 2x2 turntable base and top.
- Redrawn from slices of their part files after the user's look (the first hinge brick clipped into itself, the square
  turntable top cut through its base): the hinge brick base is a slab, a back wall and two end cheeks with sockets;
  the top is a plate 2 thick with pins at its ends in those sockets and a tongue down the middle; together one brick
  high; it swings away from the wall, not through it. The turntable base has a round recess, the top is a round disc.
- Pivots (Mould.Pivot): a point, an axis, an arm, a kind and its mate (one finger and two, base and top). A held half
  goes onto the target's mating pivot, straight out by default and upright first; R and Shift+R swing it about the
  axis (any of 15 degree steps; the real click hinges' teeth not yet), V picks which pivot and which way. The two
  halves may share the room round the axis; the stud tests don't apply between them.
- Coverage of real sets since 2000: 68.7 % of pieces; 5.6 % of sets wholly buildable, 8.0 % at 95 %+, 27.7 % at
  75 %+, 72.5 % at half or more; a typical set 63.9 %. (Sets lacking a few parts can still be built: the book puts a
  grey stand-in where a missing part goes.)

## As built: turning by hand (2026-12-21, 26.3)
- Right-click a piece with an empty hand (and no piece in the other hand): it turns 15 degrees on its joint (Shift the
  other way): a hinge's or turntable's pivot, a bar in a clip or bar hole, a clip or holed piece on a bar, a pin or
  axle in a Technic hole. Everything built on its side turns with it. The side resting on the ground or a block
  stays; with both or neither resting, the clicked side turns unless it is the bigger. It doesn't turn if that side is
  held to the other some other way too, or if anything would be in the way (a message says which). Studs don't turn.
- After the user's look: a click hinge (the finger plates; not the hinge brick, after the user's word) stops one turn short of where its halves would meet (the last turn showed them deep
  in one another); a piece with no joint, nor joined to one, does nothing and says nothing; clicking a piece built on
  a hinge's flap turns that hinge (if the clicked piece is on the side that moves). Pieces go on a turned piece's
  studs: the aim uses the face's true direction, not the nearest of the world's six.
- The hinge brick top's pins and arms, and the turntable top's pin, sit a hair inside the base (faces exactly on one
  another flickered).

## As built: the next most used (2026-12-21, 26.3)
- 25 moulds (236 in all) and an alias, from the ranking: the 2x2 round plate with a rounded bottom, the Technic half
  pin (a stud on its end), the 2x2 inverted dish, the 1x2 plate with a door rail, the half bush, the 1x2 log brick,
  the 1x2 tile with a handle (a clip takes it), the 1x2 Technic brick with an axle hole, the flower plate, the 18
  degree grille slope, the 2x1 plate with a 45 degree slope, the 1x2x1 panel, the 1x2 grille brick, the 2x2 round
  tile with a hole, the ingot tile, the 3x2 plate with a round end and hole, axles 3 with a stud and 4 with a stop, the
  2x2 round corner tile, the 3x4 plate with centre studs, the 2x1 45 slope with a cutout, the 1x2 plate with a pin
  hole on top, the 1x4 arch, the 1x1 plate with a tooth, the thin 1x2 beam; the split top clip plate as the top clip.
  Holes may be shorter than a brick (Joint.len). Open studs re-scanned (53 parts).
- Coverage of real sets since 2000: 73.8 % of pieces (from 68.7 %); 10.0 % of sets wholly buildable (from 5.6 %),
  13.0 % at 95 %+, 42.4 % at 75 %+, 81.2 % at half or more; a typical set 71.4 %.

## As built: decorative parts from their own geometry (2026-12-21, 26.3)
- 29 decorative parts (265 moulds): plant leaves (1x1 with 3 leaves, 4x3, 6x5), the 4-petal flower, bamboo leaves,
  the flower stem and the stem with 3 leaves, carrot and carrot top, apple, banana, cherries, frog, fish, bone, the
  small horn, the curved claw, the spiral horn, the flame and the small flame, the gem and the 5-point crystal, the
  bucket, the 2x2 barrel, the steering wheel and stand, the antenna, the wavy 4x1 flag and the 2x2 flags.
- Drawn from their LDraw files, not built from solids: `tools/ldraw_mesh.py` flattens each part to triangles less its
  studs (the mod draws those) into `studworks/meshes/<key>.bin`, with boxes from the surface on a 4 LDU grid.
  `Meshes` reads them on both sides; `PieceMesher` draws each triangle both ways; `Mould` cuts the boxes round each
  clip and bar hole so they can share room with a bar. Joints are set by hand in `MouldShapes` (`mesh(...)`). Bar ends
  now count along any axis (a horn's, a flame's). The LDraw library is CC BY 4.0: credited in the mod's metadata and
  `meshes/CREDITS.txt`.
- Coverage: 75.1 % of pieces, 11.0 % of sets wholly buildable, 14.3 % at 95 %+, 48.2 % at 75 %+, a typical set 74.0 %.

## As built: decorative parts, after the user's look (2026-12-21, 26.3)
- Clips on one line (a flag's two) go on a bar together, their middle where the aim falls; V: upright or upside down;
  R turns the piece about the bar. Message "which way up".
- A peg (a bar piece with one free end: flame, horn, stem) in a bar hole: V turns it four ways about the hole
  ("which way it faces"); R turns it further. "Where along the bar" stays for real bars.
- A peg goes into a clip either way round (V), as a flame in a clip plate (after the user's look: it was locked one
  way, as a plain bar, which is the same either way).
- Pin and axle segments sit flush in a hole thinner than a segment (the barrel's floor), not centred through it
  (`Connect.fits` takes the hole's length).
- Pegs as long as their files have them thin (the flower stem's is 8: its collar sank into an open stud).
- Meshes: LDraw's back-face marks read (all 29 certified), each face drawn once; boxes keep hollows open (inside a
  barrel) and put each face in the cell on its solid side. Pieces are read and meshed once while the game loads,
  off the main thread (the first banana or frog put down stalled).

## As built: see-through colours (2026-12-21, 26.3)
- Each see-through colour stops as much light as the real plastic (`Palette.Colour.opacity`: trans-clear 85,
  light blue 115, yellow and bright green 140, orange 160, red and green 175, dark blue and smoke 190), carried as
  the alpha of its tint (Minecraft multiplies a tint's alpha into the face's); the trans texture is opaque white.
- See-through pieces draw their faces from inside too, so their far walls, tubes and the studs under them show
  through, tinted again: the depth real trans pieces have. Icons use the same opacity. The inside faces sit 0.5 LDU
  in from the outside (on the face, they lay on a touching piece's face and flickered: after the user's look).

## As built: joint sweeps (2026-12-22, 26.3)
- A stud fits a round Technic hole, as on the real parts: a pin's or axle's studs (the axle 3 with stud, the half
  pin) are ways into round holes too (after the shaft ways; V), and a stud in a round hole counts as seated
  (`Connect.inPinHole`, in `clash` and `studsHit`).
- Two pieces may overlap where the overlap lies wholly in their bar join (`BrickWorld.overlapInJoin`): a peg in an
  open stud of a piece whose body is one big box. A bar's end partly in a clip is joined there.
- Pegs in clips: shorter than a clip, held at their outer end; longer, centred. The cherries' stem is a ring for
  clips, not a peg.
- The Lab sweeps every joint: every pin and axle, every way, into every Technic hole of every piece from both sides
  (37k tries; the axle joiner's far half is the only real miss); every bar and peg, every way, into every bar hole;
  every bar, handle and peg into every clip some way, with every turn (five real misses pinned by name).

## As built: joints read from the LDraw files (2026-12-22, 26.3)
- `tools/ldraw_mesh.py` now reads each part's joints from its LDraw primitives and stores them in its mesh file:
  studs (stud, stud2, stud2a...), stud holes (round each underside tube: four round a wide one, two along a 1-wide
  post; with no tube, the stud grid under the flat underside, lined up with the part's studs), Technic holes (a hole's
  two rings, a sized axle hole; holes longer than 20 cut into 20s; sized npeghol primitives are beam channels, not
  holes), clips. `MouldShapes.of` builds a shape from them where none is given (`Meshes.Joints`); a part needs only its
  catalogue line. By hand where files mark nothing: the bar holder's tube, the Technic plate's upright holes, beams.
- 28 parts so (293 moulds): curved-top and inverted curved bricks, curved wedges, the 2x2 curved slope with studs,
  the 2x2 plate with raised and side studs, angle connectors, the cross block, the L-beam 2x4, the thin beam 3, the
  Technic plate 2x4, plates with pin holes, the bar holder with clip, panels, the 2x6 rounded plate, the masonry
  brick, the 1x2 brick without tube, the 4x2 double inverted slope, the 1x1 brick with two side studs, tiles.
- A stud under a piece fits anywhere on the piece's own stud grid at its holes' level (`Connect.onHoleGrid`): wedge
  plates, round plates and brackets now go on a big plate's middle. Studs meet studs and pins as round posts.
- The Lab sweeps also put a 1x1 plate on every top stud of every piece and every piece with stud holes on a 6x6 plate;
  Technic blind holes need only some way in.
- Coverage: 78.5 % of pieces, 12.0 % of sets wholly buildable, 17.1 % at 95 %+, 56.0 % at 75 %+, a typical set 77.4 %.

## As built: test runs and stud gaps (2026-12-22, 26.3)
- The Lab's checks (7,400 pieces, every sweep: about 90,000 placements) take about 7 seconds; a run's time went on
  its 74 pictures, 3 s each. `-PlabViews=checks` runs only the views checks need, each for a moment (about 70 s a
  run, not 4.5 minutes); `-PlabViews=a,b` also takes those pictures; default all. `Lab.PICTURES` lists the
  picture-only views: a new one goes there.
- Pieces drawn from LDraw files: their studs a hair wider (6.25, as the files cut the face's hole 16-sided) and an
  open stud's hole a 6 deep pocket with a floor (the brick's open inside showed through as gaps; after the user's look).

## As built: a wave of plain stud pieces (2026-12-22, 26.3)
- 155 parts (448 moulds): the most used missing bricks, slopes, curves, wedges, arches, plates, wedge plates, round
  plates, dishes, tiles and panels that join only by studs, picked from the ranking by category and name (no clip,
  bar, pin, hinge, Technic and the like); drawn and read from their LDraw files; dropped if the tool found a Technic
  hole or a clip (four domes and a dish with axle holes). Names from Rebrickable.
- The joint reader's stud holes: upright tubes only (one lying in a slope is none); each hole at the underside's
  height in its cell (a 2/3 plate's tubes start high), the tube's foot where the underside is raised (an inverted
  dish's fixing).
- Real misses kept by name: the bowl brick's stud, the 6x6 inverted dish and the 2/3 brick with side studs on a flat
  plate. The stud sweep also tries a plate turned 45 degrees (a 45 degree wedge plate's diagonal studs).
- Coverage: 83.5 % of pieces, 14.4 % of sets wholly buildable, 22.7 % at 95 %+, 66.6 % at 75 %+, a typical set 83.6 %.

## As built: collision shapes of LDraw-drawn pieces (2026-12-22, 26.3)
- A cell's collision shape snaps the boxes of pieces drawn from LDraw files to a sixteenth of a block across and two
  LDU up (as turned pieces' already were): their boxes edged anywhere had made shapes of up to 236 boxes, which the
  game collides with every tick near them (after the user's look: lag flying among them). 1,433 cells: 1,066 ms and
  14,016 boxes before, 36 ms and 5,583 boxes after, the most 48. The Lab logs both timings (drawing every piece;
  the cells' shapes).

## As built: wave two, true shapes, lighter meshes (2026-12-22, 26.3)
- Wave two: 289 more plain stud pieces (737 moulds); the plain rectangles among both waves (the 6x24 plate, the
  8x16 brick and the like) are built as boxes (their files had thousands of faces).
- True shapes: where boxes of a piece drawn from its LDraw file meet another's, `TrueShape` tests points there (its
  corners and face middles, a grid through the meeting) against the true solids (a ray's crossings of their faces):
  two curved pieces fitted along one arc no longer meet by their boxes' steps (after the user's look: a second
  macaroni inside the first was refused). Studs against such a piece the same. Checked by hand (dense sampling)
  for a corner overlap of two cutout plates, which is real.
- Meshes leave the underside's tubes undrawn (kept in the file as hidden faces: the part's bottom, its stud holes
  and its true solid count them): drawing every piece once 607,550 quads before, 392,838 after; the heaviest
  13,660 to 5,864.
- The joint reader: stud holes also on the underside's grid beside tubes (an arch's legs: cells walled on three
  sides, four beside raised tubes, with room for a stud), along faces' edges, not only their corners.
- The Lab's client waits for the server's build before its views (with 737 pieces the build outlasted the wait).
  Item model stand-ins clamped to Minecraft's -16..32.
- Coverage: 84.9 % of pieces, 15.5 % of sets wholly buildable, 24.9 % at 95 %+, 69.5 % at 75 %+, a typical set 85.5 %.

## As built: creative search, recipe viewers, see-through meshes (2026-12-22, 26.3)
- The Studworks tab has its own search bar; its pieces (every one in every colour, 47,168 stacks) are in the tab only
  (`TabVisibility.PARENT_TAB_ONLY`), not in the main search; the book, tools and blocks stay in both.
- Every piece item is in the common tag `c:hidden_from_recipe_viewers` (written by piece_assets): JEI (31.14 reads it,
  checked in its jar and in a run with JEI in run/mods: its list shows no pieces), EMI and REI hide them.
- See-through pieces drawn from LDraw files no longer draw their faces from inside too (their own inner walls and
  hollows are layers enough; doubled, the blend shifted as faces were re-sorted while one moved).

## As built: faces of four corners (2026-12-22, 26.3)
- Mesh files (SWM3) keep LDraw's four-sided faces whole (twelve floats a face; a triangle's third corner twice);
  Meshes also gives them as triangles for the true solid. See-through pieces draw a triangle as three four-cornered
  faces (corner, two edge middles, the middle): a corner twice set a face's middle, by which Minecraft sorts
  see-through faces, off its true middle, and they swapped as one moved (trans-yellow showed it most). Drawing every
  piece once: 393,000 quads before, 281,000 after.
- Only upright tubes and posts under a part are left undrawn (a stud3 lying down is a peg, as the small horn's).

## As built: wave three, Technic holes from the solid (2026-12-22, 26.3)
- 271 more pieces (1011 moulds): Technic beams and liftarms, connectors, gears and wheels, clip and pin-hole plates,
  window frames, drawn from their LDraw files with joints read by ldraw_mesh.
- Technic holes: rings on one line make one hole from first to last (rings over 40 apart, two holes); a lone ring, a
  hole 20 deep from it. Each ring hole is checked against the part's closed solid: its middle line empty, material on
  two of four sides at 7 LDU, axle if a point at (3.4, 3.4) is solid; holes over 20 are checked a segment at a time;
  holes on one line overlapping are one (the longest, a measured one over a guess). Drawn axle hole primitives are
  trusted, and one shorter than a segment is followed along its line while it stays a hole.
- Clips: the bar's centre and axis per clip primitive (clip2/clip9 10 out along their -z; clip8/clip11 6 down their
  y, axis their z; clip3/clip6 2 up their y, axis their x; the rest at their origin, axis their y).
- Cell shapes: a cell of LDraw-drawn pieces over 64 boxes is rebuilt on a coarser grid (1/8 block across, 4 LDU up).
- Coverage of real sets since 2000: 89.2 % of pieces (from 84.9 %); 18.4 % of sets wholly buildable (from 15.5 %),
  33.0 % at 95 %+ (from 24.9 %), 77.1 % at 75 %+ (from 69.5 %), median set 90.0 % (from 85.5 %).

## Decision log

| Date | Decision | The user's words |
|---|---|---|
| 2026-12-19 | The mod: brick-scale toy bricks with imported set instructions shown step by step and a box that hands out each step's pieces | "a lego mod that adds lego pieces ... add the ability to import lego set instructions that can be toggled to show the next lego placement step" |
| 2026-12-19 | No LEGO in the name (research) | "I assume we arent actually allowed to say lego in the name are we?" |
| 2026-12-19 | Creative pulls freely from the bin; survival feeds it materials, and it makes the needed batches itself | "give creative players the ability to just pull the bricks out ... the brick bin will automatically craft the needed batches" |
| 2026-12-19 | 1 material makes 10 of a piece; a special crafter (the Brick Press) so recipes aren't clogged; search by piece number, sort by pieces or colours | "1 of whatever material ... crafts 10 of the brick requested ... some sort of special crafter for it so that it doesnt clog recipes ... put in a piece number, or sort by pieces or colours" |
| 2026-12-19 | A piece is a mould + a colour | "we can just recolour a brick 100 times making 100 different bricks with just that one mould" |
| 2026-12-20 | The Press: one input slot; Plastic and dye meters (256 each); no cost line (in the button's tooltip); draggable scroll bars | "redsign the UI to only have 1 input slot, and then make the dye counts show as \"bars/meters\" ... Also you cant manually scroll the scroll bar." |
| 2026-12-20 | Dye mixes are hand-made recipes of sensible dyes, not the nearest average colour (which gave dark grey lime + grey + purple) | "Why does dark grey require greens and stuff, and not just grey and black?" then "Yes, fix the mixes" |
| 2026-12-20 | A right-click uses the main hand first, as vanilla: with the book in the main hand an off-hand piece is never placed (it had been, and the book wasn't) | "the brick was a real mineable object" (a clear 1x2 tile appearing when the book was placed) |
| 2026-12-20 | Step 4, first part: jumpers, round pieces, any-angle turning on one stud (Shift+R, 15 degrees), the angle rule and the stud rule | "Alright lets continue development then." |
| 2026-12-20 | Lag fix (cell shapes), then side studs and connectors in every direction | "Im getting some lag spikes as I place angled bricks. And then keep it up" |
| 2026-12-20 | An anchor key (V) chooses the held piece's joining hole | "we need a way of adjust which stud is the \"main\" controlled one the player places" |
| 2026-12-20 | The headlight brick modelled from its part file; side studs at LDraw's height; the Instruction Book's own item texture | "Yes model that, and make a new book texture for the instructions book. Groundburst is a good example of how to make a great book" |
| 2026-12-20 | Seams where pieces meet, drawn as thin darker strips; sizes unchanged | "is there a way to recreate the seems shown when lego bricks are connected/next to each other? Without changing their size?" |
| 2026-12-20 | Seams are thin black lines, not a darker shade | "No that doesnt look right, it should be a thin black line" |
| 2026-12-20 | Seams as rounded edges (light above, shade below, a hairline crease), after research | "That still looks bad. Can you reserach how to make it look good?" |
| 2026-12-20 | Seams off; slopes and brackets with bodies of several solids, shapes from the LDraw files | "Nevermind just scratch that idea for now and move on" |
| 2026-12-20 | A very slight bevel on every box edge makes the seams; icons face the viewer and show real slopes | "Maybe give everything a very slight bevelled edge to create the seam? Also the slopes should have the slop facing the player in the inventory, and the slopes appear as steps" |
| 2026-12-20 | Placing the book's base starts at step 1; the Brick Bin reaches 8 blocks (was 16); bevels removed | "The instruction book starts the step on the last step of the instructions, rather than the first. Also whats the range of the brick bin because it seems kind of far. And remove the bevelled edges" |
| 2026-12-20 | A Brick Bin reaches the 3x3 chunks around its own | "You can set it to a 3x3 chunk radius actually, with the chunk the bin is placed in acting as the centre." |
| 2026-12-20 | Rebrickable data downloaded; catalogue grown by 45 moulds to 99 (coverage 41 % to 51 % of set pieces) | "Yes, download the Rebrickable data please" |
| 2026-12-20 | Studs are solid in the fit check; every slope icon a true slope | "the new slopes all still show up as steps ... the 1x1 brick with studs on 4 sides incorectly allows them to be placed directly next to another one ... It also let the 1x1 down bracket intersect it." |
| 2026-12-20 | Curved slopes, wedge plates, round shapes, cones and longer plain pieces (+49, 148 moulds, 56.5 % coverage) | "The curved slopes and wedge plates, and theres probably quite a few real lego pieces that are easy for us to implement ..." |
| 2026-12-20 | §13 step 3 first pass: Plastic, the Press, the Bin | "Continue development please" |
| 2026-12-20 | The book's panel and ghosts go when the model is finished; a stand-in is done once any piece fills it | "The instructions should remove the GUI after the build is finished correctly. And the stand in still has the red outline when the 1x1 brick is placed on it" |
| 2026-12-20 | Ghosts drawn a hair in from true faces (no flicker); stand-ins as grey 1x1 bricks on the nearest stud, brick-high; taking a piece pauses 5 ticks like creative breaking | "Theres some flickering with the held pieces ghost form ... It should match up to the speed at which creative breaks 2 normal blocks in front of each other" |
| 2026-12-20 | §13 step 2 first pass: LDraw/Studio import, the Instruction Book, step ghosts, callout, snapping | "Please continue develpment" |
| 2026-12-20 | No edge shading | "No, in real lego building blocks look mostly the same with only the seems visible, but we wont need to worry about that." |
| 2026-12-20 | Bricks drawn at full size, no seam gaps | "the bricks don't take up the full space that they should, so theres gaps between them" |
| 2026-12-20 | §13 step 1 first pass built and checked in the Brick Lab | (carrying on from the agreed design) |
| 2026-12-20 | The name Studworks; the design agreed; instances made for all four versions (1.20.1 with Pehkui) | "That all sounds great. I have gone with the name Studworks, and I have created instances for all 4 versions. 1.20.1 already has pehkui installed with it." |
| 2026-12-20 | Shrinking the player proposed: your size follows the build's scale (1/8 to 4x); reach, speed, step, jump and camera scale with it; no fall damage while resized; survival only within a Brick Bin's range; vanilla's size attribute, Pehkui on 1.20.1 (agreed 2026-12-20) | "what about the ability to shrink the player? Making it easier to build that way?" |
| 2026-12-20 | Shrinking builds liked | "That shrinking is a great idea" |
| 2026-12-20 | Miniatures proposed: 16 studs a block built directly (with zoom); 32 a block (a 32x32 baseplate in one block) by shrinking a finished build and growing it back, drawn as one cached mesh (agreed 2026-12-20) | "What about even smaller as well though? like a 32x32 baseplate fitting in a single block?" |
| 2026-12-20 | Scalable size proposed: a scale per build in steps of 8, 4 (default), 2 and 1 studs a block; pieces take the scale of what they click onto; cost by volume (agreed 2026-12-20) | "What about making the size scalable?" |
| 2026-12-19 | Connectors, not a grid: holes, angled placement | "for things like th eholes placed in ceratin bricks we can add more spots for bricks to go on them, and angled placements as seen in the picture are wanted as well if possible" |
| 2026-12-20 | Curved slopes get the real parts' underside cut-outs; holes may carry a height; icons never show slanted faces as steps; ghosts drawn whole | "Are the curved slope pieces supposed to have cutouts undeath that let them be placed on stepped surfaces?"; "The cone shapes have the same problem in the inventory as the othe slopes did"; "the 2x2 corner tile is segemented in the preview placement" |
| 2026-12-20 | Technic first: pin holes, pins, axles, beams, joiners as joints along an axis; pins turn freely | "Okay good, let's keep it going then." (step 4's rest, agreed earlier: Technic, then clips/bars, hinges) |
| 2026-12-20 | Clips and bars: grips (bar, clip, bar hole); clips slide along bars and turn about them | "Good, let's move on to clips and bars please." |
| 2026-12-20 | Open studs from the part files take bars | "you need to stat adding in the variations of bricks with the hole through them like the 1x1 side stud piece that has a hole in it" |
| 2026-12-20 | Items drawn from the world mesh; open studs with real depths, through holes | "Why do things in the inventory keep appearing different to the real world object?"; "for ones that are supposed to be hollow all the way through, should be that" |
| 2026-12-21 | The Build Lifter: lift a joined build, set it down by any of its pieces | "Can we add a tool that allows the player to pick up built brick connections ... many instructions have builds done in large pieces and then stuck together" |
| 2026-12-21 | The Build Lifter takes whole models (100,000 pieces, kept with the world); the lowest piece joins first | "The limit should not be that small. I want entire builds to be picked up with it. Also it should default to having the lowest piece be the first" |
| 2026-12-21 | A creative Build Copier: copies a build, sets down as many copies as wanted, Shift clears | "Can you add a creative version that holds a purple brick in the texture ... place as many copies as it wants? Only being cleared on shift right click" |
| 2026-12-21 | Pieces drawn in neighbour cells refresh with their owner; a take finds the meant piece or resyncs the client | "some placed bricks are becoming completely unbreakable" |
| 2026-12-21 | Hinges and turntables as pivots (pairs swing about a shared axis) | "Alright continue please, then give me another percentage of lego sets completable again" |
| 2026-12-21 | Hinge brick and turntable redrawn as the real parts (separate parts; pins in sockets; a round top in a round recess) | "The hinge clips into itself a lot ... isnt the turnable piece supposed to be a circle" |
| 2026-12-21 | An empty hand turns jointed pieces 15 degrees, with what is built on them; flicker fixed | "lets make it so that right clicking these kinds of parts with an empty hand ... will adjust its rotation by the same 15 degree incraments" |
| 2026-12-21 | Hinges stop a turn early; quiet when nothing turns; turn by a piece built on a hinge; studs of turned pieces take pieces | "the 1x2 hinges need to be restricted by 1 less turn ... drop the popup ... the hinge brick top doesnt let you place pieces on it when its rotated" |
| 2026-12-21 | The next 25 most used parts | "Let's continue development then please. Using the next round of most common pieces" |
| 2026-12-21 | The hinge brick swings its full way again (only click hinges stop a turn early); pins a hair thinner than holes, collars outside the face | "When I said the 1x2 hinge piece needed to be restricted 1 angle I wasnt talking about the one with a top and bottom" |
| 2026-12-21 | Decorative parts drawn from their own LDraw geometry (meshes), credited | "the most common cosmetic pieces, the kinds that don't serve to build structures" |
| 2026-12-21 | Flags: both clips on the bar, V which way up; pegs: V four facings; flush in thin holes; faces drawn once; load-time warm-up | "The flags v and r options only allow for one postion in the upright version..." |
| 2026-12-21 | Pegs go into clips either way round | "being able to place something like the fire in a handle clip in either direction, instead of locked to one" |
| 2026-12-21 | See-through colours: each its own opacity, inside faces drawn | "Is there a way to make the trans colours look more like the real lego colours?" |
| 2026-12-21 | Inside faces of see-through pieces set 0.5 LDU in | "They are now flickering like crazy" |
| 2026-12-22 | Studs into round Technic holes; joint sweeps in the Lab | "The technic axle 3 with stud ... doesnt give you all possible inserted lengths for both directions. You really need to be checking for this stuff." |
| 2026-12-22 | Joints read from LDraw primitives; studs on a piece's whole grid; 28 more parts | "alright, continue development then please" |
| 2026-12-22 | Faster test runs (checks only); gaps round side studs closed | "theres small gaps in the 1x1 with studs on two sides. Also that really long checking process you do, how ineffiecent is it right now?" |
| 2026-12-22 | A wave of 155 plain stud pieces from their LDraw files | "lets do another large wave of pieces ... weird shapes of a normal studd piece" |
| 2026-12-22 | LDraw-drawn pieces' collision boxes snapped in the cell shape | "Im noticing a bit of lag when im flying around the bricks" |
| 2026-12-22 | Wave two (289 pieces); true shapes where boxes of LDraw-drawn pieces meet; tubes undrawn | "lets do the 330 more plain stud pieces ... flat curve pieces ... prevented placement of another on the inner side of their arc" |
| 2026-12-22 | Pieces out of creative search and recipe viewers; the tab has a search bar; no doubled faces on see-through meshes | "make it so that the lego pieces dont show up in the creative search ... not have the lego pieces show up in JEI ... the trans colour is looking a little strange on the more complex pieces" |
| 2026-12-22 | Four-sided faces kept; see-through triangles as three true faces | "with the trans colours they were mostly fixed however when looking at a trans yellow piece the problem was heavily reduced, but still partially there" |
| 2026-12-22 | Wave three: 271 Technic, clip and pin-hole pieces; Technic holes checked against the part's solid | "continue development then please" |
| 2026-12-22 | Every hole open right through takes an axle; tubes that show are drawn; the round 2x2s and the 1x2 with an axle hole drawn from their part files (a true cross); a one-tube part sits centred on one stud | "the round 2x2 with the axle hole in it doesnt let the axle go all the way through ... technic plate 2x8s dont allow for an axle ... underside of holes arent rendered correctly and have gaps ... couldnt place the spider on top" |
| 2026-12-22 | Wave four (787 pieces, 1,798 in all): wheels and tyres, doors, windows and panes, hinges, balls, train and boat pieces; their joints read from the files; pieces kept in MoreMoulds, added only at the end | "Let's do another large wave, trying to complete as many sets as possible, without making errors like the ones we have been making" |
| 2026-12-22 | Gaps closed by backs drawn on faces seen from behind, kept apart from the solid the overlap test uses; contact sheets of every piece from above and below | the same; "You really need to be checking for this stuff" |
| 2026-12-22 | Only the fresh Brick Lab is kept in the test instance | "I dont need the worlds saved. Just the fresh one everytime." |
| 2026-12-22 | Two halves of a hinge, ball joint or door stop where their true solids meet (HingeSolid), not a turn early; doors open outward only; clipped-in panes never turn | "A lot of the hinge ones stop short of how far they can move ... And the mail box one collides into itself" |
| 2026-12-22 | Sizes: B for the held piece, the lifted build and a set's base, 1 to 32 studs a block; sizes never join; the Build Lifter is the Model Shrinker; big pieces drawn block by block, miniatures without their hidden faces | "the next step is the scaling of pieces/builds up and down to the sizes mentioned earlier" |
| 2026-12-22 | Aiming lets the ray through brick cells to the ground beside a piece; on miniatures a side aim keeps to the layer aimed at; Plastic costs the same at every size | "the 1x1 brick at the smallest scale the placing was really bad and wouldnt let me place right next to it on the same layer. Let's not worry about the plastic cost" |
| 2026-12-22 | A held build's preview is worked out a slice (1.5 ms) a frame and drawn from a kept mesh of its whole outside; cells keep an index of their pieces | "Severe lag when holding the 3072 brick preview you mentioned on a placed version of itself" |
| 2026-12-22 | Moulds and colours keep their numbers for good (tools/mould_order.txt, colour_order.txt; the Lab fails if one moves) | worlds store pieces by number; before the first upload |
| 2026-12-22 | The faces of brick cells in the sections a player can change from where they stand are kept (client.KeptFaces); cells are redrawn off the frame | "The game lags immensley whenever anything is broken. Including normal blocks" |
| 2026-12-22 | How see-through a colour is lies in its texture (plastic_trans_<opacity>), not in the tint | shader packs ignore the tint's alpha; "Yes fix it" |
| 2026-12-22 | Ports made by tool from main (26.1.2, 1.21.1) and from 1.21.1 (1.20.1), never by hand twice; the player's own size is left for a later version | "then being on the other versions and prep for upload" |
| 2026-12-22 | Studs a part's file draws by hand are listed in tools/pivots.txt (cutstud) | windows and door frames took no brick on top, found by building the page's cottage |
| 2026-12-22 | A set's colours come in by LDraw's own list, the nearest the palette has | light-blue windows came in grey |
| 2026-12-22 | Logo: Minecraft's grass block built from bricks (4x4 studs, three bricks and a plate high is a true cube); stripe in plain brick colours | block mods show the real thing; the stripe is the user's signature. The final pick is the user's |
| 2026-12-22 | The logo is the red 2x2 brick; the banner stays | the user's pick: "Brick is the best logo. The banners good too." |
| 2026-12-22 | The page, banner and gallery show what sets the mod apart: the range of pieces and the sizes | "make sure to mention what makes our brick mod special ... it covers most pieces, the scale can change completely" |
| 2026-12-22 | A piece going where the book's set puts it may touch the set's other pieces | real designs press parts tighter than the loose checks allow, in hundreds of small ways |
| 2026-12-22 | Pictures of real sets name no set and no maker; their files' authors are credited | "import some actual sets and build those" ; section 11 |
| 2026-12-22 | The banner is the street of real sets; the page opens on a mixed scene | "change the banner to use the street image in the back instead, and then make a new image" |
| 2026-12-22 | Models on tables in the pictures stand in the middle, to the nearest stud (Showcase.centred) | the user: "supposed to have the builds centred on the crafting tables?"; a set's base goes by whole blocks, so small ones stood off the edge. The book's own placing is still by whole blocks |
| 2026-12-22 | The page tells how to import instructions, and names no place to download sets | "add a tutorial on how to upload instructions into it (without saying to download lego sets)" |
