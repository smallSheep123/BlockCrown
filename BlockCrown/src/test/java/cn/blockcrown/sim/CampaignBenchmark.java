package cn.blockcrown.sim;

import java.util.Locale;

/** Deterministic long-run measurements, not a benchmark of the graphics or server tick loop. */
public final class CampaignBenchmark {
    static final long[] SEEDS={3L,101L,-45190L,81745L,20261227L};
    private static final int DAYS=100;

    private static final class Stats {
        int profitableDays,recruitDays,noMarginStreak,longestDrought;
        int minMargin=Integer.MAX_VALUE,totalMargin,deliveries,saturated,slots;
        long nanos,worstDayNanos;
        int[] lastPort=new int[4];
        void observe(Campaign c) {
            int best=Integer.MIN_VALUE, applicants=0;
            for(Campaign.Site s:c.sites) {
                applicants+=s.recruits;
                for(int g=0;g<Campaign.GOODS.length;g++) {
                    if(s.stock[g]<0 || s.cash<0 || s.recruits<0) throw new AssertionError("negative market");
                    slots++;
                    if(s.stock[g]==0 || s.space(g)==0) saturated++;
                    if(s.stock[g]<10) continue;
                    int cost=0;
                    for(int i=0;i<10;i++) cost+=s.price(g,s.stock[g]-i,true);
                    if(cost>200) continue;
                    for(Campaign.Site t:c.sites) {
                        if(s==t || t.space(g)<10) continue;
                        int revenue=0;
                        for(int i=0;i<10;i++) revenue+=t.price(g,t.stock[g]+i,false);
                        if(revenue<=t.cash) best=Math.max(best,revenue-cost);
                    }
                }
            }
            if(best>0) { profitableDays++; noMarginStreak=0; }
            else longestDrought=Math.max(longestDrought,++noMarginStreak);
            if(applicants>0) recruitDays++;
            minMargin=Math.min(minMargin,best);
            totalMargin+=Math.max(best,0);
        }
    }
    private static Stats sample(long seed,int speed) {
        Campaign c=Campaign.create(seed);
        c.time=0;
        c.command("speed",speed,0);
        Stats s=new Stats();
        for (int i=0;i<4;i++) s.lastPort[i]=c.parties.get(i).origin;
        for(int day=1;day<=DAYS;day++) {
            // Continuous demand for one volunteer per settlement checks replenishment, not just presence.
            for(Campaign.Site site:c.sites) if(site.recruits>0) site.recruits--;
            c.command("wait",24,0);
            long start=System.nanoTime();
            for(int ticks=0;ticks<1200 && !c.paused;ticks++) {
                c.tick();
                for(int i=0;i<4;i++) {
                    Campaign.Party merchant=c.parties.get(i);
                    if(merchant.origin!=s.lastPort[i]) {
                        s.deliveries++;
                        s.lastPort[i]=merchant.origin;
                    }
                }
            }
            long elapsed=System.nanoTime()-start;
            s.nanos+=elapsed; s.worstDayNanos=Math.max(s.worstDayNanos,elapsed);
            if(c.time!=day*240 || !c.paused) throw new AssertionError("clock stopped on day "+day);
            s.observe(c);
        }
        if(s.profitableDays<95 || s.longestDrought>2 || s.recruitDays!=DAYS || s.deliveries<50
                || s.saturated>s.slots/5)
            throw new AssertionError("economy stalled on seed "+seed);
        System.out.printf(Locale.ROOT,
            "seed=%d speed=%dx days=%d trade=%d recruit=%d minBest10=%d avgBest10=%.1f portChanges=%d emptyOrFull=%.1f%% total=%.2fms maxDay=%.2fms%n",
            seed,speed,DAYS,s.profitableDays,s.recruitDays,s.minMargin,s.totalMargin/(double)DAYS,
            s.deliveries,100.0*s.saturated/s.slots,s.nanos/1e6,s.worstDayNanos/1e6);
        return s;
    }
    private static double hours(Campaign c,int to) {
        var s=c.sites.get(to);
        return 1+Math.hypot(s.x-c.x,s.y-c.y)/4;
    }
    // Compare the same route offers as the gazetteer, keeping a day's pay in hand.
    private static TradeGuide.Quote route(Campaign c){
        TradeGuide.Quote best=null;
        double score=0;
        for(int to=0;to<c.sites.size();to++){
            if(to==c.here)continue;
            var q=TradeGuide.best(c,to);
            if(q==null||q.good()==0||q.cost()>c.gold-c.wages())continue;
            double margin=q.profit()/hours(c,to);
            if(margin>score){best=q;score=margin;}
        }
        return best;
    }
    // If the destination burns, comes under siege or can no longer pay for the
    // lot, carry the unsold balance to another open market. Never write it off.
    private static int buyer(Campaign c,TradeGuide.Basket lot){
        int target=-1;
        double score=0;
        for(int to=0;to<c.sites.size();to++){
            if(to==c.here||!TradeGuide.open(c,to))continue;
            var s=c.sites.get(to);
            var offer=Enterprise.sale(s,lot.route.good(),lot.left(),s.cash);
            double rate=offer.value()/hours(c,to);
            if(offer.n()==lot.left()&&rate>score){target=to;score=rate;}
        }
        return target;
    }
    private static void commit(Campaign c,TradeGuide.Basket lot,TradeGuide.Ticket t){
        if(t==null||!lot.submit(c,t))throw new AssertionError("invalid market quote at "+c.here);
        int sold=lot.sold();
        c.command("quote",t.code(),t.stamp());
        lot.observe(c);
        if(!lot.bought()||lot.moved()!=0||lot.sold()!=sold+(t.buy()?0:t.units()))
            throw new AssertionError("unconfirmed market order at "+c.here+" on day "+c.day()+": "+c.message);
    }
    // Paired active run: a trader pays wages and buys rations, then carries up to ten units
    // of quoted non-food cargo. Only a fully sold lot counts as a trip.
    private static void trader(long seed) {
        Campaign c=Campaign.create(seed);
        c.sites.get(c.here).recruits=7; // A fully staffed recruiting office for this fixture.
        c.command("hire",7,0);
        if(c.gold!=130 || c.count()!=10) throw new AssertionError("ten-man fixture");
        c.command("speed",4,0);
        int end=c.time+DAYS*240, trips=0, dodges=0, target=-1, sales=0, gain=0;
        int resupplies=0, diversions=0, loaves=0, breadCost=0;
        TradeGuide.Basket lot=null;
        for(int i=0;i<100000 && c.time<end;i++) {
            if(!c.paused) { c.tick();continue; }
            if(c.encounter>=0) { c.command("flee",0,0);dodges++;continue; }
            if(c.here<0) { c.command("visit",target,0);continue; }
            if(lot!=null) {
                lot.observe(c);
                if(lot.moved()!=0)throw new AssertionError("lost cargo on day "+c.day());
                var sale=lot.sale(c,lot.left());
                if(sale!=null)commit(c,lot,sale);
                if(lot.left()==0){
                    gain+=lot.difference();
                    if(lot.difference()>0)sales++;
                    trips++;
                    lot=null;
                }
            }
            boolean open=TradeGuide.open(c,c.here);
            if(open&&c.cargo[0]<10) {
                var food=TradeGuide.order(c,0,10-c.cargo[0],true);
                if(food.units()>0){
                    var market=c.sites.get(c.here);
                    int silver=c.gold, cash=market.cash, held=c.cargo[0], stock=market.stock[0];
                    c.command("buy",0,food.units());
                    if(food.total()<=0 || silver-c.gold!=food.total() || market.cash-cash!=food.total()
                            || c.cargo[0]-held!=food.units() || stock-market.stock[0]!=food.units())
                        throw new AssertionError("ration purchase at "+c.here+" on day "+c.day());
                    loaves+=food.units();
                    breadCost+=food.total();
                }
            }
            // A depleted market can stay empty for weeks. Use the same
            // supply quote as the map. No free stock or extra starting money.
            if(c.cargo[0]<c.dailyFood()*2||(!open&&lot==null)){
                var offer=TradeGuide.supply(c);
                if(offer!=null&&offer.site()!=c.here){
                    target=offer.site();
                    c.command("visit",target,0);
                    resupplies++;
                    continue;
                }
            }
            if(lot!=null){
                target=buyer(c,lot);
                if(target>=0)diversions++;
            }else{
                var q=route(c);
                if(q==null){c.command("wait",6,0);continue;}
                lot=new TradeGuide.Basket(c,q);
                commit(c,lot,lot.purchase(c));
                target=q.end();
            }
            if(target<0) { c.command("wait",6,0);continue; }
            c.command("visit",target,0);
        }
        if(c.time!=end || trips<10 || sales<10 || gain<=0 || c.gold<=130 || c.count()!=10)
            throw new AssertionError("active test: "+c.time+" ticks, "+trips+" trips, "+gain+" gross, "+c.gold+" silver, "+c.count()+" troops");
        if(breadCost<=0)throw new AssertionError("no paid rations on seed "+seed);
        System.out.printf(Locale.ROOT,"  active seed=%d trips=%d profitable=%d escapes=%d gross=%d endSilver=%d soldiers=%d resupplies=%d diversions=%d loaves=%d breadCost=%d%n",
            seed,trips,sales,dodges,gain,c.gold,c.count(),resupplies,diversions,loaves,breadCost);
    }
    public static void main(String[] args) {
        for(long seed:SEEDS) {
            Stats a=sample(seed,1), b=sample(seed,4);
            if(a.totalMargin!=b.totalMargin || a.deliveries!=b.deliveries || a.saturated!=b.saturated)
                throw new AssertionError("speed affected simulation on seed "+seed);
            trader(seed);
        }
    }
}
