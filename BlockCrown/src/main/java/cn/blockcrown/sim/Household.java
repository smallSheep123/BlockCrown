package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;

/** One family per player. No strings from the player are ever used as a command or as a price. */
public final class Household {
    static final int YEAR=112, COUNT=8;
    public static final int AFFINITY_LIMIT=20, MEET_RENOWN=20, SHARED_JOBS=2;
    static final int OPEN=0, FRIEND=1, CONSENT=2, BETROTHED=3, MARRIED=4, CLOSED=5, FORMER=6;
    static final int UNKNOWN=0, BLESSING=1, TERMS=2, OPPOSED=3, PRIVATE=4, CONDITION=5, NO_REPLY=6;
    public static final int WORK=0,FOLLOW=1,ESTATE=2;
    static final int FLAG=1,KIN=2,CROWNED=4;
    static final String[] NAMES={"洛缇","汐铃","琳杉","葛瑞妲","维雪","安妮","莎琳","朵兰"};
    static final String[] TRADE={"抚恤文书","客船船长","守宫人","步兵队长","发粮人","账房","渠工头","信差"};
    static final String[] DISPUTE={"没写的命令","借船","谁知道","队长的任命","第九仓","父亲的印","先给谁水","大户的聘礼"};
    static final String[] ASPIRATION={"抚恤房","客船通航","遗属陈情","自己的步兵队","核销粮债","平民账房","两国共渠","散户的席位"};
    static final int[] AGE={23,25,22,27,24,23,26,24}, HOME={1,4,16,22,29,31,41,42};
    static final int[] PARENT={0,2,4,7,8,11,12,14}, VALUE={0,1,0,2,1,0,1,1}, FAMILY={0,1,0,2,1,0,0,2};
    static final String[] HOUSES={"麦穗","渡口","红线","石井","旧鞍","灯塔"};
    static final String[] PARENTS={"不想谈","都在青禾村","已经过世","多年没有消息"};
    static final String[] ROOMS={"未置办","一间屋","带院子的屋","能待客的宅子"};
    static final int[] SILVER={60,180,360}, LOGS={4,8,12};
    public static String name(int id){return known(id)?NAMES[id]:"";}
    /** Only a line already present in a sheet can supply a delivery cue. */
    public static boolean serious(int id,String words){return FamilyWords.serious(id,words);}
    public static String trade(int id){return known(id)?TRADE[id]:"";}
    public static String greeting(int id){return known(id)?FamilyWords.get(id,"first"):"";}
    public static int age(int id){return known(id)?AGE[id]:0;}
    public static int age(Campaign c,int id){return age(id)+(c.day()-1)/YEAR;}
    public static int parent(int id){return known(id)?PARENT[id]:-1;}
    public static String kin(int id){return (id==2||id==4?"母亲是":"父亲是")+LORDS[PARENT[id]];}
    static boolean known(int id){return id>=0&&id<COUNT;}
    static int clamp(int score){return Math.min(AFFINITY_LIMIT,Math.max(0,score));}
    static boolean site(int at){return at>=0&&at<48;}
    static int power(Campaign c,int i){return c.compact.decrees.effective(i);}
    static boolean outcome(Campaign c,int key,int step,int pick){
        // A two-orders military decision may occupy a noble's second chapter.
        // Its numeric answer has no connection to that chapter's ordinary choice.
        return c.stories.choice(key,step)==pick&&!c.stories.failed(key,step)&&
            (key<8||step!=2||!c.stories.issued(key-8));
    }
    static boolean metGate(Campaign c,int i){
        return c.renown>=MEET_RENOWN||c.career.realm==power(c,i)&&c.career.rank>=3||
            c.stories.stage(PARENT[i]+8)>0&&!c.stories.failed(PARENT[i]+8,1);
    }
    static boolean noParent(Campaign c,int i){
        int who=PARENT[i],condition=c.compact.detained(who);
        return c.compact.absent(c,who)&&(condition==Compact.PRISON||condition==Compact.EXILE);
    }
    static boolean safe(Campaign c,int at){
        return site(at)&&!c.war.burned(c,at)&&c.domain.siege!=at&&c.domain.besieger(c,at)<0;
    }
    static boolean accessible(Campaign c,int at){
        if(!safe(c,at))return false;
        int flag=c.sites.get(at).faction;
        return !c.domain.hostile(c.career.realm,flag)||c.compact.decrees.passage(c,flag);
    }
    static int refuge(Campaign c,int i,int src,boolean access){
        int seat=-1,power=power(c,i);
        var target=c.sites.get(site(src)?src:HOME[i]);
        double best=Double.POSITIVE_INFINITY;
        for(int k=0;k<c.sites.size();k++){
            var loc=c.sites.get(k);
            if(loc.faction!=power||!(access?accessible(c,k):safe(c,k)))continue;
            double d=Math.hypot(target.x-loc.x,target.y-loc.y);
            if(d<best){best=d;seat=k;}
        }
        return seat;
    }

