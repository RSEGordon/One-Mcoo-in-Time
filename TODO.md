# One Mcoo in Time 开发路线

## Flashback 附属与 Vector3 联动

目标：让 Flashback 负责虚拟摄影机的位置、旋转和时间轴，让 One Mcoo 负责镜头、曝光、景深、光学效果和最终成像。预览窗口不打开 One Mcoo 的取景器或品牌相机菜单，参数全部放在 Flashback 风格的侧边属性栏。

### 阶段 0：接口可行性探针

- [ ] 确认 Flashback 26.2 的当前回放 tick、导出 tick、相机变换和目标输出画幅接口。
- [ ] 确认能否在 Flashback 色调映射前取得场景颜色、深度和可用的渲染目标。
- [ ] 创建最小自定义关键帧，验证保存、重载、时间轴插值和导出时应用。
- [ ] 在没有 Vector3 的客户端中验证 One Mcoo 自己的 Flashback 轨道。
- [ ] 在装有 Vector3 的客户端中验证 Vector3 `CustomKeyframeType` 和 `ChannelSpec` 桥接。

### 阶段 1：镜头状态轨道

- [ ] 新建独立的 `McooCameraState`，脱离 `Viewfinder` 和普通拍摄 UI。
- [ ] 侧边栏显示镜头标题、焦段、焦距、光圈、对焦距离、快门和 EV。
- [ ] 镜头型号使用保持式关键帧，焦距、光圈、对焦距离和 EV 支持插值。
- [ ] Flashback 相机轨道负责位置和旋转，One Mcoo 轨道负责镜头 FOV 和光学表现。
- [ ] 处理 Flashback 原生 FOV 与 One Mcoo 焦距之间的优先级。

### 阶段 2：成像接入

- [ ] 将 One Mcoo 光学渲染器接到 Flashback 虚拟相机。
- [ ] 接入焦距、画幅、光圈和对焦距离。
- [ ] 接入镜头畸变、呼吸、柔光、星芒、衍射和镜头特性。
- [ ] 接入 EV 后期补偿，并确认 Flashback 是否提供色调映射前的线性输入。
- [ ] 再决定快门是只驱动运动模糊，还是参与更完整的时间采样。

### 阶段 3：Vector3 协作

- [ ] 使用 Vector3 的属性通道显示单独的焦距、光圈、对焦距离和 EV 关键帧。
- [ ] 只复用 Vector3 的时间轴和属性编辑框架，不把 One Mcoo 参数塞进 Screen VFX 数据结构。
- [ ] 向 Ryan100c 提交稳定的第三方注册 API 建议，见 `docs/vector3-api-request.md`。
- [ ] 保留 Vector3 未安装时的 One Mcoo 原生 Flashback 编辑器。

## 真正 CFA RAW

- [ ] 设计虚拟 Bayer 传感器和传感器配置文件。
- [ ] 将当前 3 通道线性 RGB DNG 与新的 CFA DNG 区分开。
- [ ] 增加 BlackLevel、WhiteLevel、CFA pattern、ColorMatrix 和 AsShotNeutral 标签。
- [ ] 实现 RAW 去马赛克和兼容旧 Linear DNG 的显影路径。
- [ ] 静态 CFA RAW 稳定后，再单独评估 RAW 视频。
