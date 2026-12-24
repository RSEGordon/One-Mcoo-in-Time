"""Evaluate InputChart captures and paired RGGB flat fields. Requires numpy and colour-science 0.4.7."""
from pathlib import Path
import argparse
import numpy as np
import colour


def chart_reference():
    # Compute the reference independently of the targets reported by the shader probe.
    patches = ("204080 148866 923531 d5804c f3c090 835d94 31c8dd cd3580 "
               "c52525 22c52d 2626cc c5c52d 22c5c5 c52dc5 356443 712935 "
               "333333 555555 777777 999999 cccccc fefefe 516d92 986848")
    rgb = np.frombuffer(bytes.fromhex(patches), dtype=np.uint8).reshape(24, 3)
    colors = colour.models.eotf_sRGB(rgb / 255.)
    wedge = np.repeat((.18 * 2.**np.arange(-13, 10))[:, None], 3, axis=1)
    return np.vstack((colors, np.zeros((1, 3)), wedge))


def lab(linear):
    # Relative D65 Lab. No display OETF, invented spectral reference or per-chart normalization.
    xyz = linear @ colour.RGB_COLOURSPACES["ITU-R BT.709"].matrix_RGB_to_XYZ.T
    return colour.XYZ_to_Lab(xyz,illuminant=np.array([.3127,.3290]))


def chart(path):
    data=np.genfromtxt(path,delimiter=",",names=True,dtype=None,encoding="utf8")
    assert len(data) == 3 * 48
    target=chart_reference()
    rows={}
    for branch in ("original","reference","plus1"):
        group=data[data["branch"]==branch]
        np.testing.assert_array_equal(group["cell"],np.arange(48))
        np.testing.assert_allclose(np.stack([group[c] for c in "RGB"],axis=1),target,rtol=1e-10)
        result=np.stack([group[c] for c in "rgb"],axis=1)
        assert np.isfinite(result).all() and np.min(result)>=0
        rows[branch]=result
    np.testing.assert_allclose(rows["plus1"],2*rows["reference"],rtol=1e-5,atol=1e-8)
    np.testing.assert_allclose(rows["reference"][24],0,atol=1e-7)
    for branch in ("original","reference"):
        result=rows[branch]
        de=colour.delta_E(lab(target[:24]),lab(result[:24]),method="CIE 2000")
        gray=result[25:] @ [.2126,.7152,.0722]
        assert np.min(gray)>0
        stops=np.diff(np.log2(gray))
        maxerr=np.max(abs(stops-1))
        print(f"{path.stem},{branch},{de.mean():.4f},{de.max():.4f},{gray[13]:.6f},{result[24].max():.6g},{maxerr:.4f}")
        if branch=="reference":
            assert np.all(stops>0) and maxerr<.12 and de.mean()<1 and de.max()<3 and abs(gray[13]-.18)<.01


def sensor(path):
    data=np.genfromtxt(path,delimiter=",",names=True,dtype=None,encoding="utf8")
    np.testing.assert_array_equal(np.unique(data["iso"]),[50,100,400,800,1600,3200,6400])
    assert len(data) == 7 * 139 * 3
    np.testing.assert_allclose(data["input"],.18*2.**data["ev"],rtol=2e-7)
    assert np.all((data["clipped"]>=0) & (data["clipped"]<=1))
    np.testing.assert_allclose(data["snr"],np.divide(data["signal"],data["noise"],
                                out=np.zeros_like(data["noise"]),where=data["noise"]>0))
    print("ISO,green_SNR1_EV,RGB_SNR1_EV,RGB_SNR2_EV,RGB_SNR10_EV,headroom_EV,RGB_SNR1_floor_EV")
    for iso in np.unique(data["iso"]):
        group=data[data["iso"]==iso]
        channels=[group[group["channel"]==c] for c in "RGB"]
        ev=channels[1]["ev"]
        np.testing.assert_allclose(ev,np.arange(-96,43)/6)
        for ch, sites in zip(channels,(2304,4608,2304)):
            np.testing.assert_array_equal(ch["ev"],ev)
            assert np.all(ch["sites_per_frame"]==sites)
            assert np.isfinite(ch["snr"]).all()
        snr=np.stack([ch["snr"] for ch in channels])
        clip=np.stack([ch["clipped"] for ch in channels])
        def span(indices, threshold):
            # Use actual sampled brackets. No extrapolation of the shadow or highlight response.
            good=np.all((snr[indices]>=threshold)&(clip[indices]<.001),axis=0)
            # At high ISO even 18% gray may be below the requested SNR.
            last=np.flatnonzero(np.all(clip[indices]<.001,axis=0))[-1]
            assert good[last]
            first=np.flatnonzero(~good[:last])[-1]+1
            return ev[last]-ev[first],ev[last],ev[first]
        g=span([1],1)[0]
        rgb,head,floor=span([0,1,2],1)
        s2=span([0,1,2],2)[0]
        s10=span([0,1,2],10)[0]
        assert g>=rgb>=s2>=s10>0
        print(f"{iso},{g:.2f},{rgb:.2f},{s2:.2f},{s10:.2f},{head:.2f},{floor:.2f}")


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("charts",type=Path,nargs="*")
    parser.add_argument("--range",type=Path,default=Path("build/raw-check/range.csv"))
    args=parser.parse_args()
    if args.charts:
        print("chart,branch,mean_DE00,max_DE00,Y18,max_black,max_step_error_EV")
        for f in args.charts:
            chart(f)
    sensor(args.range)