    static final class Bond {
        int state,affinity,met,chats,letters,lastTalk=-50,lastLetter=-50,lastContact,lastWitness=-50,seen;
        int jobs,lastJob,choice,disputed,best,declined,retry,reply,replyDay,termsAt,confessed;
        int friendDay;
        int injury,limits,truth,notice,grievance,unavailable,updated,visits,credit,kinDays,home=-1;
        int wish,promised,until,grainDue;
        int wishDay,ashesDay;
        String wishLine="";
        boolean boatsBack,uneasy;
        boolean fixed,seized,quiet,restored,parentLetter;
        FamilyJob job;
        // Only approved dialogue keys are recorded. The text is read back from the same script as the actor.
        String line="";
        int speaker,day,site=-1;
        boolean friend(){return state==FRIEND;}
        boolean closed(){return state==CLOSED||state==FORMER;}
        boolean together(){return state==CONSENT||state==BETROTHED||state==MARRIED;}
        int limit(){return closed()?8:friend()?16:AFFINITY_LIMIT;}
        void change(int n){
            int cap=limit();
            affinity=Math.min(cap,clamp(affinity+n));best=Math.max(best,affinity);
            if(affinity>=16||state!=CONSENT)uneasy=false;
        }
        boolean willing(){return state==OPEN&&declined<2;}
        boolean ashes(Campaign c){
            return ashesDay>0&&c.day()-ashesDay<28&&(state==OPEN||friend());
        }
        // A friendship may start before any commission or disagreement.
        // Existing saves date a friendship from the earlier discussion.
        int friendSince(){return friendDay==0?disputed:friendDay;}
        boolean friendReady(Campaign c){
            return friend()&&(friendDay>0||choice!=0)&&affinity>=14&&c.day()-friendSince()>=28;
        }
        boolean unsettled(){return grievance!=0||choice==3&&!fixed;}
        void platonic(){
            if(together()||closed())return;
            if(disputed==0&&friendDay==0)friendDay=lastContact;
            state=FRIEND;change(0);
        }
        boolean valid(Campaign c,int i){
            return state>=OPEN&&state<=FORMER&&affinity>=0&&affinity<=limit()&&met>=0&&met<=c.day()&&
                chats>=0&&chats<=6&&letters>=0&&jobs>=0&&jobs<=SHARED_JOBS&&choice>=0&&choice<=3&&(choice==0||jobs==SHARED_JOBS)&&
                grainDue>=0&&(grainDue==0||i==4&&choice==1&&grainDue==disputed+14)&&notice>=0&&notice<=255&&(grievance&~notice)==0&&grievance>=0&&unavailable>=0&&unavailable<=c.day()+2&&
                declined>=0&&declined<=2&&reply>=0&&reply<=NO_REPLY&&wish>=0&&wish<=3&&
                home>=-1&&home<48&&line!=null&&line.length()<=24&&speaker>=0&&speaker<=2&&site>=-1&&site<48&&
                (friendDay==0||friendDay>0&&met>0&&friendDay>=met&&friendDay<=c.day()&&(friend()||state==CLOSED))&&
                (job==null||job.valid(c,i))&&FamilyWishes.valid(c,i,this)&&
                (!together()||met>0&&(choice>0||confessed>=met&&confessed<=c.day()&&best>=13&&declined<2));
        }
    }

