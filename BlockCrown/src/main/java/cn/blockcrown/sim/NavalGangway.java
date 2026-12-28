package cn.blockcrown.sim;

import static java.lang.Math.*;

/** Two aligned decks. U runs across the ships (flagship negative, raider
 * positive), V along them. The walkable surfaces use the same gaps as the
 * meshes. Only the 16 original collision plates exist in the scene. */
public final class NavalGangway {
    public static final double GAP=NavalDuel.BERTH/2-NavalDuel.BEAM/2;
    public static final double END=7,EDGE=3.80;
    public static final double RUNG=3.05;
    public static final int CLIMB=60;
    public record Ladder(double u,double v,double deck){
        public boolean within(double x,double z){return hypot(x-u,z-v)<=1.06;}
    }
    /** Water-side foothold and the landing immediately above it. A swimmer
     * beyond the end of the deck cannot climb through the hull. Both the
     * world and the local helm diagram have the same reflection symmetries. */
    public static Ladder ladder(double u,double v){
        boolean outside=abs(u)>SPLIT||abs(v)>=EDGE;
        return new Ladder(copySign(outside?OUT+.39:GAP-.36,u),copySign(RUNG,v),
            copySign(outside?OUT-.78:GAP+.78,u));
    }
    private static final double OUT=NavalDuel.BERTH/2+NavalDuel.BEAM/2, SPLIT=3.48;
    private static final double WIDTH=.31, APPROACH=1.86, LANE=(END+EDGE)/2;
    private final double x,z,direction;
    private final boolean acrossX;
    public NavalGangway(double x1,double z1,double x2,double z2){
        x=(x1+x2)/2;z=(z1+z2)/2;
        acrossX=abs(x2-x1)>abs(z2-z1);
        direction=copySign(1,acrossX?x2-x1:z2-z1);
    }
    public double u(double px,double pz){return direction*(acrossX?px-x:pz-z);}
    public double v(double px,double pz){return acrossX?pz-z:px-x;}
    public double x(double u,double v){return x+(acrossX?direction*u:v);}
    public double z(double u,double v){return z+(acrossX?v:direction*u);}
    public record Plate(double x,double z,int flags){}
    /** Split each hull into two strips and four rows. Tile half-extents
     * stay below two blocks for reliable vanilla collision section queries. */
    public Plate plate(int index){
        int column=index&3,row=index>>2;
        boolean inner=column==1||column==2,bridge=row==0||row==3;
        double edge=bridge?0:GAP;
        double u=(column<2?-1:1)*(inner?edge+SPLIT:SPLIT+OUT)*.5;
        double v=(row<2?-1:1)*(bridge?LANE:EDGE*.5);
        int flags=(acrossX?1:0)|(inner?2:0)|(bridge?4:0);
        return new Plate(x(u,v),z(u,v),flags);
    }
    private static double halfAcross(int flags){
        return (flags&2)==0?(OUT-SPLIT)*.5:(SPLIT-((flags&4)==0?GAP:0))*.5;
    }
    private static double halfAlong(int flags){return ((flags&4)==0?EDGE:END-EDGE)*.5;}
    public static double halfX(int flags){return (flags&1)!=0?halfAcross(flags):halfAlong(flags);}
    public static double halfZ(int flags){return (flags&1)!=0?halfAlong(flags):halfAcross(flags);}
    public static boolean covered(double u,double v){
        return abs(u)<=OUT&&abs(v)<=END&&(abs(u)>=GAP||abs(v)>=EDGE);
    }
    /** A stride needs room for both feet at each side of the opening.
     * Scan only the portion of the line actually crossing the water. */
    public static boolean direct(double u,double v,double endU,double endV){
        double lip=GAP+WIDTH;
        if(min(u,endU)>=lip||max(u,endU)<=-lip)return true;
        double slope=endU-u;
        if(abs(slope)>1e-8){
            double a=(-lip-u)/slope,b=(lip-u)/slope;
            double delta=endV-v;
            endV=v+min(1,max(a,b))*delta;
            v+=max(0,min(a,b))*delta;
        }
        return min(v,endV)>=EDGE+WIDTH||max(v,endV)<=-EDGE-WIDTH;
    }
    private static double cost(double u,double v,double a,double b,double lane,int pressure){
        return hypot(abs(u)-APPROACH,lane-v)+hypot(abs(a)-APPROACH,lane-b)+pressure*1.75;
    }
    /** Negative for the low-V crossing, positive for the high one.
     * Pressure is local to this approach. No army, damage or speed bonuses. */
    public static int choose(double u,double v,double a,double b,int low,int high,int file){
        if(abs(u)<GAP+WIDTH&&abs(v)>=EDGE)return v>0?1:-1;
        double bias=cost(u,v,a,b,-LANE,low)-cost(u,v,a,b,LANE,high);
        if(abs(bias)<.4)return (file&1)==0?1:-1;
        return bias<0?-1:1;
    }
    /** Stay in the assigned lane until clear of the opposite gunwale. */
    public record Waypoint(double u,double v){}
    /** Fore and aft watches take station before casting off. The first
     * four cover both ends on either tack. Nobody changes seats at contact.
     * Here u and v are ship-local side/forward, prior to rotation. */
    private static final Waypoint[] SEATS={
        new Waypoint(-2.15,5.22),new Waypoint(2.15,-5.22),
        new Waypoint(2.15,5.22),new Waypoint(-2.15,-5.22),
        new Waypoint(-1.98,2.78),new Waypoint(1.98,-2.64),
        new Waypoint(1.98,2.78),new Waypoint(-1.98,-2.64),
        new Waypoint(-1.98,.54),new Waypoint(1.98,.54),
        new Waypoint(-1.26,4),new Waypoint(.1,4),
        new Waypoint(-1.26,-1.23),new Waypoint(.1,-1.23)
    };
    private static final Waypoint[] CUTTER_SEATS={
        new Waypoint(1.04,-2.55),new Waypoint(-1.04,2.18),
        new Waypoint(-1.04,-2.55),new Waypoint(1.04,2.18)
    };
    public static Waypoint seat(int index){return SEATS[index];}
    public static Waypoint seat(boolean cutter,int index){return cutter?CUTTER_SEATS[index]:seat(index);}
    // The low nibbles give rail posts in MC passenger order, excluding the
    // captain. Keep gaps when casualties leave. Only a newcomer fills a gap.
    public static int berth(long posts,int index){
        int at=(int)(posts>>>(index*4)&15)-1;
        return at<0?index:at;
    }
    public static long embark(long posts){
        int taken=0,n=0;
        for(long tail=posts;tail!=0;tail>>>=4){
            taken|=1<<((int)tail&15);
            n++;
        }
        if(n>=SEATS.length)throw new IllegalStateException("No naval berth");
        int first=Integer.numberOfTrailingZeros(~(taken|1));
        return posts|((long)first<<(4*n));
    }
    public static long disembark(long posts,int index){
        long low=(1L<<(4*index))-1;
        return (posts&low)|((posts>>>4)&~low);
    }

