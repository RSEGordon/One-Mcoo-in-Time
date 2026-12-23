## One Mcoo in Time 1.3.0 · Minecraft 26.2

在第 0 刻把镜头设为 24 mm，第 20 刻拉到 70 mm。现在可以在第 10 刻只改光圈，让线性变焦继续经过 47 mm。

### 回放摄影

- 安装兼容的 Vector3 后，在「窗口 → One Mcoo 镜头」勾选「Vector3 · 按属性打关键帧」。选中镜头关键帧，在 Vector3 属性面板点击菱形，单独记录焦距、光圈、对焦距离、快门、ISO、EV、ND 等参数。
- 胶片、滤镜和白平衡轨道也支持按属性记录。右键对应轨道即可开启。已有独立对焦和曝光轨道继续优先。
- 新增传感器选择，支持跟随镜头、全画幅、Super 35、APS-C 和 M4/3。传感器尺寸影响视角和景深，导出分辨率和宽高比由 Flashback 决定。
- 摄影关键帧保存属性标记、速度曲线和分组标识。仅使用 Flashback 和 OMT 轨道的工程移除 Vector3 后仍可编辑和导出。

### 安装和兼容性

使用 Minecraft 26.2、Java 25、Fabric Loader 0.19.3 或更高版本、Fabric API、HiOre 26.56.79 或更高版本。替换旧版 One Mcoo 客户端 JAR 即可，Gallery Server 无需更新。

回放需要 Flashback 0.43.6。Vector3 可选，属性编辑实测使用 1.5.0+mc26.2.r1 移植版。请勿在 26.2 中安装面向 26.3 的 Vector3。打开旧工程前请备份 `flashback/editor_states`，含 Vector3 专属轨道或依赖其时间轴扩展的工程应保留 Vector3。

### 验证

同一摄影工程在有、无 Vector3 的两次独立启动中完成重载、编辑、撤销和各 10 帧 PNG 序列导出。检查了只记录光圈时的焦距插值、自定义速度曲线、传感器切换和末帧保持。

[回放使用说明](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.3.0/docs/flashback.md)
