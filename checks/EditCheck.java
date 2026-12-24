package dev.tt2tg;

import java.util.*;
import org.json.*;

final class EditCheck {
    static final String NAME="one_by_bot";
    static final class Fake extends Bot implements Transfer.Hooks {
        final List<String> order=new ArrayList<>(Arrays.asList("a","b","c","d"));
        String title="Test",emoji="🙂",cover="a",disk="{}",version="1";
        boolean lost,missing,failRead,rate,external;
        int writes,failAt,progress;
        History h;
        PackEdit edit;
        Fake()throws Exception{super("");restart();}
        void restart()throws Exception{
            h=new History(new JSONObject(disk));edit=new PackEdit(new Transfer(this,h,42,NAME,this));
        }
        public void save(){disk=h.data.toString();}
        public void pause(int ms){assert ms>0;}
        public void progress(String phase,int i,int total){progress=i;}
        public byte[] original(String id){return BatchCheck.raw(id);}
        public byte[] convert(String id,byte[] media,int mode){return media;}
        @Override Object request(String method,JSONObject fields,byte[] bytes)throws Problem{
            if(method.equals("getStickerSet")){
                assert NAME.equals(fields.getString("name"));
                if(missing)throw new Problem(400,"Missing",Issue.MISSING);
                if(failRead&&writes>0)throw new Problem(0,"Timeout");
                JSONArray rows=new JSONArray();
                for(String id:order)rows.put(Bot.args("file_id",version+id,"file_unique_id",id,
                    "set_name",NAME,"emoji",emoji,"is_video",id.equals("b"),"is_animated",id.equals("c")));
                return BatchCheck.pack(NAME,rows).put("title",title).put("thumbnail",BatchCheck.sticker(cover));
            }
            if(method.equals("uploadStickerFile"))return BatchCheck.sticker("fresh");
            String file=fields.optString("old_sticker",fields.optString("sticker"));
            if(!method.equals("setStickerSetTitle"))assert file.startsWith(version)&&order.contains(file.substring(1));
            String id=file.isEmpty()?"":file.substring(1);
            if(++writes==failAt)throw new Problem(400,"Denied");
            if(rate){blockedUntil=System.currentTimeMillis()+30000;throw new Problem(429,"Limit");}
            switch(method){
                case "deleteStickerFromSet":assert order.size()>1;order.remove(id);break;
                case "setStickerPositionInSet":order.remove(id);order.add(fields.getInt("position"),id);break;
                case "setStickerSetTitle":title=fields.getString("title");break;
                case "setStickerEmojiList":emoji=fields.getJSONArray("emoji_list").getString(0);break;
                case "replaceStickerInSet":
                    assert fields.getJSONObject("sticker").getString("sticker").equals("ffresh");
                    order.set(order.indexOf(id),"fresh");break;
                default:throw new AssertionError(method);
            }
            if(external&&writes==1)order.add("outside");
            if(lost)throw new Problem(0,"Timeout");
            return true;
        }
    }

    static void permutations(List<String> target,int index)throws Exception{
        if(index<target.size()){
            for(int j=index;j<target.size();j++){
                Collections.swap(target,index,j);permutations(target,index+1);Collections.swap(target,index,j);
            }
            return;
        }
        List<String> work=new ArrayList<>(Arrays.asList("a","b","c","d","e","f"));
        List<PackEdit.Move> plan=PackEdit.moves(work,target);
        int longest=0;
        for(int mask=1;mask<64;mask++){
            int last=-1,n=0;
            for(int k=0;k<6;k++)if((mask&(1<<k))!=0){
                int pos=work.indexOf(target.get(k));
                if(pos<=last){n=0;break;}
                n++;last=pos;
            }
            longest=Math.max(longest,n);
        }
        assert plan.size()==6-longest;
        for(PackEdit.Move move:plan){work.remove(move.id);work.add(move.pos,move.id);}
        assert work.equals(target);
    }

