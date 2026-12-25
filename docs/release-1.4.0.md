# One Mcoo in Time 1.4.0 更新公告

**Minecraft Java 26.2 · Fabric · 客户端**

现在可以在同一格底片上拍两次，收卷后自己调药温，冲完再从密度母版反复扫描。用 Flashback 拍视频时，也可以按帧查到当时的焦距、光圈和曝光。

## 从取景器到暗房

- **对焦与测光**　I 和 W 正反切换四种对焦屏。黄斑用 Z 放大 2 倍，腰平放大 4 倍。单反可用 K 预览景深，也可开启单张反光板预升。按 J 取出手持表，滚轮试算不同光圈的建议快门，机身设置保持不变。
- **同格再曝光**　在 Tab → 胶片相机 → 胶片实验选择「上一格再曝光」，下一次快门会叠加到上一格。请在末格自动收卷前操作。还可模拟过期、存放、走片划痕和片面起伏。确认「打开后盖」会造成不可逆的漏光。
- **整批冲洗**　在 Backspace → 胶卷暗盒打开待冲卷，用方括号调药温，范围为标准温度上下 5 °C。Q 加入队列，Enter 确认整批，冲洗时按 P 在画格间暂停。中断后重开已开始的卷可按原工艺续冲。
- **重新扫描**　新冲的胶卷保留密度母版。展开胶片条，N 切换正负像，上下键调曝光，方括号和逗号、句号调色偏，D 切换扫描密度上限，P 输出 16 位 RGB PNG。旧卷仍可读取，扫描时保留原图。

拍立得新增显影温度、滚轮布药和早期受光模拟。长曝光会按激光的移动和停留时间累积热损伤。数码机可映射局部坏点，新增的坏行或坏列需要在器材库按住 Shift 点击更换虚拟传感器。

## 视频与摄影实验室

- 新增波形图、RGB Parade、矢量示波器、监看 EI 和仅监看 LUT。视频可设置快门角、逐行读取时间、安全框与 A/B 拉焦。示波器取样自光影输入，快门角用于计算曝光。
- Flashback 导出 Log MOV 时同步写出 `.mov.camera.csv`，记录逐帧焦距、光圈、焦点、快门、ISO、曝光增益和白平衡。调整了 Flashback 0.43.6 的中文字体加载，以及 Voxy 回放缓存的备用位置。
- 使用兼容 HDR 光影时，在数码机的测光菜单打开「摄影实验室」，可查看场景明暗分布、传感器和镜头报告，导出 CSV 或打印为 A4。报告反映游戏模型和当前输入，已经剪切的高光无法靠 Log 恢复。

## 安装与备份

请先备份摄影项目的整个 `Film` 目录、相机配置和回放工程，保留待冲目录、`.omtneg` 母版及穿孔遮罩。冲洗时请留足临时空间，回退旧版前先完成新卷的冲洗并备份。

关闭游戏，将旧版 OMT 客户端替换为 [one-mcoo-in-time-1.4.0+mc26.2.jar](https://github.com/RSEGordon/One-Mcoo-in-Time/releases/download/v1.4.0/one-mcoo-in-time-1.4.0%2Bmc26.2.jar)。需要 Java 25、Fabric Loader 0.19.3 或更高、Fabric API 和 HiOre 26.56.79 或更高。回放联动按 Flashback 0.43.6 测试，Log 视频需要 FFmpeg。

[操作指南](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.4.0/docs/darkroom-1.4.md) · [测试与限制](https://github.com/RSEGordon/One-Mcoo-in-Time/blob/v1.4.0/docs/1.4-validation.md) · [完整改动](https://github.com/RSEGordon/One-Mcoo-in-Time/compare/v1.3.4...v1.4.0)
