package cn.blockcrown.sim;

import java.util.List;

import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FrontTreaties.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** The four opening fronts. A null slot has not happened. Open events, orders
 * and offers belong to the campaign, never to a particular map or screen. */
public final class FrontEvents {
    static final int BASE=100, COUNT=16;
    static final int A1=0,A2=1,A3=2,A4=3, B1=4,B2=5,B3=6,B4=7,
                     C1=8,C2=9,C3=10,C4=11, D1=12,D2=13,D3=14,D4=15;
    static final class Event {
        int day,until,site,side,edition,order,choice,result,closed,known;
        boolean called,withdrawn,chain;
        boolean open(){return closed==0;}
        boolean active(Campaign c){return open()&&c.day()<until;}
    }
    Event[] events=new Event[COUNT];
    FrontTreaties[] deals={new FrontTreaties(),new FrontTreaties(),new FrontTreaties(),new FrontTreaties()};
    final FrontReturn[] returns={new FrontReturn(),new FrontReturn(),new FrontReturn(),new FrontReturn()};
    int waterUntil;
    private boolean measured,forcedGate;
    private int lastWeek,latestWin,noResult,ropes=-1,bell=-1,hearings;
    private boolean fire;
    int bribe,blockade,batches,evacuees,gifts,contest,duel,mission=-1;
    boolean witness,ninth,publicStamp,priceTaken,civilians,grace;
    int partedFrom=-1,partedUntil;
    static int treaty(int f){return f*4+3;}
    static boolean treatyNode(int n){return n%4==3;}
    public int ropes(){return ropes;}
    public boolean signed(int f){return f>=0&&f<4&&deals[f].term>0;}
    public boolean ended(Campaign c,int f){
        if(f<0||f>=4)return false;
        int x=a(c,f),y=b(c,f);
        return !c.domain.hostile(x,y)&&!c.war.suspended(x,y)&&(signed(f)||c.war.truce(x,y)>c.day()+28);
    }
    /** The original index selects manuscript text. Actual military and
     * economic effects always follow the side holding the seat. */
    static int side(Campaign c,int original){return c.compact.decrees.effective(original);}
    static int origin(Campaign c,int faction){return c.compact.decrees.original(faction);}
    public boolean valid(Campaign c){
        if(events==null||events.length!=COUNT||deals==null||deals.length!=4||ropes< -1||ropes>8
                ||bell< -1||bell>=c.sites.size()||lastWeek<0||latestWin<0||noResult<0||bribe<0
                ||blockade<0||blockade>6||(hearings&~15)!=0||batches<0||batches>4||evacuees<0||evacuees>100
                ||contest< -1||contest>2||gifts< -2||gifts>2||duel< -1||duel>1||mission< -1||mission>=COUNT
                ||partedFrom< -1||partedFrom>=c.parties.size()||partedUntil<0)return false;
        if(returns==null||returns.length!=4||waterUntil< -1)return false;
        for(FrontReturn r:returns)if(r==null||!r.valid())return false;
        for(FrontTreaties t:deals)if(t==null||!t.valid())return false;
        for(int n=0;n<COUNT;n++){
            Event e=events[n];
            if(e==null)continue;
            if(e.site<0||e.site>=c.sites.size()||e.side<0||e.side>8||e.chain&&n!=B4||e.day<1||e.until<=e.day
                    ||e.closed<0||e.edition<1||e.order<0||e.order>31||e.choice<0||e.choice>31
                    ||e.result<0||e.result>31||treatyNode(n)&&e.result>3)return false;
            if(n==B3&&e.order!=0&&(e.order<1||e.order>4&&e.order<17||e.order>19))return false;
        }
        return mission<0||active(mission)&&FrontBattle.type(mission,events[mission].order)>0;
    }
    boolean active(int n){return events[n]!=null&&events[n].open();}
    public void list(Campaign c,List<Council.Entry> out){FrontReport.list(c,this,out);}
    public Council.Sheet page(Campaign c,int id){
        if(id>=FrontReturn.FIRST&&id<FrontReturn.FIRST+4)return returns[id-FrontReturn.FIRST].page(c,id-FrontReturn.FIRST);
        return id<BASE||id>=BASE+COUNT?null:FrontReport.page(c,this,id-BASE);
    }
    public boolean attention(Campaign c){
        for(int f=0;f<4;f++)if(returns[f].active(c,f))return true;
        for(Event e:events)if(e!=null&&e.active(c)&&e.until!=Integer.MAX_VALUE&&
            (c.day()>=e.known||c.career.realm==side(c,e.side)||here(c,e.site)))return true;
        return false;
    }
    public void choose(Campaign c,int id,int packet){
        if(id<BASE||packet<0||c.encounter>=0||c.domain.siege>=0||mission>=0)return;
        if(id>=FrontReturn.FIRST&&id<FrontReturn.FIRST+4){returns[id-FrontReturn.FIRST].choose(c,id-FrontReturn.FIRST,packet);return;}
        if(id>=BASE+COUNT)return;
        int n=id-BASE,action=packet&31;
        Event e=events[n];
        if(e==null||action==0||seal(id,e.edition,action)!=packet)return;
        // Rebuild the actual offer, including location, standing, rank and funds.
        for(Stories.Option option:FrontReport.options(c,this,n)){
            if(option.packet()!=packet)continue;
            if(!option.available()){c.message=option.blocked();return;}
            e.edition++;
            if(treatyNode(n))deals[n/4].choose(c,n/4,action);
            else FrontActions.respond(c,n,action);
            return;
        }
    }
    static void food(Campaign c,int side,int tenths){
        var country=c.war.nations[side(c,side)];
        country.food=Math.max(0,Math.min(520,country.food+tenths));
    }
    static boolean old(Campaign c,int id){return c.tales.links[id].outcome==Tales.PUBLIC;}
    static boolean together(Campaign c,int id){return c.tales.with(id);}
    static boolean inService(Campaign c,int hero){
        var actor=Dominion.lord(c,hero);
        return actor!=null&&actor.faction==side(c,hero/2)&&!c.compact.absent(c,hero);
    }
    static int season(Campaign c){return (WarCouncil.week(c)-1)/4%4;}
    static boolean alarm(Campaign c){
        Event site=c.fronts.events[B2];
        return site!=null&&site.site==15&&c.stories.choice(3,4)==1&&!c.stories.failed(3,4);
    }
    static boolean identified(Campaign c){return Stories.riderKnown(c);}
    static boolean returned(Campaign c){
        int result=c.stories.choice(7,4);
        return (result==1||result==2)&&!c.stories.failed(7,4);
    }
    static int water(Campaign c){
        if(c.stories.choice(6,4)==3&&!c.stories.failed(6,4))return 0;
        return old(c,6)||c.stories.stage(6)>=2?20:0;
    }
    private static int order(Campaign c,int person){
        return c.stories.failed(person,3)?0:c.stories.choice(person,3);
    }
    public boolean agreedWater(Campaign c){
        int crown=order(c,21);
        return crown==1||crown==2||deals[3].term==1||c.stories.sharedGate();
    }
    private boolean gateOpen(Campaign c){
        int canal=order(c,6);
        return agreedWater(c)||!forcedGate&&(canal==1||canal==3);
    }
    static boolean gauged(Campaign c){return c.stories.choice(6,4)==1&&!c.stories.failed(6,4);}
    void restrict(Campaign c){
        int duration=order(c,21)==3?42:28;
        waterUntil=c.day()+duration;measured=gauged(c);
        FrontActions.waterEffects(c,duration,measured);
    }
    public void gateChoice(Campaign c){
        if(mission==D2)return;
        if(!forcedGate&&c.stories.choice(6,4)==3&&!c.stories.failed(6,4)){
            forcedGate=true;
            int amber=a(c,3),plains=b(c,3);
            if(!agreedWater(c)&&c.domain.hostile(amber,plains)){
                if(events[D2]==null&&c.sites.get(40).faction==amber)start(c,D2,amber,40,true);
                else restrict(c);
            }
        }
        Event gate=events[D2];
        if(gate==null&&waterUntil<=0)return;
        // Older receipts did not record the remaining economic duration.
        if(waterUntil==0)waterUntil=gate.result==4||gate.result==6||gate.result==7?-1:gate.day+28;
        if(waterUntil<=c.day()&&!active(D2))return;
        if(!gateOpen(c)){
            if(!measured&&gauged(c)&&waterUntil>c.day()){
                measured=true;
                c.war.output(c,38,90,waterUntil-c.day());
            }
            return;
        }
        FrontActions.closeWater(c,false);
        if(active(D2))end(c,D2,4,order(c,21)==1&&!c.stories.sharedGate()?10:7);
    }
    static int votes(Campaign c){
        int tide=c.stories.choice(5,3);
        return 3-(c.war.nations[side(c,5)].discord>=50?1:0)-((tide==1||tide==2)&&!c.stories.failed(5,3)?1:0);
    }
    static int support(Campaign c){
        var clans=c.war.nations[side(c,7)];
        return 4+Math.max(-3,Math.min(3,c.war.score(b(c,3),a(c,3))/10))-(clans.food<40?1:0)-(clans.discord>=50?1:0);
    }
    public boolean ninth(Campaign c){
        return ninth(c,true);
    }
    /** A private seizure consumes the same stocks but pays no relief
     * premium. The companion's existing choice accounts for the stolen grain. */
    public boolean takeStore(Campaign c){
        if(ninth)return false;
        ninth=true;
        if(active(C2))end(c,C2,5,6);
        return true;
    }
    // A captured store is assigned to its new keeper first. Only the relief
    // choice subsequently transfers its three weeks of grain to the realm.
    boolean ninth(Campaign c,boolean relief){
        if(ninth)return false;
        ninth=witness=true;
        if(relief)food(c,4,30);
        c.war.allegiance(24,10);
        var realm=c.war.nations[side(c,4)];
        realm.authority=bound(realm.authority-15);
        if(active(C2))end(c,C2,5,6);
        return true;
    }
    private boolean start(Campaign c,int n,int side,int site){
        return start(c,n,side,site,false);
    }
    private boolean start(Campaign c,int n,int side,int site,boolean priority){
        boolean meeting=treatyNode(n);
        side=side(c,side);
        if(active(n)||events[n]!=null&&!meeting||!priority&&!c.compact.free(c,side))return false;
        int f=n/4,other=side==a(c,f)?b(c,f):a(c,f);
        if(meeting&&!priority&&!c.compact.free(c,other))return false;
        c.compact.reserve(c,side);
        if(meeting)c.compact.reserve(c,other);
        int edition=events[n]==null?1:events[n].edition+1;
        Event e=events[n]=new Event();
        e.day=c.day();e.until=e.day+7;e.site=site;e.side=side;e.edition=edition;
        int current=c.here<0?-1:c.sites.get(c.here).faction;
        boolean witnessed=here(c,site)||current==side||c.career.realm==side||meeting&&c.compact.publicCase(f);
        boolean neighbour=!witnessed&&(c.war.adjacent(c,current,side)||c.war.adjacent(c,c.career.realm,side));
        e.known=e.day+(witnessed?0:neighbour?2:5);
        if(meeting){
            FrontTreaties t=deals[f];t.reset();t.tried=0;
            if(t.reviewUntil>0)e.until=t.reviewUntil;
        }
        if(n==B2){
            if(alarm(c)){c.war.fortify(site,15);c.war.warn(c,site,7,true);}
            else if(site==15&&old(c,3))c.war.fortify(site,8);
        }
        if(n==D2)FrontActions.closeWater(c,true);
        if(n==A3&&FrontActions.reina(c))return true;
        updateVenue(c,n);
        if(e.open())c.compact.news(c,side,e.site,FrontReport.title(c,n),FrontLines.notice(c,n));
        return true;
    }
    void end(Campaign c,int n,int choice,int result){finish(c,n,choice,result,FrontLines.line(c,n,result));}
    void finish(Campaign c,int n,int choice,int result,String text){
        Event e=events[n];
        e.closed=c.day();e.choice=choice;e.result=result;e.order=0;e.edition++;
        c.compact.news(c,side(c,e.side),e.site,FrontReport.title(c,n),text);
        if(choice>0)c.note(RanksTalk.plus(FrontReport.title(c,n),text));
    }
    public void hearing(Campaign c,int f){
        if(f<0||f>3||!c.compact.publicCase(f)||c.compact.finalPeace())return;
        FrontTreaties t=deals[f];
        if(t.recorded)return;
        t.recorded=true;
        if(signed(f)){
            // A broken peace has its own reading. Showing the evidence
            // unlocks its third choice; publication alone cannot end a war.
            if(c.domain.hostile(a(c,f),b(c,f))||c.war.suspended(a(c,f),b(c,f)))return;
            t.reviewed=true;
            if(t.term==1){
                c.war.peace(c,a(c,f),b(c,f),Math.max(0,c.war.truce(a(c,f),b(c,f))-c.day())+112);
                c.war.relate(a(c,f),b(c,f),10);
                return;
            }
            t.reviewUntil=c.day()+28;
            c.war.peace(c,a(c,f),b(c,f),28);
        }
        t.next=0;
        if(active(treaty(f))){
            Event e=events[treaty(f)];
            if(!e.chain)e.until=Math.max(e.until,c.day()+7);
            e.edition++;t.reset();
            return;
        }
        hearings|=1<<f;
        convene(c,f);
    }
    /** A government's decision to sue for peace survives a week already
     * taken by a succession. It does not reuse an expired offer. */
    boolean requested(int f){return f>=0&&f<4&&(hearings&(1<<f))!=0;}
    int venue(int f){return f>=0&&f<4&&active(treaty(f))?events[treaty(f)].site:-1;}
    public void petition(Campaign c,int side){
        int f=front(origin(c,side));
        if(f<0||c.compact.finalPeace())return;
        if(signed(f)){returns[f].tick(c,f,true);return;}
        deals[f].asked|=side(c,side)==a(c,f)?1:2;
        hearings|=1<<f;
        convene(c,f);
    }
    public boolean negotiate(Campaign c,int first,int second){
        int f=pair(c,first,second);
        if(f<0)return false;
        if(signed(f)){
            if(!c.domain.hostile(first,second))return active(treaty(f));
            returns[f].tick(c,f,true);return true;
        }
        if(!c.domain.hostile(first,second))return active(treaty(f));
        if(c.war.nations[first].policy==WarCouncil.PEACE)deals[f].asked|=first==a(c,f)?1:2;
        if(c.war.nations[second].policy==WarCouncil.PEACE)deals[f].asked|=second==a(c,f)?1:2;
        convene(c,f);
        return true;
    }
    private void convene(Campaign c,int f){
        FrontTreaties t=deals[f];
        if(active(treaty(f))){hearings&=~(1<<f);return;}
        if(c.day()<t.next||c.compact.finalPeace())return;
        if(start(c,treaty(f),a(c,f),t.meeting(c,f)))hearings&=~(1<<f);
    }
    /** An actual truce requested by the interpreter takes precedence over
     * a busy council. It may expire without ratifying a draft. */
    public void openChain(Campaign c,int days){
        if(days<=0||c.compact.finalPeace()||!c.war.suspended(a(c,1),b(c,1)))return;
        FrontTreaties terms=deals[1];
        if(!active(B4)&&!start(c,B4,a(c,1),terms.meeting(c,1),true))return;
        Event e=events[B4];if(e.chain)return;
        e.chain=true;e.edition++;e.known=c.day();e.until=c.day()+days;
        // This is a new sitting even if a normal council was still in
        // session. Neither pending subsidies nor failed votes carry over.
        terms.reset();terms.reviewUntil=terms.next=terms.tried=terms.asked=0;
        e.site=terms.meeting(c,1);
        hearings&=~2;
    }
    // The general accord closes the negotiating tables. A lodged draft
    // has no charge or land transfer and cannot be submitted after the vote.
    void dismissTalks(Campaign c){
        hearings=0;
        for(int f=0;f<4;f++){
            int n=treaty(f);
            if(!active(n))continue;
            FrontTreaties terms=deals[f];
            terms.reset();terms.reviewUntil=terms.asked=0;
            events[n].chain=false;
            finish(c,n,0,0,"白石渡那边已经签了约，这边的会也就散了。");
        }
    }
    public void cancelChain(Campaign c){
        if(!active(B4)||!events[B4].chain)return;
        var terms=deals[1];
        terms.reset();terms.reviewUntil=terms.asked=0;
        events[B4].chain=false;
        finish(c,B4,0,0,FrontLines.line(B4,4));
    }
    private void updateVenue(Campaign c,int n){
        Event e=events[n];
        int site=FrontReport.venue(c,n,e);
        if(site<0){FrontActions.automatic(c,n);return;}
        if(e.site!=site){e.site=site;e.edition++;}
    }
    public void expire(Campaign c){
        if(c.compact.finalPeace())dismissTalks(c);
        gateChoice(c);
        if(active(A2)&&!c.domain.hostile(side(c,0),side(c,2)))FrontActions.automatic(c,A2);
        if(active(A3))FrontActions.reina(c);
        if(bribe!=0&&c.day()>=bribe){
            bribe=0;
            boolean exposed=c.renown<40;
            if(exposed)c.renown=Math.max(0,c.renown-8);
            c.compact.news(c,side(c,1),23,FrontReport.TITLE[B1],exposed?FrontLines.line(B1,4):"账房被抓了，供出一长串名字。念到你时，审问的人摇了摇头，没往下写。");
        }
        for(int n=0;n<COUNT;n++){
            Event e=events[n];
            if(e==null||!e.open()||mission==n)continue;
            if(e.chain&&(c.day()>=e.until||!c.war.suspended(a(c,1),b(c,1))))cancelChain(c);
            else if(c.day()>=e.until)FrontActions.automatic(c,n);
            else updateVenue(c,n);
        }
        for(int f=0;f<4;f++){
            if((hearings&1<<f)!=0)convene(c,f);
            returns[f].tick(c,f,false);
        }
    }
    public void week(Campaign c){
        int w=WarCouncil.week(c);
        if(w<=lastWeek)return;
        lastWeek=w;
        WarCouncil war=c.war;
        var nations=war.nations;
        gateChoice(c);
        if(c.domain.hostile(a(c,3),b(c,3))&&latestWin!=w)noResult=Math.min(6,noResult+1);
        if(blockade>0){
            food(c,4,-5);
            var snow=nations[a(c,2)];var coast=nations[b(c,2)];
            snow.wear=bound(snow.wear+2);
            coast.treasury=Math.max(0,coast.treasury-3*S/10);
            blockade--;
        }
        for(int f=0;f<4;f++){
            FrontTreaties t=deals[f];
            if((hearings&1<<f)!=0)convene(c,f);
            int a=a(c,f),b=b(c,f);
            if(signed(f)){
                if(ended(c,f))t.income(c,f);
                else returns[f].tick(c,f,false);
                continue;
            }
            if(!c.domain.hostile(a,b))continue;
            if(nations[a].policy==WarCouncil.PEACE||nations[b].policy==WarCouncil.PEACE
                    ||nations[a].wear>=60&&nations[b].wear>=60)negotiate(c,a,b);
            else if(c.compact.publicCase(f)&&c.day()>=t.next)convene(c,f);
            if(active(treaty(f)))continue;
            switch(f){
                case 0->{
                    // Six is the target standing watch. Eighteen is the
                    // maximum capacity of a village's player billets.
                    var station=c.sites.get(9);
                    if((fire||station.guards()*5<6*2)&&(station.faction==a||station.faction==b))start(c,A2,station.faction,9);
                    if(w>=2)start(c,A1,0,9);
                    if(season(c)==2&&nations[a].wear>=40)start(c,A3,0,12);
                }
                case 1->{
                    if(bell>=0&&c.sites.get(bell).faction==b)start(c,B2,3,bell);
                    if(w>=3)start(c,B1,1,23);
                    if((nations[b].discord>=40||war.score(b,a)<=-15)&&FrontCrossing.ready(c))start(c,B3,3,23);
                }
                case 2->{
                    if(w>=3)start(c,C1,5,25);
                    if(!ninth&&(season(c)==3||nations[a].food<30))start(c,C2,4,28);
                    if(war.score(b,a)<10&&nations[b].wear>=30)start(c,C3,5,30);
                }
                case 3->{
                    if(w>=2)start(c,D1,7,44);
                    if(!gateOpen(c)&&c.sites.get(40).faction==a&&(war.raidCount(40)>=2||war.score(a,b)<0))start(c,D2,6,40);
                    if(nations[b].wear>=40||noResult>=6)start(c,D3,7,42);
                }
            }
        }
    }
    public void approach(Campaign c,int site,int attacker,boolean raid){
        if(site<0||site>=c.sites.size()||!c.domain.hostile(c.sites.get(site).faction,attacker))return;
        if(site==9&&raid)return;
        besieged(c,site,attacker);
    }
    public void besieged(Campaign c,int site,int attacker){
        if(site<0||site>=c.sites.size())return;
        int side=c.sites.get(site).faction;
        if(site==9&&(side==a(c,0)||side==b(c,0))&&c.domain.hostile(a(c,0),b(c,0))&&!active(A4)&&!signed(0)){
            fire=true;
            start(c,A2,side,site);
        }
        if(side==b(c,1)&&c.domain.hostile(a(c,1),b(c,1))&&!active(B4)&&!signed(1)&&events[B2]==null){
            bell=site;
            start(c,B2,3,site);
        }
    }
    public void contact(Campaign c,int site){
        if(site==9&&active(A2)&&mission!=A2)FrontActions.automatic(c,A2);
        if(active(B2)&&events[B2].site==site&&mission!=B2)FrontActions.automatic(c,B2);
    }
    public void victory(Campaign c,int winner){
        if(origin(c,winner)==7&&c.domain.hostile(a(c,3),b(c,3))){latestWin=WarCouncil.week(c);noResult=0;}
    }
    public boolean march(Campaign c,Campaign.Party p){
        return active(B3)&&FrontCrossing.march(c,events[B3],p);
    }
    public boolean crossing(Campaign c){
        if(partedFrom>=0){
            var captain=lord(c,7);
            if(partedUntil<=c.time||captain==null||captain.count<=0||partedFrom>=c.parties.size()
                    ||!WorldAI.meets(captain,c.parties.get(partedFrom),1.41)){
                partedFrom=-1;partedUntil=0;
            }
        }
        return active(B3)&&mission<0&&c.encounter<0&&FrontCrossing.meet(c,events[B3],true);
    }
    /** The rescued column has to get out of the contact radius before
     * ordinary encounters resume. This never protects it from a third army. */
    public boolean parted(Campaign c,Campaign.Party p,Campaign.Party other){
        if(partedUntil<=c.time||partedFrom<0||partedFrom>=c.parties.size())return false;
        Campaign.Party opponent=c.parties.get(partedFrom);
        return p.hero==7&&other==opponent||other.hero==7&&p==opponent;
    }
    public void clash(Campaign c,int winner,int loser,int winnerHero,int loserHero){
        if(active(B3)&&mission!=B3&&pair(c,winner,loser)==1&&(winnerHero==7||loserHero==7))
            FrontBattle.lion(c,0,winner==b(c,1),0);
    }
    public void playerBattle(Campaign c,Campaign.Party foe,boolean won,int defended,int lost,int chief){
        int side=c.compact.congress.blocs.fieldSide(c);
        if(side>=0&&foe.faction>=0&&side!=foe.faction&&defended<0&&foe.kind!=GATE)victory(c,won?side:foe.faction);
        if(mission>=0)return;
        if(active(C2)&&events[C2].order==3){
            evacuees=won?Math.max(0,evacuees-100*lost/Math.max(1,c.count()+lost)):0;
            if(evacuees<=50)FrontActions.automatic(c,C2);
        }
        if(active(B3)&&pair(c,side,foe.faction)==1&&(foe.hero==7||chief==7))
            FrontBattle.lion(c,0,won==(side==b(c,1)),0);
    }
    public void result(Campaign c,FieldMission m,int outcome,int progress,boolean exposed){
        result(c,m,outcome,progress,exposed,0,-1,null);
    }
    void result(Campaign c,FieldMission m,int outcome,int progress,boolean exposed,int own,int support,int[] enemies){
        if(mission<0||m==null||outcome< -2||outcome>2)return;
        int n=mission;
        Event e=events[n];
        if(e==null||!e.open()||e.site!=m.site||m.action!=n*32+e.order||m.type!=FrontBattle.type(n,e.order))return;
        mission=-1;
        int action=e.order;e.order=0;e.edition++;
        if(n==B3&&m.contact!=null)FrontCrossing.settle(c,m.contact,action,outcome,own,support,enemies);
        else FrontBattle.resolve(c,n,action,outcome,progress,exposed);
    }
    void council(Campaign c,int choice){
        ropes=Math.max(0,Math.min(8,support(c)+gifts+duel));
        int plains=side(c,7);
        var clans=c.war.nations[plains];
        if(ropes>=5){
            clans.morale=bound(clans.morale+15);
            c.war.proposal(c,plains,WarCouncil.TAKE,40,28);
        }else if(ropes>=3)c.war.proposal(c,plains,WarCouncil.HOLD,-1,7);
        else FrontActions.release(c,7,35);
        end(c,D3,choice,ropes>=5?5:ropes>=3?6:7);
        if(ropes<=2)petition(c,7);
    }
}
