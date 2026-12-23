package dev.tt2tg;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

// Read server media directly. The favourites cache is not evidence of pack membership.
final class ServerView {
    private final Panel p;
    private final String set;
    private final History h;
    private static final int PAGE=9;

    ServerView(Panel p){
        this.p=p;set=p.name;h=p.history;
    }
    private JSONObject refresh(Bot bot)throws Exception{
        if(h==null||p.history!=h||!p.name.equals(set))throw new Bot.Problem(0,"Выберите набор заново");
        JSONObject result=bot.get(set);
        h.sync(set,result);
        p.save();
        return result;
    }
    private AlertDialog dialog(LinearLayout body,String title){
        ScrollView scroll=new ScrollView(p.a);scroll.addView(body);
        return Dark.menu(p.a).setTitle(title).setView(scroll).setNegativeButton("Закрыть",null).create();
    }
    void show(){
        p.task("Запрашиваю состав Telegram…",()->{
            Bot bot=p.bot();
            JSONArray rows=refresh(bot).getJSONArray("stickers");
            JSONObject previous=h.data.optJSONObject("pending");
            if(previous!=null){
                h.reconcile(bot);
                p.save();p.plugin.telegram.add("Сверка · "+h.verification);
            }
            int video=0;
            for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).optBoolean("is_video"))video++;
            p.plugin.telegram.add("Состав с сервера · "+rows.length()+" · видео "+video);
            return ()->{
                if(previous!=null&&!h.data.has("pending"))p.selected.removeIf(f->f.id.equals(previous.optString("id")));
                p.verified=true;p.apply();page(bot,rows,Math.max(0,(rows.length()-1)/PAGE*PAGE));
            };
        });
    }
    private ImageView image(LinearLayout row,int height){
        ImageView v=new ImageView(p.a);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(v,new LinearLayout.LayoutParams(0,p.dp(height),1));
        return v;
    }
    private Bitmap preview(Bot bot,JSONObject item)throws Exception{
        JSONObject thumb=item.optJSONObject("thumbnail");
        if(thumb!=null){
            try{return Media.tile(bot.downloadSticker(thumb.getString("file_id"),thumb.getString("file_unique_id"),true));}
            catch(Bot.Problem e){if(e.code==429||e.code==403||e.code==401)throw e;}
            catch(Exception ignored){/* Decode the full sticker when the preview cannot be read. */}
        }
        return Media.tile(bot.stickerBytes(item.getString("file_id"),item.getString("file_unique_id")));
    }
    private void page(Bot bot,JSONArray rows,int start){
        LinearLayout body=p.column();
        AlertDialog d=dialog(body,"Состав с сервера · "+rows.length());
        AtomicBoolean open=new AtomicBoolean(true);
        d.setOnDismissListener(x->open.set(false));
        p.label(body,p.details(h.data,set),14);
        if(!h.verification.isEmpty())p.label(body,h.verification,13);
        p.label(body,"Кадры из Telegram Bot API. Нажмите для увеличения.",13).setTextColor(Dark.MUTED);
        List<Runnable> jobs=new ArrayList<>();
        int end=Math.min(start+PAGE,rows.length());
        for(int i=start;i<end;i+=3){
            LinearLayout pictures=p.row(body),labels=p.row(body);
            for(int j=i;j<i+3;j++){
                ImageView v=image(pictures,84);
                TextView text=p.label(labels,"",12);text.setGravity(Gravity.CENTER);
                if(j>=end)continue;
                int index=j;
                JSONObject item=rows.optJSONObject(index);
                String caption="№"+(index+1)+(item.optBoolean("is_video")?" · видео":"");
                text.setText(caption+" …");
                jobs.add(()->{
                    if(!open.get()||p.closed)return;
                    try{
                        Bitmap tile=preview(bot,item);
                        p.ui(()->{
                            if(!open.get())return;
                            v.setImageBitmap(tile);text.setText(caption);
                            v.setOnClickListener(x->{
                                LinearLayout large=p.column();
                                ImageView full=image(p.row(large),260);full.setImageBitmap(tile);
                                dialog(large,caption).show();
                            });
                        });
                    }catch(Exception e){
                        p.plugin.telegram.add("Превью набора · №"+(index+1)+" · "+PackExport.reason(e));
                        p.ui(()->{if(open.get())text.setText(caption+" · ошибка");});
                    }
                });
            }
        }
        LinearLayout nav=p.row(body);
        if(start>0)p.button(nav,"Назад",()->{d.dismiss();page(bot,rows,start-PAGE);});
        if(end<rows.length())p.button(nav,"Далее",()->{d.dismiss();page(bot,rows,end);});
        p.button(body,"Открыть в Telegram",()->p.link(set,false));
        p.button(body,"Скопировать ссылку",()->p.link(set,true));
        if(h.needsReview())p.button(body,"Сверить вручную",()->{d.dismiss();review();});
        p.button(body,"Обновить с сервера",()->{d.dismiss();show();});
        p.button(body,"В Telegram старый состав?",this::refreshHelp);
        d.show();
        p.worker.execute(()->{for(Runnable job:jobs)if(open.get()&&!p.closed)job.run();else break;});
    }
    private void refreshHelp(){
        p.ask("Как обновить набор в Telegram",
            "Если нужные стикеры уже видны здесь, повторно отправлять их не нужно.\n\n"+
            "1. Скопируйте ссылку. Проверьте этот адрес в другом клиенте Telegram.\n\n"+
            "2. Если в Telegram для Android осталась старая копия, откройте настройки стикеров. В меню набора выберите «В архив» или «Скрыть». Если такого пункта нет, пропустите шаг.\n\n"+
            "3. Дождитесь, пока исчезнет кнопка «Отменить». В TT2TG нажмите «Открыть в Telegram» и снова добавьте набор.\n\n"+
            "Не выбирайте «Удалить для всех».",
            null,"Скопировать ссылку",()->p.link(set,true));
    }
    void review(){
        List<JSONObject> ops=h.reviews();
        JSONObject pending=h.data.optJSONObject("pending");
        if(pending!=null)ops.add(0,pending);
        if(ops.isEmpty()){p.status.setText("Нет незавершённых операций");return;}
        compare(ops,0);
    }
    private void compare(List<JSONObject> ops,int index){
        JSONObject op=ops.get(index);
        String id=op.optString("id");
        Bitmap thumb=null;
        for(Favourites f:p.all)if(f.id.equals(id)){thumb=p.gallery.library.thumbs.get(f.key);break;}
        Bitmap backup=thumb;
        p.task("Сверяю с Telegram…",()->{
            Bot bot=p.bot();
            JSONArray rows=refresh(bot).getJSONArray("stickers");
            String unique=h.candidate(op);
            int position=0;
            for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).getString("file_unique_id").equals(unique))position=i+1;
            Bitmap remote=unique==null?null:tile(bot,h.reference(unique),unique);
            Bitmap upload=tile(bot,op.optString("file"),op.optString("unique"));
            Bitmap source=upload==null?backup:upload;
            int number=position;
            return ()->{
                LinearLayout b=p.column();
                AlertDialog d=dialog(b,"Сверка · "+(index+1)+" из "+ops.size());
                // This comparison can include unpublished TikTok favourites.
                d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                p.label(b,set,14);
                LinearLayout labels=p.row(b),images=p.row(b);
                p.label(labels,upload==null?"TikTok":"Отправлено",13);
                p.label(labels,number>0?"В наборе №"+number:"Нет совпадения",13);
                image(images,120).setImageBitmap(source);
                image(images,120).setImageBitmap(remote);
                p.label(b,"Показаны отдельные кадры. Если есть сомнения, откройте набор. Новых отправок при сверке нет.",13);
                p.button(b,"Открыть в Telegram",()->p.link(set,false));
                if(source!=null&&remote!=null)
                    p.button(b,"Это один и тот же стикер",()->{d.dismiss();resolve(op,unique,true);}).setTextColor(Dark.PINK);
                else p.label(b,"Не удалось получить обе картинки. Повторите сверку позже.",13);
                p.button(b,"Пропустить без подтверждения",()->{
                    d.dismiss();
                    p.ask("Снять блокировку?","Плагин исключит стикер из автовыбора. Его можно выбрать заново в разделе «Все».",
                        null,"Пропустить",()->resolve(op,unique,false));
                });
                LinearLayout nav=p.row(b);
                if(index>0)p.button(nav,"Назад",()->{d.dismiss();compare(ops,index-1);});
                if(index+1<ops.size())p.button(nav,"Далее",()->{d.dismiss();compare(ops,index+1);});
                d.show();
            };
        });
    }
    private Bitmap tile(Bot bot,String file,String unique){
        if(file.isEmpty())return null;
        try{return Media.tile(bot.stickerBytes(file,unique));}
        catch(Exception e){p.plugin.telegram.add("Сверка · "+PackExport.reason(e));return null;}
    }
    private void resolve(JSONObject op,String unique,boolean matched){
        p.task("Сохраняю сверку…",()->{
            if(matched)refresh(p.bot());
            String id=op.getString("id");
            String original=p.sets.toString();
            h.resolve(op,unique,matched);
            try{p.save();}
            catch(Exception e){p.sets=new JSONObject(original);p.history=new History(p.sets.getJSONObject(set));p.verified=false;throw e;}
            return ()->{
                p.selected.removeIf(f->f.id.equals(id));p.apply();
                p.status.setText(matched?"Подтверждено вручную":"Пропущено без отправки");
                if(h.needsReview())p.packMenu();
            };
        });
    }
}
