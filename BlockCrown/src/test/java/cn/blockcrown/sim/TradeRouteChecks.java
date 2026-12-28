package cn.blockcrown.sim;

import java.lang.reflect.Method;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.TradeRoutes.*;
import static cn.blockcrown.sim.FieldMission.SUCCESS;
import static cn.blockcrown.sim.FieldMission.FAILURE;

/** Exercise the signed P-page pathways under the actual campaign clock. Only
 * the Minecraft field results are supplied at the same boundary as Battle. */
public final class TradeRouteChecks {
    private TradeRouteChecks(){}
    private static Object gson;
    private static Method writer,reader;
    private static int assertions,reloads;
    private static void check(boolean value,String what){
        assertions++;
        if(!value)throw new AssertionError(what);
    }
    private static Campaign reload(Campaign c){
        check(c.stories.valid(c)&&c.mission.valid(c)&&c.routes.valid(c),"invalid records before save "+c.message);
        if(gson==null)return c;
        try{
            String raw=(String)writer.invoke(gson,c);
            Campaign d=(Campaign)reader.invoke(gson,raw,Campaign.class);
            check(d.stories.valid(d)&&d.mission.valid(d)&&d.routes.valid(d)&&writer.invoke(gson,d).equals(raw),
                "round trip changed orders or objective");
            reloads++;
            return d;
        }catch(ReflectiveOperationException bad){throw new AssertionError(bad);}
    }
    private static void at(Campaign c,int i){
        c.halt();c.clearRoute();c.here=i;
        Site s=c.sites.get(i);c.x=s.x;c.y=s.y;
    }
    private static Campaign fresh(int seed,int site){
        Campaign c=Campaign.create(seed);
        c.gold=2600;c.renown=30;c.speed=4;c.cargo[0]=25;c.safeUntil=20000;
        for(var bond:c.audience.bonds)bond.trust=13;
        at(c,site);return c;
    }
    private static void companion(Campaign c,int k){
        c.tales.companion=k;c.tales.links[k].phase=Tales.FRIEND;
        c.tales.links[k].trust=20;c.stories.joined(k);
    }
    private static int trust(Campaign c,int hero){return c.audience.bonds[hero].trust;}
    private static Stories.Option option(Campaign c,int k,int n){
        var page=c.stories.page(c,k);
        for(var o:page.options())if((o.packet()&31)==n)return o;
        throw new AssertionError(k+" missing "+n+" "+page.guide()+" "+page.speech()+" after "+c.message);
    }
    private static void choose(Campaign c,int k,int n){
        var o=option(c,k,n);
        check(o.available(),k+" "+n+" "+o.blocked());
        c.command("story",k,o.packet());
        c.command("story",k,o.packet()); // stale UI retry
    }
    private static void walk(Campaign c,int i){
        c.command("visit",i,0);
        for(int fuel=5000;fuel>0&&!c.paused;fuel--)c.tick();
        check(c.paused&&c.encounter<0,"travel interrupted "+i+" "+c.message);
    }
    private static void field(Campaign c,int k,int code){
        choose(c,k,ChapterDocket.ENTER);
        check(c.mission.active()&&c.mission.valid(c)&&c.mission.chapter.code==code,
            "field did not open "+code+" "+c.message);
        check(FieldMission.chapterKey(c.mission.returnPage())==k,"wrong page after field");
    }
    private static void settle(Campaign c,int outcome,int auxiliaries){
        c.mission.settle(c,outcome,1,false,new int[4],0,auxiliaries,null);
        check(!c.mission.active()&&c.encounter<0&&c.mission.valid(c),"operation remained active");
    }
    private static void fleet(){
        Campaign c=fresh(143748,4);
        long rng=c.random;int gold=c.gold,men=c.count();
        choose(c,10,3);
        check(c.random==rng&&c.gold==gold&&c.count()==men&&c.routes.shipVisible(),"temporary crew or random polluted");
        // Detours must leave the merchant vessel behind; returning to the
        // destination rejoins its actual path without affecting other travel.
        c.command("visit",19,0);
        for(int i=0;i<20;i++)c.tick();
        double x=c.routes.shipX(),y=c.routes.shipY();
        for(int i=0;i<15;i++)c.tick();
        check(c.routes.shipX()==x&&c.routes.shipY()==y,"vessel followed a detouring company");
        c=reload(c);
        walk(c,23);
        check(c.here==23&&!c.routes.shipVisible()&&c.stories.choice(10,1)==3&&c.routes.launched(c),"dock after detour");
        check(c.count()==men&&c.gold==gold-c.wages()*(c.day()-1)&&trust(c,2)==15,
            "no cash reward, no phantom sailors "+c.gold+" "+c.day()+" "+trust(c,2));
        c=reload(c);
        c.time+=30*PER_DAY-1;check(c.routes.launched(c),"fleet benefit ended early");
        c.time++;check(!c.routes.launched(c),"fleet benefit survived thirty days");
        for(int mode=0;mode<5;mode++){
            c=fresh(143749,4);choose(c,10,3);
            if(mode==1)c.war.peace(c,1,3,90);
            c=reload(c);walk(c,23);
            var r=c.routes;
            check(c.here<0&&r.engagement(10)==SHIP&&r.raider()==(mode==1?-1:3),"actual wartime raiders");
            check(Math.hypot(c.x-r.shipX(),c.y-r.shipY())<=3.5,"escort separated at ambush");
            check(Terrain.at(c.seed,round(r.shipX()),round(r.shipY())+1)==Terrain.WATER,"not at real coast");
            field(c,10,SHIP);
            check(c.mission.escorts()==20&&c.parties.get(c.encounter).faction==r.raider(),"wrong crew or flag");
            check(c.mission.chapter.mayCommand(),"escort command disabled");
            c=reload(c);int first=c.mission.serial,kind=c.mission.type;
            c.command("postpone",first,kind);field(c,10,SHIP);
            c.command("direct",first,kind);
            check(c.mission.active(),"stale command consumed a new ticket");
            if(mode==3){
                c.command("direct",c.mission.serial,c.mission.type);
                check(!c.mission.active()&&c.routes.sailorLosses()<=20&&c.count()<=men,"direct settlement");
                reload(c);continue;
            }
            int losses=mode==4?0:mode==0?10:11;
            boolean sunk=mode==2||mode==4;
            settle(c,sunk?FAILURE:SUCCESS,losses);
            check(!c.routes.battle(c,SHIP,SUCCESS,0)&&c.count()==men&&c.gold==gold,"duplicate escort receipt");
            c=reload(c);
            if(sunk){
                String expected=losses==0?ChapterDocket.SUNK:ChapterDocket.LOST;
                check(c.routes.sailorLosses()==losses&&c.stories.page(c,10).speech().equals(expected)&&
                    c.chronicle.pages.stream().anyMatch(e->e.detail.equals(expected)),"wrong survivors on record "+losses);
                check(!c.routes.shipVisible()&&!c.routes.launched(c)&&c.stories.stage(10)==0&&trust(c,2)==12,"lost ship advanced");
                at(c,4);
                c.time+=5*PER_DAY-1;
                check(!option(c,10,2).available(),"replacement too early");
                check(reload(c).stories.page(c,10).speech().equals(expected),"return changed the losses");
                c.time++;choose(c,10,2);
                check(c.stories.choice(10,1)==2&&!c.routes.launched(c),"failed escort replacement");
            }else{
                check(c.stories.busy(10)&&!c.routes.launched(c),"battle alone completed voyage");
                walk(c,23);
                check(c.here==23&&c.routes.launched(c)&&trust(c,2)==(losses>10?14:15)&&
                    c.stories.tasks.halfPay==(losses>10),"strict half-pay boundary "+losses);
            }
            reload(c);
        }
    }

