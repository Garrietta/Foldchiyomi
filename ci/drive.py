import subprocess as S,sqlite3,time,os,re,json,threading,sys
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
P='app.foldchiyomi.foss';D=f'/data/data/{P}';os.makedirs('out',exist_ok=True)
MODE=sys.argv[1] if len(sys.argv)>1 else 'all'
def sh(c,t=120):
    r=S.run(['adb','shell',c],capture_output=True,text=True,timeout=t);return r.stdout+r.stderr
def adb(*a):print(a,S.run(['adb',*a],capture_output=True,text=True).stdout[-300:],flush=True)
def launch():sh(f'am start -W -n {P}/eu.kanade.tachiyomi.ui.main.MainActivity')
def shot(n):
    open(f'out/{n}.png','wb').write(S.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout);print('shot',n,flush=True)
def ui():
    sh('uiautomator dump /sdcard/u.xml');return sh('cat /sdcard/u.xml')
def find(txt,x=None):
    return re.findall(r'(?:text|content-desc)="%s"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%txt,x or ui())
def tap(txt,last=False,wait=2.5,long=False):
    m=find(txt)
    if not m:print('NOT FOUND',txt,re.findall(r'(?:text|content-desc)="([^"]+)"',ui())[:40],flush=True);return False
    a=list(map(int,m[-1 if last else 0]));X,Y=(a[0]+a[2])//2,(a[1]+a[3])//2
    sh(f'input swipe {X} {Y} {X} {Y} 900' if long else f'input tap {X} {Y}');time.sleep(wait);return True
def back(w=1.5):sh('input keyevent 4');time.sleep(w)
adb('root');time.sleep(4);adb('wait-for-device')
apk=[f for r,_,fs in os.walk('apk') for f in [os.path.join(r,x) for x in fs] if 'x86_64' in f][0]
adb('install','-r','-g',apk)
sh('settings put global hide_error_dialogs 1; settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; cmd uimode night yes; cmd overlay enable com.android.internal.systemui.navbar.gestural')
launch();time.sleep(12);sh('pm disable-user --user 0 com.google.android.apps.nexuslauncher')
sh(f'am force-stop {P}');uid=sh(f'stat -c %u {D}').strip()
data=json.load(open('ci/data.json'));B=data['B'];LIB=data['LIB'];M={b['id']:b for b in B}
title=lambda b:b['t']+(f" ({b['y']}-)" if b['on'] else f" ({b['y']})")
cov=lambda b:f'{D}/files/covers/{b["id"]}.jpg'
STORES=[(1001,'Splash Page'),(1002,'Panel House'),(1003,'Ink & Staple'),(1004,'Longbox Local'),(1005,'Midnight Comics'),(1006,'Paper Route')]
json.dump([dict(id=i,name=n,comics=[dict(t=title(b),by=b['w'],blurb=b['blurb'],tags=b['tags'],status=1 if b['on'] else 2,cover=cov(b),n=b['n']) for b in (B[k*4:]+B[:k*4])]) for k,(i,n) in enumerate(STORES)],open('stores.json','w'))
for s in('','-wal','-shm'):S.run(['adb','pull',f'{D}/databases/tachiyomi.db{s}','.'],capture_output=True)
c=sqlite3.connect('tachiyomi.db');now=int(time.time()*1000);day=86400000;cid=0
for i,k in enumerate(LIB,1):
    b=M[k];src=STORES[i%6][0];t=title(b);n=b['n'];rd=b['done']
    c.execute('insert into manga values(?,?,?,?,?,?,?,?,?,?,0,?,?,?,0,0,?,?,28,0,1)',(i,src,'/'+t,t,b['w'],b['a'],b['blurb'],b['tags'],1 if b['on'] else 2,cov(b),b'{}',now-(40+i)*day,'',now-i*3600000,now+i*day))
    for j in range(1,n+1):
        cid+=1;read=j<=rd;pg=b['page'] if j==rd+1 else 0
        c.execute('insert into chapter values(?,?,?,?,null,?,?,?,?,?,0,?,?)',(cid,i,f'/{t}/{j}',f'#{j}',j,now-(n-j)*30*day-5*day,n-j,b'{}',int(read),pg,now-(n-j)*30*day))
        if (j==rd and rd) or pg:c.execute('insert or replace into history values(?,?,?,?,60000)',(cid,i,cid,now-i*3600000-(1000 if j==rd else 0)))
c.commit();c.execute('pragma wal_checkpoint(TRUNCATE)');c.close()
sh(f'rm -f {D}/databases/tachiyomi.db*; mkdir -p {D}/files/covers {D}/files/store');adb('push','tachiyomi.db',f'{D}/databases/tachiyomi.db');adb('push','stores.json',f'{D}/files/test_sources.json')
adb('push','ci/covers/.',f'{D}/files/covers/')
import zipfile,hashlib
def valid(n):return ''.join('_' if ch in '"*/:<>?\\|' or ord(ch)<32 else ch for ch in n.strip('. ')) or '(invalid)'
S.run('rm -rf dl; mkdir dl',shell=True)
from PIL import Image,ImageDraw
def pages(bid,num,n=12):
    out=[]
    base=Image.open(f'ci/covers/{bid}.jpg').convert('RGB')
    for i in range(n):
        if i==0:im=base.resize((1400,2100))
        else:
            im=Image.new('RGB',(1400,2100),'#f4efe2');d=ImageDraw.Draw(im);g=40
            cells=[[(0,0,2,1),(0,1,1,2),(1,1,2,2),(0,2,2,3)],[(0,0,1,1),(1,0,2,1),(0,1,2,2),(0,2,1,3),(1,2,2,3)],[(0,0,2,2),(0,2,1,3),(1,2,2,3)]][i%3]
            for k,(x0,y0,x1,y1) in enumerate(cells):
                w=(1400-3*g)//2;h=(2100-4*g)//3;a=(g+x0*(w+g),g+y0*(h+g),x1*(w+g),y1*(h+g))
                cw,ch=a[2]-a[0],a[3]-a[1];r=cw/ch;sx=600;sy=int(600/r)
                if sy>900:sy=900;sx=int(900*r)
                ox=(37*(i+k)*7)%max(1,600-sx+1);oy=(53*(i*3+k)*5)%max(1,900-sy+1)
                im.paste(base.crop((ox,oy,ox+sx,oy+sy)).resize((cw,ch)),a[:2]);d.rectangle(a,outline='#111',width=8)
                d.ellipse((a[0]+30,a[1]+30,a[0]+330,a[1]+150),fill='white',outline='#111',width=5);d.text((a[0]+80,a[1]+65),'Page %d, panel %d'%(i+1,k+1),fill='#111',font_size=28)
        import io
        q=io.BytesIO();im.save(q,'JPEG',quality=82);out.append(q.getvalue())
    return out
def download(i,k,nums):
    b=M[k];src=dict(STORES)[STORES[i%6][0]];t=title(b);dr=f'dl/downloads/{valid(src+" (EN)")}/{valid(t)}';os.makedirs(dr,exist_ok=True);pg=pages(k,1)
    for j in nums:
        u=f'/{t}/{j}'
        with zipfile.ZipFile(f'{dr}/#{j}_{hashlib.md5(u.encode()).hexdigest()[:6]}.cbz','w') as z:
            for q,x in enumerate(pg):z.writestr('%03d.jpg'%(q+1),x)
for i,k in enumerate(LIB,1):
    b=M[k]
    if b['done']<b['n']:download(i,k,range(b['done']+1,min(b['n'],b['done']+2)+1))
adb('push','dl/downloads',f'{D}/files/store/')
S.run(['adb','pull',f'{D}/shared_prefs/{P}_preferences.xml','p.xml'],capture_output=True)
x=open('p.xml').read() if os.path.exists('p.xml') else '<map></map>'
def prefs(extra):
    b=re.sub(r'\s*<boolean name="__APP_STATE_onboarding_complete"[^>]*>','',x)
    b=b.replace('</map>','<boolean name="__APP_STATE_onboarding_complete" value="true" /><string name="__APP_STATE_storage_dir">file://%s/files/store</string>%s</map>'%(D,extra)).replace('<map />','<map></map>')
    open('p2.xml','w').write(b);S.run(['adb','push','p2.xml',f'{D}/shared_prefs/{P}_preferences.xml'],capture_output=True)
    sh(f'chown -R {uid}:{uid} {D}/files {D}/databases {D}/shared_prefs; restorecon -RF {D}')
def size(w,h,d):sh(f'wm size {w}x{h}; wm density {d}');time.sleep(3)
def start(w=9):sh(f'am force-stop {P}');launch();time.sleep(w)
OPEN=(2448,1848,420);COVER=(1248,1972,420)
log=[]
class G(BaseHTTPRequestHandler):
    def log_message(self,*a):pass
    def do_POST(self):
        q=json.loads(self.rfile.read(int(self.headers['content-length'])));log.append({'path':self.path,'key':self.headers.get('x-goog-api-key'),'body':q});print('GEMINI',self.path,flush=True)
        if self.headers.get('x-goog-api-key')=='bad':
            r=json.dumps({'error':{'code':400,'message':'API key not valid. Please pass a valid API key.','status':'INVALID_ARGUMENT'}}).encode();self.send_response(400)
        else:
            t=q['contents'][0]['parts'][0]['text'];a=json.JSONDecoder().raw_decode(t[t.index('[{"number":1'):])[0]
            if '"places"' in json.dumps(q['generationConfig']) :ans={'places':[{'comic':z['number'],'shelf':'Fantasy and folklore','after':0} for z in a]}
            else:
                sh_={'Heroes and space':[], 'Fantasy and folklore':[], 'Mysteries':[], 'Funny business':[]}
                for z in a:
                    g=z.get('genres','');k='Heroes and space' if re.search('Superhero|Science',g) else 'Mysteries' if re.search('Mystery|Horror|Crime|Noir',g) else 'Funny business' if 'Comedy' in g else 'Fantasy and folklore';sh_[k].append(z['number'])
                ans={'shelves':[{'name':k,'comics':v} for k,v in sh_.items() if v]}
            time.sleep(4);r=json.dumps({'candidates':[{'content':{'parts':[{'text':json.dumps(ans)}],'role':'model'},'finishReason':'STOP'}]}).encode();self.send_response(200)
        self.send_header('content-type','application/json');self.send_header('content-length',str(len(r)));self.end_headers();self.wfile.write(r)
threading.Thread(target=ThreadingHTTPServer(('0.0.0.0',8099),G).serve_forever,daemon=True).start()
def tour(k,open_):
    start();shot(f'{k}-01-library')
    tap('Moth Court');shot(f'{k}-02-held')
    tap('More options',True);shot(f'{k}-03-menu');back()
    m=find('All issues')
    if m:
        a=list(map(int,m[0]));sh('settings put global animator_duration_scale 1');pr=S.Popen(['adb','shell','screenrecord --time-limit 9 --bit-rate 20000000 /sdcard/v.mp4']);time.sleep(2);sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}');pr.wait();S.run(['adb','pull','/sdcard/v.mp4',f'out/{k}-turn.mp4'],capture_output=True);sh('settings put global animator_duration_scale 0');time.sleep(1)
    shot(f'{k}-04-issues');sh('input swipe %d 1500 %d 700 300'%((1900,1900) if open_ else (600,600)));time.sleep(1.5);shot(f'{k}-05-issues-scrolled');back(2);
    if not open_:back(1.5)
    tap('Stores');time.sleep(2);shot(f'{k}-06-stores')
    if open_:
        tap('Panel House, English.*?',wait=2);shot(f'{k}-07-store-picked');tap('Add a source, .*?',wait=1.5);shot(f'{k}-08-vacant');tap('Ink &amp; Staple, .*?',wait=1.5);tap('Go in')
    else:
        sh('input swipe 600 1500 600 500 300');time.sleep(1);shot(f'{k}-07-stores-down');sh('input swipe 600 500 600 1700 300');time.sleep(1);tap('Ink &amp; Staple, .*?')
    time.sleep(3);shot(f'{k}-09-wall')
    tap('Cactus Kid.*?',wait=3);shot(f'{k}-10-wall-held');tap('Add to library',wait=1.2);shot(f'{k}-11-added');time.sleep(4)
    if not open_:back()
    sh('input swipe %d 1500 %d 300 300'%((1900,1900) if open_ else (600,600)));time.sleep(1.5);shot(f'{k}-12-wall-down');sh('input swipe %d 300 %d 1700 200'%((1900,1900) if open_ else (600,600)));sh('input swipe %d 300 %d 1700 200'%((1900,1900) if open_ else (600,600)));time.sleep(1)
    if tap('Search Ink &amp; Staple',wait=1):
        sh('input text moon');sh('input keyevent 66');time.sleep(3);shot(f'{k}-13-search');tap('Reset',wait=2);tap('Search Ink &amp; Staple',wait=1);sh('input text zebra');sh('input keyevent 66');time.sleep(3);shot(f'{k}-14-nothing');back(2);
    tap('New issues');time.sleep(2);shot(f'{k}-15-new');tap('More');shot(f'{k}-16-more');tap('History');shot(f'{k}-17-history');back();tap('Library');time.sleep(1);shot(f'{k}-18-library-after')
    tap('Salt Hour',long=True);shot(f'{k}-19-selection');back()
    tap('Search',wait=1.5);sh('input text moth');time.sleep(2.5);shot(f'{k}-20-search')
