"""Check Flashback Log camera sidecars against decoded presentation timestamps."""
import csv
import json
import math
import subprocess
import sys
from pathlib import Path


def check(movie):
    data = json.loads(subprocess.check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
        "stream=time_base:frame=best_effort_timestamp_time", "-of", "json", str(movie)
    ]))
    num, den = map(int, data["streams"][0]["time_base"].split("/"))
    frames = data["frames"]
    if not frames:
        raise ValueError("empty movie")
    with Path(str(movie) + ".camera.csv").open(encoding="utf8", newline="") as file:
        for i, (row, frame) in enumerate(zip(csv.DictReader(file), frames, strict=True)):
            t = float(frame["best_effort_timestamp_time"])
            if int(row["frame"]) != i or not math.isclose(float(row["time_s"]), t, abs_tol=num/den/2 + 1e-6):
                raise ValueError(f"{movie} frame {i} timing mismatch")
            for key in ("focal_mm", "f_number", "focus_m", "shutter_s", "iso", "wb_kelvin", "gain_ev", "tint"):
                value = float(row[key])
                if not math.isfinite(value) or (key not in ("gain_ev", "tint") and value <= 0):
                    raise ValueError(f"{movie} frame {i} invalid {key}")
    print(movie.name, len(frames), "frames OK")


if __name__ == "__main__":
    if not sys.argv[1:]:
        sys.exit("Pass one or more MOV files")
    for arg in sys.argv[1:]:
        check(Path(arg))
