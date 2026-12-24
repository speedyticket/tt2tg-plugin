package dev.tt2tg;

import android.graphics.Bitmap;
import android.widget.ImageView;
import android.util.LruCache;
import java.util.concurrent.*;
import java.util.*;
import org.json.*;

final class Previews {
    final Panel p;
    final ExecutorService pool=Executors.newFixedThreadPool(2);
    final LruCache<String,Bitmap[]> cache=new LruCache<String,Bitmap[]>(12<<20){
        protected int sizeOf(String key,Bitmap[] frames){
            int bytes=0;
            for(Bitmap frame:frames)bytes+=frame.getAllocationByteCount();
            return bytes;
        }
    };
    Previews(Panel p){this.p=p;}
    final Map<String,List<Binding>> pending=new HashMap<>();
    void close(){pool.shutdownNow();cache.evictAll();pending.clear();}
    void local(ImageView v,Favourites item){
        v.post(()->{
            if(pool.isShutdown())return;
            pool.execute(()->{
                if(!v.isAttachedToWindow())return;
                try{
                    Bitmap b=p.gallery.library.tile(item,p.report);
                    p.ui(()->v.setImageBitmap(b));
                }catch(Exception ignored){}
            });
        });
    }
    // A recycled cell may change identity while a file is being fetched.
    final class Binding implements Runnable {
        final ImageView image;
        final String key;
        int index;
        volatile boolean recycled;
        Binding(ImageView image,String key){this.image=image;this.key=key;}
        boolean active(){return image.isAttachedToWindow()&&image.getTag()==this&&!pool.isShutdown();}
        public void run(){
            if(!active())return;
            Bitmap[] frames=cache.get(key);
            if(frames==null)return;
            if(index==0||image.hasWindowFocus())image.setImageBitmap(frames[index++%frames.length]);
            if(frames.length>1)image.postDelayed(this,125);
        }
    }

    void bind(ImageView image,JSONObject row,boolean full){
        String key=row.optString("file_unique_id")+(full?":full":":grid");
        Binding prior=(Binding)image.getTag();
        if(prior!=null){prior.recycled=true;image.removeCallbacks(prior);}
        Binding binding=new Binding(image,key);
        image.setTag(binding);
        Bitmap[] cached=cache.get(key);
        image.setImageBitmap(cached==null?null:cached[0]);
        image.setBackground(cached==null?Dark.shape(Dark.GRAY,p.dp(12)):null);
        image.post(()->{
            if(!binding.active())return;
            if(cache.get(key)!=null){image.setBackground(null);binding.run();return;}
            List<Binding> list=pending.get(key);
            if(list!=null){list.add(binding);return;}
            List<Binding> waiting=new CopyOnWriteArrayList<>();
            waiting.add(binding);pending.put(key,waiting);
            pool.execute(()->{
                Bitmap[] result=null;
                try{
                    for(Binding b:waiting)if(!b.recycled){
                        result=load(row,full);break;
                    }
                }catch(Exception|OutOfMemoryError e){
                    p.plugin.telegram.add("Превью · "+(e instanceof Bot.Problem?e.getMessage():Report.reason(e)));
                }
                Bitmap[] frames=result;
                p.ui(()->{
                    pending.remove(key);
                    if(pool.isShutdown())return;
                    if(frames!=null)cache.put(key,frames);
                    for(Binding b:waiting)if(b.active()){
                        if(frames==null){
                            b.image.setContentDescription("Превью недоступно");
                            b.image.setBackground(Dark.shape(0xff35232a,p.dp(12)));
                        }else{
                            b.image.setBackground(null);b.run();
                        }
                    }
                });
            });
        });
    }
    Bitmap[] load(JSONObject row,boolean full)throws Exception{
        Bot bot=p.bot();
        JSONObject thumb=row.optJSONObject("thumbnail");
        if(!row.optBoolean("is_animated")&&(full||thumb==null||row.optBoolean("is_video")&&p.gallery.autoplay)){
            try{
                byte[] raw=bot.stickerBytes(row.getString("file_id"),row.getString("file_unique_id"));
                return Media.frames(raw,full?256:144);
            }catch(Bot.Problem e){if(e.code==429||thumb==null)throw e;}
            catch(Exception e){if(thumb==null)throw e;}
        }
        if(thumb==null)throw new java.io.IOException();
        return new Bitmap[]{Media.tile(bot.downloadSticker(thumb.getString("file_id"),thumb.getString("file_unique_id"),true))};
    }
}
