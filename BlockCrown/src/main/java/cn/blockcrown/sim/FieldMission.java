package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;

/**
 * A live operation occupies the same encounter slot in the map and field. Its opponent is
 * appended, never put in place of a patrol or a realm army. No generic victory rewards.
 * The client can only enter or withdraw. Outcome and objective progress come from Battle.
 */
public final class FieldMission {
    public static final int TIMBER=1,RESCUE=2,BELL=3,LION=4,FORD=5,PINCER=6,WATER=7,
        GATEHOUSE=8,HUNT=9,REARGUARD=10,AMBUSH=11,ESCORT=12,NAVAL=13;
    public static final int WITHDRAW=-2,INJURY=-1,FAILURE=0,PARTIAL=1,SUCCESS=2;
    private static final int OPERATION=6;
    private static final String[] NAMES={"","第二把火（木场）","第二把火（救人）","无声的警钟","老狮出城（随军）",
        "老狮出城（守渡）","老狮出城（合击）","赭岩断水（送水）","赭岩断水（夺闸）","大角会猎","空位（断后）","带路钱（设伏）","护送","海战（海寇截航）"};
    private static final String[] GOALS={"","五分钟内控制三处油堆","四分钟内带出至少八名驿民","三分钟内叫醒至少七户",
        "留在会战中，支援格兰军团","固守渡口旗五分钟","和格兰军团合击","天亮前送到至少两批水",
        "六分钟内守住闸室九十秒并转动绞盘","骑射、角力、对刀，三场两胜","掩护全队后撤","击退伏兵","保护随行人员","击沉敌船或接舷歼敌"};
    public int type,action,site=-1,slot=-1,serial;
    private boolean recast;
    public ChapterBattle chapter;
    private int hurtUntil,surfUntil;
    public boolean cold(Campaign c){return surfUntil>c.time;}
    // Absent in earlier saves. Never infer a second force from a title or
    // from the current location of an army which may not have been there.
    FrontCrossing.Contact contact;
    public boolean active(){return type>0;}
    // These pages always reopen the chapter, not the actor's ordinary services.
    private static final int CHAPTER_PAGE=400;
    public int returnPage(){
        if(type==NAVAL)return 0;
        return (type==AMBUSH||type==ESCORT)&&Stories.known(action)?CHAPTER_PAGE+action:11;
    }
    public static int chapterKey(int page){
        int k=page-CHAPTER_PAGE;
        return Stories.known(k)?k:-1;
    }
    public String title(){
        if(type==NAVAL&&action==Naval.PATROL)return "海战（巡缉海寇）";
        if(type==NAVAL&&action==Naval.PASSAGE)return "商船遇袭";
        return chapter==null?type==BELL&&recast?"警钟":NAMES[type]:chapter.title();
    }
    public String goal(){
        if(type==NAVAL&&(action==Naval.CONVOY||action==Naval.PASSAGE))return "保住商船，击沉敌船或接舷歼敌";
        return chapter==null?GOALS[type]:chapter.goal();
    }
    public int seconds(){return switch(type){
        case NAVAL->NavalDuel.LIMIT/20;
        case TIMBER,FORD->300;
        case RESCUE->240;
        case BELL->180;
        case GATEHOUSE->360;
        default->0;
    };}
    public int allowed(Campaign c){
        if(type==NAVAL)return c.naval.fleet.aboard(c);
        if(chapter!=null)return chapter.own;
        if(type==HUNT||type==WATER||type==BELL||type==RESCUE)return 0;
        if(type>=REARGUARD)return c.count();
        return detachment(c);
    }
    static int detachment(Campaign c){
        return switch(c.career.rank){
            case 0,1,2->0;case 3->Math.min(12,c.count());default->Math.min(40,c.count());
        };
    }
    public int escorts(){return chapter!=null&&chapter.code==ChapterBattle.SHIP?20:contact==null?0:contact.army;}
    /** Single source for the encounter token, map banner and live field.
     * Resolve from the historical side again on reload instead of trusting
     * a disposable party created by an older version of the campaign. */
    public int opposition(Campaign c){
        if(type==NAVAL)return -1;
        var realm=c.compact.decrees;
        if(chapter!=null){
            if(chapter.code==ChapterBattle.SHIP)return realm.effective(c.routes.raider());
            if(chapter.code==ChapterBattle.LEDGER||chapter.code==ChapterBattle.LOFT||chapter.code==ChapterBattle.BELLTOWER)
                return c.sites.get(site).faction;
            return chapter.side(c);
        }
        if(contact!=null)return watch()?c.sites.get(site).faction:opponent(c).faction;
        if(type==AMBUSH)return SecondCrises.opposition(c,action,site);
        return realm.effective(switch(type){
            case TIMBER,RESCUE->c.career.realm==realm.effective(2)?0:2;
            case BELL,LION,FORD,PINCER->1;
            case WATER,GATEHOUSE->6;
            case HUNT->7;
            default->-1;
        });
    }
    public int escortSide(Campaign c){
        return c.compact.decrees.effective(chapter!=null&&chapter.code==ChapterBattle.SHIP?1:3);
    }
    public Party opponent(Campaign c){
        return contact==null||contact.enemy<0?null:c.parties.get(contact.enemy);
    }
    public boolean watch(){return contact!=null&&contact.enemy<0;}
    public int role(Campaign c,int index,int otherwise){
        if(contact==null)return otherwise;
        if(!watch()){
            Party p=opponent(c);
            return p.kind==Dominion.NOBLE&&index==0?3:index%5==4?2:1;
        }
        int[] watch=c.sites.get(site).watch;
        for(int i=0;i<watch.length;i++){
            if(index<watch[i])return i;
            index-=watch[i];
        }
        return otherwise;
    }
    public boolean convalescent(Campaign c){return hurtUntil>c.time;}
    public String blocked(Campaign c){
        if(active()||c.encounter>=0||c.domain.siege>=0)return "先结束眼前的战斗";
        return convalescent(c)?"伤退休养中，暂不能亲战":"";
    }
    public int initial(Campaign c){
        return switch(type){
            case TIMBER->c.tales.with(2)?1:0;
            case RESCUE->c.tales.with(0)?2:0;
            case BELL->site!=15?0:c.stories.choice(3,4)==1&&!c.stories.failed(3,4)?5:
                c.tales.links[3].outcome==Tales.PUBLIC?3:0;
            default->0;
        };
    }
    public int forecast(Campaign c){
        if(type==NAVAL)return c.naval.opposition(c);
        if(chapter!=null)return chapter.foes;
        if(contact!=null)return contact.defenders;
        int n=1+allowed(c);
        return switch(type){
            case TIMBER->Math.min(30,Math.max(6,(n*11+9)/10));
            case RESCUE,BELL,WATER->3;
            case HUNT->1;
            case GATEHOUSE->Math.min(16,Math.max(8,(n*12+9)/10));
            case REARGUARD->Math.max(3,(n*3+4)/5);
            case AMBUSH,ESCORT->Math.max(3,Math.min(14,n));
            default->Math.min(32,Math.max(9,n+3));
        };
    }
    boolean beginCrossing(Campaign c,int kind,int branch,int where,FrontCrossing.Contact line){
        if(!blocked(c).isEmpty())return false;
        contact=line;
        if(begin(c,kind,branch,where))return true;
        contact=null;
        return false;
    }
    public boolean begin(Campaign c,int kind,int branch,int where){
        if(kind<1||kind>=NAMES.length||where<0||where>=c.sites.size()||branch<0||!blocked(c).isEmpty())return false;
        if(kind==NAVAL&&!c.naval.ready(branch,where))return false;
        if((kind==AMBUSH||kind==ESCORT)&&Stories.known(branch)){
            int code=c.stories.engagement(c,branch);
            if(!ChapterBattle.blocked(c,code).isEmpty())return false;
            chapter=ChapterBattle.create(c,code,c.stories.testimony());
        }
        type=kind;action=branch;site=where;serial++;
        if(kind==NAVAL)c.naval.calls.quiet();
        recast=type==BELL&&initial(c)==5;
        Party p=new Party();
        p.name=title();p.kind=OPERATION;p.origin=where;p.count=forecast(c);p.purse=0;
        p.faction=opposition(c);
        p.x=c.x;p.y=c.y;
        c.halt();c.clearRoute();
        slot=c.parties.size();c.parties.add(p);c.encounter=slot;
        c.note(RanksTalk.plus(title(),goal()));
        return true;
    }
    public void confirmation(Campaign c,String op,int ticket,int kind){
        if(!active()||ticket!=serial)return;
        if(type==NAVAL&&"hail".equals(op)){
            if(!valid(c)||!c.naval.calls.answer(c,kind))return;
            // Only the temporary operation is consumed. The actual raider,
            // pending delivery, escrow, cargo and voyage continue unchanged.
            c.parties.remove(slot);c.encounter=-1;c.halt();
            slot=site=-1;action=type=0;contact=null;chapter=null;recast=false;
            c.paused=false;
            return;
        }
        if(kind!=type||!valid(c))return;
        if(chapter==null){
            if("withdraw".equals(op))settle(c,WITHDRAW,0,false,null,0);
            return;
        }
        if("postpone".equals(op)){
            // Remove only the disposable encounter. The signed task, price and
            // existing campaign clock stay exactly as they were on confirmation.
            c.parties.remove(slot);c.encounter=-1;c.halt();
            c.message=chapter.title()+"，暂不出战";
            slot=site=-1;action=type=0;contact=null;chapter=null;recast=false;
        }else if("direct".equals(op)&&chapter.mayCommand()&&!convalescent(c)&&
                ChapterBattle.blocked(c,chapter.code).isEmpty())chapter.direct(c);
    }
    public int result(int progress){
        return switch(type){
            case TIMBER->progress>=3?SUCCESS:progress==2?PARTIAL:FAILURE;
            case RESCUE->progress>=8?SUCCESS:progress>=1?PARTIAL:FAILURE;
            case BELL->progress>=7?SUCCESS:progress>=4?PARTIAL:FAILURE;
            case WATER,HUNT->progress>=2?SUCCESS:FAILURE;
            default->progress>=1?SUCCESS:FAILURE;
        };
    }
    public void settle(Campaign c,int outcome,int progress,boolean exposed,int[] losses,int cohortDown){
        settle(c,outcome,progress,exposed,losses,cohortDown,-1,null);
    }
    public void settle(Campaign c,int outcome,int progress,boolean exposed,int[] losses,int cohortDown,
                       int auxiliaries,int[] opponents){
        settle(c,outcome,progress,exposed,losses,cohortDown,auxiliaries,opponents,null);
    }
    public void settle(Campaign c,int outcome,int progress,boolean exposed,int[] losses,int cohortDown,
                       int auxiliaries,int[] opponents,int[] stranded){
        if(!active()||slot!=c.encounter||!valid(c)||outcome<WITHDRAW||outcome>SUCCESS)return;
        if(outcome==INJURY&&chapter!=null&&chapter.errand())outcome=FAILURE;
        if(outcome==INJURY){
            hurtUntil=c.time+3*PER_DAY;
            c.career.wounds=Math.max(c.career.wounds,3);
        }
        int before=c.count();
        boolean naval=type==NAVAL;
        // A confirmed withdrawal before entering the ship has no deployed
        // roster or casualty roll. Do not consume a field report for it.
        boolean sailed=naval&&auxiliaries>=0;
        int diversion=sailed?c.naval.reliefHours(c):0;
        int aboard=sailed?NavalCalls.manifest(c):0;
        int foes=sailed?c.parties.get(slot).count:0;
        var watch=sailed?c.roster.deployment():null;
        int wounded=watch==null?0:c.company.injured(c);
        // At sea an in-field withdrawal still owns its losses and kills,
        // but cannot train the survivors merely by embarking and leaving.
        int dead=type!=HUNT&&(!naval||sailed)?
            c.roll.operationLoss(c,outcome>0,losses,cohortDown,sailed&&outcome==WITHDRAW):0;
        int recovered=watch==null?0:c.roster.survivors(c,watch,stranded,outcome==SUCCESS&&progress>0);
        // operationLoss has already told the healer about any other patients.
        // A mixed loss is still just one incident in the company diary.
        if(recovered>0&&outcome<=0&&c.company.injured(c)==wounded+recovered)c.stories.injuries(c,recovered);
        if(chapter!=null){
            chapter.progress=Math.max(chapter.progress,Math.min(chapter.errand()?9:4,progress));
            if(chapter.code==ChapterBattle.SNARE&&outcome!=SUCCESS&&before==c.count()&&
               !c.roll.cohort.fieldWound(c,chapter.own)){
                hurtUntil=Math.max(hurtUntil,c.time+3*PER_DAY);
                c.career.wounds=Math.max(c.career.wounds,3);
            }
            if(chapter.disloyal(c))c.career.loyalty=Math.max(0,c.career.loyalty-10);
        }
        c.parties.remove(slot);c.encounter=-1;c.halt();
        if(naval)c.naval.fought(c,outcome,progress,exposed,auxiliaries,before-c.count(),foes,aboard,dead,recovered,opponents);
        else if(type<=HUNT)c.fronts.result(c,this,outcome,progress,exposed,before-c.count(),auxiliaries,opponents);
        else if(type==REARGUARD)c.roll.rearguard(c,outcome==SUCCESS);
        else if(action>=1000)c.compact.congress.crises.result(c,action,outcome);
        else if(chapter!=null&&chapter.escort())c.routes.battle(c,chapter.code,outcome,Math.max(0,auxiliaries));
        else c.stories.operation(c,action,outcome);
        int hours=chapter!=null&&chapter.errand()?c.stories.tasks.hoursAfter(c,chapter,outcome):diversion;
        if(chapter!=null&&chapter.code==ChapterBattle.TIDE&&chapter.alarm){
            surfUntil=c.time+hours*PER_HOUR+2*PER_DAY;
            c.career.wounds=Math.max(c.career.wounds,2);
        }
        slot=site=-1;action=type=0;contact=null;chapter=null;recast=false;
        if(outcome==INJURY&&!naval)fallback(c);
        if(hours>0){
            // The elapsed hours still generate regular world reports. Keep
            // the just-settled action in the map ribbon without logging it twice.
            String receipt=c.message;
            c.spendHours(hours);
            if(c.encounter<0&&!receipt.isBlank())c.message=receipt;
        }
    }
    private static void fallback(Campaign c){
        double d=Double.POSITIVE_INFINITY;int at=-1;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(c.domain.hostile(c.career.realm,s.faction)||c.domain.besieger(c,i)>=0)continue;
            double distance=Math.hypot(c.x-s.x,c.y-s.y);
            if(distance<d){d=distance;at=i;}
        }
        if(at>=0){
            Site s=c.sites.get(at);c.x=s.x;c.y=s.y;c.here=at;
            c.career.detach();c.note("伤退至"+s.name+"，休养三日");
        }
    }
    public boolean valid(Campaign c){
        if(type==0)return slot==-1&&site==-1&&contact==null&&chapter==null;
        if(type==NAVAL&&(c.naval==null||!c.naval.engaged(c)))return false;
        if(chapter!=null&&(type!=AMBUSH&&type!=ESCORT||contact!=null||!chapter.valid(c,action)))return false;
        return type>0&&type<NAMES.length&&site>=0&&site<c.sites.size()&&slot==c.encounter&&slot>=0&&
            slot==c.parties.size()-1&&c.parties.get(slot).kind==OPERATION&&action>=0&&serial>0&&
            (contact==null||contact.valid(c,this));
    }
}
