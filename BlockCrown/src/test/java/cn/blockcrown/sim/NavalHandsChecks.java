package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static cn.blockcrown.sim.NavalWatch.*;
import static java.lang.Math.*;

/** Fire control, transient damage, and the trajectory of a real damaged wing.
 * Uses the same intercepted sortie and three soldiers as SurveySeaHelp. */
public final class NavalHandsChecks {
    private NavalHandsChecks(){}
    private static int checks;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static Campaign patrol(boolean wing){
        var c=Campaign.create(143748L);var t=Realm.PLACES[30];c.setFoot(t.bx(),t.bz(),true);
        for(int action:new int[]{BUY,NavalFleet.BUILD,Naval.patrol(35,3)}){
            if(action==NavalFleet.BUILD&&!wing)continue;
            var q=c.naval.offer(c,action);check(q.enabled(),q.block());
            c.command("naval",action,q.stamp());
            if(action==NavalFleet.BUILD)c.naval.fleet.damage(0,NavalFleet.MINIMUM);
        }
        c.command("speed",4,0);
        for(int i=0;i<1000&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.valid(c)&&c.naval.contact()==3,"real sighting");
        return c;
    }
    private static double eyeX(Hull h){return h.x()-h.dz()*EYE_SIDE-h.dx()*EYE_AFT;}
    private static double eyeZ(Hull h){return h.z()+h.dx()*EYE_SIDE-h.dz()*EYE_AFT;}
    private static void train(NavalDuel d,double offset,double height,int hands){
        double x=d.foe.x()-eyeX(d.own),z=d.foe.z()-eyeZ(d.own);
        double yaw=180+toDegrees(atan2(x,-z))+offset;
        double pitch=toDegrees(atan2(EYE_HEIGHT-height,hypot(x,z)));
        d.watch.inputs(true,yaw,pitch,hands);
    }
    private static void bounds(){
        var c=patrol(false);
        for(int aim:new int[]{OFF,LOW,HIGH}){
            NavalDuel d=new NavalDuel(c);
            train(d,aim==OFF?125:0,aim==LOW?-4:aim==HIGH?16:1,2);
            d.step(0,-1,true,3);
            check(d.watch.aim()==aim&&d.bolts().isEmpty()&&!d.canFire()&&d.own.reload()==0,"mechanical limit "+aim);
        }
        var d=new NavalDuel(c);
        train(d,26,1,2);d.step(0,-1,true,3);
        check(d.bolts().size()==1&&d.own.reload()>0,"did not expend wide shot");
        var bolt=d.bolts().get(0);
        double x=bolt.aimX(),z=bolt.aimZ();
        boolean missed=false;
        for(int t=0;t<45;t++){
            train(d,0,1,2);d.step(1,-1,false,3);
            check(bolt.aimX()==x&&bolt.aimZ()==z,"shot followed camera");
            for(var e:d.events())if(e.kind()==Event.MISS)missed=true;
        }
        check(missed&&d.foe.hp()==d.foe.max&&d.watch.torn()==0,"off-axis shot auto corrected");
        d.watch.inputs(false,0,0,2);d.step(0,-1,false,3);
        check(d.watch.aim()==AUTO,"sight stuck after release");
    }
    private static void mixed(){
        var c=patrol(false);long random=c.random;
        var d=new NavalDuel(c);var ghost=new NavalDuel(c);
        int rig=0,hull=0,patch=0,repairs=0;
        for(int i=1;i<=460&&!d.ended()&&!d.boarded();i++){
            if(i<100)train(d,0,i<25?7:.5,2);else d.watch.inputs(false,0,0,2);
            int before=d.own.hp();
            d.step(0,-1,i==8||i==75||i>=253&&i%4==0&&d.canFire(),3);
            ghost.step(0,-1,false,3);
            for(var e:d.events()){
                if(e.kind()==Event.HIT&&e.ship()==RAIDER){
                    if(e.shot().aim()==CANVAS){
                        check(d.watch.torn()==SNARL&&d.foe.hp()==d.foe.max-8,"no spar damage");
                        rig++;
                    }
                    if(e.shot().aim()==HULL){
                        check(e.shot().harm()==29,"bow bolt not distinguished from manual");hull++;
                    }
                }
                if(e.kind()==Event.PATCH){
                    patch=d.own.hp()-before;repairs++;
                    check(patch==MAX_PATCH&&d.own.hp()<=96&&d.watch.percent()==0,"patched beyond damage");
                }
            }
            if(i==78)check(d.foe.speed()<ghost.foe.speed()*.78,"rigging did not check pursuit");
            if(i==188)check(d.watch.torn()==0,"permanent rig lock");
        }
        check(d.phase()==Phase.WON&&rig==1&&hull==1&&repairs==1&&d.watch.patched()==patch,"mixed sea trial");
        check(c.random==random&&c.naval.hp()==96&&c.naval.victories()==0,"field leaked to campaign");
        c.mission.settle(c,FieldMission.SUCCESS,d.own.hp(),false,new int[4],0,0,new int[4]);
        check(c.naval.victories()==1&&c.naval.hp()==d.own.hp()&&c.naval.hp()<96,"final hull ignored");
        System.out.printf("NAVAL_HANDS sail=%d aimedHull=%d patch=%d left=%d%n",rig,hull,patch,d.own.hp());
    }
    private static void caulking(){
        var c=patrol(false);
        for(int people:new int[]{0,1,2}){
            var d=new NavalDuel(c);int previous=0;
            boolean interrupted=false;
            for(int i=0;i<360&&!d.ended()&&!d.boarded();i++){
                int hp=d.own.hp();
                d.watch.inputs(false,0,0,people);
                d.step(0,-1,previous==14&&!interrupted,3);
                if(previous==14&&!interrupted){
                    check(d.watch.percent()==0&&d.watch.patched()==0,"shot did not cancel work");interrupted=true;
                }
                if(d.own.hp()>hp)check(d.watch.patched()>0&&d.own.hp()<=96,"unearned health");
                previous=d.watch.progress();
            }
            check(people==0?d.watch.patched()==0&&d.watch.progress()==0:interrupted&&d.watch.patched()==(people==1?10:14),
                "crew effort "+people+" / "+d.watch.patched());
        }
        var old=new NavalDuel(28,false,36,false,4,3);
        for(int i=0;i<82;i++){
            old.watch.inputs(false,0,0,2);old.step(0,-1,false,2);
            check(old.own.hp()==36&&old.watch.progress()==0,"healed old damage");
        }
    }
    private static void wreck(boolean steer){
        var c=patrol(true);int initial=c.count(),serial=c.mission.serial;
        var d=new NavalDuel(c);
        int sunk=-1,rescued=0;
        double[] x=new double[2],z=new double[2];
        for(int t=0;t<475&&d.phase()==Phase.SAIL;t++){
            d.watch.inputs(false,0,0,1);d.order(0,2,0);
            double rudder=0,power=-1;
            if(sunk>=0){
                double near=Double.MAX_VALUE,bearing=0;var ship=d.own;
                for(int j=0;j<2;j++)if((rescued&(1<<j))==0){
                    if(recoverable(ship,x[j],z[j])){rescued|=1<<j;continue;}
                    double r=reach(ship,x[j],z[j]);
                    if(r<near){near=r;bearing=toDegrees(wrap(atan2(x[j]-ship.x(),ship.z()-z[j])-ship.heading()));}
                }
                if(rescued==3)break;
                if(steer){
                    rudder=abs(bearing)<6?0:signum(bearing);
                    power=near<=6.7||abs(bearing)>52?-1:1;
                }
            }
            d.step(rudder,power,false,3);
            if(d.hull(CUTTER).hp()==0&&sunk<0){
                sunk=t;
                var h=d.hull(CUTTER);
                check(reach(d.own,h.x(),h.z())>6,"remote rescue");
                for(int j=0;j<2;j++){
                    double a=j==0?1.04:-1.04,l=j==0?-2.55:2.18;
                    x[j]=h.x()-h.dz()*a+h.dx()*l;z[j]=h.z()+h.dx()*a+h.dz()*l;
                }
            }
        }
        check(sunk>=0&&(steer?rescued==3:rescued==0),"not an actionable rescue");
        check(c.naval.fleet.hull(0)==NavalFleet.MINIMUM&&c.count()==initial,"pre-settlement change");
        d.account(c,serial+1);
        check(c.naval.fleet.hull(0)==NavalFleet.MINIMUM,"wrong field ticket");
        d.account(c,serial);
        check(c.naval.fleet.hull(0)==0&&c.count()==initial,"lost cutter was charged as crew");
        System.out.printf("NAVAL_WRECK acted=%s sunk=%d tick=%d recoverable=%d%n",steer,sunk,d.now(),Integer.bitCount(rescued));
    }
    public static void main(String[]args){
        bounds();mixed();caulking();wreck(true);wreck(false);
        System.out.println("NAVAL_HANDS_CHECKS assertions="+checks);
    }
}
