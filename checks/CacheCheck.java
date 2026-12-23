package dev.tt2tg;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.nio.file.*;

final class CacheCheck {
    static void run()throws Exception{
        File root=Files.createTempDirectory(Paths.get("build"),"cache-test-").toFile();
        Report report=new Report();
        byte[] image=Files.readAllBytes(Paths.get("icon.png"));
        LocalFiles store=new LocalFiles(root,2*(image.length+8));
        AtomicInteger calls=new AtomicInteger();
        Callable<byte[]> network=()->{calls.incrementAndGet();Thread.sleep(25);return image;};
        ExecutorService callers=Executors.newFixedThreadPool(5);
        try{
            List<Future<byte[]>> results=new ArrayList<>();
            for(int i=0;i<5;i++)results.add(callers.submit(()->store.original("account1.raw",report,network)));
            for(Future<byte[]> job:results)assert Arrays.equals(image,job.get());
            assert calls.get()==1;
        }finally{callers.shutdownNow();}
        store.original("account2.raw",report,network);
        assert calls.get()==2;
        assert Arrays.equals(store.read("account1.raw"),image);
        store.write("account3.raw",image);
        assert store.read("account2.raw")==null && store.used()==store.budget;
        Files.write(root.toPath().resolve("account1.raw"),new byte[]{0,1});
        assert store.read("account1.raw")==null;
        new File(root,"account3.raw").setLastModified(1);
        assert store.read("account3.raw")==null;
        for(int n:new int[]{2,4,6}){
            LocalFiles files=new LocalFiles(root,2<<20);
            ExecutorService pool=Executors.newFixedThreadPool(n);
            try{
                long start=System.nanoTime();List<Future<byte[]>> jobs=new ArrayList<>();
                for(int i=0;i<32;i++){
                    String name=i+".raw";jobs.add(pool.submit(()->files.original(name,report,network)));
                }
                for(Future<byte[]> j:jobs)j.get();
                long cold=Report.ms(start);int before=calls.get();
                LocalFiles warm=new LocalFiles(root,2<<20);
                start=System.nanoTime();
                for(int i=0;i<32;i++)assert Arrays.equals(warm.original(i+".raw",report,network),image);
                assert calls.get()==before;
                System.out.println("32 simulated transfers, 25ms each, workers="+n+", cold="+cold+"ms, disk="+Report.ms(start)+"ms, warm HTTP=0");
                warm.clear();assert warm.used()==0;
            }finally{pool.shutdownNow();}
        }
        Files.delete(root.toPath());
        assert Motion.sampleTime(6000,1,1,2)==1500;
        assert Motion.sampleTime(6000,2,1,2)==3000;
        assert Motion.sampleTime(1100,0,1,2)==550;
    }
}
