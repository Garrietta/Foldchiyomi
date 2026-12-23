"""Installs an older release from GitHub and lets the app update itself to the newest one."""
import subprocess as S,time,re,sys,os,glob
P='app.foldchiyomi.foss';D=f'/data/data/{P}';os.makedirs('out',exist_ok=True)
def sh(c,t=180):
    r=S.run(['adb','shell',c],capture_output=True,text=True,timeout=t);return r.stdout+r.stderr
def adb(*a):r=S.run(['adb',*a],capture_output=True,text=True);print(a,(r.stdout+r.stderr)[-300:],flush=True)
def shot(n):open(f'out/{n}.png','wb').write(S.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout);print('shot',n,flush=True)
def ui():sh('uiautomator dump /sdcard/u.xml');return sh('cat /sdcard/u.xml')
def texts(x=None):return [t for t in re.findall(r'(?:text|content-desc)="([^"]+)"',x or ui())]
def find(t,x=None):return re.findall(r'(?:text|content-desc)="(?:%s)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%t,x or ui())
def tap(t,wait=2,last=False):
    m=find(t)
    if not m:print('NOT FOUND',t,texts()[:40],flush=True);return False
    a=list(map(int,m[-1 if last else 0]));sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}');time.sleep(wait);return True
def pkg():
    o=sh(f'dumpsys package {P}');return re.findall(r'(?:lastUpdateTime|versionName|primaryCpuAbi|signatures|firstInstallTime)=.*',o)
adb('root');time.sleep(4);adb('wait-for-device')
old=glob.glob('old/*universal.apk')[0];print('OLD',old)
adb('install','-g',old)
sh('settings put global hide_error_dialogs 1; settings put system accelerometer_rotation 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put secure immersive_mode_confirmations confirmed; cmd uimode night yes; cmd overlay enable com.android.internal.systemui.navbar.gestural')
start=lambda:sh(f'am start -W -n {P}/eu.kanade.tachiyomi.ui.main.MainActivity')
sh('settings put global airplane_mode_on 0');sh('svc wifi disable; svc data disable')
start();time.sleep(12);sh('pm disable-user --user 0 com.google.android.apps.nexuslauncher');sh(f'am force-stop {P}')
uid=sh(f'stat -c %u {D}').strip();S.run(['adb','pull',f'{D}/shared_prefs/{P}_preferences.xml','p.xml'],capture_output=True)
b=open('p.xml').read() if os.path.exists('p.xml') else '<map></map>'
b=re.sub(r'\s*<boolean name="__APP_STATE_onboarding_complete"[^>]*>','',b).replace('<map />','<map></map>').replace('</map>','<boolean name="__APP_STATE_onboarding_complete" value="true" /></map>')
open('p2.xml','w').write(b);adb('push','p2.xml',f'{D}/shared_prefs/{P}_preferences.xml');sh(f'mkdir -p {D}/files; echo kept > {D}/files/marker.txt; chown -R {uid}:{uid} {D}/files {D}/shared_prefs; restorecon -RF {D}')
sh('wm size 1248x1972; wm density 420');time.sleep(3)
print('BEFORE',pkg(),flush=True)
sh('svc wifi enable; svc data enable');time.sleep(12);sh('logcat -c')
start();time.sleep(9);shot('u-01-first-start');print('PROMPT',texts()[:30],flush=True)
asked=bool(find('Update'))
if asked:
    tap('Not now');time.sleep(1);shot('u-02-later')
    print('DOCK',[t for t in texts() if t.startswith('More')],flush=True)
tap('More.*?',wait=2,last=True);shot('u-03-more');print('MORE',texts()[:12],flush=True)
sh(f'am force-stop {P}');start();time.sleep(9);print('ASKED TWICE' if find('Update') else 'NOT ASKED AGAIN',flush=True);shot('u-04-second-start')
tap('More.*?',last=True);tap('There’s a new version',wait=2);shot('u-05-update')
if tap('Update',wait=1):
    for q in range(60):
        x=ui();t=texts(x)
        if q in(0,2):shot(f'u-06-downloading-{q}');print('DOWNLOADING',[z for z in t if '%' in z],flush=True)
        if 'packageinstaller' in x or 'com.android.settings' in x or find('Retry',x):break
        time.sleep(1)
    print('AFTER DOWNLOAD',q,texts()[:20],flush=True);shot('u-07-android')
    if tap('Settings',wait=2):
        shot('u-08-allow');tap('Allow from this source',wait=3)
        for _ in range(4):
            if not find('Install unknown apps'):break
            tap('Navigate up',wait=3)
        shot('u-09-back')
        print('BACK',texts()[:20],flush=True)
        if find('Install') and 'packageinstaller' not in ui():tap('Install',wait=3)
    shot('u-10-ask');print('ASK',texts()[:20],flush=True)
    tap('Update|Install',wait=2)
    for q in range(40):
        t=texts()
        if any(z in t for z in('Open','Done')) or any('not installed' in z for z in t):break
        time.sleep(1)
    shot('u-11-installed');print('INSTALLED',t[:20],flush=True)
    print('AFTER',pkg(),sh(f'cat {D}/files/marker.txt').strip(),flush=True)
    tap('Open',wait=9);shot('u-12-new');print('NEW',texts()[:20],flush=True)
    tap('More.*?',last=True);shot('u-13-more');print('MORE AFTER',texts()[:14],flush=True)
    sh('input swipe 600 1200 600 500 200');time.sleep(1);tap('About',wait=3);shot('u-14-about');print('ABOUT',texts()[:20],flush=True);tap('Check for updates',wait=5);shot('u-15-newest')
l=sh('logcat -d -t 9000');open('out/crash-update.txt','w').write('\n'.join(q for q in l.split('\n') if re.search('AndroidRuntime: (FATAL|\tat|java|kotlin|Caused)|foldchiyomi.*(E |Exception)|PackageInstaller|INSTALL_',q))[:60000])
