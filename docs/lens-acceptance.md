# 镜头与输入验收 · 2026-12-21

基线 `e5fd756`，另含本轮输入优先级修复。隔离世界 One Mcoo Optics Lab，MC 26.2、Java 25、Iris 1.11.2、Clair 3.3.0、Complementary Unbound 5.10.1 + Euphoria 1.11.6，1280×720。测试驱动只在开发客户端装载。

## 结果

|检查|实测|
|---|---|
|9 组器材逐项切换|49/49 逐支切到最短、最长焦距，检查端点和实际可用最大光圈，断言通过。另一次逐支检查了 2 个预览角度。|
|变焦|Voyager 到达 28/F4、400/F8，滚轮非整档停在 57.18002 mm。PK6 六个焦段全开均为 T2，基准曝光对应 1/1000 秒。|
|收藏|8 个跨组条目写入配置，测试第二页及星标。|
|移轴|24 mm F3.5 上移 4 mm，场景向下移动 142 px，理论 1280×4/36 = 142.22 px。倾斜 6° 对照灰度平均绝对差 2.85/255；倾斜效果另看样张，不将亮度差解释为分辨率。|
|按键链路|通过 Minecraft KeyboardHandler 发送 E 按下、重复与释放，背包点击队列为空；X 打开 Fn。移轴方向键与 Shift + 方向键分别改变 1 mm、0.5°；Space 保存照片 `20261221_005734_810`，跳跃未按下、无待消费点击。|

## 复核方法

`/function omit_lab:lantern`，固定机位、A 档、ISO 100。依次拍 Noctilux-M 50 F0.95、Helios 44-2 58 F2、Planar AE 50 F2.8、PK6 50 T2、Venus 50 T2.9 和 Axis TS 24 F3.5 原位、上移 4 mm、复位后倾斜 6°。焦点 3 m，Venus 用 10 m。由 `python tools/check_lenses.py run/screenshots/OneMcooInTime 20261221_005022_704` 检查 8 张原图的 EXIF 与位移。换环境请传自己的起始文件名。EXIF FNumber 记录几何光圈而非 T 值。

![同场景成像](images/lens-tests.jpg)

![器材库](images/lens-library.jpg)

限制：端点测试不等于所有镜头逐像素标定。结构数据、近似方法和出处见[镜头档案](lenses.md)。本次输入测试覆盖游戏常规事件分发，无法阻止独立轮询物理键状态的第三方程序。
