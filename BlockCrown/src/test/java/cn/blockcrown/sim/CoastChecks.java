package cn.blockcrown.sim;

import static cn.blockcrown.sim.Terrain.*;

/** Flood-fill the ocean and the eight distinct inland basins. SurveyChecks
 * covers the old north-south river and its fixed crossings separately. */
public final class CoastChecks {
    private static final int[][] WATERBODIES={{0,196},{54,170},{310,109},{486,68},{374,138},
        {377,245},{241,274},{77,274},{397,378}};
    static void verify(Atlas map){
        int[] body=new int[W*H],queue=new int[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int kind=map.kind(x,y);
            if(kind==WATER||kind==BRIDGE)body[x+y*W]=-1;
        }
        int id=0;
        for(var xy:WATERBODIES){
            int start=xy[0]+xy[1]*W;
            if(body[start]!=-1)throw new AssertionError("Missing or joined lake "+xy[0]+"/"+xy[1]);
            int end=1;
            queue[0]=start;body[start]=++id;
            for(int i=0;i<end;i++){
                int p=queue[i];
                for(int d=0;d<4;d++){
                    int n=p+(d==0?-1:d==1?1:d==2?-W:W);
                    if(n<0||n>=W*H||body[n]!=-1||d<2&&n/W!=p/W)continue;
                    body[n]=id;
                    queue[end++]=n;
                }
            }
            if(end<100)throw new AssertionError("Dried lake "+xy[0]+"/"+xy[1]);
        }
        // River bends in the original central sheet also run diagonally and have
        // separate ford rules. Check for stray ponds in the coastal sheets.
        for(int i=0;i<body.length;i++)if(body[i]<0&&(i%W<160||i%W>220))
            throw new AssertionError("Stray coastal water "+(i%W)+"/"+(i/W));
        var port=Realm.PLACES[HarbourPlan.SITE];
        if(body[port.x()+(port.y()+4)*W]!=1)throw new AssertionError("Harbour blocked");
    }
    public static void main(String[] args){
        int n=args.length==0?32:Integer.parseInt(args[0]);
        int errors=0;
        for(int i=0;i<n;i++){
            long seed=i==0?143748L:mix(49157L*i);
            try{verify(atlas(seed));}
            catch(AssertionError e){System.err.println(seed+": "+e.getMessage());errors++;}
        }
        if(errors!=0)throw new AssertionError("Coast failures "+errors);
        System.out.println("Coast seeds="+n+" checked bodies="+(n*WATERBODIES.length));
    }
}
