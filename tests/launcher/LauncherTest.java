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
        for(int i=0;i<19;i++)keys(20);
        assert focus.index==95&&page.description.equals("Film 95");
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
    public static void main(String[] args){new LauncherTest().run();}
}
