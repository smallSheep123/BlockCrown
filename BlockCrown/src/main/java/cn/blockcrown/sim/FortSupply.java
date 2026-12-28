package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.SiegeTrain.*;
import static java.lang.Math.*;

/** One public request per country. Materials remain on real stalls or in a
 * caravan until delivery. A posted request neither reserves nor mints money.
 * A filled order is the existing, single-use SiegeTrain magazine. */
public final class FortSupply {
    static final int TIMBER=2,IRON=5;
    static final int WOOD=5,METAL=2,PARTS=2;
    private static final int RESERVE=2*WarCouncil.S, TERM=5;
    private int[] gate=new int[CROWN],placed=new int[CROWN];
    private int lastDay;
    // Peaceful transfers use the same four-day protection as a conquest.
    // Only military losses can put a neighbouring town on alert.
    private long attacks;
    void attacked(int i){attacks|=1L<<i;}
    void clear(int i){attacks&=~(1L<<i);close(i);}

    private static boolean town(Campaign c,int i){
        return i>=0&&i<c.sites.size()&&c.sites.get(i).town;
    }
    static boolean sealed(Campaign c,int i){
        return c.domain.siege==i||c.domain.besieger(c,i)>=0||c.war.burned(c,i);
    }
    private static boolean player(Campaign c,Campaign.Site s){
        return s.lord==HOLDER||s.faction==CROWN||c.career.rank==7&&c.career.realm==s.faction;
    }
    private static boolean operating(Campaign c,int side){
        if(side<0||side>=CROWN||c.compact.budgetFrozen(c,side)||c.war.fighting(c,side)==0)return false;
        var n=c.war.nations[side];
        return n.food>=20&&n.treasury>=RESERVE+silver(MAGAZINE);
    }
    private static boolean open(Campaign c,int i){
        var s=c.sites.get(i);
        return s.guards()>0&&!c.domain.siegeTrain.fortified(i)&&!sealed(c,i)&&
            !c.compact.decrees.autonomous(i)&&!c.compact.estates.neutral(c,i);
    }
    private static boolean eligible(Campaign c,int side,int i){
        if(!town(c,i))return false;
        var s=c.sites.get(i);
        return s.faction==side&&!player(c,s)&&open(c,i);
    }
    /** Invalidation also covers an allied handover or a change of rulers
     * between two dawns. Never let yesterday's order pay today's new lord. */
    public boolean posted(Campaign c,int i){
        if(!town(c,i))return false;
        int side=c.sites.get(i).faction;
        return side>=0&&side<CROWN&&gate[side]==i+1&&c.day()-placed[side]<TERM&&
            operating(c,side)&&eligible(c,side,i);
    }
    public int left(Campaign c,int i){
        return posted(c,i)?TERM+placed[c.sites.get(i).faction]-c.day():0;
    }
    public int next(Campaign c,int after){
        for(int k=1;k<=c.sites.size();k++){
            int i=(after+k)%c.sites.size();
            if(posted(c,i))return i;
        }
        return -1;
    }
    void close(int i){
        for(int side=0;side<CROWN;side++)if(gate[side]==i+1)gate[side]=0;
    }
    private int request(Campaign c,int side){
        int best=-1,priority=0;
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            if(s.faction!=side||!s.town||s.guards()<4||!eligible(c,side,i))continue;
            int need=s.wall<=90?200-s.wall:0;
            // A newly lost home village puts its neighbouring fort on alert
            // before its gates are sealed. Do not react to an agreed cession.
            for(long m=attacks==0?0:WarRoutes.links(c,i)&attacks;m!=0;m&=m-1){
                int k=Long.numberOfTrailingZeros(m);
                var near=c.sites.get(k);
                if(near.protectedUntil<=c.time||c.compact.congress.legal(k)!=side||
                    !c.domain.hostile(side,near.faction))continue;
                need=max(need,105-(int)hypot(s.x-near.x,s.y-near.y));
            }
            if(need>priority){best=i;priority=need;}
        }
        return best;
    }
    // Retain the ordinary household stock floor at non-producing markets.
    private static int floor(int good){return good==TIMBER?12:9;}
    private static int required(int good){return good==TIMBER?WOOD:METAL;}
    private static int missing(Campaign.Site s,int good){return max(0,floor(good)+required(good)-s.stock[good]);}
    private static int ask(Campaign.Site s,int good){
        int due=0;
        for(int j=0;j<required(good);j++)due+=s.price(good,s.stock[good]-j,true);
        return due;
    }
    private static int bid(Campaign.Site s,int good){
        // Pay the local replacement cost *before* the whole batch leaves
        // the stall. Buying here and handing it straight back cannot earn.
        int due=0;
        for(int j=1;j<=required(good);j++)due+=s.price(good,s.stock[good]+j,true);
        return due;
    }
    public int estimate(Campaign c,int i){
        if(i<0||i>=c.sites.size()||Enterprise.shut(c,i))return -1;
        var s=c.sites.get(i);
        return s.stock[TIMBER]<WOOD||s.stock[IRON]<METAL?-1:bill(s);
    }
    private static int bill(Campaign.Site s){return ask(s,TIMBER)+ask(s,IRON);}
    private static boolean canPurchase(Campaign.Site s){
        return missing(s,TIMBER)==0&&missing(s,IRON)==0&&bill(s)<=silver(MAGAZINE);
    }
    /** A shortage is a routing preference, never a phantom premium. */
    boolean wants(Campaign c,int site,int good){
        return (good==TIMBER||good==IRON)&&posted(c,site)&&
            (missing(c.sites.get(site),good)>0||bill(c.sites.get(site))>silver(MAGAZINE));
    }
    double route(Campaign c,Campaign.Party wagon,int from,int to,int good){
        if(!wants(c,to,good))return 1;
        var seller=c.sites.get(from);
        int buyer=c.sites.get(to).faction;
        if(c.domain.hostile(wagon.faction,buyer)||c.domain.hostile(seller.faction,buyer)||
            sealed(c,from)||wagon.freight==0&&seller.stock[good]<floor(good)+required(good))return 1;
        return 1.5;
    }
    /** A raiding army breaks the consignment. No grain credit, no duplicate
     * payment and no free materials that travel straight to a distant store. */
    boolean breakLoad(Campaign c,Campaign.Party wagon,Campaign.Party raider){
        int g=wagon.good,id=wagon.destination;
        if(!wants(c,id,g)||!c.domain.hostile(raider.faction,c.sites.get(id).faction)||
            c.routes.safeConvoy(c,wagon,raider))return false;
        wagon.freight-=min(wagon.freight,required(g));
        if(wagon.freight==0)wagon.good=-1;
        raider.readyAt=c.time+Campaign.PER_HOUR;
        return true;
    }
    /** Give importers two days. Thereafter the governor may buy a whole
     * batch at local marginal prices, for no more than a normal commission.
     * Re-check the budget at settlement, after tax collection and regular pay. */
    void day(Campaign c){
        int today=c.day();
        if(today<=lastDay)return;
        lastDay=today;
        for(long m=attacks;m!=0;m&=m-1){
            int k=Long.numberOfTrailingZeros(m);
            if(c.sites.get(k).protectedUntil<=c.time)attacks&=~(1L<<k);
        }
        for(int side=0;side<CROWN;side++){
            int i=gate[side]-1;
            if(i>=0){
                if(!posted(c,i)){gate[side]=0;continue;}
                var s=c.sites.get(i);
                if(today-placed[side]<2||!canPurchase(s))continue;
                int cost=bill(s);
                c.war.nations[side].treasury-=cost;s.cash+=cost;
                s.stock[TIMBER]-=WOOD;s.stock[IRON]-=METAL;
                c.domain.siegeTrain.stock(i,false);
            }else if((placed[side]==0||today-placed[side]>=7)&&operating(c,side)){
                int target=request(c,side);
                if(target>=0){gate[side]=target+1;placed[side]=today;}
            }
        }
    }

    public boolean domestic(Campaign c,int i){
        return town(c,i)&&player(c,c.sites.get(i));
    }
    /** The merchant can tender his own ore, or two finished armoury supplies
     * in its place. No sale from a private fief to its own treasury. */
    public int price(Campaign c,int i,boolean finished){
        if(!posted(c,i))return 0;
        var s=c.sites.get(i);
        return min(silver(MAGAZINE),bid(s,TIMBER)+(finished?PARTS*c.enterprise.bid(c,i,Enterprise.ARMOURER):bid(s,IRON)));
    }
    public String lock(Campaign c,int i,boolean finished){
        if(!town(c,i))return "须在城镇交货";
        var s=c.sites.get(i);
        if(s.faction<0||s.faction>CROWN||c.domain.hostile(c.career.realm,s.faction))return "不能向敌军交货";
        if(c.domain.siegeTrain.fortified(i))return "守城军械已齐";
        if(sealed(c,i))return "战事封市，军需停运";
        if(!open(c,i))return "本地守军不收货";
        if(!posted(c,i)&&!domestic(c,i))return "当地没有征购令";
        if(c.cargo[TIMBER]<WOOD)return "行囊需原木 "+WOOD;
        if(finished){
            var shop=c.enterprise.shop(c.enterprise.find(i));
            if(shop==null||shop.kind()!=Enterprise.ARMOURER)return "须有本城甲作坊";
            if(shop.stock()<PARTS)return "本城甲作坊需军料 "+PARTS;
        }else if(c.cargo[IRON]<METAL)return "行囊需铁锭 "+METAL;
        return "";
    }
    public String brief(Campaign c,int i){
        if(!town(c,i))return "城镇受损后可征购军需";
        if(c.domain.siegeTrain.fortified(i))return "军械已入库，下次守城耗用";
        if(sealed(c,i))return "战事封市，军需停运";
        if(domestic(c,i))return "自领城镇，军需只调拨，不付银";
        if(!posted(c,i))return "本城暂无守具征购";
        var s=c.sites.get(i);
        return "守具征购剩 "+left(c,i)+" 日，"+(canPurchase(s)?"市料已足":missing(s,TIMBER)>0||missing(s,IRON)>0?
            "市场还缺原木 "+missing(s,TIMBER)+"、铁锭 "+missing(s,IRON):"原料过贵");
    }
    public String detail(Campaign c,int i){
        if(!town(c,i))return "战时城墙受损，按需向商人征购";
        if(!posted(c,i))return brief(c,i);
        var s=c.sites.get(i);
        int days=max(0,placed[s.faction]+2-c.day());
        return (days>0?days+" 日后":"明晨")+"可从市场购料。估价 "+bill(s)+" 银，预算 "+silver(MAGAZINE)+" 银";
    }
    boolean valid(Campaign c){
        if(gate==null||placed==null||gate.length!=CROWN||placed.length!=CROWN||(attacks>>>48)!=0||lastDay<0||lastDay>c.day())return false;
        for(int side=0;side<CROWN;side++){
            if(placed[side]<0||placed[side]>lastDay)return false;
            if(gate[side]!=0&&(!town(c,gate[side]-1)||placed[side]==0))return false;
        }
        return true;
    }
}
