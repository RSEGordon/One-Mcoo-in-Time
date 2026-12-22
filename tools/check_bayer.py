"""Check CameraRegression's CFA chart with independent TIFF and LibRaw readers.

Run with Python, numpy, tifffile and rawpy after the Gradle check task.
Optional extra arguments are directories of isolated in-game photographs.
"""
from pathlib import Path
import sys

import numpy as np
import rawpy
import tifffile


def verify(path):
    with tifffile.TiffFile(path) as tiff:
        root = tiff.pages[0]
        raw = root.pages[0]
        if raw.photometric.name == 'LINEAR_RAW':
            assert raw.samplesperpixel == 3
            return None
        assert raw.photometric.name == 'CFA' and raw.samplesperpixel == 1
        assert raw.tags[33421].value == (2, 2)
        assert bytes(raw.tags[33422].value) == bytes((0, 1, 1, 2))
        assert root.tags[50721].count == 9 and root.tags[50728].count == 3
        assert root.tags[50778].value == 21
        mosaic = raw.asarray()
        assert mosaic.ndim == 2 and mosaic.dtype == np.uint16 and mosaic.max() <= 16383
    with rawpy.imread(str(path)) as decoded:
        assert decoded.black_level_per_channel == [512] * 4 and decoded.white_level == 16383
        np.testing.assert_array_equal(decoded.raw_image, mosaic)
        assert bytes(decoded.color_desc[c] for c in decoded.raw_pattern.flat) == b'RGGB'
        image = decoded.postprocess(use_camera_wb=True, output_bps=16)
        assert image.shape == (*mosaic.shape, 3)
        print(path.name, mosaic.shape, 'codes', mosaic.min(), mosaic.max())
        if path.name == 'chart-5600.dng':
            mid = image[50:170, 130:190].mean((0, 1))
            assert np.ptp(mid) < .02 * mid.mean()
            assert image[30, 40, 0] > image[30, 40, 2] and image[-30, 40, 0] < image[-30, 40, 2]
    return mosaic


if __name__ == '__main__':
    base = Path('build/raw-check')
    assert verify(base / 'linear.dng') is None
    neutral = verify(base / 'chart-5600.dng')
    for k in (2000, 3800, 12000):
        # White balance may affect tags and embedded previews, never the photosite codes.
        np.testing.assert_array_equal(verify(base / f'chart-{k}.dng'), neutral)
    for directory in sys.argv[1:]:
        files = sorted(Path(directory).glob('*.dng'))
        assert files, directory
        for file in files:
            verify(file)
