"""The models in the mod page's pictures (devworld/Showcase): a cottage with its garden, a lighthouse and a pickup truck,
the mod's own designs, written as LDraw files with building steps (tools/showcase/*.ldr), which the showcase run imports
as a player imports a set.

    python tools/showcase_sets.py

Grid: x and z in studs, heights in plates from the ground; LDraw's own frame is y down, 20 a stud, 8 a plate.
"""
from pathlib import Path

OUT = Path(__file__).resolve().parent / "showcase"

# LDraw's colour codes.
BLACK, BLUE, GREEN, RED, BROWN, WHITE, YELLOW, TAN = 0, 1, 2, 4, 70, 15, 14, 19
GREY, DGREY, DTAN, DRED, DGREEN, LIME, SAND_GREEN, ORANGE = 71, 72, 28, 320, 288, 27, 378, 25
CLEAR, TLBLUE, TYELLOW, TRED, TORANGE = 47, 43, 46, 36, 57

BRICKS = {(1, 1): "3005", (2, 1): "3004", (3, 1): "3622", (4, 1): "3010", (6, 1): "3009", (8, 1): "3008", (2, 2): "3003", (3, 2): "3002", (4, 2): "3001"}
PLATES = {(1, 1): "3024", (2, 1): "3023", (3, 1): "3623", (4, 1): "3710", (6, 1): "3666", (8, 1): "3460", (2, 2): "3022", (3, 2): "3021", (4, 2): "3020",
          (6, 2): "3795", (8, 2): "3034", (4, 4): "3031", (6, 4): "3032", (8, 4): "3035", (10, 4): "3030", (6, 6): "3958", (8, 8): "41539"}
TILES = {(1, 1): "3070b", (2, 1): "3069b", (4, 1): "2431", (6, 1): "6636", (2, 2): "3068b"}
# How a part is turned: quarter turns about the upright.
TURNS = ["1 0 0 0 1 0 0 0 1", "0 0 -1 0 1 0 1 0 0", "-1 0 0 0 1 0 0 0 -1", "0 0 1 0 1 0 -1 0 0"]


class Set:
    def __init__(self, title):
        self.title, self.lines, self.full, self.count = title, [], {}, 0

    def raw(self, part, colour, x, y, z, turn=0):
        """A part at LDraw coordinates."""
        n = lambda v: f"{v:g}"
        self.lines.append(f"1 {colour} {n(x)} {n(y)} {n(z)} {TURNS[turn % 4]} {part}.dat")
        self.count += 1

    def at(self, part, colour, x, z, h, turn=0, dx=0.0, dz=0.0):
        """A part whose origin is at a stud place (x, z may be halves) and whose top is h plates up."""
        self.raw(part, colour, x * 20 + dx, -h * 8, z * 20 + dz, turn)

    def box(self, table, tall, colour, x, z, h, nx, nz):
        """A box part over nx by nz studs from (x, z), its foot h plates up; each place may be filled once."""
        turn = 0 if nx >= nz else 1
        part = table[(max(nx, nz), min(nx, nz))]
        for a in range(nx):
            for b in range(nz):
                for c in range(tall):
                    k = (x + a, z + b, h + c)
                    assert k not in self.full, f"{self.title}: {part} at {(x, z, h)} meets {self.full[k]} at {k}"
                    self.full[k] = (part, x, z, h)
        self.at(part, colour, x + nx / 2, z + nz / 2, h + tall, turn)

    def brick(self, *a):
        self.box(BRICKS, 3, *a)

    def plate(self, *a):
        self.box(PLATES, 1, *a)

    def tile(self, *a):
        self.box(TILES, 1, *a)

    def row(self, table, tall, colour, x, z, h, length, along="x", shift=0, skip=()):
        """A row one stud deep, in the longest parts that fit, the first one shortened by {shift} so joints don't line up;
        stud places in {skip} (from the row's start) left open."""
        i, first = 0, True
        while i < length:
            if i in skip:
                i += 1
                first = True
                continue
            room = 1
            while i + room < length and i + room not in skip:
                room += 1
            want = min(room, 4 - shift if first and shift else 4)
            n = next(k for k in (4, 3, 2, 1) if k <= want and (k, 1) in table)
            self.box(table, tall, colour, *( (x + i, z, h, n, 1) if along == "x" else (x, z + i, h, 1, n)))
            i += n
            first = False

    def step(self):
        if self.lines and self.lines[-1] != "0 STEP":
            self.lines.append("0 STEP")

    def write(self, name):
        self.step()
        OUT.mkdir(exist_ok=True)
        (OUT / name).write_text(f"0 {self.title}\n0 Name: {name}\n0 Author: Studworks\n" + "\n".join(self.lines) + "\n", encoding="utf-8", newline="\n")
        print(f"{name}: {self.count} pieces, {self.lines.count('0 STEP')} steps")


