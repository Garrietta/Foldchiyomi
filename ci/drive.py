import subprocess as S,sqlite3,time,os,re,json,threading,sys
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
P='app.foldchiyomi.foss';D=f'/data/data/{P}';os.makedirs('out',exist_ok=True)
MODE=sys.argv[1] if len(sys.argv)>1 else 'all';TAG=sys.argv[2] if len(sys.argv)>2 else ''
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
apk=[f for r,_,fs in os.walk('apk'+TAG) for f in [os.path.join(r,x) for x in fs] if 'x86_64' in f][0]
adb('uninstall',P);adb('install','-r','-g',apk)
sh('settings put global hide_error_dialogs 1; settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; cmd uimode night yes; cmd overlay enable com.android.internal.systemui.navbar.gestural')
launch();time.sleep(12);sh('pm disable-user --user 0 com.google.android.apps.nexuslauncher')
sh(f'am force-stop {P}');uid=sh(f'stat -c %u {D}').strip()
data=json.load(open('ci/data.json'));B=data['B'];LIB=data['LIB'];M={b['id']:b for b in B}
title=lambda b:b['t']+(f" ({b['y']}-)" if b['on'] else f" ({b['y']})")
cov=lambda b:f'{D}/files/covers/{b["id"]}.jpg'
STORES=[(1001,'Splash Page'),(1002,'Panel House'),(1003,'Ink & Staple'),(1004,'Longbox Local'),(1005,'Midnight Comics'),(1006,'Paper Route')]
SRC=lambda i:1003 if MODE in('guard','moody') and i%3 else STORES[i%6][0]
SITE=dict(site='http://10.0.2.2:8098') if MODE in('guard','moody','keep') else {}
json.dump([dict(id=i,name=n,**(SITE if i==1003 else {}),comics=[dict(t=title(b),by=b['w'],blurb=b['blurb'],tags=b['tags'],status=1 if b['on'] else 2,cover=cov(b),n=b['n']) for b in (B[k*4:]+B[:k*4])]) for k,(i,n) in enumerate(STORES)],open('stores.json','w'))
for s in('','-wal','-shm'):S.run(['adb','pull',f'{D}/databases/tachiyomi.db{s}','.'],capture_output=True)
c=sqlite3.connect('tachiyomi.db');now=int(time.time()*1000);day=86400000;cid=0
for i,k in enumerate(LIB,1):
    b=M[k];src=SRC(i);t=title(b);n=b['n']-(MODE in('guard','moody'));rd=min(b['done'],n)
    c.execute('insert into manga values(?,?,?,?,?,?,?,?,?,?,0,?,?,?,0,0,?,?,28,0,1)',(i,src,'/'+t,t,b['w'],b['a'],b['blurb'],b['tags'],1 if b['on'] else 2,cov(b),b'{}',now-(40+i)*day,'',now-i*3600000,now+i*day))
    for j in range(1,n+1):
        cid+=1;read=j<=rd;pg=b['page'] if j==rd+1 else 0
        c.execute('insert into chapter values(?,?,?,?,null,?,?,?,?,?,0,?,?)',(cid,i,f'/{t}/{j}',f'#{j}',j,now-(n-j)*30*day-5*day,n-j,b'{}',int(read),pg,now-(i%5)*day-(0 if i%4==0 and n-j<3 else (n-j)*30*day)-i*60000))
        if (j==rd and rd) or pg:c.execute('insert or replace into history values(?,?,?,?,60000)',(cid,i,cid,now-i*3600000-(1000 if j==rd else 0)))
GUARDED=c.execute('select count(*) from manga where source_id=1003').fetchone()[0] if MODE in('guard','moody') else 0
if MODE=='keep':
    # Sorted already, and wrongly: the Storm comics are in two boxes
    for q,(n,ids) in enumerate((('Storm',(1,2,3,4)),('More Marvel',(5,6,7,8,9,10)))):
        cat=c.execute('insert into category(name,`order`,flags) values(?,?,0)',(n,q)).lastrowid
        for m in ids:c.execute('insert into manga_category(manga_id,category_id) values(?,?)',(m,cat))
    F=lambda lead,family,pub='Marvel':dict(publisher=pub,lead=lead,family=family,year=2020)
    FACTS={1:F('Storm','Avengers'),2:F('Storm','Avengers'),3:F('Storm','Avengers'),4:F('Storm','Avengers'),5:F('The Storm','Storm'),6:F('Moth','Moth'),7:F('Incredible Storm','Incredible Storm'),8:F('Laundry','Laundry'),9:F('Vane','Space'),10:F('Rain','Rain')}
    PLACED=[str(m) for m in range(1,11)]
    # Read but not kept: 11 and 12 lately, 13 and 14 long ago
    c.execute('update manga set user_favorite_at=null where id>10')
    for m in(11,12,13,14):
        ch=c.execute('select id from chapter where manga_id=? limit 1',(m,)).fetchone()[0];c.execute('delete from history where manga_id=?',(m,))
        c.execute('insert into history values(?,?,?,?,60000)',(ch,m,ch,now-(m-9 if m<13 else m*7)*day))
