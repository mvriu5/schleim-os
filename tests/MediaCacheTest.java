package de.schleimos.tv;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Isolated JVM checks with android.jar on the classpath. No I/O outside the temp cache. */
public final class MediaCacheTest {
    private static void check(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }

    private static Object field(Object owner,String name) throws Exception {
        Field f=owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }

    public static void main(String[] args) throws Exception {
        File temp=Files.createTempDirectory("schleim-media-test-").toFile();
        MediaCache cache=new MediaCache(temp);
        try {
            String[] ids={"dnp","nfx"};
            String json="[{\"title\":\"Fünf\"}]";
            cache.putCatalog("popular",ids,json);
            check(json.equals(cache.getCatalog("popular",new String[]{"nfx","dnp","dnp"},60000)),
                    "Provider sets should be order independent");
            check(cache.getCatalog("popular",null,60000)==null,"Unfiltered list is distinct");
            cache.putCatalog("search",ids,json);
            cache.putCatalog("popular",new String[]{"secret query!"},json);
            File dir=new File(temp,"slime-lists-v1");
            File[] files=dir.listFiles();
            check(files!=null&&files.length==1&&files[0].getName().matches("[0-9a-f]{64}"),
                    "Only category keys can be persisted");
            check(files[0].setLastModified(System.currentTimeMillis()-TimeUnit.HOURS.toMillis(2)),
                    "Age fixture");
            MediaCache reopened=new MediaCache(temp);
            check(reopened.getCatalog("popular",ids,900000)==null,"Expired catalog");
            check(json.equals(reopened.getCatalog("popular",ids,TimeUnit.HOURS.toMillis(72))),
                    "Offline fallback");
            check(reopened.getCatalog("popular",ids,900000)==null,"Reads must not renew freshness");
            System.out.println("OK  filter isolation, no search storage, expiry, offline reuse");

            Field allow=MediaCache.class.getDeclaredField("ART");
            allow.setAccessible(true);
            Pattern accepted=(Pattern)allow.get(null);
            String host="https://images.justwatch.com/";
            check(accepted.matcher(host+"poster/456/s332/a.webp").matches(),"Poster");
            check(accepted.matcher(host+"backdrop/123/s640/img.jpg").matches(),"Backdrop");
            for(String suffix:new String[]{"poster/1/s1440/a.webp","poster/1/s166/../a.webp",
                    "poster/1/s332/test.png?q=1","poster/2/s332/a\\b.png","backdrop/3/s640/a.html"})
                check(!accepted.matcher(host+suffix).matches(),"Rejected path: "+suffix);
            check(!accepted.matcher("https://images.justwatch.com.example/poster/1/s332/a.png").matches(),
                    "Reject unrelated host");
            System.out.println("OK  strict artwork URL and size profiles");

            for(int i=0;i<110;i++)reopened.putCatalog("movies",new String[]{"p"+i},"[]");
            check(dir.list().length<=96,"Catalog entry bound");
            check(reopened.getCatalog("movies",new String[]{"p0"},60000)==null,"Oldest entry evicted");
            check("[]".equals(reopened.getCatalog("movies",new String[]{"p109"},60000)),"Newest entry");
            Object images=field(reopened,"images");
            Method put=images.getClass().getDeclaredMethod("put",String.class,byte[].class,long.class);
            put.setAccessible(true);
            long oldVersion=(Long)field(images,"generation");
            char[] chars=new char[64];
            Arrays.fill(chars,'a');
            String key=new String(chars);
            long oldCatalog=reopened.catalogVersion();
            reopened.putCatalog("home",ids,json);
            check(json.equals(reopened.getCatalog("home",ids,60000)),"Read home snapshot");
            check(reopened.getCatalog("home",null,60000)==null,"Scope home snapshot to providers");
            byte[] icon={1,2,3,4};
            reopened.saveAppIcon("p1",icon,reopened.imageStamp());
            check(Arrays.equals(icon,reopened.appIcon("p1")),"Reuse app artwork");
            MediaCache cold=new MediaCache(temp);
            synchronized(field(cold,"images")){
                java.util.concurrent.FutureTask<byte[]> first=new java.util.concurrent.FutureTask<>(()->cold.appIcon("p1"));
                new Thread(first).start();
                check(Arrays.equals(icon,first.get(3,TimeUnit.SECONDS)),"Read while index lock held");
            }
            check(!(Boolean)field(field(cold,"images"),"indexed"),"Cold hit must not scan unrelated images");
            check(reopened.appIcon("p2")==null,"App update invalidates artwork");
            reopened.clear();
            check(reopened.appIcon("p1")==null,"Clear app artwork");
            reopened.putCatalog("popular",ids,json,oldCatalog);
            put.invoke(images,key,new byte[256],oldVersion);
            check((Long)field(images,"bytes")==0,"A delayed write must not refill the cleared cache");
            check(dir.list().length==0,"All catalog entries cleared");
            reopened.putCatalog("new",null,"[]");
            check("[]".equals(reopened.getCatalog("new",null,60000)),"Writes after clear");
            System.out.println("OK  bounded eviction, clear, in-flight generation check, reuse");

            Class<?> art=Class.forName("de.schleimos.tv.MediaCache$Art");
            Constructor<?> wrap=art.getDeclaredConstructor(byte[].class,String.class);
            wrap.setAccessible(true);
            Method remember=MediaCache.class.getDeclaredMethod("remember",String.class,art,long.class);
            remember.setAccessible(true);
            long generation=(Long)field(images,"generation");
            int limit=(Integer)field(reopened,"memoryLimit");
            for(int i=0;i<32;i++)
                remember.invoke(reopened,"test"+i,wrap.newInstance(new byte[196608],"image/webp"),generation);
            int used=(Integer)field(reopened,"recentBytes");
            check(used>0&&used<=limit,"Hot cache over budget");
            reopened.trimMemory(20);
            check((Integer)field(reopened,"recentBytes")<=limit/3,"UI hidden trim");
            reopened.trimMemory(80);
            check((Integer)field(reopened,"recentBytes")==0,"Critical memory trim");
            check("[]".equals(reopened.getCatalog("new",null,60000)),"Disk unaffected by memory pressure");
            System.out.println("OK  compressed artwork memory budget and pressure handling");
            String small=host+"poster/456/s166/a.webp",large=host+"poster/456/s332/a.webp";
            remember.invoke(cold,small,wrap.newInstance(icon,"image/webp"),cold.imageStamp());
            check(Arrays.equals(icon,cold.cachedArtwork(large)),"Fallback before disk write");
            cold.prefetch(small);
            check(((java.util.concurrent.atomic.AtomicLong)field(cold,"requests")).get()==0,"Skip hot prefetch");
            cold.trimMemory(20);
            cold.prefetch(large);
            check(((java.util.concurrent.atomic.AtomicLong)field(cold,"requests")).get()==0,"Skip under pressure");
            check(Arrays.equals(icon,cold.cachedArtwork(small)),"Retain hot posters under pressure");
            cold.clear();
            check(cold.cachedArtwork(small)==null,"Clear local fallback");
            System.out.println("OK  local artwork fallback and speculative request suppression");
            Method request=MediaCache.class.getDeclaredMethod("request",String.class,boolean.class,
                java.util.function.BooleanSupplier.class);
            request.setAccessible(true);
            java.util.concurrent.atomic.AtomicBoolean wanted=new java.util.concurrent.atomic.AtomicBoolean();
            check(request.invoke(cold,large,false,(java.util.function.BooleanSupplier)wanted::get)==null,"Skipped picture");
            check(cold.cancelled.get()==1&&((java.util.Map<?,?>)field(cold,"loads")).isEmpty(),"No connection for skipped content");
            // A second reader of the same address joins the running request.
            Class<?> type=Class.forName("de.schleimos.tv.MediaCache$Load");
            Constructor<?> make=type.getDeclaredConstructor(MediaCache.class,String.class,long.class,java.util.List.class);
            make.setAccessible(true);
            java.util.List<java.util.function.BooleanSupplier> callers=new java.util.ArrayList<>();
            callers.add(wanted::get);
            Object running=make.newInstance(cold,large,cold.imageStamp(),callers);
            @SuppressWarnings("unchecked")
            java.util.Map<String,Object> loads=(java.util.Map<String,Object>)field(cold,"loads");
            Object lock=field(cold,"recent");
            synchronized(lock){loads.put(large,running);}
            java.util.concurrent.FutureTask<Object> second=new java.util.concurrent.FutureTask<>(
                ()->request.invoke(cold,large,false,(java.util.function.BooleanSupplier)wanted::get));
            new Thread(second).start();
            for(int i=0;i<300&&cold.merged.get()==0;i++)Thread.sleep(10);
            check(cold.merged.get()==1,"Joined request");
            synchronized(lock){check(callers.size()==2,"Both readers count");}
            ((Runnable)running).run();
            check(second.get(3,TimeUnit.SECONDS)==null&&cold.cancelled.get()==2,"One shared cancellation");
            System.out.println("OK  cancelled and merged picture requests");
        } finally {
            for(File folder:temp.listFiles()){
                for(File item:folder.listFiles())Files.delete(item.toPath());
                Files.delete(folder.toPath());
            }
            Files.delete(temp.toPath());
        }
    }
}
