package de.schleimos.tv;

import org.json.*;
import static de.schleimos.tv.Launcher.*;
import static de.schleimos.tv.GridNavigation.*;

public class LauncherTest {
    final Home host=new Home();
    final Home.Bridge bridge=new Home.Bridge();
    final NativePage page=new NativePage();
    final PosterRow posters=new PosterRow();
    final GridFocus focus=new GridFocus();
    final Launcher ui=new Launcher(host,bridge,page,new ArtworkLayer(),new DetailLayer(),posters,focus);
    static JSONObject film(int id,String service,String kind){
        return obj("title","Film "+id,"id","id"+id,"type","Film","year",2025,
            "offers",arr(obj("provider",service,"kind",kind,"name",service)));
    }
    void keys(int... codes){for(int code:codes)ui.input(code,null);}
    void screen(String mode){assert mode.equals(page.model.optString("mode")):page.model;}
    void run(){
        JSONArray items=new JSONArray(),apps=new JSONArray();
        for(int i=0;i<100;i++)items.put(film(i,"nfx","Abo"));
        for(int i=0;i<8;i++)apps.put(obj("id","a"+i,"name","App "+i));
        ui.start(null);
        ui.resume(false,false);
        ui.result("snapshot",bridge.ids.get("popular"),items,true);
        ui.result("network",bridge.ids.get("popular"),arr(),false);
        ui.apps(apps.toString());
        screen("home");
        page.runAt(350);
        assert posters.warmed==20;
        keys(19,22,22,23,22);
        screen("apps");
        assert focus.kind==APPS&&focus.index==1;
        int windows=posters.windows;
        keys(19,22,21,20);
        assert focus.index==1&&focus.kind==APPS&&posters.windows==windows;
        keys(23);
        assert "a1".equals(bridge.launched);
        ui.pause();assert page.scheduled.isEmpty();
        ui.resume(false,false);
        screen("apps");assert focus.index==1;
        keys(4,4,20);
        screen("shelf");
        int renders=page.renders;
        for(int i=0;i<125;i++){
            keys(22,22,20,20);
            assert focus.index==12&&page.description.equals("Film 12");
            keys(21,21,19,19);
            assert focus.index==0&&page.description.equals("Film 0");
        }
        assert renders==page.renders;
        assert posters.reused>0;
        assert posters.base==0&&posters.previous.length==25;
        int beforeTrim=posters.session;
        ui.trim(true);
        keys(20,19);
        assert posters.session==beforeTrim&&page.renders==renders;
        posters.ready=true;
        windows=posters.windows;
        keys(20,19,20);
        assert posters.windows==windows&&focus.index==5;
        assert page.scheduled.values().stream().filter(ms->ms==60).count()==1;
        page.runAt(60);
        posters.afterFrame.run();
        assert posters.windows==windows+1;
        keys(19);
        Runnable obsolete=posters.afterFrame;
        keys(4);
        obsolete.run();
        assert posters.windows==windows+1;
        keys(20);
        posters.ready=false;
        keys(20);
        assert posters.windows==windows+3;
        keys(19);
        System.out.println("OK  Coalesced ready rows, obsolete plan after exit and immediate missing row");

        for(int i=0;i<19;i++)keys(20);
        assert focus.index==95&&page.description.equals("Film 95");
        assert posters.base==75&&posters.previous.length==25;
        for(int i=0;i<19;i++)keys(19);
        assert focus.index==0&&page.description.equals("Film 0");
        System.out.println("OK  Offline snapshot, app resume and 1000 real Launcher inputs without full page render");
        for(int i=0;i<22;i++){
            keys(23);screen("details");
            keys(4);screen("shelf");assert focus.index==i;
            keys(22);
        }
        keys(21,23,4);
        ui.pause();assert page.scheduled.isEmpty();
        JSONArray recent=new JSONArray(host.prefs.get("recent"));
        assert recent.length()==20;
        for(int i=0;i<20;i++)assert recent.getJSONObject(i).getString("id").equals("id"+(21-i));
        ui.resume(false,false);
        ui.shelf(8,true);ui.render();
        assert page.description.equals("Film 21");
        keys(19,22);
        assert page.model.optInt("tab")==9;
        ui.result("network",bridge.ids.get("new"),arr(film(50,"prv","Abo"),film(51,"nfx","Leihen"),
            film(52,"nfx","Kaufen"),film(53,"nfx","Abo")),false);
        keys(20);
        assert focus.size==1&&page.description.equals("Film 53");
        keys(19,22);
        assert page.model.optInt("tab")==0;
        ui.clearRecent();
        assert "[]".equals(host.prefs.get("recent"));
        System.out.println("OK  Detail return, recent limit and deduplication, provider filtering, tab wrap");
        ui.input(100,"Fi");
        int stale=bridge.local;
        ui.input(100,"Fil");
        int current=bridge.local;
        assert current!=stale;
        ui.result("index",stale,arr(items.opt(3)),true);
        assert page.model.optInt("count")==0;
        ui.result("index",current,arr(items.opt(5),items.opt(4)),true);
        assert page.model.optInt("count")==2;
        page.runAt(260);assert bridge.remote==current;
        renders=page.renders;
        for(int i=0;i<100;i++)keys(22,21);
        assert page.renders==renders&&page.model.optInt("kx")==0;
        keys(20,20,20,20,22);
        assert focus.index==1;
        ui.result("SearchUI",current,arr(items.opt(4),items.opt(7)),false);
        assert focus.size==3&&focus.index==1&&page.description.equals("Film 4");
        ui.result("index",current,arr(items.opt(8)),true);
        assert focus.size==3;
        keys(4,4);
        ui.pause();assert page.scheduled.isEmpty();
        System.out.println("OK  Search debounce, stale responses, local and remote merge, stable cursor");
    }
    void asyncRanking(){
        ui.start(null);ui.resume(false,false);
        put(ui.scores,"id1",obj("value",5,"type","Film","year",2025));
        int popular=bridge.ids.get("popular");
        ui.result("snapshot",popular,arr(film(99,"nfx","Abo")),true);
        host.jobs.remove().run();
        ui.result("network",popular,arr(film(1,"nfx","Abo"),film(2,"nfx","Abo")),false);
        page.pending.remove().run();
        assert !page.model.has("item");
        host.jobs.remove().run();page.pending.remove().run();
        assert page.model.getJSONObject("item").getString("id").equals("id1");
        ui.shelf(5,false);ui.render();
        host.jobs.remove().run();page.pending.remove().run();
        keys(20);
        assert focus.size==1&&page.description.equals("Film 2");
        keys(23,20,20);
        host.jobs.remove().run();
        keys(4);
        page.pending.remove().run();
        screen("shelf");
        host.jobs.remove().run();page.pending.remove().run();
        keys(23,20,20);
        host.jobs.remove().run();page.pending.remove().run();
        assert page.model.optBoolean("related")&&focus.size==1;
        keys(4,19,22,22,23,23,4);
        screen("shelf");
        assert ui.scores.has("id2");
        assert page.model.optString("empty").contains("geladen");
        while(!host.jobs.isEmpty())host.jobs.remove().run();
        while(!page.pending.isEmpty())page.pending.remove().run();
        assert !page.model.optString("empty").contains("geladen");
        assert !focus.hasCards();
        System.out.println("OK  Background ranking, superseded snapshot, rated exclusion and detail return");
    }
    public static void main(String[] args){
        new LauncherTest().run();
        new LauncherTest().asyncRanking();
    }
}
