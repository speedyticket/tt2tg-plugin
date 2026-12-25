package dev.tt2tg;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import dev.tt2tg.Dark.Icon;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.util.ArrayDeque;
import static dev.tt2tg.Dark.*;

// A single window. Previous pages keep their measured views and scroll positions.
final class Sheet extends Dialog {
    final Panel p;
    final FrameLayout root;
    final View dim;
    final ArrayDeque<ScrollView> pages=new ArrayDeque<>();
    LinearLayout body;
    ScrollView surface;
    boolean leaving;
    Runnable cleanup;
    java.util.function.Consumer<Boolean> focus;
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focus!=null&&!leaving)focus.accept(focused&&pages.size()==1);
    }
    final DecelerateInterpolator ease=new DecelerateInterpolator(1.6f);
    Sheet(Panel p){
        super(p.a,android.R.style.Theme_Material_NoActionBar);
        this.p=p;
        root=new FrameLayout(p.a);
        dim=new View(p.a);dim.setBackgroundColor(0x92000000);dim.setOnClickListener(v->exit(null));
        root.addView(dim,-1,-1);setContentView(root);
        Window w=getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));w.setWindowAnimations(0);
        w.setNavigationBarColor(GRAY);w.setStatusBarColor(0);
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if(android.os.Build.VERSION.SDK_INT>=30){
            w.setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,in)->{
                Insets s=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                root.setPadding(s.left,s.top+p.dp(12),s.right,0);
                for(ScrollView page:pages)page.setPadding(0,0,0,s.bottom);
                return in;
            });
        }
        setOnDismissListener(d->{if(p.sheet==this)p.sheet=null;});
    }
    static boolean animations(){return android.animation.ValueAnimator.areAnimatorsEnabled();}
    void open(){
        if(p.sheet!=null)p.sheet.dismiss();
        p.sheet=this;
        show();getWindow().setLayout(-1,-1);
        if(!animations())return;
        dim.setAlpha(0);dim.animate().alpha(1).setDuration(190).start();
        surface.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View v,int l,int t,int r,int b,int x,int y,int z,int q){
                v.removeOnLayoutChangeListener(this);
                if(leaving)return;
                v.setTranslationY(b-t);
                v.animate().translationY(0).setDuration(225).setInterpolator(ease).start();
            }
        });
    }
    public void dismiss(){
        leaving=true;dim.animate().cancel();
        if(cleanup!=null){cleanup.run();cleanup=null;}
        if(surface!=null)surface.animate().cancel();
        super.dismiss();
    }
    void exit(Runnable next){
        if(leaving)return;
        leaving=true;
        Runnable end=()->{dismiss();if(next!=null&&!p.closed&&!p.busy)p.guard(next);};
        if(!animations()){end.run();return;}
        dim.animate().alpha(0).setDuration(180).start();
        surface.animate().translationY(surface.getHeight()).setDuration(185).setInterpolator(ease).withEndAction(end).start();
    }
    public void onBackPressed(){back();}
    public void cancel(){back();}
    void back(){
        if(leaving)return;
        if(pages.size()<2){exit(null);return;}
        pages.pop();swap(pages.peek(),-1);
        body=(LinearLayout)surface.getChildAt(0);
    }
    void swap(ScrollView next,int direction){
        if(surface!=null){
            if(focus!=null)focus.accept(false);
            surface.animate().cancel();root.removeView(surface);
            next.setPadding(0,0,0,surface.getPaddingBottom());
        }
        surface=next;
        next.setTranslationX(0);next.setTranslationY(0);next.setAlpha(1);
        root.addView(next,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        if(focus!=null&&pages.size()==1&&root.hasWindowFocus())next.post(()->{if(!leaving&&surface==next)focus.accept(true);});
        if(isShowing()&&animations()){
            next.setAlpha(.65f);next.setTranslationX(p.dp(18)*direction);
            next.animate().alpha(1).translationX(0).setDuration(155).setInterpolator(ease).start();
        }
    }
    final class Page extends ScrollView {
        float x0,y0;
        boolean canDrag,dragging;
        final int slop=ViewConfiguration.get(p.a).getScaledTouchSlop();
        Page(){super(Sheet.this.p.a);}
        public boolean dispatchTouchEvent(MotionEvent e){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                x0=e.getRawX();y0=e.getRawY();canDrag=!canScrollVertically(-1);dragging=false;
            }
            float dy=e.getRawY()-y0;
            if(action==MotionEvent.ACTION_MOVE&&canDrag&&!leaving&&!dragging){
                if(dy < -slop)canDrag=false;
                if(dy>slop&&dy>Math.abs(e.getRawX()-x0)){
                    MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);cancel.recycle();dragging=true;
                }
            }
            if(!dragging)return super.dispatchTouchEvent(e);
            float y=Math.max(0,dy);
            if(action==MotionEvent.ACTION_MOVE){
                setTranslationY(y);dim.setAlpha(Math.max(0,1-y/Math.max(1,getHeight())));
            }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                dragging=false;
                if(y>Math.min(getHeight()*.25,p.dp(88))&&action==MotionEvent.ACTION_UP)exit(null);
                else{animate().translationY(0).setDuration(160).start();dim.animate().alpha(1).setDuration(160).start();}
            }
            return true;
        }
    }
    void page(String title,String value){
        ScrollView scroll=new Page();
        GradientDrawable bg=shape(GRAY,0);float r=p.dp(23);
        bg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
        scroll.setBackground(bg);scroll.setVerticalScrollBarEnabled(false);
        body=p.column();body.setPadding(p.dp(20),p.dp(12),p.dp(20),p.dp(20));scroll.addView(body);
        View handle=new View(p.a);handle.setBackground(shape(0xff89898c,p.dp(3)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(p.dp(34),p.dp(4));
        lp.gravity=Gravity.CENTER_HORIZONTAL;lp.bottomMargin=p.dp(11);body.addView(handle,lp);
        LinearLayout header=p.row(body);header.setMinimumHeight(p.dp(48));
        if(pages.size()>1){
            Icon back=icon(header,BACK,WHITE,32);back.setContentDescription("Назад");back.setOnClickListener(v->back());
        }
        TextView heading=text(header,title,21,WHITE,true);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        if(value!=null)text(header,value,14,MUTED,false);
        pages.push(scroll);swap(scroll,1);
    }
    TextView text(LinearLayout parent,String title,int size,int color,boolean stretch){
        TextView t=new TextView(p.a);t.setText(title);t.setTextSize(size);t.setTextColor(color);
        t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0,p.dp(5),0,p.dp(5));
        parent.addView(t,new LinearLayout.LayoutParams(stretch?0:-2,-2,stretch?1:0));
        return t;
    }
    Icon icon(LinearLayout line,int type,int color,int width){
        Icon i=new Icon(p.a,type,null).color(color);
        line.addView(i,p.dp(width),p.dp(44));return i;
    }
    void tap(View v,Runnable action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x20ffffff),null,shape(WHITE,p.dp(12))));
        v.setOnClickListener(x->{if(!p.busy&&!p.closed&&!leaving)p.guard(action);});
    }
    LinearLayout line(int type,String title,int color){
        LinearLayout row=p.row(body);row.setMinimumHeight(p.dp(50));
        Icon icon=icon(row,type,color,42);
        ((LinearLayout.LayoutParams)icon.getLayoutParams()).leftMargin=-p.dp(10);
        TextView label=text(row,title,16,color,true);label.setPadding(p.dp(8),p.dp(6),p.dp(6),p.dp(6));
        return row;
    }
    TextView item(int type,String title,String value,boolean more,Runnable action){
        LinearLayout row=line(type,title,WHITE);
        TextView t=text(row,value,14,MUTED,false);t.setSingleLine(true);
        t.setMaxWidth(p.a.getResources().getDisplayMetrics().widthPixels/3);
        if(more){
            Icon arrow=icon(row,NEXT,MUTED,32);arrow.setScaleX(1.3f);arrow.setScaleY(1.3f);
            ((LinearLayout.LayoutParams)arrow.getLayoutParams()).rightMargin=-p.dp(10);
        }
        if(action!=null)tap(row,action);
        return t;
    }
    void item(int type,String label,Runnable action){item(type,label,null,false,action);}
    void link(int type,String label,Runnable action){item(type,label,null,true,action);}
    void danger(int type,String label,Runnable action){tap(line(type,label,RED),action);}
    void divider(){
        View v=new View(p.a);v.setBackgroundColor(0x39ffffff);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,p.dp(1)));
        lp.setMargins(0,p.dp(9),0,p.dp(9));body.addView(v,lp);
    }
    void info(String message){
        TextView note=p.label(body,message,14);note.setTextColor(MUTED);
        note.setPadding(0,p.dp(8),0,p.dp(8));
    }
    void confirm(String title,String message,String yes,Runnable action){
        page(title,null);info(message);divider();
        danger(TRASH,yes,()->exit(action));item(BACK,"Отмена",this::back);
    }
    void toggle(String title,boolean checked,android.widget.CompoundButton.OnCheckedChangeListener listener){
        LinearLayout row=line(REPEAT,title,WHITE);
        Switch sw=new Switch(p.a);sw.setSwitchMinWidth(p.dp(46));
        sw.setThumbTintList(ColorStateList.valueOf(WHITE));
        sw.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{PINK,0xff58585d}));
        sw.setChecked(checked);sw.setContentDescription(title);sw.setOnCheckedChangeListener(listener);
        row.addView(sw,-2,p.dp(48));tap(row,sw::toggle);
    }
}
