package cn.blockcrown.sim;

import static java.lang.Math.*;
import static cn.blockcrown.sim.NavalDuel.*;

/** Countermoves after a bolt has given away a stationary gun. A light
 * craft cuts across; a heavy one faces the launch site and lowers a
 * timber mantlet while its bow is being spanned. No campaign state. */
public final class NavalGuard {
    // Deck coordinates used by the baked model, the shot and the debris.
    public static final double FORE=7.85, HALF=2.80, HIGH=3.56, LOW=1.26;
    public static final int ROWS=10;
    public static final double SLAT=(HIGH-LOW)/ROWS;
    private static final int TRACK=128, STUDY=30, TURN=22;
    private int fired=-1,still,side,turn,rows,flash,crossing;
    private double nestX,nestZ,oldX,oldZ,oldYaw;

    public int rows(){return rows;}
    public int sweep(){return crossing;}
    public boolean blocked(){return flash>0;}
    public static double bottom(int rows){return HIGH-rows*SLAT;}
    void fired(Hull ship,int now){
        nestX=ship.x();nestZ=ship.z();fired=now;
    }
    void before(Hull foe){
        oldX=foe.x();oldZ=foe.z();oldYaw=foe.heading();
        crossing=0;
        if(flash>0)flash--;
    }
    void observe(NavalDuel d,boolean closing){
        if(turn>0)turn--;
        if(closing||d.watch.torn()>0)turn=0;
        var h=d.own;
        if(fired<0||closing||d.watch.torn()>0||d.now()-fired>TRACK||h.speed()>=.051||
            hypot(h.x()-nestX,h.z()-nestZ)>5){
            still=side=0;return;
        }
        if(d.raiderHeavy()&&still>=STUDY)turn=TURN;
        if(++still>=STUDY&&side==0){
            double offset=h.cross(d.foe.x(),d.foe.z());
            if(abs(offset)<4)offset=sin(d.wind()-h.heading());
            side=offset<0?-1:1;
        }
    }
    boolean facing(){return turn>0;}
    int outflank(NavalDuel d,Hull target){
        if(!d.raiderHeavy()&&target==d.own&&abs(d.bearing())<75)crossing=side;
        return crossing;
    }
    void windlass(NavalDuel d){
        if(d.now()%2!=0)return;
        // Clear the bow before the raider takes aim, leave it clear for
        // the outgoing shot, then lower the screen a slat at a time.
        int wait=d.foe.reload();
        boolean shut=facing()&&d.phase()==Phase.SAIL&&wait>27&&wait<=NavalDuel.HEAVY_RELOAD-16;
        rows=shut?min(ROWS,rows+1):max(0,rows-1);
    }
    /** First positive-to-negative crossing of the moving front plane
     * over this tick. The previous pose matters when the hull yaws.
     * Bolts above, below, outside or coming from astern pass freely. */
    double contact(Volley shot,Hull ship,double t){
        if(rows==0||shot.target()!=RAIDER)return -1;
        double prev=max(0,t-1d/shot.flight());
        double x=shot.x(prev)-oldX,z=shot.z(prev)-oldZ;
        double before=x*sin(oldYaw)-z*cos(oldYaw)-FORE;
        double after=ship.along(shot.x(t),shot.z(t))-FORE;
        if(before<=0||after>0)return -1;
        double f=before/(before-after),time=prev+f*(t-prev),h=shot.height(time);
        if(h>HIGH||h<bottom(rows))return -1;
        double first=x*cos(oldYaw)+z*sin(oldYaw);
        double offset=first+f*(ship.cross(shot.x(t),shot.z(t))-first);
        return abs(offset)<=HALF?time:-1;
    }
    void report(boolean caught){flash=caught?25:0;}
}
