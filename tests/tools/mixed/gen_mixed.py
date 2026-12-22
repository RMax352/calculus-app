"""mixed text+math crops for the in-app reader. writes pgm + meta.json (exp = the math only). usage: gen_mixed.py OUTDIR"""
import sys, os, json, random
from PIL import Image, ImageDraw, ImageFont
rng = random.Random(7)
D = '/usr/share/fonts/truetype/dejavu/'
FONTS = [D+'DejaVuSans.ttf', D+'DejaVuSerif.ttf']
AR = ['/usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf', '/usr/share/fonts/truetype/noto/NotoNaskhArabic-Regular.ttf']
AR = [f for f in AR if os.path.exists(f)] or ['/usr/share/fonts/truetype/noto/NotoSansArabic-Condensed.ttf']
MATH = ["y'=2x", "dy/dx=y/x", "y''+4y=0", "y'=3x-5", "2x+3=11", "y'+2y=6", "x*y'=y+1", "sin(x)+cos(x)", "ln(x)=3", "3x-12=0",
        "y''-3y'+2y=0", "dy/dx=2y", "y'=x*y", "x+y=25", "2y'-y=4", "y=3x-2", "(x+1)*y'=y", "y'=5-2y", "dy/dx=x+y", "y'+y=x"]
EN = ["Solve", "Find", "Solve the equation", "Find dy/dx if", "Solve for x", "Show that", "Solve the ODE", "Evaluate"]
ARW = ["حل المعادلة", "أوجد", "حل المعادلة التفاضلية", "أوجد قيمة", "احسب", "أثبت أن"]
def run(txt, font, sz, rtl=False):
    f = ImageFont.truetype(font, sz)
    kw = {'features': ['-liga']}
    try:
        b = f.getbbox(txt, **({'direction': 'rtl'} if rtl else {})); w, h = b[2] + 4, sz * 2
        im = Image.new('L', (w, h), 255); d = ImageDraw.Draw(im)
        d.text((2, 2), txt, font=f, fill=0, **({'direction': 'rtl'} if rtl else {}))
    except Exception as e:
        raise
    return im
def paste_line(parts, gap, mark=None):
    H = max(p.size[1] for p in parts); W = sum(p.size[0] for p in parts) + gap * (len(parts) - 1) + 20
    im = Image.new('L', (W, H + 10), 255); x = 10
    for p in parts:
        im.paste(p, (x, 5)); x += p.size[0] + gap
    return im
def write_pgm(im, path):
    with open(path, 'wb') as f: f.write(b'P5\n%d %d\n255\n' % im.size + im.tobytes())
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
meta = []; i = 0
for kind in ('math', 'en', 'ar'):
    for m in MATH:
        for fi, fnt in enumerate(FONTS):
            sz = rng.choice([30, 36])
            mi = run(m, fnt, sz)
            if kind == 'math': im = mi
            elif kind == 'en':
                t = run(rng.choice(EN), fnt, sz)
                im_order = 'tm' if rng.random() < .7 else 'mt'; im = paste_line([t, mi] if im_order == 'tm' else [mi, t], 24)
            else:
                t = run(rng.choice(ARW), AR[fi % len(AR)], sz, rtl=True)
                im_order = 'tm' if rng.random() < .5 else 'mt'; im = paste_line([t, mi] if im_order == 'tm' else [mi, t], 24)
            mx = None
            if kind != 'math':
                tw = t.size[0]; mw = mi.size[0]
                mx = [10, 10 + mw] if im_order == 'mt' else [10 + tw + 24, 10 + tw + 24 + mw]
            else: mx = [0, im.size[0]]
            write_pgm(im, '%s/%03d.pgm' % (out, i)); meta.append({'i': i, 'exp': m.replace(' ', ''), 'kind': kind, 'font': fi, 'mx': mx}); i += 1
json.dump(meta, open(out + '/meta.json', 'w'))
print(len(meta), 'crops', out)
