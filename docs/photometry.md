# 在 Minecraft 里拍 Log · One Mcoo in Time

1.3.2 新增[光影输入标定和虚拟 Bayer 动态范围](calibration.md)。拍摄和剪辑前可按[录像检查单](filming-notes.md)验证电平与超白。

**可以验证的是从指定线性输入到文件码值的转换。** OMT 在兼容 Iris 光影的色调映射前取浮点图像，按线性 Rec.709 原色、D65 白点处理。光影包可能已经施加曝光、雾、辉光或局部处理。游戏中的白色方块没有标定反射率，不能拿它直接代表 90% 白卡。本次也没有测定物理传感器动态范围。

## 录制和导入

1. 进入数码取景器，选 S-Log3 / S-Gamut3.Cine，固定白平衡和曝光，按 V 录制。Flashback 中在导出选项勾选另存 Log MOV，用同一组合。两条路径都保留镜头效果、曝光和白平衡，跳过创意配方、胶片显影和显示 LUT。Flashback 快门影响曝光量，目前不做多子帧运动模糊。
2. 素材为 ProRes 422 HQ、10 位、4:2:2。导入时按 **Video 视频电平** 解码。若软件无法自动匹配，手动指定所选色域和传递函数，例如 **S-Gamut3.Cine / S-Log3**。先检查软件是否保留了高于标称白的信号。避免重复套用输入转换。
3. BT.709 只指定 Y′CbCr 矩阵。MOV 的 nclc 与 ProRes 帧头均为 2 / 2 / 1，前两项留作未指定。实际曲线、色域和电平记录在 QuickTime 的 `omt_profile`、`omt_transfer`、`omt_primaries`、`omt_levels`。部分软件会忽略自定义字段，ffprobe 的 `color_range` 也可能显示 unknown。
4. OMT 监控台优先识别内嵌标记，支持改名。旧素材依赖原文件名。转换或重封装可能丢失自定义字段，建议保留原片。监控台输出 SDR 编辑副本。若要在线性光下调曝光，可使用下方的 EXR 工具。

## S-Log3 码值

