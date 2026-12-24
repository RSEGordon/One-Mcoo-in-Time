"""Reproduce the focal-length/FOV audit without starting Minecraft."""
import csv, math
from pathlib import Path

CASES=[("STANDARD",36,24,1,24,70),("BLOOM",36,24,1,50,50),
       ("SWIRL",36,24,1,58,58),("SCOPE75",36,24,2,75,75),
       ("PK50",24.9,18.675,1,50,50),("MF80",36,24,1,80,80)]
def fov(width,height,squeeze,focal,aspect):
    render=min(width,height*aspect/squeeze)
    return math.degrees(2*math.atan((render*squeeze/focal)/(2*aspect)))
def focal(width,height,squeeze,angle,aspect):
    render=min(width,height*aspect/squeeze)
    return render*squeeze/(2*aspect*math.tan(math.radians(angle)/2))
out=Path("build/lens-calibration");out.mkdir(parents=True,exist_ok=True)
with (out/"focal-audit.csv").open("w",newline="") as stream:
    writer=csv.writer(stream)
    writer.writerow(["lens","gate_width_mm","gate_height_mm","squeeze","aspect","focal_mm","vertical_fov_deg","recovered_focal_mm","error_mm"])
    for name,width,height,squeeze,lo,hi in CASES:
        for aspect in (1,16/9,9/16,2.39):
            for mm in sorted({lo,(lo+hi)/2,hi}):
                angle=fov(width,height,squeeze,mm,aspect);back=focal(width,height,squeeze,angle,aspect)
                writer.writerow([name,width,height,squeeze,aspect,mm,angle,back,back-mm])
                assert abs(back-mm)<1e-8*max(1,mm)
print(out/"focal-audit.csv")
