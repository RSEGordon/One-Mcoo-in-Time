# One Mcoo in Time · 摄影与成像参考文献

[镜头](#镜头规格与实拍样片) · [胶片](#相机模型与感光材料) · [曝光](#相机与闪光灯操作手册) · [RAW](#raw去马赛克与线性图像) · [Log](#log-曲线与色域) · [视频](#lut视频编码与色差) · [回放](#高分辨率拍照回放与星轨) · [代码](#项目技术说明与验证代码) · [录音](#相机录音来源)

这里把资料按拍摄、成像、显影和交付的顺序排列。想查某支镜头或某卷胶片，先看器材档案与厂商数据表。想还原导出文件的数值，请按文件类型查看 RAW、Log 编码或视频电平章节。

**阅读约定**　「项目」指向本仓库的实现、验证代码和使用说明。厂商数据表描述真实器材，标准解释格式与信号约定。标为「延伸阅读」或「对照」的文献供比较原理与方法，不能据此推断模组采用了论文中的全部算法或通过了相应认证。

## 镜头规格与实拍样片

规格表用于设定焦距、光圈和最近对焦距离。实拍样片用于对照旋焦、焦外、呼吸效应和变形镜头拉丝。

- Helios 44-2 · [JAPB 规格](https://japb.net/gear/gear-review-index/ds_helios-44-2/) · [John Mak 旋焦样片](https://johnmakphotography.com/helios-44-2-bokeh-sample-images/) · [Martin 在 phillipreeve.net 的 Helios 44 同族镜头评测](https://phillipreeve.net/blog/review-helios-44/)
- Leica Summilux-M · [28 mm](https://leica-camera.com/en-GB/photography/lenses/m/summilux-m-28mm-f1-4-asph-black/technical-specification) · [35 mm](https://leica-camera.com/en-GB/photography/lenses/m/summilux-m-35mm-f1-4-asph-black/technical-specification) · [50 mm](https://leica-camera.com/en-US/photography/lenses/m/leica-summilux-m-50-f14-asph-black/technical-specification)
- Leica Noctilux-M · [35 mm F1.2](https://leica-camera.com/en-int/photography/lenses/m/noctilux-m-35mm-f1-2-asph-black/technical-specification) · [50 mm F0.95](https://leica-camera.com/en-int/photography/lenses/m/noctilux-m-50mm-f0-95-asph-black/technical-specification) · [75 mm F1.25](https://leica-camera.com/en-int/photography/lenses/m/noctilux-m-75-f1-25-asph/technical-specification)
- Sony · [CineAlta SCL-PK6 手册 PDF](https://pro.sony/s3/cms-static-content/uploadfile/91/1237494512691.pdf) · [Tom Keller 的 CineAlta 实拍对比](https://tomkeller.net/en/post/sony-cinealta-prime-test/) · [FE 50 mm F1.8 规格](https://www.sony.com/electronics/support/lenses-e-mount-lenses/sel50f18f/specifications)
- [True Lens Services 的 Zeiss Contax AE/MM 改装规格](https://truelens.co.uk/zeiss-contax)
- SIRUI Saturn 与 Venus · [规格表](https://store.sirui.com/pages/lens-spec-table) · [Venus 系列](https://store.sirui.com/products/sirui-venus-anamorphic-lens-kit) · [Venus 50 mm T2.9 官方样片](https://store.sirui.com/products/50mm-t2-9-1-6x-full-frame-anamorphic-lens) · [Daniel Grindrod 实拍](https://danielgrindrod.com/blog/sirui-50mm-review)
- [OMT 镜头档案](docs/lenses.md) · [OMT 样片与光学效果对照](docs/beta9-technical.md)

### 经典镜头与同系列版本

- JAPB 器材档案 · [Canon FD 35 mm F2 银圈版](https://japb.net/gear/gear-review-index/ds_canonfd35f2chrome/) · [Jupiter-9](https://japb.net/gear/gear-review-index/ds_jupiter-9/) · Super-Takumar 50 mm F1.4 的[八片版](https://japb.net/gear/gear-review-index/ds_pentax-super-takumar-50f14-8e/)和[七片版](https://japb.net/gear/gear-review-index/ds_pentax-super-takumar-50f14-7e/)。同一支镜头可能存在多个光学版本，查询镜片数量或最近对焦距离时要核对具体版本。
- [尼克尔千夜一夜物语第 5 话](https://imaging.nikon.com/imaging/information/story/0005/) · [JAPB 的 Nikkor AI 105 mm F2.5 档案](https://japb.net/gear/gear-review-index/ds_nikkor-ai-105f25/)。这些资料用于查阅 105 mm F2.5 系列的设计沿革。游戏中使用 AI-S 名称，不能直接套用 AI 版的机械参数。
- Ken Rockwell，[Leica Elmar 135 mm F4（1960–1965）](https://www.kenrockwell.com/leica/135mm-f4.htm)。另见[索尼日本 FE 50 mm F1.8 规格](https://www.sony.jp/ichigan/products/SEL50F18F/spec.html)。游戏内的趣味镜头名称、原创镜组和夸张变焦范围以模组设定为准。

### 焦距、画幅与移轴

- Edmund Optics，[Understanding Focal Length and Field of View](https://www.edmundoptics.com/knowledge-center/application-notes/imaging/understanding-focal-length-and-field-of-view/) · Nikon，[Understanding Focal Length](https://www.nikonusa.com/learn-and-explore/c/tips-and-techniques/understanding-focal-length)。同一焦距在不同画幅上的视角不同。变形宽银幕还要考虑水平挤压倍率，裁切后的输出比例也会影响构图。
- Pharr、Jakob、Humphreys，《Physically Based Rendering》第四版（下称 PBRT 4e）· [相机接口](https://pbr-book.org/4ed/Cameras_and_Film/Camera_Interface) · [投影相机模型](https://pbr-book.org/4ed/Cameras_and_Film/Projective_Camera_Models)。第三版的 [Realistic Cameras](https://pbr-book.org/3ed-2018/Camera_Models/Realistic_Cameras) 进一步介绍多片镜组与出瞳采样，可与项目的薄透镜近似比较。
- RP Photonics Encyclopedia · [焦距与成像关系](https://www.rp-photonics.com/focal_length.html) · [F 数与通光量](https://www.rp-photonics.com/f_number.html) · [入瞳和出瞳](https://www.rp-photonics.com/entrance_and_exit_pupil.html)。Potmesil、Chakravarty（1981），[A Lens and Aperture Camera Model for Synthetic Image Generation](https://doi.org/10.1145/965161.806818)。
- [铭匠 Tilt 50 mm F1.4](https://ttartisan.store/products/tilt50mm)。倾斜镜头可以改变焦平面的方向。OMT 的这支镜头支持旋转和倾斜，平移控制见 Axis TS 档案。变形镜头的方向性放大原理可对照[变形棱镜对](https://www.rp-photonics.com/anamorphic_prism_pairs.html)，实际镜头结构以厂商资料为准。
- 项目 · [镜头参数](src/main/java/dev/mcoo/time/LensSpec.java) · [有效画幅与遮幅](src/main/java/dev/mcoo/time/LensGeometry.java) · [对焦伸长与视角换算](src/main/java/dev/mcoo/time/LensCalibration.java) · [焦距换算脚本](tools/lens_calibration.py) · [镜头档案检查](tools/check_lenses.py)

### 景深、散景与像差

- Edmund Optics · [景深与焦深](https://www.edmundoptics.com/knowledge-center/application-notes/imaging/depth-of-field-and-depth-of-focus/) · [艾里斑与衍射极限](https://www.edmundoptics.com/knowledge-center/application-notes/imaging/limitations-on-resolution-and-contrast-the-airy-disk/) · [分辨率](https://www.edmundoptics.com/knowledge-center/application-notes/imaging/resolution/) · [调制传递函数（MTF）](https://www.edmundoptics.com/knowledge-center/application-notes/imaging/modulation-transfer-function-mtf-and-mtf-curves/)。对焦平面内的细节、焦外光点大小与高光轮廓应分开比较。
- RP Photonics · [摄影物镜](https://www.rp-photonics.com/photographic_objectives.html) · [景深与弥散圈](https://www.rp-photonics.com/depth_of_field.html) · [渐晕](https://www.rp-photonics.com/vignetting.html) · [光学像差](https://www.rp-photonics.com/optical_aberrations.html) · [球面像差](https://www.rp-photonics.com/spherical_aberrations.html) · [轴向与横向色差](https://www.rp-photonics.com/chromatic_aberrations.html)。另见 [Edmund Optics 的畸变说明](https://www.edmundoptics.com/knowledge-center/application-notes/imaging/distortion/)和 [Nikon 焦外样片](https://www.nikonusa.com/learn-and-explore/c/tips-and-techniques/bokeh-for-beginners)。
- GPU Gems，[Depth of Field: A Survey of Techniques](https://developer.nvidia.com/gpugems/gpugems/part-iv-image-processing/chapter-23-depth-field-survey-techniques)。GPU Gems 3，[Practical Post-Process Depth of Field](https://developer.nvidia.com/gpugems/gpugems3/part-iv-image-effects/chapter-28-practical-post-process-depth-field)。比较前景遮挡、背景采样和深度不连续处的光晕。单帧颜色与深度无法直接还原原先被前景彻底挡住的背景。
- 项目 · [倾斜焦平面、弥散圈与瞳孔形状](src/main/resources/assets/one_mcoo_in_time/shaders/common/optical.glsl) · [光学参数](src/main/java/dev/mcoo/time/Optics.java) · [镜头测试](src/main/java/dev/mcoo/time/LensBench.java) · [焦点深度测试](tools/smoke/dev/mcoo/time/FocusDepthTest.java)。七工匠「繁花」的花瓣状散景和旋焦以项目档案为准，不能由焦距、光圈和叶片数量唯一确定。

## 相机模型与感光材料

以下资料可用于了解景深、镜头成像和胶片特性。具体模拟范围见下方的项目技术说明。

- R. L. Cook、T. Porter、L. Carpenter（1984），[Distributed Ray Tracing](https://doi.org/10.1145/964965.808590)。
- C. Kolb、D. Mitchell、P. Hanrahan（1995），[A Realistic Camera Model for Computer Graphics](https://doi.org/10.1145/218380.218463)。
- Pharr、Jakob、Humphreys，《Physically Based Rendering》第四版 · [Film and Imaging](https://pbr-book.org/4ed/Cameras_and_Film/Film_and_Imaging)
- 黑白胶片 · [Kodak Professional TRI-X 400](https://www.kodak.com/en/still-film/product/professional/tri-x-400-film/) · [ILFORD DELTA 3200 Professional](https://www.ilfordphoto.com/delta-3200-professional-35mm)

### 彩色负片、反转片与黑白片

下表按项目中的胶卷名称查找原厂资料。数据表中的感光度、冲洗条件、光谱和特性曲线适合了解各胶卷的差异。模组里的通道响应、染料密度、光晕和颗粒使用经验参数。原创卷、历史卷及缺少同型号资料的条目仅列项目档案。

| 片种 | 厂商资料 | 对照重点 |
| --- | --- | --- |
| Kodak 彩色负片 | [PORTRA 400，E-4050](https://business.kodakmoments.com/sites/default/files/files/products/e4050_portra_400.pdf) · [GOLD 200](https://www.kodak.com/en/still-film/product/consumer/gold-200-film/) · [EKTAR 100](https://www.kodak.com/en/still-film/product/professional/ektar-100-film/) | 肤色、饱和度和颗粒描述 |
| Kodak 彩色反转片 | [EKTACHROME E100](https://www.kodak.com/en/still-film/product/professional/ektachrome-e100-film/) | 反转片的色彩与曝光表现 |
| FUJIFILM 彩色负片 | [SUPERIA X-TRA 400 数据表](https://asset.fujifilm.com/www/jp/files/2024-04/e3d01e65a65f6825eeb14c6bbd05e523/datasheet_superiax-tra400_01.pdf) | 同系列 400 感光度乳剂的对照 |
| FUJICHROME 反转片 | [Velvia 50](https://asset.fujifilm.com/www/jp/files/2024-04/7d7888aab11c548b2acd50f0fee9e504/datasheet_velvia50_01.pdf) · [PROVIA 100F](https://asset.fujifilm.com/www/jp/files/2025-09/4fc51a5c0951d8692af25e0792e464de/datasheet_provia100f_01.pdf) · [ASTIA 100F](https://asset.fujifilm.com/www/jp/files/2024-04/5aabd425a442d98c30e91ca1bd12f4b8/datasheet_astia100f_01.pdf) | 比较特性曲线、饱和度、肤色和反差 |
| FUJIFILM 黑白负片 | [NEOPAN 100 ACROS II](https://asset.fujifilm.com/www/jp/files/2024-04/d217f807f3b5a56e8a8c6f74f7e3dede/datasheet_neopan100acros2_135_01.pdf) | 感色性、显影和长曝光条件 |
| ILFORD 黑白负片 | [HP5 PLUS](https://www.ilfordphoto.com/hp5-plus-35mm) · [FP4 PLUS](https://www.ilfordphoto.com/fp4-plus-35mm) · [SFX 200](https://www.ilfordphoto.com/sfx-200-35mm) | 感光度、反差与红光响应范围 |
| CineStill 彩色负片 | [50Daylight](https://cinestillfilm.com/collections/film-and-camera-supplies/products/50daylight-36exp-135-fine-grain-color-film-35mm-roll) · [800Tungsten](https://cinestillfilm.com/collections/film-and-camera-supplies/products/800tungsten-c41-36exp-35mm-high-speed-color-negative-135) | 日光与钨丝灯平衡、点光源周围的光晕 |
| Lomography | [Redscale XR](https://shop.lomography.com/us/lomography-redscale-xr-35-mm-iso-50-200) | 反向曝光与曝光量对整体色调的影响 |

历史资料 · Eastman Kodak，[KODACHROME 64 and 200 Films，E-88](https://125px.com/docs/film/kodak/e88-2009_06.pdf)（2009 年 6 月，125px 存档）。该表同时覆盖两种感光度，查阅 OMT 的 Kodachrome 64 时应选 64 对应的栏位。

### 颗粒、曝光与显影

- Newson、Delon、Galerne（2017），[A Stochastic Film Grain Model for Resolution-Independent Rendering](https://doi.org/10.1111/cgf.13159)。Newson 等（2017），[Realistic Film Grain Rendering](https://doi.org/10.5201/ipol.2017.192) · [IPOL 原文与演示](https://www.ipol.im/pub/art/2017/192/)。这组文献讨论颗粒与输出分辨率的关系。OMT 使用随画幅和输出尺寸变化的密度扰动，颗粒间距不等于真实银盐晶体的直径。
- 迫冲与拉冲在显影阶段改变反差和密度响应。检查时固定同一份潜影，分别比较暗部和亮部。红外风格依赖可用的游戏材质信息，植被亮度与红色映射只能作为视觉模拟。
- 项目 · [胶卷参数与长曝光补偿](src/main/java/dev/mcoo/time/Stock.java) · [密度曲线](src/main/java/dev/mcoo/time/FilmCurve.java) · [感光层与成像参数](src/main/java/dev/mcoo/time/FilmResponse.java) · [冲洗方式](src/main/java/dev/mcoo/time/FilmProcess.java) · [胶片着色](src/main/resources/assets/one_mcoo_in_time/shaders/sensor/film.glsl) · [胶卷回归](src/regression/java/dev/mcoo/time/FilmRegression.java) · [GPU 成像检查](src/regression/java/dev/mcoo/time/FilmGpuRegression.java) · [颗粒测试](tools/smoke/dev/mcoo/time/GrainTest.java)

## 相机与闪光灯操作手册

- Sony α7C II · [菜单](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/0201B_using_menu.html) · [间隔拍摄](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/0407P_interval_shoot_setting.html) · [缩时摄影](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/221h_timelapse_movie_settings.html) · [BULB 定时器](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/211h_bulb_timer.html)
- Nikon Z 8 · [i 按钮与 i 图标](https://onlinemanual.nikonimglib.com/z8/zh-cn/the_i_button_i_icon_17.html)
- ARRI · [ALEXA 35 User Manual，SUP 6.2.0](https://arri.com/resource/blob/410964/8c471b4b4f621ff613980da56873e859/alexa-35-sup-6-2-0-user-manual-en-data.pdf)
- DJI · [Osmo Pocket 3 User Manual，v1.0](https://dl.djicdn.com/downloads/DJI_Osmo_Pocket_3/UM/20250826/DJI_Osmo_Pocket_3_User_Manual_v1.0_en.pdf)
- Nikon · [Speedlight SB-700 使用说明书](https://download.nikonimglib.com/archive2/iohEQ00iwUb8018JR1u7211uo858/SB-700_HK%28Sc%2904.pdf)，H-24 页列出不同变焦灯头位置下的闪光指数。

### 测光、滤镜与快门

- [Nikon 的 ISO 感光度说明](https://www.nikonusa.com/learn-and-explore/c/tips-and-techniques/understanding-iso-sensitivity) · RP Photonics 的[中性密度滤镜](https://www.rp-photonics.com/neutral_density_filters.html)与[光学滤镜](https://www.rp-photonics.com/optical_filters.html)。提高感光度、延长曝光和减小减光镜档数都可能让画面变亮，但它们对噪声、运动拖影和入射光量的影响不同。
- 项目以 F4、1/250 秒、ISO 100 为相对曝光基准。检查测光时先锁定光影包的自动曝光，拍摄同一块灰卡，再逐档调整光圈、快门或 ISO。详见 [相对曝光](src/main/java/dev/mcoo/time/Exposure.java) · [反射式测光读数](src/main/java/dev/mcoo/time/HandMeter.java) · [灰卡](src/main/java/dev/mcoo/time/GrayCard.java) · [灯头变焦与闪光指数](src/main/java/dev/mcoo/time/FlashUnit.java) · [闪光测试](tools/smoke/dev/mcoo/time/FlashTest.java)。
- 快门内的运动采样可对照 GPU Gems 3，[Motion Blur as a Post-Processing Effect](https://developer.nvidia.com/gpugems/gpugems3/part-iv-image-effects/chapter-27-motion-blur-post-processing-effect)。项目用相机位姿和深度重投影往前推算样本，物体独立运动和新露出的背景需要分开检查。见 [MotionSample](src/main/java/dev/mcoo/time/MotionSample.java) 与 [TimedDrive](src/main/java/dev/mcoo/time/TimedDrive.java)。

## RAW、去马赛克与线性图像

项目实现了 RGGB Bayer RAW、Linear DNG 和线性浮点 EXR。虚拟传感器的采样、噪声和颜色响应是仿真设定，未针对真实机身做光谱标定。

- 补充格式规范 · [Adobe DNG Specification 1.7.1.0](https://helpx.adobe.com/content/dam/help/en/photoshop/pdf/DNG_Spec_1_7_1_0.pdf) · [Adobe Digital Negative 资源页，含 TIFF 6.0 规范入口](https://helpx.adobe.com/camera-raw/digital-negative.html)
- 机内显影采用 Malvar、He、Cutler 的 5×5 去马赛克算法 · [High-Quality Linear Interpolation for Demosaicing of Bayer-Patterned Color Images（2004）](https://www.microsoft.com/en-us/research/publication/high-quality-linear-interpolation-for-demosaicing-of-bayer-patterned-color-images/) · [DOI 10.1109/ICASSP.2004.1326587](https://doi.org/10.1109/ICASSP.2004.1326587)
- 检查原片结构与第三方解码 · [LibRaw](https://www.libraw.org/) · [rawpy](https://letmaik.github.io/rawpy/) · [tifffile](https://github.com/cgohlke/tifffile)
- 线性浮点文件规范 · [OpenEXR 技术介绍](https://openexr.com/en/latest/TechnicalIntroduction.html) · [OpenEXR 文件结构](https://openexr.com/en/latest/OpenEXRFileLayout.html)
- 延伸阅读 · Pascal Getreuer（2011），[Malvar-He-Cutler Linear Image Demosaicking](https://doi.org/10.5201/ipol.2011.g_mhcd) · Foi 等（2008），[Practical Poissonian-Gaussian Noise Modeling and Fitting for Single-Image Raw-Data](https://doi.org/10.1109/TIP.2008.2001399)

### 传感器响应、噪声与校验

- Bryce E. Bayer，[Color Imaging Array](https://patents.google.com/patent/US3971065A/en)，美国专利 US3971065A（1976）。Gunturk 等（2005），[Demosaicking: Color Filter Array Interpolation](https://doi.org/10.1109/MSP.2005.1407714)。Getreuer 的[算法说明和交互示例](https://www.ipol.im/pub/art/2011/g_mhcd/)可用于观察高频细节和颜色边界。
- EMVA 1288 Release 4.0 · [Linear](https://www.emva.org/wp-content/uploads/EMVA1288Linear_4.0Release.pdf) · [General](https://www.emva.org/wp-content/uploads/EMVA1288General_4.0Release.pdf)。对照线性响应、饱和容量、读出噪声和信噪比的定义。另见 RP Photonics 的[图像传感器](https://www.rp-photonics.com/image_sensors.html)与[散粒噪声](https://www.rp-photonics.com/shot_noise.html)。
- 实测方法对照 · [Photons to Photos 的动态范围曲线](https://www.photonstophotos.net/Charts/PDR.htm) · Imatest 的[噪声分析](https://www.imatest.com/docs/noise/)、[阶梯灰卡](https://www.imatest.com/docs/stepchart/)、[色卡](https://www.imatest.com/docs/colorcheck/)、[斜边空间频率响应](https://www.imatest.com/docs/sfr_instructions/)和[杂散光](https://www.imatest.com/docs/veilingglare/)。测量显示端截图会混入色调映射，线性响应应在采集端另行检查。
- 项目 · [拟合中性增益与保留验证色块](src/main/java/dev/mcoo/time/InputCalibration.java) · [传感器测试](src/main/java/dev/mcoo/time/SensorBench.java) · [原片白平衡](src/main/java/dev/mcoo/time/RawBalance.java) · [Bayer 回归](src/regression/java/dev/mcoo/time/BayerRegression.java) · [光度与编码回归](src/regression/java/dev/mcoo/time/PhotometryRegression.java)。DNG 的每个样本用 16 位容器存储 14 位量化结果，黑电平为 512，白电平为 16383。

### 原片容器与元数据

- [TIFF Revision 6.0](https://www.itu.int/itudoc/itu-t/com16/tiff-fx/docs/tiff6.pdf)，Adobe（1992），ITU 存档。对照[ExifTool 的 EXIF 与 DNG 标签索引](https://exiftool.org/TagNames/EXIF.html)和[美国国会图书馆的 DNG 1.6 格式记录](https://www.loc.gov/preservation/digital/formats/fdd/fdd000628.shtml)，查找 SubIFD、CFA 排列、黑白电平、AsShotNeutral 和 ColorMatrix1。具体标签含义以对应版本 DNG 规范为准。
- OpenEXR · [Scene-Linear Image Representation](https://www.openexr.com/en/latest/SceneLinear.html) · [Standard Attributes](https://openexr.com/en/latest/StandardAttributes.html) · [Reading and Writing Image Files](https://openexr.com/en/latest/ReadingAndWritingImageFiles.html)。查看线性图像时要同时核对通道类型、色度信息与查看器的显示变换。
- [RFC 2083，PNG 1.0](https://www.rfc-editor.org/rfc/rfc2083) · [ITU-T T.81，JPEG](https://www.itu.int/rec/T-REC-T.81/en)。用于对照相机直出照片的文件编码。[照片写入](src/main/java/dev/mcoo/time/PhotoWriter.java)和 [Log TIFF 写入](src/main/java/dev/mcoo/time/LogTiff.java)使用不同的输出路径。

## Log 曲线与色域

[OMT 的 35 组编码配置](docs/log-profiles.md)列出了各组合的传递函数、工作色域和 18% 中灰值。多组配置可共用同一条曲线。以下厂商文献可直接查阅，或通过 Colour 源码的公式与书目追溯。

- [Colour 0.4.7 色彩模型](https://colour.readthedocs.io/en/v0.4.7/colour.models.html) · [S-Log3 分段编码](https://colour.readthedocs.io/en/v0.4.7/generated/colour.models.log_encoding_SLog3.html)
- Sony · 《S-Log2 Technical Paper》和《Technical Summary for S-Gamut3.Cine/S-Log3 and S-Gamut3/S-Log3》 · [S-Log、S-Log2、S-Log3 公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/sony.py)
- ARRI · 《ALEXA – Log C Curve – Usage in VFX》和《ARRI LogC4 Logarithmic Color Space Specification》 · [LogC3、LogC4 公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/arri.py)
- Canon · 《Canon-Log Transfer Characteristic》和《EOS C300 Mark II Input Transform》 · [Canon Log 1–3 公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/canon.py)
- Panasonic · 《VARICAM V-Log/V-Gamut》 · [V-Log 公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/panasonic_v_log.py)
- Nikon · [N-Log Specification 1.0.0](https://download.nikonimglib.com/archive3/hDCmK00m9JDI03RPruD74xpoU905/N-Log_Specification_%28En%2901.pdf) · [公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/nikon_n_log.py)
- Fujifilm · [F-Log Data Sheet 1.1](https://dl.fujifilm-x.com/support/lut/F-Log_DataSheet_E_Ver.1.1.pdf) · [F-Log2 Data Sheet 1.0](https://dl.fujifilm-x.com/support/lut/F-Log2_DataSheet_E_Ver.1.0.pdf) · [公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/fujifilm_f_log.py)
- DJI · [D-Log and D-Gamut White Paper](https://dl.djicdn.com/downloads/zenmuse+x7/20171010/D-Log_D-Gamut_Whitepaper.pdf) · [公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/dji_d_log.py)
- Apple · [Apple Log Profile White Paper（需登录）](https://developer.apple.com/download/all/?q=Apple%20log%20profile) · [公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/apple_log_profile.py)
- RED · [REDWideGamutRGB and Log3G10 White Paper](https://www.red.com/download/white-paper-on-redwidegamutrgb-and-log3g10) · [Log3G10、Log3G12、REDLog、REDLogFilm 公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/red.py)
- Blackmagic Design · 《Blackmagic Generation 5 Color Science》 · [公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/blackmagic_design.py)
- Leica · 《L-Log Reference Manual》 · [公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/leica_l_log.py)
- Academy · [ACEScc](https://docs.acescentral.com/encodings/acescc/) · [ACESproxy](https://docs.acescentral.com/encodings/acesproxy/) · [ACEScct 官方说明](https://docs.acescentral.com/encodings/acescct/) · [ACEScc、ACEScct、ACESproxy 公式与出处](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/aces.py)
- 其他曲线的参考实现 · [GoPro Protune](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/gopro.py) · [Cineon](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/cineon.py) · [ERIMM RGB](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/rimm_romm_rgb.py) · [FiLMiC Pro 6](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/filmic_pro.py) · [Log2](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/log.py) · [Xiaomi Mi-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/xiaomi_mi_log.py) · [PLog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/pivoted_log.py) · [Panalog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/panalog.py) · [FilmLight T-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/filmlight_t_log.py) · [ViperLog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/viper_log.py)

### 厂商原文和曲线对照

- [Canon-Log Transfer Characteristic](https://downloads.canon.com/CDLC/Canon-Log_Transfer_Characteristic_6-20-2012.pdf)，Canon USA，2012。[V-Log / V-Gamut Reference Manual](https://pro-av.panasonic.net/en/cinema_camera_varicam_eva/support/pdf/VARICAM_V-Log_V-Gamut.pdf)，Panasonic，2014。前一份说明初代 Canon Log，后续曲线需另查对应版本。
- Antler Post 的曲线与色域说明 · [Sony S-Log3](https://antlerpost.com/colour-spaces/SLog3.html) · [ARRI LogC3](https://antlerpost.com/colour-spaces/LogC3.html) · [ARRI LogC4](https://antlerpost.com/colour-spaces/LogC4.html) · [Blackmagic Film Gen 5](https://antlerpost.com/colour-spaces/BlackmagicFilm.html) · [Apple Log](https://antlerpost.com/colour-spaces/AppleLog.html) · [Cineon](https://antlerpost.com/colour-spaces/Cineon.html)。这些是独立技术说明，便于对照公式、图表与码值。
- 同系列 · [F-Log](https://antlerpost.com/colour-spaces/FLog.html) · [F-Log2](https://antlerpost.com/colour-spaces/FLog2.html) · [D-Log](https://antlerpost.com/colour-spaces/DLog.html) · [Log3G10](https://antlerpost.com/colour-spaces/Log3G10.html) · [ACEScct](https://antlerpost.com/colour-spaces/ACEScct.html)。核对时把传递函数和色域成对记录。即使曲线名称相同，原色坐标不同也会影响颜色还原。
- 项目中 S-Log3 的 18% 中灰为 10 位码值 420。对于按视频电平展开的 RGB，检查值为 (420 − 64) / 876。直接按 0–1023 归一化得到另一组数值。切换文件类型时应先确认解码器是否已经展开电平。

### 色度、白点与显示变换

- CIE 数据集 · [1931 2° 标准观察者配色函数](https://cie.co.at/datatable/cie-1931-colour-matching-functions-2-degree-observer) · [D65 标准照明体](https://cie.co.at/datatable/cie-standard-illuminant-d65)。RP Photonics，[Color Spaces](https://www.rp-photonics.com/color_spaces.html)。用于对照标准观察者、白点、三刺激值与 RGB 数值之间的关系。
- ICC · [sRGB 编码特性](https://www.color.org/chardata/rgb/srgb.xalter) · [DCI-P3 编码特性](https://www.color.org/chardata/rgb/DCIP3.xalter) · [ICC 配置文件规范](https://www.color.org/icc_specs2.xalter)。比较色域时还要记录白点和显示条件，尤其要区分影院用 P3 与 D65 白点的工作空间。
- Academy · [ACES2065-1](https://docs.acescentral.com/encodings/aces2065-1/) · [ACEScg](https://docs.acescentral.com/encodings/acescg/) · [Output Transforms](https://docs.acescentral.com/system-components/output-transforms/)。对照交换编码、渲染工作空间和最终显示变换。
- Luo、Cui、Rigg（2001），[The Development of the CIE 2000 Colour-Difference Formula: CIEDE2000](https://doi.org/10.1002/col.1049)。色差比较应先固定白点、观察条件与输入色彩空间。另见[CIE 色度学出版记录](https://cie.co.at/publications/colorimetry-4th-edition)。
- 对照 · Debevec、Malik（1997），[Recovering High Dynamic Range Radiance Maps from Photographs](https://doi.org/10.1145/258734.258884) · [作者项目与样例](https://www.pauldebevec.com/Research/HDR/)。该方法通过多次曝光估计响应曲线。OMT 的线性输入取自兼容渲染管线，具体条件见 [光照接口](src/main/java/dev/mcoo/time/ClairBridgeV2.java)、[输入描述](src/main/java/dev/mcoo/time/InputProfile.java) 和 [帧输入](src/main/java/dev/mcoo/time/FrameInput.java)。

## LUT、视频编码与色差

OMT 生成自己的监看 LUT。Log MOV 使用视频电平展开后的 RGB，Log TIFF 按码值除以 1023 归一化。输入方式不同，监看时需要匹配相应的表。

- Adobe《Cube LUT Specification》（2013） · [IRIDAS Cube 实现与参考书目](https://github.com/colour-science/colour/blob/v0.4.7/colour/io/luts/iridas_cube.py) · [Colour 读取示例](https://colour.readthedocs.io/en/v0.4.7/generated/colour.io.read_LUT_IridasCube.html)
- 视频信号与编码 · [ITU-R BT.709](https://www.itu.int/rec/R-REC-BT.709/en) · [Apple ProRes White Paper](https://www.apple.com/final-cut-pro/docs/Apple_ProRes_White_Paper.pdf) · [FFmpeg ProRes 编码器](https://ffmpeg.org/ffmpeg-codecs.html#ProRes)
- 色差测量 · [Sharma、Wu、Dalal 的 CIEDE2000 实现说明与测试数据](https://www.hajim.rochester.edu/ece/sites/gsharma/ciede2000/)
- 高清、超高清与参考显示标准 · [ITU-R BT.709-6](https://www.itu.int/rec/R-REC-BT.709-6-201506-I/en) · [ITU-R BT.2020-2](https://www.itu.int/rec/R-REC-BT.2020-2-201510-I/en) · [ITU-R BT.1886](https://www.itu.int/rec/R-REC-BT.1886/en)
- 色度学与色差公式 · [CIE 015:2018，Colorimetry, 4th Edition](https://doi.org/10.25039/TR.015.2018) · [Sharma、Wu、Dalal，The CIEDE2000 Color-Difference Formula](https://doi.org/10.1002/col.20070)

### 监看 LUT 与视频电平

- GPU Gems 2，[Using Lookup Tables to Accelerate Color Transformations](https://developer.nvidia.com/gpugems/gpugems2/part-iii-high-quality-rendering/chapter-24-using-lookup-tables-accelerate-color)。OpenColorIO · [烘焙 LUT](https://opencolorio.readthedocs.io/en/latest/tutorials/baking_luts.html) · [颜色变换类型](https://opencolorio.readthedocs.io/en/latest/api/transforms.html)。比较表格采样、插值和输入范围，尤其注意高光超出 LUT 定义域时的处理。
- [ITU-R BT.2100](https://www.itu.int/rec/R-REC-BT.2100/en)与[ITU-R BT.2408](https://www.itu.int/rec/R-REC-BT.2408/en)供 HDR 电视信号及制作流程对照。相机的 Log 编码、场景线性 EXR 和用于 HDR 电视显示的 PQ 或 HLG 分属不同环节。
- FFmpeg · [滤镜手册](https://ffmpeg.org/ffmpeg-filters.html) · [像素格式转换与缩放](https://ffmpeg.org/ffmpeg-scaler.html) · [封装与解封装](https://ffmpeg.org/ffmpeg-formats.html) · [ffprobe 流信息](https://ffmpeg.org/ffprobe.html)。检查导出时分别读取像素格式、色彩范围、原色、传递函数、矩阵和帧时间戳。容器结构可查[美国国会图书馆的 QuickTime 格式记录](https://www.loc.gov/preservation/digital/formats/fdd/fdd000052.shtml)。
- 项目 · [视频监看采样](src/main/java/dev/mcoo/time/VideoScopes.java) · [回放预览辅助](src/main/java/dev/mcoo/time/ReplayMonitor.java) · [Log 编码前处理](src/main/java/dev/mcoo/time/VideoLogPass.java) · [录制与帧号](src/main/java/dev/mcoo/time/LogRecorder.java) · [ProRes 帧序与封装](src/main/java/dev/mcoo/time/ProResTrack.java) · [媒体回归](src/regression/java/dev/mcoo/time/MediaRegression.java)。检查波形时要分清采样点位于显示变换之前还是之后。

## 高分辨率拍照、回放与星轨

- PBRT 4e · [图像重建](https://pbr-book.org/4ed/Sampling_and_Reconstruction/Image_Reconstruction) · [分层采样](https://pbr-book.org/4ed/Sampling_and_Reconstruction/Stratified_Sampler)。GPU Gems 2，[High-Quality Antialiased Rasterization](https://developer.nvidia.com/gpugems/gpugems2/part-iii-high-quality-rendering/chapter-21-high-quality-antialiased-rasterization)。比较整幅成像和分块成像时，重点检查块边界的取样范围、滤镜半径和坐标连续性。
- Khronos · [glReadPixels](https://registry.khronos.org/OpenGL-Refpages/gl4/html/glReadPixels.xhtml) · [glFenceSync](https://registry.khronos.org/OpenGL-Refpages/gl4/html/glFenceSync.xhtml) · [glMapBufferRange](https://registry.khronos.org/OpenGL-Refpages/gl4/html/glMapBufferRange.xhtml)。前者定义从帧缓冲读回的数据，后两者用于协调 GPU 完成时机与 CPU 读取。见 [分块输出](src/main/java/dev/mcoo/time/TileFrame.java)、[录像回读队列](src/main/java/dev/mcoo/time/render/VideoReadback.java)和 [8K 分块与回放截图修复](docs/release-1.4.12.md)。
- 回放相机 · [投影与画幅](src/main/java/dev/mcoo/time/ReplayProjection.java) · [曝光和快门角度](src/main/java/dev/mcoo/time/ReplayExposure.java) · [焦点插值](src/main/java/dev/mcoo/time/ReplayFocus.java) · [投影验证](src/regression/java/dev/mcoo/time/ReplayProjectionRegression.java) · [焦点验证](src/regression/java/dev/mcoo/time/ReplayFocusRegression.java)。外部环境见 [Flashback 0.43.6 for Minecraft 26.2](https://modrinth.com/mod/flashback/version/Um7qd3Na)。
- 星空 · [NASA 对北极星和天球旋转的说明](https://science.nasa.gov/solar-system/skywatching/what-is-the-north-star-and-how-do-you-find-it/)用于直观理解天极。游戏的星轨按选定的世界旋转轴生成，改变构图不应拖动世界轴。见 [旋转轴与时间](src/main/java/dev/mcoo/time/ReplayStarTrails.java) · [光影星点方向](src/main/java/dev/mcoo/time/DirectionalStars.java) · [星轨回归](src/regression/java/dev/mcoo/time/StarTrailRegression.java)。

### 监控与交付记录

- 变更机位时可查 [双客户端驾驶实拍](docs/drive14.md)和 [录像、监控台与共享相册](docs/media110.md)。相关记录分别注明了当时的环境和版本。
- 交付前可用 [回放导出记录](src/main/java/dev/mcoo/time/ReplayMetadata.java) 和 [元数据校验脚本](tools/check_replay_metadata.py) 核对输出参数，另见 [相机参数回归](src/regression/java/dev/mcoo/time/CameraRegression.java)、[载具机位回归](src/regression/java/dev/mcoo/time/MountRegression.java)、[相片私发回归](src/regression/java/dev/mcoo/time/GalleryDirectRegression.java)。

## 项目技术说明与验证代码

实现细节、适用前提和测试方法见下列项目文件。数字色块测试用于检查取样路径，镜头、胶片和光照的模拟范围见对应文档。

- [Bayer RAW 与显影](docs/bayer-raw.md) · [光影输入标定与动态范围](docs/calibration.md) · [曝光、编码和验收](docs/photometry.md)
- [胶片与镜头核查](docs/film-and-lens-audit.md) · [暗房与显影](docs/darkroom-1.4.md) · [光学实验室](docs/optics-lab.md)
- 传感器和文件写入 · [BayerSensor](src/main/java/dev/mcoo/time/BayerSensor.java) · [BayerImage](src/main/java/dev/mcoo/time/BayerImage.java) · [Dng](src/main/java/dev/mcoo/time/Dng.java) · [Exr](src/main/java/dev/mcoo/time/Exr.java)
- RAW 文件验证 · [check_bayer](tools/check_bayer.py) · [check_linear_raw](tools/check_linear_raw.py)
- 相机曲线和 LUT · [camera_curves](tools/camera_curves.py) · [SLog3](src/main/java/dev/mcoo/time/SLog3.java) · [CameraCurve](src/main/java/dev/mcoo/time/CameraCurve.java) · [CubeLut](src/main/java/dev/mcoo/time/CubeLut.java)
- 编码和色彩验证 · [check_log_chart](tools/check_log_chart.py) · [slog3_to_exr](tools/slog3_to_exr.py) · [check_calibration](tools/check_calibration.py)
- 实拍与校验 · [镜头与输入验收](docs/lens-acceptance.md) · [Iris 光影兼容性](docs/iris-compatibility.md) · [拍摄与后期检查单](docs/filming-notes.md)
- Flashback · [镜头轨道与导出](docs/flashback.md) · [逐帧控制](docs/replay-1.4.2.md) · [回放监看](docs/release-1.4.10.md)

### 地图印相与有限色板

把连续色照片印到 Minecraft 地图上时，色板和画幅都会变化。[地图调色板](src/main/java/dev/mcoo/time/MapPalette.java)把量化误差按 7/16、3/16、5/16、1/16 分给相邻像素，并在相纸边框处停止扩散。对照 Tanner Helland 的[误差扩散算法图解](https://tannerhelland.com/2012/12/28/dithering-eleven-algorithms-source-code.html)中的 Floyd–Steinberg 一节。相片展示与服务器地图写入分别见 [WallPrint](src/main/java/dev/mcoo/time/WallPrint.java) 与 [MapPrinter](src/main/java/dev/mcoo/time/share/MapPrinter.java)。

## 相机录音来源

相机操作音由以下 Freesound 录音剪辑而成。原始录音以 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) 提供，截取时段与处理方法见[录音清单](src/main/resources/RECORDINGS.txt)。

- wolfmagpie · [Handycam 摄像机开关机](https://freesound.org/people/wolfmagpie/sounds/759087/)
- jeiteerei · [Sony α7 IV 机械快门](https://freesound.org/people/jeiteerei/sounds/790442/)
- keverlyhills · Pentax Spotmatic SP 的[反光镜](https://freesound.org/people/keverlyhills/sounds/585473/)、[快门](https://freesound.org/people/keverlyhills/sounds/585476/)与[过片声](https://freesound.org/people/keverlyhills/sounds/585475/)
- animationIsaac · [Contax 1935 旁轴相机快门帘](https://freesound.org/people/animationIsaac/sounds/234118/)
- akonze · [Canon EOS 550D 对焦确认音](https://freesound.org/people/akonze/sounds/157812/)
- Fission9 · [Canon T50 过片马达](https://freesound.org/people/Fission9/sounds/693867/)
- larspriebe · [Polaroid 650 Land Camera 出片声](https://freesound.org/people/larspriebe/sounds/444682/)

容器与编码可查 [RFC 3533，Ogg](https://www.rfc-editor.org/rfc/rfc3533) 和 [Xiph.Org，Vorbis I Specification](https://www.xiph.org/vorbis/doc/Vorbis_I_spec.html)。录音来源、授权和剪辑时段以本节所列原始记录为准。[声音测试](tools/smoke/dev/mcoo/time/SoundTest.java)用于核对实际触发的录音事件。
