"""Verify the mod's FLOAT EXR, LinearRaw DNG and Log TIFF via independent readers."""
from pathlib import Path
import sys
import numpy as np
import OpenEXR
import tifffile


def compare(path, expected=None):
    with OpenEXR.File(str(path)) as f:
        header = f.header()
        rgb = f.channels()["RGB"].pixels
        assert rgb.dtype == np.float32 and np.isfinite(rgb).all()
        np.testing.assert_allclose(header["chromaticities"], [.64,.33,.30,.60,.15,.06,.3127,.329], atol=1e-7)
        k, tint = map(float, header["omtWhiteBalance"])
        if expected is not None:
            np.testing.assert_array_equal(rgb, expected)
            np.testing.assert_allclose([header["expTime"],header["isoSpeed"],header["aperture"],
                                        header["omtFocalLengthMm"],header["omtExposureBiasEV"]],[1/125,400,4,50,-2/3])
    dng = path.with_suffix(".dng")
    if expected is not None:
        dng = dng.with_name(dng.name.replace("float-","linear-"))
    with tifffile.TiffFile(dng) as f:
        root = f.pages[0]
        raw = root.pages[0]
        assert raw.photometric.name == "LINEAR_RAW" and raw.bitspersample == 16
        assert raw.tags[50717].value == (65535,)*3 and raw.tags[50714].value == (0,)*3
        levels = np.array(root.tags[50728].value).reshape(3,2)
        neutral = 2.**np.array([(5600-k)/3200,tint,(k-5600)/3200])
        np.testing.assert_allclose(levels[:,0]/levels[:,1],neutral/neutral.max(),atol=5.1e-7)
        num, den = root.tags[50730].value
        unit = 2.**(num/den)/65535
        codes = raw.asarray()
        assert codes.shape == rgb.shape and codes.dtype == np.uint16
        err = np.max(np.abs(codes.astype(float)*unit-rgb))
        print(path.name, rgb.shape, "WB", int(k), "max error", err, "LSB", err/unit)
        assert err/unit <= .500001
        return codes


if __name__ == "__main__":
    base = Path("build/raw-check")
    ref = np.empty((48,64,3),dtype=np.float32)
    ref[:24,:,0],ref[24:,:,0],ref[:,:,1] = .72,.09,.18
    ref[:,:32,2],ref[:,32:,2] = .36,20
    codes = compare(base/"float-5600.exr",ref)
    for kelvin in [2000,3800,12000]:
        np.testing.assert_array_equal(compare(base/f"float-{kelvin}.exr",ref),codes)
    with tifffile.TiffFile(base/"renamed.tif") as f:
        image = f.pages[0]
        assert image.description.startswith("OMT Code1023 SLog3_SGamut3Cine ")
        assert 34675 not in image.tags and image.bitspersample == 16
        values = image.asarray().astype(float)*1023/65535
        ref = np.array([95,133.105,171.210,219.463,279.211,347.106,420,495.691,572.865,597.895,
                        650.804,729.131,807.653,886.274,948.882,1002.238,1019])
        error = np.max(abs(values-ref[None,:,None]))
        print("TIFF max error in 10-bit codes",error)
        assert error < .01
    for directory in sys.argv[1:]:
        files = [p for p in Path(directory).glob("*.exr") if p.with_suffix(".dng").exists()]
        assert files, directory
        for path in files:
            compare(path)
