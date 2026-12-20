# One Mcoo in Time

Minecraft 26.2 客户端摄影模组。通过 HiOre 控制拍摄，从 Iris 渲染管线取得同帧 PNG、Linear DNG 和 EXR，也可以录制 M-Log 视频。

## 拍摄

1. 安装 Fabric Loader 0.19.3、Fabric API、Sodium 0.9.1、Iris 1.11.2 和 HiOre 26.56.79（均为 MC 26.2 版本）。
2. 开启 Iris 光影。在世界中按 **F8** 直接打开电子取景器，可在按键设置中重新绑定。
3. 按 **X** 打开 Fn，选择输出格式，按空格拍照。照片保存在游戏目录的 `screenshots/OneMcooInTime/`。按 Tab 打开 HiOre 面板。

## 取景器

| 操作 | 功能 |
| --- | --- |
| D / DISP、X / Fn、/ 或 ? 按钮 | 切换标准、测光、极简、净屏；打开快捷设置；查看帮助 |
| Fn 内 | 点击或滚轮调节，右键反向；方向键选择，方括号调整，Esc 返回 |
| 右键拖动、滚轮 | 独立转动取景器、切换 14–600 mm 镜头（按 36 mm 水平画幅计算） |
| 拖动中键、按住中键滚动 | 左右上下平移、前后位移。以当前相机为基准，遇方块收近 |
| 1、2、P | 记录相对机位 A 和 B，在两者之间平滑移动 5 秒；P 可中止 |
| M、I、W、T | A 光圈优先 / M 手动、ISO、白平衡、单张 / 2 秒 / 10 秒自拍 |
| 左键、A | 选择持续采样深度的屏幕焦点、循环光圈 F1.2–22 / 关闭景深 |
| Q / E、G、H | 横滚、三分线、隐藏取景信息 |
| [ / ]、C | 每次 1/3 档曝光补偿、切换 Standard / Chrome / Cinema / Mono |
| F、空格或回车 | 选择照片格式、拍摄 |
| V | 开始或停止 M-Log 录制 |
| R、Tab、Esc | 重置镜头及调色、返回面板、退出 |

相机偏移在原相机及 Fly / Jagger 的姿态对齐后叠加，不转动玩家。测光 DISP 显示最终相机横滚和显示画面亮度直方图。曝光标尺为相对曝光设置，不是 RAW 测光表。A 档以 F4、1/250、ISO 100 为基准自动配平快门，手动调快门会进入 M 档。快门和 ISO 模拟曝光增益，不产生运动模糊或噪点。

机位、焦距和横滚改变构图。景深、风格、白平衡和曝光设置仅影响预览和 PNG，不烘焙进 DNG、EXR 或 Log。景深使用 Iris 不透明深度，玻璃和光束本身没有独立焦平面。

## 文件与色彩

| 输出 | 采集位置 | 适用范围 |
| --- | --- | --- |
| PNG | Iris 世界渲染结束，HUD 和面板绘制之前 | 已启用的 Iris 光影 |
| EXR | `composite5` 还原 Bloom Fog 深度增益之后、Bloom 合成与色调映射之前 | 仅 `ComplementaryUnbound_r5.10.1 + EuphoriaPatches_1.11.6`（按目录名匹配） |
| Linear DNG | 与 EXR 共用浮点底图，16 位 RGB，带缩略图 | 同 EXR |
| M-Log | 与 EXR 相同的场景来源，独立于取景器风格 | 同 EXR，另需 FFmpeg |

模组在 Iris 编译 `composite5` 时向内存中的片元着色器加入采集分支，不改写光影文件。拍摄 EXR 时额外绘制一次到独立的浮点缓冲区。直接读取原始 `colortex0` 会保留 Bloom Fog 的临时增益，使玻璃前后的明暗关系失真。

EXR 使用无压缩 32 位浮点 RGB。DNG 为虚拟相机 LinearRaw，不模拟拜耳阵列。暂以线性 sRGB / D65 为工作假设，光影的上游处理与色彩仍未标定。每张照片以能覆盖峰值的最小非负整数档 `s` 统一缩放三个通道，写入 `BaselineExposure=s`。从原始样本还原：`RGB = uint16 / 65535 × 2^s`。负值和非有限值写为零。各软件的默认显影曲线可能不同。若需精确保留浮点输入，请同时保存 EXR。

### M-Log v1（实验）

运行游戏的环境须能从 PATH 找到支持 `prores_ks` 的 `ffmpeg`。输出到 `videos/OneMcooInTime/`：ProRes 422 HQ MOV、配套 1D `.cube` 和编码日志。使用 10-bit 4:2:2、固定 30 fps，无音频，奇数宽高补齐到偶数。退出取景器或分辨率改变会停止录制。等待写盘完成后再关闭游戏。

编码曲线 `y = ln(1 + 64 × clamp(x, 0, 16)) / ln(1025)`，逆变换 `x = (1025^y - 1) / 64`。按 BT.709 矩阵、视频范围解码后使用配套 LUT 预览；LUT 包含 `x/(1+x)` 高光压缩和 sRGB 显示转换，不是场景线性逆变换。该曲线为自定义格式，不套用其他品牌 Log 配置。

照片和视频都需同步回读显存。编码和写盘在后台执行，录制负载过高时会重复上一帧以保持时长。建议先用较小窗口试拍。

## 可选：Clair HDR 摄影联动

安装 Clair de Mcoo 3.2.0（HDR API v1）后，支持的摄影配置显示 `CLAIR HDR`。仅在 DNG、EXR 或视频采样帧，模组将同尺寸的浮点光照增量按 `底图 + 光照` 合成一次。成功接收光照层后，照片保存提示带有 `Clair`。未安装、接口不兼容或该帧没有匹配的光照层时仍输出 Iris 底图。

v1 包含主光束、镜面、折射与反射光束及光斑。亮度为相对值；光斑仍依赖显示画面的材质响应。Clair 的 Bloom、星芒、载具点光源和尾焰只出现在正常渲染的 PNG 中。

## 开发

使用 JDK 25。把对应的 HiOre、Iris 和 `clair-de-mcoo-3.2.0+mc26.2.jar` 放入 `libs/`，或传入 `-PmodsDir=路径` 指定依赖目录。Clair 仅作编译依赖，也可通过 `-PclairJar=路径` 单独指定。构建产物位于 `build/libs/`。

```powershell
.\gradlew.bat build
```

沙箱运行时将上述全部依赖放到 `run/mods/`，光影放到 `run/shaderpacks/`。可选传入 `-Pworld=存档文件夹名` 快速进入 `run/saves/` 下的测试世界。

```powershell
.\gradlew.bat -PmodsDir=run/mods runClient
```

## 后续方向

以静态摄影为主线，详见 [开发路线与 Flashback 联动计划](TODO.md)。
