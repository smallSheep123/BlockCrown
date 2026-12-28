package cn.blockcrown.sim;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static cn.blockcrown.sim.FieldMission.*;
import static java.lang.Math.*;
/* Compare protected carriage with paying tolls and fighting. Protected
 * runs pre-purchase a real batch; choose the best spread after the fare.
 * Armed runs deliberately skip the noncombat option to isolate ship handling. */
public class PassageBench extends MerchantCareers{
 enum PlanB {LIGHT_SAFE,WIDE_SAFE,WIDE_PAY,WIDE_LOOSE,ACTIVE,HOLD,FORCE,LIGHT_WING,ACTIVE_WING,WIDE_ARMED}
 PlanB style;
 String reportName(){return style.name();}
 boolean protect(){return style==PlanB.LIGHT_SAFE||style==PlanB.WIDE_SAFE;}
 boolean safeHand(){return protect()||style==PlanB.WIDE_PAY;}
 boolean useWing(){return style==PlanB.LIGHT_WING||style==PlanB.ACTIVE_WING;}
 boolean base(){return safeHand()||style==PlanB.ACTIVE||style==PlanB.WIDE_LOOSE||style==PlanB.LIGHT_WING||style==PlanB.ACTIVE_WING;}
 PassageBench(long k,PlanB a){super(k,Plan.SEA_BOW);style=a;}
 boolean equipment(int action,int reserve){
    var q=c.naval.offer(c,action);
    if(!q.enabled()||c.gold-q.cost()<reserve)return false;ship(q);hullSpent+=q.cost();return true;
 }
 void sea(){
   var n=c.naval;
   if(n.boat()==0){if(c.here!=30){enter("visit",30,0);return;}
     if(!equipment(BUY,0)){clock();return;}shipBuyDay=c.day();}
   if(n.hold()>0){var q=n.offer(c,SELL);if(q.enabled()){int old=c.gold;ship(q);shipSells+=c.gold-old;}if(n.hold()>0){dry++;clock();return;}}
   if(n.hp()<n.maxHull()||n.fleet.missing()>0){
     var q=n.offer(c,Naval.REPAIR);
     if(q.enabled()){repairs+=q.cost();ship(q);}
     else if(n.hp()*2<n.maxHull()&&n.offer(c,CAREEN).enabled()){ship(n.offer(c,CAREEN));return;}
   }
   if(!c.paused)return;
   if(!base()&&!n.fleet.bow())equipment(NavalFleet.BOW,15);
   if(useWing()&&n.fleet.count()==0)equipment(NavalFleet.BUILD,32);
   if(style.name().startsWith("WIDE")&&n.boat()==1)equipment(UPGRADE,32);
   if(!protect()){
     var q=n.prospect(c);
     if(q!=null){seaQuotes+=q.income()-q.cost();marketSpent+=q.cost();ship(q);approach++;return;}
   }else{
     int high=0;Naval.Offer q=null;
     for(int dest:ports())if(dest!=c.here){
       var fare=n.offer(c,sail(dest,PASSAGE));
       if(!fare.enabled())continue;
       for(int g=0;g<Campaign.GOODS.length;g++){
          var full=n.offer(c,sail(dest,Naval.TRADE+g));
          if(!full.enabled())continue;
          for(int t=1;t<=full.accepted();t++){
             var trial=n.offer(c,consignment(dest,g,t));
             int out=trial.cost()+fare.cost()+2*t;
             int gain=trial.income()-out;
             if(trial.enabled()&&gain>high&&c.gold>=out){high=gain;q=trial;}
          }
       }
     }
     if(q!=null){
       var order=n.offer(c,batch(PURCHASE,q.good(),q.quantity()));
       if(order.enabled()){
         marketSpent+=order.cost();ship(order);
         var fare=n.offer(c,sail(q.destination(),PASSAGE));
         if(!fare.enabled())throw new Error("no fare "+fare.block());
         tolls+=fare.cost();seaQuotes+=high;ship(fare);approach++;return;
       }
     }
   }
   dry++;clock();
 }
 void mission(){
   if(c.mission.type!=NAVAL)throw new Error("not sea");
   var calls=c.naval.calls;
   pirates++;
   if(protect())throw new Error("protected incursion");
   if(style==PlanB.WIDE_PAY){
     if(calls.available(c)&&calls.price(c)<=c.gold){tolls+=calls.price(c);bribes++;enter("hail",c.mission.serial,1);}
     else{enter("withdraw",c.mission.serial,NAVAL);withdraw++;}return;
   }
   var d=new NavalDuel(c);duels++;
   while(!d.ended()&&d.phase()!=Phase.BOARD&&d.now()<1300){
     int turn=0,sail=0;
     if(style==PlanB.ACTIVE||style==PlanB.ACTIVE_WING||style==PlanB.FORCE){
          double angle=NavalDuel.wrap(toRadians(d.bearing()+54));
          turn=abs(angle)>.09?(int)signum(angle):0;
          sail=d.own.trim()<.74&&d.distance()>31?1:d.distance()<28?-1:0;
     }
     d.step(turn,sail,d.canFire(),c.mission.forecast(c));
   }
   int end=d.phase()==Phase.WON?SUCCESS:d.phase()==Phase.LOST?FAILURE:WITHDRAW;
   if(d.phase()==Phase.BOARD)boarded++;
   d.account(c,c.mission.serial);
   c.mission.settle(c,end,d.own.hp(),d.boarded(),new int[4],0,d.merchant.hp(),new int[4]);
   if(c.mission.active())throw new Error("settlement failed "+end);
 }
 public static void main(String[] args){
    int days=Integer.parseInt(args[0]),runs=Integer.parseInt(args[1]);String plans=args.length>2?args[2]:".*";header();
    for(var p:PlanB.values())if(p.name().matches(plans))for(int i=0;i<runs;i++)new PassageBench(SEEDS[i],p).run(days);
 }
}
