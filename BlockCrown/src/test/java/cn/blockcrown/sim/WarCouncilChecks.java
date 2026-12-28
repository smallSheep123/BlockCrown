package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Random;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Offline military checks. Pass --seeds=100 to exercise 64-week campaigns.
 * This uses the live campaign clock, map AI, market and diplomacy. */
public final class WarCouncilChecks {
    private WarCouncilChecks(){}
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Campaign fresh(long seed){
        Campaign c=Campaign.create(seed);
        c.gold=100000;c.cargo[0]=20000;c.command("speed",4,0);
        return c;
    }
    private static void nextDay(Campaign c){
        int target=c.time+PER_DAY;
        for(int tries=0;c.time<target&&tries<16;tries++){
            c.command("wait",24,0);
            for(int i=0;!c.paused&&i<1200;i++)c.tick();
            if(c.encounter>=0)c.command("flee",0,0);
        }
        check(c.time>=target,"campaign clock blocked on day "+c.day());
    }
    private static void diplomacy(){
        Campaign c=fresh(7081);var w=c.war;
        check(w.valid(c)&&week(c)==1&&w.lastWeek==0,"initial state");
        check(w.relation(2,0)==-50&&w.goal(0,2)==9&&w.goal(2,0)==9&&w.goal(1,3)==23&&
            w.goal(3,1)==23&&w.goal(4,5)==32&&w.goal(5,4)==28&&w.goal(6,7)==40&&w.goal(7,6)==40,"initial fronts");
        w.day(c);int food=w.nations[0].food,treasury=w.nations[0].treasury;
        w.day(c);
        check(w.lastWeek==1&&w.nations[0].food==food&&w.nations[0].treasury==treasury,"first council twice");
        w.points(2,0,23);w.points(0,2,3);
        check(w.score(2,0)==20&&w.score(0,2)==-20,"signed scores");
        w.nations[0].wear=50;
        check(w.acceptance(c,0,2,10)==38,"peace arithmetic");
        check(w.declare(c,0,5)&&w.fighting(c,0)==2&&w.acceptance(c,0,2,10)==53,"other front");
        check(!w.declare(c,0,3)&&w.fighting(c,0)==2,"front cap");
        var invader=lord(c,0);invader.camp=9;
        check(w.pause(c,0,2,28)&&!c.domain.hostile(2,0)&&invader.camp<0,"withdraw on hearing");
        check(w.suspended(2,0)&&c.domain.treaties==0&&!w.declare(c,0,2),"suspension is not a treaty");
        c.time+=27*PER_DAY;w.day(c);
        check(!c.domain.hostile(0,2),"early resumption");
        c.time+=PER_DAY;w.day(c);
        check(c.domain.hostile(0,2)&&!w.suspended(0,2)&&w.score(0,2)==-20&&w.nations[2].policy==HOLD,"resumption week");
        check(w.peace(c,0,2,112)&&!w.peace(c,2,0,112)&&c.domain.treaties==1,"one treaty");
        check(!w.declare(c,2,0)&&w.truce(2,0)==c.day()+112,"truce");
        int standing=w.relation(0,6),broken=c.compact.broken;
        w.breach(c,0,2);
        check(w.relation(0,6)==standing-15&&c.compact.broken==broken+1&&w.score(0,2)==0,"breach");
        w.pause(c,0,2,28);w.liftTruce(c,0,2);
        check(!w.suspended(0,2)&&w.truce(0,2)==0&&!c.domain.hostile(0,2),"lifting a truce is not a declaration");
    }
    private static void inheritance(){
        Campaign c=fresh(7081);var w=c.war;
        w.day(c);
        w.claim(0,2,2);
        for(int i=0;i<10;i++){c.time+=7*PER_DAY;w.day(c);}
        check(w.score(2,0)==20&&c.domain.hostile(2,0),"initial holding allowance");
        int treaties=c.domain.treaties;
        w.inherit(c,0,CROWN,2);
        check(!c.domain.hostile(0,2)&&c.domain.hostile(2,CROWN)&&c.domain.treaties==treaties&&
            w.score(0,2)==0&&w.score(CROWN,2)==-20&&w.goal(CROWN,2)==2&&w.goal(2,CROWN)==9&&
            w.goal(2,0)==-1&&w.goal(0,2)==-1,"active war and directed claims inherited without peace");
        c.time+=7*PER_DAY;w.day(c);
        check(w.score(2,CROWN)==20,"succession reset the holding cap");

        c=fresh(9012);w=c.war;
        w.points(4,5,-9);
        check(w.pause(c,4,5,28)&&w.declare(c,CROWN,5),"setup suspended war");
        w.inherit(c,4,CROWN,5);
        check(!c.domain.hostile(CROWN,5)&&w.suspended(CROWN,5)&&!w.suspended(4,5)&&w.truce(4,5)==0&&
            w.truce(5,CROWN)==c.day()+28&&w.score(CROWN,5)==-9&&w.goal(CROWN,5)==32&&w.goal(5,CROWN)==28,
            "hearing displaced an existing war without losing its original date and score");
        c.time+=27*PER_DAY;w.day(c);check(!c.domain.hostile(CROWN,5),"early inherited resumption");
        c.time+=PER_DAY;w.day(c);
        check(c.domain.hostile(CROWN,5)&&!c.domain.hostile(4,5)&&w.score(CROWN,5)==-9&&
            !w.suspended(CROWN,5)&&w.valid(c),"only successor resumes");

        c=fresh(507);w=c.war;
        w.peace(c,1,3,112);w.trade(c,1,3,112);
        w.inherit(c,1,CROWN,3);
        check(c.domain.treaties==1&&w.truce(CROWN,3)==c.day()+112&&w.truce(1,3)==0&&
            w.trading(c,3,CROWN)&&!w.trading(c,3,1),"inherit an ordinary treaty and trade term");
        check(w.declare(c,1,CROWN)&&w.pause(c,1,CROWN,28),"setup civil hearing");
        w.inherit(c,1,CROWN,CROWN);
        check(!w.suspended(1,CROWN)&&w.truce(1,CROWN)==0&&!c.domain.hostile(1,CROWN)&&
            c.domain.treaties==1&&w.valid(c),"civil war must not resume against the former crown");
    }
    private static void economy(){
        Campaign c=fresh(357);var w=c.war;
        check(w.adjacent(c,6,7)&&w.adjacent(c,6,5),"extra routes");
        check(WarRoutes.connected(c,2)&&WarRoutes.cuts(c,2,9),"ring road");
        w.cede(c,9,0);
        check(!WarRoutes.connected(c,2)&&w.recruitPercent(c,2)==50,"isolated village");
        check(w.yieldPercent(c,9)==50&&w.score(0,2)==0&&!w.unsettled(9),"civil transfer");
        w.cede(c,9,2);
        check(w.recruitPercent(c,2)==100&&w.yieldPercent(c,9)==100,"route restored");
        // Use a village outside the White Birch fire event for the tax clock.
        int site=2;var s=c.sites.get(site);
        s.faction=0;s.lord=HOLDER;
        int money=c.gold;
        w.conquered(c,site,2,0,true);
        check(w.streakLost(2)==1&&w.score(0,2)==10&&w.unsettled(site),"occupation");
        check(w.after(c,site,0)&&!w.after(c,site,2)&&c.gold==money,"one occupation choice");
        for(int d=0;d<27;d++){c.time+=PER_DAY;w.day(c);}
        check(w.yieldPercent(c,site)==50,"premature full tax");
        c.time+=PER_DAY;w.day(c);
        check(w.occupiedWeeks(site)==4&&w.yieldPercent(c,site)==100,"pacified settlement");
        w.output(c,site,80,14);w.product(c,0,2,50,14);
        check(w.productPercent(c,site,2)==40,"stacked output");
        w.burn(c,site,56);s.stock[2]=0;s.recruits=0;w.markets(c);
        check(w.recruitPercent(c,site)==0&&s.stock[2]==0&&s.recruits==0,"burned market");
        c.time+=56*PER_DAY;
        check(w.productPercent(c,site,2)==100,"expired output");
        s.recruits=5;w.nations[0].treasury=7;
        check(WarEconomy.levy(c,s,site,8)==3&&w.nations[0].treasury==1&&s.recruits==2,"paid levy");
        // A campaign may now enter the salt war in the weeks spent above.
        // Exercise collection, suspension and resumption under explicit relations.
        c.domain.war(4,5,false);
        w.lease(c,29,5,28);check(w.ownerOfRevenue(c,29)==5,"mine lease");
        c.domain.war(4,5,true);check(w.ownerOfRevenue(c,29)==4,"no mining payments across a war");
        c.domain.war(4,5,false);check(w.ownerOfRevenue(c,29)==5,"unexpired mine lease resumed");
        w.lease(c,29,-1,0);check(w.ownerOfRevenue(c,29)==4,"mine lease ended");
        w.alert(c,site,7,25);check(w.civilianCost(c,site,8)==6&&!w.warned(c,site),"partial warning");
        w.warn(c,site,7,true);check(w.civilianCost(c,site,8)==4&&w.warned(c,site),"relief");
    }
    private static void provisions(){
        Campaign c=fresh(8853);
        var n=c.war.nations[4];
        var producer=c.sites.get(24);
        check(Realm.PLACES[24].produce()>1&&producer.production[1]>0,"secondary food source");
        for(var s:c.sites)s.stock[0]=s.stock[1]=0;
        producer.stock[0]=10;producer.stock[1]=12;
        int men=c.war.armed(c,4),cost=7+men/18;
        n.food=100;
        WarEconomy.settle(c,4,false);
        int collected=12-producer.stock[1];
        check(collected>0&&collected<=2&&producer.stock[0]==10&&n.food==100-cost+collected,
            "secondary harvest must consume the producing crop, not imported food");
        producer.stock[1]=10;
        int cash=producer.cash;
        n.treasury=(S*men+11)/22+S;n.food=0;
        WarEconomy.settle(c,4,false);
        check(n.treasury==0&&producer.cash==cash+S&&n.food==10&&producer.stock[0]+producer.stock[1]==10,
            "emergency grain purchase must spend once and draw real stock");
        n.treasury=10*S;
        check(!WarEconomy.canBuy(c,4),"household reserve must not be resold");
    }
    private static void regroup(){
        Campaign c=fresh(143748);
        var routed=lord(c,0);var enemy=lord(c,4);
        var seat=c.sites.get(1);var fallback=c.sites.get(12);
        var nation=c.war.nations[0];
        for(var s:c.sites)if(s.faction==0)s.recruits=0;
        for(var p:c.parties)if(p.faction==2){p.x=500;p.y=300;}
        int funds=nation.treasury;
        WorldAI.defeat(c,routed);
        c.domain.commander(c,routed);check(routed.count==0,"premature recovery");
        c.time=routed.inactiveUntil;
        c.domain.commander(c,routed);
        check(routed.count==0&&nation.treasury==funds,"no recruits on the remaining land");
        seat.recruits=6;fallback.recruits=4;
        enemy.x=seat.x+12;enemy.y=seat.y;
        c.domain.siege=12;c.time=routed.inactiveUntil;
        c.domain.commander(c,routed);
        check(routed.count==0&&fallback.recruits==4&&seat.recruits==6,"siege and approaching enemy");
        c.domain.siege=-1;c.time=routed.inactiveUntil;
        c.domain.commander(c,routed);
        check(routed.origin==12&&routed.count==4&&routed.readyAt>c.time&&fallback.recruits==0&&
            seat.recruits==6&&nation.treasury==funds-8,"reform on safe ground with paid recruits");
        var patrol=c.parties.stream().filter(p->p.kind==2&&p.faction==0).findFirst().orElseThrow();
        WorldAI.defeat(c,patrol);c.time=patrol.inactiveUntil;
        WorldAI.step(c);
        check(patrol.count==0,"patrol conjured from a threatened settlement");
        fallback.recruits=3;c.time=patrol.inactiveUntil;
        WorldAI.step(c);
        check(patrol.origin==12&&patrol.count==3&&fallback.recruits==0,"ordinary patrol must draw real recruits");
    }
    private static void campaign(){
        Campaign c=fresh(143748);var w=c.war;
        var p=lord(c,0);var q=lord(c,4);
        int before=p.count,armed=w.armed(c,0);
        w.reserveExile(c,0);w.reserveExile(c,0);
        check(p.count==0&&w.armed(c,0)==armed-before,"absent company");
        c.domain.commander(c,p);check(p.count==before,"return once");
        w.clash(c,p,q,1,25);w.clash(c,p,q,1,1);
        check(w.score(0,2)==15&&w.wins(c,0)==2&&w.losses(c,2)==2&&w.nations[0].wear==7,"field score");
        c.time+=28*PER_DAY;
        check(w.wins(c,0)==0&&w.losses(c,2)==0,"expired history");
        p.camp=8;w.besieged(c,8,0);
        int wall=c.sites.get(8).wall;
        c.time+=7*PER_DAY;w.starved(c,p);w.starved(c,p);
        check(w.morale(8)==55&&c.sites.get(8).wall==wall-12,"one siege week");
        WarPlans.decide(c,2);check(w.nations[2].policy==HOLD,"capital first");
        p.camp=-1;
        w.nations[2].food=0;w.nations[2].treasury=0;
        WarPlans.decide(c,2);check(w.nations[2].policy==PEACE,"famine");
        c.sites.get(16).faction=0;
        check(WarPlans.lastTown(c,8),"last town protected");
        c.time+=32*7*PER_DAY;
        check(!WarPlans.lastTown(c,8)&&w.valid(c),"last town released");
    }
    private static void counterattack(){
        // Both of these countries already hold their primary border claim.
        for(int side:new int[]{2,6}){
            Campaign c=fresh(143748);
            int enemy=Council.rival(side),id=PREFERRED[side],goal=c.war.goal(side,enemy);
            long owned=WarRoutes.owned(c,side),home=WarRoutes.linked(c,owned,WarRoutes.capital(c,side));
            var n=c.war.nations[side];var target=c.sites.get(id);
            check((home&(1L<<goal))!=0&&target.faction==enemy&&(WarRoutes.border(c,home)&(1L<<id))!=0,"bad secondary objective "+side);
            n.food=80;n.wear=10;n.morale=75;
            target.prosperity=80;
            c.sites.get(goal).watch[0]=5;
            for(var p:c.parties)if(p.kind==NOBLE&&p.faction==side)p.count=33;
            check(WarPlans.counterTarget(c,side,id,false,15,home)>=50,"secure border stuck defending");
            WarPlans.decide(c,side);
            check((n.target==id||n.raid==id)&&c.war.goal(side,enemy)==goal&&c.war.score(side,enemy)==0,
                "command changed treaty or scored without combat "+side);
            n.food=29;check(WarPlans.counterTarget(c,side,id,false,15,home)<0,"hungry offensive");
            n.food=80;n.wear=80;check(WarPlans.counterTarget(c,side,id,false,15,home)<0,"exhausted offensive");
            n.wear=10;
            check(WarPlans.counterTarget(c,side,id,false,15,home&~(1L<<goal))<0,"cut off from primary objective");
            var invader=lord(c,Council.GENERAL[enemy]);invader.camp=goal;
            check(WarPlans.counterTarget(c,side,id,false,15,home)<0,"left primary objective surrounded");
            invader.camp=-1;
            check(c.war.peace(c,side,enemy,7),"peace");
            WarPlans.decide(c,side);
            check(WarPlans.counterTarget(c,side,id,false,15,home)<0&&n.target<0&&n.raid<0,"counterattacked through truce");
        }
    }
    private static void crossing(){
        Campaign c=fresh(143748);
        var w=c.war;
        int a=w.armed(c,1),b=w.armed(c,3);
        w.crossing(c,1,3,10,true);
        check(w.wins(c,1)==1&&w.losses(c,3)==1&&w.score(1,3)==3&&w.armed(c,1)==a&&w.armed(c,3)==b,
            "a retreat must not count losses twice");
        w.crossing(c,3,1,10,false);
        check(w.wins(c,3)==1&&w.losses(c,1)==1&&w.score(1,3)==-2,"full crossing result");
    }
    private static void orders(){
        Campaign c=fresh(143748);var w=c.war;
        w.lead(c,7,TAKE,23,7);
        var n=w.nations[3];
        check(n.general==7&&n.target==23&&n.decreeUntil>=n.muster+7,"named commander");
        var leader=lord(c,7);
        WarPlans.order(c,leader);
        check(leader.intent==Strategy.MUSTER,"assemble before marching");
        c.time+=7*PER_DAY;WarPlans.decide(c,3);
        check(WarPlans.order(c,leader)==23&&leader.intent==Strategy.STORM,"explicit order expired during muster");
        var caravan=c.parties.get(0);var raider=lord(c,5);
        caravan.good=1;caravan.freight=8;
        raider.x=caravan.x+1.25;raider.y=caravan.y;raider.intent=Strategy.RAID;
        int before=w.nations[2].food,other=w.nations[0].food;
        WorldAI.interdict(c,raider);check(caravan.freight==8,"distant caravan");
        raider.x=caravan.x;WorldAI.interdict(c,raider);WorldAI.interdict(c,raider);
        check(w.nations[2].food==before+8&&w.nations[0].food==other&&caravan.freight==0&&
            caravan.good==-1&&w.wins(c,2)==0,"cargo counted more than once");
        c=fresh(7081);w=c.war;
        w.cede(c,21,1);c.sites.get(21).protectedUntil=0;
        WarPlans.decide(c,3);n=w.nations[3];
        check(n.top[0]==21&&n.value>=35&&w.goal(3,1)==23,"reopen severed supply line");
        w.cede(c,40,7);c.sites.get(40).protectedUntil=0;
        WarPlans.decide(c,6);n=w.nations[6];
        check(n.top[0]==40&&n.value>=35&&w.goal(6,7)==40,"reopen sole border crossing");
        c=fresh(143748);c.career.realm=0;c.career.rank=5;c.career.influence=10;
        c.career.attached=c.parties.indexOf(lord(c,0));
        check(Dominion.commander(c)==1,"no command over sovereign");
        c.domain.command(c,"decree",9,0);c.domain.command(c,"decree",9,0);
        check(c.career.influence==5&&c.war.nations[0].general==1&&c.domain.armyOrder==-1,"single army decree");
        c.sites.get(16).faction=0;
        c.domain.command(c,"decree",8,0);
        check(c.career.influence==5&&!Dominion.orderBlock(c,1,8).isEmpty(),"last city needs direct participation");
    }
    private static void replay() throws ReflectiveOperationException {
        Class<?> type;
        try{type=Class.forName("com.google.gson.Gson");}
        catch(ClassNotFoundException missing){System.out.println("WAR_REPLAY skipped (no Gson)");return;}
        Object gson=type.getConstructor().newInstance();
        Method encode=type.getMethod("toJson",Object.class),decode=type.getMethod("fromJson",String.class,Class.class);
        Campaign original=fresh(90351);
        for(int i=0;i<6;i++)nextDay(original);
        Campaign restored=(Campaign)decode.invoke(gson,encode.invoke(gson,original),Campaign.class);
        check(restored.war.valid(restored),"invalid save round trip");
        for(int i=0;i<12;i++){nextDay(original);nextDay(restored);}
        check(encode.invoke(gson,original).equals(encode.invoke(gson,restored)),"save changed subsequent simulation");
        System.out.println("WAR_REPLAY identical day "+original.day());
    }
    private static void invariant(Campaign c){
        check(c.war.valid(c),"invalid war data");
        check(c.fronts.valid(c),"invalid front data");
        check(c.compact.valid(c),"invalid political data");
        check(c.roll.valid(c),"invalid muster roll");
        check(c.stories.valid(c)&&c.mission.valid(c),"invalid story or mission data");
        check(c.war.lastWeek==week(c)&&c.war.lastDay==c.day(),"missing military meeting");
        for(var p:c.parties)check(p.count>=0,"negative army");
        for(var s:c.sites){
            check(s.guards()>=0&&s.recruits>=0&&s.cash>=0,"negative settlement ledger");
            for(int quantity:s.stock)check(quantity>=0,"negative stock");
        }
        for(int a=0;a<SIDES;a++){
            if(a<CROWN&&week(c)<32)check(c.domain.lands(c,a)>0,"early elimination");
            for(int b=a;b<SIDES;b++){
                check(c.domain.hostile(a,b)==c.domain.hostile(b,a),"asymmetric war");
                check(c.war.score(a,b)==-c.war.score(b,a),"asymmetric score");
            }
        }
    }
    private static void longRun(int count,long stream){
        if(count<1)throw new IllegalArgumentException("Choose at least one campaign");
        System.out.println("WAR_SAMPLE seeds="+count+" stream="+stream+" weeks=64");
        Random seeds=new Random(stream);
        int[] events=new int[16],earliest=new int[16],latest=new int[16];
        int[][] terms=new int[4][4];
        int meetings=0,pacts=0,blocks=0,quiet=0,stopped=0,firstMeet=Integer.MAX_VALUE;
        int[] won=new int[8],lost=new int[8],opponent={2,3,0,1,5,4,7,6};
        int[] bigger=new int[8],gain=new int[8],loss=new int[8],leadDespiteLoss=new int[8],net=new int[8];
        int[] thirdParty=new int[8],aheadUnsettled=new int[8];
        int sieges=0,conquests=0,treaties=0,battles=0;
        for(int i=0;i<count;i++){
            Campaign c=fresh(seeds.nextLong());
            int observed=0,session=0,truceDays=0;
            boolean pact=false,coalition=false;
            try{
                for(int day=0;day<64*7;day++){
                    nextDay(c);invariant(c);
                    var assembly=c.compact.congress;
                    if(assembly.session(c)&&session==0)session=c.day();
                    if(assembly.pact)pact=true;
                    if(assembly.blocs.hegemon>=0)coalition=true;
                    int fighting=0;
                    for(int side=0;side<8;side++)fighting+=c.war.fighting(c,side);
                    if(fighting==0)truceDays++;
                    for(int id=0;id<events.length;id++){
                        if((observed&(1<<id))!=0||c.fronts.events[id]==null)continue;
                        observed|=1<<id;
                        int date=c.fronts.events[id].day;
                        events[id]++;
                        if(earliest[id]==0||date<earliest[id])earliest[id]=date;
                        latest[id]=Math.max(latest[id],date);
                    }
                }
            }catch(RuntimeException|AssertionError failure){
                throw new AssertionError("seed="+c.seed+" day="+c.day(),failure);
            }
            if(session>0){meetings++;firstMeet=Math.min(session,firstMeet);}
            if(pact)pacts++;
            if(coalition)blocks++;
            if(truceDays>0)quiet++;
            if(truceDays==64*7)stopped++;
            for(int front=0;front<4;front++)terms[front][c.fronts.deals[front].term]++;
            for(int side=0;side<8;side++){
                int score=c.war.score(side,opponent[side]);
                if(score>0)won[side]++;
                if(score<0)lost[side]++;
                int lands=c.domain.lands(c,side);
                if(lands>c.domain.lands(c,opponent[side]))bigger[side]++;
                if(lands>6)gain[side]++;
                if(lands<6)loss[side]++;
                if(score>0&&lands<6){
                    leadDespiteLoss[side]++;
                    if(c.domain.hostile(side,opponent[side]))aheadUnsettled[side]++;
                    boolean third=false;
                    for(int id=0;id<c.sites.size();id++)if(Realm.PLACES[id].side()==side){
                        int owner=c.sites.get(id).faction;
                        if(owner!=side&&owner!=opponent[side])third=true;
                    }
                    if(third)thirdParty[side]++;
                    if(leadDespiteLoss[side]==1)System.out.println("WAR_MARGIN seed="+c.seed+" side="+side+
                        " rival="+opponent[side]+" score="+score+" lands="+lands+" thirdParty="+third+
                        " ongoing="+c.domain.hostile(side,opponent[side]));
                }
                net[side]+=lands-6;
            }
            sieges+=c.domain.sieges;conquests+=c.domain.conquests;treaties+=c.domain.treaties;battles+=c.domain.battles;
            if(i%10==9||i+1==count)System.out.println("WAR_64_WEEKS seeds="+(i+1)+" sieges="+sieges+
                " conquests="+conquests+" treaties="+treaties+" clashes="+battles+
                " initial-front score leader="+Arrays.toString(won)+" trailing="+Arrays.toString(lost));
        }
        System.out.println("WAR_EVENTS campaigns="+Arrays.toString(events)+
            " firstDay="+Arrays.toString(earliest)+" latestFirstDay="+Arrays.toString(latest));
        System.out.println("WAR_TERMS unsignedAndTerms="+Arrays.deepToString(terms)+
            " summit="+meetings+" firstSummit="+(meetings>0?firstMeet:-1)+" pact="+pacts+" hegemon="+blocks+
            " peacefulDaysSeen="+quiet+" atPeaceEntireTime="+stopped);
        System.out.println("WAR_LANDS largerThanInitialRival="+Arrays.toString(bigger)+
            " gained="+Arrays.toString(gain)+" lost="+Arrays.toString(loss)+
            " net="+Arrays.toString(net)+" aheadDespiteLandLoss="+Arrays.toString(leadDespiteLoss)+
            " ofWhichThirdPartyOccupies="+Arrays.toString(thirdParty)+" stillAtWar="+Arrays.toString(aheadUnsettled));
    }
    public static void main(String[] args) throws ReflectiveOperationException {
        if(args.length>0){
            if(args.length>2||!args[0].startsWith("--seeds=")||args.length==2&&!args[1].startsWith("--stream="))
                throw new IllegalArgumentException("--seeds=100 [--stream=143748]");
            longRun(Integer.parseInt(args[0].substring(8)),args.length==2?Long.parseLong(args[1].substring(9)):143748L);
            return;
        }
        diplomacy();inheritance();economy();provisions();regroup();campaign();orders();crossing();counterattack();replay();
        System.out.println("WAR_COUNCIL diplomacy, supply lines, occupation, military command passed");
    }
}
