"""Validate two ordered sandbox capture sets and save small contact sheets (Pillow + numpy)."""
import argparse
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

def check(paths, paper, output):
    dimensions = (810,900) if paper else (1080,720)
    width, height = (300,333) if paper else (330,220)
    columns = 3 if paper else 4
    sheet = Image.new('RGB',(columns*(width+4),((len(paths)+columns-1)//columns)*(height+36)),'#0f111a')
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.truetype('C:/Windows/Fonts/arial.ttf',16) if Path('C:/Windows/Fonts/arial.ttf').exists() else ImageFont.load_default()
    names = set()
    for i,path in enumerate(paths):
        with Image.open(path) as image:
            name=image.getexif()[270].split('K  ')[-1]
            iso=image.getexif().get_ifd(34665)[34855]
            assert name not in names and image.size==dimensions, (path,name,image.size)
            names.add(name)
            a=np.array(image.convert('RGB'))
            if paper: a=a[45:765,45:765]
            chroma=np.ptp(a,axis=2).mean()
            mono=i==1 if paper else 6<=i<12 or i==17
            assert (chroma<.01)==mono and a.std()>3,(name,chroma,a.std())
            x=i%columns*(width+4);y=i//columns*(height+36)
            draw.text((x+10,y+6),f'{name}   /   ISO {iso}',font=font,fill='#ffca78')
            sheet.paste(image.resize((width,height),Image.Resampling.LANCZOS),(x,y+32))
            print(name,iso,round(chroma,3))
    sheet.save(output,quality=94,subsampling=0)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder',type=Path)
    parser.add_argument('first_film');parser.add_argument('first_paper');parser.add_argument('output',type=Path)
    args=parser.parse_args();args.output.mkdir(exist_ok=True,parents=True)
    for paper,stem,count in [(False,args.first_film,18),(True,args.first_paper,6)]:
        paths=sorted(p for p in args.folder.glob('*.png') if p.stem>=stem and '_EDIT_' not in p.stem)[:count]
        assert len(paths)==count and paths[0].stem==stem
        check(paths,paper,args.output/('paper.jpg' if paper else 'film.jpg'))
