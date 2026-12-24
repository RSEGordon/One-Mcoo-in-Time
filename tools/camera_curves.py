"""Regenerate the camera transfer tables with colour-science==0.4.7 (BSD-3-Clause)."""
from pathlib import Path
import colour as c
import numpy as np
import inspect

assert c.__version__ == '0.4.7'
dest=Path(__file__).resolve().parents[1]/'src/main/resources/assets/one_mcoo_in_time/curves'
dest.mkdir(exist_ok=True,parents=True)
profiles={
    'SLog2':('S-Log2','S-Gamut'), 'SLog':('S-Log','S-Gamut'),
    'LogC3':('ARRI LogC3','ARRI Wide Gamut 3'), 'LogC4':('ARRI LogC4','ARRI Wide Gamut 4'),
    'CLog':('Canon Log','Cinema Gamut'), 'CLog2':('Canon Log 2','Cinema Gamut'), 'CLog3':('Canon Log 3','Cinema Gamut'),
    'VLog':('V-Log','V-Gamut'), 'NLog':('N-Log','ITU-R BT.2020'),
    'FLog':('F-Log','F-Gamut'), 'FLog2':('F-Log2','F-Gamut'), 'FLog2C':('F-Log2','F-Gamut C'),
    'DLog':('D-Log','DJI D-Gamut'), 'AppleLog':('Apple Log Profile','ITU-R BT.2020'),
    'Log3G10':('Log3G10','REDWideGamutRGB'), 'BMDGen5':('Blackmagic Film Generation 5','Blackmagic Wide Gamut'),
    'LLog':('L-Log','ITU-R BT.2020'), 'Protune':('Protune','Protune Native'),
    'ACEScc':('ACEScc','ACEScc'), 'ACEScct':('ACEScct','ACEScct'),
    'SLog3Wide':('S-Log3','S-Gamut3'),
}
# Transfer-only profiles use the working primaries explicitly, not a guessed camera gamut.
for name in c.LOG_ENCODINGS:
    if name not in {n for n,g in profiles.values()}:
        profiles[name.replace(' ','').replace('-','')]=(name,'ITU-R BT.709')
index=[]
sources=['# Log 编码资料与校验点','',
         '下表由 `tools/camera_curves.py` 生成，链接指向 Colour 0.4.7 对应的公开参考实现与其中的文献来源。灰值为以视频黑白电平归一化的 18% 中灰，10 位中性亮度码为 64 + 876 × 灰值。详见[编码和验收](photometry.md)。', '',
         '| 文件标识 | 传递函数 | 工作色域 | 18% 灰 |','| --- | --- | --- | ---: |',
         '| SLog3_SGamut3Cine | [S-Log3](../src/main/java/dev/mcoo/time/SLog3.java) | S-Gamut3.Cine | 0.406393 |']
for slug,(name,gamut) in profiles.items():
    fn=c.CCTF_ENCODINGS[name]
    matrix=c.matrix_RGB_to_RGB(c.RGB_COLOURSPACES['ITU-R BT.709'],c.RGB_COLOURSPACES[gamut])
    axis=np.linspace(0,1,8193)**2*32
    values=fn(axis)
    # 10-bit code-value curves already carry their video pedestal. Other
    # functions output normalized signals, which FFmpeg maps to legal range.
    code_values=name in {'S-Log','S-Log2','S-Log3','Canon Log','Canon Log 2','Canon Log 3','F-Log','F-Log2','V-Log','N-Log','L-Log','ACESproxy'}
    if code_values:
        values=(values*1023-64)/876
    # Some log definitions have -infinity at zero; L-Log's rounded join
    # differs by less than a tenth of a 10-bit code. Keep the table monotone.
    values=np.clip(values,(4-64)/876,(1019-64)/876) if code_values else np.clip(values,0,1)
    assert np.isfinite(values).all() and np.all(np.diff(values)>=-.0001),name
    values=np.maximum.accumulate(values)
    data=np.concatenate((matrix.flatten(),np.linalg.inv(matrix).flatten(),values))
    (dest/(slug.lower()+'.bin')).write_bytes(data.astype('>f4').tobytes())
    index.append(f'{slug}|{name}|{gamut}|{np.interp(.18,axis,values):.7f}')
    module=inspect.getmodule(fn).__name__.replace('.','/')
    sources.append(f'| {slug} | [{name}](https://github.com/colour-science/colour/blob/v0.4.7/{module}.py) | {gamut} | {np.interp(.18,axis,values):.6f} |')
(dest/'index.txt').write_text('\n'.join(index)+'\n',encoding='utf8',newline='\n')
(Path(__file__).resolve().parents[1]/'docs/log-profiles.md').write_text('\n'.join(sources)+'\n',encoding='utf8',newline='\n')
print(len(index),'profiles')
