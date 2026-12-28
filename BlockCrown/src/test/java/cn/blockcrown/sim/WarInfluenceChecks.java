package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.function.Supplier;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Compare two campaigns at the same instant. Fixtures specify the opening
 * situation only. From the fork onward both clocks, all orders, and the
 * expiry of unattended decisions go through the actual campaign. */
public final class WarInfluenceChecks {
    private WarInfluenceChecks(){}
    private static Object gson;
    private static Method encode,decode;
    private static int continuations;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    private static void codec() throws ReflectiveOperationException {
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            encode=type.getMethod("toJson",Object.class);
            decode=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException noGson){
            System.out.println("WAR_INFLUENCE_REPLAY skipped (no Gson)");
        }
    }
    private static String save(Campaign c){
        try{return (String)encode.invoke(gson,c);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign restore(Campaign c){
        try{
            Campaign copy=(Campaign)decode.invoke(gson,save(c),Campaign.class);
            check(copy.war.valid(copy)&&copy.fronts.valid(copy)&&copy.compact.valid(copy)&&copy.roll.valid(copy),
                "invalid restored state");
            check(save(copy).equals(save(c)),"save changed during restoration");
            return copy;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private record Fork(Campaign idle,Campaign act){}
    private static Fork pair(Supplier<Campaign> setup){
        Campaign idle=setup.get(),act=setup.get();
        check(idle.seed==act.seed&&idle.time==act.time&&idle.random==act.random,"different starting clocks");
        if(gson!=null)check(save(idle).equals(save(act)),"different starting states");
        return new Fork(idle,act);
    }
    private static void waitHours(Campaign c,int hours){
        int start=c.time;
        c.command("wait",hours,0);
        for(int i=0;!c.paused&&i<1000;i++)c.tick();
        check(c.encounter<0&&c.paused&&c.time==start+hours*PER_HOUR,
            "unplanned interruption on day "+c.day()+" / "+c.message);
        check(c.war.lastWeek==WarCouncil.week(c)&&c.war.lastDay==c.day(),"clock skipped a council");
    }
    private static void days(Campaign c,int days){
        for(int i=0;i<days;i++)waitHours(c,24);
    }
    /** An uninterrupted run must match reloading while the decision is
     * pending or the army is still assembling, including RNG and all paths. */
    private static void advance(Campaign c,int days){
        Campaign loaded=gson==null?null:restore(c);
        days(c,days);
        if(loaded!=null){
            days(loaded,days);
            check(save(c).equals(save(loaded)),"reload altered day "+c.day()+" seed "+c.seed);
            continuations++;
        }
    }
    private static Campaign world(long seed,int site){
        Campaign c=Campaign.create(seed);
        c.command("speed",4,0);
        if(c.here!=site){
            var p=Realm.PLACES[site];
            c.setFoot(p.bx(),p.bz(),true);
        }
        check(c.here==site&&c.career.rank==0,"opening position");
        return c;
    }
    private static int choose(Campaign c,int page,int action){
        var sheet=Council.page(c,page);
        check(sheet!=null,"missing council page "+page);
        for(var o:sheet.options())if((o.packet()&31)==action){
            check(o.available(),"unavailable "+page+"/"+action+" / "+o.blocked());
            c.command("council",page,o.packet());
            return o.packet();
        }
        throw new AssertionError("missing action "+page+"/"+action);
    }
    private static void grain(){
        var paths=pair(()->{
            Campaign c=world(143748,24);
            c.war.nations[4].food=20;
            waitHours(c,1);
            check(c.fronts.active(C2),"no food appeal");
            int bread=FrontActions.batch(c,0)*2;
            int need=bread+7*c.dailyFood()-c.cargo[0],stock=c.sites.get(24).stock[0],coins=c.gold;
            c.command("buy",0,need);
            check(c.sites.get(24).stock[0]==stock-need&&c.gold<coins&&c.cargo[0]==bread+7*c.dailyFood(),
                "food must come out of the keep's market");
            int start=c.time;
            c.command("visit",28,0);
            for(int i=0;!c.paused&&i<1200;i++)c.tick();
            check(c.here==28&&c.time>start&&c.encounter<0&&c.fronts.active(C2),"supply convoy never reached the post");
            return c;
        });
        var a=paths.idle;var b=paths.act;
        int bread=FrontActions.batch(b,0),cash=b.gold,rep=b.renown;
        int ticket=choose(b,BASE+C2,1);
        b.command("council",BASE+C2,ticket);
        check(b.fronts.batches==1&&b.cargo[0]==a.cargo[0]-bread,"duplicate shipment");
        choose(b,BASE+C2,1);
        check(!b.fronts.active(C2)&&b.fronts.batches==2&&b.cargo[0]==a.cargo[0]-bread*2&&
            b.war.nations[4].food==a.war.nations[4].food+10&&b.gold==cash&&b.renown==rep+6,
            "two paid-for loads did not reach the public stores");
        check(a.random==b.random&&a.career.rank==0&&b.career.rank==0,"unexpected rank or random change");
        advance(a,7);advance(b,7);
        var hungry=a.war.nations[4];var supplied=b.war.nations[4];
        check(a.fronts.events[C2].result==9&&b.fronts.events[C2].result==1&&
            hungry.wear==supplied.wear+8&&supplied.food==hungry.food+10,"supplies did not avert rationing");
        System.out.printf("INFLUENCE_GRAIN d%d food=%d/%d wear=%d/%d cargoSpent=%d%n",
            b.day(),hungry.food,supplied.food,hungry.wear,supplied.wear,bread*2);
    }
    private static void hearing(){
        var paths=pair(()->{
            Campaign c=world(7081,28);
            // Both versions already possess the same evidence, and neither
            // character has enough rank to propose a treaty. Only filing differs.
            c.compact.testimony(c,2);
            c.war.nations[4].wear=c.war.nations[5].wear=64;
            c.cargo[0]=40;
            waitHours(c,1);
            check(c.fronts.active(C4)&&c.domain.hostile(4,5),"hearing did not open");
            return c;
        });
        var a=paths.idle;var b=paths.act;
        int old=b.domain.treaties,standing=b.war.relation(4,5);
        int ticket=choose(b,BASE+C4,4);
        check(b.fronts.deals[2].delivered&&!a.fronts.deals[2].delivered&&
            b.domain.treaties==old&&b.domain.hostile(4,5)&&b.random==a.random,"evidence signed a treaty too soon");
        advance(a,7);advance(b,7);
        check(a.fronts.deals[2].term==2&&b.fronts.deals[2].term==1,"evidence did not change the terms");
        check(a.war.ownerOfRevenue(a,29)==5&&b.war.ownerOfRevenue(b,29)==4&&
            b.war.nations[4].buyer==5&&b.war.nations[4].cargo==5&&b.war.relation(4,5)==standing+25,
            "the two agreements did not change mine rents and deliveries");
        int expires=b.day()+112;
        b.command("council",BASE+C4,ticket);
        for(Campaign c:new Campaign[]{a,b}){
            check(c.war.truce(4,5)==expires&&!c.domain.hostile(4,5)&&!c.domain.hostile(5,4)&&
                c.domain.treaties==old+1&&!c.war.declare(c,5,4),"truce or duplicate signing");
            advance(c,7);
            check(c.war.truce(4,5)==expires&&!c.domain.hostile(4,5)&&c.domain.treaties==old+1,
                "diplomacy changed a protected truce");
        }
        System.out.printf("INFLUENCE_TERMS d%d treaty=2/1 mine=5/4 truceUntil=%d%n",b.day(),expires);
    }
    private static Campaign officer(){
        Campaign c=world(143748,1);
        c.career.realm=0;c.career.rank=5;c.career.merit=90;c.career.influence=15;
        c.renown=40;c.gold=760;c.cargo[0]=45;
        waitHours(c,1);
        return c;
    }
    private static void orders(){
        var paths=pair(WarInfluenceChecks::officer);
        var a=paths.idle;var b=paths.act;
        int hero=Dominion.commander(b),target=-1;
        var passive=a.war.nations[0];
        for(int candidate:new int[]{2,9,8})if(candidate!=passive.target&&candidate!=passive.raid&&
            Dominion.orderBlock(b,hero,candidate).isEmpty()){target=candidate;break;}
        check(hero==1&&target>=0,"no legal alternative objective");
        int cost=b.career.influence;
        b.command("decree",target,0);b.command("decree",target,0);
        var ordered=b.war.nations[0];
        check(ordered.target==target&&ordered.general==hero&&ordered.muster==b.day()+7&&
            b.career.influence==cost-5&&a.career.influence==cost&&b.random==a.random,"order, cost or assembly time");
        int was=passive.target;
        advance(a,7);advance(b,7);
        boolean march=false;
        for(int hour=0;hour<48;hour++){
            var p=lord(b,hero);var other=lord(a,hero);
            if((p.intent==Strategy.STORM&&p.destination==target||p.camp==target)&&
                (p.x!=other.x||p.y!=other.y)&&(other.destination!=target&&other.camp!=target)){
                march=true;break;
            }
            waitHours(a,1);waitHours(b,1);
        }
        check(march,"the field company never followed the alternative order");
        int first=lord(a,hero).destination,second=lord(b,hero).destination;
        advance(a,1);advance(b,1);
        check(a.sites.get(target).faction!=0&&b.sites.get(target).faction==0&&b.sites.get(target).guards()>0,
            "the order did not result in a different occupied and garrisoned village");
        System.out.printf("INFLUENCE_COMMAND d%d commander=%d target=%d/%d destination=%d/%d owner=%d/%d score=%d/%d%n",
            b.day(),hero,was,target,first,second,a.sites.get(target).faction,b.sites.get(target).faction,
            a.war.score(0,2),b.war.score(0,2));
    }
    private static void succession(){
        var paths=pair(()->{
            Campaign c=officer();
            c.compact.decrees.support|=1;
            c.morale=75;
            c.war.points(0,2,13);
            c.war.nations[2].wear=53;
            check(c.war.pause(c,0,2,5),"no hearing to inherit");
            return c;
        });
        var a=paths.idle;var b=paths.act;
        int lands=a.domain.lands(a,0),score=a.war.score(0,2),expiry=a.war.truce(0,2),pacts=a.domain.treaties;
        int[] oldTroops=a.troops.clone();
        int token=choose(b,Decrees.FOUND,3);
        b.command("council",Decrees.FOUND,token);
        check(a.career.rank==5&&b.career.rank==7&&b.career.realm==CROWN&&b.domain.lands(b,0)==0&&
            b.domain.lands(b,CROWN)==lands&&Arrays.equals(oldTroops,b.troops),"succession changed army or land count");
        check(b.war.suspended(CROWN,2)&&b.war.truce(CROWN,2)==expiry&&b.war.score(CROWN,2)==score&&
            !b.war.suspended(0,2)&&b.war.truce(0,2)==0&&b.domain.treaties==pacts,"inherited hearing reset");
        check(lord(b,1).faction==CROWN&&lord(a,1).faction==0&&b.compact.absent(b,0),"wrong leader");
        advance(a,4);advance(b,4);
        check(!a.domain.hostile(0,2)&&!b.domain.hostile(CROWN,2),"hearing cut short");
        advance(a,1);advance(b,1);
        check(a.domain.hostile(0,2)&&!a.domain.hostile(CROWN,2)&&b.domain.hostile(CROWN,2)&&
            !b.domain.hostile(0,2)&&b.war.score(CROWN,2)==score,"war resumed under the wrong crown");
        int silver=b.gold,prestige=b.career.influence;
        b.command("treaty",2,0);b.command("treaty",2,0);
        check(b.domain.hostile(CROWN,2)&&b.gold==silver&&b.domain.treaties==pacts,"old payment bypassed hearing");
        choose(b,Relations.DRAFT+2,PeaceTerms.HEARING);
        check((b.fronts.active(A4)||b.fronts.requested(0))&&b.domain.hostile(CROWN,2)&&b.gold==silver,"petition signed without a hearing");
        for(int i=0;i<14&&!b.fronts.active(A4);i++){advance(a,1);advance(b,1);}
        check(b.fronts.active(A4)&&b.domain.hostile(CROWN,2),"hearing did not convene");
        silver=b.gold;prestige=b.career.influence;pacts=b.domain.treaties;
        int hall=b.fronts.deals[0].meeting(b,0);
        b.setFoot(Realm.PLACES[hall].bx(),Realm.PLACES[hall].bz(),true);
        choose(b,BASE+A4,1);
        int acceptance=b.fronts.deals[0].acceptance(b,0,1,false);
        int aid=Math.max(1,(53-acceptance)/4);
        check(aid<=5,"opposing council refused even five instalments "+acceptance);
        for(int unit=0;unit<aid;unit++)choose(b,BASE+A4,7);
        choose(b,BASE+A4,9);
        b.command("decree",8,0);
        check(b.gold==silver-aid*S&&b.domain.treaties==pacts+1&&b.war.truce(CROWN,2)>=b.day()+112&&
            !b.domain.hostile(CROWN,2)&&b.career.influence==prestige&&b.domain.armyOrder<0,"peace and order lock");
        advance(a,3);advance(b,3);
        check(a.domain.hostile(0,2)&&!b.domain.hostile(0,2)&&!b.domain.hostile(CROWN,2)&&
            b.domain.lands(b,0)==0,"post-hearing mismatch old="+a.domain.hostile(0,2)+" successor="+b.domain.hostile(CROWN,2)+" ghost="+b.domain.hostile(0,2)+" lands="+b.domain.lands(b,0)+" terms="+a.fronts.deals[0].term+"/"+b.fronts.deals[0].term);
        System.out.printf("INFLUENCE_CROWN d%d land=%d score=%d hearingUntil=%d treatyUntil=%d%n",
            b.day(),lands,score,expiry,b.war.truce(CROWN,2));
    }
    private static void unattended(){
        Campaign c=world(7081,0);
        c.gold=500;c.cargo[0]=c.capacity();
        days(c,7);
        check(c.fronts.active(A1)&&c.war.lastWeek==2,"missed first window");
        advance(c,14);
        check(c.fronts.events[A1].choice==0&&c.fronts.events[A1].result==5&&c.war.lastWeek==4,
            "no unattended decision");
        check(c.domain.sieges>0&&c.domain.conquests>0&&c.domain.battles>0,"armies waiting for player");
        System.out.printf("INFLUENCE_IDLE d%d meetings=%d sieges=%d captures=%d clashes=%d%n",
            c.day(),c.war.lastWeek,c.domain.sieges,c.domain.conquests,c.domain.battles);
    }
    public static void main(String[] args)throws Exception{
        codec();
        grain();hearing();orders();succession();unattended();
        System.out.println("WAR_INFLUENCE_OK forks=4 continuations="+continuations);
    }
}
