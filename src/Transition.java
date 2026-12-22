package de.schleimos.tv;

/** Spatial order of the surfaces. Going back always reverses the way in. */
final class Transition {
    static final int NONE=0, FADE=1, UP=2, DOWN=3, LEFT=4, RIGHT=5, OPEN=6, CLOSE=7;

    private static String name(String scope){
        int end=scope.indexOf(':');
        return end<0?scope:scope.substring(0,end);
    }
    // The library lies below the home page. Everything opened from the top bar comes from above.
    private static int floor(String name){
        switch(name){
            case "panel":return -2;
            case "apps":case "search":return -1;
            case "home":return 0;
            default:return 1;
        }
    }
    /** Depth is the open title stack or the settings stack, position the category tab. */
    static int between(String from,String to,int fromDepth,int toDepth,int fromPosition,int toPosition,int positions){
        if(from==null||from.equals(to))return NONE;
        String a=name(from),b=name(to);
        if(a.equals("saver")||b.equals("saver"))return FADE;
        if(a.equals(b))switch(a){
            case "shelf":
                int step=Math.floorMod(toPosition-fromPosition,positions);
                return step==0?FADE:step<=positions/2?LEFT:RIGHT;
            case "details":
                if(fromDepth==toDepth)return to.endsWith(":related")?UP:from.endsWith(":related")?DOWN:FADE;
                return toDepth>fromDepth?OPEN:CLOSE;
            case "panel":return toDepth==fromDepth?FADE:toDepth>fromDepth?LEFT:RIGHT;
            case "search":return to.endsWith(":keys")?DOWN:UP;
            default:return FADE;
        }
        if(a.equals("panel"))return UP;
        if(b.equals("panel"))return DOWN;
        if(b.equals("details"))return OPEN;
        if(a.equals("details"))return CLOSE;
        return floor(b)==floor(a)?FADE:floor(b)>floor(a)?UP:DOWN;
    }
    /** Where the new surface comes from, in design pixels. The old one leaves the other way. */
    static float x(int kind){return kind==LEFT?34:kind==RIGHT?-34:0;}
    static float y(int kind){return kind==UP?26:kind==DOWN?-26:0;}
}
