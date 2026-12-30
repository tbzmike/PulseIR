"""Public verification harness only: actual signed APK install/upgrade and user UI routes.
No IR emissions asserted; emulator never acts as a physical IR emitter.
"""
import re, subprocess,time,xml.etree.ElementTree as ET
P='za.co.tbzmike.pulseir'
def adb(*argv):
 return subprocess.check_output(['adb',*argv],text=True,stderr=subprocess.STDOUT)
def shell(*argv):return adb('shell',*argv)
def launch(route):
 print('route',route,flush=True)
 shell('am','start','-W','-a','android.intent.action.VIEW','-d','pulseir://'+route,'-n',P+'/.Routes')
 time.sleep(1.5)
def nodes():
 for i in range(3):
  try:
   shell('uiautomator','dump','/sdcard/tebza.xml')
   return list(ET.fromstring(adb('exec-out','cat','/sdcard/tebza.xml')).iter('node'))
  except Exception:
   time.sleep(1)
 raise AssertionError('Could not read Android UI tree')
def match(n,txt,partial=False,kind=None):
 if kind and kind not in n.get('class',''):return False
 values=(n.get('text',''),n.get('content-desc',''))
 return any(txt in s if partial else s==txt for s in values)
def coords(n):
 vals=list(map(int,re.findall(r'\d+',n.get('bounds',''))));return ((vals[0]+vals[2])//2,(vals[1]+vals[3])//2)
def show(tree):print([(n.get('text'),n.get('content-desc'),n.get('class')) for n in tree if n.get('text') or n.get('content-desc')],flush=True)
def find(txt,partial=False,kind=None,scroll=False,attempts=8):
 last=[]
 for i in range(attempts):
  last=nodes();a=[n for n in last if match(n,txt,partial,kind)]
  if a:return a[0]
  if scroll:
   size=shell('wm','size');w,h=map(int,re.findall(r'(\d+)x(\d+)',size)[-1]);shell('input','swipe',str(w//2),str(h*3//4),str(w//2),str(h//3),'350')
  time.sleep(.4)
 show(last);raise AssertionError(f'Android UI missing {txt!r}')
def tap(txt,partial=False,kind=None,scroll=False):
 n=find(txt,partial,kind,scroll);x,y=coords(n);shell('input','tap',str(x),str(y));time.sleep(.35);return n
def button(txt,partial=False,scroll=False):return tap(txt,partial,'Button',scroll)
def shortcuts():
 out=shell('dumpsys','shortcut')
 matches=set(re.findall(r'remote-([0-9]{10,20}|scene-[a-f0-9-]+)',out))
 return matches
def verify_version(n):
 p=shell('dumpsys','package',P);assert f'versionName={n}' in p,p[-1000:]
def assert_job():
 assert P in shell('dumpsys','jobscheduler')
print(adb('install','-g','baseline.apk'),flush=True)
verify_version('1.2.12')
shell('pm','grant',P,'android.permission.POST_NOTIFICATIONS')
launch('profile/1746')
button('Save')
button('Save remote',scroll=True)
find('Save another device with these codes',partial=True)
saved=[x for x in shortcuts() if x.isdigit()]
assert len(saved)==1,saved
remote_id=saved[0]
print('Old saved shortcut',remote_id,flush=True)
# Record two commands in old release; recording only stores commands.
launch('feature/Saved')
button('Record a scene',scroll=True)
button('Power');button('Mute')
button('Finish')
for i in range(8):
 scenes=[x for x in shortcuts() if x.startswith('scene-')]
 if scenes:break
 time.sleep(1)
assert scenes,shortcuts();scene_id=scenes[0]
print('Old scene shortcut',scene_id,flush=True)
print(adb('install','-r','candidate.apk'),flush=True)
verify_version('1.2.13');assert_job()
launch('open/'+remote_id)
find('Save another device with these codes',partial=True)
button('Customize buttons')
find('Quick buttons',partial=True)
# Use search to narrow to one editable control and check native UI path.
search=find('Find original button or label',partial=True,kind='EditText',scroll=True)
x,y=coords(search);shell('input','tap',str(x),str(y));shell('input','text','Power')
time.sleep(.6)
label=find('Label for Power',partial=True,kind='EditText',scroll=True)
x,y=coords(label);shell('input','tap',str(x),str(y));shell('input','text','TestPower')
# Back dismisses IME only when shown.
if re.search(r'mInputShown=true|mIsInputViewShown=true',shell('dumpsys','input_method')):shell('input','keyevent','4')
button('Add to quick buttons',partial=True,scroll=True)
button('Save customization',scroll=True)
find('TestPower',partial=True,kind='Button',scroll=True)
launch('open/'+remote_id)
find('TestPower',partial=True,kind='Button',scroll=True)
assert remote_id in shortcuts()
# Review the exact old scene, with existing ID, and edit its timing.
launch('open/'+scene_id)
find('2 commands',partial=True)
find('Play scene',partial=True,kind='Button',scroll=True)
button('Edit commands & timing',scroll=True)
find('Edit scene',partial=True)
find('Wait after this command',partial=True)
button('Save scene',scroll=True)
find('2 commands',partial=True)
assert scene_id in shortcuts()
# The no-emitter platform explicitly disables guided transmission and does not fake response.
launch('feature/Category0')
button('Samsung',partial=True,scroll=True)
button('Guided match',partial=True,scroll=True)
find('Guided match',partial=True)
find('No IR emitter detected',partial=True,scroll=True)
n=find('Send selected command',kind='Button',scroll=True)
assert n.get('enabled')=='false',n.attrib
# Existing update page/version, permission and daily job.
launch('feature/Updates');find('1.2.13',partial=True)
find('Automatic update alerts',partial=True,scroll=True)
assert_job()
print('PASSED signed upgrade, persisted exact saved remote and scene shortcut IDs, native customization and guided no-emitter response, existing updater and scheduled background job.',flush=True)
