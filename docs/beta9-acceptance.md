# One Mcoo in Time · Beta 9 验收报告

日期：2026-12-21。环境：Windows 11、RTX 4070、Java 25、MC 26.2、Fabric、Iris 1.11.2、HiOre 26.56.79、Clair 3.3.0、Complementary Unbound 5.10.1 + Euphoria 1.11.6。测试世界：One Mcoo Optics Lab。窗口 1280×720。按功能分阶段用开发驱动操作客户端，结束后移除驱动并重新构建。文中截图为缩略图，像素检查使用原始输出。

## 1. 胶片整卷流程：通过

1. 选择 120、6×17、Tri-X 400，装 Super-Takumar 50 mm。单反观察彩色场景，拍摄一帧后按 Backspace，未显示未完成卷。换旁轴、再换回单反，累计三次曝光后退出客户端。
2. 核对暂存目录有三帧，编号 001–003，累计用量为 180、360、540；相册根下无该卷。配置保存 `roll.120.TRIX=540`。
3. 重新启动，日志 `RESUME FILM TRIX M617 1`。拍第四张后显示整卷完成，自动出现一个 `ROLL_20261221_014255_458_120_Kodak_Tri-X_400` 目录，暂存目录消失。没有冲洗或扫描操作。
4. 四张均为 1280×427，逐像素检查每个像素的最大通道差为 0。机内接触表按 001–004 排列；Enter 能打开单张并显示焦距、曝光和卷名。回到胶卷页按 R，显示新卷 4 张。

![卷中取景与未公开状态](images/roll-pre.jpg)

![完成后接触表](images/contact.jpg)

[单张回放](images/review.jpg) · [135 暗盒](images/roll135.jpg) · [120 卷轴](images/roll120.jpg) · [用尽提示](images/rollempty.jpg)

**混拍测试**：Gold 200 标准 135 拍一张，剩 35；切到 XPan 剩 20，再拍一张，回标准剩 33，换卷再切回仍为 33。120 HP5 Plus 直接模拟扣减六次 6×6，切 6×9 后剩 4。另用 Velvia 50 的 6×17 连按五次，只保存四张，第五次拒绝。混拍与上限检查在整卷公开机制接入前完成；最后的跨重启用例验证了整卷公开和换卷。

## 2. 画幅、介质和测光：通过所列用例

|同一支 50 mm、同一机位|1280×720 下有效输出|
|---|---|
|135 / XPan|1080×720 / 1280×473|
|120 645、6×6、6×7、6×8|972×720、720×720、887×720、977×720|
|120 6×9、6×12、6×17|1080×720、1280×640、1280×427|

![画幅对照](images/gates.jpg)

18 款胶卷逐一核对 EXIF 名称、ISO、输出尺寸、亮度变化及彩色/黑白通道。六款黑白负片和 Scala 反转片通道差为 0。6 款相纸均为 810×900，除边框后 720×720。Peach Milk 在显影期间追加按快门，余量仍为 7/8。胶片与相纸图集来自接入整卷归档前的感光测试，不能据此推断正式版允许提前查看。

[18 种胶卷](images/film.jpg) · [6 种相纸](images/paper.jpg) · [渐显过程](images/instant.jpg)

Portra 400、F4 固定灯景，五种测光方式分别得到约 1/4000、1/3200、1/1000、1/8000、1/3200 秒。高光优先达到快门上限时仍报告 +0.82 EV。切 M 档后锁定测光，改变补偿时快门保持 1/3200 秒，测光保持 −1.525 EV，偏差随目标变化。单反眼平、腰平和旁轴均在沙箱切换；裂像、黄斑、微棱、腰平反像只出现在观察端。下图为对焦辅助开发阶段截图，最终光学取景见第 1 节。

![胶片测光](images/meter.jpg)

[对焦屏、腰平与成片](images/finder.jpg)

## 3. 镜头与输入

原有 49 支端点和按键测试先行保存于[镜头验收报告](lens-acceptance.md)。新增 6 支经典头的标称焦距逐一切换；另测幻想饼干头在 9、532.3092、1200 mm 三处都可从 F0.95 收到 F22。沧野 1250 抬镜调节光圈后仍为 F36。紫霞仙子实拍 F1.8 和 F7.1。以上为功能测试，不是实物 MTF 标定。

[经典镜头库](images/classic.jpg) · [抬镜样张](images/pipe-shot.jpg) · [紫霞仙子样张](images/purple-shot.jpg)

**思锐修正**：16:9 取景，Venus 50 T2.9 1.6× 的原生 PNG/DNG/EXR 均为 1280×450。10 m 和 2 m 两组原片误差均不超过 0.5 LSB。把旧图裁到同一范围，在同一灯景统计 `B−R>35 且 B>90` 的像素由 22105 降到 443。这是检查过量蓝线的场景指标，不能等同于真实镜头误差。2 m 样张可见竖椭圆。未实测太阳直射或所有光影组合。

![上旧下新](images/venus-compare.jpg)

[近焦椭圆](images/venus-oval.jpg) · [PK6、Helios、Contax、紫霞仙子同场景](images/reference-gallery.jpg) · [公开样片对照依据](beta9-technical.md)

**运动相机**：旧 `DIGITAL + DJI` 配置启动为 ACTION / DJI；注入鼠标位移后玩家偏航变化 3°，W 使前进绑定按下，Tab 打开控制中心时释放光标，关闭恢复捕获；切回普通数码后为 SONY。相册 F4 输入含中文的备注并检查配置落盘。测试机使用隔离存档，没有加入线上服务器。

![运动机控制中心](images/action.jpg)

## 4. 重现与边界

在项目根目录执行下列脚本，路径和首张文件名换成自己的原图。胶片序列需先拍完整卷，按测试顺序复制到单独目录再运行；脚本不读取半卷。依赖 Pillow、numpy；RAW 校验另需 OpenCV、tifffile。

```powershell
python tools/check_lenses.py run/screenshots/OneMcooInTime 20261221_005022_704
python tools/check_analog.py run/screenshots/OneMcooInTime 20261221_011324_000 20261221_011728_760 run/checks
python tools/check_gates.py run/screenshots/OneMcooInTime 20261221_012453_085 run/checks/gates.jpg
```

未覆盖：Lightroom Classic 本机导入、Fly 联机实驾、Jagger 驾驶舱、全部光影色域标定、任意第三方独立键盘轮询和断电故障注入。开发客户端报告离线账户证书 HTTP 401；本地世界和文件检查正常。Flashback 不在本版范围。
