import subprocess as S,sqlite3,time,os,re,zipfile,shutil,sys
P='app.foldchiyomi.foss';D=f'/data/data/{P}';os.makedirs('out',exist_ok=True)
def sh(c,t=120):
    r=S.run(['adb','shell',c],capture_output=True,text=True,timeout=t);return r.stdout+r.stderr
def adb(*a):print(a,S.run(['adb',*a],capture_output=True,text=True).stdout[-300:])
def launch():sh(f'am start -W -n {P}/eu.kanade.tachiyomi.ui.main.MainActivity')
def shot(n):
    open(f'out/{n}.png','wb').write(S.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout);print('shot',n)
def ui():
    sh('uiautomator dump /sdcard/u.xml');return sh('cat /sdcard/u.xml')
def tap(txt,last=False):
    x=ui();m=re.findall(r'(?:text|content-desc)="%s"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%txt,x)
    if not m:print('NOT FOUND',txt);return False
    a=list(map(int,m[-1 if last else 0]));sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}');time.sleep(3);return True
adb('root');time.sleep(4);adb('wait-for-device')
apk=[f for r,_,fs in os.walk('apk') for f in [os.path.join(r,x) for x in fs] if 'x86_64' in f][0]
adb('install','-r','-g',apk)
sh('settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0')
launch();time.sleep(12);shot('00-first-run')
sh(f'am force-stop {P}')
uid=sh(f'stat -c %u {D}').strip()
# database
for s in('','-wal','-shm'):S.run(['adb','pull',f'{D}/databases/tachiyomi.db{s}','.'],capture_output=True)
c=sqlite3.connect('tachiyomi.db');now=int(time.time()*1000);day=86400000
SER=[('Kite Season','kite','Ana Reyes',22,14,8),('Moth Court','moth','Ines Marlow',23,20,1),('Low Orbit Laundry','laundry','P. Osei',8,7,2),('Ninth Bell','bell','Tomas Vale',52,40,2),('Salt Hour','salt','June Ito',5,5,1),('Paper Tigers','tiger','R. Dhar',30,25,8),('Rain Station','rain','L. Moreau',3,3,1),('Noodle Cartographer','noodle','Bo Lindqvist',42,40,15),('Goodnight Signal','signal','M. Achterberg',17,17,2)]
cid=0
for i,(t,k,au,n,rd,nx) in enumerate(SER,1):
    c.execute('insert into manga values(?,0,?,?,?,?,?,?,1,?,0,?,?,?,0,0,?,?,28,0,1)',(i,t,t,au,au,'Every new moon, the moths of Harrow Lane hold a trial in the lamplight. This month they have summoned a night-shift tailor, and he has no idea what he is accused of.' if k=='moth' else 'A sample series.','Fantasy, Mystery, Courtroom, All ages',f'{D}/files/covers/{k}.png',b'{}',now-i*day,'',now-i*3600000,now+nx*day))
    for j in range(1,n+1):
        cid+=1;read=j<rd or (rd==n and j==n)
        c.execute('insert into chapter values(?,?,?,?,null,?,?,?,?,?,0,?,?)',(cid,i,f'{t}/Issue {j:02d}.cbz',f'Issue #{j}',j,now-(n-j)*7*day,n-j,b'{}',int(read),13 if j==rd and not read else 0,now-(n-j)*day-i*3600000))
        if j==rd:c.execute('insert into history values(?,?,?,?,60000)',(cid,i,cid,now-i*3600000))
c.commit();c.execute('pragma wal_checkpoint(TRUNCATE)');c.close()
sh(f'rm -f {D}/databases/tachiyomi.db*; mkdir -p {D}/files/covers "{D}/files/store/local/Kite Season"');adb('push','tachiyomi.db',f'{D}/databases/tachiyomi.db')
for f in os.listdir('ci/covers'):S.run(['adb','push','ci/covers/'+f,f'{D}/files/covers/{f}'],capture_output=True)
with zipfile.ZipFile('k.cbz','w') as z:
    z.write('ci/covers/kite.png','001.png')
    for q in range(2,33):z.write(f'ci/pages/p{14+(q-14)%4}.png',f'{q:03d}.png')
for q in(14,15):S.run(['adb','push','k.cbz',f'{D}/files/store/local/Kite Season/Issue {q}.cbz'],capture_output=True)
S.run(['adb','pull',f'{D}/shared_prefs/{P}_preferences.xml','p.xml'],capture_output=True)
x=open('p.xml').read() if os.path.exists('p.xml') else '<map></map>'
def prefs(extra):
    b=re.sub(r'\s*<boolean name="__APP_STATE_onboarding_complete"[^>]*>','',x)
    b=b.replace('</map>','<boolean name="__APP_STATE_onboarding_complete" value="true" /><string name="__APP_STATE_storage_dir">file://%s/files/store</string>%s</map>'%(D,extra)).replace('<map />','<map></map>')
    open('p2.xml','w').write(b);S.run(['adb','push','p2.xml',f'{D}/shared_prefs/{P}_preferences.xml'],capture_output=True)
    sh(f'chown -R {uid}:{uid} {D}/files {D}/databases {D}/shared_prefs; restorecon -RF {D}')
def size(w,h,d):sh(f'wm size {w}x{h}; wm density {d}');time.sleep(3)
def start():
    sh(f'am force-stop {P}');launch();time.sleep(9)
OPEN=(2448,1848,400);COVER=(1248,1972,440)
prefs('');sh('logcat -c')
size(*OPEN);start();shot('01-library-open')
tap('Updates',True);time.sleep(2);shot('02-updates-open')
for n,t in(('03-history','History'),('04-browse','Browse'),('05-more','More')):tap(t,True);shot(n+'-open')
tap('Library',True);tap('Moth Court');time.sleep(3);shot('06-series-open')
sh('input keyevent 4');time.sleep(2);tap('Resume');time.sleep(10);shot('07-reader-open')
sh('input tap 1224 924');time.sleep(3);shot('08-reader-menu-open');sh('input keyevent 4')
size(*COVER);start();shot('10-library-cover')
tap('Updates',True);shot('11-updates-cover')
tap('Library',True);tap('Moth Court');time.sleep(2);shot('12-series-cover')
sh('input keyevent 4');time.sleep(2);tap('Resume');time.sleep(8);sh('input tap 624 986');time.sleep(3);shot('13-reader-menu-cover')
prefs('<string name="pref_theme_mode_key">DARK</string>');size(*OPEN);start();shot('20-library-dark')
tap('Moth Court');time.sleep(2);shot('21-series-dark')
prefs('');size(*OPEN);start();tap('Updates',True);size(*COVER);time.sleep(4);shot('31-folded-live-cover')
size(*OPEN);time.sleep(4);tap('Library',True);shot('32-unfolded-live-open')
sh('input swipe 1500 600 1500 600 1200');time.sleep(3);shot('33-selection-open')
size(*COVER);time.sleep(4);shot('34-selection-cover')
size(*OPEN);start();tap('Resume');time.sleep(8);sh('input tap 1224 924');time.sleep(3);tap('Bubble zoom');time.sleep(1);shot('35-bubble-off-open')
sh(f'am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:{P}');time.sleep(5);shot('36-icon-first')
log=sh('logcat -d -t 6000');open('out/crash.txt','w').write('\n'.join(l for l in log.split('\n') if re.search('AndroidRuntime|FATAL|foldchiyomi.*(E |Exception)|logcat.*rror',l))[:60000])
