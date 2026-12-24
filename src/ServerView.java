package dev.tt2tg;

import android.app.AlertDialog;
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
    void show(){new Editor(p,set,h).open();}
    private ImageView image(LinearLayout row,int height){
        ImageView v=new ImageView(p.a);
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(v,new LinearLayout.LayoutParams(0,p.dp(height),1));
        return v;
    }
    void refreshHelp(){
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
        catch(Exception e){p.plugin.telegram.add("Сверка · "+Transfer.reason(e));return null;}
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
