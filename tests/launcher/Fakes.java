package de.schleimos.tv;

import java.util.*;
import org.json.*;
import static de.schleimos.tv.GridNavigation.*;

// Only the platform and view edges are simulated. The actual Launcher owns all transitions.
class Home {
    final Queue<Runnable> jobs=new ArrayDeque<>();
    void rank(Runnable job){jobs.add(job);}
    boolean isDestroyed(){return false;}
    final Map<String,String> prefs=new HashMap<>();
    Home getPreferences(int mode){return this;}
    Home edit(){return this;}
    Home putString(String key,String value){prefs.put(key,value);return this;}
    String getString(String key,String fallback){return prefs.getOrDefault(key,fallback);}
    void apply(){}
    static class Bridge {
        Map<String,Integer> ids=new HashMap<>();
        int local,remote;
        String launched;
        String read(){return "{}";}
        String readLibrary(){return "{\"services\":[\"nfx\"]}";}
        void save(String s){}
        void saveLibrary(String s){}
        void browse(String category,String filters,int id){ids.put(category,id);}
        void localTitles(String text,String filters,int id){local=id;}
        void search(String text,int id){remote=id;}
        void cancelSearch(){}
        void cancelTrailer(){}
        void storeHome(String filters,String json){}
        void shortcut(String s){throw new AssertionError();}
        void launch(String id){launched=id;}
        boolean installed(String id){return false;}
        void openOffer(String url,String name,String title){throw new AssertionError();}
        void trailer(String id,boolean series,String url,String name){throw new AssertionError();}
    }
}
class NativePage {
    void orbit(boolean foreground,boolean motion){}
    JSONObject model;
    String description;
    int renders;
    Map<Runnable,Long> scheduled=new HashMap<>();
    interface Touch {boolean touch(NativePage view,android.view.MotionEvent event);}
    void setOnTouchListener(Touch listener){}
    int getWidth(){return 1280;}
    int getHeight(){return 720;}
    int actionAt(float x){return -1;}
    int tabAt(float x){return -1;}
    int copyLimit(String s){return 0;}
    boolean overflow(String s){return false;}
    final Queue<Runnable> pending=new ArrayDeque<>();
    void post(Runnable task){pending.add(task);}
    void postDelayed(Runnable task,long ms){scheduled.put(task,ms);}
    void removeCallbacks(Runnable task){scheduled.remove(task);}
    void runAt(long ms){
        Runnable task=scheduled.entrySet().stream().filter(e->e.getValue()==ms).findFirst().orElseThrow().getKey();
        scheduled.remove(task);task.run();
    }
    void display(JSONObject m,boolean contrast){model=m;renders++;}
    void setContentDescription(String s){description=s;}
    void sky(int i){}
    void keyFocus(int row,int column){model.put("ky",row).put("kx",column);}
    void slide(String s){}
}
class GridFocus {
    boolean measure,keep;
    int kind,index,size;
    void clear(){kind=0;keep=false;}
    void motion(boolean active){}
    void bind(int type,int selected,int count,boolean motion,boolean contrast,float... geometry){
        kind=type;size=count;keep=false;select(selected);
    }
    void topNav(int selected,String cells,boolean motion,boolean contrast,boolean apps){
        keep=apps;kind=NAV;size=new JSONArray(cells).length();select(selected);
    }
    boolean moveNav(int at,int count){if(kind!=NAV||size!=count)return false;select(at);return true;}
    boolean keepsApps(){return keep;}
    boolean hasCards(){return kind>=APPS&&kind<=RELATED;}
    void select(int selected){assert selected>=0&&selected<size;index=selected;}
    void tabs(boolean active){}
}
class PosterRow {
    boolean ready;
    Runnable afterFrame;
    boolean afterReadyFrame(int top,Runnable task){
        if(!ready)return false;
        afterFrame=task;
        return true;
    }
    void anticipate(String url){}
    int windows,session,base,reused;
    JSONArray[] previous=new JSONArray[0];
    void pressure(boolean value,boolean localRow){}
    void highlight(boolean value){}
    void setTranslationY(float y){}
    int warmed;
    void warm(JSONArray[] data){warmed=data.length;}
    void warmApps(JSONArray[] data){}
    void window(int id,int start,int top,JSONArray[] data,boolean lite,boolean warm,boolean measure){
        windows++;
        JSONArray[] cards=data;
        assert start<=top&&top<start+cards.length&&cards.length<=30;
        for(int i=0;i<cards.length;i++){
            if(cards[i]!=null)continue;
            int prior=start+i-base;
            assert session==id&&prior>=0&&prior<previous.length;
            cards[i]=previous[prior];
            assert cards[i]!=null;
            reused++;
        }
        previous=cards;session=id;base=start;
    }
}
class ArtworkLayer {
    void home(int id,JSONArray items){}
    void backdrop(int id,String url,boolean motion){}
    void hero(boolean active){}
}
class DetailLayer {void show(int id,String url){}}
class Panels {
    Panels(Launcher owner){}
    boolean active(){return false;}
    boolean localOnly(){return false;}
    void close(){}
    void pause(){}
    void tick(){}
    void restore(){}
    void quick(String s,boolean seen,boolean saved){}
    void settings(){throw new AssertionError();}
    void render(){throw new AssertionError();}
    void input(int key,String text){throw new AssertionError();}
    void tap(float x,float y){throw new AssertionError();}
}
