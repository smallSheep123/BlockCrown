package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** An ordinary crossing with the same wind, ship and crew. The second
 * captain buys a cutter. No encounter, budget or crew is scripted. */
public final class TackChecks {
    private TackChecks(){}
    private static int checks,saves;
    private static void verify(boolean ok,String why){
        checks++;
        if(!ok)throw new AssertionError(why);
    }
    private static Campaign reload(Campaign c){
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            var json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            var r=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            verify(r.naval.valid(r)&&r.mission.valid(r)&&r.roster.valid(r),"invalid crossing");
            verify(r.gold==c.gold&&r.random==c.random&&r.time==c.time&&r.count()==c.count()&&
                r.naval.fleet.count()==c.naval.fleet.count()&&r.naval.hp()==c.naval.hp(),"trial altered by load");
            saves++;return r;
        }catch(ClassNotFoundException skip){return c;}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void pay(Campaign c,int op){
        Offer q=c.naval.offer(c,op);
        verify(q.enabled(),op+" "+q.block());
        int start=c.gold;
        c.command("naval",op,q.stamp());
        verify(start-q.cost()==c.gold&&c.naval.valid(c),"unpaid passage");
    }
    private static Campaign encounter(boolean armed){
        Campaign c=Campaign.create(143749L);
        var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        c.command("speed",4,0);c.command("wait",18,0);
        for(int i=0;i<500&&c.time<240;i++)c.tick();
        verify(c.paused&&c.time==240,"wait did not finish");
        pay(c,BUY);
        if(armed)pay(c,NavalFleet.BUILD);
        pay(c,sail(35,CONVOY));
        for(int i=0;i<500&&!c.mission.active();i++)c.tick();
        verify(c.mission.active()&&c.mission.type==FieldMission.NAVAL&&c.naval.escort()&&
            c.naval.wind(c)==7&&c.naval.strength(c)==3&&c.mission.forecast(c)==4,"wrong crossing");
        return c;
    }
    private static NavalDuel screen(Campaign c,int hands,int order,int expected){
        // Identical helm. On one crossing the cutter is recalled. On the
        // other it guards the merchant and becomes the second target.
        var d=new NavalDuel(c);
        int shots=0,lock=-1,held=0;
        for(int t=0;t<230;t++){
            d.order(0,hands,order);d.step(0,-1,false,4);
            for(var e:d.events())if(e.kind()==Event.LOOSE&&e.ship()==RAIDER){
                verify(lock==e.shot().target()&&held>=16,"no bearing warning");
                shots++;
                if(shots==2)verify(e.shot().target()==expected,"guard did not draw fire");
            }
            int next=d.sighted();
            held=next==lock?held+1:1;lock=next;
        }
        verify(shots==2,"expected two real enemy volleys");
        return d;
    }
    private static void manual(NavalDuel d){
        var a=d.own;var b=d.foe;
        double x=b.x()-a.x()+a.dz()*NavalWatch.EYE_SIDE+a.dx()*NavalWatch.EYE_AFT;
        double z=b.z()-a.z()-a.dx()*NavalWatch.EYE_SIDE+a.dz()*NavalWatch.EYE_AFT;
        d.watch.inputs(true,180+toDegrees(atan2(x,-z)),toDegrees(atan2(NavalWatch.EYE_HEIGHT-7.4,hypot(x,z))),1);
    }
    private static void scenario(){
        var bare=encounter(false);var c=encounter(true);
        var right=new NavalDuel(bare);var left=new NavalDuel(c);
        verify(c.time==bare.time&&c.count()==bare.count()&&bare.gold-c.gold==84&&right.wind()==left.wind()&&
            right.foe.max==left.foe.max&&left.raiderHeavy()&&left.escorts()==1&&right.escorts()==0,"not a paired crossing");
        verify(left.bearing()<=-25&&right.bearing()>=25&&left.canFire()&&right.canFire(),"wrong approach lane");
        c=reload(c);
        var d=new NavalDuel(c);
        verify(d.bearing()==left.bearing()&&d.foe.x()==left.foe.x()&&d.foe.heading()==left.foe.heading(),"lane rerolled");
        long rng=c.random;
        var recalled=screen(c,2,1,MERCHANT);var guard=screen(c,2,2,CUTTER);
        var empty=screen(c,0,2,MERCHANT);var watch=screen(c,1,2,CUTTER);
        verify(empty.merchant.hp()==recalled.merchant.hp()&&empty.hull(CUTTER).hp()==NavalFleet.FRAME&&
            watch.merchant.hp()==guard.merchant.hp()&&watch.hull(CUTTER).hp()<NavalFleet.FRAME,"phantom escort");
        verify(guard.merchant.hp()==FREIGHT&&recalled.merchant.hp()<FREIGHT&&
            guard.hull(CUTTER).hp()<recalled.hull(CUTTER).hp(),"fictitious interception");
        boolean torn=false;
        int hook=0;
        for(int t=1;t<=430&&!d.boarded()&&!d.ended();t++){
            if(t<=10)manual(d);else d.watch.inputs(false,0,0,1);
            d.order(0,2,2);
            int turn=t>17&&abs(d.bearing())>5?Integer.signum(d.bearing()):0;
            d.step(turn,t<=17?-1:1,t==10||d.close()&&t%3==0,4);
            if(!torn&&d.watch.torn()>0){
                verify(d.watch.result()==NavalWatch.CANVAS&&d.foe.hp()==d.foe.max-8,"false sail strike");
                torn=true;
            }
            if(hook==0&&d.phase()==Phase.HAUL)hook=d.now();
        }
        verify(torn&&hook>0&&d.boarded()&&d.now()==hook+GRAPPLING,"lost manual boarding window");
        verify(c.random==rng&&c.naval.hp()==96&&c.naval.fleet.hull(0)==NavalFleet.FRAME,"preview leaked to campaign");
        System.out.println("TACK_PAIR bare="+right.bearing()+" guard="+left.bearing()+" merchant="+
            recalled.merchant.hp()+"/"+guard.merchant.hp()+" wing="+guard.hull(CUTTER).hp()+" hook="+hook+" canvas=true");
        // Withdrawal before the boats close cannot pay a prize, consume
        // the next encounter or strand a ship in the field on restore.
        var early=new NavalDuel(c);
        for(int i=0;i<50;i++)early.step(1,-1,false,4);
        int serial=c.mission.serial,cash=c.gold;
        verify(early.phase()==Phase.SAIL&&!early.close(),"no early escape");
        early.account(c,serial);
        c.mission.settle(c,FieldMission.WITHDRAW,early.own.hp(),false,new int[4],0,early.merchant.hp(),new int[4]);
        c=reload(c);
        c.mission.settle(c,FieldMission.SUCCESS,96,true,new int[4],0,FREIGHT,new int[4]);
        verify(c.naval.returning()&&!c.mission.active()&&c.naval.defeats()==1&&c.naval.victories()==0&&c.gold==cash,"replayed prize");
        c.command("pause",0,0);
        for(int i=0;i<500&&c.naval.sailing();i++)c.tick();
        verify(c.here==30&&c.naval.moored()==30&&c.naval.deliveries()==0&&c.naval.fleet.hull(0)==NavalFleet.FRAME,
            "escaped cutter missing at port");
    }
    private static int run(NavalDuel d,boolean steer,boolean hook){
        verify(d.inArc()&&d.canFire()&&d.distance()<=RANGE,"opening shot lost");
        for(int t=1;t<485&&!d.ended();t++){
            int turn=steer&&abs(d.bearing())>5?Integer.signum(d.bearing()):0;
            d.step(turn,1,hook&&d.close(),4);
            if(d.phase()==Phase.HAUL)return t;
        }
        return 0;
    }
    private static void wind(){
        // The weather and the hull pairing, not just seed parity, matter.
        var fair=new NavalDuel(256,false,96,true,2,1);
        var onPatrol=new NavalDuel(256,false,96,false,2,1);
        var low=new NavalDuel(0,false,96,true,7,1);
        var high=new NavalDuel(0,false,96,true,7,3);
        var broad=new NavalDuel(0,true,132,true,7,3);
        var bolt=new NavalDuel(2,false,96,true,7,3);
        verify(abs(onPatrol.bearing())<2&&abs(fair.bearing())>abs(onPatrol.bearing()),"no patrol sighting advantage");
        verify(abs(high.bearing())>abs(low.bearing())&&abs(broad.bearing())>abs(high.bearing()),"wind or turn radius ignored");
        verify(abs(wrap(bolt.foe.heading()-high.foe.heading()))>.1,"identical bow approach");
    }
    private static void sweep(){
        int runs=0,active=0,straight=0,fromLeft=0,fromRight=0,headOn=0;
        for(boolean wide:new boolean[]{false,true})for(boolean heavy:new boolean[]{false,true}){
            int followed=0,ahead=0;
            for(long i=0;i<4;i++)for(int dir=0;dir<8;dir++)for(int wind=1;wind<=3;wind++){
                long seed=i*1024+(heavy?2:0)+(i&1);
                var d=new NavalDuel(seed,wide,wide?132:96,true,dir,wind);
                int bearing=d.bearing();
                if(bearing< -16)fromLeft++;else if(bearing>16)fromRight++;else if(abs(bearing)<3)headOn++;
                verify(d.raiderHeavy()==heavy&&d.own.max==(wide?132:96),"wrong rigs");
                if(run(d,true,true)>0)followed++;
                if(run(new NavalDuel(seed,wide,wide?132:96,true,dir,wind),false,true)>0)ahead++;
                verify(run(new NavalDuel(seed,wide,wide?132:96,true,dir,wind),true,false)==0,"forced hook before grace");
                runs++;
            }
            verify(followed==96&&ahead>0&&ahead<followed,"steering never mattered or inaccessible approach");
            active+=followed;straight+=ahead;
        }
        verify(fromLeft>0&&fromRight>0&&headOn>0,"single opening");
        System.out.println("TACK_SWEEP trials="+runs+" helm="+active+" ahead="+straight+
            " left="+fromLeft+" right="+fromRight+" nearBow="+headOn);
    }
    public static void main(String... args){
        scenario();wind();sweep();
        System.out.println("TACK_CHECKS saves="+saves+" assertions="+checks);
    }
}
