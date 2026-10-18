package com.ian.frame;

import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Small native API23 display menu. The host owns policy, lifecycle and persistence. */
final class FrameDisplayControls {
    interface Host {
        void changed(boolean recreate);
        void lockCurrent();
        void advanced();
        void updater();
        boolean touch(MotionEvent event);
        void input();
        void opened(AlertDialog dialog);
        void closed(AlertDialog dialog);
    }
    private final Activity activity;
    private final FrameSettings settings;
    private final Host host;
    private final FrameAppearance colors;
    private final boolean sensors;
    FrameDisplayControls(Activity activity, FrameSettings settings, Host host, boolean sensors) {
        this.activity=activity; this.settings=settings; this.host=host; this.sensors=sensors;
        colors=new FrameAppearance(settings.light);
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(activity); view.setOrientation(1); view.setPadding(dp(20), dp(8), dp(20), dp(8));
        return view;
    }
    private TextView label(String value) {
        TextView view=new TextView(activity); view.setText(value); view.setTextSize(18); view.setTextColor(colors.foreground);
        view.setPadding(0,dp(8),0,dp(8)); return view;
    }
    private AlertDialog dialog(String title, LinearLayout content) {
        AlertDialog dialog=new AlertDialog(activity, settings.light ? android.R.style.Theme_Material_Light_Dialog_Alert : android.R.style.Theme_Material_Dialog_Alert) {
            public boolean dispatchTouchEvent(MotionEvent event) { return host.touch(event) || super.dispatchTouchEvent(event); }
            public boolean dispatchKeyEvent(KeyEvent event) { host.input(); return super.dispatchKeyEvent(event); }
            public boolean dispatchGenericMotionEvent(MotionEvent event) { host.input(); return super.dispatchGenericMotionEvent(event); }
        };
        ScrollView scroll=new ScrollView(activity); scroll.addView(content);
        dialog.setTitle(title); dialog.setView(scroll);
        dialog.setOnDismissListener(d -> host.closed(dialog));
        return dialog;
    }
    private void show(AlertDialog dialog) {
        dialog.show();
        for (int button : new int[]{-1,-2,-3}) if (dialog.getButton(button)!=null) dialog.getButton(button).setTextColor(colors.accent);
        host.opened(dialog);
    }
    private void row(LinearLayout column, String title, Runnable click) {
        TextView view=label(title); view.setMinHeight(dp(56)); view.setGravity(Gravity.CENTER_VERTICAL);
        view.setFocusable(true); view.setBackgroundColor(colors.surface); view.setContentDescription(title);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=dp(5); column.addView(view,lp);
        view.setPadding(dp(12),dp(8),dp(12),dp(8)); view.setOnClickListener(v -> { host.input(); click.run(); });
    }
    void menu() {
        LinearLayout content=column(); AlertDialog dialog=dialog("Frame settings",content);
        row(content,"Orientation · "+settings.orientationLabel(),() -> { dialog.dismiss(); orientation(); });
        row(content,"Theme · "+(settings.light?"Light":"Dark"),() -> { dialog.dismiss(); theme(); });
        row(content,"Active brightness · "+(settings.active<0?"System":percent(settings.active)),() -> { dialog.dismiss(); brightness(); });
        row(content,"Inactivity dim · "+(settings.idleEnabled?settings.idleTimeout/60000+" min / "+percent(settings.idleLevel):"Off"),() -> { dialog.dismiss(); idle(); });
        row(content,"Night schedule · "+(settings.nightEnabled?time(settings.nightStart)+"–"+time(settings.nightEnd):"Off"),() -> { dialog.dismiss(); night(); });
        content.addView(label("Touch resets inactivity dim and lifts night dim for 2 minutes. The first touch on a dimmed display only wakes it. Brightness affects Frame while it is open."));
        if (FrameUpdateGate.ENABLED) row(content,"Updater · Status / Disable",() -> { dialog.dismiss(); host.updater(); });
        row(content,"Advanced · Content source / Original photos",() -> { dialog.dismiss(); host.advanced(); });
        dialog.setButton(-2,"Close",(d,w)->{}); show(dialog);
    }
    void orientation() {
        LinearLayout content=column(); AlertDialog dialog=dialog("Orientation",content);
        content.addView(label(sensors ? "Auto uses the available accelerometer for all four rotations. Manual choices work without sensors." : "No accelerometer reported. Auto falls back to Landscape. Manual choices work without sensors."));
        content.addView(label("Lock current orientation keeps the displayed rotation until you choose Auto or a manual orientation."));
        row(content,"Lock current orientation",() -> { dialog.dismiss(); host.lockCurrent(); });
        if (settings.orientation==FrameSettings.LOCK_CURRENT) content.addView(label(settings.orientationLabel()));
        for (int i=0;i<FrameSettings.LOCK_CURRENT;i++) {
            final int choice=i;
            row(content,(settings.orientation==i?"✓ ":"")+(i==FrameSettings.AUTO?"Auto · Unlock / sensor rotation":FrameSettings.ORIENTATIONS[i]),() -> { settings.orientation=choice; dialog.dismiss(); host.changed(false); });
        }
        dialog.setButton(-2,"Cancel",(d,w)->{}); show(dialog);
    }
    private void theme() {
        LinearLayout content=column(); AlertDialog dialog=dialog("Theme",content);
        for (boolean light : new boolean[]{false,true}) row(content,light?"Light":"Dark",() -> {
            boolean changed=settings.light!=light; settings.light=light; dialog.dismiss(); host.changed(changed);
        });
        dialog.setButton(-2,"Cancel",(d,w)->{}); show(dialog);
    }
    private CheckBox check(LinearLayout content,String text,boolean checked) {
        CheckBox box=new CheckBox(activity); box.setText(text); box.setTextSize(18); box.setTextColor(colors.foreground);
        box.setMinHeight(dp(48)); box.setChecked(checked); content.addView(box); return box;
    }
    private SeekBar slider(LinearLayout content,String name,float value) {
        TextView title=label(name+" · "+percent(value)); content.addView(title);
        SeekBar slider=new SeekBar(activity); slider.setMax(99); slider.setProgress(Math.round(FrameSettings.level(value)*100)-1);
        slider.setContentDescription(name+" percent"); slider.setMinimumHeight(dp(48)); content.addView(slider,new LinearLayout.LayoutParams(-1,dp(48)));
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(colors.accent));
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(colors.accent));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int progress,boolean user) { title.setText(name+" · "+(progress+1)+"%"); }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        }); return slider;
    }
    private static float value(SeekBar slider) { return (slider.getProgress()+1)/100f; }
    private static String percent(float value) { return Math.round(value*100)+"%"; }
    private static String time(int minute) { return String.format(Locale.US,"%02d:%02d",minute/60,minute%60); }
    private void brightness() {
        LinearLayout content=column(); AlertDialog dialog=dialog("Active brightness",content);
        CheckBox system=check(content,"Use system brightness",settings.active<0);
        SeekBar slider=slider(content,"Brightness",settings.active<0?.5f:settings.active); slider.setEnabled(!system.isChecked());
        system.setOnCheckedChangeListener((button,checked)->slider.setEnabled(!checked));
        dialog.setButton(-1,"Save",(d,w)->{ settings.active=system.isChecked()?-1f:value(slider); host.changed(false); });
        dialog.setButton(-2,"Cancel",(d,w)->{}); show(dialog);
    }
    private void idle() {
        LinearLayout content=column(); AlertDialog dialog=dialog("Inactivity dim",content);
        CheckBox enabled=check(content,"Enable inactivity dim",settings.idleEnabled);
        content.addView(label("Suggested: 2 minutes, 10%. Only touch activity resets this timer."));
        RadioGroup timeouts=new RadioGroup(activity); int selected=0;
        int[] minutes={1,2,5,10,30,60};
        for (int i=0;i<minutes.length;i++) {
            RadioButton button=new RadioButton(activity); button.setId(100+i); button.setText(minutes[i]+" minutes"); button.setTextColor(colors.foreground); button.setMinHeight(dp(48));
            timeouts.addView(button); if (settings.idleTimeout==minutes[i]*60000L) selected=i;
        }
        timeouts.check(100+selected); content.addView(timeouts);
        SeekBar level=slider(content,"Dim brightness",settings.idleLevel);
        dialog.setButton(-1,"Save",(d,w)->{ settings.idleEnabled=enabled.isChecked(); settings.idleTimeout=minutes[timeouts.getCheckedRadioButtonId()-100]*60000L; settings.idleLevel=value(level); host.changed(false); });
        dialog.setButton(-2,"Cancel",(d,w)->{}); show(dialog);
    }
    private void night() {
        LinearLayout content=column(); AlertDialog dialog=dialog("Local night schedule",content);
        CheckBox enabled=check(content,"Enable night schedule",settings.nightEnabled);
        content.addView(label("Proposed times below are inactive until enabled and saved. Uses the frame’s local timezone. Equal start/end means no night interval."));
        final int[] times={settings.nightStart,settings.nightEnd};
        Button start=new Button(activity), end=new Button(activity);
        start.setText("Start · "+time(times[0])); end.setText("End · "+time(times[1]));
        content.addView(start); content.addView(end);
        start.setOnClickListener(v->pickTime("Night starts",times[0],minute->{times[0]=minute; start.setText("Start · "+time(minute));}));
        end.setOnClickListener(v->pickTime("Night ends",times[1],minute->{times[1]=minute; end.setText("End · "+time(minute));}));
        SeekBar level=slider(content,"Night brightness",settings.nightLevel);
        dialog.setButton(-1,"Save",(d,w)->{ settings.nightEnabled=enabled.isChecked(); settings.nightStart=times[0]; settings.nightEnd=times[1]; settings.nightLevel=value(level); host.changed(false); });
        dialog.setButton(-2,"Cancel",(d,w)->{}); show(dialog);
    }
    private interface TimeChoice { void accept(int minute); }
    private void pickTime(String title,int minute,TimeChoice choice) {
        LinearLayout content=column(); AlertDialog dialog=dialog(title,content);
        TimePicker picker=new TimePicker(activity); picker.setIs24HourView(true); picker.setHour(minute/60); picker.setMinute(minute%60); content.addView(picker);
        dialog.setButton(-1,"Set",(d,w)->choice.accept(picker.getHour()*60+picker.getMinute()));
        dialog.setButton(-2,"Cancel",(d,w)->{}); show(dialog);
    }
}
