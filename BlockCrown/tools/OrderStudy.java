package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Mechanism-level audit. Start from the same five-profile driver, recording
 * decisions and actual outcomes. Compare a selective policy with the default
 * by refusing real military orders, paying for retreat and waiting them out.
 * The second experiment below is a set of isolated, fixed-budget encounters,
 * with 31 equally spaced rolls via the real campaign command.
 */
public final class OrderStudy implements WorldSeasons.Observer {
    private static final int DRAWS=Campaign.AUTO_ROLLS;
    private static final class Bucket {
        int n,probable,won,assured,hopeless,losses,noMorale,allMilitia,withoutEscort;
        int men,infantry,enemy,morale;
        double power,rival;
        void see(Campaign c,Trial trial){
            n++;
            probable+=trial.wins;
            if(trial.wins==DRAWS)assured++;
            if(trial.wins==0)hopeless++;
            men+=c.count();infantry+=c.troops[1];morale+=c.morale;
            enemy+=c.opposition();power+=trial.power;rival+=trial.rival;
            noMorale+=trial.with(c,c.count(),false,false,false);
            allMilitia+=trial.with(c,c.count(),true,true,false);
            withoutEscort+=trial.with(c,c.count(),true,false,true);
        }
        void print(String role,String type){
            System.out.printf(Locale.ROOT,
                "BUCKET policy=%s kind=%s battles=%d won=%d assured=%d hopeless=%d chances=%d trials=%d neutral=%d militia=%d alone=%d men=%d troops1=%d opponents=%d morale=%d strength=%.4f threat=%.4f lost=%d%n",
                role,type,n,won,assured,hopeless,probable,DRAWS*n,noMorale,allMilitia,withoutEscort,
                men,infantry,enemy,morale,power,rival,losses);
        }
    }
    /** Read-only decomposition for SORTIE alone. No roll is drawn or
     * inspected to decide whether to fight. Counterfactuals hold everything
     * else constant; they are not simulated campaigns. */
    private static final class Trial {
        final double risk,trained,host,hero,power,rival;
        final int wins;
        Trial(Campaign c){
            var p=c.parties.get(c.encounter);
            if(p.kind!=Dominion.SORTIE||c.defence()>=0)throw new AssertionError("Not a sortie");
            risk=(p.expedition?Career.EXPEDITION_WEIGHT:1)*Career.columnFactor(p);
            rival=c.opposition()*risk;
            host=c.career.support(c)*1.25;
            hero=(c.stories.arsenal==4?1.5:0)+(c.stories.firstStrike>0?2:0)+3+c.smithy.strength()+(c.gear.armor()-4)*.13;
            double troops=c.company.extra(c)*TroopKit.UPGRADE+Discipline.strength(c);
            for(int role=0;role<4;role++)troops+=TroopKit.command(role,false)*c.troops[role];
            trained=troops;
            power=own(c,host,trained,c.morale);
            wins=with(c,c.count(),true,false,false);
        }
        private double own(Campaign c,double allies,double own,int morale){
            return ((hero+own+allies)*(.75+morale/200.)+(c.household.travelling(3)?2:0))*(c.career.wounds>0?.91:1);
        }
        int with(Campaign c,int total,boolean morale,boolean onlyMilitia,boolean alone){
            double strength=own(c,alone?0:host,onlyMilitia?total:trained,morale?c.morale:50);
            int victories=0;
            for(int draw=0;draw<DRAWS;draw++)if(strength>=c.opposition()*Campaign.battleWeight(draw)*risk)victories++;
            return victories;
        }
    }
    private final String policy;
    private final int threshold;
    private final TreeMap<String,Bucket> counts=new TreeMap<>();
    private int rank,silver,xp,victories,people,battles,priorMajor,fieldMajor,roadMajor;
    private int refused,rejections,retreatCost,trains,trainingSilver,trainingXp,recruitSilver,volunteers,foodBill;
    private Campaign.Party declined;
    private int rewardSilver,shortwork,transactionLoss,totalMerit,meritFromOrders;
    private int preMerit;
    private boolean column,expedition;
    private Trial active;
    private Bucket band;
    private OrderStudy(String policy,int threshold){this.policy=policy;this.threshold=threshold;}
    @Override public boolean decline(Campaign c){
        // A missed order has a real cost. No roll-peeking or instant rerolls.
        if(threshold==0||new Trial(c).wins>=threshold)return false;
        var p=c.parties.get(c.encounter);
        if(p!=declined){rejections++;declined=p;}
        refused++;
        return true;
    }
    private String bucket(Campaign c,Campaign.Party p){
        if(c.career.missions<18||c.career.rank<4)return p.expedition?"first-expedition":"first-patrol";
        if(!p.expedition)return p.count>10?"large-patrol":"small-patrol";
        return p.count==18?"full-expedition":"growing-expedition";
    }
    @Override public void before(Campaign c,String verb){
        rank=c.career.rank;silver=c.gold;xp=c.xp;victories=c.victories;people=c.count();
        preMerit=c.career.merit;battles=c.roll.battles;priorMajor=c.roll.sieges;
        active=null;column=expedition=false;
        if(!verb.equals("auto"))return;
        var p=c.parties.get(c.encounter);
        column=p.kind==Dominion.SORTIE;expedition=p.expedition;
        if(column){
            active=new Trial(c);
            band=counts.computeIfAbsent(bucket(c,p),k->new Bucket());
            band.see(c,active);
        }
    }
    @Override public void after(Campaign c,String verb){
        int delta=c.gold-silver;
        switch(verb){
            case "work" -> shortwork++;
            case "hire" -> {volunteers+=c.count()-people;recruitSilver-=delta;}
            case "upgrade" -> {if(delta<0)trains++;trainingSilver-=delta;trainingXp+=xp-c.xp;}
            case "buy" -> foodBill-=delta;
            case "flee" -> retreatCost-=delta;
            case "auto" -> {
                boolean victory=c.victories>victories;
                if(c.roll.sieges>priorMajor){if(column&&expedition)roadMajor++;else fieldMajor++;}
                if(delta<0)transactionLoss-=delta;else rewardSilver+=delta;
                if(active!=null){
                    if(victory)band.won++;
                    if(active.wins==0&&victory||active.wins==DRAWS&&!victory)
                        throw new AssertionError("actual outcome outside audit interval "+policy+" "+c.day());
                    band.losses+=Math.max(0,people-c.count());
                    meritFromOrders+=c.career.merit-preMerit;
                }
                if(battles<17&&c.roll.battles!=battles){
                    if(c.seed==143748&&policy.equals("ARMY"))
                        System.out.printf(Locale.ROOT,"EARLY day=%d engagement=%d expedition=%b win=%b coin=%d men=%d merit=%d fame=%d score=%d major=%d%n",
                         c.day(),c.roll.battles,expedition,victory,c.gold,people,c.career.merit,c.renown,active==null?-1:active.wins,c.roll.sieges);
                }
            }
        }
        totalMerit+=c.career.merit-preMerit;
        if(c.career.rank>rank){
            System.out.printf(Locale.ROOT,"GRADE seed=%d policy=%s grade=%d day=%d battles=%d merit=%d fame=%d influence=%d major=%d expeditions=%d field=%d silver=%d men=%d pay=%d%n",
                c.seed,policy,c.career.rank,c.day(),c.roll.battles,c.career.merit,c.renown,c.career.influence,c.roll.sieges,roadMajor,fieldMajor,c.gold,c.count(),c.career.stipend(c));
        }
    }
    private void print(long seed){
        counts.forEach((name,b)->b.print(policy,name));
        System.out.printf(Locale.ROOT,
            "COST seed=%d policy=%s trained=%d trainingSilver=%d trainingXp=%d recruits=%d recruitingSilver=%d foodSilver=%d skippedOrders=%d refused=%d retreatSilver=%d work=%d combatIncome=%d combatLoss=%d meritCommands=%d orderMerit=%d roadMajor=%d fieldMajor=%d%n",
            seed,policy,trains,trainingSilver,trainingXp,volunteers,recruitSilver,foodBill,rejections,refused,retreatCost,shortwork,rewardSilver,transactionLoss,totalMerit,meritFromOrders,roadMajor,fieldMajor);
    }
    private static void series(int days,long[] seeds){
        for(long seed:seeds)for(String policy:new String[]{"ARMY","RAW","CAUTIOUS","RAW_CAUTIOUS","SERVICE"}){
            if(Boolean.getBoolean("seasons.selectiveOnly")&&!policy.endsWith("CAUTIOUS"))continue;
            var observer=new OrderStudy(policy,policy.endsWith("CAUTIOUS")?25:0);
            String role=policy.startsWith("RAW")?"RAW":policy.equals("SERVICE")?"SERVICE":"ARMY";
            WorldSeasons.inspect(seed,role,days,observer);
            observer.print(seed);
        }
    }
    private enum Ground { PATROL, EXPEDITION, FIELD, GATE, FLEE }
    private static void require(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    /** This fixture does not enter a real save or the progress runs. Give
     * both sides the same initial conditions in every draw. Only the town
     * defence actually calls out its local garrison; never credit it as free
     * manpower in a field fight. */
    private static Campaign encounter(Ground ground,int soldiers,int morale){
        var c=Campaign.create(143748);
        var home=Realm.PLACES[1];
        c.setFoot(home.bx(),home.bz(),true);
        c.career.rank=5;c.career.realm=0;c.renown=60;
        c.gold=1000;c.xp=300;c.sites.get(1).recruits=9;
        c.command("hire",9,0);
        c.command("upgrade",1,8);
        c.morale=morale;
        require(c.count()==12&&c.troops[1]==8,"setup "+c.message);
        if(ground==Ground.PATROL||ground==Ground.EXPEDITION){
            c.career.distinctions=1;
            c.career.skirmishes=c.career.missions=ground==Ground.PATROL?31:32;
            c.command("patrol",0,0);
            require(c.career.duty>=0,"order "+c.message);
            c.intercept(c.career.duty);
        }else{
            var leader=Dominion.lord(c,4);
            leader.x=c.x;leader.y=c.y;leader.count=soldiers;leader.camp=-1;
            if(ground==Ground.GATE){
                leader.camp=1;c.command("relieve",1,0);
            }else c.intercept(c.parties.indexOf(leader));
        }
        require(c.opposition()==soldiers&&c.career.support(c)==0&&(c.defence()==1)==(ground==Ground.GATE),
            "scenario "+ground+" "+c.message+" "+c.opposition());
        return c;
    }
    private static void fixed(Ground ground,int soldiers,int morale){
        int wins=0,lost=0,coins=0,major=0,merit=0,garrison=0,garrisonLoss=0,initial=-1,bill=0,charge=0;
        long[] rolls=new long[DRAWS];
        var input=Campaign.create(143748);
        var seen=new boolean[DRAWS];int n=0;long state=0;
        // Use each possible first draw once, paired across all contexts.
        // Subsequent draws for loot and injuries are only illustrative.
        while(n<DRAWS){
            input.random=++state;
            int r=input.next(DRAWS);
            if(!seen[r]){rolls[r]=state;seen[r]=true;n++;}
        }
        for(int roll=0;roll<DRAWS;roll++){
            var c=encounter(ground,soldiers,morale);
            int silver=c.gold,men=c.count(),guards=ground==Ground.GATE?c.sites.get(1).guards():0;
            require(initial<0||silver==initial,"setup costs changed");
            initial=silver;bill=c.wages();charge=300-c.xp;garrison=guards;
            c.random=rolls[roll];
            c.command(ground==Ground.FLEE?"flee":"auto",0,0);
            require(c.encounter<0&&c.battles==(ground==Ground.FLEE?0:1),"unavailable decision "+c.message);
            wins+=c.victories;lost+=Math.max(0,men-c.count());coins+=c.gold-silver;
            major+=c.roll.sieges;merit+=c.career.merit;
            if(guards>0)garrisonLoss+=Math.max(0,guards-c.sites.get(1).guards());
        }
        System.out.printf(Locale.ROOT,
            "PAIRED scene=%s morale=%d opponents=%d startingSilver=%d xpSpent=%d dailyWage=%d garrison=%d wins=%d cases=%d deltaSilver=%d losses=%d localLoss=%d major=%d merit=%d%n",
            ground,morale,soldiers,initial,charge,bill,garrison,wins,DRAWS,coins,lost,garrisonLoss,major,merit);
    }
    public static void main(String[] args){
        if(args.length==0||args[0].equals("paired")){
            for(int morale:new int[]{50,100})for(int n:new int[]{12,18}){
                fixed(n==12?Ground.PATROL:Ground.EXPEDITION,n,morale);
                for(var kind:new Ground[]{Ground.FIELD,Ground.GATE,Ground.FLEE})fixed(kind,n,morale);
            }
            return;
        }
        int days=Integer.parseInt(args[0]);
        require(days>=1&&days<=5000,"days");
        long[] seeds=args.length<2?new long[]{143748}:Arrays.stream(args,1,args.length).mapToLong(Long::parseLong).toArray();
        series(days,seeds);
    }
}
