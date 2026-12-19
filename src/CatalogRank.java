package de.schleimos.tv;

import java.util.List;

/** Re-rank one bounded SQLite result in a single JNI call. No shared scratch buffers. */
final class CatalogRank {
    private static native boolean score(char[] batch,int count,int queryLength);
    private static boolean available=load();
    private static boolean load(){
        try{
            System.loadLibrary("catalog");
            char[] probe={0,'a',1,'a'};
            return score(probe,1,1)&&probe[0]==6;
        }catch(LinkageError unavailable){return false;}
    }
    static boolean available(){return available;}

    static char[] rank(List<String> titles,String query,boolean nativeMode){
        int n=titles.size(),size=n+query.length();
        if(nativeMode&&available&&n<=128&&query.length()<=256){
            for(String title:titles)size+=1+title.length();
            if(size<=131072){
                char[] data=new char[size];
                query.getChars(0,query.length(),data,n);
                int at=n+query.length();
                for(String title:titles){
                    data[at++]=(char)title.length();
                    title.getChars(0,title.length(),data,at);
                    at+=title.length();
                }
                if(score(data,n,query.length()))return data;
            }
        }
        char[] result=new char[n];
        String[] tokens=query.split(" ");
        for(int i=0;i<n;i++)result[i]=(char)relevance(titles.get(i),query,tokens);
        return result;
    }

    private static int relevance(String title,String query,String[] tokens){
        if(title.startsWith(query))return title.length()==query.length()?6:5;
        if(title.contains(query))return title.contains(" "+query)?4:3;
        String[] words=title.split(" ");
        int value=2;
        for(String token:tokens){
            int hit=0;
            for(String word:words){
                if(word.startsWith(token)){hit=2;break;}
                if(near(word,token))hit=1;
            }
            if(hit==0)return 0;
            value=Math.min(value,hit);
        }
        return value;
    }
    private static boolean near(String word,String token){
        if(token.length()<4||word.length()+1<token.length())return false;
        int i=0;
        while(i<word.length()&&i<token.length()&&word.charAt(i)==token.charAt(i))i++;
        if(i==token.length())return true;
        String tail=token.substring(i+1);
        return word.startsWith(tail,i)||word.startsWith(tail,i+1)||word.startsWith(token.substring(i),i+1)||
            (i+1<word.length()&&i+1<token.length()&&word.charAt(i)==token.charAt(i+1)&&
             word.charAt(i+1)==token.charAt(i)&&word.startsWith(token.substring(i+2),i+2));
    }
}
