package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Enterprise.*;

/** Compare actual player commands, workshop quotes and the stock moved by NPC wagons. */
public final class MarketAccessChecks {
    private static int checks,saves;
    private static void check(boolean condition,String failure){
        checks++;
        if(!condition)throw new AssertionError(failure);
    }
    private static Campaign reload(Campaign c)throws ReflectiveOperationException{
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}
        catch(ClassNotFoundException absent){return c;}
        Object gson=type.getConstructor().newInstance();
        String data=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
        saves++;
        return (Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,data,Campaign.class);
    }
    private static void visit(Campaign c,int site){
        var s=c.sites.get(site);c.halt();c.x=s.x;c.y=s.y;c.here=site;
    }
    private static Campaign start(int site){
        Campaign c=Campaign.create(143748);
        visit(c,site);c.gold=5000;c.xp=80;c.career.rank=3;c.career.realm=0;c.gear.color=0;
        var s=c.sites.get(site);s.stock[0]=20;s.recruits=8;
        c.cargo[0]=4;c.company.capture(c,12);
        return c;
    }
    private static int camp(Campaign c,int site){
        var s=c.sites.get(site);
        for(var p:c.parties)if(p.kind==Dominion.NOBLE&&p.count>0&&c.domain.hostile(s.faction,p.faction)){
            p.path.clear();p.destination=p.camp=site;p.x=s.x;p.y=s.y;
            p.intent=Strategy.ORDER;p.readyAt=c.time+PER_DAY;s.protectedUntil=0;
            return c.domain.besieger(c,site);
        }
        throw new AssertionError("no opposing army");
    }
    private static void enterprise(Campaign c,Offer q){c.command("enterprise",q.code(),q.stamp());}
    private static void closed(int condition)throws ReflectiveOperationException{
        Campaign c=start(condition==5?0:1);
        int id=c.here;
        Offer shop=c.enterprise.offer(c,OPEN),order=c.enterprise.offer(c,hire(4,0));
        var blade=c.smithy.quote(c,Smithy.MAKE,0);
        check(shop.enabled()&&order.enabled()&&(id==0||blade.allowed()),"open quote");
        int ticket=c.company.wardTicket(c,Company.REDEEM,1);
        int army=-1;
        switch(condition){
            case 0->army=camp(c,id);
            case 1,5->c.war.burn(c,id,3);
            case 2->{c.career.realm=2;c.compact.decrees.pass[0]=c.day()+1;army=camp(c,id);}
            case 3->{c.career.realm=2;c.compact.decrees.pass[0]=c.day();}
            case 4->{c.career.realm=2;c.domain.siege=id;c.domain.invested=c.time;}
            default->throw new AssertionError();
        }
        c=reload(c);
        var s=c.sites.get(id);
        check(!TradeGuide.open(c,id)&&TradeGuide.best(c,id)==null&&TradeGuide.supplyAt(c,id)==null&&
            Enterprise.shut(c,id)&&!c.smithy.quote(c,Smithy.MAKE,0).allowed(),"closed guide "+condition);
        var supply=TradeGuide.supply(c);
        check(supply==null||supply.site()!=id,"supply led to closed market");
        int gold=c.gold,local=s.cash,troops=c.count(),prisoners=c.company.prisoners;
        int[] stock=s.stock.clone(),bag=c.cargo.clone();
        c.command("buy",0,2);c.command("sell",0,3);c.command("hire",1,0);
        c.command("wear",0,2);c.command("issue",0,1);
        c.command("quest",0,0);c.command("work",0,0);
        c.command("ward",1,ticket);c.command("ransom",0,0);
        c.command("smith",blade.packet(),blade.seal());
        enterprise(c,shop);enterprise(c,order);
        check(c.gold==gold&&s.cash==local&&Arrays.equals(stock,s.stock)&&Arrays.equals(bag,c.cargo)&&
            c.sales==0&&c.xp==80&&c.count()==troops&&s.recruits==8,"transferred through gate "+condition);
        check(c.company.prisoners==prisoners&&!c.gear.owns(0,2)&&c.company.contracts==0&&c.smithy.get(0)==null&&
            c.workSite<0&&c.waitUntil<0&&c.questTo<0&&c.enterprise.count()==0&&c.enterprise.freight()==null,"order executed "+condition);
        if(condition==0){
            c.command("relieve",id,0);
            check(army>=0&&c.encounter==army,"relief force barred by closed market");
        }else if(condition==1){
            c.time+=3*PER_DAY;
            check(TradeGuide.open(c,id)&&c.smithy.access(c).isEmpty(),"market never reopened");
            c.command("buy",0,1);check(s.stock[0]==stock[0]-1,"trade did not resume");
        }
    }
    private static void permits(){
        Campaign c=start(1);
        var s=c.sites.get(1);
        c.career.realm=2;c.compact.decrees.pass[0]=c.day()+1;
        check(TradeGuide.open(c,1)&&c.enterprise.offer(c,OPEN).enabled(),"permit not honoured");
        c.command("buy",0,1);check(s.stock[0]==19,"permit purchase");
        c.command("sell",0,1);check(s.stock[0]==20&&c.sales>0,"permit sale");
        c.command("issue",0,1);c.command("wear",0,2);c.command("ransom",0,0);
        check(!c.company.owns(0)&&!c.gear.owns(0,2)&&c.company.prisoners==3,"pass bought military privileges");
        c.time+=PER_DAY;c.command("buy",0,1);
        check(s.stock[0]==20&&!TradeGuide.open(c,1),"expired pass");
        c.domain.war(0,2,false);
        c.command("issue",0,1);c.command("wear",0,2);c.command("hire",1,0);
        check(c.company.uses(0)&&c.gear.worn[0]==2&&s.recruits==7,"peace did not reopen supplier");
        c.command("quest",0,0);int to=c.questTo,reward=c.questReward;
        check(to>=0,"no posting");
        c.war.burn(c,1,3);
        int money=c.gold;
        c.command("issue",0,0);c.command("wear",0,0);
        check(!c.company.uses(0)&&c.gear.worn[0]==0,"stored equipment locked");
        c.command("issue",0,1);c.command("wear",0,2);
        check(c.company.uses(0)&&c.gear.worn[0]==2&&c.gold==money,"reissued existing equipment charged");
        visit(c,to);c.deliver();c.deliver();
        check(c.questTo<0&&c.gold==money+reward,"already signed letter invalid or paid twice");
    }
    private static void investments(){
        Campaign c=start(1);
        enterprise(c,c.enterprise.offer(c,OPEN));
        var oven=c.enterprise.shop(0);
        check(oven!=null,"no workshop");
        visit(c,0);
        Offer funds=c.enterprise.offer(c,DEPOSIT),closure=c.enterprise.offer(c,CLOSE);
        check(funds.enabled()&&closure.enabled()&&closure.gross()>0,"remote offers");
        int silver=c.gold,capital=oven.funds();
        int army=camp(c,1);
        enterprise(c,funds);enterprise(c,closure);
        check(!c.enterprise.offer(c,DEPOSIT).enabled()&&c.enterprise.offer(c,CLOSE).gross()==0&&
            c.gold==silver&&c.enterprise.shop(0)==oven&&oven.funds()==capital,"stale deposit or cashout");
        c.time+=PER_DAY;c.enterprise.day(c);
        check(oven.runs()==0&&oven.funds()==capital,"sealed oven produced or consumed");
        c.parties.get(army).camp=-1;
        enterprise(c,c.enterprise.offer(c,DEPOSIT));
        check(oven.funds()==capital+FLOAT&&c.gold==silver-FLOAT,"investment did not reopen");
        c.domain.siege=4;
        check(!TradeGuide.open(c,1)&&!Enterprise.shut(c,1)&&!c.enterprise.offer(c,REST).enabled(),
            "local activity and standing workshop orders were conflated");
        c=start(30);c.fronts.blockade=2;
        check(Naval.blockaded(c,30)&&TradeGuide.open(c,30),"shipping blockade locked land market");
        c.command("buy",0,1);
        check(c.sites.get(30).stock[0]==19,"land sale during sea blockade");
        var boat=c.naval.offer(c,Naval.BUY);
        c.war.burn(c,30,2);
        c.command("naval",Naval.BUY,boat.stamp());
        check(c.naval.boat()==0&&!TradeGuide.open(c,30),"stale ship order during fire");
    }
    private static Campaign caravan(){
        Campaign c=start(1);
        c.war.day(c);
        for(var p:c.parties)if(p!=c.parties.get(0)){
            p.inactiveUntil=c.time+10*PER_DAY;p.readyAt=p.inactiveUntil;
        }
        return c;
    }
    private static Party unload(Campaign c,int site){
        var wagon=c.parties.get(0);
        var s=c.sites.get(site);
        wagon.x=s.x;wagon.y=s.y;wagon.path.clear();wagon.destination=site;
        wagon.purse=0;wagon.good=0;wagon.freight=6;wagon.rethink=c.time+20;
        s.stock[0]=0;s.cash=1000;
        return wagon;
    }
    private static void road()throws ReflectiveOperationException{
        Campaign c=caravan();int site=9;
        var s=c.sites.get(site);
        var w=unload(c,site);
        c.compact.decrees.pass[s.faction]=c.day()+10;
        check(c.domain.hostile(w.faction,s.faction)&&TradeGuide.open(c,site),"private safe conduct");
        c.time++;WorldAI.step(c);
        check(s.stock[0]==0&&s.cash==1000&&w.freight==6&&w.purse==0&&w.destination>=0&&
            !c.domain.hostile(w.faction,c.sites.get(w.destination).faction),"enemy benefited from private pass");
        c.war.peace(c,w.faction,s.faction,28);
        unload(c,site);
        c.time++;WorldAI.step(c);
        check(s.stock[0]==6&&s.cash<1000,"truce did not restore NPC unloading");

        c=caravan();w=c.parties.get(0);
        w.count=0;w.origin=1;w.inactiveUntil=c.time;w.purse=0;w.freight=0;w.good=-1;
        s=c.sites.get(1);int purse=s.cash;camp(c,1);c.time++;WorldAI.step(c);
        check(s.cash==purse&&w.count>0&&w.origin!=1&&!FortSupply.sealed(c,w.origin)&&
            !c.domain.hostile(w.faction,c.sites.get(w.origin).faction),"closed home funded a replacement");

        c=caravan();unload(c,1);
        for(int i=0;i<c.sites.size();i++)c.war.burn(c,i,1);
        c.time++;WorldAI.step(c);
        c=reload(c);w=c.parties.get(0);
        check(w.destination<0&&w.purse==0&&w.freight==6&&w.path.isEmpty(),"lost stranded goods");
        int next=w.rethink;
        c.time=next-1;WorldAI.step(c);
        check(w.rethink==next&&w.freight==6,"busy loop on closed map");
        c.time=PER_DAY+1;WorldAI.step(c);
        check(c.sites.get(1).stock[0]==6&&w.destination>=0,"merchant stayed stranded after reopening");

        for(int route:new int[]{1,4,5}){
            c=caravan();w=unload(c,site);
            int before=w.faction;
            var law=c.compact.decrees;law.route=route;law.inherited=before;
            c.domain.war(before,2,false);c.domain.war(Dominion.CROWN,2,true);
            c=reload(c);w=c.parties.get(0);s=c.sites.get(site);
            c.time++;WorldAI.step(c);
            check(route==1?w.faction==before&&s.stock[0]==6:w.faction==Dominion.CROWN&&s.stock[0]==0&&
                w.freight==6&&w.destination>=0,"wrong flag after succession "+route);
        }
    }
    private static void openingAndWar(){
        for(int seed:new int[]{143748,81745,20261227,12}){
            Campaign c=Campaign.create(seed);
            int trips=0;
            for(Party p:c.parties)if(p.kind==0)
                check(p.destination>=0&&!c.domain.hostile(p.faction,c.sites.get(p.destination).faction),"opening enemy route "+seed);
            for(int day=0;day<10;day++){
                c.spendHours(24);
                for(var p:c.parties)if(p.kind==0&&p.count>0){
                    check(p.purse>=0&&p.freight>=0&&p.freight<=(p.good>=0?17:0),"invalid caravan ledger");
                    if(p.departedAt>PER_DAY&&p.destination>=0&&!p.path.isEmpty())trips++;
                }
            }
            check(trips>0&&c.day()==11,"idle merchant world "+seed);
        }
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        for(int scenario=0;scenario<=5;scenario++)closed(scenario);
        permits();investments();road();openingAndWar();
        System.out.println("Market access checks passed "+checks+" · reloads "+saves);
    }
}
