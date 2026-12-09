"""
L'atelier d'alchimie (avec fmab seulement) : dans la cour, à l'est, une aire dallée où l'alchimiste trace
ses cercles, un anneau de tapis rouge posé au sol. Le dallage est de pierre lisse au niveau 1, puis des
briques d'Amestris de fmab (que l'alchimiste sait faire) ; dès le niveau 3, un chaudron au centre du
cercle ; au niveau 4, deux lanternes sur des piquets aux coins de l'aire.
"""

KEY = {
    "α": "minecraft:smooth_stone",
    "β": "fmab:amestrian_bricks",
    "γ": "minecraft:red_carpet",
}


def apply(b):
    x0 = b.width + 1  # une allée le long du mur est
    x1 = x0 + 4
    b.fill(x0, 0, 1, x1, 0, 5, "α" if b.level == 1 else "β")
    # Le cercle : un anneau de tapis rouge de 5 x 5, coins arrondis.
    for x in range(x0, x1 + 1):
        for z in range(1, 6):
            edge = x in (x0, x1) or z in (1, 5)
            corner = x in (x0, x1) and z in (1, 5)
            if edge and not corner:
                b.set(x, 1, z, "γ")
    if b.level >= 3:
        b.set(x0 + 2, 1, 3, "u")
    if b.level == 4:
        for x in (x0 - 1, x1 + 1):
            b.set(x, 1, 1, "E")
            b.set(x, 2, 1, "]")
