# One Mcoo in Time

Minecraft 26.2 客户端摄影模组。使用 HiOre 控制拍摄，从 Iris 渲染管线取出同一帧的两种画面。

## 拍摄

1. 安装 Fabric Loader 0.19.3、Fabric API、Sodium 0.9.1、Iris 1.11.2 和 HiOre 26.56.79（均为 MC 26.2 版本）。
2. 开启 Iris 光影，在世界中构图。按 **F8** 打开摄影面板，可在按键设置中重新绑定。
3. 选择 **拍摄 PNG** 或 **同帧 EXR + PNG**。在游戏目录的 `screenshots/OneMcooInTime/` 中查看输出。按 Esc 返回取景。

| 输出 | 采集位置 | 适用范围 |
| --- | --- | --- |
| PNG | Iris 世界渲染结束，HUD 和面板绘制之前 | 已启用的 Iris 光影 |
| EXR | `composite5` 还原 Bloom Fog 深度增益之后、Bloom 合成与色调映射之前 | 仅 `ComplementaryUnbound_r5.10.1 + EuphoriaPatches_1.11.6`（按目录名匹配） |

模组在 Iris 编译 `composite5` 时向内存中的片元着色器加入采集分支，不改写光影文件。拍摄 EXR 时额外绘制一次到独立的浮点缓冲区。直接读取原始 `colortex0` 会保留 Bloom Fog 的临时增益，使玻璃前后的明暗关系失真。

EXR 使用无压缩 32 位浮点 RGB，保留输入数值。该光影的上游处理和色彩空间尚未标定，不能把它视作相机 RAW。Clair 在 Final Pass 后叠加的灯光不会出现在这个 EXR 中。其他光影暂时只开放 PNG。高分辨率拍摄同步回读显存，可能短暂停顿；编码与写盘在后台完成。

## 开发

使用 JDK 25。把对应的 HiOre 和 Iris JAR 放入 `libs/`，或传入 `-PmodsDir=路径` 指定依赖目录。构建产物位于 `build/libs/`。

```powershell
.\gradlew.bat build
```

沙箱运行时将上述全部依赖放到 `run/mods/`，光影放到 `run/shaderpacks/`。可选传入 `-Pworld=存档文件夹名` 快速进入 `run/saves/` 下的测试世界。

```powershell
.\gradlew.bat -PmodsDir=run/mods runClient
```

## 后续方向

验证场景线性与曝光标定、Linear DNG 和 Camera Raw 兼容性、独立监看 LUT 与机内调色、10-bit Log 录制。
