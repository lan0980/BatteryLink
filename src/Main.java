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

public class Main extends Activity {
    private static final int BG=0xffd7edea, INK=0xff123349, FOREST=0xff17455b, TEAL=0xff006559,
        MUTED=0xff304e62, LIME=0xffb5f6e3, PALE=0xc9eef9fa, WHITE=Color.WHITE;
    SharedPreferences p;
    LinearLayout page;
    ScrollView scroll;
    boolean local,resumed;
    final List<Card> cards=new ArrayList<>();
    TextView status,result,budget,version;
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
        if(color==WHITE)v.setBackground(Frost.panel(dp(24),dp(1),0xeefcffff,0xc7f2f9ff));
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
        Button b=new Button(this); b.setText(s);b.setTextSize(16);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(primary?WHITE:TEAL);b.setAllCaps(false); b.setElevation(0);b.setStateListAnimator(null);
        b.setPadding(dp(10),dp(12),dp(10),dp(12));b.setMinHeight(dp(52));
        b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30008277),
            bg(primary?TEAL:PALE,16),null));
        b.setOnClickListener(v->run.run());add(parent,b,12);return b;
    }
    public void onCreate(Bundle saved){
        super.onCreate(saved);
        p=Monitor.prefs(this);Monitor.channels(this);
        Updates.initialize(this,false);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        scroll=new ScrollView(this);scroll.setBackground(new Frost());scroll.setFillViewport(true);
        if(Build.VERSION.SDK_INT>=35) scroll.setOnApplyWindowInsetsListener((v,w)->{
            Insets k=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(k.left,k.top,k.right,k.bottom);return w;
        });
        page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(16),dp(18),dp(16),dp(32));
        scroll.addView(page);setContentView(scroll);
        local=Devices.peers(p).isEmpty() && p.contains("mine");
        render();
        if(saved==null && Updates.OPEN.equals(getIntent().getAction()))UpdateDialog.show(this);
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
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(dp(22),dp(12),dp(22),0);
        txt(wrap,"在另一部手机点「手动输入配对码」，按顺序输入下面两行。",15,MUTED,false,0);
        String s=Wire.format(code);
        TextView v=txt(wrap,s.substring(0,14)+"\n"+s.substring(15),22,TEAL,true,16);
        v.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
        txt(wrap,"配对码相当于密钥，请勿转发。输入完成后点「发送测试提醒」。",14,MUTED,false,14);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("本机配对码").setView(wrap)
            .setPositiveButton("知道了",null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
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
        if(showDevices)local=false;
        if(codes.contains(code)){render();return false;}
        boolean enable=on()||!Devices.configured(p);
        codes.add(code);
        String id=new Wire(code).topic;
        p.edit().putString("peers",TextUtils.join(",",codes)).putString("name"+id,name).putBoolean("manual"+id,!name.isEmpty())
            .putBoolean("on",enable).apply();
        restart();return true;
    }
    void request(String id){
        if(local || !resumed || !on() || cards.isEmpty() || !allowed())return;
        Intent i=new Intent(this,Monitor.class).setAction(Monitor.REFRESH);
        if(id!=null)i.putExtra("target",id);
        startForegroundService(i);
    }
    void restart(){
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
    void render(){
        budget=null;page.removeAllViews();scroll.scrollTo(0,0);cards.clear();
        LinearLayout head=box(page,0,0,0,true);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.icon);head.addView(logo,dp(32),dp(32));
        weight(txt(head,"电量信使",22,INK,true,0),1,10);
        version=button(head,"",false,()->UpdateDialog.show(this));
        version.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        version.setTextSize(14);
        LinearLayout tabs=box(page,0,18,0,true);
        weight(button(tabs,"设备看板  ·  "+Devices.peers(p).size(),!local,()->{local=false;render();}),1,0);
        weight(button(tabs,"本机与共享",local,()->{local=true;render();}),1,8);
        status=txt(page,"",14,MUTED,false,13);
        result=txt(page,"",14,MUTED,false,8);
        if(Devices.configured(p) && !on())button(page,"恢复监测",true,()->permission(()->{
            p.edit().putBoolean("on",true).apply();restart();
        }));
        if(local){
            cards.add(new Card(null));
            Plan plan=Devices.plan(p);
            LinearLayout planCard=box(page,WHITE,14,16,false);
            txt(planCard,"省电发送  ·  每天约 "+plan.count()+" 条",18,INK,true,0);
            txt(planCard,plan.summary(),16,MUTED,false,10);
            budget=txt(planCard,"",14,TEAL,true,10);
            button(planCard,"设置发送时间与间隔",false,()->new ScheduleDialog(this).show());
            txt(page,"共享设置",19,INK,true,24);
            txt(page,"共享时，系统型号「"+Devices.model()+"」随电量一起加密发送。备注仅保存在接收手机。",14,MUTED,false,8);
            if(!sharing()){
                txt(page,"开启后，其他手机可以使用本机配对码接收电量和低电量提醒。",14,MUTED,false,8);
                button(page,"开启本机电量共享",true,()->permission(()->{
                    p.edit().putString("mine",p.getString("mine",Wire.generate())).putBoolean("sharing",true)
                        .putBoolean("extra",false).putBoolean("on",true).apply();
                    restart();codeDialog();
                }));
            }else{
                button(page,"显示配对二维码",true,this::codeDialog);
                button(page,extra()?"关闭详细状态共享":"开启详细状态共享",false,()->{
                    if(extra()){p.edit().putBoolean("extra",false).apply();restart();return;}
                    confirm("向所有持码者共享？","开启后，持有此配对码的设备都能查看开机时长、可用内存、存储和温度，并请求刷新。请先将接收端升级到 2.0 或以上。","开启共享",()->permission(()->{
                        p.edit().putBoolean("extra",true).putBoolean("on",true).apply();restart();
                    }));
                });
                if(on())button(page,"发送测试提醒",false,()->{
                    startForegroundService(new Intent(this,Monitor.class).setAction(Monitor.TEST));toast("正在发送测试");
                });
                button(page,"更换配对码",false,()->confirm("重新配对？","所有旧码都将失效。其他手机需要移除旧设备并添加新码。","更换",()->{
                    p.edit().putString("mine",Wire.generate()).apply();restart();codeDialog();
                }));
                button(page,"停止本机共享",false,()->confirm("停止共享？","本机将停止上报并清除配对码，仍可接收其他设备的提醒。","停止",()->{
                    p.edit().remove("mine").putBoolean("sharing",false).putBoolean("extra",false).apply();restart();
                }));
            }
        }else{
            List<String> codes=Devices.peers(p);
            if(codes.isEmpty()){
                LinearLayout intro=box(page,FOREST,14,20,false);
                txt(intro,"添加第一台手机",21,LIME,true,0);
                txt(intro,"在对方手机的「本机与共享」开启电量共享，打开配对二维码，再用这部手机扫码。",15,WHITE,false,12);
            }
            if(!codes.isEmpty()){
                LinearLayout tools=box(page,0,10,0,true);
                weight(button(tools,"添加设备",true,this::addDialog),1,0);
                weight(button(tools,"刷新全部",false,this::refreshAll),1,8);
                for(String s:codes)cards.add(new Card(s));
            }else addControls(page);
        }
        help();
        update();
    }
    void refreshAll(){
        if(!on()){toast("请先恢复监测");return;}
        if(!allowed()){settings();return;}
        request(null);toast("已请求刷新，30 秒内的重复请求会合并");
    }
    void addDialog(){
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);
        wrap.setPadding(dp(20),dp(10),dp(20),dp(10));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("添加设备").setView(wrap).setNegativeButton("取消",null).create();
        addControls(wrap,dialog);dialog.show();
    }
    void addControls(LinearLayout parent,AlertDialog... dialogs){
            CheckBox mutual=new CheckBox(this);
            mutual.setText("同时邀请对方查看本机");mutual.setTextSize(16);mutual.setTextColor(INK);
            mutual.setButtonTintList(ColorStateList.valueOf(TEAL));add(parent,mutual,8);
            TextView note=txt(parent,"",13,MUTED,false,0);
            Runnable explain=()->note.setText(mutual.isChecked()?
                "对方确认后，可查看本机型号、"+(sharing()&&extra()?"电量、开机时长、内存、存储和温度。":"电量与充电状态。详细共享可另行开启。"):
                !sharing()?"默认单向添加，本机未共享。":
                "本机已开启"+(extra()?"详细状态":"电量")+"共享。扫码不会给新设备本机配对码。");
            mutual.setOnCheckedChangeListener((v,checked)->explain.run());explain.run();
            button(parent,"扫码添加",true,()->{if(dialogs.length>0)dialogs[0].dismiss();scan(mutual);});
            button(parent,"手动输入配对码",false,()->{if(dialogs.length>0)dialogs[0].dismiss();entry(null);});
    }
    void help(){
        LinearLayout help=box(page,WHITE,20,16,false);
        txt(help,"提醒与后台运行",16,INK,true,0);
        txt(help,"未接电源时，20% 和 10% 各提醒一次。请允许通知、自启动和后台运行。电池温度与系统热状态分别显示。",14,MUTED,false,8);
        txt(help,"看板自动接收定时上报。手动刷新消耗互动额度，设备须开启详细共享并允许远程刷新。ntfy.sh 可见连接地址和时间，内容已加密。",13,MUTED,false,10);
        button(page,"本机通知自检",false,()->permission(this::selfTest));
        button(page,"通知与后台设置",false,this::settings);
        if(on())button(page,"暂停全部监测",false,()->{p.edit().putBoolean("on",false).apply();restart();});
    }
    void update(){
        version.setText(Updates.ready(this)?"安装 "+Updates.pending(this):"更新 · "+Updates.current(this));
        long today=System.currentTimeMillis()/86400000;
        int left=Math.max(0,Devices.plan(p).interactive()-(p.getLong("day",-1)==today?p.getInt("used",0):0));
        if(budget!=null){
            long next=p.getLong("nextSlot",0);
            int total=p.getLong("day",-1)==today?p.getInt("totalAttempts",0):0;
            budget.setText((sharing()&&on()&&next>System.currentTimeMillis()?"下次计划 "+android.text.format.DateFormat.format("HH:mm",next)+"  ·  ":"")
                +"今日发送尝试 "+total+" 条");
        }
        status.setText(!allowed()?"请先允许通知，再开启监测":Devices.configured(p)&&!on()?"监测已暂停，仅显示上次记录":
            local?(sharing()?(extra()?"详细状态共享中":"仅共享电量"):"本机预览 · 尚未共享"):
            cards.isEmpty()?"一个看板可同时接收多台手机":"自动接收  ·  今日互动剩余 "+left+" 次");
        String check=p.getString("check","");
        result.setVisibility(check.isEmpty()?View.GONE:View.VISIBLE);
        result.setText(check);result.setTextColor(p.getBoolean("visible",false)?TEAL:0xffa04211);
        for(Card c:cards)c.update();
    }
    void confirm(String title,String msg,String yes,Runnable action){
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setNegativeButton("取消",null)
            .setPositiveButton(yes,(d,i)->action.run()).show();
    }
    void entry(String existing){
        String id=existing==null?null:new Wire(existing).topic;
        LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(dp(22),dp(12),dp(22),0);
        EditText name=new EditText(this);name.setHint("留空自动使用系统型号");name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});add(wrap,name,4);
        EditText input=new EditText(this);
        if(id==null){
            input.setHint("22 位配对码");input.setSingleLine();
            input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            add(wrap,input,12);
            txt(wrap,"手动输入仅单向添加。请使用对方二维码下方的配对码，短横线可省略。设备备注只保存在本机。",14,MUTED,false,10);
        }else{ name.setText(Devices.custom(p,id));txt(wrap,"清空备注可恢复自动命名。当前型号  "+p.getString("model"+id,"等待对方上报"),14,MUTED,false,10);}
        AlertDialog d=new AlertDialog.Builder(this).setTitle(id==null?"添加设备":"修改备注").setView(wrap)
            .setPositiveButton("保存",null).setNegativeButton("取消",null).create();
        d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);d.show();
        d.getButton(-1).setOnClickListener(v->{
            String n=name.getText().toString().trim();

            List<String> codes=Devices.peers(p);
            for(String s:codes)if(!s.equals(existing)&&Devices.alias(p,new Wire(s).topic).equals(n)){
                name.setError("备注已使用，请换个名字");return;
            }
            if(id!=null){p.edit().putString("name"+id,n).putBoolean("manual"+id,!n.isEmpty()).apply();d.dismiss();render();return;}
            try{
                String s=Wire.normalize(input.getText().toString());
                if(s.equals(p.getString("mine","")) || codes.contains(s)){input.setError("本机或已添加的配对码");return;}
                d.dismiss();permission(()->addDevice(s,n,true));
            }catch(IllegalArgumentException e){input.setError(e.getMessage());}
        });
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
        LinearLayout stats;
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
            tile.setBackground(Frost.panel(dp(16),dp(1),0xfaffffff,memory?0xd6d4f3e9:0xd6dbeafa));
            LinearLayout row=box(tile,0,0,0,true);
            weight(txt(row,memory?"运行内存可用":"内部存储可用",15,INK,true,0),1,0);
            TextView percent=txt(row,"",17,accent,true,0);
            percent.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
            TextView amount=txt(tile,"",22,INK,true,5);
            amount.setFontFeatureSettings("tnum");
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
            LinearLayout card=box(page,WHITE,18,12,false);
            LinearLayout hero=box(card,FOREST,0,16,true);
            LinearLayout left=box(hero,0,0,0,false);weight(left,1,0);
            name=txt(left,code==null?Devices.model():Devices.alias(p,id),19,LIME,true,0);
            pct=txt(left,"—",40,WHITE,true,3);
            power=txt(left,"",14,0xffd7efea,false,0);
            gauge=new Gauge();hero.addView(gauge,dp(83),dp(88));
            stamp=txt(card,"",13,MUTED,false,10);
            stats=box(card,0,0,3,false);
            metric(true);metric(false);
            up=field("开机时长");temp=field("电池温度");heat=field("系统热状态");
            foot=txt(card,"",13,TEAL,false,10);
            if(code!=null){
                LinearLayout row=box(card,0,12,0,true);
                weight(button(row,"刷新",false,()->{
                    if(!on()){toast("请先恢复监测");return;}
                    if(!allowed()){settings();return;}
                    request(id);toast("已请求更新，30 秒内会合并请求");
                }),1,0);
                weight(button(row,"备注",false,()->entry(code)),1,6);
                weight(button(row,"移除",false,()->confirm("移除设备？","只清除此设备在本机的记录，其他手机不受影响。","移除",this::remove)),1,6);
            }
        }
        void remove(){
            List<String> codes=Devices.peers(p);codes.remove(code);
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
            power.setText(r==null?"等待上报":r.powered?"已接通电源":"使用电池");
            String ageText=age>4500000?"记录已过期":age< -30000?"请核对时间":"最近上报";
            stamp.setText(code==null?"本机实时数据 · 每 3 秒更新":r==null?"尚未收到电量":ageText+"  "+
                android.text.format.DateFormat.format("MM-dd  HH:mm:ss",r.time));
            stamp.setTextColor(age>4500000?0xffa04211:MUTED);
            Wire.Stats s=r==null?null:r.stats;
            stats.setVisibility(s==null?View.GONE:View.VISIBLE);
            if(s!=null){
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
