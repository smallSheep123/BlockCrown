package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.StoryText.*;
import static cn.blockcrown.sim.StoryWork.*;
import static cn.blockcrown.sim.ChapterResults.*;

/** Roles and decisions refer to people. Offices, stalls and military escorts cannot own a story.
 * 0..7 are the travelling specialists, 8..23 are the sixteen named army commanders. */
public final class Stories {
    public record Option(String label,String hint,String blocked,int packet){
        public boolean available(){return blocked.isEmpty();}
    }
    /** Journal text and the part spoken by the actor are composed together.
     * These are derived view values, never stored in the campaign. */
    public record Reading(String before,String spoken,String after){
        static Reading voice(String words){return new Reading("",words,"");}
        static Reading written(String words){return new Reading(words,"","");}
        String full(){return before.isEmpty()&&after.isEmpty()?spoken:before+spoken+after;}
    }
    public record Page(String title,String chapter,Reading reading,String guide,int place,
                       Option[] options,String[] history){
        public Page(String title,String chapter,String speech,String guide,int place,Option[] options,String[] history){
            this(title,chapter,Reading.voice(speech),guide,place,options,history);
        }
        public String speech(){return reading.full();}
    }
    private static final int COUNT=24;
    private static final String[] EMPTY={};
    private static final String[] ORDINAL={"一","二","三","四"};
    static final int DAYS=3*PER_DAY;
    static final class Progress {
        int completed,edition;
        int[] pick=new int[4],date=new int[4];
        // Context at signature. A change on the throne cannot rewrite an old conversation.
        int[] variants;
        int variant(int act){return variants==null?0:variants[act-1];}
        void remember(int act,int mask){
            if(mask==0&&variants==null)return;
            if(variants==null)variants=new int[4];
            variants[act-1]=mask;
        }
        // Signature of the office, not of a claimant. Zero identifies a legacy
        // journey, whose already paid consideration is never guessed.
        int introduction,office,advance;
        // An accepted obligation is paid once. A single route cursor handles map and on-foot arrivals.
        int pending,started,origin=-1,cursor,ticks,marks,lastNight=-1,losses;
        int routeCount,event,wait,hold=-1,deadline=-1;
        double trailX,trailY;
        int failed,returned,warnings;
        boolean retired,gift,spoke;
        int order;
        boolean orderPending;
        long visited;
        // Existing saves have no reports. A companion can be involved in more
        // than one battle, so preserve each chapter independently.
        ChapterResults[] reports;
        ChapterResults record(int act){return reports==null||act<1||act>4?null:reports[act-1];}
        ChapterResults current(){
            ChapterResults r=record(completed+1);
            return pending>0&&r!=null&&r.code%10==pending?r:null;
        }
        ChapterResults sign(int k,int deposit){
            if(reports==null)reports=new ChapterResults[4];
            return reports[completed]=new ChapterResults(number(k,this),deposit);
        }
        int last(){return completed>0?date[completed-1]:-1;}
        int answer(int act){return act>0&&act<=completed?pick[act-1]:0;}
    }
    private Progress[] ledger=new Progress[COUNT];
    public ChapterTasks tasks=new ChapterTasks();
    private int wounds,wins;
    private int[] shared=new int[8];
    private int[] lastSupport=new int[16];
    private int onDuty;
    private transient int footStamp=-2,mountStamp=-2;
    private transient boolean sneaking;
    /** The on-foot sample belongs to this arrival and the following strategic
     * tick. Opening the map or loading a save must not leave the rider mounted. */
    public void onFoot(Campaign c,boolean riding,boolean quiet){
        if((onDuty&((1<<7)|(1<<13)))==0)return;
        footStamp=c.time;
        if(riding)mountStamp=c.time;
        sneaking=quiet;
    }
    boolean onFoot(Campaign c){return footStamp>=c.time-1&&footStamp<=c.time;}
    boolean riding(Campaign c){return mountStamp>=c.time-1&&mountStamp<=c.time;}
    boolean quiet(Campaign c){return !onFoot(c)||sneaking&&!riding(c);}
    public int arsenal,firstStrike,waterway,watch,relief,delegates;
    private long appointments;

