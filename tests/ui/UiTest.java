package io.lan.batterylink;
import org.junit.*;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.junit.runner.RunWith;
import android.app.*;
import android.widget.*;
import android.view.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import java.io.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,29,35},qualifiers="zh-rCN-w360dp-h740dp-mdpi")
public class UiTest {
    String first=Wire.generate(),second=Wire.generate();
    Main start(){return Robolectric.buildActivity(Main.class).setup().get();}
    void seed(Main a) throws Exception{
        Wire one=new Wire(first),two=new Wire(second);
        long now=System.currentTimeMillis(),g=1L<<30;
        Wire.Stats stats=new Wire.Stats(39500000L,3*g,6*g,36*g,128*g,324,0);
        a.p.edit().putString("peers",first+","+second)
            .putString("model"+one.topic,"小米 8").putString("model"+two.topic,"Phone 2")
            .putString("data"+one.topic,one.seal(new Wire.Report(now,12,false,false,stats)))
            .putString("data"+two.topic,two.seal(new Wire.Report(now-5000000,100,true,false)))
            .apply();
        a.render();
    }
    TextView find(View root,String label){
        if(root instanceof TextView && label.contentEquals(((TextView)root).getText()))return (TextView)root;
        if(root instanceof ViewGroup){
            ViewGroup g=(ViewGroup)root;
            for(int i=0;i<g.getChildCount();i++){TextView match=find(g.getChildAt(i),label);if(match!=null)return match;}
        }
        return null;
    }
    void open(Main a,String title){
        View t=find(a.page,title);assertNotNull(title,t);
        while(!t.isClickable())t=(View)t.getParent();
        assertTrue(t.performClick());
    }
    void measure(Main a,int width){
        View root=(View)a.scroll.getParent();
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(660,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,660);
        assertEquals(660,a.nav.getBottom());
        assertTrue(a.scroll.getHeight()>300);
        for(int i=0;i<3;i++){
            TextView t=(TextView)a.nav.getChildAt(i);
            assertTrue(t.getWidth()>65);assertEquals(1,t.getLineCount());
        }
    }
    AlertDialog dialog(String title,boolean secure){
        AlertDialog d=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(d.isShowing());
        Window win=d.getWindow();
        View root=win.getDecorView();
        assertNotNull(title,find(root,title));
        assertEquals(secure,(win.getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        int width=win.getAttributes().width;
        assertTrue(width>250&&width<360);
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(530,View.MeasureSpec.AT_MOST));
        root.layout(0,0,width,root.getMeasuredHeight());
        for(int id:new int[]{-1,-2}){
            Button b=d.getButton(id);if(b==null||b.getVisibility()==View.GONE)continue;
            assertTrue(title,b.getBackground() instanceof android.graphics.drawable.RippleDrawable);
            assertTrue(title+" "+b.getWidth()+"x"+b.getHeight(),b.getHeight()>=48&&b.getWidth()>=48);
            android.graphics.Rect box=new android.graphics.Rect(0,0,b.getWidth(),b.getHeight());
            ((ViewGroup)root).offsetDescendantRectToMyCoords(b,box);
            assertTrue(title+box,box.left>=0&&box.right<=width&&box.bottom<=530);
        }
        return d;
    }
    @Test @Config(qualifiers="zh-rCN-w320dp-h640dp-mdpi") public void pairingPanels() throws Exception{
        RuntimeEnvironment.setFontScale(1.3f);
        Main a=start();a.addDialog();
        AlertDialog d=dialog("添加设备",false);
        View root=d.getWindow().getDecorView();
        assertFalse(((CheckBox)find(root,"同时邀请对方查看本机")).isChecked());
        find(root,"手动输入配对码").performClick();
        assertFalse(d.isShowing());
        d=dialog("手动添加",true);d.getButton(-1).performClick();
        assertEquals(View.VISIBLE,find(d.getWindow().getDecorView(),"配对码有误，请核对全部 22 位").getVisibility());
        assertTrue(d.isShowing());assertTrue(Devices.peers(a.p).isEmpty());d.dismiss();
        a.p.edit().putString("mine",first).apply();a.manualCode();
        d=dialog("本机配对码",true);d.dismiss();
        PairFlow flow=new PairFlow(a);
        flow.offer=Pair.offer(first,Pair.keys());
        LinearLayout panel=flow.offerPanel(first);
        flow.show("扫码查看本机",panel,"关闭",flow::close);
        dialog("扫码查看本机",true);
        ImageView qr=(ImageView)panel.getChildAt(1);
        assertTrue(qr.getHeight()>150&&qr.getWidth()>=qr.getHeight());
        TextView backup=(TextView)panel.getChildAt(2);
        assertEquals(first,Wire.normalize(backup.getText().toString()));
        assertEquals(2,backup.getLineCount());
        flow.peer=Pair.scan(flow.offer);flow.confirm();
        dialog("确认互看邀请",true);
        assertNotNull(flow.acceptButton);assertFalse(flow.approved);flow.close();
        assertFalse(a.sharing());
    }
    @Test public void scanAndFallback(){
        Intent intent=new Intent().putExtra("mode","型号、电量与充电状态");
        Scan scan=Robolectric.buildActivity(Scan.class,intent).create().get();
        View root=scan.getWindow().getDecorView();
        assertFalse(scan.mutual.isChecked());scan.mutual.performClick();
        assertNotNull(find(root,"对方核对数字并同意后，将能查看本机型号、电量与充电状态。"));
        assertTrue((scan.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        find(root,"改用手动输入").performClick();assertTrue(scan.isFinishing());
        assertEquals(Activity.RESULT_FIRST_USER,Shadows.shadowOf(scan).getResultCode());
    }
    @Test @Config(qualifiers="zh-rCN-w320dp-h640dp-mdpi") public void timeAndOptions() throws Exception{
        RuntimeEnvironment.setFontScale(1.3f);
        Main a=start();
        ScheduleDialog s=new ScheduleDialog(a);s.show();dialog("本机发送计划",false);
        s.dayTime.performClick();
        AlertDialog d=dialog("白天开始时间",false);
        View root=d.getWindow().getDecorView();
        NumberPicker hour=(NumberPicker)((ViewGroup)find(root,"小时").getParent()).getChildAt(1);
        NumberPicker minute=(NumberPicker)((ViewGroup)find(root,"分钟").getParent()).getChildAt(1);
        hour.setValue(8);minute.setValue(25);d.getButton(-1).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(505,s.day);assertEquals("08:25",s.dayTime.getText().toString());
        s.nightTime.performClick();dialog("夜间开始时间",false).getButton(-2).performClick();
        assertEquals(1380,s.night);
        find(s.dialog.getWindow().getDecorView(),"恢复默认").performClick();assertEquals(420,s.day);
        s.dialog.dismiss();
        a.guide();dialog("隐私与使用说明",false).dismiss();
        UpdateDialog.show(a);d=dialog("版本更新",false);
        assertNotNull(find(d.getWindow().getDecorView(),"立即检查"));d.dismiss();
        seed(a);a.entry(first);dialog("修改备注",true).dismiss();
        a.cards.get(0).disclosure.performClick();open(a,"移除设备");
        d=dialog("移除设备？",false);d.getButton(-2).performClick();
        assertEquals(2,Devices.peers(a.p).size());
    }
    @Test public void stickyBattery(){
        Main a=start();a.select(1);
        a.page.addView(new View(a),-1,600);
        measure(a,360);
        assertEquals("本机状态",a.headingText.getText().toString());
        assertTrue(a.scroll.getTop()>=a.head.getBottom());
        Main.Card local=a.cards.get(0);
        a.scroll.scrollTo(0,local.card.getTop()+15);
        assertTrue(a.scroll.getScrollY()>=local.card.getTop());
        assertEquals("本机 · "+local.pct.getText(),a.headingText.getText().toString());
        assertEquals(0,a.head.getTop());
        a.scroll.scrollTo(0,0);assertEquals("本机状态",a.headingText.getText().toString());
        a.select(2);assertEquals("设置",a.headingText.getText().toString());
    }
    @Test public void offlineShare()throws Exception{
        Main a=start();UpdateDialog.show(a);AlertDialog d=dialog("版本更新",false);
        View panel=d.getWindow().getDecorView();
        assertNotNull(find(panel,"选择收到的安装包"));
        find(panel,"分享本机 "+Updates.current(a)+" 安装包").performClick();
        Intent chooser=Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_CHOOSER,chooser.getAction());
        Intent send=chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals(Intent.ACTION_SEND,send.getAction());assertEquals(UpdateProvider.TYPE,send.getType());
        Uri uri=send.getParcelableExtra(Intent.EXTRA_STREAM);
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,send.getFlags());
        assertEquals(uri,send.getClipData().getItemAt(0).getUri());
        assertEquals(a.getApplicationInfo().sourceDir,UpdateProvider.source(a,uri).getPath());
        assertNull(UpdateProvider.source(a,uri.buildUpon().appendPath("private").build()));
        assertNull(UpdateProvider.source(a,UpdateProvider.uri(a)));
        find(panel,"选择收到的安装包").performClick();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,Shadows.shadowOf(a).getNextStartedActivity().getAction());
        d.dismiss();
    }
    void sign(PackageInfo p,int key){
        p.signatures=new Signature[]{new Signature(new byte[]{(byte)key})};
        if(android.os.Build.VERSION.SDK_INT>=28){
            p.signingInfo=new SigningInfo();
            Shadows.shadowOf(p.signingInfo).setSignatures(p.signatures);
        }
    }
    @Test public void offlineImport()throws Exception{
        Main a=start();Uri uri=Uri.parse("content://example.test/received.apk");
        org.robolectric.shadows.ShadowPackageManager pm=Shadows.shadowOf(a.getPackageManager());
        PackageInfo own=pm.getInternalMutablePackageInfo(a.getPackageName());
        sign(own,1);
        File tmp=new File(a.getFilesDir(),"import.tmp.apk");
        Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(uri,()->new ByteArrayInputStream(new byte[]{1,2,3}));
        PackageInfo pkg=new PackageInfo();pkg.packageName=a.getPackageName();
        pkg.versionName="99.1";pkg.versionCode=999;
        sign(pkg,2);pm.setPackageArchiveInfo(tmp.getPath(),pkg);
        try{Offline.receive(a,uri);fail("wrong signer");}catch(SecurityException expected){}
        assertFalse(tmp.exists());assertFalse(Updates.ready(a));
        sign(pkg,1);pkg.versionName=Updates.current(a);pm.setPackageArchiveInfo(tmp.getPath(),pkg);
        assertTrue(Offline.receive(a,uri).contains("比本机版本新"));assertFalse(Updates.ready(a));
        pkg.versionName="99.1";pm.setPackageArchiveInfo(tmp.getPath(),pkg);
        assertTrue(Offline.receive(a,uri).contains("99.1"));assertTrue(Updates.ready(a));
        assertEquals("99.1",Updates.pending(a));assertFalse(tmp.exists());
        try(FileOutputStream stream=new FileOutputStream(Updates.file(a))){stream.write(1);}
        try{Updates.verifyPending(a);fail("changed file");}catch(SecurityException expected){}
    }
    @Test public void deviceDetails() throws Exception {
        Main a=start();seed(a);measure(a,360);
        assertEquals(2,a.cards.size()); Main.Card firstCard=a.cards.get(0);
        assertEquals("小米 8",firstCard.name.getText().toString());
        assertEquals("12%",firstCard.pct.getText().toString());
        assertTrue(firstCard.power.getText().toString().contains("低电量"));
        assertTrue(a.cards.get(1).stamp.getText().toString().contains("过期"));
        assertEquals(View.GONE,firstCard.body.getVisibility());
        firstCard.disclosure.performClick();measure(a,360);
        assertEquals(View.VISIBLE,firstCard.body.getVisibility());
        assertEquals("50%",firstCard.ramPercent.getText().toString());
        assertEquals("28%",firstCard.diskPercent.getText().toString());
        assertEquals("32.4 °C",firstCard.temp.getText().toString());
        a.nav.getChildAt(1).performClick();assertEquals(1,a.tab);measure(a,360);
        assertNull(a.cards.get(0).code);
        a.nav.getChildAt(0).performClick();assertEquals(0,a.tab);
        assertEquals(View.VISIBLE,a.cards.get(0).body.getVisibility());
        a.cards.get(0).disclosure.performClick();
        assertEquals(View.GONE,a.cards.get(0).body.getVisibility());
        assertEquals(first+","+second,a.p.getString("peers",""));
    }
    @Test public void settings() throws Exception {
        Main a=start();seed(a);
        a.nav.getChildAt(2).performClick();measure(a,360);
        assertEquals(2,a.tab);
        assertTrue(a.budget.getText().toString().contains("72"));
        open(a,"发送时间与间隔");
        AlertDialog dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertTrue(dialog.isShowing());dialog.dismiss();
        ScheduleDialog s=new ScheduleDialog(a);s.show();
        s.dayStep.setText("0");assertFalse(s.dialog.getButton(-1).isEnabled());
        s.dayStep.setText("30");assertTrue(s.dialog.getButton(-1).isEnabled());
        s.dialog.getButton(-1).performClick();
        assertEquals(30,a.p.getInt("dayStep",-1));
        assertTrue(a.budget.getText().toString().contains("40"));
        open(a,"版本更新");assertTrue(org.robolectric.shadows.ShadowDialog.getLatestDialog().isShowing());
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        assertFalse(a.sharing());assertFalse(a.extra());
        a.p.edit().putBoolean("sharing",true).putString("mine",Wire.generate()).apply();a.render();
        open(a,"详细状态共享");
        dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        dialog.getButton(-2).performClick();assertFalse(a.extra());
        open(a,"停止本机共享");
        dialog=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
        dialog.getButton(-2).performClick();assertTrue(a.sharing());
        assertEquals(first+","+second,a.p.getString("peers",""));
    }
    @Test @Config(qualifiers="zh-rCN-w320dp-h640dp-mdpi") public void smallScreen() throws Exception{
        RuntimeEnvironment.setFontScale(1.3f);
        Main a=start();measure(a,320);assertNotNull(find(a.page,"扫码添加"));
        seed(a);a.cards.get(1).disclosure.performClick();measure(a,320);
        assertEquals(1,a.cards.get(1).pct.getLineCount());
        assertEquals(1,a.cards.get(0).disclosure.getLineCount());
        a.nav.getChildAt(2).performClick();measure(a,320);
        assertNotNull(find(a.page,"版本更新"));
    }
}
