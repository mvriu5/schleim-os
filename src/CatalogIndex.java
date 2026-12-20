package de.schleimos.tv;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.text.TextUtils;
import java.io.File;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Derived cache. All calls, including close and clear, run on one worker. */
final class CatalogIndex {
    static final long TTL=7*24*3600000L;
    private static final int RESULTS=15;
    private static final Pattern SERVICE=Pattern.compile("[a-z0-9]{2,12}");
    private static final Pattern MARKS=Pattern.compile("\\p{M}+"),BREAKS=Pattern.compile("[^\\p{L}\\p{N}]+");
    private final File file;
    private SQLiteDatabase db;
    CatalogIndex(File dir){file=new File(dir,"catalog-v1.db");}
    private void open(){
        if(db!=null)return;
        SQLiteDatabase next=SQLiteDatabase.openOrCreateDatabase(file,null);
        try{
            next.setMaximumSize(8L*1024*1024);
            next.execSQL("CREATE TABLE IF NOT EXISTS batches(scope TEXT,category TEXT,stamp INTEGER,PRIMARY KEY(scope,category))");
            next.execSQL("CREATE TABLE IF NOT EXISTS entries(rowid INTEGER PRIMARY KEY,scope TEXT,category TEXT,item TEXT,payload TEXT,UNIQUE(scope,category,item))");
            next.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS terms USING fts4(title,genres)");
            next.execSQL("CREATE TRIGGER IF NOT EXISTS discard AFTER DELETE ON entries BEGIN DELETE FROM terms WHERE docid=old.rowid; END");
            next.execSQL("CREATE TRIGGER IF NOT EXISTS expire AFTER DELETE ON batches BEGIN DELETE FROM entries WHERE scope=old.scope AND category=old.category; END");
            db=next;
        }finally{if(db==null)next.close();}
    }
    static String scope(String[] services){
        TreeSet<String> ids=new TreeSet<>();
        for(String service:services){
            if(!SERVICE.matcher(service).matches())throw new IllegalArgumentException();
            ids.add(service);
        }
        return TextUtils.join(",",ids);
    }
    static String fold(String value){
        String s=Normalizer.normalize(value.toLowerCase(Locale.ROOT),Normalizer.Form.NFKD).replace("ß","ss");
        return BREAKS.matcher(MARKS.matcher(s).replaceAll("")).replaceAll(" ").trim();
    }
    // The source timestamp is the catalogue fetch time, never the last search time.
    int update(String scope,String category,String json,long stamp)throws JSONException{
        open();
        String[] args={scope,category};
        try(Cursor c=db.rawQuery("SELECT stamp FROM batches WHERE scope=? AND category=?",args)){
            if(c.moveToFirst()&&c.getLong(0)>=stamp)return 0;
        }
        JSONArray rows=new JSONArray(json);
        if(rows.length()>30)throw new JSONException("Unbounded batch");
        Map<String,String[]> before=new HashMap<>();
        try(Cursor c=db.rawQuery("SELECT e.item,e.payload,t.title,t.genres FROM entries e "+
                "LEFT JOIN terms t ON t.docid=e.rowid WHERE e.scope=? AND e.category=?",args)){
            while(c.moveToNext())before.put(c.getString(0),new String[]{c.getString(1),c.getString(2),c.getString(3)});
        }
        int changes=0;
        db.beginTransaction();
        try{
            db.execSQL("INSERT OR IGNORE INTO batches VALUES(?,?,?)",new Object[]{scope,category,stamp});
            db.execSQL("UPDATE batches SET stamp=? WHERE scope=? AND category=?",new Object[]{stamp,scope,category});
            for(int i=0;i<rows.length();i++){
                JSONObject item=rows.getJSONObject(i);
                String key=item.getString("id"),payload=item.toString();
                if(payload.length()>65536)continue;
                String[] prior=before.remove(key);
                if(prior!=null&&payload.equals(prior[0])&&prior[1]!=null)continue;
                JSONArray genres=item.optJSONArray("genres");
                String title=fold(item.getString("title")),tags=genres==null?"":fold(genres.join(" "));
                // Changes to offers, artwork and ratings do not affect the FTS index.
                if(prior!=null&&title.equals(prior[1])&&tags.equals(prior[2])){
                    db.execSQL("UPDATE entries SET payload=? WHERE scope=? AND category=? AND item=?",
                        new Object[]{payload,scope,category,key});
                    changes++;
                    continue;
                }
                db.delete("entries","scope=? AND category=? AND item=?",new String[]{scope,category,key});
                db.execSQL("INSERT INTO entries(scope,category,item,payload) VALUES(?,?,?,?)",new Object[]{scope,category,key,payload});
                db.execSQL("INSERT INTO terms(docid,title,genres) VALUES(last_insert_rowid(),?,?)",
                    new Object[]{title,tags});
                changes++;
            }
            for(String key:before.keySet()){
                db.delete("entries","scope=? AND category=? AND item=?",new String[]{scope,category,key});
                changes++;
            }
            db.execSQL("DELETE FROM batches WHERE stamp<? OR rowid IN (SELECT rowid FROM batches ORDER BY stamp DESC LIMIT -1 OFFSET 16)",
                new Object[]{System.currentTimeMillis()-TTL});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return changes;
    }
    String find(String scope,String text,boolean nativeMode){
        String q=fold(text);
        if(q.length()<2||q.length()>128)return "[]";
        open();
        long now=System.currentTimeMillis();
        String match=q.replace(" ","* ")+"*";
        List<String> titles=new ArrayList<>(),keys=new ArrayList<>();
        long from=now-TTL;
        candidates(scope,from,now,match,titles,keys);
        // A spelling error never reaches the ranker through a prefix-only MATCH.
        // Retry on a bounded list of titles, without loading every JSON payload.
        boolean fallback=keys.isEmpty()&&q.length()>=4;
        if(fallback)candidates(scope,from,now,null,titles,keys);
        if(keys.isEmpty())return "[]";
        char[] scores=CatalogRank.rank(titles,q,nativeMode);
        List<String> best=new ArrayList<>(RESULTS);
        for(int s=6;s>=(fallback?1:0)&&best.size()<RESULTS;s--)for(int i=0;i<keys.size()&&best.size()<RESULTS;i++)
            if(scores[i]==s)best.add(keys.get(i));
        if(best.isEmpty())return "[]";
        Map<String,String> data=new HashMap<>();
        try(Cursor c=db.rawQuery("SELECT rowid,payload FROM entries WHERE rowid IN ("+TextUtils.join(",",best)+")",null)){
            while(c.moveToNext())data.put(c.getString(0),c.getString(1));
        }
        List<String> hits=new ArrayList<>();
        for(String key:best)if(data.containsKey(key))hits.add(data.get(key));
        return "["+TextUtils.join(",",hits)+"]";
    }
    private void candidates(String scope,long from,long now,String match,List<String> titles,List<String> keys){
        Set<String> seen=new HashSet<>();
        String sql="SELECT e.rowid,e.item,terms.title FROM terms JOIN entries e ON e.rowid=terms.docid "+
            "JOIN batches b ON e.scope=b.scope AND e.category=b.category "+
            "WHERE e.scope=? AND b.stamp BETWEEN ? AND ? "+(match==null?"":"AND terms MATCH ? ")+
            "ORDER BY b.stamp DESC,e.rowid LIMIT 120";
        String[] args=match==null?new String[]{scope,Long.toString(from),Long.toString(now)}:
            new String[]{scope,Long.toString(from),Long.toString(now),match};
        try(Cursor c=db.rawQuery(sql,args)){
            while(c.moveToNext())if(seen.add(c.getString(1))){
                keys.add(c.getString(0));titles.add(c.getString(2));
            }
        }
    }
    void clear(){close();SQLiteDatabase.deleteDatabase(file);}
    void close(){if(db!=null){db.close();db=null;}}
}
