"""Affiche le centre « x y » du nœud dont le texte ou la description correspond à l'argument.

Une correspondance exacte est préférée à une correspondance partielle.
"""
import re
import sys
import xml.etree.ElementTree as ET

path, needle = sys.argv[1], sys.argv[2].lower()
try:
    root = ET.parse(path).getroot()
except ET.ParseError:
    sys.exit(1)
exact = partial = None
for node in root.iter("node"):
    m = re.findall(r"\d+", node.get("bounds", ""))
    if len(m) != 4:
        continue
    x1, y1, x2, y2 = map(int, m)
    center = ((x1 + x2) // 2, (y1 + y2) // 2)
    values = [(node.get("text") or "").lower(), (node.get("content-desc") or "").lower()]
    if needle in values and exact is None:
        exact = center
    elif partial is None and any(needle in v for v in values):
        partial = center
best = exact or partial
if best is None:
    sys.exit(1)
print(best[0], best[1])
