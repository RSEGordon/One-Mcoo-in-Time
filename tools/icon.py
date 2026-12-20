"""Render the aperture mark at Fabric's 256 px size (requires Pillow)."""
from math import acos, cos, pi, sin
from pathlib import Path
from PIL import Image, ImageDraw

BG, WHITE = '#0f111a', '#fffdf7'
TWILIGHT = ('#38bdf8', '#ffb443', '#ff6b6b')
ROOT = Path(__file__).resolve().parents[1]


def aperture(count=9, radius=33, gap=7):
    scale = 12
    image = Image.new('RGB', (256*scale,)*2, BG)
    draw = ImageDraw.Draw(image)
    step = 2*pi/count
    # Each seam extends one edge of the iris opening to the outer circle.
    offset = acos(radius*cos(step/2)/86) - step/2

    def point(r, angle):
        return tuple(round(scale*(128+r*v)) for v in (cos(angle), sin(angle)))

    seams = []
    for i in range(count):
        start = pi/4 + (i-1.5)*step
        inner = point(radius, start-offset)
        arc = [point(86, start+step*j/100) for j in range(101)]
        draw.polygon([inner, *arc], TWILIGHT[i] if i<3 else WHITE)
        # Continue beyond the rim so the cut meets the curve without a flat tip.
        end = tuple(round(b+.15*(b-a)) for a,b in zip(inner,arc[0]))
        seams.append((inner, end))
    for p, q in seams:
        draw.line((p,q), BG, width=gap*scale)
    opening = radius + gap/(2*cos(step/2))
    draw.polygon([point(opening, pi/4+(i-1.5)*step-offset) for i in range(count)], BG)
    return image.resize((256,256), Image.Resampling.LANCZOS)


if __name__ == '__main__':
    aperture().save(ROOT/'src/main/resources/assets/one_mcoo_in_time/icon.png')
