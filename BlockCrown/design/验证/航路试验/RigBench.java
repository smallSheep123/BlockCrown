package cn.blockcrown.sim;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;
import java.util.*;
/* One common port save per seed after earning 540 silver or more.
 * Fork the same convoy and change only hull, equipment and helm.
 * The run stops at a boarding, a sinking, or the normal combat limit.
 * Fee and repair are estimates at that instant, never awarded funds. */
public class RigBench extends MerchantCareers {
 enum Pilot{HOLD,CROSS}
 enum Rig {BASE(false,false,false), BOW(true,false,false), SHIELD(false,true,false), CUTTER(false,false,true), BOWCUT(true,false,true), ALL(true,true,true);
 final boolean bow,belt,escort;Rig(boolean a,boolean b,boolean d){bow=a;belt=b;escort=d;}}
 RigBench(long k){super(k,Plan.WORK);}
 private boolean set(int action){var q=c.naval.offer(c,action);if(!q.enabled())return false;ship(q);return true;}
 String open(){
   int lim=0;
   while(c.gold<540&&c.day()<40)tick();
   while(c.here!=30&&lim++<30000){
      if(c.encounter>=0){enter("flee",0,0);if(c.encounter>=0)enter("auto",0,0);}
      else if(!c.paused)c.tick();else enter("visit",30,0);
   }
   if(c.here!=30||!set(BUY)||c.gold<360||c.count()<3)return null;
   return gson.toJson(c);
 }
 int order(){
   Naval.Offer high=null;
   for(int p:ports()){
     var q=c.naval.offer(c,sail(p,CONVOY));
     if(q.enabled()&&(high==null||high.income()<q.income()))high=q;
   }
   return high==null?-1:high.code();
 }
 void measure(int order,Rig rig,boolean broad,String snapshot){
   c=gson.fromJson(snapshot,Campaign.class);int before=c.gold;
   if(broad&&!set(UPGRADE)||rig.bow&&!set(NavalFleet.BOW)||rig.belt&&!set(NavalFleet.BELT)||rig.escort&&!set(NavalFleet.BUILD))throw new Error("equipment");
   int spent=before-c.gold;
   if(!set(order))throw new Error("stale");
   int time=c.time,lim=0;
   while(!c.mission.active()&&c.naval.sailing()&&lim++<3600){if(c.paused)enter("pause",0,0);c.tick();}
   if(c.mission.type!=FieldMission.NAVAL)throw new Error("no mission "+c.time+" "+seed);
   for(var mode:Pilot.values()){
     int crew=c.naval.fleet.manned(c),foes=c.mission.forecast(c);
     var d=new NavalDuel(c);int splash=0,damage=0;
     while(!d.ended()&&d.phase()!=Phase.BOARD&&d.now()<1300){
       int turn=0,sail=0;
       if(mode==Pilot.CROSS){
          double angle=NavalDuel.wrap(toRadians(d.bearing()+54));
          turn=abs(angle)>.09?(int)signum(angle):0;
          sail=d.own.trim()<.74&&d.distance()>31?1:d.distance()<28?-1:0;
       }
       int hp=d.foe.hp();
       d.step(turn,sail,d.canFire(),foes);
       if(d.foe.hp()!=hp)damage++;
       for(var e:d.events())if(e.kind()==Event.LOOSE&&e.ship()==OWN)splash++;
     }
     int rem=crew>0?d.hull(CUTTER).hp():0;
     int lost=c.naval.hp()-max(0,d.own.hp())+crew*68-max(0,rem);
     int fee=d.merchant.hp()>0?d.merchant.hp()*2>=68?c.naval.promised():d.merchant.hp()*4>=68?c.naval.promised()*3/4:c.naval.promised()/2:0;
     Object[] fields={(broad?"W_":"L_")+rig+"_"+mode,seed,c.day(),c.naval.wind(c),c.naval.strength(c),order,spent,c.gold,crew,foes,c.naval.calls.nerve(c),c.naval.calls.price(c),c.time-time,d.raiderHeavy()?1:0,d.phase()==Phase.WON?1:0,d.phase()==Phase.BOARD?1:0,d.phase()==Phase.LOST?1:0,d.now(),splash,damage,d.own.hp(),d.foe.hp(),d.merchant.hp(),rem,lost,(lost+2)/3,d.phase()==Phase.WON?fee:0};
     System.out.println(String.join("\t",Arrays.stream(fields).map(String::valueOf).toList()));
   }
 }
 public static void main(String[] args){
    System.out.println("plan seed day wind force order expense cash crew foes nerve toll approach enemyHeavy won board lost frame bolts hits hp enemy merchant cutter damage repair fee".replace(" ","\t"));
    int target=Integer.parseInt(args[0]),done=0;
    for(int i=0;i<target*4&&done<target;i++){
       var test=new RigBench(i<SEEDS.length?SEEDS[i]:15317171L+i*30011);
       String state=test.open();if(state==null)continue;int order=test.order();if(order<0)continue;
       for(boolean hull:new boolean[]{false,true})for(var rig:Rig.values())test.measure(order,rig,hull,state);
       done++;
    }
    if(done!=target)throw new Error("not enough available ports");
 }
}
