"""Check audio-enabled regular recordings. Requires FFmpeg / ffprobe on PATH."""
import argparse
import json
from pathlib import Path
import subprocess
from array import array


def validate(path):
    streams = json.loads(subprocess.check_output([
        'ffprobe', '-v', 'error', '-show_streams', '-of', 'json', str(path)
    ]))['streams']
    video, = [s for s in streams if s['codec_type'] == 'video']
    audio, = [s for s in streams if s['codec_type'] == 'audio']
    expected = ('prores', 'pcm_s16le') if path.suffix == '.mov' else ('h264', 'aac')
    assert (video['codec_name'], audio['codec_name']) == expected
    assert int(audio['sample_rate']) == 48000 and audio['channels'] == 2
    num, den = map(int, video['avg_frame_rate'].split('/'))
    difference = abs(float(video['duration'])-float(audio['duration']))
    assert difference <= den/num, 'A/V duration mismatch'
    # A container can have a valid audio stream containing only silence.
    data = subprocess.check_output(['ffmpeg', '-v', 'error', '-i', str(path), '-t', '10', '-vn', '-f', 's16le', '-'])
    peak = max(map(abs, array('h', data)))
    assert peak > 16, 'No audible samples in the first ten seconds'
    print(path.name, video['nb_frames'], 'frames', expected, f'peak {peak}, duration delta {difference*1000:.2f} ms')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('movies', type=Path, nargs='+')
    for movie in parser.parse_args().movies:
        validate(movie)
