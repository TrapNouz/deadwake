"""Draws the day HUD's time-of-day icons (sun, dusk, moon), 9x9 each, into one strip.

Run from the repository root:  python3 tools/generate_hud_icons.py .
"""
import math
import os
import sys

from PIL import Image

ROOT = sys.argv[1] if len(sys.argv) > 1 else "."
OUT = os.path.join(ROOT, "src/main/resources/assets/deadwake/textures/gui/day_icons.png")
img = Image.new("RGBA", (27, 9), (0, 0, 0, 0))


def put(ox, x, y, c):
    if 0 <= x < 9 and 0 <= y < 9:
        img.putpixel((ox + x, y), c)


# Sun: a warm disc with short rays.
for y in range(9):
    for x in range(9):
        d = math.hypot(x - 4, y - 4)
        if d <= 2.3:
            put(0, x, y, (255, 214, 90, 255) if d < 1.6 else (240, 170, 50, 255))
for x, y in ((4, 0), (4, 8), (0, 4), (8, 4), (1, 1), (7, 1), (1, 7), (7, 7)):
    put(0, x, y, (255, 200, 80, 255))
# Dusk: a red sun half under the horizon.
for y in range(9):
    for x in range(9):
        d = math.hypot(x - 4, y - 6)
        if d <= 3.3 and y <= 6:
            put(9, x, y, (240, 110, 50, 255) if d < 2.3 else (200, 70, 40, 255))
for x in range(9):
    put(9, x, 7, (120, 60, 50, 255))
# Moon: a pale crescent.
for y in range(9):
    for x in range(9):
        if math.hypot(x - 4, y - 4) <= 3.4 and math.hypot(x - 5.8, y - 3) > 2.6:
            put(18, x, y, (220, 226, 240, 255))
os.makedirs(os.path.dirname(OUT), exist_ok=True)
img.save(OUT)
