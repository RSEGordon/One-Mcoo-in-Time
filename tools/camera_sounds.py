"""Synthesize the mechanical camera cues. Python 3 + ffmpeg; no sampled recordings."""
from math import exp, pi, sin
from pathlib import Path
from random import Random
import struct
import subprocess

out = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/one_mcoo_in_time/sounds'
out.mkdir(exist_ok=True)
rate = 44100


def render(name, duration, strikes):
    rng = Random(2036)
    signal = [0.] * int(duration * rate)
    for when, freq, gain, decay in strikes:
        start = int(when * rate)
        for i in range(min(len(signal)-start, int(8*decay*rate))):
            t = i/rate
            phase = 2*pi*freq*t
            pulse = .45*sin(phase)+.19*sin(phase*2.37)+.35*rng.uniform(-1,1)
            signal[start+i] += gain*pulse*exp(-t/decay)
    if name == 'eject':
        for i in range(len(signal)):
            t = i/rate
            envelope = max(0,min(1,(t-.055)*16,(.89-t)*14))
            phase = 2*pi*(188*t+23*t*t+.045*sin(41*t))
            signal[i] += envelope*(.11*sin(phase)+.04*sin(phase*4)+.045*rng.uniform(-1,1))
    data = b''.join(struct.pack('<h', round(30000*max(-1,min(1,s)))) for s in signal)
    subprocess.run(['ffmpeg','-v','error','-y','-f','s16le','-ar',str(rate),'-ac','1','-i','-',
                    '-c:a','libvorbis','-q:a','5',str(out/(name+'.ogg'))],input=data,check=True)


if __name__ == '__main__':
    render('mirror',.21,[(0,260,.9,.022),(.008,1520,.7,.009),(.027,494,.4,.014)])
    render('curtain',.16,[(0,1930,.7,.008),(.009,790,.6,.011),(.029,310,.44,.017)])
    render('wind',.44,[(i*.024,1300-27*i,.32,.005) for i in range(13)]+[(.319,412,.79,.015),(.336,1500,.6,.006)])
    render('eject',1.05,[(0,750,.65,.019),(.075,370,.6,.021),(.89,570,.48,.018)])
