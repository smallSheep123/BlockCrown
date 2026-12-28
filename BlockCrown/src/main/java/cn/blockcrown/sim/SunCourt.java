package cn.blockcrown.sim;

/** Cross-section along the sun court, measured outwards from the town
 * centre. Both surveyed heights are landings, never the last stair. Each
 * intervening cell carries at most one rise, in either direction. */
public final class SunCourt {
    public static final int ROAD=20, DOOR=31;
    private final int[] edge=new int[DOOR-ROAD+1];

    public SunCourt(int street,int soil,int threshold){
        final int run=DOOR-ROAD-1;
        edge[0]=street;
        edge[run+1]=threshold;
        if(Math.abs(street-threshold)>=run){
            for(int i=1;i<=run;i++)edge[i]=street+(threshold-street)*i/run;
            return;
        }
        // Preserve a flat step at the foot of the arcade when there is
        // room. On a steep approach spend the available run on access.
        int lower=Math.min(street,threshold);
        int depth=Math.max(0,(run-1-Math.abs(street-threshold))/2);
        int survey=Math.max(threshold-6,Math.min(threshold-3,soil));
        int bottom=Math.max(lower-depth,Math.min(lower,survey));
        int down=street-bottom,up=threshold-bottom;
        int apron=Math.min(run-up,Math.max(3,down));
        for(int i=1;i<=run;i++){
            if(i<=apron)edge[i]=street-down*i/apron;
            else {
                int start=apron+(apron+up<run?1:0);
                edge[i]=start==run?threshold:bottom+up*(i-start)/(run-start);
            }
        }
    }

    /** Signed change across this block. Positive stairs face the door. */
    public int rise(int column){
        int i=column-ROAD;
        return i==0?0:edge[i]-edge[i-1];
    }
    /** The higher walking level; the tread block belongs one Y below it. */
    public int high(int column){
        int i=column-ROAD;
        return i==0?edge[0]:Math.max(edge[i],edge[i-1]);
    }
}
