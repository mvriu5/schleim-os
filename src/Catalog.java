package de.schleimos.tv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Unofficial JustWatch catalog query. No app inventory, device IDs or local history. */
final class Catalog {
    // Thirty titles give six rows per fetch; image prefetch is managed by the UI.
    private static final int BATCH=30;
    private static final Pattern IMDB=Pattern.compile("tt[0-9]{7,10}");
    private static final Pattern VIDEO=Pattern.compile("[a-zA-Z0-9_-]{11}");
    private static final Pattern ADS=Pattern.compile(" (Standard )?with Ads$");
    private static final Pattern TRACKER=Pattern.compile("(?i)(utm_.*|(?:at|ct|itscg|itsct|tag|ref|campaign|affiliate|affid)=.*)");
    private static final String[] KINDS={"Abo","Gratis","Leihen","Kaufen"};
    private static final String FIELDS =
        "){edges{node{id objectType content(country:DE,language:de){title originalReleaseYear posterUrl "
        + "externalIds{imdbId} shortDescription runtime scoring{imdbScore} genres{translation(language:de)} "
        + "backdrops{backdropUrl} clips(providers:[YOUTUBE],first:2){externalId}} "
        + "offers(country:DE,platform:WEB){monetizationType presentationType package{shortName clearName} standardWebURL}"
        + "}}}}";
    private static final String[][] PROVIDERS={
        {"nfx","nfx","nfa"},{"prv","amp"},{"dnp","dnp"},{"wow","sko"},
        {"atv","atp"},{"pmp","pmp"},{"hbo","mxx"},{"rtl","rps"},{"joy","jyn","jpl"},
        {"ard","dem"},{"zdf","zdf"},{"crn","cru"},{"mgn","etv"},{"mubi","mbi"},{"ytp","ytr"}
    };
    private static final Map<String,String> PROVIDER_IDS=new HashMap<>();
    static {
        for(String[] pair:PROVIDERS)for(int j=1;j<pair.length;j++)PROVIDER_IDS.put(pair[j],pair[0]);
    }

    static String browse(String[] providers,String category) throws Exception {
        JSONArray packages=new JSONArray();
        if(providers!=null) for(String[] pair:PROVIDERS) for(String selected:providers) {
            if(!pair[0].equals(selected)) continue;
            for(int i=1;i<pair.length;i++) packages.put(pair[i]);
            break;
        }
        if(providers!=null && providers.length>0 && packages.length()==0) return "[]";
        String types="movies".equals(category)?"MOVIE":"shows".equals(category)?"SHOW":"MOVIE,SHOW";
        String sort="new".equals(category)?"sortBy:RELEASE_YEAR,":"";
        String filters=packages.length()>0?",packages:"+packages:"";
        String query="{popularTitles(country:DE,first:"+BATCH+","+sort+"filter:{objectTypes:["+types+"]"
            +",monetizationTypes:[FLATRATE,FREE,ADS]"+filters+"}"+FIELDS;
        return request(query,new JSONObject());
    }

    static String provider(String name) {
        String n=name.toLowerCase(Locale.ROOT);
        if(n.startsWith("netflix")) return "com.netflix.ninja";
        if(n.contains("prime video")||n.equals("amazon video")||n.endsWith("amazon channel")) return "com.amazon.firebat";
        if(n.startsWith("disney")) return "com.disney.disneyplus";
        if(n.startsWith("ard")) return "de.swr.ard.avp.mobile.android.amazon";
        if(n.startsWith("zdf")) return "com.zdf.android.mediathek";
        if(n.equals("wow")) return "de.sky.online";
        if(n.equals("hbo max")||n.equals("max")) return "com.hbo.hbonow";
        if(n.startsWith("paramount+")) return "com.cbs.ca";
        if(n.equals("youtube")) return "com.amazon.firetv.youtube";
        if(n.startsWith("apple tv")) return "com.apple.atve.amazon.appletv";
        if(n.equals("joyn")) return "de.prosiebensat1digital.seventv";
        if(n.startsWith("plex")) return "com.plexapp.android";
        if(n.startsWith("pluto tv")) return "tv.pluto.android";
        if(n.startsWith("rtl+"))return "de.rtli.tvnow";
        if(n.startsWith("crunchyroll"))return "com.crunchyroll.crunchyroid";
        if(n.startsWith("mubi"))return "com.mubi";
        if(n.startsWith("magentatv"))return "de.telekom.magentatv.firetv";
        return "";
    }

    // Cancellation is per query. Never run HttpURLConnection.disconnect on
    // the UI thread: Android may wait for an in-flight read.
    static final class Search {
        private volatile boolean cancelled;
        private volatile HttpURLConnection connection;
        void cancel(Executor cleanup){
            cancelled=true;
            HttpURLConnection active=connection;
            if(active!=null)cleanup.execute(active::disconnect);
        }
        void check() throws IOException {
            if(cancelled)throw new IOException("Cancelled");
        }
    }

