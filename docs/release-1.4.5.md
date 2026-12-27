# One Mcoo in Time 1.4.5 更新公告

**Minecraft Java 26.2 · Fabric 客户端**

在 HiOre 模组中心点白色光圈，就能一边看画面一边调曝光。用 Flashback 剪夜景时，现在也可以让星点随着导出进度逐渐拉出弧线。

## 从模组中心拍一张照片

进入世界，按 HiOre 的「模组中心」键（默认 **H**），点 **One Mcoo in Time**。改过键位的玩家请沿用自己的设置。**F8** 仍然直接进入原来的取景器。

- **构图与对焦**　数码相机可左键点选焦点、右键拖动构图。变焦镜头支持滚轮变焦。把鼠标移到右侧参数行，滚轮就能调整对应的数值。
- **格式与快门**　数码照片可选 PNG、JPEG、TIFF。启用兼容的 HDR 光影后，还可选 Linear DNG、Bayer RAW、EXR 或 DNG + EXR，均附带同帧 PNG。点「拍摄」或按空格。快拍格式仅在本次面板生效。
- **换机身**　从顶部进入器材库、相册、影像监控台或输出目录。胶片机和拍立得显示余量。需要手动过片时，点「过片上弦」或按 V。点「进入取景器」可沿用当前机位和曝光参数。

## 在 Flashback 中导出星轨

在 **导出为视频 → 视频选项** 勾选 **星轨延时**，再点 **星轨设置**。这个选项默认关闭，效果只在导出时出现。Flashback 原生相机和 One Mcoo 镜头都能用。

1. 使用 Iris 和兼容的 Complementary 光影，打开天空与星星，选择透视投影并关闭透明背景。建议从晴夜、固定机位开始。
2. 默认旋转 45°，中心在首帧从左往右 50%、从上往下 40% 的位置，柔和度为 70%。负角度会反转方向。角度越大，导出通常越慢。
3. 可导出视频、图片序列，也可同时另存 Log MOV。每个排队任务单独保存提交时的设置。

## 安装与升级

关闭游戏，替换旧版客户端，保留一份 OMT 和一份 HiOre。需要 Java 25、Fabric Loader 0.19.3 或更高、Fabric API 和 **[HiOre 2.0（26.70.90 起）](https://github.com/McooServers/HiOre/releases/tag/v26.70.90%2B26.2)**。使用 26.56.79 的玩家请同步更新 HiOre。

普通快拍无需安装光影或 Flashback。星轨延时按 Flashback 0.43.6、Iris 1.11.2 和 Complementary Unbound r5.10.1 适配。另存 Log MOV 需要 FFmpeg。

[下载客户端](https://github.com/RSEGordon/One-Mcoo-in-Time/releases/download/v1.4.5/one-mcoo-in-time-1.4.5%2Bmc26.2.jar) · [拍摄指南](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.4.5/README.md#hiore-快速拍摄) · [星轨设置](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.4.5/docs/flashback.md#星轨延时) · [完整改动](https://github.com/RSEGordon/One-Mcoo-in-Time/compare/v1.4.4...v1.4.5)
