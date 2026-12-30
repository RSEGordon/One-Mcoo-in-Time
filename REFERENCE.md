# One Mcoo in Time · 摄影与成像参考文献

这里整理了镜头模拟、原片处理、Log 编码和色彩管理的参考资料。厂商手册和实拍样片用于对照器材特性，项目文档和验证代码说明模组实际采用的算法与适用范围。

## 镜头规格与实拍样片

规格表用于设定焦距、光圈和最近对焦距离。实拍样片用于对照旋焦、焦外、呼吸效应和变形镜头拉丝。

- Helios 44-2 · [JAPB 规格](https://japb.net/gear/gear-review-index/ds_helios-44-2/) · [John Mak 旋焦样片](https://johnmakphotography.com/helios-44-2-bokeh-sample-images/) · [Martin 在 phillipreeve.net 的 Helios 44 同族镜头评测](https://phillipreeve.net/blog/review-helios-44/)
- Leica Summilux-M · [28 mm](https://leica-camera.com/en-GB/photography/lenses/m/summilux-m-28mm-f1-4-asph-black/technical-specification) · [35 mm](https://leica-camera.com/en-GB/photography/lenses/m/summilux-m-35mm-f1-4-asph-black/technical-specification) · [50 mm](https://leica-camera.com/en-US/photography/lenses/m/leica-summilux-m-50-f14-asph-black/technical-specification)
- Leica Noctilux-M · [35 mm F1.2](https://leica-camera.com/en-int/photography/lenses/m/noctilux-m-35mm-f1-2-asph-black/technical-specification) · [50 mm F0.95](https://leica-camera.com/en-int/photography/lenses/m/noctilux-m-50mm-f0-95-asph-black/technical-specification) · [75 mm F1.25](https://leica-camera.com/en-int/photography/lenses/m/noctilux-m-75-f1-25-asph/technical-specification)
- Sony · [CineAlta SCL-PK6 手册 PDF](https://pro.sony/s3/cms-static-content/uploadfile/91/1237494512691.pdf) · [Tom Keller 的 CineAlta 实拍对比](https://tomkeller.net/en/post/sony-cinealta-prime-test/) · [FE 50 mm F1.8 规格](https://www.sony.com/electronics/support/lenses-e-mount-lenses/sel50f18f/specifications)
- [True Lens Services 的 Zeiss Contax AE/MM 改装规格](https://truelens.co.uk/zeiss-contax)
- SIRUI Saturn 与 Venus · [规格表](https://store.sirui.com/pages/lens-spec-table) · [Venus 系列](https://store.sirui.com/products/sirui-venus-anamorphic-lens-kit) · [Venus 50 mm T2.9 官方样片](https://store.sirui.com/products/50mm-t2-9-1-6x-full-frame-anamorphic-lens) · [Daniel Grindrod 实拍](https://danielgrindrod.com/blog/sirui-50mm-review)
- [OMT 镜头档案](docs/lenses.md) · [OMT 样片与光学效果对照](docs/beta9-technical.md)

## 相机模型与感光材料

以下资料可用于了解景深、镜头成像和胶片特性。具体模拟范围见下方的项目技术说明。

- R. L. Cook、T. Porter、L. Carpenter（1984），[Distributed Ray Tracing](https://doi.org/10.1145/964965.808590)。
- C. Kolb、D. Mitchell、P. Hanrahan（1995），[A Realistic Camera Model for Computer Graphics](https://doi.org/10.1145/218380.218463)。
- Pharr、Jakob、Humphreys，《Physically Based Rendering》第四版 · [Film and Imaging](https://pbr-book.org/4ed/Cameras_and_Film/Film_and_Imaging)
- 黑白胶片 · [Kodak Professional TRI-X 400](https://www.kodak.com/en/still-film/product/professional/tri-x-400-film/) · [ILFORD DELTA 3200 Professional](https://www.ilfordphoto.com/delta-3200-professional-35mm)

## 相机与闪光灯操作手册

- Sony α7C II · [菜单](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/0201B_using_menu.html) · [间隔拍摄](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/0407P_interval_shoot_setting.html) · [缩时摄影](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/221h_timelapse_movie_settings.html) · [BULB 定时器](https://helpguide.sony.net/ilc/2360/v1/zh-cn/contents/211h_bulb_timer.html)
- Nikon Z 8 · [i 按钮与 i 图标](https://onlinemanual.nikonimglib.com/z8/zh-cn/the_i_button_i_icon_17.html)
- ARRI · [ALEXA 35 User Manual，SUP 6.2.0](https://arri.com/resource/blob/410964/8c471b4b4f621ff613980da56873e859/alexa-35-sup-6-2-0-user-manual-en-data.pdf)
- DJI · [Osmo Pocket 3 User Manual，v1.0](https://dl.djicdn.com/downloads/DJI_Osmo_Pocket_3/UM/20250826/DJI_Osmo_Pocket_3_User_Manual_v1.0_en.pdf)
- Nikon · [Speedlight SB-700 使用说明书](https://download.nikonimglib.com/archive2/iohEQ00iwUb8018JR1u7211uo858/SB-700_HK%28Sc%2904.pdf)，H-24 页列出不同变焦灯头位置下的闪光指数。

## RAW、去马赛克与线性图像

项目实现了 RGGB Bayer RAW、Linear DNG 和线性浮点 EXR。虚拟传感器的采样、噪声和颜色响应是仿真设定，未针对真实机身做光谱标定。

- 补充格式规范 · [Adobe DNG Specification 1.7.1.0](https://helpx.adobe.com/content/dam/help/en/photoshop/pdf/DNG_Spec_1_7_1_0.pdf) · [Adobe Digital Negative 资源页，含 TIFF 6.0 规范入口](https://helpx.adobe.com/camera-raw/digital-negative.html)
- 机内显影采用 Malvar、He、Cutler 的 5×5 去马赛克算法 · [High-Quality Linear Interpolation for Demosaicing of Bayer-Patterned Color Images（2004）](https://www.microsoft.com/en-us/research/publication/high-quality-linear-interpolation-for-demosaicing-of-bayer-patterned-color-images/) · [DOI 10.1109/ICASSP.2004.1326587](https://doi.org/10.1109/ICASSP.2004.1326587)
- 检查原片结构与第三方解码 · [LibRaw](https://www.libraw.org/) · [rawpy](https://letmaik.github.io/rawpy/) · [tifffile](https://github.com/cgohlke/tifffile)
- 线性浮点文件规范 · [OpenEXR 技术介绍](https://openexr.com/en/latest/TechnicalIntroduction.html) · [OpenEXR 文件结构](https://openexr.com/en/latest/OpenEXRFileLayout.html)
- 延伸阅读 · Pascal Getreuer（2011），[Malvar-He-Cutler Linear Image Demosaicking](https://doi.org/10.5201/ipol.2011.g_mhcd) · Foi 等（2008），[Practical Poissonian-Gaussian Noise Modeling and Fitting for Single-Image Raw-Data](https://doi.org/10.1109/TIP.2008.2001399)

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

## LUT、视频编码与色差

OMT 生成自己的监看 LUT。Log MOV 使用视频电平展开后的 RGB，Log TIFF 按码值除以 1023 归一化。输入方式不同，监看时需要匹配相应的表。

- Adobe《Cube LUT Specification》（2013） · [IRIDAS Cube 实现与参考书目](https://github.com/colour-science/colour/blob/v0.4.7/colour/io/luts/iridas_cube.py) · [Colour 读取示例](https://colour.readthedocs.io/en/v0.4.7/generated/colour.io.read_LUT_IridasCube.html)
- 视频信号与编码 · [ITU-R BT.709](https://www.itu.int/rec/R-REC-BT.709/en) · [Apple ProRes White Paper](https://www.apple.com/final-cut-pro/docs/Apple_ProRes_White_Paper.pdf) · [FFmpeg ProRes 编码器](https://ffmpeg.org/ffmpeg-codecs.html#ProRes)
- 色差测量 · [Sharma、Wu、Dalal 的 CIEDE2000 实现说明与测试数据](https://www.hajim.rochester.edu/ece/sites/gsharma/ciede2000/)
- 高清、超高清与参考显示标准 · [ITU-R BT.709-6](https://www.itu.int/rec/R-REC-BT.709-6-201506-I/en) · [ITU-R BT.2020-2](https://www.itu.int/rec/R-REC-BT.2020-2-201510-I/en) · [ITU-R BT.1886](https://www.itu.int/rec/R-REC-BT.1886/en)
- 色度学与色差公式 · [CIE 015:2018，Colorimetry, 4th Edition](https://doi.org/10.25039/TR.015.2018) · [Sharma、Wu、Dalal，The CIEDE2000 Color-Difference Formula](https://doi.org/10.1002/col.20070)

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

## 相机录音来源

相机操作音由以下 Freesound 录音剪辑而成。原始录音以 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) 提供，截取时段与处理方法见[录音清单](src/main/resources/RECORDINGS.txt)。

- wolfmagpie · [Handycam 摄像机开关机](https://freesound.org/people/wolfmagpie/sounds/759087/)
- jeiteerei · [Sony α7 IV 机械快门](https://freesound.org/people/jeiteerei/sounds/790442/)
- keverlyhills · Pentax Spotmatic SP 的[反光镜](https://freesound.org/people/keverlyhills/sounds/585473/)、[快门](https://freesound.org/people/keverlyhills/sounds/585476/)与[过片声](https://freesound.org/people/keverlyhills/sounds/585475/)
- animationIsaac · [Contax 1935 旁轴相机快门帘](https://freesound.org/people/animationIsaac/sounds/234118/)
- akonze · [Canon EOS 550D 对焦确认音](https://freesound.org/people/akonze/sounds/157812/)
- Fission9 · [Canon T50 过片马达](https://freesound.org/people/Fission9/sounds/693867/)
- larspriebe · [Polaroid 650 Land Camera 出片声](https://freesound.org/people/larspriebe/sounds/444682/)
