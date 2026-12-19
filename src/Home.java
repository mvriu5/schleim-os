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
import android.webkit.*;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.util.*;
import org.json.*;

public class Home extends Activity {
    private WebView screen;
    private GridFocus focus;
    private FrameMonitor frames;
    private void startFrames(){
        if(!ready||!resumed||hdmiLost)return;
        if(frames==null)frames=new FrameMonitor(getWindow(),(pressure,thermal)->{
            if(!resumed||!ready||hdmiLost||isDestroyed())return;
            screen.evaluateJavascript("Quality.sample("+pressure+","+thermal+")",focus.measure?
                result->android.util.Log.i("SchleimQuality","load="+pressure+" heat="+thermal+" effective="+result):null);
        });
        frames.start();
    }
    private PosterRow posters;
    private ArtworkLayer artwork;
    private volatile String initialHome,initialScope;
    private volatile long initialVersion;
    private void primeHome(){
        long stamp=media.catalogVersion();
        browsePool.execute(()->{
            try{
                JSONArray services=new JSONObject(getPreferences(0).getString("library","{}")).optJSONArray("services");
                if(services==null)services=new JSONArray();
                String[] ids=new String[services.length()];
                for(int i=0;i<ids.length;i++)ids[i]=services.getString(i);
                initialScope=services.toString();
                initialVersion=stamp;
                initialHome=media.getCatalog("home",ids,72*3600000L);
            }catch(Exception ignored){}
        });
    }
    private static final String DEFAULT_RENDERER="view";
    private volatile boolean nativePosters;
    private volatile boolean nativeGrid;
    private void renderer(Intent intent){
        String mode=intent.getStringExtra("posterRenderer");
        posters.mode(mode==null?DEFAULT_RENDERER:mode);
        nativePosters=posters.enabled();
        nativeGrid=posters.gridEnabled();
        if(ready)screen.evaluateJavascript("GridFocus.renderer("+nativePosters+")",null);
    }
    // Publish complete scans atomically. App launches and offer lookup never wait on PackageManager.
    private volatile Map<String,Intent> targets = Collections.emptyMap();
    private boolean ready, resumed;
    private long startedAt;
    private volatile String navigation;
    private void inputReady(){
        if(ready||isDestroyed())return;
        ready=true;
        logReady("cold",startedAt);
        screen.postDelayed(()->{
            if(isDestroyed())return;
            if(sounds==null)prepareSounds();
        },350);
        screen.postDelayed(()->{if(!isDestroyed())media.warmImages();},2500);
        // The cold WebView layout is a one-off cost, not sustained scroll load.
        screen.postDelayed(this::startFrames,1200);
        if((dirty||appsUpdated)&&resumed)screen.post(refreshPackages);
        if(hdmiLost||!resumed)screen.evaluateJavascript("Ambient.pause();Cinema.stop()",null);
    }
    private void logReady(String kind,long since){
        android.util.Log.i("SchleimStart",kind+" input "+(android.os.SystemClock.elapsedRealtime()-since)+" ms");
    }
    // Recommendations can request all four categories together. A slow trailer lookup
    // must not hold up the catalogue or a new search. Release idle workers on the stick.
    private static ExecutorService workers(int count) {
        ThreadPoolExecutor threads=new ThreadPoolExecutor(count,count,20,TimeUnit.SECONDS,new LinkedBlockingQueue<>());
        threads.allowCoreThreadTimeOut(true);
        return threads;
    }
    private final ExecutorService browsePool=workers(4), searchPool=workers(2), trailerPool=workers(2);
    private final ExecutorService indexPool=workers(1);
    private CatalogIndex index;
    private volatile String indexEngine="";
    private final java.util.concurrent.atomic.AtomicInteger queryVersion=new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.regex.Pattern VIDEO_ID=java.util.regex.Pattern.compile("[A-Za-z0-9_-]{11}");
    private final AtomicReference<Catalog.Search> search=new AtomicReference<>();
    private volatile int trailerRequest;
    private volatile int previewRequest, searches, trailers;
    private volatile boolean lite, autoVideo, clickSounds, highContrast;
    private MediaCache media;
    private BackupManager backups;
    private Controls controls;
    private TrailerPreview player;
    private volatile Remote remote;
    private volatile SoundPool sounds;
    private int tick,confirm;
    private long paused;
    private volatile boolean dirty=true, appsUpdated;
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
            if(frames!=null)frames.stop();
            focus.clear();
            invalidatePreview();
            js("Ambient.pause();Cinema.stop()");
        }
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices) {
            if (isDestroyed() || !hdmiLost || !hdmi(devices)) return;
            hdmiLost = false;
            startFrames();
            // Return to the visible interface without pulling other apps out of playback.
            js("Ambient.resume();Ambient.activity();time()");
        }
    };
    private final Runnable refreshPackages=()->{
        if((dirty||appsUpdated)&&ready&&resumed&&!isDestroyed())screen.evaluateJavascript("refresh()",null);
    };
    private final BroadcastReceiver changes = new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent intent) {
            dirty=true;
            if(ready && resumed){
                screen.removeCallbacks(refreshPackages);
                screen.postDelayed(refreshPackages,200);
            }
        }
    };

    @Override public void onCreate(Bundle state) {
        startedAt=android.os.SystemClock.elapsedRealtime();
        super.onCreate(state);
        if(state!=null)navigation=state.getString("navigation");
        Bridge bridge=new Bridge();
        media=new MediaCache(getCacheDir());
        bridge.scheduleScan();
        primeHome();
        // Package discovery and the catalogue index can run while Chromium starts.
        WebView.setWebContentsDebuggingEnabled(false);
        screen=new WebView(this);
        index=new CatalogIndex(getCacheDir());
        readOptions(getPreferences(0).getString("config","{}"));
        player=new TrailerPreview(this);
        artwork=new ArtworkLayer(this,media,script->{
            if(!isDestroyed())screen.evaluateJavascript(script,null);
        });
        posters=new PosterRow(this,media,artwork,bridge::artwork,id->{
            focus.invalidate();
            if(ready&&resumed&&!isDestroyed())screen.evaluateJavascript("GridFocus.ready("+id+")",null);
        });
        renderer(getIntent());
        focus=new GridFocus(this,posters);
        focus.measure=getIntent().getBooleanExtra("measureFocus",false);
        controls=new Controls(focus::active,(code,text)->{
            if(!ready||!resumed)return;
            if(text!=null){
                screen.evaluateJavascript("physicalText("+JSONObject.quote(text)+")",null);
                return;
            }
            // No synchronous WebView -> Java round-trip for every remote repeat.
            String move=focus.move(code);
            screen.evaluateJavascript(move!=null?move:"key("+code+",true)",null);
            if(clickSounds)bridge.click(code==KeyEvent.KEYCODE_DPAD_CENTER);
        });
        backups=new BackupManager(getPreferences(0),()->runOnUiThread(()->{
            if(isDestroyed())return;
            if(remote!=null)remote.control("stop");
            invalidatePreview();
            readOptions(getPreferences(0).getString("config","{}"));
            initialHome=null;
            ready=false;
            if(frames!=null)frames.stop();
            focus.clear();
            navigation=null;
            startedAt=android.os.SystemClock.elapsedRealtime();
            screen.reload();
            Toast.makeText(this,"Sicherung wiederhergestellt",Toast.LENGTH_LONG).show();
        }));
        IntentFilter filter=new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(changes,filter);
        screen.setBackgroundColor(Color.TRANSPARENT);
        WebSettings settings = screen.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setGeolocationEnabled(false);
        CookieManager.getInstance().setAcceptCookie(false);
        settings.setJavaScriptEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        screen.addJavascriptInterface(bridge, "Stick");
        screen.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u=request.getUrl();
                if("appicons.invalid".equals(u.getHost()))return bridge.artwork(u.getLastPathSegment());
                if(u.toString().startsWith("file:///android_asset/"))return null;
                if("https".equals(u.getScheme())&&"images.justwatch.com".equals(u.getHost()))return media.image(u);
                return new WebResourceResponse("text/plain","UTF-8",null);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { return true; }
        });
        android.widget.FrameLayout surface=new android.widget.FrameLayout(this);
        surface.addView(artwork);
        surface.addView(screen);
        surface.addView(posters);
        surface.addView(focus);
        setContentView(surface);
        screen.loadUrl("file:///android_asset/index.html");
        getSystemService(AudioManager.class).registerAudioDeviceCallback(display,null);
    }

    private void prepareSounds(){
        sounds=new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        tick=sounds.load(this,getResources().getIdentifier("tick","raw",getPackageName()),1);
        confirm=sounds.load(this,getResources().getIdentifier("confirm","raw",getPackageName()),1);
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

    private void readOptions(String json){
        try {
            JSONObject c=new JSONObject(json);
            lite=c.optBoolean("lite",false)||"eco".equals(c.optString("profile"));
            clickSounds=c.optBoolean("clicks",true);
            highContrast=c.optBoolean("contrast",false);
            media.setLite(lite);
            autoVideo=!lite&&c.optBoolean("motion",true)&&"trailer".equals(c.optString("cinema"));
        }catch(JSONException bad){autoVideo=false;}
    }
    private void invalidatePreview(){previewRequest++;player.stop();}
    private void js(String script){
        runOnUiThread(()->{if(resumed&&ready&&!isDestroyed())screen.evaluateJavascript(script,null);});
    }
    public class Bridge {
        @JavascriptInterface public boolean nativePosters(){return nativePosters;}
        @JavascriptInterface public String homeSnapshot(String filters){
            String data=initialHome;
            initialHome=null;
            boolean hit=data!=null&&initialVersion==media.catalogVersion()&&initialScope.equals(filters);
            if(focus.measure)android.util.Log.i("SchleimStart","snapshot="+hit);
            return hit?data:"[]";
        }
        @JavascriptInterface public void rememberHome(String filters,String json){
            if(json==null||json.length()>65536||filters==null||filters.length()>512)return;
            long stamp=media.catalogVersion();
            indexPool.execute(()->{
                try{media.putCatalog("home",parseFilters(filters),json,stamp);}catch(JSONException ignored){}
            });
        }
        @JavascriptInterface public void homeImages(int id,String urls){
            if(urls==null||urls.length()>6144)return;
            try{
                JSONArray list=new JSONArray(urls);
                runOnUiThread(()->{if(!isDestroyed()&&nativeGrid)artwork.home(id,list);});
            }catch(JSONException ignored){}
        }
        @JavascriptInterface public void scene(int id,String url,boolean motion){
            if(url==null||url.length()>1024)return;
            runOnUiThread(()->{if(!isDestroyed())artwork.backdrop(id,url,motion);});
        }
        @JavascriptInterface public void pressure(boolean high){
            runOnUiThread(()->{if(!isDestroyed())posters.pressure(high);});
        }
        @JavascriptInterface public void anticipate(String url){
            if(lite||url==null||url.length()>1024||!url.startsWith("https://images.justwatch.com/backdrop/"))return;
            posters.anticipate(url);
        }
        @JavascriptInterface public boolean nativePosterGrid(){return nativeGrid;}
        @JavascriptInterface public void warmGrid(String data){
            if(data==null||data.length()>65536)return;
            runOnUiThread(()->{
                if(resumed&&!hdmiLost&&!isDestroyed()&&nativeGrid&&!lite&&!focus.active())posters.warm(data);
            });
        }
        @JavascriptInterface public void gridWindow(int id,int start,int first,String data,boolean warm){
            if(data==null||data.length()>196608||start<0||first<start||first-start>15)return;
            runOnUiThread(()->{
                if(resumed&&!hdmiLost&&!isDestroyed()&&nativeGrid&&focus.hasCards())
                    posters.window(id,start,first,data,lite,warm,focus.measure);
            });
        }
        @JavascriptInterface public void posterRow(int id,int first,String data){
            runOnUiThread(()->{
                if(resumed&&!hdmiLost&&!isDestroyed()&&nativePosters)posters.load(id,first,data,lite);
            });
        }
        @JavascriptInterface public void gridFocus(int grid,int selected,int count,boolean motion,
                float x,float y,float width,float height,float dx,float dy,float radius){
            runOnUiThread(()->{
                if(!isDestroyed()&&resumed&&!hdmiLost){
                    // Reuse the frosted WebView background while Android draws
                    // the cursor and cards above it. Release it on grid exit.
                    screen.setLayerType(nativeGrid&&grid>0&&grid!=GridNavigation.SETTINGS?
                        View.LAYER_TYPE_HARDWARE:View.LAYER_TYPE_NONE,null);
                    focus.bind(screen,grid,selected,count,motion,highContrast,x,y,width,height,dx,dy,radius);
                }else focus.clear();
            });
        }
        @JavascriptInterface public void inputReady(){runOnUiThread(Home.this::inputReady);}
        @JavascriptInterface public String takeNavigation(){
            String saved=navigation;
            navigation=null;
            return saved;
        }
        @JavascriptInterface public void rememberNavigation(String value){
            if(value!=null&&value.length()<2048)navigation=value;
        }
        @JavascriptInterface public String deviceInfo(){
            return DeviceInfo.read(Home.this);
        }
        @JavascriptInterface public void toggleHomeReturn(){
            HomeReturn.toggle(Home.this);
        }
        @JavascriptInterface public void openSetting(String name){
            runOnUiThread(()->{if(resumed)SettingsLinks.openLeaf(Home.this,name);});
        }
        private WebResourceResponse artwork(String id){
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
                return new WebResourceResponse("image/png",null,new ByteArrayInputStream(bytes));
            }catch(Exception ignored){}
            return new WebResourceResponse("text/plain","UTF-8",null);
        }
        @JavascriptInterface public void click(boolean ok) {
            SoundPool pool=sounds;
            if(pool!=null)pool.play(ok?confirm:tick,0.42f,0.42f,1,0,1.0f);
        }
        @JavascriptInterface public synchronized String remote(String action) {
            if(remote==null && !"pair".equals(action))return "{}";
            try{
                if(remote==null)remote=new Remote(getAssets().open("remote.html"),(key,text)->{
                    js("phoneInput("+key+","+(text==null?"null":JSONObject.quote(text))+")");
                },new Remote.Files(){
                    public byte[] backup(){return backups.download();}
                    public boolean restore(byte[] data){
                        if(!backups.upload(data))return false;
                        js("restoreFromPhone()");
                        return true;
                    }
                    public String check(byte[] data){
                        String status=UpdateCheck.verify(Home.this,data);
                        js("Safety.notice("+JSONObject.quote(status)+")");
                        return status;
                    }
                });
                if("stop".equals(action))backups.control("cancel");
                return remote.control(action);
            }catch(Exception e){return "{\"error\":true}";}
        }
        @JavascriptInterface public String safety(String action){
            try{
                boolean paired=remote!=null&&new JSONObject(remote.control("status")).optBoolean("paired");
                if("clear".equals(action)){
                    media.clear();
                    queryVersion.incrementAndGet();
                    indexPool.execute(index::clear);
                    runOnUiThread(posters::trim);
                    js("Library.trim()");
                }
                if(!"export".equals(action)||paired)backups.control(action);
                JSONObject stats=new JSONObject(media.stats()).put("indexEngine",indexEngine), backup=backups.status();
                for(String k:new String[]{"state","code","error"})stats.put(k,backup.optString(k));
                return stats.put("lite",lite).put("paired",paired).put("searches",searches).put("trailers",trailers).toString();
            }catch(Exception e){return "{\"state\":\"error\",\"error\":\"Status nicht verfügbar\"}";}
        }
        @JavascriptInterface public void stopPreview(){
            previewRequest++;
            runOnUiThread(()->player.stop());
        }
        @JavascriptInterface public boolean preview(String video,String imdb,boolean series){
            if(!autoVideo||hdmiLost||video==null||imdb==null)return false;
            final int seq=++previewRequest;
            trailers++;
            boolean direct=VIDEO_ID.matcher(video).matches();
            Runnable previewTask=()->{
                if(seq!=previewRequest||!autoVideo||hdmiLost)return;
                String found=video;
                if(!direct){
                    try{found=Catalog.trailer(imdb,series);}catch(Exception unavailable){found="";}
                }
                final String id=found;
                runOnUiThread(()->{
                    if(isDestroyed()||!resumed||!autoVideo||seq!=previewRequest)return;
                    if(VIDEO_ID.matcher(id).matches())player.show(id,()->{
                        if(seq==previewRequest)js("Cinema.unavailable()");
                    });
                    else js("Cinema.unavailable()");
                });
            };
            if(direct)previewTask.run();
            else trailerPool.execute(previewTask);
            return true;
        }
        @JavascriptInterface public String readLibrary(){return getPreferences(0).getString("library","{}");}
        @JavascriptInterface public void saveLibrary(String json){getPreferences(0).edit().putString("library",json).apply();}
        @JavascriptInterface public void cancelSearch(){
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
        @JavascriptInterface public void localTitles(String term,String filters,int id){
            if(term==null||term.length()<2||term.length()>64||filters==null||filters.length()>512)return;
            int version=queryVersion.incrementAndGet();
            indexPool.execute(()->{
                if(version!=queryVersion.get())return;
                try{
                    String data=index.find(CatalogIndex.scope(parseFilters(filters)),term,true);
                    if("[]".equals(data))return;
                    String script="SearchUI.indexed("+id+","+JSONObject.quote(filters)+","+JSONObject.quote(data)+")";
                    runOnUiThread(()->{
                        if(!isDestroyed()&&ready&&version==queryVersion.get())screen.evaluateJavascript(script,null);
                    });
                }catch(Exception unavailable){android.util.Log.w("SchleimCatalog","Local search unavailable");}
            });
        }
        @JavascriptInterface public void search(String term,int id) {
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
        @JavascriptInterface public void browse(String category,String filters,int id) {
            if(category==null||!category.matches("popular|new|movies|shows")||filters==null||filters.length()>512)return;
            final long version=media.catalogVersion();
            browsePool.execute(()->{
                boolean provisional=false;
                try {
                    String[] codes=parseFilters(filters);
                    String data=media.getCatalog(category,codes,lite?3600000:900000);
                    if(data==null){
                        String previous=media.getCatalog(category,codes,72*3600000L);
                        if(previous!=null && previous.length()>2){
                            deliver("Library",id,upgrade(previous),true,null);
                            provisional=true;
                        }
                        data=Catalog.browse(codes,category);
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
                    if(provisional&&"popular".equals(category))js("Safety.notice('Offline · Gespeicherter Katalog')");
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
            final String script=view+".result("+id+","+JSONObject.quote(json)+","+provisional+")";
            runOnUiThread(()->{
                if(isDestroyed() || (job!=null && !search.compareAndSet(job,null)))return;
                screen.evaluateJavascript(script,null);
            });
        }
        @JavascriptInterface public void cancelTrailer(){trailerRequest++;}
        @JavascriptInterface public void trailer(String imdbId,boolean series,String videoId,String title) {
            trailers++;stopPreview();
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
                        try{startActivity(view.setPackage("com.phlox.tvwebbrowser.gecko"));}
                        catch(RuntimeException missing){Toast.makeText(Home.this,"YouTube nicht verfügbar",Toast.LENGTH_SHORT).show();}
                    }
                });
            };
            if(direct)trailerTask.run();
            else trailerPool.execute(trailerTask);
        }
        @JavascriptInterface public void openOffer(String url,String name,String title) {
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
        @JavascriptInterface public void shortcut(String action) {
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
        @JavascriptInterface public String read() { return getPreferences(0).getString("config","{}"); }
        @JavascriptInterface public void save(String value) { readOptions(value);getPreferences(0).edit().putString("config",value).apply(); }
        private final java.util.concurrent.atomic.AtomicBoolean scanning=new java.util.concurrent.atomic.AtomicBoolean();
        private volatile String snapshot="[]";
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
                    appsUpdated=true;
                    if(!snapshot.equals(saved))media.putCatalog("apps",null,snapshot,stamp);
                } catch(RuntimeException unavailable) {
                    // Retain the last complete snapshot if PackageManager is restarting.
                } finally {
                    scanning.set(false);
                    runOnUiThread(refreshPackages);
                }
            });
        }
        @JavascriptInterface public String apps() {
            // Never make the WebView wait for the package manager on a cold boot.
            scheduleScan();
            appsUpdated=false;
            return snapshot;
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
        @JavascriptInterface public void launch(String id) {
            final Intent target = targets.get(id);
            runOnUiThread(() -> {
                try { startActivity(target); }
                catch(RuntimeException ex) { Toast.makeText(Home.this,"App konnte nicht geöffnet werden",Toast.LENGTH_SHORT).show(); }
            });
        }
        @JavascriptInterface public void amazonHome(){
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
        if(intent.hasExtra("posterRenderer"))renderer(intent);
        focus.measure=intent.getBooleanExtra("measureFocus",false);
        if(ready && Intent.ACTION_MAIN.equals(intent.getAction()) && intent.hasCategory(Intent.CATEGORY_HOME)){
            HomeReturn.arrived();
            screen.evaluateJavascript("returnHome()",null);
        }
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString("navigation",navigation);
    }
    @Override protected void onResume() {
        super.onResume();
        long now=android.os.SystemClock.elapsedRealtime();
        boolean returning=HomeReturn.arrived();
        if(returning&&!ready)navigation=null;
        resumed=true;
        artwork.pause(false);
        startFrames();
        if(remote!=null)remote.resume();
        if(ready){
            boolean rotate=now-paused>60000;
            screen.evaluateJavascript("resumeHome("+returning+","+hdmiLost+","+
                (dirty||appsUpdated)+","+rotate+")",result->logReady("warm",now));
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if(!ready&&(e.getKeyCode()==KeyEvent.KEYCODE_BACK||e.getKeyCode()==KeyEvent.KEYCODE_ESCAPE))return true;
        return (ready&&controls.key(e))||super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){if(ready&&resumed)screen.evaluateJavascript("key(4)",null);}
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e){
        return (ready&&controls.motion(e))||super.dispatchGenericMotionEvent(e);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        return (ready&&controls.touch(e))||super.dispatchTouchEvent(e);
    }
    @Override public void onWindowFocusChanged(boolean focus){
        super.onWindowFocusChanged(focus);
        if(!focus&&controls!=null)controls.pause();
    }
    @Override protected void onPause() {
        screen.setLayerType(View.LAYER_TYPE_NONE,null);
        paused=android.os.SystemClock.elapsedRealtime(); resumed=false; trailerRequest++;
        if(frames!=null)frames.stop();
        artwork.pause(true);
        if(!focus.hasCards())posters.reset();
        focus.clear();
        controls.pause();invalidatePreview();
        if(ready)screen.evaluateJavascript("rememberNavigation();Ambient.pause();Cinema.stop()",null);
        if(remote!=null)remote.pause();
        super.onPause();
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(frames!=null&&(level==TRIM_MEMORY_RUNNING_LOW||level==TRIM_MEMORY_RUNNING_CRITICAL))frames.memory();
        if(posters!=null&&level>=TRIM_MEMORY_RUNNING_LOW)posters.trim(level!=TRIM_MEMORY_RUNNING_LOW);
        if(artwork!=null&&level>=TRIM_MEMORY_RUNNING_LOW)artwork.trim();
        if(media!=null)media.trimMemory(level);
        if(ready && level>=TRIM_MEMORY_RUNNING_LOW)
            screen.evaluateJavascript(level>=TRIM_MEMORY_BACKGROUND||level==TRIM_MEMORY_RUNNING_CRITICAL?
                "Library.trim()":"SearchUI.trim();Details.trim()",null);
    }
    @Override protected void onDestroy() {
        if(frames!=null)frames.destroy();
        artwork.destroy();
        posters.destroy();
        getSystemService(AudioManager.class).unregisterAudioDeviceCallback(display);
        if(remote!=null)remote.control("stop");
        screen.removeCallbacks(refreshPackages);
        controls.pause();invalidatePreview();backups.control("cancel");
        search.set(null);
        queryVersion.incrementAndGet();
        indexPool.execute(index::close);
        indexPool.shutdown();
        browsePool.shutdownNow();searchPool.shutdownNow();trailerPool.shutdownNow();
        unregisterReceiver(changes);screen.destroy();
        if(sounds!=null)sounds.release();
        super.onDestroy();
    }
}
