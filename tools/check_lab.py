"""Check a sequence of PNG+DNG+EXR shots from the optics lab and create a contact sheet.

Usage: python tools/check_lab.py <photo directory> <first shot stem> <output directory>
Requires Python 3.10+, numpy, opencv-python, tifffile, Pillow. Only reads existing captures.
"""
import argparse
import os
from pathlib import Path

os.environ.setdefault('OPENCV_IO_ENABLE_OPENEXR', '1')
import cv2
import numpy as np
from PIL import Image, ImageDraw
import tifffile


def validate(png):
    exr = cv2.imread(str(png.with_suffix('.exr')), cv2.IMREAD_UNCHANGED)
    if exr is None or not np.isfinite(exr).all() or exr.max() <= 0:
        raise ValueError(f'{png}: invalid HDR capture')
    with Image.open(png) as image:
        if image.size != (exr.shape[1], exr.shape[0]):
            raise ValueError(f'{png}: PNG and RAW framing disagree')
        image.verify()
    with tifffile.TiffFile(png.with_suffix('.dng')) as tif:
        n, d = tif.pages[0].tags[50730].value
        step = 2 ** (n/d) / 65535
        rgb = tif.pages[0].pages[0].asarray()
        if rgb.shape != exr.shape:
            raise ValueError(f'{png}: inconsistent dimensions')
        # Bound working memory when checking a 33 MP tiled exposure.
        error = max(np.abs(rgb[y:y+128] * step - exr[y:y+128, :, ::-1]).max()
                    for y in range(0, len(rgb), 128))
        if error > step * .501:
            raise ValueError(f'{png}: DNG/EXR mismatch {error/step} LSB')
    print(f'{png.stem}  {exr.shape[1]}x{exr.shape[0]}  peak={exr.max():.4f}  error={error/step:.4f} LSB')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('photos', type=Path)
    parser.add_argument('first')
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    names = ['Lantern', 'Runway', 'Neon', 'Meadow', 'Glass', 'Forest', 'Chart', 'Apron',
             'Cat eye + black mist', 'Near layer off', 'Near layer on', 'White mist + barrel']
    shots = sorted(p for p in args.photos.glob('*.png') if p.stem >= args.first)[:len(names)]
    if len(shots) < 8 or shots[0].stem != args.first:
        parser.error('Expected the eight lab shots in order, starting with the specified file stem')
    args.output.mkdir(exist_ok=True, parents=True)
    for page, group in enumerate([shots[:8], shots[8:]]):
        if not group:
            continue
        sheet = Image.new('RGB', (1024, 320*((len(group)+1)//2)), '#111317')
        draw = ImageDraw.Draw(sheet)
        for i, png in enumerate(group):
            validate(png)
            x, y = i%2*512, i//2*320
            draw.text((x+8,y+7),names[i+8*page]+'   /   '+png.stem,fill='#ffca74')
            with Image.open(png) as image:
                image.thumbnail((510,288),Image.Resampling.LANCZOS)
                sheet.paste(image,(x,y+26))
        sheet.save(args.output/('scenes.png' if page==0 else 'lenses.png'))


if __name__ == '__main__':
    main()
