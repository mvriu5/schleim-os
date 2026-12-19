package de.schleimos.tv;
import org.json.*;
import java.util.*;

/** Same genre cosine, medium and year overlap as the original library.
 * Sum the vote contributions once, then score each title in linear time. */
final class Recommendations {
    private final Map<String,Double> genres=new HashMap<>();
    private final Map<String,Integer> types=new HashMap<>();
    private final Map<Integer,Double> years=new HashMap<>();
    void add(JSONObject entry,int weight){
        if(weight==0)return;
        JSONArray g=entry.optJSONArray("genres");
        if(g!=null)for(int i=0;i<g.length();i++)genres.merge(g.optString(i),5*weight/Math.sqrt(g.length()),Double::sum);
        types.merge(entry.optString("type"),weight,Integer::sum);
        int year=entry.optInt("year");
        if(year>0)for(int d=-24;d<=24;d++)years.merge(year+d,weight*(1-Math.abs(d)/25.0),Double::sum);
    }
    private double score(JSONObject o,double ratingWeight){
        JSONArray g=o.optJSONArray("genres");
        double n=0;
        if(g!=null&&g.length()>0){
            for(int i=0;i<g.length();i++)n+=genres.getOrDefault(g.optString(i),0.0);
            n/=Math.sqrt(g.length());
        }
        return n+types.getOrDefault(o.optString("type"),0)+years.getOrDefault(o.optInt("year"),0.0)+ratingWeight*o.optDouble("rating",0);
    }
    JSONArray sort(Collection<JSONObject> source,int limit,double weight){
        Map<JSONObject,Double> values=new IdentityHashMap<>();
        for(JSONObject o:source)values.put(o,score(o,weight));
        List<JSONObject> out=new ArrayList<>(source);
        out.sort((a,b)->Double.compare(values.get(b),values.get(a)));
        return new JSONArray(out.subList(0,Math.min(out.size(),limit)));
    }
}
