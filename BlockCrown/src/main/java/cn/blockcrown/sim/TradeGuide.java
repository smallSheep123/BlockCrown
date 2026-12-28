package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;

/** A quote, not a reservation. Walk the same marginal price ladder as an actual pair of orders. */
public final class TradeGuide {
    private TradeGuide(){}
    public record Quote(int start,int end,int good,int quantity,int cost,int receipts){
        public int profit(){return receipts-cost;}
        public String describe(Campaign c){
            return c.sites.get(start).name+" 至 "+c.sites.get(end).name+"  "+GOODS[good]+" ×"+quantity+"  价差 +"+profit()+" 银";
        }
    }
    // A pass gets its bearer through a hostile gate. It cannot reopen a market
    // under siege or still recovering from a raid. Other holdings keep working
    // while the player's army is encamped at a different gate.
    private static String closure(Campaign c,int id){
        if(id<0||id>=c.sites.size())return "尚未抵达据点";
        if(id==c.domain.siege)return "围城期间封市";
        if(c.war.burned(c,id))return "当地遭焚，尚未复市";
        if(c.domain.besieger(c,id)>=0)return "受围封市，请先解围";
        int side=c.sites.get(id).faction;
        return c.domain.hostile(c.career.realm,side)&&!c.compact.decrees.passage(c,side)?"敌方城门紧闭":"";
    }
    static boolean shut(Campaign c,int id){return !closure(c,id).isEmpty();}
    public static String block(Campaign c,int id){
        return c.domain.siege>=0?"围城期间不能离营":closure(c,id);
    }
    public static boolean open(Campaign c,int id){return block(c,id).isEmpty();}
    /** Walk the marginal prices without spending coin, cargo or practice points.
     * The screen and the authoritative command use precisely the same cutoffs. */
    public enum Limit { NONE, INVALID, CLOSED, STOCK, PURSE, PACK, EMPTY, CASH, STORE }
    public record Order(int units,int total,String stop,Limit limit) {
        public String summary(int good,boolean buy){
            if(units==0)return stop;
            return (buy?"购入":"售出")+GOODS[good]+" "+units+" 份，"+(buy?"共付 ":"共收 ")+total+" 银"+
                (stop.isEmpty()?"":"（"+stop+"）");
        }
    }
    public static Order order(Campaign c,int good,int requested,boolean buy){
        if(good<0||good>=GOODS.length||requested<1||requested>100)return new Order(0,0,"请核对买卖数量",Limit.INVALID);
        String reason=block(c,c.here);
        if(!reason.isEmpty())return new Order(0,0,reason,Limit.CLOSED);
        Site s=c.sites.get(c.here);
        int qty=0,total=0,space=buy?c.capacity()-c.load():s.space(good);
        while(qty<requested){
            int stock=s.stock[good]+(buy?-qty:qty);
            int price=s.price(good,stock,buy);
            if(buy&&stock<=0)return new Order(qty,total,"已售罄",Limit.STOCK);
            if(buy&&price>c.gold-total)return new Order(qty,total,"银币不足",Limit.PURSE);
            if(buy&&qty>=space)return new Order(qty,total,"行囊已满",Limit.PACK);
            if(!buy&&qty>=c.cargo[good])return new Order(qty,total,"没有这种货物",Limit.EMPTY);
            if(!buy&&price>s.cash-total)return new Order(qty,total,"市场银币不足",Limit.CASH);
            if(!buy&&qty>=space)return new Order(qty,total,"当地仓库已满",Limit.STORE);
            qty++;total+=price;
        }
        return new Order(qty,total,reason,Limit.NONE);
    }
    /** At most ten goods per gazetteer quote. The two packet integers bind both
     * markets, the direction, exact totals (<= 340 each) and holdings before
     * the click. A second click or a stale price cannot turn into a partial buy. */
    public record Ticket(int good,boolean buy,int units,int total,int expected,int code,int stamp){}
    private static Ticket ticket(Campaign c,int origin,int target,int good,int qty,boolean buy){
        if(origin<0||origin>=64||target<0||target>=64||good<0||good>=GOODS.length||qty<1||qty>10||
           (buy?origin==target:origin!=target)||c.here!=origin||!open(c,origin)||!open(c,target)||
           c.cargo[good]<0||c.cargo[good]>=16384)return null;
        Order local=order(c,good,qty,buy);
        if(local.units()!=qty)return null;
        int expected=0;
        if(buy){
            Site other=c.sites.get(target);
            var sale=Enterprise.sale(other,good,qty,other.cash);
            if(sale.n()!=qty||sale.value()<=local.total())return null;
            expected=sale.value();
        }
        int code=((((origin*64+target)*GOODS.length+good)*11+qty)*2)+(buy?1:0);
        int stamp=c.cargo[good]<<18|expected<<9|local.total();
        return new Ticket(good,buy,qty,local.total(),expected,code,stamp);
    }
    static Ticket confirm(Campaign c,int code,int stamp){
        if(code<0)return null;
        int lot=code/2,pair=lot/11/GOODS.length;
        var t=ticket(c,pair/64,pair%64,lot/11%GOODS.length,lot%11,(code&1)==1);
        return t!=null&&t.stamp==stamp?t:null;
    }
    /** A temporary client-side note for one assisted purchase. Nothing in it
     * grants goods or cash. Commit only after observing both sides of a real
     * trade. Other inventory movements (food, losses, transfers) are not sales. */
    public static final class Basket {
        public final Quote route;
        private int held,other,sold,income;
        private boolean bought,stale;
        private Ticket pending;
        private int place,gold,stock,cash,sales;