LAST=dict(c.execute('select manga_id,max(id) from chapter group by manga_id').fetchall())
if MODE=='boxes':
    CATS=[('Spider-Man Collection',4),('Horror and the Supernatural',3),('Transformers',2),('Indie and Creator-Owned',2),('Star Wars',1),('X-Men',0)]
    m=1
    for q,(n,k) in enumerate(CATS):
        cat=c.execute('insert into category(name,`order`,flags) values(?,?,0)',(n,q)).lastrowid
        for _ in range(k):c.execute('insert into manga_category(manga_id,category_id) values(?,?)',(m,cat));m+=1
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
    print('FIRST START HAD SET IT','has_added_read_comics' in x,flush=True);b=re.sub(r'\s*<boolean name="__APP_STATE_(?:onboarding_complete|has_added_read_comics)"[^>]*>','',x)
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
        if len(log)<=BUSY[0]:
            time.sleep(.5);r=json.dumps({'error':{'code':503,'message':'This model is currently experiencing high demand.','status':'UNAVAILABLE'}}).encode();self.send_response(503)
        elif self.headers.get('x-goog-api-key')=='bad':
            r=json.dumps({'error':{'code':400,'message':'API key not valid. Please pass a valid API key.','status':'INVALID_ARGUMENT'}}).encode();self.send_response(400)
        else:
            t=q['contents'][0]['parts'][0]['text'];a=json.JSONDecoder().raw_decode(t[t.index('[{"number":1'):])[0]
            K=[('Cactus Kid','Storm','Elsewhere','Marvel'),('Storm Courier','Storm','Heroes','Marvel'),('Ninth Bell','Storm','Heroes','Marvel'),('Iron Orchard','Orchard','Heroes','Marvel'),('Noodle','Noodle','Heroes','Marvel'),('Moth|Bone|Salt','Moth','Horror','DC'),('Red Mer|Vesper|Low','Vane','Space','DC')]
            def fact(z):
                for pat,l,f,pu in K:
                    if re.search(pat,z['title']):return dict(number=z['number'],title=z['title'],publisher=pu,lead=l,family=f,year=2000+z['number'])
                return dict(number=z['number'],title=z['title'],publisher='Image',lead=z['title'],family=z['title'],year=0)
            ans={'comics':[fact(z) for z in a]}
            time.sleep(4);r=json.dumps({'candidates':[{'content':{'parts':[{'text':json.dumps(ans)}],'role':'model'},'finishReason':'STOP'}]}).encode();self.send_response(200)
        self.send_header('content-type','application/json');self.send_header('content-length',str(len(r)));self.end_headers();self.wfile.write(r)
BUSY=[int(os.environ.get('BUSY','0'))]
threading.Thread(target=ThreadingHTTPServer(('0.0.0.0',8099),G).serve_forever,daemon=True).start()
def me(k,x,y,w=0):sh(f'input motionevent {k} {int(x)} {int(y)}');time.sleep(w)
def pile(x=None):
    m=find('Go on reading .*?',x)
    return list(map(int,m[-1])) if m else None
def slide(name,to,then=None,away=False):
    p=pile()
    if not p:print('NO PILE',flush=True);return
    x,y=p[2]-40,(p[1]+p[3])//2;me('DOWN',x,y,.05);me('MOVE',x-30,y-30,.05)
    for q in range(1,9):me('MOVE',x+(to-x)*q/8,y-60-20*q)
    time.sleep(.8);shot(name)
    if then:me('MOVE',to,300,.6);shot(then)
    me('UP',to,300 if (then or away) else y-220,1.5)
def tour(k,open_):
    start(5);shot(f'{k}-01-library');time.sleep(12)
    p=pile();print('PILE',p,flush=True)
    if p:sh(f'input tap {p[0]+12} {(p[1]+p[3])//2}');time.sleep(1.2);shot(f'{k}-01a-pile-spread');back(1)
    slide(f'{k}-01b-pile-slide',1000 if open_ else 500,f'{k}-01c-pile-away')
    tap('Moth Court');shot(f'{k}-02-held')
    tap('More options',True);shot(f'{k}-03-menu');back()
    tap('All issues',wait=3);shot(f'{k}-04-issues');back(2)
    if not open_:back(1.5)
    tap('Stores');time.sleep(2);shot(f'{k}-06-stores')
    tap('Ink &amp; Staple, .*?')
    if find('Go in'):tap('Go in')
    time.sleep(3);shot(f'{k}-09-wall');tap('Cactus Kid.*?',wait=3);shot(f'{k}-10-wall-held');back()
    if open_:back()
    tap('New issues.*?');time.sleep(2);shot(f'{k}-15-new')
    X=1900 if open_ else 600
    sh(f'input swipe {X} 1400 {X} 500 300');time.sleep(1.5);shot(f'{k}-15a-new-down');sh(f'input swipe {X} 500 {X} 1700 300');time.sleep(1)
    tap('Ninth Bell.*?',wait=2);shot(f'{k}-15b-new-held');back()
    tap('New issues.*?');tap('View Upcoming.*?',wait=3);shot(f'{k}-15c-upcoming');back()
    tap('More');shot(f'{k}-16-more')
    if not open_:tap('History');shot(f'{k}-17-history');back()
    tap('Library');time.sleep(1);shot(f'{k}-18-library-after')
    tap('Salt Hour',long=True);shot(f'{k}-19-selection');back()
    tap('Search',wait=1.5);sh('input text moth');time.sleep(2.5);shot(f'{k}-20-search')
