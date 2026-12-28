package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;
import static java.lang.Math.*;
import java.util.Objects;

/** Exercise the campaign/duel ticket boundary with real routes and bolts.
 * Only the hand-to-hand finish is abstracted as no surviving attackers. */
public final class PrizeChecks {
    private PrizeChecks(){}
    private static int checks,saves;
    private static Class<?> type;
    private static Object gson;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static String encode(Campaign c)throws ReflectiveOperationException {
        return (String)type.getMethod("toJson",Object.class).invoke(gson,c);
    }
    private static Campaign read(String json)throws ReflectiveOperationException {
        return (Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
    }
    private static Campaign roundtrip(Campaign c)throws Exception {
        check(c.naval.valid(c)&&c.mission.valid(c)&&c.roster.valid(c),"invalid tow or crew");
        if(type==null)return c;
        String json=encode(c);
        String naval=(String)type.getMethod("toJson",Object.class).invoke(gson,c.naval);
        check(!naval.contains("\"witnessTicket\":")&&!naval.contains("\"witness\":"),"temporary proof persisted");
        var d=read(json);
        check(d.naval.valid(d)&&d.mission.valid(d)&&d.roster.valid(d),"roundtrip rejected");
        check(Objects.equals(c.naval.tow(),d.naval.tow())&&Objects.equals(c.naval.salvage.prize(),d.naval.salvage.prize())&&
            c.naval.traffic.cleared()==d.naval.traffic.cleared()&&c.naval.fleet.count()==d.naval.fleet.count()&&
            c.naval.hp()==d.naval.hp()&&c.naval.hold()==d.naval.hold()&&c.gold==d.gold&&c.random==d.random&&c.time==d.time,
            "ship or award changed on reload");
        saves++;return d;
    }
    private static Offer pay(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"order "+code+": "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c)&&c.mission.valid(c),"bad order "+code);
        return q;
    }
    private static Campaign patrolShip(int id,boolean dressed){
        var c=Campaign.create(143748L);var dock=Realm.PLACES[30];
        c.setFoot(dock.bx(),dock.bz(),true);c.command("speed",4,0);
        if(id==4){
            c.command("wait",20,0);
            for(int i=0;i<500&&c.time<260;i++)c.tick();
            if(dressed){c.command("wear",4,1);c.command("wear",0,2);c.command("wear",3,1);}
        }
        pay(c,BUY);pay(c,patrol(35,id));
        for(int i=0;i<900&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.contact()==id,"no contact with "+id);
        return c;
    }
    private static NavalDuel fight(Campaign c,int volleys){
        var d=new NavalDuel(c);int fired=0;
        for(int t=0;t<900&&!d.ended()&&!d.boarded();t++){
            boolean fire=d.canFire()&&fired<volleys;
            if(fire)fired++;
            d.step(0,volleys>=6?-1:1,fire||d.close()&&t%3==0,3);
        }
        if(d.boarded())d.step(0,0,false,0);
        check(d.phase()==NavalDuel.Phase.WON&&d.boarded()==(volleys<6),"wrong combat result");
        return d;
    }
    private static void outcome(Campaign c,NavalDuel d,int outcome){
        c.mission.settle(c,outcome,d.own.hp(),d.boarded(),new int[4],0,d.merchant.hp(),new int[4]);
    }
    private static void coast(Campaign c){
        if(c.paused)c.command("pause",0,0);
        for(int t=0;t<1500&&c.naval.sailing()&&!c.paused;t++){
            c.tick();check(c.naval.valid(c)&&c.mission.valid(c),"invalid tow at "+c.time);
        }
        check(c.paused&&!c.naval.sailing()&&c.naval.moored()==c.here,"no arrival");
    }
    private static Campaign take(int id,int shots,boolean dressed,boolean dock)throws Exception {
        var c=roundtrip(patrolShip(id,dressed));var d=fight(c,shots);
        int ticket=c.mission.serial;var goods=c.naval.salvage.taken(id);
        d.account(c,ticket);check(c.naval.tow()==null,"awarded before settlement");
        long random=c.random;
        outcome(c,d,SUCCESS);
        var p=c.naval.tow();
        check(p!=null&&p.raider()==id&&p.hp()==d.foe.hp()&&p.voyage()==c.naval.trips()&&p.seized()==c.time&&
            c.naval.victories()==1&&c.naval.traffic.cleared()==1&&c.naval.traffic.at(c,id)==null&&
            c.random==random&&c.naval.hp()==d.own.hp()&&Objects.equals(c.naval.salvage.prize(),goods),"bad award");
        int gold=c.gold;
        d.account(c,ticket);outcome(c,d,SUCCESS);
        check(c.gold==gold&&c.naval.tow().equals(p)&&c.naval.traffic.cleared()==1,"replayed duel");
        c=roundtrip(c);
        check(c.naval.offer(c,CAST_OFF).enabled()&&!c.naval.offer(c,SCRAP).enabled()&&
            !c.naval.offer(c,DISMANTLE).enabled()&&!c.naval.offer(c,CONVERT).enabled(),"sea sale");
        if(dock){
            coast(c);check(c.here==35&&p.equals(c.naval.tow()),"hull not brought home");c=roundtrip(c);
        }
        return c;
    }
    private static void noWitness()throws Exception {
        for(int branch=0;branch<7;branch++){
            var c=patrolShip(3,false);var d=fight(c,branch==0?6:1);
            if(branch==1)d.account(c,c.mission.serial+1);
            else if(branch!=2)d.account(c,c.mission.serial);
            if(branch==3){if(type==null)continue;c=roundtrip(c);}
            outcome(c,d,branch==4?WITHDRAW:branch==5?FAILURE:branch==6?INJURY:SUCCESS);
            check(c.naval.tow()==null&&!c.naval.offer(c,CAST_OFF).enabled()&&c.naval.valid(c),"unearned hull "+branch);
            if(branch==0)check(d.foe.hp()==0&&c.naval.traffic.cleared()==1,"sinking failed");
        }
        var c=Campaign.create(143748);var q=Realm.PLACES[30];c.setFoot(q.bx(),q.bz(),true);
        pay(c,BUY);pay(c,sail(35,CONVOY));
        for(int i=0;i<200&&!c.mission.active();i++)c.tick();
        check(c.naval.contact()==-1&&c.naval.engaged(c),"wanted an unmarked escort encounter");
        var d=fight(c,0);d.account(c,c.mission.serial);outcome(c,d,SUCCESS);
        check(c.naval.tow()==null&&c.naval.victories()==1&&c.naval.traffic.cleared()==0,"repeatable scripted hull");
    }
    private static void fit(int id,int shots)throws Exception {
        var c=take(id,shots,id==4&&shots==0,true);var n=c.naval;
        var p=n.tow();int crew=c.count(),gold=c.gold,sales=c.sales;
        var salvage=n.salvage.prize();var q=n.offer(c,CONVERT);
        check(q.enabled()&&q.quantity()==p.hp()*NavalFleet.FRAME/p.maximum()&&q.cost()<n.fleet.price(NavalFleet.BUILD),"bad dock quote");
        check(!n.offer(c,sail(30,CONVOY)).enabled()&&!n.offer(c,sail(30,TRADE)).enabled()&&
            !n.offer(c,patrol(30,4)).enabled(),"second pursuit before release");
        if(id==4&&shots==0){
            check(salvage!=null&&gold==43&&q.cost()==42,"unaffordable restitution fixture");
            var cash=c.gold;pay(c,RESTORE);
            check(n.salvage.returned()==1&&n.salvage.prize()==null&&p.equals(n.tow()),"returning goods scrapped the ship");
            c.command("naval",CONVERT,q.stamp());check(p.equals(n.tow())&&c.gold==cash,"accepted expired quote");
            q=n.offer(c,CONVERT);salvage=null;
        }
        c.command("naval",CONVERT,q.stamp());c.command("naval",CONVERT,q.stamp());
        check(n.tow()==null&&n.fleet.count()==1&&n.fleet.hull(0)==p.frame()&&n.fleet.manned(c)==1&&
            c.count()==crew&&c.gold==gold-q.cost()&&c.sales==sales&&Objects.equals(n.salvage.prize(),salvage)&&
            !n.fleet.belt()&&!n.fleet.bow(),"conversion duplicated a hull, crew or arms");
        c=roundtrip(c);
        check(c.naval.fleet.hull(0)==p.frame(),"damage was reset");
        if(shots>0){
            int charge=c.naval.offer(c,REPAIR).cost();
            check(charge==(c.naval.fleet.missing()+c.naval.maxHull()-c.naval.hp()+2)/3,"unpaid repair");
            pay(c,REPAIR);check(c.naval.fleet.hull(0)==NavalFleet.FRAME&&c.naval.hp()==c.naval.maxHull(),"missed cutter");
        }
        System.out.printf("PRIZE_FIT id=%d prize=%d/%d cutter=%d cost=%d crew=%d%n",id,p.hp(),p.maximum(),p.frame(),q.cost(),crew);
    }
    private static void full()throws Exception {
        var c=take(4,1,false,true);var n=c.naval;
        var prize=n.tow();var order=n.offer(c,CONVERT);
        c.gold=order.cost()-1;
        c.command("naval",CONVERT,order.stamp());
        check(n.tow().equals(prize)&&c.gold==order.cost()-1&&n.fleet.count()==0,"payment overdraw");
        c.gold=250;pay(c,NavalFleet.BUILD);pay(c,NavalFleet.BUILD);
        var store=c.sites.get(c.here);int before=c.gold,cash=store.cash;
        check(!n.offer(c,CONVERT).enabled()&&n.fleet.count()==2,"extra berth");
        var sale=n.offer(c,SCRAP);
        check(sale.enabled()&&sale.income()>0,"no actual port demand");
        store.cash=sale.income()-1;
        c.command("naval",SCRAP,sale.stamp());
        check(!n.offer(c,SCRAP).enabled()&&prize.equals(n.tow())&&c.gold==before&&store.cash==sale.income()-1,"part payment");
        store.cash=cash;
        int wood=store.stock[2],ore=store.stock[5],lord=store.lord;
        store.stock[2]+=store.space(2);
        c.command("naval",SCRAP,sale.stamp());
        check(!n.offer(c,SCRAP).enabled()&&n.tow()!=null&&store.stock[5]==ore&&c.gold==before,"full timber market");
        store.stock[2]=wood;store.stock[5]+=store.space(5);
        check(!n.offer(c,SCRAP).enabled(),"full iron market");
        store.stock[2]=51;store.stock[5]=36;
        check(!n.offer(c,SCRAP).enabled(),"dump at oversupplied port");
        store.stock[2]=wood;store.stock[5]=ore;store.lord=Dominion.HOLDER;
        check(!n.offer(c,SCRAP).enabled(),"own treasury sale");
        store.lord=lord==0?1:0;
        c.command("naval",SCRAP,sale.stamp());
        check(prize.equals(n.tow())&&store.cash==cash,"old mandate worked");
        store.lord=lord;c.career.realm=4;
        check(!n.offer(c,SCRAP).enabled()&&!n.offer(c,DISMANTLE).enabled()&&n.offer(c,CAST_OFF).enabled(),"enemy dock");
        c.career.realm=-1;
        c=roundtrip(c);
        var recovered=c.naval.salvage.prize();
        var q=pay(c,SCRAP);
        c.command("naval",SCRAP,q.stamp());
        store=c.sites.get(c.here);
        check(store.cash==cash-q.income()&&c.gold==before+q.income()&&c.sales==q.income()&&
            store.stock[2]==wood+prize.timber()&&store.stock[5]==ore+prize.iron()&&c.naval.tow()==null&&
            c.naval.fleet.count()==2&&recovered!=null&&recovered.equals(c.naval.salvage.prize()),"bad scrap ledger");
        pay(c,RESTORE);check(c.naval.salvage.returned()==1,"scrap replaced return");
        roundtrip(c);
        System.out.printf("PRIZE_SCRAP timber=%d iron=%d paid=%d market=%d/%d%n",prize.timber(),prize.iron(),q.income(),cash,store.cash);
    }
    private static void repairs()throws Exception {
        var c=take(3,2,false,true);var n=c.naval;
        var old=n.offer(c,REPAIR);
        int hp=n.hp();
        pay(c,NavalFleet.BUILD);n.fleet.damage(0,35);int gold=c.gold;
        var q=pay(c,DISMANTLE);c.command("naval",DISMANTLE,q.stamp());
        check(q.quantity()>0&&n.hp()==hp+q.quantity()&&n.fleet.hull(0)==35&&n.tow()==null&&c.gold==gold,"flagship repair");
        c.command("naval",REPAIR,old.stamp());check(c.gold==gold,"old repair price");
        c=take(4,0,false,true);n=c.naval;
        pay(c,NavalFleet.BUILD);n.fleet.damage(0,12);
        int before=n.fleet.missing()+n.maxHull()-n.hp(),bound=n.tow().timberWork();
        gold=c.gold;q=pay(c,DISMANTLE);
        check(n.hp()==n.maxHull()&&n.fleet.missing()==before-bound&&c.gold==gold&&q.quantity()==bound,"leftover repairs");
        c=take(4,0,false,true);n=c.naval;pay(c,CAREEN);
        check(n.tow()!=null&&!n.offer(c,DISMANTLE).enabled(),"wasted repairs");
        c.gold=0;int time=c.time;
        pay(c,CAST_OFF);check(n.tow()==null&&c.gold==0&&c.time==time&&n.salvage.prize()!=null,"broke and stranded");
    }
    private static void passage()throws Exception {
        var c=take(3,0,false,false);var n=c.naval;
        double pace=n.pace(c);int gold=c.gold;
        var release=pay(c,CAST_OFF);c.command("naval",CAST_OFF,release.stamp());
        check(n.tow()==null&&n.pace(c)>pace&&abs(n.pace(c)*.72-pace)<1.e-7&&c.gold==gold,"no tow penalty");
        coast(c);
        c=take(4,0,false,true);
        check(!c.naval.offer(c,sail(NORTH,PASSAGE)).enabled()&&c.war.peace(c,4,5,90),"cross-border tow in wartime");
        pay(c,batch(STOW,0,2));
        var p=c.naval.tow();var recovered=c.naval.salvage.prize();
        var q=pay(c,sail(NORTH,PASSAGE));
        check(q.cost()>=4+2*2+p.freight(),"free passage");
        for(int i=0;i<80&&!c.naval.afloat();i++)c.tick();
        check(c.naval.afloat()&&!c.naval.offer(c,CAST_OFF).enabled(),"unpaused scuttle");
        c=roundtrip(c);
        c.war.liftTruce(c,4,5);check(c.war.declare(c,4,5),"war declaration");
        c.tick();check(c.naval.returning(),"passage ignored war");
        coast(c);c=roundtrip(c);
        check(c.here==35&&p.equals(c.naval.tow())&&recovered.equals(c.naval.salvage.prize())&&c.naval.hold()==2,"war erased tow or cargo");
        pay(c,sail(30,PASSAGE));coast(c);
        check(c.here==30&&p.equals(c.naval.tow())&&c.naval.hold()==2,"coastal relocation");
        var offer=c.naval.offer(c,CONVERT);
        check(offer.enabled(),"missing refit in domestic port");
        c.fronts.blockade=1;c.command("naval",CONVERT,offer.stamp());
        check(!c.naval.offer(c,SCRAP).enabled()&&!c.naval.offer(c,CONVERT).enabled()&&
            !c.naval.offer(c,DISMANTLE).enabled()&&c.naval.offer(c,CAST_OFF).enabled(),"ignored seal");
        c.fronts.blockade=0;pay(c,CONVERT);
        check(c.naval.hold()==2&&recovered.equals(c.naval.salvage.prize()),"refit lost own cargo");
    }
    /** A real sealed charge and a real buyer. Only the title and companion
     * status are arranged after the ship has returned to port. */
    private static void receipt()throws Exception {
        for(int job=0;job<5;job++){
            var c=take(4,0,false,true);var n=c.naval;
            var lot=n.salvage.prize();
            check(lot.source()==35,"changed manifest");
            if(job==1)c.sites.get(c.here).lord=Dominion.HOLDER;
            if(job==2){pay(c,sail(30,PASSAGE));coast(c);}
            if(job==3){c.tales.companion=4;c.tales.links[4].phase=Tales.FRIEND;}
            int old=c.gold,care=c.honour.value(c,Honour.CARE);
            n.calls.owner(c,"求援"); // An unrelated stale caption must not survive silence.
            var q=pay(c,job>=3?UNSEAL:AUCTION);
            String receipt=switch(job){
                case 0->"仓吏："+NavalText.line("仓吏","原港");
                case 2->"仓吏："+NavalText.line("仓吏","异地").replace("{原港}",c.sites.get(35).name);
                case 3->"赫娅："+NavalText.line("赫娅","拆封");
                default->"";
            };
            c=roundtrip(c);n=c.naval;
            check(n.calls.speech(c).equals(receipt)&&n.salvage.prize()==null&&c.gold==old+q.income()&&
                c.honour.value(c,Honour.CARE)==care,"incorrect speaker or transfer "+job+" "+n.calls.speech(c));
        }
    }
    private static void unseal()throws Exception {
        var c=take(4,0,false,false);
        check(!c.naval.offer(c,UNSEAL).enabled(),"opened at sea");
        coast(c);var n=c.naval;var log=n.salvage;
        var dock=c.sites.get(c.here);var lot=log.prize();var p=n.tow();
        int owner=log.recipient(c),trust=Relations.trust(c,owner),care=c.honour.value(c,Honour.CARE);
        int stock=dock.stock[lot.item()],silver=c.gold,sales=c.sales,bank=dock.cash;
        var restore=n.offer(c,RESTORE);var auction=n.offer(c,AUCTION);var release=n.offer(c,UNSEAL);
        check(restore.enabled()&&auction.enabled()&&release.enabled()&&release.cost()==0&&release.income()==0&&
            release.good()==lot.item()&&release.quantity()==lot.count(),"seal terms");
        dock.cash=0;
        check(n.offer(c,UNSEAL).enabled()&&!n.offer(c,AUCTION).enabled(),"split without a buyer");
        var moved=pay(c,UNSEAL);
        for(var stale:new Offer[]{restore,auction,moved})c.command("naval",stale.code(),stale.stamp());
        check(c.gold==silver&&c.sales==sales&&dock.cash==0&&dock.stock[lot.item()]==stock&&
            n.hold()==lot.count()&&n.good()==lot.item()&&n.purchaseCost()==0&&!n.offer(c,SELL).enabled()&&
            log.prize()==null&&log.returned()==0&&log.resold()==0&&log.recovered()==1&&
            p.equals(n.tow())&&c.honour.value(c,Honour.CARE)==care&&Relations.trust(c,owner)==trust,
            "unsealing paid twice or granted credit");
        dock.cash=bank;c=roundtrip(c);n=c.naval;dock=c.sites.get(c.here);
        check(!n.offer(c,AUCTION).enabled()&&!n.offer(c,RESTORE).enabled()&&!n.offer(c,UNSEAL).enabled(),"restored a broken seal");
        var sale=pay(c,SELL);c.command("naval",SELL,sale.stamp());
        check(sale.income()==auction.income()&&n.hold()==0&&c.gold==silver+sale.income()&&
            dock.stock[lot.item()]==stock+lot.count()&&dock.cash==bank-sale.income()&&
            c.honour.value(c,Honour.CARE)==care&&Relations.trust(c,owner)==trust,"sale does not balance");
        roundtrip(c);
        c=take(4,0,false,true);n=c.naval;log=n.salvage;lot=log.prize();
        var old=n.offer(c,UNSEAL);int item=lot.item(),count=lot.count(),other=(item+1)%Campaign.GOODS.length;
        pay(c,batch(PURCHASE,other,1));c.command("naval",UNSEAL,old.stamp());
        check(n.hold()==1&&n.good()==other&&lot.equals(log.prize())&&!n.offer(c,UNSEAL).enabled(),"mixed unrelated cargo");
        pay(c,SELL);
        pay(c,batch(PURCHASE,item,1));
        c.command("naval",UNSEAL,old.stamp());
        check(n.hold()==1&&n.purchaseCost()>0&&lot.equals(log.prize())&&n.offer(c,UNSEAL).enabled(),"stale transfer");
        pay(c,batch(PURCHASE,item,n.capacity()-count));
        check(n.capacity()-n.hold()==count-1&&!n.offer(c,UNSEAL).enabled()&&lot.equals(log.prize()),"partial transfer");
        pay(c,batch(OFFLOAD,item,1));pay(c,UNSEAL);
        check(n.hold()==n.capacity()&&n.good()==item&&n.purchaseCost()==0&&log.prize()==null,"wrong merged quantity or cost");
        roundtrip(c);
    }
    private static void freezeBill()throws Exception {
        var c=take(4,0,false,true);pay(c,CAST_OFF);
        var lot=c.naval.salvage.prize();int item=lot.item();
        pay(c,batch(PURCHASE,item,2));pay(c,sail(30,CARRY));c.tick();
        check(c.naval.sailing()&&!c.naval.offer(c,UNSEAL).enabled(),"merged into live trade receipt");
        pay(c,REVERSE);coast(c);
        c=roundtrip(c);
        var n=c.naval;var bill=n.latest();var site=c.sites.get(c.here);
        check(c.here==lot.source()&&bill!=null&&bill.stock()==2&&bill.priced(),"missing live return bill");
        var quote=n.offer(c,UNSEAL);
        int lord=site.lord;
        check(lord==n.salvage.recipient(c)&&lord>=0,"original recipient vanished");
        site.lord=-1;c.command("naval",UNSEAL,quote.stamp());
        check(n.hold()==2&&lot.equals(n.salvage.prize())&&n.offer(c,UNSEAL).enabled()&&n.salvage.recipient(c)<0,
            "honoured stale seal after recipient change");
        site.lord=lord;
        pay(c,UNSEAL);
        check(n.hold()==2+lot.count()&&n.purchaseCost()==0&&bill.equals(n.latest()),"altered settled manifest");
        c=roundtrip(c);var sold=pay(c,SELL);
        check(sold.quantity()==2+lot.count()&&bill.equals(c.naval.latest()),"sold recovered goods against old bill");
        c=take(4,0,false,true);n=c.naval;quote=n.offer(c,UNSEAL);
        c.war.burn(c,c.here,3);c.command("naval",UNSEAL,quote.stamp());
        check(!n.offer(c,UNSEAL).enabled()&&n.hold()==0&&lot.equals(n.salvage.prize()),"unsealed in a burnt port");
    }
    /** Two real departures, two losses at sea and two boarding actions.
     * The second is a different shipment of the same goods from the same
     * harbour. A deck may never silently replace the first set of papers. */
    private static void secondLot(boolean free)throws Exception {
        var c=take(4,0,false,true);var first=c.naval.salvage.prize();
        pay(c,CAST_OFF);
        if(free){
            pay(c,UNSEAL);
            check(!c.naval.offer(c,patrol(30,3)).enabled(),"unauthorised patrol");
            pay(c,UNLOAD);
        }
        int end=c.time+84*Campaign.PER_HOUR;
        while(c.time<end){
            int before=c.time;
            c.command("wait",2,0);for(int i=0;i<240&&!c.paused;i++)c.tick();
            check(c.time>before,"no advance to second patrol");
        }
        var next=c.naval.salvage.taken(3);
        check(next!=null&&next.item()==first.item()&&next.source()==first.source()&&
            next.lostAt()>first.lostAt()&&c.naval.traffic.raids()>=2,"second genuine shipment");
        pay(c,patrol(30,3));
        for(int i=0;i<1500&&c.naval.sailing()&&!c.paused&&!c.mission.active();i++)c.tick();
        check(c.naval.contact()==3&&c.naval.engaged(c)&&!c.naval.offer(c,UNSEAL).enabled(),"missed second raider");
        c=roundtrip(c);
        var d=new NavalDuel(c);
        for(int i=0;i<1200&&!d.ended()&&!d.boarded();i++)d.step(0,0,d.close(),c.mission.forecast(c));
        check(d.boarded(),"failed to grapple second raider");d.step(0,0,false,0);
        d.account(c,c.mission.serial);
        int inv=c.cargo[next.item()];
        outcome(c,d,SUCCESS);outcome(c,d,SUCCESS);
        var n=c.naval;
        check(n.receipt().contains(next.goods())&&n.receipt().contains("甲板已满")==!free&&
            n.receipt().contains("落水")==!free&&n.salvage.prize().equals(free?next:first)&&
            n.salvage.taken(3)==null&&n.salvage.recovered()==(free?2:1)&&n.victories()==2&&
            n.tow()!=null&&n.tow().raider()==3&&c.cargo[next.item()]==inv&&n.hold()==0,"second settlement "+n.receipt());
        roundtrip(c);
    }
    private static void corrupt()throws Exception {
        var c=take(3,1,false,false);var prize=c.naval.tow();
        String json=encode(c);
        String p=(String)type.getMethod("toJson",Object.class).invoke(gson,prize);
        for(String changed:new String[]{"{}",p.replace("\"raider\":3","\"raider\":2"),p.replace("\"hp\":61","\"hp\":85"),
            p.replace("\"hp\":61","\"hp\":0"),p.replace("\"voyage\":1","\"voyage\":2"),p.replace("\"seized\":72","\"seized\":999")}){
            var bad=read(json.replace(p,changed));
            check(!p.equals(changed)&&!bad.naval.valid(bad),"fabricated tow "+changed);
        }
        var old=read(json.replace("\"tow\":"+p+",",""));
        check(old.naval.valid(old)&&old.naval.tow()==null&&old.naval.victories()==1,"old battle granted a ship");
        coast(old);check(!old.naval.offer(old,CONVERT).enabled()&&old.naval.traffic.cleared()==1,"old award returned");
    }
    public static void main(String...args)throws Exception {
        try{type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();}
        catch(ClassNotFoundException omitted){System.out.println("PRIZE_SAVE skipped: no Gson");}
        noWitness();fit(3,1);fit(4,0);fit(4,2);full();repairs();passage();
        unseal();freezeBill();secondLot(false);secondLot(true);receipt();
        if(type!=null)corrupt();
        System.out.println("PRIZE_CHECKS assertions="+checks+" saves="+saves);
    }
}
