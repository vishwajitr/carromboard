"""Generates launcher icon, Play icon, feature graphic and framed screenshots.
Run: python3 tools/gen_icon.py   (raw device screenshots live in store/raw/)"""
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import math, os
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
BOLD = "/System/Library/Fonts/Helvetica.ttc"
def font(sz, idx=1):
    try: return ImageFont.truetype(BOLD, sz, index=idx)
    except Exception: return ImageFont.load_default()
def lerp(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))
def vgrad(w, h, top, bot):
    g = Image.new("RGB", (1, h)); [g.putpixel((0, y), lerp(top, bot, y / (h - 1))) for y in range(h)]
    return g.resize((w, h))
def diag(w, h, c1, c2):
    g = Image.linear_gradient("L").resize((w, h)).rotate(0)
    return Image.composite(Image.new("RGB", (w, h), c2), Image.new("RGB", (w, h), c1), g)
def ball(im, cx, cy, r, base, edge, shadow=True):
    if shadow:
        sh = Image.new("RGBA", im.size, (0, 0, 0, 0)); ImageDraw.Draw(sh).ellipse([cx - r + r * .12, cy - r + r * .25, cx + r + r * .12, cy + r + r * .25], fill=(0, 0, 0, 110))
        im.alpha_composite(sh.filter(ImageFilter.GaussianBlur(r * .18)))
    d = ImageDraw.Draw(im); d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=edge)
    ri = r * .93; light = lerp(base, (255, 255, 255), .45)
    n = int(ri)
    for k in range(n):
        t = k / n; rr = ri * (1 - t); ox = -ri * .28 * t; oy = -ri * .28 * t
        d.ellipse([cx + ox - rr, cy + oy - rr, cx + ox + rr, cy + oy + rr], fill=lerp(base, light, t ** 1.6))
    d.ellipse([cx - r * .6, cy - r * .6, cx + r * .6, cy + r * .6], outline=lerp(edge, base, .35), width=max(2, int(r * .07)))
    hl = Image.new("RGBA", im.size, (0, 0, 0, 0)); ImageDraw.Draw(hl).ellipse([cx - r * .55, cy - r * .62, cx - r * .15, cy - r * .3], fill=(255, 255, 255, 120))
    im.alpha_composite(hl.filter(ImageFilter.GaussianBlur(r * .06)))
W, K, Q, T = ((250, 240, 215), (122, 92, 52)), ((52, 47, 44), (13, 11, 10)), ((200, 62, 62), (126, 31, 31)), ((47, 128, 237), (23, 78, 166))
NAVY, BLUE, ACC1, ACC2 = (8, 22, 52), (23, 69, 143), (79, 179, 255), (30, 95, 216)   # app's Blue theme
INK, RED = (27, 20, 16), (192, 51, 44)
def cluster(coins=True):
    out = [(0, 0, Q)]
    for k in range(6): out.append((70 * math.cos(k * math.pi / 3), 70 * math.sin(k * math.pi / 3), W if k % 2 == 0 else K))
    for k in range(12): out.append((140 * math.cos(k * math.pi / 6), 140 * math.sin(k * math.pi / 6), W if k % 2 == 0 else K))
    return out
def board(S, spread=None, striker=True, full=False):
    """Board art on an S x S RGBA canvas. spread: list of (x,y,col) in 0-1000 coords instead of the opening cluster."""
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); d = ImageDraw.Draw(im); u = S / 1000
    d.rounded_rectangle([0, 0, S, S], radius=int(S * .1), fill=(70, 42, 24))
    fr = vgrad(S, S, (38, 35, 34), (10, 9, 8)); m = Image.new("L", (S, S), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, S, S], radius=int(S * .1), fill=255); im.paste(fr, (0, 0), m)
    i = int(S * .075); sf = diag(S - 2 * i, S - 2 * i, (241, 221, 187), (226, 199, 155)); im.paste(sf, (i, i))
    d = ImageDraw.Draw(im); d.rectangle([i, i, S - i, S - i], outline=(0, 0, 0), width=max(2, int(S * .006)))
    for k in range(1, 12): x = i + (S - 2 * i) * k / 12; d.line([x, i, x + S * .01, S - i], fill=(222, 196, 152), width=max(1, int(S * .002)))   # birch grain
    c = S // 2; lw = max(3, int(S * .004)); lc = INK
    for rr in (126, 118): d.ellipse([c - rr * u, c - rr * u, c + rr * u, c + rr * u], outline=lc, width=lw)
    for y in (S * .22, S * .78):
        d.line([S * .24, y - 26 * u, S * .76, y - 26 * u], fill=lc, width=lw * 2)
        d.line([S * .24, y + 26 * u, S * .76, y + 26 * u], fill=lc, width=lw)
        for x in (S * .24, S * .76): d.ellipse([x - 26 * u, y - 26 * u, x + 26 * u, y + 26 * u], fill=INK); d.ellipse([x - 18 * u, y - 18 * u, x + 18 * u, y + 18 * u], fill=RED)
    for cx, cy in [(i, i), (S - i, i), (i, S - i), (S - i, S - i)]:
        pr = int(S * .062)
        for k in range(pr, 0, -2): d.ellipse([cx - k, cy - k, cx + k, cy + k], fill=lerp((110, 14, 19), (207, 51, 58), (k / pr) ** 2))
        d.ellipse([cx - pr, cy - pr, cx + pr, cy + pr], outline=(42, 13, 13), width=lw + 1)
    pts = spread if spread is not None else [(c + dx * u, c + dy * u, col) for dx, dy, col in cluster()]
    if spread is not None: pts = [(x * u, y * u, col) for x, y, col in spread]
    for x, y, col in pts: ball(im, x, y, 33 * u, col[0], col[1])
    if striker: ball(im, c, S * .78, 52 * u, T[0], T[1])
    return im
