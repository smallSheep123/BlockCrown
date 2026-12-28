package cn.blockcrown.client;

/** Screen coordinates in logical GUI pixels. The two footer rows move together. */
record TooltipPlacement(int x,int y,float scale) {
    private static final int MARGIN=3;

    static int room(int height,int footer){
        return height-footer-2*MARGIN;
    }

    static TooltipPlacement at(int width,int height,int footer,int mx,int my,int w,int h,boolean encounter){
        // The chart is dimmed during an encounter. Keep the established free space
        // opposite the pointer instead of covering another tactical choice.
        int top=(height-148)/2;
        if(encounter&&top-8>=h){
            return new TooltipPlacement((width-w)/2,my<height/2?top+152:top-4-h,1);
        }
        boolean fromBar=my>=height-footer;
        int limit=height-(fromBar?footer:0)-MARGIN;
        // Only a long footer report which still doesn't fit after reflow can
        // require scaling. All ordinary labels stay on the native pixel grid.
        float scale=fromBar&&h>room(height,footer)?room(height,footer)/(float)h:1;
        int shownW=Math.round(w*scale),shownH=Math.round(h*scale);
        int left=mx+12+shownW>width?mx-10-shownW:mx+12;
        int above=my-8-shownH;
        int y=fromBar||my+12+shownH>height?above:my+12;
        return new TooltipPlacement(Math.max(MARGIN,Math.min(width-shownW-MARGIN,left)),
            Math.max(MARGIN,Math.min(limit-shownH,y)),scale);
    }
}
