"""
Les monuments (MC-11) : la statue, la fontaine et le beffroi. Chacun se reconnaît de loin : une
silhouette de bronze qui lève sa lanterne sur un socle blanc, une vasque qui ruisselle au milieu de son
bassin, une tour de pierre à la cloche pendue sous ses arcs et coiffée d'une flèche.

Pierre taillée, quartz, or et pierre noire polie ; le toit du beffroi et les bancs de la fontaine suivent le style de la
ville. Le repère : x d'ouest en est, y de bas en haut (y = 0 le pavage, posé sur le terrain), z du
nord au sud ; la façade regarde le nord. « espace » exige de l'air.

Les escaliers : « facing » est le côté de leur dossier (la marche monte vers lui). Les marches du
socle, les corniches et les pans de toit regardent donc le centre ; les bancs, le dehors.
"""

KEY = {
    " ": "minecraft:air",
    # La pierre.
    "a": "minecraft:polished_andesite",
    "b": "minecraft:stone_bricks",
    "c": "minecraft:chiseled_stone_bricks",
    "w": "minecraft:stone_brick_wall",
    # Le quartz et l'or.
    "q": "minecraft:smooth_quartz",
    "Q": "minecraft:quartz_bricks",
    "C": "minecraft:chiseled_quartz_block",
    "V": "minecraft:quartz_pillar[axis=y]",
    "_": "minecraft:smooth_quartz_slab[type=bottom]",
    "$": "minecraft:gold_block",
    # Le « bronze » de la statue : la pierre noire polie, en blocs, en murets pour les membres (les
    # murets d'un bras touchent le corps : « low » de son côté), la tête ciselée ; une épée de
    # baguette de l'End, un manteau de bannière.
    "D": "minecraft:polished_blackstone",
    "h": "minecraft:chiseled_polished_blackstone",
    "{": "minecraft:polished_blackstone_wall[east=low,up=true]",
    "}": "minecraft:polished_blackstone_wall[west=low,up=true]",
    "|": "minecraft:polished_blackstone_wall[up=true]",
    "/": "minecraft:end_rod[facing=up]",
    "m": "minecraft:black_wall_banner[facing=south]",
    # La lumière, l'eau, les fleurs, la cloche.
    "L": "minecraft:lantern[hanging=false]",
    "'": "minecraft:sea_lantern",
    "~": "minecraft:water",
    "1": "minecraft:potted_red_tulip",
    "2": "minecraft:potted_cornflower",
    "3": "minecraft:potted_allium",
    "4": "minecraft:potted_oxeye_daisy",
    "@": "minecraft:bell[attachment=ceiling,facing=north]",
    "E": "{fence}",
    "R": "{fine_roof}",
    "!": "minecraft:waxed_lightning_rod[facing=up]",
}

# Les escaliers, par côté : (le caractère, le bloc).
STAIRS = {
    "stone_brick": "minecraft:stone_brick_stairs",
    "quartz": "minecraft:smooth_quartz_stairs",
    "roof": "{fine_roof_stairs}",
    "bench": "{roof_stairs}",
    "bronze": "minecraft:polished_blackstone_stairs",
}
FACINGS = ("north", "south", "west", "east")


def _stairs_key():
    """Un caractère par (matériau, côté du dossier, moitié) : « sN », « sn » (renversé)…"""
    key = {}
    glyphs = iter("ÀÁÂÃÄÅÆÇÈÉÊËÌÍÎÏÐÑÒÓÔÕÖØÙÚÛÜÝÞßàáâãäåæçèéêëìíîïðñòóôõöøùúûüýþ")
    table = {}
    for name, block in STAIRS.items():
        for facing in FACINGS:
            for half in ("bottom", "top"):
                ch = next(glyphs)
                key[ch] = f"{block}[facing={facing},half={half},shape=straight]"
                table[(name, facing, half)] = ch
    return key, table


STAIRS_KEY, STAIR = _stairs_key()
KEY.update(STAIRS_KEY)


def stair(material, facing, half="bottom"):
    return STAIR[(material, facing, half)]


