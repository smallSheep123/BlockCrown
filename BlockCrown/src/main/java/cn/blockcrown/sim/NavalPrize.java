package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalFleet.*;
import static java.lang.Math.*;

/**
 * The enemy hull still attached to the flagship. No troops, weapon upgrades
 * or merchant cargo are part of it. A captured ship can have exactly one
 * destination: a cutter berth, a dry dock, the timber market or the sea.
 */
public record NavalPrize(int raider,int hp,int voyage,int seized) {
    private static final int WOOD=2,IRON=5;
    public int maximum(){return NavalDuel.enemyMax(heavyRaider(raider));}
    public String label(){return raiderName(raider)+" "+(raider-NavalTraffic.TRADERS+1)+" 号";}
    public int frame(){return max(1,hp*FRAME/maximum());}
    public int timber(){return (hp+20)/21;}
    public int iron(){return heavyRaider(raider)&&hp>=35?1:0;}
    public String material(){return "原木 "+timber()+" 份"+(iron()>0?"，铁锭 "+iron()+" 份":"");}
    public int timberWork(){return timber()*6+iron()*10;}
    public int repairs(Naval n){return min(timberWork(),n.maxHull()-n.hp()+n.fleet.missing());}
    public int labour(Naval n){
        // Building a cutter from sound captured timbers saves at most
        // half the yard bill. The resulting vessel keeps its battle damage.
        int fresh=n.fleet.price(BUILD);
        return fresh-fresh*frame()/(2*FRAME);
    }
    public int freight(){return heavyRaider(raider)?6:4;}

    static boolean handling(int op){return op>=CONVERT&&op<=CAST_OFF;}
    static boolean trading(Campaign c,int port){
        int side=c.sites.get(port).faction;
        return !NavalOrders.closed(c,port)&&!c.domain.hostile(c.career.realm,side)&&!c.war.suspended(c.career.realm,side);
    }
    String blocked(Campaign c,int action){
        if(!trading(c,c.here))return "本港因战事暂停接收俘船";
        if(action==CONVERT){
            if(frame()<MINIMUM)return "残损过重，无法改艇";
            return c.naval.fleet.blocked(BUILD);
        }
        if(action==DISMANTLE)return repairs(c.naval)==0?"舰队完好":"";
        var s=c.sites.get(c.here);
        if(s.lord==Dominion.HOLDER)return "直辖港不能收购自己的俘船";
        if(s.space(WOOD)<timber()||s.space(IRON)<iron())return "本港仓位不足";
        // space = 4 * the market's normal reserve minus its present stock.
        if(s.space(WOOD)<=3L*s.stock[WOOD]&&(iron()==0||s.space(IRON)<=3L*s.stock[IRON]))
            return "本港不缺拆船料";
        return value(s)==0?"本港无力整批收购":"";
    }
    int value(Campaign.Site s){
        var wood=Enterprise.sale(s,WOOD,timber(),s.cash);
        if(wood.n()!=timber())return 0;
        var bolts=Enterprise.sale(s,IRON,iron(),s.cash-wood.value());
        return bolts.n()!=iron()?0:wood.value()+bolts.value();
    }
    String settle(Campaign c,Offer q){
        var n=c.naval;
        return switch(q.code()){
            case CONVERT->{
                n.fleet.commission(frame());
                yield "俘船改为护卫艇，耐久 "+frame()+"/"+FRAME+"，支付 "+q.cost()+" 银";
            }
            case DISMANTLE->"拆解俘船，修复船体 "+n.service(c,timberWork())+" 点";
            case SCRAP->{
                var s=c.sites.get(c.here);
                int wood=Enterprise.sale(s,WOOD,timber(),s.cash).value();
                int bolts=q.income()-wood;
                // One cash and stock commit. Each real item reports its own
                // proceeds, never the value of the whole lot twice.
                s.cash-=q.income();s.stock[WOOD]+=timber();s.stock[IRON]+=iron();
                Enterprise.sell(c,c.here,WOOD,timber(),wood);
                if(iron()>0)Enterprise.sell(c,c.here,IRON,iron(),bolts);
                yield "售出"+material()+"，收入 "+q.income()+" 银";
            }
            case CAST_OFF->"放弃俘船 "+label();
            default->throw new IllegalArgumentException("Invalid prize order");
        };
    }
    boolean valid(Campaign c){
        var n=c.naval;
        return raider>=NavalTraffic.TRADERS&&raider<NavalTraffic.SHIPS&&hp>0&&hp<=maximum()&&
            voyage>=n.victories()&&voyage<=n.trips()&&seized>0&&seized<=c.time&&
            n.boat()>0&&n.hp()>0&&n.traffic.cleared()>0&&n.victories()>0;
    }
}
