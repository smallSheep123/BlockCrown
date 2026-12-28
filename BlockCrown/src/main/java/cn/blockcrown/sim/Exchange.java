package cn.blockcrown.sim;

import static cn.blockcrown.sim.Motion.*;

/** Contact timing common to the player, the server's sword arms and the
 * character model. No attack is extrapolated from visual playback. */
public final class Exchange {
    private Exchange(){}
    public static final int LINK=6, BLOCKED=7, SHIELD_INTERVAL=6, SHIELD_TIME=8, BREAK_TIME=12;

    /** Sequence counts committed swings, starting at one. Only the first
     * contact in a phrase can lead directly to another attack. */
    public static int following(int role,int training,int sequence,boolean officer,int first){
        if(training<2||sequence<1||sequence%3!=1)return CALM;
        if(role==3)return officer&&first==THRUST?JAB:CALM;
        if(role!=1)return CALM;
        return switch(first){
            case CUT,THRUST->REVERSE;
            case REVERSE->CUT;
            case CHOP->THRUST;
            default->CALM;
        };
    }
    public static boolean close(int action,double square,double bearing){
        double reach=action==JAB?2.68:2.5;
        return square>=0&&square<=reach*reach&&bearing>=.67&&bearing<=1.001&&delay(action)>0;
    }
    /** The pair borrows its fast return from the next recovery. The second
     * contact never grants a free third attack, even on a five-tick AI slot. */
    public static int recover(int now,int ordinaryDue,int tempo){
        return Math.max(now,ordinaryDue+4)+tempo;
    }

    /** Source in the struck fighter's local space. A positive side is the
     * fighter's left. Cache at packet time, before the soldier turns to reply. */
    public record Impact(float side,float front,boolean projectile){}
    public static final Impact UNKNOWN=new Impact(0,0,false);
    public static Impact direction(double dx,double dz,float bodyYaw,boolean projectile){
        double length=Math.sqrt(dx*dx+dz*dz);
        if(!(length>.0001)||!Double.isFinite(length)||!Float.isFinite(bodyYaw))return UNKNOWN;
        double angle=Math.toRadians(bodyYaw),cos=Math.cos(angle),sin=Math.sin(angle);
        return new Impact((float)((dx*cos+dz*sin)/length),(float)((dz*cos-dx*sin)/length),projectile);
    }
    public static float shock(float age){
        if(!(age>0&&age<10))return 0;
        return curve(age/1.45f)*curve((10-age)/8.55f);
    }
    /** A held shield catches and springs back. A broken guard follows the
     * arm down instead. All clocks are fractional world ticks and pause with it. */
    public static float shield(float age,boolean broken){
        if(!(age>0&&age<(broken?BREAK_TIME:SHIELD_TIME)))return 0;
        if(broken)return curve(age/2.25f)*curve((BREAK_TIME-age)/8);
        return curve(age/1.2f)*curve((5-age)/3.8f)
            -.24f*curve((age-2.8f)/2.1f)*curve((SHIELD_TIME-age)/3.1f);
    }
}
