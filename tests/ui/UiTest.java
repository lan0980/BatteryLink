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
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35},qualifiers="zh-rCN-w360dp-h740dp-mdpi")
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
