"""word then derivative crops (a word, one word space, then y with primes). mixed text+math crops for the in-app reader. writes pgm + meta.json (exp = the math only). usage: gen_mixed.py OUTDIR"""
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
P = chr(39)
DM = ["y3+3y2-4y=0", "y2+y=0", "y3-y1=0", "y2+2y1+y=0", "y3+y2+y1+y=0", "y2-6y1+9y=0", "y1+y=0", "y3=y", "y2=4y", "y3-3y2+3y1-y=0"]
def pr(m):
    for k in '321': m = m.replace('y' + k, 'y' + P * int(k))
    return m
WD = ["Solve", "Find", "Show", "Solve:", "Evaluate", "Determine"]
meta = []; i = 0
for m in DM:
    m = pr(m)
    for fi, fnt in enumerate(FONTS):
        for w in (WD[:4] if fi == 0 else WD[2:]):
            sz = rng.choice([30, 36]); t = run(w, fnt, sz); mi = run(m, fnt, sz)
            im = paste_line([t, mi], rng.choice([8, 10, 12]))
            write_pgm(im, '%s/%03d.pgm' % (out, i)); meta.append({'i': i, 'exp': m, 'kind': 'en', 'font': fi}); i += 1
json.dump(meta, open(out + '/meta.json', 'w'))
print(len(meta), 'crops', out)
