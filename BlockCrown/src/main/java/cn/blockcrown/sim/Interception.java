package cn.blockcrown.sim;

/** Bounded detachments for an explicit infantry or cavalry mark.
 * The original command remains authoritative for the rest of the line. */
public final class Interception {
    private Interception(){}
    public static final int PERIOD=5, STUCK=35, HIDDEN=22;

    public static boolean detail(int group){
        return group==FieldSignals.INFANTRY||group==FieldSignals.MOUNTED;
    }
    public static boolean advancing(int order){
        return order==0||order==5;
    }
    public static boolean available(int selected,int role,int order,boolean authority,boolean occupied){
        return authority&&!occupied&&detail(selected)&&FieldSignals.selected(selected,role)&&
                (advancing(order)||order>=1&&order<=3);
    }
    /** A free singleton can obey a direct charge. A fixed guard may
     * not leave its last fighter; at least half the line stays behind. */
    public static int count(int group,int soldiers,boolean held,boolean narrow){
        if(!detail(group)||soldiers<=0)return 0;
        int cap=narrow?1:group==FieldSignals.MOUNTED||held?2:3;
        return Math.min(cap,Math.max(held?0:1,soldiers/2));
    }
    public static int duration(boolean horse,boolean held,boolean siege){
        return held?100:siege?130:horse?180:160;
    }
    public static double range(boolean horse,boolean held,boolean siege,boolean narrow){
        return held?10:narrow?13:siege?18:horse?34:23;
    }
    /** Upper-work orders can only cross between two soldiers already
     * on a wall. A sealed gate remains a boundary even through a slit. */
    public static boolean terrain(boolean siege,boolean opened,int gate,boolean upper,boolean otherUpper,
                                  double here,double there,double rise){
        if(!Double.isFinite(rise)||Math.abs(rise)>(siege?3.5:5.25))return false;
        if(!siege)return true;
        if(upper!=otherUpper)return false;
        return upper||FieldSignals.sameSide(true,opened,gate,here,there);
    }
    public static boolean reachable(double distanceSq,double stationSq,double range,boolean held){
        return distanceSq>=0&&distanceSq<=range*range&&
            (!held||stationSq>=0&&stationSq<=10*10);
    }
    /** Close threats may occupy a blade for a stroke; targeting never
     * grants a free hit or a speed change. */
    public static boolean divert(double localSq,double targetSq,boolean riding){
        return localSq>=0&&localSq<(riding?16:7.84)&&targetSq>localSq+2;
    }
    /** Bounded immobility/visibility watchdog. Check on the retarget
     * cadence only. A soldier already in contact is not considered stuck. */
    public static final class Watch {
        private int lost=-1,last=-1;
        private double x,z;
        public boolean active(int now,double bx,double bz,double rangeSq,boolean visible,boolean fighting){
            if(visible)lost=-1;
            else if(lost<0)lost=now;
            if(lost>=0&&now-lost>=HIDDEN)return false;
            if(last<0||fighting||rangeSq<16||(bx-x)*(bx-x)+(bz-z)*(bz-z)>.49){
                x=bx;z=bz;last=now;
            }
            return now-last<STUCK;
        }
    }
}
