package cn.yunjian.notes;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Artwork extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Artwork(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    private void fill(int color){p.setStyle(Paint.Style.FILL);p.setColor(color);p.setShader(null);}
    private void box(Canvas c,float l,float t,float r,float b,float rd,int color){
        fill(color);c.drawRoundRect(l,t,r,b,rd,rd,p);
    }
    private void cloud(Canvas c,float x,float y,float s,int color){
        c.save();c.translate(x,y);c.scale(s,s);fill(color);
        c.drawCircle(18,0,18,p);c.drawCircle(44,-12,28,p);c.drawCircle(72,-1,19,p);
        c.drawRoundRect(14,0,72,18,8,8,p);c.restore();
    }
    private void star(Canvas c,float x,float y,float r,int color){
        c.save();c.translate(x,y);fill(color);Path a=new Path();a.moveTo(0,-r);
        a.quadTo(r*.12f,-r*.1f,r,0);a.quadTo(r*.12f,r*.1f,0,r);
        a.quadTo(-r*.12f,r*.1f,-r,0);a.quadTo(-r*.12f,-r*.1f,0,-r);
        c.drawPath(a,p);c.restore();
    }
    @Override protected void onDraw(Canvas c){
        float scale=Math.min(getWidth()/315f,getHeight()/173f);
        c.translate(getWidth()/2f-157.5f*scale,getHeight()/2f-86.5f*scale);c.scale(scale,scale);
        fill(0xffe9e9ff);c.drawCircle(161,88,77,p);
        cloud(c,24,102,.99f,0xffd9e6ff);cloud(c,201,72,.93f,0xffd5e4ff);
        fill(0xffd2d4f6);c.drawOval(86,146,229,157,p);
        c.save();c.rotate(12,178,80);
        box(c,130,30,223,140,11,0xffb4bbff);box(c,130,26,223,136,11,0xffffffff);
        for(int i=0;i<4;i++)box(c,153,46+i*11,210,49+i*11,2,0xffe5e4ff);c.restore();
        c.save();c.rotate(-12,153,91);
        box(c,99,36,198,149,10,0xff34238f);
        box(c,102,127,194,144,6,0xffdedbfe);box(c,102,123,194,141,6,0xffffffff);
        box(c,111,136,194,137.5f,1,0xffd5d5f1);
        fill(0xffff8156);Path ribbon=new Path();ribbon.moveTo(164,134);ribbon.lineTo(179,134);ribbon.lineTo(179,160);ribbon.lineTo(171,154);ribbon.lineTo(164,160);c.drawPath(ribbon,p);
        fill(0xff6954eb);p.setShader(new LinearGradient(120,20,169,127,0xff9085ff,0xff5545d6,Shader.TileMode.CLAMP));
        Path cover=new Path();cover.moveTo(99,136);cover.lineTo(99,41);cover.quadTo(99,28,112,28);cover.lineTo(190,28);cover.quadTo(198,28,198,36);cover.lineTo(198,126);cover.quadTo(198,131,193,131);cover.lineTo(109,131);cover.quadTo(102,131,99,136);cover.close();c.drawPath(cover,p);
        box(c,110,28,116,131,1,0x40ffffff);
        cloud(c,131,80,.54f,0xffffffff);
        p.setColor(0xff6956df);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(3);
        c.drawLine(155,71,155,84,p);c.drawLine(149,79,155,85,p);c.drawLine(155,85,161,79,p);
        c.restore();
        cloud(c,203,118,.76f,0xffbbcffa);cloud(c,201,114,.76f,0xfffeffff);
        star(c,71,46,10,0xffff9968);star(c,252,84,8,0xff7c6eee);star(c,235,23,6,0xffffad67);
        fill(0xffaaa4ee);c.drawCircle(65,125,3,p);c.drawCircle(90,25,2.5f,p);
    }
}
