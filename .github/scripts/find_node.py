"""Affiche le centre « x y » du premier nœud dont le texte ou la description contient l'argument."""
import re
import sys
import xml.etree.ElementTree as ET

path, needle = sys.argv[1], sys.argv[2].lower()
root = ET.parse(path).getroot()
best = None
for node in root.iter("node"):
    text = (node.get("text") or "") + " " + (node.get("content-desc") or "")
    if needle in text.lower():
        m = re.findall(r"\d+", node.get("bounds", ""))
        if len(m) == 4:
            x1, y1, x2, y2 = map(int, m)
            best = ((x1 + x2) // 2, (y1 + y2) // 2)
            if (node.get("text") or "").lower() == needle or (node.get("content-desc") or "").lower() == needle:
                break
if best is None:
    sys.exit(1)
print(best[0], best[1])
