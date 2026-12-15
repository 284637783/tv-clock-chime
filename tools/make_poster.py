# -*- coding: utf-8 -*-
"""
电视报时 · 微信宣传贴图（本地精确排版）
3:4 竖版 1080x1440，近黑底 + 暖橙点缀，真机截图零乱码。
"""
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = "E:\\MiniMaxCode\\红米电视报时app"
DIAG = ROOT + "\\diagnostics"
RES = ROOT + "\\app\\src\\main\\res"
OUTDIR = ROOT + "\\preview"

W, H = 1080, 1440
M = 72                       # 左右安全边距
CW = W - 2 * M               # 内容宽度 936

ORANGE = (255, 140, 46)
ORANGE_SOFT = (255, 162, 74)
WHITE = (246, 248, 251)
GREY = (152, 162, 180)
DIM = (108, 118, 138)
LINE = (40, 46, 62)

F_REG = "C:\\Windows\\Fonts\\msyh.ttc"
F_BOLD = "C:\\Windows\\Fonts\\msyhbd.ttc"


def f(size, bold=False):
    return ImageFont.truetype(F_BOLD if bold else F_REG, size, index=0)


def measure(d, s, fnt):
    b = d.textbbox((0, 0), s, font=fnt)
    return b[2] - b[0]


def ctext(d, cx, y, s, fnt, fill):
    d.text((cx - measure(d, s, fnt) / 2, y), s, font=fnt, fill=fill)


def rounded_paste(base, im, xy, radius):
    """把 im 以圆角贴到 base 的 xy 位置"""
    x, y = xy
    w, h = im.size
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1], radius=radius, fill=255)
    base.paste(im, (x, y), mask)


def build_bg():
    top = np.array([22, 27, 42], dtype=np.float64)
    bot = np.array([7, 9, 15], dtype=np.float64)
    ramp = np.linspace(0, 1, H)[:, None]
    grad = top[None, None, :] * (1 - ramp[:, :, None]) + bot[None, None, :] * ramp[:, :, None]
    grad = np.repeat(grad, W, axis=1)

    yy, xx = np.mgrid[0:H, 0:W]
    for (cx, cy, rad, amt) in ((900, 60, 640, 0.30), (140, 1360, 540, 0.13)):
        d = np.sqrt(((xx - cx) ** 2 + (yy - cy) ** 2) / rad)
        g = np.clip(1 - d, 0, 1) ** 2 * amt
        glow = np.array([255, 132, 40], dtype=np.float64)
        grad = grad * (1 - g[:, :, None]) + glow[None, None, :] * g[:, :, None]
    return Image.fromarray(grad.clip(0, 255).astype(np.uint8))


img = build_bg().convert("RGB")
d = ImageDraw.Draw(img)

# ---------------------------------------------------------------- 素材
icon = Image.open(RES + "\\mipmap-xxxhdpi\\ic_launcher.png").convert("RGB")
ov = Image.open(DIAG + "\\t17-overlay-12h.png").convert("RGB")
st = Image.open(DIAG + "\\t15-nav2.png").convert("RGB")

# 大时钟裁切（上午10:36 + 日期）
clock_crop = ov.crop((400, 280, 1520, 680))          # 1120x400

# 设置页第一行：报时显示画面 → 关（只出声）  （第二行橙色按钮被屏幕底边截断，不用）
bg_px = st.getpixel((20, 900))[:3]
lab_crop = st.crop((112, 876, 399, 928))             # 287x52  文字
btn_crop = st.crop((1364, 852, 1811, 956)).copy()    # 447x104 完整按钮（上下圆角都在内）

# 抹掉真机截图按钮内部的灰色划痕（左右两处，均不含文字）
fill_px = st.getpixel((1400, 866))[:3]
bar = np.asarray(btn_crop).astype(int)
for (bx0, bx1) in ((8, 42), (328, 382)):           # 按钮内左段 / 右段（相对左边 1364）
    reg = bar[18:80, bx0:bx1]
    dev = np.abs(reg - np.array(fill_px)).max(axis=2)
    ys, xs = np.where(dev > 5)
    for yy, xx in zip(ys, xs):
        btn_crop.putpixel((int(xx) + bx0, int(yy) + 18), fill_px)
print("erased dashes:", len(ys))

