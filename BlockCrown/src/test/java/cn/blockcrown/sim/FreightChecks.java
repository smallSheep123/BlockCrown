package cn.blockcrown.sim;

import static cn.blockcrown.sim.Enterprise.*;
import static cn.blockcrown.sim.Naval.*;

/** Two-way invoices and own-account transport. Every order goes through the campaign. */
public final class FreightChecks {
    private FreightChecks(){}
    private static int assertions,saves;
    private static Object gson;
    private static Class<?> codec;
    private static void check(boolean ok,String message){
        assertions++;
        if(!ok)throw new AssertionError(message);
    }
    private static Campaign restore(Campaign c)throws ReflectiveOperationException{
        check(c.enterprise.valid(c)&&c.naval.valid(c),"invalid freight before save");
        if(codec==null)return c;
        var write=codec.getMethod("toJson",Object.class);
        var read=codec.getMethod("fromJson",String.class,Class.class);
        Campaign after=(Campaign)read.invoke(gson,write.invoke(gson,c),Campaign.class);
        check(after.enterprise.valid(after)&&after.naval.valid(after)&&after.time==c.time&&after.gold==c.gold&&after.sales==c.sales&&after.random==c.random,
            "loaded account diverged");
        check(write.invoke(gson,c.enterprise).equals(write.invoke(gson,after.enterprise))&&
            write.invoke(gson,c.naval).equals(write.invoke(gson,after.naval)),"changed terms on load");
        saves++;
        return after;
    }
    private static Enterprise.Offer road(Campaign c,int code){
        var q=c.enterprise.offer(c,code);
        check(q.enabled(),q.code()+" / "+q.block());
        c.command("enterprise",code,q.stamp());
        check(c.enterprise.valid(c),"bad road terms "+code);
        return q;
    }
    private static Campaign depart(){
        var c=Campaign.create(143748L);
        for(var p:c.parties)if(p.kind==1)p.inactiveUntil=20000;
        var q=c.enterprise.routes(c).stream().filter(Enterprise.Offer::enabled).findFirst().orElseThrow();
        road(c,q.code());
        return c;
    }
    private static void advance(Campaign c){
        c.time++;c.enterprise.watch(c);
    }
    private static void leg(Campaign c){
        var f=c.enterprise.freight();boolean back=f.back();int ticks=0;
        while(f.moving()&&f.back()==back&&++ticks<=3000)advance(c);
        check(ticks>0&&ticks<=3000&&c.enterprise.valid(c),"cart stalled");
    }
    private static void twoWay()throws ReflectiveOperationException{
        Campaign c=restore(depart());
        var f=c.enterprise.freight();
        var s=c.sites.get(f.market());
        int item=f.original(),g=item==2?5:2;
        int cash=s.cash,gold=c.gold,n=s.stock[g],out=s.stock[item];
        check(f.order()==null&&f.waiting(c)&&!c.enterprise.offer(c,RETURN+item).enabled(),"old/no-order state");
        var q=road(c,RETURN+g);
        check(c.gold==gold&&s.cash==cash&&s.stock[g]==n&&q.cost()==0,"reserved silver or stock");
        check(f.order().limit()==q.amount()&&f.order().ceiling()==q.fee()&&!c.enterprise.offer(c,RETURN+g).enabled(),"missed terms");
        road(c,CANCEL_RETURN);c.command("enterprise",q.code(),q.stamp());
        check(f.order()==null&&c.gold==gold,"replayed instruction");
        q=road(c,RETURN+g);
        c=restore(c);f=c.enterprise.freight();s=c.sites.get(f.market());
        advance(c);
        check(!f.waiting(c)&&!c.enterprise.offer(c,CANCEL_RETURN).enabled(),"late change");
        int gross=Enterprise.sale(s,item,f.sent(),cash).value();
        leg(c);
        int invoice=0;
        for(int i=0;i<q.amount();i++)invoice+=s.price(g,n-i,true);
        check(f.loadedBack()&&f.order().bought()==q.amount()&&f.cargo()==q.amount()&&f.order().paid()==invoice,"return lot");
        check(f.item()==g&&f.original()==item&&s.stock[g]+f.cargo()==n&&s.stock[item]==out+f.sent(),"duplicated goods");
        check(c.sales==0&&c.gold==gold&&f.balance()==gross-invoice&&s.cash+f.balance()==cash,"escrow balance");
        c=restore(c);f=c.enterprise.freight();leg(c);
        var home=c.sites.get(f.home());
        int opening=home.stock[g],till=home.cash,balance=f.balance(),spent=f.cost();
        int cashBefore=c.gold;
        var sale=road(c,RESALE);
        check(home.stock[g]==opening+sale.amount()&&home.cash+sale.gross()==till&&sale.amount()==q.amount(),"resale");
        check(c.sales==sale.gross(),"uncollected balance credited");
        if(balance>0){
            var settle=road(c,COLLECT);
            c=restore(c);
            c.command("enterprise",COLLECT,settle.stamp());
        }
        c.command("enterprise",RESALE,sale.stamp());
        check(c.sales==sale.gross()+balance,"gross turnover or double credit");
        check(c.enterprise.freight()==null&&c.gold==cashBefore+balance+sale.gross(),"duplicate settlement");
        check(c.enterprise.margins()==balance+sale.gross()-spent&&f.net()==c.enterprise.margins(),"net included unbought goods");
        System.out.println("FREIGHT_OUT sold="+gross+" bought="+invoice+" qty="+sale.amount()+" cash="+balance+" sale="+sale.gross()+" net="+f.net());
    }
    private static void refuse(){
        for(int variant=0;variant<5;variant++){
            var c=depart();var f=c.enterprise.freight();var s=c.sites.get(f.market());
            int g=f.item()==2?5:2;
            var q=road(c,RETURN+g);
            switch(variant){
                case 0->s.cash=s.sell(f.item());
                case 1->s.stock[g]=0;
                case 2->c.domain.siege=f.market();
                case 3->c.domain.siege=f.home();
                case 4->{while(s.stock[g]>0&&s.buy(g)<=q.fee())s.stock[g]--;}
            }
            int n=s.stock[g],gold=c.gold,cash=s.cash;
            leg(c);
            check(f.item()==f.original()&&!f.loadedBack()&&s.stock[g]==n&&cash==s.cash+f.balance()&&gold==c.gold,"unsafe purchase "+variant);
            if(variant==0)check(f.sold()==1&&f.cargo()==f.sent()-1,"mixed unsold goods");
            if(variant==2)check(f.barred()&&f.cargo()==f.sent(),"embargo ignored");
            leg(c);
            int credit=f.balance();
            check(c.sales==0,"cargo credited before settlement");
            c.domain.siege=-1; // lift the synthetic blockade before settling
            if(credit>0)road(c,COLLECT);
            if(f.cargo()>0)road(c,ABANDON);
            check(c.sales==credit,"unpaid goods credited "+variant);
        }
    }
    private static void ambush()throws ReflectiveOperationException{
        Campaign c=depart();
        var f=c.enterprise.freight();
        var s=c.sites.get(f.market());
        int g=2;
        int proceeds=Enterprise.sale(s,f.item(),f.sent(),s.cash).value();
        // Use a real price ladder where the return invoice consumes the purse.
        boolean fit=false;
        for(int n=1;n<=40&&!fit;n++){
            int cost=0;
            for(int i=0;i<Math.min(n,Enterprise.LOAD);i++){
                cost+=s.price(g,n-i,true);
                if(cost==proceeds){s.stock[g]=n;fit=true;break;}
                if(cost>proceeds)break;
            }
        }
        check(fit,"test requires an exact return invoice");
        road(c,RETURN+g);leg(c);
        check(f.balance()==0&&f.loadedBack()&&f.cargo()>4,"empty return hold");
        var band=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        for(int i=0;i<10;i++)advance(c);
        band.x=f.x();band.y=f.y();band.inactiveUntil=0;band.count=8;
        advance(c);
        check(f.order().missing()==4&&f.order().bought()==f.cargo()+4&&f.original()!=g&&f.sent()==f.sold(),
            "return loss assigned to wrong goods");
        c=restore(c);leg(c);f=c.enterprise.freight();
        int onFoot=c.cargo[g],left=f.cargo();
        road(c,UNPACK);
        check(c.sales==0&&c.cargo[g]==onFoot+left&&c.enterprise.freight()==null&&c.enterprise.margins()==-f.cost(),"duplicate returned cargo");
    }
    private static Naval.Offer ship(Campaign c,int op){
        var q=c.naval.offer(c,op);check(q.enabled(),op+" / "+q.block());
        c.command("naval",op,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"bad naval action "+op);
        return q;
    }
    private static Campaign boat(){
        var c=Campaign.create(143748L);
        var a=Realm.PLACES[30];c.setFoot(a.bx(),a.bz(),true);
        ship(c,BUY);
        return c;
    }
    private static void travel(Campaign c){
        int ticks=0;
        while(c.naval.sailing()&&++ticks<=6000){
            if(c.mission.active())c.mission.settle(c,FieldMission.SUCCESS,72,false,new int[4],0,0,new int[4]);
            if(c.paused)c.command("pause",0,0);
            c.tick();
            check(c.naval.valid(c)&&c.mission.valid(c),"invalid transport "+c.naval.status(c));
        }
        check(ticks>0&&ticks<=6000,"ship stalled");
    }
    private static void shipload()throws ReflectiveOperationException{
        var c=boat();
        int food=c.cargo[0],g=0;
        check(food>=3&&!c.naval.offer(c,sail(35,CARRY)).enabled(),"empty vessel");
        for(int op:new int[]{-1,STOW,STOW+29,PURCHASE+180,OFFLOAD+299,Integer.MIN_VALUE,Integer.MAX_VALUE})
            check(!c.naval.offer(c,op).enabled(),"unsafe op "+op);
        var empty=c.naval.offer(c,sail(35,PASSAGE));int gold=c.gold;
        var q=ship(c,batch(STOW,g,3));c.command("naval",q.code(),q.stamp());
        check(c.cargo[g]+3==food&&c.naval.hold()==3&&c.gold==gold,"bag to boat");
        check(c.naval.offer(c,sail(35,PASSAGE)).cost()==empty.cost()+6,"cargo on safe route free");
        check(!c.naval.offer(c,batch(PURCHASE,2,1)).enabled()&&!c.naval.offer(c,batch(OFFLOAD,0,4)).enabled(),"hold type or count");
        ship(c,batch(OFFLOAD,g,1));
        check(c.cargo[g]==food-2&&c.naval.hold()==2,"partial unload");
        var s=c.sites.get(30);int n=s.stock[g],cash=s.cash;
        int price=s.price(g,n,true)+s.price(g,n-1,true);
        var purchase=ship(c,batch(PURCHASE,g,2));
        check(purchase.cost()==price&&s.stock[g]==n-2&&s.cash==cash+price&&gold==c.gold+price&&c.naval.hold()==4,"price ladder");
        check(!c.naval.offer(c,batch(PURCHASE,g,11)).enabled()&&!c.naval.offer(c,sail(35,TRADE)).enabled(),"overbooking");
        gold=c.gold;ship(c,sail(35,CARRY));
        check(c.naval.sailing()&&c.gold==gold&&s.stock[g]==n-2,"second debit");
        c=restore(c);travel(c);c=restore(c);
        check(c.here==35&&c.naval.moored()==35&&c.naval.hold()==4&&c.naval.good()==g,"unsolicited sale");
        int onFoot=c.cargo[g];
        ship(c,batch(OFFLOAD,g,3));
        check(c.cargo[g]==onFoot+3&&c.naval.hold()==1,"destination split");
        check(c.sales==0,"stow, transport, unload or battle reward counted as sale");
        gold=c.gold;var sale=ship(c,SELL);check(c.gold==gold+sale.income()&&c.naval.hold()==0&&c.naval.good()==-1,"leftover sale");
        c.command("naval",sale.code(),sale.stamp());check(c.sales==sale.income()&&c.gold==gold+sale.income(),"replayed ship sale");
        System.out.println("FREIGHT_SHIP carried=4 unloaded=3 sold=1 port="+c.here);
    }
    private static void visit(Campaign c,int id){
        var a=Realm.PLACES[id];c.setFoot(a.bx(),a.bz(),true);
        check(c.here==id,"not on site "+id);
    }
    private static void talk(Campaign c,int action){
        c.command("talk",1,Tales.token(c.tales.links[1],action));
    }
    /** Proof is based on receipts since acceptance, not location. Showing
     * that proof still requires reaching the agreed meeting place. */
    private static void proof()throws ReflectiveOperationException{
        var c=depart();
        visit(c,Roadfolk.ALL[1].home());talk(c,Tales.COURT);
        check(c.tales.active==1&&c.tales.links[1].base==0,"missing trade agreement");
        int destination=c.tales.destination(1);
        leg(c);leg(c);c=restore(c);
        var f=c.enterprise.freight();int total=f.balance();
        check(total>=45&&c.sales==0&&c.gold+total<300,"receipt fixture");
        visit(c,destination);talk(c,Tales.PROOF);
        check(c.tales.active==1,"credited a promised receipt");
        visit(c,0);check(c.here!=destination,"remote proof fixture");
        var receipt=road(c,COLLECT);c=restore(c);
        c.command("enterprise",COLLECT,receipt.stamp());
        talk(c,Tales.PROOF);
        check(c.sales==total&&c.tales.active==1,"submitted from a different settlement");
        visit(c,destination);talk(c,Tales.PROOF);
        check(c.tales.active<0&&c.tales.links[1].phase==Tales.VERDICT,"true receipt not accepted");
        System.out.println("FREIGHT_PROOF receipt="+total+" appointment="+destination+" replay=0");
    }
    private static void dearth(Campaign c,int id){
        var market=c.sites.get(id);
        market.stock[0]=1;market.cash=1000;
        c.war.nations[market.faction].food=10;
        c.tales.links[4].phase=Tales.FRIEND;c.tales.companion=4;
        c.stories.warn(c,4);
        check(!c.stories.estranged(4)&&c.tales.with(4),"warning fixture");
    }
    private static void foodRules(){
        for(boolean onSite:new boolean[]{false,true}){
            var c=Campaign.create(143748L);dearth(c,1);
            for(var p:c.parties)if(p.kind==1)p.inactiveUntil=20000;
            var invoice=road(c,hire(1,0));var f=c.enterprise.freight();
            check(invoice.gross()>5*invoice.amount(),"ordinary price fixture");
            if(onSite){
                road(c,ESCORT);c.command("speed",4,0);
                int steps=0;while(!c.paused&&++steps<=2000)c.tick();
                check(c.here==1&&steps<2000,"did not reach the buyer");
            }else leg(c);
            check(f.back()&&f.sold()==f.sent()&&c.sales==0&&c.stories.estranged(4)==onSite,"remote warning or missed witnessed sale");
            leg(c);
            // Collect at the destination even for the absent seller.
            visit(c,1);int amount=f.balance();
            road(c,COLLECT);
            check(c.sales==amount&&c.stories.estranged(4)==onSite,"collection mistaken for selling grain");

            c=depart();f=c.enterprise.freight();
            check(f.original()!=0,"outbound grain fixture");
            road(c,RETURN);leg(c);leg(c);
            check(f.cargo()>0&&f.item()==0,"missing grain backhaul");
            dearth(c,0);
            if(!onSite)visit(c,1);
            var payout=road(c,RESALE);c.command("enterprise",RESALE,payout.stamp());
            check(payout.gross()>5*payout.amount()&&c.sales==payout.gross()&&c.stories.estranged(4)==onSite,
                "wrong market on return sale");
        }
        var c=boat();
        ship(c,batch(STOW,0,3));dearth(c,c.here);
        var q=ship(c,SELL);
        check(c.sales==q.income()&&c.stories.estranged(4),"ship's grain sale ignored");
    }
    private static void automatic(){
        var c=boat();
        var q=ship(c,sail(35,TRADE+2));
        var buyer=c.sites.get(35);buyer.cash=1000;
        int inventory=buyer.stock[2],money=buyer.cash;
        int expected=Enterprise.sale(buyer,2,q.quantity(),money).value();
        check(c.sales==0&&expected>0,"credited on departure");
        for(int i=0;c.naval.sailing()&&i<500;i++){
            if(c.mission.active())c.mission.settle(c,FieldMission.SUCCESS,72,false,new int[4],0,0,new int[4]);
            c.time++;c.naval.advance(c);
        }
        check(c.here==35&&buyer.stock[2]==inventory+q.quantity()&&buyer.cash==money-expected&&
            c.sales==expected&&c.naval.hold()==0,"wrong automatic sale proceeds");
    }
    public static void main(String[] args)throws Exception{
        try{codec=Class.forName("com.google.gson.Gson");gson=codec.getConstructor().newInstance();}
        catch(ClassNotFoundException ignored){System.out.println("FREIGHT_SAVE skipped: no Gson");}
        twoWay();refuse();ambush();shipload();proof();foodRules();automatic();
        System.out.println("FREIGHT_OK assertions="+assertions+" saves="+saves);
    }
}