def tight(S):
    """Icon art: zoomed-in board centre so the coins read at 48px."""
    big = board(S * 2); cut = int(S * .4)
    return big.crop((cut, cut + int(S * .22), S * 2 - cut, S * 2 - cut + int(S * .22))).resize((S, S), Image.LANCZOS)
def shadowed(im, canvas, xy, blur=30, alpha=150, off=(0, 18)):
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0)); a = im.split()[-1].point(lambda v: v * alpha // 255)
    sh.paste((0, 0, 0, 255), (xy[0] + off[0], xy[1] + off[1]), a); canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(blur))); canvas.alpha_composite(im, xy)
# --- Play icon (full-bleed, store masks it) + adaptive launcher
ico = vgrad(1024, 1024, NAVY, BLUE).convert("RGBA"); ico.alpha_composite(tight(1024)); ico = ico.resize((512, 512), Image.LANCZOS); ico.convert("RGB").save(f"{R}/store/icon-512.png")
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0)); a = tight(280); fg.alpha_composite(a, (76, 76)); fg.save(f"{R}/app/src/main/res/drawable-nodpi/ic_launcher_foreground.png")
for name, px in [("mipmap-xxhdpi", 144), ("mipmap-xxxhdpi", 192)]: ico.resize((px, px), Image.LANCZOS).save(f"{R}/app/src/main/res/{name}/ic_launcher.png")
# --- feature graphic 1024x500 (drawn at 2x)
FW, FH = 2048, 1000
fgm = vgrad(FW, FH, BLUE, NAVY).convert("RGBA")
glow = Image.new("RGBA", (FW, FH), (0, 0, 0, 0)); ImageDraw.Draw(glow).ellipse([1050, 50, 2000, 950], fill=ACC1 + (80,)); fgm.alpha_composite(glow.filter(ImageFilter.GaussianBlur(120)))
mid = [(500, 500, Q), (430, 420, W), (570, 430, K), (610, 560, W), (470, 600, K), (350, 520, K), (700, 400, W), (300, 330, W), (660, 300, K), (560, 690, W), (240, 600, K), (780, 590, K), (420, 250, W), (820, 280, W)]
b = Image.open(f"{R}/store/raw/board.png").convert("RGBA").resize((760, 760), Image.LANCZOS).rotate(-8, resample=Image.BICUBIC, expand=True)   # in-game board
shadowed(b, fgm, (1120, 120), blur=36, alpha=190, off=(0, 28))
d = ImageDraw.Draw(fgm); d.text((120, 300), "CARROM", font=font(200), fill=(244, 233, 208)); d.text((128, 560), "Flick. Aim. Pocket.", font=font(84, 0), fill=(169, 196, 234))
pill = Image.new("RGBA", (840, 130)); pill.paste(Image.linear_gradient("L").rotate(90).resize((840, 130)).point(lambda v: 255 - v).convert("RGB"), (0, 0))
btn = Image.composite(Image.new("RGB", (840, 130), ACC2), Image.new("RGB", (840, 130), ACC1), pill.convert("L")); m2 = Image.new("L", (840, 130), 0); ImageDraw.Draw(m2).rounded_rectangle([0, 0, 840, 130], radius=65, fill=255)
fgm.paste(btn, (120, 720), m2); d = ImageDraw.Draw(fgm); d.text((540, 785), "4 modes \u00b7 6 themes \u00b7 vs Computer", font=font(46), fill=(255, 255, 255), anchor="mm")
fgm.convert("RGB").resize((1024, 500), Image.LANCZOS).save(f"{R}/store/feature-graphic.png")
# --- framed phone screenshots 1080x1920
caps = {"1-menu": ("Time Trial, Challenge,", "Practice and more"), "2-game": ("Play the computer", "or a friend"), "3-shot": ("Aim, flick,", "pocket the queen"), "4-settings": ("Six colour themes,", "ten strikers")}
for name, (l1, l2) in caps.items():
    src = Image.open(f"{R}/store/raw/{name}.png").convert("RGB"); w = 760; h = int(src.height * w / src.width); src = src.resize((w, h), Image.LANCZOS)
    cv = vgrad(1080, 1920, BLUE, NAVY).convert("RGBA")
    g2 = Image.new("RGBA", cv.size, (0, 0, 0, 0)); ImageDraw.Draw(g2).ellipse([140, 700, 940, 1500], fill=ACC1 + (60,)); cv.alpha_composite(g2.filter(ImageFilter.GaussianBlur(140)))
    m = Image.new("L", (w, h), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, w, h], radius=56, fill=255); ph = Image.new("RGBA", (w, h)); ph.paste(src, (0, 0)); ph.putalpha(m)
    fr = Image.new("RGBA", (w + 24, h + 24), (0, 0, 0, 0)); ImageDraw.Draw(fr).rounded_rectangle([0, 0, w + 24, h + 24], radius=68, fill=(4, 10, 24)); fr.alpha_composite(ph, (12, 12))
    shadowed(fr, cv, ((1080 - w - 24) // 2, 330), blur=40, alpha=200)
    d = ImageDraw.Draw(cv); d.text((540, 120), l1, font=font(92), fill=(244, 233, 208), anchor="mm"); d.text((540, 230), l2, font=font(92), fill=ACC1, anchor="mm")
    cv.convert("RGB").save(f"{R}/store/screenshots/{name}.png")
