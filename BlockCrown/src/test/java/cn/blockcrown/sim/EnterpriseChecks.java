package cn.blockcrown.sim;

import java.lang.reflect.Method;
import java.util.Arrays;
import static cn.blockcrown.sim.Enterprise.*;

/** Independent campaign regression. No MC, no client and no authoring state. */
public final class EnterpriseChecks {
    private static int checks,saves,journeys,longest;
    private static Object gson;
    private static Method write,read;
    private EnterpriseChecks(){}
    private static void test(boolean ok,String why){
        checks++;
        if(!ok)throw new AssertionError(why);
    }
    private static void codec()throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            write=type.getMethod("toJson",Object.class);
            read=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException none){System.out.println("ENTERPRISE_SAVE skipped: no Gson");}
    }
    private static String encode(Object obj){
        if(gson==null)return "";
        try{return (String)write.invoke(gson,obj);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static <T>T decode(String text,Class<T> type){
        try{return type.cast(read.invoke(gson,text,type));}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Campaign restore(Campaign c){
        test(c.enterprise.valid(c),"invalid prior ledger");
        if(gson==null)return c;
        Campaign d=decode(encode(c),Campaign.class);
        test(encode(c.enterprise).equals(encode(d.enterprise))&&d.enterprise.valid(d),"modified ledger on load");
        test(c.time==d.time&&c.random==d.random&&c.gold==d.gold&&d.roster.valid(d)&&d.naval.valid(d),"modified simulation on load");
        saves++;
        return d;
    }
    private static Campaign start(){return Campaign.create(143748L);}
    private static void place(Campaign c,int site){
        var a=Realm.PLACES[site];c.setFoot(a.bx(),a.bz(),true);
        test(c.here==site&&c.paused,"invalid fixture "+site);
    }
    private static Offer order(Campaign c,int code){
        var q=c.enterprise.offer(c,code);
        test(q.enabled(),"cannot order "+code+" "+q.block());
        int gold=c.gold,xp=c.xp;
        long random=c.random;
        c.command("enterprise",q.code(),q.stamp()^0x123456);
        test(gold==c.gold&&xp==c.xp,"forged quote");
        c.command("enterprise",q.code(),q.stamp());
        test(c.gold==gold-q.cost()+(code>=HIRE?0:q.gross())&&c.enterprise.valid(c),"incorrect order "+q+" -> "+c.gold+" "+c.message);
        int after=c.gold,earned=c.xp;var digest=encode(c.enterprise);
        c.command("enterprise",q.code(),q.stamp());
        test(c.gold==after&&c.xp==earned&&encode(c.enterprise).equals(digest)&&c.random==random,"quote replay "+code);
        return q;
    }
    private static void ship(Campaign c,int code){
        var q=c.naval.offer(c,code);
        test(q.enabled(),q.block());c.command("naval",code,q.stamp());
    }
    private static void waitFor(Campaign c,int hours){
        int time=c.time;
        c.command("speed",4,0);c.command("wait",hours,0);
        for(int i=0;i<400&&!c.paused;i++)c.tick();
        test(c.paused&&c.time==time+hours*Campaign.PER_HOUR&&c.enterprise.valid(c),"wait "+hours+" failed "+c.message);
    }
    private static void midnight(Campaign c){
        c.time=c.day()*Campaign.PER_DAY;
        c.enterprise.day(c);
        String first=encode(c.enterprise);
        c.enterprise.day(c);
        test(c.enterprise.valid(c)&&first.equals(encode(c.enterprise)),"duplicate production");
    }
    private static void defaults(){
        var c=start();
        var old=gson==null?new Campaign():decode("{}",Campaign.class);
        test(old.enterprise!=null&&old.enterprise.count()==0&&old.enterprise.valid(old),"old ledger");
        String untouched=encode(c);
        c.enterprise.day(c);c.enterprise.watch(c);
        test(untouched.equals(encode(c)),"untouched market changed");
        var e=c.enterprise;
        for(int i:new int[]{-2147483648,-10,-1,0,13,15,20,29,70,99,109,129,200,201,202,203,999,1001,1009,1531,2147483647})
            test(!e.offer(c,i).enabled(),"bad code "+i);
        var opening=e.offer(c,OPEN);
        c.gold=opening.cost()-1;c.command("enterprise",OPEN,opening.stamp());
        test(e.count()==0,"cash spent below zero");
        c.gold=200;c.waitUntil=80;test(!e.offer(c,OPEN).enabled(),"waiting");c.waitUntil=-1;
        c.career.attached=1;test(!e.offer(c,OPEN).enabled(),"march");c.career.attached=-1;
        c.domain.siege=14;test(!e.offer(c,OPEN).enabled(),"siege");c.domain.siege=-1;
        c.encounter=0;test(!e.offer(c,OPEN).enabled(),"encounter");c.encounter=-1;
        c.paused=false;test(!e.offer(c,OPEN).enabled(),"unpaused");c.paused=true;
        test(!e.offer(c,OPEN+RIGGER).enabled(),"inland shipyard");
        place(c,1);c.command("enterprise",OPEN,opening.stamp());
        test(e.count()==0&&c.gold==200,"market changed");
        c.gold=600;
        for(int i=1;i<=3;i++){place(c,i);order(c,OPEN);test(!e.offer(c,OPEN+1).enabled(),"duplicate site");}
        place(c,4);test(!e.offer(c,OPEN).enabled(),"fourth site");
        c=restore(c);
        if(gson!=null){
            String raw=encode(c.enterprise);
            test(!decode(raw.replaceFirst("\"funds\":30","\"funds\":-1"),Enterprise.class).valid(c),"negative till");
            test(!decode(raw.replaceFirst("\"site\":1","\"site\":2"),Enterprise.class).valid(c),"duplicated shop");
        }
    }
    private static void bakery(){
        var c=start();var site=c.sites.get(c.here);
        int all=site.cash+c.gold;
        int[] start=site.stock.clone();
        var q=order(c,OPEN);
        var shop=c.enterprise.shop(0);
        test(q.cost()==94&&c.gold==106&&shop.funds()+site.cash+c.gold==all,"working capital minted");
        var terms=c.enterprise.terms(c,0,BAKER);
        c.enterprise.day(c);
        test(shop.runs()==0,"opened after midnight");
        midnight(c);
        test(shop.runs()==1&&shop.stock()==0&&shop.funds()==30-terms.cost()+terms.gross()&&shop.funds()+site.cash+c.gold==all,"bread sale");
        test(site.stock[0]==start[0]+8&&site.stock[1]==start[1]-4&&site.stock[2]==start[2]-1,"ingredients");
        int output=shop.runs();
        c.domain.siege=0;midnight(c);test(shop.runs()==output,"siege continued");c.domain.siege=-1;
        order(c,KEEP);
        site.stock[1]=3;midnight(c);test(shop.runs()==output&&site.stock[1]==3,"no wheat");
        site.stock[1]=80;midnight(c);
        test(shop.stock()==8&&shop.sold()==0,"unrequested sale");
        int have=c.load();c.cargo[0]=c.capacity()-3;
        var partial=order(c,TAKE);
        test(partial.amount()==3&&shop.stock()==5&&c.load()==c.capacity(),"overfull bag");
        test(!c.enterprise.offer(c,TAKE).enabled(),"capacity check");
        c.cargo[0]=have;
        order(c,TAKE);test(shop.stock()==0&&c.load()==have+5,"missing held bread");
        order(c,REST);midnight(c);test(shop.runs()==2&&shop.paid()==0,"paused bakery");
        order(c,DRAW);test(shop.funds()==0,"withdraw capital while stopped");
        order(c,DEPOSIT);order(c,REST);midnight(c);test(shop.runs()==3&&shop.stock()==8,"resume");
        place(c,1);test(!c.enterprise.offer(c,TAKE).enabled(),"remote pockets");
        order(c,CLOSE);test(c.enterprise.count()==0&&site.cash+c.gold==all,"closure or unbacked capital");
        test(c.sales==0,"shop till, deposit or withdrawal counted as trade proof");
        var d=start();var m=d.sites.get(0);order(d,OPEN);
        m.stock[0]=288;midnight(d);test(d.enterprise.shop(0).runs()==0,"full bread market");
        m.stock[0]=50;m.cash=0;midnight(d);test(d.enterprise.shop(0).runs()==0,"buyer had no cash");
        d=restore(d);
        System.out.println("ENTERPRISE_BAKERY startup="+q.cost()+" spend="+terms.cost()+" sold="+terms.gross()+" retained=8");
    }
    private static void armour(){
        var c=start();
        place(c,1);
        c.gold=600;
        order(c,OPEN+ARMOURER);
        midnight(c);
        var s=c.enterprise.shop(0);
        test(s.stock()==2&&!c.enterprise.offer(c,issue(0,1)).enabled(),"XP gate");
        c.xp=24;
        int money=c.gold;
        var q=order(c,issue(0,1));
        test(c.xp==24-Company.TRAIN[1]&&c.gold==money-48&&q.fee()==48&&s.stock()==0&&c.company.uses(1),"armour credit");
        c.command("issue",1,0);test(c.company.owns(1)&&!c.company.uses(1),"kit retained");
        order(c,DEPOSIT);midnight(c);
        test(s.stock()==2&&!c.enterprise.offer(c,issue(0,1)).enabled(),"same contract twice");
        c.command("issue",1,1);test(s.stock()==2&&c.gold==money-48-FLOAT,"reissue billed");
        q=order(c,issue(0,0));
        test(q.amount()==1&&q.fee()==24&&s.stock()==1&&c.company.uses(0),"half price");
        c.xp=50;place(c,2);test(!c.enterprise.offer(c,issue(0,2)).enabled(),"remote materials");
        money=c.gold;c.command("issue",2,1);
        test(c.company.owns(2)&&c.gold==money-Company.COST[2]&&c.xp==50-Company.TRAIN[2]&&s.stock()==1,"cash contract changed");
        c=restore(c);
        test(c.company.contracts==7&&c.company.issued==7&&c.enterprise.shop(0).stock()==1,"uniform reload");
    }
    private static void shipyard(){
        var c=start();
        place(c,30);c.gold=600;
        ship(c,Naval.BUY);ship(c,NavalFleet.BUILD);
        order(c,OPEN+RIGGER);
        midnight(c);
        var s=c.enterprise.shop(0);
        test(s.stock()==2&&!c.enterprise.offer(c,REPAIR).enabled(),"perfect hull");
        c.naval.fleet.damage(0,4);
        int gold=c.gold;
        var earlier=c.naval.offer(c,Naval.REPAIR);
        var patch=order(c,REPAIR);
        test(patch.amount()==54&&s.stock()==1&&c.naval.fleet.hull(0)==58,"patch missing");
        c.command("naval",Naval.REPAIR,earlier.stamp());
        test(c.gold==gold&&c.naval.fleet.hull(0)==58,"double repair");
        order(c,REPAIR);test(c.naval.fleet.missing()==0&&s.stock()==0&&c.gold==gold,"lost excess");
        restore(c);
    }
    private static Offer first(Campaign c){
        return c.enterprise.routes(c).stream().filter(Offer::enabled).findFirst().orElseThrow();
    }
    private static void gate(Campaign c){
        var f=c.enterprise.freight();
        boolean returned=f.back();
        int steps=f.steps(),ticks=0;
        longest=Math.max(steps,longest);
        while(f.moving()&&f.back()==returned&&++ticks<2600){
            c.time++;
            c.enterprise.watch(c);
            var x=f.x();var y=f.y();
            c.enterprise.watch(c);
            test(f.x()==x&&f.y()==y&&Double.isFinite(x)&&Double.isFinite(y),"duplicate watch");
        }
        test(ticks>0&&ticks<2600&&c.enterprise.valid(c),"stranded cart "+steps);
    }
    private static Campaign dispatch(){
        Campaign c=start();
        order(c,first(c).code());
        for(var p:c.parties)if(p.kind==1)p.inactiveUntil=10000;
        return c;
    }
    private static void roads(){
        var c=start();
        int n=c.parties.size();int[] troops=c.troops.clone();
        order(c,OPEN);
        var q=first(c);var market=c.sites.get(q.market());
        int from=c.sites.get(c.here).stock[q.item()],local=c.sites.get(c.here).cash;
        int to=market.stock[q.item()],remote=market.cash;
        order(c,q.code());
        test(c.parties.size()==n&&Arrays.equals(c.troops,troops)&&c.roster.people(c).size()==3,"double mustering");
        test(c.sites.get(c.here).stock[q.item()]==from-q.amount()&&c.sites.get(c.here).cash==local+q.cost(),"goods not loaded");
        test(market.stock[q.item()]==to&&market.cash==remote&&!c.enterprise.offer(c,COLLECT).enabled(),"promised money in advance");
        waitFor(c,6);
        var f=c.enterprise.freight();
        test(f.moving()&&f.x()!=c.x&&!c.enterprise.offer(c,q.code()).enabled(),"cart stationary or cloned");
        c=restore(c);waitFor(c,12);c=restore(c);waitFor(c,8);c=restore(c);
        f=c.enterprise.freight();
        test(!f.moving()&&f.sold()==q.amount()&&f.balance()==q.gross()&&c.enterprise.margins()==q.profit(),"actual road sale");
        int ready=c.gold;
        test(c.sales==0,"credited an uncollected invoice");
        place(c,2);order(c,COLLECT);
        test(c.sales==q.gross()&&c.gold==ready+q.gross()&&c.enterprise.freight()==null&&c.enterprise.returns()==1,"remote recovery");
        test(c.company.prisoners==0&&c.count()==3&&c.battles==0&&c.roster.people(c).size()==3,"fictional campaign activity");
        restore(c);
        System.out.println("ENTERPRISE_ROAD quote="+q.cost()+" arrival="+q.gross()+" sold="+q.amount()+" base=0 destination="+q.market());
    }
    private static void shortages(){
        Campaign c=dispatch();
        var f=c.enterprise.freight();
        var dest=c.sites.get(f.market());
        int unit=dest.sell(f.item());
        dest.cash=unit;
        gate(c);
        test(f.cargo()==f.sent()-1&&f.balance()==unit&&dest.cash==0&&f.moving()&&f.back(),"sold beyond cash");
        c=restore(c);gate(c);f=c.enterprise.freight();
        int n=f.cargo();
        order(c,COLLECT);
        test(c.enterprise.freight()!=null&&f.balance()==0&&!c.enterprise.offer(c,COLLECT).enabled(),"second transfer");
        place(c,3);
        test(!c.enterprise.offer(c,UNPACK).enabled(),"remote goods duplicated");
        var origin=c.sites.get(f.home());
        int stock=origin.stock[f.item()],before=origin.cash;
        var sold=order(c,RESALE);
        test(c.enterprise.freight()==null&&origin.stock[f.item()]==stock+n&&before-sold.gross()==origin.cash,"phantom resale");
        c=dispatch();f=c.enterprise.freight();dest=c.sites.get(f.market());
        int destStock=dest.stock[f.item()];
        c.domain.siege=f.market();
        gate(c);
        test(f.cargo()==f.sent()&&f.balance()==0&&f.barred()&&dest.stock[f.item()]==destStock,"sold into siege");
        c.domain.siege=-1;
        gate(c);
        int load=c.load();
        order(c,UNPACK);test(c.enterprise.freight()==null&&c.load()==load+f.sent(),"return cargo");
        c=dispatch();f=c.enterprise.freight();dest=c.sites.get(f.market());
        int quoted=dest.sell(f.item());
        dest.stock[f.item()]+=30;
        int revised=Enterprise.sale(dest,f.item(),f.cargo(),dest.cash).value();
        gate(c);test(revised==f.balance()&&f.balance()<f.sent()*quoted,"destination did not reprice");
        gate(c);
    }
    private static Campaign.Party encounter(Campaign c,boolean guard){
        var f=c.enterprise.freight();var band=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        for(int i=0;i<10;i++){c.time++;c.enterprise.watch(c);}
        band.x=f.x();band.y=f.y();band.count=guard?c.count():8;band.inactiveUntil=0;
        if(guard){c.x=f.x();c.y=f.y();c.here=-1;}
        c.time++;c.enterprise.watch(c);
        return band;
    }
    private static void raiders(){
        Campaign c=dispatch();
        encounter(c,false);
        var f=c.enterprise.freight();
        test(f.lost()>0&&f.cargo()+f.lost()==f.sent(),"outward ambush");
        c=restore(c);f=c.enterprise.freight();gate(c);
        test(f.sold()+f.lost()==f.sent(),"phantom stolen goods");
        int before=f.balance(),plunder=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow().purse;
        var band=encounter(c,false);
        test(f.plunder()==before-f.balance()&&band.purse-plunder==f.plunder()&&f.plunder()>0,"missing stolen coin");
        c=restore(c);gate(c);test(c.battles==0&&c.victories==0&&c.enterprise.returns()==1,"unearned battle");
        int paid=before-f.plunder();
        test(c.sales==0,"stolen purse credited before collection");
        if(paid>0)order(c,COLLECT);
        test(c.sales==paid,"credited stolen coin");
        c=dispatch();encounter(c,true);
        test(c.enterprise.freight().protectedOnce()&&c.enterprise.freight().lost()==0&&c.count()==3,"nearby escort");
        restore(c);
    }
    private static void supply(){
        Campaign c=start();
        place(c,1);
        var s=c.sites.get(1);
        Arrays.fill(s.watch,0);s.watch[1]=17;
        int total=c.gold+s.cash;
        order(c,OPEN+ARMOURER);
        var shop=c.enterprise.shop(0);
        test(shop.hold(),"private orders should be kept by default");
        order(c,KEEP);
        int price=c.enterprise.bid(c,1,ARMOURER);
        midnight(c);
        test(shop.stock()==0&&shop.sold()==2*price&&shop.funds()+c.gold+s.cash==total&&s.guards()==17,"defence consumption");
        Arrays.fill(s.watch,0);int amount=shop.funds();
        midnight(c);
        test(shop.sold()==0&&shop.funds()==amount&&shop.runs()==1,"no phantom guard demand");
        c=start();place(c,32);
        order(c,OPEN+RIGGER);order(c,KEEP);
        shop=c.enterprise.shop(0);midnight(c);
        test(shop.stock()==1&&shop.sold()==17,"dry dock quota");
        midnight(c);
        test(shop.stock()==0&&shop.runs()==1&&shop.sold()==17,"twice filled dock");
    }
    private static Campaign guarding(){
        Campaign c=dispatch();
        for(var p:c.parties)if(p.kind==1)p.count=0;
        order(c,ESCORT);c.command("speed",4,0);
        test(c.enterprise.accompanying(c)&&c.marchSpeed()<=7.2*1.22,"wrong pace");
        for(int i=0;i<26;i++)c.tick();
        test(c.here<0&&c.time>60&&c.enterprise.accompanying(c),"first steps");
        return restore(c);
    }
    private static void guided(){
        Campaign c=guarding();
        int origin=c.enterprise.freight().home();
        for(int leg=0;leg<2;leg++){
            if(leg==1)order(c,ESCORT);
            var f=c.enterprise.freight();
            int target=leg==0?f.market():origin;
            for(int i=0;i<1800&&!c.paused;i++){
                c.tick();
                test(c.x==f.x()&&c.y==f.y()&&c.encounter<0,"unlinked cart at "+c.time);
            }
            test(c.paused&&c.here==target&&f.back()==(leg==0)&&!c.enterprise.accompanying(c),"escort arrival");
            c=restore(c);
        }
        test(c.enterprise.freight().sold()>0&&c.enterprise.returns()==1,"no escorted trade");
        c=guarding();
        c.command("stop",0,0);
        var f=c.enterprise.freight();
        double x=c.x,y=c.y;
        waitFor(c,1);
        test(!c.enterprise.accompanying(c)&&x==c.x&&y==c.y&&Math.hypot(x-f.x(),y-f.y())>1,"could not break escort");
    }
    private static Campaign raid(){
        Campaign c=guarding();
        var e=c.enterprise;
        var f=e.freight();
        // Only the brigands' placement is staged. WorldAI normally runs
        // between these two hooks, and can move them onto this very road.
        c.safeUntil=0;c.time++;
        Campaign.Position v=e.march(c);
        c.x=v.x();c.y=v.y();
        var band=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        band.x=c.x;band.y=c.y;band.count=6;band.inactiveUntil=0;
        e.watch(c);
        test(c.encounter==c.parties.indexOf(band)&&c.paused&&!c.mission.active()&&f.threatened(),"no field decision");
        test(f.lost()==0&&f.cargo()==f.sent(),"seized before the encounter was resolved");
        return restore(c);
    }
    private static void rescue(){
        // A camp may be deliberately stormed, but cannot raid passing goods
        // until breaking camp, just as for other merchants on this map.
        Campaign asleep=dispatch();
        var waiting=asleep.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        waiting.denUntil=asleep.time+5*Campaign.PER_HOUR;
        encounter(asleep,false);
        var cart=asleep.enterprise.freight();
        test(Raid.hours(asleep,waiting)>0&&!cart.ambushed()&&!cart.threatened(),"stationary camp raided cart");
        waiting.denUntil=asleep.time;waiting.x=cart.x();waiting.y=cart.y();asleep.time++;asleep.enterprise.watch(asleep);
        test(cart.ambushed()&&cart.lost()>0,"marching band could no longer raid");
        for(int action:new int[]{1,2}){
            var protectedCart=raid();protectedCart.gold=100;
            int band=protectedCart.encounter;
            if(action==2)protectedCart.roster.recruit(protectedCart,1,15,0,"押运");
            var choice=java.util.Arrays.stream(Council.page(protectedCart,821).options())
                .filter(o->(o.packet()&31)==action).findFirst().orElseThrow();
            test(choice.available(),"pass unavailable "+choice.blocked());
            protectedCart.command("council",821,choice.packet());
            test(protectedCart.encounter<0&&protectedCart.gold==(action==1?78:100)&&
                protectedCart.relations.field.passed(protectedCart,protectedCart.parties.get(band)),"pass terms");
            protectedCart=restore(protectedCart);
            protectedCart.time++;protectedCart.enterprise.watch(protectedCart);
            var loaded=protectedCart.enterprise.freight();
            test(!loaded.threatened()&&loaded.protectedOnce()&&!loaded.ambushed()&&loaded.cargo()==loaded.sent()&&
                protectedCart.victories==0,"successful parley charged freight "+action);
        }
        Campaign c=raid();
        c.command("flee",0,0);
        c=restore(c);
        c.time++;c.enterprise.watch(c);
        var f=c.enterprise.freight();int loss=f.lost();
        test(loss>0&&!f.threatened()&&c.battles==0,"withdrawal protected freight");
        c.time++;c.enterprise.watch(c);
        test(f.lost()==loss,"duplicate cargo loss");
        c=raid();
        c.finishBattle(true,new int[4]);
        c=restore(c);c.time++;c.enterprise.watch(c);f=c.enterprise.freight();
        test(f.lost()==0&&f.protectedOnce()&&!f.threatened()&&c.victories==1,"won but lost goods");
        c=raid();
        c.command("auto",0,0);c.time++;c.enterprise.watch(c);
        f=c.enterprise.freight();
        test(!f.threatened()&&(c.victories==1?f.lost()==0:f.lost()>0),"automatic resolution");
        System.out.println("ENTERPRISE_ESCORT roundTrip=1 broken=1 withdrawnLost="+loss+" rescued=1 auto=1");
    }
    private static void multipleSeeds(){
        for(long seed:new long[]{143748,1,0,-77}){
            Campaign c=Campaign.create(seed);
            for(var p:c.parties)if(p.kind==1)p.inactiveUntil=Integer.MAX_VALUE;
            long rng=c.random;
            for(int port=0;port<c.sites.size();port++){
                c.gold=600;
                place(c,port);
                var q=first(c);
                c.command("enterprise",q.code(),q.stamp());
                var f=c.enterprise.freight();
                test(f!=null&&f.moving()&&c.enterprise.valid(c)&&f.home()==port,"inaccessible route "+seed+"/"+port);
                gate(c);
                test(f.sold()==q.amount()&&f.balance()==q.gross(),"order changed without time");
                gate(c);journeys++;
                test(c.enterprise.valid(c)&&!f.moving()&&f.x()==c.x&&f.y()==c.y,"incorrect origin");
                q=c.enterprise.offer(c,COLLECT);c.command("enterprise",q.code(),q.stamp());
                test(c.random==rng&&c.enterprise.freight()==null&&c.enterprise.valid(c),"influenced unrelated events");
            }
        }
    }
    public static void main(String[] args)throws Exception{
        codec();defaults();bakery();armour();shipyard();roads();shortages();raiders();supply();guided();rescue();multipleSeeds();
        System.out.println("ENTERPRISE_CHECKS journeys="+journeys+" longest="+longest+" saves="+saves+" assertions="+checks);
    }
}
