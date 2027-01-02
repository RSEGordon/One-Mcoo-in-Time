<p align="center"><img src="One-Mcoo-in-Time-Logo/one-mcoo-in-time-icon.svg" alt="One Mcoo in Time aperture logo" width="112" height="112"></p>

# One Mcoo in Time

[简体中文](README.md) · **English**

Client-side photography and HDR capture mod for **Minecraft Java 26.2 (Fabric)**. Press **F8** to enter the viewfinder or **V** to record, with full control over focal length, aperture, shutter, film darkroom workflows, Bayer RAW, S-Log3, and Flashback replay lenses.

[Download latest (1.4.14)](https://github.com/RSEGordon/One-Mcoo-in-Time/releases/latest) · [Full manual (Chinese)](docs/manual.md) · [Feature overview (Chinese)](docs/features14.md) · [References (Chinese)](REFERENCE.md) · [Releases](https://github.com/RSEGordon/One-Mcoo-in-Time/releases)

## Quick start

| Component | Requirement |
| --- | --- |
| Runtime | Minecraft Java 26.2, Java 25, Fabric Loader ≥ 0.19.3, Fabric API |
| Required | [HiOre 2.0](https://github.com/McooServers/HiOre/releases/tag/v26.70.98%2B26.2) (≥ 26.70.90+26.2; remove older HiOre when upgrading) |
| Optional (Shaders / RAW / Video) | Sodium 0.9.1 & Iris 1.11.2 for 26.2 (required for DNG / EXR / S-Log3); `ffmpeg` & `ffprobe` on `PATH` for video recording and trimming |
| Integrations | [Clair de Mcoo](https://github.com/RSEGordon/Clair-de-Mcoo) (HDR API v2 lighting layers), Flashback 0.43.6 + Vector3 (replay lens track & star trails) |

1. Download the runtime JAR from the [latest release](https://github.com/RSEGordon/One-Mcoo-in-Time/releases/latest) and place it in your client `mods/` folder (client-side only).
2. In-game:
   - Press **H** to open the HiOre Mod Hub → **One Mcoo in Time** for the phone-style quick camera;
   - Press **F8** to open the pro viewfinder, **Space** to shoot, **V** to start/stop recording;
   - Press **F7** to open the media monitor (trim, crop, share), or **Backspace** for in-camera playback and film canisters.
3. Outputs are saved under `OneMcooInTime/` in your game instance (press `Ctrl + O` in the viewfinder to switch project folders).

## Core capabilities

| Area | Highlights | Docs (Chinese) |
| --- | --- | --- |
| **4 camera bodies & UI presets** | Digital (Sony / Nikon / ARRI menu styles), Film (135 / XPan / 120 with developing & scanning), Instant, Action cam (DJI layout & vehicle mounts) | [Manual](docs/manual.md#机身类型与数码菜单样式) · [Darkroom](docs/darkroom-1.4.md) |
| **64 lenses & optical simulation** | Zooms, fast primes, Leica M, Zeiss Contax, SIRUI anamorphics, tilt-shift, mirror & vintage glass; front mist/star/ND filters, hot-shoe flash, and `.cube` LUTs | [Manual](docs/manual.md#镜头库) · [Lens specs](docs/lenses.md) |
| **RAW, EXR & S-Log3** | Stills in PNG / JPEG / Bayer RAW / Linear DNG / 32-bit EXR, 8K tiled capture, exposure & focus bracketing; MP4 and 10-bit ProRes S-Log3 MOV with 65³ neutral LUTs | [Manual](docs/manual.md#文件与色彩) · [Calibration](docs/calibration.md) · [Photometry](docs/photometry.md) |
| **Quick camera & media monitor** | Phone camera via HiOre hub (continuous zoom, selfie orbit, live filters); F7 monitor with frame-accurate trimming, cropping, server shared album, wall frames & map prints | [Manual](docs/manual.md#hiore-快速拍摄) · [Media & sharing](docs/media110.md) |
| **Flashback & Clair integration** | Flashback 0.43.6 lens/filter tracks, Vector3 keyframes & star-trail timelapses; Clair HDR API v2 linear light, bloom & diffraction compositing | [Flashback guide](docs/flashback.md) · [Clair bridge](docs/manual.md#可选clair-hdr-摄影联动) |

## Keybind cheat sheet

| Key | Action |
| --- | --- |
| `F8` / `H` | Open pro viewfinder / Open HiOre Mod Hub (quick camera) |
| `Space` / `V` | Capture photo / Start or stop video recording |
| `F7` / `Backspace` | Open media monitor (trim / crop / share) / In-camera playback & RAW develop |
| `F6` / `P` | Vehicle quick record / Switch mount (`Shift + P` previous) |
| `Tab` / `X` / `/` | Main menu / Fn quick menu / Common actions & help |
| `B` / `L` / `O` / `J` | Gear bag / Lens & filters / Optical traits / Focus settings |
| `F4` / `F5` / `F9` / `F10` | Hot-shoe flash / Color & WB preview / Toggle orientation / Front filters & LUTs |

> Full keybindings, film loading & darkroom processing, tilt-shift, bracketing, sensor noise model, video encoding, and server `/omt` commands are documented in the **[Full Manual (docs/manual.md, Chinese)](docs/manual.md)**.

## Recent updates

- **[1.4.14 (Chinese)](docs/release-1.4.14.md)** · Quick camera is now independent of F8 gear/film; right-drag orbits the selfie camera; About page shows logo and version.
- **[1.4.13 (Chinese)](docs/release-1.4.13.md)** · Redesigned HiOre quick camera with phone UI, continuous zoom, selfie mode, live filters, and one-tap switch to F8 Pro mode.
- **[1.4.12 (Chinese)](docs/release-1.4.12.md)** · Fixes 8K tiled capture crashes with shaders; Flashback perspective exports keep Mcoo lens settings.
- **[1.4.11 (Chinese)](docs/release-1.4.11.md)** · Added Switch Mod and Mod Hub shortcuts to the quick camera toolbar.
- **[1.4.10 (Chinese)](docs/release-1.4.10.md)** · Added focus peaking, zebra, and focal plane overlays in Flashback with unified lens tracks.

<details>
<summary>Older 1.4.1 – 1.4.9 updates</summary>

- **[1.4.9](docs/release-1.4.9.md)** · World-axis star trails in Flashback; star support for Photon / iterationT / iterationRP.
- **[1.4.8](docs/release-1.4.8.md)** · Frame-accurate trimming in F7; 65³ neutral viewing LUTs.
- **[1.4.7](docs/release-1.4.7.md)** · Curved Vector3 camera paths under fisheye lenses in Flashback.
- **[1.4.6](docs/release-1.4.6.md)** · Quick camera entry in HiOre Mod Hub (recommended HiOre 26.70.98).
- **[1.4.5](docs/release-1.4.5.md)** · Quick camera and Flashback star-trail timelapse export.
- **[1.4.2](docs/replay-1.4.2.md)** · Tilt-shift keyframes and Clair 5.1.1+ lighting-to-Log pipeline ordering.
- **[1.4.1](docs/release-1.4.1.md)** · Double exposure, batch film developing, 16-bit scans, and per-frame replay parameters.

</details>

<details>
<summary><strong>Development & building</strong></summary>

Requires JDK 25. Place Fabric API, `hiore2.0-26.70.90+26.2.jar`, Iris, and `clair-de-mcoo-3.3.0+mc26.2.jar` in `libs/` or pass `-PmodsDir=<path>` (or `-PhioreJar` / `-PclairJar`). For release builds, also pass `-PflashbackJar` and `-Pvector3Jar`.

```powershell
.\gradlew.bat build
# Run client sandbox (optional -Pworld=<save>)
.\gradlew.bat -PmodsDir=run/mods runClient
```

`build` verifies Mixins and runs camera regressions. Add `mediaRegression` (requires FFmpeg/ffprobe) and `filmGpuRegression` (requires OpenGL) when available. See [TODO.md](TODO.md) for the roadmap.

</details>

---

**Mcoo Series**: **One Mcoo in Time** · [Clair de Mcoo](https://github.com/RSEGordon/Clair-de-Mcoo) · [Clair de Mcoo: Sillage](https://github.com/RSEGordon/Clair-de-Mcoo-Sillage) · [Mcoo Like Jagger](https://github.com/RSEGordon/Mcoo-Like-Jagger)
