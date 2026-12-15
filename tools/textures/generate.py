"""Génère les textures du mod : peaux des citoyens, plaque de maison, œuf. (L'hôtel de ville est un
modèle en textures vanilla : voir tools/models/town_hall.py.)

Usage : python tools/textures/generate.py
Les PNG sont écrits dans src/main/resources/assets/minecities/textures. Modifier ce script puis le
relancer plutôt que de retoucher les PNG à la main : la prochaine génération les écraserait.
"""
import math
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
TEXTURES = ROOT / "src/main/resources/assets/minecities/textures"


def hexc(value, alpha=255):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (alpha,)


def shade(color, factor):
    r, g, b, a = color
    return (max(0, min(255, int(r * factor))), max(0, min(255, int(g * factor))),
            max(0, min(255, int(b * factor))), a)


def jitter(rng, color, amount=0.06):
    return shade(color, 1 + rng.uniform(-amount, amount))


def fill(img, rng, x, y, w, h, color, amount=0.05):
    for i in range(x, x + w):
        for j in range(y, y + h):
            img.putpixel((i, j), jitter(rng, color, amount))


# Peaux de joueur 64x64 : chaque membre est une boîte dont les faces sont dépliées autour de (u, v).
# Les faces : dessus, dessous, droite, devant, gauche, dos.

def box_faces(u, v, w, h, d):
    """Rectangles (x, y, largeur, hauteur) des faces d'une boîte dépliée à (u, v)."""
    return {
        "top": (u + d, v, w, d),
        "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h),
        "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h),
        "back": (u + d + w + d, v + d, w, h),
    }


HEAD = box_faces(0, 0, 8, 8, 8)
HAT = box_faces(32, 0, 8, 8, 8)
BODY = box_faces(16, 16, 8, 12, 4)
JACKET = box_faces(16, 32, 8, 12, 4)
RIGHT_ARM = box_faces(40, 16, 4, 12, 4)
RIGHT_SLEEVE = box_faces(40, 32, 4, 12, 4)
LEFT_ARM = box_faces(32, 48, 4, 12, 4)
LEFT_SLEEVE = box_faces(48, 48, 4, 12, 4)
RIGHT_LEG = box_faces(0, 16, 4, 12, 4)
RIGHT_PANTS = box_faces(0, 32, 4, 12, 4)
LEFT_LEG = box_faces(16, 48, 4, 12, 4)
LEFT_PANTS = box_faces(0, 48, 4, 12, 4)

SKINS = ["#f1c7a1", "#e0ac83", "#c68a5e", "#8d5a3b", "#5c3a24", "#f5d5bb"]
HAIRS = ["#3b2414", "#1d1410", "#7a4b23", "#c99b4a", "#a33f1c", "#5a5a5a", "#e6d29a"]

# Les tenues des hommes : (chemise, pantalon, chaussures, tablier ou None, moustache).
OUTFITS = [
    ("#3f6fb5", "#4b3a2a", "#2e2018", None, False),         # paysan en bleu
    ("#dcd3bd", "#5b4a33", "#2e2018", "#8a6a43", True),     # artisan au tablier de cuir
    ("#e2c85a", "#3e4f6b", "#251a12", None, False),         # chemise jaune
    ("#b9b9b9", "#4a4a52", "#262626", None, True),          # gris
    ("#4f7f3a", "#5d4c38", "#2e2018", None, False),         # vert forestier
    ("#a63a2f", "#3a3f4a", "#251a12", None, False),         # chemise rouge
]

# Les tenues des femmes : (corsage, jupe, chaussures, tablier ou None, lacets du corsage ou None).
DRESSES = [
    ("#a63a2f", "#8c2f26", "#251a12", None, None),               # robe rouge
    ("#6b4b8f", "#4f3870", "#1d1612", "#e9e4d8", None),          # boulangère au tablier blanc
    ("#e9e4d8", "#5d4c38", "#2e2018", None, "#3f6a33"),          # corsage vert lacé, jupe brune
    ("#3f6fb5", "#34588f", "#251a12", None, None),               # robe bleue au col blanc
    ("#c9773a", "#7a4b2a", "#2e2018", "#e9e4d8", None),          # orange au tablier
    ("#e2c85a", "#4f7f3a", "#251a12", "#8a6a43", None),          # jaune, jupe verte, tablier de cuir
]

# Les femmes ont les bras fins (3 pixels, comme Alex) ; leur peau fait 128 x 64 : à droite (u >= 64),
# les cheveux longs et la jupe du modèle (voir CitizenModel.female).
SLIM_RIGHT_ARM = box_faces(40, 16, 3, 12, 4)
SLIM_RIGHT_SLEEVE = box_faces(40, 32, 3, 12, 4)
SLIM_LEFT_ARM = box_faces(32, 48, 3, 12, 4)
SLIM_LEFT_SLEEVE = box_faces(48, 48, 3, 12, 4)
LONG_HAIR = box_faces(64, 0, 8, 7, 2)
SKIRT_TOP = box_faces(64, 16, 8, 5, 4)
SKIRT_BOTTOM = box_faces(64, 32, 8, 4, 4)
# Le ventre d'une future mère (CitizenModel.withBelly) : toutes ses couches prennent cette case libre
# des peaux de joueur, d'une seule couleur, celle du devant de la tenue à la taille.
BELLY = (24, 0, 16, 8)


def belly(img, rng, color):
    face(img, rng, BELLY, color, 0.02)


def face(img, rng, rect, color, amount=0.05):
    x, y, w, h = rect
    fill(img, rng, x, y, w, h, color, amount)


def paint_box(img, rng, faces, color, amount=0.05):
    for rect in faces.values():
        face(img, rng, rect, color, amount)