prefs('');sh('logcat -c')
def alive():return 'device' in S.run(['adb','get-state'],capture_output=True,text=True).stdout
key='<string name="__PRIVATE_gemini_api_key">%s</string>'
if MODE=='open':size(*OPEN);tour('open',True)
if MODE.startswith('probe'):
    size(*OPEN);start();shot(MODE+'-1');print('ALIVE1',alive());tap('Moth Court');shot(MODE+'-2');print('ALIVE2',alive());tap('Stores');shot(MODE+'-3');print('ALIVE3',alive());size(*COVER);start();shot(MODE+'-4');print('ALIVE4',alive())
if MODE=='cover':size(*COVER);tour('cover',False)
if MODE=='gemini':
    prefs(key%'test');size(*OPEN);start(6);shot('g-01-sorting')
    for _ in range(6):
        if find('Undo'):break
        time.sleep(1)
    shot('g-02-sorted');tap('Undo',wait=1.5);shot('g-03-undone');time.sleep(4)
    tap('More options',True,wait=1.5);tap('Sort with Gemini',wait=7);shot('g-05-sorted-again')
    tap('Stores');tap('Ink &amp; Staple, .*?',wait=3)
    if find('Go in'):tap('Go in',wait=4)
    tap('Cactus Kid.*?',wait=3);tap('Add to library',wait=2);shot('g-05a-added');time.sleep(14);tap('Library',wait=2);tap('Fantasy and folklore');shot('g-05b-placed')
    size(*COVER);start(8);shot('g-07-cover-sorted')
    sh(f'am force-stop {P}');prefs(key%'bad');size(*OPEN);start(10);shot('g-08-bad-key');tap('Settings',wait=3);shot('g-09-settings');sh('input swipe 1800 1500 1800 700 300');time.sleep(1);shot('g-10-settings-down')
    tap('Gemini API key',wait=2);shot('g-11-key')
    json.dump(log,open('out/gemini.json','w'),indent=1,ensure_ascii=False)
