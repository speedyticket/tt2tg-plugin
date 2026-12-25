package dev.tt2tg;

import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.util.LruCache;
import java.io.*;
import java.util.*;

final class Library implements ComponentCallbacks2 {
    private final Context app;
    final LocalFiles files;
    final LruCache<String,Bitmap> thumbs=new LruCache<String,Bitmap>(12<<20){
        protected int sizeOf(String key,Bitmap image){return image.getAllocationByteCount();}
    };
    final LruCache<String,String> kinds=new LruCache<>(3000);

    Library(Context context){
        app=context.getApplicationContext();
        files=new LocalFiles(new File(app.getCacheDir(),"speedyticket.tt2tg"),96L<<20);
        app.registerComponentCallbacks(this);
    }
    public void onLowMemory(){thumbs.evictAll();}
    public void onTrimMemory(int level){if(level>=10 && level!=TRIM_MEMORY_UI_HIDDEN)onLowMemory();}
    public void onConfigurationChanged(Configuration ignored){}
    void release(){app.unregisterComponentCallbacks(this);onLowMemory();}
    void clear(){files.clear();thumbs.evictAll();kinds.evictAll();}

    // Resolve only the current account id. Never save or report its raw value.
    static String account(ClassLoader loader,Report report){
        try{
            Object service=loader.loadClass("X.036Y").getMethod("LJFF").invoke(null);
            Object id=loader.loadClass("com.ss.android.ugc.aweme.IAccountUserService")
                .getMethod("getCurUserId").invoke(service);
            if(id instanceof String && ((String)id).matches("[1-9][0-9]{0,23}"))
                return Media.hash(("tt2tg:"+id).getBytes("UTF-8"));
        }catch(Exception|LinkageError ignored){}
        report.count("Кэш только в текущем окне");
        return "";
    }
    byte[] original(Favourites f,Report r)throws Exception{
        byte[] raw=files.original(f.key+".raw",r,()->Media.download(f,r));
        kinds.put(f.key,Media.moving(raw)?"Анимация":"Статика");
        return raw;
    }
    Bitmap memory(Favourites f,Report r){
        Bitmap b=thumbs.get(f.key);
        if(b!=null && r.memoryKeys.add(f.key))r.ram.incrementAndGet();
        return b;
    }
    Bitmap tile(Favourites f,Report r)throws Exception{
        Bitmap b=memory(f,r);
        if(b!=null)return b;
        r.decoded(f.key);
        String key=f.key+".tile";
        byte[] tile=files.read(key);
        if(tile!=null){
            try{
                b=Media.bitmap(tile,128);
                r.disk.incrementAndGet();thumbs.put(f.key,b);return b;
            }catch(IOException e){files.remove(key);}
        }
        byte[] existing=files.read(f.key+".raw");
        if(existing!=null){
            try{b=Media.tile(existing);r.disk.incrementAndGet();
                kinds.put(f.key,Media.moving(existing)?"Анимация":"Статика");}
            catch(Exception e){files.remove(f.key+".raw");}
        }
        if(b==null && !f.previews.isEmpty()&&!f.previews.equals(f.urls)){
            try{b=Media.load(f.previews,r,"Превью",Media::tile);}
            catch(IOException e){
                if(f.urls.isEmpty() || Report.reason(e).contains("429"))throw e;
                r.count("Переход с превью на оригинал");
            }
        }
        if(b==null)b=Media.tile(original(f,r));
        thumbs.put(f.key,b);
        try{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            if(b.compress(Bitmap.CompressFormat.WEBP,86,out))files.write(key,out.toByteArray());
        }catch(IOException e){r.count("Кэш · ошибка записи превью");}
        return b;
    }
}
