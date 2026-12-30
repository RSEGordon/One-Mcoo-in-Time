# One Mcoo in Time 1.4.12

**Minecraft Java 26.2 · Fabric 客户端**

## 修复 8K 分块拍照崩溃

同时使用 Iris 光影和内置 Emergency Exit 的 Vector3 时，如果游戏窗口比分块大，按下快门可能导致客户端崩溃。现在深度纹理会按实际渲染尺寸复制。「8K 分块」和「8K → 4K」都可以继续使用，无需缩小窗口。

## Flashback 截图保留当前镜头

使用 Flashback 的「导出截图」并选择透视投影时，截图会沿用当前机位和 Mcoo 的焦距、对焦、曝光、白平衡、滤镜及胶片设置。关闭 Mcoo 镜头后，截图仍使用原生视角。

截图会按导出宽高比计算视场角。要让构图与预览一致，请选择相同的宽高比。峰值显示、斑马线和焦平面辅助只在预览时显示。

## 安装

退出游戏，用 `one-mcoo-in-time-1.4.12+mc26.2.jar` 替换客户端 `mods/` 里的旧版。保留 Fabric API 和 HiOre 26.70.90 或以上版本。

[完整改动](https://github.com/RSEGordon/One-Mcoo-in-Time/compare/v1.4.11...v1.4.12)
