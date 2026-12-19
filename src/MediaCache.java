package de.schleimos.tv;

import android.graphics.BitmapFactory;
import android.net.Uri;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import org.json.JSONObject;

/** Private cache. All image and catalogue I/O runs on the request worker. */
final class MediaCache {
    private static final int MIB=1024*1024;
    private static final Pattern ART=Pattern.compile(
        "https://images[.]justwatch[.]com/(poster|backdrop)/[0-9]+/(s166|s332|s640|s1440)/[^/?#\\\\]+[.](webp|jpe?g|png)");
    private static final char[] HEX="0123456789abcdef".toCharArray();
    private final Disk images, catalogs;
    private final Object[] loads=new Object[256];
    // Keep only compressed artwork. The byte limit includes images in both resolutions.
    private final LinkedHashMap<String,Art> recent=new LinkedHashMap<>(48,.75f,true);
    private int recentBytes;
    private static final class Art {
        final byte[] bytes;
        final String type;
        Art(byte[] bytes,String type){this.bytes=bytes;this.type=type;}
        WebResourceResponse response(){
            return new WebResourceResponse(type,null,200,"OK",
                Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(bytes));
        }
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
        images=new Disk(new File(cacheDir,"slime-art-v1"),25*MIB,true);
        catalogs=new Disk(new File(cacheDir,"slime-lists-v1"),4*MIB,false);
        for(int i=0;i<loads.length;i++)loads[i]=new Object();
    }
    void setLite(boolean enabled){lite=enabled;}
    void clear(){
        synchronized(recent){
            recent.clear();recentBytes=0;
            writes.getQueue().clear();
            images.clear();
        }
        catalogs.clear();
    }
    private void remember(String address,Art art,long version){
        if(art.bytes.length>320*1024)return;
        synchronized(recent){
            if(images.generation!=version)return;
            Art old=recent.put(address,art);
            recentBytes+=art.bytes.length-(old==null?0:old.bytes.length);
            Iterator<Art> lru=recent.values().iterator();
            while(recentBytes>1536*1024||recent.size()>64){
                recentBytes-=lru.next().bytes.length;
                lru.remove();
            }
        }
    }
    String stats(){
        try{
            return new JSONObject().put("requests",requests.get()).put("hits",hits.get())
                .put("networkBytes",networkBytes.get()).put("catalogRequests",catalogRequests.get())
                .put("catalogHits",catalogHits.get()).put("imageBytes",images.size())
                .put("catalogBytes",catalogs.size()).toString();
        }catch(Exception e){return "{}";}
    }
    // A hit changes recency but must not extend catalogue freshness.
    String getCatalog(String category,String[] providers,long maxAgeMillis){
        String key=listKey(category,providers);
        if(key==null)return null;
        catalogRequests.incrementAndGet();
        byte[] raw=catalogs.get(key,maxAgeMillis);
        if(raw==null)return null;
        catalogHits.incrementAndGet();
        return new String(raw,java.nio.charset.StandardCharsets.UTF_8);
    }
    void putCatalog(String category,String[] providers,String json){
        String key=listKey(category,providers);
        if(key==null||json==null||!json.startsWith("[")||!json.endsWith("]")||json.length()>2*MIB)return;
        byte[] bytes=json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(bytes.length<=2*MIB)catalogs.put(key,bytes,catalogs.generation);
    }
    private static String listKey(String category,String[] providers){
        if(category==null||!category.matches("popular|new|movies|shows"))return null;
        TreeSet<String> ids=new TreeSet<>();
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

    private static WebResourceResponse failed(){
        return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",
            Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0]));
    }
    WebResourceResponse image(Uri u){
        String address=u==null?"":u.toString();
        if(address.length()>1024||!ART.matcher(address).matches())return failed();
        requests.incrementAndGet();
        if(lite)address=address.replace("/s332/","/s166/").replace("/s1440/","/s640/");
        long version=images.generation;
        // Coalesce identical requests without holding the disk lock over the network.
        synchronized(loads[address.hashCode()&(loads.length-1)]){
            Art cached;
            synchronized(recent){cached=recent.get(address);}
            if(cached!=null){hits.incrementAndGet();return cached.response();}
            String key=keyFor(address);
            byte[] data=images.get(key,Long.MAX_VALUE);
            String type=detect(data);
            boolean fresh=type==null;
            if(type!=null)hits.incrementAndGet();
            else{
                try{
                    data=download(address);
                    type=detect(data);
                    if(type==null)return failed();
                }catch(IOException|RuntimeException e){return failed();}
            }
            Art art=new Art(data,type);
            remember(address,art,version);
            if(fresh){
                if(data.length<=128*1024)writes.execute(()->images.put(key,art.bytes,version));
                else images.put(key,data,version);
            }
            return art.response();
        }
    }
    private byte[] download(String address)throws IOException{
        HttpURLConnection conn=(HttpURLConnection)new URL(address).openConnection();
        conn.setConnectTimeout(3200);
        conn.setReadTimeout(4200);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept","image/webp,image/jpeg,image/png");
        conn.setRequestProperty("Accept-Encoding","identity");
        int limit=address.contains("/poster/")?512*1024:2*MIB;
        boolean complete=false;
        try{
            if(conn.getResponseCode()!=200)return null;
            long len=conn.getContentLengthLong();
            if(len>limit||len==0)return null;
            try(DataInputStream in=new DataInputStream(conn.getInputStream())){
                if(len>0){
                    byte[] data=new byte[(int)len];
                    in.readFully(data);
                    networkBytes.addAndGet(len);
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
        private final int budget;
        private final boolean touch;
        private final LinkedHashMap<File,Long> sizes=new LinkedHashMap<>(32,.75f,true);
        private boolean indexed;
        private long bytes;
        private volatile long generation;
        Disk(File dir,int budget,boolean touch){this.dir=dir;this.budget=budget;this.touch=touch;}
        private void index(){
            if(indexed)return;
            indexed=true;
            File[] files=dir.listFiles();
            if(files==null)return;
            final Map<File,Long> times=new HashMap<>();
            for(File f:files)times.put(f,f.lastModified());
            Arrays.sort(files,Comparator.comparingLong(times::get));
            for(File f:files){
                if(f.getName().endsWith(".tmp")){f.delete();continue;}
                if(!f.isFile()||f.getName().length()!=64)continue;
                long length=f.length();
                sizes.put(f,length);bytes+=length;
            }
            trim();
        }
        synchronized long size(){return bytes;}
        private void trim(){
            Iterator<Map.Entry<File,Long>> old=sizes.entrySet().iterator();
            while(bytes>budget&&old.hasNext()){
                Map.Entry<File,Long> entry=old.next();
                if(entry.getKey().delete()||!entry.getKey().exists()){
                    bytes-=entry.getValue();
                    old.remove();
                }
            }
        }
        synchronized byte[] get(String key,long maxAgeMillis){
            index();
            File f=new File(dir,key);
            Long len=sizes.get(f);
            if(len==null||len<=0||len>2*MIB)return null;
            long now=System.currentTimeMillis(), age=now-f.lastModified();
            if(age<0||age>maxAgeMillis)return null;
            try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
                byte[] data=new byte[len.intValue()];
                in.readFully(data);
                if(touch&&age>60000)f.setLastModified(now);
                return data;
            }catch(IOException missing){sizes.remove(f);bytes-=len;return null;}
        }
        synchronized void put(String key,byte[] data,long version){
            if(generation!=version||(!dir.isDirectory()&&!dir.mkdirs()))return;
            index();
            File temp=null;
            try{
                temp=File.createTempFile("new",".tmp",dir);
                try(FileOutputStream out=new FileOutputStream(temp)){out.write(data);}
                File dest=new File(dir,key);
                if(!temp.renameTo(dest))return;
                temp=null;
                Long prior=sizes.put(dest,(long)data.length);
                bytes+=data.length-(prior==null?0:prior);
                trim();
            }catch(IOException ignored){/* Continue uncached if there is no disk space. */}
            finally{if(temp!=null)temp.delete();}
        }
        synchronized void clear(){
            generation++;
            index();
            for(File f:sizes.keySet())f.delete();
            sizes.clear();bytes=0;indexed=false;
        }
    }
}
