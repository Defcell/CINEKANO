package de.defcell.cinekano;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Resolution-independent icons, drawn as native paths. */
final class AppIcon extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String name;private final int size;
    AppIcon(Context context,String name,int color){this.name=name;size=Math.round(24*context.getResources().getDisplayMetrics().density);paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);}
    @Override public void draw(Canvas canvas){canvas.save();canvas.translate(getBounds().left,getBounds().top);canvas.scale(getBounds().width()/24f,getBounds().height()/24f);Path p=new Path();
        switch(name){
            case "bell":p.moveTo(5,17);p.lineTo(7,14);p.lineTo(7,9);p.cubicTo(7,2,17,2,17,9);p.lineTo(17,14);p.lineTo(19,17);p.close();p.moveTo(10,21);p.lineTo(14,21);break;
            case "palette":canvas.drawCircle(12,12,9,paint);canvas.drawCircle(8,9,1,paint);canvas.drawCircle(15,8,1,paint);canvas.drawCircle(7,15,1,paint);p.moveTo(15,21);p.lineTo(13,16);p.lineTo(18,13);break;
            case "brand":p.moveTo(5,3);p.lineTo(5,21);p.moveTo(19,3);p.lineTo(10,12);p.lineTo(20,21);break;
            case "movies":canvas.drawRoundRect(3,5,21,21,2,2,paint);p.moveTo(3,10);p.lineTo(21,10);p.moveTo(7,5);p.lineTo(11,10);p.moveTo(14,5);p.lineTo(18,10);break;
            case "series":canvas.drawRoundRect(3,5,21,18,2,2,paint);p.moveTo(8,22);p.lineTo(16,22);p.moveTo(12,18);p.lineTo(12,22);break;
            case "settings":canvas.drawCircle(12,12,4,paint);canvas.drawCircle(12,12,9,paint);p.moveTo(12,1);p.lineTo(12,4);p.moveTo(12,20);p.lineTo(12,23);p.moveTo(1,12);p.lineTo(4,12);p.moveTo(20,12);p.lineTo(23,12);break;
            case "home":p.moveTo(3,10);p.lineTo(12,3);p.lineTo(21,10);p.lineTo(21,21);p.lineTo(15,21);p.lineTo(15,14);p.lineTo(9,14);p.lineTo(9,21);p.lineTo(3,21);p.close();break;
            case "search":canvas.drawCircle(10.5f,10.5f,6.5f,paint);p.moveTo(15.5f,15.5f);p.lineTo(21,21);break;
            case "library":p.moveTo(5,3);p.lineTo(19,3);p.lineTo(19,21);p.lineTo(12,16);p.lineTo(5,21);p.close();break;
            case "account":canvas.drawCircle(12,7.5f,4,paint);p.moveTo(4,21);p.cubicTo(4,13,20,13,20,21);break;
            case "previous":p.moveTo(15,5);p.lineTo(8,12);p.lineTo(15,19);break;
            case "next":p.moveTo(9,5);p.lineTo(16,12);p.lineTo(9,19);break;
            case "back":p.moveTo(14,5);p.lineTo(7,12);p.lineTo(14,19);p.moveTo(7,12);p.lineTo(21,12);break;
            case "pause":p.addRect(6,4,9,20,Path.Direction.CW);p.addRect(15,4,18,20,Path.Direction.CW);break;
            case "info":canvas.drawCircle(12,12,9,paint);canvas.drawCircle(12,7,0.7f,paint);p.moveTo(12,11);p.lineTo(12,17);break;
            case "play":p.moveTo(8,4);p.lineTo(20,12);p.lineTo(8,20);p.close();break;
            case "refresh":canvas.drawArc(4,4,20,20,35,300,false,paint);p.moveTo(20,4);p.lineTo(20,10);p.lineTo(14,10);break;
            case "calendar":canvas.drawRoundRect(3,5,21,21,3,3,paint);p.moveTo(3,10);p.lineTo(21,10);p.moveTo(8,3);p.lineTo(8,7);p.moveTo(16,3);p.lineTo(16,7);break;
            case "check":p.moveTo(4,12);p.lineTo(9,17);p.lineTo(20,6);break;
            case "plus":p.moveTo(12,4);p.lineTo(12,20);p.moveTo(4,12);p.lineTo(20,12);break;
            case "fullscreen":p.moveTo(9,3);p.lineTo(3,3);p.lineTo(3,9);p.moveTo(15,3);p.lineTo(21,3);p.lineTo(21,9);p.moveTo(3,15);p.lineTo(3,21);p.lineTo(9,21);p.moveTo(15,21);p.lineTo(21,21);p.lineTo(21,15);break;
            case "collapse":p.moveTo(3,9);p.lineTo(9,9);p.lineTo(9,3);p.moveTo(21,9);p.lineTo(15,9);p.lineTo(15,3);p.moveTo(3,15);p.lineTo(9,15);p.lineTo(9,21);p.moveTo(21,15);p.lineTo(15,15);p.lineTo(15,21);break;
            case "pip":canvas.drawRoundRect(2,4,22,20,2,2,paint);canvas.drawRoundRect(12,12,19,17,1,1,paint);break;
            case "source":canvas.drawRoundRect(3,4,21,20,3,3,paint);p.moveTo(7,9);p.lineTo(17,9);p.moveTo(7,15);p.lineTo(17,15);canvas.drawCircle(10,9,2,paint);canvas.drawCircle(14,15,2,paint);break;
            default:p.moveTo(9,5);p.lineTo(16,12);p.lineTo(9,19);
        }
        canvas.drawPath(p,paint);canvas.restore();
    }
    @Override public int getIntrinsicWidth(){return size;}@Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}@Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
