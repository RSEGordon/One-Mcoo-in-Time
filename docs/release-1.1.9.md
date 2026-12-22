# One Mcoo in Time 1.1.9 · Minecraft 26.2

## 安装

- 客户端下载 `one-mcoo-in-time-1.1.9+mc26.2.jar`，保留 HiOre 和 Fabric API，移除旧版主模组及独立的 `one-mcoo-in-time-flashback` 附属。
- 使用回放摄影时另装 Flashback 0.43.6。普通拍照无需 Flashback，回放编辑无需 Vector3。升级前备份 `flashback/editor_states/`，旧版本无法识别新增的轨道和撤销历史。
- 独立服务器需要共享图库时使用 `one-mcoo-gallery-server-1.1.9+mc26.2.jar` 和 Fabric API。客户端不用安装该服务端文件。

## 从 1.1.3 升级

- 在 Flashback「视觉 → One Mcoo 镜头」为已有回放选择镜头，支持 MF、AF-S、AF-C、DMF 和中心、广域、单点。暂停后 Ctrl + 左键取焦。修复近景虚化在方块边缘突然截断的问题。
- 新镜头默认 M + Auto ISO、180° 快门；支持 A / S / P / AUTO、手动 ND 和独立曝光轨道。快门参与曝光，运动模糊的子帧积分仍在计划中。
- 独立白平衡轨道支持相机预设、两种 AWB、自定义 2000–12000 K 和 G/M 微调。支持黑柔、白柔、星光镜和六种摄影配方。
- 在导出窗口选择「另存 Log MOV」，保留原成片并输出 ProRes 422 HQ 10-bit，含 S-Log3、LogC4 等 35 种曲线与工作色域组合。需要兼容 Iris 光影、全程有效的镜头轨道和系统 FFmpeg。Log 保留白平衡，跳过直出配方。
- 回放相册中可切换到本服共享，F7 编辑本地照片，静态 JPEG 预览无需 FFmpeg。此版本的 DNG 仍为三通道 Linear DNG。

[操作说明及兼容性](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.1.9/docs/flashback.md) · 退出回放时 Voxy 可能占用临时目录，出现清理警告。请勿在游戏运行时删除锁文件。
