package de.schleimos.tv;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.net.Uri;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.SoundPool;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.io.ByteArrayInputStream;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.InputStream;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.util.*;
import org.json.*;

public class Home extends Activity {
    private DetailLayer detailLayer;
    private NativePage page;
    private GridFocus focus;
    private FrameMonitor frames;
    private PosterRow posters;
    private ArtworkLayer artwork;
    private Launcher ui;
    private SharedPoster shared;
    private long lowUntil=-1;
    boolean lowMemory(){return android.os.SystemClock.uptimeMillis()<lowUntil;}
    boolean homeRequested(){return getIntent().hasCategory(Intent.CATEGORY_HOME);}
    private SlimeMerge game;
    private android.widget.FrameLayout surface;
    private android.widget.FrameLayout launcherViews;

    void playMerge(){
        ui.pause();
        focus.clear();
        launcherViews.setVisibility(View.INVISIBLE);
        game=new SlimeMerge(this);
        surface.addView(game);
    }
    private void closeMerge(){
        surface.removeView(game);
        game=null;
        launcherViews.setVisibility(View.VISIBLE);
        ui.resume(false,false);
    }
    private final Bridge bridge=new Bridge();
    private volatile Map<String,Intent> targets=Collections.emptyMap();
    private boolean ready,resumed,pendingHome;
    private SharedPreferences prefs;
    private long startedAt;
    private void startFrames(){
        if(!ready||!resumed||hdmiLost)return;
        if(frames==null)frames=new FrameMonitor(getWindow(),(pressure,thermal)->ui.quality(pressure,thermal));
        frames.start();
    }
    // Recommendations can request all four categories together. A slow trailer lookup
    // must not hold up the catalogue or a new search. Release idle workers on the stick.
    private static ExecutorService workers(int count) {
        ThreadPoolExecutor threads=new ThreadPoolExecutor(count,count,20,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
        threads.allowCoreThreadTimeOut(true);
        return threads;
    }
    private final ExecutorService browsePool=workers(4), searchPool=workers(2), trailerPool=workers(2);
    private final ExecutorService indexPool=workers(1),rankingPool=workers(1);
    void rank(Runnable job){rankingPool.execute(job);}
    private CatalogIndex index;
    private volatile String indexEngine="";
    private final java.util.concurrent.atomic.AtomicInteger queryVersion=new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.regex.Pattern VIDEO_ID=java.util.regex.Pattern.compile("[A-Za-z0-9_-]{11}");
    private final AtomicReference<Catalog.Search> search=new AtomicReference<>();
    private volatile int trailerRequest;
    private volatile int searches, trailers;
    private volatile boolean lite, clickSounds;
    private MediaCache media;
    private BackupManager backups;
    private Controls controls;
    private volatile Remote remote;
    private volatile SoundPool sounds;
    private int tick,confirm,slimeLand,slimeMerge;
    private long paused;
    private boolean dirty=true;
    private String displayedApps;
    private volatile boolean hdmiLost;
    private final AudioDeviceCallback display = new AudioDeviceCallback() {
        private boolean hdmi(AudioDeviceInfo[] devices) {
            for (AudioDeviceInfo d : devices)
                if (d.isSink() && d.getType() == AudioDeviceInfo.TYPE_HDMI) return true;
            return false;
        }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices) {
            if (isDestroyed() || !hdmi(devices)) return;
            hdmiLost = true;
            if(game!=null)game.pause();
            if(frames!=null)frames.stop();
            focus.clear();
            ui.pause();
        }
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices) {
            if (isDestroyed() || !hdmiLost || !hdmi(devices)) return;
            hdmiLost = false;
            startFrames();
            // Return to the visible interface without pulling other apps out of playback.
            if(resumed){
                resumeLauncher();
                refreshPackages.run();
            }
        }
    };
    private final Runnable refreshPackages=()->{
        if(!ready||!resumed||isDestroyed()||hdmiLost)return;
        if(dirty)bridge.scheduleScan();
        // A package broadcast does not always change the visible app list.
        String latest=bridge.snapshot;
        if(latest!=null&&!latest.equals(displayedApps)){
            displayedApps=latest;
            ui.apps(latest);
        }
    };
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent intent) {
            dirty=true;
            if(ready && resumed){
                page.removeCallbacks(refreshPackages);
                page.postDelayed(refreshPackages,200);
            }
        }
    };

    @Override public void onCreate(Bundle state) {
        startedAt=android.os.SystemClock.elapsedRealtime();
        Pixels.warm();
        super.onCreate(state);
        // The artwork layer paints every pixel itself. The window colour only covers the start.
        getWindow().setFormat(PixelFormat.OPAQUE);
        systemMotion();
        prefs=getPreferences(0);
        java.io.File cache=getCacheDir();
        media=new MediaCache(cache);
        index=new CatalogIndex(cache);
        artwork=new ArtworkLayer(this,media);
        detailLayer=new DetailLayer(media);
        page=new NativePage(this,detailLayer);
        detailLayer.attach(page,page::pictureReady);
        page.scene=artwork::scene;
        // An opaque page hides everything below. Drawing it twice only costs fill rate.
        page.covered=hidden->artwork.setVisibility(hidden?View.INVISIBLE:View.VISIBLE);
        posters=new PosterRow(this,media,artwork,bridge::artwork,id->focus.invalidate());
        posters.mode("view");
        focus=new GridFocus(this,posters);
        posters.follower=focus::follow;
        shared=new SharedPoster(this);
        focus.clear();
        focus.measure=getIntent().getBooleanExtra("measureFocus",false);
        NavigationMetrics.start(getWindow(),focus.measure,startedAt);
        surface=new android.widget.FrameLayout(this);
        launcherViews=new android.widget.FrameLayout(this);
        surface.addView(launcherViews);
        launcherViews.addView(artwork);
        launcherViews.addView(page);
        launcherViews.addView(page.overlay);
        page.loadIcons(focus);
        launcherViews.addView(posters);
        launcherViews.addView(focus);
        launcherViews.addView(shared);
        launcherViews.addView(page.shade);
        launcherViews.addView(page.dialog);
        setContentView(surface);
        controls=new Controls(focus::active,this::input);
        backups=new BackupManager(prefs,()->runOnUiThread(()->{
            if(isDestroyed())return;
            if(remote!=null)remote.control("stop");
            recreate();
        }));
        ui=new Launcher(this,bridge,page,artwork,detailLayer,posters,focus,shared);
        ready=true;
        ui.start(state);
        // Not needed for the first picture or the first key.
        page.post(()->{if(!isDestroyed()){observe();bridge.scheduleScan();}});
        page.postDelayed(()->{if(!isDestroyed()){getWindow().setBackgroundDrawable(null);prepareSounds();startFrames();}},450);
        page.postDelayed(()->{if(!isDestroyed())media.warmImages();},2500);
        android.util.Log.i("SchleimStart","native input "+(android.os.SystemClock.elapsedRealtime()-startedAt)+" ms");
    }
    private boolean observing;
    private void observe(){
        if(observing)return;
        observing=true;
        IntentFilter filter=new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(changes,filter);
        getSystemService(AudioManager.class).registerAudioDeviceCallback(display,null);
    }
    // Android's developer or accessibility option "animations off".
    private void systemMotion(){
        Motion.system(android.provider.Settings.Global.getFloat(getContentResolver(),
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,1)!=0);
    }
    private void input(int code,String text){
        if(!ready||!resumed||hdmiLost||isDestroyed())return;
        NavigationMetrics.key(code);
        if(game!=null){
            if(game.input(code))closeMerge();
            if(code==21||code==22||code==23||code==104)return;
        }else ui.input(code,text);
        if(clickSounds)bridge.click(code==KeyEvent.KEYCODE_DPAD_CENTER);
    }
    private void notice(String text){
        runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,text,Toast.LENGTH_SHORT).show();});
    }
    private void prepareSounds(){
        sounds=new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        if(ui.cfg.optBoolean("sound",true)){
            try(android.content.res.AssetFileDescriptor fd=getAssets().openFd("start.wav")){
                int intro=sounds.load(fd,1);
                sounds.setOnLoadCompleteListener((pool,id,status)->{
                    if(id==intro&&status==0&&resumed&&!isDestroyed())pool.play(id,1,1,1,0,1);
                });
            }catch(java.io.IOException unavailable){android.util.Log.w("SchleimStart","Startton nicht verfügbar");}
        }
        tick=sounds.load(this,getResources().getIdentifier("tick","raw",getPackageName()),1);
        confirm=sounds.load(this,getResources().getIdentifier("confirm","raw",getPackageName()),1);
        slimeLand=sounds.load(this,getResources().getIdentifier("slime_land","raw",getPackageName()),1);
        slimeMerge=sounds.load(this,getResources().getIdentifier("slime_merge","raw",getPackageName()),1);
    }
    private void gameSound(int sample,float gain,int priority,float rate){
        SoundPool pool=sounds;
        if(clickSounds&&resumed&&!hdmiLost&&pool!=null&&sample!=0)
            pool.play(sample,gain,gain,priority,0,rate);
    }
    void aimSound(){gameSound(tick,.075f,1,.78f);}
    void landSound(int level,float speed){
        gameSound(slimeLand,.15f+.17f*Math.min(1,speed/1100),2,1.12f-.07f*level);
    }
    void mergeSound(int level,int combo){
        gameSound(slimeMerge,.34f,3,.94f+.025f*level+.105f*Math.min(5,combo-1));
    }

    private byte[] picture(Drawable d, boolean banner) {
        int w=banner?320:112, h=banner?180:112;
        Bitmap b = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        d.setBounds(0,0,w,h);
        d.draw(new Canvas(b));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG,100,out);
        b.recycle();
        return out.toByteArray();
    }

    final class Bridge {
        boolean installed(String pkg){return targets.containsKey(pkg);}
        void storeHome(String filters,String json){
            long version=media.catalogVersion();
            browsePool.execute(()->{
                try{media.putCatalog("home",parseFilters(filters),json,version);}catch(Exception ignored){}
            });
        }
        private boolean initial=true;
        public String deviceInfo(){
            return DeviceInfo.read(Home.this);
        }
        public void toggleHomeReturn(){
            HomeReturn.toggle(Home.this);
        }
        public void openSetting(String name){
            runOnUiThread(()->{if(resumed)SettingsLinks.openLeaf(Home.this,name);});
        }
        private InputStream artwork(String id){
            Intent target=targets.get(id);
            if(target!=null)try{
                PackageManager pm=getPackageManager();
                ActivityInfo a=pm.getActivityInfo(target.getComponent(),0);
                String key=target.getComponent().flattenToString()+"|"+a.applicationInfo.sourceDir+"|"+
                    new java.io.File(a.applicationInfo.sourceDir).lastModified()+"|"+Locale.getDefault();
                long version=media.imageStamp();
                byte[] bytes=media.appIcon(key);
                if(bytes==null){
                    Drawable d=a.loadBanner(pm);
                    bytes=d!=null?picture(d,true):picture(a.loadIcon(pm),false);
                    media.saveAppIcon(key,bytes,version);
                }
                return new ByteArrayInputStream(bytes);
            }catch(Exception ignored){}
            return null;
        }
        public void click(boolean ok) {
            SoundPool pool=sounds;
            if(pool!=null)pool.play(ok?confirm:tick,0.42f,0.42f,1,0,1.0f);
        }
        public synchronized String remote(String action) {
            if(remote==null && !"pair".equals(action))return "{}";
            try{
                if(remote==null)remote=new Remote(getAssets().open("remote.html"),(key,text)->{
                    runOnUiThread(()->{
                        if(!ui.localOnly()){
                            if(key==KeyEvent.KEYCODE_DPAD_CENTER&&ready&&resumed&&!hdmiLost&&!isDestroyed())focus.press();
                            input(key,text);
                        }
                    });
                },new Remote.Files(){
                    public byte[] backup(){return backups.download();}
                    public boolean restore(byte[] data){
                        if(!backups.upload(data))return false;
                        runOnUiThread(()->{if(!isDestroyed())ui.restore();});
                        return true;
                    }
                    public String check(byte[] data){
                        String status=UpdateCheck.verify(Home.this,data);
                        notice(status);
                        return status;
                    }
                });
                if("stop".equals(action))backups.control("cancel");
                return remote.control(action);
            }catch(Exception e){return "{\"error\":true}";}
        }
        public String safety(String action){
            try{
                boolean paired=remote!=null&&new JSONObject(remote.control("status")).optBoolean("paired");
                if("clear".equals(action)){
                    media.clear();
                    queryVersion.incrementAndGet();
                    indexPool.execute(index::clear);
                    runOnUiThread(posters::trim);
                    runOnUiThread(ui::trim);
                }
                if(!"export".equals(action)||paired)backups.control(action);
                JSONObject stats=new JSONObject(media.stats()).put("indexEngine",indexEngine), backup=backups.status();
                for(String k:new String[]{"state","code","error"})stats.put(k,backup.optString(k));
                return stats.put("lite",lite).put("paired",paired).put("searches",searches).put("trailers",trailers).toString();
            }catch(Exception e){return "{\"state\":\"error\",\"error\":\"Status nicht verfügbar\"}";}
        }
        public String readLibrary(){return prefs.getString("library","{}");}
        public void saveLibrary(String json){prefs.edit().putString("library",json).apply();}
        public void cancelSearch(){
            queryVersion.incrementAndGet();
            cancelOnline();
        }
        private void cancelOnline(){
            Catalog.Search old=search.getAndSet(null);
            if(old!=null)old.cancel(trailerPool);
        }
        private String[] parseFilters(String filters)throws JSONException{
            JSONArray selected=new JSONArray(filters);
            String[] codes=new String[selected.length()];
            for(int i=0;i<codes.length;i++)codes[i]=selected.getString(i);
            return codes;
        }
        public void localTitles(String term,String filters,int id){
            if(term==null||term.length()<2||term.length()>64||filters==null||filters.length()>512)return;
            int version=queryVersion.incrementAndGet();
            indexPool.execute(()->{
                if(version!=queryVersion.get())return;
                try{
                    String data=index.find(CatalogIndex.scope(parseFilters(filters)),term,true);
                    if("[]".equals(data))return;
                    if(version==queryVersion.get())deliver("index",id,data,true,null);
                }catch(Exception unavailable){android.util.Log.w("SchleimCatalog","Local search unavailable");}
            });
        }
        public void search(String term,int id) {
            cancelOnline();
            if(term==null||term.trim().length()<2||term.length()>128)return;
            Catalog.Search job=new Catalog.Search();
            search.set(job);
            searchPool.execute(()->{
                if(search.get()!=job)return;
                String data;
                try {searches++;data=Catalog.search(term,job);}
                catch(Exception unavailable){data=ERROR;}
                if(search.get()==job)deliver("SearchUI",id,data,false,job);
            });
        }
        public void browse(String category,String filters,int id) {
            if(category==null||!category.matches("popular|new|movies|shows")||filters==null||filters.length()>512)return;
            final long version=media.catalogVersion();
            final boolean first=initial&&"popular".equals(category);
            if(first)initial=false;
            browsePool.execute(()->{
                boolean provisional=false;
                try {
                    String[] codes=parseFilters(filters);
                    // Queue the small home snapshot before a fast offline failure can close this request.
                    if(first){
                        String preview=media.getCatalog("home",codes,CatalogIndex.TTL);
                        if(preview!=null&&preview.length()>2)deliver("snapshot",id,preview,true,null);
                    }
                    String data=media.getCatalog(category,codes,lite?3600000:900000);
                    if(data==null){
                        String previous=media.getCatalog(category,codes,CatalogIndex.TTL);
                        if(previous!=null && previous.length()>2){
                            deliver("Library",id,upgrade(previous),true,null);
                            provisional=true;
                        }
                        data=Catalog.browse(codes,category);
                        if(provisional&&"[]".equals(data)){
                            // Complete the request without overwriting the old data or its expiry.
                            deliver("Library",id,data,false,null);
                            return;
                        }
                        media.putCatalog(category,codes,data,version);
                    } else data=upgrade(data);
                    deliver("Library",id,data,false,null);
                    final String batch=data;
                    final long stamp=media.catalogStamp(category,codes);
                    if(stamp>0&&!indexPool.isShutdown())indexPool.execute(()->{
                        if(version!=media.catalogVersion())return;
                        try{
                            index.update(CatalogIndex.scope(codes),category,batch,stamp);
                            if(indexEngine.isEmpty()){
                                indexEngine=CatalogRank.available()?"Rust":"Java";
                                android.util.Log.i("SchleimCatalog","SQLite FTS4 ready, ranking="+indexEngine);
                            }
                        }
                        catch(Exception unavailable){android.util.Log.w("SchleimCatalog","Index update unavailable");}
                    });
                } catch(Exception e){
                    deliver("Library",id,ERROR,false,null);
                    if(provisional&&"popular".equals(category))notice("Offline · Gespeicherter Katalog");
                }
            });
        }
        private static final String ERROR="{\"error\":\"Katalog momentan nicht erreichbar\"}";
        // 3.x cached catalogues predate the package mapping. New results arrive
        // ready to display without a second full JSON parse/serialize pass.
        private String upgrade(String json)throws JSONException{
            if(json.contains("\"appId\":")||json.length()<3)return json;
            JSONArray rows=new JSONArray(json);
            for(int i=0;i<rows.length();i++){
                JSONArray offers=rows.getJSONObject(i).getJSONArray("offers");
                for(int j=0;j<offers.length();j++){
                    JSONObject o=offers.getJSONObject(j);
                    o.put("appId",Catalog.provider(o.getString("name")));
                }
            }
            return rows.toString();
        }
        private void deliver(String view,int id,String json,boolean provisional,Catalog.Search job){
            JSONArray parsed;
            try{parsed=new JSONArray(json);}catch(JSONException invalid){parsed=new JSONArray();}
            final JSONArray items=parsed;
            runOnUiThread(()->{
                if(isDestroyed() || (job!=null && !search.compareAndSet(job,null)))return;
                ui.result(view,id,items,provisional);
            });
        }
        public void cancelTrailer(){trailerRequest++;}
        public void trailer(String imdbId,boolean series,String videoId,String title) {
            trailers++;
            int seq=++trailerRequest;
            boolean direct=videoId!=null&&VIDEO_ID.matcher(videoId).matches();
            if(!direct)runOnUiThread(()->Toast.makeText(Home.this,"Trailer wird gesucht …",Toast.LENGTH_SHORT).show());
            Runnable trailerTask=()->{
                if(seq!=trailerRequest)return;
                String id=videoId;
                if(!direct){
                    try{id=Catalog.trailer(imdbId,series);}catch(Exception e){id="";}
                }
                String url=VIDEO_ID.matcher(id).matches()?"https://www.youtube.com/watch?v="+id:
                    "https://www.youtube.com/results?search_query="+Uri.encode(title+" Trailer Deutsch");
                runOnUiThread(()->{
                    if(!resumed||isDestroyed()||seq!=trailerRequest)return;
                    Intent view=new Intent(Intent.ACTION_VIEW,Uri.parse(url)).setPackage("com.amazon.firetv.youtube");
                    try{startActivity(view);}
                    catch(RuntimeException e){
                        try{startActivity(view.setPackage(null));}
                        catch(RuntimeException missing){Toast.makeText(Home.this,"YouTube nicht verfügbar",Toast.LENGTH_SHORT).show();}
                    }
                });
            };
            if(direct)trailerTask.run();
            else trailerPool.execute(trailerTask);
        }
        public void openOffer(String url,String name,String title) {
            String pkg=Catalog.provider(name);
            if(!targets.containsKey(pkg))return;
            if(!url.startsWith("https://")){launch(pkg);return;}
            Uri uri=Uri.parse(url);
            if(pkg.equals("com.amazon.firebat") && "watch.amazon.de".equals(uri.getHost()))
                uri=uri.buildUpon().authority("watch.amazon.com").build();
            Intent link=new Intent(Intent.ACTION_VIEW,uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            runOnUiThread(()->{
                try {startActivity(link);}
                catch(RuntimeException e){
                    Toast.makeText(Home.this,"Kein Direktlink verfügbar. In "+name+" nach „"+title+"“ suchen.",Toast.LENGTH_LONG).show();
                    launch(pkg);
                }
            });
        }
        public void shortcut(String action) {
            if("store".equals(action)){
                runOnUiThread(()->{
                    try {startActivity(new Intent("com.amazon.venezia.ade.SHORTCUT_LAUNCH")
                        .setPackage("com.amazon.venezia").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
                    catch(RuntimeException e){launch("com.amazon.venezia");}
                });
                return;
            }
            launch(targets.containsKey("com.phlox.tvwebbrowser.gecko")?"com.phlox.tvwebbrowser.gecko":"com.amazon.cloud9");
        }
        public String read() { return prefs.getString("config","{}"); }
        public void save(String value) {
            // Launcher.start saves the scene before scheduling any catalogue work.
            JSONObject c=ui.cfg;
            lite=c.optBoolean("lite",false)||"eco".equals(c.optString("profile"));
            clickSounds=c.optBoolean("clicks",true);
            media.setLite(lite);
            prefs.edit().putString("config",value).apply();
        }
        private final java.util.concurrent.atomic.AtomicBoolean scanning=new java.util.concurrent.atomic.AtomicBoolean();
        private volatile String snapshot;
        private void scheduleScan(){
            if(!dirty||!scanning.compareAndSet(false,true))return;
            dirty=false;
            browsePool.execute(()->{
                try {
                    long stamp=media.catalogVersion();
                    String saved=media.getCatalog("apps",null,72*3600000L);
                    Map<String,String> labels=new HashMap<>();
                    if(saved!=null)try{
                        JSONArray rows=new JSONArray(saved);
                        for(int i=0;i<rows.length();i++){
                            JSONObject item=rows.getJSONObject(i);
                            labels.put(item.getString("id")+":"+item.getString("revision"),item.getString("name"));
                        }
                    }catch(JSONException ignored){}
                    snapshot=scan(labels);
                    if(!snapshot.equals(saved))media.putCatalog("apps",null,snapshot,stamp);
                } catch(RuntimeException unavailable) {
                    // Retain the last complete snapshot if PackageManager is restarting.
                } finally {
                    scanning.set(false);
                    runOnUiThread(refreshPackages);
                }
            });
        }
        private String scan(Map<String,String> labels) {
            PackageManager pm = getPackageManager();
            JSONArray list = new JSONArray();
            Map<String,Intent> found=new HashMap<>();
            for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}) {
                Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
                for(ResolveInfo info:pm.queryIntentActivities(query,0)) {
                    ActivityInfo a = info.activityInfo;
                    String id = a.packageName;
                    if(!a.exported || found.containsKey(id) || id.equals(getPackageName()) ||
                        id.equals("com.amazon.tv.launcher") || id.equals("com.amazon.firehomestarter") ||
                        id.equals("com.amazon.tv.settings.v2") || id.equals("com.android.settings")) continue;
                    try {
                        String revision=Integer.toHexString(Objects.hash(a.applicationInfo.sourceDir,a.name,
                            new java.io.File(a.applicationInfo.sourceDir).lastModified(),Locale.getDefault()));
                        String name=labels.get(id+":"+revision);
                        if(name==null)name=info.loadLabel(pm).toString();
                        JSONObject row = new JSONObject().put("id",id).put("name",name);
                        row.put(a.banner!=0||a.applicationInfo.banner!=0?"banner":"icon","https://appicons.invalid/"+id);
                        row.put("revision",revision);
                        found.put(id,new Intent(query).setClassName(id,a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                        list.put(row);
                    } catch(Exception ignored) {}
                }
            }
            targets=Collections.unmodifiableMap(found);
            return list.toString();
        }
        public void launch(String id) {
            final Intent target = targets.get(id);
            runOnUiThread(() -> {
                try { startActivity(target); }
                catch(RuntimeException ex) { Toast.makeText(Home.this,"App konnte nicht geöffnet werden",Toast.LENGTH_SHORT).show(); }
            });
        }
        public void amazonHome(){
            runOnUiThread(()->{
                if(!resumed)return;
                Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .setPackage("com.amazon.tv.launcher").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try{HomeReturn.visitAmazon();startActivity(home);}
                catch(RuntimeException missing){
                    HomeReturn.arrived();
                    Toast.makeText(Home.this,"Amazon-Startseite nicht verfügbar. Verwende die Home-Taste.",Toast.LENGTH_LONG).show();
                }
            });
        }
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        focus.measure=intent.getBooleanExtra("measureFocus",false);
        NavigationMetrics.enabled(focus.measure);
        if(ready&&Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_HOME)){
            HomeReturn.arrived();
            if(resumed&&!hdmiLost){
                if(game!=null)closeMerge();
                ui.home();
            }
            else pendingHome=true;
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        ui.save(state);
    }
    @Override protected void onResume(){
        super.onResume();
        resumed=true;
        systemMotion();
        artwork.pause(false);
        if(!hdmiLost)resumeLauncher();
        refreshPackages.run();
        if(frames!=null)startFrames();
        if(remote!=null)remote.resume();
    }
    private void resumeLauncher(){
        boolean returning=HomeReturn.arrived()||pendingHome;
        pendingHome=false;
        // The initial scene is already chosen in Launcher.start().
        boolean rotate=paused!=0&&android.os.SystemClock.elapsedRealtime()-paused>60000;
        paused=0;
        if(game!=null){
            if(!returning)return;
            surface.removeView(game);
            game=null;
            launcherViews.setVisibility(View.VISIBLE);
        }
        // Everything that was on screen is still bound. Only the clock and new apps can differ.
        if(focus.hasCards())posters.returned();
        ui.resume(returning,rotate);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int key=e.getKeyCode();
        if(ready&&resumed&&!hdmiLost&&!isDestroyed()&&e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0&&
           (key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||
            key==KeyEvent.KEYCODE_NUMPAD_ENTER||key==KeyEvent.KEYCODE_BUTTON_A))focus.press();
        return (ready&&controls.key(e))||super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){input(4,null);}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        return (ready&&controls.motion(e))||super.dispatchGenericMotionEvent(e);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        return (ready&&controls.touch(e))||super.dispatchTouchEvent(e);
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus&&controls!=null)controls.pause();
        if(!focus&&game!=null)game.pause();
    }
    @Override protected void onPause() {
        if(game!=null)game.pause();
        ui.pause();
        paused=android.os.SystemClock.elapsedRealtime(); resumed=false; trailerRequest++;
        if(frames!=null)frames.stop();
        artwork.pause(true);
        controls.pause();
        if(remote!=null)remote.pause();
        super.onPause();
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(focus!=null&&focus.measure)android.util.Log.i("SchleimLoad","trim="+level);
        if(level==TRIM_MEMORY_UI_HIDDEN){
            // Normal when another app opens. Keep what the way back shows first.
            if(posters!=null)posters.background(!focus.hasCards());
            if(artwork!=null)artwork.trim();
            if(detailLayer!=null)detailLayer.trim();
            if(shared!=null)shared.trim();
            if(media!=null)media.trimMemory(level);
            return;
        }
        if(level==TRIM_MEMORY_RUNNING_LOW||level==TRIM_MEMORY_RUNNING_CRITICAL){
            lowUntil=android.os.SystemClock.uptimeMillis()+8000;
            if(frames!=null)frames.memory();
        }
        if(shared!=null&&level>=TRIM_MEMORY_RUNNING_LOW)shared.trim();
        if(posters!=null&&level>=TRIM_MEMORY_RUNNING_LOW)posters.trim(level!=TRIM_MEMORY_RUNNING_LOW);
        if(artwork!=null&&level>=TRIM_MEMORY_RUNNING_LOW)artwork.trim();
        if(detailLayer!=null&&level>=TRIM_MEMORY_RUNNING_LOW)detailLayer.trim();
        if(page!=null&&level>=TRIM_MEMORY_RUNNING_LOW)page.trim();
        if(media!=null)media.trimMemory(level);
        if(ready&&level>=TRIM_MEMORY_RUNNING_LOW)ui.trim(level<TRIM_MEMORY_UI_HIDDEN);
    }
    @Override public void onLowMemory(){super.onLowMemory();onTrimMemory(TRIM_MEMORY_COMPLETE);}
    @Override protected void onDestroy() {
        NavigationMetrics.stop(getWindow());
        if(page!=null)page.destroy();
        if(detailLayer!=null)detailLayer.destroy();
        if(frames!=null)frames.destroy();
        artwork.destroy();
        posters.destroy();
        if(observing)getSystemService(AudioManager.class).unregisterAudioDeviceCallback(display);
        if(remote!=null)remote.control("stop");
        page.removeCallbacks(refreshPackages);
        ui.pause();
        controls.pause();backups.control("cancel");
        search.set(null);
        queryVersion.incrementAndGet();
        indexPool.execute(index::close);
        indexPool.shutdown();rankingPool.shutdownNow();
        browsePool.shutdownNow();searchPool.shutdownNow();trailerPool.shutdownNow();
        if(observing)unregisterReceiver(changes);
        ready=false;
        if(sounds!=null)sounds.release();
        super.onDestroy();
    }
}