class Grid:
    def __init__(self, w, h):
        self.w = w
        self.layers = [[[" "] * w for _ in range(w)] for _ in range(h)]

    def set(self, x, y, z, ch):
        self.layers[y][z][x] = ch

    def fill(self, x0, y0, z0, x1, y1, z1, ch):
        for y in range(y0, y1 + 1):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    self.layers[y][z][x] = ch

    def ring(self, y, k, ch, corner=None):
        """L'anneau k (0 : le bord) de la couche y."""
        n = self.w - 1 - k
        for i in range(k, n + 1):
            for x, z in ((i, k), (i, n), (k, i), (n, i)):
                self.layers[y][z][x] = ch
        if corner:
            for x, z in ((k, k), (n, k), (k, n), (n, n)):
                self.layers[y][z][x] = corner

    def stair_ring(self, y, k, material, inward=True, half="bottom", corner=None):
        """
        Un anneau d'escaliers, dossier vers le centre (inward) ou vers le dehors. Sans corner, les angles
        sont des escaliers aussi, que le jeu tourne en angle sortant d'après leurs voisins.
        """
        if corner is None:
            corner_n = stair(material, "south" if inward else "north", half)
            corner_s = stair(material, "north" if inward else "south", half)
            n = self.w - 1 - k
            for x in (k, n):
                self.layers[y][k][x] = corner_n
                self.layers[y][n][x] = corner_s
        n = self.w - 1 - k
        sides = {"north": lambda i: (i, k), "south": lambda i: (i, n), "west": lambda i: (k, i), "east": lambda i: (n, i)}
        opposite = {"north": "south", "south": "north", "west": "east", "east": "west"}
        for side, at in sides.items():
            facing = opposite[side] if inward else side
            for i in range(k + 1, n):
                x, z = at(i)
                self.layers[y][z][x] = stair(material, facing, half)
        for x, z in ((k, k), (n, k), (k, n), (n, n)):
            if corner is not None:
                self.layers[y][z][x] = corner

    def corners(self, y, k, ch):
        n = self.w - 1 - k
        for x, z in ((k, k), (n, k), (k, n), (n, n)):
            self.layers[y][z][x] = ch

    def mids(self, y, k, ch):
        """Le milieu de chaque côté de l'anneau k."""
        n, m = self.w - 1 - k, self.w // 2
        for x, z in ((m, k), (m, n), (k, m), (n, m)):
            self.layers[y][z][x] = ch

    def rows(self):
        return [["".join(r) for r in layer] for layer in self.layers]


def lamp_posts(g, k=0):
    """Des réverbères aux quatre coins de l'anneau k : un muret, une lanterne."""
    g.corners(1, k, "w")
    g.corners(2, k, "L")


def statue():
    """
    La statue : sur une placette de 9 x 9 (andésite polie, réverbères aux coins, fleurs en pots), un
    perron de pierre à trois degrés, un piédestal de quartz à plaque d'or, et dessus un guerrier de
    bronze (pierre noire polie) debout, face au nord : bottes, jambes fines, tunique, torse, tête
    casquée ; le bras droit levé brandit une lanterne, le gauche tombe le long du corps et tient une
    épée pointe en bas ; un manteau au dos. Six blocs de haut, sept avec le bras levé.
    """
    g = Grid(9, 14)
    # La placette, pavée en étoile de pierre ciselée.
    g.fill(0, 0, 0, 8, 0, 8, "a")
    for i in range(9):
        g.set(i, 0, i, "c")
        g.set(8 - i, 0, i, "c")
    g.mids(0, 0, "c")
    lamp_posts(g)
    for x, z, ch in ((2, 0, "1"), (6, 0, "2"), (0, 2, "3"), (0, 6, "1"), (8, 2, "2"), (8, 6, "3"),
                     (2, 8, "4"), (6, 8, "4")):
        g.set(x, 1, z, ch)
    # Le perron : un degré de pierre, un degré de quartz, puis le piédestal.
    g.fill(1, 1, 1, 7, 1, 7, "b")
    g.stair_ring(1, 1, "stone_brick", corner="c")
    g.fill(2, 2, 2, 6, 2, 6, "q")
    g.stair_ring(2, 2, "quartz", corner="C")
    # Le piédestal : 3 x 3, colonnes de quartz aux angles, plaque d'or devant, corniche de quartz.
    g.fill(3, 3, 3, 5, 4, 5, "Q")
    for y in (3, 4):
        g.corners(y, 3, "V")
    g.mids(4, 3, "C")
    g.set(4, 4, 3, "$")
    g.fill(3, 5, 3, 5, 5, 5, "q")
    # La figure, face au nord (son bras droit à l'est, x = 5 ; le gauche à l'ouest, x = 3).
    g.set(4, 6, 4, stair("bronze", "south"))            # les bottes
    g.set(4, 7, 4, "|")                                  # les jambes
    g.set(4, 8, 4, "D")                                  # le bas de la tunique
    g.fill(4, 9, 4, 4, 10, 4, "D")                       # le torse
    g.set(4, 11, 4, "h")                                 # la tête, casquée
    g.set(3, 10, 4, stair("bronze", "east"))            # l'épaule gauche, qui tombe
    for y in (8, 9):
        g.set(3, y, 4, "{")                              # le bras gauche, le long du corps…
    for y in (6, 7):
        g.set(3, y, 4, "/")                              # …qui tient l'épée, pointe en bas
    g.set(5, 10, 4, "}")                                 # le bras droit, levé
    for y in (11, 12):
        g.set(5, y, 4, "|")
    g.set(5, 13, 4, "L")                                 # la lanterne qu'il brandit
    g.set(4, 10, 5, "m")                                 # le manteau, au dos
    return g.rows()


