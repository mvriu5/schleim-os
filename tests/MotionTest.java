package de.schleimos.tv;

public class MotionTest {
    static void check(boolean ok,Object detail){if(!ok)throw new AssertionError(detail);}
    static int go(String a,String b){return Transition.between(a,b,0,0,0,0,10);}
    public static void main(String[] args){
        // Specified ranges at full quality, shorter steps below and nothing at the last one.
        int[][] range={{90,140},{90,140},{120,180},{140,220},{180,260},{220,350}};
        for(int kind=0;kind<range.length;kind++){
            int before=1000;
            for(int level=0;level<4;level++){
                Motion.level(level);
                int ms=Motion.ms(kind);
                check(ms<=before,kind+"/"+level);before=ms;
                if(level<2)check(ms>=range[kind][0]&&ms<=range[kind][1],kind+"/"+level+"="+ms);
            }
            check(before==0,kind);
        }
        Motion.level(0);Motion.system(false);
        check(!Motion.on()&&Motion.start(Motion.PAGE,10)==0&&!Motion.active(11),"system setting");
        Motion.system(true);
        Motion.start(Motion.PAGE,10);check(Motion.active(11)&&!Motion.active(500),"busy");
        check(Motion.quality("off",true,0,0)==3&&Motion.quality("smooth",false,0,0)==3,"off");
        check(Motion.quality("smooth",true,3,0)==1&&Motion.quality("smooth",true,0,3)==3,"smooth");
        check(Motion.quality("fast",true,0,0)==2&&Motion.quality("adaptive",true,2,1)==2,"fast");
        float last=-1;
        for(int i=0;i<=100;i++){float v=Motion.ease(i/100f);check(v>last&&v<=1,i);last=v;}

        String[] places={"home","apps","search:keys","shelf:0","panel:grid","details:a"};
        for(String a:places)for(String b:places){
            int there=go(a,b),back=go(b,a);
            if(a.equals(b)){check(there==Transition.NONE,a);continue;}
            check(there!=Transition.NONE,a+b);
            if(!a.startsWith("details")&&!b.startsWith("details"))check(Transition.y(there)==-Transition.y(back),a+" "+b);
            else check(there==Transition.OPEN&&back==Transition.CLOSE||there==Transition.CLOSE&&back==Transition.OPEN||
                a.startsWith("panel")||b.startsWith("panel"),a+" "+b);
        }
        check(go("saver","home")==Transition.FADE&&go(null,"home")==Transition.NONE,"saver");
        check(Transition.between("shelf:0","shelf:9",0,0,0,9,10)==Transition.RIGHT,"wrap");
        check(Transition.between("panel:grid","panel:4",0,1,0,0,10)==Transition.LEFT,"submenu");
        check(Transition.between("panel:4","panel:grid",1,0,0,0,10)==Transition.RIGHT,"submenu back");
        check(go("details:a","details:a:related")==Transition.UP&&go("details:a:related","details:a")==Transition.DOWN,"related");

        Prefetch p=new Prefetch();
        p.configure("auto",0,false);
        p.move(20,1000);
        check(!p.fast(1001)&&p.ahead()==3&&p.behind()==2&&p.backdropDelay(20,1000)==60&&p.backdropDelay(22,1000)==0,"single key");
        for(int i=1;i<6;i++)p.move(20,1000+80*i);
        check(p.fast(1400)&&p.ahead()==3&&p.backdropDelay(20,1400)==120,"held");
        check(!p.fast(1600),"released");
        p.move(19,3000);check(!p.fast(3001),"slow key");
        p.configure("extended",0,true);check(p.ahead()==1&&!p.speculate()&&p.behind()==1,"memory");
        p.configure("saver",0,false);check(p.ahead()==1&&p.speculate(),"saver");
        p.configure("extended",0,false);check(p.ahead()==3&&p.behind()==3,"extended");
        p.configure("auto",3,false);check(!p.speculate(),"last level");
        System.out.println("Motion, Transition and Prefetch OK");
    }
}