row_h = max(lab_crop.height, btn_crop.height)
row_w = lab_crop.width + 56 + btn_crop.width
row = Image.new("RGB", (row_w, row_h), bg_px)
row.paste(lab_crop, (0, (row_h - lab_crop.height) // 2))
row.paste(btn_crop, (lab_crop.width + 56, (row_h - btn_crop.height) // 2))

# ---------------------------------------------------------------- 顶部
icon_s = 112
rounded_paste(img, icon.resize((icon_s, icon_s), Image.LANCZOS), (M, 88), 26)
d.rounded_rectangle([M, 88, M + icon_s, 88 + icon_s], radius=26,
                    outline=(72, 82, 104), width=2)

TX = M + icon_s + 30
d.text((TX, 144), "电视报时", font=f(92, True), fill=WHITE, anchor="lm")
d.text((TX, 212), "小米 / 红米电视 · 整点自动报时", font=f(32), fill=GREY, anchor="lm")

tag_f = f(24)
tag_w = measure(d, "Android TV", tag_f) + 38
tag_x = W - M - tag_w
d.rounded_rectangle([tag_x, 124, tag_x + tag_w, 166], radius=21,
                    fill=(40, 26, 12), outline=(96, 62, 24), width=2)
ctext(d, tag_x + tag_w / 2, 134, "Android TV", tag_f, ORANGE_SOFT)

d.line([M, 272, W - M, 272], fill=LINE, width=2)

# ---------------------------------------------------------------- 主图（报时画面）
hero_y = 296
inner_w = CW - 40
hero_img_h = int(round(inner_w * clock_crop.height / clock_crop.width))
cap_f = f(23)
hero_h = hero_img_h + 40 + 40          # 上下留白 + 说明文字行
rounded_paste(img, clock_crop.resize((inner_w, hero_img_h), Image.LANCZOS),
              (M + 20, hero_y + 20), 16)
d.rounded_rectangle([M, hero_y, M + CW, hero_y + hero_h], radius=24,
                    outline=(54, 62, 82), width=2)
ctext(d, W / 2, hero_y + 20 + hero_img_h + 12, "真机实拍 · 12 小时制报时画面", cap_f, (146, 156, 174))

# ---------------------------------------------------------------- 设置页片段
s_y = hero_y + hero_h + 26
pad = 24
cap_f = f(22)
cap_h = 30
s_h = row_h + pad + 12 + cap_h + pad
d.rounded_rectangle([M, s_y, M + CW, s_y + s_h], radius=24, fill=bg_px,
                    outline=(54, 62, 82), width=2)
rounded_paste(img, row, (int(M + (CW - row_w) / 2), int(s_y + pad)), 14)
ctext(d, W / 2, s_y + pad + row_h + 12, "真机设置页：报时显示画面 → 开（显示时间）", cap_f, (132, 142, 160))

# ---------------------------------------------------------------- 卖点
bullets = [
    "待机整点自动报时，熄屏也会自动点亮屏幕",
    "语音播报「现在时间十点三十分」",
    "24 / 12 小时制可切换，含上午 下午 晚上",
    "免打扰时段，夜里不打扰",
    "完全离线，不用联网、不用账号",
]
by = s_y + s_h + 48
bh = 58
for i, t in enumerate(bullets):
    y = by + i * bh
    cy = y + 18
    d.ellipse([M + 2, cy - 9, M + 20, cy + 9], fill=ORANGE)
    d.text((M + 42, y), t, font=f(31), fill=(228, 234, 244), anchor="lm")

# ---------------------------------------------------------------- 页脚
f_y = H - 190
d.line([M, f_y, W - M, f_y], fill=LINE, width=2)
ctext(d, W / 2, f_y + 32, "适用于小米 / 红米电视（Android TV 6.0 及以上）", f(26), DIM)
ctext(d, W / 2, f_y + 72, "电视报时 · 让电视整点自己报时间", f(22), (88, 96, 114))

OUTDIR = OUTDIR
import os
os.makedirs(OUTDIR, exist_ok=True)
out = OUTDIR + "\\wechat-poster.png"
img.save(out, "PNG")
print("saved:", out, img.size)
img.save(OUTDIR + "\\wechat-poster.jpg", "JPEG", quality=94)
print("saved jpg:", OUTDIR + "\\wechat-poster.jpg")
print("bg_px:", bg_px, "row:", row.size, "hero_h:", hero_h, "s_h:", s_h)
