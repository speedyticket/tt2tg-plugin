package dev.tt2tg;

import com.ss.android.ugc.aweme.ttp.plugin.*;
import java.util.*;

final class CompatibilityCheck {
    static final class Host extends PluginContext {
        Tapped action;
        int reads;
        public void addSettingsRow(String name,String detail,Tapped tap){
            assert name.equals("TT2TG")&&detail.contains(Release.VERSION);action=tap;
        }
        public android.app.Activity screen(){reads++;return null;}
        public android.content.SharedPreferences prefs(){throw new AssertionError("Unexpected write during startup");}
    }
    public static final class Model {
        public static Model LLLLZI(){return new Model();}
        public static Model j(){return new Model();}
        public static Model LJFF(){return new Model();}
        public String getCurUserId(){return "9753197531";}
        public Model getFavouriteStickersFlow(){return this;}
        public Model getValue(){return this;}
        public List<?> LIZ(){return Collections.singletonList(new NetworkCheck.RegionalItem(49));}
    }
    static class Loader extends ClassLoader {
        final TikTok target;
        String broken;
        Loader(TikTok target){this.target=target;}
        public Class<?> loadClass(String name)throws ClassNotFoundException{
            if(name.equals(broken))throw new NoClassDefFoundError("sensitive-data");
            if(Arrays.asList(target.provider,target.repository,target.flow,target.state,target.account,
                "com.ss.android.ugc.aweme.IAccountUserService").contains(name))return Model.class;
            throw new ClassNotFoundException(name);
        }
    }
    static void preferences()throws Exception{
        String name="set_by_examplebot",scope="sets.12.34";
        Map<String,Object> disk=new HashMap<>();
        disk.put("owner",34L);disk.put("bot",12L);disk.put("sealed","placeholder");
        disk.put("emoji","🙂");disk.put("autoplay",true);disk.put("longClipMode",2);
        disk.put(scope+".last",name);
        disk.put(scope,Bot.args(name,Bot.args("verifiedId:one","remote",
            "queue",new org.json.JSONArray().put(Bot.args("state","prepared","id","two")),
            "review:three",Bot.args("id","three"))).toString());
        android.content.SharedPreferences prefs=(android.content.SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
            CompatibilityCheck.class.getClassLoader(),new Class[]{android.content.SharedPreferences.class},
            (obj,method,args)->{
                if(!method.getName().startsWith("get")||args.length!=2)throw new AssertionError(method.getName());
                return disk.getOrDefault(args[0],args[1]);
            });
        PackState loaded=new PackState(prefs);
        assert loaded.scope.equals(scope)&&name.equals(loaded.active)&&loaded.owner==34;
        History h=new History(loaded.packs.getJSONObject(loaded.active));
        assert h.known("one")&&h.needsReview()&&Transfer.unfinished(h.data);
        assert ClipPolicy.read(prefs)==2&&prefs.getBoolean("autoplay",false);
        assert loaded.serialized.equals(disk.get(scope))&&prefs.getString("sealed","").equals("placeholder");
        disk.put(scope,"broken");
        assert new PackState(prefs).serialized==null&&disk.get(scope).equals("broken");
        System.out.println("OK: read-only bot/owner namespace, active set, history, reviews, queue and settings");
    }
    static void run()throws Exception{
        preferences();
        Host host=new Host();
        Plugin plugin=Main.class.getConstructor().newInstance();
        plugin.attach(host);plugin.onStart(null);
        assert host.action!=null&&host.reads==0;
        host.action.tapped();assert host.reads==1;
        plugin.onStop();host.action.tapped();assert host.reads==1;
        String key=null;
        for(TikTok target:Release.TARGETS){
            Loader loader=new Loader(target);
            Report r=new Report();
            List<Favourites> rows=TikTok.read(loader,target.version,r);
            assert r.available&&r.profile&&r.api==3&&r.scoped&&r.cache==null;
            assert rows.size()==1&&rows.get(0).id.equals("49");
            Favourites row=rows.get(0);
            assert row.urls.get(0).contains("/original/")&&row.previews.get(0).contains("/thumb/");
            if(key!=null)assert key.equals(row.key);
            key=row.key;
            assert r.summary(1).contains(target.version)&&!r.summary(1).contains("9753197531");
            loader.broken=target.account;
            Report fallback=new Report();
            assert !TikTok.read(loader,target.version,fallback).get(0).key.equals(key)&&!fallback.scoped;
            for(String part:Arrays.asList(target.provider,target.repository,target.flow,target.state)){
                loader.broken=part;
                Report missing=new Report();
                assert TikTok.read(loader,target.version,missing).isEmpty()&&!missing.available;
                assert !missing.summary(0).contains("sensitive-data");
            }
        }
        Report unknown=new Report();
        assert TikTok.read(null,"99.9.9",unknown).isEmpty()&&!unknown.profile;
        assert unknown.summary(0).contains("99.9.9");
        System.out.println("OK: simulated host registration, "+Release.TARGETS.length+" adapters, cache isolation, missing symbols");
    }
}
