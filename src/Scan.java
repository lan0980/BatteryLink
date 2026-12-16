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
        TextView t=new TextView(this);t.setTextColor(Color.WHITE);t.setTextSize(size);
        t.setText(msg);t.setGravity(Gravity.CENTER);t.setPadding(0,dp(9),0,dp(9));
        page.addView(t,-1,-2);return t;
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff102f31);
        if(Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener((v,w)->{
            Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom);return w;
        });
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(20),dp(14),dp(20),dp(18));scroll.addView(page);
        text(page,"扫描电量信使二维码",21).setTypeface(Typeface.DEFAULT_BOLD);
        hint=text(page,"将对方手机上的完整二维码放入取景框",14);
        int side=Math.min(getResources().getDisplayMetrics().widthPixels-dp(44),
            (int)(getResources().getDisplayMetrics().heightPixels*.47));
        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(0xffc0f691);frame.setPadding(dp(2),dp(2),dp(2),dp(2));
        preview=new TextureView(this);frame.addView(preview,-1,-1);page.addView(frame,side,side);
        mutual=new CheckBox(this);mutual.setText("同时邀请对方查看本机");
        mutual.setChecked(getIntent().getBooleanExtra("mutual",false));
        mutual.setTextColor(Color.WHITE);mutual.setTextSize(17);
        mutual.setButtonTintList(android.content.res.ColorStateList.valueOf(0xffc0f691));page.addView(mutual,-1,-2);
        TextView privacy=text(page,"",14);
        String mode=getIntent().getStringExtra("mode");
        Runnable explain=()->privacy.setText(mutual.isChecked()?
            "对方核对数字并同意后，将能查看本机"+mode+"。":"扫码只添加对方，不会把本机配对码发给对方。");
        mutual.setOnCheckedChangeListener((v,checked)->explain.run());explain.run();
        Button manual=new Button(this);manual.setText("改用手动输入");manual.setOnClickListener(v->{setResult(RESULT_FIRST_USER);finish();});
        page.addView(manual,-1,-2);
        TextView back=text(page,"取消",16);back.setOnClickListener(v->finish());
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