def fountain():
    """
    La fontaine : un parvis de 9 x 9, un bassin carré à margelle de quartz, éclairé du fond, et au
    milieu une colonne de quartz qui porte une vasque ; en haut, sur un bloc d'or, une source jaillit
    et retombe en quatre filets sur la vasque, qui déborde dans le bassin. Des bancs de bois au milieu
    de chaque côté, des réverbères aux coins, des fleurs.
    """
    g = Grid(9, 7)
    g.fill(0, 0, 0, 8, 0, 8, "a")
    g.ring(0, 1, "c")
    # Le fond du bassin : de la pierre, des lanternes de mer aux coins.
    g.fill(2, 0, 2, 6, 0, 6, "b")
    g.corners(0, 2, "'")
    # Le bassin : un muret de pierre taillée, une margelle de dalles de quartz, l'eau dedans.
    g.ring(1, 1, "b", corner="c")
    g.ring(2, 1, "_", corner="q")
    g.fill(2, 1, 2, 6, 1, 6, "~")
    # La colonne et la vasque en quatre-feuilles : quatre godets d'eau autour de la colonne, entre
    # quatre blocs d'or et quatre becs de quartz, qui retiennent l'eau (elle ne déborde pas).
    g.set(4, 0, 4, "c")
    for y in (1, 2, 3, 4):
        g.set(4, y, 4, "V")
    g.fill(3, 3, 3, 5, 3, 5, "q")
    g.set(4, 3, 4, "V")
    g.corners(4, 3, "$")
    for x, z, facing in ((4, 2, "south"), (4, 6, "north"), (2, 4, "east"), (6, 4, "west")):
        g.set(x, 3, z, stair("quartz", facing, "top"))
        g.set(x, 4, z, stair("quartz", facing))
    for x, z in ((4, 3), (4, 5), (3, 4), (5, 4)):
        g.set(x, 4, z, "~")
    # En haut, sur un bloc d'or, la source : elle retombe en quatre filets dans les godets.
    g.set(4, 5, 4, "$")
    g.set(4, 6, 4, "~")
    # Le parvis : un banc de trois au milieu de chaque côté, des fleurs, des réverbères aux coins.
    for i in (3, 4, 5):
        g.set(i, 1, 0, stair("bench", "north"))
        g.set(i, 1, 8, stair("bench", "south"))
        g.set(0, 1, i, stair("bench", "west"))
        g.set(8, 1, i, stair("bench", "east"))
    lamp_posts(g)
    for x, z, ch in ((2, 0, "1"), (6, 0, "2"), (0, 2, "3"), (0, 6, "4"), (8, 2, "4"), (8, 6, "3"),
                     (2, 8, "2"), (6, 8, "1")):
        g.set(x, 1, z, ch)
    return g.rows()


