package cn.blockcrown.sim;

import static java.lang.Math.*;

/**
 * A raider aims for a visible rail before paying out rope. The aim point
 * is in open-water coordinates and never follows a turn. No saved state,
 * order bonus or roll. The captain's own grapple remains immediate.
 */
public final class NavalHooks {
    public static final int WINDUP=27, FLIGHT=15, WINDOW=WINDUP+FLIGHT;
    private int left,slipped,cool,turn;
    private double tx,tz;
    public int left(){return left;}
    public boolean missed(){return slipped==32;}
    public int turn(){return turn;}
    public boolean slipped(){return slipped>0;}
    public double x(){return tx;}
    public double z(){return tz;}
    boolean canPrepare(NavalDuel duel){
        return cool==0&&duel.close()&&!duel.fire.fighting()&&abs(duel.foe.bearing(duel.own))<=toRadians(82);
    }
    /** For both rendering and the sound cue use the exact tick of flight. */
    public static double flight(int left,float partial){
        if(left<1||left>FLIGHT)return 0;
        return min(1,max(0,(FLIGHT-left+partial)/FLIGHT));
    }
    private void aim(NavalDuel duel){
        var own=duel.own;var foe=duel.foe;
        // Lead the nearest quarter only from the course already observed.
        double side=copySign(1.38,own.cross(foe.x(),foe.z()));
        double along=copySign(4.48,own.along(foe.x(),foe.z()));
        tx=own.x()-side*own.dz()+along*own.dx()+own.vx()*WINDOW*.88;
        tz=own.z()+side*own.dx()+along*own.dz()+own.vz()*WINDOW*.88;
        turn=side*along>0?-1:1;
        left=WINDOW;slipped=0;
    }
    void clear(){left=slipped=cool=turn=0;}
    boolean haul(NavalDuel duel){
        if(slipped>0)slipped--;
        if(cool>0){cool--;return false;}
        if(left<=0){
            if(canPrepare(duel))aim(duel);
            return false;
        }
        // The rope is short. Once in flight the hook may land in open water,
        // even if a different part of the ship is still within range.
        if(duel.distance()<=NavalDuel.REACH+1.5&&!duel.fire.fighting()){
            if(--left>0)return false;
            if(duel.own.contains(tx,tz,0))return true;
        }
        left=turn=0;slipped=32;cool=68;
        return false;
    }
}
