# Vector3 第三方扩展 API 建议

这份内容用于和 Ryan100c 讨论 One Mcoo 的 Flashback 兼容，不要求 Vector3 绑定 One Mcoo，也不要求 Vector3 依赖 One Mcoo。

## 当前源码已经可以使用的部分

Vector3 当前已经公开了几个足以做实验的类：

- `ml.mypals.vectorthree.fb.custom.CustomKeyframeType<T>`
- `ml.mypals.vectorthree.fb.custom.CustomKeyframes.register(...)`
- `ml.mypals.vectorthree.fb.channel.Channels.register(...)`
- `ml.mypals.vectorthree.fb.channel.ChannelSpec<R>`

One Mcoo 可以据此注册自己的 `CustomKeyframeType<McooCameraState>`，再注册焦距、光圈、对焦距离和 EV 等属性通道。

## 当前集成的风险

1. 这些类目前更像 Vector3 内部实现的一部分，没有单独的稳定 API 版本。
2. Vector3 通过 `FlashbackGsonMixin` 和 `KeyframeTypeAdapterMixin` 为 Flashback 增加自定义关键帧序列化。第三方模组如果自己重复这套 Mixin，容易随着 Flashback 更新失效。
3. Vector3 当前构建目标是 Minecraft 26.3，而 One Mcoo 当前目标是 Minecraft 26.2。
4. `Channels.TrackHolder`、按属性遮罩和时间轴属性面板依赖 Vector3 的 Mixin 扩展。One Mcoo 需要检测 Vector3 版本，不能只假定类存在。

## 建议增加的稳定门面

可以在 Vector3 中增加一个很小的 API 包，例如：

```java
package ml.mypals.vectorthree.api;

public final class Vector3Api {
    public static int apiVersion();
    public static void registerKeyframeType(CustomKeyframeType<?> type);
    public static void registerChannels(KeyframeType<?> type, ChannelSpec<?> spec);
}
```

实现内部仍然可以调用现有的 `CustomKeyframes.register` 和 `Channels.register`。这样 One Mcoo 不需要依赖 Vector3 的内部启动类或复制注册逻辑。

## 更需要 Flashback 提供的接口

Vector3 当前通过 Mixin 修改 Flashback 的 Gson 适配器，使自定义关键帧可以保存和读取。长期来看，Flashback 本身最好提供：

- 自定义 `KeyframeType` 注册。
- 自定义关键帧序列化 / 反序列化注册。
- 自定义关键帧创建弹窗或属性面板注册。
- 回放 tick、导出 tick 和当前相机渲染阶段的稳定访问接口。
- 色调映射前的颜色、深度或渲染目标访问接口。

## One Mcoo 的接入方式

One Mcoo 不会修改 Vector3 的 Screen VFX 数据结构，也不会在预览窗口打开自己的相机菜单。它只注册自己的 `McooCameraState` 轨道：

```text
lensId
focalLength
aperture
focusDistance
shutterSpeed
exposureCompensation
```

没有 Vector3 时由 One Mcoo 提供简化的 Flashback 属性面板；装有 Vector3 时使用 Vector3 的时间轴和按属性打关键帧功能。

## 可直接发给 Ryan100c 的简短说明

> One Mcoo 正在计划增加 Flashback 附属，让 Flashback 相机负责位置和运动，One Mcoo 负责虚拟镜头、焦距、光圈、对焦距离、快门和 EV。我们希望在安装 Vector3 时复用它的 CustomKeyframeType、属性通道和侧边属性面板；未安装 Vector3 时由 One Mcoo 提供简化编辑器。当前源码已经可以通过 CustomKeyframes.register 和 Channels.register 做实验，但这些类还不像稳定的第三方 API。是否可以增加一个很薄的 Vector3Api 门面，以及为外部关键帧扩展提供版本号和注册文档？Flashback 自定义关键帧的 Gson 注册也希望未来能有稳定接口。我们可以先提交一个不包含 One Mcoo 代码的通用 API PR。
