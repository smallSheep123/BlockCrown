package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Site;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** A week's army ration is ten market units. Only the payer changes when a
 * player sponsors a purchase. A government short of cash may export a local
 * surplus instead, at the destination's declining marginal offer. */
final class ArmyProvisions {
    private ArmyProvisions(){}
    static final int WEEK=10,MAX=520;
    record Receipt(int day,int seller,int bread,int from,int item,int quantity,int value,boolean sponsored){
        boolean valid(Campaign c){
            if(day<1||day>c.day()||!site(seller)||bread<0||bread>WEEK)return false;
            if(item<0)return item==-1&&from==-1&&quantity==0&&value==S;
            return !sponsored&&site(from)&&from!=seller&&item>=2&&item<Campaign.GOODS.length&&
                quantity>0&&quantity<=22&&value>=S&&value<S+c.sites.get(seller).price(item,1,false);
        }
        String account(Campaign c){
            if(c.day()-day>=7)return "";
            String cost=from<0?(sponsored?"你垫付 ":"国库出资 ")+S+" 银":
                Folio.site(c,from)+"用 "+quantity+" 份"+Campaign.GOODS[item]+"换粮";
            String goods=bread==0?"小麦 "+WEEK+" 份":bread==WEEK?"面包 "+WEEK+" 份":"面包 "+bread+" 份、小麦 "+(WEEK-bread)+" 份";
            return "第 "+day+" 日，"+cost+"，"+Folio.site(c,seller)+"交付"+goods+"。";
        }
    }
    private static boolean open(Campaign c,int id){
        return !c.war.burned(c,id)&&c.domain.siege!=id&&c.domain.besieger(c,id)<0&&
            !c.compact.decrees.autonomous(id)&&!c.compact.estates.neutral(c,id);
    }
    private static boolean friendly(Campaign c,int side,Site seller){
        return side(seller.faction)&&!c.domain.hostile(side,seller.faction)&&!c.war.suspended(side,seller.faction);
    }
    static int market(Campaign c,int side,boolean sponsor){
        Nation n=c.war.nations[side];
        if(n.food>MAX-WEEK||!sponsor&&(n.treasury<S||c.compact.budgetFrozen(c,side)))return -1;
        int cap=WarRoutes.capital(c,side),best=-1;
        if(cap<0)return -1;
        Site seat=c.sites.get(cap);double high=Double.NEGATIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.stock[0]+s.stock[1]<20||s.cash>Integer.MAX_VALUE-S||!friendly(c,side,s)||!open(c,i))continue;
            double value=(s.stock[0]+s.stock[1])-.24*Math.hypot(s.x-seat.x,s.y-seat.y)
                +(c.war.trading(c,side,s.faction)?55:0);
            if(value>high){best=i;high=value;}
        }
        return best;
    }
    private static void deliver(Campaign c,Nation n,int id,int from,int item,int qty,int value,boolean sponsor){
        Site s=c.sites.get(id);
        int bread=Math.min(WEEK,s.stock[0]);
        s.stock[0]-=bread;s.stock[1]-=WEEK-bread;n.food+=WEEK;
        n.shipment=new Receipt(c.day(),id,bread,from,item,qty,value,sponsor);
    }
    static boolean buy(Campaign c,int side,boolean sponsor){
        if(sponsor&&c.gold<S)return false;
        int id=market(c,side,sponsor);
        if(id<0)return false;
        Nation n=c.war.nations[side];
        if(sponsor)c.gold-=S;else n.treasury-=S;
        c.sites.get(id).cash+=S;
        deliver(c,n,id,-1,-1,0,S,sponsor);
        return true;
    }

    /** No access to player estates, enemy or neutral markets, besieged
     * warehouses, or exports separated from their own capital. */
    static boolean exchange(Campaign c,int side,long land){
        Nation n=c.war.nations[side];
        if(n.food>MAX-WEEK||c.compact.budgetFrozen(c,side))return false;
        long available=land&WarRoutes.owned(c,side);
        for(long m=available;m!=0;m&=m-1){
            int id=Long.numberOfTrailingZeros(m);
            if(!open(c,id))available&=~(1L<<id);
        }
        long linked=WarRoutes.linked(c,available,WarRoutes.capital(c,side));
        if(linked==0)return false;
        int neighbours=0;
        for(long border=WarRoutes.border(c,linked);border!=0;border&=border-1){
            int owner=c.sites.get(Long.numberOfTrailingZeros(border)).faction;
            if(side(owner))neighbours|=1<<owner;
        }
        int source=-1,dest=-1,item=-1,qty=0,credit=0;
        double score=Double.NEGATIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site seller=c.sites.get(i);
            if(seller.faction==side||seller.lord==HOLDER||seller.stock[0]+seller.stock[1]<34||
                !friendly(c,side,seller)||!open(c,i))continue;
            boolean treaty=c.war.trading(c,side,seller.faction);
            if(!treaty&&(neighbours&(1<<seller.faction))==0)continue;
            for(long cells=linked;cells!=0;cells&=cells-1){
                int id=Long.numberOfTrailingZeros(cells);
                Site home=c.sites.get(id);
                if(home.lord==HOLDER)continue;
                for(int k=2;k<Campaign.GOODS.length;k++){
                    if(home.production[k]<=0||seller.production[k]>=0)continue;
                    int max=Math.min(22,Math.min(seller.space(k),home.stock[k]-24));
                    int count=0,value=0;
                    while(count<max&&value<S){
                        value+=seller.price(k,seller.stock[k]+count,false);count++;
                    }
                    if(value<S)continue;
                    double v=(double)value/count-home.buy(k)+.02*(home.stock[k]-count)
                        -.013*Math.hypot(seller.x-home.x,seller.y-home.y)+(treaty?1:0);
                    if(v>score){score=v;source=id;dest=i;item=k;qty=count;credit=value;}
                }
            }
        }
        if(source<0)return false;
        c.sites.get(source).stock[item]-=qty;c.sites.get(dest).stock[item]+=qty;
        deliver(c,n,dest,source,item,qty,credit,false);
        return true;
    }
}
