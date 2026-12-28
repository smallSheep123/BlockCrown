package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Site;
import cn.blockcrown.sim.Campaign.Party;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** National stores are a reserve, separate from the goods still on the stalls.
 * Withdrawals, imports and army pay all use the same markets and treasuries. */
final class WarEconomy {
    private WarEconomy(){}
    static boolean canBuy(Campaign c,int side){return ArmyProvisions.market(c,side,false)>=0;}
    private static int harvest(Campaign c,int side,long land){
        long linked=WarRoutes.linked(c,land,WarRoutes.capital(c,side));
        int collected=0;
        for(long cells=land;cells!=0;cells&=cells-1){
            int id=Long.numberOfTrailingZeros(cells);
            if(id==c.domain.siege||c.domain.besieger(c,id)>=0||
                c.compact.decrees.autonomous(id)||c.compact.estates.neutral(c,id))continue;
            var s=c.sites.get(id);
            // The sign on a mine is its main export. Its farms can still grow
            // food. Draw half a day's output per week from each actual crop,
            // never the imported provisions on the next stall.
            for(int good=0;good<=1;good++){
                if(s.production[good]<=0)continue;
                int percent=c.war.productPercent(c,id,good)/2;
                if((linked&(1L<<id))==0)percent/=2;
                int amount=portion(s.production[good],percent,c.day(),id+good);
                int levy=Math.min(amount,Math.max(0,s.stock[good]-10));
                s.stock[good]-=levy;
                collected+=levy;
            }
        }
        return collected;
    }
    /** Daily public receipts. The holder's private income is accounted for by Dominion. */
    static void collect(Campaign c,int id,int amount){
        Site s=c.sites.get(id);
        int side=c.war.ownerOfRevenue(c,id);
        if(!side(side))return;
        Nation n=c.war.nations[side];
        if(!WarRoutes.connected(c,id))amount=portion(amount,50,c.day(),id);
        int cash=Math.min(s.cash,portion(amount,20,c.day(),id));
        n.treasury+=cash;s.cash-=cash;
    }
    static void settle(Campaign c,int side,boolean initial){
        WarCouncil w=c.war;Nation n=w.nations[side];
        long land=WarRoutes.owned(c,side);
        if(land==0){
            if(side!=CROWN&&n.exile>0&&c.day()<n.exile){
                for(int i=0;i<c.sites.size();i++)if(c.compact.congress.legal(i)==side&&w.loyalty(i)<30){
                    w.cede(c,i,side);return;
                }
                // No weekly harvest, tax, recruits or imported supplies after
                // losing the last post. A real expedition eats its own stores.
                if(!initial&&n.general!=-1&&site(n.target)&&n.muster>0&&
                    (n.policy==TAKE||n.policy==SIEGE)&&c.domain.hostile(side,c.sites.get(n.target).faction)){
                    int deployed=w.armed(c,side);
                    if(deployed>0)n.food=Math.max(0,n.food-(7+deployed/18));
                }
            }
            return;
        }
        n.exile=0;
        int count=Long.bitCount(land),men=w.armed(c,side),guard=0;
        for(long m=land;m!=0;m&=m-1)guard+=c.sites.get(Long.numberOfTrailingZeros(m)).guards();
        int total=men+guard;
        if(initial){n.force=total;return;}
        int pay=(S*men+11)/22;
        boolean paid=n.treasury>=pay&&!c.compact.budgetFrozen(c,side);
        if(!c.compact.budgetFrozen(c,side))n.treasury=Math.max(0,n.treasury-pay);
        int use=7+men/18,excess=Math.max(0,count-12);
        use=portion(use,100+3*excess,week(c),side);
        n.food=Math.max(0,Math.min(520,n.food+harvest(c,side,land)-use));
        // During a war, buy up to one week's rations early if the next
        // payroll and one reserve payment are covered. A shortage may still
        // justify spending the last 120 silver. Never create food or money.
        boolean recovering=false;
        if(w.fighting(c,side)>0)for(int id=0;id<c.sites.size();id++){
            Site home=c.sites.get(id);
            if(home.town&&c.compact.congress.legal(id)==side&&c.domain.hostile(side,home.faction)){recovering=true;break;}
        }
        int reserve=recovering?60:Math.min(45,4*use+5);
        boolean atWar=w.fighting(c,side)>0;
        boolean early=atWar&&n.food<reserve&&n.treasury>=pay+2*S;
        boolean swapped=atWar&&n.food<reserve&&!early&&ArmyProvisions.exchange(c,side,land);
        if(!swapped&&(n.food<10||early))ArmyProvisions.buy(c,side,false);
        boolean shortfall=n.food<10;
        n.starving=shortfall?n.starving+1:0;
        if(shortfall)n.authority=clamp(n.authority-2);
        int pressure=n.loss*20/Math.max(1,n.force);
        n.wear=clamp(n.wear+(w.fighting(c,side)>0?1:-3)+pressure*2+(shortfall?3:0));
        n.loss=0;n.force=total;
        int recovery=Integer.signum(60-n.morale)*Math.min(4,Math.abs(60-n.morale));
        n.morale=clamp(n.morale+(paid&&!shortfall?recovery:(paid?0:-5)-(shortfall?7:0)));
        if(count>=12)for(int other=0;other<SIDES;other++)if(w.adjacent(c,side,other))w.relate(side,other,-2);
    }
    /** Existing field companies draw replacements from a local muster, with
     * the same supply penalties that apply to a player recruiting there. */
    static int levy(Campaign c,Site site,int id,int wanted){
        if(!side(site.faction)||wanted<=0||c.war.recruitPercent(c,id)==0||
            c.compact.budgetFrozen(c,site.faction))return 0;
        Nation n=c.war.nations[site.faction];
        int men=Math.min(wanted,Math.min(site.recruits,n.treasury/2));
        if(n.food<10)men=Math.min(men,1);
        if(n.food<30){
            int armed=c.war.armed(c,site.faction);
            if(armed>=30&&n.treasury<S+(S*armed+11)/22)men=Math.min(men,1);
        }
        site.recruits-=men;n.treasury-=men*2;
        return men;
    }
    /** A routed company needs four hours to form up. A post an enemy can
     * reach during that interval is unsuitable, even before a siege begins. */
    static boolean exposed(Campaign c,int id){
        if(c.domain.siege==id||c.domain.besieger(c,id)>=0)return true;
        Site s=c.sites.get(id);
        for(Party enemy:c.parties){
            if(!available(c,enemy)||!c.domain.hostile(s.faction,enemy.faction))continue;
            double radius=1.41+4*WorldAI.speed(enemy);
            if(Math.abs(enemy.x-s.x)<=radius&&Math.abs(enemy.y-s.y)<=radius&&
                Math.hypot(enemy.x-s.x,enemy.y-s.y)<=radius)return true;
        }
        return false;
    }
    /** Officers, deputies and ordinary patrols all draw from real settlements.
     * Waiting costs no recruits or coin and never creates a replacement army. */
    static void regroup(Campaign c,Party p,int wanted){
        if(p.count>0||p.inactiveUntil>c.time)return;
        p.inactiveUntil=c.time+Campaign.PER_DAY;
        if(!side(p.faction)||c.compact.budgetFrozen(c,p.faction)||c.war.nations[p.faction].treasury<2)return;
        int post=-1;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.faction!=p.faction||s.recruits<=0)continue;
            double distance=Math.hypot(p.x-s.x,p.y-s.y);
            if(distance>=best||c.war.recruitPercent(c,i)==0||exposed(c,i))continue;
            post=i;best=distance;
        }
        if(post<0)return;
        Site seat=c.sites.get(post);
        int men=levy(c,seat,post,wanted);
        if(men<=0)return;
        p.count=men;p.x=seat.x;p.y=seat.y;p.origin=post;p.purse=0;
        p.path.clear();p.camp=p.destination=-1;p.intent=Strategy.REST;
        p.inactiveUntil=0;p.readyAt=c.time+4*Campaign.PER_HOUR;
    }
}
