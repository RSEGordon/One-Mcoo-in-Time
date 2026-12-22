import hashlib, subprocess, requests, sys
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor

repo='RSEGordon/One-Mcoo-in-Time'
api='https://api.github.com/repos/'+repo
tag='v1.1.3'
commit='3d2d837cdb7a79bdc64b1f3f0a7a131bdb169160'
title='One Mcoo in Time 1.1.3 · MC 26.2'
folder=Path('release/1.1.3')
body=(folder/'RELEASE.md').read_text(encoding='utf-8').strip()
assert '录像流畅度与画幅' in body and '\ufffd' not in body
files={}
for line in (folder/'SHA256SUMS.txt').read_text('ascii').splitlines():
    digest,name=line.split()
    files[name]=(folder/name).read_bytes()
    assert hashlib.sha256(files[name]).hexdigest()==digest
assert len(files)==2
files['SHA256SUMS.txt']=(folder/'SHA256SUMS.txt').read_bytes()
auth=subprocess.run(['git','credential','fill'],input=f'protocol=https\nhost=github.com\npath={repo}.git\n\n',capture_output=True,text=True,check=True)
cred=dict(l.split('=',1) for l in auth.stdout.splitlines() if '=' in l)
headers={'Authorization':'Bearer '+cred['password'],'Accept':'application/vnd.github+json'}
def call(method,path,**kw):
    r=requests.request(method,api+path,headers=headers,timeout=35,**kw)
    if not r.ok: raise RuntimeError((path,r.status_code,r.json().get('message')))
    return r.json()
def verify(r):
    assert r['tag_name']==tag and r['name']==title and not r['prerelease']
    assert r['body'].replace('\r\n','\n').strip()==body
def asset(a):
    name=a['name'];assert a['state']=='uploaded' and a['size']==len(files[name])
    if a.get('digest'):assert a['digest']=='sha256:'+hashlib.sha256(files[name]).hexdigest()
    r=requests.get(api+'/releases/assets/'+str(a['id']),headers={**headers,'Accept':'application/octet-stream'},timeout=60)
    assert r.status_code==200 and r.content==files[name],(name,r.status_code,len(r.content))
    print(name,len(r.content),'SHA256 verified')
def upload(name):
    h={**headers,'Content-Type':'application/java-archive' if name.endswith('.jar') else 'text/plain'}
    url='https://uploads.github.com/repos/'+repo+path+'/assets'
    r=requests.post(url,headers=h,params={'name':name},data=files[name],timeout=70)
    if not r.ok:raise RuntimeError((name,r.status_code,r.json().get('message')))
    print(name,r.status_code)

if sys.argv[1]=='draft':
    assert call('GET','/commits/main')['sha']==commit
    found=[r for r in call('GET','/releases?per_page=100') if r['tag_name']==tag]
    if found:
        release=found[0];assert release['draft'] and release['target_commitish']==commit
    else:
        release=call('POST','/releases',json=dict(tag_name=tag,target_commitish=commit,name=title,body=body,draft=True,prerelease=False))
    print('draft',release['id']);verify(release)
    path='/releases/'+str(release['id'])
    missing=set(files)-{a['name'] for a in release['assets']}
    with ThreadPoolExecutor(3) as pool:list(pool.map(upload,missing))
    release=call('GET',path);verify(release)
    assert {a['name'] for a in release['assets']}==set(files)
    with ThreadPoolExecutor(3) as pool:list(pool.map(asset,release['assets']))
elif sys.argv[1]=='publish':
    path='/releases/'+str(int(sys.argv[2]))
    release=call('GET',path);verify(release)
    assert release['target_commitish']==commit and {a['name'] for a in release['assets']}==set(files)
    if release['draft']:
        assert call('GET','/commits/main')['sha']==commit
        release=call('PATCH',path,json={'draft':False,'prerelease':False,'make_latest':'true'})
    verify(release);assert not release['draft']
    print(release['html_url'])
    with ThreadPoolExecutor(5) as pool:
        latest=pool.submit(call,'GET','/releases/latest');tagged=pool.submit(call,'GET','/commits/'+tag)
        list(pool.map(asset,release['assets']))
        published=latest.result();verify(published);assert published['id']==release['id']
        assert tagged.result()['sha']==commit
        print('latest verified',published['name'],published['published_at'],commit)
