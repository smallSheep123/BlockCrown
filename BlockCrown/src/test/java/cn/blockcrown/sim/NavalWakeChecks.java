package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** Runs the same cargo leg and duel with different wheel orders. No
 * direct hull edits, forced contact or movement of the raiders. */
public final class NavalWakeChecks {
    private static int checks,arcs,hits;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
    private static Campaign sail(){
        var c=Campaign.create(143749L);
        var a=Realm.PLACES[30];c.setFoot(a.bx(),a.bz(),true);
        for(int order:new int[]{BUY,Naval.sail(35,TRADE+2)}){
            var n=c.naval.offer(c,order);check(n.enabled(),n.block());
            c.command("naval",order,n.stamp());
        }
        for(int i=0;i<5100&&c.naval.sailing()&&!c.mission.active();i++){
            if(c.paused)c.command("pause",0,0);
            c.tick();
        }
        check(c.mission.type==FieldMission.NAVAL&&c.naval.hold()>0&&c.naval.valid(c),"no cargo contact");
        return c;
    }
    private static int away(NavalDuel d){
        int angle=d.bearing();
        return abs(angle)<168?abs(angle)<8?1:-(int)signum(angle):0;
    }
    private static void returnCargo(int test){
        var c=sail();var n=c.naval;var d=new NavalDuel(c);int cargo=n.hold(),gold=c.gold,morale=c.morale;
        int ticket=c.mission.serial;
        check(!d.clear(),"start not clear");
        for(int i=0;i<250&&!d.clear();i++)d.step(away(d),1,false,3);
        check(d.clear()&&d.distance()>=45&&d.sighted()<0&&d.bolts().isEmpty(),"never broke away");
        if(test==2){
            for(int i=0;i<280&&d.clear();i++)d.step(1,-1,false,3);
            check(!d.clear(),"stale cover");
        }
        d.account(c,ticket+(test==1?1:0));
        c.mission.settle(c,FieldMission.WITHDRAW,d.own.hp(),false,new int[4],0,0,new int[4]);
        check(c.gold==gold&&n.hp()==d.own.hp()&&n.returning()&&n.defeats()==1&&n.victories()==0,"withdrawal rewards");
        check(n.hold()==cargo-(test==0?0:(cargo+2)/3)&&c.morale==morale-(test==0?0:3),"cargo immunity "+test);
        var watch=n.calls.memory();
        check(watch!=null&&watch.verified==(test!=1)&&watch.fled==(test==0)&&watch.lost==cargo-n.hold()&&
            !watch.sunk&&!watch.joined&&watch.outcome==FieldMission.WITHDRAW,"invalid retreat witness "+test);
        d.account(c,ticket);
        c.command("withdraw",ticket,FieldMission.NAVAL);
        for(int i=0;i<5100&&n.sailing();i++){
            if(c.paused)c.command("pause",0,0);
            c.tick();
        }
        check(!n.sailing()&&c.here==30&&n.defeats()==1&&n.deliveries()==0&&c.sales==0&&n.valid(c),"duplicate settlement");
    }
    private static boolean gunRun(int rig,int wind,int force,boolean wheel){
        boolean heavy=rig>=2;
        var d=new NavalDuel(rig*1024L+(rig&1)*2L,heavy,heavy?44:32,false,wind,force);
        boolean crossed=false;
        for(int t=0;t<660&&d.phase()==Phase.SAIL;t++){
            // Keep the target just inside the port arc. Break left only when
            // the enemy has fixed a lead on the flagship's previous course.
            double angle=wrap(toRadians(d.bearing()+54));
            int turn=wheel?(d.sighted()==OWN?-1:abs(angle)>.1?(int)signum(angle):0):0;
            d.step(turn,wheel?1:-1,d.canFire(),3);
            if(abs(d.bearing())>ARC+1)check(!d.inArc()&&!d.canFire(),"out of traverse");
            for(var s:d.events())if(s.kind()==Event.LOOSE&&s.shot().source()==OWN){
                int bonus=s.shot().harm()-(heavy?30:23);
                check(bonus==(d.crossing()?RAKE:0),"crossing angle");
                if(bonus>0){
                    check(d.own.speed()>=.08&&abs(d.foe.bearing(d.own))>=toRadians(75),"no moving broadside");
                    arcs++;
                }
            }
            if(d.crossed())crossed=true;
        }
        if(crossed)hits++;
        return d.phase()==Phase.WON;
    }
    public static void main(String[] args){
        for(int t=0;t<3;t++)returnCargo(t);
        int idle=0,steered=0;
        for(int rig=0;rig<4;rig++)for(int w=0;w<8;w++)for(int f=1;f<=3;f++){
            if(gunRun(rig,w,f,false))idle++;
            if(gunRun(rig,w,f,true))steered++;
        }
        check(arcs>0&&hits>0&&steered>idle,"no advantage for a moving bow: "+steered+" vs "+idle);
        System.out.println("NAVAL_WAKE_CHECKS_OK checks="+checks+" pairs=96 gunsAtRest="+idle+
            " underway="+steered+" crossings="+arcs+" hitBattles="+hits);
    }
}
