package dev.tt2tg;

import android.graphics.drawable.*;
import java.util.concurrent.*;
import static dev.tt2tg.Dark.*;
import android.graphics.Bitmap;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

// Read server media directly. The favourites cache is not evidence of pack membership.
final class ServerView {
    private final Panel p;
    private final String set;
    private final History h;


    ServerView(Panel p){
        this(p,p.name);
    }
    ServerView(Panel p,String key){
        this.p=p;set=key;h=key.equals(p.name)?p.history:new History(p.sets.optJSONObject(key));
    }
    private JSONObject refresh(Bot bot)throws Exception{
        if(h==null||p.sets.optJSONObject(set)!=h.data)throw new Bot.Problem(0,"Выберите набор заново");
        JSONObject result=bot.get(set);
        h.sync(set,result);
        p.save();
        return result;
    }
    void show(){new Editor(p,set,h).open();}
    void refreshHelp(){
        p.ask("Как обновить набор в Telegram",
            "Если нужные стикеры уже видны здесь, повторно отправлять их не нужно.\n\n"+
            "1. Скопируйте ссылку. Проверьте этот адрес в другом клиенте Telegram.\n\n"+
            "2. Если в Telegram для Android осталась старая копия, откройте настройки стикеров. В меню набора выберите «В архив» или «Скрыть». Если такого пункта нет, пропустите шаг.\n\n"+
            "3. Дождитесь, пока исчезнет кнопка «Отменить». В TT2TG нажмите «Открыть в Telegram» и снова добавьте набор.\n\n"+
            "Не выбирайте «Удалить для всех».",
            null,"Скопировать ссылку",()->p.link(set,true));
    }
    final ExecutorService pool=Executors.newFixedThreadPool(2);
    final List<Future<?>> tasks=new ArrayList<>();
    final List<JSONObject> ops=new ArrayList<>();
    Sheet s;
    volatile Side left,right;
    String candidate;
    volatile History snapshot;
    View confirm;
    void review(){
        ops.addAll(h.reviews());
        JSONObject pending=h.data.optJSONObject("pending");
        if(pending!=null)ops.add(0,pending);
        if(ops.isEmpty()){p.status.setText("Нет незавершённых операций");return;}
        s=new Sheet(p);
        s.cleanup=()->{clear();pool.shutdownNow();};
        s.focus=focused->{if(left!=null){left.play(focused);right.play(focused);}};
        compare(0);s.open();
    }
    void clear(){
        for(Future<?> task:tasks)task.cancel(true);
        tasks.clear();
        if(left!=null){left.play(false);right.play(false);}
    }
    void compare(int i){
        clear();candidate=null;
        JSONObject op=ops.get(i);
        s.pages.clear();
        s.page("Сверка",(i+1)+" из "+ops.size());
        LinearLayout row=p.row(s.body);
        left=new Side(row,"Исходник");right=new Side(row,"В наборе");
        s.info("Нажмите на изображение, чтобы увеличить. Кадры и миниатюры сами по себе не подтверждают совпадение.");
        s.item(CHECK,"Это один и тот же стикер",()->{
            String uid=candidate;
            if(uid!=null&&left.full&&right.full)s.exit(()->resolve(op,uid,true));
        });
        confirm=s.body.getChildAt(s.body.getChildCount()-1);
        confirm.setVisibility(View.GONE);
        s.item(REFRESH,"Повторить загрузку",()->{snapshot=null;compare(i);});
        s.item(PLANE,"Открыть в Telegram",()->p.link(set,false));
        s.item(REMOVE,"Пропустить без подтверждения",()->{
            s.page("Пропустить стикер?",null);
            s.info("Он останется вне автовыбора. Его можно выбрать заново в разделе «Все».");
            s.item(CHECK,"Пропустить",()->s.exit(()->resolve(op,null,false)));
            s.item(BACK,"Отмена",s::back);
        });
        LinearLayout nav=p.row(s.body);
        if(i>0)p.button(nav,"Назад",()->compare(i-1));
        if(i+1<ops.size())p.button(nav,"Далее",()->compare(i+1));
        Side source=left,remote=right;
        Favourites original=null;
        for(Favourites f:p.all)if(f.id.equals(op.optString("id"))){original=f;break;}
        Favourites item=original;
        Report report=p.report;
        History cached=snapshot;
        tasks.add(pool.submit(()->{
            try{source(op,item,source,report);}
            catch(Exception|OutOfMemoryError e){source.fail("Исходник недоступен",e);}
        }));
        tasks.add(pool.submit(()->{
            try{
                if(!remote.active())return;
                History server=cached;
                if(server==null){
                    server=new History(new JSONObject());
                    server.sync(set,p.bot().get(set));
                    if(remote.active())snapshot=server;
                }
                String uid=server.candidate(op);
                if(uid==null){remote.fail("Нет однозначного кандидата",null);return;}
                int n=server.order().indexOf(uid)+1;
                if(!remote.active())return;
                byte[] bytes=p.bot().reviewBytes(server.reference(uid),uid,10000);
                remote.display(bytes,"В наборе №"+n,uid);
            }catch(Exception|OutOfMemoryError e){remote.fail("Не удалось загрузить из Telegram",e);}
        }));
    }
    void source(JSONObject op,Favourites f,Side side,Report report)throws Exception{
        if(!side.active())return;
        Library lib=p.gallery.library;
        String scope=report.scope,hash=op.optString("hash");
        if(op.has("sourceScope")&&!ReviewSource.allowed(op,scope)){
            side.fail("Откройте исходный аккаунт TikTok",null);return;
        }
        if(!op.optString("file").isEmpty()&&!op.optString("unique").isEmpty()){
            try{
                side.display(p.bot().reviewBytes(op.getString("file"),op.getString("unique"),5000),"Отправлено",null);
                return;
            }catch(Exception e){report.count("Сверка · отправленный файл недоступен");}
        }
        if(!side.active())return;
        byte[] sent=ReviewSource.saved(op,scope,lib.files);
        if(sent!=null)try{side.display(sent,"Экспорт",null);return;}
        catch(Exception e){report.count("Сверка · копия не читается");}
        if(!ReviewSource.allowed(op,scope)){side.fail("Обновите избранное TikTok",null);return;}
        String key=ReviewSource.key(op,scope);
        Set<String> keys=new LinkedHashSet<>();
        if(!key.isEmpty())keys.add(key);
        if(f!=null)keys.add(f.key);
        boolean stale=false;
        for(String k:keys){
            if(!side.active())return;
            byte[] raw=lib.files.read(k+".raw");
            if(raw==null)continue;
            if(ReviewSource.matches(raw,hash)){
                try{side.display(raw,"TikTok · кэш",null);return;}
                catch(Exception e){report.count("Сверка · оригинал не читается");}
            }
            if(f!=null&&k.equals(f.key))stale=true;
        }
        // Only the exact account/revision saved at export can supply an illustrative thumbnail.
        if(!key.isEmpty()){
            Bitmap tile=lib.thumbs.get(key);
            if(tile==null){
                byte[] bytes=lib.files.read(key+".tile");
                if(bytes!=null)try{tile=Media.bitmap(bytes,128);}catch(Exception ignored){}
            }
            if(tile!=null)side.show(new BitmapDrawable(p.a.getResources(),tile),"Миниатюра",null,false);
        }
        if(!side.active())return;
        if(f==null){side.fail("Исходника нет в избранном",null);return;}
        byte[] raw=stale?Media.download(f,report):lib.original(f,report);
        if(!ReviewSource.matches(raw,hash)){side.fail("Исходный файл изменился",null);return;}
        side.display(raw,"TikTok",null);
    }
    final class Side {
        final LinearLayout box;
        final TextView label;
        final ImageView image;
        final ProgressBar loading;
        boolean full,zoom;
        Side(LinearLayout row,String title){
            box=p.column();box.setPadding(p.dp(3),0,p.dp(3),0);p.add(row,box);
            label=p.label(box,title,14);label.setTextColor(MUTED);
            FrameLayout area=new FrameLayout(p.a);box.addView(area,-1,-2);
            image=new ImageView(p.a);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription(title);area.addView(image,-1,p.dp(150));
            loading=new ProgressBar(p.a);loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(PINK));
            area.addView(loading,new FrameLayout.LayoutParams(p.dp(30),p.dp(30),Gravity.CENTER));
            s.tap(image,()->{
                if(image.getDrawable()==null)return;
                zoom=!zoom;
                (this==left?right:left).box.setVisibility(zoom?View.GONE:View.VISIBLE);
                image.getLayoutParams().height=zoom?Math.min(row.getWidth(),p.dp(420)):p.dp(150);
                image.requestLayout();
            });
        }
        boolean active(){return !Thread.currentThread().isInterrupted()&&!p.closed&&!pool.isShutdown()&&(left==this||right==this);}
        void play(boolean on){
            Drawable d=image.getDrawable();
            if(d instanceof Animatable){
                if(on)((Animatable)d).start();else ((Animatable)d).stop();
            }
        }
        void fail(String message,Throwable e){
            if(!active())return;
            if(e!=null)p.plugin.telegram.add("Сверка · "+Report.reason(e));
            p.ui(()->{
                if(!active())return;
                loading.setVisibility(View.GONE);
                label.setText(image.getDrawable()==null?message:"Миниатюра · "+message);
            });
        }
        void display(byte[] bytes,String title,String uid)throws Exception{
            if(!active())return;
            Drawable d;
            if("webm".equals(Media.type(bytes))){
                AnimationDrawable film=new AnimationDrawable();
                for(Bitmap b:Media.frames(bytes,256))film.addFrame(new BitmapDrawable(p.a.getResources(),b),125);
                film.setOneShot(false);d=film;
            }else{
                d=Gallery.decode(bytes,512);
                if(d instanceof AnimatedImageDrawable)((AnimatedImageDrawable)d).setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
            }
            show(d,title,uid,true);
        }
        void show(Drawable d,String title,String uid,boolean original){
            p.ui(()->{
                if(!active())return;
                play(false);image.setImageDrawable(d);label.setText(title);full=original;
                if(original)loading.setVisibility(View.GONE);
                if(uid!=null)candidate=uid;
                if(left.full&&right.full&&candidate!=null)confirm.setVisibility(View.VISIBLE);
                play(image.isAttachedToWindow()&&image.hasWindowFocus());
            });
        }
    }
    private void resolve(JSONObject op,String unique,boolean matched){
        p.task("Сохраняю сверку…",()->{
            if(matched)refresh(p.bot());
            String id=op.getString("id");
            String original=p.sets.toString();
            h.resolve(op,unique,matched);
            try{p.save();}
            catch(Exception e){p.sets=new JSONObject(original);p.history=p.name.isEmpty()?null:new History(p.sets.getJSONObject(p.name));p.verified=false;throw e;}
            return ()->{
                if(p.history==h){p.selected.removeIf(f->f.id.equals(id));p.apply();}
                p.status.setText(matched?"Подтверждено вручную":"Пропущено без отправки");
                if(h.needsReview())new ServerView(p,set).review();
            };
        });
    }
}
