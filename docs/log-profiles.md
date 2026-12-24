# Log 编码资料与校验点

下表由 `tools/camera_curves.py` 生成，链接指向 Colour 0.4.7 对应的公开参考实现与其中的文献来源。灰值为以视频黑白电平归一化的 18% 中灰，10 位中性亮度码为 64 + 876 × 灰值。详见[编码和验收](photometry.md)。

| 文件标识 | 传递函数 | 工作色域 | 18% 灰 |
| --- | --- | --- | ---: |
| SLog3_SGamut3Cine | [S-Log3](../src/main/java/dev/mcoo/time/SLog3.java) | S-Gamut3.Cine | 0.406393 |
| SLog2 | [S-Log2](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/sony.py) | S-Gamut | 0.323449 |
| SLog | [S-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/sony.py) | S-Gamut | 0.376513 |
| LogC3 | [ARRI LogC3](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/arri.py) | ARRI Wide Gamut 3 | 0.391007 |
| LogC4 | [ARRI LogC4](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/arri.py) | ARRI Wide Gamut 4 | 0.278396 |
| CLog | [Canon Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/canon.py) | Cinema Gamut | 0.327954 |
| CLog2 | [Canon Log 2](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/canon.py) | Cinema Gamut | 0.392026 |
| CLog3 | [Canon Log 3](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/canon.py) | Cinema Gamut | 0.327953 |
| VLog | [V-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/panasonic_v_log.py) | V-Gamut | 0.421287 |
| NLog | [N-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/nikon_n_log.py) | ITU-R BT.2020 | 0.351635 |
| FLog | [F-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/fujifilm_f_log.py) | F-Gamut | 0.463336 |
| FLog2 | [F-Log2](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/fujifilm_f_log.py) | F-Gamut | 0.383562 |
| FLog2C | [F-Log2](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/fujifilm_f_log.py) | F-Gamut C | 0.383562 |
| DLog | [D-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/dji_d_log.py) | DJI D-Gamut | 0.398764 |
| AppleLog | [Apple Log Profile](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/apple_log_profile.py) | ITU-R BT.2020 | 0.488272 |
| Log3G10 | [Log3G10](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/red.py) | REDWideGamutRGB | 0.333333 |
| BMDGen5 | [Blackmagic Film Generation 5](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/blackmagic_design.py) | Blackmagic Wide Gamut | 0.383562 |
| LLog | [L-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/leica_l_log.py) | ITU-R BT.2020 | 0.435304 |
| Protune | [Protune](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/gopro.py) | Protune Native | 0.645623 |
| ACEScc | [ACEScc](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/aces.py) | ACEScc | 0.413588 |
| ACEScct | [ACEScct](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/aces.py) | ACEScct | 0.413588 |
| SLog3Wide | [S-Log3](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/sony.py) | S-Gamut3 | 0.406393 |
| ACESproxy | [ACESproxy](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/aces.py) | ITU-R BT.709 | 0.413242 |
| Cineon | [Cineon](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/cineon.py) | ITU-R BT.709 | 0.457319 |
| ERIMMRGB | [ERIMM RGB](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/rimm_romm_rgb.py) | ITU-R BT.709 | 0.410052 |
| FilmicPro6 | [Filmic Pro 6](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/filmic_pro.py) | ITU-R BT.709 | 0.606634 |
| Log2 | [Log2](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/log.py) | ITU-R BT.709 | 0.500000 |
| Log3G12 | [Log3G12](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/red.py) | ITU-R BT.709 | 0.333333 |
| MiLog | [Mi-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/xiaomi_mi_log.py) | ITU-R BT.709 | 0.453460 |
| PLog | [PLog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/pivoted_log.py) | ITU-R BT.709 | 0.434995 |
| Panalog | [Panalog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/panalog.py) | ITU-R BT.709 | 0.374577 |
| REDLog | [REDLog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/red.py) | ITU-R BT.709 | 0.637622 |
| REDLogFilm | [REDLogFilm](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/red.py) | ITU-R BT.709 | 0.457319 |
| TLog | [T-Log](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/filmlight_t_log.py) | ITU-R BT.709 | 0.396568 |
| ViperLog | [ViperLog](https://github.com/colour-science/colour/blob/v0.4.7/colour/models/rgb/transfer_functions/viper_log.py) | ITU-R BT.709 | 0.636008 |
