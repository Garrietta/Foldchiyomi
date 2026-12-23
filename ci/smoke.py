import subprocess as S,time,os
os.makedirs('out',exist_ok=True)
A=lambda *a:S.run(['adb',*a],capture_output=True,text=True).stdout
A('root');time.sleep(3)
def apk(d):return [os.path.join(r,x) for r,_,f in os.walk(d) for x in f if 'x86_64' in x][0]
for d in('apk-clean','apk-beside'):print(d,A('install','-g',apk(d)))
A('shell','wm','size','1248x1972');A('shell','wm','density','420');A('shell','cmd','uimode','night','yes')
for p in('app.foldchiyomi.foss','app.foldchiyomi.overnight'):
    A('logcat','-c');A('shell','monkey','-p',p,'-c','android.intent.category.LAUNCHER','1');time.sleep(14)
    print('ALIVE',p,A('shell','pidof',p).strip());open(f'out/{p}.png','wb').write(S.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
    print([l for l in A('logcat','-d').split('\n') if 'FATAL' in l or 'AndroidRuntime: java' in l][:6])
print(A('shell','pm','list','packages','foldchiyomi'))
