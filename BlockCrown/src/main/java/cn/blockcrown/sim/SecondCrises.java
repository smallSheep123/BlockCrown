package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FrontEvents.origin;
import static cn.blockcrown.sim.FrontEvents.side;

/** Second-round disputes. A council entry, journey, field ticket and limited
 * war are successive states of one record. The moving armies, borders, scores
 * and truces themselves belong to the normal world simulation. */
public final class SecondCrises {
    private static final int BASE=640, FIELD_ID=1000, PASS=0,SALT=1,WHEAT=2,MILL=3;
    private static final int[] A={4,3,5,3},B={1,7,6,0},SITE={24,14,39,11};
    private static final String[] TITLE={"两关之间","盐路","椰影粮约","磨坊债"};
    private static final String TRUTH="闹饥荒那年，暮砧借出一根铁轴，说好用面粉还。赤岭拿“余粮之年”当借口，一直拖着。暮砧又改了账，把四十袋面粉写成了整座磨坊。";
    private static String deal(Campaign c,int i){
        return switch(i){
            case PASS->"均税后，两国国库每周各增加 12 银。";
            case SALT->"共市后，"+name(c,a(c,i))+"每周增加 0.2 周粮储，"+name(c,b(c,i))+"国库每周增加 12 银。";
            case WHEAT->"分麦后，两国粮储每两周各增加 0.3 周。";
            default->"清债后，磨坊湾归属不变，债务消失。";
        };
    }
    // Authored outcomes, indexed separately from the live action / ticket.
    private static final int OPENING=0,DECLARED=9,WIN_A=10,WIN_B=11,TIE=12;
    private static final String[][] WORDS={
        {"一车盐过两座关，倒交了三次税。车夫堵着关门问，第三次到底是谁收的。",
         "盐车到了。两边关吏都没收钱，说这回先记账。","盐车翻在半路，盐撒了一地。两座关都说是对方动的手。",
         "两座关只认一块税牌了。商人把牌子翻来覆去看了两遍，还怕弄错。","两边都夸你公道，回头谁也不肯照办。",
         "霜隘攻下了鸦岭关，当天就换上了自己的旗。","鸦岭关没打下来。霜隘的兵抬着伤员，踩着雪往回走。",
         "白炬关的火灭了一阵，又点了起来。守夜的已经是河誓的人。","河誓军没攻下白炬关，退下了雪坡。关上的火还亮着。",
         "为了一车盐的税，霜隘和河誓打了起来。两座关都上了锁。","鸦岭关归了霜隘。收税的换了人，盐税一文没少。",
         "白炬关归了河誓。如今进出关门，都得在雪地里排队交税。","两边说定，一车货只收一次税。车夫不等他们说完，就赶着骡子走了。"},
        {"暮砧要拿盐换粮，枫原要拿盐喂马，两边都来盐沼村催货。村里人从早忙到日头偏西，连盐池都没歇过。",
         "两车盐分别送到了暮砧和枫原。第三车没人来拉，村里总算能自己留下。","盐车没回来。两国都派人来慰问，后头还跟着兵。",
         "秤就摆在路中间，谁来买盐都照这杆秤称。","市集只开了一个早上。中午就打了起来，有人抄起秤砣去砸门。",
         "你的兵在盐堆边守了七天，两国的人来看过几回，谁也没敢动手。","你的营地被冲散了。盐沼村换了一批兵，说话又是另一种口音。",
         "村民把新旗挂了上去，转头就问：“盐税收多少？”","村民听你说完，互相看了看，没人答应。",
         "暮砧和枫原为盐沼村开了战，两边的兵都往盐田里去了。","暮砧守住了盐路。拿盐换来的粮，差不多都喂了守路的兵。",
         "枫原占了盐沼村，马有盐吃了。村里人还在收拾打坏的盐棚。","盐沼村开了共市。两边的兵排在一条队里，一路都在拌嘴。"},
        {"碧湾说麦钱早就付了，琥砂说麦子等到现在还没来。椰影村只剩这一季收成，不够两家分。",
         "你补上了缺的麦钱。两边把契约对了一遍，这回总算对得上了。","",
         "麦车进了城，封条一条没破。赶车人一路风餐露宿，整个人瘦了一圈。","麦车在路上烧了。烟里一股烤面包的味道，押车的人坐在路边，谁也不说话。",
         "粮车让你扣下了。两国都在骂你，也都怪对方没看好车。","粮车没扣住，事情倒传开了。如今谁都知道你想劫粮。","","",
         "碧湾和琥砂都拿着收据，都说这片麦田归自己。谈不拢，就动了兵。","椰影村归了碧湾。碧湾还补来一张收据，字写得很漂亮。",
         "琥砂守住了椰影村的麦田，地里的麦子一垄也没糟蹋。","椰影村的麦子两国各分一堆，村民又给自己留了一堆，没人拦。"},
        {"暮砧派人来讨旧债。账上写的是四十袋面粉，来人却拿着绳子量起了磨坊。",
         "铁轴上刻得清楚，欠的是四十袋面粉。二十年的利息，一个字也没提。","账还没查完，搬磨盘的人已经到了门口。",
         "四十袋面粉当面过了秤，债算还清了。磨坊没停工，接着磨面。","",
         "暮砧的人退了，债据掉在泥里。有人捡起来擦了擦，字还看得清。","磨坊湾的大门被撞开了。面粉袋破了一地，屋里屋外都是白的。","","",
         "为了四十袋面粉的旧账，暮砧和赤岭都派了兵。","暮砧拿走了磨坊抵债。磨坊湾的人没了活干，一家家搬走了。",
         "赤岭撕了债据，说这笔账不认了。铁轴还在磨坊里转，上头刻的字也没磨掉。","磨坊债按四十袋面粉结清。问起是谁写成整座磨坊的，没人承认。"}
    };
    private static final int OPEN=1,ESCORT=2,MARKET=3,GUARD=4,INQUIRY=5,FIELD=6,
        DELAY=7,QUEUED=8,WAR=9,DONE=10;
    private static final class Incident {
        int phase,day,until,revision,choice,result,dispatch,heard,owner,parts,side=-1;
        int retry,beforeA=-1,beforeB=-1,income,bonus;
        boolean delayed,merged,deal,withdrew;
        void enter(int next,int expiry){phase=next;until=expiry;revision++;}
    }
    private Incident[] events=new Incident[4];
    private int firstPeace,lastResolved,checked;
    private boolean millReady;
    private int millAttacker=-1;

