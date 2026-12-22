"""Fit one-metre bar boundaries in the FieldTest screenshots (Python, NumPy, OpenCV)."""
import argparse
from pathlib import Path
import cv2
import numpy as np


def fit(image, visible, fish):
    h, w = image.shape
    line = np.median(image[h // 2 - 4:h // 2 + 5], axis=0).astype(float)
    # Independently measure the pitch from all contrast transitions. A free
    # intercept accounts for sub-pixel shifts from TAA and the camera's yaw.
    margin = int(w / 2 - visible * (.29 if fish else .47))
    line = line[margin:w-margin]
    lo, hi = np.percentile(line, [2, 98])
    threshold = (lo + hi) * .5
    edges = np.flatnonzero((line[:-1] < threshold) != (line[1:] < threshold))
    if len(edges) < 2 or hi - lo < 5:
        return float('nan'), 0
    b = edges + (threshold - line[edges]) / (line[edges+1] - line[edges])
    if len(edges)==2:
        # With only one visible bar, field falloff can shift an absolute
        # brightness threshold. Locate the strongest local gradient on each side.
        gradient = np.abs(np.diff(line))
        b = np.array([start+gradient[start:stop].argmax() for start,stop in
                      ((0,len(gradient)//2),(len(gradient)//2,len(gradient)))], dtype=float)
    if fish:
        # Undo radial compression on the horizontal diameter. Report the
        # centre scale only; a fisheye has no uniform metres-per-pixel scale.
        b += margin + .5 - w / 2
        b /= 1 - 2*b*b/(w*w+h*h)
    return np.polyfit(np.arange(len(b)), b, 1)[0], len(b)


def physical(name, ratio, squeeze):
    if name.startswith('GATE-'):
        return dict(XPAN=65, M645=56, M66=56, M67=69, M68=76, M69=84, M612=112, M617=168)[name[5:]]
    if name.startswith('MF'):
        return 56
    if name=='INSTANT':
        return 62
    width,height=36,24
    if name.startswith('PK'):
        width,height=24.9,18.675
    if name.startswith('SENSOR-1'):
        width,height=23.5,23.5/1.5
    if name.startswith('SENSOR-2'):
        width,height=17.3,17.3*.75
    return min(width*squeeze, height*ratio)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder', type=Path, help='isolated game directory with log.txt and screenshots/')
    args = parser.parse_args()
    print('case,mm,plane_mm,ratio,metres,expected_px,measured_px,edges,error_pct,visible_m')
    failures = []
    count = 0
    for row in (args.folder / 'log.txt').read_text(encoding='utf8', errors='replace').splitlines():
        if not row.startswith('FIELD '):
            continue
        name, *words = row.split('FIELD ')[-1].split()
        mm, sensor, squeeze, ratio, fov, expected, x, y, z = map(float, words)
        image = cv2.imdecode(np.fromfile(args.folder / 'screenshots' / ('field-' + name + '.png'), dtype=np.uint8), 0)
        h, w = image.shape
        assert abs(fov - expected) < .001 and abs(x - 1800.5) < .001 and abs(z - 300) < .001
        distance = 340 - z
        visible = min(w, h*ratio)
        if name.startswith(('VIDEO-', 'ANAMORPHIC-')) and (w,h)==(1920,1080):
            visible = {0:1920,1:1920,5:1912,9:1080,13:594}[int(name.split('-')[-1])]
        projected = visible * mm / (distance * physical(name,ratio,squeeze))
        fish = name.startswith('FISH-')
        measured, n = fit(image, visible, fish)
        error = (measured / projected - 1) * 100
        coverage = visible / measured if not fish else float('nan')
        print(f'{name},{mm},{sensor},{ratio},{distance},{projected:.3f},{measured:.3f},{n},{error:.3f},{coverage:.4f}')
        if not abs(error) < 1:
            failures.append(name)
        count += 1
    if count!=119 or failures:
        raise SystemExit(f'{count} samples, invalid or outside 1%: {failures}')


if __name__ == '__main__':
    main()
