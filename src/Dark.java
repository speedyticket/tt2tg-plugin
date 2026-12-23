package dev.tt2tg;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class Dark {
    static final int BLACK=0xff000000,GRAY=0xff1c1c1e,WHITE=0xffffffff,MUTED=0xffaaaaaf,PINK=0xfffe2c55;
    static final int REFRESH=0,SETTINGS=1,CLOSE=2,SAVE=3,PACK=4,ERROR=5,MORE=6,DOWN=7;

    static GradientDrawable shape(int color,float radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
    }
    static void style(Button b,int color,int radius){
        b.setStateListAnimator(null);b.setElevation(0);b.setBackgroundTintList(null);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),
            shape(color,radius),null));
        b.setTextColor(WHITE);b.setTypeface(Typeface.create("sans-serif-medium",0));
        b.setMinWidth(0);b.setMinimumWidth(0);b.setAllCaps(false);
    }
    static AlertDialog.Builder menu(Context context){
        return new AlertDialog.Builder(context,android.R.style.Theme_Material_Dialog_Alert){
            @Override public AlertDialog create(){
                AlertDialog dialog=super.create();
                dialog.setOnShowListener(d->{
                    int dp=Math.round(context.getResources().getDisplayMetrics().density);
                    dialog.getWindow().setBackgroundDrawable(shape(GRAY,16*dp));
                    for(int i=-1;i>=-3;i--){
                        Button b=dialog.getButton(i);
                        if(b!=null){style(b,GRAY,10*dp);b.setTextColor(i==-1?PINK:WHITE);}
                    }
                    ListView list=dialog.getListView();
                    if(list!=null)list.setDivider(null);
                });
                return dialog;
            }
        };
    }

    static final class Icon extends View {
        final int type;
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        Icon(Context c,int type,String description){
            super(c);this.type=type;setContentDescription(description);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(1.8f);
            pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
            setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),null,shape(WHITE,200)));
        }
        protected void onDraw(Canvas c){
            float scale=Math.min(getWidth(),getHeight())/44f;
            c.translate(getWidth()/2f,getHeight()/2f);c.scale(scale,scale);
            pen.setColor(type==ERROR?MUTED:WHITE);
            switch(type){
                case REFRESH:
                    c.drawArc(-8,-8,8,8,-40,285,false,pen);
                    c.drawLines(new float[]{2,-6,7,-6,7,-6,7,-11},pen);break;
                case SETTINGS:
                    c.drawCircle(0,0,3,pen);c.drawCircle(0,0,7.5f,pen);
                    pen.setStrokeWidth(3);
                    for(int i=0;i<8;i++){c.drawLine(0,8,0,9,pen);c.rotate(45);}
                    pen.setStrokeWidth(1.8f);break;
                case CLOSE:
                    c.drawLine(-6,-6,6,6,pen);c.drawLine(-6,6,6,-6,pen);break;
                case SAVE:
                    c.drawLines(new float[]{0,-9,0,4,-5,-1,0,4,0,4,5,-1,-8,5,-8,9,-8,9,8,9,8,9,8,5},pen);break;
                case PACK:
                    c.drawRoundRect(-9,-7,9,9,4,4,pen);c.drawLine(-5,-10,5,-10,pen);
                    c.drawLine(-3,1,3,1,pen);c.drawLine(0,-2,0,4,pen);break;
                case DOWN:
                    c.drawLines(new float[]{-5,-2,0,3,0,3,5,-2},pen);break;
                case MORE:
                    pen.setStrokeWidth(3.5f);c.drawPoints(new float[]{-6,0,0,0,6,0},pen);break;
                case ERROR:
                    c.drawCircle(0,0,10,pen);c.drawLine(0,-5,0,1,pen);c.drawPoint(0,5,pen);break;
            }
        }
    }
}
