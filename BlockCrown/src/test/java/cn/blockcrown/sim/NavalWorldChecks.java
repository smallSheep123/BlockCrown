package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.Campaign.round;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Paired sea/land simulations. This class needs neither a Minecraft world
 * nor Gson to run. With Gson it also verifies in-flight legacy migration. */
public final class NavalWorldChecks {
    private NavalWorldChecks(){}
    private static int checks,saves;
    private static Object gson;
    private static Method write,read;
    private static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(reason);
    }
    private static void codec() throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();
            write=type.getMethod("toJson",Object.class);
            read=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException e){System.out.println("NAVAL_WORLD_SAVE skipped: no Gson");}
    }
    private static Campaign save(Campaign c){
        if(gson==null)return c;
        try{
            var copy=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
            check(copy.naval.valid(copy)&&copy.mission.valid(copy)&&copy.roster.valid(copy),"invalid save "+c.time);
            check(write.invoke(gson,copy.naval).equals(write.invoke(gson,c.naval)),"voyage changed on load");
            check(c.time==copy.time&&c.x==copy.x&&c.y==copy.y&&c.random==copy.random,"load moved clock or RNG");
            saves++;return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign anchored(long seed,int port){
        var c=Campaign.create(seed);var p=Realm.PLACES[port];c.setFoot(p.bx(),p.bz(),true);
        check(c.here==port&&c.paused&&c.naval.valid(c),"anchor "+port);
        return c;
    }
    private static Offer order(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"refused "+code+" "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid order "+code);
        return q;
    }
    private static void dock(Campaign c){
        if(c.paused)c.command("pause",0,0);
        for(int i=0;i<4000&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
        check(!c.mission.active()&&!c.naval.sailing()&&c.naval.valid(c)&&c.here>=0&&c.paused,"did not dock");
    }
    private static int ledger(Campaign c){
        int money=c.naval.traffic.inTransit()+c.gold;
        for(int port:ports())money+=c.sites.get(port).cash;
        for(var n:c.war.nations)money+=n.treasury;
        return money;
    }
    private static void legacy() throws ReflectiveOperationException{
        if(gson==null)return;
        var c=anchored(143748,30);
        c.naval=(Naval)read.invoke(gson,"{}",Naval.class);
        check(c.naval.valid(c)&&c.naval.traffic.sales()==0&&c.naval.boat()==0,"legacy without naval fields");
        int total=ledger(c),cargoes=0;
        String[] manifests={"null","null","null"};
        for(int i=0;i<3;i++){
            var boat=c.naval.traffic.at(c,i);
            if(boat==null)continue;
            int from=boat.from(),to=boat.to(),item=Realm.PLACES[from].produce();
            var a=c.sites.get(from);var b=c.sites.get(to);
            int price=b.sell(item);a.stock[item]--;b.cash-=price;
            manifests[i]="{\"from\":"+from+",\"to\":"+to+",\"item\":"+item+",\"count\":1,\"cash\":"+price+"}";
            cargoes++;
        }
        String before="{\"manifests\":["+String.join(",",manifests)+"],\"last\":"+c.time+
            ",\"refit\":[0,0],\"loot\":[0,0],\"sales\":7,\"raids\":1,\"cleared\":2,\"notice\":\"\"}";
        c.naval.traffic=(NavalTraffic)read.invoke(gson,before,NavalTraffic.class);
        check(cargoes>0&&c.naval.valid(c)&&ledger(c)==total&&c.naval.traffic.inTransit()>0,"legacy escrow");
        c=save(c);
        var old=c.naval.traffic.at(c,3);
        c.naval.watch(c);check(old.equals(c.naval.traffic.at(c,3))&&ledger(c)==total,"legacy duplicated step");
        for(int i=0;i<650;i++){
            c.time++;c.naval.watch(c);
            check(ledger(c)==total&&c.naval.valid(c),"legacy account or route "+c.time);
            if(i==1||i==39)c=save(c);
        }
        check(c.naval.traffic.sales()+c.naval.traffic.raids()>=8+cargoes&&c.naval.traffic.cleared()==2,"legacy cargo lost");
        System.out.println("NAVAL_LEGACY oldEscrows="+cargoes+" conserved="+total);
    }
    private static void closure(){
        var c=anchored(143748,30);order(c,BUY);
        int treasury=c.war.nations[5].treasury,food=c.war.nations[4].food,wear=c.war.nations[4].wear;
        c.fronts.blockade=6;
        for(int op:new int[]{sail(35,CONVOY),sail(35,TRADE),sail(35,PASSAGE),patrol(35,3)}){
            var offer=c.naval.offer(c,op);check(!offer.enabled(),"embarked under W3");
            c.command("naval",op,offer.stamp());check(!c.naval.sailing()&&c.gold==136,"W3 packet bypass");
        }
        check(!NavalOrders.open(c,30,35)&&NavalOrders.open(c,31,35),"closure spread to another port");
        check(barrier(c,30).contains("6 周")&&barrier(c,31).isEmpty()&&!barrier(c,0).isEmpty(),"misleading port access");
        var burned=anchored(143748,35);burned.war.burn(burned,35,3);
        check(!barrier(burned,35).isEmpty()&&barrier(burned,35).equals(TradeGuide.block(burned,35)),"burned dock looks open");
        check(c.naval.offer(c,UPGRADE).enabled(),"W3 blocked local repair yard");
        for(int t=0;t<20;t++){c.time++;c.naval.watch(c);}
        check(c.fronts.blockade==6&&c.war.nations[5].treasury==treasury&&c.war.nations[4].food==food&&
            c.war.nations[4].wear==wear,"extra blockade penalties");
        c.fronts.week(c);c.fronts.week(c);
        check(c.fronts.blockade==5&&c.war.nations[5].treasury==treasury-3*S/10&&c.war.nations[4].food==food-5&&
            c.war.nations[4].wear==wear+2,"weekly blockade debit");
        c=save(c);
        c.sites.get(30).faction=4;
        check(!blockaded(c,30)&&!NavalOrders.open(c,30,35),"old royal seal followed captured land");
        check(c.war.pause(c,4,5,12)&&!NavalOrders.open(c,30,35),"wartime suspension bypass");
        c.sites.get(30).faction=5;
        var v=Realm.PLACES[35];c.setFoot(v.bx(),v.bz(),true);
        check(!c.naval.offer(c,FETCH).enabled(),"recalled from locked quay");
        c.fronts.blockade=0;
        check(c.naval.offer(c,FETCH).enabled(),"reopened quay unavailable");
        c=anchored(143748,35);order(c,BUY);
        int cash=c.sites.get(30).cash,stock=c.sites.get(35).stock[0];
        var q=order(c,sail(30,CONVOY));
        check(c.naval.sailing()&&q.cargoValue()>0&&c.sites.get(30).cash==cash-q.escrow(),"reservation");
        c.fronts.blockade=6;
        c=save(c);dock(c);
        check(c.here==35&&c.naval.deliveries()==0&&c.gold==136&&c.sites.get(30).cash==cash&&
            c.sites.get(35).stock[0]==stock&&!c.naval.offer(c,sail(30,PASSAGE)).enabled(),"diverted convoy refund");
        System.out.println("NAVAL_CLOSURE W3=once recall=locked refund="+q.escrow()+" recovered="+q.quantity());
    }
    private static void noPlayer(){
        int sales=0,raids=0,escorts=0,repelled=0,landed=0,changed=0;
        for(long seed:new long[]{143748,143749,1,35,42,2026}){
            var c=anchored(seed,30);var n=c.war.nations[5];
            n.food=54;n.treasury=1500;n.policy=HOLD;
            int total=ledger(c),gold=c.gold,original=c.war.nations[8].treasury;
            int[] cargo=c.cargo.clone(),party=c.troops.clone();
            long random=c.random;
            int lastEscorts=0,lastSupply=0,screenDay=0,weekOfSale=0;
            for(int t=0;t<PER_DAY*15;t++){
                c.time++;c.naval.watch(c);var sea=c.naval.traffic;
                check(ledger(c)==total,"unbalanced sea accounts "+seed+" "+t);
                check(c.naval.boat()==0&&c.gold==gold&&Arrays.equals(c.cargo,cargo)&&Arrays.equals(party,c.troops)&&
                    c.war.nations[8].treasury==original&&c.random==random,"captain's property, levy or RNG changed");
                if(sea.screened()!=lastEscorts){
                    check(sea.screened()==lastEscorts+1&&c.day()!=screenDay,"more than one escort order per day");
                    lastEscorts++;screenDay=c.day();
                }
                if(sea.landed()!=lastSupply){
                    check(sea.landed()-lastSupply<=2&&week(c)!=weekOfSale,"navy bypassed weekly food budget");
                    lastSupply=sea.landed();weekOfSale=week(c);
                }
                for(int i=0;i<NavalTraffic.TRADERS;i++)if(sea.guarded(i)){
                    var boat=sea.at(c,i);var guard=sea.guard(c,i);
                    check(guard!=null&&boat!=null&&boat.loaded()&&guard.to()==boat.to()&&
                        NavalTraffic.distance(guard,boat.x(),boat.y())<=3,"escort detached from merchant");
                }
                if(t==400||t==1550)c=save(c);
            }
            var fleet=c.naval.traffic;
            check(c.war.nations[5].food==54+fleet.landed()&&c.war.nations[5].food<=60&&c.war.nations[5].policy==HOLD,"ration or directive bypass");
            sales+=fleet.sales();raids+=fleet.raids();escorts+=fleet.screened();repelled+=fleet.repelled();
            landed+=fleet.landed();changed+=fleet.redirected();
        }
        check(sales>0&&raids>0&&escorts>0&&repelled>0&&landed>0&&changed>0,"unexercised non-player decision");
        var c=anchored(143748,30);var a=c.sites.get(30);var n=c.war.nations[5];n.food=48;
        a.lord=Dominion.HOLDER;
        check(NavalOrders.ministry(c,30)==-1&&NavalOrders.reserve(c,30,4)==0&&
            !NavalOrders.screen(c,c.naval.traffic,30,35,0,80),"private quay spent budget");
        a.lord=-1;a.faction=Dominion.CROWN;
        check(NavalOrders.ministry(c,30)==-1&&!NavalOrders.screen(c,c.naval.traffic,30,35,0,80),"spent player crown");
        a.faction=5;n.treasury=S;
        check(NavalOrders.reserve(c,30,4)==0&&!NavalOrders.screen(c,c.naval.traffic,30,35,0,80),"emergency pay spent");
        n.treasury=1500;a.stock[0]=20;check(NavalOrders.reserve(c,30,4)==0,"home grain floor");
        a.stock[0]=30;n.policy=PEACE;check(NavalOrders.reserve(c,30,4)==0,"displaced peace order");
        System.out.printf("NAVAL_AUTONOMY days=%d sales=%d raids=%d escorts=%d repelled=%d food=%d reroutes=%d%n",
            6*15,sales,raids,escorts,repelled,landed,changed);
    }
    /** Use actual campaign clock and the same command packets as the client.
     * Mission success is supplied at the field boundary, as in NavalChecks. */
    private static Campaign pursue(int offset,int id,boolean expectWait,boolean hit){
        var c=anchored(143748,30);order(c,BUY);
        check(!c.naval.offer(c,patrol(35,0)).enabled()&&!c.naval.offer(c,patrol(35,8)).enabled()&&
            !c.naval.offer(c,sail(35,PATROL)).enabled(),"civilian or fabricated target");
        var old=c.naval.offer(c,patrol(35,3));
        if(offset>0){
            c.spendHours(offset);c.command("naval",old.code(),old.stamp());
            check(!c.naval.sailing()&&c.gold==136,"expired sighting reused");
        }
        var q=order(c,patrol(35,id));
        check(!q.risk()&&q.quantity()==0&&c.naval.hold()==0&&c.gold==136&&c.naval.pursuing()&&
            c.naval.quarry()==id&&c.naval.sighted(c)&&c.naval.station()>=0,"patrol charter");
        c=save(c);c.command("speed",4,0);
        boolean waited=false;
        for(int frame=0;frame<2000&&c.naval.sailing()&&!c.mission.active();frame++){
            c.tick();check(c.naval.valid(c)&&c.mission.valid(c),"lost patrol state");
            if(!waited&&c.naval.waiting(c)){waited=true;c=save(c);}
        }
        check(waited==expectWait&&c.mission.active()==hit,"wrong intercept h="+offset+" hull="+id);
        if(!hit){
            check(c.here==35&&c.naval.victories()==0&&c.naval.defeats()==0&&c.naval.traffic.cleared()==0&&
                c.naval.contact()<0&&c.naval.receipt().contains("未截获"),"false credit on a miss");
            return c;
        }
        check(c.naval.contact()==id&&!c.naval.waiting(c)&&c.mission.action==PATROL&&c.mission.type==NAVAL&&c.encounter>=0&&
            c.naval.traffic.contact(c,c.x,c.y,3.8)>=0&&NavalTraffic.distance(c.naval.traffic.at(c,id),c.x,c.y)<=3.8&&
            NavalChart.clear(Terrain.atlas(c.seed),round(c.x),round(c.y)),"spawned off course");
        return save(c);
    }
    private static Campaign defeatRaider(Campaign c){
        int ticket=c.mission.serial,foe=c.naval.contact(),cash=c.gold;
        var pirate=c.naval.traffic.at(c,foe);
        c.mission.settle(c,SUCCESS,85,false,new int[4],0,0,new int[4]);
        check(c.encounter<0&&!c.mission.active()&&c.naval.victories()==1&&c.naval.traffic.cleared()==1&&
            c.naval.traffic.hunted(c,pirate.to())&&c.naval.traffic.resting(c)==1&&c.naval.traffic.at(c,foe)==null&&
            c.gold>=cash+8&&c.naval.valid(c),"no local patrol effect");
        check(c.naval.traffic.patrolHours(c,pirate.to())==96&&c.naval.receipt().contains(c.sites.get(pirate.to()).name+"清剿"),
            "wrong patrol destination");
        int prize=c.gold;c=save(c);
        c.mission.settle(c,SUCCESS,85,false,new int[4],0,0,new int[4]);
        c.command("withdraw",ticket,NAVAL);
        check(c.gold==prize&&c.naval.victories()==1&&c.naval.traffic.cleared()==1&&!c.naval.returning(),"replayed sea victory");
        dock(c);
        check(c.here==35&&c.naval.hp()==85&&c.naval.deliveries()==0&&!c.naval.offer(c,patrol(30,foe)).enabled(),
            "cleared fleet could be farmed");
        return save(c);
    }
    private static void interception(){
        pursue(6,4,false,false);
        var c=pursue(0,4,false,true);
        int cash=c.gold,ticket=c.mission.serial;
        check(!c.naval.calls.available(c),"patrol cannot hail");
        c.command("hail",ticket,1);
        check(c.mission.type==NAVAL&&c.gold==cash&&c.naval.calls.passed()==0,"patrol paid to escape");
        c.command("withdraw",ticket,NAVAL);
        check(c.naval.returning()&&c.naval.traffic.cleared()==0&&c.naval.traffic.resting(c)==0&&
            c.naval.defeats()==0&&c.naval.victories()==0&&c.gold==cash,"unfought withdrawal counted as battle");
        c=save(c);dock(c);check(c.here==30,"withdraw left vessel at sea");
        System.out.println("NAVAL_PATROL missed=1 withdrew=1");
    }
    private static void reengage()throws ReflectiveOperationException{
        for(int id=3;id<=4;id++){
            int base=id==3?4:7,maximum=id==3?84:105;
            var c=anchored(143748,30);order(c,BUY);order(c,patrol(35,id));c.command("speed",4,0);
            for(int i=0;i<2000&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
            var sea=c.naval.traffic;int leg=sea.underway(c,id),other=id==3?4:3;
            check(c.naval.engaged(c)&&c.naval.contact()==id&&c.mission.forecast(c)==base&&
                c.parties.get(c.encounter).count==base,"opposition followed the three recruits");
            if(gson!=null){
                // An old save has already rolled its encounter. Finish with
                // those hands, then retain its survivors on this same leg.
                String raw=(String)write.invoke(gson,c);
                String earlier=raw.replace(",\"breach\":[0,0],\"hands\":[0,0],\"yard\":[0,0]","");
                check(!raw.equals(earlier),"unchanged old fixture");
                var prior=(Campaign)read.invoke(gson,earlier,Campaign.class);
                prior.parties.get(prior.encounter).count=9;
                check(prior.mission.forecast(prior)==9&&prior.naval.traffic.hull(id)==maximum,"legacy engagement resized");
                prior.mission.settle(prior,WITHDRAW,96,false,new int[4],0,0,new int[]{1,0,0,0});
                check(save(prior).naval.traffic.crew(id)==8,"legacy hands vanished");
                for(String invalid:new String[]{"\"hands\":[11,0]","\"hands\":[-1,0]","\"hands\":[1]",
                    "\"hands\":null","\"hands\":[4,7]","\"hands\":[0,0],\"yard\":[1,0]"}){
                    String damaged=invalid.contains("yard")?raw.replace("\"yard\":[0,0]","\"yard\":[1,0]"):
                        raw.replace("\"hands\":[0,0]",invalid);
                    check(!((Campaign)read.invoke(gson,damaged,Campaign.class)).naval.valid(c),"invalid watch "+invalid);
                }
                for(int value:new int[]{-1,84,105})check(!((Campaign)read.invoke(gson,
                    raw.replace("\"breach\":[0,0]","\"breach\":["+value+",0]"),Campaign.class)).naval.valid(c),
                    "invalid hull "+value);
            }
            var d=new NavalDuel(c);
            for(int step=0;step<190&&d.foe.hp()==maximum;step++)d.step(0,-1,d.canFire(),base);
            check(d.foe.hp()>0&&d.foe.hp()<maximum&&sea.hull(id)==maximum,"premature or missing hit");
            d.account(c,c.mission.serial);
            check(sea.hull(id)==maximum,"unsettled input changed saved world");
            int wounded=d.foe.hp();
            c.mission.settle(c,WITHDRAW,d.own.hp(),false,new int[4],0,0,new int[]{0,1,0,0});
            check(sea.crew(id)==base-1&&sea.hull(id)==wounded&&sea.hull(other)==NavalTraffic.frame(other)&&
                sea.crew(other)==NavalTraffic.full(other)&&sea.cleared()==0,"wrong hull damaged");
            c=save(c);dock(c);c.roster.recruit(c,1,6,30,"市镇募兵");
            order(c,patrol(35,id));c.command("speed",4,0);
            for(int i=0;i<2000&&c.naval.sailing()&&!c.mission.active();i++)c.tick();
            c=save(c);sea=c.naval.traffic;
            check(c.naval.contact()==id&&sea.underway(c,id)==leg&&new NavalDuel(c).foe.hp()==wounded&&
                c.mission.forecast(c)==base-1&&c.parties.get(c.encounter).count==base-1,
                "restarted at full strength after player recruited");
            int to=sea.at(c,id).to();
            if(gson!=null){
                var both=save(c);int cash=both.gold;
                both.mission.settle(both,INJURY,0,false,new int[4],0,0,new int[]{base,0,0,0});
                check(both.naval.traffic.at(both,id)==null&&both.naval.traffic.resting(both)>0&&
                    both.naval.tow()==null&&both.naval.traffic.cleared()==0&&both.gold==cash,"mutual destruction paid");
                save(both);
            }
            c.command("withdraw",c.mission.serial,NAVAL);dock(c);
            check(sea.crew(id)==base-1&&sea.hull(id)==wounded,"pre-entry retreat changed damage");
            for(int i=0;i<500&&sea.at(c,id)!=null;i++){c.time++;sea.step(c);}
            check(sea.at(c,id)==null,"did not reach shore");
            c.domain.siege=to;
            for(int i=0;i<2*PER_DAY;i++){c.time++;sea.step(c);}
            check(sea.hull(id)==wounded&&sea.crew(id)==base-1,"restored at a closed port");
            c.domain.siege=-1;
            for(int i=0;i<PER_DAY;i++){c.time++;sea.step(c);}
            c=save(c);sea=c.naval.traffic;
            check(sea.hull(id)==wounded&&sea.crew(id)==base-1,"overnight reset");
            for(int i=0;i<2*PER_DAY&&sea.crew(id)!=base;i++){c.time++;sea.step(c);}
            check(sea.hull(id)==maximum&&sea.crew(id)==base,"never rearmed");
            save(c);
            System.out.println("NAVAL_REPEAT ship="+id+" leg="+leg+" hp="+maximum+"->"+wounded+
                " hands="+base+"->"+(base-1)+" closed=2d rearmed=true");
        }
    }
    private static void until(Campaign c,int end){
        while(c.time<end){
            int before=c.time;
            if(end-before<PER_HOUR)c.advanceOnFoot();
            else c.spendHours(Math.min(24,(end-before)/PER_HOUR));
            check(c.time>before&&c.encounter<0,"clock stopped "+c.day());
        }
        check(c.time==end&&c.naval.valid(c),"unsynchronized campaign clock");
    }
    /** Both branches use the full clock (AI, wages, markets, council and
     * supply). No directive is assigned by this test. A save/reload at four
     * weeks reconstructs the ship orders before another four weeks elapse. */
    private static void paired(int offset){
        var passive=anchored(143748,30);var active=defeatRaider(pursue(offset,3,offset==10,true));
        int separated=0,contracts=0,balances=0,start=passive.time;
        for(int day=1;day<=56;day++){
            int end=start+PER_DAY*day;
            until(passive,end);until(active,end);
            var a=passive.naval.traffic;var b=active.naval.traffic;
            check(passive.naval.boat()==0&&a.cleared()==0&&b.cleared()==1,"unexpected extra participation");
            if(day==1)check(a.resting(passive)==0&&b.resting(active)==1,"victory did not suppress patrol");
            if(day>=3)check(b.resting(active)==0,"permanent privateer lockout");
            if(day>=5)for(int port:ports())check(!b.hunted(active,port),"permanent pursuit signal");
            boolean different=false;
            for(int id=0;id<NavalTraffic.SHIPS;id++)if(!java.util.Objects.equals(a.at(passive,id),b.at(active,id)))different=true;
            if(different)separated++;
            if(a.sales()!=b.sales()||a.repelled()!=b.repelled()||a.raids()!=b.raids())contracts++;
            if(active.war.nations[5].treasury!=passive.war.nations[5].treasury||
                active.war.nations[5].food!=passive.war.nations[5].food)balances++;
            if(day==7||day==28){passive=save(passive);active=save(active);}
        }
        var a=passive.naval.traffic;var b=active.naval.traffic;
        check(separated>0&&contracts>0&&a.sales()>0&&a.screened()>0&&a.redirected()>0&&a.raids()>0,
            "intervention had no economic or navigation effect");
        System.out.printf("NAVAL_PAIRED seed=143748 offset=%dh days=56 routesChanged=%d trafficChanged=%d treasuryOrFoodChanged=%d "+
            "sales=%d/%d raids=%d/%d screens=%d/%d treasury=%d/%d%n",offset,separated,contracts,balances,
            a.sales(),b.sales(),a.raids(),b.raids(),a.screened(),b.screened(),passive.war.nations[5].treasury,active.war.nations[5].treasury);
    }
    public static void main(String[] args) throws ReflectiveOperationException{
        codec();legacy();reengage();closure();noPlayer();interception();paired(0);paired(9);paired(10);
        System.out.printf("NAVAL_WORLD_CHECKS saves=%d assertions=%d%n",saves,checks);
    }
}
