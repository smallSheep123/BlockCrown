package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.Locale;
import java.util.StringJoiner;

import static cn.blockcrown.sim.Campaign.PER_DAY;

/**
 * A reproducible campaign play-through with no inventory grants, fake arrivals,
 * direct battle settlement, clock jumps, or forced promotion. Each run starts
 * from Campaign.create. Every input goes through a normal public command.
 *
 * javac --release 17 -encoding UTF-8 -sourcepath src/main/java -d .localbuild/seasons tools/WorldSeasons.java
 * java -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -Xmx104m -cp .localbuild/seasons cn.blockcrown.sim.WorldSeasons 448 all 143748 81745 42
 * Profiles can also be a comma list, e.g. service,army. Use -Dseasons.trace=true
 * for one observation per four weeks. No profile reads or writes a world file.
 */
public final class WorldSeasons {
    /** Optional observer used by OrderStudy. No hook is installed for an
     * ordinary five-profile run. A declined order must actually expire. */
    interface Observer {
        void before(Campaign c,String verb);
        void after(Campaign c,String verb);
        boolean decline(Campaign c);
        /** Return the actual J-register offer to sign, or keep the classic patrol. */
        default RoadDuty.Offer choose(Campaign c){return null;}
    }
    static void inspect(long seed,String role,int days,Observer observer){
        new WorldSeasons(seed,Profile.valueOf(role),observer).run(days);
    }
    private final Observer observer;
    private Campaign.Party declined;
    private enum Profile { IDLE,SERVICE,MERCHANT,ARMY,RAW }
    private final Profile profile;
    private final Campaign c;
    private final int[] closure,departure,advanced,lastTrade;
    private final int[] armed=new int[8],alive=new int[8],rankDay=new int[8];
    private final int[] priceMin=new int[Campaign.GOODS.length],priceMax=new int[priceMin.length];
    private final long[] prices=new long[priceMin.length];
    private int target=-1,good=-1,lot,loads,delivery,quantity,tradesMissed;
    private int hires,evaded,withdrawn,losses,joined,immobile,longest,overdue;
    private int noMoney,noSoldiers,lowMorale,quiet,lastWar,truceStart,pactDays,pacts,disputed;
    private int closed,maxClosure,allClosed,hungry,noVolunteer,marketDays;
    private int starts,freight,active,merchantDays,longestTrip,delayed;
    private long intake,cost,quotes,expectedPay,expectedWages,need,recruits,guards,stock,reserves;
    private boolean moved,treaty;
    private WorldSeasons(long seed,Profile profile,Observer observer){
        this.profile=profile;this.observer=observer;
        c=Campaign.create(seed);
        act("speed",4,0);
        closure=new int[c.sites.size()];
        departure=c.parties.stream().filter(p->p.kind==0).mapToInt(c.parties::indexOf).toArray();
        advanced=new int[departure.length];lastTrade=new int[departure.length];
        Arrays.fill(priceMin,Integer.MAX_VALUE);
        for(int i=0;i<departure.length;i++){
            advanced[i]=c.parties.get(departure[i]).departedAt;
            lastTrade[i]=c.day();
        }
        if(profile==Profile.SERVICE||profile==Profile.ARMY||profile==Profile.RAW){
            act("oath");reply();
            if(c.career.rank!=1)throw stalled("no enlistment");
        }
    }
    private AssertionError stalled(String label){
        return new AssertionError(label+" seed="+c.seed+" profile="+profile+" day="+c.day()+
            " site="+c.here+" rank="+c.career.rank+" target="+c.tracking+" duty="+c.career.duty+
            " pending="+c.roll.urgent()+" encounter="+c.encounter+" "+c.message);
    }
    private void act(String command){act(command,0,0);}
    private void act(String command,int a,int b){
        if(observer!=null)observer.before(c,command);
        c.command(command,a,b);
        if(observer!=null)observer.after(c,command);
    }
    private void reply(){
        for(int j=0;j<12;j++){
            int id=c.roll.urgent();
            if(id<0||c.encounter>=0||c.mission.active())return;
            var sheet=Council.page(c,id);
            if(sheet==null)return;
            // Prefer a signable, non-interactive response. Never grant a title
            // or fabricate a response when the displayed option is blocked.
            int pick=switch(id){case 302,306->2;case 303->3;case 350,351,352->6;default->1;};
            Stories.Option chosen=null;
            for(var row:sheet.options())
                if(row.available()&&(chosen==null||(row.packet()&31)==pick))chosen=row;
            if(chosen==null)return;
            act("council",id,chosen.packet());
            if(c.roll.urgent()==id)return;
        }
    }
    private int nearest(boolean local){
        int best=-1;double distance=Double.MAX_VALUE;
        for(int n=0;n<c.sites.size();n++){
            var s=c.sites.get(n);
            if(!TradeGuide.open(c,n)||local&&s.faction!=c.career.realm)continue;
            double d=Math.hypot(s.x-c.x,s.y-c.y);
            if(d<distance){best=n;distance=d;}
        }
        return best;
    }
    private void provision(int days){
        int amount=days*c.dailyFood()-c.cargo[0];
        if(amount>0&&c.gold>=3&&c.here>=0&&TradeGuide.open(c,c.here))act("buy",0,Math.min(100,amount));
    }
    private void visit(int site){target=site;act("visit",site,0);}
    private void tomorrow(){act("wait",Math.max(1,24-c.hour()),0);}
    private void travel(){
        if(c.here<0||!TradeGuide.open(c,c.here)){
            int n=nearest(false);if(n>=0)visit(n);else tomorrow();
            return;
        }
        if(good>=0&&lot>0){
            int before=c.cargo[good],silver=c.gold;
            act("sell",good,lot);
            int sold=before-c.cargo[good];
            intake+=c.gold-silver;lot-=sold;
            if(sold>0)delivery++;
            if(lot>0&&good>0){
                int best=-1,price=0;
                for(int i=0;i<c.sites.size();i++){
                    var s=c.sites.get(i);
                    if(i!=c.here&&TradeGuide.open(c,i)&&s.space(good)>0&&s.sell(good)>price&&s.cash>=s.sell(good)){
                        price=s.sell(good);best=i;
                    }
                }
                if(best>=0){visit(best);return;}
            }
            good=-1;lot=0;
        }
        provision(4);
        if(c.gold<40&&c.lastWork!=c.day()){act("work");return;}
        var q=TradeGuide.best(c,c.here);
        if(q==null){tradesMissed++;tomorrow();return;}
        int before=c.cargo[q.good()],silver=c.gold;
        act("buy",q.good(),q.quantity());
        good=q.good();lot=c.cargo[good]-before;
        if(lot<=0){tomorrow();return;}
        loads++;quantity+=lot;cost+=silver-c.gold;quotes+=q.profit();
        visit(q.end());
    }
    private void serve(){
        reply();
        if(c.career.attached>=0||c.career.join>=0){act("pause");return;}
        if(c.career.appointment(c)>=0){act("attach");if(!c.paused)return;}
        tomorrow();
    }
    private void patrol(){
        reply();
        if(c.company.prisoners>0)act("pardon");
        if(c.domain.siege>=0){act("lift");if(c.domain.siege>=0)tomorrow();return;}
        if(c.career.duty>=0&&c.parties.get(c.career.duty).count>0){
            if(c.parties.get(c.career.duty)==declined){
                if(!Boolean.getBoolean("seasons.waitAtContact")&&
                    (c.here<0||c.sites.get(c.here).faction!=c.career.realm||!TradeGuide.open(c,c.here))){
                    int site=nearest(true);
                    if(site>=0){visit(site);return;}
                }
                tomorrow();
            }else act("patrol");
            return;
        }
        if(observer!=null&&c.career.roads.carrying()){
            var d=c.career.roads;
            if(c.here!=d.destination()&&TradeGuide.open(c,d.destination())){
                visit(d.destination());
                if(!c.paused||c.encounter>=0||c.here==d.destination())return;
            }
            // Walk to the actual destination. A failed handover does not
            // invent bread, an alternate sale or a return to the home town.
            if(d.carrying()){
                var receipt=d.receipt(c,false);
                if(!receipt.available())receipt=d.receipt(c,true);
                if(receipt.available())act("road",receipt.mode(),receipt.token());
                else tomorrow();
            }
            return;
        }
        if(c.here<0||c.sites.get(c.here).faction!=c.career.realm||!TradeGuide.open(c,c.here)){
            int n=nearest(true);
            if(n>=0)visit(n);else if(c.career.appointment(c)>=0)act("attach");else tomorrow();
            return;
        }
        if(c.count()<9&&c.gold>=40){
            int before=c.count();
            act("hire",Math.min(12-before,Math.max(1,(c.gold-45)/Math.max(1,c.hirePrice()))),0);
            hires+=c.count()-before;
        }
        if(profile!=Profile.RAW&&c.troops[0]>0&&c.xp>=8&&c.gold>=75&&c.troops[1]<8)act("upgrade",1,1);
        provision(5);
        if(c.count()<6||c.foodDays()<1){
            if(c.lastWork!=c.day())act("work");else tomorrow();
            return;
        }
        if(c.career.lastDuty==c.day()){tomorrow();return;}
        var ticket=observer==null?null:observer.choose(c);
        if(ticket==null)act("patrol");
        else {
            if(!ticket.available())throw stalled("quoted a locked commission");
            act("road",ticket.mode(),ticket.token());
            if(c.career.duty<0)throw stalled("quote was not honoured");
        }
        if(c.paused)tomorrow();
    }
    private void decide(){
        if(c.mission.active())throw stalled("interactive scene");
        if(c.encounter>=0){
            var enemy=c.parties.get(c.encounter);
            boolean skip=observer!=null&&enemy.kind==Dominion.SORTIE&&observer.decline(c);
            if(skip)declined=enemy;
            if(skip||profile==Profile.IDLE||profile==Profile.MERCHANT||
                (profile==Profile.ARMY||profile==Profile.RAW)&&enemy.kind==Dominion.NOBLE&&enemy.count>c.count()&&c.domain.siege<0){
                evaded++;act("flee");
            }else{
                int men=c.count(),wins=c.victories;
                act("auto");
                if(c.victories==wins)losses++;
                withdrawn+=Math.max(0,men-c.count()); // Includes wounds, captivity and deaths.
            }
            return;
        }
        if(c.waitUntil>=0||!c.path.isEmpty()||c.tracking>=0){act("pause");return;}
        if(profile==Profile.MERCHANT&&target>=0&&c.here!=target&&TradeGuide.open(c,target)){
            visit(target);if(!c.paused)return;
        }
        target=-1;
        switch(profile){
            case IDLE -> act("wait",24,0);
            case MERCHANT -> travel();
            case SERVICE -> serve();
            case ARMY,RAW -> patrol();
        }
    }
    private void sample(){
        int day=c.day()-1,wars=0,open=0;
        for(int side=0;side<8;side++){
            if(c.war.fighting(c,side)>0){armed[side]++;wars++;}
            if(c.domain.lands(c,side)>0)alive[side]++;
        }
        if(wars==0)quiet++;else lastWar=day;
        if(c.compact.finalPeace()){
            if(!treaty){pacts++;if(truceStart==0)truceStart=day;}
            treaty=true;pactDays++;
        }else treaty=false;
        disputed=0;
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            if(c.compact.congress.legal(i)!=s.faction)disputed++;
            if(FortSupply.sealed(c,i)){closed++;maxClosure=Math.max(maxClosure,++closure[i]);}
            else{closure[i]=0;open++;}
            if(s.stock[0]==0)hungry++;
            if(s.recruits==0)noVolunteer++;
            for(int n=0;n<prices.length;n++){
                int price=s.buy(n);
                prices[n]+=price;priceMin[n]=Math.min(priceMin[n],price);priceMax[n]=Math.max(priceMax[n],price);
            }
            recruits+=s.recruits;guards+=s.guards();stock+=s.stock[0];reserves+=s.cash;marketDays++;
        }
        if(open==0)allClosed++;
        for(int i=0;i<departure.length;i++){
            merchantDays++;
            var p=c.parties.get(departure[i]);
            if(p.count>0){
                int duration=c.day()-lastTrade[i];
                active++;
                if(duration>=7)delayed++;
                longestTrip=Math.max(longestTrip,duration);
            }
        }
        if(c.gold==0)noMoney++;
        if(c.count()==0)noSoldiers++;
        if(c.morale<25)lowMorale++;
        var k=c.career;
        if(k.attached>=0){
            joined++;
            if(!moved)longest=Math.max(longest,++immobile);else immobile=0;
        }else immobile=0;
        moved=false;
        if(rankDay[k.rank]==0)rankDay[k.rank]=day;
        if(k.rank>0&&k.rank<5&&c.roll.eligible(c))overdue++;
        if(Boolean.getBoolean("seasons.trace")&&day%28==0)
            System.out.printf(Locale.ROOT,"DAY %d %s %d rank=%d credit=%d battles=%d major=%d victories=%d men=%d cash=%d bread=%d nationsAtWar=%d treaty=%b%n",
                c.seed,profile,day,k.rank,k.merit,c.battles,c.roll.sieges,c.victories,c.count(),c.gold,c.cargo[0],wars,treaty);
    }
    private void step(){
        int time=c.time;
        double x=c.x,y=c.y;
        // Budget due just before midnight. Paid amounts may differ after
        // shortages, changes of office or wages settled during the turn.
        if(time%PER_DAY==PER_DAY-1&&c.fraction+c.speed>=5){
            expectedWages+=c.wages();expectedPay+=c.career.stipend(c);need+=c.dailyFood();
        }
        c.tick();
        if(c.time==time)return;
        if(c.career.attached>=0&&(x!=c.x||y!=c.y))moved=true;
        for(int i=0;i<departure.length;i++){
            var p=c.parties.get(departure[i]);
            if(p.departedAt!=advanced[i]){
                advanced[i]=p.departedAt;lastTrade[i]=c.day();starts++;
                if(p.freight>0)freight++;
            }
        }
        if(c.time%PER_DAY==0)sample();
    }
    private String mean(long count){return String.format(Locale.ROOT,"%.2f",(double)count/marketDays);}
    private static String vector(int[] a){return Arrays.toString(a).replace(" ","");}
    private void run(int days){
        long start=System.nanoTime();
        int end=c.time+days*PER_DAY,n=0;
        while(c.time<end){
            if(c.paused||c.encounter>=0){
                if(++n>10)throw stalled("commands exhausted");
                decide();
            }else{n=0;step();}
        }
        int[] lands=new int[8];for(int i=0;i<8;i++)lands[i]=c.domain.lands(c,i);
        StringJoiner averages=new StringJoiner(",","[","]");
        for(long value:prices)averages.add(mean(value));
        // Cash flow below is cash from resale less purchases for trade.
        // Provisions, lost cargo, wages and unsold goods are not converted to a hypothetical profit.
        System.out.println("SEASON seed="+c.seed+" profile="+profile+" days="+days+
            " rank="+c.career.rank+" rankDay="+vector(rankDay)+" merit="+c.career.merit+" fame="+c.renown+
            " eligibleDays="+overdue+" attached="+joined+" longestStill="+longest+" orders="+c.career.skirmishes+
            " completed="+c.career.missions+" battles="+c.battles+" victories="+c.victories+" defeats="+losses+
            " evaded="+evaded+" campaigns="+c.roll.sieges+" unavailable="+withdrawn+" hired="+hires+" men="+c.count()+
            " cash="+c.gold+" stipendDue="+expectedPay+" wagesDue="+expectedWages+" rationsDue="+need+
            " noMoneyDays="+noMoney+" lowMoraleDays="+lowMorale+" aloneDays="+noSoldiers+
            " loads="+loads+" deliveries="+delivery+" units="+quantity+" noTrade="+tradesMissed+
            " quotedSpread="+quotes+" paid="+cost+" received="+intake+" tradeCashFlow="+(intake-cost)+
            " marketDays="+marketDays+" sealed="+closed+" longestClosure="+maxClosure+" allClosedDays="+allClosed+
            " noBread="+hungry+" noRecruits="+noVolunteer+" meanBread="+mean(stock)+" meanCash="+mean(reserves)+
            " meanRecruits="+mean(recruits)+" meanGarrison="+mean(guards)+" meanAsk="+averages+
            " lowAsk="+vector(priceMin)+" highAsk="+vector(priceMax)+" merchantDays="+merchantDays+
            " activeMerchantDays="+active+" staleMerchantDays="+delayed+" maxTrip="+longestTrip+
            " departures="+starts+" withCargo="+freight+" warDays="+vector(armed)+" landDays="+vector(alive)+
            " lands="+vector(lands)+" warClashes="+c.domain.battles+" sieges="+c.domain.sieges+
            " captures="+c.domain.conquests+" treaties="+c.domain.treaties+" quiet="+quiet+" lastWar="+lastWar+
            " firstPact="+truceStart+" pacts="+pacts+" pactDays="+pactDays+" claims="+disputed+
            " world="+c.compact.congress.ending.world()+" millis="+(System.nanoTime()-start)/1_000_000);
    }
    public static void main(String[] args){
        int days=args.length<1?56:Integer.parseInt(args[0]);
        if(days<1||days>5000)throw new IllegalArgumentException("1..5000 days");
        Profile[] roles=args.length<2||args[1].equalsIgnoreCase("all")?Profile.values():
            Arrays.stream(args[1].split(",")).map(s->Profile.valueOf(s.toUpperCase(Locale.ROOT))).toArray(Profile[]::new);
        long[] seeds=args.length<3?new long[]{143748}:Arrays.stream(args,2,args.length).mapToLong(Long::parseLong).toArray();
        for(long seed:seeds)for(Profile role:roles)new WorldSeasons(seed,role,null).run(days);
    }
}
