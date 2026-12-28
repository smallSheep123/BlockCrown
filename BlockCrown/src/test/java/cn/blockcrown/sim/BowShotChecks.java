package cn.blockcrown.sim;

import java.util.Random;
import static cn.blockcrown.sim.BowShot.Response.*;

/** Standalone checks against a tick-by-tick projectile, independent of Forge. */
public final class BowShotChecks {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static void close(double a,double b,double tolerance){
        if(!(Math.abs(a-b)<=tolerance))throw new AssertionError(a+" != "+b);
    }

    private static BowShot.Arc flight(double dx,double dy,double dz,double vx,double vz){
        BowShot bow=new BowShot();
        for(int tick=0;tick<=20;tick+=5)bow.sample(tick,443+vx*tick,-920+vz*tick);
        var arc=bow.aim(dx,dy,dz);
        check(arc!=null,"unreachable "+dx+", "+dy+", "+dz+" velocity "+vx+", "+vz);
        double x=0,y=0,z=0,u=arc.vx(),v=arc.vy(),w=arc.vz();
        close(Math.sqrt(u*u+v*v+w*w),BowShot.SPEED,1e-9);
        for(int i=0;i<arc.ticks();i++){
            double dt=Math.min(1,arc.ticks()-i);
            x+=dt*u;y+=dt*v;z+=dt*w;
            close(x,arc.x(i+dt),1e-9);close(y,arc.y(i+dt),1e-9);close(z,arc.z(i+dt),1e-9);
            u*=.99f;v=v*.99f-.05f;w*=.99f;
        }
        double lead=Math.min(arc.ticks(),7/Math.max(.01,Math.hypot(vx,vz)));
        close(Math.hypot(Math.hypot(x-dx-vx*lead,z-dz-vz*lead),y-dy),0,.10);
        return arc;
    }
    private static void motion(){
        BowShot bow=new BowShot();
        bow.sample(0,0,0);bow.sample(5,1,0);bow.sample(10,2.3,0);
        bow.sample(10,97,0); // same tick cannot perturb the estimate
        var aim=bow.aim(0,0,18);
        double prediction=aim.x(aim.ticks())/aim.ticks();
        check(prediction>.20&&prediction<.26,"motion not smoothed");
        bow.sample(15,1.3,0);
        check(bow.aim(0,0,18).vx()<0,"turn");
        bow.sample(20,1.3,0);
        close(bow.aim(0,0,18).vx(),0,1e-9);
        bow.sample(25,35,0);
        close(bow.aim(0,0,18).vx(),0,1e-9);
        bow.sample(30,36,0);bow.reset();bow.sample(35,-52,0);
        close(bow.aim(0,0,18).vx(),0,1e-9);
        check(bow.aim(0,0,0)==null&&bow.aim(500,0,0)==null,"invalid intercept");
    }
    private static void lanes(){
        var flat=flight(0,-.42,16,0,0);
        check(flat.blocked(-.68,-2,11.32,.68,.68,12.68),"player beyond nine blocks");
        check(flat.blocked(-1.1,-1.9,7,1.1,.63,9),"horse in lane");
        check(!flat.blocked(.1,-1.9,7,2.3,.63,9),"horse clear");
        check(!flat.blocked(-1,-2,-7,1,1,-6),"behind archer");
        check(!flat.blocked(-1,-2,17,1,1,18),"beyond intended impact");
        var wall=flight(-27,-12,0,0,0);
        check(!wall.blocked(-14,-15,-.7,-12,-11,.7),"clear overhead");
        check(wall.blocked(-14,-6,-.7,-12,-2,.7),"raised platform");
        var rising=flight(12,11,0,0,0);
        check(!rising.blocked(6,-1,-.7,7,2,.7),"high angle over ally");
        check(rising.blocked(6,5,-.7,7,9,.7),"archer on the ramp");
        var diagonal=flight(12,-.5,12,0,0);
        check(!diagonal.blocked(6,-3,7,6.9,3,8),"near but outside diagonal");
        check(diagonal.blocked(6,-3,6.8,6.9,3,8),"narrow diagonal clip");
    }
    private static void skirmish(){
        var p=new BowShot.Pressure();
        check(p.decide(0,false,false,4,false)==BOW,"enemy behind gate");
        check(p.decide(5,false,true,8,false)==BOW,"premature guard");
        check(p.decide(10,false,true,2.7*2.7,false)==BRACE,"guard on contact");
        close(p.defend(1,1,4),4,0);
        close(p.defend(3,-1,4),4,0);
        close(p.defend(4,1,11),11,0);
        close(p.defend(4,1,4),2.48,.001);
        close(p.defend(5,1,4),4,0);
        check(p.decide(15,false,true,4,false)==HOLD,"vanished guard");
        check(p.decide(20,false,true,4,false)==DRAW_BLADE,"no blade on station");
        check(p.decide(25,true,true,4,false)==FIGHT,"failed to engage");
        check(p.decide(30,true,true,64,false)==SEPARATE,"instant stow");
        check(p.decide(35,true,true,10,false)==FIGHT,"lost sword under pressure");
        for(int i=40;i<60;i+=5)check(p.decide(i,true,true,64,false)==SEPARATE,"unsafe return");
        check(p.decide(60,true,true,64,false)==RESTORE,"failed to stow");
        check(p.decide(65,false,true,64,false)==BOW,"stale close state");
        check(p.decide(70,false,true,4,true)==BRACE,"second guard");
        p.interrupt();close(p.defend(4,1,4),4,0);
        check(p.decide(80,false,true,4,true)==RETREAT,"no attempt to get clear");
        check(p.decide(85,false,true,4,false)==HOLD,"cut retreat short");
        check(p.decide(90,false,true,4,false)==DRAW_BLADE,"retreat loop");
        p=new BowShot.Pressure();
        p.decide(0,false,true,4,true);
        check(p.decide(10,false,true,4,true)==RETREAT,"missed gap");
        check(p.decide(15,false,true,32,false)==BOW,"drew blade after escaping");
        check(p.decide(20,false,true,4,false)==DRAW_BLADE,"repeated parry");
        check(BowShot.score(400,7,false,false)<BowShot.score(150,150,true,false),"pressure lost to reservations");
        p=new BowShot.Pressure();
        int draws=0,guards=0;
        boolean armed=false;
        for(int tick=0;tick<=320;tick+=5){
            // Jitter across the engagement threshold for sixteen seconds.
            double gap=tick%10==0?2.69:2.71;
            var reaction=p.decide(tick,armed,true,gap*gap,false);
            if(reaction==BRACE)guards++;
            if(reaction==DRAW_BLADE){draws++;armed=true;}
            check(reaction!=RESTORE,"weapon flicker");
        }
        check(draws==1&&guards==1,"renewed bow guard under pressure");
        p=new BowShot.Pressure();
        p.decide(0,false,true,4,false);
        close(p.defend(9,1,6),6,0);
        p.decide(10,false,true,64,false);
        check(p.decide(55,false,true,4,false)==BRACE,"guard cooldown stuck");
        close(p.defend(6,1,8),6.25,0);
        close(p.defend(7,1,3),3,0);
    }
    public static void main(String[] args){
        motion();lanes();skirmish();
        check(BowShot.score(320,320,true,false)<BowShot.score(80,80,false,false),"hold aim");
        check(BowShot.score(320,320,true,false)>BowShot.score(5,5,false,true),"melee first");
        check(BowShot.score(110,110,false,true)>BowShot.score(175,175,false,false),"retarget");
        for(int order=0;order<=5;order++){
            check(!BowShot.mayStep(order,true,false)&&!BowShot.mayStep(order,false,true),"gate or bridge");
            check(BowShot.mayStep(order,false,false)==(order==0||order==4||order==5),"formation "+order);
        }
        Random random=new Random(143748L);
        for(int i=0;i<10000;i++){
            double yaw=random.nextDouble()*Math.PI*2,heading=random.nextDouble()*Math.PI*2;
            double range=4+random.nextDouble()*(i%2==0?32.9:21.9);
            double height=(i%2==0?-1:1)*Math.min(14,range*.65)*random.nextDouble();
            double radius=Math.sqrt(range*range-height*height),pace=random.nextDouble()*.44;
            var arc=flight(radius*Math.cos(yaw),height,radius*Math.sin(yaw),pace*Math.cos(heading),pace*Math.sin(heading));
            double t=arc.ticks()*random.nextDouble(),x=arc.x(t),y=arc.y(t),z=arc.z(t);
            check(arc.blocked(x-.01,y-.01,z-.01,x+.01,y+.01,z+.01),"missed segment "+i);
        }
        System.out.println("BowShotChecks OK: 10000 moving targets, gate and bridge orders, arc clearance, close exchanges");
    }
}
