package cn.blockcrown.sim;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.NavalFleet.*;
import java.util.*;
/** Isolated random voyage fixture. No Forge world is opened. The board
 * result used here tests accounting only. A real crew fights separately
 * in SurveyRestitution, SurveyGrapple and SurveyDeckFire. */
public final class RunFleets{
    private static int voyages,worldTicks,withdrawals;
    private static long orders,saves,duration,battles,invoices,turns,success,challenged,captured,cutterLosses,mixed;
    private static int last,journey;
    static com.google.gson.Gson gson=new com.google.gson.Gson();
    static Random random;
    static void check(Campaign c,String step){
        if(c==null||!c.mission.valid(c)||!c.naval.valid(c)||!c.roster.valid(c)||!c.naval.traffic.valid(c)||c.gold<0)
            throw new AssertionError(step+" seed="+c.seed+" t="+c.time+" cmd="+last+" trip="+journey+" msg="+c.message+" mission="+c.mission.valid(c)+" naval="+c.naval.valid(c)+" roster="+c.roster.valid(c)+" traffic="+c.naval.traffic.valid(c));
    }
    static Campaign reload(Campaign c){
       check(c,"before");
       var data=gson.toJson(c);
       var next=gson.fromJson(data,Campaign.class);check(next,"after");
       if(c.random!=next.random||c.time!=next.time||!gson.toJson(c.naval).equals(gson.toJson(next.naval)))throw new AssertionError("reload");
       saves++;return next;
    }
    static boolean buy(Campaign c,int op){
        last=op;
        var q=c.naval.offer(c,op);
        if(!q.enabled())return false;
        c.command("naval",op,q.stamp());
        orders++;check(c,"order");
        var copy=gson.toJson(c.naval);
        int old=c.gold;
        c.command("naval",op,q.stamp());
        if(c.gold!=old||!copy.equals(gson.toJson(c.naval)))throw new AssertionError("replay "+op+" "+c.message);
        return true;
    }
    static Campaign meet(Campaign c){
       battles++;var n=c.naval; int kind=random.nextInt(10);
       var ticket=c.mission.serial;
       if(kind<2&&n.calls.available(c)&&n.calls.price(c)<=c.gold){
          c.command("hail",ticket,1);challenged++;
          if(c.mission.active())throw new AssertionError("hail");
       } else if(kind==2){
          c.command("withdraw",ticket,NAVAL);turns++;withdrawals++;
       } else {
          var d=new NavalDuel(c);int manoeuvre=random.nextInt(6);
          if(d.escorts()==2)mixed++;
          var crew=new NavalCrew(c);var list=crew.manifest(c);
          if(c.count()!=list.length||crew.size()!=c.mission.allowed(c))throw new AssertionError("ranks");
          for(int i=0;i<crew.size();i++)if(crew.role(i)!=list[i].role||list[i].status!=Roster.READY)throw new AssertionError("watch");
          int end=kind==3?21+random.nextInt(442):1900;
          for(int tick=0;tick<end&&!d.ended();tick++){
            int dir=tick/135%3-1;
            double turn=manoeuvre<=2?0:manoeuvre==3?d.bearing()/30.:manoeuvre==4?dir:1;
            double sail=manoeuvre<=2?manoeuvre-1:1;
            for(int i=0;i<d.escorts();i++)d.order(i,2,(manoeuvre+i)%6);
            boolean attack=d.canFire()&&(kind<6||manoeuvre>2)||d.close()&&kind>4;
            d.step(turn,sail,attack,d.phase()==NavalDuel.Phase.BOARD?0:c.mission.forecast(c));
          }
          int result=d.phase()==NavalDuel.Phase.WON?SUCCESS:d.phase()==NavalDuel.Phase.LOST?FAILURE:WITHDRAW;
          duration+=d.now();
          d.account(c,ticket);
          if(result==SUCCESS){success++;if(d.boarded())captured++;}
          for(int i=0;i<d.escorts();i++)if(d.hull(i+NavalDuel.CUTTER).hp()==0)cutterLosses++;
          c.mission.settle(c,result,d.own.hp(),d.boarded(),new int[4],0,d.merchant.hp(),new int[4]);
       }
       if(c.mission.active())throw new AssertionError("unresolved");
       check(c,"fought");
       return c;
    }
    static void run(int seed){
       random=new Random(18319+seed);
       var c=Campaign.create(seed+143742L);var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
       c.command("speed",4,0);c.gold=6500;
       c.command("hire",3,0);c.cargo[0]=40;
       if(!buy(c,BUY))return;
       for(int i=0;i<seed%3;i++)buy(c,BUILD);
       if(seed%5==1)buy(c,BOW);
       if(seed%2==1)buy(c,BELT);
       if(seed%4>=2)buy(c,UPGRADE);
       for(journey=0;journey<25;journey++){
          if(!Naval.port(c.here)||c.encounter>=0||c.gold<10||!c.paused)return;
          var n=c.naval;
          if(n.hp()<n.maxHull()/2||n.fleet.missing()>70)buy(c,REPAIR);
          if(n.tow()!=null&&!buy(c,CONVERT)&&!buy(c,DISMANTLE))buy(c,CAST_OFF);
          if(n.salvage.prize()!=null&&!buy(c,RESTORE)){if(random.nextBoolean())buy(c,UNSEAL);else buy(c,AUCTION);}
          if(n.hold()>0&&random.nextBoolean())buy(c,SELL);
          buy(c,AUTO+random.nextInt(3));
          int[] sites=Naval.ports();
          var ports=new ArrayList<Integer>();for(int k:sites)if(k!=c.here)ports.add(k);
          Collections.shuffle(ports,random);
          var ops=new ArrayList<Integer>();
          for(int other:ports){
             var ship=n.traffic.best(c);if(ship!=null)ops.add(charter(ship.vessel()));
             ops.add(sail(other,CONVOY));ops.add(sail(other,CARRY));
             ops.add(consignment(other,random.nextInt(6),1+random.nextInt(Math.max(1,n.capacity()-1))));
             ops.add(sail(other,TRADE+random.nextInt(6)));ops.add(patrol(other,3+random.nextInt(2)));
             ops.add(listen(other));ops.add(sail(other,PASSAGE));
          }
          Collections.shuffle(ops,random);
          for(int op:ops)if(buy(c,op))break;
          if(!n.sailing())return;
          voyages++;if(n.escort())invoices++;
          for(int i=0;i<600&&c.naval.sailing();i++){
             n=c.naval;
             check(c,"at sea");
             if(c.mission.active()){c=meet(c);if(journey%5==0)c=reload(c);continue;}
             if(c.paused)c.command("pause",0,0);
             if(random.nextInt(99)==0&&buy(c,REVERSE))turns++;
             if(random.nextInt(233)==0)c=reload(c);
             c.tick();worldTicks++;
          }
          check(c,"land");if(c.naval.sailing())throw new AssertionError("stuck t="+c.time+" "+c.message);
          if(journey%7==0)c=reload(c);
       }
    }
    public static void main(String[] argv){
      int count=Integer.parseInt(argv[0]);
      for(int i=0;i<count;i++)run(i);
      System.out.printf("FLEETS_OK seeds=%d voyages=%d orders=%d saves=%d worldTicks=%d duelTicks=%d battles=%d convoy=%d reversals=%d withdrawals=%d victories=%d toll=%d boarded=%d wrecks=%d 2escorts=%d%n",count,voyages,orders,saves,worldTicks,duration,battles,invoices,turns-withdrawals,withdrawals,success,challenged,captured,cutterLosses,mixed);
    }
}
