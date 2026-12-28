package cn.blockcrown.sim;

/** One pair of hands per end of the drum. An assistant earns time on
 * the next round only. No accelerated animation of a stone in flight. */
public final class Windlass {
    private Windlass(){}
    public static final int WORK=24, GAIN=24, AUTO=148;
    public static final int LAST=SiegeBallistics.RESET-WORK-1;
    public static boolean join(int elapsed){return elapsed>=1&&elapsed<=LAST;}
    public static boolean gain(int elapsed){return elapsed>=WORK+1&&elapsed<SiegeBallistics.RESET;}
    public static int percent(int worked){return Math.max(0,Math.min(WORK,worked))*100/WORK;}
    public static int next(int planned,int shot){
        // An explicit order has its own deadline and right to cancel.
        return planned==shot+AUTO?planned-GAIN:planned;
    }
    public static int side(double dx,double dz,double cos,double sin){
        double u=dx*cos+dz*sin;
        return u>=.72?1:u<=-.72?-1:0;
    }
    public static boolean socket(int primary,double dx,double dy,double dz,double cos,double sin){
        return primary!=0&&SiegeBallistics.inReach(dx,dy,dz)&&side(dx,dz,cos,sin)==-primary;
    }
}
