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
print('ALIVE',alive())
l=sh('logcat -d -t 9000');open(f'out/crash-{MODE}.txt','w').write('\n'.join(q for q in l.split('\n') if re.search('AndroidRuntime|FATAL|foldchiyomi.*(E |Exception)|logcat.*rror',q))[:60000])
