package cn.blockcrown.sim;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.Professions.TRADE;
import static cn.blockcrown.sim.Enterprise.*;
import static cn.blockcrown.sim.FieldMission.*;
import com.google.gson.*;
import java.util.*;
/* Replays legal moves on the campaign clock. The experiment reads offers,
 * selects a price, and hands the original stamp to Campaign.command.
 * All sea fights use the actual gunnery loop. A boarding is recorded as an
 * in-field withdrawal, never as a made-up melee victory. */
public class MerchantCareers {
 public static final long[] SEEDS={143748L,143749L,1L,35L,42L,2026L,81745L,832457L};
 static boolean trace=false;
 static Gson gson=new Gson();
 enum Plan {WORK,BAKER,ARMOUR,CART,CART2,BAKECART,FOOT,SEA_PAY,SEA_BOW,SEA_ESCORT,SEA_UPGRADE,SEA_FLEET,SEA_LOOSE,SEA_WING,SEA_MIX}
 long seed; Campaign c;Plan plan;
 int jobs,carWage,carIncome,shortage,flees,charge,pirates,tolls,bribes,scared,withdraw,approach,fight,duels,boarded,backOrders;
 int at7=-1,at14=-1,at28=-1,at56=-1,checks,shopDraw,shopSpent,shopTop,footTrips,footGain,footGood,footTarget=-1,footN,footCost;
 int hullSpent,repairs,marketSpent,seaQuotes,sailDays,shipBuyDay,supplement,roadWares,sailTickets,feeIncome,shipSells,dry;
 MerchantCareers(long k, Plan p){seed=k;plan=p;c=Campaign.create(k);c.command("speed",4,0);}
 void log(String line){if(trace)System.err.println(plan+" "+c.time+" @"+c.here+" $"+c.gold+" "+line+" :: "+c.message);}
 void enter(String op,int a,int b){c.command(op,a,b);log(op+" "+a+" "+b);}
 void ship(Naval.Offer q){if(q==null||!q.enabled())throw new Error("bad ship "+q);enter("naval",q.code(),q.stamp());}
 void cart(Enterprise.Offer q){if(!q.enabled())throw new Error("bad cart "+q);enter("enterprise",q.code(),q.stamp());}
 void clock(){enter("wait",Math.min(12,(240-c.time%240+9)/10),0);}
 void skill(){if(c.professions.ready(TRADE))enter("profession",TRADE,c.professions.ticket(TRADE,plan==Plan.FOOT?1:2));}
 void shop(){
   var e=c.enterprise;int at=e.find(c.here);
   if(at<0){var q=e.offer(c,OPEN+(plan==Plan.ARMOUR?ARMOURER:BAKER));if(!q.enabled())return;shopSpent+=q.cost();cart(q);at=e.find(c.here);}
   if(at<0)return;
   var w=e.shop(at);
   if(w.hold()){var q=e.offer(c,KEEP+at);if(q.enabled())cart(q);}
   var q=e.offer(c,DRAW+at);
   if(q.enabled()){int before=c.gold;cart(q);shopDraw+=c.gold-before;}
   int cap=w.kind()==ARMOURER?48:30;
   q=e.offer(c,DEPOSIT+at);
   if(w.funds()<=cap/3&&q.enabled()&&q.cost()<c.gold-15){int before=c.gold;cart(q);shopTop+=before-c.gold;}
 }
 void roads(){
   var e=c.enterprise;
   if(e.arrived()!=null){
      var q=e.offer(c,COLLECT);
      if(q.enabled()){int money=c.gold;cart(q);carIncome+=c.gold-money;}
      q=e.offer(c,RESALE);
      if(q.enabled()){int money=c.gold;cart(q);carIncome+=c.gold-money;}
   }
   if(e.freight()!=null)return;
   var q=e.routes(c).stream().filter(Enterprise.Offer::enabled).filter(s->s.profit()>0&&s.cost()<=c.gold-12).findFirst().orElse(null);
   if(q==null)return;
   cart(q);carWage+=q.cost();roadWares+=q.amount();
   if(plan==Plan.CART2||plan==Plan.BAKECART){
      int max=0;Enterprise.Offer best=null;
      for(int i=0;i<Campaign.GOODS.length;i++){var r=e.offer(c,RETURN+i);if(!r.enabled())continue;int gain=e.estimateBack(c,r);if(gain>max){max=gain;best=r;}}
      if(best!=null){cart(best);backOrders++;}
   }
 }
 void walk(){
   if(footTarget>=0){
     if(c.here!=footTarget){enter("visit",footTarget,0);return;}
     int sold=Math.min(footN,c.cargo[footGood]-(footGood==0?2:0));if(sold>0){int money=c.gold;enter("sell",footGood,sold);footGain+=c.gold-money;}
     footTrips++;footTarget=-1;
   }
   var q=TradeGuide.best(c,c.here);
   if(q==null){clock();return;}
   int have=c.cargo[q.good()],money=c.gold;
   enter("buy",q.good(),q.quantity());
   if(c.cargo[q.good()]<=have){clock();return;}
   footCost+=money-c.gold;footGood=q.good();footN=c.cargo[q.good()]-have;footTarget=q.end();enter("visit",footTarget,0);
 }
 void sea(){
   var n=c.naval;
   if(n.boat()==0){
     if(c.here!=30){enter("visit",30,0);return;}
     var q=n.offer(c,BUY);if(!q.enabled()){clock();return;}hullSpent+=q.cost();shipBuyDay=c.day();ship(q);
   }
   if(n.hold()>0){
     var q=n.offer(c,SELL);
     if(q.enabled()){int before=c.gold;ship(q);shipSells+=c.gold-before;}
     if(n.hold()>0){dry++;clock();return;}
   }
   if(n.hp()<n.maxHull()||n.fleet.missing()>0){
     var q=n.offer(c,Naval.REPAIR);
     if(q.enabled()){repairs+=q.cost();ship(q);}
     else if(n.hp()*2<n.maxHull()&&n.offer(c,CAREEN).enabled()){ship(n.offer(c,CAREEN));return;}
   }
   if(!c.paused)return;
   if(plan!=Plan.SEA_PAY&&plan!=Plan.SEA_LOOSE&&!n.fleet.bow()){
     var q=n.offer(c,NavalFleet.BOW);if(q.enabled()&&q.cost()<=c.gold-15){hullSpent+=q.cost();ship(q);}
   }
   if((plan==Plan.SEA_UPGRADE&&n.boat()==1)||((plan==Plan.SEA_FLEET||plan==Plan.SEA_WING)&&n.fleet.count()==0)){
      var q=n.offer(c,plan==Plan.SEA_UPGRADE?UPGRADE:NavalFleet.BUILD);
      if(q.enabled()&&q.cost()<=c.gold-32){hullSpent+=q.cost();ship(q);}
   }
   var q=n.prospect(c);
   if(plan==Plan.SEA_ESCORT||plan==Plan.SEA_FLEET){
      Naval.Offer high=null;
      for(int p:ports()){var order=n.offer(c,sail(p,CONVOY));if(order.enabled()&&(high==null||high.income()<order.income()))high=order;}
      if(high!=null){q=high;sailTickets++;feeIncome+=q.income();}
   }
   if(q!=null){seaQuotes+=q.income()-q.cost();marketSpent+=q.cost();ship(q);approach++;return;}
   dry++;clock();
 }
 void observed(NavalDuel duel){} // read-only observer, before settlement removes both ships
 void mission(){
    if(c.mission.type!=NAVAL)throw new Error("not sea "+c.mission.type);
    pirates++;
    var calls=c.naval.calls;
    boolean ready=plan!=Plan.SEA_MIX||c.naval.victories()>=2;
    if(ready&&calls.available(c)&&calls.nerve(c)>=calls.need(c)){enter("hail",c.mission.serial,2);scared++;return;}
    if(plan==Plan.SEA_PAY||plan==Plan.SEA_MIX&&ready){
       if(calls.available(c)&&calls.price(c)<=c.gold){tolls+=calls.price(c);bribes++;enter("hail",c.mission.serial,1);}
       else{enter("withdraw",c.mission.serial,NAVAL);withdraw++;}
       return;
    }
    var d=new NavalDuel(c);duels++;
    while(!d.ended()&&d.phase()!=NavalDuel.Phase.BOARD&&d.now()<1300)
       d.step(0,0,d.canFire(),c.mission.forecast(c));
    int end=d.phase()==NavalDuel.Phase.WON?SUCCESS:d.phase()==NavalDuel.Phase.LOST?FAILURE:WITHDRAW;
    if(d.phase()==NavalDuel.Phase.BOARD)boarded++;
    observed(d);
    d.account(c,c.mission.serial);
    c.mission.settle(c,end,d.own.hp(),d.boarded(),new int[4],0,d.merchant.hp(),new int[4]);
    if(c.mission.active())throw new Error("not settled "+end);
    log("duel "+end);
 }
 void tick(){
   if(c.mission.active()){mission();return;}
   if(c.encounter>=0){flees++;charge+=c.escapeCost();enter("flee",0,0);if(c.encounter>=0){enter("auto",0,0);fight++;}return;}
   if(!c.paused){c.tick();return;}
   if(c.naval.sailing()||!c.path.isEmpty()||c.waitUntil>=0){enter("pause",0,0);return;}
   if(c.here<0){enter("visit",plan.name().startsWith("SEA")?30:footTarget>=0?footTarget:0,0);return;}
   skill();
   if(plan==Plan.BAKER||plan==Plan.ARMOUR||plan==Plan.BAKECART)shop();
   if(plan==Plan.CART||plan==Plan.CART2||plan==Plan.BAKECART)roads();
   if(c.day()!=c.lastWork&&c.time%240<=170){enter("work",0,0);if(!c.paused)return;}
   if(c.cargo[0]<4){int m=c.gold;enter("buy",0,6);supplement+=m-c.gold;}
   if(plan.name().startsWith("SEA"))sea();else if(plan==Plan.FOOT)walk();else clock();
 }
 void check(){
   c=gson.fromJson(gson.toJson(c),Campaign.class);checks++;
   if(!c.naval.valid(c)||!c.roster.valid(c)||!c.enterprise.valid(c)||!c.professions.valid(c)||!c.mission.valid(c))
      throw new Error("save "+seed+" "+plan+" "+c.time+" "+c.naval.valid(c)+" "+c.roster.valid(c)+" "+c.enterprise.valid(c)+" "+c.mission.valid(c));
 }
 String reportName(){return plan.name();}
 void run(int length){
   int unchanged=0;
   while(c.time<60+240*length){
      int t=c.time,l=c.lastWork;
      tick();
      if(c.cargo[0]==0&&t!=c.time)shortage++;
      if(c.naval.sailing()&&t!=c.time)sailDays++;
      if(c.lastWork>l)jobs++;
      if(t==c.time&&++unchanged>60)throw new Error("stall "+seed+" "+plan+" "+c.time+" "+c.message);
      if(t!=c.time){unchanged=0;
       if(c.time>=60+7*240*(checks+1)){check();switch(checks){case 1->at7=c.gold;case 2->at14=c.gold;case 4->at28=c.gold;case 8->at56=c.gold;}}
      }
   }
   var e=c.enterprise;var s=e.shop(0);var n=c.naval;var p=c.professions;
   Object[] fields={reportName(),seed,length,at7,at14,at28,at56,c.gold,c.count(),c.cargo[0],jobs,shortage/240d,flees,charge,fight,c.sales,p.points(0),p.points(3),p.selected(0),p.points(1),p.points(2),c.talents.points(0),c.talents.points(1),c.talents.points(3),c.renown,c.honour.value(c,Honour.VALOUR),
    e.runs(),e.returns(),backOrders,carWage,carIncome,e.margins(),e.arrived()!=null?1:0,e.freight()!=null?1:0,footTrips,footCost,footGain,
    e.count(),shopSpent,shopTop,shopDraw,s==null?0:s.runs(),s==null?0:s.stock(),s==null?0:s.funds(),s==null?0:s.margin(),
    shipBuyDay,hullSpent,n.boat(),n.fleet.count(),n.fleet.bow()?1:0,n.hp(),n.hold(),n.sailing()?1:0,n.trips(),n.victories(),n.defeats(),n.deliveries(),sailDays/240d,
    pirates,tolls,bribes,scared,withdraw,duels,boarded,approach,seaQuotes,marketSpent,sailTickets,feeIncome,shipSells,repairs,dry,supplement,checks};
   System.out.println(String.join("\t",Arrays.stream(fields).map(String::valueOf).toList()));
 }
 public static void main(String[] args){
    int days=Integer.parseInt(args[0]),runs=Integer.parseInt(args[1]);String plans=args.length>2?args[2]:".*";
    trace=args.length>3;
    header();
    for(Plan p:Plan.values())if(p.name().matches(plans)) for(int i=0;i<runs;i++)new MerchantCareers(SEEDS[i],p).run(days);
 }
 static void header(){System.out.println("plan seed days at7 at14 at28 at56 cash men food work nofood escape payment auto turnover trade parley spec heal craft melee arrows march renown valour carts returns backorders cartCost cartReceipts margin waitCart activeCart foot buy sell shops shopCost topup draw production product capital profit dayPurchase fleetCost hull escorts bow health cargo sailing trips wins losses fulfilled daysAfloat pirate toll tollCount yield withdraw duels board sailOrders quoted merchandise escortOrders due resale mend idle extraFood checks".replace(" ","\t"));
 }
}