    private static Campaign wheat(int seed){
        Campaign c=fresh(seed,8);choose(c,12,1);
        c.time+=61;
        c.gold=ChapterTasks.FEE-1;
        check(!option(c,12,1).available(),"free guide");
        c.gold=2600;
        int cash=c.gold;
        choose(c,12,1);
        check(c.gold==cash-ChapterTasks.FEE&&c.routes.active(WHEAT)&&!c.routes.loaded(),"one price");
        return c;
    }
    private static void deliveries(){
        Campaign c=wheat(143748);int fame=c.renown,queen=trust(c,4),lord=trust(c,0),heart=c.compact.popularity(2);
        double speed=c.speedBase();int stock=c.sites.get(0).stock[1];
        int deadline=c.time+5*Campaign.PER_DAY;
        walk(c,0);
        check(c.routes.loaded()&&c.routes.patrols()==3&&Math.abs(c.speedBase()-speed*.8)<1e-9,"cargo speed or guard count");
        check(stock-c.sites.get(0).stock[1]==6&&c.cargo[1]==0,"wheat duplicated into ordinary cargo");
        for(int i=0;i<3;i++)check(Terrain.valid(c.routes.seenX(i),c.routes.seenY(i)),"no last sighting");
        c=reload(c);c.career.realm=0;c.career.loyalty=80;
        walk(c,2);
        check(c.here<0&&!c.routes.loaded()&&c.routes.active(WHEAT)&&trust(c,0)==lord-2&&c.career.loyalty==72,
            "road check must cost wheat, trust and sworn loyalty");
        check(c.log.stream().anyMatch(s->s.contains("麦子叫巡兵拖走了"))&&
            c.log.stream().noneMatch(s->s.contains("磨工")),"miller spoke out on the road");
        c=reload(c);
        walk(c,2);
        String reminder="磨工：“你人到了，麦子呢？磨还空着，只剩"+Stories.waitTime(Math.max(1,deadline-c.time))+"了，你快想想办法。”";
        check(c.here==2&&c.routes.active(WHEAT)&&!c.routes.loaded()&&
            c.log.stream().filter(s->s.contains(reminder)).count()==1,"no empty cart at mill "+c.log);
        c=reload(c);
        int debt=c.gold;
        for(int t=0;t<60;t++)c.routes.tick(c);
        check(c.log.stream().filter(s->s.contains("磨工")).count()==1&&c.log.stream().anyMatch(s->s.contains(reminder))&&
            c.gold==debt,"miller repeated his greeting");
        walk(c,10);
        c.command("buy",1,3);
        check(!c.routes.loaded(),"partial replacement");
        c=reload(c);c.command("buy",1,3);
        check(c.routes.loaded()&&c.cargo[1]==0,"actual replacement load");
        int before=c.sites.get(2).stock[1];
        walk(c,2);
        check(c.routes.opened()&&!c.routes.loaded()&&c.stories.stage(12)==2&&
            (c.compact.copies&4)!=0&&trust(c,4)==queen+1&&c.compact.popularity(2)==heart+5&&c.renown==fame,
            "replacement delivery must have smaller relationship reward but full local benefit");
        check(c.sites.get(2).stock[1]>=before+6,"replacement grain not delivered");
        c=reload(c);
        c=wheat(143748);
        walk(c,0);walk(c,10);walk(c,2);
        check(c.routes.opened()&&trust(c,4)==queen+2&&trust(c,0)==lord,"western detour should avoid patrol");
        c=wheat(143749);walk(c,0);c.war.peace(c,0,2,90);walk(c,2);
        check(c.routes.opened()&&trust(c,0)==lord&&trust(c,4)==queen+2,"truce failed to stand patrols down");
        for(int run=2;run<=4;run++){
            walk(c,8);
            int cash=c.gold;choose(c,12,ChapterDocket.EXTRA);
            check(c.gold==cash-ChapterTasks.FEE&&c.routes.active(WHEAT),"repeat signature and payment");
            c=reload(c);walk(c,0);
            check(c.routes.patrols()==(run<4?3:4),"fourth patrol after three deliveries");
            walk(c,2);
            check(c.stories.stage(12)==2&&!c.routes.active(WHEAT)&&c.routes.mill(c),"repeat changed chapter");
        }
        c=wheat(143748);
        int old=c.sites.get(2).prosperity;
        c.time+=5*PER_DAY;c.routes.tick(c);
        check(c.routes.active(WHEAT),"fifth day lost early");
        c.time++;c.routes.tick(c);c.routes.tick(c);
        check(!c.routes.active(WHEAT)&&!c.routes.opened()&&c.stories.failed(12,2)&&
            (c.compact.copies&4)==0&&c.sites.get(2).prosperity==old-3,"failure bypassed receipt");
        reload(c);
    }

