package dev.tt2tg;

import java.util.*;
import java.util.function.Function;

// Keep unchanged prefixes (including an entire previous selection on append).
final class Numbers {
    final List<String> keys=new ArrayList<>();
    final Map<String,Integer> ranks=new HashMap<>();
    Integer get(Object id){return ranks.get(id);}
    <T> void sync(Iterable<T> selection,Function<T,String> id){
        int i=0;
        for(T item:selection){
            String key=id.apply(item);
            if(i<keys.size()&&key.equals(keys.get(i))){i++;continue;}
            while(keys.size()>i)ranks.remove(keys.remove(keys.size()-1));
            keys.add(key);ranks.put(key,++i);
        }
        while(keys.size()>i)ranks.remove(keys.remove(keys.size()-1));
    }
}
