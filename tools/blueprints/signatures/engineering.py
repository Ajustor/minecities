"""
L'atelier de l'ingénieur mécanique (avec Create seulement) : dans la cour, à l'est, les machines qu'il
fait tourner, sur un dallage de pierre polie. Une presse mécanique au-dessus d'un dépôt (un bloc d'air
entre les deux, comme le veut Create) ; dès le niveau 2, un mixeur au-dessus d'un bassin ; dès le
niveau 3, un portique de carters d'andésite qui les relie ; au niveau 4, un second dépôt pour l'ouvrage
fini et des lanternes sur le portique.
"""

KEY = {
    "α": "create:depot",
    "β": "create:mechanical_press[facing=north]",
    "γ": "create:basin[facing=down]",
    "δ": "create:mechanical_mixer",
    "ε": "create:andesite_casing",
    "ζ": "minecraft:polished_andesite",
}


def machine(b, x, z, base, head):
    """Une machine de Create : sa tête deux blocs au-dessus de ce qu'elle travaille."""
    b.set(x, 1, z, base)
    b.set(x, 2, z, " ")
    b.set(x, 3, z, head)


def apply(b):
    x0 = b.width + 1  # une allée le long du mur est
    x1 = x0 + 4
    # Le dallage, au ras de la façade.
    b.fill(x0, 0, 1, x1, 0, 3, "ζ")
    machine(b, x0 + 1, 2, "α", "β")
    if b.level >= 2:
        machine(b, x0 + 3, 2, "γ", "δ")
    if b.level >= 3:
        # Le portique : deux piliers de carters et une poutre au-dessus des machines.
        b.fill(x0, 1, 2, x0, 4, 2, "ε")
        b.fill(x1, 1, 2, x1, 4, 2, "ε")
        b.fill(x0, 4, 2, x1, 4, 2, "ε")
    if b.level == 4:
        b.set(x0 + 2, 1, 2, "α")
        b.set(x0, 5, 2, "]")
        b.set(x1, 5, 2, "]")
