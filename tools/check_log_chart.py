"""Read the actual 10-bit luma/chroma planes after ProRes decoding, without RGB range expansion."""
from pathlib import Path
import argparse
import json
import math
import subprocess

import numpy as np

STEPS = [0, .005625, .01125, .0225, .045, .09, .18, .36, .72, .90, 1.44, 2.88, 5.76, 11.52, 20, 32]


def code(x):
    if x < .01125:
        return 95 + x * (171.2102946929 - 95) / .01125
    return 420 + 261.5 * math.log10((x + .01) / .19)


def verify(path):
    raw = subprocess.check_output(["ffprobe", "-v", "error", "-select_streams", "v:0",
                                   "-show_streams", "-show_format", "-of", "json", str(path)])
    meta = json.loads(raw)
    stream, = meta["streams"]
    movie = path.read_bytes()
    assert b"colrnclc"+bytes([0,2,0,2,0,1]) in movie
    frame = movie.index(b"icpf")
    assert movie[frame+18:frame+21] == bytes([2,2,1])
    tags = meta["format"]["tags"]
    assert stream["color_space"] == "bt709" and stream.get("color_range","unknown") in ("unknown","tv")
    assert all(stream.get(k,"unknown") == "unknown" for k in ("color_transfer","color_primaries"))
    assert tags["omt_profile"] == "SLog3_SGamut3Cine"
    assert tags["omt_transfer"] == "S-Log3" and tags["omt_primaries"] == "S-Gamut3.Cine"
    assert "64-940" in tags["omt_levels"]
    assert stream["codec_tag_string"] == "apch" and stream["pix_fmt"] == "yuv422p10le"
    assert (stream["width"], stream["height"], stream["avg_frame_rate"]) == (512, 128, "24/1")
    data = subprocess.check_output(["ffmpeg", "-v", "error", "-i", str(path),
                                    "-pix_fmt", "yuv422p10le", "-f", "rawvideo", "-"])
    frames = np.frombuffer(data, dtype="<u2").reshape(4, 256, 512)
    patches = frames[:2, :128].reshape(2, 128, 16, 32)[:, 16:-16, :, 8:-8]
    measured = np.median(patches, axis=(0, 1, 3))
    expected = np.array([code(x) for x in STEPS])
    error = np.abs(patches.astype(float) - expected[None, None, :, None])
    chroma = abs(frames[:2, 128:].astype(int) - 512)
    print("source,reference_10bit,decoded_Y")
    for x, ref, y in zip(STEPS, expected, measured):
        print(f"{x},{ref:.3f},{y:.1f}")
    print(f"max Y error {error.max():.3f}, max neutral chroma deviation {chroma.max()}")
    assert error.max() <= 2 and chroma.max() <= 1
    assert np.all(np.diff(measured) > 0)
    colors = np.array([[1,0,0],[0,1,0],[0,0,1],[0,1,1],[1,0,1],[1,1,0],[.18,.09,.045],[.04,.5,2],
                       [4,0,0],[0,4,0],[0,0,4],[0,4,4],[4,0,4],[4,4,0],[32,8,1],[1,8,32]])
    # Independently derive RGB to XYZ matrices from the two sets of xy primaries.
    def matrix(xy):
        cols = np.array([[x,y,1-x-y] for x,y in xy]).T
        return cols * np.linalg.solve(cols, np.array([.3127,.329,.3583])/.329)
    src = matrix([(.64,.33),(.30,.60),(.15,.06)])
    cine = matrix([(.766,.275),(.225,.800),(.089,-.087)])
    values = np.vectorize(code)(colors @ np.linalg.solve(cine,src).T)
    y = values @ [.2126,.7152,.0722]
    cb = 512+(values[:,2]-y)*896/(876*2*(1-.0722))
    cr = 512+(values[:,0]-y)*896/(876*2*(1-.2126))
    planes = frames[2:].reshape(2,-1)
    for label,plane,ref in zip(("Y","Cb","Cr"),np.split(planes,[65536,98304],axis=1),(y,cb,cr)):
        patch = plane.reshape(2,128,16,-1)[:,16:-16,:,4:-4]
        err = np.max(abs(patch.astype(float)-ref[None,None,:,None]))
        print(f"16 color patches, max {label} error {err:.3f}")
        assert err <= 2


def roundtrip(path):
    import tempfile
    import OpenEXR
    from slog3_to_exr import convert
    with tempfile.TemporaryDirectory() as tmp:
        target = Path(tmp)/"linear"
        assert convert(path,target) == 4
        with OpenEXR.File(str(target/"000000.exr")) as exr:
            assert exr.header()["framesPerSecond"] == 24
            levels = exr.channels()["RGB"].pixels[64,16::32]
            np.testing.assert_allclose(levels,np.repeat(np.array(STEPS)[:,None],3,axis=1),rtol=.007,atol=.00005)
            print("EXR gray and highlights",levels[[6,14,15],0])


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("movie", type=Path)
    parser.add_argument("--roundtrip",action="store_true")
    args = parser.parse_args()
    verify(args.movie)
    if args.roundtrip:
        roundtrip(args.movie)