先按色域矩阵将线性 RGB 转到 S-Gamut3.Cine 或 S-Gamut3。对每个非负通道值 x，采用 [S-Log3 公开分段式](https://colour.readthedocs.io/en/v0.4.7/generated/colour.models.log_encoding_SLog3.html)。18% 灰输入取 0.18。

```text
x < 0.01125    CV = 95 + x × (171.2102946929 − 95) / 0.01125
x ≥ 0.01125    CV = 420 + 261.5 × log10((x + 0.01) / 0.19)
```

对 MOV，视频信号 S = (CV − 64) / 876。Y′ 系数为 0.2126、0.7152、0.0722，标称 Y 码值为 64–940，色差中心为 512，标称范围为 64–960。4:2:2 色差在相邻水平像素间取平均。送入编码器的码值限制为 4–1019，包含超白余量。ProRes 有损，边缘与高频纹理可能引入额外误差。其他曲线见[配置表](log-profiles.md)，查表输入上限为 32，部分定义在更低亮度即到达上限。

| 中性线性输入 | 公式 CV | 1.3.0 MOV | 1.3.1 MOV |
| ---: | ---: | ---: | ---: |
| 0 | 95.000 | 95 | 95 |
| 0.01125 | 171.210 | 171 | 171 |
| 0.18 | 420.000 | 420 | 420 |
| 0.90 | 597.895 | 598 | 598 |
| 11.52 | 886.274 | 886 | 886 |
| 20 | 948.882 | 940 | 949 |
| 32 | 1002.238 | 940 | 1002 |

这里的 420 是 10 位亮度码。按视频黑白归一化约为 40.64%，按 1023 归一化约为 41.06%。1.3.1 的 **Log TIFF** 每通道保存 round(CV × 65535 / 1023)，以 ImageDescription 记录配置，不嵌入 sRGB ICC。其他曲线采用同样的容器约定，CV = 64 + 876 × S。**旧 TIFF** 保存的是限制在 0–1 的 S。

监看 LUT 包含高光压缩和 2.4 幂律显示编码。1.4.8 增加 65³ 的 v3 中性表，减少高饱和度和暗部的插值误差。旧工程的 33³ v1 和 v2 表可以继续使用。原始 Log 码值约定不变。

| 输入 | v3 文件名后缀 | 旧表 |
| --- | --- | --- |
| MOV 按视频电平解码并展开为 RGB | `_Video_to_709_Neutral_v3.cube` | v1 |
| OMT 带码值标记的 Log TIFF，或 F7 内部保留码值的 RGB，输入为 CV / 1023 | `_Code1023_to_709_Neutral_v3.cube` | Code1023 v2 |

按所拍曲线和输入格式选一张表。录制或回放输出 MOV 时生成 Video 表，写 Log TIFF 或在 F7 中转换带标记的 Log 素材时生成 Code1023 表。把 Y′CbCr 文件错误设为 Full 会改变黑位和对比度。剪辑软件已经执行输入和显示转换时，跳过监看 LUT。Video 表超过 1 的输入可能被截断，验收超白和近黑细节时请直接读原始码值。

## 还原成线性 EXR

安装 Python 的 numpy、tifffile、OpenEXR 3.3 或以上版本，并让系统能找到 ffmpeg、ffprobe。针对带标记的 OMT S-Log3 两种色域，在源码目录运行下列命令。输出目录需为新目录。

```powershell
python tools/slog3_to_exr.py shot_SLog3_SGamut3Cine.mov linear_take
python tools/slog3_to_exr.py still_SLog3Wide.tif linear_still
```

工具直接读 10 位 Y′CbCr 平面，按居中色度插值，撤销矩阵、S-Log3 和原色转换，输出线性 Rec.709 / D65 32 位浮点 ZIP EXR。视频帧率写入 framesPerSecond，音频保留在原 MOV。保留负值和大于 1 的数值。色度降采样、压缩、饱和裁切无法逆转。转换后的文件供外部后期使用，游戏相册只读取 OMT 自己的无压缩原片。

## 三种原片

- [Bayer RAW](bayer-raw.md) 模拟 RGGB 响应、噪声和饱和，黑位 512、白位 16383。输入来自渲染 RGB，未做真实相机的光谱测量。
- Linear DNG 使用 16 位三通道 LinearRaw。按每张照片统一缩放，线性值 = 采样值 × 2^BaselineExposure / 65535。Bayer 有自己的黑白位和响应矩阵，不能套用这条公式。
- 相机 EXR 保留传入写入器的有限 FLOAT 值。普通静态照片的传感器模拟在写文件之前已施加噪声和饱和限制。EXR 容器无法找回上游丢失的信号。文件带 chromaticities、expTime、isoSpeed、aperture、omtFocalLengthMm、omtExposureBiasEV 和 omtWhiteBalance。

三者均不将拍摄白平衡写入原始像素。DNG 用 AsShotNeutral，EXR 用自定义白平衡属性。机内显影在读出后应用一次增益。5600 K 是 OMT 控制的中性位置，色温和绿洋红为近似模型。旧版中性 Linear DNG 和缺少该属性的旧 EXR 沿用中性起点。

## 验收记录与复测

- 在 MC 26.2 隔离实例向 ReplayLog 的浮点入口注入 16 级灰阶和 16 个彩色色块，512×128、24 fps、4 帧。对实际 GPU 导出、CPU 缩时和带音轨封装三份 MOV 解码，色块内部最大误差为灰阶 Y 0.463、彩色 Y 0.489、Cb 0.482、Cr 0.434 个 10 位码值。中性灰色差始终为 512。还原为 EXR 后，0.18、20、32 分别约为 0.1800、20.0208、31.9330。合成测试只覆盖注入点之后的路径。
- 实际 Flashback 工程导出 10 帧 S-Gamut3.Cine、13 帧 LogC4 和 24 帧 S-Gamut3。后一份为 24000/1001 fps，PCM 48048 样本，音画均为 1.001 秒。已测试改名后的 MOV 和 TIFF 在机内预览和导出。
- 2000、3800、5600、12000 K 的同源测试图在各自格式内保持逐样本一致。独立读取实拍同帧 1280×720 的 Linear DNG 和 EXR，最大误差为 0.5 个 DNG 量化步长。LibRaw 对四张实拍 CFA 的逐点读数与 TIFF 原始数组一致。未做 Resolve、Premiere 或 Lightroom 新版导入验收。

Gradle 的 cameraRegression 生成 build/raw-check 测试文件。独立复核另需 rawpy。游戏内测试仅在隔离实例中为 Flashback 测试探针加 `-Dmcoo.logChart=true`，使用生成的 log-calibration 目录下的 MOV。

```powershell
python tools/check_bayer.py
python tools/check_linear_raw.py
python tools/check_log_chart.py steps_SLog3_SGamut3Cine.mov --roundtrip
```
