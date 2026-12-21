"""Package the release posts on Windows. Needs Pillow, Markdown and Edge for PDF."""
import base64
from hashlib import sha256
from io import BytesIO
from pathlib import Path
import re
import subprocess
import tempfile
from zipfile import ZipFile, ZIP_DEFLATED

import markdown
from PIL import Image, ImageDraw, ImageFont, ImageOps

ROOT = Path(__file__).resolve().parents[1]
DOC = ROOT / 'docs'
IMAGES = DOC / 'images'
GRADLE = (ROOT/'build.gradle').read_text('utf8')
VERSION = re.search(r"^version = '([^']+)'", GRADLE, re.M)[1]
SERVER_VERSION = re.search(r"^def mapServerVersion = '([^']+)'", GRADLE, re.M)[1]
LABEL = VERSION.split('+')[0]
OUT = ROOT / 'release' / LABEL
IMAGE = re.compile(r'!\[([^\]]*)\]\((images/[\w.-]+)\)')
CSS = '''
*{box-sizing:border-box}body{background:#f6f4ef;color:#252b32;margin:0;font:17px/1.95 "Microsoft YaHei",sans-serif}
article{max-width:920px;margin:auto;background:white;padding:clamp(20px,5vw,64px)}
header{font:700 13px Consolas,monospace;color:#96500b;letter-spacing:1px;border-bottom:2px solid #222;padding-bottom:14px}
h1{font-size:2em;line-height:1.45;margin:1em 0}h2,h3{line-height:1.5;break-after:avoid}
h2{margin-top:2em;border-left:5px solid #df872a;padding-left:14px;font-size:1.36em}
h3{font-size:1.1em}strong{color:#141920}code{font: .9em Consolas,monospace;overflow-wrap:anywhere;background:#f4f2ed;padding:2px 4px}
li{margin:.55em 0}ul,ol{padding-left:1.6em}img{width:100%;height:auto;display:block}figure{margin:1.7em 0;break-inside:avoid}
figcaption{padding-top:.65em;text-align:center;color:#59616a;font-size:.85em}table{border-collapse:collapse;width:100%;font-size:.9em;line-height:1.65}
tr{break-inside:avoid}th,td{padding:9px 10px;border-bottom:1px solid #dedede;text-align:left;vertical-align:top}th{background:#263139;color:white}td:first-child{min-width:5em}tr:nth-child(even){background:#f8f8f6}
@page{size:A4;margin:16mm 16mm 17mm;@bottom-right{content:"ONE MCOO IN TIME     /     " counter(page);font:9pt Consolas;color:#666}}
@media print{.report p{margin:4pt 0}.report h1{margin:8pt 0}.report h3{margin:6pt 0}.report td,.report th{padding:3pt 4pt}.report h3:nth-of-type(2),.report h2:nth-of-type(4),.report table:nth-of-type(4) tbody tr:nth-child(11){break-before:page}.post p,.post li{margin:4pt 0}.post table{font-size:9pt}.post td,.post th{padding:3pt 4pt}.post h2:nth-of-type(3),.post h2:nth-of-type(5){break-before:page}}
@media print{*{print-color-adjust:exact}body,article{background:white;padding:0;font-size:10pt;line-height:1.62}h1{font-size:20pt;margin:12pt 0}h2{margin:14pt 0 7pt}p,li{margin:6pt 0}th,td{padding:4pt 5pt}table{font-size:9.2pt}img{max-height:158mm;object-fit:contain}figure{margin:10pt 0}code{font-size:9pt}}
'''


def cover(blog):
    im = Image.open(IMAGES / 'purple-shot.jpg').convert('RGB')
    im = ImageOps.fit(im, (1600, 900), method=Image.Resampling.LANCZOS)
    fade = Image.new('L', (1, 900))
    fade.putdata([int(228 * (y/899)**2.1) for y in range(900)])
    im.paste((12, 14, 22), (0, 0, 1600, 900), fade.resize(im.size))
    draw = ImageDraw.Draw(im)
    def text(x,y,label,size,font='msyhbd.ttc',color='#fffaf0'):
        face=ImageFont.truetype('C:/Windows/Fonts/'+font,size)
        assert draw.textlength(label,font=face)+x < 1580
        draw.text((x,y),label,font=face,fill=color,anchor='lt')
    draw.rectangle((78,592,148,600),fill='#ffbc5e')
    text(78,629,'ONE MCOO IN TIME    /    FIELD NOTES' if blog else 'MINECRAFT JAVA 26.2     /     FABRIC',29,'consolab.ttf','#ffbf6b')
    text(74,690,'我本来只想多存一张原片' if blog else 'One Mcoo in Time',83 if blog else 92,'msyhbd.ttc' if blog else 'segoeuib.ttf')
    text(80,817,'RSEGordon     /     Minecraft 摄影开发手记' if blog else '四种机身    ·    64 个镜头    ·    原版地图印相',29,'msyh.ttc')
    text(1290,817,'V'+LABEL,30,'consolab.ttf','#ffbf6b')
    out=BytesIO();im.save(out,'JPEG',quality=94,subsampling=0);return out.getvalue()


def html(md):
    title=md.splitlines()[0][2:]
    body=markdown.markdown(md,extensions=['tables'])
    def embed(match):
        alt,path=match.groups()
        data=base64.b64encode((DOC/path).read_bytes()).decode()
        return f'<figure><img alt="{alt}" src="data:image/jpeg;base64,{data}"><figcaption>{alt}</figcaption></figure>'
    body=re.sub(r'<p><img alt="([^"]*)" src="(images/[^\"]+)" /></p>',embed,body)
    assert body.count('data:image/jpeg')==len(IMAGE.findall(md))
    return (f'<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>{title}</title><style>{CSS}</style>'
            f'<article class="{"report" if "验收报告" in title else "post"}"><header>ONE MCOO IN TIME　 /　 V{LABEL}　 /　 MC 26.2</header>{body}</article></html>')