def read(k,open_):
    start(8);p=pile();print('PILE',p,flush=True)
    if p:sh(f'input tap {p[2]-40} {(p[1]+p[3])//2}')
    for q in (4,10,25,30):time.sleep(q);shot(f'{k}-30-reader-{q}')
    w,h=(OPEN if open_ else COVER)[:2]
    sh(f'input tap {w//2} {h//2}');time.sleep(2);shot(f'{k}-31-menu');sh(f'input tap {w//2} {h//2}');time.sleep(1)
    turn=lambda:sh(f'input swipe {w*3//4} {h//2} {w//5} {h//2} 200')
    turn();time.sleep(6);shot(f'{k}-32-next-page');back(3);shot(f'{k}-33-back-home')
    if find('More options'):back(1)
    sh(f"am start -n {P}/eu.kanade.tachiyomi.ui.reader.ReaderActivity --el manga 8 --el chapter {LAST[8]}");time.sleep(10)
    for q in range(18):
        turn();time.sleep(1.5)
        if q==11:shot(f'{k}-34-near-end')
        if find('Back to the shelf'):break
    time.sleep(2);shot(f'{k}-35-caught-up');print('TURNS',q,flush=True)
    m=find('Back to the shelf')
    if m:
        z=[t for t in re.findall(r'text="([^"]+)"',ui())];print('END',z,flush=True)
        sh(f'input tap {w*3//4 if open_ else w//4} {h//2 if open_ else h*3//5}');time.sleep(12);shot(f'{k}-36-went-on')
prefs('');sh('logcat -c')
def alive():return 'device' in S.run(['adb','get-state'],capture_output=True,text=True).stdout
key='<string name="__PRIVATE_gemini_api_key">%s</string>'
if MODE=='open':size(*OPEN);tour('open',True)
if MODE.startswith('probe'):
    size(*OPEN);start();shot(MODE+'-1');print('ALIVE1',alive());tap('Moth Court');shot(MODE+'-2');print('ALIVE2',alive());tap('Stores');shot(MODE+'-3');print('ALIVE3',alive());size(*COVER);start();shot(MODE+'-4');print('ALIVE4',alive())
if MODE=='cover':size(*COVER);tour('cover',False)
if MODE=='read':size(*OPEN);read('open',True);size(*COVER);read('cover',False)
if MODE=='boxes':
    def seen():x=ui();return re.findall(r'content-desc="([^"]*?, \d+ comics?)"',x),re.findall(r'text="(Library|Spider-Man Collection|Star Wars|Transformers|X-Men|Not sorted yet)"',x)
    for k,sz in (('cover',COVER),('open',OPEN)):
        size(*sz);start(9);shot(f'{k}-b0-boxes');print('BOXES',k,seen(),flush=True)
        m=find('Spider-Man Collection, .*?')
        if not m:print('NO BOX',flush=True);continue
        a=list(map(int,m[0]));X,Y=(a[0]+a[2])//2,(a[1]+a[3])//2
        S.run(['adb','shell','settings put global animator_duration_scale 6'],capture_output=True);start(8)
        sh(f'input tap {X} {Y}')
        for q in range(7):shot(f'{k}-b1-opening-{q}')
        time.sleep(4);shot(f'{k}-b2-open');print('OPEN',seen(),flush=True);sh('input keyevent 4')
        for q in range(4):shot(f'{k}-b3-closing-{q}')
        time.sleep(4);S.run(['adb','shell','settings put global animator_duration_scale 1'],capture_output=True);start(8);print('CLOSED',seen(),flush=True)
        t=time.time();tap('Transformers, .*?',wait=2);shot(f'{k}-b4-transformers');print('OPEN',seen(),flush=True)
        tap('Library',wait=2);print('AFTER BAR',seen(),flush=True)
        tap('X-Men, .*?',wait=2);shot(f'{k}-b5-empty');back(2);print('AFTER BACK',seen(),flush=True)
        tap('Not sorted yet, .*?',wait=2);shot(f'{k}-b6-unsorted');tap('Stores',wait=3);tap('Library.*?',last=True,wait=3);print('BACK FROM STORES',seen(),flush=True)
        back(2);print('AFTER BACK',seen(),flush=True)
        tap('Search',wait=1.5);shot(f'{k}-b7-search0');sh('input text o');time.sleep(3);shot(f'{k}-b7-search');back(1);back(2);print('AFTER SEARCH',seen(),flush=True)
        x=ui();tap('Star Wars, .*?',wait=2);x=ui();n=[v for v in re.findall(r'content-desc="([^"]+)"',x) if v not in('Library','Stores','Search','More options')];print('IN STAR WARS',n[:8],flush=True)
        shot(f'{k}-b8-starwars')
        size(*(OPEN if k=='cover' else COVER));time.sleep(3);print('FOLDED WHILE OPEN',seen(),flush=True);shot(f'{k}-b9-folded');back(2);print('AFTER BACK',seen(),flush=True);size(*sz)
