package cn.blockcrown.sim;

/** Short-lived reactions to visible casualties. All lengths are in blocks,
 * all times in field ticks. This state has no campaign/save representation. */
public final class FieldCourage {
    private FieldCourage(){}
    public static final int WINDOW=80, WAVE=40, REST=155, MAX=3, COVER_BONUS=10, MEMORY=4;
    public static final double WITNESS=11, COVER=9, THREAT=17;
    private static int clamp(int v,int low,int high){return Math.max(low,Math.min(high,v));}

    /** No general retreat, and never take the last fighters from a side. */
    public static int capacity(int living){
        return living<4?0:Math.min(MAX,(living-1)/3);
    }
    /** National troops follow the prestige of their present commander.
     * The player's section instead uses Honour.resolve and household spirit. */
    public static int standing(int authority,int prestige){
        return clamp((clamp(authority,0,100)-60)/14+clamp(prestige,-30,30)/6,-5,5);
    }
    public static int resistance(int morale,int spirit,int service,boolean leader){
        return 14+clamp(morale,0,100)*2/5+clamp(spirit,-6,6)*3+clamp(service,0,12)+(leader?COVER_BONUS:0);
    }
    public static int shock(int witnesses,boolean officer,int initial,int living,boolean hurt){
        if(witnesses<=0||living<=0||initial<living)return 0;
        return 21*Math.min(MEMORY,witnesses)+(officer?22:0)+(hurt?6:0)+
                (2L*living<=initial?11:3L*living<=2L*initial?6:0);
    }
    public static boolean available(int role,int order,boolean officer,boolean occupied,boolean mounted,
                                    boolean committed,int now,int immuneUntil){
        return role>=0&&role<2&&order==0&&!officer&&!occupied&&!mounted&&!committed&&now>=immuneUntil;
    }
    public static int duration(int margin){return clamp(36+Math.max(0,Math.min(40,margin)),36,68);}
    public static int distance(int margin){return margin>=20?7:5;}

    /** A section remembers up to four recent casualties. A pulse only runs
     * after a new loss, never from stale casualties or a quiet field. */
    public static final class Section {
        private final int[] at=new int[MEMORY];
        private final double[] x=new double[MEMORY],y=new double[MEMORY],z=new double[MEMORY];
        private final boolean[] leader=new boolean[MEMORY];
        private int deaths,next=-1,quiet;
        public int fallen(int now,double east,double height,double south,boolean officer){
            int i=deaths++%MEMORY;
            at[i]=now;x[i]=east;y[i]=height;z[i]=south;leader[i]=officer;
            if(next<0&&now>=quiet)next=now+2;
            return i;
        }
        public int losses(){return deaths;}
        public boolean pending(){return next>=0;}
        public boolean pulse(int now){
            if(next<0||now<next)return false;
            next=-1;
            return true;
        }
        public void regroup(int now){quiet=now+WAVE;next=-1;}
        public int pressure(int now,double east,double height,double south,int original,int living,boolean hurt){
            return pressure(now,east,height,south,original,living,hurt,null);
        }
        public int pressure(int now,double east,double height,double south,int original,int living,boolean hurt,
                            java.util.function.IntPredicate visible){
            int seen=0;
            boolean chief=false;
            for(int i=0;i<Math.min(MEMORY,deaths);i++){
                int ticks=now-at[i];
                if(ticks<0||ticks>WINDOW)continue;
                double dx=east-x[i],dz=south-z[i],dy=height-y[i];
                if(Math.abs(dy)>4||dx*dx+dz*dz+dy*dy>WITNESS*WITNESS)continue;
                if(visible!=null&&!visible.test(i))continue;
                seen++;chief|=leader[i];
            }
            return shock(seen,chief,original,living,hurt);
        }
    }
}
