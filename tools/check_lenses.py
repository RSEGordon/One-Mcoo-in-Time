"""Check the eight ordered lab shots listed in docs/lens-acceptance.md."""
import sys
from pathlib import Path
import numpy as np
from PIL import Image

expected = [('Noctilux-M', 50, .95), ('Helios 44-2', 58, 2), ('Planar T* AE', 50, 2.8),
            ('CineAlta PK6', 50, 1.8), ('Venus', 50, 2.8)] + [('Axis TS', 24, 3.5)] * 3


def check(folder, first):
    files = sorted(p for p in folder.glob('*.png') if p.stem >= first and '_EDIT_' not in p.stem)[:8]
    if len(files) != 8 or files[0].stem != first:
        raise ValueError('Expected 8 consecutive lab captures')
    frames = []
    for path, (name, focal, aperture) in zip(files, expected):
        with Image.open(path) as im:
            exif = im.getexif().get_ifd(34665)
            if exif[42036] != name or abs(exif[37386]-focal) > .01 or abs(exif[33437]-aperture) > .01:
                raise ValueError(f'{path}: lens metadata mismatch')
            frames.append(np.asarray(im.convert('L'), dtype=np.float32))
    base, shifted, tilted = frames[-3:]
    h, w = base.shape
    # Expected sensor displacement for 4 mm on a 36 mm wide sensor, measured in pixels.
    prediction = w * 4/36
    errors = [np.abs(base[:h-i]-shifted[i:]).mean() for i in range(1, min(h, int(prediction*1.5)))]
    delta = np.argmin(errors)+1
    print(f'8 EXIF records OK; vertical shift: {delta}px (expected {prediction:.2f}); tilt MAE: {np.abs(base-tilted).mean():.2f}')
    if abs(delta-prediction)>3 or np.abs(base-tilted).mean()<1:
        raise ValueError('Check shift and tilt optics')


if __name__ == '__main__':
    check(Path(sys.argv[1]), sys.argv[2])