if MODE=='fold':
    pid=lambda:sh(f'pidof {P}').strip()
    def folds(name):
        tap('Wait') if find("Pixel Launcher isn't responding") else None
        p=pid()
        for i in range(8):
            for s in (COVER,OPEN):
                sh('wm size %dx%d'%s[:2]);time.sleep([.15,.4,.8,1.5][i%4])
        time.sleep(3);tap('Wait') if find("Pixel Launcher isn't responding") else None;shot('f-'+name);q=pid();print('FOLD',name,'ok' if p==q and p else 'DIED',p,q,flush=True)
        if p!=q:start()
    prefs(key%'test');size(*OPEN);start(16);folds('1-library');print('FOLD on first shelf',bool(find('Iron Orchard')));tap('Fantasy and folklore',wait=2);folds('1b-second');print('FOLD on second shelf',bool(find('Moth Court')));tap('Heroes and space',wait=2)
    tap('Iron Orchard',wait=2);folds('2-held')
    tap('All issues',wait=3);folds('3-issues');back(2);tap('Stores',wait=3);folds('4-stores')
    tap('Ink &amp; Staple, .*?',wait=3)
    if find('Go in'):tap('Go in',wait=4)
    folds('5-wall');tap('Cactus Kid.*?',wait=3);folds('6-wall-held');tap('New issues',wait=3);folds('7-new')