    private static Bond[] create(){
        Bond[] b=new Bond[COUNT];for(int i=0;i<COUNT;i++)b[i]=new Bond();return b;
    }
    Bond[] people=create();
    FamilyTable table=new FamilyTable();
    FamilyPlanning plans=new FamilyPlanning();
    boolean deed;
    FamilyGrowth growth=new FamilyGrowth();
    HomeStay.Account account;
    public void restoreChildren(Campaign c){if(growth!=null)growth.restore(c,this);}
    static final String INCOMING="来信";
    public record Memory(int day,int who,int site,String title,String words){
        String heading(){
            if(!known(who)||FamilyWishes.NEWS.equals(title)||title.equals(LORDS[PARENT[who]]))return title;
            boolean letter=INCOMING.equals(title)||title.equals("来信"); // legacy-entry
            if(letter)return name(who)+"的信";
            return title+"（"+name(who)+"）";
        }
    }
    private ArrayList<Memory> memories=new ArrayList<>();
    int pair=-1,pledged,wedding=-1,realm=-1,due,missed,marriage,waiting,reconsider;
    int affinity,lastLetter,lastVisit,nearDays,plan,land=-1,move,homecoming=-1,held=-1,bail;
    int separated,apartUntil,flags,reported,rumour,visitors,chosenHouse=-1,parents=-1,house=-1,estateLevel;
    int travelFlags,partyMask;
    int changeName,stay,lastStay=-50,lastFeast=-50,enacted,version,signed,guestMask;
    int cohabit,kinship,ward=-1,expect,arrival,issue,childTalk,guardian,adoptions;
    boolean letterDue;
    int[] births=new int[2],mother={-1,-1},steps=new int[2];
    boolean inWar,displaced,hadThrone,formerlyDisplaced,counsellor,knows,ceremonyShifted;
    boolean married(){return known(pair)&&people[pair].state==MARRIED;}
    public boolean married(int i){return i==pair&&married();}
    boolean betrothed(){return known(pair)&&people[pair].state==BETROTHED;}
    /** A read-only view. The family book never reimplements story eligibility. */
    public record Progress(boolean met,boolean closed,int jobs,int choice,int disputed,int wish,
                           int marriage,int plan,int regard,int parentRegard,int score,int retry,
                           int reconsider,boolean metGate){}
    public Progress progress(Campaign c,int i){
        if(!known(i))throw new IllegalArgumentException("family member "+i);
        Bond b=people[i];
        return new Progress(b.met>0,b.closed(),b.jobs,b.choice,b.friendSince(),b.wish,
            married(i)?marriage:0,married(i)?plan:0,VALUE[i],FAMILY[i],FamilyLife.familyScore(c,i),
            b.retry,reconsider,metGate(c,i));
    }
    public int partner(){return pair;}
    /** A visitor has one address and is never part of the military roll. */
    public int resident(Campaign c,int at){
        return at>=0&&at==table.kinSite&&table.elder(c,this)&&accessible(c,at)?PARENT[pair]:-1;
    }
    public String recentVisit(Campaign c){
        if(resident(c,c.here)<0)return "";
        var a=people[pair];
        return a.speaker==1&&!a.parentLetter&&a.day==c.day()&&a.site==c.here&&a.line.startsWith("elder")?
            FamilyTable.words(c,pair,pair,a.line,a.site,-1):"";
    }
    public String[] parentReasons(Campaign c,int i){
        if(!known(i)||pair!=i||people[i].state!=CONSENT||!Courtship.awaiting(c,i))return new String[0];
        return FamilyLife.regard(c,i).reasons(i);
    }
    /** P shows a project only once the same card is public in U. */
    public String wishStatus(Campaign c,int i){
        return known(i)&&FamilyWishes.shown(c,i)?FamilyWishes.status(c,i):"";
    }
    public int fondness(int i){return known(i)?people[i].affinity:0;}
    public int fondnessLimit(int i){return known(i)?people[i].limit():0;}
    private static String limitedPoints(int n,int cap){return n+" 点，上限 "+cap+" 点";}
    public String closenessPoints(){return limitedPoints(closeness(),AFFINITY_LIMIT);}
    public String fondnessPoints(int i){return limitedPoints(fondness(i),fondnessLimit(i));}
    public int closeness(){return married()?affinity:0;}
    public int children(){return issue;}
    // guardian=1 originally meant "family" without an actor id. Resolve that
    // old value only while it still identifies the same marriage. A fresh
    // marriage must never silently inherit an earlier appointment.
    int familyGuardian(){
        if(guardian!=1)return -1;
        if(known(ward))return ward;
        if(!married()||issue==0||mother[0]!=pair)return -1;
        for(Bond b:people)if(b.state==FORMER)return -1;
        return pair;
    }
    boolean replaceGuardian(Campaign c){
        if(!FamilyGrowth.minor(c,this))return false;
        if(guardian==1)return !married(familyGuardian());
        // An ordinary stop at home or the end of a journey doesn't sever a
        // friendship. An estranged or permanently missing companion is gone.
        return guardian>=3&&(c.stories.estranged(guardian-3)||c.stories.searching(guardian-3));
    }
    public int weddingDay(){return betrothed()?due:0;}
    public boolean openDate(){return betrothed()&&plans.openDate;}
    public boolean friend(int i){return known(i)&&people[i].friend();}
    public int houseSite(){return house;}
    public boolean settledAt(Campaign c,int site){
        return deed&&house==site&&TownHouse.open(c,this)&&c.sites.get(site).town;
    }
    public boolean sharing(Campaign c,int site,int i){
        return i==pair&&active()&&plans.domestic&&settledAt(c,site)&&place(c,i)==site;
    }
    public Realm.Home address(Campaign c,int site){
        return settledAt(c,site)?CivicPlan.townHouse(Terrain.atlas(c.seed),site):null;
    }
    public String plaque(){
        return chosenHouse<0?SideWords.HOUSE_UNNAMED:SideWords.HOUSE_NAMED.replace(FamilyText.PERSON,houseName());
    }
    public String houseName(){return chosenHouse>=0?HOUSES[chosenHouse]+"家":"未取家名";}
    public List<Memory> history(){return List.copyOf(memories);}
    public boolean redThread(Campaign c){
        return !c.stories.estranged(0)&&(c.tales.with(0)||c.tales.links[0].trust>=8);
    }
    boolean active(){return married()&&held<0&&separated==0&&homecoming<0;}
    public boolean travelling(int i){return active()&&pair==i&&plan==FOLLOW&&!plans.resting();}
    boolean steward(int i,int where){return active()&&pair==i&&plan==ESTATE&&land==where;}
    boolean garrison(Campaign c,Site s){return steward(3,land)&&site(land)&&c.sites.get(land)==s;}
    public int fightingSpirit(){return travelling(3)?3:0;}
    int trainingDiscount(int to){return to==1&&people[3].wish==2?4:to==3&&travelling(7)?6:0;}
    public int side(Campaign c,int i){return travelling(i)&&c.career.realm>=0?c.career.realm:power(c,i);}
    /** Only invited households grant this journey. A wedding cannot extend a diplomatic writ. */
    boolean invitation(Campaign c,int side){
        if(plans.openDate||guestMask==0||waiting!=720||c.day()<due-3||c.day()>due+4||(!betrothed()&&!married())||
            betrothed()&&(!WeddingPlans.canHost(c,this)||plans.invitationDay!=0&&plans.invitationDay!=due))return false;
        return (travelFlags&(1<<side))!=0;
    }
    public boolean ceremony(Campaign c,int at){
        if(!site(at)||at!=wedding||held>=0||separated>0||!safe(c,at)||c.sites.get(at).faction!=realm)return false;
        if(married())return marriage==c.day()&&waiting>0&&plan==WORK&&homecoming<0;
        return betrothed()&&!plans.openDate&&c.day()>=due&&waiting!=0&&WeddingPlans.canHost(c,this);
    }
    public boolean weddingGuest(Campaign c,int i){
        if(!known(i)||i==pair||!people[i].friend()||!ceremony(c,wedding))return false;
        return married()?(partyMask&(1<<i))!=0:FamilyLife.invitedFriend(c,this,i);
    }
    public int venue(){return wedding;}
    public int seating(Campaign c){
        if(!ceremony(c,wedding)||waiting!=720)return 0;
        int mask=married()?visitors:guestMask&FamilyLife.guests(c,this);
        for(int hero=0;hero<16;hero++)if((mask&(1<<hero))!=0){
            Party p=lord(c,hero);
            if(p==null||p.count<=0||c.compact.absent(c,hero)||p.camp>=0||c.domain.hostile(realm,p.faction))
                mask&=~(1<<hero);
        }
        return mask;
    }
    public boolean hosting(Campaign c,int hero){
        return hero>=0&&hero<16&&c.here==wedding&&waiting==720&&ceremony(c,wedding)&&(seating(c)&(1<<hero))!=0;
    }
    public int feast(){return waiting;}
    public int outfit(Campaign c,int i){
        if(pair==i&&ceremony(c,wedding))return 1;
        return travelling(i)?2:married(i)&&active()&&plan==ESTATE?3:0;
    }
    int base(Campaign c,int i){
        var a=people[i];
        if(i==pair&&active()&&plans.domestic&&TownHouse.open(c,this))return house;
        if(a.home>=0&&safe(c,a.home))return a.home;
        int home=HOME[i],country=power(c,i);
        if(c.sites.get(home).faction==country&&safe(c,home))return home;
        int safe=refuge(c,i,home,false);
        if(safe>=0)return safe;
        if(safe(c,home))return home;
        for(int k=0;k<c.sites.size();k++)if(safe(c,k))return k;
        return -1;
    }
    public int place(Campaign c,int i){
        if(!known(i))return -1;
        if(weddingGuest(c,i))return wedding;
        if(i==pair){
            if(held>=0)return held;
            if(married()&&ceremony(c,wedding))return wedding;
            if(betrothed()&&!plans.openDate&&c.day()>=due-3&&safe(c,wedding)&&c.sites.get(wedding).faction==realm)return wedding;
            if(active()&&plans.resting()&&safe(c,plans.shelter))return plans.shelter;
            if(travelling(i))return c.here;
            if(steward(i,land)&&site(land)&&c.sites.get(land).lord==HOLDER)return land;
        }
        return base(c,i);
    }
    public boolean visible(Campaign c,int i){
        return known(i)&&!(people[i].met==0&&people[i].closed())&&
            (i!=pair||held<0)&&(travelling(i)||accessible(c,place(c,i)));
    }
    public boolean present(Campaign c,int i){
        return c.encounter<0&&c.domain.siege<0&&!c.mission.active()&&!c.naval.afloat()&&visible(c,i)&&
            (travelling(i)||c.here>=0&&c.here==place(c,i));
    }
    public String greeting(Campaign c,int i){
        if(!known(i))return "";
        var a=people[i];
        if(a.ashes(c))return FamilyWords.get(i,"ashes");
        if(weddingGuest(c,i))return FamilyWords.get(i,FamilyWords.guest(i));
        if(i==pair&&married()&&marriage==c.day()&&active())return FamilyWords.get(i,"signed");
        if(i==pair&&ceremony(c,wedding))return FamilyWords.get(i,"vow");
        if(a.job!=null&&!a.job.finish()&&(a.job.kind==FamilyJob.FIRST||a.job.kind==FamilyJob.SECOND))
            return FamilyWords.get(i,a.job.kind==FamilyJob.FIRST?"oneout":"twoout");
        String key=a.closed()?"street":a.friend()?"friend":married(i)?
            separated>0?"away":homecoming>=0?"hometown":travelling(i)?"road":plan==ESTATE?"job":"home1":
            a.state==BETROTHED?openDate()?"holdDate":"waiting":a.met==0?"street":"late";
        return FamilyWords.at(c,i,key);
    }
    public String stage(Campaign c,int i){
        if(!known(i))return "";
        Bond a=people[i];
        if(a.state==FORMER)return "已和离";
        if(a.state==CLOSED)return "只谈公事";
        if(a.met==0)return "未相识";
        if(a.state==MARRIED)return held>=0?"扣留中":separated>0?"分居":travelling(i)?"随军":"成婚";
        if(a.state==BETROTHED)return "已定亲";
        if(a.job!=null)return a.job.title(i);
        if(a.friend())return "朋友";
        if(a.state==CONSENT)return "两情相悦";
        if(a.choice>0)return "相知";
        return a.jobs>0?"共事":"相识";
    }
    public String where(Campaign c,int i){
        return travelling(i)?"随军":Folio.site(c,place(c,i));
    }
    void remember(Campaign c,int i,String title,String words){
        if(words==null||words.isEmpty())return;
        var memory=new Memory(c.day(),i,c.here,title,words);
        c.message=RanksTalk.plus(memory.heading(),words);
        boolean routine=FamilyWords.routine(i,words);
        if(routine)memories.removeIf(m->m.who==i&&m.words.equals(words)&&m.title.equals(title));
        // Keep a dated last occurrence of a routine visit. At capacity a
        // greeting may displace another greeting but never a family decision.
        if(memories.size()>=24){
            int replace=memories.size()-1;
            while(replace>=0){
                Memory old=memories.get(replace);
                if(FamilyWords.routine(old.who,old.words))break;
                replace--;
            }
            if(replace<0&&routine)return;
            memories.remove(replace<0?memories.size()-1:replace);
        }
        memories.add(0,memory);
    }
    void reply(Campaign c,int i,String key,int actor){
        replyExact(c,i,FamilyWords.variant(c,i,key),actor);
    }
    void replyExact(Campaign c,int i,String key,int actor){
        pose(c,i,key,actor);
        String words=FamilyTable.words(c,i,i,people[i].line,people[i].site,-1);
        String speaker=actor==1?LORDS[PARENT[i]]:name(i);
        remember(c,i,actor==1?speaker:actor==2?INCOMING:stage(c,i),words);
        if(!words.isBlank())c.message=speaker+(actor==2||actor==1&&people[i].parentLetter?"的信":"")+"：“"+words+"”";
    }
    // One family decision can record question and answer together. Set its
    // speaker and date without adding a second entry to the household book.
    void pose(Campaign c,int i,String key,int actor){
        Bond a=people[i];
        if(i==6&&key.equals("x12"))a.notice|=4;
        a.parentLetter=actor==1&&!FamilyLife.face(c,i);
        if(a.parentLetter)key=FamilyWords.spokenOrLetter(i,key,false);
        a.line=key;a.day=c.day();a.site=c.here;a.speaker=actor;a.updated=c.day();
    }
    void say(Campaign c,int i,String key){reply(c,i,key,0);}
    void change(Campaign c,int n){
        change(c,n,true);
    }
    void change(Campaign c,int n,boolean notify){
        if(!married())return;
        affinity=clamp(affinity+n);
        if(affinity<6&&separated==0){
            separate(c,28);
            if(notify)reply(c,pair,"drift",2);
            version++;
        }
    }
    void separate(Campaign c,int days){
        if(!married())return;
        if(days>=28)plans.trial=false;
        if(separated==0){table.separate(c,this);separated=c.day();}
        apartUntil=Math.max(apartUntil,c.day()+days);
        stay=nearDays=0;homecoming=-1;plan=WORK;land=-1;plans.shelter=-1;plans.residencePending=true;plans.domestic=false;
    }
    void detach(Campaign c,int state){
        if(!known(pair))return;
        if(guardian==1&&ward<0)ward=familyGuardian();
        Bond a=people[pair];
        a.state=state;
        if(a.closed())FamilyWishes.departing(c,pair);
        a.job=null;a.change(0);a.reply=UNKNOWN;
        pair=-1;wedding=land=realm=homecoming=held=-1;
        pledged=due=missed=marriage=affinity=waiting=lastVisit=nearDays=flags=visitors=0;
        separated=apartUntil=plan=move=bail=reported=guestMask=travelFlags=partyMask=0;
        expect=arrival=childTalk=kinship=0;letterDue=false;table.detach();plans.clear();
        inWar=displaced=hadThrone=formerlyDisplaced=counsellor=ceremonyShifted=false;
    }

