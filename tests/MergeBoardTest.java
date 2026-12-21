package de.schleimos.tv;

import java.util.Random;
import static de.schleimos.tv.MergeBoard.*;

public class MergeBoardTest {
    public static void main(String[] args){
        class Sounds implements Effects {
            int lands,pops;
            public void land(int level,float speed){assert speed>0;lands++;}
            public void pop(float x,float y,int level,int points){pops++;}
        }
        Sounds sounds=new Sounds();
        MergeBoard b=new MergeBoard(new Random(5),sounds);
        b.drop();b.drop();
        assert b.blobs.size()==1;
        for(int i=0;i<180;i++)b.step();
        assert !b.over && b.danger==0;
        assert sounds.lands==1 && sounds.pops==0;
        b.drop();
        for(int i=0;i<180;i++)b.step();
        assert b.blobs.size()==1 && b.score>0;
        assert sounds.lands==1 && sounds.pops==1;
        b.current=0;
        b.drop();
        for(int i=0;i<120;i++)b.step();
        assert sounds.lands==2 && sounds.pops==1;
        b=new MergeBoard(new Random(6),(x,y,l,p)->{});
        b.blobs.add(new Blob(0,600,600));
        b.blobs.add(new Blob(0,640,600));
        b.blobs.add(new Blob(1,650,600));
        b.step();
        assert b.combo==2 && b.blobs.size()==1 && b.blobs.get(0).level==2;
        b.blobs.clear();
        b.blobs.add(new Blob(9,600,500));
        b.blobs.add(new Blob(9,640,500));
        b.step();
        assert b.blobs.isEmpty();
        for(int seed=0;seed<20;seed++){
            Random random=new Random(seed);
            b=new MergeBoard(random,(x,y,l,p)->{});
            for(int n=0;n<400&&!b.over;n++){
                b.move(random.nextInt(45)-22);b.drop();
                for(int i=0;i<80;i++)b.step();
                for(Blob a:b.blobs){
                    assert a.x>=LEFT+a.r && a.x<=RIGHT-a.r && a.y<=FLOOR-a.r;
                }
            }
            assert b.over;
        }
        System.out.println("MergeBoard OK");
    }
}
