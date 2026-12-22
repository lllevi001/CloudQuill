package cn.yunjian.notes;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Mark extends View{
    String kind; int tint;
    Mark(Context c,String kind,int color){super(c);this.kind=kind;tint=color;}
    @Override protected void onDraw(Canvas c){
        float unit=getResources().getDisplayMetrics().density;
        c.translate(getWidth()/2f-12*unit,getHeight()/2f-12*unit);c.scale(unit,unit);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(tint);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);
        p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        Path a=new Path();
        switch(kind){
        case "profile":c.drawCircle(12,7.5f,4,p);a.moveTo(4.5f,20);a.cubicTo(4.5f,12,19.5f,12,19.5f,20);break;
        case "lock":c.drawRoundRect(4.5f,10,19.5f,21,3,3,p);a.moveTo(7.5f,10);a.lineTo(7.5f,7);a.cubicTo(7.5f,1,16.5f,1,16.5f,7);a.lineTo(16.5f,10);c.drawLine(12,14.5f,12,16.5f,p);break;
        case "off":c.drawLine(3,3,21,21,p);
        case "eye":a.moveTo(2,12);a.cubicTo(6,3,18,3,22,12);a.cubicTo(18,21,6,21,2,12);c.drawCircle(12,12,3,p);break;
        case "shield":a.moveTo(12,2);a.lineTo(20,5);a.lineTo(20,12);a.quadTo(20,18,12,22);a.quadTo(4,18,4,12);a.lineTo(4,5);a.close();a.moveTo(8.5f,12);a.lineTo(11,14.5f);a.lineTo(15.5f,10);break;
        case "folder":a.moveTo(3,18);a.lineTo(3,6);a.quadTo(3,4,5,4);a.lineTo(10,4);a.lineTo(13,7);a.lineTo(19,7);a.quadTo(21,7,21,9);a.lineTo(21,18);a.quadTo(21,20,19,20);a.lineTo(5,20);a.quadTo(3,20,3,18);break;
        case "next":a.moveTo(10,7);a.lineTo(15,12);a.lineTo(10,17);break;
        case "back":a.moveTo(15,6);a.lineTo(9,12);a.lineTo(15,18);break;
        case "ok":c.drawCircle(12,12,9,p);a.moveTo(7,12);a.lineTo(10.5f,15);a.lineTo(17,9);break;
        case "time":c.drawCircle(12,12,9,p);a.moveTo(12,6);a.lineTo(12,12);a.lineTo(16,14);break;
        case "wifi":c.drawArc(0,5,24,29,225,90,false,p);c.drawArc(4,10,20,26,225,90,false,p);c.drawArc(8,15,16,23,225,90,false,p);c.drawPoint(12,19,p);break;
        }
        c.drawPath(a,p);
    }
}
