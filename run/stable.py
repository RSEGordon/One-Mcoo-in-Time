import json,os,shutil,subprocess,zipfile
from pathlib import Path
r=Path(__file__).resolve().parent;d=r/'stableLab';c=json.loads((r/'road.json').read_text());java=Path(os.environ['APPDATA'])/'.minecraft/runtime/java-runtime-epsilon/bin'
cp=';'.join(c['cp'].split(';')[2:]);jar,=(r.parent/'build/libs').glob('one-mcoo-in-time-[0-9]*+mc26.2.jar')
with zipfile.ZipFile(jar) as z:
    manifest=json.loads(z.read('fabric.mod.json'))
    assert manifest['mixins']==['one_mcoo_in_time.mixins.json','one_mcoo_in_time_flashback.mixins.json']
    for mixin in manifest['mixins']:
        config=json.loads(z.read(mixin))
        for name in config['client']:assert (config['package']+'.'+name).replace('.','/')+'.class' in z.namelist()
for old in (d/'mods').glob('one-mcoo-in-time-*.jar'):
    if old.name!=jar.name:
        archive=r/'sandbox-archive';archive.mkdir(exist_ok=True)
        old.rename(archive/old.name)
shutil.copy(jar,d/'mods')
cls=r/'stable-classes';cls.mkdir(exist_ok=True)
if os.getenv('LABTEST')=='flashbackTest':
    cp+=';'+str(d/'mods/Flashback.jar')+';'+str(jar)
    subprocess.run([java/'javac.exe','-proc:none','-cp',cp+';'+str(jar),'-d',cls,*list((r.parent/'tools/flashback').glob('*.java'))],check=True)
    cp=';'.join(cp.split(';')[:-2])
subprocess.run([java/'javac.exe','-proc:none','-cp',cp+';'+str(jar)+';'+str(r/'*'),'-d',cls,*list((r.parent/'tools/smoke').rglob('*.java'))],check=True)
with zipfile.ZipFile(d/'mods/smoke.jar','w') as z:
    z.writestr('fabric.mod.json',json.dumps(dict(schemaVersion=1,id='smoketest',version='1.0.0',environment='client',mixins=['smoke.mixins.json'])))
    z.writestr('smoke.mixins.json',json.dumps(dict(required=True,package='lab',compatibilityLevel='JAVA_21',client=['Hook','LinearHook'] if os.getenv('LABTEST')=='flashbackTest' else ['Hook'])))
    for f in cls.rglob('*.class'):z.write(f,f.relative_to(cls))
cp=';'.join(s for s in cp.split(';') if 'mixinextras-fabric' not in s)
args=['--enable-native-access=ALL-UNNAMED','-Xmx5G','-cp',cp,'net.fabricmc.loader.impl.launch.knot.KnotClient','--username','ReleaseTest','--version','26.2','--accessToken','0','--assetsDir',str((r/'../../Mcoo Light Iris Addon/.gradle-user/caches/fabric-loom/assets').resolve()),'--assetIndex','26.2-32','--quickPlaySingleplayer','Release']
args.insert(0,'-Dmcoo.'+os.getenv('LABTEST','mediaTest')+'=true')
(d/'launch.txt').write_text('\n'.join('"'+a.replace('\\','/')+'"' for a in args),encoding='utf8')
with (d/'log.txt').open('wb') as out:res=subprocess.run([java/'java.exe','@launch.txt'],cwd=d,stdout=out,stderr=subprocess.STDOUT,timeout=180 if os.getenv('LABTEST')=='flashbackTest' else 95)
for s in (d/'log.txt').read_text('utf8',errors='replace').splitlines():
    if any(a in s for a in ['STABLE ','/ERROR','Caused by:','OneMcooInTime','one_mcoo_in_time 0','GL_INVALID','Exception in thread','Incompatible','requires version']):print(s[:240])
exit(res.returncode)
