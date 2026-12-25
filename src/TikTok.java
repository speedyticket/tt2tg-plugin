package dev.tt2tg;

import android.content.Context;
import com.ss.android.ugc.aweme.ttp.plugin.Plugin;
import java.util.*;

// Public, read-only snapshot access. Only the exact profiles packaged by build.ps1 are eligible.
final class TikTok {
    final String version,provider,accessor,repository,flow,state,account,fresco,pipeline,store,key,buffer,factory,encoded;

    TikTok(String version,String provider,String accessor,String repository,String flow,String state,
           String account,String fresco,String pipeline,String store,String key,String buffer,String factory,String encoded){
        this.version=version;this.provider="X."+provider;this.accessor=accessor;
        this.repository="X."+repository;this.flow="X."+flow;this.state="X."+state;
        this.account="X."+account;this.fresco="X."+fresco;this.pipeline="X."+pipeline;
        this.store="X."+store;this.key="X."+key;this.buffer="X."+buffer;
        this.factory="X."+factory;this.encoded=encoded;
    }
    static List<Favourites> read(Context context,Report report){
        try{
            String version=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;
            return read(context.getClassLoader(),version,report);
        }catch(Exception|LinkageError e){
            report.count("Версия приложения · "+Report.reason(e));
            return Collections.emptyList();
        }
    }
    static List<Favourites> read(ClassLoader loader,String version,Report report){
        try{report.api=Plugin.class.getField("API").getInt(null);}
        catch(Exception|LinkageError ignored){report.count("Версия API недоступна");}
        if(version!=null&&version.matches("[0-9]{1,4}([.][0-9]{1,4}){1,3}"))report.app=version;
        for(TikTok target:Release.TARGETS)if(target.version.equals(version)){
            report.profile=true;
            try{return target.snapshot(loader,report);}
            catch(Exception|LinkageError e){
                report.count("Ошибка адаптера · "+Report.reason(e));
                return Collections.emptyList();
            }
        }
        report.count("Нет профиля для установленной версии");
        return Collections.emptyList();
    }
    List<Favourites> snapshot(ClassLoader loader,Report report)throws Exception{
        report.stage="Аккаунт";
        report.scope=scope(loader,report);
        report.stage="Кэш изображений";
        try{report.cache=new StickerCache(loader,this);report.count("Кэш TikTok доступен");}
        catch(Exception|LinkageError unavailable){report.count("Кэш TikTok недоступен · "+Report.reason(unavailable));}
        report.stage="Источник избранного";
        Object repo=loader.loadClass(provider).getMethod(accessor).invoke(null);
        if(repo==null)throw new IllegalStateException();
        report.stage="getFavouriteStickersFlow";
        Object stream=loader.loadClass(repository).getMethod("getFavouriteStickersFlow").invoke(repo);
        report.stage="Состояние избранного";
        Object current=loader.loadClass(flow).getMethod("getValue").invoke(stream);
        Object value=loader.loadClass(state).getMethod("LIZ").invoke(current);
        if(!(value instanceof List))throw new IllegalStateException();
        report.stage="Модель стикеров";
        List<Favourites> rows=StickerModels.parse((List<?>)value,report);
        for(Favourites row:rows)row.key=Media.hash((report.scope+"|"+row.id+"|"+row.revision).getBytes("UTF-8"));
        report.stage="Доступно";report.available=true;
        return rows;
    }
    String scope(ClassLoader loader,Report report){
        try{
            Object service=loader.loadClass(account).getMethod("LJFF").invoke(null);
            Object id=loader.loadClass("com.ss.android.ugc.aweme.IAccountUserService")
                .getMethod("getCurUserId").invoke(service);
            if(id instanceof String&&((String)id).matches("[1-9][0-9]{0,23}")){
                report.scoped=true;
                return Media.hash(("tt2tg:"+id).getBytes("UTF-8"));
            }
        }catch(Exception|LinkageError ignored){}
        report.count("Кэш только в текущем окне");
        return UUID.randomUUID().toString();
    }
}
