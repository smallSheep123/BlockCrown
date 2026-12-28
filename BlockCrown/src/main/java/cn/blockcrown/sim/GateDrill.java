package cn.blockcrown.sim;

/** Positions on the north gate axis. Numbers are local blocks, measured
 * from the central shutter. A post is a destination for navigation, never
 * a teleport or a substitute for terrain and melee checks. */
public final class GateDrill {
    private GateDrill(){}
    public static final int STAND=7, WAVE=6, PERIOD=12;
    public record Post(int across,int depth){}
    public static boolean muster(boolean open,int gate,int max,double ram,boolean ladder,boolean sally){
        return open||max>0&&gate*4<=max*3||ram>=0&&ram<=13||ladder||sally;
    }
    /** Keep unassigned soldiers available for the gate, chopping, and
     * ordinary pursuit. A lone survivor can still contest the ground. */
    public static int guardSeats(int feet){
        return feet<=0?0:Math.min(STAND,feet<=3?feet:1+feet/2);
    }
    public static int assaultSeats(int feet){
        return feet<4?0:Math.min(WAVE,2*(feet/3));
    }
    /** A two-wide postern. Only the closest fit dismounted foot go in.
     * Keep at least one hand on a moving ram if it still has a crew. */
    public static final int PORT=2, REPLY=4;
    public static boolean rushing(int role,boolean captain,double dx,double dz,double dy){
        return !captain&&(role==0||role==1)&&Math.abs(dx)<9&&dz>=-13&&dz<=1.05&&Math.abs(dy)<3.25;
    }
    public static int rushers(int feet,int workers){
        return Math.min(PORT,Math.max(0,feet-(workers>0?1:0)));
    }
    /** Dispatch no more than half of a watch. A single defender can
     * still answer when there is no one else. */
    public static int reply(int feet,int entered){
        return feet<=0||entered<=0?0:Math.min(Math.min(REPLY,2*entered),Math.max(1,feet/2));
    }
    public static boolean atPassage(double dx,double dz,double dy){
        return dx>=-3.15&&dx<=1.15&&dz>=-2.1&&dz<=3.1&&Math.abs(dy)<=2.5;
    }
    public static boolean sameCourt(boolean entered,boolean nearPassage,double targetZ,double gapY){
        return Math.abs(gapY)<=4.6&&(nearPassage||entered==(targetZ>=0));
    }
    /** Ignore a single scout changing lanes. The reserve favours a real
     * concentration. The first two files always cover opposite flanks. */
    public static int pressure(int left,int right){
        return right>=left+2?1:left>=right+2?-1:0;
    }
    public static int flank(int seat){return (seat&1)==0?-1:1;}

    public static Post stand(int seat,int line,int wing,boolean stakes,boolean lost,int pressure){
        if(seat==0)return new Post(pressure,15);
        int sign=flank(seat-1);
        int face=stakes?wing+1:2;
        int front=lost?12:stakes?line+2:8;
        if(seat<=2)return new Post(sign*face,front);
        if(seat<=4)return new Post(sign*(face+1),Math.max(12,front+2));
        return new Post(sign*2,17);
    }
    /** A covered pair and an outer pair. The rear pair exploits the
     * weaker side, then the central opening once the stakes have gone. */
    public static int gap(int seat,int wing,int weak){
        int sign=seat>=4&&weak!=0?weak:flank(seat);
        int lane=seat>=4?(seat&1):seat/2;
        return sign*(wing+1+lane);
    }
    public static Post advance(int seat,int line,int wing,boolean stakes,double depth,int weak){
        int side=flank(seat);
        if(depth<1.6)return new Post(side*(seat<2?2:1),seat<4?3:5);
        if(stakes){
            int gap=gap(seat,wing,weak);
            if(depth<line-3.5)return new Post(gap,line-2);
            if(depth<line+.40)return new Post(gap,line+2);
        }
        if(seat>=4)return new Post(side,14);
        return new Post(side*(seat<2?2:3),seat<2?12:15);
    }

    /** Higher priority for shields at the first contact and the nearest
     * free body on each wing, not for the rank of a particular hero. */
    public static double cost(boolean attacking,int seat,double distanceSq,boolean shield,boolean captain){
        boolean first=attacking?seat<=1:seat==1||seat==2;
        return distanceSq+(first&&!shield?95:0)+(first&&captain?30:0);
    }
    /** Local weapons always win. Do not abandon the objective to chase
     * a mark beyond the guard's post or above the battlement. */
    public static boolean engage(boolean attack,int seat,boolean visible,double enemySq,double fromPostSq){
        if(!visible)return false;
        if(enemySq<10)return true;
        if(attack)return enemySq<25;
        return seat==0?fromPostSq<=16:fromPostSq<=36&&enemySq<=64;
    }
    /** Only apply roles that are visibly in use. Crew lists, combat odds
     * and enemies behind the door do not grant vision. */
    public static int threat(int motion,boolean ladderTop,boolean atWorks,boolean atLever){
        if(atLever&&(motion==Motion.CRAFT||motion==Motion.WINDLASS))return 7;
        if(atWorks&&motion==Motion.CHOP)return 6;
        if(motion==Motion.CLIMB||ladderTop)return 5;
        if(motion==Motion.LANYARD||motion==Motion.HURL)return 4;
        if(atWorks&&motion==Motion.CRAFT)return 3;
        if(motion==Motion.HAUL_EAST||motion==Motion.HAUL_WEST)return 2;
        return 0;
    }
    public static boolean shot(boolean high,double rangeSq,boolean ignored,int others){
        int reach=TroopKit.bowRange(high);
        return !ignored&&others<3&&rangeSq>16&&rangeSq<reach*reach;
    }
}
