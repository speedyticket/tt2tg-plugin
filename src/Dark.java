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
    static final int PLANE=8,LINK=9,COPY=10,PLUS=11,CHECK=12,NEXT=13,FACE=14,REPEAT=15,VIDEO=16,
        SLIDERS=17,EDIT=18,INFO=19,TRASH=20,STORAGE=21,USER=22,LOG=23,REMOVE=24,BACK=25,EXIT=26;
    static final int RED=0xffff5265;

    static boolean badge(TextView v,Integer number,boolean animate){
        int next=number==null?0:number;
        if(Integer.valueOf(next).equals(v.getTag()))return false;
        v.animate().cancel();
        boolean was=v.getTag()!=null&&v.getVisibility()==View.VISIBLE;
        v.setTag(next);
        if(next>0)v.setText(String.valueOf(next));
        boolean play=animate&&Sheet.animations()&&(was||next>0);
        v.setVisibility(play||next>0?View.VISIBLE:View.INVISIBLE);
        v.setAlpha(play&&!was?0f:1f);
        float start=play?(was?.91f:.65f):1;
        v.setScaleX(start);v.setScaleY(start);
        if(play){
            float end=next==0?.65f:1;
            v.animate().alpha(next==0?0:1).scaleX(end).scaleY(end).setDuration(125)
                .withEndAction(()->{if(Integer.valueOf(0).equals(v.getTag()))v.setVisibility(View.INVISIBLE);}).start();
        }
        return true;
    }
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
        int tint=WHITE;
        Icon color(int value){tint=value;return this;}
        void line(Canvas c,float... xy){
            Path path=new Path();path.moveTo(xy[0],xy[1]);
            for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
            c.drawPath(path,pen);
        }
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
            pen.setColor(type==ERROR?MUTED:tint);
            pen.setStrokeWidth(1.75f);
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
                case PLANE:line(c,-10,0,10,-9,5,10,-1,3,-10,0);c.drawLine(-1,3,9,-8,pen);break;
                case LINK:
                    c.rotate(-45);c.drawArc(-11,-4.5f,-2,4.5f,90,180,false,pen);
                    c.drawArc(2,-4.5f,11,4.5f,-90,180,false,pen);
                    for(float y:new float[]{-4.5f,4.5f}){c.drawLine(-6.5f,y,-1,y,pen);c.drawLine(1,y,6.5f,y,pen);}
                    c.drawLine(-4,0,4,0,pen);break;
                case COPY:
                    c.drawRoundRect(-4,-4,10,10,2,2,pen);line(c,-8,4,-9,3,-9,-8,-8,-9,3,-9,4,-8);break;
                case PLUS:c.drawLine(-9,0,9,0,pen);c.drawLine(0,-9,0,9,pen);break;
                case CHECK:pen.setStrokeWidth(2.4f);line(c,-8,0,-2,6,9,-6);break;
                case BACK:c.rotate(180);line(c,-2,-5,3,0,-2,5);break;
                case NEXT:line(c,-2,-5,3,0,-2,5);break;
                case FACE:
                    c.drawCircle(0,0,10,pen);c.drawPoint(-3,-2,pen);c.drawPoint(3,-2,pen);
                    c.drawArc(-5,-4,5,5,30,120,false,pen);break;
                case REPEAT:
                    for(int i=0;i<2;i++){
                        line(c,-9,-2,-9,-4,-7,-6,9,-6);line(c,6,-9,9,-6,6,-3);c.rotate(180);
                    }break;
                case VIDEO:
                    c.drawRoundRect(-10,-8,10,8,2,2,pen);line(c,-2,-3,3,0,-2,3,-2,-3);
                    for(int x:new int[]{-10,10})for(int y=-4;y<=4;y+=4)c.drawLine(x,y,x*.78f,y,pen);break;
                case SLIDERS:
                    for(int i=0;i<2;i++){
                        c.drawLine(-10,-5,-6,-5,pen);c.drawCircle(-3,-5,2.7f,pen);c.drawLine(0,-5,10,-5,pen);c.rotate(180);
                    }break;
                case EDIT:line(c,-9,9,-8,4,5,-9,9,-5,-4,8,-9,9);c.drawLine(2,-6,6,-2,pen);break;
                case INFO:c.drawCircle(0,0,10,pen);c.drawPoint(0,-5,pen);c.drawLine(0,-1,0,5,pen);break;
                case TRASH:
                    line(c,-7,-6,-6,9,6,9,7,-6);c.drawLine(-9,-6,9,-6,pen);line(c,-3,-6,-3,-9,3,-9,3,-6);
                    for(int x:new int[]{-2,2})c.drawLine(x,-2,x,5,pen);break;
                case STORAGE:c.drawRoundRect(-10,-7,10,7,3,3,pen);c.drawLine(-10,0,10,0,pen);c.drawPoint(6,3.5f,pen);break;
                case USER:c.drawCircle(0,-5,4,pen);c.drawArc(-8,2,8,15,180,180,false,pen);break;
                case LOG:line(c,-10,0,-5,0,-2,-8,2,8,5,0,10,0);break;
                case REMOVE:c.drawCircle(0,0,9,pen);c.drawLine(-4,0,4,0,pen);break;
                case EXIT:line(c,0,-9,-8,-9,-8,9,0,9);c.drawLine(-2,0,10,0,pen);line(c,5,-5,10,0,5,5);break;
                case ERROR:
                    c.drawCircle(0,0,10,pen);c.drawLine(0,-5,0,1,pen);c.drawPoint(0,5,pen);break;
            }
        }
    }
}
