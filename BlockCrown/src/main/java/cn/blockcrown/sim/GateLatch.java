package cn.blockcrown.sim;

/** A single, shared windlass in the gatehouse. A completed notch persists
 * until another hand physically turns it. There is no passive reset and
 * releasing a notch never damages the wood of the gate. */
public final class GateLatch {
    public static final int HAND=18, SOLDIER=32;
    public enum Change { NONE, INTERRUPTED, LOOSE, LOCKED, OPEN }
    private int notches, start, due=-1;
    private boolean reverse;
    public int notches(){return notches;}
    public boolean busy(){return due>=0;}
    public boolean closing(){return busy()&&reverse;}
    public int due(){return due;}
    public int percent(int now){
        return busy()?Math.max(0,Math.min(100,(now-start)*100/(due-start))):-1;
    }
    /** Eight visible steps per completed turn. The bar slips back to the
     * last seated tooth if a hand comes off, in either direction. */
    public int lift(int now){
        int part=busy()?Math.min(7,percent(now)*8/100):0;
        return notches*8+(closing()?-part:part);
    }
    public boolean begin(int now,boolean closing,boolean player){
        if(busy()||notches==2||closing&&notches==0)return false;
        reverse=closing;
        start=now;
        due=now+(player?HAND:SOLDIER);
        return true;
    }
    public Change advance(int now,boolean clear){
        if(!busy())return Change.NONE;
        if(!clear){
            due=-1;
            return Change.INTERRUPTED;
        }
        if(now<due)return Change.NONE;
        due=-1;
        if(reverse){
            notches=0;
            return Change.LOCKED;
        }
        return ++notches==2?Change.OPEN:Change.LOOSE;
    }
    /** A threat in reach of either handle can prevent the turn. Neither
     * the defenders below the floor nor shots from the street count. The
     * caller also checks real line of sight against the gatehouse roof. */
    public static boolean challenges(double dy,double toHandSqr,double toHubSqr){
        return Math.abs(dy)<1.55&&(toHandSqr<3.35*3.35||toHubSqr<5.3);
    }
}