def cottage():
    s = Set("Cottage")
    # The ground: a 32 x 32 baseplate, the cottage's floor from (7, 10), 18 by 12 studs.
    s.at("3811", GREEN, 16, 16, 0)
    X, Z, W, D = 7, 11, 18, 12
    s.step()
    # A stone footing one brick high, then six bricks of wall.
    def ring(colour, h, k, table=BRICKS, tall=3, front=(), back=(), left=(), right=()):
        s.row(table, tall, colour, X, Z, h, W, "x", (k % 2) * 2, front)
        s.row(table, tall, colour, X, Z + D - 1, h, W, "x", (k % 2) * 2, back)
        s.row(table, tall, colour, X, Z + 1, h, D - 2, "z", ((k + 1) % 2) * 2, left)
        s.row(table, tall, colour, X + W - 1, Z + 1, h, D - 2, "z", ((k + 1) % 2) * 2, right)
    door = set(range(7, 11))
    ring(DGREY, 0, 0, front=door)
    s.step()
    # The door in its frame (six bricks tall), the path to it, a lamp each side.
    s.at("60596", WHITE, X + 9, Z + 0.5, 18)
    s.at("60623", DRED, X + 9, Z + 0.5, 18, dx=-32)
    for i, z in enumerate(range(0, Z, 2)):
        for j, x in enumerate((X + 7, X + 9)):
            colour = (GREY, DGREY, DTAN)[(i * 2 + j * 3 + i // 2) % 3]
            s.tile(colour, x, z, 0, 2, 2 if z + 2 <= Z else 1)
    s.step()
    win_front = set(range(2, 6)) | set(range(12, 16))
    win_side = {2, 3, 6, 7}
    for k in range(1, 6):
        h = 3 * k
        glass = 2 <= k <= 4
        ring(TAN, h, k, front=door | (win_front if glass else set()), back=win_front if glass else (), left=win_side if glass else (),
             right=win_side if glass else ())
        if k == 1:
            s.step()
        if k == 2:
            for x in (4, 14):
                for z, turn in ((Z + 0.5, 0), (Z + D - 0.5, 2)):
                    s.at("60594", WHITE, X + x, z, 15, turn)
                    s.at("60603", TLBLUE, X + x, z, 14, turn)
            for z in (4, 8):
                for x, turn in ((X + 0.5, 3), (X + W - 0.5, 1)):
                    s.at("60593", WHITE, x, Z + z, 15, turn)
                    s.at("60602", TLBLUE, x, Z + z, 15, turn)
            s.step()
        if k in (4, 5):
            s.step()
    ring(BROWN, 18, 6)                                           # (over the door and windows: a timber course)
    s.step()
    # The roof: slopes in from the front and the back with an overhang of one stud, the gables' walls between them.
    top = 21
    for k in range(6):
        h = top + 3 * k
        colour = DRED if k % 2 == 0 else RED
        run = [4, 4, 4, 4, 4] if k % 2 == 0 else [2, 4, 4, 4, 4, 2]
        x = X - 1
        for n in run:
            part = {4: "3037", 2: "3039"}[n]
            s.at(part, colour, x + n / 2, Z - 1 + k + 1.5, h + 3)
            s.at(part, colour, x + n / 2, Z + D + 1 - k - 1.5, h + 3, 2)
            x += n
        inside = D + 2 - 2 * k - 4
        if inside > 0:
            for gx in (X, X + W - 1):
                s.row(BRICKS, 3, TAN, gx, Z + 1 + k, h, inside, "z", (k % 2) * 2)
        s.step()
    h = top + 18
    for i in range(5):
        s.at("3041", DRED, X - 1 + 4 * i + 2, Z + D / 2, h + 3)
    s.step()
    # A garden: a round tree, two pines, flowers along the wall, a picket fence at the front.
    tx, tz = 27, 5
    for k in range(4):
        s.at("3941", BROWN, tx + 1, tz + 1, 3 * k + 3)
    for k, (turn, c) in enumerate(((0, GREEN), (2, LIME), (1, GREEN), (3, LIME))):
        s.at("2417", c, tx + 1, tz + 1, 13 + 4 * k, turn)
        if k < 3:
            s.at("3941", BROWN, tx + 1, tz + 1, 16 + 4 * k)
        else:
            s.at("4032a", GREEN, tx + 1, tz + 1, 14 + 4 * k)
    s.step()
    for x, z in ((3, 27), (29, 28), (3, 5)):
        s.at("2435", DGREEN, x, z, 1)
    for i, x in enumerate((8, 10, 12, 19, 21, 23)):
        s.at("24866" if i % 2 else "33291", (RED, YELLOW, WHITE, ORANGE, YELLOW, RED)[i], x + 0.5, Z - 1.5, 1)
    s.step()
    for x in (2, 6, 10, 22, 26, 30):
        s.at("33303", WHITE, x, 0.5, 6)
    s.write("cottage.ldr")


def lighthouse():
    s = Set("Lighthouse")
    # A rock of grey bricks and slopes under a round tower.
    s.plate(DGREY, 0, 0, 0, 8, 8)
    s.plate(DGREY, 8, 0, 0, 4, 8)
    s.plate(DGREY, 0, 8, 0, 8, 4)
    s.plate(DGREY, 8, 8, 0, 4, 4)
    s.step()
    for x, z, turn in ((3, 1.5, 0), (7, 1.5, 0), (5, 10.5, 2), (9, 10.5, 2)):
        s.at("3037", GREY if x in (3, 9) else DGREY, x + 0.0, z, 4, turn)
    for z, x, turn in ((5, 1.5, 3), (7, 10.5, 1)):
        s.at("3037", DGREY if z == 5 else GREY, x, z, 4, turn)
    for x in (3, 5, 7):
        for z in (3, 5, 7):
            s.brick(DGREY if (x + z) % 4 else GREY, x, z, 1, 2, 2)
    s.step()
    cx = cz = 6
    h = 4
    s.at("60474", GREY, cx, cz, h + 1)
    h += 1
    for k in range(12):
        h += 3
        s.at("87081", RED if (k // 2) % 2 == 0 else WHITE, cx, cz, h)
        if k % 2:
            s.step()
    # The gallery and the lamp, the roof over it on the lamp itself.
    s.at("11213", BLACK, cx, cz, h + 1)
    s.at("60474", WHITE, cx, cz, h + 2)
    h += 2
    s.step()
    for k in range(3):
        h += 3
        s.at("3941", TYELLOW, cx, cz, h)
    s.step()
    s.at("60474", BLACK, cx, cz, h + 1)
    s.at("3943b", RED, cx, cz, h + 7)
    s.at("30367c", RED, cx, cz, h + 10)
    s.write("lighthouse.ldr")


def truck():
    s = Set("Pickup truck")
    # Wheels under two axle plates (the tyres on the ground).
    b = 2
    for z in (2, 8):
        s.at("4600", BLACK, 2, z, b)
        for side in (-1, 1):
            s.raw("4624", WHITE, 40 + side * 30, -b * 8 + 5, z * 20, 1 if side > 0 else 3)
            s.raw("3641", BLACK, 40 + side * 30, -b * 8 + 5, z * 20, 1 if side > 0 else 3)
    s.step()
    # Mudguards a plate above them (their arches clear the tyres), the floor between, bumpers at the ends, all held by
    # the long plate on top.
    for z in (2, 8):
        s.plate(DGREY, 1, z - 1, b, 2, 2)
        s.at("3788", RED, 2, z, b + 3)
    s.plate(DGREY, 0, 3, b, 4, 4)
    s.step()
    s.plate(RED, 0, 3, b + 1, 4, 4)
    s.plate(RED, 0, 3, b + 2, 4, 4)
    for z in (0, 9):
        s.plate(GREY, 0, z, b, 4, 1)
        s.plate(GREY, 0, z, b + 1, 4, 1)
        s.plate(RED, 0, z, b + 2, 4, 1)
    s.step()
    s.at("3030", RED, 2, 5, b + 4, 1)
    h = b + 4
    s.step()
    # The bonnet with its grille and lamps, the cab, the bed.
    s.brick(RED, 0, 1, h, 4, 2)
    s.at("4070", RED, 0.5, 0.5, h + 3)
    s.at("4070", RED, 3.5, 0.5, h + 3)
    s.brick(BLACK, 1, 0, h, 2, 1)
    for x in (0.5, 3.5):
        s.lines.append(f"1 {TYELLOW} {x * 20:g} {-(h + 3) * 8 + 10:g} -4 1 0 0 0 0 -1 0 1 0 98138.dat")
        s.count += 1
    s.step()
    s.at("3823", TLBLUE, 2, 4.5, h + 6)
    s.brick(RED, 0, 6, h, 4, 1)
    s.brick(RED, 0, 6, h + 3, 1, 1)
    s.brick(RED, 3, 6, h + 3, 1, 1)
    s.brick(CLEAR, 1, 6, h + 3, 2, 1)
    s.step()
    s.plate(RED, 0, 4, h + 6, 4, 1)
    s.plate(RED, 0, 5, h + 6, 4, 2)
    s.tile(RED, 0, 4, h + 7, 4, 1)
    s.tile(RED, 0, 5, h + 7, 2, 2)
    s.tile(RED, 2, 5, h + 7, 2, 2)
    s.tile(RED, 0, 1, h + 3, 2, 2)
    s.tile(RED, 2, 1, h + 3, 2, 2)
    s.tile(RED, 0, 0, h + 3, 4, 1)
    s.step()
    s.row(BRICKS, 3, RED, 0, 7, h, 3, "z")
    s.row(BRICKS, 3, RED, 3, 7, h, 3, "z")
    s.brick(RED, 1, 9, h, 2, 1)
    for x in (0, 3):
        s.tile(DGREY, x, 7, h + 3, 1, 1)
        s.tile(DGREY, x, 8, h + 3, 1, 2)
    s.tile(DGREY, 1, 9, h + 3, 2, 1)
    s.step()
    s.brick(YELLOW, 1, 7, h, 2, 1)
    s.plate(GREEN, 1, 8, h, 2, 1)
    s.write("truck.ldr")


def gears():
    """Technic: a wall of meshing gears on axles through a 1 x 16 brick with holes."""
    import math
    s = Set("Gears")
    s.at("3460", DGREY, 0, 0, 1, dx=-80)
    s.at("3460", DGREY, 0, 0, 1, dx=80)
    for x in (-140, 140):
        for k in range(3):
            s.raw("3004", GREY, x, -8 - 24 * (k + 1), 0)
    s.step()
    s.raw("3703", BLACK, 0, -104, 0)
    s.step()

    def turned(part, colour, x, z, a, along=False):
        c, n = math.cos(math.radians(a)), math.sin(math.radians(a))
        m = [[0, 0, -1], [0, 1, 0], [1, 0, 0]] if along else [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
        r = [[c, -n, 0], [n, c, 0], [0, 0, 1]]
        t = [sum(r[i][k] * m[k][j] for k in range(3)) for i in range(3) for j in range(3)]
        s.lines.append(f"1 {colour} {x} -94 {z} " + " ".join(f"{v:.5g}" for v in t) + f" {part}.dat")
        s.count += 1
    # (part, colour, where, turned half a tooth to mesh with the one before)
    for part, colour, x, a in (("3649", RED, -100, 0), ("3647", YELLOW, -40, 22.5), ("3648b", BLUE, 0, 7.5), ("3648b", ORANGE, 60, 0), ("3647", LIME, 100, 0)):
        turned("3705", BLACK, x, -10, a, True)       # (a whole stud of it in the hole)
        turned(part, colour, x, -20, a)
    s.write("gears.ldr")


if __name__ == "__main__":
    gears()
    cottage()
    lighthouse()
    truck()
