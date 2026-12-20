"""Build a deterministic, opt-in MC 26.2 test datapack. No save or mod assets included."""
from math import sin
from pathlib import Path
from random import Random
from zipfile import ZipFile, ZIP_DEFLATED


class Scene:
    def __init__(self, name, number, time, pitch=4, height=2):
        self.name = name
        self.x = 1020 + number * 64
        self.rng = Random(70 + number)
        self.camera = ["gamemode spectator @s", "weather clear", "gamerule advance_time false",
                       "gamerule advance_weather false", f"time set {time}",
                       f"tp @s {self.x + .16} {250 + height} 190.5 0 {pitch}"]
        self.commands = [f"kill @e[tag=omit_{name}]",
                         f"fill {self.x-20} 249 188 {self.x+20} 263 239 air"]
        self.fill(-20,-1,-2,20,-1,49,"dark_oak_planks")

    def pos(self,x,y,z):
        return f"{self.x+x:.4f} {250+y:.4f} {190+z:.4f}"

    def fill(self,x,y,z,X,Y,Z,block):
        self.commands.append(f"fill {self.x+x} {250+y} {190+z} {self.x+X} {250+Y} {190+Z} {block}")

    def put(self,x,y,z,block):
        self.commands.append(f"setblock {self.x+x} {250+y} {190+z} {block}")

    def lamp(self,x,y,z,block,size=.12):
        self.commands.append(f'summon minecraft:block_display {self.pos(x,y,z)} '
            f'{{block_state:{{Name:"minecraft:{block}"}},Tags:["omit_{self.name}"],brightness:{{block:15,sky:15}},'
            f'transformation:{{translation:[0f,0f,0f],scale:[{size:.4f}f,{size:.4f}f,{size:.4f}f],'
            'left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}')

    def write(self,pack):
        prefix = 'data/omit_lab/function/'
        pack.writestr(prefix + self.name + '.mcfunction','\n'.join(self.camera)+'\n')
        pack.writestr(prefix + 'build/' + self.name + '.mcfunction',
            '\n'.join(self.commands+[f'function omit_lab:{self.name}',f'say OMIT_READY_{self.name}'])+'\n')


colors = 'red orange yellow lime cyan light_blue blue purple magenta pink'.split()


def lantern():
    s = Scene('lantern',0,13200)
    s.fill(-4,2,3,4,2,3,'spruce_planks')
    s.put(0,3,3,'potted_red_tulip'); s.put(-1,3,3,'lantern'); s.put(1,3,3,'potted_azure_bluet')
    s.put(2,4,1,'light[level=15]'); s.put(-2,4,1,'light[level=14]')
    for x in range(-18,18,3):
        h=s.rng.randint(5,12)
        s.fill(x,0,42,x+2,h,44,s.rng.choice(['warped_planks','cherry_planks','blue_terracotta','red_terracotta']))
        for j in range(1,h,3): s.put(x+1,j,42,'shroomlight')
    for j,(z,y,n) in enumerate([(10,3.4,10),(14,4.2,14),(18,2.4,15),(25,4.4,20),(31,.5,21),(34,6.1,22),(39,1.8,23)]):
        for i in range(n):
            u=(i+.5)/n-.5
            s.lamp(.05+u*z*.77,y+1.9*u*u+.39*sin(i*.51+j*2)+s.rng.uniform(-.22,.22),
                   z+s.rng.uniform(-.6,.6),colors[(i+j*3)%len(colors)]+'_concrete',z*s.rng.uniform(.0026,.0045))
    return s


def runway():
    s=Scene('runway',1,18000,3,0)
    s.fill(-18,-1,0,18,-1,49,'gray_concrete')
    for z in range(3,47,4):
        s.fill(0,-1,z,0,-1,z+1,'white_concrete')
        for x in [-7,7]:
            s.lamp(x,0,z,'sea_lantern' if z<35 else 'red_concrete',.24)
            s.lamp(x*1.2,0,z,'blue_concrete')
    for x in range(-7,8): s.lamp(x,.12,48,'lime_concrete',.23)
    return s


def neon():
    s=Scene('neon',2,17200,0,1)
    s.fill(-5,-1,0,5,-1,49,'polished_blackstone')
    for side in (-1,1):
        for z in range(4,44,5):
            x=side*6
            s.fill(x,0,z,x,12,z+4,'deepslate_tiles')
            s.fill(x,1,z+1,x,3,z+3,'sea_lantern')
            s.fill(x-side,1,z+1,x-side,3,z+3,colors[(z+side)%10]+'_stained_glass')
            for y in range(5,10): s.lamp(x-side*1.5,y,z,colors[(z+side)%10]+'_concrete',.9)
            s.put(side*4,0,z,'lantern')
    return s


def meadow():
    s=Scene('meadow',3,1000,12,0)
    s.fill(-20,-1,-2,20,-1,49,'grass_block')
    for z in range(1,42):
        for x in range(-12,13):
            if s.rng.random()<.53: s.put(x,0,z,s.rng.choice(['poppy','dandelion','pink_tulip','allium','blue_orchid']))
    for z,b in [(2,'allium'),(5,'red_tulip'),(10,'oxeye_daisy')]: s.put(0,0,z,b)
    return s


def glass():
    s=Scene('glass',4,14000,2,1)
    for i,c in enumerate(colors):
        x=2*i-9
        s.fill(x,0,10,x,6,10,c+'_stained_glass')
        s.lamp(x+.25,2.4,16,'sea_lantern',.38)
    s.fill(-10,0,21,10,6,21,'quartz_block')
    return s


def forest():
    s=Scene('forest',5,11800,-8,0)
    s.fill(-20,-1,0,20,-1,49,'moss_block')
    for z in range(5,45,5):
        for x in (-15,-10,-5,-2,3,8,13):
            h=s.rng.randrange(6,11)
            s.fill(x,0,z,x,h,z,'spruce_log')
            s.fill(x-2,h,z-2,x+2,h+2,z+2,'spruce_leaves[persistent=true]')
    s.camera[-1]=f'tp @s {s.x-11} 250 213 -90 -8'
    return s


def chart():
    s=Scene('chart',6,6000,0,2)
    s.fill(-13,0,14,13,10,14,'black_concrete')
    for row,material in enumerate(['concrete','wool','terracotta']):
        for col,c in enumerate(['white','light_gray','gray','black','red','yellow','lime','cyan','blue','magenta']):
            s.put(2*col-9,1+2*row,13,c+'_'+material)
    for x in range(-13,14,2): s.fill(x,7,14,x,10,14,'white_concrete')
    return s


def apron():
    s=Scene('apron',7,12500,4,1)
    s.fill(-20,-1,0,20,-1,48,'smooth_stone')
    for x in [-12,-6,0,6,12]: s.fill(x,-1,6,x,-1,38,'yellow_concrete')
    for x in [-14,14]:
        s.fill(x,0,20,x,10,20,'iron_bars')
        s.fill(x-2,10,20,x+2,11,20,'sea_lantern')
    s.fill(-18,0,40,18,12,41,'light_gray_concrete')
    s.fill(-15,0,40,15,10,40,'gray_concrete')
    return s


if __name__=='__main__':
    dest=Path(__file__).resolve().parents[1]/'build/optics-lab.zip'
    dest.parent.mkdir(exist_ok=True)
    with ZipFile(dest,'w',ZIP_DEFLATED) as pack:
        pack.writestr('pack.mcmeta','{"pack":{"description":"One Mcoo Optics Lab","min_format":[107,1],"max_format":[107,1]}}')
        for make in (lantern,runway,neon,meadow,glass,forest,chart,apron): make().write(pack)
    print(dest)
