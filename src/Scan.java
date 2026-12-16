package io.lan.batterylink;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

@SuppressWarnings("deprecation")
public class Scan extends Activity implements TextureView.SurfaceTextureListener {
    TextureView preview;
    TextView hint;
    CheckBox mutual;
    Camera camera;
    Handler ui=new Handler(Looper.getMainLooper());
    ExecutorService decoder=Executors.newSingleThreadExecutor();
    boolean foreground,done;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView text(LinearLayout page,String msg,int size){
        TextView t=new TextView(this);t.setTextColor(Glass.MUTED);t.setTextSize(size);
        t.setText(msg);t.setGravity(Gravity.CENTER);t.setLineSpacing(dp(2),1.05f);
        page.addView(t,-1,-2);return t;
    }
    final class Finder extends View{
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path border=new Path();
        Finder(){super(Scan.this);}
        protected void onSizeChanged(int w,int h,int oldW,int oldH){
            float gap=w*.075f,arm=w*.11f,r=dp(10);
            border.reset();border.moveTo(gap,gap+arm);border.lineTo(gap,gap+r);
            border.quadTo(gap,gap,gap+r,gap);border.lineTo(gap+arm,gap);
        }
        protected void onDraw(Canvas c){
            float w=getWidth(),gap=w*.075f;
            paint.setStyle(Paint.Style.FILL);paint.setColor(0x70092732);
            c.drawRect(0,0,w,gap,paint);c.drawRect(0,w-gap,w,w,paint);
            c.drawRect(0,gap,gap,w-gap,paint);c.drawRect(w-gap,gap,w,w-gap,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
            c.save();
            for(int i=0;i<4;i++){
                paint.setStrokeWidth(dp(6));paint.setColor(0x88012e36);c.drawPath(border,paint);
                paint.setStrokeWidth(dp(3));paint.setColor(0xffa4ffe2);c.drawPath(border,paint);
                c.rotate(90,w/2,w/2);
            }
            c.restore();
        }
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ScrollView scroll=new ScrollView(this);Glass.screen(this,scroll);scroll.setFillViewport(true);
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setGravity(Gravity.CENTER_HORIZONTAL);
        int margin=dp(Math.max(16,(getResources().getConfiguration().screenWidthDp-440)/2));
        page.setPadding(margin,dp(20),margin,dp(18));scroll.addView(page);
        TextView title=text(page,"扫码添加设备",24);title.setTextColor(Glass.INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        hint=text(page,"将对方的电量信使二维码放入四角标记内",15);
        hint.setPadding(0,dp(8),0,dp(16));hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        int side=dp(Math.min(400,Math.min(getResources().getConfiguration().screenWidthDp-40,
            Math.max(200,(int)(getResources().getConfiguration().screenHeightDp*.46)))));
        FrameLayout frame=new FrameLayout(this);
        frame.setBackground(Frost.panel(dp(22),dp(2),0xff143946,0xff102f31));frame.setClipToOutline(true);
        frame.setPadding(0,0,0,0);
        preview=new TextureView(this);frame.addView(preview,-1,-1);frame.addView(new Finder(),-1,-1);
        page.addView(frame,side,side);
        LinearLayout options=Glass.body(this);options.setBackground(Glass.surface(this));
        options.setPadding(dp(16),dp(10),dp(16),dp(16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(16);page.addView(options,lp);
        mutual=new CheckBox(this);mutual.setText("同时邀请对方查看本机");Glass.choice(mutual);
        mutual.setChecked(getIntent().getBooleanExtra("mutual",false));options.addView(mutual,-1,-2);
        TextView privacy=text(options,"",14);privacy.setGravity(Gravity.START);
        String mode=getIntent().getStringExtra("mode");
        Runnable explain=()->privacy.setText(mutual.isChecked()?
            "对方核对数字并同意后，将能查看本机"+mode+"。":"仅添加对方，不会向对方发送本机配对码。");
        mutual.setOnCheckedChangeListener((v,checked)->explain.run());explain.run();
        LinearLayout actions=new LinearLayout(this);
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);row.topMargin=dp(14);page.addView(actions,row);
        Button back=new Button(this);back.setText("取消");Glass.action(back,false,false);
        back.setOnClickListener(v->finish());actions.addView(back,new LinearLayout.LayoutParams(0,-2,1));
        Button manual=new Button(this);manual.setText("改用手动输入");Glass.action(manual,true,false);
        manual.setOnClickListener(v->{setResult(RESULT_FIRST_USER);finish();});
        LinearLayout.LayoutParams more=new LinearLayout.LayoutParams(0,-2,1.85f);more.leftMargin=dp(10);actions.addView(manual,more);
        setContentView(scroll);preview.setSurfaceTextureListener(this);
        if(checkSelfPermission("android.permission.CAMERA")!=0)requestPermissions(new String[]{"android.permission.CAMERA"},7);
    }
    public void onRequestPermissionsResult(int id,String[] names,int[] results){
        super.onRequestPermissionsResult(id,names,results);
        if(checkSelfPermission("android.permission.CAMERA")==0)start();
        else hint.setText("相机权限未开启，可在系统设置中允许或改用手动输入");
    }
    protected void onResume(){super.onResume();foreground=true;start();}
    protected void onPause(){foreground=false;release();super.onPause();}
    protected void onDestroy(){decoder.shutdownNow();super.onDestroy();}
    public void onSurfaceTextureAvailable(SurfaceTexture surface,int width,int height){start();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture surface){release();return true;}
    public void onSurfaceTextureUpdated(SurfaceTexture surface){}
    public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h){}
    void release(){
        ui.removeCallbacksAndMessages(null);
        Camera old=camera;camera=null;
        if(old!=null){
            try{old.setOneShotPreviewCallback(null);old.stopPreview();}catch(RuntimeException ignored){}
            old.release();
        }
    }
    void start(){
        if(!foreground || camera!=null || !preview.isAvailable() || done || checkSelfPermission("android.permission.CAMERA")!=0)return;
        try{
            int index=0;
            Camera.CameraInfo info=new Camera.CameraInfo();
            for(int i=0;i<Camera.getNumberOfCameras();i++){
                Camera.getCameraInfo(i,info);
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){index=i;break;}
            }
            Camera.getCameraInfo(index,info);
            camera=Camera.open(index);
            Camera.Parameters params=camera.getParameters();
            Camera.Size best=params.getPreviewSize();
            for(Camera.Size s:params.getSupportedPreviewSizes())
                if(Math.abs(s.width-1280)+Math.abs(s.height-720)<Math.abs(best.width-1280)+Math.abs(best.height-720))best=s;
            params.setPreviewSize(best.width,best.height);
            params.setPreviewFormat(ImageFormat.NV21);
            boolean continuous=params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            if(continuous)params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);camera.setDisplayOrientation(info.orientation);
            Matrix scale=new Matrix();
            float aspect=best.width/(float)best.height;
            boolean rotated=info.orientation%180!=0;
            scale.setScale(rotated?1:aspect,rotated?aspect:1,preview.getWidth()/2f,preview.getHeight()/2f);
            preview.setTransform(scale);
            camera.setPreviewTexture(preview.getSurfaceTexture());camera.startPreview();
            if(!continuous)focus();
            next();
        }catch(Exception e){release();hint.setText("相机不可用，请关闭其他相机应用或改用手动输入");}
    }
    void focus(){
        if(camera==null)return;
        try{camera.autoFocus((ok,c)->{if(camera==c)ui.postDelayed(this::focus,1600);});}catch(RuntimeException ignored){}
    }
    void next(){
        if(camera==null||done)return;
        try{camera.setOneShotPreviewCallback((data,c)->{
            if(c!=camera||done)return;
            Camera.Size size=c.getParameters().getPreviewSize();
            decoder.execute(()->{
                try{
                    String value=Pair.decode(data,size.width,size.height);
                    ui.post(()->{
                        if(!foreground||c!=camera||done)return;
                        done=true;setResult(RESULT_OK,new Intent().putExtra("qr",value).putExtra("mutual",mutual.isChecked()));finish();
                    });
                }catch(Exception e){
                    ui.post(()->{
                        if(c!=camera)return;
                        if(e instanceof IllegalArgumentException)hint.setText("请扫描电量信使的配对二维码");
                        ui.postDelayed(this::next,150);
                    });
                }
            });
        });}catch(RuntimeException e){release();hint.setText("相机已暂停，请返回重试");}
    }
}
