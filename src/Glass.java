package io.lan.batterylink;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

// Shared, static surfaces. Nothing here needs screen capture or a live blur.
final class Glass {
    static final int INK=0xff123349, MUTED=0xff304e62, TEAL=0xff006559,
        WARN=0xff984017, WHITE=Color.WHITE, MINT=0xffd9f3eb;
    static int dp(Context a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    static void screen(Activity a,View root){
        Window w=a.getWindow();
        w.setStatusBarColor(0xffd7edea);w.setNavigationBarColor(0xffeaf5f6);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.setBackground(new Frost());
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
    }
    static GradientDrawable surface(Context c){
        return Frost.panel(dp(c,24),dp(c,1),0xf8fcffff,0xd9f0f8ff);
    }
    static GradientDrawable tint(Context c,boolean blue){
        return Frost.panel(dp(c,16),dp(c,1),0xfaffffff,blue?0xf0dbeafa:0xf0d4f3e9);
    }
    static void badge(ImageView v,int icon,boolean warn){
        Context c=v.getContext();
        v.setImageDrawable(new Symbol(icon,warn?WARN:TEAL,dp(c,22)));
        v.setBackground(Frost.panel(dp(c,13),dp(c,1),WHITE,warn?0xffffe6d6:MINT));
        int p=dp(c,8);v.setPadding(p,p,p,p);
    }
    static void action(Button b,boolean primary,boolean warn){
        Context c=b.getContext();
        int accent=warn?WARN:TEAL;
        b.setTextSize(16);b.setTypeface(Typeface.DEFAULT_BOLD);b.setAllCaps(false);
        b.setElevation(0);b.setStateListAnimator(null);b.setBackgroundTintList(null);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(c,48));
        int[][] states={{-android.R.attr.state_enabled},{}};
        b.setTextColor(new ColorStateList(states,new int[]{0xff57707b,primary?WHITE:accent}));
        StateListDrawable fill=new StateListDrawable();
        fill.addState(states[0],Frost.panel(dp(c,15),0,0xffe0e9ec,0xffd9e4e8));
        fill.addState(states[1],Frost.panel(dp(c,15),primary?0:dp(c,1),
            primary?accent:0xfff6fffe,primary?(warn?0xff823916:0xff005960):(warn?0xffffe8dc:0xffd6f1ed)));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x45ffffff:0x30008277),fill,null));
        b.setPadding(dp(c,10),dp(c,11),dp(c,10),dp(c,11));
    }
    static void choice(CompoundButton b){
        Context c=b.getContext();
        b.setTextSize(16);b.setTextColor(INK);b.setMinHeight(dp(c,48));
        b.setButtonTintList(ColorStateList.valueOf(TEAL));
        b.setPadding(dp(c,6),dp(c,6),dp(c,4),dp(c,6));
    }
    static void field(EditText e,boolean compact){
        Context c=e.getContext();
        e.setTextColor(INK);e.setHintTextColor(0xff476375);e.setTextSize(16);
        e.setBackgroundTintList(null);
        StateListDrawable fill=new StateListDrawable();
        for(boolean focused:new boolean[]{true,false}){
            GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(c,13));bg.setColor(WHITE);
            bg.setStroke(dp(c,focused?2:1),focused?TEAL:0xff829fa9);
            fill.addState(focused?new int[]{android.R.attr.state_focused}:new int[]{},bg);
        }
        e.setBackground(fill);e.setMinHeight(dp(c,48));
        int p=dp(c,compact?4:12);e.setPadding(p,dp(c,8),p,dp(c,8));
    }
    static LinearLayout body(Activity a){
        LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(a,20),dp(a,4),dp(a,20),dp(a,12));return panel;
    }
    static AlertDialog.Builder dialog(Activity a,int icon,String title,LinearLayout panel){
        LinearLayout head=new LinearLayout(a);head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(a,18),dp(a,18),dp(a,18),dp(a,12));
        ImageView mark=new ImageView(a);badge(mark,icon,icon==Symbol.POWER);
        head.addView(mark,dp(a,40),dp(a,40));
        TextView titleView=new TextView(a);titleView.setText(title);titleView.setTextSize(20);
        titleView.setTextColor(INK);titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setPadding(dp(a,10),0,0,0);
        if(Build.VERSION.SDK_INT>=28)titleView.setAccessibilityHeading(true);
        head.addView(titleView,-1,-2);
        ScrollView scroll=new ScrollView(a);scroll.addView(panel);
        return new AlertDialog.Builder(a,android.R.style.Theme_Material_Light_Dialog_Alert)
            .setCustomTitle(head).setView(scroll);
    }
    static void show(AlertDialog d){show(d,false);}
    static void show(AlertDialog d,boolean warn){
        Context c=d.getContext();Window w=d.getWindow();
        w.setBackgroundDrawable(Frost.panel(dp(c,26),dp(c,1),0xfffcffff,0xffe3f1f7));
        w.setDimAmount(.42f);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
        int width=Math.min(480,c.getResources().getConfiguration().screenWidthDp-28);
        w.setLayout(dp(c,width),WindowManager.LayoutParams.WRAP_CONTENT);
        for(int id:new int[]{DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_POSITIVE}){
            Button b=d.getButton(id);if(b==null||b.getVisibility()==View.GONE)continue;
            boolean primary=id==DialogInterface.BUTTON_POSITIVE;
            action(b,primary,warn&&primary);
            b.setMinWidth(dp(c,76));b.setMinimumHeight(dp(c,48));
            b.setPadding(dp(c,18),dp(c,10),dp(c,18),dp(c,10));
            if(b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams){
                ViewGroup.MarginLayoutParams lp=(ViewGroup.MarginLayoutParams)b.getLayoutParams();
                lp.setMargins(dp(c,4),0,dp(c,4),dp(c,4));b.setLayoutParams(lp);
            }
        }
    }
    static void qr(ImageView image){
        Context c=image.getContext();
        image.setBackground(Frost.panel(dp(c,18),dp(c,1),WHITE,WHITE));
        int p=dp(c,8);image.setPadding(p,p,p,p);
        image.setMaxHeight(dp(c,300));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
    }
    static void digits(TextView v,int max){
        Context c=v.getContext();v.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        v.setGravity(Gravity.CENTER);v.setTextColor(TEAL);
        v.setBackground(tint(c,false));int p=dp(c,10);v.setPadding(p,p,p,p);
        v.setMaxLines(max>24?1:2);
        v.setAutoSizeTextTypeUniformWithConfiguration(12,max,1,TypedValue.COMPLEX_UNIT_SP);
    }
}
