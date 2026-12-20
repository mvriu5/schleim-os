package de.schleimos.tv;
import java.util.*;
import org.json.*;

public final class RecommendationsTest {
    private static JSONObject film(String genre,int year,double rating)throws Exception{
        return new JSONObject().put("genres",new JSONArray().put(genre)).put("year",year)
            .put("rating",rating).put("type","Film");
    }
    private static void first(Recommendations ranking,JSONObject winner,JSONObject other){
        JSONArray result=ranking.sort(Arrays.asList(other,winner),1,.04);
        if(result.length()!=1||result.optJSONObject(0)!=winner)throw new AssertionError(result.toString());
    }
    public static void main(String[] args)throws Exception{
        Recommendations similar=new Recommendations();
        similar.add(film("Drama",2023,7),1);
        JSONObject ideal=film("Drama",2023,7);
        first(similar,ideal,film("Comedy",2023,10));
        first(similar,ideal,film("Drama",2001,7));
        first(similar,ideal,film("Drama",2023,9));
        first(similar,ideal,film("Drama",2023,0));
        Recommendations personal=new Recommendations();
        for(int i=0;i<70;i++)personal.add(film("Drama",2023,0),1);
        personal.add(film("SciFi",1980,0),2);
        personal.add(film("Horror",2023,0),-2);
        personal.add(film("Comedy",2023,0),0);
        first(personal,film("SciFi",1980,7),film("Comedy",2023,9));
        first(personal,film("Comedy",2023,5),film("Horror",2023,10));
        first(personal,film("Drama",2023,9),film("Drama",2023,5));
        List<JSONObject> all=new ArrayList<>();
        for(int i=0;i<100;i++)all.add(film("Drama",2023,i%4+5));
        JSONArray full=personal.sort(all,100,.05),top=personal.sort(all,15,.05);
        for(int i=0;i<15;i++)if(top.optJSONObject(i)!=full.optJSONObject(i)||top.optJSONObject(i)!=all.get(i*4+3))throw new AssertionError();
        if(personal.sort(all,0,.05).length()!=0)throw new AssertionError();
        System.out.println("OK  Personal votes, release years, similar ratings, stable top matches");
    }
}