    void witness(Campaign c,int value,int delta){
        if(Math.abs(delta)<2)return;
        for(int i=0;i<COUNT;i++){
            Bond a=people[i];
            if(a.met==0||a.closed()||a.limits!=0||VALUE[i]!=value||a.lastWitness+14>c.day())continue;
            if(delta>0&&a.seen>=4)continue;
            if(delta>0)a.seen++;
            a.change(Integer.signum(delta));a.lastWitness=c.day();version++;
        }
    }
    void breach(Campaign c,int i,boolean usurpation){
        breach(c,i,usurpation,false);
    }
    private void breach(Campaign c,int i,boolean usurpation,boolean townFire){
        // A second fire in Silver Fir itself has its own response even when
        // a fire elsewhere already caused a separation. Never charge both.
        if(townFire&&married(i)){
            if(people[i].limits==0)people[i].limits=1;
            separate(c,28);change(c,-12);
            reply(c,i,"burntownwed",2);version++;
            return;
        }
        var a=people[i];if(a.state==FORMER||a.limits==2||a.limits>0&&!usurpation)return;
        a.limits=usurpation?2:1;
        boolean met=a.met>0;
        boolean promised=pair==i&&(betrothed()||i==2&&a.state==CONSENT);
        if(married(i)){separate(c,usurpation?56:28);change(c,-8);}
        else if(pair==i)detach(c,CLOSED);
        else{a.state=CLOSED;FamilyWishes.departing(c,i);a.job=null;a.change(0);}
        if(met){
            String key=married(i)?"apart":townFire?"burntown":"hurt";
            if(usurpation)key=FamilyWords.throne(i,married(i));
            else if(promised)key=FamilyWords.breach(i);
            reply(c,i,key,2);
        }
        version++;
    }
    void burned(Campaign c,int at){
        if(Realm.PLACES[at].side()==2)breach(c,2,false,at==HOME[2]);
        for(int i=0;i<COUNT;i++){
            var a=people[i];
            if(at!=HOME[i]||i==2||a.closed()||a.met==0)continue;
            boolean wed=married(i),promised=a.together();
            if(wed){separate(c,28);change(c,-12);}
            else if(promised){
                if(i==pair)detach(c,CLOSED);
                else{a.state=CLOSED;FamilyWishes.departing(c,i);a.job=null;a.change(0);}
            }else{a.change(-8);a.ashesDay=c.day();}
            reply(c,i,"burnhome",2);
            if(wed)reply(c,i,"burnleave",2);
            else if(promised)remember(c,i,INCOMING,FamilyWords.get(8,"burnCancel"));
            version++;
        }
    }
    void abandoned(Campaign c){
        Bond a=people[3];
        if(a.injury>0){breach(c,3,false);return;}
        a.injury=1;a.change(-4);
        if(a.met>0){reply(c,3,"x2",2);version++;}
    }
    void battle(Campaign c,boolean won,Party foe){battle(c,won,foe,false);}
    void battle(Campaign c,boolean won,Party foe,boolean withdrew){
        table.battle(c,this,won,withdrew);
        if(foe.kind==GATE&&married()&&foe.origin==HOME[pair])change(c,-6);
        if(won)for(Bond a:people)if(a.job!=null)a.job.victory(c,foe);
    }
    void observe(Campaign c){
        growth.observe(c,this);
        resolvedLimits(c);
        FamilyPast.observe(c);
        if(married())FamilyLife.situation(c,this);
    }
    /** A pre-household ledger can already contain a resolved choice. Apply
     * the same first-meeting restrictions as the next campaign day before
     * offering an introduction. Do not replay family news, vows or wishes. */
    public void restoreFirstMeetings(Campaign c){
        if(c.household!=this||version!=0||pair>=0)return;
        for(Bond a:people)if(a.met!=0||a.state!=OPEN||a.job!=null||a.wish!=0)return;
        resolvedLimits(c);
    }
    private void resolvedLimits(Campaign c){
        // Look at the completed decision, including its outcome. A failed or pending choice never counts.
        var q=c.stories;
        if(outcome(c,0,3,3)&&(c.time-q.finishedAt(0,3)>=14*PER_DAY||q.stage(8)>=3))breach(c,0,false);
        if(q.stores(c)==3&&q.stage(16)>=3&&!q.failed(16,3)||q.stores(c)==4&&!q.failed(4,4))breach(c,4,false);
        if(outcome(c,19,2,3))breach(c,5,false);
        if(outcome(c,6,4,3))breach(c,6,false);
        if(outcome(c,7,4,3))breach(c,7,false);
        var d=c.compact.decrees;
        if(known(d.inherited)&&PARENT[d.inherited]==KING[d.inherited]&&d.usurped(PARENT[d.inherited]))breach(c,d.inherited,true);
    }
    void hour(Campaign c){
        if(married()&&(plan==ESTATE||table.alarm!=0||table.reunited))FamilyLife.situation(c,this);
        for(int i=0;i<COUNT;i++)if(people[i].job!=null)people[i].job.hour(c,i);
        if(active()&&estateLevel>0&&c.here==house&&accessible(c,house)&&(deed||c.sites.get(house).lord==HOLDER)&&present(c,pair)){
            if(++stay>=24&&c.day()>=lastStay+7){lastStay=c.day();stay=0;change(c,1);}
        }else stay=0;
    }
    void day(Campaign c){
        observe(c);
        for(int i=0;i<COUNT;i++){
            Bond a=people[i];
            if(a.met==0)continue;
            FamilyWishes.day(c,i);
            if(a.closed())continue;
            if(a.job!=null)a.job.day(c,i);
            int days=c.day()-a.lastContact;
            if(!a.together()&&(a.job==null||a.job.finish())&&days>28&&(days-28)%14==0&&a.affinity>8)a.change(-1);
        }
        FamilyLife.day(c,this);
        growth.day(c,this);
    }
    public boolean valid(Campaign c){
        if(people==null||people.length!=COUNT||memories==null||memories.size()>24||version<0||
           pair< -1||pair>=COUNT||affinity<0||affinity>AFFINITY_LIMIT||plan<0||plan>2||parents< -1||parents>3||
           house< -1||house>=48||estateLevel<0||estateLevel>3||estateLevel>0&&house<0||
           deed&&(!site(house)||estateLevel==0||!c.sites.get(house).town)||
           chosenHouse< -1||chosenHouse>=HOUSES.length||wedding< -1||wedding>=48||held< -1||held>=48||
           land< -1||land>=48||plan==ESTATE&&land<0||homecoming< -1||issue<0||issue>2||
           births==null||births.length!=2||steps==null||steps.length!=2||mother==null||mother.length!=2||
           expect<0||expect>2||expect!=0&&issue>=2||expect==0&&arrival!=0||expect>0&&arrival<1)return false;
        for(int i=0;i<COUNT;i++)if(people[i]==null||!people[i].valid(c,i)||people[i].together()!=(pair==i))return false;
        if((adoptions&~((1<<issue)-1))!=0||letterDue&&!married()||guardian<0||guardian>10||guardian!=0&&issue==0||
            ward< -1||ward>=COUNT||ward>=0&&guardian!=1)return false;
        if(married()&&(marriage<1||marriage>c.day())||betrothed()&&(!site(wedding)||due<0||plans==null||plans.openDate!=(due==0))||
           separated<0||separated>c.day()||separated>0&&apartUntil<separated||
           !married()&&(separated>0||held>=0||plan!=WORK))return false;
        for(int i=0;i<2;i++){
            if(i>=issue){if(mother[i]!=-1||births[i]!=0||steps[i]!=0)return false;continue;}
            boolean adopted=(adoptions&(1<<i))!=0;
            if((!known(mother[i])&&!(adopted&&mother[i]==-1))||births[i]>c.day()||steps[i]<0||steps[i]>4||
                (adopted?(births[i]<1-14*YEAR||c.day()-births[i]<6*YEAR||steps[i]<3):births[i]<1))return false;
        }
        if(account!=null&&!account.valid(c))return false;
        if(plans==null||!plans.valid(c,this)||expect!=0&&!married()||growth==null||!growth.valid(c,this)||table==null||!table.valid(c,this))return false;
        for(Memory m:memories)if(m==null||m.day<=0||m.day>c.day()||m.who< -1||m.who>=8||m.site< -1||
            m.site>=48||m.title==null||m.title.length()>60||m.words==null||m.words.length()>600)return false;
        return true;
    }
}
