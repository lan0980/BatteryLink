package io.lan.batterylink;

import android.graphics.*;
import android.graphics.drawable.Drawable;

// One stroke weight for navigation and settings at every screen density.
final class Symbol extends Drawable {
    static final int DEVICES=0, PHONE=1, SETTINGS=2, SHARE=3, EYE=4,
        CLOCK=5, BELL=6, PULSE=7, DOWNLOAD=8, KEY=9, NEXT=10, POWER=11, SCAN=12;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int kind;
    Symbol(int kind,int color,int size){
        this.kind=kind;
        p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.9f);
        p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        setBounds(0,0,size,size);
    }
    void line(Canvas c,float... points){
        Path path=new Path();path.moveTo(points[0],points[1]);
        for(int i=2;i<points.length;i+=2)path.lineTo(points[i],points[i+1]);
        c.drawPath(path,p);
    }
    public void draw(Canvas c){
        Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);
        switch(kind){
            case DEVICES:
                c.drawRoundRect(2,3,15,19,2,2,p);c.drawLine(7,16,10,16,p);
                c.drawRoundRect(12,8,22,22,2,2,p);c.drawLine(16,19,18,19,p);break;
            case PHONE:
                c.drawRoundRect(5,2,19,22,3,3,p);c.drawLine(10,19,14,19,p);
                line(c,13,6,10,11,14,11,11,15);break;
            case SETTINGS:
                for(int i=0;i<3;i++){
                    int y=5+i*7,x=i==1?15:9;
                    c.drawCircle(x,y,2.5f,p);c.drawLine(3,y,x-3,y,p);c.drawLine(x+3,y,21,y,p);
                }break;
            case SHARE:
                c.drawCircle(5,12,2.8f,p);c.drawCircle(18,5,2.8f,p);c.drawCircle(18,19,2.8f,p);
                c.drawLine(8,10.5f,15,6.5f,p);c.drawLine(8,13.5f,15,17.5f,p);break;
            case EYE:
                Path eye=new Path();eye.moveTo(2,12);eye.quadTo(12,-2,22,12);eye.quadTo(12,26,2,12);
                c.drawPath(eye,p);c.drawCircle(12,12,3,p);break;
            case CLOCK:
                c.drawCircle(12,12,9,p);line(c,12,6,12,12,16,14);break;
            case BELL:
                c.drawArc(6,3,18,15,180,180,false,p);line(c,6,9,6,13,4,17,20,17,18,13,18,9);
                c.drawArc(10,17,14,21,15,150,false,p);break;
            case PULSE:line(c,2,13,7,13,10,4,14,20,17,10,19,13,22,13);break;
            case DOWNLOAD:line(c,12,3,12,15);line(c,7,10,12,15,17,10);line(c,4,16,4,20,20,20,20,16);break;
            case KEY:c.drawCircle(8,8,5,p);line(c,12,12,20,20,22,18);line(c,17,17,19,15);break;
            case NEXT:line(c,9,6,15,12,9,18);break;
            case POWER:c.drawArc(3,3,21,21,-55,290,false,p);c.drawLine(12,2,12,11,p);break;
            case SCAN:
                for(int i=0;i<4;i++){line(c,3,8,3,3,8,3);c.rotate(90,12,12);}
                c.drawLine(5,12,19,12,p);break;
        }
        c.restore();
    }
    public void setAlpha(int a){p.setAlpha(a);}
    public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