def pdf(name,content):
    edge=Path('C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe')
    with tempfile.TemporaryDirectory(dir=OUT,ignore_cleanup_errors=True) as tmp:
        src=Path(tmp)/'print.html';src.write_text(content,encoding='utf8')
        dest=OUT/(name+'.pdf')
        subprocess.run([str(edge),'--headless','--disable-gpu','--no-first-run','--disable-extensions',
                        '--user-data-dir='+str(Path(tmp)/'profile'),'--no-pdf-header-footer',
                        '--print-to-pdf='+str(dest),src.as_uri()],check=True,timeout=45,capture_output=True)
        return dest.read_bytes()


def archive(name,files):
    dest=OUT/(name+'.zip')
    with ZipFile(dest,'w',ZIP_DEFLATED) as z:
        for path,data in files.items():z.writestr(path,data)
    with ZipFile(dest) as z:
        assert z.testzip() is None
        for path in z.namelist():
            if path.endswith('.md'):
                for _,image in IMAGE.findall(z.read(path).decode()):assert image in z.namelist()
    print(dest.name,dest.stat().st_size)


def main():
    OUT.mkdir(exist_ok=True,parents=True)
    common={}
    for slug,name in [('features','功能总览'),('acceptance','验收报告')]:
        md=(DOC/(slug+'14.md')).read_text('utf8');page=html(md)
        common[name+'.md']=md;common[name+'.html']=page;common[name+'.pdf']=pdf(name,page)
        for _,path in IMAGE.findall(md):common[path]=(DOC/path).read_bytes()
    jars={}
    for kind,base in [('摄影客户端','one-mcoo-in-time'),('可选服务端','one-mcoo-map-server')]:
        artifactVersion=VERSION if base=='one-mcoo-in-time' else SERVER_VERSION
        path=ROOT/'build/libs'/(base+'-'+artifactVersion+'.jar');data=path.read_bytes()
        assert sha256(data).hexdigest() in common['验收报告.md']
        jars['附件/'+kind+'/'+path.name]=data
    for blog,slug,name in [(True,'blog','博客文章'),(False,'forum','论坛项目帖')]:
        md=(DOC/(slug+'14.md')).read_text('utf8');page=html(md)
        files={**common,name+'.md':md,name+'.html':page,'images/cover.jpg':cover(blog)}
        refs=IMAGE.findall(md)
        for alt,path in refs:files[path]=(DOC/path).read_bytes()
        files['插图顺序.txt']='封面：images/cover.jpg（1600×900）\n'+'\n'.join(f'{i:02}　{path}　{alt}' for i,(alt,path) in enumerate(refs,1))
        info=('正文 '+name+'.md 使用相对路径，上传时保持 images 目录结构，或将图片上传到站点后替换地址。\n'
              '同名 HTML 已内嵌全部正文插图，可单独打开、离线阅读或复制富文本。封面另存于 images/cover.jpg。\n'
              '功能总览与验收报告是独立参考材料，提供 PDF、HTML、Markdown 三种格式。无需上传整个压缩包。\n')
        if blog:
            files['博客发布信息.txt']=md.splitlines()[0][2:]+'\n作者：RSEGordon\n摘要：最初我只想在 Minecraft 截图时多存一份能后期调曝光的 EXR。后来为了拍一盏灯、一辆车和一卷只拍了两张的胶片，我把这两个按钮做成了四台相机。\n标签：Minecraft、游戏摄影、胶片、Fabric、模组开发\n建议路径：one-mcoo-in-time-from-exr-to-film\n'
        else:
            files.update(jars)
            bb=IMAGE.sub(lambda m:'【插图 '+str(refs.index(m.groups())+1)+'：'+m[2]+'】\n[i]'+m[1]+'[/i]',md)
            bb=re.sub(r'^#{1,2} (.*)$',r'[size=5][b]\1[/b][/size]',bb,flags=re.M)
            bb=re.sub(r'\*\*(.*?)\*\*',r'[b]\1[/b]',bb).replace('`','')
            files['论坛项目帖-BBCode.txt']=bb
            files['项目资料卡.txt']='名称：One Mcoo in Time\n作者：RSEGordon\n版本：'+VERSION+'\n分类：摄影、画面、实用工具\n适用：Minecraft Java 26.2 / Java 25 / Fabric Loader 0.19.3\n客户端前置：Fabric API、HiOre ≥26.56.79\n服务端：可选地图印相组件，需 Fabric API\n可选：Iris + Sodium、Clair、Fly、Jagger、FFmpeg\n简介：在 Minecraft 里使用四种机身和 64 个镜头拍照、录制视频，整卷回放胶片，还能把照片印成原版玩家能带走的地图。\n文件校验：\n'+'\n'.join(sha256(v).hexdigest()+'  '+k.split('/')[-1] for k,v in jars.items())
            info+='论坛发帖可选 Markdown 或 BBCode。BBCode 中的【插图】行请换成论坛上传后给出的图片代码。\n附件内两份 JAR 请分别上传并注明客户端、可选服务端；不要将整个发布包放进 mods。依赖须另装。\n'
        files['先读我.txt']=info
        archive('One-Mcoo-'+('Blog' if blog else 'Forum')+'-'+LABEL,files)


if __name__=='__main__':main()
