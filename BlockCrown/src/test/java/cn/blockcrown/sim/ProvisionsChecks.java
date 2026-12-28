package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;
import static cn.blockcrown.sim.ArmyProvisions.*;

/** The public budget and the player can pick up the same week of food, never
 * twice. Inspect the actual merchant, goods and military stores after reload. */
public final class ProvisionsChecks {
    private static final int SIDE=0,POST=1,MARKET=4,GOODS=5;
    private static int checks;
    private static void ok(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
    private static Campaign fresh(){
        Campaign c=Campaign.create(143748);c.career.realm=SIDE;c.career.rank=3;c.gold=800;
        c.war.nations[SIDE].food=40;c.war.nations[SIDE].treasury=0;
        for(var s:c.sites){
            s.stock[0]=s.stock[1]=0;
            for(int i=2;i<Campaign.GOODS.length;i++)s.production[i]=0;
        }
        var a=c.sites.get(POST);var b=c.sites.get(MARKET);
        a.lord=1;a.stock[GOODS]=60;a.production[GOODS]=2;
        b.lord=2;b.stock[GOODS]=3;b.production[GOODS]=-2;
        b.stock[0]=6;b.stock[1]=46;
        c.domain.war(SIDE,b.faction,false);c.war.trade(c,SIDE,b.faction,28);
        return c;
    }
    private static String report(Campaign c){
        return CampaignCouncilChecks.lines(c,Statecraft.FIRST+SIDE);
    }
    private static Stories.Option quote(Campaign c){
        return CampaignCouncilChecks.option(c,Statecraft.FIRST+SIDE,2);
    }
    private static int assets(Campaign c,int item){
        int value=item<0?c.gold:0;
        for(var n:c.war.nations)value+=item<0?n.treasury:item==0?n.food:0;
        for(var s:c.sites)value+=item<0?s.cash:item==0?s.stock[0]+s.stock[1]:s.stock[item];
        return value;
    }
    private static void grant()throws Exception{
        var c=fresh();
        var n=c.war.nations[0];var b=c.sites.get(MARKET);
        int cash=b.cash,coin=assets(c,-1),food=assets(c,0);
        ok(!canBuy(c)&&quote(c).available()&&quote(c).hint().contains(b.name),"private funds "+quote(c));
        var old=quote(c);
        b.stock[1]=10;
        ok(!quote(c).available()&&quote(c).blocked().contains("市场"),"no real supplier");
        c.command("council",Statecraft.FIRST,old.packet());
        ok(n.food==40&&c.gold==800,"stale offer");
        b.stock[1]=46;
        var a=c.sites.get(POST);a.stock[0]=99;
        c.command("council",Statecraft.FIRST,old.packet());
        ok(n.food==40&&c.gold==800&&quote(c).hint().contains(a.name),"price redirected");
        a.stock[0]=0;
        CampaignCouncilChecks.sign(c,Statecraft.FIRST,2);
        ok(n.food==50&&c.gold==680&&b.cash==cash+S&&b.stock[0]==0&&b.stock[1]==42&&n.treasury==0,"sponsor accounting");
        ok(n.shipment.sponsored()&&n.shipment.valid(c)&&n.shipment.bread()==6,"receipt");
        ok(coin==assets(c,-1)&&food==assets(c,0),"conservation");
        c=CampaignCouncilChecks.reload(c);
        ok(report(c).contains("你垫付")&&report(c).contains("小麦 4"),"saved receipt "+report(c));
        c.time+=Campaign.PER_DAY*7;
        ok(!report(c).contains("你垫付"),"old report");
        n=c.war.nations[SIDE];n.treasury=S;
        ok(canBuy(c)&&buy(c,SIDE,false)&&n.food==60&&n.treasury==0&&c.gold==680,"cash purchase");
        ok(c.sites.get(MARKET).cash==cash+2*S&&!n.shipment.sponsored()&&n.shipment.valid(c),"public payment");
        n.food=MAX-WEEK+1;
        ok(!quote(c).available()&&!buy(c,SIDE,true)&&!swap(c),"full");
        n.food-=1;
        ok(quote(c).available()&&buy(c,SIDE,true)&&n.food==MAX,"capacity inclusive");
    }
    private static boolean canBuy(Campaign c){return WarEconomy.canBuy(c,SIDE);}
    private static boolean swap(Campaign c){return exchange(c,SIDE,WarRoutes.owned(c,SIDE));}
    private static void barter()throws Exception{
        for(int priceAt=2;priceAt<=40;priceAt++){
            Campaign c=fresh();
            var a=c.sites.get(POST);var b=c.sites.get(MARKET);
            b.stock[GOODS]=priceAt;
            int coin=assets(c,-1),food=assets(c,0),goods=assets(c,GOODS);
            int count=0,cost=0;
            while(cost<S){cost+=b.price(GOODS,b.stock[GOODS]+count,false);count++;}
            ok(swap(c),"surplus "+priceAt);
            var got=c.war.nations[SIDE].shipment;
            ok(got.from()==POST&&got.seller()==MARKET&&got.item()==GOODS&&got.valid(c)&&
                got.quantity()==count&&got.value()==cost&&a.stock[GOODS]==60-count&&b.stock[GOODS]==priceAt+count,"marginal offer");
            ok(c.war.nations[SIDE].food==50&&b.stock[0]==0&&b.stock[1]==42,"delivered");
            ok(coin==assets(c,-1)&&food==assets(c,0)&&goods==assets(c,GOODS),"barter conservation");
            if(priceAt%10==2){
                c=CampaignCouncilChecks.reload(c);
                ok(report(c).contains(a.name)&&report(c).contains(b.name)&&report(c).contains("换粮")&&report(c).contains("铁锭"),"barter report");
            }
        }
    }
    private static void locks(){
        for(int variant=0;variant<12;variant++){
            var c=fresh();var a=c.sites.get(POST);var b=c.sites.get(MARKET);
            switch(variant){
                case 0->a.lord=HOLDER;
                case 1->b.lord=HOLDER;
                case 2->c.domain.siege=MARKET;
                case 3->c.domain.siege=POST;
                case 4->c.war.burn(c,MARKET,7);
                case 5->a.stock[GOODS]=24;
                case 6->a.production[GOODS]=0;
                case 7->b.production[GOODS]=0;
                case 8->b.stock[GOODS]+=b.space(GOODS)-1;
                case 9->b.stock[1]=27;
                case 10->c.domain.war(SIDE,b.faction,true);
                case 11->{c.domain.war(SIDE,b.faction,true);ok(c.war.pause(c,SIDE,b.faction,5),"truce");}
            }
            int food=assets(c,0),goods=assets(c,GOODS);
            ok(!swap(c)&&food==assets(c,0)&&goods==assets(c,GOODS)&&c.war.nations[0].shipment==null,"forbidden swap "+variant);
            if(variant==2||variant==4||variant>=10)ok(!buy(c,SIDE,true)&&c.gold==800,"forbidden silver "+variant);
        }
    }
    public static void main(String[] args)throws Exception{
        grant();barter();locks();
        System.out.println("PROVISIONS_OK checks="+checks+" rates=39 exclusions=12 realFood=true realSilver=true");
    }
}
