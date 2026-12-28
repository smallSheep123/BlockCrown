package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;
import static java.lang.Math.*;

/** Harbour accounts use the same market stalls and treasuries as the army.
 * A captain chooses a destination only at a real landing, not on the open
 * sea. No extra army, tax, weekly event or personal property is created. */
final class NavalOrders {
    private NavalOrders(){}
    static final int ESCORT_COST=2;
    static final int[] PORTS=Naval.ports();
    static int slot(int id){
        for(int i=0;i<PORTS.length;i++)if(PORTS[i]==id)return i;
        return -1;
    }
    static boolean open(Campaign c,int a,int b){
        if(closed(c,a)||closed(c,b))return false;
        int left=c.sites.get(a).faction,right=c.sites.get(b).faction;
        return !c.domain.hostile(left,right)&&!c.war.suspended(left,right);
    }
    static boolean closed(Campaign c,int id){
        return Naval.blockaded(c,id)||c.war.burned(c,id)||c.domain.siege==id||c.domain.besieger(c,id)>=0;
    }
    /** Only an NPC ministry can spend its own funds. Crown lands, privately
     * held towns, autonomous ports, frozen seals and wartime orders to stand
     * down cannot be charged by this module. */
    static int ministry(Campaign c,int id){
        var town=c.sites.get(id);int side=town.faction;
        if(side<0||side>=CROWN||town.lord==HOLDER||c.compact.budgetFrozen(c,side)
            ||c.compact.decrees.autonomous(id)||c.compact.estates.neutral(c,id))return -1;
        return side;
    }
    static boolean hungry(Campaign c,int id){
        int side=ministry(c,id);
        if(side<0||c.sites.get(id).guards()==0||c.war.fighting(c,side)==0)return false;
        var n=c.war.nations[side];
        return n.food<60&&n.policy!=PEACE&&n.treasury>S;
    }
    /** The highest bid is strategic, not just financial. Even an empty
     * ship can return to a producing port, but it never invents a cargo. */
    static int choose(Campaign c,NavalTraffic sea,int id,int from,int prev){
        boolean pirate=id>=NavalTraffic.TRADERS;
        if(!pirate&&closed(c,from))return -1;
        var source=c.sites.get(from);
        int product=Realm.PLACES[from].produce(),chosen=-1;
        int best=Integer.MIN_VALUE;
        for(int to:PORTS){
            if(to==from||!pirate&&!open(c,from,to))continue;
            if(pirate&&to==Naval.NORTH&&!open(c,from,to)&&!sea.boundFor(to))continue;
            var route=NavalChart.plot(c.seed,from,to);
            if(route==null)continue;
            var target=c.sites.get(to);
            int distance=route.last()-route.first();
            int value=Math.floorMod((int)Terrain.mix(c.seed+1201L*id+321L*c.day()+817L*from+to),16)
                -distance/5+(to==prev?-6:0);
            int risk=sea.danger(to);
            if(pirate){
                // A patrol favours known cargo, changes tack after a defeat
                // and avoids a well-covered convoy when another route is open.
                value+=sea.spoils(c,from,to)-risk*2+(closed(c,to)?-22:0);
                value+=sea.hunted(c,to)?-40:0;
            }else{
                boolean cargo=source.stock[product]>8&&target.space(product)>0&&target.cash>=target.sell(product);
                if(cargo){
                    value+=12+target.sell(product)*2+min(6,target.space(product))-risk*2;
                    if(product==0&&hungry(c,to))value+=41;
                    if(c.war.trading(c,source.faction,target.faction))value+=18;
                    if(source.faction!=target.faction&&c.compact.allied(source.faction,target.faction))value+=14;
                    if(target.faction==source.faction)value+=3;
                }else value+=min(12,target.stock[Realm.PLACES[to].produce()]/3);
                // Send empty or loaded tonnage back toward a grain port when
                // the army is short. The next leg must still buy its goods.
                if(Realm.PLACES[to].produce()==0&&target.stock[0]>12&&hungry(c,from))value+=24;
                if(sea.boundFor(to))value-=7;
            }
            if(value>best){best=value;chosen=to;}
        }
        return chosen;
    }
    static boolean screen(Campaign c,NavalTraffic sea,int from,int to,int product,int price){
        int side=ministry(c,from);
        if(side<0||sea.hired(c,side)||NavalOrders.closed(c,to))return false;
        var n=c.war.nations[side];
        boolean ration=product==0&&hungry(c,to);
        boolean valuable=price>=28||n.target==to||n.raid==to;
        boolean standby=n.policy==HOLD||n.policy==REST;
        boolean raid=sea.danger(from)+sea.danger(to)>0;
        if(!ration&&!raid&&(!standby||!valuable))return false;
        // Retain one market emergency purchase plus the next army payroll.
        int reserve=S+(S*c.war.armed(c,side)+11)/22;
        return n.treasury>=reserve+ESCORT_COST;
    }
    static int reserve(Campaign c,int id,int bread){
        if(bread<=0||closed(c,id)||!hungry(c,id))return 0;
        int side=c.sites.get(id).faction;
        var s=c.sites.get(id);var n=c.war.nations[side];
        // Keep the household floor and the ordinary emergency programme
        // intact. No forced requisition, no double taxation of imports.
        int take=min(2,min(bread,min(60-n.food,s.stock[0]-20)));
        if(take<=0||c.compact.decrees.taxFree(c,id))return 0;
        int due=0;
        for(int i=0;i<take;i++)due+=s.price(0,s.stock[0]-i,true);
        int pay=(S*c.war.armed(c,side)+11)/22;
        if(n.treasury<S+pay+due)return 0;
        n.treasury-=due;s.cash+=due;
        s.stock[0]-=take;n.food+=take;
        return take;
    }
}
