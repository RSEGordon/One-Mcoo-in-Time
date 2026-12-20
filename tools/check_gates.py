"""Check a 50 mm, 1280x720 sequence cycling Y, starting on standard 135 film."""
import argparse
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

GATES = [('135 / 36x24',36,24),('135 / XPan',65,24),('120 / 645',56,41.5),
         ('120 / 6x6',56,56),('120 / 6x7',69,56),('120 / 6x8',76,56),
         ('120 / 6x9',84,56),('120 / 6x12',112,56),('120 / 6x17',168,56)]

def check(folder, first, dest):
    ps=sorted(p for p in folder.glob('*.png') if p.stem>=first and '_EDIT_' not in p.stem)[:9]
    assert len(ps)==9 and ps[0].stem==first
    out=Image.new('RGB',(1350,900),'#0f111a')
    d=ImageDraw.Draw(out)
    font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',19) if Path('C:/Windows/Fonts/arial.ttf').exists() else ImageFont.load_default()
    for i,(p,(name,a,b)) in enumerate(zip(ps,GATES)):
        with Image.open(p) as im:
            w,h=im.size
            assert (w,h)==(min(1280,round(720*a/b)),min(720,round(1280*b/a))),p
            exif=im.getexif().get_ifd(34665)
            assert exif[37386]==50 and exif[34855]==400,p
            x=i%3*450;y=i//3*300
            im.thumbnail((444,255),Image.Resampling.LANCZOS)
            out.paste(im,(x+(450-im.width)//2,y+33+(255-im.height)//2))
            d.text((x+22,y+7),name+f'     {w} x {h}',font=font,fill='#ffca78')
            print(name,w,h)
    out.save(dest,quality=94)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folder',type=Path);parser.add_argument('first');parser.add_argument('output',type=Path)
    args=parser.parse_args();check(args.folder,args.first,args.output)
