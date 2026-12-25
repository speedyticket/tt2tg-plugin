package dev.tt2tg;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static dev.tt2tg.Dark.*;

final class Editor {
    final Panel p;
    final String key;
    final History h;
    final List<String> order=new ArrayList<>();
    final Set<String> selected=new LinkedHashSet<>();
    final GridView grid;
    final Dialog window;
    final TextView heading,note,amount;
    final Button action,mode;
    final List<String> displayed=new ArrayList<>();
    final Numbers numbers=new Numbers();
    final Grid adapter=new Grid();
    final Previews previews;
    PackEdit.View base;
    boolean sorting,selecting,returning,accent;

    Editor(Panel p,String key,History h){
        this.p=p;this.key=key;this.h=h;
        previews=new Previews(p);
        window=new Dialog(p.a,android.R.style.Theme_Material_NoActionBar){
            public void onWindowFocusChanged(boolean focus){
                super.onWindowFocusChanged(focus);
                if(focus)resumeVisible();
            }
            public void onBackPressed(){if(!p.busy){if(sorting||selecting)reset();else dismiss();}}
        };
        LinearLayout root=p.column();root.setBackgroundColor(BLACK);
        LinearLayout header=p.row(root);
        heading=p.label(header,"",18);heading.setMaxLines(2);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        p.icon(header,REFRESH,"Обновить",this::refresh);
        p.icon(header,MORE,"Действия",this::menu);
        p.icon(header,CLOSE,"Закрыть",()->{if(!p.busy)window.dismiss();});
        LinearLayout info=p.row(root);
        amount=p.label(info,"",13);amount.setTextColor(WHITE);
        amount.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        note=p.label(info,"",13);note.setTextColor(MUTED);note.setPadding(p.dp(12),0,0,0);
        grid=new GridView(p.a);grid.setNumColumns(4);grid.setAdapter(adapter);
        grid.setRecyclerListener(v->previews.unbind((ImageView)((FrameLayout)v).getChildAt(0)));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setOnItemClickListener((v,item,i,id)->{
            if(p.busy||sorting)return;
            String uid=order.get(i);
            if(selecting){if(!selected.remove(uid))selected.add(uid);render();}
            else enlarge(uid);
        });
        grid.setOnItemLongClickListener((v,item,i,id)->{
            if(p.busy)return true;
            String uid=order.get(i);
            if(sorting)item.startDragAndDrop(null,new View.DragShadowBuilder(item),uid,0);
            else options(uid);
            return true;
        });
        grid.setOnDragListener((v,e)->{
            if(!sorting||p.busy||!order.contains(e.getLocalState()))return false;
            int y=(int)e.getY();
            if(e.getAction()==DragEvent.ACTION_DRAG_LOCATION){
                if(y<p.dp(40))grid.smoothScrollBy(-p.dp(60),120);
                if(y>grid.getHeight()-p.dp(40))grid.smoothScrollBy(p.dp(60),120);
            }
            if(e.getAction()==DragEvent.ACTION_DROP){
                int pos=grid.pointToPosition((int)e.getX(),y);
                if(pos>=0){String uid=(String)e.getLocalState();order.remove(uid);order.add(pos,uid);render();}
            }
            return true;
        });
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=p.row(root);
        mode=p.button(actions,"",()->{});
        mode.setOnClickListener(v->{
            if(p.busy){p.stop=true;note.setText("Завершаю текущую операцию…");return;}
            if(selecting||sorting)reset();else{selecting=true;render();}
        });
        action=p.button(actions,"",()->{
            if(sorting){
                List<String> target=new ArrayList<>(order);
                perform(run->run.reorder(base,target));
            }else if(selecting)confirm(new LinkedHashSet<>(selected));
            else{sorting=true;render();}
        });
        window.setContentView(root);window.getWindow().setNavigationBarColor(BLACK);
        window.getWindow().setStatusBarColor(BLACK);
        if(android.os.Build.VERSION.SDK_INT>=30){
            window.getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,in)->{
                Insets s=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(s.left+p.dp(12),s.top+p.dp(6),s.right+p.dp(12),s.bottom+p.dp(8));return in;
            });
        }
        window.setOnDismissListener(d->{previews.close();if(p.editor==this)p.editor=null;p.gallery.schedule();});
    }
    void open(){
        p.task("Открываю набор…",()->{
            PackEdit run=new PackEdit(p.transfer(h,key));
            try{run.read();run.transfer.verify();}
            catch(Bot.Problem e){if(e.issue==Bot.Issue.MISSING)return ()->p.missing(key);throw e;}
            return ()->{
                base=run.current;p.editor=this;p.gallery.pause();
                window.show();window.getWindow().setLayout(-1,-1);reset();updateMain();
            };
        });
    }
    void updateMain(){
        if(p.history==h){p.verified=!h.data.has("missing");p.apply();}
    }
    void resumeVisible(){
        if(!returning||p.busy||p.closed||p.editor!=this||!grid.hasWindowFocus())return;
        returning=false;
        perform(run->{
            run.read();run.transfer.verify();
            return base.order.equals(run.current.order)?"Обновлено":"Состав изменился в Telegram. Проверьте список";
        },true);
    }
    void reset(){
        sorting=selecting=false;selected.clear();order.clear();order.addAll(base.order);render();
    }
    void render(){
        heading.setText(base.title);
        amount.setText(order.size()+" / 120");
        note.setText(sorting?"Удерживайте и перетаскивайте":selecting?
            "Выбрано "+selected.size():"Удерживайте для действий");
        mode.setText(sorting||selecting?"Отмена":"Выбрать");
        action.setText(sorting?"Сохранить":selecting?"Удалить · "+selected.size():"Порядок");
        boolean enabled=sorting?!order.equals(base.order):!selecting||!selected.isEmpty();
        action.setEnabled(enabled);action.setAlpha(enabled?1f:.5f);
        if(accent!=(sorting||selecting)){accent=!accent;style(action,accent?PINK:GRAY,p.dp(12));}
        numbers.sync(sorting?order:selected,id->id);
        if(!displayed.equals(order)){
            displayed.clear();displayed.addAll(order);
            p.report.refreshes++;adapter.notifyDataSetChanged();
        }else for(int i=0;i<grid.getChildCount();i++){
            FrameLayout box=(FrameLayout)grid.getChildAt(i);
            if(Dark.badge((TextView)box.getChildAt(1),numbers.get(box.getTag()),true))p.report.badges++;
        }
    }
    interface Command {String execute(PackEdit run)throws Exception;}
    void perform(Command command){perform(command,false);}
    void perform(Command command,boolean returningToGrid){
        if(p.busy||p.closed)return;
        note.setText("Обновляю…");mode.setText("Стоп");action.setEnabled(false);
        p.task("Обновляю набор…",()->{
            PackEdit run=null;
            String result;
            try{run=new PackEdit(p.transfer(h,key));result=command.execute(run);}
            catch(Exception e){result=Transfer.message(Transfer.reason(e));}
            String text=result;
            PackEdit.View snapshot=run==null?null:run.current;
            return ()->{
                updateMain();
                if(h.data.has("missing")){window.dismiss();p.missing(key);return;}
                if(snapshot!=null){
                    boolean keep=returningToGrid&&base.order.equals(snapshot.order);
                    base=snapshot;
                    if(keep)render();else reset();
                }else render();
                note.setText(text);
            };
        });
    }
    void refresh(){
        Runnable fetch=()->perform(run->{run.read();run.transfer.verify();return "Обновлено";});
        if(sorting&&!base.order.equals(order))p.ask("Отменить перестановку?","Будет загружен порядок из Telegram.",null,"Обновить",fetch);
        else fetch.run();
    }
    void menu(){
        Dark.menu(p.a).setTitle(base.title).setItems(new String[]{"Открыть в Telegram","Скопировать ссылку",
            "Изменить название","В Telegram старый состав?"},(d,i)->{
            if(i==0)p.link(key,false);
            if(i==1){p.link(key,true);note.setText("Ссылка скопирована");}
            if(i==2){if(sorting)note.setText("Сначала сохраните порядок или отмените изменения");else change(null);}
            if(i==3)new ServerView(p,key).refreshHelp();
        }).show();
    }
    void change(String uid){
        LinearLayout form=p.column();
        if(uid==null)p.label(form,"t.me/addstickers/"+key,13).setTextColor(MUTED);
        EditText value=p.input(form,uid==null?base.title:base.rows.get(uid).optString("emoji"),uid==null?"Название":"Эмодзи");
        p.ask(uid==null?"Название набора":"Заменить все эмодзи одним",null,form,"Сохранить",()->{
            String input=value.getText().toString().trim();
            perform(run->run.change(base,uid,input));
        });
    }
    void options(String uid){
        Dark.menu(p.a).setItems(new String[]{"Увеличить","Изменить эмодзи","Заменить из TikTok","Удалить из набора"},(d,i)->{
            if(i==0)enlarge(uid);
            if(i==1)change(uid);
            if(i==2)pick(uid);
            if(i==3)confirm(Collections.singleton(uid));
        }).show();
    }
    void pick(String uid){
        if(p.all.isEmpty()){note.setText("Сначала загрузите избранное TikTok");return;}
        GridView choices=new GridView(p.a);choices.setNumColumns(4);
        choices.setAdapter(new BaseAdapter(){
            public int getCount(){return p.all.size();}
            public Object getItem(int i){return p.all.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                ImageView v=(ImageView)old;
                if(v==null){v=new ImageView(p.a);v.setLayoutParams(new AbsListView.LayoutParams(-1,p.dp(76)));}
                Favourites f=p.all.get(i);
                v.setTag(f);v.setImageDrawable(null);
                Bitmap cached=p.gallery.library.thumbs.get(f.key);
                if(cached!=null)v.setImageBitmap(cached);
                else previews.local(v,f);
                return v;
            }
        });
        AlertDialog picker=Dark.menu(p.a).setTitle("Избранное TikTok").setView(choices).setNegativeButton("Отмена",null).create();
        choices.setOnItemClickListener((v,item,i,id)->{
            Favourites f=p.all.get(i);picker.dismiss();
            String emoji=base.rows.get(uid).optString("emoji",p.prefs.getString("emoji","🙂"));
            p.ask("Заменить стикер №"+(order.indexOf(uid)+1)+"?","Изменится набор Telegram. Позиция сохранится.",null,"Заменить",
                ()->perform(run->run.replace(base,uid,f.id,ClipPolicy.read(p.prefs),emoji)));
        });
        picker.show();
    }
    void enlarge(String uid){
        ImageView image=new ImageView(p.a);
        LinearLayout body=p.column();body.addView(image,-1,p.dp(280));
        p.label(body,base.rows.get(uid).optString("emoji"),21).setGravity(Gravity.CENTER);
        AlertDialog zoom=Dark.menu(p.a).setView(body).setPositiveButton("Готово",null).create();
        zoom.setOnDismissListener(d->previews.unbind(image));zoom.show();
        previews.bind(image,base.rows.get(uid),true);
    }
    static void ask(Panel p,String title,int n,Runnable yes){
        String word=n%10==1&&n%100!=11?"стикер":n%10>=2&&n%10<=4&&(n%100<12||n%100>14)?"стикера":"стикеров";
        p.ask("Удалить "+n+" "+word+" из набора „"+title+"“?",
            "Стикеры исчезнут из набора Telegram для всех. Избранное TikTok останется без изменений.",null,"Удалить",yes);
    }
    void confirm(Set<String> ids){
        try{base.check(ids);}catch(Exception e){note.setText(Transfer.reason(e));return;}
        ask(p,base.title,ids.size(),()->perform(run->run.delete(base,ids)));
    }
    final class Grid extends BaseAdapter {
        public int getCount(){return order.size();}
        public Object getItem(int i){return order.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            String uid=order.get(i);
            FrameLayout box=(FrameLayout)old;
            if(box==null){
                box=new FrameLayout(p.a);
                box.setLayoutParams(new AbsListView.LayoutParams(-1,Math.max(p.dp(64),parent.getWidth()/4)));
                ImageView image=new ImageView(p.a);int pad=p.dp(5);image.setPadding(pad,pad,pad,pad);
                box.addView(image,-1,-1);
                TextView badge=new TextView(p.a);badge.setTextColor(WHITE);
                badge.setBackground(shape(PINK,p.dp(14)));badge.setGravity(Gravity.CENTER);
                box.addView(badge,new FrameLayout.LayoutParams(p.dp(28),p.dp(28),Gravity.END|Gravity.TOP));
            }
            ImageView image=(ImageView)box.getChildAt(0);
            image.setContentDescription("Стикер "+(i+1)+" "+base.rows.get(uid).optString("emoji"));
            previews.bind(image,base.rows.get(uid),false);
            TextView badge=(TextView)box.getChildAt(1);
            box.setTag(uid);Dark.badge(badge,numbers.get(uid),false);p.report.binds++;
            return box;
        }
    }
}
