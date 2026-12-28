# Iris 光影实测与拍摄建议

对应 One Mcoo in Time 1.4.9 和 [Clair de Mcoo 6.0.3](https://github.com/RSEGordon/Clair-de-Mcoo/releases/tag/v6.0.3)。测试环境为 Minecraft Java 26.2、Fabric Loader 0.19.3、Iris 1.11.2、Sodium 0.9.1、Flashback 0.43.6、Vector3 1.4.1 r2、Windows 和 GeForce RTX 4070。

## 拍摄前先确认三件事

1. **布光。** 先让灯从侧面照向墙面，再把镜头移到灯前。灯头离开画面后，光束和墙上的受光范围应当保留。插入不透明挡板，受挡的光束应消失，移开后应恢复。若使用镜头畸变，观察画面边缘的光束和灯头是否对齐。
2. **星空。** 选择晴朗夜晚，开启光影的星点。使用透视和不透明背景，在 Flashback 的视频选项中启用星轨延时。先分别朝北、朝南导出短段。世界天轴默认指向正北上方 40°，转动镜头不会改变它。月亮、云和地景保留光影原有的运动。
3. **调色。** 需要 Log 时，检查导出窗口能否读取线性输入。先拍一段有明暗反差的画面，检查伴随的 MOV、镜头 CSV 与监看 LUT。切换光影、维度或配置后重新确认。没有受支持的线性输入时仍可使用普通视频。

## 版本对照

每行均在同一版模组上独立加载并导出。表内「程序」表示从光影自身的星点函数生成轨迹，「几何」表示沿用游戏的星点顶点和光影的天空绘制阶段。「线性」只记载是否识别到 Log 所需的输入。本轮完整 Log 交付使用 Unbound 与 Euphoria Patches 的组合。星空和光束的可见度仍受天气、曝光与光影参数影响。

| 光影与实测版本 | 星轨 | 线性 | 光束与拍摄提示 |
| --- | --- | --- | --- |
| Complementary Unbound r5.10.1 + Euphoria Patches 1.11.6 | 程序 | 是 | 完整回放与 Log 核对 |
| Photon 1.3b | 程序 | 否 | 星空对照关闭四类云，注意 STARS 选项 |
| iterationT 3.2.0 | 程序 | 否 | 常规合成 |
| iterationRP Alpha 0.8.9 | 程序 | 否 | 常规合成 |
| Rethinking Voxels r0.1 beta9 | 程序 | 否 | 注意星空亮度 |
| Rethinking Voxels r0.1 beta5 | 程序 | 否 | 注意星空亮度 |
| BSL 8.2.09 | 程序 | 否 | 常规合成 |
| Bliss 2.1.2 · Chocapic13 edit | 程序 | 否 | 常规合成 |
| Solas 2.7b | 程序 | 否 | **云选项报错**，北向有厚云遮挡 |
| Complementary Unbound r5.10.1 | 程序 | 是 | 常规合成 |
| Bloop 1.6.1 | 几何 | 否 | 注意原版云层遮挡 |
| Body Camera 1.5.2 | 几何 | 否 | 鱼眼变换前合成 |
| Derivative Main d24.4.14 | 程序 | 否 | 常规合成 |
| Helian MMCO 1.3.14 Sundial Lite edit | 程序 | 否 | 注意云层遮挡 |
| Helian MMCO 0.6.5 Sundial Lite edit | 几何 | 否 | 与 1.3 版路径不同 |
| HyperrealShaders（压缩包未标版本） | 程序 | 否 | 常规合成 |
| Just Colored Lighting 0.9.2 | 几何 | 否 | 灯光对照使用白天机位 |
| MakeUp Ultra Fast 9.5d | 几何 | 否 | 当前设置下星点较暗 |
| Mellow Shader 3.3 | 程序 | 否 | 常规合成 |
| SEUS PTGI HRR 3 汉化版 | 几何 | 否 | 还原半幅深度的视口 |
| Shrimple 0.12 | 程序 | 否 | **图元类型报错**，慎用于正式拍摄 |
| Sundial Alpha 2026-05-29 | 几何 | 否 | 常规合成 |
| Continuum 2.0 Redux | 程序 | 否 | **缺失查色文件**，请先核对资源 |
| AstraLex V93.0 | 程序 | 否 | 大型天体与极光由光影绘制 |

### 三项需要留意的原生提示

对照环境仅加载 Fabric API、Iris、Sodium 和记录画面的测试探针，仍然出现下列日志。相关版本能输出本轮实测画面，正式使用前应复核光影本身。

- Solas 报告 `Unrecognized clouds setting: false`。如果看不到星轨，先换一个云量较少的时间与朝向。
- Shrimple 重复报告 `GL_INVALID_OPERATION` 和 `primitive mode match`。不能仅凭截图正常判定长时间渲染可靠。
- Continuum 未读取到 `InternalLib/Samplers/colorLookup3D.DAT`。色彩可能受影响。

## 检查范围

星轨部分每套导出 9 组 960 × 540 的八帧序列和一段视频。包含南北同角度、反向、向东、摇摄以及月亮运动时开关星轨的对照。7 组带轨迹的序列中，记录的单位天轴向量均保持不变。星点太暗或云层遮挡时，画面上的轨迹可能不可辨认。

光束部分每套检查 14 个机位或场景状态，另读回 13 个光层。包括侧面、背后、16 盏灯、透明和蓝色玻璃、不透明墙及移墙恢复。各套的背面挡板挡光时光层读数为零，移除后恢复到未遮挡参考亮度的 99.93%–100.11%。这些读数来自该测试场景的光层，不能直接当成材料透射率。

普通光束尽量共用 Iris 渲染阶段。遇到自定义深度布局或最终镜头变换，需要识别对应的绘制方式。不同版本即使名称接近，星点也可能从着色程序改为原版几何。未知路径保持原光影的常规绘制。无法确认星点来源时，星轨入口会提示不可用。

[Flashback 回放导出](flashback.md) · [Clair 回放布光](https://github.com/RSEGordon/Clair-de-Mcoo/blob/v6.0.3/docs/vector3.md)