if MODE=='roomy':
    def bar():
        x=ui();m=re.findall(r'<node[^>]*?content-desc="(Library|Stores|New issues|More)[^"]*"[^>]*?selected="(true|false)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x)
        return {n:(sel=='true',(int(a)+int(c))//2,(int(b)+int(d))//2,int(c)-int(a)) for n,sel,a,b,c,d in m}
    def at():return [n for n,v in bar().items() if v[0]]
    def go(n):b=bar();sh(f'input tap {b[n][1]} {b[n][2]}');time.sleep(2.5)
    def switch(k,name):
        go('More');tap('Settings',wait=2);tap('Appearance',wait=2.5);shot(f'{k}-{name}-setting')
        if not find('Recent comics next to the bar'):sh('input swipe 600 1500 600 700 300');time.sleep(1.5);shot(f'{k}-{name}-setting2')
        tap('Recent comics next to the bar',wait=1.5);shot(f'{k}-{name}-switched');back(1.5)
        if find('Appearance'):back(2)
    for k,sz in (('cover',COVER),('open',OPEN)):
        size(*sz);start(9);shot(f'{k}-r0-with');switch(k,'off')
        print('PILE after off',k,pile(),flush=True);b=bar();print('BAR',k,b,flush=True);shot(f'{k}-r1-more')
        for n in('New issues','Stores','Library'):go(n);shot(f'{k}-r2-{n[:3]}');print('AT',n,bar(),flush=True)
        b=bar();y=b['Library'][2];xs=[b[n][1] for n in('Library','Stores','New issues','More')]
        me('DOWN',xs[0]-60,y,.4);shot(f'{k}-r3-hold');me('MOVE',xs[1],y,.6);shot(f'{k}-r4-slide');me('MOVE',(xs[1]+xs[2])//2+10,y,.5);me('MOVE',xs[2],y,.6);shot(f'{k}-r5-slide');me('UP',xs[2],y,2)
        print('SLID to',at(),'want New issues',flush=True);shot(f'{k}-r6-after')
        b=bar();x=b['New issues'][1]+b['New issues'][3]//2-12;sh(f'input tap {x} {y}');time.sleep(2);print('TAP on the end of the name',at(),flush=True);back(1.5) if not bar() else None
        b=bar();sh(f'input tap {b["Library"][1]} {y}');time.sleep(2)
        for f in ('1.3',):
            sh(f'settings put system font_scale {f}');time.sleep(5);go('New issues');shot(f'{k}-r7-large-type');go('Library');sh('settings put system font_scale 1.0');time.sleep(4)
        start(6);shot(f'{k}-r8-restarted');print('PILE after restart',pile(),flush=True)
        switch(k,'on');go('Library');shot(f'{k}-r9-back');print('PILE after on',k,pile(),bar(),flush=True)
if MODE=='flick':
    def fresh():
        for _ in range(8):
            sh('rm -f /sdcard/u.xml');o=sh('uiautomator dump /sdcard/u.xml');x=sh('cat /sdcard/u.xml')
            if '<node' in x:return x
            time.sleep(1)
        print('NO DUMP',o,flush=True);return ''
    N=['Library','Stores','New issues','More']
    def state():
        x=fresh();m=re.findall(r'<node[^>]*?content-desc="(Library|Stores|New issues|More)[^"]*"[^>]*?selected="true"',x);o=[]
        for n in N:
            f=find(n+'.*?',x);b=max((list(map(int,q)) for q in f),key=lambda b:b[1]) if f else None;o.append(((b[0]+b[2])//2,(b[1]+b[3])//2) if b else None)
        return (N.index(m[0]) if m else None),o
    # Straight into the touchscreen, so that the times are the real ones however slow the app is
    import struct
    g=sh('getevent -pl');dev=mx=None
    for blk in re.split(r'add device \d+: ',g)[1:]:
        m=re.search(r'ABS_MT_POSITION_X.*?max (\d+)',blk);y=re.search(r'ABS_MT_POSITION_Y.*?max (\d+)',blk)
        if m and y and dev is None:dev=blk.split()[0];mx=(int(m[1]),int(y[1]));print('TOUCH',dev,mx,blk[:120].replace(chr(10),' '),flush=True)
    PW,PH=map(int,re.search(r'Physical size: (\d+)x(\d+)',sh('wm size')).groups())
    def raw(x,y,dx,moves,gap):
        LW,LH=cur[:2];f=min(PW/LW,PH/LH);ox,oy=(PW-LW*f)/2,(PH-LH*f)/2
        X=lambda v:int((ox+v*f)/PW*mx[0]);Y=lambda v:int((oy+v*f)/PH*mx[1])
        sx=int(dx*f/PW*mx[0])
        return sh(f'A=$(date +%s%N); /data/local/tmp/touch {dev} {X(x)} {Y(y)} {sx} {moves} {gap*1000}; echo $? $((($(date +%s%N)-A)/1000000))').strip()
    print(S.run('gcc -O2 -static -o touch ci/touch.c && adb push touch /data/local/tmp/touch && adb shell chmod 755 /data/local/tmp/touch',shell=True,capture_output=True,text=True),flush=True)
    for k,sz in (('open',OPEN),('cover',COVER)):
        size(*sz);cur=sz;start(9);good=0;n=0
        for d,ms in ((60,70),(45,40),(60,120),(90,90),(50,60),(60,70)):
            for step in (1,1,1,-1,-1,-1):
                i,p=state()
                if i is None or p[i] is None or not 0<=i+step<=3:print('SKIP',i,flush=True);continue
                px,py=p[i];took=raw(px,py,step*d,max(3,ms//8),8);time.sleep(1.5);j,_=state();n+=1;good+=j==i+step;print('TOOK',d,took,'ok' if j==i+step else 'miss',flush=True)
                if j!=i+step:print('MISS',k,d,ms,'took',took,N[i],'->',N[j] if j is not None else None,flush=True)
        print('FLICKS',k,good,'of',n,flush=True)
if MODE=='dock':
    NAMES=['Library','Stores.*?','New issues.*?','More']
    def spots():
        x=ui();o=[]
        for n in NAMES:
            m=find(n,x);b=max((list(map(int,q)) for q in m),key=lambda b:b[1]) if m else None;o.append(((b[0]+b[2])//2,(b[1]+b[3])//2) if b else None)
        return o
    def at():
        m=re.findall(r'<node[^>]*?content-desc="(Library|Stores|New issues|More)[^"]*"[^>]*?selected="true"',ui());return m
    def drag(a,b,shots=(),end=None,quick=False):
        me('DOWN',*a,0 if quick else .02)
        n=3 if quick else 8
        for q in range(1,n+1):
            me('MOVE',a[0]+(b[0]-a[0])*q/n,a[1]+(b[1]-a[1])*q/n,0 if quick else .03)
            if q in shots:time.sleep(.5);shot(shots[q])
        e=end or b
        if end:me('MOVE',*end,.6);shot(shots['end'])
        me('UP',*e,1.8)
    for k,sz in (('open',OPEN),('cover',COVER)):
        size(*sz);start(9);p=spots();print('DOCK',k,p,at(),flush=True)
        drag(p[0],p[2],{4:f'{k}-d1-between',8:f'{k}-d2-on-new-issues'});print('SLID to',at(),'want New issues',flush=True);shot(f'{k}-d3-after')
        p=spots();drag(p[2],p[3],{'end':f'{k}-d4-away'},end=(p[3][0],p[3][1]-420));print('AWAY',at(),'want New issues',flush=True)
        p=spots();sh(f'input swipe {p[2][0]} {p[2][1]} {p[2][0]-45} {p[2][1]} 40');time.sleep(2);print('FLICK left',at(),'want Stores',flush=True)
        p=spots();sh(f'input swipe {p[1][0]} {p[1][1]} {p[1][0]+60} {p[1][1]} 70');time.sleep(2);print('FLICK right',at(),'want New issues',flush=True)
        p=spots();sh(f'input swipe {p[2][0]} {p[2][1]} {p[2][0]+45} {p[2][1]} 700');time.sleep(2);print('SLOW and short',at(),'want New issues',flush=True)
        p=spots();sh(f'input tap {p[1][0]} {p[1][1]}');time.sleep(2);print('TAP',at(),'want Stores',flush=True)
        p=spots();me('DOWN',*p[1],.5);shot(f'{k}-d5-held');me('UP',*p[1],1.5);print('HELD',at(),'want Stores',flush=True)
        p=spots();sh(f'input tap {p[3][0]} {p[3][1]}');time.sleep(2);print('TAP',at(),'want More',flush=True);shot(f'{k}-d6-more')
        p=spots();drag(p[3],(p[0][0]-150,p[0][1]));print('PAST the end',at(),'want Library',flush=True)
if MODE in('guard','moody'):
    # My own pretend site: its page has a button, and only a browser that pressed it gets to see the comics
    KIND=['words'];TOKEN=['a'];HITS=[];T0=time.time()
    PAGE='''<html><head><title>%s</title><meta name=viewport content="width=device-width"></head><body style="font-family:sans-serif;padding:24px;background:#fff">%s</body></html>'''
    class Site(BaseHTTPRequestHandler):
        protocol_version='HTTP/1.1'
        def log_message(self,*a):pass
        def do_GET(self):
            if self.path.startswith('/hang'):time.sleep(50);return
            if not self.path.startswith('/comic'):self.send_response(404);self.send_header('content-length','0');self.end_headers();return
            cf=KIND[0]!='words';name='cf_clearance' if cf else 'pass';ok=f'{name}={TOKEN[0]}' in (self.headers.get('cookie') or '')
            if KIND[0]=='stale':ok='cf_clearance=' not in (self.headers.get('cookie') or '')
            if KIND[0]=='split':ok=bool(self.headers.get('upgrade-insecure-requests'))
            if KIND[0]=='first':ok=ok or sum(1 for h in HITS)>=2
            if KIND[0]=='one':ok=ok or 'ninth' not in self.path.lower()
            who='browser' if self.headers.get('upgrade-insecure-requests') else 'app';HITS.append((round(time.time()-T0,1),who,ok,self.path[7:27]))
            if ok:b=PAGE%('Ink and Staple','<h1>The comic</h1><p>%s</p>%s'%(self.path,'<img src=/hang.png>' if KIND[0]=='slow' else ''))
            else:
                go="document.cookie='%s=%s;path=/;max-age=9999';location.reload()"%(name,TOKEN[0])
                b=PAGE%('One moment','<h1>Are you a person?</h1><button style="width:100%%;height:46vh;font-size:28px" onclick="%s">I am a person</button>'%go+('<script>window._cf_chl_opt=1;%s</script>'%('setTimeout(()=>{%s},2500)'%go if KIND[0] in('auto','slow') else "setTimeout(()=>postMessage({source:'cloudflare-challenge',event:'interactiveBegin'},'*'),1200)") if cf else ''))
            b=b.encode();self.send_response(200 if ok or not cf else 403)
            if cf and not ok:self.send_header('cf-mitigated','challenge')
            self.send_header('content-type','text/html');self.send_header('content-length',str(len(b)));self.end_headers();self.wfile.write(b)
        def version_string(self):return 'cloudflare'
    threading.Thread(target=ThreadingHTTPServer(('0.0.0.0',8098),Site).serve_forever,daemon=True).start()
    def stores(at_once):
        st=json.load(open('stores.json'))
        for q in st:
            if q['id']==1003:q['atOnce']=at_once
        json.dump(st,open('stores2.json','w'));adb('push','stores2.json',f'{D}/files/test_sources.json');sh(f'chown {uid}:{uid} {D}/files/test_sources.json; restorecon -RF {D}/files/test_sources.json')
    def note():
        o=sh('dumpsys notification --noredact');return re.findall(r'android.title=String \((.*?)\)',o)
    def waiting():
        o=sh(f"grep -o 'site_checks\">[^<]*' {D}/shared_prefs/{P}_preferences.xml");return len(re.findall(r'\d+',o.split('comics')[-1])) if 'comics' in o else 0
    def top():return sh('dumpsys activity activities | grep -m1 topResumedActivity').strip()[-70:]
    def update():
        HITS.clear();tap('More options',True,wait=1.5);tap('Update library',wait=.5)
    def until(f,n=60):
        for q in range(n):
            if f():return q
            time.sleep(1)
        return None
    def hits():
        a=[h for h in HITS if h[1]=='app'];return dict(app=len(a),let_in=sum(h[2] for h in a),browser=sum(h[1]=='browser' for h in HITS),comics=len({h[3] for h in a if h[2]}),times=[h[0] for h in a][:14])
    def press():
        if not tap('I am a person',wait=1):sh('input tap %d %d'%(cur[0]//2,cur[1]//2))
    prefs('<set name="library_update_manga_restriction"></set><set name="library_update_restriction"></set>')
    print('GUARDED COMICS',GUARDED,flush=True)
    if MODE=='moody':
        cur=COVER;size(*COVER)
        for kind in('slow','stale','split'):
            KIND[0]=kind;TOKEN[0]=kind
            if kind!='stale':start(9)
            update()
            q=until(lambda:hits()['comics']>=GUARDED or kind=='split' and find('Open'),75);time.sleep(9)
            h=[x for x in HITS];print(kind.upper(),'after',q,hits(),'REFUSED',[(x[1],x[3]) for x in h if not x[2]],'WAITING',waiting(),'NOTES',note(),'SAID',bool(find('Open')),flush=True);shot('m-'+kind)
    else:
        for k,sz,kind in (('cover',COVER,'words'),('open',OPEN,'cf')):
            cur=sz;size(*sz);KIND[0]=kind;TOKEN[0]=k;start(9);update()
            print(k,'SAID after',until(lambda:find('Open')),'s',flush=True);shot(f'{k}-c1-said');print(k,'HITS',hits(),'WAITING',waiting(),flush=True)
            time.sleep(8);print(k,'LATER',hits(),'NOTES',note(),'WAITING',waiting(),flush=True)
            sh('cmd statusbar expand-notifications');time.sleep(2);shot(f'{k}-c2-notification')
            if k=='cover':
                sh('cmd statusbar collapse');time.sleep(1.5);start(3);print(k,'AFTER RESTART says',until(lambda:find('Open'),15),flush=True);shot(f'{k}-c3-restarted');tap('Open',wait=5)
            else:
                m=find('.*wants to check your browser first');tap('.*wants to check your browser first',True,wait=6)
            HITS.clear();print(k,'PAGE',top(),flush=True);shot(f'{k}-c4-page')
            tap('Go on updating',wait=.3);shot(f'{k}-c5-trying');until(lambda:find('It doesn.*'),20);shot(f'{k}-c6-not-yet');print(k,'NOT YET',bool(find('It doesn.*')),hits(),flush=True)
            HITS.clear();press();q=until(lambda:'WebView' not in top(),45);print(k,'CLOSED after',q,top(),flush=True);shot(f'{k}-c7-closed')
            q=until(lambda:hits()['comics']>=GUARDED,60);time.sleep(4);print(k,'ALL UPDATED after',q,hits(),'WAITING',waiting(),'NOTES',note(),flush=True);shot(f'{k}-c8-updated')
            # a single comic, with the site having changed its mind
            TOKEN[0]=k+'2';start(8);tap('Ninth Bell',wait=2);tap('All issues',wait=3);HITS.clear();w,h=sz[:2];x=w*3//4 if k=='open' else w//2
            sh(f'input swipe {x} {h//3} {x} {h*5//6} 500');print(k,'COMIC SAID after',until(lambda:find('Open'),25),hits(),flush=True);shot(f'{k}-c9-comic')
            tap('Open',wait=5);press();print(k,'COMIC CLOSED after',until(lambda:'WebView' not in top(),45),top(),flush=True);time.sleep(6);shot(f'{k}-c10-comic-after');print(k,'COMIC',hits(),'WAITING',waiting(),flush=True)
        # A check that goes through by itself, asked for four times at once: one look has to do for all
        cur=COVER;size(*COVER);sh(f'am force-stop {P}');stores(4);KIND[0]='auto';TOKEN[0]='auto';start(9);update()
        q=until(lambda:hits()['comics']>=GUARDED,90);time.sleep(3);print('AUTO after',q,hits(),'WAITING',waiting(),'SAID',bool(find('Open')),flush=True);shot('auto-c1')
        # The site says no for good, four at once: how often does it get asked?
        KIND[0]='cf';TOKEN[0]='never';start(6);update();until(lambda:find('Open'),60);time.sleep(6);print('NEVER',hits(),'WAITING',waiting(),flush=True)
        json.dump(HITS,open('out/hits.json','w'))
    if MODE=='keep':
        class Pics(BaseHTTPRequestHandler):
            def log_message(self,*a):pass
            def do_GET(self):
                b=open('ci/covers/'+sorted(os.listdir('ci/covers'))[len(self.path)%5],'rb').read() if self.path.startswith('/page') else b'<html>The comic</html>'
                self.send_response(200);self.send_header('content-type','image/jpeg' if self.path.startswith('/page') else 'text/html');self.send_header('content-length',str(len(b)));self.end_headers();self.wfile.write(b)
        threading.Thread(target=ThreadingHTTPServer(('0.0.0.0',8098),Pics).serve_forever,daemon=True).start()
        def state():
            for q in('','-wal','-shm'):
                if os.path.exists('now.db'+q):os.remove('now.db'+q)
                S.run(['adb','pull',f'{D}/databases/tachiyomi.db{q}','now.db'+q],capture_output=True)
            d=sqlite3.connect('now.db');o={}
            for t,cat in d.execute('select m.remote_title,(select group_concat(k.name) from manga_category x join category k on k._id=x.category_id where x.manga_id=m.id) from manga m where m.user_favorite_at is not null') if 'user_favorite_at' in str(d.execute('pragma table_info(manga)').fetchall()) and '_id' in str(d.execute('pragma table_info(category)').fetchall()) else d.execute('select m.remote_title,(select group_concat(k.name) from manga_category x join category k on k.id=x.category_id where x.manga_id=m.id) from manga m where m.user_favorite_at is not null'):o.setdefault(cat,[]).append(t.split(' (')[0])
            d.close();return o
        from xml.sax.saxutils import escape
        base=key%'test'+'<set name="__APP_STATE_gemini_placed">%s</set><string name="__APP_STATE_gemini_facts">%s</string>'%(''.join(f'<string>{q}</string>' for q in PLACED),escape(json.dumps(FACTS)))
        prefs(base);size(*COVER);print('BEFORE',state(),flush=True);start(3)
        for _ in range(25):
            if 'Vesper &amp; Vane' in str(state()) or 'Vesper' in str(state()):break
            time.sleep(1)
        time.sleep(12);print('AFTER START',state(),'ASKED',len(log),flush=True);shot('k-01-boxes');tap('Storm, .*?',wait=3);shot('k-02-storm');back(2)
        def labels():return [q for q in re.findall(r'(?:text|content-desc)="([^"]+)"',ui())][:40]
        def read_in_store(k,comic):
            tap('Stores.*?',wait=3);tap('Ink &amp; Staple, .*?',wait=3)
            if find('Go in'):tap('Go in',wait=4)
            tap(comic,wait=3);print(k,'HELD',labels(),flush=True);shot(f'{k}-held')
            for n in('Open','All issues','See all issues','See issues','Look inside','.*? issues'):
                if find(n):tap(n,wait=4);break
            print(k,'SERIES',labels(),flush=True);shot(f'{k}-series')
            m=find('(?:Read|Start|Resume)[^"]*')
            if not m:print('NOTHING TO READ',flush=True);return
            a=list(map(int,m[-1]));sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}')
            for q in range(4):time.sleep(.7);shot(f'{k}-reader-{q}')
            time.sleep(4);shot(f'{k}-reader-later');print(k,'READING',sh('dumpsys activity activities | grep -m1 topResumedActivity').strip()[-90:],state(),flush=True);back(3);shot(f'{k}-after');back(2);back(2)
        read_in_store('k-03','Cactus Kid.*?');time.sleep(12);print('AFTER READING',state(),'ASKED',len(log),flush=True)
        start(8);shot('k-04-library');tap('Storm, .*?',wait=3);shot('k-05-storm')
        prefs(base+'<boolean name="__APP_STATE_has_added_read_comics" value="true" />');size(*OPEN);start(9)
        time.sleep(12);tap('More',wait=2);tap('Incognito mode',wait=2);shot('k-06-private');tap('Library.*?',last=True,wait=2)
        n=str(state());print('PRIVATE',n,flush=True);read_in_store('k-06','(?!Cactus).*?Foxglove.*?');print('INCOGNITO changed it',n!=str(state()),flush=True)
        tap('More',wait=2);tap('Settings',wait=2);tap('Library',last=True,wait=2.5);sh('input swipe 1800 1500 1800 300 300');sh('input swipe 1800 1500 1800 300 300');time.sleep(1.5);shot('k-07-setting')
def boxes_():return re.findall(r'content-desc="([^"]*?, \d+ comics?)"',ui())
if MODE=='gemini':
    # Busy for the first six questions: the fallbacks and one more round have to get through it
    BUSY[0]=6;prefs(key%'test');size(*COVER);start(6);shot('g-01-sorting')
    for _ in range(30):
        if find('Undo'):break
        time.sleep(1)
    shot('g-02-sorted');print('SORTED',boxes_(),[l['path'].split('/')[-1] for l in log],flush=True)
    tap('Undo',wait=3);shot('g-03-undone');print('UNDONE',boxes_(),flush=True);time.sleep(4)
    # Busy for longer than anyone waits: it says so once, and goes on by itself a minute later
    n=len(log);BUSY[0]=n+16;tap('More options',True,wait=1.5);tap('Sort with Gemini',wait=5);shot('g-04-again')
    for _ in range(90):
        if find('.*goes on by itself.*'):break
        time.sleep(1)
    shot('g-05-busy');print('BUSY SAID',bool(find('.*goes on by itself.*')),len(log)-n,flush=True)
    t=time.time()
    for _ in range(100):
        if any('Heroes' in b for b in boxes_()):break
        time.sleep(1)
    shot('g-06-went-on');print('WENT ON',int(time.time()-t),boxes_(),len(log)-n,flush=True)
    n=len(log);tap('Stores');tap('Ink &amp; Staple, .*?',wait=3)
    if find('Go in'):tap('Go in',wait=4)
    tap('Cactus Kid.*?',wait=3);tap('Add to library',wait=2);time.sleep(16);back(1.5);back(1.5);tap('Library',wait=2);print('NEW ONE',boxes_(),len(log)-n,flush=True);shot('g-07-new-one')
    sh(f'am force-stop {P}');start(12);print('RESTARTED',boxes_(),len(log)-n,flush=True)
    tap('More options',True,wait=1.5);tap('Settings',wait=3);shot('g-08-settings')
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
def cpu():
    i=sh(f'pidof {P}').split();t=sh(f'cat /proc/{i[0] if i else 0}/stat').rsplit(')',1)[-1].split();return (int(t[11])+int(t[12]))*10 if len(t)>12 else 0
def gfx(name,fn):
    sh(f'dumpsys gfxinfo {P} reset');b=cpu();fn();R.setdefault('cpu ms',{})[name]=cpu()-b;o=sh(f'dumpsys gfxinfo {P}')
    g=lambda k:(re.findall(k+r':\s*([\d.]+)',o) or ['?'])[0]
    R['frames'][name]={k:g(k) for k in ('Total frames rendered','Janky frames','50th percentile','90th percentile','95th percentile','99th percentile','Number Missed Vsync','Number Slow UI thread')};print('GFX',name,R['frames'][name],'CPU',R['cpu ms'][name],flush=True);json.dump(R,open(f'out/perf{TAG}.json','w'),indent=1)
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
    start(8);gfx('take a comic',lambda:(tap('Foxglove'),tap('Bonewhite'),tap('Foxglove')))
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
    start(8);tap('Foxglove',wait=2);shot('p-06-held');tap('Read #.*?',wait=8);shot('p-07-reader');mem('reader')
    gfx('turn ten pages',lambda:[(sh('input swipe 2200 900 300 900 180'),time.sleep(1.2)) for _ in range(10)]);shot('p-08-reader-later');mem('reader later')
    json.dump(R,open(f'out/perf{TAG}.json','w'),indent=1)
print('ALIVE',alive())
l=sh('logcat -d -t 9000');open(f'out/crash-{MODE}.txt','w').write('\n'.join(q for q in l.split('\n') if re.search('AndroidRuntime|FATAL|foldchiyomi.*(E |Exception)|logcat.*rror',q))[:60000])
