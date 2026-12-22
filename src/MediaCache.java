package de.schleimos.tv;

import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Private cache. All image and catalogue I/O runs on the request worker. */
final class MediaCache {
    private static final int MIB=1024*1024;
    private static final int POSTER_LIMIT=512*1024, IMAGE_LIMIT=2*MIB;
    private static final Pattern ART=Pattern.compile(
        "https://images[.]justwatch[.]com/(?:poster/[0-9]+/(?:s166|s332)|backdrop/[0-9]+/(?:s640|s1440))/"
        +"[^/?#\\\\\\p{Cntrl}\\s]+[.](webp|jpe?g|png)");
    private static final char[] HEX="0123456789abcdef".toCharArray();
    private final Disk images, catalogs;
    private final Map<String,Load> loads=new HashMap<>();
    /** One download per address. It stops early only when every caller has lost interest. */
    private final class Load extends FutureTask<Art> {
        private final List<java.util.function.BooleanSupplier> callers;
        private boolean abandoned;
        Load(String address,long version,List<java.util.function.BooleanSupplier> callers){
            super(()->load(address,version,callers));
            this.callers=callers;
        }
    }
    private boolean wanted(List<java.util.function.BooleanSupplier> callers){
        synchronized(recent){
            for(int i=0;i<callers.size();i++)if(callers.get(i).getAsBoolean())return true;
            for(Load load:loads.values())if(load.callers==callers)load.abandoned=true;
            return false;
        }
    }
    private static final java.util.function.BooleanSupplier ALWAYS=()->true;
    final AtomicLong cancelled=new AtomicLong(), merged=new AtomicLong();
    private final int memoryLimit=(int)Math.max(MIB,Math.min(3*MIB,Runtime.getRuntime().maxMemory()/40));
    private long reducedUntil;
    // Keep only compressed artwork. The byte limit includes images in both resolutions.
    private final LinkedHashMap<String,Art> recent=new LinkedHashMap<>(48,.75f,true);
    private int recentBytes;
    private static final class Art {
        final byte[] bytes;
        final String type;
        Art(byte[] bytes,String type){this.bytes=bytes;this.type=type;}
        ByteArrayInputStream stream(){return new ByteArrayInputStream(bytes);}
    }
    // Poster writes reuse the same bytes as the hot cache. Keep a short bounded
    // queue and apply backpressure on slower flash rather than growing RAM.
    private final ThreadPoolExecutor writes=new ThreadPoolExecutor(0,1,3,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8),task->{
            Thread worker=new Thread(task,"Poster cache");
            worker.setPriority(Thread.MIN_PRIORITY);
            worker.setDaemon(true);
            return worker;
        },new ThreadPoolExecutor.CallerRunsPolicy());
    private final AtomicLong requests=new AtomicLong(), hits=new AtomicLong(), networkBytes=new AtomicLong();
    private final AtomicLong catalogRequests=new AtomicLong(), catalogHits=new AtomicLong();
    private volatile boolean lite;

    MediaCache(File cacheDir){
        images=new Disk(new File(cacheDir,"slime-art-v1"),64*MIB,true);
        catalogs=new Disk(new File(cacheDir,"slime-lists-v1"),4*MIB,false);
        // Warm the index before the first scroll. Never scan directories on the UI thread.
        writes.execute(catalogs::index);
    }
    void setLite(boolean enabled){lite=enabled;}
    void warmImages(){writes.execute(images::index);}
    byte[] appIcon(String version){
        return images.get(keyFor("app:"+version),Long.MAX_VALUE,POSTER_LIMIT);
    }
    void saveAppIcon(String version,byte[] bytes,long stamp){
        if(bytes!=null&&bytes.length<=POSTER_LIMIT)
            images.put(keyFor("app:"+version),bytes,stamp);
    }
    long imageStamp(){return images.generation;}
    void trimMemory(int level){
        if(level<5)return;
        synchronized(recent){
            // RUNNING_CRITICAL (15) and BACKGROUND (40) or worse.
            boolean critical=level==15||level>=40;
            reducedUntil=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
            trimRecent(critical?0:memoryLimit/3);
            if(critical)writes.getQueue().clear();
        }
    }
    void clear(){
        synchronized(recent){
            recent.clear();recentBytes=0;
            loads.clear();
            writes.getQueue().clear();
            // Block new owners until no old file can be promoted into the new generation.
            images.clear();
        }
        catalogs.clear();
    }
    private void trimRecent(int limit){
        if(recentBytes<=limit&&recent.size()<=96)return;
        Iterator<Art> lru=recent.values().iterator();
        while(recentBytes>limit||recent.size()>96){
            recentBytes-=lru.next().bytes.length;
            lru.remove();
        }
    }
    private void remember(String address,Art art,long version){
        if(art.bytes.length>POSTER_LIMIT)return;
        synchronized(recent){
            if(images.generation!=version)return;
            int limit=System.nanoTime()<reducedUntil?memoryLimit/3:memoryLimit;
            // A single large backdrop must not evict every poster and then itself.
            if(art.bytes.length>limit)return;
            Art old=recent.put(address,art);
            recentBytes+=art.bytes.length-(old==null?0:old.bytes.length);
            trimRecent(limit);
        }
    }
    String stats(){
        try{
            return new JSONObject().put("requests",requests.get()).put("hits",hits.get())
                .put("networkBytes",networkBytes.get()).put("catalogRequests",catalogRequests.get())
                .put("catalogHits",catalogHits.get()).put("imageBytes",images.size())
                .put("cancelled",cancelled.get()).put("merged",merged.get())
                .put("decodes",Pixels.decodes.get()).put("reused",Pixels.reused.get())
                .put("catalogBytes",catalogs.size()).put("imageBudget",images.budget).toString();
        }catch(Exception e){return "{}";}
    }
    // A hit changes recency but must not extend catalogue freshness.
    String getCatalog(String category,String[] providers,long maxAgeMillis){
        String key=listKey(category,providers);
        if(key==null)return null;
        catalogRequests.incrementAndGet();
        byte[] raw=catalogs.get(key,maxAgeMillis,2*MIB);
        if(raw==null)return null;
        catalogHits.incrementAndGet();
        return new String(raw,java.nio.charset.StandardCharsets.UTF_8);
    }
    long catalogVersion(){return catalogs.generation;}
    long catalogStamp(String category,String[] providers){
        String key=listKey(category,providers);
        return key==null?0:new File(catalogs.dir,key).lastModified();
    }
    void putCatalog(String category,String[] providers,String json){
        putCatalog(category,providers,json,catalogVersion());
    }
    void putCatalog(String category,String[] providers,String json,long generation){
        String key=listKey(category,providers);
        if(key==null||json==null||!json.startsWith("[")||!json.endsWith("]")||json.length()>2*MIB)return;
        byte[] bytes=json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(bytes.length<=2*MIB)catalogs.put(key,bytes,generation);
    }
    private static String listKey(String category,String[] providers){
        if(category==null||!category.matches("popular|new|movies|shows|home|apps"))return null;
        TreeSet<String> ids=new TreeSet<>();
        if(providers!=null&&providers.length>64)return null;
        if(providers!=null)for(String id:providers){
            if(id==null||!id.matches("[a-z0-9]{2,12}"))return null;
            ids.add(id);
        }
        return keyFor(category+"|"+ids);
    }
    private static String keyFor(String data){
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(data.getBytes("UTF-8"));
            StringBuilder name=new StringBuilder(64);
            for(byte b:digest)name.append(HEX[(b>>4)&15]).append(HEX[b&15]);
            return name.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }

    private static ByteArrayInputStream failed(){return new ByteArrayInputStream(new byte[0]);}
    private static String small(String address){
        return address.replace("/s332/","/s166/").replace("/s1440/","/s640/");
    }
    // The first native frame must never start a connection or join an in-flight download.
    byte[] cachedArtwork(String url){
        if(url==null||url.length()>1024||!ART.matcher(url).matches())return null;
        String address=lite?small(url):url;
        int limit=address.contains("/poster/")?POSTER_LIMIT:IMAGE_LIMIT;
        byte[] bytes=localBytes(address,limit);
        if(bytes!=null)return bytes;
        String fallback=small(address);
        return fallback.equals(address)?null:localBytes(fallback,limit);
    }
    private byte[] localBytes(String address,int limit){
        synchronized(recent){
            Art art=recent.get(address);
            if(art!=null)return art.bytes;
        }
        return images.get(keyFor(address),Long.MAX_VALUE,limit);
    }
    ByteArrayInputStream image(Uri u){return image(u,ALWAYS);}
    ByteArrayInputStream image(Uri u,java.util.function.BooleanSupplier wanted){
        Art result=request(u==null?null:u.toString(),false,wanted);
        return result==null?failed():result.stream();
    }
    void prefetch(String url){prefetch(url,ALWAYS);}
    void prefetch(String url,java.util.function.BooleanSupplier wanted){request(url,true,wanted);}
    /** True when showing this picture needs no connection. Runs on a worker only. */
    boolean available(String url){return cachedArtwork(url)!=null;}
    private Art request(String raw,boolean speculative,java.util.function.BooleanSupplier wanted){
        if(raw==null||raw.length()>1024||!ART.matcher(raw).matches())return null;
        final String address=lite?small(raw):raw;
        Load task;
        boolean owner;
        synchronized(recent){
            // Speculation never waits for another worker or competes with a
            // pending visible request. Visible readers can join a running prefetch.
            if(speculative&&(!loads.isEmpty()||System.nanoTime()<reducedUntil||
                    recent.containsKey(address)||writes.getQueue().remainingCapacity()==0))return null;
            requests.incrementAndGet();
            Art cached=recent.get(address);
            if(cached!=null){hits.incrementAndGet();return cached;}
            task=loads.get(address);
            owner=task==null||task.abandoned;
            if(owner){
                List<java.util.function.BooleanSupplier> callers=new ArrayList<>(2);
                callers.add(wanted);
                task=new Load(address,images.generation,callers);
                loads.put(address,task);
            }else{task.callers.add(wanted);merged.incrementAndGet();}
        }
        // No worker waits for another unrelated URL, including hash collisions.
        try{
            if(owner)task.run();
            Art result=task.get();
            if(result==null)return null;
            if(!owner)hits.incrementAndGet();
            return result;
        }catch(InterruptedException interrupted){
            Thread.currentThread().interrupt();return null;
        }catch(ExecutionException unavailable){return null;}
        finally{
            if(owner)synchronized(recent){loads.remove(address,task);}
        }
    }
    private Art load(String address,long version,List<java.util.function.BooleanSupplier> callers){
        String key=keyFor(address);
        int limit=address.contains("/poster/")?POSTER_LIMIT:IMAGE_LIMIT;
        // Artwork IDs are versioned. Reuse an existing file without revalidation.
        byte[] data=images.get(key,Long.MAX_VALUE,limit);
        String type=detect(data);
        boolean fresh=type==null;
        if(fresh){
            if(!wanted(callers)){cancelled.incrementAndGet();return null;}
            try{data=download(address,callers);type=detect(data);}
            catch(IOException|RuntimeException unavailable){type=null;}
            if(type==null){
                // A data-saver copy may still be available when offline.
                String fallback=small(address);
                if(address.equals(fallback))return null;
                data=images.get(keyFor(fallback),Long.MAX_VALUE,limit);
                type=detect(data);
                if(type==null)return null;
                hits.incrementAndGet();
                return new Art(data,type);
            }
        }else hits.incrementAndGet();
        Art art=new Art(data,type);
        remember(address,art,version);
        if(fresh){
            if(data.length<=128*1024)writes.execute(()->images.put(key,art.bytes,version));
            else images.put(key,data,version);
        }
        return art;
    }
    private byte[] download(String address,List<java.util.function.BooleanSupplier> callers)throws IOException{
        HttpURLConnection conn=(HttpURLConnection)new URL(address).openConnection();
        conn.setConnectTimeout(3200);
        conn.setReadTimeout(4200);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept","image/webp,image/jpeg,image/png");
        conn.setRequestProperty("Accept-Encoding","identity");
        int limit=address.contains("/poster/")?POSTER_LIMIT:IMAGE_LIMIT;
        boolean complete=false;
        try{
            if(conn.getResponseCode()!=200)return null;
            long len=conn.getContentLengthLong();
            if(len>limit||len==0)return null;
            try(DataInputStream in=new DataInputStream(conn.getInputStream())){
                if(len>0){
                    byte[] data=new byte[(int)len];
                    for(int at=0;at<data.length;){
                        int n=in.read(data,at,Math.min(16384,data.length-at));
                        if(n<0)throw new EOFException();
                        at+=n;
                        networkBytes.addAndGet(n);
                        // Finish a download that is nearly complete. It is useful on the way back.
                        if(at<data.length*3/4&&!wanted(callers)){cancelled.incrementAndGet();return null;}
                    }
                    complete=true;
                    return data;
                }
                ByteArrayOutputStream data=new ByteArrayOutputStream(16384);
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;){
                    networkBytes.addAndGet(n);
                    if(data.size()+n>limit)return null;
                    data.write(buf,0,n);
                }
                complete=true;
                return data.toByteArray();
            }
        }finally{
            // Closing a fully consumed stream permits connection reuse.
            if(!complete)conn.disconnect();
        }
    }
    // Check the actual image headers and dimensions without decoding a bitmap into RAM.
    private static String detect(byte[] data){
        if(data==null||data.length<16)return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,opts);
        if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>2048||opts.outHeight>2048)return null;
        String t=opts.outMimeType;
        return "image/webp".equals(t)||"image/jpeg".equals(t)||"image/png".equals(t)?t:null;
    }

    private static final class Disk {
        private final File dir;
        private final int maximum, maxEntries;
        private final boolean artwork;
        private volatile int budget;
        private static final class Entry {
            final int length;
            final long modified;
            Entry(int length,long modified){this.length=length;this.modified=modified;}
        }
        private final LinkedHashMap<File,Entry> sizes=new LinkedHashMap<>(32,.75f,true);
        private volatile boolean indexed;
        private boolean spaceKnown;
        private volatile long bytes;
        private long checkAt, written;
        private volatile long generation;
        Disk(File dir,int maximum,boolean artwork){
            this.dir=dir;
            this.maximum=maximum;
            this.budget=maximum;
            this.artwork=artwork;
            this.maxEntries=artwork?2048:96;
        }
        private synchronized void index(){
            if(indexed)return;
            File[] files=dir.listFiles();
            if(files==null){indexed=true;return;}
            final Map<File,Entry> metadata=new HashMap<>();
            for(File f:files){
                if(f.getName().endsWith(".tmp")){f.delete();continue;}
                if(f.getName().length()!=64||!f.isFile())continue;
                long length=f.length();
                if(length<=0||length>IMAGE_LIMIT){f.delete();continue;}
                metadata.put(f,new Entry((int)length,f.lastModified()));
                bytes+=length;
            }
            List<File> ordered=new ArrayList<>(metadata.keySet());
            ordered.sort(Comparator.comparingLong(f->metadata.get(f).modified));
            for(File f:ordered)sizes.put(f,metadata.get(f));
            updateBudget();
            indexed=true;
        }
        long size(){return bytes;}
        // Keep 128 MiB of headroom and use at most half the space above it.
        // Recheck on writes, never on a hot hit. Keep the much smaller offline
        // catalogue available unless the volume is critically low.
        private void updateBudget(){
            long now=System.nanoTime();
            if(checkAt!=0&&now<checkAt&&written<4*MIB)return;
            long free=dir.getUsableSpace();
            spaceKnown=free>0;
            if(spaceKnown){
                long room=artwork?(free+bytes-128L*MIB)/2:free+bytes-32L*MIB;
                budget=(int)Math.max(0,Math.min(maximum,room));
            }
            written=0;
            checkAt=now+TimeUnit.SECONDS.toNanos(30);
            trim();
        }
        private void trim(){
            Iterator<Map.Entry<File,Entry>> old=sizes.entrySet().iterator();
            while((bytes>budget||sizes.size()>maxEntries)&&old.hasNext()){
                Map.Entry<File,Entry> entry=old.next();
                if(entry.getKey().delete()||!entry.getKey().exists()){
                    bytes-=entry.getValue().length;
                    old.remove();
                }
            }
        }
        byte[] get(String key,long maxAgeMillis,int limit){
            File f=new File(dir,key);
            // Directory indexing holds the disk lock for up to 2048 entries.
            // Read a requested file via one descriptor even during that scan.
            // Atomic replacement cannot change the contents behind this handle.
            if(artwork&&!indexed){
                try(FileInputStream file=new FileInputStream(f)){
                    long length=file.getChannel().size();
                    if(length<=0||length>limit)return null;
                    return read(new DataInputStream(file),(int)length);
                }catch(IOException missing){return null;}
            }
            Entry entry;
            DataInputStream opened;
            synchronized(this){
                index();
                entry=sizes.get(f);
                if(entry==null||entry.length>limit)return null;
                if(!artwork){
                    long age=System.currentTimeMillis()-entry.modified;
                    if(age<0||age>maxAgeMillis)return null;
                }
                // Open before releasing the lock so atomic replacements cannot
                // pair an old length with a newer version of the same file.
                try{opened=new DataInputStream(new FileInputStream(f));}
                catch(IOException missing){if(sizes.remove(f)!=null)bytes-=entry.length;return null;}
            }
            try(DataInputStream in=opened){return read(in,entry.length);}
            catch(IOException missing){return null;}
        }
        private static byte[] read(DataInputStream in,int length)throws IOException{
            byte[] data=new byte[length];
            in.readFully(data);
            return in.read()==-1?data:null;
        }
        synchronized void put(String key,byte[] data,long version){
            if(generation!=version||(!dir.isDirectory()&&!dir.mkdirs()))return;
            index();
            updateBudget();
            if(!spaceKnown||data.length>budget)return;
            File temp=null;
            try{
                temp=File.createTempFile("new",".tmp",dir);
                try(FileOutputStream out=new FileOutputStream(temp)){out.write(data);}
                File dest=new File(dir,key);
                if(!temp.renameTo(dest))return;
                temp=null;
                Entry prior=sizes.put(dest,new Entry(data.length,System.currentTimeMillis()));
                bytes+=data.length-(prior==null?0:prior.length);
                written+=data.length;
                trim();
            }catch(IOException ignored){/* Continue uncached if there is no disk space. */}
            finally{if(temp!=null)temp.delete();}
        }
        synchronized void clear(){
            generation++;
            index();
            int previous=budget;
            budget=0;
            trim();
            budget=previous;
            checkAt=0;
        }
    }
}
