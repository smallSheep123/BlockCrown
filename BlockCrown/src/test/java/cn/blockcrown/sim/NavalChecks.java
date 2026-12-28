package cn.blockcrown.sim;

import java.lang.reflect.Method;
import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.Terrain.*;
import static java.lang.Math.*;

/** No Minecraft classes. Exercises projected chart geometry, transactions,
 * account restrictions, receipts, replay, tactical AI and deck alignment. */
public final class NavalChecks {
    private NavalChecks(){}
    private static int checks,routes,replays,maxLane,combat;
    private static Object gson;
    private static Method write,read;
    private static void require(boolean condition,String label){
        checks++;
        if(!condition)throw new AssertionError(label);
    }
    private static void codec()throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            write=type.getMethod("toJson",Object.class);
            read=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException skipped){System.out.println("NAVAL_SAVE skipped: no Gson");}
    }
    private static Campaign reload(Campaign c){
        if(gson==null)return c;
        try{
            String encoded=(String)write.invoke(gson,c);
            var d=(Campaign)read.invoke(gson,encoded,Campaign.class);
            require(d.mission.valid(d)&&d.naval.valid(d)&&d.roster.valid(d),"invalid reload");
            require(d.x==c.x&&d.y==c.y&&d.encounter==c.encounter&&d.time==c.time&&c.random==d.random,"reload moved clock or fleet");
            require(write.invoke(gson,d.naval).equals(write.invoke(gson,c.naval)),"reload changed ledger");
            replays++;return d;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void projection(){
        for(long seed:new long[]{143748,143749,42,1,0,35,2026,-77,98235,Long.MAX_VALUE}){
            var atlas=Terrain.atlas(seed);
            for(int from:ports())for(int to:ports())if(from!=to){
                var leg=NavalChart.plot(seed,from,to);
                require(leg!=null,"no channel "+seed+" "+from+" -> "+to);
                int[] tiles=leg.cells();int a=leg.first(),b=leg.last(),m=leg.rendezvous();
                require(a>0&&a<m&&m<b&&b<tiles.length-1&&tiles.length<2048,"empty segment");
                var start=Realm.PLACES[from];var end=Realm.PLACES[to];
                require(tiles[0]==start.x()+start.y()*W&&tiles[tiles.length-1]==end.x()+end.y()*W,"wrong markets");
                for(int i=0;i<tiles.length;i++){
                    int x=tiles[i]%W,z=tiles[i]/W;
                    boolean sea=i>=a&&i<=b;
                    require(sea?atlas.kind(x,z)==Terrain.WATER:atlas.connected(x,z),"sailing over land");
                    if(i==0)continue;
                    int px=tiles[i-1]%W,pz=tiles[i-1]/W;
                    require(abs(x-px)<=1&&abs(z-pz)<=1&&(x!=px||z!=pz),"jumped step");
                    if(sea&&i>a)require(atlas.kind(x,pz)==Terrain.WATER&&atlas.kind(px,z)==Terrain.WATER,"cut corner");
                }
                int tx=tiles[m]%W,tz=tiles[m]/W;
                require(NavalChart.clear(atlas,tx,tz),"shoal at encounter");
                for(int dx=-64;dx<=64;dx+=16)for(int dz=-64;dz<=64;dz+=16){
                    var s=atlas.column(blockX(tx)+dx,blockZ(tz)+dz);
                    require(s.flooded()&&s.floor()==SEA,"3D battle would enter a beach");
                }
                if(from==30)require(HarbourPlan.district(blockX(tiles[a]%W)-start.bx(),blockZ(tiles[a]/W)-start.bz()),"port exit missed quay");
                routes++;maxLane=max(maxLane,tiles.length);
            }
        }
        require(NavalChart.plot(143748,30,30)==null&&NavalChart.plot(143748,30,0)==null,"invented water connection");
    }
    private static Campaign port(){
        var c=Campaign.create(143748L);
        var town=Realm.PLACES[30];c.setFoot(town.bx(),town.bz(),true);
        require(c.here==30&&c.paused&&c.gold==200&&c.naval.valid(c),"start");
        return c;
    }
    private static Offer submit(Campaign c,int action){
        var q=c.naval.offer(c,action);
        require(q.enabled(),"bad action "+action+": "+q.block());
        c.command("naval",q.code(),q.stamp());
        require(c.naval.valid(c)&&c.mission.valid(c),"invalid after command "+action);
        return q;
    }
    private static Campaign boat(){
        var c=port();long rng=c.random;
        var q=c.naval.offer(c,BUY);
        c.command("naval",q.code(),q.stamp()+1);require(c.gold==200&&c.naval.boat()==0,"token changed purse");
        submit(c,BUY);
        require(c.gold==136&&c.naval.hp()==96&&c.naval.moored()==30,"buy");
        c.command("naval",q.code(),q.stamp());require(c.gold==136&&rng==c.random,"double purchase or rng");
        return c;
    }
    private static void tick(Campaign c){
        if(c.paused&&c.encounter<0)c.command("pause",0,0);
        c.tick();
        require(c.naval.valid(c)&&c.mission.valid(c),"bad voyage "+c.naval.status(c)+" "+c.x+"/"+c.y);
    }
    private static void sailToEvent(Campaign c){
        int limit=0;
        while(c.encounter<0&&c.naval.sailing()&&limit++<5100)tick(c);
        require(limit<5100,"stuck航程");
    }
    private static Campaign ambush(){
        var c=boat();int parties=c.parties.size();
        var start=c.sites.get(30);var end=c.sites.get(35);
        int stock=start.stock[0],cash=end.cash;
        var q=submit(c,sail(35,CONVOY));
        require(q.risk()&&q.income()==29&&q.cargoValue()==42&&q.escrow()==71&&c.naval.escrow()==71&&
            start.stock[0]==stock-q.quantity()&&end.cash==cash-q.escrow(),"freight not reserved");
        require(c.here<0&&c.naval.threatened()&&!c.paused&&c.path.isEmpty(),"not at sea");
        int funds=c.gold,qty=c.cargo[0],time=c.time;
        c.command("visit",0,0);c.command("wait",24,0);c.command("hire",1,0);c.command("work",0,0);
        c.command("naval",q.code(),q.stamp());
        require(c.gold==funds&&c.cargo[0]==qty&&c.path.isEmpty()&&c.waitUntil<0&&c.here<0,"land order during voyage");
        c.command("stop",0,0);c.tick();
        require(c.time==time&&c.paused&&c.naval.sailing(),"stop lost route");
        c.command("speed",4,0);
        while(!c.naval.afloat())tick(c);
        c=reload(c);
        sailToEvent(c);
        require(c.mission.type==NAVAL&&c.mission.serial==1&&c.parties.size()==parties+1&&c.naval.afloat(),"interception");
        require(c.mission.allowed(c)==3&&c.mission.escorts()==0&&c.mission.opposition(c)==-1&&c.mission.returnPage()==0,"borrowed escort");
        int token=c.mission.serial;
        c.command("withdraw",token+1,NAVAL);c.command("direct",token,NAVAL);
        c.command("auto",0,0);c.command("fight",token,NAVAL);c.command("pause",0,0);
        require(c.mission.active()&&c.naval.threatened()&&c.paused,"wrong confirmation");
        return reload(c);
    }
    private static void ordinary(){
        var inland=Campaign.create(143748);
        require(!inland.naval.offer(inland,BUY).enabled(),"inland purchase");
        require(!inland.mission.begin(inland,NAVAL,CONVOY,35),"invented encounter");
        if(gson!=null){
            try{
                Campaign old=(Campaign)read.invoke(gson,"{}",Campaign.class);
                require(old.naval!=null&&old.naval.valid(old)&&old.naval.hp()==0,"old save invented ship");
            }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        }
        var c=boat();
        for(int op:new int[]{Integer.MIN_VALUE,-5,-1,0,9,999,Integer.MAX_VALUE,sail(30,PASSAGE),sail(3,CONVOY),sail(33,9)})
            require(!c.naval.offer(c,op).enabled(),"bad command "+op);
        c.career.attached=0;require(!c.naval.offer(c,sail(35,PASSAGE)).enabled(),"left attached army");
        c.career.attached=-1;
        int before=c.gold;
        var q=submit(c,sail(35,PASSAGE));
        require(!q.risk()&&c.gold==before-q.cost(),"safe fare");
        sailToEvent(c);
        require(c.here==35&&c.naval.moored()==35&&c.naval.trips()==1&&!c.mission.active(),"direct passage");
        int t=c.time;var p=Realm.PLACES[30];
        c.setFoot(p.bx(),p.bz(),true);
        require(!c.naval.offer(c,sail(35,PASSAGE)).enabled(),"distant ship");
        submit(c,FETCH);
        require(c.naval.moored()==30&&c.time>t,"boat recall requires time");
        c=boat();submit(c,UPGRADE);
        require(c.naval.hp()==132&&c.naval.crewLimit()==10&&c.naval.capacity()==28&&!c.naval.offer(c,UPGRADE).enabled(),"refit");
        c=boat();c.domain.siege=30;
        require(!c.naval.offer(c,sail(35,CONVOY)).enabled(),"siege escape");
        c.domain.siege=-1;
        for(int age:new int[]{0,5,12,26,70,112}){
            c=boat();submit(c,sail(35,PASSAGE));c.command("speed",4,0);
            for(int t0=0;t0<age&&c.naval.sailing();t0++)tick(c);
            if(!c.naval.sailing())continue;
            submit(c,REVERSE);c=reload(c);sailToEvent(c);
            require(c.here==30&&c.naval.moored()==30,"return failed");
        }
    }
    private static void quays(){
        int runs=0;
        for(int stop:ports())for(int delay:new int[]{-1,0,2}){
            Campaign c=Campaign.create(143748L);
            var place=Realm.PLACES[stop];
            c.setFoot(place.bx()+6,place.bz()+(stop==30?102:min(place.radius()-1,44)),true);
            double a=c.x,b=c.y;
            require(c.here==stop&&b-place.y()>1,"walking fixture "+stop);
            submit(c,BUY);
            int target=stop==30?35:30;
            var ordinary=NavalChart.plot(c.seed,stop,target);
            int[] cached=ordinary.cells().clone();
            submit(c,sail(target,PASSAGE));
            c=reload(c);
            require(c.x==a&&c.y==b&&c.naval.sailing(),"board teleported from market district");
            c.command("speed",4,0);
            for(int i=0;i<delay;i++)tick(c);
            if(delay>=0){submit(c,REVERSE);c=reload(c);}
            sailToEvent(c);
            int end=delay>=0?stop:target;
            require(c.here==end&&c.naval.moored()==end&&c.naval.trips()==1,"lost district crossing");
            require(java.util.Arrays.equals(cached,NavalChart.plot(c.seed,stop,target).cells()),"cached road changed");
            runs++;
        }
        System.out.println("NAVAL_QUAYS footDepartures="+runs);
    }
    private static void cargo(){
        var c=boat();
        var q=c.naval.offer(c,sail(35,TRADE+2));
        var site=c.sites.get(30);
        int oldCash=site.cash,stock=site.stock[2],gold=c.gold;
        require(q.enabled()&&q.quantity()>0&&q.cost()>0,"no cargo quote");
        submit(c,q.code());
        require(c.naval.hold()==q.quantity()&&site.cash==oldCash+q.cost()&&site.stock[2]==stock-q.quantity()&&c.gold==gold-q.cost(),"transit accounting");
        submit(c,REVERSE);sailToEvent(c);
        require(c.naval.hold()==q.quantity()&&c.naval.moored()==30,"returned hold");
        int n=c.naval.hold(),prior=c.cargo[2];submit(c,UNLOAD);
        require(c.cargo[2]==prior+n&&c.naval.hold()==0,"unload lost goods");
        c=boat();var destination=c.sites.get(35);
        destination.cash=destination.sell(2)-1;
        q=c.naval.offer(c,sail(35,TRADE+2));
        require(q.enabled()&&q.income()==0,"quoted a fraction of a good");
        destination.cash=destination.sell(2);
        q=submit(c,q.code());require(q.income()==destination.cash,"quote for a single affordable good");
        c=reload(c);
        for(int i=0;i<5100&&c.naval.sailing();i++){
            if(c.mission.active())c.mission.settle(c,SUCCESS,85,false,new int[4],0,0,new int[4]);
            if(c.naval.next()>=c.naval.steps()-3)c.sites.get(35).cash=0;
            tick(c);
        }
        require(c.here==35&&c.naval.hold()==q.quantity(),"sold with no cash");
        c.sites.get(35).cash=900;int money=c.gold;
        var sale=submit(c,SELL);
        c.command("naval",sale.code(),sale.stamp());
        require(c.sales==sale.income()&&c.gold==money+sale.income()&&c.naval.hold()==0,"double sale");
        c=boat();
        submit(c,sail(35,CONVOY));
        int t=c.sites.get(35).cash;
        submit(c,REVERSE);sailToEvent(c);
        require(c.here==30&&c.naval.deliveries()==0&&c.sites.get(35).cash>t,"escrow not returned");
    }
    private static void outcomes(){
        var c=ambush();
        int ticket=c.mission.serial,number=c.parties.size(),gold=c.gold;
        var crew=c.roster.people(c);
        int one=crew.get(0).id,two=crew.get(1).id;
        c.roster.field(new int[]{one,two},new int[0],new int[]{2,0});
        c.mission.settle(c,SUCCESS,65,true,new int[4],0,47,new int[4]);
        require(c.gold==gold+21&&c.naval.victories()==1&&c.naval.battles()==1&&c.naval.deliveries()==0,"late payment or prize");
        require(c.naval.hp()==65&&c.roster.get(c,one).kills==2&&c.roster.get(c,two).fights==1,"crew ledger");
        c.mission.settle(c,SUCCESS,96,true,new int[4],0,68,new int[4]);c.command("withdraw",ticket,NAVAL);
        require(c.parties.size()==number-1&&c.naval.hp()==65&&c.gold==gold+21,"double result");
        c=reload(c);sailToEvent(c);
        require(c.sales==0&&c.here==35&&c.naval.deliveries()==1&&c.gold==gold+21+29&&c.naval.escrow()==0,"deliver");
        int price=c.naval.offer(c,REPAIR).cost();int old=c.gold;
        submit(c,REPAIR);require(c.naval.hp()==96&&c.gold==old-price,"repair");
        c=ambush();
        c.mission.settle(c,SUCCESS,49,false,new int[4],0,0,new int[4]);c=reload(c);sailToEvent(c);
        require(c.here==35&&c.naval.victories()==1&&c.naval.deliveries()==0&&c.gold==144,"paid for lost cargo ship");
        c=ambush();c.command("withdraw",c.mission.serial,NAVAL);
        require(c.naval.returning()&&c.naval.hp()==96&&c.roster.people(c).get(0).fights==0,"withdraw invented crew loss");
        c=reload(c);sailToEvent(c);require(c.here==30&&c.gold==136&&c.naval.trips()==1&&c.naval.battles()==0,"withdrawal receipt");
        c=ambush();
        c.mission.settle(c,INJURY,0,false,new int[]{1,0,0,0},1,0,new int[4]);
        require(c.naval.hp()==0&&c.here<0&&c.mission.convalescent(c)&&c.naval.returning()&&c.count()==2,"injury or crew loss");
        c=reload(c);sailToEvent(c);require(c.here==30&&c.naval.defeats()==1&&c.naval.battles()==1&&c.naval.moored()==30,"tow");
        require(!c.naval.offer(c,sail(35,PASSAGE)).enabled(),"sank but ready");
        int time=c.time;submit(c,CAREEN);
        require(c.naval.hp()==96&&c.time==time+Campaign.PER_DAY&&c.naval.valid(c),"careen clock");
        require(!c.naval.offer(c,sail(35,CONVOY)).enabled()&&c.naval.offer(c,sail(35,PASSAGE)).enabled(),"wounded command");
    }
    /** Advance only the clock. The physical ships stay at sea with their
     * last volleys in flight. Resolve contacts, misses and a mutual sinking
     * before declaring an expired engagement with both hulls still afloat. */
    private static void lastVolley()throws ReflectiveOperationException{
        var tick=NavalDuel.class.getDeclaredField("tick");tick.setAccessible(true);
        int end=NavalDuel.LIMIT;
        for(int i=0;i<4;i++){
            var d=new NavalDuel(143748L,false,16,false,0,1);
            tick.setInt(d,end-1);
            var a=d.own;var b=d.foe;
            boolean miss=i==0,mutual=i==2,late=i==3;
            d.bolts().add(new NavalDuel.Volley(a.id,b.id,a.x(),a.z(),b.x()+(miss?20:0),b.z(),
                25,end-(late?24:25),b.hp()));
            if(mutual)d.bolts().add(new NavalDuel.Volley(b.id,a.id,b.x(),b.z(),a.x(),a.z(),25,end-25,a.hp()));
            d.step(0,0,false,1);
            var verdict=i==1?NavalDuel.Phase.WON:NavalDuel.Phase.LOST;
            require(d.now()==end&&d.phase()==verdict&&d.left()==0,"deadline volley "+i);
            require(b.hp()==(miss||late?b.max:0)&&a.hp()==(mutual?0:16),"last-tick hulls "+i);
            int hits=0,misses=0;
            for(var event:d.events()){
                if(event.kind()==NavalDuel.Event.HIT)hits++;
                if(event.kind()==NavalDuel.Event.MISS)misses++;
            }
            require(hits==(mutual?2:i==1?1:0)&&misses==(miss?1:0),"last-tick events "+i);
            d.step(1,1,true,0);
            require(d.now()==end&&d.phase()==verdict&&b.hp()==(miss||late?b.max:0),"late verdict "+i);
        }
        // The first eight ticks of a real burning bolt end exactly at the deadline.
        var c=ambush();c.cargo[3]=1;
        var d=new NavalDuel(c);var a=d.own;var b=d.foe;
        tick.setInt(d,end-8);
        var brand=new NavalDuel.Volley(a.id,b.id,a.x(),a.z(),b.x(),b.z(),25,end-32,b.hp()-1,NavalWatch.HULL,.17);
        d.fire.order(true);require(d.fire.loose(brand)&&c.cargo[3]==0,"final brand supplies");
        d.bolts().add(brand);
        for(int i=0;i<7;i++)d.step(0,-1,false,1);
        require(!d.ended()&&d.fire.burning(b.id)&&b.hp()==1,"premature fire loss");
        d.step(0,-1,false,1);
        require(d.now()==end&&d.phase()==NavalDuel.Phase.WON&&d.fire.damage(b.id)==1&&b.hp()==0,"deadline fire");
    }
    private static void deadline(){
        for(boolean clear:new boolean[]{false,true}){
            var c=ambush();var d=new NavalDuel(c);
            int ticket=c.mission.serial,gold=c.gold;
            for(int t=1;t<NavalDuel.LIMIT;t++){
                d.step(0,-1,false,1);
                require(!d.ended()&&d.left()==(NavalDuel.LIMIT-t+19)/20,"early expiry "+t);
            }
            require(d.phase()==NavalDuel.Phase.BOARD&&d.left()==1&&d.merchant.hp()>0,"last-second boarding");
            d.step(0,0,false,clear?0:1);
            var verdict=clear?NavalDuel.Phase.WON:NavalDuel.Phase.LOST;
            require(d.left()==0&&d.phase()==verdict&&d.ended(),"last second ignored");
            d.step(1,1,true,clear?1:0);
            require(d.phase()==verdict&&d.now()==NavalDuel.LIMIT,"changed after time");
            d.account(c,ticket);
            c.mission.settle(c,clear?SUCCESS:FAILURE,d.own.hp(),true,new int[4],0,d.merchant.hp(),new int[4]);
            require(c.naval.returning()!=clear&&c.naval.receipt().contains("超时")!=clear&&
                c.naval.victories()==(clear?1:0)&&c.naval.defeats()==(clear?0:1)&&c.gold==gold+(clear?21:0),
                "wrong outcome after clock expired "+c.naval.receipt());
            int pay=clear?c.naval.due():0;
            c=reload(c);
            c.mission.settle(c,SUCCESS,96,true,new int[4],0,68,new int[4]);
            sailToEvent(c);
            require(c.here==(clear?35:30)&&c.naval.deliveries()==(clear?1:0)&&
                c.naval.escrow()==0&&c.naval.hp()==d.own.hp()&&c.gold==gold+(clear?21+pay:0),"unsettled timeout");
        }
        System.out.println("NAVAL_LIMIT tick="+NavalDuel.LIMIT+" lastKill=won survivors=lost replay=false");
    }
    private static int ledgers(Campaign c){
        int n=c.naval.traffic.inTransit();
        for(var s:c.sites)n+=s.cash;
        for(var country:c.war.nations)n+=country.treasury;
        return n;
    }
    private static void traffic(){
        var c=port();
        int before=ledgers(c);
        int purse=c.gold;int[] cargoBefore=c.cargo.clone();long seedBefore=c.random;
        for(int i=0;i<600;i++){c.time++;c.naval.watch(c);}
        require(ledgers(c)==before&&c.naval.traffic.sales()>0&&c.naval.boat()==0&&
            c.gold==purse&&c.random==seedBefore&&java.util.Arrays.equals(cargoBefore,c.cargo),
            "unowned trade must run without using the player's purse, cargo or RNG");
        c=boat();long rng=c.random;before=ledgers(c);
        int cargo=0;var atlas=Terrain.atlas(c.seed);
        for(int i=0;i<980;i++){
            // Isolate the merchant ledgers from the land AI. The real clock
            // integration is separately exercised by all player voyages.
            c.time++;c.naval.watch(c);
            if(i%97==0)c=reload(c);
            var world=c.naval.traffic;
            require(ledgers(c)==before&&c.random==rng,"merchant created coins or consumed campaign RNG");
            for(int j=0;j<NavalTraffic.SHIPS;j++){
                var at=world.at(c,j);if(at==null)continue;
                if(at.loaded())cargo++;
                require(at.raider()==(j>=NavalTraffic.TRADERS)&&Naval.port(at.from())&&Naval.port(at.to())&&
                    atlas.kind((int)round(at.x()),(int)round(at.y()))==Terrain.WATER,"phantom fleet");
            }
        }
        require(cargo>0&&c.naval.traffic.sales()>0&&c.naval.traffic.raids()>0,"inert NPC sea");
        System.out.println("NAVAL_TRADE deliveries="+c.naval.traffic.sales()+" plunder="+c.naval.traffic.raids());
        c=boat();submit(c,sail(35,TRADE+2));sailToEvent(c);
        require(c.naval.contact()>=NavalTraffic.TRADERS&&c.mission.type==NAVAL,"no local interception");
        c=reload(c);
        int reaver=c.naval.contact();
        require(NavalTraffic.distance(c.naval.traffic.at(c,reaver),c.x,c.y)<3.81,"distant interception");
        c.mission.settle(c,SUCCESS,85,false,new int[4],0,0,new int[4]);
        c=reload(c);
        require(c.naval.traffic.at(c,reaver)==null&&c.naval.traffic.cleared()==1&&c.naval.traffic.resting(c)==1,"defeated ship still on station");
        sailToEvent(c);
        c.spendHours(49);
        require(c.naval.traffic.resting(c)==0&&c.naval.traffic.cleared()==1,"pirate refit clock");
    }
    private static void squadron(){
        var c=boat();
        int before=c.gold;
        var bow=submit(c,NavalFleet.BOW);submit(c,NavalFleet.BELT);
        c.command("naval",bow.code(),bow.stamp());
        require(c.gold==before-84&&c.naval.fleet.bow()&&c.naval.fleet.belt()&&
            !c.naval.offer(c,NavalFleet.BUILD).enabled(),"gear payment");
        // Test account for a mid-game fleet without editing the roster.
        c.gold=900;int men=c.count();
        var make=submit(c,NavalFleet.BUILD);
        c.command("naval",make.code(),make.stamp());
        require(c.naval.fleet.count()==1&&c.gold==816,"duplicate cutter");
        submit(c,NavalFleet.BUILD);
        require(c.gold==706&&c.count()==men&&c.naval.fleet.manned(c)==1&&!c.naval.offer(c,NavalFleet.BUILD).enabled(),"minted crew or hull");
        c.command("hire",2,0);
        require(c.count()==men+2&&c.naval.fleet.manned(c)==2,"manning");
        submit(c,NavalFleet.ROSTER);require(c.naval.fleet.manned(c)==0,"order ignored");
        submit(c,NavalFleet.ROSTER);
        c=reload(c);submit(c,sail(35,CONVOY));sailToEvent(c);
        require(c.mission.allowed(c)==c.count()&&c.mission.type==NAVAL,"lost roster");
        var a=new NavalDuel(c);var b=new NavalDuel(c);var empty=new NavalDuel(c);
        require(a.escorts()==2&&a.foe.hp()==NavalDuel.enemyMax(false,2),"wrong battle size");
        int fired=0,silent=0;
        for(int t=0;t<245&&!a.ended();t++){
            for(int i=0;i<2;i++){
                a.order(i,2,0);b.order(i,2,2);empty.order(i,0,0);
            }
            a.step(0,-1,t%4==0&&a.canFire(),6);b.step(0,-1,false,6);empty.step(0,-1,false,6);
            for(var e:a.events())if(e.kind()==NavalDuel.Event.LOOSE&&e.ship()>=NavalDuel.CUTTER)fired++;
            for(var e:empty.events())if(e.kind()==NavalDuel.Event.LOOSE&&e.ship()>=NavalDuel.CUTTER)silent++;
            for(int k=NavalDuel.CUTTER;k<a.size();k++){
                require(a.hull(k).distance(a.own)>16&&a.hull(k).distance(a.foe)>16&&
                    a.hull(k).distance(a.merchant)>16,"cutter inside hull");
            }
        }
        require(fired>0&&silent==0&&a.hull(NavalDuel.CUTTER).distance(b.hull(NavalDuel.CUTTER))>1,"escort orders ignored");
        require(a.phase()==NavalDuel.Phase.WON,"squadron did not win");
        a.account(c,c.mission.serial);
        c.mission.settle(c,SUCCESS,a.own.hp(),false,new int[4],0,a.merchant.hp(),new int[4]);
        c=reload(c);sailToEvent(c);
        require(c.naval.fleet.hull(0)==a.hull(NavalDuel.CUTTER).hp()&&c.naval.fleet.hull(1)==a.hull(NavalDuel.CUTTER+1).hp(),"lost damage");
        c.naval.fleet.damage(0,0);
        c=reload(c);
        require(c.naval.fleet.manned(c)==1&&c.naval.fleet.slot(c,0)==1,"damaged wing active");
        int silver=c.gold;
        var repair=submit(c,REPAIR);
        require(repair.cost()>=23&&c.gold==silver-repair.cost()&&c.naval.fleet.missing()==0,"free refloat");
        System.out.println("NAVAL_SQUADRON cutters=2 guns="+fired+" crew="+c.count()+" hull="+c.naval.hp());
    }
    private static void skirmishes(){
        int sunk=0,boarding=0,lost=0,threats=0,forewarned=0,missed=0;
        for(int seed=0;seed<48;seed++)for(int plan=0;plan<8;plan++){
            boolean large=seed%2==0;
            var f=new NavalDuel(seed,large,large?132:96,true,seed%8,1+seed%3);
            boolean hook=false;
            int warned=-100;
            for(int t=0;t<=NavalDuel.LIMIT&&!f.ended();t++){
                boolean press=plan>0&&plan<5&&t%4==1&&(plan!=1||f.canFire());
                if(f.sighted()==NavalDuel.OWN)warned=t;
                f.step(switch(plan){case 0,1,2,6->0;case 3->f.bearing()/25d;case 4->sin(t*.047);case 7->t-warned<30?1:0;default->.18;},
                    switch(plan){case 1,6->-1;case 2,3,4,5,7->1;default->0;},press,4);
                for(var e:f.events())if(e.shot()!=null&&e.shot().source()==NavalDuel.RAIDER&&e.shot().target()==NavalDuel.OWN){
                    if(e.kind()==NavalDuel.Event.LOOSE){require(t==warned,"silent enemy volley");forewarned++;}
                    if(e.kind()==NavalDuel.Event.MISS&&plan==7)missed++;
                }
                if(f.merchant.hp()<NavalDuel.FREIGHT)threats++;
                require(hypot(f.own.x(),f.own.z())<65&&hypot(f.foe.x(),f.foe.z())<65&&f.distance()>6.9,"overlap or boundary");
                if(f.phase()==NavalDuel.Phase.SAIL)require(f.distance()>20,"crossed prow");
                if(f.phase()==NavalDuel.Phase.HAUL)hook=true;
                if(f.phase()==NavalDuel.Phase.BOARD){
                    require(hook&&f.boarded()&&abs(f.distance()-NavalDuel.BERTH)<1.e-5,"bad grapple");
                    require(abs(sin(f.own.heading()*2))<1e-6&&abs(sin(f.foe.heading()*2))<1e-6,"unaligned deck");
                    boarding++;f.step(1,1,true,0);
                    require(f.phase()==NavalDuel.Phase.WON,"captured enemy vessel");
                }
            }
            require(f.ended(),"unbounded duel");
            if(f.foe.hp()==0)sunk++;
            if(f.phase()==NavalDuel.Phase.LOST)lost++;
            var p=f.phase();f.step(1,1,true,0);
            require(f.phase()==p,"late hit");combat++;
        }
        require(forewarned>0&&missed>0,"raid cannot be evaded");
        require(sunk>0&&boarding>0&&lost>0&&threats>0,"missing tactical outcome: "+sunk+"/"+boarding+"/"+lost+"/"+threats);
        System.out.println("NAVAL_AI simulations="+combat+" sunk="+sunk+" boarded="+boarding+" losses="+lost);
    }
    public static void main(String[] args)throws Exception{
        codec();projection();ordinary();quays();cargo();outcomes();deadline();lastVolley();traffic();squadron();skirmishes();
        System.out.println("NAVAL_CHECKS routes="+routes+" longest="+maxLane+" saves="+replays+" assertions="+checks);
    }
}
