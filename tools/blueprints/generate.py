"""Génère les schémas de bâtiments du bâtisseur (data/minecities/blueprint/*.json).

Usage : python tools/blueprints/generate.py

Un schéma est un empilement de couches (de bas en haut), chacune une liste de rangées du nord au
sud, chaque caractère un bloc d'ouest en est ; la clé dit quel bloc est chaque caractère. Les blocs
s'écrivent avec des jetons de style ({wall}, {roof}, {door}…) que le style choisi à la commande
remplace (plaines, taïga, désert, savane : voir BuildStyle.java). « . » laisse le bloc tel quel,
« espace » exige de l'air.

La porte est au nord, précédée d'un perron (une marche d'escalier en z = 0, car la fondation
surélève le plancher d'un bloc) ; la plaque est accrochée dehors, sur la façade à côté de la porte
(les plans la dessinent dedans, contre le mur nord : blueprint() la sort), et déclare le bâtiment
une fois fini. Modifier ce script puis le relancer plutôt que retoucher les JSON.
"""
import importlib
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from sig import Building  # noqa: E402
import monuments  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "src/main/resources/data/minecities/blueprint"

KEY = {
    " ": "minecraft:air",
    "F": "{foundation}",
    "f": "{floor}",
    "W": "{wall}",
    "P": "{frame}[axis=y]",
    "R": "{roof}",
    "S": "{roof_slab}[type=bottom]",
    "G": "{window}",
    "D": "{door}[facing=north,half=lower,hinge=left]",
    "d": "{door}[facing=north,half=upper,hinge=left]",
    "b": "{bed}[facing=south,part=foot]",
    "B": "{bed}[facing=south,part=head]",
    "C": "minecraft:chest[facing=south]",
    "t": "minecraft:torch",
    "L": "minecities:house_plaque[facing=south]",
    # La plaque dehors, sur la façade à côté de la porte (regardant le perron) : voir hang_outside.
    "£": "minecities:house_plaque[facing=north]",
    "k": "minecraft:composter",
    "s": "minecraft:smoker[facing=north]",
    "l": "{stripped_log}[axis=y]",
    "h": "minecraft:hay_block[axis=y]",
    "r": "minecraft:barrel[facing=up]",
    "c": "minecraft:crafter",
    "T": "minecraft:farmland",
    "~": "minecraft:water",
    "E": "{fence}",
    "g": "{fence_gate}[facing=north]",
    "O": "{foundation}",
    "Q": "{fine_foundation}",
    "^": "{steps}[facing=south,half=bottom,shape=straight]",
    "m": "minecraft:grindstone[face=floor,facing=north]",
    "a": "minecraft:fletching_table",
    # La meule de Create : le poste de l'ingénieur mécanique (atelier présent seulement avec Create).
    "Ж": "create:millstone",
    # La table d'alchimiste et l'établi d'automail de fmab : les postes de l'alchimiste et du mécanicien
    # d'automail (ateliers présents seulement avec fmab).
    "Ѧ": "fmab:alchemist_table[facing=north]",
    "Ѫ": "fmab:automail_bench[facing=north]",
    "i": "minecraft:smithing_table",
    "n": "minecraft:anvil[facing=east]",
    "e": "minecraft:brewing_stand",
    "u": "minecraft:cauldron",
    "4": "minecities:taverner_station[facing=north]",
    "¤": "minecities:courier_station[facing=north]",
    "¥": "minecities:archer_station[facing=north]",
    "p": "minecraft:lectern[facing=north]",
    # Les matériaux des quatre niveaux (brief 11).
    "_": "minecraft:coarse_dirt",
    # La maçonnerie du niveau 3 (soubassement, chaînes d'angle, cheminée) suit le style (v1.15).
    "K": "{brick}",
    "Z": "{masonry}",
    "I": "minecraft:iron_bars",
    "J": "minecraft:lantern[hanging=true]",
    "X": "minecraft:polished_andesite",
    "V": "minecraft:quartz_pillar[axis=y]",
    "H": "minecraft:white_stained_glass_pane",
    "$": "minecraft:gold_block",
    # Le toit de la demeure : cuivre, ardoise ou cuivre patiné selon le style (v1.15).
    "{": "{fine_roof_stairs}[facing=east,half=bottom,shape=straight]",
    "}": "{fine_roof_stairs}[facing=west,half=bottom,shape=straight]",
    "Y": "{fine_roof}",
    "°": "minecraft:waxed_cut_copper",
    "o": "minecraft:furnace[facing=north]",
    "%": "minecraft:blast_furnace[facing=north]",
    "&": "minecities:mine_winch[facing=north]",
    "j": "minecities:jeweler_bench[facing=north]",
    "q": "minecraft:stonecutter[facing=north]",
    "v": "minecities:glass_kiln[facing=north]",
    "z": "minecraft:loom[facing=north]",
    "w": "minecraft:beehive[facing=north,honey_level=0]",
    "x": "minecraft:chiseled_bookshelf[facing=north]",
    "#": "minecraft:bookshelf",
    "N": "minecities:tanning_rack[facing=north]",
    "!": "minecities:carpenter_bench[facing=north]",
    "?": "minecities:warehouse_ledger[facing=south]",
    # Le décor (v1.2) : volets, cheminée, tapis, pot de fleurs.
    "(": "{trapdoor}[facing=west,half=top,open=true]",
    ")": "{trapdoor}[facing=east,half=top,open=true]",
    "=": "{trapdoor}[facing=south,half=top,open=true]",
    "*": "minecraft:campfire[lit=true,signal_fire=false,facing=north]",
    "-": "{carpet}",
    "+": "minecraft:potted_poppy",
    "≡": "minecraft:ladder[facing=north]",
    "ŧ": "minecraft:wall_torch[facing=north]",
    "⌗": "{trapdoor}[facing=north,half=top,open=false]",
    "|": "{frame}[axis=x]",
    # Le mobilier (v1.3) : rien qui soit un poste de travail, pour ne pas créer d'emploi par mégarde.
    "A": "minecraft:crafting_table",
    # Un billot, en bûche non écorcée : une bûche écorcée posée seule est le poste du bûcheron (le
    # colombage du style neige en est une).
    "¦": "minecraft:oak_log[axis=y]",
    "1": "minecraft:candle[candles=3,lit=true]",
    "2": "minecraft:decorated_pot",
    "3": "minecraft:cauldron",
    "5": "minecraft:cake",
    "6": "minecraft:pumpkin",
    "7": "minecraft:melon",
    "8": "minecraft:rail",
    "@": "minecraft:potted_oak_sapling",
    ";": "minecraft:smooth_stone_slab[type=top]",
    ":": "{roof_slab}[type=top]",
    "9": "minecraft:white_wool",
    "y": "minecraft:barrel[facing=north]",
    "<": "{roof_stairs}[facing=east,half=bottom,shape=straight]",
    ">": "{roof_stairs}[facing=west,half=bottom,shape=straight]",
    # Les monuments (MC-11) : pierre taillée, quartz, or, une cloche.
    "M": "minecraft:chiseled_quartz_block",
    "U": "minecraft:smooth_quartz",
    ",": "minecraft:chiseled_stone_bricks",
    "'": "minecraft:sea_lantern",
    "[": "minecraft:bell[attachment=ceiling,facing=north]",
    "]": "minecraft:lantern[hanging=false]",
    "0": "minecraft:stone_bricks",
    # Les appuis de fenêtre (v1.15) : une trappe fermée sous chaque fenêtre des côtés et du fond.
    "§": "{trapdoor}[facing=north,half=top,open=false]",
}