    static void run()throws Exception{
        Fake f=new Fake();f.edit.read();f.h.record("tt","hash","a");f.save();
        Fake other=new Fake();other.edit.read();other.h.record("tt","hash","a");
        f.order.remove("a");f.order.add("foreign");f.title="Owner";f.cover="d";f.emoji="✨";
        f.restart();PackEdit.View v=f.edit.read();
        assert f.h.removed("tt")&&!f.h.automatic("tt")&&v.order.equals(f.order)&&v.rows.containsKey("foreign");
        assert !other.h.removed("tt")&&v.title.equals("Owner")&&v.rows.get("b").getString("emoji").equals("✨");
        assert f.h.data.getJSONObject("cover").getString("file_unique_id").equals("d");
        f.order.add("a");v=f.edit.read();assert !f.h.removed("tt")&&f.writes==0;
        f.version="2";
        f.edit.delete(v,new LinkedHashSet<>(Arrays.asList("b","foreign","c","a")));
        assert f.progress==4&&f.order.equals(Collections.singletonList("d"))&&f.h.removed("tt")&&!other.h.removed("tt");
        try{f.edit.delete(f.edit.current,Set.of("d"));throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.writes==4;
        f.missing=true;
        try{f.edit.read();throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.h.count==0&&f.h.known("tt")&&f.h.data.has("missing");
        f=new Fake();f.failAt=2;
        String status=f.edit.delete(f.edit.read(),new LinkedHashSet<>(Arrays.asList("a","b","c")));
        assert status.contains("1 из 3")&&f.order.equals(Arrays.asList("b","c","d"))&&f.writes==2;
        f=new Fake();f.lost=true;
        assert f.edit.delete(f.edit.read(),Set.of("b")).equals("Удалено 1 из 1")&&f.writes==1;
        f=new Fake();f.lost=true;f.failRead=true;
        try{f.edit.delete(f.edit.read(),Set.of("a"));throw new AssertionError();}catch(Bot.Problem expected){}
        f.restart();assert f.h.data.has("editing");
        f.failRead=false;f.edit.read();assert f.writes==1&&!f.h.present("a")&&!f.h.data.has("editing");
        f=new Fake();f.rate=true;v=f.edit.read();
        try{f.edit.delete(v,Set.of("a","b"));throw new AssertionError();}catch(Bot.Problem e){assert e.code==429;}
        f.restart();f.blockedUntil=0;
        try{f.edit.read();throw new AssertionError();}catch(Bot.Problem e){assert e.code==429;}
        assert f.writes==1&&f.order.size()==4;
        f=new Fake();f.external=true;
        try{f.edit.delete(f.edit.read(),new LinkedHashSet<>(List.of("a","b","c")));throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert f.writes==2&&f.order.equals(List.of("c","d","outside"));
        f=new Fake();f.external=true;
        for(int i=0;i<20;i++)f.order.add("extra"+i);
        v=f.edit.read();
        List<String> reversed=new ArrayList<>(v.order);Collections.reverse(reversed);
        try{f.edit.reorder(v,reversed);throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.writes==Transfer.GROUP&&f.edit.current.order.contains("outside");
        f=new Fake();v=f.edit.read();
        try{f.edit.delete(v,new HashSet<>(v.order));throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.writes==0;
        f.lost=true;
        f.edit.delete(v,new LinkedHashSet<>(List.of("d","a","b")));
        assert f.writes==1&&f.order.equals(List.of("a","b","c"));
        f.restart();f.edit.transfer.recover();assert f.writes==1&&f.h.count==3;
        f=new Fake();v=f.edit.read();f.emoji="✨";
        try{f.edit.change(v,"a","❤️");throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.writes==0;
        f=new Fake();v=f.edit.read();Collections.swap(f.order,0,1);
        try{f.edit.reorder(v,Arrays.asList("d","a","b","c"));throw new AssertionError();}catch(Bot.Problem expected){}
        try{f.edit.delete(v,Set.of("b"));throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.writes==0;
        f.edit.reorder(f.edit.current,Arrays.asList("d","b","a","c"));assert f.writes==1&&f.order.get(0).equals("d");
        f.edit.change(f.edit.current,null,"New");assert f.h.data.getString("title").equals("New");
        f.edit.change(f.edit.current,"a","❤️");assert f.emoji.equals("❤️");
        f.edit.replace(f.edit.current,"a","source",1,"✨");assert f.h.known("source")&&f.order.get(2).equals("fresh");
        permutations(new ArrayList<>(Arrays.asList("a","b","c","d","e","f")),0);
        System.out.println("OK: external edits, rotating file IDs, safe bulk deletion, recovery, 720 optimal orders, conflict, title, emoji, replacement");
    }
}
