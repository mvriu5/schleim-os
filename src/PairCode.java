package de.schleimos.tv;

/** QR version 2-L, byte mode, mask 0. Only the local IPv4 URL is encoded, never the PIN. */
final class PairCode {
    private final boolean[][] bits=new boolean[25][25],reserved=new boolean[25][25];
    private void set(int x,int y,boolean on){reserved[y][x]=true;bits[y][x]=on;}
    private void target(int x,int y){
        for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++){
            if(x+i<0||x+i>=25||y+j<0||y+j>=25)continue;
            int r=Math.max(Math.abs(i),Math.abs(j));
            set(x+i,y+j,r<=1||r==3);
        }
    }
    private static int mul(int a,int b){
        int result=0;
        for(;b>0;b>>=1){
            if((b&1)!=0)result^=a;
            a=(a<<1)^((a&128)!=0?0x11d:0);
        }
        return result;
    }
    boolean[][] encode(String url){
        if(!url.matches("http://[0-9.]{7,15}:8787"))return null;
        int[] data=new int[44];
        data[0]=64|(url.length()>>4);data[1]=(url.length()&15)<<4;
        for(int i=0;i<url.length();i++){
            int v=url.charAt(i);
            data[i+1]|=v>>4;data[i+2]=(v&15)<<4;
        }
        for(int i=url.length()+2;i<34;i++)data[i]=(i-url.length())%2==0?236:17;
        int[] generator={216,194,159,111,199,94,95,113,157,193};
        for(int i=0;i<34;i++){
            int n=data[i]^data[34];
            for(int j=0;j<10;j++)data[34+j]=(j==9?0:data[35+j])^mul(generator[j],n);
        }
        target(3,3);target(21,3);target(3,21);
        for(int i=8;i<17;i++){set(6,i,i%2==0);set(i,6,i%2==0);}
        for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)set(18+x,18+y,Math.max(Math.abs(x),Math.abs(y))!=1);
        for(int i=0;i<15;i++){
            boolean on=((0x77c4>>i)&1)!=0;
            if(i<=7)set(8,i<6?i:i+1,on);else set(i==8?7:14-i,8,on);
            if(i<8)set(24-i,8,on);else set(8,10+i,on);
        }
        set(8,17,true);
        int n=0;
        for(int right=24;right>=1;right-=2){
            if(right==6)right=5;
            for(int v=0;v<25;v++)for(int x=right;x>=right-1;x--){
                int y=((right+1)&2)==0?24-v:v;
                if(reserved[y][x])continue;
                boolean on=n<352&&((data[n/8]>>(7-n%8))&1)!=0;
                bits[y][x]=on^((x+y)%2==0);
                n++;
            }
        }
        return bits;
    }
}
