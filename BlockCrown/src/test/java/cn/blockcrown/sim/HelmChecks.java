package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** Sea trials use ordinary offers, the campaign clock and the server's own drive logic.
 * Standalone, no game classes. Gson is optional on the rule-check classpath. */
public final class HelmChecks {
    private HelmChecks(){}
    private static int checks,saves;
    private static void verify(boolean ok,String why){
        checks++;
        if(!ok)throw new AssertionError(why);
    }
    private static Campaign pier(){
        var c=Campaign.create(143748L);
        var q=Realm.PLACES[30];
        c.setFoot(q.bx(),q.bz(),true);
        return c;
    }
    private static Offer pay(Campaign c,int op){
        Offer q=c.naval.offer(c,op);
        verify(q.enabled(),op+" "+q.block());
        int silver=c.gold;
        c.command("naval",op,q.stamp());
        verify(c.gold==silver-q.cost()&&c.naval.valid(c),"payment or manifest "+op+" "+c.message);
        return q;
    }
    private static Campaign reload(Campaign c,boolean legacy){
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            var json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            if(legacy){
                String prior=json.replace("\"looseRig\":false,","");
                verify(prior.length()<json.length(),"fixture missing new equipment marker");
                json=prior;
            }
            var r=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            verify(r.naval.valid(r)&&r.mission.valid(r)&&r.roster.valid(r),"campaign snapshot rejected");
            verify(c.gold==r.gold&&c.time==r.time&&c.random==r.random&&c.count()==r.count()&&
                c.naval.hp()==r.naval.hp()&&c.naval.hold()==r.naval.hold()&&
                c.naval.hasWideRig()==r.naval.hasWideRig(),"equipment changed on load");
            saves++;
            return r;
        }catch(ClassNotFoundException skipped){return c;}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void refit(){
        var c=pier();
        verify(!c.naval.offer(c,REFIT).enabled(),"rig without hull");
        pay(c,BUY);
        c=reload(c,true);
        verify(!c.naval.hasWideRig()&&!c.naval.offer(c,REFIT).enabled(),"free legacy upgrade");
        var bill=pay(c,UPGRADE);
        verify(bill.cost()==118&&c.naval.hasWideRig()&&c.naval.maxHull()==132&&c.naval.crewLimit()==10,"wrong wide rig");
        c=reload(c,true);
        verify(c.naval.offer(c,REFIT).cost()==LABOUR&&!c.naval.offer(c,UPGRADE).enabled(),"billed twice");
        // Prepare carried provisions, no credit from the harbour for a fitting.
        c.cargo[0]=15;
        pay(c,batch(STOW,0,15));
        verify(!c.naval.offer(c,REFIT).enabled()&&c.naval.hold()==15,"goods overboard");
        pay(c,batch(OFFLOAD,0,1));
        var reverse=pay(c,REFIT);
        verify(c.naval.boat()==1&&c.naval.hp()==96&&c.naval.crewLimit()==7&&c.naval.hold()==14&&
            c.naval.capacity()==14&&c.naval.hasWideRig()&&c.gold==6,"fast rig or purse");
        verify(!c.naval.offer(c,REFIT).enabled(),"switched while insolvent");
        // A funded fleet preparing a later voyage. Retry an old button first.
        c.gold=500;
        c=reload(c,false);
        c.command("naval",REFIT,reverse.stamp());
        verify(c.gold==500&&c.naval.boat()==1,"retry reversed previous fitting");
        pay(c,NavalFleet.BOW);pay(c,NavalFleet.BELT);pay(c,NavalFleet.BUILD);
        int men=c.count();
        c.naval.fleet.damage(0,30);
        verify(!c.naval.offer(c,REFIT).enabled(),"repair by swapping gear");
        pay(c,REPAIR);
        verify(pay(c,REFIT).cost()==LABOUR&&c.naval.hp()==132&&c.naval.hold()==14&&
            c.naval.fleet.belt()&&c.naval.fleet.bow()&&c.naval.fleet.manned(c)==1&&c.count()==men,"inventory lost");
        pay(c,sail(35,PASSAGE));
        verify(!c.naval.offer(c,REFIT).enabled(),"switched at sea");
    }
    /** Same cash flow as SurveyHelm. Refit with provisions, withdraw with
     * real damage and no money. The crew spends a day repairing the boat. */
    private static void penniless(){
        var c=pier();pay(c,BUY);pay(c,UPGRADE);pay(c,REFIT);
        int food=c.cargo[0];var pier=c.sites.get(30);int stock=pier.stock[0],cash=pier.cash;
        pay(c,batch(STOW,0,2));
        var sale=c.naval.offer(c,SELL);
        verify(sale.enabled()&&sale.income()==6&&c.gold==6,"sale quote");
        c.command("naval",SELL,sale.stamp());
        verify(c.gold==12&&pier.stock[0]==stock+2&&pier.cash==cash-6&&c.cargo[0]==food-2,"unpaid labour");
        pay(c,REFIT);verify(c.gold==0,"expected no funds");
        pay(c,sail(35,CONVOY));
        for(int i=0;i<900&&!c.mission.active();i++)c.tick();
        verify(c.naval.engaged(c),"missing convoy");
        var d=new NavalDuel(c);
        boolean fired=false;
        for(int i=1;i<170&&d.own.hp()==132;i++){
            boolean press=i>45&&!fired&&d.canFire();
            fired|=press;
            d.step(i>=3&&i<16?1:i>=30&&i<43?-1:0,i<58?-1:0,press,4);
        }
        verify(fired&&d.own.hp()==116&&d.foe.hp()==54,"expected exchanged volleys");
        c.mission.settle(c,FieldMission.WITHDRAW,d.own.hp(),false,new int[4],0,d.merchant.hp(),new int[4]);
        c.command("pause",0,0);
        for(int i=0;i<900&&c.naval.sailing();i++)c.tick();
        c=reload(c,false);
        verify(c.here==30&&c.gold==0&&c.naval.hp()==116&&!c.naval.offer(c,REFIT).enabled()&&
            !c.naval.offer(c,REPAIR).enabled()&&c.naval.offer(c,CAREEN).enabled(),"stranded ship");
        int before=c.time;
        pay(c,CAREEN);
        verify(c.time==before+240&&c.gold==0&&c.cargo[0]<food-2&&c.naval.hp()==132&&
            c.naval.defeats()==1&&c.naval.deliveries()==0&&c.naval.offer(c,sail(35,CONVOY)).enabled(),"manual repairs or duplicate fee");
    }
    private static void steer(){
        for(int sign:new int[]{-1,1}){
            var quick=new NavalDuel(5,false,96,false,2,2);
            var broad=new NavalDuel(5,true,132,false,2,2);
            double origin=quick.own.heading();
            for(int t=0;t<12;t++){
                quick.step(sign,1,false,3);broad.step(sign,1,false,3);
                if(t==0)verify(quick.own.rudder()*sign>0&&quick.own.rudder()*sign<1&&
                    sign*quick.own.yawRate()>sign*broad.own.yawRate()&&sign*broad.own.yawRate()>0,"no first-tick response");
            }
            verify(abs(quick.own.rudder()-sign)<1.e-5&&abs(broad.own.rudder()-sign)<1.e-5&&
                sign*wrap(quick.own.heading()-origin)>sign*wrap(broad.own.heading()-origin),"turn radius");
            double a=quick.own.heading(),b=broad.own.heading(),u=quick.own.speed(),v=broad.own.speed();
            for(int t=0;t<54;t++){
                quick.step(0,-1,false,3);broad.step(0,-1,false,3);
                if(t==0)verify(sign*quick.own.yawRate()>0&&sign*broad.own.yawRate()>0&&
                    quick.own.speed()>=u-.0061&&broad.own.speed()>=v-.0045,"instant stop");
            }
            verify(sign*wrap(quick.own.heading()-a)>0&&sign*wrap(broad.own.heading()-b)>0,"no yaw after release");
            for(var trial:new NavalDuel[]{quick,broad}){
                var h=trial.own;
                verify(h.rudder()==0&&h.yawRate()==0&&h.speed()==0&&abs(h.leeway())<.0001,"helm drift at rest");
            }
        }
    }
    private static NavalDuel breeze(boolean wide,int wind){
        var d=new NavalDuel(19,wide,wide?132:96,false,wind,3);
        for(int i=0;i<65;i++)d.step(0,1,false,3);
        verify(d.own.speed()>0&&d.own.speed()<.255&&d.own.trim()==1,"packed speed / trim");
        return d;
    }
    private static void wind(){
        for(boolean wide:new boolean[]{false,true}){
            var tail=breeze(wide,2).own;var bow=breeze(wide,6).own;
            var left=breeze(wide,0).own;var right=breeze(wide,4).own;
            verify(tail.speed()>left.speed()&&left.speed()>bow.speed()&&tail.speed()>right.speed()&&
                right.speed()>bow.speed()&&left.leeway()<0&&right.leeway()>0,"wind response");
        }
        verify(breeze(false,6).own.speed()>breeze(true,6).own.speed(),"bow-on oar advantage");
    }
    private static Campaign intercept(int id,boolean wide){
        var c=pier();
        if(id==4){
            c.command("speed",4,0);c.command("wait",20,0);
            for(int i=0;i<1000&&c.time<260;i++)c.tick();
            verify(c.time==260&&c.naval.salvage.taken(id)!=null,"no reported loss");
        }
        pay(c,BUY);if(wide)pay(c,UPGRADE);pay(c,patrol(35,id));
        c.command("speed",4,0);
        for(int i=0;i<1000&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        verify(c.naval.engaged(c)&&c.naval.contact()==id,"missed ship "+id+" wide="+wide);
        return reload(c,false);
    }
    private static void duel(int id,boolean wide){
        var c=intercept(id,wide);
        long rng=c.random;
        var d=new NavalDuel(c);
        boolean heavy=id==4;
        verify(c.naval.heavyRaider(c)==heavy&&d.raiderHeavy()==heavy&&d.foe.hp()==(heavy?105:84)&&
            d.own.hp()==(wide?132:96),"mirrored rig");
        int enemy=0,seen=-1;
        for(int t=0;t<220&&d.phase()==Phase.SAIL;t++){
            d.step(0,-1,false,3);
            if(seen<0&&d.sighted()==OWN)seen=t;
            for(var event:d.events())if(event.kind()==Event.LOOSE&&event.ship()==RAIDER){
                verify(seen>=0&&t-seen>=(heavy?22:16),"ambush without aim");
                verify(event.shot().harm()==(heavy?21:16)&&d.foe.reload()==(heavy?94:78),"wrong bow");
                enemy++;
            }
        }
        verify(enemy>0&&d.own.hp()<d.own.max,"no fire on stationary ship");
        verify(c.random==rng&&c.naval.hp()==d.own.max,"helm changed strategic state");
        d=new NavalDuel(c);
        int origin=-1;
        for(int t=0;t<730&&!d.boarded()&&!d.ended();t++){
            boolean hook=d.close()&&t%3==0;
            if(hook&&origin<0)origin=t;
            d.step(0,1,hook,3);
        }
        verify(d.boarded()&&origin>=0&&d.own.hp()>0&&d.foe.hp()>0,"no boarding opportunity "+id+" wide="+wide);
        verify(d.own.vx()==0&&d.own.vz()==0&&d.foe.yawRate()==0&&d.own.rudder()==0,"motion after grappling");
        System.out.printf("HELM_INTERCEPT target=%d own=%d hook=%d left=%d volleys=%d%n",id,c.naval.boat(),origin,d.own.hp(),enemy);
    }
    public static void main(String[] args){
        refit();penniless();steer();wind();
        for(int id:new int[]{3,4})for(boolean wide:new boolean[]{false,true})duel(id,wide);
        System.out.printf("HELM_CHECKS saves=%d assertions=%d%n",saves,checks);
    }
}
