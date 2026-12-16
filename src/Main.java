package io.lan.batterylink;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import io.lan.batterylink.Wire.Report;
import static io.lan.batterylink.Glass.*;

public class Main extends Activity {
    private static final int FOREST=0xff17455b, LIME=0xffb5f6e3;
    SharedPreferences p;
    LinearLayout page;
    ScrollView scroll;
    boolean resumed;
    int tab;
    LinearLayout nav,head;
    TextView headingText;
    final int[] offsets=new int[3];
    final Bundle details=new Bundle();
    TextView notificationState,updateState;
    final List<Card> cards=new ArrayList<>();
    TextView status,result,budget;
    Button version;
    Runnable afterPermission;
    PairFlow flow;
    final Handler handler=new Handler(Looper.getMainLooper());
    final Runnable refresh=new Runnable(){ public void run(){ update(); handler.postDelayed(this,3000); } };
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable bg(int color,int radius){
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout box(LinearLayout parent,int color,int top,int pad,boolean row) {
        LinearLayout v=new LinearLayout(this); v.setOrientation(row?0:1);
        v.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.START);
        if(color==WHITE)v.setBackground(Glass.surface(this));
        else if(color==FOREST)v.setBackground(Frost.panel(dp(20),dp(1),0xf91b5260,0xf22a4669));
        else if(color!=0)v.setBackground(bg(color,22));
        v.setPadding(dp(pad),dp(pad),dp(pad),dp(pad));
        add(parent,v,top);return v;
    }
    void add(LinearLayout parent,View v,int top){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);parent.addView(v,lp);
    }
    TextView txt(LinearLayout parent,String s,int size,int color,boolean bold,int top){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size); t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1.05f);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        add(parent,t,top);return t;
    }
    Button button(LinearLayout parent,String s,boolean primary,Runnable run) {
        Button b=new Button(this);b.setText(s);Glass.action(b,primary,false);
        b.setOnClickListener(v->run.run());add(parent,b,12);return b;
    }
    public void onCreate(Bundle saved){
        super.onCreate(saved);
        p=Monitor.prefs(this);Monitor.channels(this);
        Updates.initialize(this,false);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);Glass.screen(this,root);
        int side=dp(Math.max(16,(getResources().getConfiguration().screenWidthDp-580)/2));
        head=box(root,0,0,0,true);
        head.setPadding(side,dp(12),side,dp(9));
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setVerticalFadingEdgeEnabled(true);scroll.setFadingEdgeLength(dp(18));
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->updateHeading());
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        nav=box(root,0,0,0,true);
        nav.setBackground(Frost.panel(0,dp(1),0xf9fbffff,0xf1eaf5f6));
        nav.setPadding(dp(14),dp(6),dp(14),dp(6));
        page=new LinearLayout(this);page.setOrientation(1);
        page.setPadding(side,dp(2),side,dp(28));
        scroll.addView(page);setContentView(root);
        tab=Devices.peers(p).isEmpty() && p.contains("mine")?1:0;
        if(saved!=null){
            tab=saved.getInt("tab",tab);
            offsets[tab]=saved.getInt("top");
            Bundle b=saved.getBundle("details");if(b!=null)details.putAll(b);
        }
        render();
        if(saved==null && Updates.OPEN.equals(getIntent().getAction()))UpdateDialog.show(this);
    }
    protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putInt("tab",tab);out.putInt("top",scroll.getScrollY());out.putBundle("details",details);
    }
    protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(Updates.OPEN.equals(intent.getAction()))UpdateDialog.show(this);
    }
    boolean allowed(){
        NotificationManager m=getSystemService(NotificationManager.class);
        return m.areNotificationsEnabled() && m.getNotificationChannel(Monitor.ALERT).getImportance()!=0;
    }
    void codeDialog(){
        if(!on()){toast("请先恢复监测");return;}
        if(!sharing()||!p.contains("mine"))return;
        permission(()->{
            if(flow!=null)flow.close();
            flow=new PairFlow(this);flow.display(p.getString("mine",""));
        });
    }
    void manualCode(){
        String code=p.getString("mine",null);if(code==null)return;
        LinearLayout wrap=Glass.body(this);
        txt(wrap,"在另一部手机点「手动输入配对码」，按顺序输入下面两行。",15,MUTED,false,0);
        String s=Wire.format(code);
        TextView v=txt(wrap,s.substring(0,14)+"\n"+s.substring(15),22,TEAL,true,16);
        Glass.digits(v,22);
        txt(wrap,"配对码相当于密钥，请勿转发。输入完成后点「发送测试提醒」。",14,MUTED,false,14);
        AlertDialog d=Glass.dialog(this,Symbol.KEY,"本机配对码",wrap)
            .setPositiveButton("知道了",null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);Glass.show(d);
    }

    boolean on(){return p.getBoolean("on",false);}
    boolean sharing(){return p.getBoolean("sharing",false);}
    boolean extra(){return p.getBoolean("extra",false);}
    protected void onResume(){
        super.onResume();resumed=true;
        if(on() && !Monitor.running && Devices.configured(p) && allowed())
            startForegroundService(new Intent(this,Monitor.class));
        refresh.run();
    }
    protected void onPause(){resumed=false;handler.removeCallbacksAndMessages(null);super.onPause();}
    protected void onStop(){if(flow!=null)flow.close();super.onStop();}
    void scan(CheckBox mutual){
        if(Devices.configured(p)&&!on()){toast("请先恢复监测");return;}
        String mode=sharing()&&extra()?"型号、电量和已开启的详细状态":"型号、电量与充电状态";
        boolean invite=mutual.isChecked();mutual.setChecked(false);
        permission(()->startActivityForResult(new Intent(this,Scan.class)
            .putExtra("mutual",invite).putExtra("mode",mode),21));
    }
    protected void onActivityResult(int request,int resultCode,Intent data){
        super.onActivityResult(request,resultCode,data);
        if(Offline.result(this,request,resultCode,data))return;
        if(request!=21)return;
        if(resultCode==RESULT_FIRST_USER){entry(null);return;}
        if(resultCode!=RESULT_OK||data==null)return;
        String qr=data.getStringExtra("qr"),code;
        try{code=Pair.code(qr);}catch(Exception invalid){toast("无法识别配对码");return;}
        if(code.equals(p.getString("mine",""))){toast("不能添加本机");return;}
        boolean added=addDevice(code,"",true);
        if(data.getBooleanExtra("mutual",false)){
            if(flow!=null)flow.close();
            flow=new PairFlow(this);flow.invite(qr);
        }else toast(added?"已添加设备，本机共享设置未更改":"这台设备已在列表中");
    }
    boolean addDevice(String code,String name,boolean showDevices){
        List<String> codes=Devices.peers(p);
        if(code.equals(p.getString("mine","")))return false;
        if(showDevices)tab=0;
        if(codes.contains(code)){render();return false;}
        boolean enable=on()||!Devices.configured(p);
        codes.add(code);
        String id=new Wire(code).topic;
        p.edit().putString("peers",TextUtils.join(",",codes)).putString("name"+id,name).putBoolean("manual"+id,!name.isEmpty())
            .putBoolean("on",enable).apply();
        restart();return true;
    }
    void request(String id){
        if(tab!=0 || !resumed || !on() || cards.isEmpty() || !allowed())return;
        Intent i=new Intent(this,Monitor.class).setAction(Monitor.REFRESH);
        if(id!=null)i.putExtra("target",id);
        startForegroundService(i);
    }
    void restart(){
        offsets[tab]=scroll.getScrollY();
        stopService(new Intent(this,Monitor.class));
        boolean enabled=on() && Devices.configured(p);
        if(enabled)startForegroundService(new Intent(this,Monitor.class));
        else p.edit().putBoolean("on",false).apply();
        render();
    }
    void settings(){
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));
    }
    void weight(View v,float w,int left){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,w);
        lp.leftMargin=dp(left);v.setLayoutParams(lp);
    }
    void select(int next){
        if(tab==next){scroll.smoothScrollTo(0,0);return;}
        offsets[tab]=scroll.getScrollY();
        tab=next;
        render();
    }
    void navigation(){
        nav.removeAllViews();
        String[] titles={"设备","本机","设置"};
        for(int i=0;i<3;i++){
            final int index=i;
            boolean active=tab==i;
            TextView item=txt(nav,titles[i],14,active?TEAL:MUTED,active,0);
            weight(item,1,i==0?0:6);
            item.setGravity(Gravity.CENTER);item.setSelected(active);
            item.setCompoundDrawables(null,new Symbol(i,active?TEAL:MUTED,dp(23)),null,null);
            item.setCompoundDrawablePadding(dp(3));
            item.setPadding(0,dp(7),0,dp(7));
            item.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x26006b62),
                bg(active?0xffd2f2e8:Color.TRANSPARENT,17),null));
            item.setOnClickListener(v->select(index));
        }
    }
    void updateHeading(){
        if(tab!=1 || cards.isEmpty())return;
        Card local=cards.get(0);
        boolean compact=local.hero.getHeight()>0&&scroll.getScrollY()>=local.card.getTop();
        String label=compact?"本机 · "+local.pct.getText():"本机状态";
        if(!label.contentEquals(headingText.getText()))headingText.setText(label);
        int color=compact?(local.report!=null&&local.report.band()>0?WARN:TEAL):INK;
        if(headingText.getCurrentTextColor()!=color)headingText.setTextColor(color);
    }
    void render(){
        result=budget=notificationState=updateState=null;
        page.removeAllViews();cards.clear();
        navigation();
        List<String> peers=Devices.peers(p);
        head.removeAllViews();
        headingText=txt(head,new String[]{"设备看板","本机状态","设置"}[tab],26,INK,true,0);
        headingText.setAutoSizeTextTypeUniformWithConfiguration(14,26,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        headingText.setMaxLines(1);weight(headingText,1,0);
        if(Build.VERSION.SDK_INT>=28)headingText.setAccessibilityHeading(true);
        version=button(head,"",false,()->UpdateDialog.show(this));
        version.setTextSize(14);version.setMaxWidth(dp(Math.max(108,getResources().getConfiguration().screenWidthDp/2-16)));
        version.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        status=txt(page,"",14,MUTED,false,5);
        if(Devices.configured(p) && !on())button(page,"恢复监测",true,()->permission(()->{
            p.edit().putBoolean("on",true).apply();restart();
        }));
        if(tab==2){
            preferences();
        }else if(tab==1){
            Button share=button(page,sharing()?"显示配对二维码":"开启本机电量共享",true,this::share);
            share.setCompoundDrawables(new Symbol(Symbol.SHARE,WHITE,dp(21)),null,null,null);
            cards.add(new Card(null));
            setting(box(page,WHITE,14,8,false),Symbol.SETTINGS,"管理共享与发送计划",
                sharing()?"调整共享范围和上报时间":"仅在本机预览，未向其他手机共享",()->select(2));
        }else if(peers.isEmpty()){
            LinearLayout intro=box(page,FOREST,20,20,false);
            TextView heading=txt(intro,"添加第一台手机",21,WHITE,true,0);
            heading.setCompoundDrawables(null,new Symbol(Symbol.SCAN,LIME,dp(38)),null,null);
            heading.setCompoundDrawablePadding(dp(14));
            txt(intro,"在另一部手机打开「本机」，开启电量共享。用这部手机扫对方的配对二维码。",15,0xffd9f6f0,false,12);
            addControls(box(page,WHITE,14,16,false));
            button(page,sharing()?"查看本机共享":"我要共享本机电量",false,()->select(1));
        }else{
            LinearLayout tools=box(page,0,14,0,true);
            weight(button(tools,"添加设备",true,this::addDialog),1,0);
            weight(button(tools,"刷新全部",false,this::refreshAll),1,10);
            for(String s:peers)cards.add(new Card(s));
        }
        update();
        int top=offsets[tab];
        scroll.scrollTo(0,0);
        TextView rendered=headingText;
        scroll.post(()->{if(rendered==headingText){scroll.scrollTo(0,top);updateHeading();}});
    }
    void share(){
        if(sharing()){codeDialog();return;}
        permission(()->{
            p.edit().putString("mine",p.getString("mine",Wire.generate())).putBoolean("sharing",true)
                .putBoolean("extra",false).putBoolean("on",true).apply();
            restart();codeDialog();
        });
    }
    void refreshAll(){
        if(!on()){toast("请先恢复监测");return;}
        if(!allowed()){settings();return;}
        request(null);toast("已请求刷新，30 秒内的重复请求会合并");
    }
    void addDialog(){
        LinearLayout wrap=Glass.body(this);
        AlertDialog dialog=Glass.dialog(this,Symbol.DEVICES,"添加设备",wrap).setNegativeButton("取消",null).create();
        addControls(wrap,dialog);Glass.show(dialog);
    }
    void addControls(LinearLayout parent,AlertDialog... dialogs){
            CheckBox mutual=new CheckBox(this);
            mutual.setText("同时邀请对方查看本机");Glass.choice(mutual);add(parent,mutual,0);
            TextView note=txt(parent,"",14,MUTED,false,0);
            Runnable explain=()->note.setText(mutual.isChecked()?
                "对方确认后，可查看本机型号、"+(sharing()&&extra()?"电量、开机时长、内存、存储和温度。":"电量与充电状态。详细共享可另行开启。"):
                !sharing()?"默认单向添加，本机未共享。":
                "本机已开启"+(extra()?"详细状态":"电量")+"共享。扫码不会给新设备本机配对码。");
            mutual.setOnCheckedChangeListener((v,checked)->explain.run());explain.run();
            Button scanButton=button(parent,"扫码添加",true,()->{if(dialogs.length>0)dialogs[0].dismiss();scan(mutual);});
            scanButton.setCompoundDrawables(new Symbol(Symbol.SCAN,WHITE,dp(21)),null,null,null);
            button(parent,"手动输入配对码",false,()->{if(dialogs.length>0)dialogs[0].dismiss();entry(null);});
    }
    LinearLayout section(String title){
        TextView label=txt(page,title,16,TEAL,true,22);
        if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);
        return box(page,WHITE,8,8,false);
    }
    TextView setting(LinearLayout panel,int icon,String title,String hint,Runnable action){
        if(panel.getChildCount()>0){
            View line=new View(this);line.setBackgroundColor(0x1f345e67);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(.7f)));
            lp.leftMargin=dp(58);lp.rightMargin=dp(8);panel.addView(line,lp);
        }
        LinearLayout row=box(panel,0,0,0,true);
        row.setPadding(dp(5),dp(13),dp(5),dp(13));
        row.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x25007168),bg(0,14),null));
        row.setOnClickListener(v->action.run());
        ImageView mark=new ImageView(this);Glass.badge(mark,icon,icon==Symbol.POWER);
        row.addView(mark,dp(38),dp(38));
        LinearLayout copy=box(row,0,0,0,false);weight(copy,1,13);
        txt(copy,title,16,INK,true,0);
        TextView sub=txt(copy,hint,14,MUTED,false,4);
        ImageView arrow=new ImageView(this);arrow.setImageDrawable(new Symbol(Symbol.NEXT,MUTED,dp(18)));
        row.addView(arrow,dp(18),dp(18));
        return sub;
    }
    void preferences(){
        LinearLayout group=section("共享与隐私");
        setting(group,Symbol.SHARE,sharing()?"显示配对二维码":"开启本机共享",
            sharing()?"仅向可信设备展示":"当前仅接收，开启后共享型号和电量",this::share);
        if(sharing()){
            setting(group,Symbol.EYE,"详细状态共享",extra()?"已开启 · 内存、存储、开机时长与温度":"已关闭 · 只共享型号、电量与充电状态",()->{
                if(extra()){p.edit().putBoolean("extra",false).apply();restart();return;}
                confirm(Symbol.SHARE,"向所有持码者共享？","开启后，持有此配对码的设备都能查看本机内存、存储、开机时长和温度。"
                    +(p.getBoolean("instant",true)?"对方也可以请求刷新。":""),"开启共享",()->permission(()->{
                    p.edit().putBoolean("extra",true).apply();restart();
                }));
            });
            if(on())setting(group,Symbol.PULSE,"发送测试提醒","验证其他手机能否收到",()->permission(()->{
                startForegroundService(new Intent(this,Monitor.class).setAction(Monitor.TEST));toast("正在发送测试");
            }));
            setting(group,Symbol.KEY,"更换配对码","使旧码失效，需重新配对",()->confirm(Symbol.KEY,"更换配对码？","所有旧码都将失效。其他手机需要移除旧设备并添加新码。","更换",()->{
                p.edit().putString("mine",Wire.generate()).apply();restart();if(on())codeDialog();
            }));
            setting(group,Symbol.POWER,"停止本机共享","清除本机配对码，保留接收列表",()->confirm(Symbol.POWER,"停止共享？","本机将停止上报并清除配对码，接收列表不受影响。","停止",()->{
                p.edit().remove("mine").putBoolean("sharing",false).putBoolean("extra",false).apply();restart();
            })).setTextColor(WARN);
        }
        Plan plan=Devices.plan(p);
        group=section("发送计划");
        setting(group,Symbol.CLOCK,"发送时间与间隔",plan.summary(),()->new ScheduleDialog(this).show());
        budget=txt(group,"",14,TEAL,true,0);budget.setPadding(dp(10),dp(6),dp(10),dp(9));
        group=section("通知与监测");
        notificationState=setting(group,Symbol.BELL,"通知与后台设置","",this::settings);
        setting(group,Symbol.PULSE,"本机通知自检","仅在本机模拟一次低电量提醒",()->permission(this::selfTest));
        result=txt(group,"",14,MUTED,false,4);result.setPadding(dp(10),0,dp(10),dp(10));
        if(on())setting(group,Symbol.POWER,"暂停全部监测","暂停发送与接收，保留配对信息",()->confirm(Symbol.POWER,"暂停监测？","暂停期间收不到低电量提醒。之后可在任一页面恢复。","暂停",()->{
            p.edit().putBoolean("on",false).apply();restart();
        }));
        group=section("应用");
        updateState=setting(group,Symbol.DOWNLOAD,"版本更新","",()->UpdateDialog.show(this));
        setting(group,Symbol.EYE,"隐私与使用说明","配对权限、后台运行与刷新额度",this::guide);
    }
    void guide(){
        LinearLayout wrap=Glass.body(this);
        String[][] tips={
            {"配对与撤销","持有配对码的人可长期读取和发送该主题的消息。移除设备只会清除本机记录。要撤销权限，请在共享手机更换配对码。"},
            {"数据与隐私","电量和详细状态在手机上加密。ntfy.sh 可见连接地址、主题和时间。设备备注仅存本机。"},
            {"手动刷新","刷新消耗互动额度。对方需开启详细共享和远程刷新。中转连接正常也可能暂时收不到对方上报。"},
            {"后台与通知","请允许通知、自启动、后台联网和运行。手机休眠时上报可能延后。"}
        };
        for(int i=0;i<tips.length;i++){
            txt(wrap,tips[i][0],16,TEAL,true,i==0?0:16);
            txt(wrap,tips[i][1],15,INK,false,5);
        }
        Glass.show(Glass.dialog(this,Symbol.EYE,"隐私与使用说明",wrap).setPositiveButton("知道了",null).create());
    }
    void update(){
        boolean ready=Updates.ready(this);
        version.setText(ready?"安装 "+Updates.pending(this):"更新 · "+Updates.current(this));
        if(!Boolean.valueOf(ready).equals(version.getTag())){
            version.setTag(ready);Glass.action(version,ready,false);version.setTextSize(14);
            version.setCompoundDrawables(new Symbol(Symbol.DOWNLOAD,ready?WHITE:TEAL,dp(17)),null,null,null);
            version.setCompoundDrawablePadding(dp(5));
        }
        long today=System.currentTimeMillis()/86400000;
        Plan plan=Devices.plan(p);
        int left=Math.max(0,plan.interactive()-(p.getLong("day",-1)==today?p.getInt("used",0):0));
        if(tab==2){
            long next=p.getLong("nextSlot",0);
            int total=p.getLong("day",-1)==today?p.getInt("totalAttempts",0):0;
            budget.setText("每天计划 "+plan.count()+" 条  ·  今日尝试 "+total+" 条"+
                (sharing()&&on()&&next>System.currentTimeMillis()?"\n下次计划 "+android.text.format.DateFormat.format("HH:mm",next):""));
            notificationState.setText(allowed()?"通知已开启 · 20% 和 10% 各提醒一次":"通知未开启，点此检查系统权限");
            notificationState.setTextColor(allowed()?MUTED:WARN);
            int minutes=Updates.interval(this);
            updateState.setText(ready?"新版 "+Updates.pending(this)+" 已就绪":"当前 "+Updates.current(this)+"  ·  "+
                (minutes==0?"仅手动检查":minutes==30?"每 30 分钟检查":"每天检查一次"));
            String check=p.getString("check","");
            result.setVisibility(check.isEmpty()?View.GONE:View.VISIBLE);
            result.setText(check);result.setTextColor(p.getBoolean("visible",false)?TEAL:WARN);
        }
        String state=!sharing()?"本机未共享":extra()?"已开启详细共享":"仅共享型号与电量";
        boolean paused=Devices.configured(p)&&!on();
        status.setText(paused?"监测已暂停，当前仅显示上次记录":
            !allowed()&&Devices.configured(p)?"通知未开启，请在设置中检查权限":
            tab==2?state+"  ·  "+(on()?"监测中":"未开始监测"):
            tab==1?state:cards.isEmpty()?"扫码连接，跨网络接收电量提醒":
            cards.size()+" 台设备  ·  今日剩余 "+left+" 次互动");
        status.setTextColor(paused||(!allowed()&&Devices.configured(p))?WARN:MUTED);
        for(Card c:cards)c.update();
        updateHeading();
    }
    void confirm(int icon,String title,String msg,String yes,Runnable action){
        LinearLayout wrap=Glass.body(this);
        txt(wrap,msg,16,INK,false,2);
        AlertDialog d=Glass.dialog(this,icon,title,wrap).setNegativeButton("取消",null)
            .setPositiveButton(yes,(dialog,i)->action.run()).create();
        Glass.show(d,icon==Symbol.POWER||icon==Symbol.KEY);
    }
    void entry(String existing){
        String id=existing==null?null:new Wire(existing).topic;
        LinearLayout wrap=Glass.body(this);
        txt(wrap,"设备备注（选填）",14,INK,true,0);
        EditText name=new EditText(this);name.setHint("留空使用系统型号");name.setSingleLine();Glass.field(name,false);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});add(wrap,name,4);
        TextView nameError=inlineError(wrap,name);
        EditText input=new EditText(this);
        TextView codeError;
        if(id==null){
            txt(wrap,"配对码",14,INK,true,14);
            input.setHint("输入 22 位配对码");input.setSingleLine();Glass.field(input,false);
            input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            add(wrap,input,4);
            codeError=inlineError(wrap,input);
            txt(wrap,"手动输入仅单向添加。请使用对方二维码下方的配对码，短横线可省略。设备备注只保存在本机。",14,MUTED,false,10);
        }else{
            codeError=null;name.setText(Devices.custom(p,id));
            txt(wrap,"清空备注可恢复自动命名。当前型号  "+p.getString("model"+id,"等待对方上报"),14,MUTED,false,10);
        }
        AlertDialog d=Glass.dialog(this,id==null?Symbol.KEY:Symbol.PHONE,id==null?"手动添加":"修改备注",wrap)
            .setPositiveButton("保存",null).setNegativeButton("取消",null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);Glass.show(d);
        d.getButton(-1).setOnClickListener(v->{
            String n=name.getText().toString().trim();

            List<String> codes=Devices.peers(p);
            for(String s:codes)if(!s.equals(existing)&&Devices.alias(p,new Wire(s).topic).equals(n)){
                showError(name,nameError,"备注已使用，请换个名字");return;
            }
            if(id!=null){offsets[tab]=scroll.getScrollY();p.edit().putString("name"+id,n).putBoolean("manual"+id,!n.isEmpty()).apply();d.dismiss();render();return;}
            try{
                String s=Wire.normalize(input.getText().toString());
                if(s.equals(p.getString("mine","")) || codes.contains(s)){showError(input,codeError,"本机或已添加的配对码");return;}
                d.dismiss();permission(()->addDevice(s,n,true));
            }catch(IllegalArgumentException e){showError(input,codeError,e.getMessage());}
        });
    }
    TextView inlineError(LinearLayout parent,EditText field){
        TextView error=txt(parent,"",14,WARN,true,5);error.setVisibility(View.GONE);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){error.setVisibility(View.GONE);}
        });
        return error;
    }
    void showError(EditText field,TextView error,String message){
        error.setText(message);error.setVisibility(View.VISIBLE);field.requestFocus();
        error.post(()->error.requestRectangleOnScreen(new Rect(0,0,error.getWidth(),error.getHeight())));
    }

    String amount(long free,long total){
        if(total==0)return "不可用";
        return String.format(Locale.ROOT,"%.1f  /  %.1f GiB",free/1073741824.0,total/1073741824.0);
    }
    String uptime(long ms){
        long m=ms/60000;return (m>=1440?m/1440+" 天 ":"")+(m/60%24)+" 时 "+m%60+" 分";
    }
    class Card {
        String code,id,raw;
        Wire wire;
        Report report;
        TextView name,pct,power,stamp,ram,disk,temp,heat,up,foot;
        Gauge gauge;
        LinearLayout card,hero,stats,body;
        Button disclosure;
        void expand(boolean open){
            body.setVisibility(open?View.VISIBLE:View.GONE);
            disclosure.setText(open?"收起详情":"展开详情");
        }
        Frost.Meter ramBar,diskBar;
        TextView ramPercent,diskPercent;
        TextView field(String label){
            LinearLayout row=box(stats,0,12,0,true);
            weight(txt(row,label,14,MUTED,false,0),1,0);
            TextView t=txt(row,"",15,INK,true,0);
            t.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));return t;
        }
        void metric(boolean memory){
            int accent=memory?0xff006b62:0xff244e9a;
            LinearLayout tile=box(stats,0,10,13,false);
            tile.setBackground(Glass.tint(Main.this,!memory));
            LinearLayout row=box(tile,0,0,0,true);
            weight(txt(row,memory?"运行内存可用":"内部存储可用",15,INK,true,0),1,0);
            TextView percent=txt(row,"",17,accent,true,0);
            percent.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
            TextView amount=txt(tile,"",19,INK,true,5);
            amount.setFontFeatureSettings("tnum");amount.setMaxLines(1);
            amount.setAutoSizeTextTypeUniformWithConfiguration(12,19,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            Frost.Meter bar=new Frost.Meter(Main.this,accent);
            add(tile,bar,10);bar.getLayoutParams().height=dp(9);
            if(memory){ram=amount;ramPercent=percent;ramBar=bar;}
            else{disk=amount;diskPercent=percent;diskBar=bar;}
        }
        void value(TextView number,TextView percent,Frost.Meter bar,long free,long total){
            int n=total==0?0:(int)Math.round(free*100.0/total);
            number.setText(amount(free,total));percent.setText(total==0?"—":n+"%");bar.update(n);
        }
        Card(String source){
            code=source;
            if(code!=null){wire=new Wire(code);id=wire.topic;}
            card=box(page,WHITE,14,12,false);
            hero=box(card,FOREST,0,16,true);
            LinearLayout left=box(hero,0,0,0,false);weight(left,1,0);
            name=txt(left,code==null?Devices.model():Devices.alias(p,id),19,LIME,true,0);
            name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);
            pct=txt(left,"—",38,WHITE,true,2);pct.setFontFeatureSettings("tnum");pct.setMaxLines(1);
            pct.setAutoSizeTextTypeUniformWithConfiguration(20,38,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            power=txt(left,"",14,0xffd7efea,false,0);
            gauge=new Gauge();hero.addView(gauge,dp(72),dp(76));
            stamp=txt(card,"",14,MUTED,false,12);
            stamp.setCompoundDrawables(new Symbol(Symbol.CLOCK,MUTED,dp(17)),null,null,null);
            stamp.setCompoundDrawablePadding(dp(6));
            if(code!=null){
                LinearLayout row=box(card,0,9,0,true);
                disclosure=button(row,"",false,()->{
                    boolean open=body.getVisibility()!=View.VISIBLE;
                    details.putBoolean(id,open);
                    expand(open);
                    if(open)update();
                });
                weight(disclosure,1.24f,0);
                weight(button(row,"刷新",false,()->{
                    if(!on()){toast("请先恢复监测");return;}
                    if(!allowed()){settings();return;}
                    request(id);toast("已请求更新，30 秒内会合并请求");
                }),1,8);
            }
            body=box(card,0,0,0,false);
            stats=box(body,0,0,3,false);
            metric(true);metric(false);
            up=field("开机时长");temp=field("电池温度");heat=field("系统热状态");
            foot=txt(body,"",14,TEAL,false,10);
            if(code!=null){
                LinearLayout row=box(body,0,12,0,true);
                weight(button(row,"修改备注",false,()->entry(code)),1,0);
                Button remove=button(row,"移除设备",false,()->confirm(Symbol.POWER,"移除设备？","只清除此设备在本机的记录，其他手机不受影响。","移除",this::remove));
                Glass.action(remove,false,true);weight(remove,1,8);
                expand(details.getBoolean(id,Devices.peers(p).size()==1));
            }
        }
        void remove(){
            List<String> codes=Devices.peers(p);codes.remove(code);details.remove(id);
            SharedPreferences.Editor edit=p.edit().putString("peers",TextUtils.join(",",codes));
            for(String key:new String[]{"name","manual","model","data","level","band","last","ask","asked","net"})edit.remove(key+id);
            edit.apply();
            for(int n:new int[]{2,3})getSystemService(NotificationManager.class).cancel(id,n);
            restart();
        }
        void update(){
            if(code==null)report=Devices.sample(Main.this,false,true);
            else{
                name.setText(Devices.alias(p,id));
                String data=p.getString("data"+id,"");
                if(!data.equals(raw)){
                    raw=data;
                    try{report=wire.open(data);}catch(Exception e){report=null;}
                }
            }
            Report r=report;
            long age=r==null?0:System.currentTimeMillis()-r.time;
            pct.setText(r==null?"—":r.level+"%");gauge.set(r==null?-1:r.level,r!=null&&r.powered);
            boolean low=r!=null&&r.band()>0;
            pct.setTextColor(low?0xffffc58b:WHITE);
            power.setText(r==null?"等待数据":r.powered?"已接通电源":low?"低电量 · 请充电":"使用电池");
            String ageText=age>4500000?"记录已过期":age< -30000?"请核对时间":"最近上报";
            stamp.setText(code==null?"本机实时数据 · 每 3 秒更新":r==null?"尚未收到电量":ageText+"  "+
                android.text.format.DateFormat.format("MM-dd  HH:mm:ss",r.time));
            stamp.setTextColor(age>4500000||age< -30000?WARN:MUTED);
            Wire.Stats s=r==null?null:r.stats;
            stats.setVisibility(s==null?View.GONE:View.VISIBLE);
            if(s!=null && body.getVisibility()==View.VISIBLE){
                value(ram,ramPercent,ramBar,s.ram,s.totalRam);
                value(disk,diskPercent,diskBar,s.space,s.totalSpace);
                up.setText(uptime(s.uptime));
                temp.setText(s.temp==-999?"不可用":String.format(Locale.ROOT,"%.1f °C",s.temp/10.0));
                heat.setText(s.thermal<0?"不可用":new String[]{"正常","轻度","中度","严重","危急","紧急","即将关机"}[s.thermal]);
            }
            if(code==null){
                foot.setText(!on()||!sharing()?"数据仅在本机预览":p.getString("out","准备上报")+" · "+p.getString("inbox",""));
            }else{
                String ask=p.getString("ask"+id,"");
                if(ask.startsWith("正在") && System.currentTimeMillis()-p.getLong("asked"+id,0)>15000)
                    ask="等待定时上报，可检查对方网络及远程刷新设置";
                if(body.getVisibility()!=View.VISIBLE && on()){
                    String net=p.getString("net"+id,"");
                    String hint=!ask.isEmpty()?ask:net.contains("重连")?net:"";
                    if(!hint.isEmpty())stamp.append("\n"+hint);
                }
                foot.setText(!on()?"已暂停":p.getString("net"+id,"连接中")+(ask.isEmpty()?"":" · "+ask)+
                    (r!=null&&s==null?"\n仅收到电量，请在对方手机上开启详细状态共享":""));
            }
        }
    }
    void permission(Runnable action){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){
            afterPermission=action;requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);return;
        }
        if(!allowed()){toast("请启用低电量与测试提醒通知");settings();return;}action.run();
    }
    public void onRequestPermissionsResult(int id,String[] names,int[] results){
        super.onRequestPermissionsResult(id,names,results);
        Runnable action=afterPermission;afterPermission=null;
        if(allowed() && action!=null)action.run();else{toast("请允许通知后重试");settings();}
    }
    void selfTest(){
        try {
            String s=Wire.generate();
            Report r=new Wire(Wire.format(s)).open(new Wire(s).seal(new Report(System.currentTimeMillis(),10,false,false)));
            if(r.band()!=2 || r.nextAlert(2)!=2)throw new IllegalStateException();
            Monitor.show(this,r,"self","本机",true);toast("加密自检通过，正在检查通知…");
        } catch(Exception e){toast("自检失败，请检查通知设置");}
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    class Gauge extends View{
        int amount=-1;boolean charging;
        Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        Gauge(){super(Main.this);}
        void set(int n,boolean plug){if(n!=amount||plug!=charging){amount=n;charging=plug;invalidate();}}
        protected void onDraw(Canvas c){
            c.scale(getWidth()/100f,getHeight()/106f);
            int tint=amount>=0 && amount<=20&&!charging?0xffffbc81:LIME;
            brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(6);brush.setStrokeCap(Paint.Cap.ROUND);
            brush.setColor(0xff55798b);c.drawCircle(50,53,45,brush);
            brush.setColor(tint);c.drawArc(5,8,95,98,-90,3.6f*Math.max(amount,0),false,brush);
            brush.setStrokeWidth(3);c.drawRoundRect(28,40,69,66,4,4,brush);c.drawLine(75,49,75,57,brush);
            brush.setStyle(Paint.Style.FILL);if(amount>0)c.drawRoundRect(33,45,33+31*amount/100f,61,2,2,brush);
            if(charging){Path z=new Path();z.moveTo(51,42);z.lineTo(42,55);z.lineTo(48,55);z.lineTo(46,64);
                z.lineTo(56,51);z.lineTo(50,51);z.close();brush.setColor(amount>=60?FOREST:WHITE);c.drawPath(z,brush);}
        }
    }
}