def citizen_skin(index, skin=None):
    rng = random.Random(1000 + index)
    shirt, pants, shoes, apron, moustache = OUTFITS[index]
    long_hair = False
    skin = skin or hexc(SKINS[(index * 5 + 1) % len(SKINS)])
    hair = hexc(HAIRS[(index * 3 + 2) % len(HAIRS)])
    shirt, pants, shoes = hexc(shirt), hexc(pants), hexc(shoes)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    # Tête : peau, cheveux sur le dessus, l'arrière et le haut des côtés, puis le visage.
    paint_box(img, rng, HEAD, skin, 0.03)
    face(img, rng, HEAD["top"], hair, 0.1)
    face(img, rng, HEAD["back"], hair, 0.1)
    hair_down = 8 if long_hair else 3
    for side in ("right", "left"):
        x, y, w, h = HEAD[side]
        fill(img, rng, x, y, w, 3, hair, 0.1)
        fill(img, rng, x + (0 if side == "left" else w - 3), y + 3, 3, hair_down - 3 if long_hair else 0, hair, 0.1)
    fx, fy, _, _ = HEAD["front"]
    fill(img, rng, fx, fy, 8, 2, hair, 0.1)                          # frange
    if long_hair:
        fill(img, rng, fx, fy + 2, 1, 5, hair, 0.1)
        fill(img, rng, fx + 7, fy + 2, 1, 5, hair, 0.1)
    white, iris = hexc("#f4f4f4"), hexc("#3b5f8a" if index % 2 else "#4a3220")
    for ex in (1, 5):
        img.putpixel((fx + ex, fy + 4), white)
        img.putpixel((fx + ex + 1, fy + 4), iris)
    brow = shade(hair, 0.8)
    for ex in (1, 2, 5, 6):
        img.putpixel((fx + ex, fy + 3), brow)
    mouth = shade(skin, 0.7)
    for mx in (3, 4):
        img.putpixel((fx + mx, fy + 6), mouth)
    img.putpixel((fx + 3, fy + 5), shade(skin, 0.88))                # nez
    img.putpixel((fx + 4, fy + 5), shade(skin, 0.88))
    if moustache:
        for mx in (2, 3, 4, 5):
            img.putpixel((fx + mx, fy + 5 + (mx in (2, 5))), shade(hair, 0.9))
    if long_hair:
        # Les cheveux longs retombent sur la nuque : la surcouche du chapeau, au dos.
        x, y, w, h = HAT["back"]
        fill(img, rng, x, y + 2, w, 6, hair, 0.1)

    # Corps : chemise, ceinture, tablier éventuel.
    paint_box(img, rng, BODY, shirt)
    belt = hexc("#3a2616")
    for name in ("front", "back", "right", "left"):
        x, y, w, h = BODY[name]
        fill(img, rng, x, y + 8, w, 1, belt, 0.04)
    x, y, w, h = BODY["front"]
    fill(img, rng, x + 3, y, 2, 2, shade(shirt, 0.8))                  # col
    if apron:
        a = hexc(apron)
        fill(img, rng, x + 1, y + 3, 6, 9, a, 0.04)
        x, y, w, h = JACKET["front"]
        fill(img, rng, x + 1, y + 6, 6, 6, a, 0.04)                     # le bas du tablier dépasse
    belly(img, rng, hexc(apron) if apron else shirt)

    # Bras : manches puis mains.
    for arm in (RIGHT_ARM, LEFT_ARM):
        paint_box(img, rng, arm, skin, 0.03)
        for name in ("front", "back", "right", "left"):
            x, y, w, h = arm[name]
            fill(img, rng, x, y, w, 7 if index % 3 else 10, shirt)
        face(img, rng, arm["top"], shirt)

    # Jambes : pantalon, chaussures.
    for leg in (RIGHT_LEG, LEFT_LEG):
        paint_box(img, rng, leg, pants)
        for name in ("front", "back", "right", "left"):
            x, y, w, h = leg[name]
            fill(img, rng, x, y + 10, w, 2, shoes, 0.04)
        face(img, rng, leg["bottom"], shoes, 0.04)
    if long_hair and index % 2:
        # Une robe : le haut des jambes prend la couleur de la chemise.
        for leg in (RIGHT_LEG, LEFT_LEG):
            for name in ("front", "back", "right", "left"):
                x, y, w, h = leg[name]
                fill(img, rng, x, y, w, 6, shade(shirt, 0.92))
    return img


