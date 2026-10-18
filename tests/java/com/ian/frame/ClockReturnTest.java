package com.ian.frame;
import android.os.*;import android.view.*;import android.widget.*;import org.json.*;import java.lang.reflect.*;import java.util.*;import java.util.concurrent.*;import android.content.SharedPreferences;
/** Executes production Activity rendering, input, scheduling and saved-state wiring with deterministic clocks. */
public final class ClockReturnTest {
 @SuppressWarnings("unchecked")
 static int checks;static void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
 static Object get(Object a,String n)throws Exception{Field f=MainActivity.class.getDeclaredField(n);f.setAccessible(true);return f.get(a);}
 static void set(Object a,String n,Object v)throws Exception{Field f=MainActivity.class.getDeclaredField(n);f.setAccessible(true);f.set(a,v);}
 static Object call(Object a,String n,Class<?>[] types,Object...v)throws Exception{Method m=MainActivity.class.getDeclaredMethod(n,types);m.setAccessible(true);try{return m.invoke(a,v);}catch(InvocationTargetException e){throw new RuntimeException(n,e.getCause());}}
 static Object call(Object a,String n)throws Exception{return call(a,n,new Class<?>[0]);}
 static final class Host extends MainActivity {
  View root,focus;long wall=1760000100000L;final Map<String,Object> prefs=new HashMap<>();
  final android.content.res.Resources resources=new android.content.res.Resources();
  SharedPreferences p=(SharedPreferences)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.class},(o,m,a)->{
   if(m.getName().equals("edit"))return this.editor;return prefs.getOrDefault(a[0],a[1]);});
  SharedPreferences.Editor editor=(SharedPreferences.Editor)Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.Editor.class},(o,m,a)->{
   if(m.getName().startsWith("put")){prefs.put((String)a[0],a[1]);return this.editor;}return m.getName().equals("commit")?true:null;});
  public java.io.File getFilesDir(){return new java.io.File(System.getProperty("java.io.tmpdir"),"clock-return-missing-assets");}public android.content.res.Resources getResources(){return resources;}public SharedPreferences getPreferences(int mode){return p;}public void setContentView(View v){root=v;}public View getCurrentFocus(){return focus;}long wallTimeMillis(){return wall;}
 }
 static Host host(String tab)throws Exception{
  Host h=new Host();set(h,"state",new JSONObject().put("cards",new JSONArray().put(new JSONObject().put("id","photo-a").put("type","image").put("image_path","/media/"+String.join("",Collections.nCopies(64,"a"))+".png"))));set(h,"recipes",new JSONArray());set(h,"cookbook",new JSONObject());set(h,"tab",tab);set(h,"photoId","photo-a");set(h,"base","http://127.0.0.1");
  ((FrameSettings.Runtime)get(h,"displayRuntime")).resume();call(h,"render");return h;
 }
 static void close(Host h){h.onDestroy();}
 static boolean touch(Host h,int action)throws Exception{return h.dispatchTouchEvent(MotionEvent.obtain(0,0,action,10,10,0));}
 static void idle(Host h)throws Exception{call(h,"evaluateRecipeReturn");}
 static void clock()throws Exception{
  TimeZone original=TimeZone.getDefault();TimeZone.setDefault(TimeZone.getTimeZone("UTC"));Host h=host("Photos");try{
   TextView c=(TextView)get(h,"photoClock");check(c!=null&&c.getVisibility()==View.VISIBLE,"actual fullscreen photo clock visible");check(c.textSize==19&&!c.isClickable(),"modest clock without touch target");
   FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)c.getLayoutParams();check(lp.gravity==(Gravity.TOP|Gravity.RIGHT)&&lp.topMargin==14&&lp.rightMargin==14,"upper right margin");
   PhotoControls controls=(PhotoControls)get(h,"photoControls");long hide=controls.hideAt;FrameSettings.Runtime r=(FrameSettings.Runtime)get(h,"displayRuntime");long last=r.lastTouch,wake=r.wakeUntil;
   int writes=c.textWrites;((Runnable)get(h,"timer")).run();h.wall+=1000;((Runnable)get(h,"timer")).run();check(c.textWrites==writes,"same minute no text/accessibility updates");h.wall+=60000;((Runnable)get(h,"timer")).run();check(c.textWrites==writes+1,"minute changed updates once");
   check(r.lastTouch==last&&r.wakeUntil==wake&&controls.hideAt==hide,"clock preserves all activity/wake/overlay deadlines");
   android.text.format.DateFormat.twentyFour=true;call(h,"refreshClocks");check(c.getText().toString().equals(new java.text.SimpleDateFormat("HH:mm",Locale.US).format(new Date(h.wall))),"system 24 hour");
   android.text.format.DateFormat.twentyFour=false;TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));call(h,"refreshClocks");check(c.getText().toString().endsWith("AM")||c.getText().toString().endsWith("PM"),"system 12 hour/local timezone");check(c.getText().toString().equals(new java.text.SimpleDateFormat("h:mm a",Locale.US).format(new Date(h.wall))),"timezone change recomputes local time");
   controls.show(SystemClock.now);call(h,"applyPhotoControls");check(c.getVisibility()==View.GONE,"navigation hides clock");controls.visible=false;call(h,"applyPhotoControls");check(c.getVisibility()==View.VISIBLE,"hidden navigation restores clock");
   View old=c;call(h,"render");c=(TextView)get(h,"photoClock");check(c!=old&&old.getParent()==null,"render detaches previous clock");
   h.onPause();check(get(h,"photoClock")==null&&c.getParent()==null,"pause removes view/reference");check(!((Handler)get(h,"handler")).hasCallback((Runnable)get(h,"timer")),"pause cancels minute callback");h.onResume();check(get(h,"photoClock")!=null,"resume attaches exactly one clock");
   FrameSettings d=(FrameSettings)get(h,"display");d.idleEnabled=true;d.idleTimeout=300000;d.idleLevel=.4f;r.lastTouch=0;SystemClock.now=400000;
   boolean visible=controls.visible;check(touch(h,0)&&touch(h,2)&&touch(h,1),"Activity consumes DOWN/MOVE/UP for entire wake gesture");check(controls.visible==visible,"first entire dimmed wake gesture does not toggle Photos");
  }finally{close(h);TimeZone.setDefault(original);}check(get(h,"photoClock")==null,"destroy clears clock");
 }
 static void returns()throws Exception{
  for(String tab:new String[]{"Cookbook","Meal Plan"}){
   SystemClock.now=1000;Host h=host(tab);try{
    touch(h,0);touch(h,1);long start=SystemClock.now;
    JSONObject selected=((JSONObject)get(h,"state")).getJSONArray("cards").getJSONObject(0);h.prefs.put(PhotoRotation.key(selected),3);PhotoScale.write(h.p,selected,true);
    JSONArray data=new JSONArray();for(int i=0;i<18;i++)data.put(new JSONObject().put("id","r"+i).put("title","beans "+i).put("category","Soup"));set(h,"recipes",data);
    JSONArray deck=((JSONObject)get(h,"state")).getJSONArray("cards");for(int i=0;i<3;i++)deck.put(new JSONObject().put("id","cookbook-preview-"+i).put("type","image").put("image_path",""));
    LibraryNavigation lib=(LibraryNavigation)get(h,"library");lib.query="beans";lib.category="Soup";lib.selected="r12";lib.page=2;set(h,"recipeTextPage",3);set(h,"savedPreviews",true);set(h,"savedPreviewIndex",2);
    Map<String,String> weekly=(Map<String,String>)get(h,"weeklyPages");weekly.put("recipe-mon","page2");
    SystemClock.now=start+3599000;idle(h);check(get(h,"tab").equals(tab),"59m59s stays "+tab);
    ((Runnable)get(h,"timer")).run();call(h,"render");check((Long)get(h,"recipeLastInput")==start,"clock/render do not reset recipe idle");
    SystemClock.now=start+3600000;idle(h);check(get(h,"tab").equals("Photos"),"exact hour returns "+tab);check(get(h,"photoId").equals("photo-a"),"last photo preserved");check(PhotoRotation.read(h.p,selected)==3&&PhotoScale.read(h.p,selected),"last photo angle and Fill preserved");check(lib.query.equals("beans")&&lib.category.equals("Soup")&&lib.selected.equals("r12")&&lib.page==2&&(Integer)get(h,"recipeTextPage")==3&&(Boolean)get(h,"savedPreviews")&&(Integer)get(h,"savedPreviewIndex")==2,"recipe browsing state preserved");check(weekly.get("recipe-mon").equals("page2"),"weekly page anchor independent");
   }finally{close(h);}
  }
  SystemClock.now=1000;Host h=host("Meal Plan");try{
   touch(h,0);touch(h,1);SystemClock.now+=3599000;h.dispatchKeyEvent(new KeyEvent(0,KeyEvent.KEYCODE_A));long reset=SystemClock.now;SystemClock.now+=1000;idle(h);check(get(h,"tab").equals("Meal Plan"),"real key resets deadline");
   SystemClock.now=reset+3600000;h.onPause();idle(h);check(get(h,"tab").equals("Meal Plan"),"paused cannot switch");check(!((Handler)get(h,"handler")).hasCallback((Runnable)get(h,"recipeReturnTimer")),"paused timer cancelled");h.onResume();check(get(h,"tab").equals("Photos"),"resume evaluates expired deadline");
   set(h,"tab","Meal Plan");touch(h,0);touch(h,1);long input=(Long)get(h,"recipeLastInput");FrameSession s=(FrameSession)call(h,"session");Host target=host("Meal Plan");try{call(target,"restoreSession",new Class[]{FrameSession.class},FrameSession.decode(s.encode()));SystemClock.now=input+3599000;idle(target);check(get(target,"tab").equals("Meal Plan"),"recreation retains old idle age");SystemClock.now+=1000;idle(target);check(get(target,"tab").equals("Photos"),"recreation does not grant new hour");}finally{close(target);}
   set(h,"tab","Meal Plan");touch(h,0);touch(h,1);input=SystemClock.now;android.app.AlertDialog dialog=new android.app.AlertDialog(h);call(h,"trackDialog",new Class[]{android.app.AlertDialog.class},dialog);SystemClock.now+=3600000;idle(h);check(get(h,"tab").equals("Meal Plan"),"dialog blocks expired return");check(!((Handler)get(h,"handler")).hasCallback((Runnable)get(h,"recipeReturnTimer")),"dialog no idle loop");call(h,"untrackDialog",new Class[]{android.app.AlertDialog.class},dialog);check(get(h,"tab").equals("Photos"),"close evaluates safely");
   set(h,"tab","Meal Plan");touch(h,0);SystemClock.now+=3600000;idle(h);check(get(h,"tab").equals("Meal Plan"),"in flight wake/touch blocks return");touch(h,1);idle(h);check(get(h,"tab").equals("Meal Plan"),"gesture completion resets hour");
  }finally{close(h);}
 }
 static void boundaries()throws Exception{
  SystemClock.now=1000;Host h=host("Cookbook");try{
   touch(h,0);touch(h,1);Handler queue=(Handler)get(h,"handler");Runnable expiry=(Runnable)get(h,"recipeReturnTimer");check(queue.delays.get(expiry)==3600000L,"one bounded truthful hour callback");
   SystemClock.now+=3599000;idle(h);check(queue.delays.get(expiry)==1000L,"remaining one second at 59m59");
   EditText editor=new EditText(h);h.focus=editor;SystemClock.now+=1000;idle(h);check(get(h,"tab").equals("Cookbook")&&!queue.hasCallback(expiry),"focused editor blocks with no polling");h.focus=null;idle(h);check(get(h,"tab").equals("Photos"),"editor closed evaluates exact expired deadline");
   check(!queue.hasCallback(expiry),"Photos has no navigation idle timer");
   set(h,"tab","Meal Plan");touch(h,0);touch(h,1);long last=(Long)get(h,"recipeLastInput");set(h,"busy",true);call(h,"poll");((Runnable)get(h,"poller")).run();call(h,"render");check((Long)get(h,"recipeLastInput")==last,"actual poll/poller/render preserve idle age");set(h,"busy",false);
   android.app.AlertDialog dialog=(android.app.AlertDialog)call(h,"inputDialog");call(h,"trackDialog",new Class[]{android.app.AlertDialog.class},dialog);SystemClock.now+=3600000;dialog.dispatchKeyEvent(new KeyEvent(0,KeyEvent.KEYCODE_A));check((Long)get(h,"recipeLastInput")==SystemClock.now,"actual dialog key resets idle");call(h,"untrackDialog",new Class[]{android.app.AlertDialog.class},dialog);check(get(h,"tab").equals("Meal Plan"),"real dialog input prevents return on close");
   final int[] delegated={0};android.view.inputmethod.InputConnection base=(android.view.inputmethod.InputConnection)Proxy.newProxyInstance(ClockReturnTest.class.getClassLoader(),new Class[]{android.view.inputmethod.InputConnection.class},(o,m,a)->{delegated[0]++;return m.getReturnType()==boolean.class?true:null;});EditText.connection=base;
   RecipeSearchInput search=new RecipeSearchInput(h,()->h.onUserInteraction());android.view.inputmethod.InputConnection ime=search.onCreateInputConnection(new android.view.inputmethod.EditorInfo());
   for(int i=0;i<5;i++){SystemClock.now+=1000;if(i==0)ime.commitText("beans",1);if(i==1)ime.setComposingText("bean",1);if(i==2)ime.deleteSurroundingText(1,0);if(i==3)ime.sendKeyEvent(new KeyEvent(0,29));if(i==4)ime.performEditorAction(3);check((Long)get(h,"recipeLastInput")==SystemClock.now,"IME input resets "+i);}
   check(delegated[0]==5,"IME changes delegate unchanged");search.requestFocus();SystemClock.now+=1000;search.onKeyPreIme(KeyEvent.KEYCODE_BACK,new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK));check(!search.hasFocus()&&(Long)get(h,"recipeLastInput")==SystemClock.now,"Back closes editor focus and resets activity");SystemClock.now+=1000;search.onTextContextMenuItem(1);check((Long)get(h,"recipeLastInput")==SystemClock.now,"context menu edit counts as input");last=(Long)get(h,"recipeLastInput");SystemClock.now+=5000;search.setText("model refresh");check((Long)get(h,"recipeLastInput")==last,"programmatic text refresh does not reset idle");
   SystemClock.now+=1;h.dispatchGenericMotionEvent(MotionEvent.obtain(0,0,MotionEvent.ACTION_SCROLL,0,0,0));check((Long)get(h,"recipeLastInput")==SystemClock.now,"scroll input resets");
   long stamp=(Long)get(h,"recipeLastInput");h.onPause();SystemClock.now+=3600000;h.dispatchKeyEvent(new KeyEvent(0,29));dialog.dispatchKeyEvent(new KeyEvent(0,29));check((Long)get(h,"recipeLastInput")==stamp,"background real/synthetic input ignored");idle(h);check(get(h,"tab").equals("Meal Plan"),"background expiry never navigates");h.onResume();check(get(h,"tab").equals("Photos"),"resume handles elapsed background deadline");
   FrameSettings settings=(FrameSettings)get(h,"display");settings.idleEnabled=true;settings.idleTimeout=300000;settings.idleLevel=.4f;settings.nightEnabled=true;settings.nightStart=1320;settings.nightEnd=420;settings.nightLevel=.1f;
   set(h,"tab","Meal Plan");touch(h,0);touch(h,1);SystemClock.now+=3600000;call(h,"applyDisplayBrightness");float before=h.getWindow().getAttributes().screenBrightness;idle(h);check(h.getWindow().getAttributes().screenBrightness==before,"return does not wake or change brightness");check(settings.idleTimeout==300000&&settings.idleLevel==.4f&&settings.nightStart==1320&&settings.nightEnd==420&&settings.nightLevel==.1f,"all requested display preferences unchanged");
   FrameSession session=(FrameSession)call(h,"session");session.weeklyPages.put("weekly-id","2:3");String[] current=session.encode();FrameSession decoded=FrameSession.decode(current);check(decoded.recipeLastInput==session.recipeLastInput&&decoded.weeklyPages.equals(session.weeklyPages),"navigation age independent of weekly anchors");String[] legacy=Arrays.copyOf(current,14);check(FrameSession.decode(legacy)!=null,"14-field legacy accepted");String[] weekly=Arrays.copyOf(current,17);weekly[14]="weekly.v1";weekly[15]="weekly-id";weekly[16]="2:3";check(FrameSession.decode(weekly).weeklyPages.equals(session.weeklyPages),"weekly.v1 legacy accepted");
   set(h,"tab","Photos");((PhotoControls)get(h,"photoControls")).visible=false;call(h,"render");TextView old=(TextView)get(h,"photoClock");set(h,"tab","Meal Plan");call(h,"render");check(get(h,"photoClock")==null&&old.getParent()==null,"clock removed outside Photos");
   LinearLayout body=new LinearLayout(h);set(h,"body",body);call(h,"renderCard",new Class[]{JSONObject.class},new JSONObject().put("type","clock"));call(h,"refreshClocks");check(!((TextView)get(h,"clock")).getText().toString().isEmpty(),"existing clock card still renders");
  }finally{close(h);EditText.connection=null;}check(!((Handler)get(h,"handler")).hasCallback((Runnable)get(h,"recipeReturnTimer")),"destroy cancels return callback");
 }
 static void pages()throws Exception {
  SystemClock.now=1000;Host h=host("Cookbook");try {
   JSONObject r=new JSONObject().put("id","r0").put("title","Beans").put("category","Soup").put("detail_path","").put("ingredients",new JSONArray().put("Many beans")).put("steps",new JSONArray().put("Stir gently. "+String.join(" ",Collections.nCopies(500,"Simmer until tender."))));
   set(h,"recipes",new JSONArray().put(r));call(h,"render");check(get(h,"searchField") instanceof RecipeSearchInput,"actual production grid uses IME-aware search");
   LibraryNavigation lib=(LibraryNavigation)get(h,"library");lib.selected="r0";call(h,"render");LinearLayout body=(LinearLayout)get(h,"body");ResponsiveRecipeView detail=(ResponsiveRecipeView)body.getChildAt(0);
   long last=(Long)get(h,"recipeLastInput");SystemClock.now+=1000;detail.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(540,View.MeasureSpec.EXACTLY));check((Long)get(h,"recipeLastInput")==last,"actual recipe measurement/page-restoration callback not input");
   Field f=ResponsiveRecipeView.class.getDeclaredField("next");f.setAccessible(true);TextView next=(TextView)f.get(detail);SystemClock.now+=1000;next.performClick();check((Long)get(h,"recipeLastInput")==SystemClock.now&&(Integer)get(h,"recipeTextPage")==1,"actual text page button resets deadline");
   set(h,"tab","Meal Plan");String hash="";JSONObject geometry=new JSONObject(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("tests/verified-legacy-geometry.json")),"UTF-8"));Field values=JSONObject.class.getDeclaredField("values");values.setAccessible(true);hash=((Map<?,?>)values.get(geometry)).keySet().iterator().next().toString();
   WeeklyLayout.Panel[] panels=WeeklyLayout.resolve("",hash,1280,800);WeeklyPanelView weekly=new WeeklyPanelView(h,new ImageView(h),panels,0xffffffff);Field canvas=WeeklyPanelView.class.getDeclaredField("canvas");canvas.setAccessible(true);last=(Long)get(h,"recipeLastInput");((View)canvas.get(weekly)).layout(0,0,320,500);check((Long)get(h,"recipeLastInput")==last,"weekly layout callback not input");f=WeeklyPanelView.class.getDeclaredField("next");f.setAccessible(true);SystemClock.now+=1000;((TextView)f.get(weekly)).performClick();check((Long)get(h,"recipeLastInput")==SystemClock.now,"weekly page button resets deadline");
  } finally {close(h);}
 }
 public static void main(String[] args)throws Exception{if(args.length>0){returns();return;}clock();returns();boundaries();pages();System.out.println("PASS clock and recipe return: "+checks+" production wiring assertions");}
}
