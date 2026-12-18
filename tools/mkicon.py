#!/usr/bin/env python3
"""Иконка Larp OnePlus: «остров» с обложкой и эквалайзером на красном фоне.
Пишет адаптивную иконку (res/) и SVG-превью из одного описания, чтобы они не расходились."""
import os, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BG = "#D7262E"            # фон
PILL = "#0E0E10"          # капсула
# Капсула внутри безопасной зоны адаптивной иконки (круг Ø66 в центре холста 108).
PX0, PX1, PY0, PY1 = 24.0, 84.0, 41.0, 67.0
ART_C, ART_R = (37.0, 54.0), 8.5
ART_A, ART_B = "#FFB36B", "#FF4F8B"   # «обложка»: тёплый градиент
BARS_X0, BAR_W, BAR_GAP = 49.5, 3.2, 1.9
BAR_H = [7, 13, 19, 11, 16, 8]
BAR_C = ["#FFB36B", "#FF8A73", "#FF5F8F", "#D86BFF", "#8C7CFF", "#5CB8FF"]
CY = 54.0

def rrect(x0, y0, x1, y1, r):
    return (f"M{x0+r:.2f},{y0:.2f}H{x1-r:.2f}A{r:.2f},{r:.2f} 0 0 1 {x1:.2f},{y0+r:.2f}"
            f"V{y1-r:.2f}A{r:.2f},{r:.2f} 0 0 1 {x1-r:.2f},{y1:.2f}H{x0+r:.2f}"
            f"A{r:.2f},{r:.2f} 0 0 1 {x0:.2f},{y1-r:.2f}V{y0+r:.2f}A{r:.2f},{r:.2f} 0 0 1 {x0+r:.2f},{y0:.2f}Z")

def circle(cx, cy, r):
    return f"M{cx-r:.2f},{cy:.2f}A{r:.2f},{r:.2f} 0 1 1 {cx+r:.2f},{cy:.2f}A{r:.2f},{r:.2f} 0 1 1 {cx-r:.2f},{cy:.2f}Z"

pill = rrect(PX0, PY0, PX1, PY1, (PY1 - PY0) / 2)
art = circle(*ART_C, ART_R)
bars = []
for i, h in enumerate(BAR_H):
    x = BARS_X0 + i * (BAR_W + BAR_GAP)
    bars.append((rrect(x, CY - h / 2, x + BAR_W, CY + h / 2, BAR_W / 2), BAR_C[i]))

def vector(mono=False):
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    xmlns:aapt="http://schemas.android.com/aapt"',
           '    android:width="108dp" android:height="108dp"',
           '    android:viewportWidth="108" android:viewportHeight="108">']
    if mono:
        # Тематическая иконка: капсула контуром-заливкой, обложка и полоски вырезаны (evenOdd).
        holes = "".join([art] + [b for b, _ in bars])
        out.append(f'    <path android:fillColor="#FFFFFFFF" android:fillType="evenOdd" android:pathData="{pill}{holes}"/>')
    else:
        out.append(f'    <path android:fillColor="{PILL}" android:pathData="{pill}"/>')
        cx, cy = ART_C
        out += [f'    <path android:pathData="{art}">',
                '        <aapt:attr name="android:fillColor">',
                f'            <gradient android:type="linear" android:startX="{cx-ART_R:.2f}" android:startY="{cy-ART_R:.2f}"'
                f' android:endX="{cx+ART_R:.2f}" android:endY="{cy+ART_R:.2f}"',
                f'                android:startColor="{ART_A}" android:endColor="{ART_B}"/>',
                '        </aapt:attr>', '    </path>']
        for d, c in bars:
            out.append(f'    <path android:fillColor="{c}" android:pathData="{d}"/>')
    out.append('</vector>')
    return "\n".join(out) + "\n"

def svg():
    cx, cy = ART_C
    s = ['<svg xmlns="http://www.w3.org/2000/svg" width="432" height="432" viewBox="0 0 108 108">',
         f'<defs><linearGradient id="a" x1="{cx-ART_R}" y1="{cy-ART_R}" x2="{cx+ART_R}" y2="{cy+ART_R}" gradientUnits="userSpaceOnUse">'
         f'<stop offset="0" stop-color="{ART_A}"/><stop offset="1" stop-color="{ART_B}"/></linearGradient>'
         '<clipPath id="m"><circle cx="54" cy="54" r="54"/></clipPath></defs>',
         f'<g clip-path="url(#m)"><rect width="108" height="108" fill="{BG}"/>',
         f'<path d="{pill}" fill="{PILL}"/><path d="{art}" fill="url(#a)"/>']
    s += [f'<path d="{d}" fill="{c}"/>' for d, c in bars]
    s.append('</g></svg>')
    return "\n".join(s) + "\n"

def write(rel, text):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    open(p, "w").write(text)

write("res/drawable/ic_launcher_fg.xml", vector())
write("res/drawable/ic_launcher_mono.xml", vector(mono=True))
write("res/values/colors.xml", f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_bg">{BG}</color>\n</resources>\n')
write("res/mipmap-anydpi-v26/ic_launcher.xml", '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_bg"/>
    <foreground android:drawable="@drawable/ic_launcher_fg"/>
    <monochrome android:drawable="@drawable/ic_launcher_mono"/>
</adaptive-icon>
''')
out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(ROOT, "icon_preview.svg")
open(out, "w").write(svg())
print("ok", out)
