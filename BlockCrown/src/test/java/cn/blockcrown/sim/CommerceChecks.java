package cn.blockcrown.sim;

import static cn.blockcrown.sim.Enterprise.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.Naval.*;

/** Player price comparisons, exact lots, cash losses and receipts without a game client. */
public final class CommerceChecks {
    private static int assertions,saves,quotes,sailings;
    private static Object gson;
    private static java.lang.reflect.Method encode,decode;
    private static void check(boolean b,String why){assertions++;if(!b)throw new AssertionError(why);}
    private static Campaign at(int site){
        Campaign c=Campaign.create(143748L);
        var t=Realm.PLACES[site];c.setFoot(t.bx(),t.bz(),true);
        check(c.here==site&&c.paused,"start "+site);return c;
    }
    private static String raw(Campaign c){
        try{return (String)encode.invoke(gson,c);}catch(Exception ex){throw new AssertionError(ex);}
    }
    private static Campaign read(String data){
        try{return (Campaign)decode.invoke(gson,data,Campaign.class);}catch(Exception ex){throw new AssertionError(ex);}
    }
    private static Campaign reload(Campaign c){
        check(c.naval.valid(c)&&c.enterprise.valid(c)&&c.mission.valid(c),"bad save before "+c.message);
        if(gson==null)return c;
        Campaign d=read(raw(c));
        check(d.naval.valid(d)&&d.enterprise.valid(d)&&d.mission.valid(d)&&d.random==c.random&&
            d.gold==c.gold&&d.sales==c.sales&&java.util.Objects.equals(d.enterprise.latest(),c.enterprise.latest())&&
            java.util.Objects.equals(d.naval.latest(),c.naval.latest())&&java.util.Objects.equals(d.naval.underway(),c.naval.underway()),
            "bad save after "+c.message);
        saves++;return d;
    }
    private static int purchase(Campaign.Site s,int item,int n){
        int cost=0;
        for(int a=0;a<n;a++)cost+=s.price(item,s.stock[item]-a,true);
        return cost;
    }
    private static Enterprise.Offer cart(Campaign c,int code){
        var q=c.enterprise.offer(c,code);
        check(q.enabled(),"cart "+code+" "+q.block());
        c.command("enterprise",code,q.stamp());
        int gold=c.gold,sales=c.sales;
        c.command("enterprise",code,q.stamp());
        check(c.gold==gold&&c.sales==sales&&c.enterprise.valid(c),"replay cart "+code);
        return q;
    }
    private static void leg(Campaign c){
        var f=c.enterprise.freight();
        boolean back=f.back();int n=0;
        while(f.back()==back&&f.moving()&&n++<2500){c.time++;c.enterprise.watch(c);}
        check(n>0&&n<2500&&c.enterprise.valid(c),"stuck cart");
    }
    private static Campaign cartStart(){
        var c=at(1);c.gold=500;
        for(var p:c.parties)if(p.kind==1)p.inactiveUntil=10000;
        return c;
    }
    private static void raid(Campaign c){
        var b=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        var f=c.enterprise.freight();
        for(int t=0;t<20;t++){c.time++;c.enterprise.watch(c);}
        b.x=f.x();b.y=f.y();b.inactiveUntil=0;b.count=6;
        c.time++;c.enterprise.watch(c);b.inactiveUntil=10000;
    }
    private static void roads(){
        var c=cartStart();var e=c.enterprise;
        int dest=4,g=5;var source=c.sites.get(1);var target=c.sites.get(dest);
        for(int n=1;n<=LOAD;n++){
            var q=e.offer(c,hire(dest,g,n));
            check(q.enabled()&&q.item()==g&&q.market()==dest&&q.amount()==n&&q.fee()>0&&
                q.cost()==purchase(source,g,n)+q.fee()&&q.gross()==sale(target,g,n,target.cash).value(),"road quote "+n);
            quotes++;
        }
        for(int bad:new int[]{hire(dest,g,0),hire(dest,g,17),hire(-1,g,2),hire(dest,-1,1),Integer.MAX_VALUE})
            check(!e.offer(c,bad).enabled(),"invalid cargo count");
        var first=e.offer(c,hire(dest,g,8));
        int owner=target.faction;
        target.faction=0;c.command("enterprise",first.code(),first.stamp());
        check(e.freight()==null&&c.gold==500,"conquest before dispatch");
        target.faction=owner;
        int stock=source.stock[g];source.stock[g]=4;
        c.command("enterprise",first.code(),first.stamp());check(e.freight()==null&&c.gold==500,"underfilled purchase");
        source.stock[g]=stock;
        c.command("enterprise",hire(dest,g,9),first.stamp());check(e.freight()==null,"quantity changed after signing");
        int cash=target.cash;target.cash=target.sell(g);
        check(!e.offer(c,first.code()).enabled(),"pre-sold into a poor market");target.cash=cash;
        var invoice=cart(c,first.code());
        check(e.arrived()==null&&e.latest()==null&&c.gold==500-invoice.cost()&&source.stock[g]==stock-8,"double booking");
        c=reload(c);
        if(gson!=null){
            var old=read(raw(c).replaceFirst("\\\"quote\\\":"+invoice.gross()+",",""));
            check(old.enterprise.valid(old)&&old.enterprise.freight().estimate()==0,"legacy dispatch");
            leg(old);leg(old);check(old.enterprise.latest().estimate()==0,"invented old estimate");
        }
        raid(c);leg(c);check(c.enterprise.arrived()==null,"recognized at turn-around");
        raid(c);leg(c);
        c=reload(c);var f=c.enterprise.arrived();var r=c.enterprise.latest();
        check(f!=null&&f.ambushed()&&r.lost()==3&&r.stolen()==30&&r.sold()==5&&r.stock()==0,"raid on each leg");
        check(r.estimate()==invoice.gross()&&r.net()==f.net()&&r.net()==c.enterprise.margins()&&
                r.revenue()==r.stolen()+f.balance()&&c.sales==0,"road account");
        cart(c,COLLECT);c=reload(c);
        check(c.enterprise.arrived()==null&&r.equals(c.enterprise.latest())&&c.sales==r.revenue()-r.stolen()&&
              c.gold==500+r.net(),"receipt after collection");
        c=cartStart();cart(c,hire(dest,g,10));c.war.burn(c,dest,6);leg(c);leg(c);
        f=c.enterprise.arrived();r=c.enterprise.latest();
        check(f!=null&&f.barred()&&!f.loadedBack()&&!f.ambushed()&&r.stock()==10&&r.closed()&&r.revenue()==0,"returned original lot");
        cart(c,UNPACK);check(c.enterprise.latest().stock()==0&&c.enterprise.latest().net()==r.net(),"retained goods counted as money");
        c=cartStart();cart(c,hire(dest,g,10));cart(c,RETURN+2);leg(c);leg(c);c=reload(c);
        f=c.enterprise.arrived();r=c.enterprise.latest();
        check(f.loadedBack()&&r.item()==g&&r.kept()==2&&r.stock()==f.cargo()&&r.paid()==f.order().paid(),"return order");
        if(f.balance()>0)cart(c,COLLECT);
        var resale=cart(c,RESALE);
        c=reload(c);
        check(c.enterprise.arrived()==null&&c.enterprise.latest().net()==r.net()+resale.gross()&&
           c.enterprise.margins()==c.gold-500&&c.enterprise.latest().resale()==resale.gross(),"resale counted once");
        c=cartStart();cart(c,hire(dest,g,2));raid(c);leg(c);leg(c);
        check(c.enterprise.arrived()==null&&c.enterprise.latest().lost()==2&&c.enterprise.latest().net()<0,"empty loss disappeared");
        reload(c);
    }
    // Fresh captains in shipLots have no earlier sales. Merchant practice
    // must track paid silver, including split demand and post-voyage sales.
    private static void cashPractice(Campaign c){
        int points=Math.min(c.sales/Professions.TURNOVER,Professions.DAY_MAX);
        int carry=points==Professions.DAY_MAX?0:c.sales%Professions.TURNOVER;
        check(c.professions.points(Professions.TRADE)==points&&c.professions.remainder()==carry&&
            c.professions.valid(c),"sea trade practice diverged from "+c.sales+" silver");
    }
    private static Naval.Offer ship(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"sailing "+code+" "+q.block());
        c.command("naval",code,q.stamp());
        int cash=c.gold,sales=c.sales,trips=c.naval.trips();
        c.command("naval",code,q.stamp());
        check(c.gold==cash&&c.sales==sales&&trips==c.naval.trips()&&c.naval.valid(c),"replay sea "+code);
        cashPractice(c);
        return q;
    }
    private static Campaign boat(int origin){
        var c=at(origin);ship(c,BUY);
        check(c.gold==136&&c.naval.boat()>0,"ship payment");
        return c;
    }
    private static Campaign passage(Campaign c,int result,int hull,int targetCash){
        int i=0;
        while(c.naval.sailing()&&i++<3800){
            if(c.mission.active()){
                c=reload(c);
                c.mission.settle(c,result,hull,false,new int[4],0,0,new int[4]);
                c=reload(c);
            }
            if(targetCash>=0&&c.naval.next()>=c.naval.steps()-3)c.sites.get(35).cash=targetCash;
            if(c.paused&&c.encounter<0)c.command("pause",0,0);
            c.tick();
        }
        check(i<3800&&c.naval.underway()==null&&c.here==c.naval.moored(),"never landed");
        cashPractice(c);
        sailings++;return reload(c);
    }
    private static void compare(){
        int profits=0,losses=0,partial=0;
        for(int a:Naval.ports()){
            var c=boat(a);var n=c.naval;int best=0,spent=0;
            long random=c.random;int start=c.time,wallet=c.gold;
            for(int b:Naval.ports())if(a!=b)for(int g=0;g<Campaign.GOODS.length;g++){
                var from=c.sites.get(a);var to=c.sites.get(b);
                var full=n.offer(c,sail(b,TRADE+g));if(!full.enabled())continue;
                int spread=0,amount=0;
                if(full.income()>full.cost())profits++;if(full.income()<full.cost())losses++;
                for(int k=1;k<=n.capacity();k++){
                    var q=n.offer(c,consignment(b,g,k));
                    int price=purchase(from,g,k);
                    if(k>from.stock[g]||price>c.gold){check(!q.enabled(),"allowed partial purchase");continue;}
                    var out=sale(to,g,k,to.cash);quotes++;
                    check(q.enabled()&&q.cost()==price&&q.accepted()==out.n()&&q.income()==out.value()&&q.quantity()==k&&
                        q.risk()==full.risk()&&q.destination()==b&&q.good()==g,"parcel quote "+a+"-"+b+" g="+g+" k="+k);
                    if(k==full.quantity())check(full.income()==q.income()&&full.cost()==q.cost(),"different cargo prices");
                    int gain=out.value()-price;
                    if(gain>spread){spread=gain;amount=k;}
                    if(gain>best||gain==best&&price<spent){best=gain;spent=price;}
                }
                if(spread>Math.max(0,full.income()-full.cost()))partial++;
                var suggested=n.prospect(c,b,g);
                check(amount==0?suggested==null:suggested.quantity()==amount&&suggested.income()-suggested.cost()==spread,
                    "wrong recommendation amount "+a+"-"+b+" g="+g);
            }
            var q=n.prospect(c);
            check(best==0?q==null:q!=null&&q.income()-q.cost()==best&&q.cost()==spent,"wrong port recommendation");
            check(c.time==start&&c.random==random&&n.trips()==0&&c.gold==wallet&&n.hold()==0,"shopping affected world");
        }
        check(profits>0&&losses>0&&partial>0,"unrepresentative ports");
        System.out.println("COMMERCE_PRICES profit="+profits+" loss="+losses+" betterPartial="+partial);
    }
    private static void shipLots(){
        var c=boat(30);var n=c.naval;
        int item=2,dest=35;
        for(int bad:new int[]{consignment(dest,item,-1),consignment(0,item,3),consignment(dest,item,29),
             consignment(dest,item,15),consignment(dest,-1,1),Integer.MAX_VALUE})
            check(!n.offer(c,bad).enabled(),"illegal order "+bad);
        c.gold=1000;ship(c,UPGRADE);
        check(c.naval.capacity()==28&&c.naval.offer(c,consignment(dest,item,28)).quantity()==28,"expanded hold");
        c=boat(30);n=c.naval;
        var p=c.sites.get(30);var to=c.sites.get(dest);int start=p.stock[item],cash=p.cash;
        var old=n.offer(c,consignment(dest,item,8));
        p.stock[item]=7;
        c.command("naval",old.code(),old.stamp());check(n.trips()==0&&c.gold==136,"loaded fewer goods than signed");
        p.stock[item]=start;int side=to.faction;to.faction=side==0?1:0;
        c.command("naval",old.code(),old.stamp());check(n.trips()==0&&c.gold==136,"port changed flag");to.faction=side;
        c.command("naval",consignment(dest,item,7),old.stamp());check(n.trips()==0&&c.gold==136,"changed count");
        c.gold=old.cost()-1;c.command("naval",old.code(),old.stamp());
        check(n.trips()==0&&c.gold==old.cost()-1,"insufficient funds");c.gold=136;
        var q=ship(c,old.code());var live=n.underway();
        check(live!=null&&live.cost()==old.cost()&&live.sent()==8&&n.hold()==8&&p.stock[item]==start-8&&
            p.cash==cash+old.cost()&&c.gold==136-old.cost()&&n.latest()==null&&c.sales==0,"actual invoice only");
        c=reload(c);
        if(gson!=null){
            String oldWaybill=raw(c).replaceFirst("\\\"voyage\\\":\\{[^{}]*\\},","");
            var oldCargo=read(oldWaybill);
            check(oldCargo.naval.voyage()==null&&oldCargo.naval.underway()!=null&&oldCargo.naval.valid(oldCargo),"pre-wallet cargo");
            oldCargo=passage(oldCargo,SUCCESS,84,-1);
            check(oldCargo.naval.voyage()==null&&oldCargo.naval.latest().sold()==8&&oldCargo.sales>0,"invented historic wallet");
            var legacy=read(oldWaybill.replaceFirst("\\\"tradeAtSea\\\":\\{[^{}]*\\},",""));
            check(legacy.naval.voyage()==null&&legacy.naval.underway()==null&&legacy.naval.valid(legacy),"legacy full-load sailing");
            legacy=passage(legacy,SUCCESS,84,-1);
            check(legacy.naval.latest()==null&&legacy.sales>0,"invented legacy invoice or lost sale");
            var corrupt=read(raw(c).replaceFirst("(\\\"tradeAtSea\\\":\\{[^{}]*?\\\"sent\\\":)8,","$199,"));
            check(!corrupt.naval.valid(corrupt),"oversized invoice");
        }
        c=passage(c,SUCCESS,85,-1);
        var landing=c.naval.latest();
        check(landing.priced()&&!landing.returned()&&!landing.closed()&&landing.sold()==8&&landing.stock()==0&&
              landing.revenue()==c.sales&&landing.net()==c.sales-q.cost()&&landing.estimate()==q.income(),"trade settlement");
        int net=landing.net();
        check(c.naval.receipt().contains("售出 8 份，共 "+landing.revenue()+" 银")&&
            c.naval.receipt().contains("进货支出 "+q.cost()+" 银")&&
            c.naval.receipt().contains("仅货价差 "+(net>0?"+":"")+net+" 银"),"no cargo spread");
        c=boat(30);q=ship(c,consignment(dest,item,7));c=passage(c,SUCCESS,86,4);
        landing=c.naval.latest();
        check(landing.stock()>0&&landing.stock()==c.naval.hold()&&landing.revenue()<=4&&
              landing.sold()+landing.stock()==7,"partial demand");
        var beforeResale=c.naval.voyage();
        check(beforeResale.received()==landing.revenue()&&beforeResale.closing()==c.gold,"did not settle partial demand");
        c.sites.get(dest).cash=900;
        int sold=c.sales;var sale=ship(c,SELL);c=reload(c);
        check(c.naval.latest().stock()==0&&c.naval.latest().sold()==7&&c.sales==sold+sale.income()&&
              c.naval.latest().net()==c.sales-q.cost(),"post-arrival disposal");
        check(c.naval.voyage().received()==landing.revenue()&&c.naval.voyage().closing()==c.gold-sale.income(),
            "late sale rewrote the closed voyage wallet");
        c=boat(30);q=ship(c,sail(dest,TRADE+item));c.war.burn(c,35,5);c=passage(c,SUCCESS,85,-1);
        check(c.naval.latest().closed()&&c.naval.latest().stock()==q.quantity()&&c.sales==0,"target closed during sailing");
        c=boat(30);q=ship(c,consignment(dest,item,9));ship(c,REVERSE);c=passage(c,SUCCESS,85,-1);
        check(c.naval.latest().returned()&&c.naval.hold()==9&&c.sales==0&&c.naval.latest().stock()==9,"voluntary return");
        check(c.naval.voyage().from()==c.naval.voyage().port()&&c.naval.voyage().received()==0&&
            c.naval.voyage().paid()==q.cost()&&c.naval.voyage().change()==-q.cost(),"missed outward purchase on reversal");
        ship(c,batch(OFFLOAD,item,2));
        check(c.naval.latest().unloaded()==2&&c.naval.latest().stock()==7&&c.naval.latest().net()==-q.cost(),"unloading is not money");
        var sealed=c.naval.latest();
        ship(c,batch(STOW,item,2));ship(c,SELL);
        check(c.naval.latest().equals(sealed),"merged second batch into closed account");
        c=boat(30);q=ship(c,consignment(dest,item,9));c=passage(c,WITHDRAW,70,-1);
        check(c.naval.latest().returned()&&c.naval.latest().lost()==3&&c.naval.hold()==6&&c.sales==0,"damaged voyage");
        c=boat(30);q=ship(c,consignment(dest,item,9));c=passage(c,INJURY,0,-1);
        check(c.naval.latest().lost()==9&&c.naval.latest().net()==-q.cost()&&c.naval.hold()==0,"shipwreck");
        c=boat(30);
        int cost=ship(c,batch(PURCHASE,item,4)).cost()+ship(c,batch(PURCHASE,item,3)).cost();
        check(c.naval.purchaseCost()==cost,"manual invoices dropped");
        ship(c,sail(35,CARRY));c=passage(c,SUCCESS,83,-1);
        check(c.naval.hold()==7&&c.naval.latest().cost()==cost&&c.sales==0,"personal freight sold without consent");
        check(c.naval.voyage().paid()==0&&c.naval.voyage().received()==0&&c.naval.voyage().opening()==136-cost,
            "counted preloaded freight twice");
        ship(c,SELL);check(c.naval.latest().net()==c.sales-cost,"manual bought and sold");
        c=boat(30);ship(c,batch(STOW,0,2));ship(c,batch(PURCHASE,0,2));
        ship(c,sail(35,CARRY));c=passage(c,SUCCESS,83,-1);
        check(!c.naval.latest().priced()&&c.naval.hold()==4,"bogus price for mixed stores");
        ship(c,SELL);check(!c.naval.latest().priced()&&c.naval.latest().revenue()==c.sales,"mixed proceeds");
        cashPractice(reload(c));
        c=boat(30);
        ship(c,batch(PURCHASE,item,3));
        ship(c,sail(35,CARRY));c=passage(c,SUCCESS,84,-1);
        c.professions.sold(c,Professions.DAY_MAX*Professions.TURNOVER-1);
        var cap=c.naval.offer(c,SELL);
        check(cap.enabled()&&cap.income()>1,"no paid sale to check daily cap");
        c.command("naval",SELL,cap.stamp());c=reload(c);
        check(c.sales==cap.income()&&c.professions.points(Professions.TRADE)==Professions.DAY_MAX&&
            c.professions.today(c,Professions.TRADE)==Professions.DAY_MAX&&c.professions.remainder()==0,
            "mixed land and sea sales bypassed daily cap or banked excess turnover");
    }
    /** An ordinary start, real march and crossing. A positive price spread can
     * put the player in the red after a paid passage and a day of wages. */
    private static void wallet(){
        Campaign c=Campaign.create(143749L);
        c.command("speed",4,0);c.command("work",0,0);
        for(int i=0;i<4000&&c.here!=30;i++){
            if(c.encounter>=0)c.command("flee",0,0);
            else if(c.paused)c.command("visit",30,0);
            else c.tick();
        }
        check(c.here==30&&c.gold==212&&c.time==474,"merchant approach "+c.here+" "+c.time+" "+c.gold);
        ship(c,BUY);int purse=c.gold;
        int cap=c.naval.calls.maxToll(c);
        var offer=ship(c,consignment(31,0,4));
        check(purse==148&&offer.cost()==12&&cap==42&&c.naval.voyage().opening()==purse,"wrong departure");
        for(int i=0;i<500&&!c.mission.active();i++)c.tick();
        check(c.naval.calls.available(c)&&c.naval.voyage().wages()==3&&c.gold==133,"missing voyage payroll");
        c=reload(c);
        int ticket=c.mission.serial,due=c.naval.calls.price(c);
        check(due==33&&due<=cap&&!c.naval.voyage().settled(),"toll ceiling");
        c.command("hail",ticket,1);c.command("hail",ticket,1);
        check(c.naval.voyage().toll()==due&&c.gold==100&&!c.mission.active(),"duplicate charge");
        c=passage(reload(c),SUCCESS,96,-1);
        var v=c.naval.voyage();
        check(v.settled()&&v.trip()==1&&v.from()==30&&v.to()==31&&v.port()==31&&v.opening()==148&&
            v.received()==17&&v.paid()==12&&v.loot()==0&&v.wages()==3&&v.toll()==33&&v.other()==0&&
            v.change()==-31&&v.closing()==117&&c.gold==117&&c.naval.latest().net()==5,"wallet vs cargo");
        check(c.naval.receipt().contains(v.summary())&&c.naval.receipt().contains("仅货价差 +5 银"),"receipt omitted wallet or cargo");
        if(gson!=null){
            String raw=raw(c);
            for(String change:new String[]{"trip:3","from:1","to:1","kind:23","opening:9","paid:0","received:18","closing:-1",
                    "port:30","toll:43","loot:2","wages:-1"}){
                String[] p=change.split(":");
                var broken=read(raw.replaceFirst("(\"voyage\":\\{[^{}]*?\""+p[0]+"\":)-?[0-9]+","$1"+p[1]));
                check(!broken.naval.valid(broken),"forged wallet "+change);
            }
        }
        System.out.println("COMMERCE_VOYAGE opening="+v.opening()+" paid="+v.paid()+" wages="+v.wages()+" toll="+v.toll()+
            " sold="+v.received()+" wallet="+v.closing()+" spread="+c.naval.latest().net()+" net="+v.change());
        c=boat(30);c.time=Campaign.PER_DAY-1;c.career.debts=12;
        int direct=sail(35,PASSAGE);
        c.gold=c.naval.offer(c,direct).cost()+13;
        var fare=ship(c,direct);c=passage(c,SUCCESS,96,-1);v=c.naval.voyage();
        check(v.paid()==fare.cost()&&v.toll()==0&&v.wages()==1&&v.other()==-12&&v.closing()==0&&
            v.change()==-v.opening()&&v.received()==0&&c.career.debts==0,"unpaid wages or untracked debt counted as fare");
    }
    private static void place(Campaign c,TradeGuide.Basket note,TradeGuide.Ticket t){
        check(note.submit(c,t)&&note.waiting()&&!note.submit(c,t),"bad double submission");
        c.command("quote",t.code(),t.stamp());note.observe(c);
        int money=c.gold,units=c.cargo[t.good()],sales=c.sales;
        c.command("quote",t.code(),t.stamp());note.observe(c);
        check(!note.waiting()&&c.gold==money&&c.cargo[t.good()]==units&&c.sales==sales,"duplicate lot");
    }
    private static void walkTo(Campaign c,int id){
        c.command("speed",4,0);c.command("visit",id,0);
        for(int i=0;i<2000&&c.here!=id;i++){
            if(c.encounter>=0)c.command("flee",0,0);
            else if(c.paused)c.command("visit",id,0);
            else c.tick();
        }
        check(c.here==id&&c.paused,"missing market arrival");
    }
    private static void counter(){
        var c=Campaign.create(143748L);
        var q=TradeGuide.best(c,c.here);
        check(q!=null&&q.start()==0&&q.end()==1&&q.good()==3&&q.quantity()==10&&q.cost()==50&&q.receipts()==76,"opening guide");
        var order=new TradeGuide.Basket(c,q);var buy=order.purchase(c);
        check(buy!=null&&buy.total()==50&&buy.units()==10&&buy.expected()==76,"whole order");
        for(int i=0;i<9;i++){
            c=Campaign.create(143748L);int g=q.good();var here=c.sites.get(0);var there=c.sites.get(1);
            switch(i){
                case 0->here.stock[g]=q.quantity()-1;
                case 1->there.cash=q.receipts()-1;
                case 2->there.stock[g]=0;
                case 3->c.gold=q.cost()-1;
                case 4->c.cargo[g]++;
                case 5->c.war.burn(c,1,2);
                case 6->c=at(1);
                case 7->c.domain.siege=2;
                case 8->here.stock[g]+=here.space(g);
            }
            int money=c.gold,inventory=c.cargo[g],stock=here.stock[g],cash=here.cash;
            check(order.purchase(c)==null,"stale quote visible "+i);
            c.command("quote",buy.code(),buy.stamp());
            check(c.gold==money&&c.cargo[g]==inventory&&here.stock[g]==stock&&here.cash==cash&&c.sales==0,"bought a stale quote "+i);
        }
        c=Campaign.create(143748L);
        for(int code:new int[]{-1,0,1,Integer.MAX_VALUE,buy.code()-1,buy.code()+2})c.command("quote",code,buy.stamp());
        c.command("quote",buy.code(),buy.stamp()+1);
        check(c.gold==200&&c.cargo[q.good()]==0,"malformed order");
        place(c,order,buy);check(order.bought()&&order.left()==10&&c.gold==150,"order mismatch");
        c=reload(c);walkTo(c,1);order.observe(c);
        var sale=order.sale(c,10);
        check(sale!=null&&sale.total()==76,"destination price");
        int cash=c.sites.get(1).cash;
        c.sites.get(1).cash=75;
        c.command("quote",sale.code(),sale.stamp());order.observe(c);
        check(c.gold==150&&c.sales==0&&order.left()==10&&c.cargo[q.good()]==10,"silent partial sale");
        c.sites.get(1).cash=cash;
        place(c,order,sale);
        check(c.gold==226&&order.sold()==10&&order.left()==0&&order.moved()==0&&order.income()==76&&order.difference()==26,"actual margin");
        c=Campaign.create(143748L);order=new TradeGuide.Basket(c,q);place(c,order,buy);
        walkTo(c,1);order.observe(c);sale=order.sale(c,3);place(c,order,sale);
        int first=sale.total();
        check(order.left()==7&&order.sold()==3&&order.income()==first,"split sale");
        c.cargo[q.good()]-=2;order.observe(c);
        check(order.left()==5&&order.moved()==2&&order.income()==first,"loss booked as a sale");
        c.cargo[q.good()]+=4;order.observe(c);
        walkTo(c,2);order.observe(c);var last=order.sale(c,10);
        check(last!=null&&last.units()==5,"unrelated cargo in second market");
        place(c,order,last);
        check(c.cargo[q.good()]==4&&order.moved()==2&&order.sold()==8&&order.left()==0&&
            order.income()==first+last.total()&&order.sale(c,1)==null,"double-counted lost goods");
        System.out.println("COMMERCE_FAIR stale=9 price=50 proceeds=76 difference=26 split="+first+"+"+last.total()+" missing="+order.moved());
    }
    public static void main(String[] args)throws Exception{
        try{Class<?> type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();
            encode=type.getMethod("toJson",Object.class);decode=type.getMethod("fromJson",String.class,Class.class);}
        catch(ClassNotFoundException optional){System.out.println("COMMERCE_SAVE skipped: no Gson");}
        roads();compare();shipLots();wallet();counter();
        System.out.println("COMMERCE_CHECKS_OK assertions="+assertions+" saves="+saves+" prices="+quotes+" sailings="+sailings);
    }
}
