"""Compare 1280x720 side-on test shots. Usage: python tools/check_motion.py fixed.png pan.png parallel.png"""
import argparse
from pathlib import Path

import cv2
import numpy as np


def edges(path):
    gray = cv2.imread(str(path), cv2.IMREAD_GRAYSCALE)
    if gray is None or gray.shape != (720, 1280):
        raise ValueError(f'Expected a 1280x720 PNG: {path}')
    car = gray[310:438, 455:883]
    posts = gray[90:220, 160:1110]
    return np.array([np.sqrt(np.mean(cv2.Sobel(region, cv2.CV_32F, 1, 0) ** 2))
                     for region in (car, posts)])


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('images', type=Path, nargs=3)
    shots = parser.parse_args().images
    reference = edges(shots[0])
    if np.any(reference == 0):
        parser.error('Reference regions need visible edges')
    for name, path in zip(('Fixed', 'Pan', 'Parallel'), shots):
        car, posts = edges(path) / reference
        print(f'{name}: car {car:.2f}x, posts {posts:.2f}x')
