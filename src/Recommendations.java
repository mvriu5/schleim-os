package de.schleimos.tv;
import org.json.*;
import java.util.*;

/** Aggregate signed preferences once. Rating and release proximity refine genre matches. */
final class Recommendations {
    private static final class Genre {
        double sum;
        int votes;
        void add(double value){sum+=value;votes++;}
        double affinity(){return sum/Math.sqrt(votes);}
    }
    private final Map<String,Genre> genres=new HashMap<>();
    private final Map<String,Integer> types=new HashMap<>();
    private final Map<Integer,Double> years=new HashMap<>();
    private int votes;
    private double anchorRating;

    private static double rating(JSONObject entry){
        double r=entry.optDouble("rating",0);
        return r>0&&r<=10?r:0;
    }
    void add(JSONObject entry,int weight){
        if(weight==0)return;
        // A single catalogue title carries an IMDb score. Saved user votes
        // carry a separate 1..5 value and should never become rating anchors.
        votes++;
        anchorRating=votes==1&&weight>0&&!entry.has("value")?rating(entry):0;
        JSONArray g=entry.optJSONArray("genres");
        if(g!=null&&g.length()>0){
            double contribution=5*weight/Math.sqrt(g.length());
            for(int i=0;i<g.length();i++){
                String name=g.optString(i);
                if(!name.isEmpty())genres.computeIfAbsent(name,k->new Genre()).add(contribution);
            }
        }
        String type=entry.optString("type");
        if(!type.isEmpty())types.merge(type,weight,Integer::sum);
        int year=entry.optInt("year");
        if(year>0)for(int d=-24;d<=24;d++)years.merge(year+d,weight*(1-Math.abs(d)/25.0),Double::sum);
    }
    private double score(JSONObject o,double ratingWeight){
        JSONArray g=o.optJSONArray("genres");
        double n=0;
        if(g!=null&&g.length()>0){
            for(int i=0;i<g.length();i++){
                Genre genre=genres.get(g.optString(i));
                if(genre!=null)n+=genre.affinity();
            }
            n/=Math.sqrt(g.length());
        }
        // Common types and decades must not drown out a rarer favourite genre.
        int year=o.optInt("year");
        double context=types.getOrDefault(o.optString("type"),0)+(year>0?years.getOrDefault(year,0.0):0);
        double r=rating(o);
        double quality=r>0?(r-6)*ratingWeight:0;
        if(anchorRating>0&&r>0)quality+=.3*Math.max(0,1-Math.abs(r-anchorRating)/3);
        return n+context/Math.max(1,votes)+quality;
    }

    private static final class Match implements Comparable<Match> {
        final JSONObject item;
        final double score;
        final int order;
        Match(JSONObject item,double score,int order){this.item=item;this.score=score;this.order=order;}
        public int compareTo(Match other){
            int d=Double.compare(score,other.score);
            return d!=0?d:Integer.compare(other.order,order);
        }
    }
    JSONArray sort(Collection<JSONObject> source,int limit,double weight){
        int count=Math.min(limit,source.size());
        if(count<=0)return new JSONArray();
        // Keep only the best matches for the short detail and personal lists.
        PriorityQueue<Match> best=new PriorityQueue<>(count);
        int order=0;
        for(JSONObject o:source){
            double value=score(o,weight);
            if(best.size()==count){
                if(value<=best.peek().score)continue;
                best.remove();
            }
            best.add(new Match(o,value,order++));
        }
        JSONObject[] result=new JSONObject[best.size()];
        for(int i=result.length-1;i>=0;i--)result[i]=best.remove().item;
        return new JSONArray(Arrays.asList(result));
    }
}
