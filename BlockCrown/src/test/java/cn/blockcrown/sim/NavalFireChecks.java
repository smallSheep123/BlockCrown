package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;
import static cn.blockcrown.sim.NavalWatch.*;
import static java.lang.Math.*;

/** The same encounter and cargo, varied only by helm and bow-gun commands.
 * Use the real transaction, trigger, timing, fire line and prize. */
public final class NavalFireChecks {
    private NavalFireChecks(){}
    private static int checks,saves;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static Campaign reload(Campaign c){
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            var json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            var r=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            check(r.naval.valid(r)&&r.mission.valid(r)&&r.roster.valid(r),"invalid crossing");
            check(r.gold==c.gold&&r.random==c.random&&r.time==c.time&&r.count()==c.count()&&
                java.util.Arrays.equals(c.cargo,r.cargo)&&java.util.Objects.equals(c.naval.tow(),r.naval.tow())&&
                r.naval.fleet.count()==c.naval.fleet.count()&&r.naval.hp()==c.naval.hp(),"trial altered by load");
            saves++;return r;
        }catch(ClassNotFoundException skip){return c;}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void issue(Campaign c,int code){
        var q=c.naval.offer(c,code);check(q.enabled(),code+" "+q.block());
        c.command("naval",code,q.stamp());
    }
    private static Campaign patrol(int seed,int count){
        var c=Campaign.create(seed);var port=Realm.PLACES[30];
        c.setFoot(port.bx(),port.bz(),true);
        int before=c.gold;
        if(count>0)c.command("buy",3,count);
        check(c.cargo[3]==count&&(count==0||c.gold<before),"wool not purchased "+c.cargo[3]);
        issue(c,Naval.BUY);issue(c,Naval.patrol(35,4));c.command("speed",4,0);
        for(int i=0;i<1200&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.contact()==4&&c.mission.forecast(c)==7,"wrong patrol");
        return c;
    }
    private static void train(NavalDuel d,double elevation,double offset){
        var h=d.own;var target=d.foe;
        double x=h.x()-h.dz()*EYE_SIDE-h.dx()*EYE_AFT;
        double z=h.z()+h.dx()*EYE_SIDE-h.dz()*EYE_AFT;
        double a=target.x()-x,b=target.z()-z;
        double r=hypot(a,b);
        d.watch.inputs(true,180+toDegrees(atan2(a,-b))+offset,toDegrees(atan2(EYE_HEIGHT-elevation,r)),1);
    }
    private static void dry(){
        for(int mode=0;mode<=4;mode++){
            var c=patrol(143748,mode==0?0:2);
            int wool=c.cargo[3],cash=c.gold;
            var d=new NavalDuel(c);
            d.fire.order(true);
            // Empty locker, bad elevation, bad bearing, uncommitted shot,
            // automatic sights: no underflow and no ordinary bolt substituted.
            if(mode!=4)train(d,mode==1?25:.4,mode==2?138:0);
            d.step(0,0,mode!=3,7);
            check(!d.fire.spent()&&d.own.reload()==0&&c.cargo[3]==wool,"empty release "+mode);
            d.fire.order(false);d.watch.inputs(false,0,0,1);
            d.step(0,0,true,7);
            check(!d.fire.spent()&&d.own.reload()>0&&c.cargo[3]==wool&&c.gold==cash,"regular bolt");
        }
        var c=patrol(143748,2);
        int ticket=c.mission.serial;
        var d=new NavalDuel(c);
        train(d,.4,24);d.fire.order(true);d.step(0,0,true,7);
        check(d.fire.spent()&&c.cargo[3]==1,"no charge");
        int misses=0;
        for(int i=0;i<110;i++){
            train(d,.4,0);d.step(0,0,true,7);
            for(var e:d.events())if(e.kind()==Event.MISS&&d.fire.lit(e.shot()))misses++;
            check(!d.fire.burning(RAIDER)&&c.cargo[3]==1,"repeat shot");
        }
        check(misses==1&&d.own.reload()==0&&d.foe.hp()==d.foe.max,"miss or duplicate");
        d.account(c,ticket);
        c.mission.settle(c,FieldMission.WITHDRAW,d.own.hp(),false,new int[4],0,0,new int[4]);
        check(!d.fire.supplied()&&reload(c).cargo[3]==1&&c.naval.tow()==null,"withdrawal refund");
    }
    private static NavalPrize prize(boolean flame){
        var c=reload(patrol(143748,2));
        var d=new NavalDuel(c);
        int start=c.mission.serial,loose=0,heat=0;
        double initial=0,lowest=1;
        long rng=c.random;
        for(int t=0;t<640&&!d.boarded()&&!d.ended();t++){
            boolean shot=flame&&t==1;
            if(shot)train(d,6.96,0);
            else d.watch.inputs(false,0,0,1);
            d.fire.order(shot);
            int b=d.bearing();
            d.step(abs(b)>4?signum(b):0,1,shot||d.close(),7);
            for(var e:d.events())if(e.kind()==Event.LOOSE&&e.ship()==OWN){
                check(e.shot().harm()==4&&d.fire.lit(e.shot()),"stacked bolt bonus");
                loose++;
            }
            if(d.fire.burning(RAIDER)){
                if(heat++==0)initial=d.foe.trim();
                lowest=min(lowest,d.foe.trim());
                check(abs(d.fire.across(RAIDER))<=4.8&&d.fire.height(d.foe)>=3.3,"fire lost the sail");
                if(d.fire.fighting()&&d.sighted()>=0)check(d.foe.reload()>0,"fire crew fired gun");
            }
            check(c.cargo[3]==2-loose&&c.random==rng&&d.fire.damage(OWN)==0,"lost goods or upwind ignition");
        }
        check(d.boarded()&&!d.fire.burning(RAIDER)&&d.foe.hp()==d.foe.max-4*loose-d.fire.damage(RAIDER),
            "missing hull damage");
        if(flame)check(loose==1&&lowest<.10&&initial>.5&&heat>35&&d.fire.damage(RAIDER)>10,"failed to reef");
        else check(loose==0&&heat==0&&d.foe.hp()==d.foe.max,"cold patrol");
        d.step(0,0,false,0);d.account(c,start);
        c.mission.settle(c,FieldMission.SUCCESS,d.own.hp(),true,new int[4],0,0,new int[4]);
        var award=c.naval.tow();
        check(award!=null&&award.hp()==d.foe.hp()&&c.naval.victories()==1,"wrong condition");
        int cash=c.gold;
        d.account(c,start);
        c.mission.settle(c,FieldMission.SUCCESS,d.own.hp(),true,new int[4],0,0,new int[4]);
        check(c.gold==cash&&c.cargo[3]==2-loose&&award.equals(reload(c).naval.tow()),"reclaimed");
        return award;
    }
    private static int wind(int reaction){
        var c=patrol(143752,1);var d=new NavalDuel(c);
        boolean danger=false,burn=false;
        int first=0,douse=0;
        for(int t=0;t<312&&!d.ended();t++){
            boolean shoot=t==83;
            if(shoot)train(d,.4,0);
            else d.watch.inputs(false,0,0,1);
            d.fire.order(shoot);
            boolean furl=reaction==1&&danger||reaction==2&&burn;
            d.step(0,furl?-1:0,shoot,7);
            if(d.fire.exposed()&&!danger){first=d.now();danger=true;}
            if(d.fire.burning(OWN)){
                check(danger&&d.now()-first>=17&&d.watch.progress()==0,"no warning or repair in fire");
                burn=true;
            }else if(burn&&douse==0)douse=d.now();
        }
        check(danger&&burn==(reaction!=1)&&!d.fire.burning(OWN)&&c.cargo[3]==0,"wind response "+reaction+" first="+first+
            " douse="+douse+" now="+d.now()+" phase="+d.phase()+" heat="+d.fire.heat(OWN)+" lost="+d.fire.damage(OWN));
        if(burn)check(douse>first&&d.fire.damage(OWN)>0,"missing damage");
        return d.fire.damage(OWN);
    }
    private static void guard(){
        var c=Campaign.create(143748);
        var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        c.gold=520;c.command("buy",3,1);
        issue(c,Naval.BUY);issue(c,NavalFleet.BUILD);issue(c,Naval.sail(35,Naval.CONVOY));
        while(!c.mission.active()&&c.naval.sailing()&&c.time<900)c.tick();
        check(c.naval.engaged(c)&&c.naval.escort()&&c.cargo[3]==1,"no convoy");
        for(int trial=0;trial<10;trial++){
            int variant=trial*4,delay=240+variant*5%150,cycle=50+(variant%8)*18;
            var d=new NavalDuel(c);
            var obstruction=d.hull(variant%8==0?MERCHANT:CUTTER);
            d.order(0,2,variant%5);d.fire.order(true);
            for(int i=0;i<delay&&!d.ended();i++){
                var h=d.own;
                double ex=h.x()-h.dz()*EYE_SIDE-h.dx()*EYE_AFT;
                double ez=h.z()+h.dx()*EYE_SIDE-h.dz()*EYE_AFT;
                d.watch.inputs(true,180+toDegrees(atan2(obstruction.x()-ex,ez-obstruction.z())),0,2);
                boolean blocked=d.screen()>=0;
                d.step((i/cycle+variant/2)%2==0?1:-1,1,blocked,4);
                if(blocked&&d.screen()>=0){
                    check(!d.fire.spent()&&c.cargo[3]==1&&d.own.reload()==0&&d.fire.supplied(),"charged through escort");
                    return;
                }
                check(!d.fire.spent(),"unstable blocker in fixture "+trial);
            }
        }
        throw new AssertionError("no friendly shield in fixture");
    }
    public static void main(String...args){
        dry();guard();
        var good=prize(false);var burned=prize(true);
        check(good.hp()>burned.hp()&&good.frame()>burned.frame()&&good.timber()>burned.timber(),"same prize");
        int full=wind(0),early=wind(1),late=wind(2);
        check(full>late&&late>early&&early==0,"trim made no difference");
        System.out.println("NAVAL_FIRE_CHECKS assertions="+checks+" saves="+saves+" prize="+good.hp()+"->"+burned.hp()
            +" frame="+good.frame()+"->"+burned.frame()+" burns="+full+"/"+late+"/"+early);
    }
}