def female_skin(index, skin=None):
    """Une femme : cheveux longs, bras fins, corsage et jupe (robe), parfois un tablier."""
    rng = random.Random(2000 + index)
    top, skirt, shoes, apron, laces = DRESSES[index]
    skin = skin or hexc(SKINS[(index * 5 + 3) % len(SKINS)])
    hair = hexc(HAIRS[(index * 3 + 1) % len(HAIRS)])
    top, skirt, shoes = hexc(top), hexc(skirt), hexc(shoes)
    img = Image.new("RGBA", (128, 64), (0, 0, 0, 0))

    # Tête : cheveux dessus, derrière et sur les côtés jusqu'en bas, la raie, puis le visage.
    paint_box(img, rng, HEAD, skin, 0.03)
    for name in ("top", "back"):
        face(img, rng, HEAD[name], hair, 0.1)
    for side in ("right", "left"):
        x, y, w, h = HEAD[side]
        fill(img, rng, x, y, w, 3, hair, 0.1)
        # La moitié arrière du côté, jusqu'en bas ; devant, juste une mèche devant l'oreille.
        back = x if side == "right" else x + w - 5
        fill(img, rng, back, y + 3, 5, h - 3, hair, 0.1)
        front = x + w - 1 if side == "right" else x
        fill(img, rng, front, y + 3, 1, 4, hair, 0.1)
    fx, fy, _, _ = HEAD["front"]
    fill(img, rng, fx, fy, 8, 2, hair, 0.1)
    img.putpixel((fx + 3, fy + 1), skin if index % 2 else shade(hair, 0.85))  # la raie, ou une frange
    # Des mèches qui encadrent le visage, jusqu'au menton.
    fill(img, rng, fx, fy + 2, 1, 6, hair, 0.1)
    fill(img, rng, fx + 7, fy + 2, 1, 6, hair, 0.1)
    white, iris = hexc("#f4f4f4"), hexc("#3b5f8a" if index % 2 else "#4a7a3a")
    lash = shade(hair, 0.55)
    for ex in (1, 5):
        img.putpixel((fx + ex, fy + 4), white)
        img.putpixel((fx + ex + 1, fy + 4), iris)
        img.putpixel((fx + ex, fy + 3), lash)                          # les cils
        img.putpixel((fx + ex + 1, fy + 3), lash)
    lips = hexc("#b5504f")
    for mx in (3, 4):
        img.putpixel((fx + mx, fy + 6), lips)
    blush = shade(hexc("#e58a8a"), 1.0)
    img.putpixel((fx + 1, fy + 5), tuple((a + b) // 2 for a, b in zip(skin, blush)))
    img.putpixel((fx + 6, fy + 5), tuple((a + b) // 2 for a, b in zip(skin, blush)))
    # La surcouche : un peu de volume sur l'arrière et les côtés du crâne.
    x, y, w, h = HAT["back"]
    fill(img, rng, x, y, w, 8, shade(hair, 1.05), 0.1)
    x, y, w, h = HAT["top"]
    fill(img, rng, x, y, w, h, shade(hair, 1.05), 0.1)
    for side in ("right", "left"):
        x, y, w, h = HAT[side]
        back = x if side == "right" else x + w - 3
        fill(img, rng, back, y, 3, 8, shade(hair, 1.05), 0.1)
    if index % 3 == 2:
        # Un ruban dans les cheveux.
        ribbon = hexc("#c23b5a")
        for side in ("right", "left"):
            x, y, w, h = HAT[side]
            fill(img, rng, x, y + 1, w, 1, ribbon, 0.05)
        x, y, w, h = HAT["back"]
        fill(img, rng, x, y + 1, w, 1, ribbon, 0.05)

    # Les cheveux longs, dans le dos (le pan du modèle) : des mèches plus sombres.
    paint_box(img, rng, LONG_HAIR, hair, 0.1)
    x, y, w, h = LONG_HAIR["back"]
    for sx in range(x + 1, x + w, 2):
        fill(img, rng, sx, y, 1, h - 1, shade(hair, 0.85), 0.08)
    # Les pointes, en bas : irrégulières.
    for sx in range(x, x + w):
        if (sx + index) % 3 == 0:
            img.putpixel((sx, y + h - 1), (0, 0, 0, 0))

    # Le corsage : décolleté, taille marquée, lacets ou col.
    paint_box(img, rng, BODY, top)
    x, y, w, h = BODY["front"]
    img.putpixel((x + 3, y), skin)
    img.putpixel((x + 4, y), skin)
    img.putpixel((x + 3, y + 1), skin)
    img.putpixel((x + 4, y + 1), skin)
    fill(img, rng, x + 1, y + 2, 6, 1, shade(top, 1.08))                 # la poitrine, un peu plus claire
    if laces:
        bodice = hexc(laces)
        fill(img, rng, x + 1, y + 3, 6, 6, bodice, 0.05)
        for ly in range(y + 3, y + 9, 2):
            img.putpixel((x + 3, ly), hexc("#efe6cf"))
            img.putpixel((x + 4, ly + 1), hexc("#efe6cf"))
        for name in ("back", "right", "left"):
            bx, by, bw, bh = BODY[name]
            fill(img, rng, bx, by + 3, bw, 6, bodice, 0.05)
    elif index == 3:
        # Un col blanc.
        fill(img, rng, x + 1, y, 2, 2, hexc("#f2efe6"), 0.03)
        fill(img, rng, x + 5, y, 2, 2, hexc("#f2efe6"), 0.03)
    sash = shade(skirt, 0.75)
    for name in ("front", "back", "right", "left"):
        bx, by, bw, bh = BODY[name]
        fill(img, rng, bx, by + 8, bw, 2, sash, 0.04)                    # la taille
        fill(img, rng, bx, by + 10, bw, 2, skirt)                        # sous la jupe
    if apron:
        a = hexc(apron)
        fill(img, rng, x + 2, y + 3, 4, 5, a, 0.04)                      # la bavette du tablier
        img.putpixel((x + 1, y + 2), a)
        img.putpixel((x + 6, y + 2), a)

    # Les bras fins : manches (longues ou bouffantes aux coudes), puis les mains.
    for arm in (SLIM_RIGHT_ARM, SLIM_LEFT_ARM):
        paint_box(img, rng, arm, skin, 0.03)
        for name in ("front", "back", "right", "left"):
            ax, ay, aw, ah = arm[name]
            fill(img, rng, ax, ay, aw, 9 if index % 2 else 5, top)
        face(img, rng, arm["top"], top)
    if index % 2 == 0:
        # Une manche courte et bouffante : la surcouche, un peu plus large.
        for sleeve in (SLIM_RIGHT_SLEEVE, SLIM_LEFT_SLEEVE):
            for name in ("front", "back", "right", "left"):
                sx, sy, sw, sh = sleeve[name]
                fill(img, rng, sx, sy, sw, 3, shade(top, 1.05))
            face(img, rng, sleeve["top"], shade(top, 1.05))

    # Les jambes : le dessous de la robe en haut (il se voit quand elles marchent), bas et souliers.
    stockings = hexc("#efe6cf") if index % 2 else shade(skin, 0.95)
    for leg in (RIGHT_LEG, LEFT_LEG):
        paint_box(img, rng, leg, stockings, 0.03)
        for name in ("front", "back", "right", "left"):
            lx, ly, lw, lh = leg[name]
            fill(img, rng, lx, ly, lw, 7, shade(skirt, 0.9))
            fill(img, rng, lx, ly + 10, lw, 2, shoes, 0.04)
        face(img, rng, leg["bottom"], shoes, 0.04)

    belly(img, rng, hexc(apron) if apron else hexc(laces) if laces else top)

    # La jupe : le haut ajusté, le bas évasé, un ourlet plus sombre ; le tablier devant.
    paint_box(img, rng, SKIRT_TOP, skirt)
    paint_box(img, rng, SKIRT_BOTTOM, skirt)
    for name in ("front", "back", "right", "left"):
        sx, sy, sw, sh = SKIRT_BOTTOM[name]
        fill(img, rng, sx, sy + sh - 1, sw, 1, shade(skirt, 0.7), 0.04)
        # Des plis.
        for px in range(sx + 1, sx + sw, 3):
            fill(img, rng, px, sy, 1, sh - 1, shade(skirt, 0.88), 0.03)
        tx, ty, tw, th = SKIRT_TOP[name]
        for px in range(tx + 1, tx + tw, 3):
            fill(img, rng, px, ty + 2, 1, th - 2, shade(skirt, 0.9), 0.03)
    if apron:
        a = hexc(apron)
        sx, sy, sw, sh = SKIRT_TOP["front"]
        fill(img, rng, sx + 1, sy, 6, sh, a, 0.04)
        sx, sy, sw, sh = SKIRT_BOTTOM["front"]
        fill(img, rng, sx + 1, sy, 6, sh - 1, a, 0.04)
    return img


# Avec Hearthborn, la peau, le visage et les cheveux viennent du génome : la tenue de la ville en est un calque
# (textures/hearthborn/outfit, 64 x 64, format joueur), sans la tête et sans la peau. La peau est peinte d'une
# couleur témoin, puis effacée.
OUTFIT_SKIN = (2, 2, 2, 255)


def outfit_layer(img):
    layer = img.crop((0, 0, 64, 64))
    pixels = layer.load()
    for y in range(64):
        for x in range(64):
            r, g, b, a = pixels[x, y]
            if y < 16 or a and max(r, g, b) <= 10:
                pixels[x, y] = (0, 0, 0, 0)
    return layer


def bandit_skin():
    """Le bandit (MC-80) : capuche sombre, foulard rouge sur le nez, gilet de cuir, bottes."""
    rng = random.Random(80)
    skin = hexc("#b98a66")
    hood = hexc("#3d3631")
    scarf = hexc("#8e2a24")
    shirt = hexc("#2f2a26")
    vest = hexc("#6a4b2f")
    pants = hexc("#3a3530")
    boots = hexc("#24190f")
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    # La tête : la peau, des yeux sombres et durs, le foulard du nez au menton.
    paint_box(img, rng, HEAD, skin, 0.03)
    fx, fy, _, _ = HEAD["front"]
    for ex in (1, 5):
        img.putpixel((fx + ex, fy + 3), hexc("#f0ece4"))
        img.putpixel((fx + ex + 1, fy + 3), hexc("#2a1d14"))
    for ex in (1, 2, 5, 6):
        img.putpixel((fx + ex, fy + 2), shade(hood, 0.9))
    for name in ("front", "right", "left", "back"):
        x, y, w, h = HEAD[name]
        fill(img, rng, x, y + 4, w, 4, scarf, 0.08)
    # Le nœud du foulard, à la nuque.
    x, y, w, h = HEAD["back"]
    fill(img, rng, x + 3, y + 4, 2, 3, shade(scarf, 0.8))
    # La capuche : la surcouche, sauf le visage.
    for name in ("top", "back", "right", "left"):
        face(img, rng, HAT[name], hood, 0.1)
    x, y, w, h = HAT["front"]
    fill(img, rng, x, y, w, 2, hood, 0.1)
    fill(img, rng, x, y + 2, 1, 6, hood, 0.1)
    fill(img, rng, x + 7, y + 2, 1, 6, hood, 0.1)

    # Le corps : chemise sombre, gilet de cuir ouvert, ceinture à boucle.
    paint_box(img, rng, BODY, shirt)
    for name in ("front", "back", "right", "left"):
        x, y, w, h = BODY[name]
        fill(img, rng, x, y, w, 10, vest, 0.06)
        fill(img, rng, x, y + 9, w, 1, boots, 0.04)
    x, y, w, h = BODY["front"]
    fill(img, rng, x + 3, y, 2, 9, shirt)
    img.putpixel((x + 3, y + 9), hexc("#c9a74a"))
    img.putpixel((x + 4, y + 9), hexc("#c9a74a"))
    # La cape de la capuche tombe sur les épaules (surcouche du corps, en haut).
    for name in ("back", "right", "left"):
        x, y, w, h = JACKET[name]
        fill(img, rng, x, y, w, 3, hood, 0.1)

    # Les bras : manches sombres, brassards de cuir, mains.
    for arm in (RIGHT_ARM, LEFT_ARM):
        paint_box(img, rng, arm, shirt)
        for name in ("front", "back", "right", "left"):
            x, y, w, h = arm[name]
            fill(img, rng, x, y + 6, w, 4, vest, 0.06)
            fill(img, rng, x, y + 10, w, 2, skin, 0.03)
        face(img, rng, arm["bottom"], skin, 0.03)
        face(img, rng, arm["top"], hood, 0.1)

    # Les jambes : pantalon, hautes bottes.
    for leg in (RIGHT_LEG, LEFT_LEG):
        paint_box(img, rng, leg, pants)
        for name in ("front", "back", "right", "left"):
            x, y, w, h = leg[name]
            fill(img, rng, x, y + 6, w, 6, boots, 0.05)
        face(img, rng, leg["bottom"], boots, 0.04)
    return img


# Blocs 16x16

OAK = hexc("#a2824e")
OAK_DARK = hexc("#6b5230")


def planks(rng, img, y0=0, y1=16):
    for y in range(y0, y1):
        for x in range(16):
            c = jitter(rng, OAK, 0.05)
            if y % 4 == 3:
                c = shade(OAK_DARK, 1.05)
            elif (x + (y // 4) * 5) % 8 == 0:
                c = shade(OAK, 0.85)
            img.putpixel((x, y), c)



def frame(img, color):
    for i in range(16):
        for p in ((i, 0), (i, 15), (0, i), (15, i)):
            img.putpixel(p, color)





def house_plaque(status=None):
    """La plaque ; une fois relevée, sa porte est verte (bâtiment enregistré) ou rouge (refusé)."""
    rng = random.Random(4)
    img = Image.new("RGBA", (16, 16))
    planks(rng, img)
    frame(img, OAK_DARK)
    ink = hexc("#2a1d12")
    house = [
        "....##....",
        "...####...",
        "..######..",
        ".########.",
        "##########",
        ".#......#.",
        ".#.##...#.",
        ".#.##...#.",
    ]
    for j, row in enumerate(house):
        for i, ch in enumerate(row):
            if ch == "#":
                img.putpixel((3 + i, 4 + j), ink)
    if status:
        door = hexc("#3fae4a") if status == "valid" else hexc("#c3261d")
        light = hexc("#f6d76b") if status == "valid" else hexc("#5a2a22")
        for x, y in ((6, 10), (7, 10), (6, 11), (7, 11)):
            img.putpixel((x, y), shade(door, 1.15) if y == 10 else door)
        for x, y in ((9, 10), (10, 10)):
            img.putpixel((x, y), light)
    return img


def annex_board():
    """Le panneau de la mairie annexe : une affiche sur du bois, avec le plan du quartier."""
    rng = random.Random(7)
    img = Image.new("RGBA", (16, 16))
    planks(rng, img)
    paper = hexc("#e9dcb5")
    ink = hexc("#3b2a1a")
    road = hexc("#b89a6a")
    roof = hexc("#a3402e")
    green = hexc("#6f8f45")
    # L'affiche (dans la partie visible du panneau : x 1 à 14, y 1 à 7).
    for y in range(2, 8):
        for x in range(2, 14):
            img.putpixel((x, y), jitter(rng, paper, 0.03))
    # Une route en croix, des maisons aux toits rouges, un arbre.
    for x in range(2, 14):
        img.putpixel((x, 5), road)
    for y in range(2, 8):
        img.putpixel((8, y), road)
    for x, y in ((4, 3), (5, 3), (10, 3), (11, 6), (4, 7), (12, 3)):
        img.putpixel((x, y), roof)
    img.putpixel((6, 7), green)
    img.putpixel((13, 6), green)
    # Le titre, une ligne d'encre, et deux punaises.
    for x in range(3, 8):
        img.putpixel((x, 2), ink)
    img.putpixel((2, 2), hexc("#c3261d"))
    img.putpixel((13, 2), hexc("#c3261d"))
    return img


def tax_box(face):
    """La boîte à impôts : du chêne noir cerclé de fer ; une fente sur le dessus, une émeraude devant."""
    rng = random.Random(11 if face == "top" else 12)
    img = Image.new("RGBA", (16, 16))
    wood = hexc("#4a3420")
    iron = hexc("#8a8a8a")
    brass = hexc("#c9a640")
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), jitter(rng, shade(wood, 1.0 if (y // 4) % 2 else 0.9), 0.05))
    # Les ferrures : un cadre sur le pourtour.
    for i in range(16):
        for x, y in ((i, 0), (i, 15), (0, i), (15, i)):
            img.putpixel((x, y), jitter(rng, iron, 0.04))
    if face == "top":
        # La fente, cerclée de laiton.
        for x in range(4, 12):
            img.putpixel((x, 6), brass)
            img.putpixel((x, 9), brass)
            for y in (7, 8):
                img.putpixel((x, y), hexc("#120c06"))
        for y in range(6, 10):
            img.putpixel((3, y), brass)
            img.putpixel((12, y), brass)
    else:
        # Une émeraude sur une plaque de laiton, et la serrure.
        for y in range(3, 10):
            for x in range(5, 11):
                img.putpixel((x, y), jitter(rng, brass, 0.04))
        emerald = hexc("#17c75a")
        for x, y in ((7, 4), (8, 4), (6, 5), (7, 5), (8, 5), (9, 5), (6, 6), (7, 6), (8, 6), (9, 6), (7, 7), (8, 7)):
            img.putpixel((x, y), shade(emerald, 1.15 if y < 6 else 0.85))
        for y in (11, 12):
            img.putpixel((7, y), hexc("#2a2a2a"))
            img.putpixel((8, y), hexc("#2a2a2a"))
    return img


def hide():
    """La peau tendue du séchoir : du cuir brun aux taches plus sombres, une couture sur le pourtour."""
    rng = random.Random(8)
    img = Image.new("RGBA", (16, 16))
    base = hexc("#8a5a33")
    for y in range(16):
        for x in range(16):
            c = jitter(rng, base, 0.08)
            if ((x - 8) ** 2 + (y - 6) ** 2) < 6 or ((x - 5) ** 2 + (y - 11) ** 2) < 3:
                c = shade(c, 0.8)
            if x in (3, 12) or y in (2, 11):
                c = shade(c, 1.15) if (x + y) % 2 else shade(c, 0.7)
            img.putpixel((x, y), c)
    return img


def spawn_egg():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base, spot = hexc("#7b5536"), hexc("#3f6fb5")
    outline = hexc("#2a1d12")
    rng = random.Random(5)
    cx, cy = 7.5, 8.5
    for y in range(16):
        for x in range(16):
            dx = (x - cx) / 5.2
            dy = (y - cy) / (6.6 if y < cy else 5.8)
            d = dx * dx + dy * dy
            if d <= 1:
                c = jitter(rng, base, 0.05)
                if d > 0.72:
                    c = outline
                elif (x * 7 + y * 3) % 11 == 0 or (x, y) in ((6, 6), (9, 9), (5, 11), (10, 5)):
                    c = spot
                elif x < cx - 1 and y < cy - 1:
                    c = shade(c, 1.15)
                img.putpixel((x, y), c)
    return img


# Les couleurs des chapeaux de métier, dans l'ordre de CitizenHatModel.Tile.
HAT_TILES = ["#d8b45a", "#8a6a2c", "#f2f0ea", "#b3312c", "#6b4a2b", "#4e6a8a", "#e07b24", "#2f4f9e",
             "#a9adb3", "#3f7a33", "#9fd4e8", "#5a3b22", "#26262b", "#e8c13a", "#6a2d8a", "#7d7f84", "#e2c33b"]


def hats():
    """La texture des chapeaux : 256 x 256, des pavés de 64 x 32, chacun d'une couleur (un peu bruitée)."""
    rng = random.Random(6)
    img = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    for i, color in enumerate(HAT_TILES):
        x0, y0 = (i % 4) * 64, (i // 4) * 32
        base = hexc(color)
        for y in range(32):
            for x in range(64):
                c = jitter(rng, base, 0.06)
                # La paille est tressée : des rangs plus sombres.
                if i == 0 and (x + y) % 4 == 0:
                    c = shade(c, 0.85)
                # Le verre des lunettes : un reflet.
                if i == 10 and (x + y) % 5 == 0:
                    c = shade(c, 1.2)
                img.putpixel((x0 + x, y0 + y), c)
    return img


# Le chariot des caravanes, son camp et l'échoppe (MC-80) : les pavés dans l'ordre de TILES de
# tools/models/caravan.py (bois, bois sombre, bâche, rouge, fer, caisse, tonneau, laiton, braises,
# flamme, pierre, toile de tente, bleu de la caisse, rouge du train).
CARAVAN_TILES = ["#8a5a2b", "#5a3b22", "#eee6d0", "#b3312c", "#6f7378", "#b08447", "#7a4e26", "#f2c94a",
                 "#f08a24", "#ffd34a", "#8d8d8d", "#c9a46a", "#3f5f8f", "#9a3b2a"]


def caravan():
    """La texture des caravanes : 1024 x 512, des pavés de 256 x 128, chacun d'une couleur (un peu bruitée)."""
    rng = random.Random(80)
    img = Image.new("RGBA", (1024, 512), (0, 0, 0, 0))
    for i, color in enumerate(CARAVAN_TILES):
        x0, y0 = (i % 4) * 256, (i // 4) * 128
        base = hexc(color)
        for y in range(128):
            for x in range(256):
                c = jitter(rng, base, 0.05)
                # Le bois a du fil : des rangs plus sombres (la caisse peinte aussi : des planches).
                if i in (0, 1, 5, 6, 12, 13) and y % 3 == 0:
                    c = shade(c, 0.9)
                # La toile est tissée.
                if i in (2, 11) and (x + y) % 2 == 0:
                    c = shade(c, 0.95)
                img.putpixel((x0 + x, y0 + y), c)
    return img


def sprite(rows, palette):
    """Un objet de 16 x 16 dessiné en caractères : chaque caractère est une couleur de la palette."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in palette:
                img.putpixel((x, y), hexc(palette[ch]))
    return img


# Les bijoux du joaillier : o or ou cuivre, h reflet, s ombre, g gemme, w éclat de la gemme.
JEWELS = {
    "amethyst_brooch": ([
        "................",
        "................",
        "......ssss......",
        "....soooooos....",
        "...soohgggoos...",
        "...sohgwgggos...",
        "..soogwggggoos..",
        "..sooggggggoos..",
        "..soogggggsoos..",
        "...soggggssos...",
        "...soosgssoos...",
        "....soooooos....",
        "......ssss......",
        "................",
        "................",
        "................"], {"o": "#d27a4a", "h": "#f0b48c", "s": "#7a3f22", "g": "#9a5cc6", "w": "#e5c8f5"}),
    "gold_ring": ([
        "................",
        "................",
        "......gggg......",
        ".....gwggsg.....",
        "......gssg......",
        ".....oohhoo.....",
        "....oh....oo....",
        "...oh......os...",
        "...o.......os...",
        "...o.......os...",
        "...oo.....oos...",
        "....oo...oos....",
        ".....oooooss....",
        "......ssss......",
        "................",
        "................"], {"o": "#f2c94c", "h": "#fff1a8", "s": "#a07418", "g": "#2f55c8", "w": "#9ab4ff"}),
    "diadem": ([
        "................",
        "................",
        "................",
        ".......w........",
        "......wgw.......",
        "..o...ggg...o...",
        "..oo..sgs..oo...",
        "..ooo.ooo.ooo...",
        "..ohooohooohoo..",
        "..ooooooooooooo.",
        "..hhhhhhhhhhhhh.",
        "..sssssssssssss.",
        "................",
        "................",
        "................",
        "................"], {"o": "#f2c94c", "h": "#fff1a8", "s": "#a07418", "g": "#5fe3e0", "w": "#dffcff"}),
}


# Le guide de la ville : un livre relié de bleu, une maison dorée sur la couverture.
# b reliure, h reflet, s ombre, p pages, o or, r toit.
GUIDE = ([
    "................",
    "..sbbbbbbbbbbs..",
    "..bhhhhhhhhhbsp.",
    "..bh........bsp.",
    "..bh...oo...bsp.",
    "..bh..orro..bsp.",
    "..bh.orrrro.bsp.",
    "..bh..oooo..bsp.",
    "..bh..o.oo..bsp.",
    "..bh..o.oo..bsp.",
    "..bh..oooo..bsp.",
    "..bh........bsp.",
    "..bhhhhhhhhhbsp.",
    "..sbbbbbbbbbbsp.",
    "...pppppppppppp.",
    "................"], {"b": "#2f4f9e", "h": "#4f74c8", "s": "#1c2f63", "p": "#efe6cf", "o": "#f2c94c", "r": "#b5462f"})


# Le plan d'un bâtiment : une feuille bleue roulée aux deux bouts, une maison tracée en blanc.
# b papier bleu, d ombre, r rouleau, l traits blancs.
PLAN = ([
    "................",
    ".rr..........rr.",
    "rddrbbbbbbbbrddr",
    "rddrbbbbbbbbrddr",
    "rddrbbbllbbbrddr",
    "rddrbbllllbbrddr",
    "rddrbllbbllbrddr",
    "rddrbbllllbbrddr",
    "rddrbblbblbbrddr",
    "rddrbblbllbbrddr",
    "rddrbbllllbbrddr",
    "rddrbbbbbbbbrddr",
    "rddrbbbbbbbbrddr",
    ".rr..........rr.",
    "................",
    "................"], {"b": "#2f6fb5", "d": "#1d4a7c", "r": "#e8e2cf", "l": "#eaf3ff"})


# Le bâton d'itinéraire (MC-80) : un bâton de bois, une carte roulée nouée en haut, un fanion rouge.
# w bois, k nœud sombre, m carte, n traits de la carte, f fanion.
ROUTE_STAFF = ([
    "..........ff....",
    "..........fff...",
    ".........mmfff..",
    "........mnmmf...",
    ".......mmmnmm...",
    "........mnmm....",
    ".......kkmm.....",
    "......wkk.......",
    ".....ww.........",
    "....ww..........",
    "...ww...........",
    "..ww............",
    ".ww.............",
    "ww..............",
    "w...............",
    "................"], {"w": "#8a5a2b", "k": "#4a2f15", "m": "#efe3c2", "n": "#b0563a", "f": "#c0392b"})


# Le piquet de champ : un piquet de bois pointu, un cordeau enroulé et un ruban jaune (le blé).
FIELD_MARKER = ([
    "..........yy....",
    ".........yYyy...",
    "........kyyYy...",
    ".......wkky.....",
    "......wwk.......",
    ".....wsssw......",
    "....wssssw......",
    "...wwsssw.......",
    "..wwwss.........",
    "..www...........",
    ".www............",
    ".ww.............",
    "ww..............",
    "p...............",
    "................",
    "................"], {"w": "#a0703a", "k": "#5a3a1a", "s": "#e8e2cf", "y": "#e8c547", "Y": "#b8922a",
                         "p": "#6b4a26"})


# Le manteau des citoyens (MC-12) : un manteau de laine brune, boutonné, au col de fourrure.
COAT = ([
    "................",
    "....cc....cc....",
    "...cbbc..cbbc...",
    "..cbbbbccbbbbc..",
    ".cbbbbbbbbbbbbc.",
    ".cbbbbbkkbbbbbc.",
    ".cbbbcbbbbcbbbc.",
    "..bbbcbbkbcbbb..",
    "..ddbcbbbbcbdd..",
    "..ddbcbbkbcbdd..",
    "....bcbbbbcb....",
    "....bcbbkbcb....",
    "....bcbbbbcb....",
    "....bbbbbbbb....",
    "....dddddddd....",
    "................",
], {"b": "#8a5a32", "c": "#d9c7a7", "k": "#3b2a1a", "d": "#6b4426"})


def coat_layer():
    """
    Le manteau porté (couche d'armure 64 x 32 des humanoïdes) : le buste et les bras en laine brune,
    un col clair, une rangée de boutons et une ceinture.
    """
    rng = random.Random(1212)
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    wool = hexc("#8a5a32")
    dark = hexc("#6b4426")
    collar = hexc("#d9c7a7")
    button = hexc("#3b2a1a")
    # Le buste (20,16)-(40,32) et les bras (40,16)-(56,32).
    fill(img, rng, 16, 16, 24, 16, wool)
    fill(img, rng, 40, 16, 16, 16, wool)
    # Le col, en haut du devant et du dos ; le dessus des épaules.
    fill(img, rng, 20, 20, 8, 2, collar, 0.03)
    fill(img, rng, 32, 20, 8, 2, collar, 0.03)
    fill(img, rng, 20, 16, 16, 4, collar, 0.03)
    # Les boutons, au milieu du devant ; la ceinture ; le bas des manches, plus sombre.
    for y in (23, 25, 27, 29):
        img.putpixel((23, y), button)
    fill(img, rng, 16, 28, 24, 1, dark, 0.02)
    fill(img, rng, 40, 30, 16, 2, dark, 0.02)
    return img


def mod_icon():
    """L'icône du mod : une petite ville sur sa colline, l'hôtel de ville et son beffroi au centre,
    une bannière rouge, deux maisons. Dessinée en 32 x 32, agrandie quatre fois (pixels nets)."""
    rng = random.Random(2026)
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))

    def box(x, y, w, h, color, amount=0.05):
        fill(img, rng, x, y, w, h, hexc(color), amount)

    # Le ciel, plus clair vers l'horizon, et un soleil.
    for y in range(32):
        t = y / 31
        sky = tuple(int(a + (b - a) * t) for a, b in zip((86, 150, 230), (170, 210, 245)))
        for x in range(32):
            img.putpixel((x, y), sky + (255,))
    box(24, 3, 4, 4, "#ffe27a", 0.02)
    box(25, 2, 2, 6, "#ffe27a", 0.02)
    box(23, 4, 6, 2, "#ffe27a", 0.02)
    # La colline, herbe sur terre.
    for x in range(32):
        top = 23 + int(round(1.6 * math.cos((x - 16) / 9)))
        top = 46 - top
        box(x, top, 1, 32 - top, "#6b4a2b", 0.08)
        box(x, top, 1, 2, "#5aa83c", 0.08)
    # La maison de gauche : murs de chêne, toit rouge.
    box(2, 17, 8, 6, "#b88a50")
    for i in range(5):
        box(1 + i, 16 - i, 10 - 2 * i, 1, "#b3312c")
    box(4, 19, 2, 4, "#5a3b22")
    box(7, 18, 2, 2, "#9fd4e8", 0.02)
    # La maison de droite : murs blancs, toit bleu.
    box(22, 18, 8, 5, "#e9e2cc")
    for i in range(4):
        box(21 + i, 17 - i, 10 - 2 * i, 1, "#2f4f9e")
    box(27, 20, 2, 3, "#5a3b22")
    box(23, 19, 2, 2, "#9fd4e8", 0.02)
    # L'hôtel de ville : pierre, grande porte, fenêtres, frise dorée.
    box(10, 13, 12, 10, "#a9adb3")
    box(10, 12, 12, 1, "#7d7f84")
    box(10, 16, 12, 1, "#e8c13a", 0.02)
    box(14, 18, 4, 5, "#5a3b22")
    box(15, 18, 2, 1, "#3a2616")
    box(11, 18, 2, 2, "#9fd4e8", 0.02)
    box(19, 18, 2, 2, "#9fd4e8", 0.02)
    box(11, 13, 2, 2, "#9fd4e8", 0.02)
    box(19, 13, 2, 2, "#9fd4e8", 0.02)
    # Le beffroi, sa cloche, son toit pointu et le drapeau rouge et or.
    box(13, 6, 6, 6, "#a9adb3")
    box(14, 7, 4, 4, "#3a3a3a", 0.02)
    box(15, 8, 2, 2, "#e8c13a", 0.02)
    for i in range(3):
        box(12 + i, 5 - i, 8 - 2 * i, 1, "#2f4f9e")
    box(15, 0, 1, 3, "#e8e2cf", 0.02)
    box(16, 0, 3, 2, "#b3312c", 0.03)
    box(19, 0, 1, 1, "#b3312c", 0.03)
    box(17, 0, 1, 1, "#e8c13a", 0.02)
    return img.resize((128, 128), Image.NEAREST)


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    print(path.relative_to(ROOT))


def main():
    for i in range(len(OUTFITS)):
        save(citizen_skin(i), TEXTURES / f"entity/citizen/citizen_{i}.png")
    for i in range(len(DRESSES)):
        save(female_skin(i), TEXTURES / f"entity/citizen/citizen_female_{i}.png")
    # Les mêmes tenues, en calques de Hearthborn (CitizenHuman) : minecities:citizen_<i>, minecities:citizen_female_<i>.
    for i in range(len(OUTFITS)):
        save(outfit_layer(citizen_skin(i, OUTFIT_SKIN)), TEXTURES / f"hearthborn/outfit/citizen_{i}.png")
    for i in range(len(DRESSES)):
        save(outfit_layer(female_skin(i, OUTFIT_SKIN)), TEXTURES / f"hearthborn/outfit/citizen_female_{i}.png")
    save(bandit_skin(), TEXTURES / "entity/bandit.png")
    save(mod_icon(), ROOT / "src/main/resources/assets/minecities/icon.png")
    save(house_plaque(), TEXTURES / "block/house_plaque.png")
    save(house_plaque("valid"), TEXTURES / "block/house_plaque_valid.png")
    save(house_plaque("invalid"), TEXTURES / "block/house_plaque_invalid.png")
    save(spawn_egg(), TEXTURES / "item/citizen_spawn_egg.png")
    save(hats(), TEXTURES / "entity/citizen/hats.png")
    save(caravan(), TEXTURES / "entity/caravan.png")
    save(annex_board(), TEXTURES / "block/annex_board.png")
    save(tax_box("top"), TEXTURES / "block/tax_box_top.png")
    save(tax_box("front"), TEXTURES / "block/tax_box_front.png")
    save(hide(), TEXTURES / "block/hide.png")
    for name, (rows, palette) in JEWELS.items():
        save(sprite(rows, palette), TEXTURES / f"item/{name}.png")
    save(sprite(*GUIDE), TEXTURES / "item/guide.png")
    save(sprite(*PLAN), TEXTURES / "item/plan.png")
    save(sprite(*ROUTE_STAFF), TEXTURES / "item/route_staff.png")
    save(sprite(*FIELD_MARKER), TEXTURES / "item/field_marker.png")
    save(sprite(*COAT), TEXTURES / "item/coat.png")
    save(coat_layer(), TEXTURES / "entity/equipment/humanoid/coat.png")


if __name__ == "__main__":
    main()
