package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import static cn.blockcrown.sim.Civic.*;
import static cn.blockcrown.sim.CivicPlan.*;

/** Standalone checks for schedules, address identity and conversations against a live ledger. */
public final class CivicChecks {
    private static int checks,people;
    private static void check(boolean value,String message){
        checks++;
        if(!value)throw new AssertionError(message);
    }
    private static void floor(Post p,List<Realm.Home> lots){
        Stop inside=p.home();
        if(p.dock()){
            check(inside.floor()==HarbourPlan.DECK+1&&HarbourPlan.ashore(inside.x(),inside.z()),"dock feet");
            return;
        }
        for(var lot:lots)if(lot.doorX()==p.door().x()&&lot.doorZ()==p.door().z()){
            check(lot.floor()==inside.floor()&&lot.floor()==p.door().floor(),"wrong threshold");
            int dx=inside.x()-lot.x(),dz=inside.z()-lot.z();
            check(Math.abs(dx)+Math.abs(dz)==(lot.cottage()?1:2),"inside wall or workbench");
            check(lot.turned()?dx==0&&dz*lot.depth()<0:dz==0&&dx*lot.depth()<0,"rotated door");
            return;
        }
        throw new AssertionError("no lot for "+p);
    }
    private static void parish(Terrain.Atlas map,int id){
        var plan=CivicPlan.assign(map,id);
        var place=Realm.PLACES[id];
        var q=place.town()?Realm.quarters(map,id):null;
        check(plan.equals(CivicPlan.assign(map,id)),place.name()+" reassigned");
        check(plan.size()==(place.town()?22:8)+(id==HarbourPlan.SITE?2:0),"population "+place.name());
        var names=new HashSet<String>();
        var stations=new HashSet<Stop>();
        var homes=new HashSet<Stop>();
        var roles=new HashSet<String>();
        int sentries=0,turned=0,diningAtHome=0;
        for(Post p:plan){
            people++;
            String name=name(id,p.worker(),p.guard());
            check(!name.isBlank()&&names.add(name),"duplicate "+place.name()+" "+name);
            check(stations.add(p.start()),"overlapping post");
            for(Stop s:new Stop[]{p.start(),p.home(),p.workshop(),p.market(),p.table()}){
                check(Math.abs(s.x())>=2,"blocked road");
                check(!(s.x()==3&&s.z()==4),"companion entrance");
                check(!map.column(place.bx()+s.x(),place.bz()+s.z()).flooded(),"flooded post "+place.name()+" "+s);
                if(p.dock())check(Math.abs(s.x())>=4&&Math.abs(s.x())<=20&&s.z()>=98&&s.z()<=106,"quay apron");
            }
            if(p.guard()){
                sentries++;
                check(p.destination(Duty.PATROL,true).equals(p.start()),"return leg");
                check(!p.destination(Duty.PATROL,false).equals(p.start()),"empty patrol");
                check(p.destination(Duty.ALARM,true).equals(p.start()),"muster");
                continue;
            }
            check(homes.add(p.home()),"shared bed");
            if(!p.dock()&&p.home().x()==p.door().x())turned++;
            if(p.indoors(Duty.MEAL))diningAtHome++;
            roles.add(role(id,p.worker()));
            floor(p,Realm.homes(map,place,q,p.home().x()<0?-1:1));
            for(Duty duty:new Duty[]{Duty.HOME,Duty.SHELTER})
                check(p.destination(duty,false).equals(p.home())&&p.dwell(duty,0)<0,"unsafe shelter");
            for(Duty duty:new Duty[]{Duty.WORK,Duty.MARKET}){
                Stop out=p.destination(duty,false),back=p.destination(duty,true);
                check(!out.equals(back)&&!out.equals(p.start()),"static worker");
                check(p.dwell(duty,0)>120&&p.dwell(duty,1)>75,"rushed work");
            }
        }
        check(diningAtHome==2,"home meals");
        check(turned==(place.town()?2:0),"no north/south commuters");
        check(sentries==(place.town()?10:2)&&roles.size()>=6,"missing trade or sentry "+place.name());
        for(int hour=0;hour<24;hour++){
            var spots=new HashSet<Stop>();
            for(Post p:plan){
                var d=duty(hour,p.worker(),p.guard(),false);
                var goal=p.destination(d,false);
                check(spots.add(goal),"shared destination "+place.name()+" "+goal+" at "+hour);
            }
        }
    }
    private static void markets(Campaign c){
        int t=c.time,gold=c.gold,renown=c.renown;
        long rng=c.random;
        int people=c.parties.size();
        var cultures=new HashSet<String>();
        for(int id=0;id<c.sites.size();id++){
            var s=c.sites.get(id);
            var stock=s.stock.clone();
            int money=s.cash;
            var lines=new HashSet<String>();
            for(int i=0;i<6;i++){
                String offer=price(c,id,i);
                check(offer.startsWith(Campaign.GOODS[i]+"啊，")&&!offer.contains(s.name),"invalid market "+offer);
                if(stock[i]>0)check(offer.contains(" "+s.buy(i)+" 银"),"wrong ask");
                if(s.space(i)>0&&s.cash>=s.sell(i))check(offer.contains(" "+s.sell(i)+" 银"),"wrong bid");
                for(int turn=0;turn<10;turn++){
                    String tip=news(c,id,i,turn);
                    check(!tip.isBlank()&&!tip.contains("null"),"invalid tip");
                    var quote=chatter(c,id,i,(i+1)%6,turn);
                    check(!quote.call().isBlank()&&!quote.response().isBlank(),"empty exchange");
                    lines.add(quote.call());
                }
            }
            if(threat(c,id)<0)cultures.add(news(c,id,0,1));
            check(lines.size()>=4&&!watchWord(c,id).isBlank(),"little conversation");
            check(Arrays.equals(stock,s.stock)&&s.cash==money,"sold goods in dialogue");
        }
        check(cultures.size()==9&&cultures.stream().anyMatch(line->line.contains("咱们村拿羊毛"))&&
              cultures.stream().anyMatch(line->line.contains("石鹿村那边拿羊毛")),"missing regional voice "+cultures);
        check(c.time==t&&c.gold==gold&&c.renown==renown&&c.random==rng&&c.parties.size()==people,"news changed campaign");
    }
    private static void changes(Campaign c){
        c.parties.clear();
        var s=c.sites.get(0);
        var cart=new Campaign.Party("来客",0,s.faction,5,0,s);
        cart.good=3;cart.freight=7;cart.destination=1;c.parties.add(cart);
        check(caravan(c,0).contains("羊毛")&&caravan(c,0).contains(c.sites.get(1).name),"cart destination");
        check(hail(c,0).isEmpty()&&traffic(0,cart).contains("借道"),"quiet stranger and through traffic");
        cart.destination=0;
        check(traffic(0,cart).contains("羊毛")&&caravan(c,0).contains("正往咱们这儿来"),"recognized load");
        cart.intent=Strategy.EVADE;
        check(traffic(0,cart).contains("追兵"),"fleeing team");
        cart.count=0;
        check(!caravan(c,0).contains("来客"),"lost caravan");
        var far=new Campaign.Party("西路",1,-1,2,0,s);far.x+=4;
        var near=new Campaign.Party("东路",1,-1,2,0,s);near.x+=2;
        c.parties.add(far);c.parties.add(near);
        check(threat(c,0)==2&&news(c,0,0,0).contains("东路")&&watchWord(c,0).contains("东路"),"nearest threat");
        near.count=0;far.x+=2;
        check(threat(c,0)<0,"alert stuck");
        int old=s.lord,side=s.faction;
        s.lord=Dominion.HOLDER;s.tax=2;
        check(news(c,0,0,0).contains("税")&&watchWord(c,0).contains("在册"),"player lord");
        int[] watch=s.watch;s.watch=new int[4];
        check(!s.town&&watchWord(c,0).contains("在册守军 0 人")&&!watchWord(c,0).contains("白天夜里"),"empty village watch");
        s.watch[0]=1;
        check(watchWord(c,0).contains("在册守军 1 人")&&watchWord(c,0).contains("白天夜里"),"watch missing");
        s.watch=watch;
        s.lord=old;s.faction=1;
        check(news(c,0,0,0).contains("旧旗"),"occupation");
        s.faction=side;s.stock[0]=0;s.cash=0;
        check(price(c,0,0).contains("卖光")&&price(c,0,0).contains("没现钱"),"phantom price");
        s.cash=s.sell(0);
        check(price(c,0,0).equals(Campaign.GOODS[0]+"啊，卖光了。你要卖，我给 "+s.sell(0)+" 银。"),"empty stall can still buy");
        s.stock[1]+=s.space(1);
        check(price(c,0,1).endsWith("仓里堆满了，不收。"),"oversold storage");
        s.cash=0;
        check(price(c,0,1).endsWith("仓里堆满了，不收。"),"space checked before funds");
        s.stock[1]--;
        check(price(c,0,1).endsWith("眼下没现钱，收不了。"),"insolvent buyer still bidding");
        s.cash=s.sell(1);
        check(price(c,0,1).equals(Campaign.GOODS[1]+"啊，买一份 "+s.buy(1)+" 银。你要卖，我给 "+s.sell(1)+" 银。"),"last slot and exact funds");
        s.stock[1]++;
        for(var other:c.sites)other.cash=0;
        var buyer=c.sites.get(9);
        buyer.stock[1]=0;buyer.cash=buyer.sell(1);
        String trade=marketRoad(c,0,1);
        check(trade.contains(buyer.name)&&trade.contains(" "+buyer.sell(1)+" 银"),"market road");
        buyer.cash--;
        check(!marketRoad(c,0,1).contains(buyer.name),"insolvent buyer");
        c.career.realm=s.faction;c.career.rank=1;c.roll.colours.first=s.faction;
        check(news(c,0,1,0).contains("头一回穿军装"),"fresh recruit");
        c.roll.colours.first=(s.faction+1)%8;
        check(!news(c,0,1,0).contains("头一回穿军装"),"new uniform on an old hand");
        c.roll.battles=3;
        check(news(c,0,1,0).equals(ColoursText.get("civic.again")),"second enlistment");
        c.career.rank=0;c.career.realm=Dominion.FREE;
        c.renown=20;
        c.battles=0;
        check(!news(c,0,0,0).contains("那几仗"),"peaceful reputation acquired a battle");
        c.battles=2;
        check(news(c,0,0,0).contains("原来是你"),"renown");
        int turn=Math.floorMod(1-c.day()-1,8);
        c.here=0;c.victories=0;
        check(!chatter(c,0,0,1,turn).call().contains("老打胜仗"),"losing two battles became a string of wins");
        c.battles=c.victories=3;
        check(chatter(c,0,0,1,turn).call().contains("老打胜仗"),"repeated victories ignored");
        c.here=-1;
        check(!chatter(c,0,0,1,turn).call().contains("老打胜仗"),"recognized away from town");
        c.here=0;
        var fort=c.sites.get(1);
        int owner=fort.lord,prior=fort.work,tax=fort.tax;
        fort.lord=Dominion.HOLDER;fort.tax=1;fort.work=0;
        check(fort.town&&news(c,1,2,0).equals(hail(c,1))&&!news(c,1,2,0).contains("连个放哨"),"empty project mistaken for missing towers");
        fort.work=1;
        check(news(c,1,2,0).contains(Dominion.WORKS[0]),"completed works lost");
        fort.lord=owner;fort.work=prior;fort.tax=tax;
        c.career.rank=7;c.career.realm=s.faction;
        check(news(c,0,0,0).contains("国王")&&hail(c,0).contains("陛下"),"coronation");
        var memories=new HashSet<String>();
        for(int i=0;i<8;i++){
            int home=Roadfolk.ALL[i].home();
            var bond=c.tales.links[i];
            bond.phase=Tales.FRIEND;bond.outcome=Tales.PUBLIC;
            bond.day=c.day();
            String ordinary=news(c,home,1,0);
            String today=news(c,home,0,0);
            c.time+=Campaign.PER_DAY;
            String first=news(c,home,0,0);
            check(!first.equals(today),"instant public gossip "+i);
            bond.outcome=Tales.SELL;
            check(!first.equals(news(c,home,0,0))&&memories.add(first),"outcomes "+i);
            check(ordinary.equals(news(c,home,1,0)),"every resident repeated the commission "+i);
        }
    }
    public static void main(String[] args){
        for(long seed:new long[]{143748,739105}){
            var map=Terrain.atlas(seed);
            for(int i=0;i<Realm.PLACES.length;i++)parish(map,i);
        }
        check(replyTicks("。")==76&&replyTicks("人".repeat(18))==76&&replyTicks("𠮷".repeat(19))==80,"reply timing");
        var c=Campaign.create(143748);
        markets(c);changes(c);
        System.out.println("Civic checks passed "+checks+" across "+people+" residents");
    }
}