        public Basket(Campaign c,Quote q){route=q;held=c.cargo[q.good];}
        public boolean bought(){return bought;}
        public boolean waiting(){return pending!=null;}
        public boolean stale(){return stale;}
        public int left(){return bought?route.quantity-sold-other:0;}
        public int moved(){return other;}
        public int income(){return income;}
        public int sold(){return sold;}
        public int difference(){return income-route.cost;}
        public Ticket purchase(Campaign c){
            if(bought||stale||waiting()||held!=c.cargo[route.good])return null;
            var t=ticket(c,route.start,route.end,route.good,route.quantity,true);
            return t!=null&&t.total==route.cost&&t.expected==route.receipts?t:null;
        }
        public Ticket sale(Campaign c,int requested){
            if(waiting()||left()<=0||requested<=0||held!=c.cargo[route.good])return null;
            var local=order(c,route.good,Math.min(left(),requested),false);
            return ticket(c,c.here,c.here,route.good,local.units,false);
        }
        public boolean submit(Campaign c,Ticket t){
            if(t==null||!t.equals(t.buy?purchase(c):sale(c,t.units)))return false;
            pending=t;place=c.here;gold=c.gold;stock=c.sites.get(place).stock[t.good];
            cash=c.sites.get(place).cash;sales=c.sales;
            return true;
        }
        public void observe(Campaign c){
            var t=pending;
            if(t!=null){
                pending=null;
                int count=t.buy?t.units:-t.units,cost=t.buy?t.total:-t.total;
                var market=c.sites.get(place);
                if(c.here==place&&c.cargo[t.good]==held+count&&market.stock[t.good]==stock-count&&
                    c.gold==gold-cost&&market.cash==cash+cost&&c.sales==sales+(t.buy?0:t.total)){
                    if(t.buy)bought=true;
                    else{sold+=t.units;income+=t.total;}
                    held+=count;
                }else if(t.buy)stale=true;
            }
            int now=c.cargo[route.good];
            if(!bought){if(held!=now)stale=true;return;}
            // Even if more goods are acquired later they cannot replenish a
            // missing portion of this order or create a second payout.
            other+=Math.min(left(),Math.max(0,held-now));
            held=now;
        }
    }
    public record Supply(int site,int quantity,int cost){}
    /** Cost of up to three days' rations at one market, on this snapshot. */
    public static Supply supplyAt(Campaign c,int i){
        return supplyAt(c,i,Math.min(Math.min(100,c.dailyFood()*3),c.capacity()-c.load()));
    }
    private static Supply supplyAt(Campaign c,int i,int order){
        if(order<=0||c.gold<=0||!open(c,i))return null;
        Site s=c.sites.get(i);
        int qty=0,cost=0;
        while(qty<order&&qty<s.stock[0]){
            int next=s.price(0,s.stock[0]-qty,true);
            if(cost+next>c.gold)break;
            qty++;cost+=next;
        }
        return qty==0?null:new Supply(i,qty,cost);
    }
    /** A stock check, not a route search. Prefer a nearby market that can fill
     * the current order. A partial order still helps when all granaries are low. */
    public static Supply supply(Campaign c){
        int order=Math.min(Math.min(100,c.dailyFood()*3),c.capacity()-c.load());
        if(order<=0||c.gold<=0||c.domain.siege>=0)return null;
        Supply best=null;
        double nearest=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            var quote=supplyAt(c,i,order);
            if(quote==null)continue;
            int qty=quote.quantity();
            double dx=s.x-c.x,dy=s.y-c.y,dist=i==c.here?0:dx*dx+dy*dy;
            if(best==null||qty>best.quantity()||qty==best.quantity()&&dist<nearest){
                best=quote;nearest=dist;
                if(dist==0&&qty==order)break;
            }
        }
        return best;
    }
    public static Quote best(Campaign c,int choice){
        if(!open(c,choice))return null;
        int start=c.here<0?choice:c.here;
        if(!open(c,start))return null;
        Site a=c.sites.get(start);
        int limit=Math.min(10,c.capacity()-c.load());
        Quote best=null;
        for(int id=0;id<c.sites.size();id++){
            if(id==start||start!=choice&&choice!=id||!open(c,id))continue;
            Site b=c.sites.get(id);
            for(int g=0;g<GOODS.length;g++){
                int spend=0,gain=0,n=Math.min(limit,Math.min(a.stock[g],b.space(g)));
                for(int q=1;q<=n;q++){
                    spend+=a.price(g,a.stock[g]-q+1,true);
                    gain+=b.price(g,b.stock[g]+q-1,false);
                    if(spend>c.gold||gain>b.cash)break;
                    if(gain-spend>(best==null?0:best.profit()))best=new Quote(start,id,g,q,spend,gain);
                }
            }
        }
        return best;
    }
}
