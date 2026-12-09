"""
L'atelier d'automail (avec fmab seulement) : dans la cour, à l'est, un banc d'essai sur un dallage de
pierre lisse. Une enclume où l'on ajuste les membres ; dès le niveau 2, un râtelier de barreaux de fer où
pendent les pièces ; dès le niveau 3, un second râtelier et des blocs de fer en établi ; au niveau 4,
des lanternes sur le râtelier.
"""

KEY = {
    "α": "minecraft:smooth_stone",
    "β": "minecraft:iron_bars",
    "γ": "minecraft:iron_block",
}


def apply(b):
    x0 = b.width + 1  # une allée le long du mur est
    x1 = x0 + 4
    b.fill(x0, 0, 1, x1, 0, 3, "α")
    b.set(x0 + 2, 1, 2, "n")
    if b.level >= 2:
        b.fill(x0, 1, 3, x0, 2, 3, "β")
    if b.level >= 3:
        b.fill(x1, 1, 3, x1, 2, 3, "β")
        b.set(x0 + 1, 1, 3, "γ")
        b.set(x1 - 1, 1, 3, "γ")
    if b.level == 4:
        b.set(x0, 3, 3, "]")
        b.set(x1, 3, 3, "]")
