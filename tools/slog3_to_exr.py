"""Decode tagged OMT S-Log3 MOV/TIFF into linear Rec.709 D65 FLOAT EXR, without a display LUT.

Requires numpy, OpenEXR 3.3+, tifffile and ffmpeg/ffprobe. The output directory must be new.
"""
import argparse
from fractions import Fraction
import json
from pathlib import Path
import subprocess
import numpy as np
import OpenEXR
import tifffile

D65 = (.3127, .3290)
REC709 = (.64, .33, .30, .60, .15, .06)
GAMUT = {
    "SLog3_SGamut3Cine": (.766,.275,.225,.800,.089,-.087),
    "SLog3Wide": (.730,.280,.140,.855,.100,-.050),
}


def to_xyz(xy):
    x,y = np.array(xy).reshape(3,2).T
    matrix = np.array([x,y,1-x-y])
    white = np.array([*D65,1-sum(D65)])/D65[1]
    return matrix*np.linalg.solve(matrix,white)


def linear(codes, profile):
    if profile not in GAMUT:
        raise ValueError("Expected a tagged OMT S-Log3 recording")
    # Preserve negative excursions and highlights. No white balance or tone mapping here.
    toe = 171.2102946929
    decoded = np.where(codes<toe, (codes-95)*(.01125/(toe-95)),
                       .19*np.power(10.,(codes-420)/261.5)-.01)
    matrix = np.linalg.solve(to_xyz(REC709),to_xyz(GAMUT[profile]))
    return decoded @ matrix.T.astype(np.float32)


def unpack(data, width, height):
    # Undo pair-centered chroma averaging by linear interpolation, retaining video headroom.
    samples = np.frombuffer(data,dtype="<u2").astype(np.float32)
    y,cb,cr = np.split(samples,[width*height,3*width*height//2])
    y = y.reshape(height,width)

    def expand(c):
        c = (c.reshape(height,-1)-512)*(876/896)
        out = np.repeat(c,2,axis=1)
        d = .25*(c[:,1:]-c[:,:-1])
        out[:,1:-1:2] += d
        out[:,2::2] -= d
        return out

    b = y+2*(1-.0722)*expand(cb)
    r = y+2*(1-.2126)*expand(cr)
    g = (y-.2126*r-.0722*b)/.7152
    return np.stack((r,g,b),axis=2)


def save(path, pixels, profile, rate=None):
    header = {"chromaticities": REC709+D65, "comments": "OMT linear Rec.709 D65 from "+profile,
              "compression": OpenEXR.ZIP_COMPRESSION}
    if rate is not None:
        header["framesPerSecond"] = rate
    with OpenEXR.File(header,{"RGB":np.ascontiguousarray(pixels,dtype=np.float32)}) as image:
        image.write(str(path))


def convert(source, target):
    if source.suffix.lower() in (".tif",".tiff"):
        with tifffile.TiffFile(source) as f:
            page = f.pages[0]
            tags = page.description.split()
            if len(tags)<3 or tags[:2]!=["OMT","Code1023"] or page.bitspersample!=16:
                raise ValueError("Expected OMT 1.3.1+ Log TIFF")
            profile = tags[2]
            pixels = linear(page.asarray().astype(np.float32)*(1023/65535),profile)
            target.mkdir(parents=True)
            save(target/"000000.exr",pixels,profile)
        return 1
    info = json.loads(subprocess.check_output(["ffprobe","-v","error","-protocol_whitelist","file",
                      "-select_streams","v:0","-show_streams","-show_format","-of","json",str(source)]))
    stream, = info["streams"]
    profile = info["format"].get("tags",{}).get("omt_profile")
    if (profile not in GAMUT or stream["pix_fmt"]!="yuv422p10le" or stream.get("color_space")!="bt709"
            or stream["codec_tag_string"]!="apch"):
        raise ValueError("Expected an OMT 1.3.1+ S-Log3 ProRes 422 HQ movie")
    w,h = stream["width"],stream["height"]
    rate = Fraction(stream["avg_frame_rate"])
    target.mkdir(parents=True)
    cmd = ["ffmpeg","-nostdin","-v","error","-xerror","-protocol_whitelist","file","-i",str(source),
           "-map","0:v:0","-fps_mode","passthrough","-pix_fmt","yuv422p10le","-f","rawvideo","-"]
    count = 0
    with subprocess.Popen(cmd,stdout=subprocess.PIPE) as decoder:
        while True:
            data = decoder.stdout.read(4*w*h)
            if not data:
                break
            if len(data)!=4*w*h:
                raise IOError("Truncated frame")
            save(target/f"{count:06d}.exr",linear(unpack(data,w,h),profile),profile,rate)
            count += 1
        if decoder.wait() or not count or count!=int(stream.get("nb_frames",count)):
            raise IOError("Incomplete decode")
    return count


if __name__=="__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source",type=Path)
    parser.add_argument("target",type=Path)
    args = parser.parse_args()
    print(convert(args.source,args.target),"linear EXR frame(s)")
