package io.lan.batterylink;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.View;

// Static light fields and translucent material. No screenshot capture or per-frame blur.
final class Frost extends Drawable {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader base,mint,blue;
    protected void onBoundsChange(Rect b){
        if(b.width()<1||b.height()<1)return;
        float w=b.width(),h=b.height();
        base=new LinearGradient(0,0,w,h,new int[]{0xffd5f0e9,0xffe7f0f8,0xffd8e9e3},null,Shader.TileMode.CLAMP);
        mint=new RadialGradient(w*.12f,h*.28f,w*.72f,0xff85ddca,0x0085ddca,Shader.TileMode.CLAMP);
        blue=new RadialGradient(w*.97f,h*.52f,w*.84f,0xffa3c5ee,0x00a3c5ee,Shader.TileMode.CLAMP);
    }
    public void draw(Canvas canvas){
        p.setShader(base);canvas.drawRect(getBounds(),p);
        p.setShader(mint);canvas.drawRect(getBounds(),p);
        p.setShader(blue);canvas.drawRect(getBounds(),p);
    }
    public void setAlpha(int a){p.setAlpha(a);}
    public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    public int getOpacity(){return PixelFormat.OPAQUE;}
    static GradientDrawable panel(int corner,int border,int a,int b){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        d.setCornerRadius(corner);d.setStroke(border,0xc9ffffff);return d;
    }
    static final class Meter extends View{
        final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int ink;int pct=-1;
        Meter(Context c,int color){super(c);ink=color;}
        void update(int n){if(n!=pct){pct=n;invalidate();}}
        protected void onDraw(Canvas canvas){
            float h=getHeight(),w=getWidth();
            brush.setColor(0xffc3d8e0);canvas.drawRoundRect(0,0,w,h,h/2,h/2,brush);
            brush.setColor(ink);
            if(pct>0)canvas.drawRoundRect(0,0,w*pct/100,h,h/2,h/2,brush);
        }
    }
}