    static String search(String term, Search job) throws Exception {
        job.check();
        term=term.trim();
        if(term.isEmpty()) return browse(null,"popular");
        if(term.length()>128) return "[]";
        return request("query Search($q:String!){popularTitles(country:DE,first:"+BATCH+",filter:{searchQuery:$q}"+FIELDS,
            new JSONObject().put("q",term),job);
    }

    // Called only for an explicit trailer request. Never open external URLs from metadata.
    static String trailer(String imdbId,boolean series) throws Exception {
        if(imdbId==null || !imdbId.matches("tt[0-9]{7,10}")) return "";
        JSONObject meta=metadata("https://v3-cinemeta.strem.io/meta/"+(series?"series/":"movie/")+imdbId+".json",2000000).optJSONObject("meta");
        if(meta==null || !imdbId.equals(meta.optString("id"))) return "";
        JSONArray clips=meta.optJSONArray("trailers");
        for(int i=0;clips!=null && i<Math.min(4,clips.length());i++){
            JSONObject item=clips.optJSONObject(i);
            if(item==null || !"Trailer".equals(item.optString("type"))) continue;
            String id=item.optString("source");
            if(!id.matches("[A-Za-z0-9_-]{11}")) continue;
            try{
                JSONObject video=metadata("https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v="+id+"&format=json",16384);
                String channel=video.optString("author_url");
                if(channel.matches("(?i)https://www[.]youtube[.]com/@(?:Netflix|NetflixDE|WarnerBros|WarnerBrosPictures|WarnerBrosDE|PrimeVideo|PrimeVideoDE|AmazonMGMStudios|UniversalPictures|UniversalPicturesDE|SonyPictures|SonyPicturesDE|ParamountPictures|ParamountPlus|Disney|DisneyPlus|DisneyAnimation|WaltDisneyStudios|Marvel|MarvelEntertainment|Pixar|StarWars|AppleTV|AppleTVPlus|HBO|HBOMax|Max|Hulu|Peacock|FXNetworks|Showtime|AMC|LionsgateMovies|20thCenturyStudios|SearchlightPictures|FocusFeatures|A24|DC|SonyPicturesAnimation|DreamWorks|illumination|Crunchyroll|ConstantinFilm|STUDIOCANALGermany|LEONINEStudios)"))
                    return id;
            } catch(IOException unavailable){ /* Deleted, private or unavailable video. */ }
        }
        return "";
    }