    private static void hide(Campaign c){
        companion(c,2);at(c,18);
        choose(c,2,1);c.time+=3*PER_DAY;
        choose(c,2,1);c.time+=3*PER_DAY;
        at(c,9);choose(c,2,2);field(c,2,232);
        c.mission.chapter.extra=1;
        c.mission.settle(c,SUCCESS,3,false,new int[4],0);
        check(c.stories.hiddenPath(),"C2-3 concealment not retained");
    }
    private static Campaign trial(int seed,boolean hidden){
        Campaign c=fresh(seed,18);
        if(hidden){hide(c);at(c,18);}
        choose(c,13,1);field(c,13,1311);
        c.mission.chapter.flags=7;settle(c,SUCCESS,0);
        check(c.stories.tasks.forest()&&trust(c,5)==15,"full forest trial");
        c.time+=61;at(c,16);
        return c;
    }
    private static Campaign prisoner(int seed,boolean hidden,int response){
        Campaign c=trial(seed,hidden);long rng=c.random;
        choose(c,13,2);
        check(c.routes.active(SAIR)&&trust(c,5)==13&&rng==c.random,"prisoner signature");
        c=reload(c);walk(c,8);
        check(c.here<0&&c.routes.pauseQuestion()&&c.stories.page(c,13).speech().contains("鹿道")==hidden,
            "midpoint question or concealed road");
        c=reload(c);choose(c,13,ChapterDocket.FIRST+response-1);
        check(c.stories.tasks.statement==(response==3)&&trust(c,5)==(response==4?12:13),
            "question outcome "+response);
        c=reload(c);walk(c,8);
        return c;
    }
    private static void exchange(Campaign c,int custody,int outcome){
        check(c.stories.sairWhere()==custody,"custody before exchange "+custody);
        if(c.here==8)at(c,0); // no mediation in the capital
        if(!c.compact.free(c,2))c.time+=7*PER_DAY;
        c.war.nations[2].wear=70;
        c.compact.estates.week(c);
        check(c.compact.estates.outcome(2)==outcome&&c.compact.estates.sairDelivered()==(outcome==1),
              "wrong exchange for "+custody+" -> "+c.compact.estates.outcome(2));
    }
    private static void escorts(){
        Campaign c=prisoner(35,false,1);
        check(c.stories.heldSair()&&trust(c,4)==15&&c.here==8,"lower risk on an honest account");
        c=reload(c);exchange(c,0,1);
        int previous=trust(c,5);
        c=reload(c);c.time+=10*PER_DAY;c.routes.tick(c);
        check(trust(c,5)==previous&&c.compact.estates.sairDelivered(),"follow-up after transfer to the Ridge");
        c=prisoner(35,false,1);
        c.compact.absentUntil(c,5,Compact.EXILE,12);
        previous=trust(c,5);
        c=reload(c);c.time+=10*PER_DAY;c.routes.tick(c);
        check(trust(c,5)==previous,"exile teleported to ask");
        c=reload(c);c.time+=2*PER_DAY;c.routes.tick(c);c.routes.tick(c);
        check(trust(c,5)==previous+1,"postponed inquiry lost or repeated");
        c=trial(35,false);choose(c,13,1);walk(c,5);choose(c,13,10);at(c,0);exchange(c,2,6);
        c=prisoner(143749,false,1);
        exchange(c,1,5);
        check(c.routes.active(SAIR)&&c.stories.heldSair()&&c.stories.sairWhere()==1,"court took player prisoner");
        c=prisoner(35,true,3);
        check(c.routes.engagement(13)==SAIR&&c.stories.tasks.evidence(2)>=2,"70% draw or testimony");
        field(c,13,SAIR);c=reload(c);
        c.command("direct",c.mission.serial,c.mission.type);
        check(c.mission.active()&&c.parties.get(c.encounter).faction==-1,"prisoner bypass or wrong flag");
        settle(c,FAILURE,0);
        check(!c.stories.heldSair()&&c.stories.failed(13,2)&&trust(c,4)==12,"escaped prisoner still held");
        exchange(c,3,4);
        c.time+=10*PER_DAY;c.routes.tick(c);
        check(trust(c,5)==13,"no faithful delivery after escape");
        for(int reply:new int[]{2,3,4}){
            c=prisoner(143749,false,reply);field(c,13,SAIR);
            c=reload(c);settle(c,SUCCESS,0);
            check(c.routes.active(SAIR)&&c.stories.stage(13)==1&&trust(c,4)==13,"rescue alone completed custody");
            walk(c,8);
            check(c.stories.heldSair()&&trust(c,4)==15&&c.stories.choice(13,2)==2,"handover");
            int before=trust(c,5);c.time+=10*PER_DAY-1;c.routes.tick(c);
            check(trust(c,5)==before,"premature reply");
            c=reload(c);c.time++;c.routes.tick(c);c.routes.tick(c);
            check(trust(c,5)==before+(reply==4?0:1)&&c.chronicle.pages.get(0).detail.contains(reply==4?"你打他图什么":"你打了他没有")&&
                !c.chronicle.pages.get(0).detail.contains("我的地牢"),"ten-day inquiry or one-time recovery");
            reload(c);
        }
        c=trial(143748,false);
        int id=-1;
        for(int i=0;i<c.parties.size();i++)if(c.parties.get(i).kind==2&&c.parties.get(i).faction==2){id=i;break;}
        check(id>=0,"missing Silver patrol");
        var scout=c.parties.get(id);
        check(!c.domain.enemy(c,scout),"unarmed passage");
        c.career.realm=0;
        check(c.domain.enemy(c,scout),"war fixture");
        c.intercept(id);int immunity=c.safeUntil;
        c.command("ulf",id,c.time-1);
        check(c.routes.canPass(c),"stale pass consumed entitlement");
        c.command("ulf",id,c.time);
        check(!c.domain.enemy(c,scout)&&c.encounter<0&&c.safeUntil==immunity,"wrong patrol waiver");
        c=reload(c);scout=c.parties.get(id);
        var other=new Party("巡骑",2,2,6,16,c.sites.get(16));
        check(c.domain.enemy(c,other),"one waiver protected unrelated patrols");
        check(!c.domain.enemy(c,scout),"same patrol hostile after reload");
        c.command("chase",0,0);
        check(c.tracking==0&&!c.domain.enemy(c,scout),"pursuing another party voided waiver");
        c.command("chase",id,0);
        check(c.tracking==id&&c.domain.enemy(c,scout),"deliberate pursuit used waiver");
        c.command("stop",0,0);
        var ally=Dominion.lord(c,0);
        c.career.attached=c.parties.indexOf(ally);
        ally.x=scout.x=c.x;ally.y=scout.y=c.y;
        for(var candidate:c.parties)if(candidate!=scout&&candidate!=ally&&
            (candidate.kind==2||candidate.kind==Dominion.NOBLE))candidate.count=0;
        int escortSize=ally.count,patrolSize=scout.count;
        c.domain.clashes(c);
        check(c.encounter<0&&ally.count==escortSize&&scout.count==patrolSize,"attached army voided waiver");
        c.time+=4*PER_HOUR;
        check(c.domain.enemy(c,c.parties.get(id)),"waiver never expired");
        c.domain.clashes(c);c.command("ulf",id,c.time);
        check(c.encounter==id&&!c.routes.canPass(c),"second free pass");
    }
    private static void inheritedPass(){
        var c=trial(143748,false);
        c.career.rank=5;c.career.realm=c.gear.color=2;c.career.patron=Council.KING[2];
        c.renown=60;c.gold=6000;c.morale=70;c.compact.decrees.support=1<<2;
        at(c,WarRoutes.capital(c,2));
        ServiceSteps.pick(c,Decrees.FOUND,3);
        ServiceSteps.pick(c,Decrees.NAME,1);
        c=reload(c);
        check(c.compact.decrees.effective(2)==Dominion.CROWN,"not a Silver successor");
        int id=-1;
        for(int i=0;i<c.parties.size();i++){
            Party p=c.parties.get(i);
            if(p.kind==2&&p.count>0&&p.faction==Dominion.CROWN&&!c.compact.estates.deputy(c,p)){id=i;break;}
        }
        check(id>=0,"patrol lost in succession");
        var scout=c.parties.get(id);
        check(!c.stories.tasks.canPass(c)&&!c.domain.enemy(c,scout),"own flag needs a permit");
        // Observe the inherited patrol from the opposing army.
        c.career.rank=1;c.career.realm=c.gear.color=0;
        c.intercept(id);
        check(c.stories.tasks.canPass(c)&&c.routes.canPass(c),"permit selector still requires the former flag");
        c.command("ulf",id,c.time);
        c=reload(c);
        check(c.encounter<0&&!c.stories.tasks.canPass(c)&&!c.domain.enemy(c,c.parties.get(id)),
            "patrol waiver lost at change of flag");
        c.time+=4*PER_HOUR;
        check(c.domain.enemy(c,c.parties.get(id)),"successor immunity never expired");
    }
    private static void ferry(){
        Campaign c=fresh(143748,21);companion(c,1);
        check(c.routes.caravan(c,19)==1&&c.routes.caravan(c,21)==1,"unearned public ferry");
        for(int act=1;act<=4;act++){
            at(c,StoryWork.partnerSite(1,act));choose(c,1,1);
            if(c.stories.busy(1)){
                for(int i=0;i<24*PER_HOUR;i++){c.time++;c.stories.tick(c);}
                choose(c,1,10);
            }
            check(c.stories.stage(1)==act,"ferry chapter "+act);
            c.time+=3*PER_DAY;
        }
        c=reload(c);
        check(!c.tales.with(1)&&c.routes.caravan(c,19)==.8&&c.routes.caravan(c,21)==.8&&
             c.routes.caravan(c,23)==1,"public ferry coverage");
        var ship=c.parties.stream().filter(p->p.kind==0).findFirst().orElseThrow();
        var threat=c.parties.stream().filter(p->p.kind==1).findFirst().orElseThrow();
        ship.origin=19;ship.destination=21;
        long random=c.random;int safe=0;
        for(int date=0;date<1000;date++){
            ship.departedAt=date;
            if(c.routes.safeConvoy(c,ship,threat))safe++;
        }
        check(safe>150&&safe<250&&c.random==random,"both banks applied protection twice");
    }
    private static void councils(){
        Campaign c=fresh(143748,21);
        check(!c.routes.recent(c),"war declaration counted as actual fighting");
        c.war.crossing(c,3,1,8,false);
        c.time+=7*PER_DAY-1;check(c.routes.recent(c),"seven-day contact");
        c=reload(c);c.time++;check(!c.routes.recent(c),"contact never expired");
        c.routes.peace(c);c=reload(c);
        check(!c.domain.hostile(1,3)&&c.war.truce(1,3)==c.day()+30&&c.routes.breach(c)&&
            c.domain.hostile(1,3),"C5-4 breach");
        c.war.peace(c,1,3,112);c.routes.peace(c);
        check(!c.routes.breach(c)&&c.war.truce(1,3)==c.day()+112&&!c.domain.hostile(1,3),"long truce was erased");
        c=fresh(143748,30);companion(c,5);
        int before=c.compact.terms(c,3,1,12);
        choose(c,5,2);
        check(c.compact.terms(c,3,1,12)==before+10,"selective diplomacy not applied");
        c.tales.companion=-1;
        check(c.compact.terms(c,3,1,12)==before,"absent translator altered terms");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        try{
            var type=Class.forName("com.google.gson.Gson");
            gson=type.getConstructor().newInstance();
            writer=type.getMethod("toJson",Object.class);
            reader=type.getMethod("fromJson",String.class,Class.class);
        }catch(ClassNotFoundException ignored){System.out.println("TradeRouteChecks: Gson absent; in-memory checks only");}
        fleet();deliveries();escorts();inheritedPass();councils();ferry();
        System.out.println("TradeRouteChecks OK · "+assertions+" assertions, "+reloads+" save cycles");
    }
}
