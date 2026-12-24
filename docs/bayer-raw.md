# Bayer RAW 静态照片

启用[兼容的 Iris 光影](../README.md#文件与色彩)，按 **F8** 打开数码取景器，进入菜单的 **文件格式（静止影像）**，选择：

- **Bayer RAW+PNG**：保存同一快门的单通道 `.dng` 和一张常规直出 `.png`。PNG 保留机内风格、配方和 LUT。
- **Bayer RAW**：只保存 `.dng`，文件内带 RGB 缩略图。
- **Linear DNG**：沿用旧版三通道原片，适合需要保留完整 RGB 或使用多帧合成的拍摄。

按空格拍摄。默认数码照片目录是实例目录下的 `OneMcooInTime/Photos/`。按 **Backspace** 打开回放，打开单张照片后按 **D** 显影。↑ / ↓ 调整曝光，[ / ] 调整色温，C 切换配方，Enter 另存 PNG。原始 DNG 保留。Bayer 从拍摄时的色温和绿洋红偏移开始显影。

## 采样方式和限制

虚拟传感器将游戏渲染的浮点 RGB 按线性 Rec.709 / D65 解释。详见[输入假设与虚拟 Bayer 动态范围](calibration.md)。镜头成像和快门积分后，先完成画幅裁切与可选的超采样缩小，再进行弱光学低通和 RGGB 采样。每个感光点按本色滤光片的响应记录一个值，模拟散粒噪声、读出噪声、满阱和 ADC 截断。相机内置响应矩阵按模拟的三色滤光片计算，未对真实机身或光影包进行光谱标定。

DNG 的原始 SubIFD 使用 `PhotometricInterpretation=32803`，`SamplesPerPixel=1`，`CFAPattern=RGGB`。每个采样以 16 位无压缩整数存储，量化精度 14 位，黑电平 512、白电平 16383。饱和的采样会截断，整幅照片不会根据最亮像素重新缩放。白平衡用 `AsShotNeutral` 记录，配合 D65 `ColorMatrix1` 和 `BaselineExposure` 供显影器使用。机内显影使用 5×5 Malvar–He–Cutler 去马赛克。不同显影器的白平衡刻度、高光恢复、降噪与默认曲线会影响观感。

暂限静态拍摄。长曝光在一次积分后读取传感器。多帧降噪、HDR 合成和景深合成需要切换到 Linear DNG 或 EXR。Flashback 的 Log MOV 仍是视频工作格式。

1.3.1 的 Linear DNG 和 EXR 也支持恢复拍摄白平衡。详见[原片数值和独立解码测试](photometry.md)。

## 验证

`cameraRegression` 生成同一组感光数据的四种白平衡测试图，检查奇数画幅、方向、灰卡、黑白电平与旧版显影。安装 Python 的 NumPy、tifffile、rawpy 后可执行 `python tools/check_bayer.py`，额外参数可传入实拍照片目录。测试逐样本比较 TIFF 和 LibRaw 的读数，并验证不同白平衡下的 CFA 样本一致。

隔离存档验证了 1280×720 RAW+PNG、720×720 RAW、1/8 秒 ND 5 档、3840 长边缩至 1920、显影另存和原片保留。Photoshop 2024（25.0）通过 Camera Raw 读取三种尺寸的测试副本，均以 16 位 RGB 打开。未测试 Lightroom Classic 目录导入。