    private static JSONObject metadata(String url,int limit) throws Exception {
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(2500);
        conn.setReadTimeout(3000);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("User-Agent","SchleimOS/1.0");
        try {
            if(conn.getResponseCode()!=200) return new JSONObject();
            try(InputStream in=conn.getInputStream()){
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(data.size()+n>limit) return new JSONObject();
                    data.write(buffer,0,n);
                }
                return new JSONObject(data.toString("UTF-8"));
            }
        } finally {conn.disconnect();}
    }

    private static String request(String query,JSONObject variables) throws Exception {
        return request(query,variables,null);
    }

    private static String request(String query,JSONObject variables,Search job) throws Exception {
        byte[] body=new JSONObject().put("query",query)
            .put("variables",variables).toString().getBytes("UTF-8");
        HttpURLConnection conn=(HttpURLConnection)new URL("https://apis.justwatch.com/graphql").openConnection();
        conn.setConnectTimeout(3500);
        conn.setReadTimeout(5500);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setDoOutput(true);
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type","application/json");
        conn.setRequestProperty("User-Agent","SchleimOS/1.0");
        conn.setFixedLengthStreamingMode(body.length);
        ByteArrayOutputStream result=new ByteArrayOutputStream(65536);
        boolean complete=false;
        try {
            if(job!=null){job.connection=conn;job.check();}
            try(OutputStream out=conn.getOutputStream()){out.write(body);}
            if(conn.getResponseCode()!=200) throw new IOException("Katalog HTTP "+conn.getResponseCode());
            try(InputStream in=conn.getInputStream()){
                byte[] buffer=new byte[8192];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(job!=null)job.check();
                    if(result.size()+n>1500000) throw new IOException("Katalogantwort zu groß");
                    result.write(buffer,0,n);
                }
                complete=true;
            }
        } finally {
            if(job!=null)job.connection=null;
            if(!complete)conn.disconnect();
        }
        if(job!=null)job.check();
        return parseRows(result.toString("UTF-8"));
    }

    private static String parseRows(String json) throws Exception {
        JSONArray edges=new JSONObject(json).getJSONObject("data")
            .getJSONObject("popularTitles").getJSONArray("edges");
        JSONArray rows=new JSONArray();
        HashSet<String> ids=new HashSet<>();
        for(int i=0;i<edges.length()&&rows.length()<BATCH;i++){
            JSONObject edge=edges.optJSONObject(i);
            JSONObject node=edge==null?null:edge.optJSONObject("node");
            if(node==null) continue;
            JSONObject info=node.optJSONObject("content");
            String type=node.optString("objectType");
            if(info==null || !("SHOW".equals(type)||"MOVIE".equals(type))) continue;
            String id=node.optString("id",""),title=info.optString("title","").trim();
            if(id.isEmpty()||title.isEmpty()||!ids.add(id))continue;
            String poster=image(info.optString("posterUrl",""),"/poster/","s332");
            String backdrop=image(first(info,"backdrops","backdropUrl"),"/backdrop/","s1440");
            JSONArray scenes=new JSONArray(), art=info.optJSONArray("backdrops");
            for(int j=1;art!=null && j<art.length() && scenes.length()<2;j++){
                JSONObject entry=art.optJSONObject(j);
                if(entry==null)continue;
                String scene=image(entry.optString("backdropUrl",""),"/backdrop/","s1440");
                if(!scene.isEmpty()&&!scene.equals(backdrop))scenes.put(scene);
            }
            String trailer=first(info,"clips","externalId");
            JSONArray genres=new JSONArray(), source=info.optJSONArray("genres");
            for(int j=0;source!=null && j<source.length();j++){
                JSONObject genre=source.optJSONObject(j);
                if(genre!=null && !genre.isNull("translation")) genres.put(genre.getString("translation"));
            }
            JSONObject score=info.optJSONObject("scoring");
            JSONObject external=info.optJSONObject("externalIds");
            String imdb=external==null?"":external.optString("imdbId","");
            rows.put(new JSONObject().put("title",title).put("id",id)
                .put("imdbId",IMDB.matcher(imdb).matches()?imdb:"")
                .put("synopsis",info.isNull("shortDescription")?"":info.optString("shortDescription"))
                .put("rating",score==null?0:score.optDouble("imdbScore",0)).put("duration",info.optInt("runtime",0))
                .put("genres",genres).put("backdrop",backdrop).put("backdrops",scenes)
                .put("trailer",VIDEO.matcher(trailer).matches()?trailer:"")
                .put("year",info.optInt("originalReleaseYear",0)).put("poster",poster)
                .put("type","SHOW".equals(type)?"Serie":"Film")
                .put("offers",offers(node.optJSONArray("offers"))));
        }
        return rows.toString();
    }

    private static String image(String path,String prefix,String profile){
        return path.startsWith(prefix)?"https://images.justwatch.com"+
            path.replace("{profile}",profile).replace("{format}","webp"):"";
    }

    private static String first(JSONObject obj,String list,String key){
        JSONArray a=obj.optJSONArray(list);
        JSONObject entry=a==null?null:a.optJSONObject(0);
        return entry==null?"":entry.optString(key,"");
    }

    private static JSONArray offers(JSONArray items) throws Exception {
        Map<String,JSONObject> unique=new LinkedHashMap<>();
        for(int i=0;items!=null && i<items.length();i++){
            JSONObject item=items.optJSONObject(i);
            if(item==null || item.optJSONObject("package")==null) continue;
            String quality=item.optString("presentationType");
            if(!("SD".equals(quality)||"HD".equals(quality)||"_4K".equals(quality))) continue;
            String kind;
            switch(item.optString("monetizationType")){
                case "FLATRATE":kind="Abo";break;
                case "ADS":case "FREE":kind="Gratis";break;
                case "RENT":kind="Leihen";break;
                case "BUY":kind="Kaufen";break;
                default:continue;
            }
            JSONObject pack=item.getJSONObject("package");
            String name=pack.optString("clearName","").trim();
            if(name.endsWith(" with Ads"))name=ADS.matcher(name).replaceFirst("");
            String url=item.optString("standardWebURL","");
            if(name.isEmpty()) continue;
            if(!url.startsWith("https://")) url="";
            // Providers often list the same title for every quality and season.
            // Skip redundant entries before normalizing their query parameters.
            String key=name+"|"+kind;
            JSONObject previous=unique.get(key);
            if(previous!=null && (url.isEmpty()||(!"Netflix".equals(name)&&!previous.getString("url").isEmpty())))continue;
            String provider=PROVIDER_IDS.get(pack.optString("shortName"));
            if(provider==null)provider="";
            int q=url.indexOf('?');
            if(q>=0){
                StringBuilder clean=new StringBuilder(url.substring(0,q));
                for(String pair:url.substring(q+1).split("&")){
                    if(TRACKER.matcher(pair).matches()) continue;
                    clean.append(clean.length()==q?'?':'&').append(pair);
                }
                url=clean.toString();
            }
            // Netflix sometimes lists several seasons. Prefer the earliest title identifier.
            if(previous!=null&&!previous.getString("url").isEmpty()&&previous.getString("url").compareTo(url)<=0)continue;
            unique.put(key,new JSONObject().put("name",name).put("url",url).put("kind",kind).put("provider",provider).put("appId",provider(name)));
        }
        JSONArray result=new JSONArray();
        for(String kind:KINDS)
            for(JSONObject row:unique.values()) if(row.getString("kind").equals(kind)) result.put(row);
        return result;
    }
}