def belfry():
    """
    Le beffroi : une tour carrée de 7 x 7 sur un socle de 9 x 9, chaînée de quartz, haute de 32 blocs.
    Un fût de treize rangs : l'entrée au nord, des meurtrières, une corniche à mi-hauteur, des baies, puis
    un cadran sur chaque face (une croix de quartz ciselé autour d'un cœur d'or). Au-dessus d'une
    seconde corniche, quatre pinacles portent chacun une lanterne ; la chambre des cloches s'ouvre en
    grands arcs sur les quatre côtés, la cloche pendue au milieu ; puis une flèche aiguë (le toit noble
    du style) qu'une pointe d'or et un paratonnerre terminent.
    """
    g = Grid(9, 32)
    # Le socle : un empattement de marches autour de la tour.
    g.fill(0, 0, 0, 8, 0, 8, "a")
    g.ring(0, 0, "b", corner="c")
    g.stair_ring(1, 0, "stone_brick", corner="c")
    # Le fût (y = 1..13) : des murs de pierre taillée, des chaînes d'angle de quartz.
    for y in range(1, 14):
        g.ring(y, 1, "b", corner="V")
    g.fill(2, 0, 2, 6, 0, 6, "b")
    # L'entrée, au nord, sous un linteau de pierre ciselée.
    g.set(4, 1, 1, " ")
    g.set(4, 2, 1, " ")
    g.set(4, 3, 1, "c")
    # Des meurtrières (sauf au nord, au-dessus de la porte).
    for x, z in ((4, 7), (1, 4), (7, 4)):
        g.set(x, 3, z, " ")
        g.set(x, 4, z, " ")
    # La corniche de mi-hauteur : un bandeau ciselé que souligne un rang d'escaliers renversés.
    g.ring(6, 1, "b", corner="V")
    g.mids(6, 1, "c")
    g.stair_ring(6, 0, "stone_brick", half="top", corner="c")
    # Des baies sur les quatre faces.
    for y in (8, 9):
        g.mids(y, 1, " ")
    # Les cadrans : une croix de quartz ciselé, un cœur d'or, des coins de briques de quartz.
    for i in (3, 5):
        for y in (10, 12):
            for x, z in ((i, 1), (i, 7), (1, i), (7, i)):
                g.set(x, y, z, "Q")
        for x, z in ((i, 1), (i, 7), (1, i), (7, i)):
            g.set(x, 11, z, "C")
    for y in (10, 12):
        g.mids(y, 1, "C")
    g.mids(11, 1, "$")
    # La corniche et le plancher de la chambre des cloches.
    g.fill(1, 14, 1, 7, 14, 7, "b")
    g.ring(14, 1, "c", corner="V")
    g.stair_ring(14, 0, "stone_brick", half="top", corner="c")
    # Les pinacles : un muret aux quatre angles de la corniche, une lanterne dessus.
    g.corners(15, 0, "w")
    g.corners(16, 0, "L")
    # La chambre (y = 15..18) : des piliers d'angle, un grand arc par face, ouvert de 2 à 6 jusqu'en
    # y = 17, de 3 à 5 en y = 18, chanfreiné aux reins ; des lanternes dedans.
    for y in range(15, 19):
        g.corners(y, 1, "V")
    for side in ("north", "south", "west", "east"):
        for i, facing in ((2, "west" if side in ("north", "south") else "north"),
                          (6, "east" if side in ("north", "south") else "south")):
            x, z = {"north": (i, 1), "south": (i, 7), "west": (1, i), "east": (7, i)}[side]
            g.set(x, 18, z, stair("stone_brick", facing, "top"))
    g.corners(15, 2, "L")
    # La cloche, pendue au plafond par un poteau.
    g.set(4, 18, 4, "E")
    g.set(4, 17, 4, "@")
    # Le bandeau et le plafond.
    g.fill(1, 19, 1, 7, 19, 7, "b")
    g.corners(19, 1, "V")
    g.mids(19, 1, "c")
    # La flèche, creuse : des pans d'escaliers, deux fois plus raides que larges,
    # une pointe d'or et un paratonnerre.
    g.stair_ring(20, 0, "roof")
    g.ring(20, 1, "R")
    g.ring(21, 1, "R")
    g.stair_ring(22, 1, "roof")
    g.ring(22, 2, "R")
    g.ring(23, 2, "R")
    g.ring(24, 2, "R")
    g.stair_ring(25, 2, "roof")
    g.ring(25, 3, "R")
    g.fill(3, 26, 3, 5, 27, 5, "R")
    g.stair_ring(28, 3, "roof")
    g.set(4, 28, 4, "R")
    g.set(4, 29, 4, "R")
    g.set(4, 30, 4, "$")
    g.set(4, 31, 4, "!")
    return g.rows()
