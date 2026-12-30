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
 String phase;UiAutomation ui;
 public void onCreate(Bundle b){super.onCreate(b);phase=b.getString("phase","");start();}
 String sh(String cmd)throws Exception{
  try(ParcelFileDescriptor fd=ui.executeShellCommand(cmd);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[8192];for(int n;(n=in.read(buf))>=0;)out.write(buf,0,n);
   return out.toString("UTF-8");
  }
 }
 void launch(String route)throws Exception{
  System.out.println("launch "+route+" "+sh("am start -W -a android.intent.action.VIEW -d pulseir://"+route+" -n "+P+"/.Routes"));
  SystemClock.sleep(1500);
 }
 static void need(boolean b,String msg){if(!b)throw new AssertionError(msg);}
 List<AccessibilityNodeInfo> all(){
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
  String a=s(n.getText()),b=s(n.getContentDescription());
  return n.isVisibleToUser()&&(partial?a.contains(text)||b.contains(text):a.equals(text)||b.equals(text));
 }
 void show(List<AccessibilityNodeInfo> ns){
  StringBuilder b=new StringBuilder();for(AccessibilityNodeInfo n:ns){String t=s(n.getText()),d=s(n.getContentDescription());if(!t.isEmpty()||!d.isEmpty())b.append(n.getClassName()).append(" ").append(t).append(" ").append(d).append("\n");}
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
   if(scroll&&i>1)swipe(i%10<8);i++;SystemClock.sleep(350);
  }
  show(ns);System.out.println("top "+sh("dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity' | tail -3"));throw new AssertionError("Missing "+kind+" "+text);
 }
 void tap(AccessibilityNodeInfo n)throws Exception{
  if(!n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
   Rect r=new Rect();n.getBoundsInScreen(r);sh("input tap "+r.centerX()+" "+r.centerY());
  }
  SystemClock.sleep(350);
 }
 void button(String t,boolean partial,boolean scroll)throws Exception{tap(find(t,"Button",partial,scroll));}
 void has(String t,boolean partial,boolean scroll)throws Exception{find(t,null,partial,scroll);}
 void text(String label,String value)throws Exception{
  AccessibilityNodeInfo n=find(label,"EditText",true,true);tap(n);
  // Use actual text entry instead of a storage injection.
  Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);
  if(!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b))sh("input text "+value);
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
  has("Save another device with these codes",true,false);
  String rid=one(false);System.out.println("Baseline remote "+rid);
  launch("feature/Saved");button("Record a scene",false,true);
  button("Power",false,true);button("Mute",false,true);
  button("Finish",false,true);
  String scene=one(true);System.out.println("Baseline scene "+scene);
  job();
 }
 void candidate()throws Exception{
  need(sh("dumpsys package "+P).contains("versionName=1.2.13"),"Wrong candidate");job();
  String rid=one(false),scene=one(true);
  launch("open/"+rid);has("Save another device with these codes",true,false);
  button("Customize buttons",false,false);has("Quick buttons",true,false);
  text("Find original button or label","Power");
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
  launch("feature/Category0");button("Samsung",true,true);button("Guided match",true,true);
  has("Guided match",true,false);has("No IR emitter detected",true,true);
  need(!find("Send selected command","Button",false,true).isEnabled(),"No emitter but send enabled");
  launch("feature/Updates");has("1.2.13",true,false);has("Automatic update alerts",true,true);job();
 }
 public void onStart(){
  Bundle out=new Bundle();
  try{
   ui=getUiAutomation();AccessibilityServiceInfo info=ui.getServiceInfo();
   info.flags|=AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS|AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
   ui.setServiceInfo(info);
   if("baseline".equals(phase))baseline();else if("candidate".equals(phase))candidate();else throw new AssertionError("phase");
   out.putString("stream","\nPASSED "+phase+" real Android UI, shortcut IDs and job checks\n");finish(Activity.RESULT_OK,out);
  }catch(Throwable e){
   e.printStackTrace();try{show(all());System.out.println(sh("logcat -d -t 200 | grep -E 'AndroidRuntime|chromium.*CONSOLE|FATAL EXCEPTION' | tail -20"));}catch(Throwable ignored){}
   out.putString("stream","\nFAILED "+phase+": "+e+"\n");finish(Activity.RESULT_CANCELED,out);
  }
 }
}
