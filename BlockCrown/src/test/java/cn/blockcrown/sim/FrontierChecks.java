package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Strategy.*;
import java.util.*;

/** Properties that are easy to break when appending realms and changing the map stride. */
public final class FrontierChecks {
    static int checks;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    private static int last(List<Integer> path){return path.get(path.size()-1);}
    private static int at(Campaign.Site s){return s.x+s.y*Terrain.W;}
    private static void migration(long seed){
        Campaign c=Campaign.create(seed);
        c.sites.subList(24,c.sites.size()).clear();
        c.parties.subList(24,c.parties.size()).clear();
        c.career.rank=7;c.gear.color=4;c.career.realm=4;c.career.patron=2;
        c.sites.get(10).faction=4;c.sites.get(10).lord=8;
        c.sites.get(10).watch=new int[]{3,2,6,1};c.sites.get(10).work=2;
        c.chronicle.pages.get(0).realm=4;
        c.domain.enemies=new int[]{16,0,16,0,5};
        c.domain.siege=9;c.domain.marshal=18;c.domain.buildUntil=400;
        c.parties.get(11).faction=4;
        c.career.attached=18;c.career.duty=4;c.tracking=18;
        var p=c.parties.get(0);
        p.good=5;p.freight=9;p.purse=74;p.destination=13;
        var target=c.sites.get(1);
        c.path.add(target.x+target.y*384);
        p.path.add(11+384);
        var lord=c.parties.get(19);
        lord.path.add(target.x+target.y*384);
        c.company.prisoners=2;c.company.wounded[0]=3;
        c.time=890;c.gold=3521;c.paused=false;
        int expected=c.sites.get(4).cash,food=c.sites.get(4).stock[0];
        Frontier.expand(c);
        check(c.career.realm==CROWN&&c.gear.color==CROWN&&c.sites.get(10).faction==CROWN&&c.sites.get(10).lord==HOLDER,"golden seal");
        check(c.domain.home(c)==10&&c.sites.get(10).guards()==12&&c.sites.get(10).work==2,"fief ledger");
        check(c.chronicle.pages.get(0).realm==CROWN&&c.parties.get(11).faction==CROWN,"old colours");
        check(c.domain.enemies[CROWN]==5&&c.domain.hostile(0,CROWN)&&!c.domain.hostile(0,2)&&!c.domain.hostile(4,0),"treaties");
        check(c.domain.hostile(4,5)&&c.domain.hostile(6,7)&&!c.domain.hostile(5,CROWN),"frontier wars");
        check(c.paused&&c.time==890&&c.gold==3521&&c.company.wounded[0]==3&&c.company.prisoners==2,"ledger");
        check(c.career.attached==18&&c.tracking==18&&c.career.duty==4&&lord==c.parties.get(19),"army indices");
        check(c.domain.marshal==18&&c.domain.siege==9&&c.domain.buildUntil==400,"active siege");
        check(c.sites.get(4).stock[0]==food&&c.sites.get(4).cash==expected,"markets");
        check(last(c.path)==at(target)&&last(lord.path)==at(target)&&c.targetX==target.x&&c.targetY==target.y,"old stride");
        check(p.purse==74&&p.freight==9&&p.good==5&&last(p.path)==at(c.sites.get(13)),"old freight");
        Frontier.expand(c);
        check(c.parties.size()==48&&c.sites.size()==48,"migration must be idempotent");
        for(int i=0;i<LORDS.length;i++)check(lord(c,i).faction==i/2,"lord "+i);
    }
    private static void ai(){
        Campaign c=Campaign.create(3006);
        Set<String> traits=new HashSet<>();
        for(int i=0;i<LORDS.length;i++)traits.add(mind(i).name());
        check(traits.size()==8,"commanders");
        for(int i=0;i<CROWN;i++){
            check(c.domain.lands(c,i)==6,"fair start");
            int faction=i;
            check(c.sites.stream().filter(s->s.faction==faction&&s.town).count()==2,"castles");
            check(c.parties.stream().filter(s->s.faction==faction&&s.kind==NOBLE).count()==2,"two lords");
        }
        var lord=lord(c,1);var enemy=lord(c,4);
        var home=c.sites.get(12);enemy.camp=12;enemy.readyAt=c.time+300;
        lord.x=home.x+30;lord.y=home.y+10;lord.count=23;
        lord.destination=1;lord.intent=PATROL;
        check(Strategy.review(c,lord)==12&&lord.intent==RELIEF&&lord.recalls==1,"call for help");
        lord.destination=12;enemy.camp=-1;Strategy.review(c,lord);
        check(lord.intent!=RELIEF,"false alarm");
        lord.count=4;int where=Strategy.destination(c,lord);
        check(lord.intent==RECOVER&&c.sites.get(where).faction==lord.faction,"outnumbered");
        lord.count=22;c.career.realm=0;c.domain.armyOrder=8;c.domain.orderUntil=c.time+200;
        check(Strategy.destination(c,lord)==8&&lord.intent==ORDER,"orders");
        home.watch=new int[]{0,0,0,0};lord.intent=STAFF;
        int n=lord.count;
        Strategy.reinforce(c,lord,home,12);
        check(home.guards()==3&&lord.count+home.guards()==n,"reinforcement must transfer real troops");
        var caravan=c.parties.get(0);var raider=c.parties.get(4);
        for(var q:c.parties)if(q.kind==1)q.count=0;
        int end=last(caravan.path);int batch=caravan.freight,good=caravan.good,money=caravan.purse;
        var tile=caravan.path.get(7);raider.count=12;raider.x=tile%Terrain.W;raider.y=tile/Terrain.W;
        WorldAI.evade(c,caravan);
        check(caravan.intent==EVADE&&caravan.recalls==1&&end==last(caravan.path),"avoid ambush");
        check(caravan.freight==batch&&caravan.good==good&&caravan.purse==money,"no free trade");
        check(Strategy.plan(c,caravan).contains("绕道"),"explain detour");
    }
    private static void resume(){
        Campaign c=Campaign.create(81745);c.command("visit",10,0);
        int end=last(c.path);
        c.intercept(4);
        check(c.resumeX>=0&&c.resumeX+c.resumeY*Terrain.W==end,"interrupted destination");
        c.finishBattle(true,new int[4]);
        c.command("resume",1,1);
        check(c.paused&&c.path.isEmpty(),"stale order");
        c.command("resume",c.resumeX,c.resumeY);
        check(!c.paused&&c.resumeX<0&&last(c.path)==end,"continue march");
    }
    public static void main(String[] args){
        migration(143748);migration(-182028);ai();resume();
        System.out.println("Frontier checks passed "+checks);
    }
}
