#!/usr/bin/env bash
set -euo pipefail
python3 - <<'PY'
import subprocess,xml.etree.ElementTree as ET,re,time
pkg='za.co.tbzmike.pulseir'
def adb(*args): return subprocess.check_output(['adb',*args],text=True)
def shell(*args): return adb('shell',*args)
def xml():
 for _ in range(5):
  try:
   shell('uiautomator','dump','/sdcard/ir-ui.xml')
   return ET.fromstring(shell('cat','/sdcard/ir-ui.xml'))
  except Exception: time.sleep(1)
 raise AssertionError('UI not accessible')
def shown(root,needle):
 return any(needle.lower() in (n.attrib.get('text','')+' '+n.attrib.get('content-desc','')).lower() for n in root.iter('node'))
def wait_text(needle,tries=8):
 for _ in range(tries):
  root=xml()
  if shown(root,needle):return root
  time.sleep(1)
 print(ET.tostring(root,encoding='unicode'))
 raise AssertionError('Not found: '+needle)
def tap_node(n):
 a,b,c,d=map(int,re.findall(r'\d+',n.attrib['bounds'])); assert c>a and d>b
 shell('input','tap',str((a+c)//2),str((b+d)//2))
def tap_text(needle,exact=True):
 for _ in range(5):
  root=xml()
  for n in root.iter('node'):
   values=[n.attrib.get('text',''),n.attrib.get('content-desc','')]
   if any(v==needle if exact else needle.lower() in v.lower() for v in values) and n.attrib.get('clickable')=='true' and n.attrib.get('class')!='android.widget.EditText':
    print('Click',needle,n.attrib['bounds'],n.attrib.get('class'), n.attrib.get('text'));tap_node(n); time.sleep(2); return
  shell('input','swipe','500','1800','500','700','300');time.sleep(1)
 print(ET.tostring(root,encoding='unicode'))
 raise AssertionError('Not tappable: '+needle)
def search(value):
 root=xml()
 for n in root.iter('node'):
  if n.attrib.get('class')=='android.widget.EditText':
   tap_node(n);shell('input','text',value);time.sleep(1);shell('input','keyevent','4');time.sleep(1);return
 raise AssertionError('Search field unavailable')
def route(target):
 shell('am','force-stop',pkg)
 shell('am','start','-W','-a','android.intent.action.VIEW','-d','pulseir://'+target,'-n',pkg+'/.Routes')
 time.sleep(3)
shell('wm','size','1080x2400');shell('wm','density','420')
print(adb('install','-g','baseline.apk').strip())
route('profile/103')
wait_text('HLF-20R')
tap_text('Save')
wait_text('Save remote')
print('Before save UI:', [(n.attrib.get('text'),n.attrib.get('bounds'),n.attrib.get('clickable')) for n in xml().iter('node') if n.attrib.get('text')])
tap_text('Save remote')
print('After save UI:', [(n.attrib.get('text'),n.attrib.get('bounds'),n.attrib.get('clickable')) for n in xml().iter('node') if n.attrib.get('text')])
time.sleep(3)
route('feature/Saved')
wait_text('Logik Air conditioners')
print('Baseline signed 1.2.11 saved remote successfully')
print(adb('install','-r','candidate.apk').strip())
assert 'versionCode=16 ' in shell('dumpsys','package',pkg)
time.sleep(3)
print(shell('am','start','-W','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-n',pkg+'/.Main'))
time.sleep(4)
route('feature/Saved')
wait_text('Logik Air conditioners')
print('PASS: exact original-signed in-place upgrade preserved saved remote')
# Test saved-search field with a distinctive prefix and no click-to-open ambiguity.
search('Logik')
wait_text('Logik Air conditioners')
print('PASS: saved remote search retained exact ID')
route('feature/Find')
wait_text('What do you control?')
search('vacuum');tap_text('Vacuum cleaner')
wait_text('Choose a brand')
print('PASS: device search exposes real vacuum category')
route('feature/Find')
wait_text('What do you control?')
search('Lily');tap_text('Lily AC · Capture needed')
wait_text('No verified Lily IR waveform')
print('PASS: first chooser finds Lily capture guidance')

route('feature/Category6')
wait_text('Choose a brand')
search('Logik');tap_text('Logik')
wait_text('Compatibility trial')
search('YKR');wait_text('AUX')
print('PASS: actual Android WebView brand and model search list Logik compatibility trials')
for profile in [17305,17301,17302,17303,17304]:
 route('profile/'+str(profile))
 wait_text('Compatibility trial')
 print('PASS: exact named profile '+str(profile)+' opens with disclosure')
route('feature/Category6');wait_text('Choose a brand');search('Lily')
wait_text('No verified Lily IR waveform')
print('PASS: Lily search gives honest missing-profile guidance')
route('feature/Updates')
wait_text('1.2.12')
assert '12410' in shell('dumpsys','jobscheduler')
print('PASS: existing background update job and update screen')
PY
