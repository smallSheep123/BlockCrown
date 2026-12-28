package cn.blockcrown.sim;

import static java.lang.Math.*;

/** Agreed cargo value and authorities at both ends. Ordinary convoys reserve
 * goods plus carriage from the buyer. On a named ship carriage is already
 * included in its single sale and must never be held or paid twice. */
record NavalInvoice(int day,int from,int to,int item,int count,int stock,int cash,
                    int source,int issuer,int target,int receiver) {
    static int hire(int from,int to,int units){
        var a=Realm.PLACES[from];var b=Realm.PLACES[to];
        int reach=(int)ceil(hypot(a.x()-b.x(),a.y()-b.y()));
        // Below a comparable mounted dispatch. No long-distance premium
        // for taking only a handful of goods from a nearly empty market.
        return min(4*units,12+(reach+6)/7+(units+1)/2);
    }
    static NavalInvoice sign(Campaign c,int to,int item,int count,int cash){
        var a=c.sites.get(c.here);var b=c.sites.get(to);
        return new NavalInvoice(c.day(),c.here,to,item,count,b.stock[item],cash,a.faction,a.lord,b.faction,b.lord);
    }
    boolean intact(Campaign c){
        var a=c.sites.get(from);var b=c.sites.get(to);
        return a.faction==source&&a.lord==issuer&&b.faction==target&&b.lord==receiver;
    }
    boolean valid(Campaign c,int start,int goal,int goods,int amount,int fee,int vessel,int[] released){
        if(day<=0||day>c.day()||from!=start||to!=goal||!Naval.port(from)||!Naval.port(to)||from==to||
            item!=goods||item!=Realm.PLACES[from].produce()||count!=amount||stock<0||cash<count||cash>30*count||
            !new NavalSalvage.Title(source,issuer).valid()||!new NavalSalvage.Title(target,receiver).valid())return false;
        if(vessel<0){
            if(count<3||fee!=hire(from,to,count)||released[NavalOrders.slot(from)]!=day)return false;
        }else if(!c.naval.traffic.billed(vessel,cash,source,issuer))return false;
        // Recompute the original transaction using the signed stock. The
        // actual till and stock are free to change during a long crossing.
        var buyer=c.sites.get(to);
        if(buyer==null||buyer.stock==null||buyer.stock.length<=item||
            (long)stock+count>(long)buyer.stock[item]+buyer.space(item))return false;
        int total=0;
        for(int i=0;i<count;i++)total+=buyer.price(item,stock+i,false);
        return total==cash;
    }
}
