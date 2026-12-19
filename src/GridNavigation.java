package de.schleimos.tv;

/** Five-column app and poster grids. The top edge belongs to the category tabs. */
final class GridNavigation {
    static final int APPS=1, POSTERS=2, SEARCH=3, RELATED=4, SETTINGS=5, NAV=6, COLUMNS=5;

    static int first(int kind,int index,int count){
        if(kind==RELATED)return Math.max(0,Math.min(index-2,count-5));
        if(kind==APPS)return Math.max(0,index/5-1)*5;
        return index-index%5;
    }

    static int next(int kind,int index,int count,int key){
        if(kind==NAV){
            if(key==21)return (index+count-1)%count;
            if(key==22)return (index+1)%count;
            // Down may stay on this row when all apps are hidden. The web
            // controller handles that case and any actual change of surface.
            return index;
        }
        if(kind==RELATED){
            if(key==19)return -1;
            if(key==20)return index;
        }
        return next(index,count,key);
    }

    static int relativeRow(int index,int first){
        // Divide before subtracting. A negative partial row truncates to zero.
        return index/COLUMNS-first/COLUMNS;
    }

    static int[] order(int start,int length,int top,int selected,int visible,boolean reverse){
        int[] order=new int[length];
        int n=0,end=start+length;
        if(selected>=top&&selected<Math.min(end,top+visible))order[n++]=selected;
        for(int i=top;i<Math.min(end,top+visible);i++)if(i!=selected)order[n++]=i;
        if(reverse)for(int i=top-1;i>=start;i--)order[n++]=i;
        for(int i=top+visible;i<end;i++)order[n++]=i;
        if(!reverse)for(int i=top-1;i>=start;i--)order[n++]=i;
        return order;
    }

    static int next(int index,int count,int key) {
        switch(key) {
            case 19: return index<COLUMNS ? -1 : index-COLUMNS;
            case 20: return (index/COLUMNS+1)*COLUMNS<count ? Math.min(index+COLUMNS,count-1) : index;
            case 21: return Math.max(0,index-1);
            case 22: return Math.min(count-1,index+1);
            default: return -1;
        }
    }

    static int interval(long heldMs) {
        return heldMs>=1400 ? 44 : heldMs>=700 ? 60 : 80;
    }
}
