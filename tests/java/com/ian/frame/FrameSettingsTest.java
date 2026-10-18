package com.ian.frame;

import java.util.*;
import java.lang.reflect.*;
import android.content.SharedPreferences;

/** Executable tests of production policy, preference isolation and Activity session/lifecycle wiring. */
public final class FrameSettingsTest {
    private static int checks;
    private static void check(boolean value,String message) { checks++; if(!value) throw new AssertionError(message); }
    private static void near(float actual,float wanted,String message) { check(Math.abs(actual-wanted)<.0001f,message+": "+actual); }
    private static Calendar local(String zone,int year,int month,int day,int hour,int minute) {
        Calendar c=Calendar.getInstance(TimeZone.getTimeZone(zone)); c.clear(); c.set(year,month-1,day,hour,minute,0); return c;
    }
    private static FrameSettings.Result at(FrameSettings s,FrameSettings.Runtime r,long elapsed,Calendar c) { return s.evaluate(r,elapsed,c,.75f); }
    private static void defaultsAndOrientation() {
        FrameSettings s=new FrameSettings();
        check(!s.light && s.active==-1 && !s.nightEnabled && !s.idleEnabled,"defaults preserve dark/system; no guessed dim schedule");
        check(s.nightStart==1320 && s.nightEnd==420 && s.idleTimeout==120000 && s.idleLevel==.1f,"suggestions without enabling");
        int[] requests={10,0,1,8,9};
        for(int i=0;i<5;i++) check(FrameSettings.orientationRequest(i,true)==requests[i],"API23 orientation mapping "+i);
        check(FrameSettings.orientationRequest(0,false)==0,"Auto fallback requires no sensor");
        int rotation=1;
        for(int expected:new int[]{2,3,4,1}) {rotation=FrameSettings.rotate(rotation); check(rotation==expected,"manual quarter-turn cycle");}
        check(FrameSettings.rotate(0)==1,"quick action exits Auto to explicit rotation");
        check(!s.night(0),"night initially off");
    }
    private static void rotationLock() throws Exception {
        // Independent API23 PhoneWindowManager mapping, with both natural axes and overlays.
        int[][] normal={{2,1,4,3},{1,4,3,2}};
        int[][] reversed={{2,3,4,1},{1,2,3,4}};
        int[] requests={10,0,1,8,9};
        for(int natural=0;natural<2;natural++) for(boolean reverse:new boolean[]{false,true}) {
            int[] choices=(reverse?reversed:normal)[natural];
            for(int rotation=0;rotation<4;rotation++) {
                boolean portrait=natural==0 ? rotation%2==0 : rotation%2!=0;
                FrameSettings s=new FrameSettings();
                s.orientation=FrameSettings.AUTO;
                s.lockCurrent(rotation,portrait,reverse);
                check(s.orientation==FrameSettings.LOCK_CURRENT,"explicit lock mode distinct from manual picker");
                check(s.lockRotation==rotation && s.lockOrientation==choices[rotation],"capture exact display rotation/axis/reverse mapping");
                for(boolean sensor:new boolean[]{false,true}) check(s.orientationRequest(sensor)==requests[choices[rotation]],"lock independent of sensor inventory");
                check(s.orientationLabel().contains(rotation*90+"°"),"lock label distinguishes all four rotations");
                Prefs p=new Prefs();
                p.values.put("server","existing-source"); p.values.put("read_token","existing-credential"); p.values.put("photo_id","existing-photo");
                FrameSettingsStore.write(p.prefs,s);
                // Fresh settings and fresh Activity: neither recaptures a changed startup display.
                for(int restart=0;restart<2;restart++) {
                    FrameSettings restored=FrameSettingsStore.read(p.prefs);
                    check(restored.orientation==FrameSettings.LOCK_CURRENT && restored.lockRotation==rotation && restored.lockOrientation==choices[rotation],"lock survives recreation/cold preference load");
                    MainActivity activity=new MainActivity();
                    try {
                        put(activity,"display",restored); put(activity,"hasAccelerometer",true);
                        Method apply=MainActivity.class.getDeclaredMethod("applyDisplayOrientation"); apply.setAccessible(true); apply.invoke(activity);
                        check(activity.getRequestedOrientation()==requests[choices[rotation]],"fresh Activity applies saved exact orientation");
                        restored.orientation=FrameSettings.AUTO; apply.invoke(activity);
                        check(activity.getRequestedOrientation()==10,"Auto unlocks saved lock to FULL_SENSOR");
                        put(activity,"hasAccelerometer",false); apply.invoke(activity);
                        check(activity.getRequestedOrientation()==0,"Auto retains explicit no-sensor Landscape fallback");
                    } finally { activity.onDestroy(); }
                }
                s.orientation=FrameSettings.AUTO; FrameSettingsStore.write(p.prefs,s);
                FrameSettings unlocked=FrameSettingsStore.read(p.prefs);
                check(unlocked.orientation==FrameSettings.AUTO && unlocked.orientationRequest(true)==10,"Auto unlock persists across cold load");
                check(!unlocked.idleEnabled && !unlocked.nightEnabled,"locking/unlocking never enables dim defaults");
                check(p.values.get("server").equals("existing-source") && p.values.get("read_token").equals("existing-credential") && p.values.get("photo_id").equals("existing-photo"),"lock never writes private content/source keys");
                for(String key:p.written) check(key.startsWith("display."),"lock preferences namespaced");
                // Auto/locked quick turn must be one quarter turn from the detected display.
                for(int mode:new int[]{FrameSettings.AUTO,FrameSettings.LOCK_CURRENT}) {
                    s.orientation=mode; s.rotateCurrent(rotation,portrait,reverse);
                    check(s.orientation==FrameSettings.rotate(choices[rotation]),"quick turn starts from detected Auto/locked display");
                    check(s.orientation>=1 && s.orientation<=4,"quick turn enters a manual orientation");
                }
                for(int manual=1;manual<=4;manual++) {
                    s.orientation=manual; s.rotateCurrent(rotation,portrait,reverse);
                    check(s.orientation==FrameSettings.rotate(manual),"existing four manual quarter turns retained");
                }
            }
        }
        for(int old=0;old<=4;old++) {
            Prefs legacy=new Prefs(); legacy.values.put("display.orientation",old);
            FrameSettings s=FrameSettingsStore.read(legacy.prefs);
            check(s.orientation==old && s.orientationRequest(true)==requests[old],"existing orientation preference IDs unchanged");
        }
        Prefs corrupt=new Prefs(); corrupt.values.put("display.orientation",FrameSettings.LOCK_CURRENT);
        check(FrameSettingsStore.read(corrupt.prefs).orientation==FrameSettings.LANDSCAPE,"incomplete lock fails to legacy default");
        for(int bad:new int[]{-1,4,90,270}) {
            corrupt.values.put("display.lockRotation",bad); corrupt.values.put("display.lockOrientation",2);
            check(FrameSettingsStore.read(corrupt.prefs).orientation==FrameSettings.LANDSCAPE,"invalid Surface rotation safely rejected");
        }
        for(int bad:new int[]{0,5,99}) {
            corrupt.values.put("display.lockRotation",2); corrupt.values.put("display.lockOrientation",bad);
            check(FrameSettingsStore.read(corrupt.prefs).orientation==FrameSettings.LANDSCAPE,"invalid locked manual orientation safely rejected");
        }
    }
    private static void timing() {
        FrameSettings s=new FrameSettings(); s.nightEnabled=true;
        FrameSettings.Runtime r=new FrameSettings.Runtime(1000); r.resume();
        Calendar evening=local("America/New_York",2026,10,15,21,59);
        check(s.nextNightDelay(evening)==60000,"exact next night boundary");
        for(int minute=0;minute<1440;minute++) check(s.night(minute)==(minute<420 || minute>=1320),"wrapped night membership "+minute);
        Calendar night=local("America/New_York",2026,10,15,22,0);
        near(at(s,r,1000,night).brightness,.1f,"night cap");
        near(at(s,r,1000,evening).brightness,-1,"System outside cap");
        check(at(s,r,1000,night).dimmed,"night is actually dimmed");
        check(r.input(0,2000,s.wakeDuration,true),"first down consumed");
        check(r.input(2,2010,s.wakeDuration,false),"entire wake drag consumed");
        check(r.input(1,2020,s.wakeDuration,false),"wake release consumed");
        check(!r.input(0,2030,s.wakeDuration,false),"second touch goes to UI");
        near(at(s,r,122029,night).brightness,-1,"wake before exact expiry");
        near(at(s,r,122030,night).brightness,.1f,"wake exact expiry restores night cap");
        s.idleEnabled=true; s.idleTimeout=60000;
        near(at(s,r,62030,evening).brightness,.1f,"monotonic idle exact deadline");
        check(at(s,r,62029,evening).brightness==-1,"idle one ms before deadline");
        s.active=.05f;
        near(at(s,r,200000,night).brightness,.05f,"dim never raises a lower active brightness");
        check(!at(s,r,200000,night).dimmed,"no wake interception if cap did not dim");
        s.active=-1;
        near(s.evaluate(r,200000,night,.03f).brightness,-1f,"lower system brightness retains inheritance");
        s.nightStart=8*60; s.nightEnd=9*60;
        check(s.night(480) && !s.night(540) && !s.night(0),"same-day start inclusive/end exclusive");
        s.nightEnd=s.nightStart; check(!s.night(480) && s.nextNightDelay(night)==Long.MAX_VALUE,"equal times inactive");
    }
    private static void systemCaps() {
        Calendar night=local("UTC",2026,10,15,23,0);
        FrameSettings.Runtime r=new FrameSettings.Runtime(0); r.resume();
        for(float system:new float[]{0f,1/255f,2/255f,.03f,.10f,.75f,1f}) {
            for(int caps=0;caps<4;caps++) {
                FrameSettings s=new FrameSettings(); s.idleEnabled=(caps&1)!=0; s.nightEnabled=(caps&2)!=0;
                FrameSettings.Result result=s.evaluate(r,200000,night,system);
                boolean lowers=caps!=0 && system>.10f;
                near(result.brightness,lowers?.10f:-1f,"System "+system+" caps="+caps+" inherits unless lowered");
                check(result.dimmed==lowers,"wake interception requires actual lowering, System "+system+" caps="+caps);
                check(result.brightness==-1f || result.brightness<=system,"caps never increase System "+system);
                check(r.lastTouch==0 && r.wakeUntil==0,"brightness evaluation preserves idle/wake deadlines");
            }
        }
        FrameSettings manual=new FrameSettings(); manual.active=0f;
        near(manual.evaluate(r,200000,night,0f).brightness,.01f,"manual minimum remains one percent");
        manual.active=2f;
        near(manual.evaluate(r,200000,night,0f).brightness,1f,"manual maximum remains 100 percent");
        manual.active=.005f; manual.idleEnabled=true; manual.nightEnabled=true;
        manual.idleLevel=0f; manual.nightLevel=0f;
        near(manual.evaluate(r,200000,night,0f).brightness,.01f,"manual/cap minimum remains one percent");
        near(FrameSettings.level(0f),.01f,"slider normalization still starts at one percent");
        FrameSettings bounded=new FrameSettings(); bounded.idleEnabled=true;
        for(float invalid:new float[]{-1f,Float.NEGATIVE_INFINITY}) {
            FrameSettings.Result result=bounded.evaluate(r,200000,night,invalid);
            near(result.brightness,-1f,"negative System normalizes to zero and inherits");
            check(!result.dimmed,"negative System is never raised by cap");
        }
        bounded.idleLevel=1f;
        for(float high:new float[]{2f,Float.POSITIVE_INFINITY}) {
            FrameSettings.Result result=bounded.evaluate(r,200000,night,high);
            near(result.brightness,-1f,"System normalizes to at most one and inherits an equal cap");
            check(!result.dimmed,"bounded System equal cap does not intercept wake");
        }
        bounded.idleLevel=.1f;
        near(bounded.evaluate(r,200000,night,Float.NaN).brightness,.1f,"invalid System uses half-brightness fallback before cap");
    }
    private static void systemRead() throws Exception {
        MainActivity activity=new MainActivity();
        try {
            Method read=MainActivity.class.getDeclaredMethod("systemBrightness"); read.setAccessible(true);
            android.content.ContentResolver resolver=activity.getContentResolver();
            FrameSettings s=new FrameSettings(); FrameSettings.Runtime r=new FrameSettings.Runtime(0); r.resume();
            Calendar night=local("UTC",2026,10,15,23,0);
            for(int raw:new int[]{0,1,2,255}) {
                resolver.brightness=raw;
                float system=(Float)read.invoke(activity);
                near(system,raw/255f,"production System reader preserves raw value "+raw);
                for(int caps=0;caps<4;caps++) {
                    s.idleEnabled=(caps&1)!=0; s.nightEnabled=(caps&2)!=0;
                    FrameSettings.Result result=s.evaluate(r,200000,night,system);
                    boolean lowers=caps!=0 && raw==255;
                    near(result.brightness,lowers?.1f:-1f,"production System int "+raw+" caps="+caps);
                    check(result.dimmed==lowers,"production System int wake state "+raw+" caps="+caps);
                }
            }
            resolver.missing=true;
            float fallback=(Float)read.invoke(activity);
            near(fallback,.5f,"missing System read uses existing 50 percent fallback");
            s.idleEnabled=false; s.nightEnabled=false;
            near(s.evaluate(r,200000,night,fallback).brightness,-1f,"fallback uncapped retains System inheritance");
            s.idleEnabled=true;
            near(s.evaluate(r,200000,night,fallback).brightness,.1f,"fallback still supports idle cap");
        } finally { activity.onDestroy(); }
    }
    private static void brightnessObserver() throws Exception {
        MainActivity activity=new MainActivity(), denied=new MainActivity();
        try {
            put(activity,"tab","Cookbook"); // Resume without exercising unrelated photo UI.
            FrameSettings s=(FrameSettings)field(activity,"display"); s.idleEnabled=true;
            FrameSettings.Runtime runtime=(FrameSettings.Runtime)field(activity,"displayRuntime");
            runtime.lastTouch=1234; runtime.wakeUntil=12345;
            android.content.ContentResolver resolver=activity.getContentResolver(); resolver.brightness=255;
            android.os.Handler handler=(android.os.Handler)field(activity,"handler");
            activity.onResume();
            check(resolver.registrations==1 && resolver.observer!=null,"resume registers System observer");
            check(resolver.observedUri.toString().equals("content://settings/system/screen_brightness") && !resolver.descendants,"observer scoped to brightness URI");
            check(resolver.observer.handler==handler,"observer uses Activity main handler");
            near(activity.getWindow().getAttributes().screenBrightness,.1f,"idle cap numeric before System change");
            android.database.ContentObserver observer=resolver.observer;
            for(int raw:new int[]{0,1,2,8,255}) {
                resolver.brightness=raw; resolver.notifyBrightness();
                near(activity.getWindow().getAttributes().screenBrightness,raw==255?.1f:-1f,"System observer reevaluates without touch: "+raw);
                check(runtime.lastTouch==1234 && runtime.wakeUntil==12345,"System observer preserves idle/wake deadlines");
                check(!handler.hasCallback((Runnable)field(activity,"displayTimer")),"expired idle-only cap does not busy poll");
            }
            s.active=0f; resolver.notifyBrightness();
            near(activity.getWindow().getAttributes().screenBrightness,.01f,"observer respects manual minimum"); s.active=-1f;
            activity.onPause();
            check(resolver.observer==null && resolver.unregistrations==1,"pause unregisters System observer");
            activity.getWindow().getAttributes().screenBrightness=.42f; observer.onChange(false);
            near(activity.getWindow().getAttributes().screenBrightness,.42f,"already queued notification cannot update paused Activity");
            check(runtime.lastTouch==1234 && runtime.wakeUntil==12345,"pause/queued notification keeps user deadlines");
            resolver.brightness=1; activity.onResume();
            check(resolver.registrations==2,"resume registers observer again");
            near(activity.getWindow().getAttributes().screenBrightness,-1f,"resume reads latest System brightness");
            check(runtime.lastTouch==1234 && runtime.wakeUntil==12345,"resume keeps expired idle/wake deadlines");
            activity.onPause(); activity.onDestroy();
            check(resolver.unregistrations==2,"destroy after pause does not unregister twice");
            put(denied,"tab","Cookbook");
            denied.getContentResolver().denyObservation=true; denied.onResume();
            near(denied.getWindow().getAttributes().screenBrightness,-1f,"observer denial leaves normal System behavior usable");
            denied.onPause();
            check(denied.getContentResolver().unregistrations==0,"failed registration needs no unregister");
            denied.getContentResolver().denyObservation=false; denied.onResume();
            android.database.ContentObserver destroyObserver=denied.getContentResolver().observer;
            denied.onDestroy();
            check(denied.getContentResolver().unregistrations==1 && denied.getContentResolver().observer==null,"destroy while resumed unregisters observer");
            denied.getWindow().getAttributes().screenBrightness=.42f; destroyObserver.onChange(false);
            near(denied.getWindow().getAttributes().screenBrightness,.42f,"queued notification cannot update destroyed Activity");
        } finally { activity.onDestroy(); denied.onDestroy(); }
    }
    private static void clocksAndLifecycle() {
        FrameSettings s=new FrameSettings(); s.idleEnabled=true; s.nightEnabled=true;
        FrameSettings.Runtime r=new FrameSettings.Runtime(100); r.resume();
        Calendar utc=local("UTC",2026,10,16,2,0);
        utc.getTimeInMillis();
        Calendar ny=(Calendar)utc.clone(); ny.setTimeZone(TimeZone.getTimeZone("America/New_York"));
        check(s.night(FrameSettings.minute(ny)),"New York local night");
        Calendar la=(Calendar)utc.clone(); la.setTimeZone(TimeZone.getTimeZone("America/Los_Angeles"));
        check(!s.night(FrameSettings.minute(la)),"same instant changed timezone recalculates schedule");
        check(r.lastTouch==100 && at(s,r,101,la).nextDelay<=119999,"wall zone change does not reset idle");
        near(at(s,r,120100,la).brightness,.1f,"idle independent of wall timezone/date");
        long noEventTouch=r.lastTouch;
        r.input(4,120200,120000,true);
        check(r.lastTouch==noEventTouch,"non-touch outside event cannot reset idle");
        r.pause();
        check(at(s,r,500000,la).nextDelay==Long.MAX_VALUE,"no timer while background");
        long last=r.lastTouch;
        check(!r.input(0,500001,120000,true) && r.lastTouch==last,"background event cannot wake/reset idle");
        r.resume(); near(at(s,r,600000,la).brightness,.1f,"resume evaluates elapsed absence without reset");
        r.touch(600000,120000); r.pause(); r.resume();
        near(at(s,r,720000,ny).brightness,.1f,"wake expired in background cannot brighten on resume");
        s.idleEnabled=false;
        Calendar midnight=local("UTC",2026,10,16,0,0);
        check(s.nextNightDelay(midnight)==7*3600000L,"midnight boundary uses next date correctly");
        Calendar spring=local("America/New_York",2026,3,8,1,59); s.nightEnd=180;
        check(s.nextNightDelay(spring)==60000,"DST jump to local night end");
        s.nightStart=150; s.nightEnd=420;
        FrameSettings.Runtime dstRuntime=new FrameSettings.Runtime(0); dstRuntime.resume();
        Calendar beforeGap=local("America/New_York",2026,3,8,1,59);
        check(at(s,dstRuntime,1000,beforeGap).nextDelay==60000,"checkpoint cannot skip nonexistent night start");
        Calendar afterGap=local("America/New_York",2026,3,8,3,0);
        check(at(s,dstRuntime,61000,afterGap).dimmed,"skipped night start activates at first valid local minute");
        s.nightStart=1320;
        Calendar autumn=local("America/New_York",2026,11,1,0,30); s.nightEnd=420;
        check(s.nextNightDelay(autumn)==(7*60+30)*60000L,"DST repeated hour uses wall boundary");
        Calendar nextDate=local("UTC",2026,12,31,23,59);
        check(s.nextNightDelay(nextDate)==(7*60+1)*60000L,"year/date rollover");
    }
    private static double luminance(int value) {
        double out=0; double[] weights={.2126,.7152,.0722};
        for(int i=0;i<3;i++) {double c=((value >> (16-i*8))&255)/255.; out+=weights[i]*(c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4));} return out;
    }
    private static void contrast() {
        for(boolean light:new boolean[]{false,true}) {
            FrameAppearance p=new FrameAppearance(light);
            for(int bg:new int[]{p.background,p.surface,p.selected}) for(int fg:new int[]{p.foreground,p.muted,p.accent}) {
                double a=luminance(bg),b=luminance(fg), ratio=(Math.max(a,b)+.05)/(Math.min(a,b)+.05);
                check(ratio>=4.5,"text contrast "+light+" ratio="+ratio);
            }
        }
    }
    private static final class Prefs implements InvocationHandler {
        final Map<String,Object> values=new HashMap<>();
        final Set<String> written=new HashSet<>();
        SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.class},this);
        SharedPreferences.Editor editor=(SharedPreferences.Editor)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.Editor.class},this);
        public Object invoke(Object proxy,Method method,Object[] args) {
            String name=method.getName();
            if(name.equals("edit"))return editor;
            if(name.startsWith("get"))return values.containsKey(args[0])?values.get(args[0]):args[1];
            if(name.startsWith("put")) {written.add((String)args[0]); values.put((String)args[0],args[1]); return editor;}
            if(name.equals("apply"))return null;
            if(name.equals("commit"))return true;
            throw new AssertionError("Unexpected prefs operation "+name);
        }
    }
    private static void persistence() {
        Prefs p=new Prefs(); p.values.put("server","private-existing"); p.values.put("read_token","sentinel-existing");
        FrameSettings s=FrameSettingsStore.read(p.prefs);
        check(s.orientation==1 && !s.light && !s.idleEnabled && !s.nightEnabled,"fresh preferences preserve behavior");
        s.orientation=4; s.light=true; s.active=.63f; s.idleEnabled=true; s.idleTimeout=300000; s.idleLevel=.08f;
        s.nightEnabled=true; s.nightStart=60; s.nightEnd=100; s.nightLevel=.04f;
        FrameSettingsStore.write(p.prefs,s); FrameSettings t=FrameSettingsStore.read(p.prefs);
        check(t.orientation==4 && t.light && t.active==.63f && t.idleEnabled && t.idleTimeout==300000 && t.idleLevel==.08f && t.nightEnabled && t.nightStart==60 && t.nightEnd==100 && t.nightLevel==.04f,"all display preferences survive reload");
        check(p.values.get("server").equals("private-existing") && p.values.get("read_token").equals("sentinel-existing"),"private configuration untouched");
        for(String key:p.written)check(key.startsWith("display."),"writes restricted to display namespace");
    }
    private static Object field(Object target,String name) throws Exception { Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(target); }
    private static void put(Object target,String name,Object value) throws Exception {Field f=MainActivity.class.getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
    private static void activitySession() throws Exception {
        MainActivity source=new MainActivity(), target=new MainActivity();
        try {
            put(source,"tab","Cookbook"); put(source,"photoId","family-photo-pair"); put(source,"weekId","recipe-mon");
            LibraryNavigation library=(LibraryNavigation)field(source,"library");
            library.category="Beans"; library.query="smoky tomato"; library.page=3; library.selected="chosen-recipe";
            put(source,"recipeTextPage",4); put(source,"savedPreviews",true); put(source,"savedPreviewIndex",2);
            PhotoControls controls=(PhotoControls)field(source,"photoControls"); controls.show(700);
            FrameSettings.Runtime runtime=(FrameSettings.Runtime)field(source,"displayRuntime"); runtime.lastTouch=1234; runtime.wakeUntil=9999;
            Method capture=MainActivity.class.getDeclaredMethod("session");capture.setAccessible(true);
            FrameSession s=(FrameSession)capture.invoke(source); FrameSession restored=FrameSession.decode(s.encode());
            check(Arrays.equals(s.encode(),restored.encode()),"all recreation fields roundtrip");
            Method restore=MainActivity.class.getDeclaredMethod("restoreSession",FrameSession.class);restore.setAccessible(true); restore.invoke(target,restored);
            FrameSession result=(FrameSession)capture.invoke(target);
            check(Arrays.equals(s.encode(),result.encode()),"production Activity capture and restore wired to all fields");
            check(FrameSession.decode(new String[]{"broken"})==null,"invalid saved state safe");
            android.os.Handler handler=(android.os.Handler)field(target,"handler");
            for(String name:new String[]{"timer","poller","displayTimer","hidePhotoControls","hidePhotoHint"}) handler.postDelayed((Runnable)field(target,name),1000);
            Runnable cacheCallback=()->{}; handler.post(cacheCallback);
            target.onPause();
            for(String name:new String[]{"timer","poller","displayTimer","hidePhotoControls","hidePhotoHint"}) check(!handler.hasCallback((Runnable)field(target,name)),"Activity pause cancels "+name);
            check(handler.hasCallback(cacheCallback),"pause preserves unrelated queued cache completion");
            long last=runtime.lastTouch, wake=runtime.wakeUntil;
            // These calls model network/clock render updates: policy evaluation alone never touches monotonic state.
            for(int i=0;i<100;i++) at(new FrameSettings(),runtime,10000+i,Calendar.getInstance());
            check(runtime.lastTouch==last && runtime.wakeUntil==wake,"background/network/clock evaluations never reset user deadlines");
        } finally {source.onDestroy();target.onDestroy();}
    }
    public static void main(String[] args) throws Exception {
        systemRead(); systemCaps(); brightnessObserver(); defaultsAndOrientation(); rotationLock(); timing(); clocksAndLifecycle(); contrast(); persistence(); activitySession();
        System.out.println("PASS frame settings: "+checks+" assertions (orientation, defaults, caps, night/DST/timezone, wake, lifecycle, prefs, recreation, contrast)");
    }
}
