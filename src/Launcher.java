package de.schleimos.tv;

import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.Toast;
import org.json.*;
import java.util.*;
import java.text.SimpleDateFormat;
import static de.schleimos.tv.GridNavigation.*;

/** Single UI-thread owner of selection, back stack and catalogue revisions. */
final class Launcher {
    static JSONObject obj(Object... pairs){
        JSONObject result=new JSONObject();
        for(int i=0;i<pairs.length;i+=2)put(result,(String)pairs[i],pairs[i+1]);
        return result;
    }
    static void put(JSONObject target,String key,Object value){
        try{target.put(key,value);}catch(JSONException bad){throw new IllegalArgumentException(bad);}
    }
    static JSONObject parse(String s){
        try{return new JSONObject(s);}catch(JSONException invalid){return new JSONObject();}
    }
    static JSONArray array(JSONObject o,String key){
        JSONArray a=o.optJSONArray(key);
        if(a==null){a=new JSONArray();put(o,key,a);}
        return a;
    }
    static JSONArray arr(Object... values){return new JSONArray(Arrays.asList(values));}
    static int find(JSONArray a,String key){
        for(int i=0;i<a.length();i++)if(key.equals(a.optString(i)))return i;
        return -1;
    }
    static int limit(int x,int n){return Math.max(0,Math.min(x,n-1));}
    static String join(String... values){
        StringBuilder out=new StringBuilder();
        for(String v:values)if(!v.isEmpty()){if(out.length()>0)out.append("   ·   ");out.append(v);}
        return out.toString();
    }
    private static String key(JSONObject o){
        return o.optString("id",o.optString("type")+"|"+o.optString("title")+"|"+o.optString("year"));
    }
    private static int index(JSONArray a,String key){
        for(int i=0;i<a.length();i++)if(key.equals(key(a.optJSONObject(i))))return i;
        return -1;
    }
    private static final String[] CATEGORIES={"popular","new","movies","shows","saved","personal","services","search","recent","new"};
    static final String[] TABS={"Entdecken","Neu","Filme","Serien","Merkliste","Für dich","Meine Dienste","Suche","Verlauf","Neu bei mir"};
    static final String[] CODES={"nfx","prv","dnp","wow","atv","pmp","hbo","rtl","joy","ard","zdf","crn","mgn","mubi","ytp"};
    static final String[] SERVICES={"Netflix","Prime Video","Disney+","WOW","Apple TV+","Paramount+","HBO Max","RTL+","Joyn","ARD","ZDF","Crunchyroll","MagentaTV","MUBI","YouTube Premium"};
    // The logo is the wraparound target immediately left of the first button.
    static final String[] HOME={"Suche","Merkliste","Apps","Cast","Einstellungen","Slime Merge"};
    static final String[] APP={"Startseite","Browser","Appstore","Einstellungen","Slime Merge"};
    static final String[] ORDER={"Netflix","Prime Video","YouTube","Disney+","Spotify","ARD Mediathek","ZDF","Joyn","Plex","Silk","Twitch","WOW"};
    final Home host;
    final Home.Bridge bridge;
    final NativePage page;
    final ArtworkLayer art;
    final DetailLayer detail;
    final PosterRow posters;
    final GridFocus focus;
    final SharedPoster shared;
    final JSONObject cfg,library,scores;
    final JSONArray services,seen,watch;
    final List<JSONObject> all=new ArrayList<>();
    private final Map<String,JSONArray> catalog=new LinkedHashMap<>();
    private final Map<Integer,String> requests=new HashMap<>();
    private final int[] positions=new int[TABS.length];
    private final Deque<Title> history=new ArrayDeque<>();
    private final Panels panels;
    private JSONArray apps=new JSONArray(),titles=new JSONArray(),results=new JSONArray(),list=new JSONArray();
    private JSONArray bound,homeBar,appBar,recent;
    private int windowStart,windowEnd,refreshIndex,heat;
    private long refreshAt;
    private boolean recentDirty;
    private final Runnable persistRecent=this::writeRecent;
    private void writeRecent(){
        if(!recentDirty)return;
        host.getPreferences(0).edit().putString("recent",recent.toString()).apply();
        recentDirty=false;
    }
    private boolean searchTab;
    private int tab,appIndex,index,nav=-1,hero,session,serial,gridKind,top=-1,queryId,scene,pressure;
    private boolean running,browsing,online,failed,keyboard,numbers,lower;
    private String screen="home",returnTo="home",query="",lastImage="",restoreApp="";
    private int ky,kx;
    private Title title;
    private static final class Title {
        final JSONObject item;
        JSONArray offers,similar;
        int y=1,x,provider,related,star,scroll;
        String sheet="",copy="";
        Title(JSONObject item){this.item=item;}
    }
    Launcher(Home host,Home.Bridge bridge,NativePage page,ArtworkLayer art,DetailLayer detail,PosterRow posters,GridFocus focus,SharedPoster shared){
        this.host=host;this.shared=shared;this.bridge=bridge;this.page=page;this.art=art;this.detail=detail;this.posters=posters;this.focus=focus;
        cfg=parse(bridge.read());library=parse(bridge.readLibrary());
        scores=library.optJSONObject("scores")==null?obj():library.optJSONObject("scores");
        put(library,"scores",scores);
        services=array(library,"services");seen=array(library,"seen");watch=array(library,"watch");
        panels=new Panels(this);
        page.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_UP)tap(e.getX()*1280/v.getWidth(),e.getY()*720/v.getHeight());
            return true;
        });
    }
    void start(Bundle state){
        rotate();
        if(state!=null)resumeSession(parse(state.getString("session","{}")),state.getString("query",""));
        else if(!host.homeRequested()){
            // After process loss without a saved activity. Only a recent visit of this boot counts.
            JSONObject last=parse(host.getPreferences(0).getString("session","{}"));
            long age=android.os.SystemClock.elapsedRealtime()-last.optLong("up");
            long drift=System.currentTimeMillis()-last.optLong("at")-age;
            if(age>=0&&age<SESSION_MS&&Math.abs(drift)<120000)resumeSession(last,"");
        }
        load();
        if(!wantedQuery.isEmpty()){
            boolean keys=keyboard;
            String back=returnTo;
            search(wantedQuery);
            returnTo=back;wantedGrid=!keys;
        }
    }
    static final int SESSION=1;
    private static final long SESSION_MS=1800000;
    // Set until the first key: late catalogue data may still move the cursor to the saved title.
    private boolean restoring,wantedGrid;
    private String wantedQuery="";
    private final String[] wantedIds=new String[TABS.length];
    /** Compact and versioned. The typed search term is left out and only kept by Android itself. */
    JSONObject session(){
        JSONObject s=obj("v",SESSION,"at",System.currentTimeMillis(),"up",android.os.SystemClock.elapsedRealtime(),
            "screen",screen.equals("saver")?beforeSaver:screen,"tab",tab,"browsing",browsing,"searchTab",searchTab,
            "nav",nav,"hero",hero,"keyboard",keyboard,"prior",prior,"returnTo",returnTo);
        put(s,"positions",new JSONArray(positions.length>0?box(positions):new ArrayList<>()));
        JSONObject film=screen.equals("search")||title!=null&&prior.equals("search")?results.optJSONObject(index):list.optJSONObject(positions[tab]);
        if(film!=null)put(s,"film",key(film));
        if(apps.length()>0)put(s,"app",apps.optJSONObject(appIndex).optString("id"));
        else if(!restoreApp.isEmpty())put(s,"app",restoreApp);
        if(title!=null)put(s,"title",obj("item",title.item,"y",Math.min(2,title.y),"x",title.x,"provider",title.provider));
        return s;
    }
    private static List<Integer> box(int[] values){
        List<Integer> out=new ArrayList<>();
        for(int v:values)out.add(v);
        return out;
    }
    private void resumeSession(JSONObject s,String term){
        if(s.optInt("v")!=SESSION)return;
        String saved=s.optString("screen","home");
        tab=limit(s.optInt("tab"),TABS.length);if(tab==7)tab=0;
        JSONArray at=s.optJSONArray("positions");
        if(at!=null)for(int i=0;i<Math.min(at.length(),positions.length);i++)positions[i]=Math.max(0,at.optInt(i));
        index=positions[tab];
        restoreApp=s.optString("app");
        browsing=s.optBoolean("browsing");searchTab=s.optBoolean("searchTab")&&!browsing;
        hero=limit(s.optInt("hero"),2);
        prior=place(s.optString("prior"),term);returnTo=place(s.optString("returnTo"),"");
        nav=Math.max(-1,Math.min(s.optInt("nav",-1),saved.equals("apps")?APP.length-1:HOME.length-1));
        restoring=true;
        wantedIds[tab]=s.optString("film");
        JSONObject open=s.optJSONObject("title"),item=open==null?null:open.optJSONObject("item");
        if(saved.equals("details")&&item!=null){
            title=new Title(item);title.offers=offers(item);
            title.y=limit(open.optInt("y",1),title.offers.length()>0?3:2);title.x=Math.max(0,open.optInt("x"));
            title.provider=limit(open.optInt("provider"),title.offers.length());
            screen="details";
        }else screen=place(saved,term);
        if(!term.isEmpty()&&(screen.equals("search")||prior.equals("search")&&screen.equals("details"))){
            keyboard=s.optBoolean("keyboard",true);
            if(screen.equals("search"))wantedQuery=term;else prior="shelf";
        }
        // The picture size follows the page, which has no width yet.
        if(screen.equals("details"))page.post(()->{if(title!=null&&screen.equals("details"))showTitle();});
    }
    // Pages that need data which was not kept fall back to the nearest one above them.
    private static String place(String name,String term){
        if(name.equals("apps")||name.equals("shelf"))return name;
        return name.equals("search")&&!term.isEmpty()?name:"home";
    }
    // Follow the saved title by its id. A changed catalogue keeps the nearest position.
    private int restored(int at,JSONArray items){
        String id=wantedIds[at];
        if(restoring&&id!=null&&!id.isEmpty()){
            int found=index(items,id);
            if(found>=0){positions[at]=found;return found;}
        }
        return limit(positions[at],items.length());
    }
    // A short preview would show the wrong row for a moment when a deeper one is wanted.
    private boolean tooShort(JSONArray items,boolean interim){
        return restoring&&interim&&browsing&&positions[tab]>=items.length();
    }
    private void rotate(){
        scene=(cfg.optInt("scene",0)+1+new Random().nextInt(4))%5;
        put(cfg,"scene",scene);saveConfig();
    }
    void save(Bundle state){
        state.putString("session",session().toString());
        state.putString("query",screen.equals("search")||screen.equals("details")&&prior.equals("search")?query:"");
    }
    void pause(){
        page.removeCallbacks(rowBackdrop);
        similarTicket++;running=false;page.orbit(false,false);
        page.removeCallbacks(persistRecent);writeRecent();
        lastImage="";page.removeCallbacks(idle);page.removeCallbacks(tick);page.removeCallbacks(cycle);
        page.settle();shared.finish();Motion.stop();
        host.getPreferences(0).edit().putString("session",session().toString()).apply();
        page.removeCallbacks(loadSearch);page.removeCallbacks(preload);
        panels.pause();bridge.cancelTrailer();
    }
    void resume(boolean returning,boolean rotate){
        running=true;page.orbit(true,orbiting());
        if(rotate)rotate();
        if(returning)home();
        else render();
        activity();
    }
    void home(){goHome();render();}
    private void goHome(){
        if(title!=null)detail.show(0,"");
        restoring=false;
        panels.close();history.clear();title=null;nav=-1;hero=0;
        bridge.cancelSearch();screen="home";
    }
    void saveConfig(){
        bridge.save(cfg.toString());quality(pressure,heat);
    }
    void quality(int load,int thermal){
        String mode=cfg.optString("profile","balanced");
        if(focus.measure&&(pressure!=load||heat!=thermal))
            android.util.Log.i("SchleimLoad","level="+load+" thermal="+thermal+" low="+host.lowMemory());
        pressure=load;heat=thermal;
        int n=Math.max(thermal,"balanced".equals(mode)?load:"ultra".equals(mode)?0:3);
        // One scale for everything that moves: 0 full, 1 optimized, 2 short, 3 immediate.
        Motion.level(Motion.quality(cfg.optString("motionStyle","adaptive"),cfg.optBoolean("motion",true),n,thermal));
        motion=Motion.on();
        lite=cfg.optBoolean("lite")||mode.equals("eco");
        // Saving data also means loading less in advance.
        posters.plan.configure(lite?"saver":cfg.optString("preload","auto"),n,host.lowMemory());
        focus.motion(motion);
        page.orbit(running,orbiting());
        posters.pressure(lite||n>=2||mode.equals("performance"),!lite&&mode.equals("balanced")&&thermal==0);
        schedule();
    }
    boolean motion=true,lite;
    private boolean calm(){return Motion.level()==0&&!lite&&pressure==0&&heat==0;}
    private boolean orbiting(){return motion&&!lite&&pressure==0&&heat==0;}
    String motionStyle(){return cfg.optBoolean("motion",true)?cfg.optString("motionStyle","adaptive"):"off";}
    void motionStyle(String style){
        // "motion" stays in step for older backups and the web reference.
        put(cfg,"motionStyle",style);put(cfg,"motion",!style.equals("off"));
    }
    void trim(){trim(false);}
    void trim(boolean foreground){
        // PosterRow already trims its tiles. Dropping this alias while the
        // shelf is visible would discard the survivors on the very next key.
        if(!foreground||!running||gridKind!=POSTERS||bound!=list||!focus.hasCards())bound=null;
        catalog.keySet().removeIf(k->!k.equals("popular")&&!k.equals(CATEGORIES[tab]));
    }
    boolean localOnly(){return panels.localOnly();}
    void restore(){if(running)panels.restore();}
    void toast(String message){Toast.makeText(host,message,Toast.LENGTH_SHORT).show();}
    private void saveLibrary(){bridge.saveLibrary(library.toString());bound=null;}
    private final Runnable idle=new Runnable(){public void run(){if(running&&!panels.active())saver();}};
    private final Runnable tick=new Runnable(){public void run(){
        if(!running)return;
        if((screen.equals("saver")||screen.equals("apps"))&&System.currentTimeMillis()/60000!=minute)render();
        panels.tick();
        boolean due=requests.isEmpty();
        if(!lite&&pressure==0&&heat==0&&screen.equals("home")&&!panels.active()&&
           requests.isEmpty()&&android.os.SystemClock.elapsedRealtime()>=refreshAt){
            String name=CATEGORIES[refreshIndex];
            requests.put(++serial,name);
            bridge.browse(name,services.toString(),serial);
            refreshIndex=(refreshIndex+1)%4;
            refreshAt=android.os.SystemClock.elapsedRealtime()+(refreshIndex==0?1800000:12000);
        }
        schedule(!due);
    }};
    /** One wake-up for the next thing that is really due. A quiet page needs none. */
    private void schedule(){schedule(false);}
    private void schedule(boolean waiting){
        page.removeCallbacks(tick);
        if(!running)return;
        long wait=Long.MAX_VALUE;
        if(panels.polling())wait=1000;
        else if(!panels.active()){
            if(screen.equals("saver")||screen.equals("apps"))wait=60050-System.currentTimeMillis()%60000;
            else if(screen.equals("home")&&!lite&&pressure==0&&heat==0)
                wait=Math.max(waiting?5000:1000,refreshAt-android.os.SystemClock.elapsedRealtime());
        }
        if(wait!=Long.MAX_VALUE)page.postDelayed(tick,wait);
    }
    private long minute=-1;
    private String clockText,calendarText,daylight;
    private void activity(){
        page.removeCallbacks(idle);
        int minutes=cfg.optInt("delay",2);
        if(minutes>0&&!screen.equals("saver"))page.postDelayed(idle,minutes*60000L);
    }
    void saver(){
        beforeSaver=screen;screen="saver";render();
    }
    private void load(){
        popularTicket++;personalTicket++;similarTicket++;personalList=null;
        rankingPopular=rankingPersonal=false;
        requests.clear();catalog.clear();titles=new JSONArray();failed=false;
        int id=++serial;requests.put(id,"popular");
        refreshIndex=1;refreshAt=android.os.SystemClock.elapsedRealtime()+12000;
        bridge.browse("popular",services.toString(),id);
        if(screen.equals("shelf"))category();
    }
    private void fetch(String name){
        if(!requests.containsValue(name)&&!catalog.containsKey(name)){
            requests.put(++serial,name);bridge.browse(name,services.toString(),serial);
        }
    }
    void result(String source,int id,JSONArray items,boolean interim){
        if(source.equals("index")||source.equals("SearchUI")){
            if(id!=queryId||!screen.equals("search")||interim&&online)return;
            if(!interim)online=items.length()>0;
            if(items.length()==0)return;
            if(results.length()==0)results=items;
            else{
                // Preserve local hits and the cursor while online matches arrive.
                JSONArray merged=new JSONArray();
                for(int i=0;i<results.length();i++)merged.put(results.opt(i));
                for(int i=0;i<items.length();i++){
                    JSONObject o=items.optJSONObject(i);
                    int at=index(merged,key(o));
                    if(at<0)merged.put(o);
                    else if(!interim)try{merged.put(at,o);}catch(JSONException ignored){}
                }
                results=merged;
            }
            if(wantedGrid&&restoring){keyboard=false;wantedGrid=false;index=restored(tab,results);}
            index=limit(index,results.length());render();
            return;
        }
        String name=requests.get(id);
        if(name==null)return;
        if(!interim)requests.remove(id);
        if(items.length()==0&&catalog.containsKey(name))return;
        if(name.equals("popular")&&screen.equals("shelf")&&tab==0&&tooShort(items,interim))return;
        if(!source.equals("snapshot")||!catalog.containsKey(name))catalog.put(name,items);
        if(name.equals("popular"))refreshPopular(!interim);
        if(screen.equals("shelf")&&(tab==5||tab!=0&&CATEGORIES[tab].equals(name))&&(!browsing||list.length()==0||restoring)){
            category();render();
        }
    }
    private void refreshPopular(boolean persist){
        int ticket=++popularTicket;
        if(scores.length()==0){
            publishPopular(catalog.getOrDefault("popular",new JSONArray()),persist);
            return;
        }
        rankingPopular=true;
        rank(null,false,()->ticket==popularTicket,items->publishPopular(items,persist));
    }
    private void publishPopular(JSONArray items,boolean persist){
        rankingPopular=false;
        titles=items;failed=titles.length()==0;
        JSONArray urls=new JSONArray(),first=new JSONArray();
        for(int i=0;i<Math.min(5,titles.length());i++){
            JSONObject o=titles.optJSONObject(i);
            urls.put(o.optString("poster"));first.put(o);
        }
        art.home(++serial,urls);
        if(persist&&!failed)bridge.storeHome(services.toString(),first.toString());
        if(onShelf(0)&&(!browsing||list.length()==0||restoring)){
            list=titles;index=restored(0,list);render();
        }else if(screen.equals("home"))render();
    }
    private int order(JSONObject app){
        JSONArray chosen=array(cfg,"order");
        int n=find(chosen,app.optString("id"));if(n>=0)return n;
        String name=app.optString("name").toLowerCase(Locale.ROOT);
        for(int i=0;i<ORDER.length;i++)if(name.contains(ORDER[i].toLowerCase(Locale.ROOT)))return chosen.length()+i;
        return chosen.length()+100;
    }
    void apps(String data){
        try{
            JSONArray next=new JSONArray(data);
            all.clear();for(int i=0;i<next.length();i++)all.add(next.getJSONObject(i));
            all.sort(Comparator.comparingInt(this::order).thenComparing(o->o.optString("name"),String.CASE_INSENSITIVE_ORDER));
            rebuild();
        }catch(JSONException invalid){toast("Apps nicht verfügbar");}
    }
    void rebuild(){
        if(apps.length()>0)restoreApp=apps.optJSONObject(appIndex).optString("id");
        apps=new JSONArray();
        for(JSONObject a:all)if(find(array(cfg,"hidden"),a.optString("id"))<0){
            if(restoreApp.equals(a.optString("id")))appIndex=apps.length();
            apps.put(a);
        }
        appIndex=limit(appIndex,apps.length());
        if(screen.equals("apps")||screen.equals("home"))render();
    }
    private boolean saved(JSONObject item){return index(watch,key(item))>=0;}
    private boolean seen(JSONObject item){return find(seen,key(item))>=0;}
    private void toggle(JSONObject o,boolean mark){
        int at=mark?find(seen,key(o)):index(watch,key(o));
        JSONArray target=mark?seen:watch;
        if(at>=0)target.remove(at);
        else if(mark)seen.put(key(o));
        else{
            JSONArray old=new JSONArray();
            for(int i=0;i<watch.length();i++)old.put(watch.opt(i));
            while(watch.length()>0)watch.remove(watch.length()-1);
            watch.put(o);for(int i=0;i<old.length();i++)watch.put(old.opt(i));
        }
        saveLibrary();
    }
    private int cost(JSONObject o){
        String k=o.optString("kind");
        return (installed(o)?0:30)+(find(services,o.optString("provider"))>=0?0:6)+
           ("Leihen".equals(k)?3:"Kaufen".equals(k)?4:0)+(o.optString("url").isEmpty()?1:0);
    }
    private boolean installed(JSONObject o){return bridge.installed(o.optString("appId"));}
    private JSONArray offers(JSONObject item){
        JSONArray a=item.optJSONArray("offers");List<JSONObject> sorted=new ArrayList<>();
        if(a!=null)for(int i=0;i<a.length();i++)sorted.add(a.optJSONObject(i));
        sorted.sort(Comparator.comparingInt(this::cost));return new JSONArray(sorted);
    }
    private String service(JSONObject offer){
        return offer.optString("name").replace("Amazon Prime Video Free with Ads","Prime Video Free")
          .replace("Amazon Prime Video","Prime Video").replace(" Amazon Channel"," via Prime");
    }
    private static String genres(JSONObject o){
        JSONArray g=o.optJSONArray("genres");return g==null?"":join(g.optString(0),g.optString(1));
    }
    private JSONArray describe(JSONObject o){
        LinkedHashSet<String> names=new LinkedHashSet<>();JSONArray a=offers(o);
        for(int i=0;i<a.length();i++)names.add(service(a.optJSONObject(i)));
        String name=names.isEmpty()?"Kein Angebot":names.iterator().next()+(names.size()>1?" +"+(names.size()-1):"");
        String meta=join(o.optString("type"),o.optString("year"));
        List<String> providers=new ArrayList<>(names);
        return arr(o.optString("poster"),o.optString("title"),meta,name,saved(o),seen(o),contrast(),
          join(meta,genres(o),android.text.TextUtils.join("   ·   ",providers.subList(0,Math.min(3,names.size())))));
    }
    private JSONArray[] rows(JSONArray a,int kind,int start,int end){
        JSONArray[] cards=new JSONArray[Math.max(0,Math.min(end,a.length())-start)];
        for(int i=start;i<start+cards.length;i++){
            // Null retains the same card from the overlapping window.
            if(a==bound&&kind==gridKind&&i>=windowStart&&i<windowEnd)continue;
            JSONObject o=a.optJSONObject(i);
            cards[i-start]=kind==APPS?arr(o.optString("id"),o.optString("name"),o.has("banner"),o.optString("revision")):describe(o);
        }
        return cards;
    }
    private boolean contrast(){return cfg.optBoolean("contrast");}
    private void release(){
        focus.clear();posters.offset(0);bound=null;gridKind=0;top=-1;windowStart=windowEnd=0;
    }
    private void grid(int kind,JSONArray a,int selected){
        if(a.length()==0){release();return;}
        boolean isApp=kind==APPS,related=kind==RELATED,search=kind==SEARCH;
        if(bound!=a||gridKind!=kind||!focus.hasCards()){
            if(!(isApp&&bound==a&&gridKind==kind&&focus.keepsApps())){
                release();session=++serial;bound=a;gridKind=kind;
            }
            float w=isApp?.1672f:related?.166f:.165f,h=isApp?.094f:related?.249f:.2475f;
            float scale=isApp?1.073f:1.043f;
            float x=isApp||related?.055f:search?.0575f:.0567f;
            float y=isApp?.29256f:related?.236f:search?.114f:.1655f;
            focus.bind(kind,selected,a.length(),motion,contrast(),x-w*(scale-1)/2,y-h*(scale-1)/2-(isApp?0:.001f),
                w*scale,h*scale,isApp?.1806f:related?.181f:.18f,isApp?.1074f:0,(isApp?.0154f:.0132f)*scale);
        }else focus.select(selected);
        posters.offset(search&&keyboard?page.getWidth()*.17f:0);
        int next=GridNavigation.first(kind,selected,a.length());
        if(top!=next){
            boolean reverse=next<top;top=next;
            // Keep the current metadata through the first draw. When the
            // viewport is ready, only the final move needs a new decode plan.
            if(kind==POSTERS&&windowStart<=next&&windowEnd>=Math.min(next+10,a.length())){
                int ticket=session;
                if(posters.afterReadyFrame(next,()->{
                    if(ticket==session&&bound==a&&top==next)fillWindow(a,kind,next,reverse);
                }))return;
            }
            fillWindow(a,kind,next,reverse);
        }
    }
    private void fillWindow(JSONArray a,int kind,int next,boolean reverse){
        boolean related=kind==RELATED;
        int left=related?3:reverse?15:5;
        int start=Math.max(0,next-left);
        int end=Math.min(a.length(),next+(related?8:30-left));
        // At an edge, use spare slots in the opposite direction. Otherwise
        // returning to row zero drops the third preview row on every reversal.
        if(kind==POSTERS){
            start=Math.min(start,Math.max(0,a.length()-25));
            end=Math.max(end,Math.min(25,a.length()));
        }
        posters.window(session,start,next,rows(a,kind,start,end),lite,!lite,focus.measure);
        windowStart=start;windowEnd=end;
    }
    private JSONArray recent(){
        if(recent==null){
            try{recent=new JSONArray(host.getPreferences(0).getString("recent","[]"));}
            catch(JSONException invalid){recent=new JSONArray();}
        }
        return recent;
    }
    void clearRecent(){
        recent=new JSONArray();recentDirty=true;page.removeCallbacks(persistRecent);writeRecent();
        host.getPreferences(0).edit().putString("session","{}").apply();
        if(tab==8){positions[8]=0;if(screen.equals("shelf"))category();}
    }
    private void remember(JSONObject item){
        JSONArray old=recent(),next=arr(item);
        String id=key(item);
        for(int i=0;i<old.length()&&next.length()<20;i++){
            JSONObject o=old.optJSONObject(i);
            if(o!=null&&!id.equals(key(o)))next.put(o);
        }
        recent=next;recentDirty=true;
        page.removeCallbacks(persistRecent);page.postDelayed(persistRecent,900);
    }
    private JSONArray serviceReleases(){
        JSONArray out=new JSONArray();
        if(services.length()==0)return out;
        fetch("new");JSONArray all=catalog.get("new");
        if(all==null)return out;
        for(int i=0;i<all.length();i++){
            JSONObject film=all.optJSONObject(i);
            JSONArray offers=film.optJSONArray("offers");
            if(offers==null)continue;
            for(int j=0;j<offers.length();j++){
                JSONObject o=offers.optJSONObject(j);
                if(find(services,o.optString("provider"))>=0&&!"Kaufen".equals(o.optString("kind"))&&!"Leihen".equals(o.optString("kind"))){
                    out.put(film);break;
                }
            }
        }
        return out;
    }
    private boolean onShelf(int category){
        return tab==category&&(screen.equals("shelf")||screen.equals("saver")&&"shelf".equals(beforeSaver));
    }
    private void category(){
        if(tab==8)list=recent();
        else if(tab==9)list=serviceReleases();
        else if(tab==4)list=watch;
        else if(tab==5){
            if(scores.length()==0){list=new JSONArray();index=0;return;}
            for(int i=0;i<4;i++)fetch(CATEGORIES[i]);
            list=personalList==null?new JSONArray():personalList;
            rankingPersonal=true;
            int ticket=++personalTicket;
            rank(null,true,()->ticket==personalTicket,items->{
                rankingPersonal=false;personalList=items;
                if(!onShelf(5))return;
                if(browsing&&list.length()>0&&!restoring)return;
                list=items;index=restored(5,list);render();
            });
        }else if(tab==6)list=new JSONArray();
        else{
            String name=CATEGORIES[tab];fetch(name);
            list=tab==0?titles:catalog.getOrDefault(name,new JSONArray());
        }
        index=tab==6?limit(positions[6],CODES.length):restored(tab,list);
    }
    private volatile int popularTicket,personalTicket,similarTicket;
    private JSONArray personalList;
    private boolean rankingPopular,rankingPersonal;
    private VoteSnapshot votes;
    // Entries are replaced on edit. Only the single ranking worker builds the profile.
    private static final class VoteSnapshot {
        final Map<String,JSONObject> entries=new LinkedHashMap<>();
        Recommendations profile;
        VoteSnapshot(JSONObject scores){
            Iterator<String> ids=scores.keys();
            while(ids.hasNext()){
                String id=ids.next();
                entries.put(id,scores.optJSONObject(id));
            }
        }
        Recommendations preferences(){
            if(profile==null){
                profile=new Recommendations();
                for(JSONObject vote:entries.values())
                    if(vote!=null)profile.add(vote,vote.optInt("value",3)-3);
            }
            return profile;
        }
    }
    private void rank(JSONObject from,boolean personal,java.util.function.BooleanSupplier current,
                      java.util.function.Consumer<JSONArray> publish){
        // Catalogue groups are immutable after delivery. Snapshot just their references.
        Map<String,JSONArray> groups=new LinkedHashMap<>(catalog);
        if(from==null&&votes==null)votes=new VoteSnapshot(scores);
        VoteSnapshot snapshot=votes;
        host.rank(()->{
            if(!current.getAsBoolean())return;
            JSONArray items=ranked(from,personal,groups,snapshot);
            if(current.getAsBoolean())page.post(()->{
                if(!host.isDestroyed()&&current.getAsBoolean())publish.accept(items);
            });
        });
    }
    private static JSONArray ranked(JSONObject from,boolean personal,Map<String,JSONArray> catalog,VoteSnapshot votes){
        boolean popular=from==null&&!personal;
        Recommendations ranking;
        if(from!=null){ranking=new Recommendations();ranking.add(from,1);}
        else ranking=votes.preferences();
        Map<String,JSONObject> unique=new LinkedHashMap<>();
        for(Map.Entry<String,JSONArray> entry:catalog.entrySet()){
            if(popular&&!entry.getKey().equals("popular"))continue;
            JSONArray group=entry.getValue();
            for(int i=0;i<group.length();i++){
                JSONObject o=group.optJSONObject(i);
                if(from!=null&&(key(o).equals(key(from))||o.optString("title").equals(from.optString("title"))))continue;
                String id=key(o);
                if(personal&&votes.entries.containsKey(id))continue;
                unique.put(id,o);
            }
        }
        return ranking.sort(unique.values(),popular?unique.size():personal?40:15,from==null?.05:.04);
    }
    void shelf(int which,boolean active){
        screen="shelf";tab=which;searchTab=false;browsing=active;nav=-1;category();
    }
    private void open(JSONObject item){
        if(item==null)return;
        if(screen.equals("details")){
            if(title.item==item)return;
            history.push(title);if(history.size()>8)history.removeLast();
        }else{
            prior=screen;
            if(screen.equals("shelf")&&tab!=6)positions[tab]=index;
        }
        // Pick the poster up where it is, before the grid lets go of it.
        travel=null;
        if(motion&&!item.optString("poster").isEmpty()){
            boolean home=screen.equals("home");
            travel=home?hero==0||nav<0?art.cover(0,item.optString("poster"),travelFrom):null:
                screen.equals("shelf")&&tab==6||screen.equals("search")&&keyboard?null:posters.selected(travelFrom);
            travelSquare=home;
        }
        remember(item);
        title=new Title(item);title.offers=offers(item);
        screen="details";showTitle();
    }
    private String prior="home";
    private android.graphics.Bitmap travel;
    private boolean travelSquare;
    private final android.graphics.RectF travelFrom=new android.graphics.RectF(),travelTo=new android.graphics.RectF();
    private void showTitle(){
        String poster=title.item.optString("poster");
        detail.show(++serial,title.item.optString("backdrop"));
        shared.open(poster,travel==null?null:travelFrom,travel,travelSquare);
        travel=null;
        detail.poster(poster,clean->shared.picture(poster,clean));
    }
    // The same poster flies back to its card, if that card is on screen. Otherwise it fades.
    private void land(){
        if(!shared.open())return;
        if(screen.equals("home")){
            JSONObject first=titles.optJSONObject(0);
            boolean same=first!=null&&shared.shows(first.optString("poster"));
            shared.close(same&&art.cover(0,first.optString("poster"),travelTo)!=null?travelTo:null,null,null);
            return;
        }
        JSONObject item=current();
        boolean grid=item!=null&&shared.shows(item.optString("poster"));
        android.graphics.Bitmap card=grid?posters.selected(travelTo):null;
        if(card==null){shared.close(null,null,null);return;}
        posters.hideSelected(true);
        shared.close(travelTo,card,()->posters.hideSelected(false));
    }
    private int rating(){
        JSONObject score=scores.optJSONObject(key(title.item));return score==null?0:score.optInt("value");
    }
    private JSONObject details(){
        Title t=title;JSONObject o=t.item;
        JSONObject m=obj("title",o.optString("title"),"art",o.optString("backdrop"),"poster",o.optString("poster"),
          "seen",seen(o),"type",o.optString("type"),"summary",o.optString("synopsis"),"y",t.y,"x",t.y==2?t.provider:t.x,
          "facts",join(o.optString("year"),o.optInt("duration")>0?o.optInt("duration")+" Min.":"",genres(o)));
        if(o.optDouble("rating",0)>0)put(m,"score",String.format(Locale.GERMAN,"IMDb %.1f / 10",o.optDouble("rating")));
        if(t.y==3){
            put(m,"related",true);JSONArray cards=new JSONArray();put(m,"cards",cards);
            int start=GridNavigation.first(RELATED,t.related,t.similar.length());
            for(int i=start;i<Math.min(start+5,t.similar.length());i++){
                JSONObject v=t.similar.optJSONObject(i);cards.put(arr(v.optString("title"),join(v.optString("type"),v.optString("year"))));
            }
            JSONObject v=t.similar.optJSONObject(t.related);
            put(m,"art",v.optString("backdrop"));put(m,"name",v.optString("title"));put(m,"poster",v.optString("poster"));
            put(m,"facts",describe(v).optString(7));put(m,"summary",v.optString("synopsis"));return m;
        }
        JSONArray actions=new JSONArray(),providers=new JSONArray();
        if(t.offers.length()>0&&installed(t.offers.optJSONObject(0))){
            String name=service(t.offers.optJSONObject(0));
            actions.put(arr("play",name.length()>17?"In App öffnen":name+" öffnen"));
        }
        actions.put(arr("clip",o.optString("trailer").isEmpty()&&o.optString("imdbId").isEmpty()?"Trailer suchen":"Trailer"));
        actions.put(saved(o)?arr("check","Gemerkt"):arr("add","Merkliste"));
        actions.put(arr("star",rating()>0?rating()+" / 5":"Bewerten"));
        if(page.overflow(o.optString("synopsis")))actions.put(arr("info","Mehr"));
        actions.put(arr(seen(o)?"check":"eye","Gesehen"));
        int start=limit(t.provider-2,t.offers.length()-3);
        for(int i=start;i<Math.min(start+4,t.offers.length());i++){
            JSONObject a=t.offers.optJSONObject(i);
            providers.put(arr(service(a),join(a.optString("kind"),installed(a)?a.optString("url").isEmpty()?"App öffnen":"In App öffnen":"Nur Info"),installed(a)?"arrow":"info"));
        }
        put(m,"actions",actions);put(m,"offers",providers);put(m,"start",start);
        if(!t.sheet.isEmpty()){
            put(m,"sheet",t.sheet);put(m,"copy",t.copy);put(m,"scroll",t.scroll/1280f);
            put(m,"remove",rating()>0);put(m,"y",4);put(m,"x",t.star);
        }
        return m;
    }
    private void launch(JSONObject o,JSONObject offer){
        bridge.openOffer(offer.optString("url"),offer.optString("name"),o.optString("title"));
    }
    private void quick(JSONObject o){
        JSONArray a=offers(o);
        for(int pass=0;pass<2;pass++){
            Map<String,JSONObject> map=new LinkedHashMap<>();
            for(int i=0;i<a.length();i++){
                JSONObject entry=a.optJSONObject(i);
                if(installed(entry)&&(pass==1||cost(entry)<=1))map.putIfAbsent(entry.optString("appId"),entry);
            }
            if(map.size()==1){launch(o,map.values().iterator().next());return;}
            if(!map.isEmpty())break;
        }
        open(o);
    }
    private void trailer(JSONObject o){
        bridge.trailer(o.optString("imdbId"),"Serie".equals(o.optString("type")),o.optString("trailer"),o.optString("title")+" "+o.optString("year"));
    }
    private void detailKey(int k){
        Title t=title;JSONObject o=t.item;
        int dx=k==21?-1:k==22?1:0;
        if(!t.sheet.isEmpty()){
            if(t.copy.isEmpty()){
                t.star=limit(t.star+dx,rating()>0?6:5);
                if(k==23){
                    if(t.star==5)scores.remove(key(o));
                    else put(scores,key(o),obj("value",t.star+1,"genres",o.optJSONArray("genres"),"type",o.optString("type"),"year",o.opt("year")));
                    votes=null;personalTicket++;personalList=null;rankingPersonal=false;
                    refreshPopular(false);
                    saveLibrary();
                }
            }else if(k==19||k==20)t.scroll=Math.max(0,Math.min(page.copyLimit(t.copy),t.scroll+(k==19?-270:270)));
            if(k==4||k==23){t.sheet="";t.copy="";t.scroll=0;}
            return;
        }
        if(k==4&&t.y!=3||k==23&&t.y==0){
            if(history.isEmpty()){
                bridge.cancelTrailer();screen=prior;title=null;detail.show(0,"");
                if(screen.equals("shelf")){
                    category();
                    int restored=index(list,key(o));
                    if(restored>=0)index=positions[tab]=restored;
                }
            }else{title=history.pop();showTitle();}
            return;
        }
        if(t.y==3){
            if(k==4||k==19){t.y=t.offers.length()>0?2:1;showPoster();}
            else if(k==23)open(t.similar.optJSONObject(t.related));
            else t.related=limit(t.related+dx,t.similar.length());
            return;
        }
        if(k==19){t.y=Math.max(0,t.y-1);return;}
        if(k==20){
            if(t.y==0)t.y=1;
            else if(t.y==1&&t.offers.length()>0)t.y=2;
            else{
                int ticket=++similarTicket;
                rank(o,false,()->ticket==similarTicket,items->{
                    if(!running||title!=t||!screen.equals("details")||panels.active())return;
                    t.similar=items;
                    if(items.length()>0){
                        t.y=3;t.related=limit(t.related,items.length());shared.close(null,null,null);render();
                    }else toast("Gerade keine ähnlichen Titel gefunden.");
                });
            }
            return;
        }
        if(t.y==2){
            t.provider=limit(t.provider+dx,t.offers.length());
            if(k==23){
                JSONObject a=t.offers.optJSONObject(t.provider);
                if(installed(a))launch(o,a);
                else{t.sheet=service(a);t.copy="Die passende App wurde auf diesem Gerät nicht gefunden.";}
            }
        }else if(t.y==1){
            JSONArray actions=details().optJSONArray("actions");
            t.x=limit(t.x+dx,actions.length());
            if(k!=23)return;
            JSONArray a=actions.optJSONArray(t.x);
            switch(a.optString(0)){
                case "play":launch(o,t.offers.optJSONObject(0));break;
                case "clip":trailer(o);break;
                case "star":t.sheet="Deine Bewertung";t.star=rating()==0?2:rating()-1;break;
                case "info":t.sheet=o.optString("title");t.copy=o.optString("synopsis");break;
                default:toggle(o,t.x==actions.length()-1);
            }
        }
    }
    private void showPoster(){
        String poster=title.item.optString("poster");
        shared.open(poster,null,null,false);
        detail.poster(poster,clean->shared.picture(poster,clean));
    }
    private JSONObject current(){
        switch(screen){
            case "details":return title.y==3?title.similar.optJSONObject(title.related):title.item;
            case "home":return nav<0?titles.optJSONObject(0):null;
            case "shelf":return browsing?list.optJSONObject(index):null;
            case "search":return keyboard?null:results.optJSONObject(index);
            default:return null;
        }
    }
    private final Runnable loadSearch=new Runnable(){public void run(){bridge.search(query,queryId);}};
    private void search(String text){
        if(!screen.equals("search")){returnTo=screen;ky=kx=0;}
        screen="search";keyboard=true;query=text.substring(0,Math.min(64,text.length()));index=0;
        bridge.cancelSearch();queryId=++serial;online=false;results=new JSONArray();
        page.removeCallbacks(loadSearch);
        if(query.trim().length()>=2){
            String term=query.trim().toLowerCase(Locale.GERMAN);
            for(int i=0;i<watch.length()&&results.length()<5;i++){
                JSONObject item=watch.optJSONObject(i);
                if(item.optString("title").toLowerCase(Locale.GERMAN).contains(term))results.put(item);
            }
            bridge.localTitles(query,services.toString(),queryId);
            page.postDelayed(loadSearch,260);
        }
    }
    private static final String[] NUMERIC_KEYS={"1234567890+-","!?:;&/@€%()","_#*\"'…,.=$⌫","↻ ⏎"};
    private static final String[] UPPER_KEYS={"QWERTZUIOPÜẞ","ASDFGHJKLÖÄ","⇧YXCVBNM,.⌫","↻ ⏎"};
    private static final String[] LOWER_KEYS={"qwertzuiopüß","asdfghjklöä","⇧yxcvbnm,.⌫","↻ ⏎"};
    private String[] keys(){return numbers?NUMERIC_KEYS:lower?LOWER_KEYS:UPPER_KEYS;}
    private void searchKey(int k){
        if(k==4){
            if(!keyboard){keyboard=true;return;}
            page.removeCallbacks(loadSearch);bridge.cancelSearch();
            screen=returnTo;if(screen.equals("shelf"))category();return;
        }
        if(k==67){search(query.isEmpty()?"":query.substring(0,query.length()-1));return;}
        if(!keyboard){browseKey(k,results,true);return;}
        if(ky==3&&k==20&&results.length()>0){keyboard=false;return;}
        ky=limit(ky+(k==19?-1:k==20?1:0),4);
        String line=keys()[ky];
        kx=limit(kx+(k==21?-1:k==22?1:0),line.length());
        if(k!=23)return;
        char ch=line.charAt(kx);
        switch(ch){
            case '⌫':searchKey(67);break;
            case '⇧':lower=!lower;break;
            case '↻':numbers=!numbers;break;
            case '⏎':if(results.length()>0)keyboard=false;break;
            default:search(query+ch);
        }
    }
    private void browseKey(int k,JSONArray items,boolean search){
        if(k==23){open(items.optJSONObject(index));return;}
        int next=GridNavigation.next(index,items.length(),k);
        if(next<0){if(search)keyboard=true;else browsing=false;}
        else{index=next;if(!search)positions[tab]=index;}
    }
    private void shelfKey(int k){
        if(k==4){goHome();return;}
        if(!browsing){
            if(k==21||k==22){
                int n=GridNavigation.next(NAV,searchTab?7:tab,TABS.length,k);
                searchTab=n==7;
                if(searchTab)return;
                tab=n;category();
            }
            if(searchTab&&(k==23||k==20)){search("");return;}
            if((k==20||k==23)&&(tab==6||list.length()>0)){searchTab=false;browsing=true;}
            return;
        }
        if(tab!=6){browseKey(k,list,false);return;}
        if(k==23){
            int at=find(services,CODES[index]);
            if(at>=0)services.remove(at);else services.put(CODES[index]);
            saveLibrary();load();
        }else{
            int n=GridNavigation.next(index,CODES.length,k);
            if(n<0)browsing=false;else index=positions[6]=n;
        }
    }
    private void navigation(int k,boolean app){
        if(k==21||k==22)nav=GridNavigation.next(NAV,nav,(app?APP:HOME).length,k);
        if(k==20&&(!app||apps.length()>0))nav=-1;
        if(k!=23)return;
        switch((app?APP:HOME)[nav]){
            case "Suche":search("");break;
            case "Merkliste":shelf(4,false);break;
            case "Apps":screen="apps";nav=apps.length()==0?3:-1;break;
            case "Cast":cast();break;
            case "Slime Merge":host.playMerge();break;
            case "Einstellungen":panels.settings();break;
            case "Startseite":goHome();break;
            case "Browser":bridge.shortcut("browser");break;
            case "Appstore":bridge.shortcut("store");break;
        }
    }
    void cast(){
        if(bridge.installed("com.ionitech.airscreen"))bridge.launch("com.ionitech.airscreen");
        else{screen="apps";nav=apps.length()==0?3:-1;}
    }
    void quickAction(int action){
        JSONObject o=current();if(o==null)return;
        switch(action){
            case 0:case 1:toggle(o,action==0);if(screen.equals("shelf"))category();break;
            case 2:quick(o);break;
            case 3:open(o);break;
            case 4:trailer(o);break;
        }
    }
    // The static page, clock and grid stay bound during ordinary D-pad moves.
    private boolean moveFocus(int k){
        boolean app=screen.equals("apps");
        if(nav>=0&&(app||screen.equals("home"))&&(k==21||k==22)){
            String[] labels=app?APP:HOME;
            int next=GridNavigation.next(NAV,nav,labels.length,k);
            if(!focus.moveNav(next,labels.length))return false;
            nav=next;page.setContentDescription(labels[next]);
            return true;
        }
        boolean shelf=screen.equals("shelf")&&browsing&&tab!=6;
        if(!shelf&&(!app||nav>=0))return false;
        int kind=app?APPS:POSTERS;
        JSONArray items=app?apps:list;
        if(bound!=items||gridKind!=kind||!focus.hasCards()||items.length()==0)return false;
        int old=app?appIndex:index;
        int next=GridNavigation.next(old,items.length(),k);
        if(next<0)return false;
        posters.finish();
        if(next==old)return true;
        JSONObject item=items.optJSONObject(next);
        if(app)appIndex=next;
        else{
            index=positions[tab]=next;
            anticipated=next+(next-old);
            page.removeCallbacks(rowBackdrop);
            // During key repeats, only decode the background we settle on.
            long now=android.os.SystemClock.uptimeMillis();
            long wait=posters.plan.backdropDelay(k,now);
            if(wait>0)page.postDelayed(rowBackdrop,wait);
            else background(item.optString("backdrop"));
            page.removeCallbacks(preload);
            if(!lite)page.postDelayed(preload,180);
        }
        grid(kind,items,next);
        page.setContentDescription(item.optString(app?"name":"title"));
        return true;
    }
    void input(int k,String text){
        if(!running)return;
        similarTicket++;
        restoring=false;
        activity();
        if(text==null&&k>=19&&k<=22){
            // Arrows act on the final layout. Back and OK redirect a running flight instead.
            posters.plan.move(k,android.os.SystemClock.uptimeMillis());
            shared.finish();
        }
        if(screen.equals("saver")){screen=beforeSaver;activity();render();return;}
        if(panels.active()){panels.input(k,text);render();return;}
        if(text==null&&k>=19&&k<=22){
            if(screen.equals("search")&&keyboard){
                searchKey(k);
                if(keyboard)page.keyFocus(ky,kx);else render();
                return;
            }
            if(moveFocus(k))return;
        }
        JSONObject o=current();
        if(text!=null){
            if(!screen.equals("search")){goHome();query="";}
            search(k==100?text:query+text);
        }
        else if(k==104&&o!=null)panels.quick(o.optString("title"),seen(o),saved(o));
        else if(k==82)panels.settings();
        else if(k>=100&&k<=103){
            goHome();if(k==100)search("");else if(k==103)saver();else shelf(k==101?0:4,false);
        }else if((k==85||k==126)&&o!=null)quick(o);
        else if(screen.equals("details"))detailKey(k);
        else if(screen.equals("shelf"))shelfKey(k);
        else if(screen.equals("search"))searchKey(k);
        else if(screen.equals("apps")){
            if(k==4){screen="home";nav=2;}
            else if(nav>=0)navigation(k,true);
            else if(k==23&&apps.length()>0)bridge.launch(apps.optJSONObject(appIndex).optString("id"));
            else{
                int next=GridNavigation.next(appIndex,apps.length(),k);
                if(next<0)nav=0;else appIndex=next;
            }
        }else if(k==4){hero=0;nav=-1;}
        else if(nav>=0)navigation(k,false);
        else if(k==19)nav=0;
        else if(k==20)shelf(0,true);
        else if(k==21||k==22)hero=k==21?0:1;
        else if(k==23){
            if(o==null)load();
            else if(hero==0)open(o);
            else toggle(o,false);
        }
        render();
    }
    private String beforeSaver="home";
    private int sceneIndex,anticipated=-1;
    private final Runnable rowBackdrop=this::updateRowBackdrop;
    private void updateRowBackdrop(){
        if(!running||panels.active()||!"shelf".equals(screen)||!browsing)return;
        JSONObject item=list.optJSONObject(index);
        if(item!=null)background(item.optString("backdrop"));
    }
    private void background(String url){
        if(url.equals(lastImage)&&!url.isEmpty())return;
        lastImage=url;sceneIndex=0;
        page.removeCallbacks(cycle);
        art.backdrop(++serial,url,motion&&Motion.level()<2);
        if(calm()&&!"off".equals(cfg.optString("cinema"))&&!"still".equals(cfg.optString("cinema")))page.postDelayed(cycle,4500);
    }
    private final Runnable cycle=new Runnable(){public void run(){
        if(!running||!calm()||panels.active())return;
        JSONObject o=current();
        if(o==null||screen.equals("details")&&(!title.sheet.isEmpty()||title.y==3))return;
        JSONArray other=o.optJSONArray("backdrops");if(other==null||other.length()==0)return;
        String url=sceneIndex<other.length()?other.optString(sceneIndex++):o.optString("backdrop");
        if(sceneIndex>=other.length()&&url.equals(o.optString("backdrop")))sceneIndex=0;
        if(screen.equals("details"))page.slide(url);else art.backdrop(++serial,url,true);
        page.postDelayed(this,8000);
    }};
    private final Runnable preload=new Runnable(){public void run(){
        posters.plan.rest();
        if(!running||panels.active()||lite||!posters.plan.speculate()||pressure>=2||heat>=2||"performance".equals(cfg.optString("profile")))return;
        if(screen.equals("home")){
            page.sky(scene);
            int film=GridNavigation.first(POSTERS,limit(positions[0],titles.length()),titles.length());
            int app=GridNavigation.first(APPS,limit(appIndex,apps.length()),apps.length());
            if(apps.length()>0&&nav==2)posters.warmApps(rows(apps,APPS,app,app+10));
            if(titles.length()>0)posters.warm(rows(titles,POSTERS,film,film+20));
            if(apps.length()>0&&nav!=2)posters.warmApps(rows(apps,APPS,app,app+10));
        }
        JSONObject o=current();
        if(o!=null&&!screen.equals("details")&&!o.optString("backdrop").isEmpty())
            detail.show(-(++serial),o.optString("backdrop"));
        if(screen.equals("shelf")&&browsing&&pressure==0&&heat==0&&anticipated>=0){
            JSONObject next=list.optJSONObject(anticipated);
            if(next!=null&&!next.optString("backdrop").isEmpty())posters.anticipate(next.optString("backdrop"));
        }
    }};
    private JSONArray bar(boolean app){
        JSONArray cached=app?appBar:homeBar;
        if(cached!=null)return cached;
        JSONArray a=new JSONArray();
        String[] names=app?APP:HOME;
        float[] widths=app?new float[]{137,120,128,173}:new float[]{113,132,100,98,173};
        float x=1204;
        for(float w:widths)x-=w;
        for(int i=0;i<widths.length;i++){
            a.put(arr(x/1280,37f/1280,widths[i]/1280,45f/1280,names[i],app?i+4:i==4?7:i));
            x+=widths[i];
        }
        if(app)appBar=a;else homeBar=a;
        return a;
    }
    void render(){
        if(!running)return;
        page.removeCallbacks(rowBackdrop);
        if(panels.overlay()){
            // The page below stays bound and merely dims. Closing needs no reload.
            page.removeCallbacks(preload);page.removeCallbacks(cycle);lastImage="";
            panels.render();schedule();return;
        }
        String place=panels.active()?"panel:"+panels.place():screen.equals("shelf")?"shelf:"+tab:
            screen.equals("search")?keyboard?"search:keys":"search:grid":
            screen.equals("details")?"details:"+key(title.item)+(title.y==3?":related":""):screen;
        int level=panels.active()?panels.depth():history.size();
        int kind=Transition.between(scope,place,scopeLevel,level,scopeTab,tab,TABS.length);
        boolean within=kind!=Transition.NONE&&scope.startsWith("search:")&&place.startsWith("search:");
        boolean firstTab=place.equals("shelf:0"),entry="home".equals(scope)&&firstTab,
            exit="shelf:0".equals(scope)&&place.equals("home");
        scope=place;scopeLevel=level;scopeTab=tab;
        int glide=kind==Transition.NONE?0:Motion.ms(Motion.PAGE);
        boolean seam=exit&&glide>0&&posters.ready()&&posters.firstRow()&&bound==list&&list==titles;
        if(kind!=Transition.NONE&&!within){
            float unit=page.getWidth()/1280f;
            // Home and the library share their first row. It travels instead of fading twice.
            if(seam)posters.leave(0,SEAM*page.getWidth(),1,glide);
            else posters.leave(-Transition.x(kind)*unit,-Transition.y(kind)*unit,0,glide*3/5);
            release();
        }
        boolean cards=!focus.hasCards();
        if(panels.active()){
            page.removeCallbacks(preload);page.removeCallbacks(cycle);lastImage="";
            shared.close(null,null,null);
            release();panels.render(kind);schedule();return;
        }
        page.removeCallbacks(preload);anticipated=-1;
        if(!entry)art.hero(screen.equals("home"),glide>0,seam);
        JSONObject m=obj("mode",screen,"scene",scene,"stars",motion,"mascot",cfg.optBoolean("mascot",true));
        JSONObject selected=current();
        if(screen.equals("apps")||screen.equals("saver")){
            long now=System.currentTimeMillis();
            if(minute!=now/60000){
                minute=now/60000;
                Date date=new Date(now);
                clockText=new SimpleDateFormat("HH:mm",Locale.GERMAN).format(date);
                calendarText=new SimpleDateFormat("EEEE, d. MMMM",Locale.GERMAN).format(date);
                int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
                daylight=hour<5?"night":hour<9?"dawn":hour<17?"day":hour<21?"dusk":"night";
            }
            put(m,"time",clockText);put(m,"date",calendarText);put(m,"light",daylight);
        }
        if(screen.equals("home")||screen.equals("apps")){
            boolean app=screen.equals("apps");
            JSONArray cells=bar(app);put(m,"bar",cells);
            put(m,"nav",nav>=0);put(m,"apps",app);put(m,"hero",hero);
            if(app){
                background("");
                if(apps.length()>0){if(nav<0||bound!=apps)grid(APPS,apps,appIndex);}
                else{release();put(m,"empty",all.isEmpty()?"Keine startbaren Apps gefunden.":"Unter Einstellungen kannst du Apps einblenden.");}
            }else{
                release();
                JSONObject first=titles.optJSONObject(0);
                if(first!=null){
                    put(m,"item",first);JSONArray offers=offers(first);put(m,"provider",offers.length()==0?"":service(offers.optJSONObject(0)));put(m,"saved",saved(first));
                    background(first.optString("backdrop"));
                }else{background("");put(m,"failed",failed);}
            }
            if(nav>=0)focus.topNav(nav,cells.toString(),motion,contrast(),app&&apps.length()>0);
        }else if(screen.equals("details")){
            m=details();put(m,"mode","details");put(m,"stars",motion);
            if(title.y==3)grid(RELATED,title.similar,title.related);else release();
            background("");
        }else if(screen.equals("shelf")||screen.equals("search")){
            boolean search=screen.equals("search");
            JSONArray a=search?results:list;
            if(search&&keyboard){
                background("");
                put(m,"keys",new JSONArray(Arrays.asList(keys())));put(m,"query",query);
                put(m,"ky",ky);put(m,"kx",kx);put(m,"count",results.length());
                if(results.length()>0){
                    grid(SEARCH,results,0);posters.highlight(false);focus.tabs(true);
                }else release();
            }else{
                put(m,"tab",searchTab?7:tab);put(m,"active",browsing);put(m,"index",index);
                if(!search&&tab==6){release();put(m,"services",services);}
                else if(a.length()>0){
                    index=limit(index,a.length());JSONObject item=a.optJSONObject(index);
                    background(item.optString("backdrop"));
                    grid(search?SEARCH:POSTERS,a,index);
                    if(!search&&!browsing){posters.highlight(false);focus.tabs(true);}
                    else{posters.highlight(true);focus.tabs(false);}
                    if(search)put(m,"meta",describe(item));
                }else{
                    release();put(m,"empty",!search&&tab==8?"Hier erscheinen deine zuletzt geöffneten Filmdetails.":
                        !search&&tab==9&&services.length()==0?"Wähle zuerst deine Streamingdienste unter „Meine Dienste“ aus.":
                        !search&&(tab==0&&rankingPopular||tab==5&&rankingPersonal)?"Empfehlungen werden geladen …":
                        !search&&tab==4?"Deine Merkliste ist leer.":!search&&tab==5&&scores.length()==0?"Bewerte Titel für persönliche Empfehlungen.":requests.isEmpty()?"Keine Titel verfügbar.":"");
                }
            }
        }else release();
        if(!screen.equals("details"))land();
        else if(title.y!=3&&!shared.open()&&page.getWidth()>0)showPoster();
        if(focus.hasCards()&&cards&&glide>0&&!within){
            float unit=page.getWidth()/1280f;
            if(entry&&posters.ready()&&posters.firstRow()){
                seam=true;
                posters.enter(0,SEAM*page.getWidth(),1,glide);
            }else if(kind==Transition.CLOSE)posters.enter(0,0,.4f,glide);
            else posters.enter(Transition.x(kind)*unit,Transition.y(kind)*unit,.4f,glide);
        }
        if(entry)art.hero(false,glide>0,seam);
        page.display(m,contrast(),kind);
        schedule();
        if(selected!=null)page.setContentDescription(selected.optString("title"));
        else if(screen.equals("apps")&&nav<0&&apps.length()>0)page.setContentDescription(apps.optJSONObject(appIndex).optString("name"));
        else page.setContentDescription(nav>=0&&nav<(screen.equals("apps")?APP:HOME).length?(screen.equals("apps")?APP:HOME)[nav]:screen);
        if(!lite&&!screen.equals("details")&&!screen.equals("apps")&&!screen.equals("saver"))page.postDelayed(preload,350);
    }
    // Distance between the poster row on the home page and in the library, in screen widths.
    private static final float SEAM=.2153f;
    private String scope;
    private int scopeLevel,scopeTab;
    void tap(float x,float y){
        similarTicket++;restoring=false;
        if(panels.active()){panels.tap(x,y);render();return;}
        if(screen.equals("home")||screen.equals("apps")){
            boolean app=screen.equals("apps");
            if(y<95){
                JSONArray cells=bar(app);
                if(x>=60&&x<=134){nav=cells.length();input(23,null);return;}
                for(int i=0;i<cells.length();i++){
                    JSONArray cell=cells.optJSONArray(i);
                    if(x>=1280*cell.optDouble(0)&&x<=1280*(cell.optDouble(0)+cell.optDouble(2))){nav=i;input(23,null);return;}
                }
            }else if(app&&y>=354){
                int n=GridNavigation.first(APPS,appIndex,apps.length())+(y>=494?5:0)+limit((int)((x-70)/231),5);
                if(n<apps.length()){nav=-1;appIndex=n;input(23,null);}
            }else if(!app&&y>=487)open(titles.optJSONObject(limit((int)((x-70)/231),5)));
            else if(!app&&y>300){nav=-1;hero=x>225?1:0;input(23,null);}
        }else if(screen.equals("details")){
            if(!title.sheet.isEmpty()){
                if(title.copy.isEmpty())title.star=limit((int)((x-325)/84),rating()>0?6:5);
                detailKey(23);
            }else if(y<100)detailKey(4);
            else if(title.y==3){
                int i=GridNavigation.first(RELATED,title.related,title.similar.length())+limit((int)((x-70)/232),5);
                open(title.similar.optJSONObject(i));
            }else if(y>660){title.y=2;detailKey(20);}
            else if(y>=550&&title.offers.length()>0){
                int i=limit(title.provider-2,title.offers.length()-3)+(int)((x-70)/287);
                if(i>=0&&i<title.offers.length()){title.y=2;title.provider=i;detailKey(23);}
            }else if(y>=407&&y<475){
                int i=page.actionAt(x);if(i>=0){title.y=1;title.x=i;detailKey(23);}
            }
        }else if(screen.equals("search")&&keyboard){
            if(y>=364&&results.length()>0){
                index=limit((int)((x-70)/231),Math.min(5,results.length()));keyboard=false;open(results.optJSONObject(index));render();return;
            }
            ky=limit((int)((y-keysTop())/60),4);kx=limit((int)((x-225)*keys()[ky].length()/830),keys()[ky].length());searchKey(23);
        }else if(screen.equals("shelf")||screen.equals("search")){
            boolean search=screen.equals("search");
            if(!search&&y<100){
                int i=page.tabAt(x);if(i==7)search("");else if(i>=0)shelf(i,true);
            }else{
                int i=index/5*5+limit((int)((x-70)/231),5)+(y>(search?486:552)?5:0);
                if(!search&&tab==6){index=limit((int)((y-200)/125)*5+limit((int)((x-70)/231),5),15);browsing=true;shelfKey(23);}
                else open((search?results:list).optJSONObject(i));
            }
        }else input(4,null);
        render();
    }
    int keysTop(){return query.isEmpty()?273:113;}
}
