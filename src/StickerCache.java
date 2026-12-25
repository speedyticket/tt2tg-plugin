package dev.tt2tg;

import android.net.Uri;
import java.lang.reflect.*;

// Optional encoded cache lookup by exact media URL. HTTPS remains independent.
final class StickerCache {
    private final Object pipeline,factory;
    private final Object[] stores;
    private final Method request,key,contains,read,size,copy,close;

    StickerCache(ClassLoader loader,TikTok target)throws Exception{
        Class<?> pipe=loader.loadClass(target.pipeline);
        Class<?> req=loader.loadClass("com.facebook.imagepipeline.request.ImageRequest");
        Class<?> cache=loader.loadClass(target.store);
        Class<?> id=loader.loadClass(target.key);
        Class<?> bytes=loader.loadClass(target.buffer);
        pipeline=loader.loadClass(target.fresco).getMethod("LIZ").invoke(null);
        factory=pipe.getField("LJIIJJI").get(pipeline);
        stores=new Object[]{pipe.getField("LJIIIIZZ").get(pipeline),pipe.getField("LJIIIZ").get(pipeline)};
        request=req.getMethod("LIZ",Uri.class);
        key=loader.loadClass(target.factory).getMethod(target.encoded,req,Object.class);
        contains=cache.getMethod("LJFF",id);
        read=cache.getMethod("LJIIIIZZ",id);
        size=bytes.getMethod("size");
        copy=bytes.getMethod("read",int.class,byte[].class,int.class,int.class);
        close=bytes.getMethod("close");
    }

    byte[] get(String address)throws Exception{
        Object req=request.invoke(null,Uri.parse(address));
        Object id=key.invoke(factory,req,null);
        if(id==null)return null;
        for(Object store:stores){
            if(store==null || !Boolean.TRUE.equals(contains.invoke(store,id)))continue;
            Object buffer=read.invoke(store,id);
            if(buffer==null)continue;
            try{
                int length=(Integer)size.invoke(buffer);
                if(length<=0 || length>(16<<20))continue;
                byte[] result=new byte[length];
                if((Integer)copy.invoke(buffer,0,result,0,length)==length)return result;
            }finally{close.invoke(buffer);}
        }
        return null;
    }
}
