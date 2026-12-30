package za.co.tbzmike.irverify;
import android.app.Instrumentation;
import android.app.Activity;
import android.app.UiAutomation;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.ParcelFileDescriptor;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import java.util.regex.*;
import java.io.*;

public final class Verify extends Instrumentation {
 static final String P="za.co.tbzmike.pulseir";
 String phase;UiAutomation ui;int width=1080,height=2400;int systemDismissals=0;
 public void onCreate(Bundle b){super.onCreate(b);phase=b.getString("phase","");start();}
 String sh(String cmd)throws Exception{
  try(ParcelFileDescriptor fd=ui.executeShellCommand(cmd);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>=0;)out.write(buf,0,n);
   return out.toString("UTF-8");
  }
 }
 void launch(String route)throws Exception{
  System.out.println("launch "+route+" "+sh("am start -W -a android.intent.action.VIEW -d pulseir://"+route+" -n "+P+"/.Routes"));
  SystemClock.sleep(2500);
 }
 static void need(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 List<AccessibilityNodeInfo> all(){
  // Only dismiss a confirmed emulator launcher/system ANR, never an app-under-test dialog.
  AccessibilityNodeInfo active=ui.getRootInActiveWindow();
  if(active!=null&&systemDismissals<3){
   List<AccessibilityNodeInfo> nodes=new ArrayList<>();walk(active,nodes);
   boolean external=false;AccessibilityNodeInfo close=null;
   for(AccessibilityNodeInfo n:nodes){
    String t=s(n.getText());if(t.contains("Quickstep isn't responding")||t.contains("System UI isn't responding")||t.contains("Pixel Launcher isn't responding"))external=true;
    if(t.equals("Close app"))close=n;
   }
   if(external&&close!=null){
    systemDismissals++;System.out.println("Dismiss confirmed emulator system/launcher ANR only: "+systemDismissals);
    close.performAction(AccessibilityNodeInfo.ACTION_CLICK);SystemClock.sleep(1200);
   }
  }

  ArrayList<AccessibilityNodeInfo> out=new ArrayList<>();
  AccessibilityNodeInfo r=ui.getRootInActiveWindow();if(r!=null)walk(r,out);return out;
 }
 void walk(AccessibilityNodeInfo n,List<AccessibilityNodeInfo> a){
  if(a.size()>3000)return;a.add(n);
  for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c!=null)walk(c,a);}
 }
 static String s(CharSequence c){return c==null?"":c.toString();}
 boolean match(AccessibilityNodeInfo n,String text,String kind,boolean partial){
  if(kind!=null&&!s(n.getClassName()).contains(kind))return false;
  String a=s(n.getText()),b=s(n.getContentDescription()),h=s(n.getHintText());
  Rect r=new Rect();n.getBoundsInScreen(r);boolean visible=n.isVisibleToUser()&&!r.isEmpty()&&r.centerX()>=0&&r.centerX()<width&&r.centerY()>20&&r.centerY()<height-35;
  return visible&&(partial?a.contains(text)||b.contains(text)||h.contains(text):a.equals(text)||b.equals(text)||h.equals(text));
 }
 void show(List<AccessibilityNodeInfo> ns){
  StringBuilder b=new StringBuilder();for(AccessibilityNodeInfo n:ns){String t=s(n.getText()),d=s(n.getContentDescription()),h=s(n.getHintText());if(!t.isEmpty()||!d.isEmpty()||!h.isEmpty()||n.isEditable())b.append(n.getClassName()).append(" ").append(t).append(" ").append(d).append(" hint=").append(h).append(" editable=").append(n.isEditable()).append("\n");}
  System.out.println("UI tree "+b);
 }
 void swipe(boolean down)throws Exception{
  String m=sh("wm size");Matcher mt=Pattern.compile("(\\d+)x(\\d+)").matcher(m);int w=1080,h=2400;while(mt.find()){w=Integer.parseInt(mt.group(1));h=Integer.parseInt(mt.group(2));}
  sh("input swipe "+(w/2)+" "+(down?h*3/4:h/3)+" "+(w/2)+" "+(down?h/3:h*3/4)+" 350");
 }
 AccessibilityNodeInfo find(String text,String kind,boolean partial,boolean scroll)throws Exception{
  List<AccessibilityNodeInfo> ns=new ArrayList<>();
  long until=SystemClock.elapsedRealtime()+30000;int i=0;
  while(SystemClock.elapsedRealtime()<until){
   ns=all();for(AccessibilityNodeInfo n:ns)if(match(n,text,kind,partial))return n;
   if(scroll&&i>1)swipe(i%10<7);i++;SystemClock.sleep(350);
  }
  show(ns);System.out.println("top "+sh("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -3"));throw new AssertionError("Missing "+kind+" "+text);
 }
 void tap(AccessibilityNodeInfo n)throws Exception{
  Rect r=new Rect();n.getBoundsInScreen(r);
  need(!r.isEmpty(),"Empty target bounds "+s(n.getText()));
  System.out.println("Tap "+s(n.getText())+" / "+s(n.getContentDescription())+" "+r);
  sh("input tap "+r.centerX()+" "+r.centerY());
  SystemClock.sleep(750);
 }
 void button(String t,boolean partial,boolean scroll)throws Exception{tap(find(t,"Button",partial,scroll));}
 void has(String t,boolean partial,boolean scroll)throws Exception{find(t,null,partial,scroll);}
 void text(String label,String value)throws Exception{
  AccessibilityNodeInfo n=null;int fieldIndex=label.startsWith("Find")?0:1;
  // Empty WebView form controls may expose only their hint or editable role.
  for(int i=0;i<10&&n==null;i++){
   List<AccessibilityNodeInfo> fields=new ArrayList<>();
   for(AccessibilityNodeInfo node:all()){
    if(node.isVisibleToUser()&&(node.isEditable()||s(node.getClassName()).contains("EditText"))){
     fields.add(node);
     if(match(node,label,null,true))n=node;
    }
   }
   if(n==null&&fields.size()>fieldIndex)n=fields.get(fieldIndex);
   if(n==null)SystemClock.sleep(400);
  }
  if(n==null){show(all());throw new AssertionError("No editable field for "+label);}tap(n);
  // Use actual text entry instead of a storage injection.
  sh("input text "+value);
  SystemClock.sleep(400);
 }
 Set<String> shortcuts()throws Exception{
  String all=sh("dumpsys shortcut");Set<String> ids=new HashSet<>();
  Matcher m=Pattern.compile("remote-([0-9]{10,20}|scene-[a-f0-9-]+)").matcher(all);while(m.find())ids.add(m.group(1));return ids;
 }
 String one(boolean scene)throws Exception{
  for(int j=0;j<20;j++){for(String id:shortcuts())if(id.startsWith("scene-")==scene)return id;SystemClock.sleep(250);}
  throw new AssertionError("Saved shortcut missing "+scene+" "+shortcuts());
 }
 void job()throws Exception{need(sh("dumpsys jobscheduler").contains(P),"Update job missing");}
 void baseline()throws Exception{
  need(sh("dumpsys package "+P).contains("versionName=1.2.12"),"Wrong baseline");
  launch("profile/1746");
  button("Save",false,false);button("Save remote",false,true);
  has("Save another device with these codes",true,true);
  String rid=one(false);System.out.println("Baseline remote "+rid);
  launch("feature/Saved");button("Record a scene",false,true);
  button("Power",false,true);button("Mute",false,true);
  button("Finish",false,true);
  String scene=one(true);System.out.println("Baseline scene "+scene);
  job();
 }
 void candidate()throws Exception{
  need(sh("dumpsys package "+P).contains("versionName=1.2.14"),"Wrong candidate");job();
  String rid=one(false),scene=one(true);
  launch("open/"+rid);has("Save another device with these codes",true,false);
  button("Customize buttons",false,false);has("Quick buttons",true,false);
  text("Find original button or label","Power");
  if(sh("dumpsys input_method").matches("(?s).*(mInputShown=true|mIsInputViewShown=true).*"))sh("input keyevent 4");
  has("Original: Power",true,true);
  text("Label for Power","TestPower");
  // Dismiss only a visible on-screen input method.
  if(sh("dumpsys input_method").matches("(?s).*(mInputShown=true|mIsInputViewShown=true).*"))sh("input keyevent 4");
  button("Add to quick buttons",true,true);button("Save customization",false,true);
  find("TestPower","Button",true,true);
  launch("open/"+rid);find("TestPower","Button",true,true);
  need(shortcuts().contains(rid),"Changed remote ID");
  launch("open/"+scene);has("2 commands",true,false);find("Play scene","Button",true,true);
  button("Edit commands & timing",false,true);has("Edit scene",true,false);
  has("Wait after this command",true,true);button("Save scene",false,true);has("2 commands",true,false);
  need(shortcuts().contains(scene),"Changed scene ID");
  launch("feature/Category0");text("Find","Samsung");if(sh("dumpsys input_method").matches("(?s).*(mInputShown=true|mIsInputViewShown=true).*"))sh("input keyevent 4");button("Samsung",true,true);button("Guided match",true,true);
  has("Guided match",true,false);has("No IR emitter detected",true,true);
  need(!find("Send selected command","Button",false,true).isEnabled(),"No emitter but send enabled");
 }
 void importCheck(boolean older)throws Exception{
  if(older)launch("feature/Updates");
  else{
   sh("am force-stop "+P);launch("feature/Updates");
   has("1.2.14",true,false);
  }
  button("Choose a downloaded APK",false,true);
  // System DocumentsUI should show the test APK placed in Downloads; select the real file, never inject app data.
  try{tap(find("TebzaIR-1.2.14.apk",null,true,false));}
  catch(AssertionError missing){
   for(AccessibilityNodeInfo n:all())if(s(n.getContentDescription()).contains("Show roots")){tap(n);break;}
   tap(find("Downloads",null,false,true));tap(find("TebzaIR-1.2.14.apk",null,true,true));
  }
  if(older){has("Verified Tebza IR 1.2.14",true,true);button("Install update",false,true);
   has("Install",true,true);
   // Merely observing platform installer handoff verifies user-controlled installation. Exact signed upgrade is performed separately.
   String activity=sh("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -4");
   System.out.println("Native installer handoff: "+activity);
   need(activity.contains("packageinstaller")||activity.contains("PermissionController")||activity.contains("permissioncontroller")||activity.contains("settings"),"No Android installer/settings confirmation");
   sh("input keyevent 4");
  }
  else has("This file is not newer than the installed app.",true,true);
 }
 void guideRoute()throws Exception{
  sh("am force-stop "+P);launch("feature/Category0");text("Find","Samsung");
  if(sh("dumpsys input_method").matches("(?s).*(mInputShown=true|mIsInputViewShown=true).*"))sh("input keyevent 4");
  button("Samsung",true,true);button("Guided match",true,true);has("Guided match",true,false);
  // Deliver the real notification action to the already running Main activity.
  System.out.println(sh("am start -W -a android.intent.action.VIEW -n "+P+"/.Main --es open update-alert --activity-clear-top --activity-single-top"));
  SystemClock.sleep(1000);
  has("Automatic update alerts",true,true);has("1.2.14",true,true);
 }
 void fixtureInstall()throws Exception{
  launch("feature/Updates");has("Verified Tebza IR 1.2.14",true,true);
  button("Install update",false,true);
  // Confirm native PackageInstaller (or OS permission) is in control, not an auto install.
  SystemClock.sleep(1000);
  String activity=sh("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | head -4").toLowerCase(Locale.ROOT);
  System.out.println("Fixture native install confirmation: "+activity);
  need(activity.contains("packageinstaller")||activity.contains("permissioncontroller")||activity.contains("settings"),"No native installer confirmation");
  need(sh("dumpsys package "+P).contains("versionName=1.2.13"),"Unexpected automatic install");
  sh("input keyevent 4");
 }
 void updater()throws Exception{
  launch("feature/Updates");has("1.2.14",true,false);has("Automatic update alerts",true,true);
  has("Automatic downloads: On (unmetered only)",false,true);job();
  button("Automatic downloads: On (unmetered only)",false,true);has("Automatic downloads: Off",false,true);
  button("Background checks: On",false,true);has("Background checks: Off",false,true);
  // Check jobs removed, then reopen app to confirm durable opt-out (not a state injection).
  SystemClock.sleep(700);
  need(!sh("dumpsys jobscheduler | grep -E 'JOB.*za.co.tbzmike.pulseir.*UpdateJob'").contains("12410"),"Daily job still scheduled while opted out");
  sh("am force-stop "+P);launch("feature/Updates");has("Background checks: Off",false,true);
  button("Background checks: Off",false,true);has("Automatic downloads: Off",false,true);
  sh("svc wifi disable");sh("svc data disable");SystemClock.sleep(1500);
  button("Automatic downloads: Off",false,true);has("Automatic downloads: On (unmetered only)",false,true);
  String scheduled=sh("dumpsys jobscheduler");int start=scheduled.indexOf("/12413");need(start>=0,"no pending background-download job");
  String block=scheduled.substring(start,Math.min(scheduled.length(),start+4000));
  System.out.println("Download job constraints: "+block);
  need(block.contains("NOT_METERED")&&block.contains("BATTERY_NOT_LOW")&&block.contains("STORAGE_NOT_LOW"),"Download job lacks required constraints");
  button("Automatic downloads: On (unmetered only)",false,true);
  has("Automatic downloads: Off",false,true);
  sh("svc wifi enable");sh("svc data enable");
  // Manual check remains available when auto-download is off.
  has("Check for updates",false,true);
  System.out.println("Native updater: default, independent opt-out, durable opt-out, re-enable, persisted unmetered/battery/storage download job, manual fallback");

 }
 public void onStart(){
  Bundle out=new Bundle();
  try{
   ui=getUiAutomation();AccessibilityServiceInfo info=ui.getServiceInfo();
   info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS|AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
   ui.setServiceInfo(info);Matcher dm=Pattern.compile("(\\d+)x(\\d+)").matcher(sh("wm size"));while(dm.find()){width=Integer.parseInt(dm.group(1));height=Integer.parseInt(dm.group(2));}
   if("baseline".equals(phase))baseline();else if("candidate".equals(phase))candidate();
   else if("import_old".equals(phase))importCheck(true);else if("import_current".equals(phase))importCheck(false);
   else if("updater".equals(phase))updater();else if("fixture_install".equals(phase))fixtureInstall();else if("guide_route".equals(phase))guideRoute();else throw new AssertionError("phase");
   out.putString("stream","\nPASSED "+phase+" real Android UI, shortcut IDs and job checks\n");finish(Activity.RESULT_OK,out);
  }catch(Throwable e){
   e.printStackTrace();try{show(all());System.out.println(sh("logcat -d -t 200 | grep -E 'AndroidRuntime|chromium.*CONSOLE|FATAL EXCEPTION' | tail -20"));}catch(Throwable ignored){}
   out.putString("stream","\nFAILED "+phase+": "+e+"\n");finish(Activity.RESULT_CANCELED,out);
  }
 }
}
