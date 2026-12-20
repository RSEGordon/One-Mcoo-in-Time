# One Mcoo in Time · 开发路线

核心目标是单张照片：在现场或回放中完成构图、对焦、曝光、拍摄和显影。标准 MP4 和 S-Log3 作为辅助内录工具。

## 摄影优先

- [x] [固定机位摄影测试世界](docs/optics-lab.md) 与光学特性页。
- [x] 对接 [Clair HDR API v2](https://github.com/RSEGordon/Clair-de-Mcoo/issues/2)，用分层浮点光照及光源深度取代显示差分近似。
- [x] 对焦：触控选点、AF-S 锁焦、AF-C 实体追焦、DMF / MF、放大检查、峰值对焦。
- [x] 数码曝光：P / A / S / M / AUTO、ISO AUTO、自动白平衡、AE-L 和显示斑马纹。
- [x] 低速与高速连拍、快门时间采样、手动取景防抖与水平摇拍。
- [ ] 取景：Fly 实机追焦标定和载具模型边界适配。
- [x] 显示、线性和高光优先测光；原版 Unbound 5.10.1 与 Euphoria 分支的 HDR 输入。
- [ ] 曝光：进一步标定不同光影的预曝光和色彩空间，验证 Lightroom Classic 导入。
- [x] 长曝光与 B 门、光轨、间隔照片序列与延时视频。
- [x] 成片：多帧平均降噪、独立 4K 静帧、2× 超采样及画幅裁切。
- [x] 机内回放、EXIF、DNG/EXR 曝光与白平衡调整、另存显影版本。
- [x] 数码照片、视频、S&Q 分档记忆及 C1–C3 注册调用。
- [ ] 机内显影：摄影配方、缩略图索引和元数据编辑。

## Flashback 联动（待调研）

- [ ] 确认 MC 26.2 可用版本、回放相机和导出扩展点，作为可选依赖接入。
- [ ] 在 Flashback 回放中暂停选帧，选择「One Mcoo in Time 摄影机」或沿用 Flashback 当前镜头。由一端控制位姿，避免重复应用横滚、焦距和位移。
- [ ] 在回放中选择镜头、对焦、曝光、画幅、风格配方，选 PNG、Linear DNG、EXR 或同帧组合导出静帧。验证 Iris、Clair HDR 及 Fly/Jagger 载具姿态同步。
- [ ] 后续评估 Flashback 时间轴关键帧与离线导出（EXR 序列、M-Log）。由 Flashback 管理时间轴和回放速度，摄影端提供镜头与色彩处理。
