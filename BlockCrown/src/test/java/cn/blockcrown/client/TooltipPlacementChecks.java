package cn.blockcrown.client;

/** Pure logical-pixel checks. No renderer, input device or world is required. */
public final class TooltipPlacementChecks {
    private static final int FOOT=37;
    private static int footerCases,ordinaryCases,encounters;

    private static void check(boolean valid,String reason){
        if(!valid)throw new AssertionError(reason);
    }

    private static void bottomBar(int width,int height){
        int first=height-FOOT,room=TooltipPlacement.room(height,FOOT);
        for(int my=first;my<height;my++){
            for(int mx:new int[]{0,4,72,width/2,width-20,width-1}){
                for(int w:new int[]{54,181,247,width-13}){
                    for(int h:new int[]{20,32,44,68,140,room-1,room,room+1,2*room+3}){
                        for(boolean modal:new boolean[]{false,true}){
                            var at=TooltipPlacement.at(width,height,FOOT,mx,my,w,h,modal);
                            int right=at.x()+Math.round(w*at.scale());
                            int bottom=at.y()+Math.round(h*at.scale());
                            check(at.x()>=3&&at.y()>=3&&right<=width-3,"horizontal or top overflow");
                            check(bottom<=first-3&&bottom<my,"tooltip crosses controls");
                            check(at.scale()>0&&at.scale()<=1&&((at.scale()==1)==(h<=room)),
                                "bad text scale");
                            footerCases++;
                        }
                    }
                }
            }
        }
    }

    private static void ordinary(int width,int height){
        for(int my:new int[]{0,10,height/2-1,height/2,height-FOOT-1}){
            for(int mx:new int[]{1,width/2,width-3}){
                int w=177,h=32;
                var ordinary=TooltipPlacement.at(width,height,FOOT,mx,my,w,h,false);
                int x=Math.max(3,Math.min(width-w-3,mx+12+w>width?mx-10-w:mx+12));
                int y=Math.max(3,Math.min(height-h-3,my+12+h>height?my-8-h:my+12));
                check(ordinary.x()==x&&ordinary.y()==y&&ordinary.scale()==1,"non-footer moved");
                ordinaryCases++;
                int top=(height-148)/2;
                var encounter=TooltipPlacement.at(width,height,FOOT,mx,my,w,h,true);
                check(encounter.x()==(width-w)/2&&encounter.y()==(my<height/2?top+152:top-4-h)
                    &&encounter.scale()==1,"encounter option covered");
                encounters++;
            }
        }
    }

    public static void main(String[] args){
        // Report in v3-home-clock-small. Its old lower edge reached y=209
        // while the first control strip already began at y=203.
        var clock=TooltipPlacement.at(320,240,FOOT,195,217,181,32,false);
        check(clock.x()==4&&clock.y()==168&&clock.scale()==1,"residence clock");
        for(int[] screen:new int[][]{{320,240},{427,240},{480,300},{720,450},{960,540},{1280,800},{1920,1080}}){
            bottomBar(screen[0],screen[1]);
            ordinary(screen[0],screen[1]);
        }
        System.out.println("TOOLTIP_PLACEMENT_OK footer="+footerCases+" ordinary="+ordinaryCases+" encounter="+encounters);
    }
}
