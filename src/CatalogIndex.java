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
    private static final long TTL=72*3600000L;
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
            if(!service.matches("[a-z0-9]{2,12}"))throw new IllegalArgumentException();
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
        Map<String,String> before=new HashMap<>();
        try(Cursor c=db.rawQuery("SELECT item,payload FROM entries WHERE scope=? AND category=?",args)){
            while(c.moveToNext())before.put(c.getString(0),c.getString(1));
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
                if(payload.equals(before.remove(key)))continue;
                db.delete("entries","scope=? AND category=? AND item=?",new String[]{scope,category,key});
                db.execSQL("INSERT INTO entries(scope,category,item,payload) VALUES(?,?,?,?)",new Object[]{scope,category,key,payload});
                JSONArray genres=item.optJSONArray("genres");
                db.execSQL("INSERT INTO terms(docid,title,genres) VALUES(last_insert_rowid(),?,?)",
                    new Object[]{fold(item.getString("title")),genres==null?"":fold(genres.join(" "))});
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
        Set<String> seen=new HashSet<>();
        String sql="SELECT e.rowid,e.item,terms.title FROM terms JOIN entries e ON e.rowid=terms.docid "+
            "JOIN batches b ON e.scope=b.scope AND e.category=b.category "+
            "WHERE terms MATCH ? AND e.scope=? AND b.stamp BETWEEN ? AND ? ORDER BY b.stamp DESC,e.rowid LIMIT 120";
        try(Cursor c=db.rawQuery(sql,new String[]{match,scope,Long.toString(now-TTL),Long.toString(now)})){
            while(c.moveToNext())if(seen.add(c.getString(1))){
                keys.add(c.getString(0));titles.add(c.getString(2));
            }
        }
        if(keys.isEmpty())return "[]";
        char[] scores=CatalogRank.rank(titles,q,nativeMode);
        // Fetch full metadata only for the five winners. Genre-only hits rank last.
        List<String> best=new ArrayList<>(5);
        for(int s=6;s>=0&&best.size()<5;s--)for(int i=0;i<keys.size()&&best.size()<5;i++)
            if(scores[i]==s)best.add(keys.get(i));
        Map<String,String> data=new HashMap<>();
        try(Cursor c=db.rawQuery("SELECT rowid,payload FROM entries WHERE rowid IN ("+TextUtils.join(",",best)+")",null)){
            while(c.moveToNext())data.put(c.getString(0),c.getString(1));
        }
        List<String> hits=new ArrayList<>();
        for(String key:best)if(data.containsKey(key))hits.add(data.get(key));
        return "["+TextUtils.join(",",hits)+"]";
    }
    void clear(){close();SQLiteDatabase.deleteDatabase(file);}
    void close(){if(db!=null){db.close();db=null;}}
}
