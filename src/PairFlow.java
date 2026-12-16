package io.lan.batterylink;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.security.KeyPair;
import java.util.concurrent.*;
import com.google.zxing.common.BitMatrix;

// Only active while the pairing dialog is visible. No pairing listener runs in the background.
final class PairFlow {
    final Main a;
    final Handler ui=new Handler(Looper.getMainLooper());
    final Relay relay=new Relay();
    final ExecutorService tasks=Executors.newCachedThreadPool();
    volatile boolean ended;
    boolean pending,approved;
    volatile boolean sent;
    AlertDialog dialog;
    TextView state;
    String offer;
    KeyPair owner;
    Pair peer;
    interface Job {void run()throws Exception;}
    interface Read {void read(String data)throws Exception;}
    PairFlow(Main activity){a=activity;}
    void close(){
        if(ended)return;
        ended=true;ui.removeCallbacksAndMessages(null);relay.close();tasks.shutdownNow();
        if(dialog!=null)dialog.dismiss();
        if(a.flow==this)a.flow=null;
    }
    void finish(String msg){if(ended)return;close();a.toast(msg);}
    void post(Runnable action){ui.post(()->{if(!ended)action.run();});}
    void work(Job task){
        if(ended)return;
        tasks.execute(()->{
            try{task.run();}catch(Exception e){post(()->finish(sent?"未确认送达，请检查对方设备列表":"互看未完成，请检查网络后重新扫码"));}
        });
    }
    void listen(String topic,Read fn){
        work(()->relay.listen(topic,false,new Relay.Sink(){
            public void state(boolean up,int delay){
                if(!up)post(()->state.setText("连接中断，正在重连。请保持本页打开。"));
            }
            public void message(String data){
                if(!ended)try{fn.read(data);}catch(Exception invalid){}
            }
        }));
    }
    LinearLayout panel(){
        LinearLayout wrap=new LinearLayout(a);wrap.setOrientation(1);
        wrap.setPadding(a.dp(20),a.dp(8),a.dp(20),a.dp(10));return wrap;
    }
    void show(String title,LinearLayout wrap,String negative,Runnable cancel){
        if(dialog!=null)dialog.dismiss();
        ScrollView scroll=new ScrollView(a);scroll.addView(wrap);
        dialog=new AlertDialog.Builder(a).setTitle(title).setView(scroll)
            .setNegativeButton(negative,(d,i)->cancel.run()).create();
        dialog.setCanceledOnTouchOutside(false);dialog.setOnCancelListener(d->cancel.run());
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dialog.show();
    }
    void deadline(){
        ui.postDelayed(()->finish(sent?"未确认送达，请在对方设备页核对":"本次互看邀请已过期，可重新扫码"),180000);
    }
    void display(String code){
        try{
            owner=Pair.keys();offer=Pair.offer(code,owner);
            LinearLayout wrap=panel();
            state=a.txt(wrap,"对方打开「设备 → 扫码添加」。如需互看，请在扫码前勾选邀请，并保持本页打开。当前共享"+(a.extra()?"电量和详细状态。":"电量和充电状态。"),14,0xff335b5a,false,2);
            ImageView image=new ImageView(a);
            int size=Math.min(900,a.getResources().getDisplayMetrics().widthPixels);
            BitMatrix matrix=Pair.image(offer,size);
            int[] pixels=new int[size*size];
            for(int i=0;i<pixels.length;i++)pixels[i]=matrix.get(i%size,i/size)?0xff081c1c:Color.WHITE;
            image.setImageBitmap(Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888));
            image.setAdjustViewBounds(true);image.setContentDescription("本机私密配对二维码");a.add(wrap,image,4);
            String s=Wire.format(code);
            TextView backup=a.txt(wrap,s.substring(0,14)+"\n"+s.substring(15),19,0xff007467,true,0);
            backup.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);backup.setGravity(Gravity.CENTER);
            a.txt(wrap,"二维码包含长期配对码，仅向可信设备展示。互看邀请窗口为 3 分钟。",13,0xff536766,false,10);
            show("扫码查看本机",wrap,"关闭",this::close);
            deadline();
            listen(Pair.inbox(offer),msg->{
                Pair session=Pair.accept(offer,owner,msg);
                post(()->{if(!pending){pending=true;peer=session;confirm();}});
            });
        }catch(Exception e){
            close();a.manualCode();
        }
    }
    void confirm(){
        LinearLayout wrap=panel();
        a.txt(wrap,"对方邀请你也查看它的状态。请确认两台手机显示相同的数字。",16,0xff143f3e,false,8);
        pin(wrap);
        state=a.txt(wrap,"拒绝互看不会撤销对方已获得的本机查看权限。",14,0xff526d6b,false,6);
        Button yes=a.button(wrap,"数字一致，同意互看",true,()->answer(true));
        show("确认互看邀请",wrap,"拒绝",()->answer(false));
        acceptButton=yes;
    }
    Button acceptButton;
    void pin(LinearLayout wrap){
        TextView digits=a.txt(wrap,peer.pin.substring(0,3)+"  "+peer.pin.substring(3),32,0xff007467,true,14);
        digits.setGravity(Gravity.CENTER);
    }
    void answer(boolean yes){
        if(ended||approved)return;
        approved=yes;
        acceptButton.setEnabled(false);
        if(!yes){
            dialog.setCancelable(false);dialog.getButton(-2).setVisibility(View.GONE);
            state.setText("正在告知对方已拒绝邀请…");
            work(()->{relay.publish(peer.reply,peer.seal("answer","no"),false);post(()->finish("已拒绝互看"));});
            return;
        }
        dialog.setOnCancelListener(d->close());
        dialog.getButton(-2).setText("停止等待");
        dialog.getButton(-2).setOnClickListener(v->close());
        state.setText("已确认，正在接收对方的配对信息…");
        listen(peer.delivery,msg->{
            String code=Wire.normalize(peer.read("deliver",msg));
            post(()->{
                if(!approved || sent || code.equals(a.p.getString("mine","")))return;
                sent=true;
                dialog.setCancelable(false);dialog.getButton(-2).setVisibility(View.GONE);
                a.addDevice(code,"",true);
                work(()->{
                    relay.publish(peer.receipt,peer.seal("receipt","done"),false);
                    post(()->finish("已添加对方，请在设备页核对上报状态"));
                });
            });
        });
        work(()->relay.publish(peer.reply,peer.seal("answer","yes"),false));
    }
    void invite(String qr){
        try{
            peer=Pair.scan(qr);
            LinearLayout wrap=panel();
            a.txt(wrap,"已添加对方。请让对方在二维码页面核对数字并确认。",16,0xff143f3e,false,8);
            pin(wrap);
            state=a.txt(wrap,"请在对方二维码关闭前完成确认。对方同意后，将能查看本机型号、"+
                (a.extra()?"电量和已开启的详细状态。":"电量与充电状态。")+"取消或被拒绝不会改变现有共享。",14,0xff526d6b,false,8);
            show("等待对方同意互看",wrap,"取消邀请",this::close);deadline();
            listen(peer.reply,msg->{
                String answer=peer.read("answer",msg);
                post(()->{
                    if(approved)return;
                    if("no".equals(answer)){finish("对方未同意互看，本机共享设置未更改");return;}
                    if(!"yes".equals(answer))return;
                    approved=true;deliver();
                });
            });
            work(()->relay.publish(Pair.inbox(qr),peer.hello(),false));
        }catch(Exception e){finish("邀请未能发出，仍可单向查看");}
    }
    void deliver(){
        dialog.setCancelable(false);dialog.getButton(-2).setVisibility(View.GONE);
        state.setText("对方已确认，正在交换查看权限…");
        ui.postDelayed(()->{
            if(ended)return;
            state.setText("仍在等待回执。停止等待不会撤销已发送的配对码，请检查对方设备列表。");
            Button stop=dialog.getButton(-2);
            stop.setText("停止等待");stop.setVisibility(View.VISIBLE);stop.setOnClickListener(v->close());
        },15000);
        boolean existing=a.sharing();
        String code=existing?a.p.getString("mine",""):Wire.generate();
        listen(peer.receipt,msg->{
            if(!"done".equals(peer.read("receipt",msg)))return;
            post(()->{
                if(!existing){
                    a.p.edit().putString("mine",code).putBoolean("sharing",true).putBoolean("extra",false)
                        .putBoolean("on",true).apply();
                }
                a.restart();finish("互看已开启，可在「本机与共享」中停止共享");
            });
        });
        work(()->{
            sent=true;
            relay.publish(peer.delivery,peer.seal("deliver",code),false);
        });
    }
}