    public static int key(boolean noble,int id){
        return id<0||id>=(noble?16:8)?-1:noble?id+8:id;
    }
    static boolean known(int k){return k>=0&&k<COUNT;}
    static boolean ruler(int k){return k>=8&&k<COUNT&&KING[(k-8)/2]==k-8;}
    static int size(int k){return k<8?4:3;}
    public static String name(int k){return !known(k)?"":k<8?Roadfolk.ALL[k].name():LORDS[k-8];}
    public static String role(Campaign c,int k){
        if(!known(k))return "";
        if(k<8)return "旅伴";
        int hero=k-8,realm=hero/2;
        Party p=lord(c,hero);
        if(c.war.nations[realm].ruler==hero&&p!=null&&p.faction==realm&&c.domain.lands(c,realm)>0)
            return "国主";
        return ruler(k)?"旧主":"主将";
    }
    int finishedAt(int k,int act){return act>0&&act<=stage(k)?ledger[k].date[act-1]:-1;}
    public int stage(int k){return known(k)&&ledger[k]!=null?ledger[k].completed:0;}
    int context(Campaign c,int k,int act){
        Progress p=ledger[k];
        if(p!=null&&(act<=p.completed||p.pending>0&&act==p.completed+1))return p.variant(act);
        return StoryVariants.context(c,k,act);
    }
    Chapter script(Campaign c,int k,int act){return StoryVariants.chapter(k,act,context(c,k,act));}
    private static int office(Campaign c,int k){
        int side=(k-8)/2;
        return (1+c.compact.estates.outcome(side))*64+(c.compact.decrees.effective(side)==CROWN?32:0)
            +1+c.war.nations[side].ruler;
    }
    /** A court signed a third-act commission. Keep the domestic decision open for up to a fortnight. */
    public boolean holdCouncil(Campaign c,int side){
        if(side<0||side>=8)return false;
        for(int k=8+side*2;k<10+side*2;k++){
            Progress p=ledger[k];
            if(p!=null&&p.completed==2&&p.pending>0&&c.time-p.started<14*PER_DAY)return true;
        }
        return false;
    }
    public int choice(int k,int act){return known(k)&&ledger[k]!=null?ledger[k].answer(act):0;}
    /** The most recent handover or release takes precedence over an earlier ambush. */
    public boolean heldSair(){
        if(taskCode(13)==1322)return true;
        if(tasks.prisonerKnown())return tasks.prisonerHeld();
        if(issued(5)&&!failed(13,2))return ledger[13].order!=2;
        boolean seized=choice(2,2)==2&&!failed(2,2);
        int escort=choice(13,2);
        if(escort==0||failed(13,2)||seized&&ledger[2].date[1]>ledger[13].date[1])return seized;
        return escort==2||escort==3;
    }
    /** Custody immediately before the exchange. A transfer on the road does not
     * let the court give away a captive who is still riding with the player.
     * 0 silver court or unclaimed, 1 player, 2 released, 3 escaped. */
    public int sairWhere(){
        if(taskCode(13)==1322)return 1;
        ChapterResults capture=ledger[2]==null?null:ledger[2].record(2);
        if(heldSair())return capture!=null&&capture.captive?1:0;
        if(tasks.escaped()||choice(13,2)==2&&failed(13,2)||choice(2,2)==2&&failed(2,2)&&!tasks.prisonerKnown())return 3;
        if(tasks.prisonerKnown()||choice(13,2)==1&&!issued(5)||issued(5)&&ledger[13].order==2)return 2;
        return 0;
    }
    boolean sairFinal(Campaign c){
        return c.compact.estates.sairDelivered()||stage(12)==3&&(choice(12,3)==1||choice(12,3)==2);
    }
    boolean canTrap(Campaign c){
        return !sairFinal(c)&&!heldSair()&&sairWhere()!=2;
    }
    public int stores(Campaign c){
        if(choice(4,4)==3)return 4;
        if(!c.fronts.ninth)return 0;
        ChapterResults stock=ledger[16]==null?null:ledger[16].record(3);
        if(stock!=null&&(stock.decision==LOAD||stock.decision==RESERVE||stock.phase==STOREHOUSE))
            return stock.decision==LOAD?3:2;
        return 1;
    }
    public boolean hiddenPath(){return choice(2,3)==2&&!failed(2,3)&&!tasks.disclosed;}
    public void sairTestimony(Campaign c){if(taskCode(13)==1322)tasks.testify(c);}
    int taskCode(int k){
        return busy(k)&&ledger[k].event==TASK?number(k,ledger[k]):0;
    }
    boolean escorting(int code){
        int k=code/100;
        return busy(k)&&number(k,ledger[k])==code;
    }
    boolean legacyTask(int code){
        int k=code/100;
        return busy(k)&&ledger[k].event!=TASK&&number(k,ledger[k])==code;
    }
    void taskFinished(Campaign c,int code,boolean failure){
        int k=code/100;
        if(taskCode(k)!=code||!tasks.done(code))return;
        if(failure)ledger[k].failed|=1<<(ledger[k].completed+1);
        resolve(c,k,ledger[k]);
    }
    public void routeResult(Campaign c,int code,boolean success){
        int k=code/100;
        if(!ChapterTasks.route(code)||code!=taskCode(k)||code==1013&&tasks.sailorRetry>0)return;
        tasks.routeResult(c,code,success);ledger[k].edition++;
        taskFinished(c,code,!success);
    }
    public int engagement(Campaign c,int k){
        if(estranged(k))return 0;
        int route=c.routes.engagement(k);
        if(route!=0)return route;
        if(k==14&&!busy(k)&&tasks.watchman()&&tasks.done(1412)&&tasks.guardQuestions()<3&&
            c.here==21&&tasks.newDoor<=c.time)return 1412;
        if(!busy(k))return 0;
        Progress p=ledger[k];
        if(p.event==TASK){
            int code=number(k,p);
            return ChapterTasks.field(code)&&!(code==423&&c.fronts.ninth)&&ChapterDocket.place(c,code)==c.here&&
                ChapterDocket.opening(c,code)<=c.time?code:0;
        }
        if(!field(p)||c.here<0||next(c,k,p)!=c.here)return 0;
        // Older saves could already be at the delivery stop with the fight
        // still outstanding. Keep the original encounter there.
        return p.routeCount>0&&p.cursor==p.routeCount?0:number(k,p);
    }
    public int testimony(){
        ChapterResults r=ledger[7]==null?null:ledger[7].record(2);
        return r!=null&&r.phase==RETRY&&r.report!=null?Math.min(3,r.report.progress):0;
    }
    boolean ironCredit(){
        ChapterResults r=ledger[14]==null?null:ledger[14].current();
        return r!=null&&r.credit();
    }
    private void handover(Campaign c){
        if(ledger[2]==null)return;
        ChapterResults r=ledger[2].record(2);
        if(r!=null&&r.captive)r.transfer(c);
    }
    void injuries(Campaign c,int count){if(count>0&&c.tales.with(0))wounds++;}
    boolean issued(int hero){return hero>=0&&hero<16&&ledger[hero+8]!=null&&ledger[hero+8].order!=0;}
    void reserveOrder(int hero){
        int k=hero+8;Progress p=ledger[k];
        if(p==null)ledger[k]=p=new Progress();
        p.orderPending=true;p.edition++;
    }
    boolean militaryOrder(Campaign c,int hero,int a,boolean ok){
        int k=8+hero;
        if(stage(k)>=2||issued(hero)||stage(k)==1&&busy(k))return false;
        Progress p=ledger[k];if(p==null)ledger[k]=p=new Progress();
        p.order=a;p.orderPending=false;p.edition++;
        if(hero==5&&ok&&!sairFinal(c)){
            tasks.order(a);
            if(ledger[2]!=null&&ledger[2].record(2)!=null)ledger[2].record(2).captive=false;
        }
        if(!ok)p.failed|=1<<2;
        if(p.completed==1)insertOrder(c,k,p);
        return true;
    }
    private void insertOrder(Campaign c,int k,Progress p){
        if(p.order<=0||p.completed!=1)return;
        p.pick[1]=p.order;p.date[1]=c.time;p.completed=2;p.edition++;
        c.compact.change(k-8,2,p.order);
    }
    private static String orderReply(Progress p){
        if((p.failed&4)!=0)return "两道命令未能办成。";
        return "两道命令，"+switch(p.order){case 1->"奉君命";case 2->"从将令";default->"自己承担";};
    }
    public boolean failed(int k,int act){
        return known(k)&&act>=1&&act<=size(k)&&ledger[k]!=null&&(ledger[k].failed&(1<<act))!=0;
    }
    public boolean searching(int k){
        return k==0&&choice(k,4)==3&&choice(k,3)==1&&failed(k,3)&&ledger[k].warnings<2;
    }
    public boolean estranged(int k){
        if(k<0||k>=8||ledger[k]==null)return false;
        if(ledger[k].warnings>=2)return true;
        return choice(k,4)==3&&k!=3&&k!=5&&!searching(k);
    }
    public boolean completed(int k){return k>=0&&k<8&&stage(k)==4&&!failed(k,4)&&!estranged(k);}
    public int completePartners(){int n=0;for(int k=0;k<8;k++)if(completed(k))n++;return n;}
    /** Older books withheld copies from companions who stayed at a post.
     * Restore those earned before saving. Compact.copy respects discarded
     * manuscripts. This never replays the choice or changes a sealed ending. */
    public boolean restoreCopies(Campaign c){
        int before=c.compact.copies;
        for(int i=0;i<8;i++)if(completed(i))c.compact.copy(i);
        return before!=c.compact.copies;
    }
    /** Old books could leave a signature active behind a closed conversation
     * or record a retirement without its local service. Do not replay rewards. */
    public boolean restoreDepartures(Campaign c){
        boolean changed=tasks.restoreTeacher(this);
        for(int k=0;k<8;k++)if(retired(k)&&c.tales.with(k)){
            c.wagon.alight(k);c.tales.remove(k);appointments&=~(1L<<k);
            c.tales.links[k].revision++;changed=true;
        }
        for(int k=0;k<8;k++)if(retired(k)&&busy(k)&&release(c,k,ledger[k],true)){
            ledger[k].edition++;
            changed=true;
        }
        return changed;
    }
    public boolean retained(int k){
        if(!completed(k))return false;
        return searching(k)||switch(100*k+40+choice(k,4)){case 41,141,241,441,542,544,641->true;default->false;};
    }
    public boolean vanished(int k){return k==2&&estranged(k);}
    public String recent(int k){return CompanionLines.recent(this,k);}
    /** The book reports local conditions. A person met there answers in their own voice. */
    private int reportSite(Campaign c,int k,String text){
        if(k<0||k>=8||vanished(k)||silent(k)||c.tales.with(k))return -1;
        if(text.isEmpty()&&(retired(k)||c.tales.links[k].parted==0))return -1;
        return c.tales.where(k);
    }
    private static String wartime(Campaign c,int site,boolean spoken){
        if(site<0)return "";
        if(c.domain.siege==site||c.domain.besieger(c,site)>=0)return spoken?"外头正打着呢，等这阵过去了再谈。你也当心。":"当地正在交战";
        if(c.war.burned(c,site))return spoken?"屋子烧了，好在人没事。等我收拾妥当再谈。":"当地房屋焚毁，正在修整";
        return "";
    }
    public boolean wartimeReport(Campaign c,int k){
        return !wartime(c,reportSite(c,k,recent(k)),false).isEmpty();
    }
    public String recent(Campaign c,int k){return recent(c,k,true);}
    String recent(Campaign c,int k,boolean spoken){
        String text=recent(k);
        int site=reportSite(c,k,text);
        if(site<0)return text;
        String report=wartime(c,site,spoken);
        if(!report.isEmpty())return report;
        if(k==4&&retained(k)&&!ChapterTasks.heldPass(c))
            return "粥改在雪脂村熬了。九把钥匙都收妥了，一把没少。";
        return text;
    }
    public boolean retired(int k){
        return k>=0&&k<8&&ledger[k]!=null&&(ledger[k].retired||retained(k)||estranged(k));
    }
    boolean luAtRelay(){
        Progress p=ledger[0];
        return p!=null&&p.completed>=1&&(p.completed<2||p.completed==2&&(p.pending==0||p.pending==2)||p.answer(3)==2);
    }
    public static boolean riderKnown(Campaign c){
        int account=c.stories.choice(7,3);
        return c.tales.links[7].outcome==Tales.PUBLIC||(account==1||account==2)&&!c.stories.failed(7,3);
    }
    public boolean sharedGate(){
        return stage(21)>=3&&ledger[21].variants!=null&&(ledger[21].variants[2]&1)!=0;
    }
    private int recruited;
    void joined(int k){if(k>=0&&k<8)recruited|=1<<k;}
    public boolean ever(int k){return k>=0&&k<8&&(hasJoined(k)||stage(k)>0||serving(k));}
    private boolean hasJoined(int k){return (recruited&1<<k)!=0;}
    public boolean serving(int k){return k>=0&&k<8&&!retired(k)&&(appointments&(1L<<k))!=0;}
    public boolean silent(int k){return k==3&&choice(3,4)==2;}
    public boolean partyRole(Campaign c,int k){return serving(k)&&c.tales.with(k);}
    public int retainer(Campaign c){
        int pay=0;
        for(int i=0;i<8;i++)if(partyRole(c,i))pay++;
        return pay;
    }
    private static boolean present(Campaign c,int k){
        return c.tales.with(k)&&c.tales.links[k].phase==Tales.FRIEND;
    }
    static int seat(Campaign c,int k){
        int hero=k-8;
        Party p=lord(c,hero);
        if(p==null)return -1;
        int seat=SEATS[hero];
        if(c.sites.get(seat).faction==p.faction)return seat;
        if(c.here>=0&&c.sites.get(c.here).town&&c.sites.get(c.here).faction==p.faction)return c.here;
        int town=closest(c,p.x,p.y,p.faction,true);
        if(town>=0)return town;
        int home=closest(c,p.x,p.y,p.faction,false);
        if(home>=0)return home;
        if(c.company.town(c))return c.here;
        int inn=-1;double distance=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(!s.town||c.domain.hostile(c.career.realm,s.faction))continue;
            double d=Math.hypot(c.x-s.x,c.y-s.y);
            if(d<distance){inn=i;distance=d;}
        }
        return inn;
    }
    private int contact(Campaign c,int k,Progress p){
        if(k<8&&!present(c,k))return c.tales.goal(k);
        if(p!=null&&p.pending>0)return next(c,k,p);
        if(k<8)return partnerSite(k,stage(k)+1);
        if(k==10&&stage(k)==0&&c.here==4||k==12&&stage(k)==1&&c.here==8||
            k==13&&stage(k)==1&&c.here==16)return c.here;
        Party lord=lord(c,k-8);
        return lord!=null&&Audience.close(c,lord)?-1:courtSite(c,k,stage(k)+1,seat(c,k));
    }
    static String waitTime(int t){
        if(t<=0)return "";
        if(t<PER_HOUR)return (6*t)+" 分钟";
        int h=(t+PER_HOUR-1)/PER_HOUR;
        return h>=24&&h%24==0?(h/24)+" 天":h+" 小时";
    }
    private String gate(Campaign c,int k,Progress p){
        int done=p==null?0:p.completed;
        if(done==size(k))return "此人的往事已记全";
        if(c.encounter>=0||c.domain.siege>=0||c.mission.active())return "先结束眼前的战斗或围城";
        if(k<8){
            if(c.tales.links[k].phase!=Tales.FRIEND)return "先在寻常交谈中办完托付，结为朋友";
            if(!present(c,k))return "先请"+name(k)+"入队，重逢后再续前事";
        }else{
            int hero=k-8;
            if(k==13&&done>=1&&c.compact.absent(c,hero)&&c.compact.detained(hero)==Compact.EXILE){
                int day=c.compact.returnDay(hero);
                return day>0?"乌尔夫流亡中，第 "+day+" 日归林":"乌尔夫流亡中，待他归林";
            }
            // A signed field order survives a lost army, a change of allegiance
            // or exile. Captivity may delay the report, not the operation.
            boolean signed=p!=null&&p.pending>0&&(p.event==FIGHT||p.event==TASK);
            if((!signed||p.event==FIGHT&&done(c,k,p))&&c.compact.absent(c,hero)&&c.compact.detained(hero)==Compact.PRISON)
                return "此人已被俘，待赎还或获释后再访";
            if(!signed){
                Party actor=lord(c,hero);
                if(actor==null)return "尚未找到此人";
                if(c.domain.hostile(c.career.realm,actor.faction)&&!c.compact.decrees.passage(c,actor.faction))
                    return "两国交战，须取得通行权或等候停战";
            }
        }
        if(p!=null&&p.orderPending&&done==1)return "先办结军旅簿里的两道命令";
        if(p!=null&&p.pending>0)return "";
        if(k>=8&&done>0&&c.time-p.last()<6*PER_HOUR)return "等 "+waitTime(6*PER_HOUR-(c.time-p.last()))+" 再来相谈";
        if(k<8){
            int elapsed=done==0?DAYS:c.time-p.last();
            if(done>0&&elapsed<DAYS)return "上次谈完还不到三天，再等 "+waitTime(DAYS-elapsed);
            int required=4*(done+1);
            if(c.tales.links[k].trust<required)return "信任须满 "+required+" 点。并肩作战每三天增加 1 点，同行每七天增加 1 点。";
            if(k==0&&done==0&&wounds==0){
                Aftermath a=c.tales.links[k].aftermath;
                if(a==null||a.injured==0)return "与桑禾一起经历一场有同袍负伤的战斗";
            }
            if(k==0&&done==1&&c.tales.links[0].aftermath!=null&&c.tales.pending(0))
                return "先在寻常交谈里答复桑禾战后的问题";
            if(k==3&&done==0&&wins==0){
                Aftermath a=c.tales.links[3].aftermath;
                if(a==null||!a.won)return "与布岑一起赢下一仗，查看战利品";
            }
        }else{
            int hero=k-8;
            Party actor=lord(c,hero);
            boolean sworn=c.career.realm==actor.faction;
            int need=(done==0?4:done==1?9:14)-(sworn?2:0);
            if(c.audience.bonds[hero].trust<need)return "交情需达 "+need+"，可送军需、并肩作战或前去营救";
            if(!sworn&&c.renown<20&&(p==null||!p.gift)&&c.gold<WarCouncil.S/2)
                return "声望需达 20，或备 "+WarCouncil.S/2+" 银作引荐礼";
        }
        int site=contact(c,k,p);
        if(site>=0&&site!=c.here)return "请到"+c.sites.get(site).name+(k>=8?"相见，或追上对方的军团":"");
        if(c.here>=0&&c.domain.besieger(c,c.here)>=0)return "此地正被围困，等战事过后再会";
        if(k<8&&c.here>=0&&!c.company.friendly(c)&&c.hour()>=6&&c.hour()<19&&
            !c.compact.decrees.passage(c,c.sites.get(c.here).faction))return "两国交战，等夜里再来，或先议和";
        return "";
    }
    private int gift(Campaign c,int k,Progress p){
        if(k<8||p!=null&&p.gift||c.renown>=20)return 0;
        var a=lord(c,k-8);
        return a!=null&&a.faction!=c.career.realm?WarCouncil.S/2:0;
    }
    public boolean ready(Campaign c,int k){
        if(estranged(k))return false;
        if(k==5&&tasks.revisiting(c))return c.here==21;
        if(!known(k)||stage(k)>=size(k))return false;
        Progress p=ledger[k];
        if(p!=null&&p.pending>0&&p.event!=FIGHT&&p.event!=TASK&&!invalid(c,k,p).isEmpty())return true;
        if(k<8&&!present(c,k)||k>=8&&p==null&&c.audience.bonds[k-8].trust<2)return false;
        if(!gate(c,k,p).isEmpty())return false;
        if(taskCode(k)!=0)return ChapterDocket.ready(c,taskCode(k));
        if(p!=null&&p.pending>0&&p.event==FIGHT){
            ChapterResults r=p.current();
            if(r!=null&&r.special())return r.phase!=REPLACE||r.retrySite(c)==c.here;
            if(!invalid(c,k,p).isEmpty())return r==null||r.phase!=RETRY;
            if(r!=null&&!r.cooldown(c).isEmpty())return false;
            if(!field(p))return done(c,k,p)&&(r==null||r.remaining==0||c.load()<c.capacity());
            int site=next(c,k,p);
            return site>=0&&site==c.here&&c.mission.blocked(c).isEmpty();
        }
        return p==null||p.pending==0||done(c,k,p);
    }
    public int urgent(Campaign c){
        int found=-1;long earliest=Long.MAX_VALUE;
        for(int k=0;k<COUNT;k++){
            Progress p=ledger[k];
            if(k<8?!present(c,k):p==null||stage(k)>=3)continue;
            if(!ready(c,k))continue;
            long when=p!=null&&p.pending!=0?p.started:
                (1L<<33)+(p!=null&&p.completed>0?p.last():k<8?(long)c.tales.links[k].day*PER_DAY:0);
            if(when<earliest){earliest=when;found=k;}
        }
        return found;
    }
    public boolean attention(Campaign c){return urgent(c)>=0;}
    public String tracker(Campaign c){
        int k=urgent(c);
        return k<0?"":"按 P 查看"+name(k)+"的《"+ALL[k].chapters()[stage(k)].title()+"》";
    }
    public String status(Campaign c,int k){
        if(!known(k))return "";
        Progress p=ledger[k];
        if(p!=null&&p.record(p.completed)!=null&&p.record(p.completed).stashed())return "封存";
        if(estranged(k))return "决裂";
        if(searching(k))return "外出寻人";
        if(retained(k))return "驻留";
        if(stage(k)>=size(k))return "已结";
        if(k<8&&!present(c,k))return c.tales.links[k].phase==Tales.FRIEND?"等同行":"未结识";
        if(ready(c,k))return "待答";
        if(p!=null&&p.pending>0)return "进行中";
        if(k<8)return stage(k)==0?"待相谈":"待续谈";
        return p==null?"待相见":"待重逢";
    }

    private String[] history(int k,Progress p){
        if(p==null||p.completed==0)return EMPTY;
        var result=new String[p.completed];
        for(int i=0;i<result.length;i++){
            if(i==1&&p.order>0){result[i]="第 "+(p.date[i]/PER_DAY+1)+ " 日，"+orderReply(p);continue;}
            Chapter scene=StoryVariants.chapter(k,i+1,p.variant(i+1));
            Answer a=scene.answers()[p.pick[i]-1];
            boolean lost=(p.failed&(1<<(i+1)))!=0;
            ChapterResults r=p.record(i+1);
            int code=k*100+(i+1)*10+p.pick[i];
            String detail=r!=null&&r.report!=null?r.memory(a.reply(),r.code%10!=p.pick[i]):
                lost?failure(code):a.reply();
            if(tasks.done(code))detail=tasks.memory(code);
            result[i]="第 "+(p.date[i]/PER_DAY+1)+" 日，《"+scene.title()+"》\n"+name(k)+"：“"+scene.speech()+
                "”\n我选了「"+a.label()+"」。\n"+detail;
        }
        return result;
    }
    public String salute(Campaign c,int k){
        if(!known(k))return "";
        Progress p=ledger[k];
        if(k<8){
            if(!c.tales.present(c,k)||vanished(k))return "";
            if(silent(k)||retired(k)||wartimeReport(c,k))return recent(c,k);
            // The date is a campaign tick, not a calendar day. Midnight alone
            // cannot expire a reply, nor can rejoining restart its clock.
            if(p!=null&&p.completed>0&&p.pending==0&&!failed(k,p.completed)&&
                c.time>=p.last()&&c.time-p.last()<PER_DAY)return lastReading(k).spoken();
            return recent(c,k);
        }
        if(c.compact.absent(c,k-8))return "";
        if(p==null||p.completed==0||p.pending>0||failed(k,p.completed))return "";
        Party actor=lord(c,k-8);
        if(actor==null||c.domain.hostile(c.career.realm,actor.faction))return "";
        return speaker(k)==k?lastReading(k).spoken():"";
    }
    /** Written orders, letters and stage directions have no actor. The
     * following chapter can already contain a new, personal greeting. */
    public int replySpeaker(int k,Page page){
        return page==null||page.reading().spoken().isBlank()?-1:speaker(k);
    }
    private int speaker(int k){
        if(!known(k)||vanished(k))return -1;
        Progress p=ledger[k];
        if(k<8||p==null)return k;
        if(k==20&&p.completed==3&&p.answer(3)==4){
            ChapterResults r=p.record(3);
            if(r!=null&&r.code==ChapterBattle.SEAL)return r.speaker();
        }
        return k;
    }
    /** A signature preserves authorship. A live reading additionally requires
     * a speaker here, not just the city named as the next objective. */
    public boolean inPerson(Campaign c,int k,Page page){return inPerson(c,k,page,null);}
    public boolean inPerson(Campaign c,int k,Page page,Campaign signing){
        int actor=replySpeaker(k,page);
        if(actor<0)return false;
        // These speakers are the delegates and the prisoner respectively.
        // Neither depends on the official who owns the entry.
        if(k==5&&tasks.talks())return c.here==21;
        if(k==13&&c.routes.pauseQuestion())return taskCode(k)==TradeRoutes.SAIR;
        if(k<8){
            if(silent(k))return false;
            if(c.tales.present(c,k))return !wartimeReport(c,k);
            // A final answer can send a former companion to a different post.
            // The speaker is still there for the signature, not for later readings.
            return signing!=null&&signing!=c&&signing.seed==c.seed&&signing.here==c.here&&
                    signing.tales.with(k)&&signing.stories.stage(k)==3&&stage(k)==4&&
                    retired(k)&&finishedAt(k,4)>=signing.time;
        }

        int hero=actor-8;
        if(c.naval.sailing()||c.encounter>=0||c.domain.siege>=0||c.mission.active())return false;
        // Abdication removes the column, but the former ruler still has
        // an audience at the appointed court in the succession chapters.
        if(c.compact.absent(c,hero)&&c.compact.detained(hero)!=Compact.RETIRED)return false;
        if(Audience.present(c,hero))return true;
        if(c.here<0||c.domain.besieger(c,c.here)>=0)return false;
        Party a=lord(c,hero);
        if(a==null||c.domain.hostile(c.career.realm,a.faction)&&!c.compact.decrees.passage(c,a.faction))return false;
        // A formal hearing can also take place at the chapter's appointed
        // court, even when the projected column is moving elsewhere.
        Progress p=ledger[k];
        int completed=stage(k);
        if(k==16&&tasks.done(423)&&tasks.questioned==0&&seat(c,k)==c.here)return true;
        boolean recent=p!=null&&completed>0&&c.time-p.last()<6*PER_HOUR;
        if(!busy(k)&&!recent&&completed<size(k))return contact(c,k,p)==c.here;
        if(!busy(k)&&!recent)return false;
        int act=busy(k)?completed+1:completed;
        return courtSite(c,k,act,seat(c,k))==c.here;
    }
    private static String failure(int code){
        String words=CompanionLines.failedReply(code);
        return words.isEmpty()?"未能办成，已记下结果。":words;
    }
    String lastReply(int k){return lastReading(k).full();}
    private Reading lastReading(int k){
        Progress p=ledger[k];
        if(p==null||p.completed<=0)return Reading.voice("");
        int act=p.completed,pick=p.answer(act),code=100*k+act*10+pick;
        if(tasks.done(code))return tasks.reading(code);
        if(act==2&&p.order>0)return Reading.written(orderReply(p));
        int mask=p.variant(act);
        ChapterResults r=p.record(act);
        if(r!=null&&r.report!=null&&r.code%10==pick){
            String line=StoryVariants.chapter(k,act,mask).answers()[pick-1].reply();
            return Reading.voice(r.response(line));
        }
        if(failed(k,act))return Reading.voice(CompanionLines.failedReply(code));
        // Use the context saved at signature, even when the warehouse or
        // the witness's location has changed since the result was recorded.
        String note=CompanionLines.postscript(code,mask);
        if(!note.isEmpty())return new Reading("",ALL[k].chapters()[act-1].answers()[pick-1].reply(),note);
        return Reading.voice(StoryVariants.chapter(k,act,mask).answers()[pick-1].reply());
    }
    private int token(Campaign c,int k,Progress p,int value){
        // A change of renown or allegiance can add an introduction fee without
        // touching the story. Only an offer that disclosed that fee may charge it.
        int edition=p==null?0:p.edition;
        boolean paidEntry=value<REPORT&&gift(c,k,p)>0;
        // The wording and effect can change with a succession while the player is reading.
        int variant=value<REPORT&&stage(k)<size(k)?context(c,k,stage(k)+1):0;
        return seal(800+k,(edition*64+variant)*2+(paidEntry?1:0),value);
    }
    private static final int REPORT=10,REFUND=11,FIGHT_HERE=12;
    int packet(Campaign c,int k,int value){return token(c,k,ledger[k],value);}
    private static String invalid(Campaign c,int k,Progress p){
        int code=number(k,p);
        ChapterResults signed=p.current();
        // Never invalidate a charge already carried out, a receipt, a retry
        // governed by the combat rules or a transfer currently in transit.
        if(signed==null||signed.report==null){
            if(p.office!=0&&p.office!=office(c,k))return "国内局势已变，可重新选择";
            if(k==16&&p.completed==2&&c.fronts.ninth&&(p.variant(3)&3)==0)return "第九仓已开";
            if(k==4&&p.completed==1&&c.fronts.ninth&&(p.variant(2)&3)==0)return "第九仓已开";
            if(code==222&&!c.stories.canTrap(c))return "赛尔已不在林子里";
            if((k==12&&p.completed==2||k==13&&p.completed==1&&p.event!=TASK)&&
               c.compact.estates.sairDelivered()&&(p.variant(p.completed+1)&StoryVariants.FIRST)==0)
                return "赛尔已交赤岭";
        }
        if(p.event!=FIGHT)return cease(c,p);
        if(p.marks!=0||p.routeCount>0&&p.cursor==p.routeCount)return "";
        ChapterResults r=p.current();
        if(r!=null&&!r.waiting())return "";
        return ChapterResults.blocked(c,number(k,p));
    }
    private Page warehouse(Campaign c,int k,Progress p,ChapterResults r,String label,String[] past){
        boolean later=r.stashed();
        String location=c.here==29?"":"请到"+c.sites.get(29).name;
        List<Option> entries=new ArrayList<>();
        if(r.decision!=LOAD)
            entries.add(new Option("分给矿工和村民","旧矿营繁荣增加 10 点，声望增加 5 点。",location,token(c,k,p,SHARE)));
        int portions=r.portions(c);
        entries.add(new Option("装上自己的车","取走 "+portions+" 份面包"+(r.decision==LOAD?"":"，旧矿营繁荣减少 10 点"),
            !location.isEmpty()?location:portions==0?"货位已满":"",token(c,k,p,LOAD)));
        if(!later)entries.add(new Option("暂时封存","封存第九仓，日后可从人物簿处置。","",token(c,k,p,RESERVE)));
        return new Page(ALL[k].title(),label,r.response(""),BookRows.line("第九仓存粮",r.remaining+" 份面包")+"\n"+
            BookRows.line("行囊空位",Math.max(0,c.capacity()-c.load())+" 格"),29,entries.toArray(Option[]::new),past);
    }
    private Page diversion(Campaign c,int k,Progress p,ChapterResults r,String label,String[] past){
        int site=r.retrySite(c);
        String guide="可在"+c.sites.get(site).name+"改选"+(r.credit()?"。已运出一辆，军铁还差一半。":"。");
        List<Option> options=new ArrayList<>();
        var answers=script(c,k,p.completed+1).answers();
        for(int i=1;i<=answers.length;i++)if(i!=p.pending){
            Plan t=plan(c,k,p.completed+1,i);
            String reason=site!=c.here?"请到"+c.sites.get(site).name:t.blocked(c,0);
            options.add(new Option(answers[i-1].label(),t.hint(c,0),reason,token(c,k,p,i)));
        }
        return new Page(ALL[k].title(),label,r.response(""),guide,site,options.toArray(Option[]::new),past);
    }
    static final String LAST_CART="三车粮够石泉村开磨了。剩下那辆停在路边，赶车的还在等你发话。";
    public Page page(Campaign c,int k){
        Page page=chapter(c,k);
        return known(k)&&!estranged(k)?ChapterDocket.follow(c,k,page):page;
    }
    private Page chapter(Campaign c,int k){
        if(!known(k))return new Page("","","","",-1,NONE,EMPTY);
        Line script=ALL[k];Progress p=ledger[k];
        int done=stage(k);
        String[] past=history(k,p);
        if(estranged(k)&&(done<size(k)||p.warnings>=2))
            return new Page(script.title(),"决裂",recent(k),"已辞别，往事和留下的证物仍可查看",-1,NONE,past);
        if(done==size(k)){
            String label=script.chapters()[done-1].title();
            ChapterResults r=p.record(done);
            if(r!=null&&r.stashed())return warehouse(c,k,p,r,"终章《"+label+"》",past);
            String guide=retained(k)?status(c,k)+"（"+Folio.site(c,c.tales.where(k))+"）":retired(k)?"已辞别，往事和留下的证物仍可查看":"已记入往事";
            if(r!=null&&r.report!=null)guide+="\n"+r.details();
            String facts=tasks.details(100*k+done*10+p.answer(done));
            if(!facts.isEmpty())guide+="\n"+facts;
            return new Page(script.title(),"终章《"+label+"》",lastReading(k),
                guide,retained(k)?c.tales.where(k):-1,NONE,past);
        }
        Chapter scene=script(c,k,done+1);
        String label="其"+ORDINAL[done]+"《"+scene.title()+"》";
        String block=gate(c,k,p);
        int site=contact(c,k,p);
        if(p!=null&&p.pending>0){
            if(p.event==TASK)return ChapterDocket.pending(c,k,script.title(),label,block,past);
            ChapterResults r=p.current();
            if(r!=null&&r.phase==STOREHOUSE)return warehouse(c,k,p,r,label,past);
            if(r!=null&&r.phase==REPLACE)return diversion(c,k,p,r,label,past);
            if(r!=null&&r.phase==CART)return new Page(script.title(),label,
                Reading.written(LAST_CART),"磨坊湾的第 4 辆粮车（共 4 辆）",-1,new Option[]{
                    new Option("放走","磨坊湾繁荣不变","",token(c,k,p,RELEASE)),
                    new Option("夺走","获得 1 份面包，磨坊湾繁荣减少 5 点。",c.load()>=c.capacity()?"货位已满":"",token(c,k,p,TAKE_CART))},past);
            String changed=invalid(c,k,p);
            if(!changed.isEmpty()){
                boolean trial=r!=null&&r.phase==RETRY;
                int refund=r==null?p.introduction+p.advance:r.deposit;
                return new Page(script.title(),label,trial?r.response(""):"",changed,site,trial?NONE:new Option[]{
                    new Option("解除约定",refund>0?"退回 "+refund+" 银":"重新选择本章答复","",
                        token(c,k,p,CANCEL))},past);
            }
            String target=progress(c,k,p);
            String disabled=!block.isEmpty()?block:done(c,k,p)?"":target;
            var answer=scene.answers()[p.pending-1];
            String hint=answer.label();
            String speech=r!=null&&r.phase==RETRY?r.response(""):
                !answer.undertaking().isEmpty()?answer.undertaking():
                p.event==FIGHT&&early(number(k,p))?answer.reply():"";
            if(field(p)){
                String lock=!block.isEmpty()?block:site<0||site!=c.here?target:c.mission.blocked(c);
                if(r!=null&&r.phase==RETRY){
                    String wait=r.cooldown(c);
                    if(!wait.isEmpty()){target+="\n"+wait;if(lock.isEmpty())lock=wait;}
                    if(!r.statement().isEmpty())target+="\n"+r.statement();
                }
                String cost=terms(c,number(k,p));
                return new Page(script.title(),label,speech,hint+"\n"+target,site,new Option[]{
                    new Option("战前确认","有倒地和负伤风险。"+cost,lock,token(c,k,p,FIGHT_HERE))},past);
            }
            if(r!=null&&r.phase==DELIVER){
                target+="\n"+r.details();
                if(r.remaining>0&&c.load()>=c.capacity()){
                    target+="\n领取铁锭须空出 1 格";
                    if(disabled.isEmpty())disabled="货位已满";
                }
            }
            String call=failed(k,done+1)?"记下结果":"向"+name(k)+"复命";
            return new Page(script.title(),label,speech,hint+"\n"+target,site,new Option[]{
                new Option(call,"先前已付的银钱与物资不会重复扣除",disabled,token(c,k,p,REPORT))},past);
        }
        if(!block.isEmpty()){
            Reading speech=done>0&&p!=null&&c.time-p.last()<(k<8?DAYS:6*PER_HOUR)?lastReading(k):Reading.voice("");
            int prior=done==0?0:100*k+done*10+p.answer(done);
            if(!speech.full().isEmpty()||tasks.done(prior)&&c.time-p.last()<(k<8?DAYS:6*PER_HOUR)){
                ChapterResults r=p.record(done);
                String after=r!=null&&r.report!=null?r.details()+"\n":"";
                if(tasks.done(prior))after+=tasks.details(prior)+"\n";
                return new Page(script.title(),script.chapters()[done-1].title()+"（回应）",
                    speech,after+"下回《"+scene.title()+"》\n"+block,site,NONE,past);
            }
            return new Page(script.title(),label,speech,block,site,NONE,past);
        }
        int fee=gift(c,k,p);
        List<Option> options=new ArrayList<>();
        for(int i=1;i<=scene.answers().length;i++){
            if(k==13&&done==1&&
               !c.compact.estates.sairDelivered()&&choice(12,3)==2&&i!=3)continue;
            Answer a=scene.answers()[i-1];
            Plan task=plan(c,k,done+1,i);
            String locked=task.blocked(c,fee);
            String hint=task.hint(c,fee);
            if(task.event==FIGHT){
                int code=k*100+(done+1)*10+i;
                String reason=ChapterResults.blocked(c,code);
                if(!reason.isEmpty()&&task.condition.isEmpty())locked=reason;
                hint+="\n"+terms(c,code);
            }
            if(StoryVariants.publicChoice(100*k+(done+1)*10+i))hint+="\n证物已齐时，将一并公开对证。";
            options.add(new Option(a.label(),hint,locked,token(c,k,p,i)));
        }
        boolean concession=k<8&&done==2&&c.tales.links[k].outcome==Tales.SELL&&p!=null&&p.returned==0;
        if(concession&&k!=1){
            int refund=k==6?0:85;
            String title=k==6?"公开全部刻度":"退还旧案所得";
            options.add(new Option(title,(refund==0?"公开测水记录":"归还 "+refund+" 银")+
                "，本章可据此取得原证。仍须选择证物的去向",missing(c,refund),token(c,k,p,REFUND)));
        }
        String lead=scene.objective();
        if(k>=8&&c.domain.lands(c,c.compact.decrees.effective((k-8)/2))==0)lead="流亡至"+c.sites.get(c.here<0?SEATS[k-8]:c.here).name;
        if(fee>0)lead+=(lead.isEmpty()?"":"\n")+"引荐礼 "+fee+" 银";
        return new Page(script.title(),label,scene.speech(),lead,site,options.toArray(Option[]::new),past);
    }
    private boolean release(Campaign c,int k,Progress p,boolean departing){
        if(p.event==TASK){
            int code=number(k,p);
            if(!tasks.abandon(code,departing))return false;
            if(code==123)c.gold+=ChapterTasks.FEE;
        }
        ChapterResults r=p.current();
        if(r!=null){
            if(r.deposit>0){c.gold+=r.deposit;p.gift=false;}
            p.reports[p.completed]=null;
        }else{
            c.gold+=p.introduction+p.advance;
            if(p.introduction>0)p.gift=false;
        }
        p.office=p.advance=0;
        p.failed&=~(1<<(p.completed+1));
        p.remember(p.completed+1,0);
        p.pending=p.event=p.started=p.cursor=p.ticks=p.marks=p.routeCount=p.wait=p.introduction=0;
        p.origin=p.hold=p.deadline=p.lastNight=-1;p.visited=p.losses=0;
        onDuty&=~(1<<k);
        return true;
    }
    public void choose(Campaign c,int k,int packet){
        if(!known(k)||packet<0||c.encounter>=0||c.domain.siege>=0||c.mission.active())return;
        Progress p=ledger[k];int action=packet&31;
        if(packet!=token(c,k,p,action))return;
        Page sheet=page(c,k);
        Option selected=null;
        for(Option o:sheet.options())if(o.packet()==packet){selected=o;break;}
        if(selected==null)return;
        if(!selected.available()){c.message=selected.blocked();return;}
        if(action==FIGHT_HERE&&(sheet.place()<0||c.here!=sheet.place()))return;
        if(p==null)ledger[k]=p=new Progress();
        p.edition++;
        if(action>=ChapterDocket.ENTER){ChapterDocket.choose(c,k,action);return;}
        ChapterResults r=p.current();
        if(action==CANCEL){
            if(release(c,k,p,false))c.note(RanksTalk.plus(name(k),selected.label()));
            return;
        }
        if(action==RELEASE||action==TAKE_CART){
            r.cart(c,action);
            if(p.cursor>=p.routeCount)resolve(c,k,p);
            else{
                StoryWork.arrive(c,k,p);
                c.note(RanksTalk.plus(name(k),RanksTalk.plus(r.details(),progress(c,k,p))));
            }
            return;
        }
        if(action==SHARE||action==LOAD||action==RESERVE){
            if(r==null)r=p.record(p.completed);
            r.warehouse(c,action);
            if(p.pending>0)resolve(c,k,p);
            else{
                c.note(RanksTalk.plus(name(k),r.details()+"\n剩下 "+r.remaining+" 份面包"));
                c.chronicle.choice(c,0,name(k)+"《第九仓》",selected.hint(),selected.label());
            }
            return;
        }
        if(action==REFUND){
            if(k!=6)c.gold-=85;
            p.returned=1;c.note(RanksTalk.plus(name(k),selected.label()));return;
        }
        if(action==REPORT){
            if(r!=null&&r.code==ChapterBattle.IRON&&r.remaining==1){c.cargo[5]++;r.remaining=0;}
            resolve(c,k,p);return;
        }
        if(action==FIGHT_HERE){
            c.mission.begin(c,k==2?FieldMission.AMBUSH:FieldMission.ESCORT,k,sheet.place());return;
        }
        int fee=r!=null&&r.phase==REPLACE||taskCode(k)==1013&&tasks.sailorRetry>0?0:gift(c,k,p);
        if(fee>0){c.gold-=fee;p.gift=true;}
        Plan task=plan(c,k,p.completed+1,action);
        if(r!=null&&r.phase==REPLACE)r.phase=CLOSED;
        p.remember(p.completed+1,context(c,k,p.completed+1));
        p.office=k>=8&&p.completed==2?office(c,k):0;
        p.introduction=task.event!=FIGHT&&(task.event==WIN||task.event==TAKE||p.office!=0||
            k==13&&p.completed==1&&task.event!=TASK)?fee:0;
        p.advance=p.office!=0&&task.event!=FIGHT?task.price:0;
        task.pay(c);
        p.pending=action;p.started=c.time;p.origin=c.here;
        p.cursor=p.ticks=p.marks=p.losses=0;p.lastNight=-1;p.visited=0;
        prepare(c,k,p,task);
        if(task.event==TASK){
            int code=number(k,p);
            onDuty|=1<<k;
            tasks.sign(c,code);
            if(tasks.done(code)){resolve(c,k,p);return;}
            c.note(RanksTalk.plus(name(k)+"  "+selected.label(),ChapterDocket.goal(c,code)));
            return;
        }
        if(task.event==FIGHT)p.sign(k,fee);
        if(task.event!=0||task.wait>0||task.route.length>0){
            onDuty|=1<<k;
            c.note(RanksTalk.plus(name(k)+"  "+selected.label(),progress(c,k,p)));
        }else resolve(c,k,p);
    }

    private void resolve(Campaign c,int k,Progress p){
        if(p.pending<=0||p.completed>=size(k))return;
        int choice=p.pending,act=p.completed+1,code=number(k,p);
        boolean expedition=tasks.done(code);
        Chapter scene=script(c,k,act);Answer answer=scene.answers()[choice-1];
        boolean failed=failed(k,act);
        if(!c.compact.estates.sairDelivered()&&!(code==1323&&(p.variant(2)&StoryVariants.SECOND)!=0))
            tasks.custody(code,failed);
        ChapterResults r=p.current();
        if(r!=null)r.phase=CLOSED;
        p.pick[p.completed]=choice;p.date[p.completed]=c.time;p.completed++;
        p.edition++;p.pending=p.office=p.advance=p.introduction=0;p.started=p.cursor=p.ticks=p.marks=0;p.origin=p.lastNight=-1;p.visited=0;
        onDuty&=~(1<<k);
        if(k<8){
            if(!failed&&!expedition)PartnerActs.finish(c,k,act,choice,p);
            tasks.after(c,code);
            if(act==4){
                if(completed(k))c.compact.copy(k);
                if((silent(k)||retired(k))&&c.tales.pending(k))c.tales.links[k].aftermath=null;
            }
            c.tales.links[k].revision++;
        }else{
            int hero=k-8;
            if((k==13&&act==2&&(!failed||expedition)||k==12&&act==3&&!failed&&choice<3)&&ledger[2]!=null&&ledger[2].record(2)!=null)
                ledger[2].record(2).captive=false;
            c.compact.change(hero,act,choice);
            if(!failed&&!expedition)CourtActs.finish(c,hero,act,choice,p);
            if(!failed&&StoryVariants.publicChoice(code))c.compact.publish(c,front(hero/2));
            if(act==(ruler(k)?2:3)&&!failed)c.compact.copy(hero/2);
            if(act==1&&p.order!=0)insertOrder(c,k,p);
            c.audience.bonds[hero].revision++;
        }
        if(!failed&&(k==6&&act>=3||k==21&&act==3))c.fronts.gateChoice(c);
        // The election, unit transfer and other consequences have now taken
        // effect. Use this signed answer for the toast, the chronicle and recall.
        if(k>=8&&StoryVariants.has(p.variant(act),StoryVariants.SETTLED))
            answer=StoryVariants.chapter(k,act,p.variant(act)).answers()[choice-1];
        String result=r!=null&&r.report!=null?r.credited(r.response(answer.reply())):failed?failure(code):answer.reply();
        if(expedition)result=tasks.memory(code);
        String chapter=name(k)+"《"+scene.title()+"》";
        c.note(RanksTalk.plus(chapter,result));
        c.chronicle.choice(c,0,chapter,r!=null&&r.report!=null?r.memory(answer.reply(),false):result,answer.label());
        c.career.promote(c);c.career.offer(c);
    }

    int timed(Campaign c){
        for(int k=0;k<COUNT;k++){
            var p=ledger[k];
            if(p!=null&&p.pending>0&&p.deadline>=c.time&&p.cursor<p.routeCount)return k;
        }
        return -1;
    }
    public boolean refunded(int k){return known(k)&&ledger[k]!=null&&ledger[k].returned!=0;}
    public boolean busy(int k){return known(k)&&ledger[k]!=null&&ledger[k].pending>0;}
    public void tick(Campaign c){
        tasks.tick(c);
        if(c.tales.seats()>0)for(int k=0;k<8;k++)if(present(c,k))c.wagon.journey(c,k,shared[k],false);
        handover(c);
        int active=onDuty;
        while(active!=0){
            int k=Integer.numberOfTrailingZeros(active);active&=active-1;
            if(k<8&&!present(c,k)){
                if(ledger[k].event==NIGHTS)StoryWork.missedWatch(c,ledger[k]);
                continue;
            }
            StoryWork.tick(c,k,ledger[k]);
        }
        footStamp=mountStamp=-2;
    }
    public void arrive(Campaign c){
        handover(c);
        for(int active=onDuty;active!=0;active&=active-1){
            int k=Integer.numberOfTrailingZeros(active);
            if(k>=8||present(c,k))StoryWork.arrive(c,k,ledger[k]);
        }
        c.roll.arrived(c);
    }
    void day(Campaign c){
        for(int k=0;k<8;k++)if(present(c,k)){
            if(partyRole(c,k)&&k==0)c.morale=Math.min(100,c.morale+1);
            if(c.tales.links[k].trust<2)depart(c,k,false);
            else c.wagon.journey(c,k,shared[k],true);
        }
        tasks.day(c);
        var frost=c.war.nations[c.compact.decrees.effective(4)];
        if(!tasks.keys()&&choice(4,4)==1&&frost.food<30)frost.food+=1;
    }
    public void warn(Campaign c,int id){
        if(id<0||id>=8||id==3||!present(c,id)||retired(id))return;
        Progress p=ledger[id];
        if(p==null)ledger[id]=p=new Progress();
        boolean leaving=++p.warnings>=2;p.edition++;
        String quote=CompanionLines.warning(id,leaving);
        if(leaving){
            depart(c,id,true);
            if(c.tales.pending(id))c.tales.links[id].aftermath=null;
        }
        String title=name(id)+(leaving?"已离队":"再遇到这种事就会离队");
        c.note(RanksTalk.plus(title,quote));
        c.chronicle.add(c,0,title,quote);
    }
    void depart(Campaign c,int k,boolean permanent){
        Progress p=ledger[k];
        if(p!=null){
            if(permanent&&p.pending>0)release(c,k,p,true);
            p.retired|=permanent;p.edition++;
        }
        appointments&=~(1L<<k);
        var link=c.tales.links[k];
        if(present(c,k)){
            c.wagon.alight(k);c.tales.remove(k);
            link.site=c.here<0?Roadfolk.ALL[k].home():c.here;link.revision++;
            if(permanent)c.wagon.departure(c,k,estranged(k));
            c.note(name(k)+"已离队");
        }
    }
    void appoint(int k){appointments|=1L<<k;}
    void recruited(Campaign c,int count){
        if(count>0&&choice(7,4)==1&&c.here>=0&&c.sites.get(c.here).faction==c.compact.decrees.effective(7))
            c.xp+=count*2;
    }
    void pardoned(Campaign c){
        if(c.tales.with(5)&&c.tales.links[5].trust<20)c.tales.links[5].trust++;
    }
    void trade(Campaign c,int good,int n,int total,boolean buying){
        if(buying&&good==0)c.career.roads.bought(c,n);
        if(buying||good!=0||c.here<0)return;
        var place=c.sites.get(c.here);
        if(place.faction>=0&&place.faction<=CROWN&&c.war.nations[place.faction].food<20&&total>n*5){
            warn(c,4);
            if(c.compact.congress.famine(c))c.compact.profit++;
        }
    }
    private void sharedDay(Campaign c,int mate){
        if(shared[mate]!=0&&c.time-shared[mate]<DAYS)return;
        shared[mate]=Math.max(1,c.time);
        var link=c.tales.links[mate];
        link.trust=Math.min(20,link.trust+1);link.revision++;
    }
    void navalTrust(Campaign c){
        for(int mate=0;mate<8;mate++)if(present(c,mate))sharedDay(c,mate);
    }
    void battle(Campaign c,Party foe,boolean won,int chief,int defended,FieldDeeds deeds,int dead,int injured){
        for(int mate=0;mate<8;mate++)if(present(c,mate)){
            if(mate==0&&injured>0)wounds++;
            if(mate==3&&won)wins++;
            sharedDay(c,mate);
        }
        if(firstStrike>0)firstStrike--;
        if(won&&chief>=0&&chief<16)lastSupport[chief]=c.day();
        for(int active=onDuty;active!=0;active&=active-1){
            int k=Integer.numberOfTrailingZeros(active);
            if(k<8&&!present(c,k))continue;
            Progress p=ledger[k];
            if(p.event==WIN&&won&&foe.faction==c.compact.decrees.effective(3)&&cease(c,p).isEmpty())p.marks=1;
            if(!won&&p.routeCount>0&&p.cursor<p.routeCount){
                p.losses++;
                if(k==0&&p.completed==2&&p.pending==1||k==23&&p.completed==1&&p.losses>=2)
                    p.failed|=1<<(p.completed+1);
            }
        }
    }
    void operation(Campaign c,int k,int outcome){
        if(!c.mission.active()||c.mission.action!=k)return;
        ChapterBattle b=c.mission.chapter;
        if(b!=null&&ChapterTasks.field(b.code)){
            if(b.code!=taskCode(k)&&!(b.code==1412&&k==14&&tasks.done(1412)))return;
            if(tasks.receipt(c,b,outcome))taskFinished(c,b.code,false);
            else ledger[k].edition++;
            return;
        }
        if(!busy(k))return;
        Progress p=ledger[k];
        if(!field(p))return;
        if(c.mission.chapter!=null){
            if(number(k,p)!=c.mission.chapter.code)return;
            ChapterResults r=p.current();
            if(r==null)r=p.sign(k,0);
            if(!r.settle(c,outcome))return;
            p.edition++;
            if(r.phase==RETRY||r.phase==REPLACE){
                c.note(RanksTalk.plus(name(k),r.response("")));
                c.chronicle.result(c,0,name(k)+"《"+r.report.title()+"》（未完成）",r.response(""),r.details());
                return;
            }
            p.marks=1;
            if(r.phase==STOREHOUSE||r.phase==CART){
                c.note(RanksTalk.plus("按 P 查看"+name(k)+"的经历",r.details()));return;
            }
            if(r.phase==DELIVER&&p.cursor<p.routeCount){
                StoryWork.arrive(c,k,p);
                c.note(RanksTalk.plus(name(k),RanksTalk.plus(r.details(),progress(c,k,p))));return;
            }
            outcome=r.outcome;
        }
        // Legacy saves can be in the old unnamed encounter. They have no
        // vehicle, testimony or gate data, so never invent a second fight.
        p.marks=1;
        if(outcome!=FieldMission.SUCCESS)p.failed|=1<<(p.completed+1);
        if(k==2&&p.completed==1&&p.pending==2){
            if(outcome!=FieldMission.SUCCESS)p.losses++;
        }
        if(outcome==FieldMission.SUCCESS&&p.cursor<p.routeCount){
            p.edition++;
            c.note(RanksTalk.plus(name(k),progress(c,k,p)));
            return;
        }
        resolve(c,k,p);
    }
    public boolean valid(Campaign c){
        if(ledger==null||ledger.length!=COUNT||shared==null||shared.length!=8||lastSupport==null||
            lastSupport.length!=16||wounds<0||wins<0||onDuty<0||(onDuty>>>COUNT)!=0||
            (appointments&~255L)!=0||tasks==null)return false;
        for(int k=0;k<COUNT;k++){
            Progress p=ledger[k];
            if(((onDuty&(1<<k))!=0)!=(p!=null&&p.pending>0))return false;
            if(p==null)continue;
            if(p.order<0||p.order>3||p.completed<0||p.completed>size(k)||p.pick==null||p.date==null||p.date.length!=4||
               p.pick.length!=4||p.pending<0||p.warnings<0||p.warnings>2||p.edition<0||
               p.started<0||p.started>c.time||p.origin< -1||p.origin>=c.sites.size()||
               !Double.isFinite(p.trailX)||!Double.isFinite(p.trailY)||
               p.wait<0||p.ticks<0||p.ticks>p.wait||p.routeCount<0||p.routeCount>8||p.cursor<0||
               p.cursor>p.routeCount||p.hold< -2||p.hold>=48||p.event<0||p.event>TASK)return false;
            if(p.event==TASK&&p.pending>0&&!tasks.signed(number(k,p)))return false;
            if(p.reports!=null&&p.reports.length!=4||p.variants!=null&&p.variants.length!=4||
               p.office<0||p.office>1024||p.office>0&&(p.pending<=0||k<8||p.completed!=2)||
               p.advance<0||p.advance>30*WarCouncil.S||p.advance>0&&p.office==0||
               p.introduction!=0&&(p.introduction!=WarCouncil.S/2||!p.gift||p.pending==0))return false;
            for(int i=0;i<4;i++){
                int mask=p.variant(i+1);
                if(mask<0||mask>=64)return false;
                if(StoryVariants.has(mask,StoryVariants.SETTLED)&&(i>=p.completed||failed(k,i+1)||
                        i==1&&p.order!=0||!StoryVariants.canSettle(k,i+1,p.pick[i],mask)))return false;
                ChapterResults r=p.record(i+1);
                if(r!=null){
                    if(!r.valid(k,i+1)||i>p.completed||r.serial>c.mission.serial)return false;
                    if(i<p.completed&&r.phase!=CLOSED||i==p.completed&&
                        (p.pending==0||r.phase!=CLOSED&&p.current()!=r))return false;
                }
                if(i<p.completed){
                    if(p.pick[i]<=0||p.pick[i]>ALL[k].chapters()[i].answers().length||
                        p.date[i]<0||p.date[i]>c.time||i>0&&p.date[i]<p.date[i-1])return false;
                }else if(p.pick[i]!=0||p.date[i]!=0)return false;
            }
            if(p.pending>0&&(p.completed==size(k)||p.pending>ALL[k].chapters()[p.completed].answers().length))return false;
        }
        return tasks.valid(c);
    }
}
