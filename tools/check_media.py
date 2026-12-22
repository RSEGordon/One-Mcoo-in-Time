"""Run after the isolated MediaTest. No game or network access required."""
import json
from pathlib import Path
import subprocess
import sys


def info(path):
    raw = subprocess.check_output(['ffprobe', '-v', 'error', '-show_streams', '-show_format',
                                   '-of', 'json', str(path)])
    data = json.loads(raw)
    return next(stream for stream in data['streams'] if stream['codec_type'] == 'video')


def newest(root, pattern):
    return max(root.glob(pattern), key=lambda p: p.stat().st_mtime_ns)


def main(root):
    mov = info(newest(root, 'Videos/*_LogC4.mov'))
    assert mov['profile'] == 'HQ' and mov['pix_fmt'] == 'yuv422p10le'
    raw = info(newest(root, 'Photos/Log/*_LogC4.tif'))
    assert raw['pix_fmt'] in ('rgb48be', 'rgb48le')
    photo = info(newest(root, 'Edits/*.png'))
    assert photo['width'] == photo['height']
    original = info(newest(root, 'Videos/*.mp4'))
    clip = info(newest(root, 'Edits/*.mp4'))
    assert 0 < float(clip['duration']) < float(original['duration'])
    assert info(newest(root, 'Inbox/*.mp4'))['codec_name'] == 'h264'
    print('LogC4 MOV / TIFF, square photo, trimmed MP4, shared video passed')


if __name__ == '__main__':
    main(Path(sys.argv[1]))
