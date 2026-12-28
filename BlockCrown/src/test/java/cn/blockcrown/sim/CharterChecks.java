package cn.blockcrown.sim;

import java.util.Arrays;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.Campaign.PER_DAY;

/** One merchant, one manifest and one escrow through the same field mission. */
public final class CharterChecks {
    private CharterChecks(){}
    private static Class<?> type;
    private static Object gson;
    private static int checks,saves;
    private static void check(boolean ok,String what){
        checks++;if(!ok)throw new AssertionError(what);
    }
    private static String encode(Object x)throws Exception{
        return (String)type.getMethod("toJson",Object.class).invoke(gson,x);
    }
    private static <T>T parse(String text,Class<T> klass)throws Exception{
        return klass.cast(type.getMethod("fromJson",String.class,Class.class).invoke(gson,text,klass));
    }
    private static Campaign save(Campaign c)throws Exception{
        check(c.naval.valid(c)&&c.mission.valid(c),"invalid voyage "+c.time);
        if(type==null)return c;
        var d=parse(encode(c),Campaign.class);
        check(encode(c.naval).equals(encode(d.naval))&&c.gold==d.gold&&d.naval.valid(d)&&d.mission.valid(d),"merchant lost on reload");
        saves++;return d;
    }
    private static Campaign berth(int id){
        var c=Campaign.create(143748L);var a=Realm.PLACES[id];c.setFoot(a.bx(),a.bz(),true);
        check(c.here==id&&c.paused,"quay "+id);return c;
    }
    private static Offer order(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"unavailable "+code+" "+q.block());
        c.command("naval",code,q.stamp());
        check(c.naval.valid(c),"invalid after command "+code);
        return q;
    }
    private static void tick(Campaign c){
        if(c.paused)c.command("pause",0,0);
        c.tick();
        check(c.naval.valid(c)&&c.mission.valid(c),"inconsistent at "+c.time);
    }
    private static Campaign route(Campaign c)throws Exception{
        boolean once=false;
        for(int i=0;c.naval.sailing()&&!c.mission.active()&&i<3500;i++){
            tick(c);
            if(c.naval.hired()>=0&&c.naval.afloat()){
                var merchant=c.naval.traffic.at(c,c.naval.hired());
                check(merchant!=null&&merchant.loaded()&&!merchant.raider()&&NavalTraffic.distance(merchant,c.x,c.y)<4.3,
                    "lost escort vessel");
                if(!once){c=save(c);once=true;}
            }
        }
        check(!c.naval.sailing()||c.mission.active(),"never reached quay");
        return c;
    }
    private static void migration()throws Exception{
        check(Arrays.equals(ports(),new int[]{30,35,33,32,31,25})&&Realm.PLACES.length==48,"legacy index changed");
        var c=berth(30);
        if(type!=null){
            String old="{\"risk\":[1,2,3,4,6],\"huntedUntil\":[0,0,105,0,0]}";
            c.naval=parse("{\"traffic\":"+old+"}",Naval.class);
            check(c.naval.valid(c)&&c.naval.hired()==-1&&c.naval.salvage.prize()==null,"legacy defaults");
            c=save(c);var fleet=c.naval.traffic;
            check(fleet.hunted(c,33)&&!fleet.hunted(c,25)&&fleet.danger(35)==2&&fleet.danger(31)==6&&fleet.danger(25)==0,"shifted old patrols");
            c.naval=parse("{\"traffic\":{\"risk\":[0,1,2]}}",Naval.class);
            check(!c.naval.valid(c),"malformed history repaired");
        }
    }
    private static void north()throws Exception{
        Campaign c=berth(30);order(c,BUY);
        check(c.sites.get(NORTH).faction==4&&c.sites.get(30).faction==5&&c.career.realm<0&&!NavalOrders.open(c,30,NORTH),
            "no distinct belligerents");
        check(!c.naval.offer(c,sail(NORTH,CONVOY)).enabled(),"forbidden government order");
        order(c,batch(STOW,0,2));order(c,sail(NORTH,PASSAGE));c=route(save(c));
        check(c.here==NORTH&&c.naval.hold()==2&&c.naval.moored()==NORTH,"northern route");
        order(c,UNLOAD);order(c,sail(30,PASSAGE));c=route(c);
        check(c.here==30&&c.naval.trips()==2&&c.naval.hold()==0,"northern return");
        c.career.realm=5;
        check(!c.naval.offer(c,sail(NORTH,PASSAGE)).enabled(),"enemy slipped in");
        check(c.war.peace(c,4,5,90)&&c.naval.offer(c,sail(NORTH,PASSAGE)).enabled(),"negotiated route did not open");
        System.out.println("CHARTER_NORTH sites=48 ports=6 neutral=roundtrip enemy=blocked peace=open");
    }
    private static int assets(Campaign c){
        int sum=c.naval.traffic.inTransit()+c.gold;
        for(int port:ports())sum+=c.sites.get(port).cash;
        for(var n:c.war.nations)sum+=n.treasury;
        return sum;
    }
    private static void merchants(){
        int[] crossing=new int[3];
        int[] first=new int[3];
        for(int mode=0;mode<3;mode++){
            var c=berth(30);
            if(mode>0)check(c.war.peace(c,4,5,90),"peace");
            if(mode>1)c.war.trade(c,4,5,90);
            long random=c.random;
            int wallet=c.gold,start=assets(c);
            for(int step=1;step<=14*PER_DAY;step++){
                c.time++;c.naval.watch(c);
                check(assets(c)==start&&c.gold==wallet&&c.random==random,"unbalanced crossing");
                for(int id=0;id<NavalTraffic.TRADERS;id++){
                    var v=c.naval.traffic.at(c,id);
                    if(v==null||!v.loaded()||v.from()!=NORTH&&v.to()!=NORTH)continue;
                    if(first[mode]==0)first[mode]=step;
                    crossing[mode]++;
                }
            }
        }
        check(crossing[0]==0&&crossing[1]>0&&crossing[2]>crossing[1]&&first[1]>first[2],"war or trade agreement ignored");
        System.out.println("CHARTER_TREATY loadedTicks="+Arrays.toString(crossing)+" first="+Arrays.toString(first));
    }
    /** Three different ships can arrive together at the single foreign quay.
     * War cancels foreign consignments, not all domestic maritime traffic. */
    private static void recall(boolean besieged)throws Exception{
        var c=Campaign.create(42);
        check(c.war.peace(c,4,5,42),"failed recall truce");
        c.war.trade(c,4,5,42);
        int all=(1<<NavalTraffic.TRADERS)-1,foreign=0;
        int[] origin=new int[NavalTraffic.TRADERS];
        for(int i=0;i<14*PER_DAY&&foreign!=all;i++){
            c.time++;c.naval.watch(c);
            for(int j=0;j<origin.length;j++){
                var ship=c.naval.traffic.at(c,j);
                if(ship==null)continue;
                foreign&=~(1<<j);
                if(ship.to()==NORTH){foreign|=1<<j;origin[j]=ship.from();}
            }
        }
        check(foreign==all,"missing fleet before war");
        int at=c.time;
        c.war.liftTruce(c,4,5);
        check(c.war.declare(c,4,5),"failed to restart war");
        int before=c.naval.traffic.sales(),cash=assets(c);
        if(besieged){
            c.domain.siege=NORTH;
            for(int step=0;step<5*PER_DAY;step++){
                c.time++;c.naval.watch(c);
                for(int j=0;j<origin.length;j++){
                    var ship=c.naval.traffic.at(c,j);
                    check(ship==null||ship.to()==NORTH,"left a closed roadstead");
                }
            }
            check(assets(c)==cash&&c.naval.traffic.sales()==before,"closed market traded");
            c=save(c);c.domain.siege=-1;
        }
        int returned=0;
        for(int step=0;step<7*PER_DAY;step++){
            c.time++;c.naval.watch(c);
            for(int j=0;j<origin.length;j++){
                var ship=c.naval.traffic.at(c,j);
                if(ship==null||ship.from()!=NORTH)continue;
                check(ship.to()==origin[j]&&!ship.loaded()&&!c.naval.traffic.guarded(j),"unlicensed commerce");
                if(returned==0)c=save(c);
                returned|=1<<j;
            }
            check(assets(c)==cash&&c.sales==0,"unbacked repatriation");
        }
        check(returned==all&&c.naval.traffic.sales()>before,"ships stranded after war");
        System.out.println("CHARTER_RECALL at="+at+" delay="+besieged+" ships="+Integer.bitCount(returned)+
            " localSales="+(c.naval.traffic.sales()-before));
    }
    private static Campaign available(int hours){
        var c=berth(30);order(c,BUY);
        check(c.naval.traffic.best(c)==null&&!c.naval.offer(c,charter(3)).enabled(),"chartered a pirate");
        c.spendHours(hours);
        check(c.naval.traffic.best(c)!=null,"no merchant after "+hours);
        return c;
    }
    private static void closed(){
        var c=available(26);var q=c.naval.traffic.best(c);
        int code=charter(q.vessel());var bill=c.naval.offer(c,code);
        var s=c.sites.get(30);int hero=s.lord;
        s.lord=Dominion.HOLDER;
        check(!c.naval.offer(c,code).enabled(),"self charter");
        s.lord=hero;c.domain.siege=q.port();
        check(!c.naval.offer(c,code).enabled(),"closed destination");
        c.domain.siege=-1;
        c.spendHours(5);c.command("naval",code,bill.stamp());
        check(!c.naval.sailing()&&c.naval.contracts()==0,"stale tender");
    }
    private static void alliance()throws Exception{
        var c=berth(30);order(c,BUY);
        // Progress only the diplomatic calendar. Let the X2 roster itself
        // choose the two allies instead of setting an alliance flag.
        c.time+=112*PER_DAY;
        c.war.relate(0,5,100);c.war.relate(1,5,100);
        c.compact.congress.blocs.week(c);
        check(c.compact.allied(0,5),"X2 compact not formed");
        for(int i=0;c.naval.traffic.best(c)==null&&i<PER_DAY*5;i++){c.time++;c.naval.watch(c);}
        var neutral=c.naval.traffic.best(c);check(neutral!=null&&!neutral.allied(),"neutral commission");
        int code=charter(neutral.vessel());var old=c.naval.offer(c,code);
        c.career.realm=0;
        var allied=c.naval.traffic.best(c);
        check(allied!=null&&allied.allied()&&allied.cash()==neutral.cash()&&allied.fee()==allied.cash()/2&&
            allied.fee()>neutral.fee(),"no ally terms");
        c.command("naval",code,old.stamp());
        check(!c.naval.sailing(),"neutral quote reused");
        int sum=assets(c);order(c,code);c=save(c);
        check(c.naval.hired()==allied.vessel()&&assets(c)==sum,"duplicated allied subsidy");
        System.out.println("CHARTER_ALLY cargo="+allied.cash()+" neutral="+neutral.fee()+" ally="+allied.fee());
    }
    private static void cancel()throws Exception{
        var c=available(26);
        var t=c.naval.traffic.best(c);int code=charter(t.vessel()),sum=assets(c);
        var home=c.sites.get(30);var remote=c.sites.get(t.port());
        int n=home.stock[t.item()],cash=remote.cash,buyer=remote.stock[t.item()],gold=c.gold;
        order(c,code);order(c,REVERSE);c=route(c);
        check(!c.naval.sailing()&&c.here==30&&c.naval.hired()==-1&&c.naval.contracts()==0&&c.naval.valid(c),"reverse");
        check(n==home.stock[t.item()]&&remote.cash==cash&&remote.stock[t.item()]==buyer&&gold==c.gold&&assets(c)==sum,"unsafe refund");
        save(c);
    }
    // Hold unrelated market and army ticks still for exact double-entry checks.
    // Real continuous clocks and collisions are checked separately in crossing().
    private static void ledger(int branch)throws Exception{
        var c=available(88);var m=c.naval.traffic.best(c);
        var a=c.sites.get(30);var b=c.sites.get(m.port());
        int ac=a.cash,bc=b.cash,stock=a.stock[m.item()],far=b.stock[m.item()],silver=c.gold,total=assets(c);
        order(c,charter(m.vessel()));
        if(type!=null){
            var bad=parse(encode(c).replace("\"escortShare\":"+m.fee(),"\"escortShare\":0"),Campaign.class);
            check(!bad.naval.valid(bad),"unsigned mandate accepted");
        }
        if(branch==1)c.fronts.blockade=2;
        if(branch==2)b.stock[m.item()]+=b.space(m.item());
        int stockAfter=b.stock[m.item()];
        int steps=0;
        while(c.naval.sailing()&&++steps<3500){
            c.time++;c.naval.advance(c);
            check(assets(c)==total&&!c.mission.active(),"charter balance or phantom ambush");
        }
        check(steps<3500&&c.naval.valid(c)&&c.naval.hired()<0,"orphaned merchant");
        String dock=c.naval.calls.speech(c);
        check(branch==2?dock.isEmpty()&&c.naval.calls.spokenAt()<0:
            dock.endsWith(NavalText.line("船主",branch==1?"中途返港":"全酬交货")),"arrival speaker "+branch);
        check(save(c).naval.calls.speech(c).equals(dock),"stale charter voice after load "+branch);
        check(c.sales==0,"merchant cargo or escort pay credited as personal sale");
        if(branch==0){
            check(c.gold==silver+m.fee()&&a.cash==ac+m.cash()-m.fee()&&b.cash+m.cash()==bc&&
                a.stock[m.item()]+m.count()==stock&&b.stock[m.item()]==far+m.count()&&c.naval.contracts()==1,
                "not paid by merchant proceeds");
        }else{
            int held=branch==1?m.count():0;
            check(c.gold==silver&&a.cash==ac&&b.cash==bc&&a.stock[m.item()]==stock-held&&
                c.naval.traffic.bonded(30,m.item())==held&&b.stock[m.item()]==stockAfter&&c.naval.contracts()==0,
                "barred or capped market paid out");
        }
    }
    private static void crossing(int mode)throws Exception{
        var c=available(mode==0?88:26);
        var sea=c.naval.traffic;var t=sea.best(c);
        int id=t.vessel(),source=30,dest=t.port();
        order(c,batch(PURCHASE,2,2));
        int budget=assets(c),balance=sea.inTransit(),cash=c.sites.get(dest).cash,stock=c.sites.get(source).stock[t.item()];
        int army=c.count();
        var q=order(c,charter(id));c.command("naval",q.code(),q.stamp());
        check(c.naval.hired()==id&&c.naval.escort()&&q.income()==t.fee()&&!q.risk()&&c.naval.hold()==2&&
            c.naval.good()==2&&c.naval.trips()==1&&c.count()==army,"wrong charter");
        check(assets(c)==budget&&sea.inTransit()==balance+t.cash()&&c.sites.get(dest).cash==cash-t.cash()&&
            c.sites.get(source).stock[t.item()]==stock-t.count()&&!sea.guarded(id),"duplicate ledger");
        c=route(save(c));boolean deliver=mode<=1;
        if(mode==0)check(!c.mission.active()&&c.naval.victories()==0,"automatic free victory");
        else{
            int pirate=c.naval.contact();
            check(c.mission.active()&&c.mission.type==NAVAL&&c.mission.action==CONVOY&&pirate>=NavalTraffic.TRADERS&&
                NavalTraffic.distance(c.naval.traffic.at(c,pirate),c.x,c.y)<=3.8,"phantom interception");
            c=save(c);int token=c.mission.serial;
            if(mode==1)c.mission.settle(c,SUCCESS,82,true,new int[4],0,58,new int[4]);
            if(mode==2)c.command("withdraw",token,NAVAL);
            if(mode==3)c.mission.settle(c,SUCCESS,82,true,new int[4],0,0,new int[4]);
            if(mode==4)c.mission.settle(c,INJURY,0,false,new int[4],0,36,new int[4]);
            int gold=c.gold;
            c.mission.settle(c,SUCCESS,82,true,new int[4],0,58,new int[4]);
            c.command("withdraw",token,NAVAL);
            check(!c.mission.active()&&c.naval.contracts()==0&&c.gold==gold&&
                (mode==3)==(c.naval.hired()<0),"premature or duplicate reward");
            c=route(save(c));
        }
        c=save(c);
        check(c.here==(mode==2||mode==4?source:dest)&&c.naval.hired()==-1&&!c.naval.sailing()&&
            c.naval.contracts()==(deliver?1:0)&&c.naval.deliveries()==c.naval.contracts(),"wrong result "+mode);
        check(c.naval.hold()==(mode==4?0:2)&&c.naval.traffic.at(c,id)==null,"double courier or owner cargo lost "+mode);
        check(c.naval.traffic.tender(c,id)==null||mode!=3,"sunk vessel immediately available");
        System.out.println("CHARTER_TRIP mode="+mode+" port="+c.here+" wins="+c.naval.victories()+" hired="+c.naval.contracts()+" held="+c.naval.hold());
    }
    private static void berthWait(Campaign c,int hours){
        int before=c.time;
        c.command("wait",hours,0);
        for(int step=0;step<1600&&!c.paused;step++)c.tick();
        check(c.paused&&c.time==before+hours*Campaign.PER_HOUR&&c.here==31,"interrupted berth wait");
    }
    private static void alternatives()throws Exception{
        var c=berth(31);c.command("speed",4,0);order(c,BUY);
        berthWait(c,24);berthWait(c,24);berthWait(c,20);
        var n=c.naval;
        var first=n.traffic.best(c);
        check(first!=null&&first.port()==30,"no high bid");
        var next=n.traffic.nextTender(c,first.vessel());
        check(next!=null&&next.port()==35&&first.fee()>next.fee()&&
            first.equals(n.traffic.nextTender(c,next.vessel())),"alternative hidden");
        check(n.traffic.nextTender(c,-1)==null&&n.traffic.nextTender(c,NavalTraffic.TRADERS)==null,"invalid vessel");
        var old=n.offer(c,charter(next.vessel()));
        check(old.enabled()&&old.income()==next.fee(),"alternative not signable");
        berthWait(c,1);
        var renewed=n.offer(c,old.code());
        check(renewed.enabled()&&next.equals(n.traffic.tender(c,next.vessel()))&&old.stamp()!=renewed.stamp(),
            "old ticket survived a change of hour");
        int silver=c.gold,stock=c.sites.get(31).stock[next.item()],firstCash=c.sites.get(first.port()).cash,
            secondCash=c.sites.get(next.port()).cash;
        c.command("naval",old.code(),old.stamp());
        check(!n.sailing()&&n.hired()==-1&&c.gold==silver&&c.sites.get(31).stock[next.item()]==stock,
            "stale ticket silently signed");
        if(type!=null){
            var fork=save(c);
            var lost=fork.naval.offer(fork,charter(first.vessel()));
            berthWait(fork,1);
            var f=fork.naval;int left=fork.sites.get(31).stock[next.item()];
            check(f.traffic.tender(fork,first.vessel())==null&&next.equals(f.traffic.best(fork))&&
                f.traffic.nextTender(fork,next.vessel())==null,"departed ship still offered");
            fork.command("naval",lost.code(),lost.stamp());
            check(!f.sailing()&&f.hired()==-1&&fork.sites.get(31).stock[next.item()]==left,"departed bid inherited by new ship");
            order(fork,charter(next.vessel()));
            fork.command("stop",0,0);
            check(fork.paused&&f.hired()==next.vessel()&&f.destination()==next.port()&&f.escrow()==next.cash()&&
                f.traffic.convoy(next.vessel(),31,next.port(),next.item(),next.count(),next.fee()),"unverified substitution");
            fork=save(fork);
            order(fork,REVERSE);fork=route(fork);
            check(fork.here==31&&fork.naval.hired()==-1&&fork.naval.escrow()==0&&fork.gold==silver,
                "later departure return");
        }
        order(c,renewed.code());
        c.command("naval",renewed.code(),renewed.stamp());
        check(n.hired()==next.vessel()&&n.destination()==next.port()&&n.promised()==next.fee()&&
            n.escrow()==next.cash()&&c.sites.get(first.port()).cash==firstCash&&
            c.sites.get(next.port()).cash==secondCash-next.cash()&&c.sites.get(31).stock[next.item()]==stock-next.count(),
            "signature applied to another ship or charged twice");
        c=save(c);n=c.naval;
        check(n.hired()==next.vessel()&&n.destination()==next.port(),"chosen charter lost after save");
        order(c,REVERSE);
        c=route(c);n=c.naval;
        check(c.here==31&&!n.sailing()&&n.escrow()==0&&n.hired()==-1&&n.contracts()==0&&c.gold==silver,
            "cancelled charter paid");
        System.out.println("CHARTER_ALTERNATIVE time=740 top="+first.vessel()+"/"+first.port()+
            " selected="+next.vessel()+"/"+next.port()+" stale=true returned=true");
    }
    public static void main(String[] args)throws Exception{
        try{type=Class.forName("com.google.gson.Gson");gson=type.getConstructor().newInstance();}
        catch(ClassNotFoundException ignored){System.out.println("CHARTER_SAVE skipped: no Gson");}
        migration();north();merchants();recall(false);recall(true);closed();alliance();cancel();alternatives();
        for(int i=0;i<3;i++)ledger(i);
        for(int i=0;i<=4;i++)crossing(i);
        System.out.println("CHARTER_CHECKS assertions="+checks+" saves="+saves);
    }
}
