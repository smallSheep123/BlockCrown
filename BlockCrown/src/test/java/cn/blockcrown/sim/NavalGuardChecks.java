package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;
import static cn.blockcrown.sim.NavalGuard.*;
import static cn.blockcrown.sim.NavalWatch.AUTO;
import static cn.blockcrown.sim.NavalWatch.CANVAS;
import static cn.blockcrown.sim.NavalWatch.EYE_AFT;
import static cn.blockcrown.sim.NavalWatch.EYE_SIDE;
import static cn.blockcrown.sim.NavalWatch.EYE_HEIGHT;
import static java.lang.Math.*;

/** Strike the same timber as the baked planks, then compare real steering
 * inputs against an idle bow at equal hulls, wind, strength and seed. */
public final class NavalGuardChecks {
    private static int assertions;
    private static void check(boolean ok,String note){if(!ok)throw new AssertionError(note);assertions++;}
    private static Campaign patrol(){
        Campaign c=Campaign.create(143748L);
        var pier=Realm.PLACES[30];c.setFoot(pier.bx(),pier.bz(),true);
        for(int op:new int[]{Naval.BUY,Naval.patrol(35,4)}){
            var q=c.naval.offer(c,op);check(q.enabled(),q.block());c.command("naval",op,q.stamp());
        }
        c.command("speed",4,0);
        for(int i=0;i<1600&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.contact()==4&&c.naval.heavyRaider(c),"patrol must face a heavy");
        return c;
    }
    private static void aim(NavalDuel d,double height){
        var h=d.own;
        double x=d.foe.x()-(h.x()-h.dz()*EYE_SIDE-h.dx()*EYE_AFT);
        double z=d.foe.z()-(h.z()+h.dx()*EYE_SIDE-h.dz()*EYE_AFT);
        d.watch.inputs(true,180+toDegrees(atan2(x,-z)),toDegrees(atan2(EYE_HEIGHT-height,hypot(x,z))),1);
    }
    private static double span(NavalDuel d,double offset,double height,int sign,int target){
        var f=d.foe;
        double fx=f.x()+f.dx()*FORE-f.dz()*offset,fz=f.z()+f.dz()*FORE+f.dx()*offset;
        // Flight of 9 ticks. The 5th step crosses the screen at its mid-time.
        var v=new Volley(OWN,target,fx+sign*f.dx()*9,fz+sign*f.dz()*9,fx-sign*f.dx()*9,fz-sign*f.dz()*9,
            9,0,1,AUTO,2*(height-9*.18)-1.42);
        return d.guard.contact(v,f,5d/9);
    }
    private static void geometry(Campaign c){
        var d=new NavalDuel(c);
        for(int i=0;i<100;i++)d.step(0,-1,false,3);
        check(d.guard.rows()==0&&d.guard.sweep()==0,"responded before first launch");
        d=new NavalDuel(c);
        for(int i=0;i<100&&d.guard.rows()<ROWS;i++)d.step(0,-1,i==4,3);
        check(d.guard.rows()==ROWS,"could not lower mantlet");
        d.guard.before(d.foe);
        for(int side:new int[]{-1,1}){
            for(double h:new double[]{LOW+.001,HIGH-.001})
                check(abs(span(d,side*(HALF-.01),h,1,RAIDER)-.5)<1e-8,"edge not covered");
            check(span(d,side*(HALF+.01),2,1,RAIDER)<0,"outside edge");
        }
        check(span(d,0,LOW-.01,1,RAIDER)<0&&span(d,0,HIGH+.01,1,RAIDER)<0,"above or below");
        check(span(d,0,2,-1,RAIDER)<0&&span(d,0,2,1,OWN)<0,"reverse or other target");
    }
    private static void play(Campaign c,boolean cloth,int delay){
        var d=new NavalDuel(c);
        int hit=0,blocked=0,turn=0,opened=0;
        for(int i=0;i<640&&!d.boarded()&&!d.ended();i++){
            boolean seek=cloth?hit==0:blocked==0;
            if(cloth&&seek&&i>=110)aim(d,8.75);
            else d.watch.inputs(false,0,0,0);
            boolean fire=seek?d.canFire()&&i>=4+delay:!cloth&&d.close();
            int steer=seek||abs(d.bearing())<=6?0:Integer.signum(d.bearing());
            int hp=d.foe.hp();
            d.step(steer,seek?-1:1,fire,3);
            for(var e:d.events())if(e.kind()==Event.DEFLECT){
                check(e.shot().source()==OWN&&e.ship()==RAIDER&&e.fraction()>0&&e.fraction()<1&&
                    d.guard.blocked()&&hp==d.foe.hp()&&!d.bolts().contains(e.shot()),"deflected damage / stale bolt");
                double h=e.shot().height(e.fraction());
                check(h>=bottom(d.guard.rows())&&h<=HIGH&&d.guard.rows()>0,"impact behind board");
                blocked++;
            }else if(e.kind()==Event.HIT&&e.ship()==RAIDER&&e.shot().aim()==CANVAS){
                check(d.watch.torn()>0&&hp-d.foe.hp()==8,"aim above board");hit++;
            }else if(e.kind()==Event.LOOSE&&e.ship()==OWN&&e.shot().aim()==CANVAS&&d.guard.rows()>0)turn++;
            if(!seek&&d.guard.rows()==0)opened++;
            if(cloth&&opened>=10)break;
        }
        if(cloth)check(turn>0&&hit>0&&opened>=10,"a torn sail did not open the screen");
        else check(blocked>0&&opened>0&&d.boarded()&&d.own.hp()>0&&d.foe.hp()>0,"approach after deflection "+delay);
    }
    private static final class Outcomes {
        int won,closed,lost,hp,stops,flank,cross;
        void run(long seed,boolean heavy,int wind,int force,int mode){
            var d=new NavalDuel(seed,heavy,heavy?132:96,false,wind,force);
            boolean sweep=false,side=false;
            for(int i=0;i<810&&d.phase()==Phase.SAIL;i++){
                int turn=0,sail=-1;
                if(mode==1){
                    // Keep the raider on the port bow, clear of the barrel stop.
                    double angle=wrap(toRadians(d.bearing()+54));
                    turn=abs(angle)>.09?(int)signum(angle):0;
                    sail=d.own.trim()<.74&&d.distance()>31?1:d.distance()<28?-1:0;
                }else if(mode==3){turn=abs(d.bearing())>4?Integer.signum(d.bearing()):0;sail=1;}
                boolean fire=mode==3?d.close():d.canFire()&&(mode!=2||d.guard.rows()<3);
                int previous=d.guard.rows();
                d.step(turn,sail,fire,4);
                if(d.guard.sweep()!=0)sweep=true;
                if(d.crossed())side=true;
                if(d.guard.rows()<0||d.guard.rows()>ROWS||abs(previous-d.guard.rows())>1||
                    (d.raiderHeavy()?d.guard.sweep()!=0:d.guard.rows()!=0))throw new AssertionError("invalid deployment");
                for(var event:d.events())if(event.kind()==Event.DEFLECT)stops++;
            }
            if(d.phase()==Phase.WON)won++;
            if(d.phase()==Phase.LOST)lost++;
            if(d.phase()==Phase.HAUL)closed++;
            if(sweep)flank++;
            if(side)cross++;
            hp+=d.own.hp();
        }
    }
    private static void matrix(){
        var modes=new Outcomes[]{new Outcomes(),new Outcomes(),new Outcomes(),new Outcomes()};
        int cases=0;
        for(int wave=0;wave<2;wave++)for(int rig=0;rig<4;rig++)
            for(int wind=0;wind<8;wind++)for(int force=1;force<=3;force++){
                for(int m=0;m<modes.length;m++)modes[m].run(rig*1024L+(rig&1)*2L+wave*241L,rig>=2,wind,force,m);
                cases++;
            }
        var idle=modes[0];var steer=modes[1];var wait=modes[2];var grapple=modes[3];
        check(idle.stops>0&&idle.flank>0&&idle.lost>0&&idle.won>0,"one forced idle result");
        check(steer.hp>idle.hp&&steer.won>idle.won&&steer.cross>idle.cross&&steer.stops<idle.stops,"ineffective maneuver");
        check(wait.stops<idle.stops&&wait.won>idle.won,"no opening between shots");
        check(grapple.closed==cases,"some hook approaches failed");
        System.out.println("NAVAL_GUARD_CHECKS_OK assertions="+assertions+" matchups="+cases+" fire="+idle.won+" move="+
            steer.won+" time="+wait.won+" hooks="+grapple.closed+" idleBlocks="+idle.stops+" movingBlocks="+
            steer.stops+" lightFlanks="+idle.flank+" idleHP="+idle.hp/cases+" movingHP="+steer.hp/cases);
    }
    public static void main(String[] args){
        var c=patrol();long random=c.random;int hp=c.naval.hp();
        geometry(c);play(c,true,0);
        for(int delay:new int[]{0,10,20,30,40})play(c,false,delay);
        check(c.random==random&&c.naval.hp()==hp&&c.naval.valid(c),"transient duel leaked");
        matrix();
    }
}
