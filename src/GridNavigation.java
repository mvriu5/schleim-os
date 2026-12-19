package de.schleimos.tv;

/** Five-column app and poster grids. The top edge belongs to the WebView tabs. */
final class GridNavigation {
    static final int APPS=1, POSTERS=2, COLUMNS=5;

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
        return heldMs>=1400 ? 48 : heldMs>=700 ? 65 : 90;
    }
}
