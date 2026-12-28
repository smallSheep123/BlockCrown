package cn.blockcrown.sim;

import static cn.blockcrown.sim.TradeGuide.*;

/** The bread icon must never move a party, reserve or mint goods, or quote a closed gate. */
public final class SupplyChecks {
    private static int checks;
    private static void check(boolean ok,String rule){
        checks++;
        if(!ok)throw new AssertionError(rule);
    }
    public static void main(String[] args){
        Campaign c=Campaign.create(143748);
        for(var s:c.sites)s.stock[0]=0;
        check(supply(c)==null,"all sold out");
        c.career.realm=0;
        int home=c.here;
        check(home>=0&&c.sites.get(home).faction==0,"home");
        var enemy=c.sites.get(2);
        enemy.stock[0]=99;
        check(!open(c,2)&&supply(c)==null,"hostile markets");
        c.compact.decrees.pass[2]=c.day()+1;
        check(open(c,2)&&supply(c).site()==2,"pass");
        c.compact.decrees.pass[2]=c.day();
        check(!open(c,2)&&supply(c)==null,"expired pass");
        var local=c.sites.get(home);
        local.stock[0]=1;
        check(supply(c).site()==home&&supply(c).quantity()==1,"last loaf");
        var town=c.sites.get(1);town.stock[0]=40;
        int time=c.time;
        var offer=supply(c);
        check(offer.site()==1&&offer.quantity()==c.dailyFood()*3,"three ration days");
        check(town.stock[0]==40&&local.stock[0]==1&&c.here==home&&c.time==time&&c.paused,"mutated campaign");
        c.domain.siege=3;
        check(!open(c,1)&&supply(c)==null,"player siege");
        c.domain.siege=-1;
        var guard=c.parties.stream().filter(p->p.kind==Dominion.NOBLE).findFirst().orElseThrow();
        guard.camp=1;
        check(!open(c,1)&&supply(c).site()==home,"avoid occupied gates");
        guard.camp=-1;local.stock[0]=30;
        check(supply(c).site()==home,"local quote");
        int previous=0;
        for(int qty=1;qty<=10;qty++)for(int cash=0;cash<=40;cash++){
            c.gold=cash;c.cargo[1]=0;c.cargo[0]=0;
            c.cargo[1]=c.capacity()-qty;
            local.stock[0]=20;
            town.stock[0]=0;
            var q=supply(c);
            int wallet=local.cash;
            c.command("buy",0,Math.min(c.dailyFood()*3,qty));
            int actual=c.cargo[0],paid=cash-c.gold;
            check(actual==20-local.stock[0]&&local.cash==wallet+paid,"conservation");
            check(q==null?actual==0:q.site()==home&&actual==q.quantity()&&paid==q.cost(),"quote and purchase "+qty+" "+cash);
            previous+=actual;
        }
        check(previous>0,"unexercised price ladder");
        c.gold=999;c.cargo[0]=0;c.cargo[1]=c.capacity();
        check(supply(c)==null,"full pack");
        System.out.println("SUPPLY_OK checks="+checks+" loaves="+previous);
    }
}
