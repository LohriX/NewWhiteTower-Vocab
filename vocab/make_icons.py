# -*- coding: utf-8 -*-
"""生成「白塔单词」应用图标：朱红底 + 米白「词」字。"""
import os
from PIL import Image, ImageDraw, ImageFont

RED   = (179, 43, 33, 255)     # #B32B21
PAPER = (253, 252, 249, 255)   # #FDFCF9

FONT = r"C:\Windows\Fonts\simsun.ttc"
ROOT = r"D:\dsh-work\vocab-app\app\res"

def draw_char(size, bg, fg, font_ratio):
    """在 size 画布上画底色 bg + 居中的「词」，字宽占画布 font_ratio。"""
    img = Image.new("RGBA", (size, size), bg)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(FONT, int(size * font_ratio))
    d.text((size / 2.0, size / 2.0), "词", font=font, fill=fg, anchor="mm")
    return img

def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)

# 传统图标：整块朱红 + 米白字
for dens, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    save(draw_char(px, RED, PAPER, 0.62), os.path.join(ROOT, "mipmap-" + dens, "ic_launcher.png"))

# 自适应图标前景层：透明底，字在中央安全区内
for dens, px in [("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)]:
    save(draw_char(px, (0, 0, 0, 0), PAPER, 0.42), os.path.join(ROOT, "mipmap-" + dens, "ic_fg.png"))

print("icons done")
