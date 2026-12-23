import subprocess as S,time,os,re
os.makedirs('out',exist_ok=True)
A=lambda *a:S.run(['adb',*a],capture_output=True,text=True).stdout
A('root');time.sleep(3);P='app.foldchiyomi.foss'
apk=lambda d:[os.path.join(r,x) for r,_,f in os.walk(d) for x in f if 'x86_64' in x][0]
for d in('apk-before','apk-clean'):
    A('uninstall',P);A('install','-g',apk(d));A('shell','wm','density','420');A('shell','wm','size','2448x1848')
    A('shell','monkey','-p',P,'-c','android.intent.category.LAUNCHER','1');time.sleep(14);n=[];pid=A('shell','pidof',P).strip()
    for i in range(10):
        A('logcat','-c');A('shell','wm','size','1248x1972' if i%2==0 else '2448x1848');time.sleep(4)
        l=[x for x in A('logcat','-d','-b','events').split('\n') if 'foldchiyomi' in x and re.search('wm_relaunch|wm_on_create_called|wm_on_destroy_called',x)];n.append(len(l))
        if i==0:print('\n'.join(x[-170:] for x in l))
    print('RESTARTS',d,n,'same process',pid==A('shell','pidof',P).strip(),flush=True)
