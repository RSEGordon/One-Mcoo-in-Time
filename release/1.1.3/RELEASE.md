**玩家下载 `one-mcoo-in-time-1.1.3+mc26.2.jar`。** 退出游戏后替换 `mods` 中的旧版。需要 Minecraft Java 26.2、Java 25、Fabric Loader 0.19.3 或以上、Fabric API 和 HiOre 26.56.79 或以上。

本次发布包含自 1.1.0 以来的更新。

## 录像流畅度与画幅

- 优化 GPU 回读和 Log 编码，减少高负载场景下连续重复画面的情况。Log 保留 10 位 4:2:2 ProRes 422 HQ MOV 输出。
- **B → 输出** 新增「录像长边」和「录像长宽比」。点击或滚轮切换，查看预计输出尺寸。支持原生、16:9、2.39:1、1:1、竖屏 9:16 等 14 种选择。按 **Y** 切到 MOVIE 预览，**F9** 切换横竖画幅。照片、录像分别记忆构图。
- **REC** 显示实际采集帧率和目标帧率。游戏渲染跟不上时仍会重复上一帧以保持音画同步。重光影场景可从 **30p / 长边 1920** 或 **60p / 长边 1280** 开始试拍。
- 录像与剪辑需要系统能找到 `ffmpeg` 和 `ffprobe`。Log 需要兼容的 HDR 光影和支持 `prores_aw`、`prores_ks` 的 FFmpeg。GPU Log 录制请预留约两份成片的磁盘空间，等封装完成再退出游戏。

## 镜头与取景

按 1 格 = 1 米校准视角，修复宽窗口切换到 3:2 等画幅时额外裁掉两侧的问题，校正鱼眼中心放大倍率。用 40 米标靶检查了 64 个镜头条目，共 119 组取景。鱼眼仍采用近似投影，近摄呼吸和镜头畸变会影响实际构图。

## 回放与编辑

- **F7 → 裁切** 或按 **C**，选择比例，拖动边角调整范围，拖框内移动。空格确认，Esc 取消，点击「另存」生成副本，保留原件。
- 照片回放支持放大、平移和查看编辑版。**V** 打开视频列表，**U** 分享照片，**S** 仍为收藏。本地删除移入回收站，**Y** 撤销最近一次删除。
- 更多面板支持空格或左键确认，修复「另存」等按钮的文字重影。

## 独立服务器与共享

独立服务器需要共享功能时安装 `one-mcoo-gallery-server-1.1.3+mc26.2.jar` 和 Fabric API。单人世界和局域网房主只需客户端包。升级时请移除旧版 `one-mcoo-map-server`。

管理员可分别使用 `/omt share on|off`、`/omt wall on|off`、`/omt print on|off`。默认开启共享，关闭挂画和地图打印。回放中 **F9** 用于全服挂画，**M** 用于打印原版地图画。生存模式打印消耗一张空地图。输入 `/omt` 查看本服设置。

[操作说明](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.1.3/docs/media110.md) · [镜头实测](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.1.3/docs/lens-acceptance.md) · [完整变更](https://github.com/RSEGordon/One-Mcoo-in-Time/compare/v1.1.0...v1.1.3)