    /** The guard stands on his own hull, behind the end of the plank.
     * Ranks are numbered separately for each approach. */
    public static Waypoint guard(int lane,int rank){
        if((lane!=-1&&lane!=1)||rank<0||rank>=7)throw new IllegalArgumentException("Invalid gunwale guard");
        double offset=switch(rank%3){case 1->-1.06;case 2->1.06;default->0;};
        return new Waypoint(-1.62-1.21*(rank/3),lane*(LANE+offset));
    }

    /** Walk to the nearest file in order from the waist towards each end.
     * Assigning the central post first makes neighbouring shieldmen cross
     * paths before they can raise their shields. Back ranks follow their file. */
    public static Waypoint station(int lane,int index,int count){
        if(count<1||count>7||index<0||index>=count)throw new IllegalArgumentException("Invalid watch");
        int inside=(count+1)/3,middle=(count+2)/3;
        int rank=index<inside?index*3+1:index<inside+middle?(index-inside)*3:(index-inside-middle)*3+2;
        return guard(lane,rank);
    }
    /** Count only visible shields raised at the mouth of a bridge. A reserve
     * behind the mast is not an incentive to change course. */
    public static int screened(double u,double v){
        return u>=-2.25&&u<=-GAP&&abs(v)>=EDGE&&abs(v)<=END?(v<0?-1:1):0;
    }

    public static Waypoint next(double u,double v,int start,int lane,int file){
        double along=lane*LANE+((file&1)==0?.36:-.36);
        if(start*u>=GAP-.05&&abs(v-along)>.54)return new Waypoint(start*APPROACH,along);
        return new Waypoint(-start*APPROACH,along);
    }
}
