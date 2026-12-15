# -*- coding: utf-8 -*-
"""渲染待机报时画面的预览图（与 App 内的配色、字号一致）。

颜色取值与 app/src/main/java/com/tvclock/chime/ClockOverlay.java 相同：
  背景 #000000，时间 #C3CAD2，日期 #76808A，提示 #4E565F
"""
import os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'preview', 'standby-clock-preview.png')

W, H = 1920, 1080
BG = (0, 0, 0)
C_TIME = (0xC3, 0xCA, 0xD2)
C_DATE = (0x76, 0x80, 0x8A)
C_HINT = (0x4E, 0x56, 0x5F)

FONT_DIR = r'C:\Windows\Fonts'


def pick_font(*names):
    for n in names:
        p = os.path.join(FONT_DIR, n)
        if os.path.exists(p):
            return p
    return None


def main():
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    img = Image.new('RGB', (W, H), BG)
    d = ImageDraw.Draw(img)

    light = pick_font('msyhl.ttc', 'msyh.ttc', 'segoeui.ttf')
    regular = pick_font('msyh.ttc', 'simhei.ttf', 'segoeui.ttf')

    f_time = ImageFont.truetype(light, 230)
    f_date = ImageFont.truetype(regular, 62)
    f_hint = ImageFont.truetype(regular, 44)

    def center(text, font, fill, y, dy=0):
        bbox = d.textbbox((0, 0), text, font=font)
        w = bbox[2] - bbox[0]
        h = bbox[3] - bbox[1]
        d.text(((W - w) / 2 - bbox[0], y - bbox[1] + dy), text, font=font, fill=fill)
        return h

    center('22:30', f_time, C_TIME, 330)
    center('2026年12月12日 星期六', f_date, C_DATE, 640)
    center('按任意键关闭', f_hint, C_HINT, 770)

    img.save(OUT)
    print('preview ->', os.path.abspath(OUT))


if __name__ == '__main__':
    main()