def grid(w, d, fill=" "):
    return [[fill] * w for _ in range(d)]


def shell(w, d, door_x, beds=(), extras=None, fine=False):
    """
    Une pièce close de w x d (murs compris), trois blocs sous plafond, porte au nord. Simple, elle a
    un toit plat en gradins ; améliorée ({@code fine}), une fondation plus noble et un toit à deux
    pans en escaliers.
    """
    extras = extras or {}
    layers = []
    base = "Q" if fine else "F"
    # Le sol : fondation sur le pourtour, plancher dedans.
    floor = grid(w, d, "f")
    for x in range(w):
        floor[0][x] = floor[d - 1][x] = base
    for z in range(d):
        floor[z][0] = floor[z][w - 1] = base
    layers.append(floor)
    for y in (1, 2, 3):
        layer = grid(w, d, " ")
        for x in range(w):
            layer[0][x] = layer[d - 1][x] = "W"
        for z in range(d):
            layer[z][0] = layer[z][w - 1] = "W"
        for x, z in ((0, 0), (w - 1, 0), (0, d - 1), (w - 1, d - 1)):
            layer[z][x] = "P"
        if y == 1:
            layer[0][door_x] = "D"
        elif y == 2:
            layer[0][door_x] = "d"
            # Des fenêtres au milieu de chaque mur latéral et au fond.
            layer[d // 2][0] = layer[d // 2][w - 1] = "G"
            layer[d - 1][w // 2] = "G"
            if w >= 9:
                layer[d - 1][w // 4] = layer[d - 1][3 * w // 4] = "G"
            layer[1][door_x - 1] = "L"
        layers.append(layer)
    for (x, z) in beds:
        layers[1][z][x] = "b"
        layers[1][z + 1][x] = "B"
    for (x, y, z), ch in extras.items():
        layers[y][z][x] = ch
    # Le plafond, plein ; puis le toit.
    layers.append(grid(w, d, "R"))
    if not fine:
        # Un gradin de demi-dalles.
        top = grid(w, d, ".")
        for z in range(1, d - 1):
            for x in range(1, w - 1):
                top[z][x] = "S"
        layers.append(top)
        return layers
    # Deux pans d'escaliers qui montent vers un faîte nord-sud, pignons maçonnés au nord et au sud.
    k = 0
    while k <= w - 1 - k:
        layer = grid(w, d, " ")
        left, right = k, w - 1 - k
        for z in range(d):
            if left == right:
                layer[z][left] = "R"
            else:
                layer[z][left] = "<"
                layer[z][right] = ">"
        for x in range(left + 1, right):
            layer[0][x] = layer[d - 1][x] = "W"
        layers.append(layer)
        k += 1
    return layers


def extend(layers, w, d, ext_w, columns):
    """Ajoute à l'est une parcelle de ext_w de large : columns(y, x, z) donne le caractère."""
    out = []
    for y, layer in enumerate(layers):
        rows = []
        for z in range(d):
            row = "".join(layer[z]) + "".join(columns(y, x, z) for x in range(ext_w))
            rows.append(row)
        out.append(rows)
    return out


def rows(layers):
    return [["".join(r) for r in layer] for layer in layers]


ROOF_STAIRS = set("<>{}")


def porch(layers, door_x=3, overhang=False):
    """
    Un perron au nord : une marche d'escalier devant la porte, pour monter sur la fondation. Avec
    overhang (les bâtiments à niveaux, v1.15), le toit déborde aussi sur le perron : les pans
    d'escaliers et le faîte se prolongent d'un bloc, et la porte a son auvent et sa lanterne.
    """
    out = []
    for y, layer in enumerate(layers):
        width = len(layer[0])
        row = ["."] * width
        if y == 0:
            row[door_x] = "^"
        elif y == 1:
            row[door_x] = " "
        elif overhang and y >= 4:
            for x, ch in enumerate(layer[0]):
                if ch in ROOF_STAIRS or ch == "S" or (y >= 5 and ch in "RY"):
                    row[x] = ch
        out.append(row)
    if overhang:
        if out[4][door_x] != "S":
            # L'auvent : trois demi-dalles hautes au ras du plafond, au-dessus de la porte.
            for x in (door_x - 1, door_x, door_x + 1):
                out[4][x] = ":"
        # Une lanterne pendue sous l'auvent (ou sous le débord du toit plat), à droite de la porte.
        out[3][door_x + 1] = "J"
    return [["".join(row)] + list(layer) for row, layer in zip(out, layers)]


# Ce qui porte une plaque : des blocs pleins (murs, poteaux, maçonnerie), pas une vitre ni des barreaux.
STURDY = set("WPKZQFOXV0,MUYR|°")


def hang_outside(name, layers, door_x):
    """
    Sort la plaque sur la façade, à côté de la porte, comme le nom sur une maison : la case de la plaque
    dans la pièce redevient de l'air, et la plaque pend au mur de façade, du côté du perron, à sa
    hauteur, à gauche de la porte (à droite si le mur n'y peut pas la porter). Le relevé traverse le
    mur pour trouver la pièce ; le bâtisseur la pose après les murs (BuildPlan.stage).
    """
    spots = [(x, y, z) for y, layer in enumerate(layers) for z, row in enumerate(layer)
             for x, ch in enumerate(row) if ch == "L"]
    if not spots:
        return layers
    assert len(spots) == 1, f"{name} : plusieurs plaques {spots}"
    px, py, pz = spots[0]
    out = [[list(row) for row in layer] for layer in layers]
    out[py][pz][px] = " "
    for x in (door_x - 1, door_x + 1):
        if out[py][0][x] == "." and out[py][1][x] in STURDY:
            out[py][0][x] = "£"
            return [["".join(row) for row in layer] for layer in out]
    raise ValueError(f"{name} : pas de mur plein à côté de la porte pour la plaque")


def blueprint(name, kind, layers, upgrade=None, door_x=3, tier=None, overhang=False, key=None, requires=None):
    layers = hang_outside(name, porch(layers, door_x, overhang), door_x)
    used = {ch for layer in layers for row in layer for ch in row}
    full = {**KEY, **(key or {})}
    unknown = sorted(ch for ch in used if ch != "." and ch not in full)
    if unknown:
        raise ValueError(f"{name} : caractères sans bloc {unknown}")
    data = {
        "kind": kind,
        "layers": layers,
        "key": {ch: full[ch] for ch in sorted(used) if ch != "."},
    }
    if upgrade:
        data["upgrade"] = upgrade
    if tier:
        # Le palier où la ville peut le commander (village par défaut).
        data["tier"] = tier
    if requires:
        # Le mod sans lequel le schéma n'existe pas (Create pour l'atelier de l'ingénieur).
        data["requires"] = requires
    return name, data


def monument(name, layers):
    """
    Un monument (MC-11) : pas de perron ni de plaque, ouvert dès la ville (il en faut un pour la grande
    ville). Ses blocs ont leur propre clé (monuments.KEY).
    """
    used = {ch for layer in layers for row in layer for ch in row}
    unknown = sorted(ch for ch in used if ch != "." and ch not in monuments.KEY)
    if unknown:
        raise ValueError(f"{name} : caractères sans bloc {unknown}")
    data = {
        "kind": "monument",
        "layers": layers,
        "key": {ch: monuments.KEY[ch] for ch in sorted(used) if ch != "."},
        "tier": "town",
    }
    return name, data


def tower():
    """
    La tour de garde : 5 x 5, en pierre taillée. En bas, une salle (la table d'archerie, un coffre pour
    les flèches) ; un fût plein ; en haut, une plateforme crénelée où l'archer prend son poste. Une
    échelle, contre le mur du fond entre le coffre et la table, traverse le plafond et la plateforme :
    le joueur aussi monte au créneau.
    """
    w = d = 5
    layers = []
    floor = grid(w, d, "Q")
    for z in range(1, d - 1):
        for x in range(1, w - 1):
            floor[z][x] = "f"
    layers.append(floor)
    for y in (1, 2, 3):
        layer = grid(w, d, " ")
        for x in range(w):
            layer[0][x] = layer[d - 1][x] = "Q"
        for z in range(d):
            layer[z][0] = layer[z][w - 1] = "Q"
        if y == 1:
            layer[0][2] = "D"
            layer[3][3] = "a"
            layer[3][1] = "C"
        elif y == 2:
            layer[0][2] = "d"
            layer[1][1] = "L"
            layer[2][0] = layer[2][w - 1] = "G"
        layers.append(layer)
    layers.append(grid(w, d, "Q"))  # le plafond de la salle
    for _ in range(4):  # le fût
        layer = grid(w, d, " ")
        for x in range(w):
            layer[0][x] = layer[d - 1][x] = "Q"
        for z in range(d):
            layer[z][0] = layer[z][w - 1] = "Q"
        layers.append(layer)
    layers.append(grid(w, d, "Q"))  # la plateforme
    crenels = grid(w, d, " ")
    for x, z in ((0, 0), (2, 0), (4, 0), (0, 2), (4, 2), (0, 4), (2, 4), (4, 4)):
        crenels[z][x] = "Q"
    layers.append(crenels)
    layers.append(grid(w, d, " "))  # de l'air pour l'archer debout
    for layer in layers[1:-3]:  # de la salle jusque sous la plateforme, à travers le plafond
        layer[d - 2][2] = "≡"
    # Dans la plateforme, une trappe : fermée, la tour reste close ; ouverte, elle prolonge l'échelle.
    layers[-3][d - 2][2] = "⌗"
    return layers


# Les quatre niveaux (brief 11) : ce qui change d'un niveau à l'autre.
LEVELS = {
    # Cabane : rondins bruts, terre battue, fenêtres à barreaux de bois, toit plat de dalles.
    1: dict(base="P", floor="_", wall="P", corner="P", low="P", window="E", ceiling="S", light="t",
            roof=None, tier=None),
    # Maison : planches, fondation de pierre, vitres, toit à deux pans.
    2: dict(base="F", floor="f", wall="W", corner="P", low="W", window="G", ceiling="R", light="t",
            roof=("<", ">", "R"), tier=None),
    # Bâtisse : pierre taillée, soubassement de briques, barreaux de fer, lanternes.
    3: dict(base="Q", floor="f", wall="W", corner="Z", low="K", window="I", ceiling="R", light="J",
            roof=("<", ">", "R"), tier="town"),
    # Demeure : pierre polie, colonnes de quartz, vitraux, toit de cuivre, or au fronton.
    4: dict(base="X", floor="f", wall="W", corner="V", low="W", window="H", ceiling="R", light="J",
            roof=("{", "}", "Y"), tier="city"),
}


def levelled(level, w, d, door_x=3, beds=(), extras=None):
    """
    Un bâtiment de niveau 1 à 4 : une pièce de w x d (murs compris), trois blocs sous plafond, porte au
    nord, dans les matériaux de son niveau.
    """
    m = LEVELS[level]
    extras = extras or {}
    layers = []
    floor = grid(w, d, m["floor"])
    for x in range(w):
        floor[0][x] = floor[d - 1][x] = m["base"]
    for z in range(d):
        floor[z][0] = floor[z][w - 1] = m["base"]
    layers.append(floor)
    for y in (1, 2, 3):
        layer = grid(w, d, " ")
        material = m["low"] if y == 1 else m["wall"]
        for x in range(w):
            layer[0][x] = layer[d - 1][x] = material
        for z in range(d):
            layer[z][0] = layer[z][w - 1] = material
        for x, z in ((0, 0), (w - 1, 0), (0, d - 1), (w - 1, d - 1)):
            layer[z][x] = m["corner"]
        # Des poteaux dans les longs murs (v1.15), entre les fenêtres du fond, loin de la porte : ils
        # rythment la façade comme une charpente (rondins, puis chaînes de pierre, puis quartz).
        if level >= 2:
            for x in range(3, w - 2, 3):
                layer[d - 1][x] = m["corner"]
                if abs(x - door_x) > 1:
                    layer[0][x] = m["corner"]
        if y == 1:
            layer[0][door_x] = "D"
        elif y == 2:
            layer[0][door_x] = "d"
            layer[d // 2][0] = layer[d // 2][w - 1] = m["window"]
            for x in range(2, w - 2, 3):
                layer[d - 1][x] = m["window"]
            layer[1][door_x - 1] = "L"
        layers.append(layer)
    for (x, z) in beds:
        layers[1][z][x] = "b"
        layers[1][z + 1][x] = "B"
    # La lumière : une torche au sol, ou des lanternes pendues au plafond.
    lights = [(1, 1), (w - 2, d - 2)] if w > 8 else [(1, 1)]
    for x, z in lights:
        y = 3 if m["light"] == "J" else 1
        if layers[y][z][x] == " " and (y == 3 or layers[1][z][x] == " "):
            layers[y][z][x] = m["light"]
    # Chaque lit bien éclairé (le bonheur compte une maison sombre sous 6 de lumière, au lit), la lumière
    # d'un lit voisin comprise : au-dessus de celui qui en manquerait, une torche au mur du fond (pas de
    # fer pour les premiers niveaux), sinon une lanterne pendue au plafond.
    for (x, z) in beds:
        head = (x, 1, z + 1)
        lit = [(lx, ly, lz, 15 if ch == "J" else 14) for ly in (1, 2, 3)
               for lz, row in enumerate(layers[ly]) for lx, ch in enumerate(row) if ch in "Jtŧ"]
        if max([e - sum(abs(a - b) for a, b in zip(head, (lx, ly, lz))) for lx, ly, lz, e in lit] + [0]) >= 8:
            continue
        walls = [tx for tx in (x, x - 1, x + 1) if z + 2 == d - 1 and 0 < tx < w - 1
                 and layers[2][d - 1][tx] in (m["wall"], m["corner"]) and layers[2][z + 1][tx] == " "]
        if m["light"] == "t" and walls:
            layers[2][z + 1][walls[0]] = "ŧ"
        elif layers[3][z + 1][x] == " ":
            layers[3][z + 1][x] = "J"
    for (x, y, z), ch in extras.items():
        layers[y][z][x] = ch
    ceiling = grid(w, d, m["ceiling"])
    if level == 4:
        ceiling[0][door_x] = "$"
    layers.append(ceiling)
    if m["roof"] is None:
        return layers
    # Deux pans d'escaliers vers un faîte nord-sud, pignons dans la matière des murs.
    east, west, ridge = m["roof"]
    k = 0
    while k <= w - 1 - k:
        layer = grid(w, d, " ")
        left, right = k, w - 1 - k
        for z in range(d):
            if left == right:
                layer[z][left] = ridge
            else:
                layer[z][left] = east
                layer[z][right] = west
        for x in range(left + 1, right):
            layer[0][x] = layer[d - 1][x] = m["wall"]
        layers.append(layer)
        k += 1
    return layers


def decorate(level, layers, w, d, house):
    """
    Habille un bâtiment de w x d (brief v1.2) : un débord de toit tout autour (plus de volets ni
    d'appuis en trappes devant les fenêtres depuis la v1.29), une cheminée contre le mur ouest (et son feu de camp allumé), un pot de fleurs sur le
    coffre ; dans les maisons, un tapis de l'entrée au fond et, dès le niveau 3, une bibliothèque.
    Le bâtiment gagne une colonne de chaque côté et une rangée au fond (x + 1 dans le résultat).
    """
    m = LEVELS[level]
    out = []
    for layer in layers:
        rows = [["."] + list(row) + ["."] for row in layer]
        rows.append(["."] * (w + 2))
        out.append(rows)
    width = w + 2
    # L'intérieur : un pot de fleurs sur le coffre, un tapis, une bibliothèque.
    if out[2][1][w - 1] == " ":
        out[2][1][w - 1] = "+"
    if house and level >= 2:
        for z in range(1, d - 1):
            if out[1][z][4] == " ":
                out[1][z][4] = "-"
    if house and level >= 3 and out[1][1][2] == " ":
        out[1][1][2] = "#"
    # Des fenêtres sur la façade, de part et d'autre de la porte (dès le niveau 2).
    if level >= 2:
        for x in (2, width - 3):
            if out[2][0][x] in ("W", "K"):
                out[2][0][x] = m["window"]
    # Les pignons : une poutre de rondin à leur pied, une lucarne au milieu.
    if m["roof"] is not None:
        for z in (0, d - 1):
            for x in range(width):
                if out[5][z][x] == "W":
                    out[5][z][x] = "|"
            if len(out) > 7 and out[7][z][width // 2] == "W":
                out[7][z][width // 2] = "G"
    # Le débord du toit : des marches (ou des dalles) au ras du plafond, tout autour.
    if m["roof"] is None:
        for z in range(d + 1):
            out[4][z][0] = out[4][z][width - 1] = "S"
        for x in range(width):
            out[4][d][x] = "S"
    else:
        east, west, _ = m["roof"]
        for z in range(d + 1):
            out[4][z][0] = east
            out[4][z][width - 1] = west
        # Le toit déborde aussi au fond : les pans et le faîte se prolongent d'un bloc (v1.15).
        for y in range(5, len(out)):
            for x in range(width):
                if out[y][d - 1][x] in ROOF_STAIRS or out[y][d - 1][x] in "RY":
                    out[y][d][x] = out[y][d - 1][x]
    # La cheminée, contre le mur ouest, jusqu'au-dessus du toit, et son feu.
    chimney = {1: "O", 2: "O", 3: "K", 4: "K"}[level]
    for y in range(len(out)):
        out[y][d - 2][0] = chimney
    top = [["."] * width for _ in range(d + 1)]
    top[d - 2][0] = "*"
    out.append(top)
    return out


# La taille de chaque niveau : une maison gagne deux lits, un atelier un poste.
HOUSE_SIZES = {1: (7, 7), 2: (9, 7), 3: (11, 7), 4: (11, 9)}
WORKSHOP_SIZES = {1: (7, 7), 2: (9, 7), 3: (11, 7), 4: (13, 7)}


def house_level(level):
    w, d = HOUSE_SIZES[level]
    # Deux lits de plus à chaque niveau : 2, 4, 6 (une rangée), puis 8 (deux rangées).
    beds = {1: [(1, 4), (5, 4)],
            2: [(1, 4), (3, 4), (5, 4), (7, 4)],
            3: [(1, 4), (2, 4), (4, 4), (5, 4), (7, 4), (8, 4)],
            4: [(x, 3) for x in (1, 3, 7, 9)] + [(x, 6) for x in (1, 3, 7, 9)]}[level]
    return decorate(level, levelled(level, w, d, beds=beds, extras={(w - 2, 1, 1): "C"}), w, d, True)


def workshop_level(level, station, beds=(), more=None):
    """Un atelier : un poste par niveau, le long du mur du fond ; un coffre près de la porte."""
    w, d = WORKSHOP_SIZES[level]
    extras = {(w - 2, 1, 1): "C"}
    for i in range(level):
        extras[(5 + 2 * i, 1, d - 2)] = station
    extras.update(more or {})
    return decorate(level, levelled(level, w, d, beds=beds, extras=extras), w, d, False)


# Le mobilier de chaque bâtiment, dans l'ordre où on le pose le long des murs ; « T » est une table
# (un piquet de barrière et une bougie dessus). Plus le niveau est haut, plus il y a de meubles.
FURNITURE = {
    "house": ["A", "T", "2", "@", "C", ":", "T", "@"],
    "kitchen": [";", ";", "3", "T", "5", "2", ";", "@"],
    "bakery": [";", "5", "2", ";", "6", "T", "5", "@"],
    "sawmill": ["¦", "¦", "2", "A", "@", "¦", "T", "2"],
    "builder_hut": ["A", "n", "2", "T", "¦", "@", "2", "A"],
    "smithy": ["n", "3", "I", "2", "T", "n", "I", "2"],
    "infirmary": ["3", "@", "T", "9", "@", "2", "T", "9"],
    "inventor_workshop": ["n", "A", "2", "T", "6", "@", "n", "2"],
    "farm": ["6", "7", "@", "2", "6", "T", "7", "@"],
    "barn": ["2", "6", "@", "T", "2", "7", "@", "2"],
    "fishery": ["2", "@", "T", "2", "3", "@", "2", "T"],
    "market": ["2", "6", "7", "T", "2", "C", "@", "2"],
    "barracks": ["I", "2", "n", "T", "I", "@", "2", "A"],
    "mine": ["8", "2", "n", "8", "T", "2", "8", "@"],
    "jeweler_workshop": ["T", "2", "@", "A", "T", "2", "@", "C"],
    "masonry": ["2", "Z", "Z", "T", "A", "2", "Z", "@"],
    "glassworks": ["2", "3", "T", "@", "2", "A", "T", "2"],
    "weavery": ["9", "9", "2", "T", "@", "9", "2", "A"],
    "apiary": ["@", "@", "2", "T", "@", "2", "6", "@"],
    "tannery": ["3", "2", "T", "@", "3", "2", "A", "@"],
    "library": ["#", "T", "#", "@", "#", "T", "#", "2"],
    "carpentry": ["¦", "¦", "2", "A", "T", "@", "¦", "2"],
    "tavern": ["y", "T", "2", "T", "y", "2", "T", "@"],
    "courier_post": ["C", "2", "T", "@", "C", "2", "T", "@"],
    "archery": ["I", "2", "T", "A", "I", "@", "2", "T"],
    "engineering": ["n", "2", "T", "@", "A", "2", "n", "@"],
    "alchemy": ["#", "2", "T", "@", "u", "2", "#", "@"],
    "automail": ["n", "2", "T", "@", "A", "2", "n", "@"],
    "warehouse": ["2", "T", "2", "@", "2", "T", "2", "@"],
}
# Combien de meubles à chaque niveau.
FURNISHED = {1: 2, 2: 3, 3: 5, 4: 8}


def furnish(level, out, family):
    """
    Meuble un bâtiment déjà habillé (décalé d'une colonne : murs en x = 1 et x = w, porte en x = 4) :
    le long des murs ouest et est puis du fond, sur les cases libres, en laissant l'allée centrale, le
    devant de la porte, les lits et les postes de travail dégagés.
    """
    props = FURNITURE.get(family, [])[:FURNISHED[level]]
    if not props:
        return out
    floor = out[1]
    depth = len(floor) - 1
    width = len(floor[0])
    w = width - 2

    def free(x, z):
        if not (2 <= x <= w - 1 and 1 <= z <= depth - 2) or floor[z][x] != " ":
            return False
        if x == 4 or z == 1 and abs(x - 4) <= 1:
            return False
        # Ne pas boucher l'accès d'un lit ni d'un poste (la case devant eux).
        for dz in (-1, 1):
            if 0 <= z + dz < depth and floor[z + dz][x] not in (" ", "-") and floor[z + dz][x] in "bBskloe%im&jqvzwxNphra":
                return False
        return True

    cells = [(2, z) for z in range(2, depth - 1)] + [(w - 1, z) for z in range(2, depth - 1)] \
        + [(x, depth - 2) for x in range(3, w - 1)]
    placed = 0
    for x, z in cells:
        if placed >= len(props):
            break
        if not free(x, z):
            continue
        prop = props[placed]
        if prop == "T":
            floor[z][x] = "E"
            if out[2][z][x] == " ":
                out[2][z][x] = "1"
        else:
            floor[z][x] = prop
        placed += 1
    return out


def fishery_level(level):
    """
    La pêcherie : ses tonneaux le long du mur est, du côté du bassin. Un tonneau n'est le poste du
    pêcheur qu'à six blocs de l'eau au plus : alignés au fond, seul le plus à l'est l'était.
    """
    w, d = WORKSHOP_SIZES[level]
    extras = {(w - 2, 1, 1): "C"}
    for z in range(2, 2 + level):
        extras[(w - 2, 1, z)] = "r"
    return decorate(level, levelled(level, w, d, extras=extras), w, d, False)


def warehouse_level(level):
    """
    L'entrepôt (brief 12) : son registre près de la porte, et des rangées de coffres le long des murs,
    quatre de plus à chaque niveau.
    """
    w, d = WORKSHOP_SIZES[level]
    extras = {(w - 2, 1, 1): "?"}
    spots = [(1, z) for z in range(2, d - 1)] + [(w - 2, z) for z in range(2, d - 1)] \
        + [(x, d - 2) for x in range(2, w - 2)]
    for x, z in spots[:4 * level]:
        extras[(x, 1, z)] = "C"
    return decorate(level, levelled(level, w, d, extras=extras), w, d, False)


SIGNATURES = Path(__file__).resolve().parent / "signatures"
# --only <famille> : ne charge que la signature de cette famille, vérifie, et n'écrit rien.
ONLY = None
PREVIEW = None
# Ce qu'une signature ne doit ni ôter ni déplacer dans la pièce : plaque, coffres, lits, postes.
VITAL = set("LCbB?skl hrcmaineu4¤¥pojqvzwxN!&%ЖѦѪ".replace(" ", ""))


def signature(name):
    """Le module signatures/<name>.py (KEY, apply), ou None."""
    if not (SIGNATURES / f"{name}.py").exists():
        return None
    if ONLY is not None and name != ONLY:
        return None
    module = importlib.import_module(f"signatures.{name}")
    clash = sorted(set(getattr(module, "KEY", {})) & (set(KEY) | {".", " "}))
    if clash:
        raise ValueError(f"signatures/{name}.py : caractères déjà pris dans generate.KEY {clash}")
    return module


def check(name, layers, before, w, d):
    """Ce qu'une signature ne doit pas casser : la grille, la porte, la plaque, les postes, le coffre."""
    width, depth = len(layers[0][0]), len(layers[0])
    for y, layer in enumerate(layers):
        assert len(layer) == depth and all(len(row) == width for row in layer), \
            f"{name} : couche {y} pas rectangulaire"
    assert layers[1][0][4] == "D" and layers[2][0][4] == "d", f"{name} : la porte a bougé (x = 4, z = 0)"
    for (x, y, z), ch in before.items():
        assert layers[y][z][x] == ch, f"{name} : {ch!r} en {(x, y, z)} a disparu (plaque, poste, coffre, lit)"
    assert width >= w + 2 and depth >= d + 1, f"{name} : la grille a rétréci"


def series(prints, name, make, outside=None, ext_width=8, min_tier=None, requires=None):
    """Les quatre niveaux d'un bâtiment : nom_1 … nom_4, chacun s'améliore en le suivant."""
    sign = signature(name)
    for level in range(1, 5):
        layers = furnish(level, make(level), name)
        if sign is not None:
            # La signature du bâtiment (v1.16) : voir sig.py.
            w0, d0 = len(layers[0][0]) - 2, len(layers[0]) - 1
            before = {(x, y, z): ch for y in range(1, 4) for z, row in enumerate(layers[y])
                      for x, ch in enumerate(row) if ch in VITAL and 1 <= x <= w0 and z < d0}
            building = Building(name, level, layers, w0, d0, LEVELS[level])
            sign.apply(building)
            layers = building.layers
            check(f"{name}_{level}", layers, before, w0, d0)
        w = len(layers[0][0])
        d = len(layers[0])
        body = extend(layers, w, d, ext_width, outside(w)) if outside else rows(layers)
        tier = LEVELS[level]["tier"]
        if min_tier == "town" and tier is None:
            tier = "town"
        upgrade = f"minecities:{name}_{level + 1}" if level < 4 else None
        # La porte est en x = 4 : le décor a ajouté une colonne à l'ouest.
        prints.append(blueprint(f"{name}_{level}", "house" if name == "house" else "workshop", body,
                                upgrade=upgrade, tier=tier, door_x=4, overhang=True,
                                key=getattr(sign, "KEY", None), requires=requires))


def workshop(extras, fine=False):
    """Un atelier : 7 x 7, ou 9 x 7 amélioré (deux postes, deux travailleurs)."""
    if fine:
        return shell(9, 7, 3, extras={(7, 1, 1): "C", (1, 1, 5): "t", **extras}, fine=True)
    return shell(7, 7, 3, extras={(5, 1, 1): "C", (1, 1, 5): "t", **extras})


def field(width):
    """Un champ labouré de 7 x 7 à l'est de l'atelier, irrigué au centre."""
    return lambda y, x, z: (("~" if (x, z) == (4, 3) else "." if x == 0 else "T") if y == 0
                            else " " if y == 1 and x > 0 else ".")


def pen(y, x, z):
    """Un enclos de 7 x 7 à l'est, portillon au nord, au niveau du sol (la couche 0)."""
    if y != 0 or x == 0:
        return "."
    edge = x in (1, 7) or z in (0, 6)
    if not edge:
        return " "
    return "g" if (x, z) == (4, 0) else "E"


def pond(y, x, z):
    """Un bassin de 3 x 5 à l'est, cerclé de pierre."""
    if y != 0:
        return "." if y > 1 else " "
    if x == 0:
        return "."
    return "~" if 2 <= x <= 4 and 1 <= z <= 5 else "O" if 1 <= x <= 5 else "."


def main():
    prints = []
    # Les quatre niveaux de chaque bâtiment (brief 11).
    series(prints, "house", house_level)
    stations = {"kitchen": "s", "sawmill": "l", "builder_hut": "c", "bakery": "o", "smithy": "%",
                "infirmary": "e", "inventor_workshop": "i"}
    for name, station in stations.items():
        series(prints, name, lambda level, s=station: workshop_level(level, s))
    series(prints, "farm", lambda level: workshop_level(level, "k"), outside=field)
    series(prints, "barn", lambda level: workshop_level(level, "h"), outside=lambda w: pen)
    series(prints, "fishery", fishery_level, outside=lambda w: pond, ext_width=6)
    series(prints, "market", lambda level: workshop_level(level, "p", more={(1, 1, 4): "y", (2, 1, 4): "y"}),
           min_tier="town")
    series(prints, "barracks", lambda level: workshop_level(level, "m",
                                                            beds=[(x, 2) for x in (1, 3, 5, 7)][:level + 1]))
    # La mine : le treuil, au-dessus du puits que le mineur creuse à l'est du bâtiment.
    series(prints, "mine", lambda level: workshop_level(level, "&"))
    # Les artisans de la v1.0 : joaillerie (dès la ville), taillerie de pierre, verrerie, tissage, rucher.
    series(prints, "jeweler_workshop", lambda level: workshop_level(level, "j"), min_tier="town")
    series(prints, "masonry", lambda level: workshop_level(level, "q"))
    series(prints, "glassworks", lambda level: workshop_level(level, "v"))
    series(prints, "weavery", lambda level: workshop_level(level, "z"))
    series(prints, "apiary", lambda level: workshop_level(level, "w"))
    series(prints, "tannery", lambda level: workshop_level(level, "N"))
    # La logistique (v1.4) : la charpenterie et l'entrepôt.
    series(prints, "carpentry", lambda level: workshop_level(level, "!"))
    series(prints, "tavern", lambda level: workshop_level(level, "4"))
    # Le relais du livreur et le pas de tir de l'archer (MC-63) : leurs métiers ont enfin leurs bâtiments.
    series(prints, "courier_post", lambda level: workshop_level(level, "¤"))
    series(prints, "archery", lambda level: workshop_level(level, "¥"))
    # L'atelier de l'ingénieur mécanique : seulement avec Create (« requires »), dès la ville.
    series(prints, "engineering", lambda level: workshop_level(level, "Ж"), min_tier="town", requires="create")
    # L'atelier d'alchimie et celui d'automail : seulement avec fmab, dès la ville.
    series(prints, "alchemy", lambda level: workshop_level(level, "Ѧ"), min_tier="town", requires="fmab")
    series(prints, "automail", lambda level: workshop_level(level, "Ѫ"), min_tier="town", requires="fmab")
    series(prints, "warehouse", warehouse_level)
    # La bibliothèque (dès la ville) : des bibliothèques ciselées, et des rayonnages le long des murs.
    series(prints, "library", lambda level: workshop_level(level, "x", more={(1, 1, 2): "#", (1, 1, 3): "#",
                                                                               (1, 1, 4): "#"}), min_tier="town")

    # Les anciens schémas (avant la v0.9) restent pour les chantiers en cours ; ils mènent aux nouveaux.
    # Les maisons : petite, grande, puis le manoir (toit à deux pans, fondation de pierre taillée).
    prints.append(blueprint("house_small", "house", rows(shell(7, 7, 3, beds=[(1, 4), (5, 4)],
            extras={(5, 1, 1): "C", (3, 1, 5): "t"})), upgrade="minecities:house_large"))
    prints.append(blueprint("house_large", "house", rows(shell(9, 7, 3, beds=[(1, 4), (3, 4), (5, 4), (7, 4)],
            extras={(7, 1, 1): "C", (1, 1, 1): "t"})), upgrade="minecities:manor"))
    prints.append(blueprint("manor", "house", rows(shell(9, 7, 3, beds=[(1, 4), (3, 4), (5, 4), (7, 4)],
            extras={(7, 1, 1): "C", (1, 1, 1): "t", (4, 1, 5): "t"}, fine=True))))

    # Les ateliers, simples puis agrandis : un toit à deux pans et un second poste de travail.
    simple = {
        "kitchen": ("s", None), "sawmill": ("l", None), "builder_hut": ("c", None),
        "farm": ("k", field), "barn": ("h", lambda w: pen), "fishery": ("r", lambda w: pond),
    }
    for name, (station, outside) in simple.items():
        small = workshop({(5, 1, 5): station})
        large = workshop({(5, 1, 5): station, (7, 1, 5): station}, fine=True)
        if outside is None:
            small_rows, large_rows = rows(small), rows(large)
        else:
            width = 6 if name == "fishery" else 8
            small_rows = extend(small, 7, 7, width, outside(7))
            large_rows = extend(large, 9, 7, width, outside(9))
        prints.append(blueprint(name, "workshop", small_rows, upgrade=f"minecities:{name}_large"))
        prints.append(blueprint(f"{name}_large", "workshop", large_rows))

    # La caserne : des lits pour les gardes, deux meules (deux gardes), un coffre pour les armes.
    prints.append(blueprint("barracks", "workshop", rows(shell(9, 7, 3, beds=[(1, 4), (3, 4)],
            extras={(7, 1, 1): "C", (6, 1, 5): "m", (7, 1, 4): "m", (1, 1, 1): "t"})),
            upgrade="minecities:barracks_large"))
    prints.append(blueprint("barracks_large", "workshop", rows(shell(9, 7, 3, beds=[(1, 4), (3, 4), (5, 4)],
            extras={(7, 1, 1): "C", (7, 1, 3): "m", (7, 1, 4): "m", (7, 1, 5): "m", (1, 1, 1): "t"}, fine=True))))
    prints.append(blueprint("guard_tower", "workshop", rows(tower()), door_x=2))
    # L'atelier de l'inventeur : une table de forge, une enclume, un coffre pour le fer et les citrouilles.
    prints.append(blueprint("inventor_workshop", "workshop", rows(workshop({(5, 1, 5): "i", (5, 1, 3): "n"}))))

    # L'infirmerie du médecin : un alambic et un chaudron ; agrandie, deux alambics (deux médecins).
    prints.append(blueprint("infirmary", "workshop", rows(workshop({(5, 1, 5): "e", (4, 1, 5): "u"})),
            upgrade="minecities:infirmary_large"))
    prints.append(blueprint("infirmary_large", "workshop", rows(workshop({(5, 1, 5): "e", (7, 1, 5): "e",
            (6, 1, 5): "u"}, fine=True))))

    # Le marché, dès la ville : un pupitre (le marchand), des tonneaux et un coffre pour les marchandises.
    prints.append(blueprint("market", "workshop", rows(shell(9, 7, 3, extras={(4, 1, 4): "p", (1, 1, 5): "y",
            (2, 1, 5): "y", (7, 1, 5): "y", (7, 1, 1): "C", (1, 1, 1): "t"})), upgrade="minecities:market_large",
            tier="town"))
    prints.append(blueprint("market_large", "workshop", rows(shell(9, 7, 3, extras={(3, 1, 4): "p", (5, 1, 4): "p",
            (1, 1, 5): "y", (2, 1, 5): "y", (7, 1, 5): "y", (6, 1, 5): "y", (7, 1, 1): "C", (1, 1, 1): "t"},
            fine=True)), tier="town"))

    # Les monuments (MC-11) : un de chaque par ville, à la mégalopole.
    prints.append(monument("statue", monuments.statue()))
    prints.append(monument("fountain", monuments.fountain()))
    prints.append(monument("belfry", monuments.belfry()))

    upgrades = {"house_small": "house_2", "house_large": "house_3", "manor": "house_4",
                "barracks": "barracks_2", "barracks_large": "barracks_3", "infirmary": "infirmary_2",
                "infirmary_large": "infirmary_3", "market": "market_2", "market_large": "market_3",
                "inventor_workshop": "inventor_workshop_2"}
    for name in ("kitchen", "sawmill", "builder_hut", "farm", "barn", "fishery"):
        upgrades[name] = f"{name}_2"
        upgrades[f"{name}_large"] = f"{name}_3"
    kept = []
    names = set()
    for name, data in prints:
        if name in names:
            continue
        names.add(name)
        if name in upgrades:
            data["upgrade"] = "minecities:" + upgrades[name]
            data["legacy"] = True
        kept.append((name, data))
    prints = kept

    for name, data in prints:
        data["layers"] = ground_yards(data["layers"], data["key"])

    if ONLY is not None:
        # Vérification seule (la signature est passée) et l'aperçu demandé : rien n'est écrit.
        for name, data in prints:
            if name.startswith(ONLY + "_") and name[len(ONLY) + 1:].isdigit():
                if PREVIEW == "all" or name == f"{ONLY}_{PREVIEW}":
                    preview(name, data)
        print(f"{ONLY} : signature vérifiée")
        return
    OUT.mkdir(parents=True, exist_ok=True)
    for name, data in prints:
        path = OUT / f"{name}.json"
        path.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
        print(path.relative_to(ROOT))


def ground_yards(layers, key):
    """
    Pose au sol ce qui se dresse dehors. La couche 0 est posée un bloc au-dessus du terrain (la
    fondation surélève le plancher) : une clôture, une meule de foin, un four à briques… qui commence en
    couche 1 au-dessus d'une case laissée telle quelle (« . ») flotterait d'un bloc. Chaque élément
    extérieur d'un seul tenant (ses blocs reliés entre eux, sur des colonnes sans plancher) qui
    commence en couche 1 descend d'un bloc ; ce qui pend du bâtiment (débord de toit, lanternes,
    plaque) commence plus haut et ne bouge pas.
    """
    grid3 = [[list(row) for row in layer] for layer in layers]
    height, depth, width = len(grid3), len(grid3[0]), len(grid3[0][0])

    def solid(y, z, x):
        ch = grid3[y][z][x]
        return ch not in ". " and key.get(ch) != "minecraft:air"

    # Le bâtiment : la tache d'un seul tenant de la couche 0 (fondation, plancher, perron) sous la porte.
    # Tout le reste est dehors, y compris un fond de cuve déjà posé au sol.
    best, seen0, best_door = set(), set(), False
    for z0 in range(depth):
        for x0 in range(width):
            if (z0, x0) in seen0 or grid3[0][z0][x0] == ".":
                continue
            blob, todo = set(), [(z0, x0)]
            while todo:
                z, x = todo.pop()
                if (z, x) in blob or not (0 <= z < depth and 0 <= x < width) or grid3[0][z][x] == ".":
                    continue
                blob.add((z, x))
                todo += [(z + 1, x), (z - 1, x), (z, x + 1), (z, x - 1)]
            seen0 |= blob
            # Celle de la porte d'abord (un enclos peut être plus grand que la maison), sinon la plus grande.
            door = any(y < height and key.get(grid3[y][z][x], "").startswith("{door}")
                       for z, x in blob for y in (1, 2))
            if (door, len(blob)) > (best_door, len(best)):
                best, best_door = blob, door

    def outdoor(z, x):
        return (z, x) not in best

    # Les éléments, tous relevés sur le plan d'origine avant de rien déplacer (un élément descendu ne
    # redescend pas).
    seen, parts, grounded = set(), [], []
    for y0 in range(height):
        for z0 in range(depth):
            for x0 in range(width):
                if (y0, z0, x0) in seen or not outdoor(z0, x0) or not solid(y0, z0, x0):
                    continue
                part, todo = set(), [(y0, z0, x0)]
                while todo:
                    c = todo.pop()
                    if c in part:
                        continue
                    part.add(c)
                    y, z, x = c
                    for dy, dz, dx in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                        n = (y + dy, z + dz, x + dx)
                        if 0 <= n[0] < height and 0 <= n[1] < depth and 0 <= n[2] < width \
                                and outdoor(n[1], n[2]) and solid(*n) and n not in part:
                            todo.append(n)
                seen |= part
                if min(y for y, _, _ in part) == 1:
                    parts.append(part)
                elif min(y for y, _, _ in part) == 0:
                    grounded.append(part)

    def attached(part):
        """Relié au bâtiment au-dessus de la couche 1 (un appentis sous le débord du toit)."""
        for y, z, x in part:
            for dy, dz, dx in ((1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                n = (y + dy, z + dz, x + dx)
                if n[0] >= 2 and n[0] < height and 0 <= n[1] < depth and 0 <= n[2] < width \
                        and not outdoor(n[1], n[2]) and solid(*n):
                    return True
        return False

    # Chaque colonne d'un élément libre descend d'un bloc, de la couche 1 à son plus haut bloc, l'air
    # exigé compris (la bouche d'un four) ; la case libérée en haut devient de l'air exigé : la
    # réparation d'un bâtiment déjà bâti y retire le bloc qui flottait. Un élément accroché au bâtiment
    # reste où il est : ses poteaux sont prolongés jusqu'au sol.
    out = [[list(row) for row in layer] for layer in grid3]
    for part in parts:
        if attached(part):
            for y, z, x in part:
                if y == 1:
                    out[0][z][x] = grid3[1][z][x]
            continue
        tops = {}
        for y, z, x in part:
            tops[(z, x)] = max(tops.get((z, x), 0), y)
        for (z, x), top in tops.items():
            for y in range(1, top + 1):
                out[y - 1][z][x] = grid3[y][z][x]
            out[top][z][x] = " "
    # Un élément déjà posé au sol par endroits (un jardin sur son herbe, une cuve sur son fond) : ce qui
    # en dépasse en couche 1 au-dessus du vide reçoit un appui, le sol voisin (l'herbe sous la clôture,
    # le fond sous le rebord), ou le bloc lui-même pour un poteau ou une bûche sans voisin.
    for part in grounded:
        for y, z, x in part:
            if y != 1 or grid3[0][z][x] != "." or any(h in key.get(grid3[1][z][x], "") for h in HANGING):
                continue
            near = [grid3[0][z + dz][x + dx] for dz in (-1, 0, 1) for dx in (-1, 0, 1)
                    if 0 <= z + dz < depth and 0 <= x + dx < width and (0, z + dz, x + dx) in part]
            own = grid3[1][z][x]
            post = key.get(own, "").startswith("{frame}")
            out[0][z][x] = own if post or not near else max(set(near), key=near.count)
    return [["".join(row) for row in layer] for layer in out]


# Ce qui pend (lanternes, torches murales, plaques, bannières, trappes, échelles, laine qui sèche).
HANGING = ("hanging=true", "wall_torch", "house_plaque", "trapdoor", "ladder", "wall_banner", "_wall_sign",
           "_wool", "dried_kelp")


def preview(name, data):
    """Le schéma en texte : la façade (vue du nord), le côté est, le dessus, puis chaque couche."""
    layers = data["layers"]
    height, depth, width = len(layers), len(layers[0]), len(layers[0][0])

    def seen(cells):
        for ch in cells:
            if ch not in ". ":
                return ch
        return " "
    print(f"=== {name} : {width} de large (x), {depth} de profondeur (z), {height} de haut (y) ===")
    print("(la rangée z = 0 est le perron ajouté par porch : dans sig.py, z est donc décalé de 1)")
    print("-- façade (vue du nord) --")
    for y in reversed(range(height)):
        print(f"{y:2d} " + "".join(seen(layers[y][z][x] for z in range(depth)) for x in range(width)))
    print("-- côté est (vue de l'est, le nord à gauche) --")
    for y in reversed(range(height)):
        print(f"{y:2d} " + "".join(seen(layers[y][z][x] for x in reversed(range(width))) for z in range(depth)))
    print("-- dessus (le nord en haut) --")
    for z in range(depth):
        print(f"{z:2d} " + "".join(seen(layers[y][z][x] for y in reversed(range(height))) for x in range(width)))
    for y in range(height):
        print(f"-- couche {y} --")
        for z, row in enumerate(layers[y]):
            print(f"{z:2d} {row}")
    print("-- clé --")
    for ch, block in data["key"].items():
        print(f"  {ch!r}: {block}")


if __name__ == "__main__":
    # python tools/blueprints/generate.py                       écrit tous les schémas
    # python tools/blueprints/generate.py --only archery        vérifie la signature, n'écrit rien
    # python tools/blueprints/generate.py --only archery 2      et affiche le niveau 2 en texte (all : les 4)
    sys.stdout.reconfigure(encoding="utf-8")
    if len(sys.argv) > 2 and sys.argv[1] == "--only":
        ONLY = sys.argv[2]
        PREVIEW = sys.argv[3] if len(sys.argv) > 3 else None
    main()
