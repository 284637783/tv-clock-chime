# -*- coding: utf-8 -*-
"""生成应用图标（纯标准库，无第三方依赖）。

输出：
  app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png
  app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_round.png
  app/src/main/res/mipmap-xhdpi/ic_launcher_banner.png
"""
import math
import os
import struct
import zlib

BG = (0x16, 0x20, 0x2B)
RING = (0xE8, 0xEE, 0xF5)
ORANGE = (0xFF, 0x7A, 0x29)
BANNER_BG = (0x0E, 0x13, 0x19)

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'res')


def png_write(path, w, h, pixels):
    raw = bytearray()
    stride = w * 4
    for y in range(h):
        raw.append(0)
        raw += pixels[y * stride:(y + 1) * stride]

    def chunk(tag, data):
        return (struct.pack('>I', len(data)) + tag + data
                + struct.pack('>I', zlib.crc32(tag + data) & 0xffffffff))

    out = b'\x89PNG\r\n\x1a\n'
    out += chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
    out += chunk(b'IDAT', zlib.compress(bytes(raw), 9))
    out += chunk(b'IEND', b'')
    with open(path, 'wb') as f:
        f.write(out)


def sd_round_rect(px, py, half, radius):
    dx = abs(px - 0.5) - (half - radius)
    dy = abs(py - 0.5) - (half - radius)
    outside = math.hypot(max(dx, 0.0), max(dy, 0.0))
    inside = min(max(dx, dy), 0.0)
    return outside + inside - radius


def sample_icon(px, py):
    """返回图标方格内 (x,y in [0,1]) 的颜色 (r,g,b,a)。"""
    if sd_round_rect(px, py, 0.5, 0.22) > 0.0:
        return (0, 0, 0, 0)
    col = BG
    r = math.hypot(px - 0.5, py - 0.5)
    if abs(r - 0.30) <= 0.030:
        col = RING
    if 0.475 <= px <= 0.525 and 0.325 <= py <= 0.52:
        col = RING
    if 0.478 <= py <= 0.522 and 0.50 <= px <= 0.762:
        col = ORANGE
    if r <= 0.048:
        col = ORANGE
    return (col[0], col[1], col[2], 255)


def blend(dst, src, alpha):
    return tuple(int(round(dst[i] * (1 - alpha) + src[i] * alpha)) for i in range(3))


def render_icon(size, ss=3):
    pixels = bytearray(size * size * 4)
    for y in range(size):
        for x in range(size):
            acc = [0.0, 0.0, 0.0, 0.0]
            for sy in range(ss):
                for sx in range(ss):
                    px = (x + (sx + 0.5) / ss) / size
                    py = (y + (sy + 0.5) / ss) / size
                    c = sample_icon(px, py)
                    acc[0] += c[0] * c[3] / 255.0
                    acc[1] += c[1] * c[3] / 255.0
                    acc[2] += c[2] * c[3] / 255.0
                    acc[3] += c[3]
            n = ss * ss
            alpha = acc[3] / n
            if alpha > 0:
                rgb = [acc[0] / (acc[3] / 255.0), acc[1] / (acc[3] / 255.0), acc[2] / (acc[3] / 255.0)]
            else:
                rgb = [0, 0, 0]
            i = (y * size + x) * 4
            pixels[i] = int(max(0, min(255, round(rgb[0]))))
            pixels[i + 1] = int(max(0, min(255, round(rgb[1]))))
            pixels[i + 2] = int(max(0, min(255, round(rgb[2]))))
            pixels[i + 3] = int(max(0, min(255, round(alpha))))
    return pixels


def render_banner(w, h):
    pixels = bytearray(w * h * 4)
    s = 0.40  # 时钟方格半宽（占画面比例）
    for y in range(h):
        for x in range(w):
            fx = (x + 0.5) / w
            fy = (y + 0.5) / h
            ix = (fx - 0.5) / s + 0.5
            iy = (fy - 0.5) / s + 0.5
            if 0.0 <= ix <= 1.0 and 0.0 <= iy <= 1.0:
                c = sample_icon(ix, iy)
                if c[3] > 0:
                    col = blend(BANNER_BG, c[:3], c[3] / 255.0)
                else:
                    col = BANNER_BG
            else:
                col = BANNER_BG
            i = (y * w + x) * 4
            pixels[i] = col[0]
            pixels[i + 1] = col[1]
            pixels[i + 2] = col[2]
            pixels[i + 3] = 255
    return pixels


def main():
    densities = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}
    for name, size in densities.items():
        folder = os.path.abspath(os.path.join(RES, 'mipmap-' + name))
        os.makedirs(folder, exist_ok=True)
        px = render_icon(size)
        png_write(os.path.join(folder, 'ic_launcher.png'), size, size, px)
        png_write(os.path.join(folder, 'ic_launcher_round.png'), size, size, px)
        print('icon', name, size)

    banner_folder = os.path.abspath(os.path.join(RES, 'mipmap-xhdpi'))
    os.makedirs(banner_folder, exist_ok=True)
    png_write(os.path.join(banner_folder, 'ic_launcher_banner.png'), 320, 180, render_banner(320, 180))
    print('banner written')


if __name__ == '__main__':
    main()
