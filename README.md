<p align="center"><img src="One-Mcoo-in-Time-Logo/one-mcoo-in-time-icon.svg" alt="One Mcoo in Time 光圈标志" width="112" height="112"></p>

# One Mcoo in Time

**简体中文** · [English](README.en.md)

适用于 **Minecraft Java 26.2（Fabric）** 的客户端摄影与 HDR 成像模组。按 **F8** 进入专业取景器、按 **V** 录像，在游戏内控制焦距、光圈、快门、胶片显影、Bayer RAW、S-Log3 与 Flashback 回放镜头。

[下载最新版本（1.4.14）](https://github.com/RSEGordon/One-Mcoo-in-Time/releases/latest) · [完整操作手册](docs/manual.md) · [功能总览](docs/features14.md) · [摄影与成像参考文献](REFERENCE.md) · [更新记录](https://github.com/RSEGordon/One-Mcoo-in-Time/releases)

## 快速开始

| 组件 | 要求 |
| --- | --- |
| 运行环境 | Minecraft Java 26.2、Java 25、Fabric Loader ≥ 0.19.3、Fabric API |
| 必需前置 | [HiOre 2.0](https://github.com/McooServers/HiOre/releases/tag/v26.70.98%2B26.2)（≥ 26.70.90+26.2，升级时移出旧版 HiOre） |
| 光影 / RAW 可选 | 适配 26.2 的 Sodium 0.9.1、Iris 1.11.2（DNG / EXR / S-Log3 需兼容光影包）；录像需系统 `PATH` 中包含 `ffmpeg` / `ffprobe` |
| 生态联动 | [Clair de Mcoo](https://github.com/RSEGordon/Clair-de-Mcoo)（HDR 摄影 API v2 光层联动）、Flashback 0.43.6 + Vector3（回放镜头与星轨） |

1. 从 [最新发行版](https://github.com/RSEGordon/One-Mcoo-in-Time/releases/latest) 下载运行版 JAR 放入客户端 `mods/`（仅客户端，服务器无需安装）。
2. 进入世界后：
   - 按 **H** 打开 HiOre 模组中心 → **One Mcoo in Time** 使用「手机快拍」；
   - 按 **F8** 打开专业电子取景器，**空格**拍照，**V** 开始/停止录像；
   - 按 **F7** 打开影像监控台查看、裁切与逐帧剪辑素材，或按 **Backspace** 打开相册与胶卷暗盒。
3. 素材默认保存在游戏实例的 `OneMcooInTime/`（可在取景器按 `Ctrl + O` 自定义项目目录）。

## 核心能力

| 模块 | 亮点 | 深入文档 |
| --- | --- | --- |
| **四类机身与多套菜单** | 数码（索尼 / 尼康 / 阿莱菜单样式）、胶片（135 / XPan / 120 与暗房冲洗扫描）、拍立得、运动相机（大疆布局与载具机位） | [完整手册](docs/manual.md#机身类型与数码菜单样式) · [暗房指南](docs/darkroom-1.4.md) |
| **64 支镜头与光学模拟** | 常用变焦、大光圈定焦、Leica M、Zeiss Contax、SIRUI 变宽、移轴、折返与经典胶片头；支持镜前柔光/星光/ND、机顶闪光灯与外部 `.cube` LUT | [完整手册](docs/manual.md#镜头库) · [镜头规格](docs/lenses.md) |
| **RAW、EXR 与 S-Log3** | 静态支持 PNG / JPEG / Bayer RAW / Linear DNG / 32 位 EXR、8K 分块、包围与景深合成；视频支持标准 MP4 与 10-bit ProRes S-Log3 MOV 及 65³ 中性 LUT | [完整手册](docs/manual.md#文件与色彩) · [光影标定](docs/calibration.md) · [光度约定](docs/photometry.md) |
| **手机快拍与监控台** | HiOre 模组中心一键进入手机相机（连续变焦、自拍、实时滤镜与独立画幅）；F7 监控台支持逐帧剪辑、裁切、全服共享相册、挂画与地图印相 | [完整手册](docs/manual.md#hiore-快速拍摄) · [录像与共享](docs/media110.md) |
| **Flashback & Clair 联动** | 适配 Flashback 0.43.6 镜头轨、滤镜轨、Vector3 关键帧与星轨延时；接入 Clair HDR API v2 独立合成场景光、Bloom 与星芒 | [Flashback 指南](docs/flashback.md) · [Clair 联动](docs/manual.md#可选clair-hdr-摄影联动) |

## 常用按键速查

| 按键 | 功能 |
| --- | --- |
| `F8` / `H` | 打开专业取景器 / 打开 HiOre 模组中心（手机快拍） |
| `空格` / `V` | 拍照 / 开始或停止录像 |
| `F7` / `Backspace` | 打开影像监控台（剪辑/裁切/共享）/ 打开机内回放与 RAW 显影 |
| `F6` / `P` | 上车快速录像 / 切换机位（`Shift + P` 反向） |
| `Tab` / `X` / `/` | 打开主菜单 / Fn 快捷菜单 / 常用功能与按键速查 |
| `B` / `L` / `O` / `J` | 器材库 / 镜头与滤镜 / 光学特性 / 对焦设置 |
| `F4` / `F5` / `F9` / `F10` | 机顶闪光灯 / 色彩与白平衡预览 / 切换横竖幅 / 镜前滤镜与 LUT |

> 完整的按键映射、胶片装卷与冲洗、移轴与包围合成、传感噪声模型、录像编码与服务端 `/omt` 命令说明已整理至 **[完整操作手册（docs/manual.md）](docs/manual.md)**。

## 最近更新

- **[1.4.14](docs/release-1.4.14.md)** · 手机快拍独立于 F8 器材与胶卷；自拍支持右键绕头拖动；「更多 → 关于模组」展示标志与版本。
- **[1.4.13](docs/release-1.4.13.md)** · 模组中心快拍换装手机相机界面，支持连续变焦、自拍、实时滤镜与独立画幅，点「专业」可切换至 F8 取景器。
- **[1.4.12](docs/release-1.4.12.md)** · 修复光影下 8K 分块拍摄崩溃；Flashback 导出透视截图保留 Mcoo 镜头设置。
- **[1.4.11](docs/release-1.4.11.md)** · 快拍顶栏新增「切换模组」与「模组中心」入口。
- **[1.4.10](docs/release-1.4.10.md)** · Flashback 新增峰值、斑马线与焦平面监看，对焦/曝光/胶片/滤镜写入同一条镜头轨。

<details>
<summary>查看 1.4.1 – 1.4.9 历史更新</summary>

- **[1.4.9](docs/release-1.4.9.md)** · Flashback 星轨默认绕固定世界天轴旋转；新增 Photon / iterationT / iterationRP 星点支持。
- **[1.4.8](docs/release-1.4.8.md)** · F7 支持逐帧定位与单帧剪辑；新增 65³ 中性监看 LUT。
- **[1.4.7](docs/release-1.4.7.md)** · Flashback 鱼眼镜头下 Vector3 相机路径跟随弯曲；旁轴黄斑四角亮框保持固定。
- **[1.4.6](docs/release-1.4.6.md)** · HiOre 模组中心新增「快拍」入口，推荐 HiOre 26.70.98。
- **[1.4.5](docs/release-1.4.5.md)** · 模组中心快速拍摄与 Flashback 星轨延时。
- **[1.4.2](docs/replay-1.4.2.md)** · 移轴与倾斜关键帧，与 Clair 5.1.1+ 联调灯光与 Log 管线。
- **[1.4.1](docs/release-1.4.1.md)** · 同格再曝光、批量冲洗、16 位扫描、视频监看与回放逐帧参数（见 [测试与限制](docs/1.4-validation.md)）。

</details>

<details>
<summary><strong>开发与构建</strong></summary>

使用 JDK 25。将 Fabric API、`hiore2.0-26.70.90+26.2.jar`、Iris 和 `clair-de-mcoo-3.3.0+mc26.2.jar` 放入 `libs/` 或传入 `-PmodsDir=路径`（亦可用 `-PhioreJar` / `-PclairJar` 单独指定）。发行版另传 `-PflashbackJar` 与 `-Pvector3Jar`。

```powershell
.\gradlew.bat build
# 运行测试客户端（可选 -Pworld=存档名）
.\gradlew.bat -PmodsDir=run/mods runClient
```

`build` 会校验 Mixin 并执行相机回归；安装 FFmpeg / ffprobe 时可追加 `mediaRegression`，具备 OpenGL 环境时可追加 `filmGpuRegression`。后续开发路线见 [TODO.md](TODO.md)。

</details>

---

**Mcoo 系列**：**One Mcoo in Time** · [Clair de Mcoo](https://github.com/RSEGordon/Clair-de-Mcoo) · [Clair de Mcoo: Sillage](https://github.com/RSEGordon/Clair-de-Mcoo-Sillage) · [Mcoo Like Jagger](https://github.com/RSEGordon/Mcoo-Like-Jagger)
