"""Generates the launcher icon, Play 512 icon and feature graphic. Run: python3 tools/gen_icon.py"""
from PIL import Image, ImageDraw, ImageFilter
import math, os
R = os.path.join(os.path.dirname(__file__), "..")
def board(size, pad=0.0, bg=None):
    S = 1024; im = Image.new("RGBA", (S, S), bg or (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    m = int(S * pad)
    d.rounded_rectangle([m, m, S - m, S - m], radius=int(S * .12), fill=(91, 58, 34))
    i = m + int(S * .07)
    d.rectangle([i, i, S - i, S - i], fill=(233, 206, 150))
    for cx, cy in [(i, i), (S - i, i), (i, S - i), (S - i, S - i)]:
        d.ellipse([cx - 80, cy - 80, cx + 80, cy + 80], fill=(20, 16, 13))
    c = S // 2
    d.ellipse([c - 190, c - 190, c + 190, c + 190], outline=(122, 75, 38), width=10)
    pts = [(0, 0, (194, 59, 59))]
    for k in range(6): pts.append((70 * math.cos(k * math.pi / 3), 70 * math.sin(k * math.pi / 3), (244, 233, 208) if k % 2 == 0 else (42, 38, 35)))
    for k in range(12): pts.append((140 * math.cos(k * math.pi / 6), 140 * math.sin(k * math.pi / 6), (244, 233, 208) if k % 2 == 0 else (42, 38, 35)))
    for dx, dy, col in pts:
        d.ellipse([c + dx - 33 + 5, c + dy - 33 + 9, c + dx + 33 + 5, c + dy + 33 + 9], fill=(0, 0, 0, 70))
        d.ellipse([c + dx - 33, c + dy - 33, c + dx + 33, c + dy + 33], fill=col, outline=tuple(max(0, v - 60) for v in col), width=5)
        d.ellipse([c + dx - 18, c + dy - 22, c + dx - 4, c + dy - 8], fill=(255, 255, 255, 90))
    sy = S - i - 150
    d.ellipse([c - 52 + 6, sy - 52 + 10, c + 52 + 6, sy + 52 + 10], fill=(0, 0, 0, 80))
    d.ellipse([c - 52, sy - 52, c + 52, sy + 52], fill=(31, 163, 160), outline=(14, 111, 109), width=8)
    d.ellipse([c - 28, sy - 28, c + 28, sy + 28], outline=(255, 255, 255, 170), width=6)
    return im.resize((size, size), Image.LANCZOS)
# Play store icon (square, opaque corners are fine)
board(512, 0.0, (31, 26, 22, 255)).convert("RGB").save(f"{R}/store/icon-512.png")
# adaptive foreground: art inside the 66% safe zone of a 432 canvas
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0)); fg.paste(board(280), (76, 76), board(280)); fg.save(f"{R}/app/src/main/res/drawable-nodpi/ic_launcher_foreground.png")
for name, px in [("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]:
    board(px, 0.0, (31, 26, 22, 255)).save(f"{R}/app/src/main/res/{name}/ic_launcher.png")
# feature graphic 1024x500
fgm = Image.new("RGB", (1024, 500), (31, 26, 22)); b = board(400); fgm.paste(b, (560, 50), b)
d = ImageDraw.Draw(fgm)
from PIL import ImageFont
try: f1 = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 96); f2 = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", 38)
except Exception: f1 = f2 = ImageFont.load_default()
d.text((60, 150), "CARROM", font=f1, fill=(244, 233, 208)); d.text((64, 270), "Flick. Aim. Pocket.", font=f2, fill=(205, 190, 159))
d.rounded_rectangle([60, 340, 330, 400], radius=30, fill=(31, 163, 160)); d.text((100, 349), "Vs Computer", font=f2, fill=(11, 31, 30))
fgm.save(f"{R}/store/feature-graphic.png")
