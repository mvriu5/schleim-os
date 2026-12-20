package de.schleimos.tv;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import java.util.*;
import org.json.*;

/** Separate offline test APK, synthetic catalogue only. */
public class CatalogTest extends Activity {
    private static final String TAG="SchleimIndexTest";
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static JSONObject item(int id,String name)throws Exception{
        return new JSONObject().put("id","id"+id).put("title",name)
            .put("genres",new JSONArray().put("Drama")).put("synopsis","Test");
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        CatalogIndex index=new CatalogIndex(getCacheDir());
        try{
            index.clear();
            run(index);
            Log.i(TAG,"PASS");
        }catch(Throwable failure){Log.e(TAG,"FAIL",failure);}
        finally{index.clear();finish();}
    }
    private void run(CatalogIndex index)throws Exception{
        check(CatalogRank.available(),"JNI self-check");
        long stamp=System.currentTimeMillis()-10000;
        String scope=CatalogIndex.scope(new String[]{"prv","nfx","prv"});
        check(scope.equals("nfx,prv"),"provider order");
        String two=new JSONArray().put(item(1,"Übermorgen")).put(item(2,"Straße")).toString();
        check(index.update(scope,"movies",two,stamp)==2,"initial");
        index.close();
        check(index.find(scope,"uberm",true).contains("Übermorgen"),"reopen");
        check(index.find(scope,"strass",true).contains("Straße"),"folding");
        check(index.find(scope,"strase",true).contains("Straße"),"typo fallback");
        check(index.find(scope,"unbekannt",true).equals("[]"),"no unrelated hits");
        check(index.find("","strass",true).equals("[]"),"filters");
        check(index.update(scope,"movies",two,stamp+1)==0,"unchanged");
        String one=new JSONArray().put(item(2,"Wüste")).toString();
        check(index.update(scope,"movies",one,stamp+2)==2,"delete and update");
        check(index.update(scope,"movies",two,stamp)==0,"stale refresh");
        check(index.find(scope,"uber",true).equals("[]")&&index.find(scope,"strass",true).equals("[]"),"old terms");
        index.update(scope,"popular",one,stamp+3);
        check(new JSONArray(index.find(scope,"wus dra",true)).length()==1,"deduplication and genres");
        index.update("offline","popular",one,stamp-96*3600000L);
        check(index.find("offline","wus",true).contains("Wüste"),"offline availability");
        String metadata=new JSONArray().put(item(2,"Wüste").put("rating",8)).toString();
        check(index.update("offline","popular",metadata,stamp)==1,"metadata update");
        check(new JSONArray(index.find("offline","wus",true)).getJSONObject(0).getInt("rating")==8,"updated rating");
        index.update("old","popular",one,stamp-169*3600000L);
        check(index.find("old","wus",true).equals("[]"),"expiration");
        index.clear();
        check(index.find(scope,"wus",true).equals("[]"),"clear");
        Log.i(TAG,"OK persistence, provider isolation, delta, stale, genres, expiration, clear");
        List<String> titles=new ArrayList<>();
        for(int batch=0;batch<4;batch++){
            JSONArray list=new JSONArray();
            for(int j=0;j<30;j++){
                int id=batch*30+j;
                String name=(id%3==0?"Der Planet ":"Planet der Sterne ")+id;
                titles.add(CatalogIndex.fold(name));
                list.put(item(id,name));
            }
            index.update("","cat"+batch,list.toString(),stamp+batch);
        }
        check(new JSONArray(index.find("","planet",true)).length()==15,"three local rows");
        for(String q:new String[]{"planet","planet dra","sterne","der pla","planet 2","plnaet","unbekannt"}){
            char[] expected=CatalogRank.rank(titles,q,false),actual=CatalogRank.rank(titles,q,true);
            for(int i=0;i<titles.size();i++)check(expected[i]==actual[i],"score");
            check(index.find("",q,false).equals(index.find("",q,true)),"order");
        }
        for(String q:new String[]{"planet","planet dra"}){
            long[][] samples=new long[4][31];
            for(int i=-8;i<31;i++){
                for(int n=0;n<4;n++){
                    int mode=(n+i+8)%4;
                    long start=System.nanoTime();
                    if(mode<2)CatalogRank.rank(titles,q,mode==1);
                    else check(index.find("",q,mode==3).length()>2,"empty search");
                    if(i>=0)samples[mode][i]=System.nanoTime()-start;
                }
            }
            for(int i=0;i<4;i++){
                Arrays.sort(samples[i]);
                Log.i(TAG,"words="+q.split(" ").length+" "+new String[]{"Java","JNI","SQL+Java","SQL+JNI"}[i]+
                    " median_us="+samples[i][15]/1000+" p95_us="+samples[i][29]/1000);
            }
        }
    }
}