    // Keep authored and saved seat numbers stable. Resolve both participants
    // at the point of use: an inheritance may occur in the middle of a war,
    // while guarding the salt village, or with a grain shipment in transit.
    private static int a(Campaign c,int i){return side(c,A[i]);}
    private static int b(Campaign c,int i){return side(c,B[i]);}
    private static String name(Campaign c,int n){return c.country(n);}
    private static int pair(int a,int b){
        for(int i=0;i<4;i++)if(A[i]==a&&B[i]==b||A[i]==b&&B[i]==a)return i;
        return -1;
    }
    private static int pair(Campaign c,int x,int y){
        if(x!=side(c,x)||y!=side(c,y))return -1;
        return pair(origin(c,x),origin(c,y));
    }
    private static boolean belongs(Campaign c,int i,int n){return n==a(c,i)||n==b(c,i);}
    private static boolean witness(Campaign c,int i){
        return Folio.witness(c,SITE[i],a(c,i),b(c,i))||i==PASS&&here(c,17);
    }
    private static boolean alive(Campaign c,int i){
        return c.domain.lands(c,a(c,i))>0&&c.domain.lands(c,b(c,i))>0;
    }
    private static boolean ownership(Campaign c,int i){
        int owner=c.sites.get(SITE[i]).faction;
        return switch(i){
            case PASS->owner==a(c,i)&&c.sites.get(17).faction==b(c,i);
            case MILL->owner==b(c,i);
            default->belongs(c,i,owner);
        };
    }
    private boolean eligible(Campaign c,int i){
        int a=a(c,i),b=b(c,i);
        var w=c.war;
        if(!ownership(c,i)||!alive(c,i)||c.domain.hostile(a,b)||w.fighting(c,a)>=2||w.fighting(c,b)>=2||
            w.truce(a,b)>c.day()||c.compact.allied(a,b)||!c.compact.congress.warAllowed(c,a,b))return false;
        return switch(i){
            case PASS->w.nations[a].policy!=WarCouncil.PEACE&&w.nations[b].policy!=WarCouncil.PEACE;
            case SALT->w.nations[a].food<30||c.domain.lands(c,b)>=8;
            case WHEAT->w.nations[a].food<30||w.nations[b].food<30;
            default->timberEnded(c);
        };
    }
    private boolean timberEnded(Campaign c){
        return millReady||c.fronts.ended(c,0);
    }
    private Incident create(Campaign c,int i){
        var e=events[i]=new Incident();
        e.owner=origin(c,c.sites.get(SITE[i]).faction);e.day=c.day();
        int home=c.career.realm,visiting=c.here<0?-1:c.sites.get(c.here).faction;
        boolean immediate=witness(c,i)||belongs(c,i,home)||belongs(c,i,visiting);
        boolean near=!immediate&&(c.war.adjacent(c,home,a(c,i))||c.war.adjacent(c,visiting,a(c,i)));
        e.heard=c.day()+(immediate?0:near?2:5);
        if(i==WHEAT)c.war.palms(true);
        return e;
    }
    private void open(Campaign c,int i){
        var e=events[i];
        e.enter(OPEN,c.day()+7);
        if(witness(c,i)){
            e.heard=c.day();
            c.compact.news(c,a(c,i),SITE[i],TITLE[i],WORDS[i][OPENING]);
        }else absent(c,i);
    }
    private void absent(Campaign c,int i){
        if(i==PASS)c.war.relate(a(c,i),b(c,i),-20);
        war(c,i,false);
    }
    private static String report(int i,Incident e){
        String line=WORDS[i][e.result];
        if(i==PASS&&e.deal&&(e.result==6||e.result==8))return line+"两边都没力气再争，说定一车货只收一次税。";
        if(i==SALT&&e.withdrew)return "你的兵一走，对面的人天黑前就进了盐沼村，说话又是另一种口音。";
        return line;
    }
    private void say(Campaign c,int i,int result){
        var e=events[i];
        e.result=result;
        String line=report(i,e);
        if(e.heard<=c.day()&&(e.choice!=0||witness(c,i)))Folio.reply(c,a(c,i),SITE[i],TITLE[i],line);
        else c.compact.news(c,a(c,i),SITE[i],TITLE[i],line);
    }
    private void war(Campaign c,int i,boolean merged){
        var e=events[i];int a=a(c,i),b=b(c,i);
        if(e.phase==WAR||e.phase==DONE)return;
        if(!c.domain.hostile(a,b)&&!c.war.declare(c,a,b)){
            // A new truce, coalition or a third front took precedence.
            // Never bypass the ordinary declaration rules to satisfy a plot.
            e.enter(QUEUED,0);return;
        }
        e.merged=merged;
        e.beforeA=c.war.goal(a,b);e.beforeB=c.war.goal(b,a);
        e.enter(WAR,c.day()+56);
        // X2 already assigned an offensive destination (13 or 15 for this
        // pair). Holding one's own mill must not award occupation points.
        if(!merged||e.beforeA<0)c.war.claim(a,b,i==PASS?17:SITE[i]);
        if(i!=MILL&&(!merged||e.beforeB<0))c.war.claim(b,a,SITE[i]);
        if(!merged){
            c.compact.news(c,a,SITE[i],TITLE[i],WORDS[i][DECLARED]);
            if(e.result==0)e.result=DECLARED;
        }
    }
    public boolean limited(int a,int b){
        int i=pair(a,b);
        return i>=0&&events[i]!=null&&events[i].phase==WAR;
    }
    public boolean limited(Campaign c,int x,int y){
        int i=pair(c,x,y);
        return i>=0&&events[i]!=null&&events[i].phase==WAR;
    }
    /** X2 calls this after the normal declaration. Preserve the war's score,
     * skip the competing opening, and never declare again for this pair. */
    public void secondFront(Campaign c,int a,int b){
        int i=pair(c,a,b);
        if((i!=PASS&&i!=MILL)||!c.domain.hostile(a,b)||c.compact.finalPeace())return;
        if(i==MILL){
            if(events[i]!=null&&events[i].phase>=WAR)return;
            if(millAttacker<0)millAttacker=origin(c,a);
            mergeMill(c);return;
        }
        if(events[i]==null)create(c,i);
        war(c,i,true);
    }
    private void mergeMill(Campaign c){
        // Only an attack by 暮砧 uses the debt as its immediate casus belli.
        // The reverse campaign remains X2 until the W1 and ownership gates open.
        if(millAttacker<0||c.compact.finalPeace()||!c.domain.hostile(b(c,MILL),a(c,MILL))||
            !ownership(c,MILL)||!alive(c,MILL)||millAttacker==0&&!timberEnded(c))return;
        if(events[MILL]==null)create(c,MILL);
        war(c,MILL,true);millAttacker=-1;
    }
    public void peace(Campaign c,int a,int b){
        if(firstPeace==0)firstPeace=c.day();
        if(FrontTreaties.pair(c,a,b)==0){millReady=true;mergeMill(c);}
        int i=pair(c,a,b);
        if(i==MILL)millAttacker=-1;
        if(i>=0&&events[i]!=null&&events[i].phase==WAR)close(c,i,false);
    }
    private void close(Campaign c,int i,boolean deal){
        var e=events[i];
        if(e.phase==WAR){
            c.war.claim(a(c,i),b(c,i),e.beforeA);c.war.claim(b(c,i),a(c,i),e.beforeB);
        }
        if(i==WHEAT)c.war.palms(false);
        e.deal=deal;e.income=WarCouncil.week(c);e.enter(DONE,0);
        lastResolved=c.day();
    }
    private void finish(Campaign c,int i,int result,boolean deal){
        close(c,i,deal);
        if(deal)c.war.relate(a(c,i),b(c,i),15);
        // Close first. WarCouncil's peace callback sees an already closed
        // record and cannot run a second award or reset a pending payment.
        c.war.peace(c,a(c,i),b(c,i),112);
        say(c,i,result);
    }
    private static void transfer(Campaign c,int i,int site,int side){
        int current=c.sites.get(site).faction;
        if(current!=side&&belongs(c,i,current)&&c.domain.lands(c,side)>0)c.war.cede(c,site,side);
    }
    private void limits(Campaign c,int i){
        int a=a(c,i),b=b(c,i),score=c.war.score(a,b);
        int victor=score>=20?a:score<=-20?b:-1;
        if(i==PASS){
            transfer(c,i,17,victor==a?a:b);
            transfer(c,i,24,victor==b?b:a);
        }else transfer(c,i,SITE[i],victor>=0?victor:side(c,events[i].owner));
        if(i==WHEAT&&victor>=0)food(c,victor,10);
        finish(c,i,victor==a?WIN_A:victor==b?WIN_B:TIE,victor<0);
    }
    private static void food(Campaign c,int side,int amount){
        var n=c.war.nations[side];
        n.food=Math.min(520,Math.max(0,n.food+amount));
    }
    private void income(Campaign c,int i){
        var e=events[i];
        int week=WarCouncil.week(c);
        if(!e.deal||e.income>=week)return;
        e.income=week;
        int a=a(c,i),b=b(c,i);
        if(!alive(c,i)||c.domain.hostile(a,b)){e.deal=false;return;}
        switch(i){
            case PASS->{c.war.nations[a].treasury+=12;c.war.nations[b].treasury+=12;}
            case SALT->{food(c,a,2);c.war.nations[b].treasury+=12;}
            case WHEAT->{
                // Grain is stored in tenths. Alternate +1 and +2; never
                // round +0.15 to +0.2 every week, including across saves.
                food(c,a,1+e.bonus);food(c,b,1+e.bonus);e.bonus^=1;
            }
        }
    }
    public void pact(Campaign c){
        millAttacker=-1;
        for(int i=0;i<4;i++)if(events[i]!=null&&events[i].phase!=DONE){
            boolean war=events[i].phase==WAR;
            close(c,i,false);
            if(war)c.war.peace(c,a(c,i),b(c,i),112);
        }
        c.war.palms(false);
    }
    public void week(Campaign c,boolean mayStart){
        int week=WarCouncil.week(c);
        if(checked>=week)return;
        checked=week;
        boolean busy=false;
        for(int i=0;i<4;i++){
            var e=events[i];
            if(e==null)continue;
            if(e.phase==DONE){income(c,i);continue;}
            busy=true;
            if(!mayStart)continue;
            if(e.phase==DELAY&&c.day()>=e.until&&eligible(c,i))open(c,i);
            if(e.phase==QUEUED&&ownership(c,i))war(c,i,false);
        }
        if(!mayStart||busy||c.compact.finalPeace()||firstPeace==0||c.day()<firstPeace+21||
            lastResolved>0&&c.day()<lastResolved+21)return;
        int best=-1,lowest=Integer.MAX_VALUE;
        for(int i=0;i<4;i++){
            if(events[i]!=null||!eligible(c,i)||!c.compact.free(c,a(c,i))||!c.compact.free(c,b(c,i)))continue;
            int relation=c.war.relation(a(c,i),b(c,i));
            if(relation<lowest){lowest=relation;best=i;}
        }
        if(best<0)return;
        c.compact.reserve(c,a(c,best));c.compact.reserve(c,b(c,best));
        create(c,best);open(c,best);
    }
    private static boolean army(Campaign c,int side){
        if(side<0)return false;
        if(here(c,14)&&c.career.realm==side&&c.count()>0)return true;
        Site salt=c.sites.get(14);
        for(Party p:c.parties)if(p.faction==side&&p.kind==NOBLE&&p.count>0&&
                !c.compact.absent(c,p.hero)&&Math.hypot(p.x-salt.x,p.y-salt.y)<=1.65)return true;
        return false;
    }
    private void routed(Campaign c){
        int guard=side(c,events[SALT].side);
        transfer(c,SALT,14,guard==a(c,SALT)?b(c,SALT):a(c,SALT));
        finish(c,SALT,6,false);
    }
    public void day(Campaign c){
        if(millAttacker>=0)mergeMill(c);
        for(int i=0;i<4;i++){
            var e=events[i];
            if(e==null||e.phase==DONE||e.phase==FIELD)continue;
            if(!alive(c,i)){close(c,i,false);continue;}
            if(e.phase==WAR){
                if(c.day()>=e.until)limits(c,i);
                continue;
            }
            if(e.phase==GUARD&&(!army(c,side(c,e.side))||c.sites.get(14).faction!=side(c,e.owner))){
                e.withdrew=c.sites.get(14).faction==side(c,e.owner);
                routed(c);continue;
            }
            if(e.until<=0||c.day()<e.until)continue;
            switch(e.phase){
                case OPEN,MARKET->absent(c,i);
                case INQUIRY->{say(c,MILL,2);war(c,MILL,false);}
                case GUARD->{c.career.merit+=8;finish(c,SALT,5,true);}
            }
        }
    }
    public void arrived(Campaign c){
        if(c.here<0||c.here>=c.sites.size())return;
        for(int i=0;i<=WHEAT;i++){
            var e=events[i];
            if(e==null||e.phase!=ESCORT)continue;
            if(i==PASS&&here(c,17)){
                c.gainRenown(4);c.gold+=60;e.delayed=true;
                e.enter(DELAY,c.day()+56);say(c,PASS,1);
            }else if(i==SALT&&(c.here!=14||e.parts!=0)){
                int side=c.sites.get(c.here).faction;
                if(!belongs(c,i,side))continue;
                int mask=side==a(c,i)?1:2;
                if((e.parts&mask)!=0)continue;
                e.parts|=mask;e.revision++;
                if(e.parts==3){
                    c.gainRenown(4);c.compact.localAid(c,14,10);
                    e.enter(MARKET,c.day()+7);say(c,SALT,1);
                }
            }else if(i==WHEAT&&here(c,WarRoutes.capital(c,side(c,e.side)))){
                c.gainRenown(5);food(c,side(c,e.side),20);finish(c,WHEAT,3,true);
            }
        }
    }
    public void battle(Campaign c,Party foe,boolean won){
        if(won)return;
        for(int i=0;i<4;i++){
            var e=events[i];
            if(e==null)continue;
            if(e.phase==GUARD&&here(c,14))routed(c);
            else if(e.phase==ESCORT){say(c,i,i==WHEAT?4:2);war(c,i,false);}
        }
    }
    private static int proposal(Campaign c,int i){
        int a=a(c,i),b=b(c,i),x=c.war.nations[a].ruler,y=c.war.nations[b].ruler;
        int left=x<0?c.compact.standing[a]:c.audience.bonds[x].trust*5;
        int right=y<0?c.compact.standing[b]:c.audience.bonds[y].trust*5;
        return c.compact.proposal(c,left<=right?a:b,false);
    }
    private void propose(Campaign c,int i){
        var e=events[i];int score=proposal(c,i);
        if(score>=35){
            if(score<50)c.gold-=120;
            if(i==PASS)c.compact.kept++;
            finish(c,i,3,true);
        }else{
            e.retry=c.day()+28;e.revision++;say(c,i,4);
            war(c,i,false);
        }
    }
    private static boolean battleOption(int i,int act){
        return switch(i){
            case PASS->act==1||act==3||act==4;
            case WHEAT->act==2||act==3||act==4;
            case MILL->act==3;
            default->false;
        };
    }
    private static int ground(int i,int act){
        return i==PASS&&act==3?17:SITE[i];
    }
    /** Only the two pass garrisons and the mill's attacking army have a
     * specified allegiance. Escort attackers and interceptors stay unmarked. */
    static int opposition(Campaign c,int ticket,int site){
        int index=ticket-FIELD_ID,i=index/32,act=index%32;
        if(index<0||i>=4||site!=ground(i,act))return -1;
        if(i==PASS&&(act==3||act==4))return c.sites.get(site).faction;
        return i==MILL&&act==3?a(c,MILL):-1;
    }
    private static int force(Campaign c){
        int fighters=c.count()+1;
        return 100*fighters*c.morale/(60*Math.max(3,Math.min(14,fighters)));
    }
    private void dispatch(Campaign c,int i,int action){
        int act=action&15;
        var e=events[i];
        if(action>=16){
            fieldResult(c,i,act,force(c)>=100);
            return;
        }
        int type=i==PASS&&act==1||i==WHEAT&&act==2?FieldMission.ESCORT:FieldMission.AMBUSH;
        int ticket=FIELD_ID+32*i+act;
        if(!c.mission.begin(c,type,ticket,ground(i,act)))return;
        e.dispatch=ticket;e.enter(FIELD,0);
    }
    public void result(Campaign c,int action,int outcome){
        int i=(action-FIELD_ID)/32;
        if(i<0||i>=4||events[i]==null)return;
        var e=events[i];
        if(e.phase!=FIELD||action!=e.dispatch||outcome<FieldMission.WITHDRAW||outcome>FieldMission.SUCCESS)return;
        e.dispatch=0;
        fieldResult(c,i,(action-FIELD_ID)%32,outcome==FieldMission.SUCCESS);
    }
    private static int hungry(Campaign c){
        int left=a(c,WHEAT),right=b(c,WHEAT);
        return c.war.nations[left].food<=c.war.nations[right].food?left:right;
    }
    private void fieldResult(Campaign c,int i,int act,boolean won){
        var e=events[i];
        if(i==PASS&&act==1||i==WHEAT&&act==2){
            if(won){
                if(i==WHEAT)e.side=origin(c,hungry(c));
                e.enter(ESCORT,0);
            }else{say(c,i,i==PASS?2:4);war(c,i,false);}
        }else if(i==PASS){
            int side=act==3?a(c,i):b(c,i);
            if(won)transfer(c,i,ground(i,act),side);
            else c.war.nations[side].wear=bound(c.war.nations[side].wear+5);
            finish(c,PASS,act==3?(won?5:6):(won?7:8),!won);
        }else if(i==WHEAT){
            if(won){
                if(act==3)c.cargo[1]+=40;else c.gold+=120;
                c.compact.profit++;c.compact.broken++;
                c.compact.reputation(a(c,i),-10);c.compact.reputation(b(c,i),-10);
            }else c.renown=Math.max(0,c.renown-5);
            say(c,i,won?5:6);war(c,i,false);
        }else if(i==MILL){
            say(c,i,won?5:6);war(c,i,false);
            if(e.phase==WAR)c.war.points(b(c,i),a(c,i),won?10:-10);
        }
    }
    public void choose(Campaign c,int id,int action){
        if(c.encounter>=0||c.domain.siege>=0||c.compact.finalPeace())return;
        var page=page(c,id);
        if(page==null)return;
        boolean allowed=false;
        for(var o:page.options())if((o.packet()&31)==action&&o.available()){allowed=true;break;}
        if(!allowed)return;
        int i=id-BASE;
        var e=events[i];
        e.choice=action;e.heard=c.day();
        if(battleOption(i,action&15)){dispatch(c,i,action);return;}
        switch(i){
            case PASS->propose(c,i);
            case SALT->{
                if(action==1)e.enter(ESCORT,0);
                else if(action==2){c.gold-=240;finish(c,SALT,3,true);}
                else if(action==3){e.side=origin(c,c.career.realm);e.enter(GUARD,c.day()+7);}
                else if(action==7)propose(c,i);
                else{
                    int side=action==4?a(c,i):action==5?b(c,i):CROWN;
                    transfer(c,SALT,14,side);
                    for(int other:new int[]{a(c,i),b(c,i)})if(other!=side){
                        if(side==CROWN)c.war.relate(CROWN,other,-15);
                        else c.compact.reputation(other,-15);
                    }
                    finish(c,SALT,7,false);
                }
            }
            case WHEAT->{
                c.gold-=240;food(c,a(c,i),10);food(c,b(c,i),10);c.compact.kept++;
                finish(c,WHEAT,1,true);
            }
            case MILL->{
                if(action==2){c.gold-=120;c.compact.reputation(b(c,i),8);finish(c,MILL,3,true);}
                else if(action==1)e.enter(INQUIRY,c.day()+7);
                else{
                    e.parts|=action==4?1:2;e.revision++;
                    if(e.parts==3){
                        c.gainRenown(5);food(c,b(c,i),-5);finish(c,MILL,1,true);
                    }
                }
            }
        }
    }
    private static int destination(Campaign c,int i,Incident e){
        if(e.phase!=ESCORT)return SITE[i];
        if(i==PASS)return 17;
        if(i==WHEAT)return WarRoutes.capital(c,side(c,e.side));
        int side=(e.parts&1)==0?a(c,i):b(c,i);
        int place=WarRoutes.capital(c,side);
        if(place==14&&e.parts==0)return WarRoutes.capital(c,side==a(c,i)?b(c,i):a(c,i));
        return place;
    }
    private static String state(Campaign c,Incident e){
        int left=Math.max(0,e.until-c.day());
        return switch(e.phase){
            case OPEN,MARKET->"可介入，剩余 "+left+" 天";
            case ESCORT->"在途";
            case GUARD->"驻守剩余 "+left+" 天";
            case INQUIRY->"查债剩余 "+left+" 天";
            case FIELD->"亲战中";
            case QUEUED->"等待交战条件";
            case DELAY->"暂缓"+(left>0?"剩余 "+left+" 天":"");
            case WAR->"限战剩余 "+left+" 天";
            default->e.deal?"已议定":"已结束";
        };
    }
    private static boolean known(Campaign c,int i,Incident e){
        return e!=null&&(e.heard<=c.day()||witness(c,i));
    }
    private static boolean hot(Campaign c,int i,Incident e){
        return known(c,i,e)&&switch(e.phase){
            case OPEN->witness(c,i);
            case INQUIRY->here(c,11);
            case MARKET->true;
            case WAR->e.retry>0&&e.retry<=c.day()&&witness(c,i);
            default->false;
        };
    }
    public boolean attention(Campaign c){
        for(int i=0;i<4;i++)if(hot(c,i,events[i]))return true;
        return false;
    }
    public void list(Campaign c,List<Entry> out){
        for(int i=0;i<4;i++){
            var e=events[i];
            if(known(c,i,e))out.add(new Entry(BASE+i,TITLE[i],state(c,e),a(c,i),hot(c,i,e)));
        }
    }
    private static String at(Campaign c,int site){
        return here(c,site)?"":"前往"+Folio.site(c,site);
    }
    private static void offerFight(Folio page,Campaign c,int act,String title,String hint,String reason){
        String lock=reason.isEmpty()?c.mission.blocked(c):reason;
        page.add(act,title+"（亲战）",hint,lock)
            .add(act+16,title+"（指挥）",hint+"，战力 "+force(c)+"%（达到 100% 得胜）",reason);
    }
    private static void offerProposal(Folio page,Campaign c,int i,String lock){
        int value=proposal(c,i);
        boolean pay=value>=35&&value<50;
        String price=value>=50?"通过":pay?"需付 120 银":"未达 35 点，未通过即开战";
        page.add(i==PASS?2:7,i==PASS?"裁定一次一税":"提案开设共市",
            "提案值 "+value+" 点，"+price,!lock.isEmpty()?lock:pay?missing(c,120):"");
    }
    private static void offers(Folio page,Campaign c,int i,Incident e){
        int rank=c.career.rank,side=c.career.realm;
        String mid=rank<3?"须队正以上":"";
        String near=witness(c,i)||e.phase==MARKET?"":"前往"+Folio.site(c,SITE[i]);
        if(e.phase==INQUIRY){
            page.line(BookRows.line("磨坊账",(e.parts&1)==0?"待查":"已查"))
                .line(BookRows.line("铁轴刻字",(e.parts&2)==0?"待查":"已查"));
            if((e.parts&1)==0)page.add(4,"查磨坊账","磨坊湾",at(c,11));
            if((e.parts&2)==0)page.add(5,"查铁轴刻字","磨坊湾",at(c,11));
            return;
        }
        if(e.phase==WAR&&(e.retry==0||e.retry>c.day()))return;
        if(i==PASS){
            if(e.phase==OPEN&&!e.delayed)offerFight(page,c,1,"护送商队过关","从白炬关送至鸦岭关，争端推迟 8 周",at(c,24));
            offerProposal(page,c,i,renown(c.renown)<3?"须声望 40 点":near);
            if(e.phase==OPEN){
                offerFight(page,c,3,"助"+name(c,a(c,i))+"夺关","攻打鸦岭关，失败则均税",mid.isEmpty()?near:mid);
                offerFight(page,c,4,"助"+name(c,b(c,i))+"夺关","攻打白炬关，失败则均税",mid.isEmpty()?near:mid);
            }
        }else if(i==SALT){
            page.line(BookRows.line("盐沼村民心",c.compact.popularity(14)+"/100 点"));
            if(e.phase==OPEN)page.add(1,"替村民运盐","向"+name(c,a(c,i))+"和"+name(c,b(c,i))+"各送一处",at(c,14));
            if(e.phase!=WAR)page.add(2,"出资开设共市","支付 240 银",near.isEmpty()?missing(c,240):near);
            offerProposal(page,c,i,near);
            if(e.phase!=OPEN)return;
            page.add(3,"率军驻守","驻守 7 天后，军功 +8 点",rank<5?"须将军以上":
                !army(c,side)?"本国军团须在盐沼村":near);
            String lock=c.compact.popularity(14)<60?"民心须达 60 点":near;
            page.add(4,"劝归"+name(c,a(c,i)),"民心至少 60 点，另一国声誉 −15 点",lock)
                .add(5,"劝归"+name(c,b(c,i)),"民心至少 60 点，另一国声誉 −15 点",lock);
            if(rank==7&&side==CROWN&&!belongs(c,i,side))page.add(6,"劝归"+c.country(CROWN),"民心至少 60 点，与两国关系各 −15 点",lock);
        }else if(i==WHEAT){
            int hungry=hungry(c);
            page.add(1,"替双方履约","支付 240 银，两国各补 1 周粮储，守约 +1 次",near.isEmpty()?missing(c,240):near);
            offerFight(page,c,2,"护粮上路","前往"+Folio.site(c,WarRoutes.capital(c,hungry)),at(c,39));
            String take=mid.isEmpty()?near:mid;
            offerFight(page,c,3,"扣车取小麦","获胜得 40 份小麦，破约并开战",
                take.isEmpty()&&c.capacity()-c.load()<40?"须空出 40 格行囊":take);
            offerFight(page,c,4,"扣车取银","获胜得 120 银，破约并开战",take);
        }else{
            page.add(1,"查旧债","七日内到磨坊湾查账与铁轴",near);
            page.add(2,"代偿旧债","支付 120 银，"+name(c,b(c,i))+"声誉 +8 点",near.isEmpty()?missing(c,120):near);
            offerFight(page,c,3,"武力拒绝","首战胜方战争分 +10 点，随后限战",
                side!=b(c,i)?"须为"+name(c,b(c,i))+"任职":mid.isEmpty()?near:mid);
        }
    }
    public Sheet page(Campaign c,int id){
        int i=id-BASE;
        if(i<0||i>=4||!known(c,i,events[i]))return null;
        var e=events[i];
        int a=a(c,i),b=b(c,i),place=destination(c,i,e);
        // A formerly free proposal cannot silently become a paid one.
        int price=i<=SALT?proposal(c,i):0;
        int rev=e.revision*4+(price>=50?2:price>=35?1:0);
        Folio page=new Folio(id,rev,TITLE[i],name(c,a)+"与"+name(c,b),place,a,-1);
        if(!e.merged&&e.heard==e.day)page.line(WORDS[i][OPENING]);
        if(e.result>0)page.line(report(i,e));
        if(i==MILL&&e.parts==3)page.line(TRUTH);
        page.line(BookRows.line("地点",Folio.site(c,place))).line(BookRows.line("进展",state(c,e)));
        if(e.phase==WAR){
            int score=c.war.score(a,b);
            page.line(BookRows.line(name(c,a)+"战争分",score+" 点")).line(BookRows.line(name(c,b)+"战争分",-score+" 点"));
            page.line("打满八周时，战争分至少 20 点的一方获胜，否则议和。");
            if(e.retry>c.day())page.line("再提案"+Folio.delay(c,e.retry));
        }
        if(e.phase==ESCORT){
            if(i==SALT)page.line(BookRows.line("送往"+name(c,a),(e.parts&1)>0?"已送":"待送"))
                .line(BookRows.line("送往"+name(c,b),(e.parts&2)>0?"已送":"待送"));
            page.line("到达"+Folio.site(c,place)+"交货，途中战败则失败。");
        }
        if(i==WHEAT&&e.phase!=DONE)page.line(BookRows.line("临时商路","灯螺村至椰影村"));
        if(e.phase!=DONE||e.deal)page.line(deal(c,i));
        if(!c.compact.finalPeace()&&c.encounter<0&&c.domain.siege<0&&
            (e.until==0||c.day()<e.until)&&(e.phase==OPEN||e.phase==MARKET||e.phase==INQUIRY||e.phase==WAR))
            offers(page,c,i,e);
        return page.sheet();
    }
    public boolean valid(Campaign c){
        if(c==null||events==null||events.length!=4||firstPeace<0||firstPeace>c.day()||
            millAttacker!=-1&&millAttacker!=0&&millAttacker!=3||
            lastResolved<0||lastResolved>c.day()||checked<0||checked>WarCouncil.week(c))return false;
        for(int i=0;i<4;i++){
            var e=events[i];
            if(e==null)continue;
            if(e.withdrew&&(i!=SALT||e.phase!=DONE||e.result!=6||e.deal))return false;
            if(e.phase<OPEN||e.phase>DONE||e.day<1||e.day>c.day()||e.until<0||e.heard<e.day||
                e.result<0||e.result>TIE||e.owner<0||e.owner>CROWN||e.choice<0||e.choice>31||
                e.parts<0||e.parts>3||e.side< -1||e.side>CROWN||e.retry<0||e.revision<1||
                e.beforeA< -1||e.beforeA>=48||e.beforeB< -1||e.beforeB>=48||e.bonus<0||e.bonus>1||
                e.income<0||e.income>WarCouncil.week(c))return false;
            if(e.phase==FIELD){
                int act=e.dispatch-FIELD_ID-i*32;
                if(!battleOption(i,act)||!c.mission.active()||c.mission.action!=e.dispatch)return false;
            }else if(e.dispatch!=0)return false;
            if(e.phase==ESCORT&&(i==MILL||i==WHEAT&&!belongs(c,i,side(c,e.side)))||
                e.phase==INQUIRY&&i!=MILL||e.phase==GUARD&&(i!=SALT||e.side<0)||
                e.phase==MARKET&&i!=SALT||e.phase==DELAY&&i!=PASS||e.phase!=DONE&&e.deal)return false;
        }
        return true;
    }
}
