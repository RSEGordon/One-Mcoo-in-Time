# One Mcoo in Time · Flashback 镜头轨道（实验版）

适用 Minecraft Java 26.2、Flashback **0.43.6** 和 One Mcoo in Time **1.1.4**。只在客户端放入 `one-mcoo-in-time-flashback-1.1.4+mc26.2.jar`，保留主模组、HiOre、Fabric API 和 Flashback。主模组可单独运行。当前版本不需要 Vector3。

**请用副本测试。** Flashback 0.43.6 的工程读取器只认识已注册的关键帧类型。载入带有 One Mcoo 轨道或撤销历史的工程时需要保留附属；卸载前先备份 `flashback/editor_states/`。原始回放 ZIP 和剪辑工程分别存储。

## 从普通回放开始

1. 正常游戏并用 Flashback 录制。打开回放，在时间轴上暂停。已有回放也可以使用，无需提前打开相机。
2. 展开 Flashback **视觉效果（Visuals）→ One Mcoo 镜头**，点「添加镜头轨道」。也可以从时间轴添加 `One Mcoo 镜头`。每个场景请使用一条镜头轨道。
3. 下拉框显示镜头名称、焦段、最大光圈和可用的变形倍率或 S35 标记。定焦镜头锁定焦距，变焦镜头限制在可用范围内。电影镜头标题显示通光 T 值，光圈控件使用几何 F 值。
4. 移动播放头，调整数值，松开后在该时刻写入整组参数。也可点「添加关键帧」保留当前值。示例：第 0 tick 设置 Standard 24 mm，第 20 tick 设置同一支镜头 70 mm，线性模式下第 10 tick 为 47 mm。换镜头时保持上一组参数到切换点。
5. 机位和旋转由 Flashback 处理。透视回放中，镜头轨道从首个生效的关键帧起控制视角；禁用轨道可恢复 Flashback 的 FOV。画幅与输出尺寸在 Flashback 设置。相机菜单、相册、拍摄按键均不进入回放画面。

## 当前范围

- 共享 One Mcoo 镜头档案、视场计算、深度分层和成像着色器。焦距影响构图，光圈和焦距参与景深计算，对焦距离以米为单位。采用全画幅基准，PK6 使用 Super 35。使用 Flashback 透视导出，暂不处理正交、全景和立方体导出。
- EV 控制显示画面亮度，快门作为关键帧信息保存。尚未实现快门积分、独立属性通道、Vector3 面板桥接和线性 HDR / Log 导出。镜头切换、插值、保存及预览不改写日常摄影配置。
- 请勿把 Flashback 的 EXR 容器选项当作已接通 One Mcoo HDR 的标志。开发测试中的色调映射前读数只作接口验证。

## 工程与兼容性

轨道 ID 为 `one_mcoo_camera`，每个关键帧保存镜头 ID、焦距（mm）、几何光圈、对焦距离（m）、快门时长（秒）、曝光偏移（EV）和 Flashback 插值模式。工程历史和时间轴使用同一种 JSON 表示。删除轨道后撤销历史仍可能包含镜头关键帧。

在单人隔离测试中，Flashback 退出回放时曾因 Voxy 的 `storage/LOCK` 仍在使用而无法清理临时目录。该轮 PNG 导出已完成。不要在游戏运行时手动移除锁文件。

## 开发验证

主模组执行 `gradlew build`；额外构建附属：`gradlew -PflashbackJar="路径/Flashback-0.43.6-for-MC26.2.jar" flashbackJar`。编译依赖沿用主项目的 `-PmodsDir` 配置。附属不打包 Flashback、ImGui 或测试代码。

仅在可丢弃的 `stableLab` 单人测试存档，使用 `tools/smoke` 的 Hook 加载 `tools/flashback` 下的测试类，附带 `lab.LinearHook` 测试 Mixin，启动参数 `-Dmcoo.flashbackTest=true`。测试将修改场景、创建回放 ZIP 和临时编辑工程、跳转回放、输出 PNG 序列并退出，勿在正式存档启用。检查 `STABLE` 日志、`omt-editor.json`、`probe-frames-*` 和 `screenshots/replay114.png`。