def gfx(name,fn):
    sh(f'dumpsys gfxinfo {P} reset');fn();o=sh(f'dumpsys gfxinfo {P}')
    g=lambda k:(re.findall(k+r':\s*([\d.]+)',o) or ['?'])[0]
    R['frames'][name]={k:g(k) for k in ('Total frames rendered','Janky frames','50th percentile','90th percentile','95th percentile','99th percentile','Number Missed Vsync','Number Slow UI thread')};print('GFX',name,R['frames'][name],flush=True)
def mem(name):
    o=sh(f'dumpsys meminfo {P}');g=lambda k:int((re.findall(k+r':?\s+(\d+)',o) or ['0'])[0])
    R['mem'][name]={k:g(k) for k in ('TOTAL PSS','Java Heap','Native Heap','Graphics','Activities','Views')};print('MEM',name,R['mem'][name],flush=True)
if MODE=='perf':
    R={'frames':{},'mem':{},'start':{}}
    sh(f'am force-stop {P}')
    for q in('','-wal','-shm'):S.run(['adb','pull',f'{D}/databases/tachiyomi.db{q}','big.db'+q],capture_output=True)
    c=sqlite3.connect('big.db');mc=c.execute('select max(id) from manga').fetchone()[0];cc=c.execute('select max(id) from chapter').fetchone()[0]
    names=lambda t:[r[1] for r in c.execute(f'pragma table_info({t})')]
    mn,cn,hn=names('manga'),names('chapter'),names('history');base=c.execute('select * from manga where id<=14').fetchall();ch={m[0]:c.execute('select * from chapter where manga_id=?',(m[0],)).fetchall() for m in base};hi={r[hn.index('chapter_id')]:r for r in c.execute('select * from history')}
    for k in range(28):
        for m in base:
            mc+=1;m2=list(m);m2[0]=mc;m2[mn.index('remote_url')]+=f' v{k}';m2[mn.index('remote_title')]=m[mn.index('remote_title')].split(' (')[0]+f' Volume {k+2}';c.execute('insert into manga values(%s)'%','.join('?'*len(m2)),m2)
            for r in ch[m[0]]:
                cc+=1;r2=list(r);r2[0]=cc;r2[cn.index('manga_id')]=mc;r2[cn.index('remote_url')]+=f' v{k}';c.execute('insert into chapter values(%s)'%','.join('?'*len(r2)),r2)
                h=hi.get(r[0])
                if h and k<6:
                    h2=list(h);h2[0]=None
                    if 'manga_id' in hn:h2[hn.index('manga_id')]=mc
                    h2[hn.index('chapter_id')]=cc;h2[hn.index('read_at')]-=(k+1)*86400000*20;c.execute('insert into history values(%s)'%','.join('?'*len(h2)),h2)
    c.commit();print('BIG',c.execute('select count(*) from manga').fetchone(),c.execute('select count(*) from chapter').fetchone(),c.execute('select count(*) from history').fetchone(),flush=True);c.execute('pragma wal_checkpoint(TRUNCATE)');c.close()
    sh(f'rm -f {D}/databases/tachiyomi.db*');adb('push','big.db',f'{D}/databases/tachiyomi.db')
    prefs('');sh('settings put global animator_duration_scale 1');size(*OPEN);sh(f'cmd package compile -m speed-profile -f {P}');print(sh(f'dumpsys package dexopt | grep -A3 {P} | head -8'))
    def cold(tag,n=12):
        a=[];f=[]
        for _ in range(n):
            sh(f'am force-stop {P}');time.sleep(1.5);sh('logcat -c');o=sh(f'am start -W -n {P}/eu.kanade.tachiyomi.ui.main.MainActivity');m=re.search(r'TotalTime: (\d+)',o);a.append(int(m[1]) if m else -1);time.sleep(4)
            m=re.search(r'Fully drawn .*?: \+(?:(\d+)s)?(\d+)ms',sh('logcat -d'));f.append(int(m[1] or 0)*1000+int(m[2]) if m else -1)
        a.sort();R['start'][tag]={'first frame':a,'fully drawn':sorted(f)};print('START',tag,a,'full',sorted(f),flush=True)
    start(12);cold('open');size(*COVER);cold('cover');size(*OPEN);start(12)
    X=1900;fling=lambda n,up=True:[(sh(f'input swipe {X} 1450 {X} 450 120' if up else f'input swipe {X} 450 {X} 1450 120'),time.sleep(.6)) for _ in range(n)]
    shot('p-01-library');mem('library');gfx('library scroll',lambda:(fling(12),fling(6,False)));shot('p-02-scrolled');mem('library scrolled')
    start(8);gfx('take a comic',lambda:(tap('Moth Court'),tap('Iron Orchard'),tap('Ninth Bell')))
    gfx('open a series',lambda:(tap('All issues'),fling(4),back(2)));shot('p-03')
    tap('Stores',wait=4);gfx('stores',lambda:(fling(3),fling(3,False)));tap('Ink &amp; Staple, .*?',wait=2)
    if find('Go in'):tap('Go in',wait=4)
    gfx('wire wall',lambda:(fling(6),fling(3,False)));shot('p-04-wall');tap('New issues',wait=3);gfx('new issues',lambda:fling(5));shot('p-05-new');mem('after touring');tap('Library',wait=3)
    def foldtime(n=10):
        ts=[]
        for i in range(n):
            sh('logcat -c');sh('wm size %dx%d'%(COVER if i%2==0 else OPEN)[:2]);time.sleep(3)
            l=sh('logcat -d -b events -b main');ts.append(('wm_relaunch' in l or 'wm_on_create_called' in l))
        return ts
    gfx('fold ten times',lambda:R.__setitem__('fold recreates',foldtime()));print('FOLDS recreate',R['fold recreates'],flush=True);mem('after ten folds');size(*OPEN);time.sleep(3)
    start(8);tap('Moth Court',wait=2);shot('p-06-held');tap('Read #.*?',wait=8);shot('p-07-reader');mem('reader')
    gfx('turn ten pages',lambda:[(sh('input swipe 2200 900 300 900 180'),time.sleep(1.2)) for _ in range(10)]);shot('p-08-reader-later');mem('reader later')
    json.dump(R,open('out/perf.json','w'),indent=1)
print('ALIVE',alive())
l=sh('logcat -d -t 9000');open(f'out/crash-{MODE}.txt','w').write('\n'.join(q for q in l.split('\n') if re.search('AndroidRuntime|FATAL|foldchiyomi.*(E |Exception)|logcat.*rror',q))[:60000])
