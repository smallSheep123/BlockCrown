package cn.blockcrown.sim;

import java.util.Arrays;

import static cn.blockcrown.sim.RoadDuty.*;

/** Play ordinary WorldSeasons campaigns. Only the selection on the J page
 * varies. No direct mutations, calendar jumps, future battle rolls or free food. */
public final class CommissionStudy implements WorldSeasons.Observer {
    private enum Policy { LOCAL_ONLY, FRONT_FIRST, SUPPLY_FIRST, FIELD, RAW_FIELD }
    private final Policy policy;
    private Campaign state;
    private int choices,early,earlyFront,earlyGrain,both,promoted,generalMerit,generalOrders;
    private int foodSpent,training,recruiting,recruited,trained,bought,coins,beforeBread,store,beforeWages;
    private int rank,merit,people,victories,town,kind,tag,duty,nerve,battles;
    private int delivered,rescued,declined,credit,restored,received,frontWins,frontLosses,earlyWins,earlyLosses;
    private int unfit,forced,recoveryCredit,firstExpeditions,firstBase,entered;
    private boolean ours,earlyBattle,expedition;
    private final int[] taken=new int[4];
    private CommissionStudy(Policy p){policy=p;}
    @Override public boolean decline(Campaign c){return false;}
    @Override public Offer choose(Campaign c){
        var d=c.career.roads;
        if(!RoadDuty.choices(c)||!d.offer(c,LOCAL).available())return null;
        var front=d.offer(c,FRONT);
        var grain=d.offer(c,GRAIN);
        if(!front.available()&&!grain.available())return null;
        choices++;
        if(c.career.skirmishes<18){
            early++;
            if(front.available())earlyFront++;
            if(grain.available())earlyGrain++;
            if(front.available()&&grain.available())both++;
        }
        // This is an estimate made at the desk. A wounded player, a night
        // without pay or an ambush on the way may change the actual contest.
        return switch(policy){
            case LOCAL_ONLY -> d.offer(c,LOCAL);
            case FRONT_FIRST -> front.available()?front:d.offer(c,LOCAL);
            case SUPPLY_FIRST -> grain.available()?grain:d.offer(c,LOCAL);
            case FIELD,RAW_FIELD -> front.available()&&RoadDuty.own(c)>=1.07*RoadDuty.enemy(front)?front:
                grain.available()?grain:d.offer(c,LOCAL);
        };
    }
    @Override public void before(Campaign c,String command){
        state=c;
        var k=c.career;
        var d=k.roads;
        duty=k.duty;
        rank=k.rank;merit=k.merit;
        coins=c.gold;people=c.count();beforeBread=c.cargo[0];beforeWages=c.wages();
        battles=c.roll.battles;victories=c.victories;
        tag=k.skirmishes;kind=d.phase();town=d.destination();
        if(d.carrying()){store=c.sites.get(town).stock[0];nerve=c.war.morale(town);}
        ours=command.equals("auto")&&c.encounter==duty&&duty>=0;
        if(ours){
            var enemy=c.parties.get(c.encounter);
            earlyBattle=tag<=18;
            expedition=enemy.expedition;
            if(earlyBattle)firstBase+=Career.baseMerit(c,enemy);
        }
    }
    @Override public void after(Campaign c,String command){
        var k=c.career;
        var d=k.roads;
        if(command.equals("hire")){recruited+=c.count()-people;recruiting+=coins-c.gold;}
        if(command.equals("buy")){bought+=c.cargo[0]-beforeBread;foodSpent+=coins-c.gold;}
        if(command.equals("upgrade")&&c.gold<coins){trained++;training+=coins-c.gold;}
        if(k.skirmishes>tag){
            int mode=d.phase()==0?LOCAL:d.phase();
            taken[mode]++;
            if(command.equals("road")&&beforeBread!=c.cargo[0])throw new AssertionError("premature delivery");
            if(command.equals("patrol"))forced++;
        }
        if(command.equals("road")&&(kind==DELIVER||kind==SALVAGE)){
            int delta=c.sites.get(town).stock[0]-store;
            if(delta==0)declined++;
            else{
                if(delta!=LOAVES||c.cargo[0]!=beforeBread-LOAVES||c.gold!=coins||c.wages()!=beforeWages||
                   k.merit<merit||d.carrying())throw new AssertionError("invalid receipt "+c.message);
                delivered++;received+=delta;credit+=k.merit-merit;
                restored+=c.war.morale(town)-nerve;
                if(kind==SALVAGE){rescued++;recoveryCredit+=k.merit-merit;}
            }
        }
        if(ours){
            boolean win=c.victories>victories;
            if(c.roll.battles==battles)throw new AssertionError("unrecorded service encounter");
            entered++;
            if(earlyBattle){
                if(win)earlyWins++;else earlyLosses++;
                if(expedition)firstExpeditions++;
            }
            if(kind==FRONT){if(win)frontWins++;else frontLosses++;}
            unfit+=Math.max(0,people-c.count());
        }
        if(promoted==0&&rank<5&&k.rank>=5){
            promoted=c.day();generalMerit=k.merit;generalOrders=k.skirmishes;
        }
    }
    private static final String COLUMNS="seed policy days generalDay generalMerit generalOrders first18Choices first18Front first18Supply first18Both first18Won first18Lost first18Expeditions first18Base choices automatic local front supply orderBattles frontWon frontLost deliveries recoveries refused breadToMarket moraleGained deliveryCredit recoveryCredit unfit boughtBread foodBill recruits recruitingCost trained trainingCost cash rank merit";
    private void report(long seed,int days){
        var k=state.career;
        if(delivered+declined>taken[GRAIN]||early>18||entered>k.skirmishes)
            throw new AssertionError("command accounting");
        System.out.print("ROUTE\t"+seed+"\t"+policy+"\t"+days);
        for(int value:new int[]{promoted,generalMerit,generalOrders,early,earlyFront,earlyGrain,both,
            earlyWins,earlyLosses,firstExpeditions,firstBase,choices,forced,taken[LOCAL],taken[FRONT],taken[GRAIN],
            entered,frontWins,frontLosses,delivered,rescued,declined,received,restored,credit,recoveryCredit,
            unfit,bought,foodSpent,recruited,recruiting,trained,training,state.gold,k.rank,k.merit}){
            System.out.print("\t"+value);
        }
        System.out.println();
    }
    public static void main(String[] args){
        int days=args.length==0?42:Integer.parseInt(args[0]);
        if(days<1||days>5000)throw new IllegalArgumentException("days");
        long[] seeds=args.length<2?new long[]{143748,81745,42,832457,143749}:
            Arrays.stream(args,1,args.length).mapToLong(Long::parseLong).toArray();
        System.out.println("ROUTE\t"+COLUMNS.replace(" ","\t"));
        for(long seed:seeds)for(Policy p:Policy.values()){
            var study=new CommissionStudy(p);
            WorldSeasons.inspect(seed,p==Policy.RAW_FIELD?"RAW":"ARMY",days,study);
            study.report(seed,days);
        }
    }
}
