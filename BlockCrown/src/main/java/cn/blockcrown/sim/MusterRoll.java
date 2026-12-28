package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** Personal military history. Rank benefits and plot decisions are awarded once,
 * even when a lord's chapter, a save upgrade and a promotion meet on the same day. */
public final class MusterRoll {
    public static final int SERVICE=300,OATH=301,ROLL=302,REAR=303,SHARE=304,ORDERS=305,
        CHEERS=306,GRANT=307,CROWNED=308,BANNER=309,ARREARS=310,MAIL=311,FLAG=312,
        CAPTIVE=313,ACCOUNT=314,ALIAS=315,INTRO=316,RECORD=317,ERRAND=318,EXILE=320;
    private static final String[] TITLE={"军旅名册","名册外","第一次点名","空位","十人九粮","两道命令","欢呼","一块封地",
        "冠石","扯旗","名声不能下锅","三封家书","石满的功劳","同一口音","吴大槐","韩二顺","青禾村","补册","军中差事"};
    private static final String[][] ORDERS_TEXT={{"赤岭","奥德里克：“叫河谷再送二十个人来。这回别跟我讨价还价。”","芮娜：“砾丘镇一个人也不出。侯爷想要人，自己来敲门。”","出 240 银雇兵代役","从将令"},
            {"河誓","赫罗：“白石渡封了，一条船也不许放。谁来求情都不行。”","莫德：“军械扣下，粮船放过去。对岸的人也要吃饭。”","亲自逐船查验","从将令"},
            {"银杉","伊蕾娜：“去把赛尔押回来。乌尔夫要是拦你，就说是我的命令。”","乌尔夫：“赛尔是我家里人。你就当没看见，给他留条路。”","以声望 20 劝乌尔夫亲自押送","自己承担"},
            {"暮砧","斐里斯：“密谋的都有谁？名单拿来，一个也别漏。”","格兰：“名单烧了吧。都是跟过我的人，我去叫他们散了。”","亲自陪格兰劝散旧部","从将令、自己承担"},
            {"霜隘","玛蕾克：“记录先送到我这儿，不许给外人看。”","铎林：“算错了就是算错了，得当着大家的面改过来。”","先报君主，三日后公布","三项皆可"},
            {"碧湾","芙岚：“开箱查账。安瑟要是不痛快，叫他亲自来找我。”","安瑟：“箱子别开，原样送到。里头是什么，你最好别问。”","请双方当面开箱","从将令、自己承担"},
            {"琥砂","伊莎：“把水账拿出去，当众念。监国要是不肯，就说是我说的。”","萨弥尔：“水账不能出这道门。陛下还年轻，不知道念出去会闹成什么样。”","只公开闸期与水量","奉君命、自己承担"},
            {"枫原","托岚：“三部的代表，一个也不准过河。那帮人坐到一块儿，准没好事。”","阿莉芙：“把三部代表护送到会盟火前。大汗要骂，就骂我。”","亲自护送，并请托岚派人旁听","从将令、自己承担"}};
    private static final String[][] ANSWERS={
        {"奥德里克：“二十个人都到了？好，总算没叫我多费唇舌。” 芮娜：“人是你带走的，名单我留了底。等他们回来，我照着一个个点。”",
         "芮娜：“没人上门抓丁，这话我记着。侯爷问起来，就说是我拦的。” 奥德里克：“一个人也没来？行，你们俩串好了。下回我自己去敲门。”"},
        {"赫罗：“河封住了？好。谁来求情，叫他找我。” 莫德：“对岸今晚没粮下锅。令是赫罗的，船可是你拦的。”",
         "莫德：“粮都过去了？这才叫守河。赫罗要骂，我去听着。” 赫罗：“我说的是一条船也不许放。你听谁的，我心里有数了。”"},
        {"伊蕾娜：“人押回来了？别关地牢，那里潮湿。难为你了，这差事不好办。” 乌尔夫：“你是从我家门里把人带走的。往后进林子，绕开我家门前那条路。”",
         "乌尔夫：“他走了。这份情我欠你的，别跟外人提。” 伊蕾娜：“你回来了，赛尔没有。乌尔夫跟你说了什么，我不问。”"},
        {"斐里斯：“就这几个？里头还有两个曾替我牵过马。罢了，你下去吧。” 格兰：“名单是你交上去的，我不怪你。可他们家里，你往后别再登门。”",
         "格兰：“烧了就好。人都散了，今晚谁也没来过我这儿。” 斐里斯：“名单丢了？真巧。你袖口上还沾着纸灰呢。”"},
        {"玛蕾克：“记录我收了，先锁起来。这事办得稳妥。” 铎林：“你还是交上去了。那我算错的账，又不知要捂到哪一天。”",
         "铎林：“念出去了？好，我去市集站着，谁要骂就当面骂。” 玛蕾克：“我叫你先送来，你倒先念了。有人堵着粮仓问呢，你去跟他们说。”"},
        {"芙岚：“箱子开了，账也看了。我就说有两本。” 安瑟：“你开了我的箱子。我这把年纪，还得去跟行会赔笑脸。”",
         "安瑟：“原封送到？好。少问一句，大家都能安稳些。” 芙岚：“没开箱？也罢，那我自己去查这笔账。”"},
        {"伊莎：“当众念了？百姓信不信？下回我自己去念给他们听。” 萨弥尔：“水账一念出去，井边已经争起来了。你去收拾这场面吧。”",
         "萨弥尔：“账还在柜子里，好。你替我担着这事，我记得。” 伊莎：“没念？是监国不让，还是你没敢？”"},
        {"托岚：“没过河？好！今晚来我帐里喝酒。” 阿莉芙：“三部的人在河边等了一天。你去喝酒吧，我给他们送吃的。”",
         "阿莉芙：“三个都坐到火边了。大汗要骂，叫他来骂我。” 托岚：“人是你送过去的？好大的胆子！……他们说我什么了？”"}
    };
    private static final String[][] CHEERING={{"奥德里克","“你给我留了面子，我领情。说吧，想要什么？”","“喊得真响。他们喊我的时候，可没这么卖力。”"},
            {"赫罗","“还知道给我让路。这样的人守关，我放心。”","“喊两声就行了。再喊下去，该有人来问我要不要换人了。”"},
            {"伊蕾娜","“别往后退。过来，站我旁边。”","“自己留神些。军中这么高喊你的名字，明天少不了有人到我跟前嚼舌根。”"},
            {"斐里斯","“今天这钟，也有一声是为你敲的。”","“我都听见了。这回他们喊得倒是真心实意。”"},
            {"玛蕾克","“行了，叫他们省点力气。冬天还长着呢。”","“喊得再响，仓里也不会多出一袋麦子。”"},
            {"芙岚","“这个人情我记账上了。你可别跟我算利钱。”","“将军，你又涨价了。早知道就先跟你把价谈好。”"},
            {"伊莎","“你这一退，他们总算看见我了。谢谢。”","“听着吧，这声呼喊是你应得的。我也算见识了军心所向。”"},
            {"托岚","“好！拿酒来，这杯你先喝！”","“再让他们喊下去，我就得给你另搭一顶大帐了。”"}};
    private static final String[][] RANKS={{"自由民","自己的随从","“这儿没人替你安排位置，自己找地方站稳了。”","护队自保"},
            {"新兵","自带原兵，不能指挥领主军","“跟紧前头那个，别掉队，也别叫那儿空出来。”","随队作战"},
            {"老兵","同上，可接断后任务","“新来的都瞧着你呢，你可别先往后看。”","老兵压阵"},
            {"队正","本队","“这十个人归你带。名字先记熟，别到时候乱喊。”","本队出击"},
            {"校尉","本队，可提议目标","“令旗在你手里，看准了再举。举错了我找你。”","分军作战"},
            {"将军","自己的军团，可选战略","“鼓一响就什么都听不见了。有话趁现在说。”","军团会战"},
            {"封臣","军团与封地驻军","“今天来的人里有你的佃户，回去你得跟他们家里交代。”","领军勤王"},
            {"君主","全国军团","“旗上写的是您的名字，底下这些人可都跟着您走。”","王旗出征"}};
    private static final String[] NAMES={"奉君命","从将令","自己承担"};
    private static final String[] REAR_CHOICES={"我留下","交给石满","雇人断后"};
    public Cohort cohort=new Cohort();
    ServiceColours colours=new ServiceColours();
    public boolean alias,ration;
    public int battles,sieges;
    private int[] outcome=new int[19],revision=new int[19];
    private String[] replies=new String[19],decisions=new String[19];
    private int pending,entered,former=-1,oldRank,recap,firstDay,side=-1;
    private int mission=-1,deliverTo=-1,countdown,storyKind;
    private int lastEvent=-10,debt,shortfall,payday,signal,lastVictory;
    // The old positive order had no saved start time. A zero timestamp
    // preserves that already promised award for the next encounter only.
    private int signalAt;
    private boolean enlisted,waiting,field;
    private boolean royalOath;
    private static boolean uncrowned(Campaign c){return c.career.realm==FREE&&c.career.rank==5;}
    public int status(int i){return i>=0&&i<3?cohort.status[i]:-1;}
    public int member(Campaign c,int arm,int seat){return cohort.member(c,arm,seat);}
    public int ordinary(Campaign c,int arm){return cohort.ordinary(c,arm);}
    public boolean falseName(){return alias;}
    boolean readNames(){return outcome[CHEERS-SERVICE]==3;}
    boolean slippedAway(){return outcome[BANNER-SERVICE]==2;}
    void signName(){
        if(!alias)return;
        alias=false;clear(ALIAS);
        if(mission==ALIAS)mission=deliverTo=-1;
    }
    public boolean ghost(){return ration;}
    boolean falseRations(){return ration&&outcome[ACCOUNT-SERVICE]==2;}
    public boolean rollPending(){return asked(ROLL);}
    /** The migration questionnaire records a memory but grants no reward. */
    public int rollDecision(){
        int pos=ROLL-SERVICE,answer=outcome[pos];
        return decisions[pos]!=null&&!decisions[pos].isBlank()&&answer>=1&&answer<=3?answer:0;
    }
    private static final String DEPARTURE="出门时，你带着三个人、十个面包、两百银。该往哪儿去，没人交代过。";
    private static boolean originalMeal(Campaign c){
        return c.count()==3&&c.tales.seats()==0&&c.cargo[0]==10&&ComradeLook.present(c,0)
            &&ComradeLook.present(c,1)&&ComradeLook.present(c,2);
    }
    public String opening(Campaign c){return opening(c,c.count());}
    public String opening(Campaign c,int commanded){
        if(c.career.rebel())return "旗是你扯起来的，大伙儿都看着你往哪儿走。";
        if(c.career.rank==3&&(commanded!=10||c.count()!=10))return "";
        return RANKS[c.career.rank][2].replace("“","").replace("”","");
    }
    public static String rights(int rank){
        return switch(rank){
            case 2->"自带原兵，可接断后任务";
            case 3->"可率本队围攻，聚落归本国领主";
            case 4->"可提议目标，聚落归本国领主";
            case 5->"亲自领兵可接管聚落，调兵需 5 点威望";
            case 6->"管辖封地驻军，调兵需 5 点威望";
            default->RANKS[rank][1];
        };
    }
    public String tactic(Campaign c){
        // A banner raised by an enfeoffed commander keeps its commission, not the former oath.
        int rank=c.career.rank;
        if(c.career.rebel()&&(rank!=6||c.career.yearOfSeal<=0))return "义军合战";
        return RANKS[rank==6&&c.career.realm==CROWN?5:rank][3];
    }
    public void fieldLoss(int mask){cohort.fieldLoss(mask);}
    public int operationLoss(Campaign c,boolean won,int[] losses,int mask){
        return operationLoss(c,won,losses,mask,false);
    }
    int operationLoss(Campaign c,boolean won,int[] losses,int mask,boolean withdrew){
        fieldLoss(mask);
        var result=casualties(c,won,losses,withdrew);
        if(result.injured()>0)c.stories.injuries(c,result.injured());
        return result.dead();
    }
    private boolean protectedRoll(){return !enlisted||entered<2;}
    Cohort.Casualties casualties(Campaign c,boolean won,int[] losses){
        return casualties(c,won,losses,false);
    }
    Cohort.Casualties casualties(Campaign c,boolean won,int[] losses,boolean withdrew){
        var result=cohort.casualties(c,won,losses,protectedRoll(),withdrew);
        checkWitnesses(c);
        return result;
    }
    private boolean done(int id){return outcome[id-SERVICE]>0;}
    public boolean archived(int id){return id>SERVICE&&id<=ERRAND&&done(id)&&!asked(id);}
    boolean promotionTaken(int rank){return rank>=1&&rank<=6&&done(rank==1?OATH:OATH+rank);}
    /** Only decisions that govern the next commission. A comrade's unclaimed
     * keepsake or an unrelated errand shouldn't conceal a promotion. */
    public int commission(Campaign c){
        if(recap!=0||asked(RECORD))return RECORD;
        if(colours.waiting(c))return EXILE;
        if(asked(ROLL))return ROLL;
        if(asked(ACCOUNT))return ACCOUNT;
        for(int id:new int[]{OATH,REAR,SHARE,ORDERS,CHEERS,GRANT,CROWNED})if(asked(id))return id;
        return -1;
    }
    public boolean eligible(Campaign c){return level(c)>0;}
    static String subject(int id){return title(id);}
    String heading(int id){return id==OATH&&colours.pending()?"换号衣":id==OATH&&royalOath?"旧王投军":title(id);}
    String heading(Campaign c,int id){
        return id==OATH&&uncrowned(c)&&!done(OATH)&&!colours.pending()?"旧王投军":heading(id);
    }
    private boolean asked(int id){return has(pending,id-SERVICE);}
    private static String title(int id){return id==EXILE?"没有营门":TITLE[id-SERVICE];}
    private void raise(int id){if(!done(id)&&!asked(id)){pending|=1<<(id-SERVICE);revision[id-SERVICE]++;}}
    private void clear(int id){
        pending&=~(1<<(id-SERVICE));revision[id-SERVICE]++;
    }
    private void history(Campaign c,int id,int answer,String reply){
        clear(id);
        outcome[id-SERVICE]=answer;replies[id-SERVICE]=reply;
        if(reply!=null&&!reply.isEmpty()){
            Folio.reply(c,c.career.realm,c.here,heading(c,id),reply);
            int key=id==BANNER?Chronicle.INDEPENDENCE:id==GRANT?Chronicle.GRANT:0;
            String heading=id==GRANT?"获封"+Folio.site(c,c.career.grant):heading(c,id);
            c.chronicle.choice(c,key,heading,reply,decisions[id-SERVICE]==null?"":decisions[id-SERVICE]);
        }
    }
    private static void fame(Campaign c,int n){
        if(n>=0)c.gainRenown(n);else c.renown=Math.max(0,c.renown+n);
    }
    private static void morale(Campaign c,int n){c.morale=bound(c.morale+n);}
    private static void loyalty(Campaign c,int n){c.career.loyalty=bound(c.career.loyalty+n);}
    private static int king(Campaign c,int realm){return realm<0||realm>=8?-1:c.war.nations[realm].ruler;}
    private static boolean serving(Campaign c){return c.career.realm>=0&&c.career.realm<CROWN;}
    private static int village(Campaign c,int faction,boolean available){
        double d=Double.MAX_VALUE;int pick=-1,heart=-1;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.town||faction>=0&&s.faction!=faction||available&&(c.domain.besieger(c,i)>=0||
                c.compact.decrees.autonomous(i)||c.war.unsettled(i)))continue;
            double distance=Math.hypot(c.x-s.x,c.y-s.y);
            int pop=available?c.compact.popularity(i):0;
            if(pop>heart||pop==heart&&distance<d){d=distance;pick=i;heart=pop;}
        }
        return pick;
    }
    private static boolean stationed(Campaign c){
        return c.here>=0&&c.sites.get(c.here).faction==c.career.realm;
    }
    private int level(Campaign c){
        var rank=c.career.rank;
        if(rank>=5||!serving(c)&&!(c.career.realm==CROWN&&(rank==1||rank==2)))return 0;
        int next=rank+1;
        if(rank<=0||battles<Career.BATTLES[next]||c.career.merit<Career.NEED[next]||
            c.renown<Career.STANDING[next]||next==5&&sieges<3)return 0;
        return next;
    }
    public String requirement(Campaign c){
        var k=c.career;
        if(k.realm==CROWN&&k.rank<7)return "义军可在议事簿查看建国条件";
        // U already lists the current totals below this line. J shows the
        // same requirements next to each actual, including excess credit.
        return k.requirement();
    }
    /** A preview is read-only. Produce a signed answer only from the
     * received state after a real change of allegiance or a decision. */
    public static Sheet answer(Campaign before,Campaign now,int id,int action){
        if(before==null||before==now||now.chronicle.pages.isEmpty())return null;
        if(id>=350&&id<=352){
            int i=id-350;
            int start=before.roll.status(i),end=now.roll.status(i);
            boolean left=action==1&&start==Cohort.READY&&end==Cohort.HOME;
            boolean back=end==Cohort.READY&&switch(action){
                case 2->start==Cohort.CAPTURED&&before.company.prisoners-now.company.prisoners==1;
                case 3->start==Cohort.CAPTURED&&before.gold-now.gold==S/2;
                case 4->start==Cohort.HOME;
                default->false;
            };
            var last=now.chronicle.pages.get(0);
            if(!(left||back)||!RanksTalk.moveTitle(i,action).equals(last.title)||
                    last.answerRole!=Chronicle.WITNESS||last.answer==null||last.answer.isBlank())return null;
            return new Sheet(last.title,last.detail,new String[]{last.answer},now.here,now.career.realm,-1,NONE);
        }
        var from=before.roll.colours;
        var to=now.roll.colours;
        if(to.revision==from.revision)return null;
        if(id==OATH&&action==7&&from.pending()&&!to.pending()&&now.career.realm==FREE)
            return new Sheet("换号衣","保留自由民身份",new String[]{ColoursText.get("join.foe.no")},
                from.post,from.destination,-1,NONE);
        var last=now.chronicle.pages.get(0);
        if(last.answerRole!=Chronicle.WITNESS||last.answer==null||last.answer.isBlank())return null;
        String title=last.title,summary=last.detail;
        int flag,speaker=-1;
        boolean exile=id==EXILE&&from.waiting(before),retire=id==SERVICE&&action==0;
        boolean switchSides=id==OATH&&action==6&&from.pending()&&!to.pending()&&from.destination==now.career.realm;
        boolean enlist=id==OATH&&action==0||(id==SERVICE||id==INTRO)&&action==1;
        if(exile&&action==1&&to.choice==1&&now.career.realm==from.sovereign&&title(EXILE).equals(last.title)){
            flag=from.sovereign;
            summary=now.country(flag)+"保留军籍，流亡期间停饷";
        }else if((enlist||switchSides)&&before.career.realm==FREE&&now.career.realm>=0&&now.career.realm<CROWN&&
            before.roll.done(OATH)&&Career.OATH_RECORD.equals(last.title)){
            flag=now.career.realm;
            title=switchSides?"换号衣":"再入伍";
        }else if((retire||exile&&action==2)&&before.career.realm>=0&&now.career.realm==FREE&&Career.RELEASE_RECORD.equals(last.title)){
            flag=before.career.realm;
            int who=retire?ServiceColours.farewellSpeaker(before):-1;
            if(who>=0)speaker=8+who;
        }else return null;
        return new Sheet(title,summary,last.answer.split("\n"),now.here,flag,speaker,NONE);
    }
    public void start(){raise(INTRO);}
    public String enlisted(Campaign c,int realm){
        String reply=colours.join(c,former,realm);
        former=realm;enlisted=true;
        return reply;
    }
    // The issuer owns the order. A victory for another employer cannot
    // complete it. Close a reserved story act even on a peaceful succession.
    private void cancelOrder(Campaign c,boolean penalise){
        if(mission!=ORDERS)return;
        if(penalise)carry(c,false);
        else if(!field)complete(c,side,3,false);
        mission=deliverTo=-1;countdown=0;
    }
    public boolean restoreService(Campaign c){
        boolean changed=colours.restore(c,former);
        if(mission==ORDERS&&side!=c.career.realm){
            cancelOrder(c,false);changed=true;
        }
        return changed;
    }
    boolean orderOpen(){return mission==ORDERS;}
    void left(Campaign c,int realm,boolean penalise){
        cancelOrder(c,penalise);
        colours.discharge(realm);
        former=realm;
        clearSignal();
        // A reply for a foreign officer cannot promote a newly enlisted recruit.
        // Unfinished, unclaimed promotion pages will reopen at the next eligible camp.
        for(int id:new int[]{REAR,SHARE,ORDERS,CHEERS,GRANT,BANNER})if(asked(id))clear(id);
    }
    public void crowned(Campaign c,int path){
        storyKind=path;
        cancelOrder(c,false);colours.discharge(former);
        clearSignal();
        for(int id:new int[]{OATH,REAR,SHARE,ORDERS,CHEERS,GRANT,BANNER})clear(id);
        raise(CROWNED);
    }
    void promotions(Campaign c){
        if(!stationed(c)||c.encounter>=0||c.mission.active()||c.domain.siege>=0)return;
        prepare(c);
    }
    void reportForDuty(Campaign c){
        if(stationed(c)&&c.encounter<0&&!c.mission.active()&&c.domain.siege<0)prepare(c,false);
    }
    private void prepare(Campaign c){prepare(c,true);}
    private void prepare(Campaign c,boolean notify){
        if(recap!=0){raise(RECORD);return;}
        if(asked(ROLL)||asked(ACCOUNT)||asked(ORDERS)||waiting)return;
        // A return to service may restore several earned commissions. Resolve
        // them in one pass so follow-up input can neither advance the same
        // transfer again nor pay a second signing bonus. The first unrecorded
        // decision still needs its original signature.
        int prior=c.career.rank;
        for(int grade=level(c);grade>0;grade=level(c)){
            int id=OATH+grade;
            if(!done(id)){raise(id);break;}
            c.career.rank=grade;c.career.rankDay=c.day();
        }
        if(notify&&c.career.rank>prior&&serving(c))RanksTalk.record(c,"恢复军阶",
            RanksTalk.restored(c.career.rank),RanksTalk.restore(c.career.rank));
    }
    // Personal testimony waits for its speaker. Generic lines can be carried by another soldier.
    private void checkWitnesses(Campaign c){
        if(asked(FLAG)&&!ComradeLook.present(c,1))clear(FLAG);
        if(asked(MAIL)&&!ComradeLook.present(c,2))clear(MAIL);
    }
    public void camp(Campaign c){
        checkWitnesses(c);
        prepare(c);
        if(recap!=0||c.day()<lastEvent+5)return;
        for(int i=ARREARS;i<=CAPTIVE;i++)if(asked(i))return;
        int id=debt>0&&shortfall>=3&&!done(ARREARS)?ARREARS:ComradeLook.present(c,2)&&c.career.rank>=2&&!done(MAIL)?MAIL:
            ComradeLook.present(c,1)&&c.career.rank>=3&&lastVictory>0&&!done(FLAG)?FLAG:
            c.company.prisoners>0&&!done(CAPTIVE)?CAPTIVE:0;
        if(id>0){raise(id);lastEvent=c.day();}
    }
    void arrived(Campaign c){
        cohort.arrived(c);
        if(stationed(c))camp(c);
        if(c.here<0)return;
        if(mission>=0&&c.here==deliverTo){
            int task=mission;mission=deliverTo=-1;
            if(task==MAIL){
                c.compact.localAid(c,c.here,10);
                Folio.reply(c,c.career.realm,c.here,"三封家书","家属：“你都亲自来了，那就不用念了。进来坐吧。”");
            }else if(task==ALIAS){
                alias=false;fame(c,2);
                Folio.reply(c,c.career.realm,c.here,"韩二顺","韩二顺：“我不敢回去。你顶着我的名字过了这么久，就不怕吗？”");
            }else if(task==ORDERS)carry(c,true);
        }
    }
    boolean firstGrantDue(Campaign c,int site,int choice){
        return site==c.career.grant&&outcome[GRANT-SERVICE]==choice&&
            c.career.yearOfSeal>0&&c.day()==c.career.yearOfSeal+28&&c.sites.get(site).lord==HOLDER;
    }
    public int owed(){return debt;}
    public int paySheet(){return asked(ARREARS)?ARREARS:SERVICE;}
    public String payStatus(){
        if(debt==0)return "军中无欠饷";
        String next=payday>0?"第 "+payday+" 日自动扣饷":asked(ARREARS)?"待议":
            !done(ARREARS)&&shortfall>=3?"扎营后议饷":"可补发";
        return "欠饷 "+debt+" 银，"+next;
    }
    private boolean directPay(){return debt>0&&!asked(ARREARS)&&(done(ARREARS)||shortfall<3);}
    private void pay(Campaign c){
        c.gold-=debt;debt=payday=0;revision[ARREARS-SERVICE]++;
    }
    String day(Campaign c,boolean hungry,int unpaid){
        cohort.day(c);
        String paid="";
        if(unpaid>0){shortfall++;debt+=unpaid;}
        if(payday>0&&c.day()>=payday){
            if(c.gold>=debt){paid="，补发 "+debt+" 银";pay(c);}
            else{
                int prior=c.career.loyalty;
                loyalty(c,-20);payday=0;revision[ARREARS-SERVICE]++;
                paid="，欠饷 "+debt+" 银已逾期，忠诚从 "+prior+" 点降至 "+c.career.loyalty+" 点。士兵：“说好宽限三天，如今还是空的。这笔账我们心里记着。”";
            }
        }
        if(alias&&firstDay>0&&c.day()>=firstDay)raise(ALIAS);
        if(mission==ORDERS&&countdown>0&&c.day()>=countdown){mission=deliverTo=-1;carry(c,true);}
        if(asked(CAPTIVE)&&c.company.prisoners==0)clear(CAPTIVE);
        checkWitnesses(c);
        if(stationed(c))camp(c);
        return paid;
    }
    void battle(Campaign c,Party foe,boolean won,int dead,int injured,int defended,boolean fought){
        battle(c,foe,won,dead,injured,defended,fought,false);
    }
    void attendance(Campaign c,Party foe,int defended){
        battles++;
        if(foe.kind==GATE||defended>=0||foe.expedition)sieges++;
        if(enlisted&&serving(c)){
            entered++;
            if(!done(ROLL)&&entered>0)raise(ROLL);
        }
    }
    void battle(Campaign c,Party foe,boolean won,int dead,int injured,int defended,boolean fought,boolean withdrew){
        if(!withdrew)attendance(c,foe,defended);
        if(won){lastVictory=c.day();if(defended>=0)c.compact.localAid(c,defended,10);}
        if(mission==ORDERS&&(!won||field&&fought)){
            mission=deliverTo=-1;carry(c,won);
        }
    }
    private void clearSignal(){signal=signalAt=0;}
    public String nextSignal(Campaign c){
        if(signal==0||side!=c.career.realm)return "";
        if(signal<0)return "下次接战士气 −5 点";
        if(c.time>=signalAt)return "下次接战士气 +5 点";
        int left=signalAt-c.time;
        String delay=(left>=PER_HOUR?left/PER_HOUR+" 小时":"")+(left%PER_HOUR==0?"":(left>=PER_HOUR?" ":"")+left%PER_HOUR*6+" 分");
        return "再等 "+delay+"后接战士气 +5 点，提前遇敌失效";
    }
    public void startBattle(Campaign c){
        if(signal==0)return;
        if(side==c.career.realm&&c.time>=signalAt)morale(c,signal);
        clearSignal();
    }
    public void rearguard(Campaign c,boolean victory){
        if(!waiting)return;
        waiting=false;
        if(victory){c.honour.rear(c);c.career.merit+=4;fame(c,2);}
        else{fame(c,1);c.cargo[0]=Math.max(0,c.cargo[0]-5);}
        String reply=victory?speech(c,1,"你可算回来了。位子还给你留着，不用找人补了。"):speech(c,0,"人回来就行。丢了的粮，我去想办法要。");
        replies[REAR-SERVICE]=reply;Folio.reply(c,c.career.realm,c.here,"空位",reply);
    }
    public void request(Campaign c,int id){
        if(c.encounter>=0||c.domain.siege>=0)return;
        if(recap>0){raise(RECORD);c.note("请到军旅名册补册");return;}
        switch(id){
            case OATH->{
                if(c.here<0||c.career.realm>=0||c.time<c.career.cooldown||c.sites.get(c.here).faction>=CROWN){
                    c.message="请在当地聚落申请投军，离队后须等一日";return;
                }
                if(done(OATH)){
                    int destination=c.sites.get(c.here).faction;
                    if(former>=0&&former<CROWN&&destination!=former&&c.domain.hostile(former,destination)){
                        colours.apply(c,former);pending|=1<<(OATH-SERVICE);revision[OATH-SERVICE]++;
                        c.note("请到军旅名册换号衣");return;
                    }
                    if(colours.pending())clear(OATH);
                    c.career.enlist(c);return;
                }
            }
            case GRANT->{
                if(c.career.rank<5||c.career.rank>=7||!serving(c)){c.message=c.career.requirement();return;}
                if(done(GRANT)){
                    if(c.domain.held(c)>0){c.message="已有封地";return;}
                    if(!asked(GRANT)){
                        pending|=1<<(GRANT-SERVICE);revision[GRANT-SERVICE]++;
                    }
                    c.note("请到军旅名册请求复封");return;
                }
            }
            case BANNER->{
                if(c.career.realm==CROWN||c.career.rank<2&&(serving(c)||battles<3)){c.message="老兵以上可举义";return;}
            }
            default->{return;}
        }
        raise(id);c.note("军旅待办，"+heading(c,id));
    }
    private int location(Campaign c,int id){
        if(id==ERRAND)return deliverTo;
        if(id==GRANT)return grant(c);
        if(id==MAIL||id==ALIAS)return mission==id?deliverTo:recipient(c,id);
        if(id==REAR&&c.here<0)return nearest(c,c.career.realm,false);
        if(id==CROWNED)return c.compact.decrees.seat(c);
        return -1;
    }
    private int grant(Campaign c){
        int held=c.career.grant;
        if(held>=0&&held<c.sites.size()&&c.sites.get(held).lord==HOLDER)return held;
        if(c.career.rank==6&&c.domain.held(c)>0)return c.domain.home(c);
        return village(c,c.career.realm,true);
    }
    private int nearest(Campaign c,int side,boolean village){
        int to=village?village(c,side,false):Dominion.closest(c,c.x,c.y,side,false);
        return to>=0?to:WorldAI.closest(c,c.x,c.y,-1);
    }
    public boolean attention(Campaign c){return colours.waiting(c)||pending!=0||cohort.attention(c);}
    public int urgent(){
        if(asked(RECORD))return RECORD;
        if(asked(ACCOUNT))return ACCOUNT;
        for(int i=0;i<3;i++)if(cohort.priority(i))return 350+i;
        for(int id=OATH;id<=INTRO;id++)if(asked(id))return id;
        return -1;
    }
    public String tracker(Campaign c){
        int id=colours.waiting(c)?EXILE:urgent();
        if(id>=350)return Cohort.NAME[id-350]+"的"+Cohort.RELIC[id-350];
        if(id>0)return heading(c,id);
        return mission>=0?title(mission)+"，"+(deliverTo>=0?Folio.site(c,deliverTo):"军中差事"):"";
    }
    void list(Campaign c,List<Entry> entries){
        if(asked(RECORD))entries.add(new Entry(RECORD,title(RECORD),"旧档",c.career.realm,true));
        if(colours.waiting(c))entries.add(new Entry(EXILE,title(EXILE),"流亡期间停饷",c.career.realm,true));
        if(asked(ACCOUNT))entries.add(new Entry(ACCOUNT,title(ACCOUNT),"待答复",c.career.realm,true));
        for(int i=OATH;i<=INTRO;i++)if(i!=ACCOUNT&&asked(i))
            entries.add(new Entry(i,heading(c,i),i>=REAR&&i<=CROWNED?Career.RANK[i-OATH]:"待答复",c.career.realm,true));
        if(mission>=0)entries.add(new Entry(ERRAND,title(mission),deliverTo>=0?Folio.site(c,deliverTo):"进行中",c.career.realm,false));
        entries.add(new Entry(SERVICE,title(SERVICE),c.career.position(),c.career.realm,false));
        cohort.list(c,entries);
        for(int i=INTRO;i>=OATH;i--)if(done(i)&&!asked(i)&&replies[i-SERVICE]!=null)entries.add(new Entry(i,heading(c,i),"往事",c.career.realm,false));
    }
    private String speech(Campaign c,int i,String words){
        return cohort.replacement(c,i)+"：“"+words+"”";
    }
    private String letters(){
        if(ration)return "有两个人让我写平安。第三封是吴大槐家里来问的。册上还记着他在营里，这信叫我怎么写？";
        return switch(outcome[ROLL-SERVICE]){
            case 1->"有两个人让我写平安。第三封是给吴大槐家的。假账是销了，可他家里还不知道呢。";
            case 2->"有两个人让我写平安。第三封是给吴大槐家的。村名是对的，我核过了，就差动笔。";
            case 3->"有两个人让我写平安。第三封是给吴大槐家的。抚恤已经送走了，信我还没写出来。";
            default->"有三个人让我写平安。可其中一个，人已经没了。";
        };
    }
    private int recipient(Campaign c,int id){
        int realm=c.career.realm;
        if(realm<0||realm>CROWN)return -1;
        return id==MAIL?village(c,realm,false):Dominion.closest(c,c.x,c.y,realm,false);
    }
    private String deliveryBlock(Campaign c,int id){
        if(mission>=0)return free();
        return recipient(c,id)>=0?"":id==MAIL?"暂无己方村庄":"暂无己方聚落";
    }
    private static boolean full(Campaign c,int extra){return c.company.occupied(c)+extra>c.limit();}
    private int pledge(Campaign c){
        int n=c.career.realm,k=king(c,n);
        if(c.career.rank==6)return done(GRANT)?S:0;
        if(has(c.compact.decrees.landPromise,n)||k>=0&&c.audience.bonds[k].trust>=12)return 0;
        return 6*S;
    }
    private String fee(Campaign c,int extra){return missing(c,pledge(c)+extra);}
    /** Preview the same village, minimum seal cost and gate as the service
     * sheet. Looking at the land register must not lodge a petition. */
    public record Petition(boolean renewal,boolean pending,int place,int cost,String requirement){}
    public Petition petition(Campaign c){
        if(!serving(c)||c.career.rank<5||c.career.rank>=7||c.domain.held(c)>0)return null;
        String why=c.naval.sailing()?"航行途中请先靠港":c.domain.siege>=0?"围城期间须留营":
            recap>0?"须先补册":blocked(c,GRANT);
        return new Petition(done(GRANT),asked(GRANT),grant(c),pledge(c),why);
    }
    private String blocked(Campaign c,int id){
        if(id==OATH){
            if(c.career.realm>=0)return "已有军籍";
            if(c.time<c.career.cooldown)return "离队后须等一日";
            if(c.here<0||c.sites.get(c.here).faction>=CROWN)return "须到王国聚落";
        }
        if(id==FLAG&&!ComradeLook.present(c,1))return "石满不在队";
        if(id==MAIL&&!ComradeLook.present(c,2))return "小杵不在队";
        if(id>=REAR&&id<=CHEERS&&asked(ACCOUNT))return "先办完「吴大槐」";
        if(id>=REAR&&id<=GRANT&&(id>=ORDERS&&!serving(c)||c.career.rank<id-OATH-1))return "军籍有变，须重新达到相应职阶";
        if(id==GRANT){
            if(done(GRANT)&&c.domain.held(c)>0)return "已有封地";
            if((done(GRANT)||c.career.rank<6)&&!stationed(c))return "须在本国聚落受封";
            if(c.career.rank<6&&c.renown<40)return "声望须达 40 点";
            if(grant(c)<0)return "本国暂无可授予的村庄";
            return fee(c,0);
        }
        if(id==BANNER&&c.career.realm==CROWN)return "已经举旗";
        if(id==CROWNED&&c.career.rank!=7)return "现已不在王位";
        return "";
    }
    private boolean conflict(Campaign c){
        if(!serving(c))return true;
        int nation=c.career.realm,general=GENERAL[nation],ruler=KING[nation];
        var unit=lord(c,general);
        return c.stories.stage(8+general)>=2||c.stories.issued(general)||
            king(c,nation)!=ruler||c.compact.absent(c,ruler)||c.compact.absent(c,general)||
            unit==null||unit.faction!=nation||nation==2&&c.stories.sairFinal(c);
    }
    private void orders(Campaign c,Folio f){
        int nation=c.career.realm;
        if(nation<0||nation>=8){f.line("先回营，再谈军令。");return;}
        f.line("传令兵：“两道命令，两个印，说的还不一样。两边都催得急，您快拿个主意。”");
        int general=GENERAL[nation],ruler=c.war.nations[nation].ruler;
        if(conflict(c)){
            int goal=RanksTalk.objective(c,nation);
            f.line(RanksTalk.speak(RanksTalk.first(c,nation),goal<0?"今晚就把哨撤到路口去，别等天亮。":
                Folio.site(c,goal)+"，天亮前给我攻下来。"))
                .line(RanksTalk.speak(RanksTalk.second(c,nation),goal<0?"弟兄们刚躺下，明早天亮再拔营也不迟。":"援军还没到。再等一天。"));
            f.add(1,NAMES[0],"下一战士气 −5 点，军功 +2 点").add(2,NAMES[1],"推迟一日，下一战士气 +5 点，提前遇敌失效")
                .add(3,NAMES[2],"亲自侦察，须亲战取胜",free());
            return;
        }
        if(c.stories.busy(8+general)&&c.stories.stage(8+general)==1){
            f.line("正在办理"+LORDS[general]+"第二幕，先到人物簿办结。");return;
        }
        if(ruler>=0&&ruler==KING[nation]&&!c.compact.absent(c,ruler))f.line(ORDERS_TEXT[nation][1]);
        if(!c.compact.absent(c,general))f.line(ORDERS_TEXT[nation][2]);
        f.add(1,NAMES[0],"君主交情 +2，将军交情 −2").add(2,NAMES[1],"将军交情 +2，君主交情 −2")
            .add(3,NAMES[2],ORDERS_TEXT[nation][3],mission>=0?free():nation==0?missing(c,2*S):
                nation==2&&c.renown<20?"须有 20 点声望":free());
    }
    private String free(){return mission<0?"":"先办完「"+title(mission)+"」";}
    private String rollCall(){
        StringBuilder names=new StringBuilder();
        for(int j=0;j<3;j++)if(status(j)==4){if(names.length()>0)names.append("、");names.append(Cohort.NAME[j]);}
        return "你念：“"+(names.length()==0?"吴大槐":names.toString())+"。”士兵们：“到！”"+
            (names.length()==0&&ration?"\n军需官：“您念吴大槐？册子上他可还领着粮呢。”":"");
    }
    private String errand(Campaign c){
        if(mission==ORDERS&&countdown>0)return "第 "+countdown+" 日公布记录";
        if(mission==ORDERS&&field)return "亲自上阵，打赢一场仗。";
        return (mission==MAIL?"亲自送信":mission==ALIAS?"送达口信":"亲自到访")+"，前往"+Folio.site(c,deliverTo);
    }
    private int speaker(Campaign c,int id){
        if(!serving(c))return -1;
        int side=c.career.realm;
        if((id==GRANT||id==CHEERS)&&!ServiceColours.nearby(c))return -1;
        int n=id==ORDERS?ServiceColours.commander(c,side):
            id==GRANT||id==CHEERS?ServiceColours.monarch(c,side):-1;
        if(id==ORDERS&&n<0)n=ServiceColours.monarch(c,side);
        if(n<0||c.compact.absent(c,n))return -1;
        return n+8;
    }
    private int offerId(Campaign c,int id){
        int at=c.here+1;
        int edit=(revision[id-SERVICE]*11+c.career.realm+1)*51+at;
        if((id==GRANT||id==CHEERS||id==BANNER)&&serving(c))
            edit=java.util.Objects.hash(edit,king(c,c.career.realm),ServiceColours.monarch(c,c.career.realm),
                RanksTalk.audience(c),ServiceColours.unpaid(c));
        if(id==GRANT)edit=(edit*53+grant(c)+1)*7+pledge(c)/S;
        if(id==OATH||id==INTRO)edit=(edit*11+(c.here>=0?c.sites.get(c.here).faction+1:0))*2+(uncrowned(c)?1:0);
        if(id==INTRO)edit=java.util.Objects.hash(edit,originalMeal(c),c.gold==200);
        if(id==ORDERS&&serving(c))edit=java.util.Objects.hash(edit,king(c,c.career.realm),conflict(c),
            ServiceColours.monarch(c,c.career.realm),ServiceColours.commander(c,c.career.realm),
            conflict(c)?RanksTalk.objective(c,c.career.realm):-1);
        if(id==ROLL||id==REAR||id==SHARE||id==MAIL||id==FLAG||id==CAPTIVE||id==OATH||id==INTRO||id==RECORD){
            int present=0;
            for(int i=0;i<3;i++)if(ComradeLook.present(c,i))present|=1<<i;
            edit=edit*8+present;
        }
        if(id==MAIL||id==SHARE)edit=edit*16+outcome[ROLL-SERVICE]*4+(ration?2:0)+(done(ACCOUNT)?1:0);
        if(id==REAR)edit=edit*2+(protectedRoll()?1:0);
        if(id==SHARE)edit=edit*53+village(c,-1,false)+1;
        if(id==MAIL||id==ALIAS)edit=edit*53+recipient(c,id)+1;
        if(id==ARREARS)edit=(edit*1009+debt)*2+(c.renown>=20?1:0);
        if(id==CAPTIVE)edit=edit*4+cohort.captive()+1;
        return edit;
    }
    Sheet page(Campaign c,int id){
        if(id==EXILE)return colours.refuge(c);
        if(id==OATH&&asked(OATH)&&colours.pending())return colours.papers(c,former);
        if(id>=350&&id<=352)return cohort.page(c,id);
        if(id<SERVICE||id>ERRAND||id==ERRAND&&mission<0||id!=ERRAND&&id!=SERVICE&&!asked(id)&&!done(id))return null;
        int pos=id-SERVICE,speaker=speaker(c,id);
        var f=new Folio(id,offerId(c,id),id==ERRAND?title(mission):heading(c,id),
            c.career.rebel()?c.career.position():c.career.position()+"，"+c.career.allegiance(c),location(c,id),c.career.realm,speaker);
        if(archived(id)){
            f.actor=-1;f.place=-1;
            if(decisions[pos]!=null)f.line("当时选择了“"+decisions[pos]+"”");
            if(replies[pos]!=null){
                String reply=replies[pos];
                // Keep the stored reply intact for old rolls and the chronicle.
                // Each speaker gets a separate line on the response sheet.
                int split=id==ROLL||id==ORDERS?reply.indexOf("” "):-1;
                if(split<0){for(String row:reply.split("\n"))f.line(row);}
                else f.line(reply.substring(0,split+1)).line(reply.substring(split+2));
            }else f.line("已补记");
            if(id==ROLL){
                switch(rollDecision()){
                    case 1->f.line("面包 +3 份，士气 +10 点").line(ration?"军粮册上，他还记在营里。":"这笔假账已经销掉了。");
                    case 2->f.line("声望 +1 点，军功 +2 点");
                    case 3->f.line("付 12 银，声望 +2 点，士气 +5 点");
                }
            }
            return f.sheet();
        }
        String blocked=blocked(c,id);
        if(!blocked.isEmpty()&&id!=GRANT&&id!=OATH)return f.line(blocked).sheet();
        switch(id){
            case SERVICE->{
                if(asked(ROLL))f.line("点名尚未答复，答复后才能办理晋升。");
                if(!nextSignal(c).isEmpty())f.line(nextSignal(c));
                if(debt>0){
                    f.line(payStatus());
                    if(directPay())f.orders.add(option(SERVICE,java.util.Objects.hash(revision[ARREARS-SERVICE],payday,debt),4,
                        "补发欠饷","付 "+debt+" 银"+(payday>0?"，到期不再扣款":""),missing(c,debt)));
                }
                f.line(requirement(c)).line("军功 "+c.career.merit+" 点，声望 "+c.renown+" 点，威望 "+c.career.influence+" 点")
                    .line("作战 "+battles+ " 场，其中攻守城及远征 "+sieges+" 次")
                    .line(Payroll.remit(c)).line(Payroll.rations(c)).line(Payroll.estates(c)).line(Payroll.oldDebt(c))
                    .line(c.career.rebel()?"自行起兵须 10 点声望、5 名部下，打下的聚落归你治理":
                        (c.career.rank==0||c.career.rank==7?"可指挥":"")+rights(c.career.rank)).line("军令为"+tactic(c));
                if(alias)f.line("军籍姓名为韩二顺");
                if(ration)f.line("军粮册仍有吴大槐");
                if(!asked(ROLL)&&(serving(c)&&c.career.rank>=1&&c.career.rank<5||c.career.rebel()&&c.career.rank==2))
                    f.line("达到条件后，下次扎营或进入本国聚落时办理晋升。");
                if(c.career.realm<0)f.add(1,"申请投军","在本地聚落报名",blocked(c,OATH));
                if(c.career.rank==5&&serving(c))f.add(2,"请求授封",c.career.requirement());
                if(c.career.rank==6&&serving(c)&&c.domain.held(c)==0)f.add(2,"请求复封",done(GRANT)?"印契 120 银":"在本国聚落受封");
                if(c.career.realm!=CROWN&&(c.career.rank>=2||c.career.realm<0&&battles>=3))f.add(3,"举义","扯旗另立军籍");
            }
            case INTRO->{
                boolean meal=originalMeal(c);
                f.line(meal&&c.gold==200?"你身边有三个人，包里有十个面包、两百银。往哪儿去，还没有定。":DEPARTURE);
                if(ComradeLook.present(c,1))f.line(speech(c,1,"投军去吧。管饭，还能出名。"));
                if(meal)f.line(speech(c,0,"十个面包，咱们四个人一人分两个，还剩两个。路上谁走累了再添吧。"));
                if(ComradeLook.present(c,2))f.line(speech(c,2,"先定下去哪儿吧。信头上得写地方，我总不能写‘路上’。"));
                f.add(1,"申请投军","见当地募兵官",blocked(c,OATH)).add(2,"先去行商","保留自由民身份");
            }
            case OATH->{
                if(uncrowned(c))f.line("募兵官：“叫什么名字？等等……您莫非是那位……”")
                    .line("募兵官：“这册子上从来没写过国王。写哪一栏，我还得去问。”")
                    .add(1,"写名字就行","声望 +1 点",blocked);
                else f.line("募兵官：“叫什么名字？”").line("募兵官：“各村送来的册子我都翻了，没有你。”")
                    .add(1,"添上吧，写我的真名","声望 +1 点",blocked).add(2,"我替逃兵应名","得 24 银",blocked);
                f.add(3,"今天不投军","保留自由民身份");
            }
            case ROLL->f.line("仗打完了，营里派人来点名。").line("点名官：“吴大槐。”")
                .line("没人应声。他出去探路，还没回来。").line("斥候凑过来低声道：“前头沟里找着他了，没气了。”")
                .line("点名官抬头催道：“吴大槐在不在？后头还等着呢。”")
                .line(speech(c,0,ComradeLook.present(c,0)?"他的碗还在我这儿。他说打完仗回来吃，叫我给他留着。":"这碗是他的。他说打完仗回来吃，叫我们给他留着。"))
                .line("吴大槐是营里的兵，不占你的兵额，阵亡也不计入你的战报。")
                .add(1,"替吴大槐答到","面包+3份，士气+10点，军粮册留假账",serving(c)?"":"已离营，不能代领")
                .add(2,"如实报阵亡","声望+1点，军功+2点")
                .add(3,"报亡，并垫抚恤","付12银，声望+2点，士气+5点",missing(c,S/10));
            case REAR->{
                boolean named=ComradeLook.present(c,1);
                f.line(c.career.rebel()?"哨兵：“后头有人追上来了！留一个挡一挡，快点定！”":"传令兵：“大队先撤！你们这儿留一个人断后，快点定！”")
                    .line(named?speech(c,1,"我去。打了这几仗，还没人记得我姓石呢。"):"老卒：“看我干什么？这种差事，总得有人去。”")
                    .add(1,"我留下","立即亲战，败时损失至多五份面包",c.mission.blocked(c));
                if(named||cohort.veteran(c)>=0)f.add(2,named?"石满，这儿交给你了":"派一名老兵",
                    !named?"自动指挥，可能阵亡":protectedRoll()?"自动指挥，石满可能重伤":"自动指挥，石满可能死亡");
                f.add(3,"雇人断后","付 12 银，士气 −5 点",missing(c,S/10));
            }
            case SHARE->{
                if(ration)f.line("军需官：“少的那份记在吴大槐名下，早领走了。人都死了还领粮？你们自己补上。”");
                f.line(speech(c,0,"这一灶十个人，领回来的只有九份。我反复数了三遍，确实少了一份。"))
                    .add(1,"九份就九份，十个人分","士气 +5 点").add(2,"自掏银子补粮","付 12 银，忠诚 +10 点",missing(c,S/10))
                    .add(3,"向最近村庄征收",Folio.site(c,village(c,-1,false))+"征得面包 10 份，当地民心 −10 点");
            }
            case ACCOUNT->f.line("军粮册上的吴大槐").add(1,"退银销账","付 12 银，声望 +1 点",missing(c,S/10))
                .add(2,"推给前任","声望 −1 点");
            case ORDERS->orders(c,f);
            case CHEERS->f.line("士兵：“将军！将军！”").line(speaker<0?ColoursText.get("cheer.away"):"他们喊的是你。君主就站在你身后。")
                .add(1,speaker<0?"别喊我，喊君主":"退后一步，请君主受礼","君主交情 +2 点").add(2,"举手接受","声望 +5 点").add(3,"先念没回来的人","士气 +10 点");
            case GRANT->{
                int fee=pledge(c);
                if(done(GRANT)){
                    f.line("复封地为"+Folio.site(c,grant(c))).line(blocked)
                     .add(6,"确认复封",fee==0?"免缴印契":"印契 "+fee+" 银",blocked)
                     .add(5,"暂缓受封","以后可再申请");
                    return f.sheet();
                }
                String hint=fee==0?"":"捐军费 "+fee+" 银，";
                f.line(speaker<0?ColoursText.get("grant.away"):RanksTalk.grant(c,grant(c))).line("村老：“税还欠着，上头又来要兵。大人，您先要哪样？”")
                    .line("封地为"+Folio.site(c,grant(c))).line(blocked)
                    .add(1,"免税四周",hint+"停止收税 28 日",blocked).add(2,"免役四周",hint+"停止征兵 28 日",blocked)
                    .add(3,"照章执行",hint+"得 60 银与两名新兵",!blocked.isEmpty()?blocked:full(c,2)?"须有两名空额":"")
                    .add(4,"出银代缴",hint+"代缴 60 银",!blocked.isEmpty()?blocked:fee(c,S/2));
                if(c.career.rank<6)f.add(5,"暂缓受封","以后可再申请");
            }
            case ALIAS->f.line("老妇：“人家都说韩二顺当上校尉了，我来看看他。”").line("老妇：“你不是二顺。”")
                .add(1,"当众还名","声望 −2 点，士气 +5 点").add(2,"继续顶名","付 60 银",missing(c,S/2))
                .add(3,"去最近的己方聚落寻人","将口信送到"+Folio.site(c,recipient(c,ALIAS)),deliveryBlock(c,ALIAS));
            case CROWNED->{
                if(storyKind==6&&c.compact.decrees.commons.well())f.line("老农：“纹章我们看不懂，诏书也念不全。可井塌那天是谁下去的，村里人都记得。”");
                f.line(switch(storyKind){
                    case 4->"原君主：“先别谢我。哪天你也想把它交出去了，再来谢。”";
                    case 5->"将军：“门是我给你开的。你可别叫我后悔。”";
                    case 6->"五地代表：“这些石头是从各村一车车运来的，分量不轻。您戴着它，也得担起这份分量。”";
                    default->speech(c,2,"从前我在这册子上找不到你的名字。现在整本都归你了，你拿好。");
                });
                if(c.compact.stones(c,2,false)>0)f.line("石匠：“抢来的石头，我也一样给您砌进去了。”");
                f.add(1,"自己戴上","王权 +10").add(2,"请村民代为戴上","各献石地民心 +10",
                    c.compact.stones(c,1,false)==0?"须有献石":"").add(3,"把冠放在名册上","王权 −5，离心 −10");
            }
            case BANNER->{
                f.line("旗布是旧的，还看得出原来那面旗的颜色。").line(speech(c,2,"旗上写什么名字？你想好了再说，写上去可就擦不掉了。"));
                if(serving(c)){
                    if(RanksTalk.audience(c))f.add(1,"当面辞别君主","君主交情 −2 点，守信 +2 点。不立即开战。");
                    else f.add(5,"写信辞别",(ServiceColours.monarch(c,c.career.realm)>=0?"君主交情 −2 点，":"")+"守信 +1 点。不立即开战。");
                    f.add(2,"连夜带本队离开","君主交情 −4 点，守信 −4 点。与原国敌对。");
                }
                else f.add(3,"我没有主君，就在这儿举旗","声望 +1 点");
                f.add(4,"收起旗","日后再选");
            }
            case ARREARS->{
                f.line(c.renown>=20?"士兵：“外头都在夸您。那能换几碗粥？我们饷钱还没见着呢。”":"士兵：“饷呢？拖了好几天了。家里还等着我捎钱回去呢。”")
                    .line("欠饷 "+debt+" 银").add(1,"补清欠饷","付 "+debt+" 银，忠诚 +5 点",missing(c,debt));
                f.orders.add(option(id,f.edition*31+c.day(),2,"请求宽限三天","第 "+(c.day()+3)+" 日自动扣清，逾期忠诚 −20 点",
                    c.renown<20?"声望须达 20 点":""));
                f.orders.add(releaseTerms(c,f.edition));
            }
            case MAIL->f.line(speech(c,2,letters()))
                .add(1,"照实写","声望 +1 点").add(2,"先写平安","士气 +5 点").add(3,"亲自送信","送到 "+Folio.site(c,recipient(c,MAIL)),deliveryBlock(c,MAIL));
            case FLAG->f.line(speech(c,1,"那面旗是别人夺的，可军需官把我的名字写上去了。")).add(1,"改正","声望 +1 点")
                .add(2,"将错就错","士气 −5 点").add(3,"两人都赏","付 12 银",missing(c,S/10));
            case CAPTIVE->f.line(speech(c,0,"那个俘虏跟我打听，咱们村的井水还甜不甜。")).add(1,"释放一人","声望 +1 点",c.company.prisoners>0?"":"无俘虏")
                .add(2,"用于交换","优先换回被俘同期",c.company.prisoners<=0?"无俘虏":cohort.captive()<0?"尚无被俘同期":full(c,1)?"须有空额":"")
                .add(3,"照旧关押","不作交换");
            case RECORD->record(c,f);
            case ERRAND->f.line(errand(c));
        }
        return f.sheet();
    }
    private void deliver(Campaign c,int id,int place){
        mission=id;deliverTo=place;
        if(c.here==place)arrived(c);
    }
    private void arm(Campaign c,int a,int gift){
        storyKind=0;
        if(!done(OATH)&&uncrowned(c)){
            royalOath=true;
            String words="募兵官：“那我照写了，军阶还按将军算。您请坐吧，站在这儿叫我心里实在发怵。”";
            if(ComradeLook.present(c,2))words+="\n"+RanksTalk.mate(2,"我来磨墨吧。要是嫌提笔麻烦，按个手印也能入册。");
            history(c,OATH,a,words+"\n募兵官：“吴大槐那一灶归您管。他探路去了，开饭才回来。”");
        }else if(!done(OATH)){
            String reply=a==1?"募兵官：“写末行。领饭也排最后，别来跟我抱怨。” "+speech(c,2,"末行也好。后头空着，还能接着往下写。"):
                "募兵官：“听好了，从今天起你叫韩二顺。点到了别发愣。” "+speech(c,0,"要是有人喊韩二顺，我们是看你，还是装没听见？");
            history(c,OATH,a,reply+" 募兵官：“你们跟吴大槐一灶吃饭。他在前头探路，开饭才回来。”");
        }
        alias=a==2;
        if(gift>0)c.gold+=gift;else fame(c,1);
        c.career.enlist(c);
    }
    private void roll(Campaign c,int a){
        String reply;
        if(a==1){ration=true;c.cargo[0]+=3;morale(c,10);reply="军需官：“吴大槐，一份。拿走，下一个。” "+speech(c,0,"给他盛好了，就放在那儿。谁也没动。");}
        else if(a==2){fame(c,1);c.career.merit+=2;reply="点名官：“村名写清楚。写错了，抚恤送不到他家。” "+speech(c,2,"知道。我慢点写。");}
        else{fame(c,2);c.gold-=S/10;morale(c,5);reply="点名官：“垫的？册子上可没有这一项。” "+speech(c,2,"那就在底下另写一行。");}
        history(c,ROLL,a,reply);
    }
    private void rear(Campaign c,int a){
        int site=c.here>=0?c.here:nearest(c,c.career.realm,false);
        if(a==1&&!c.mission.begin(c,FieldMission.REARGUARD,a,site))return;
        String reply;
        if(a==1){waiting=true;reply=speech(c,1,"下回换我断后。说好了啊，你不答应，我不让你走。");}
        else if(a==2){
            boolean named=ComradeLook.present(c,1);
            boolean won=cohort.guard(c,protectedRoll());
            if(won)c.career.merit+=2;
            String main=c.career.rebel()?"队伍":"大队";
            reply=!named?(won?"老卒：“守住了。水呢？先给我喝口水。”":main+"走脱了。断后的老卒没跟上来，等到天黑也没等着。"):status(1)==Cohort.DEAD?main+"走脱了。石满没回来，有人看见他倒在路口。":
                status(1)==Cohort.CAPTURED?"石满没跟上来。有人看见他被押走了，走的时候还在骂。":
                won?"石满：“怎么样，守住了吧！这回总该有人记得我了？”":"石满：“没打赢。可我没跑啊。你记着，我姓石。”";
        }else{
            c.gold-=S/10;morale(c,-5);
            reply=speech(c,0,"雇来的那两个人，叫什么名字？")+" 雇兵头：“钱都付过了，还打听这个干什么？”";
        }
        history(c,REAR,a,reply);
        if(a==1)c.note(c.mission.title()+"，"+c.mission.goal());
    }
    private void execute(Campaign c,int a){
        int realm=side=c.career.realm,ruler=king(c,realm),general=GENERAL[realm];
        var n=c.war.nations[realm];
        var q=c.compact;
        field=conflict(c);countdown=0;
        String reply;
        if(field){
            boolean guard=RanksTalk.objective(c,realm)<0;
            if(a==1){
                signal=-5;c.career.merit+=2;
                reply=RanksTalk.speak(RanksTalk.first(c,realm),guard?"搬完了？让他们眯一会儿，天亮照常出操。":"那就别磨蹭。天亮前给我攻下来。");
            }else if(a==2){
                signal=5;signalAt=c.time+PER_DAY;
                reply=RanksTalk.speak(RanksTalk.second(c,realm),guard?"好，今晚睡觉。明天再搬。":"好，等援军。再等一天，叫你的人先睡一觉。");
                c.command("wait",24,0);
            }else{mission=ORDERS;deliverTo=-1;reply=RanksTalk.scout(c,realm,guard);}
        }else if(a==1){
            if(realm==1&&StoryVariants.fighting(c,1,3))c.stories.warn(c,1);
            trust(c,ruler,10);trust(c,general,-10);n.authority=bound(n.authority+3);n.discord=bound(n.discord+5);
            reply=ANSWERS[realm][0];
            complete(c,realm,a,true);
        }else if(a==2){
            trust(c,general,10);trust(c,ruler,-10);n.authority=bound(n.authority-3);q.suspicion[realm]=bound(q.suspicion[realm]+10);
            reply=ANSWERS[realm][1];
            complete(c,realm,a,true);
        }else{
            reply="传令兵：“那我回去怎么说？这算谁的令？” 你：“算我的。写我的名字。”";
            mission=ORDERS;deliverTo=-1;
            c.stories.reserveOrder(general);
            switch(realm){
                case 0->{c.gold-=2*S;carry(c,true);}
                case 1->deliverTo=21;
                case 3->deliverTo=22;
                case 4->countdown=c.day()+3;
                case 5->deliverTo=31;
                case 7->deliverTo=42;
                default->carry(c,true);
            }
        }
        history(c,ORDERS,a,reply);
        if(alias)firstDay=c.day()+3;
    }
    private void carry(Campaign c,boolean success){
        int ruler=king(c,side),general=GENERAL[side];
        if(ruler>=0&&!c.compact.absent(c,ruler))trust(c,ruler,success?5:-5);
        var unit=lord(c,general);
        if(general!=ruler&&!c.compact.absent(c,general)&&unit!=null&&unit.faction==side)
            trust(c,general,success?5:-5);
        if(!field){
            if(success){
                var n=c.war.nations[side];n.discord=bound(n.discord-5);
                c.compact.suspicion[side]=bound(c.compact.suspicion[side]+5);
            }
            complete(c,side,3,success);
        }
        mission=deliverTo=-1;countdown=0;
        c.note( "两道命令"+(success?"已完成":"未完成"));
    }
    private void complete(Campaign c,int realm,int a,boolean success){
        if(!c.stories.militaryOrder(c,GENERAL[realm],a,success))return;
        int support=switch(realm){case 0,1->2;case 2->4;case 3,5,7->6;case 4->7;case 6->5;default->0;};
        if(success&&(support&1<<(a-1))!=0)c.compact.trace(realm,1);
    }
    private void acclaim(Campaign c,int a){
        int side=c.career.realm,lord=king(c,side);
        var n=c.war.nations[side];
        String reply;
        if(a==1){trust(c,lord,10);n.authority=bound(n.authority+3);}
        else{
            int change=a==2?20:5;c.compact.suspicion[side]=bound(c.compact.suspicion[side]+change);
            fame(c,a==2?5:2);
        }
        if(a==3){morale(c,10);reply=rollCall();}
        else if(!ServiceColours.nearby(c))reply=ColoursText.get("cheer.away."+a);
        else reply=lord==KING[side]&&!c.compact.absent(c,lord)?CHEERING[side][0]+"："+CHEERING[side][a]:
            RanksTalk.speak(LORDS[lord],a==1?"你往后退了半步，我看见了。行，还知道我在这儿。":"喊得可真齐。平时叫他们列队，也没这么齐。");
        history(c,CHEERS,a,reply);
    }
    private void grant(Campaign c,int a){
        if(a==5){clear(GRANT);return;}
        int i=grant(c);if(i<0)return;
        int realm=c.career.realm,king=king(c,realm);
        var q=c.compact;
        c.gold-=pledge(c);
        if(c.career.rank<6)q.decrees.landPromise&=~(1<<realm);
        c.career.grant=i;c.career.rank=6;c.career.yearOfSeal=c.day();c.career.rankDay=c.day();
        c.sites.get(i).lord=HOLDER;
        if(a==6){
            // Restoration is administrative. Preserve the original choice, exemptions and rewards.
            clear(GRANT);c.note("已复封至"+Folio.site(c,i));
            c.chronicle.add(c,0,"复封",Folio.site(c,i));return;
        }
        String text;
        if(a==1){
            q.decrees.waive(c,i,28);q.localAid(c,i,20);trust(c,king,-5);
            text="村老：“真不收？那今年不用把孩子送出去帮工了，能留在家里吃饭。”";
        }else if(a==2){
            q.decrees.exempt(c,i,28);q.localAid(c,i,10);q.suspicion[realm]=bound(q.suspicion[realm]+10);
            text="村老：“人不抽走就好。税我们慢慢凑，您别催得太紧。”";
        }else if(a==3){
            c.gold+=S/2;c.roster.recruit(c,0,2,i,Roster.LEVY);q.localAid(c,i,-10);trust(c,king,10);
            text="村老：“大人照规矩办，我们没话说。上一位也是这么办的。”";
        }else{
            c.gold-=S/2;q.localAid(c,i,15);trust(c,king,5);text="村老：“您替我们交了？先说清楚，这钱以后要不要还？”";
        }
        history(c,GRANT,a,text);
    }
    private void crown(Campaign c,int a){
        var n=c.war.nations[CROWN];String text;
        if(a==1){
            n.authority=bound(n.authority+10);
            for(int j=0;j<8;j++)if(c.war.adjacent(c,CROWN,j))trust(c,king(c,j),-5);
            text="士兵：“万岁！万岁！” "+speech(c,0,"你低一下头，让我瞧瞧。戴上这个，我都快认不出你了。");
        }else if(a==2){
            for(int i=0;i<48;i++)if(c.compact.stone(i)==1)c.compact.localAid(c,i,10);
            text="村老：“别动，别动。我手抖，戴歪了可不能怪我。”";
        }else{
            n.authority=bound(n.authority-5);n.discord=bound(n.discord-10);c.compact.care++;
            text=speech(c,2,"就搁这儿？那往后来见你的人，得先看见这些名字了。");
        }
        history(c,CROWNED,a,text);
    }
    private void raiseBanner(Campaign c,int a){
        if(a==4){clear(BANNER);c.note(speech(c,2,"那名字先不写。我给你留一行空着。"));return;}
        clearSignal();
        int prior=c.career.realm;
        String farewell=a==1?RanksTalk.leave(c):a==5?"传令兵：“信我送到。上头要是问您去哪儿了，我就说我光管送信。”":"";
        cancelOrder(c,true);colours.discharge(prior);
        if(prior>=0&&prior<8){
            trust(c,a==5?ServiceColours.monarch(c,prior):king(c,prior),a==2?-20:-10);
            if(a==2)c.compact.suspicion[prior]=bound(c.compact.suspicion[prior]+20);
        }
        if(a==3)fame(c,1);
        for(int i=OATH;i<=GRANT;i++)if(i!=ROLL)clear(i);
        c.honour.raised(c,a);
        c.compact.decrees.rise(c,prior,a==2);
        String reply=!farewell.isEmpty()?farewell:a==2?speech(c,1,"快走快走。这回再要断后，可没人替咱们了。"):
            speech(c,0,"就算扯旗另立，往后也得照旧先把弟兄们的口粮备足。");
        history(c,BANNER,a,reply);
    }
    private int exits(Campaign c){
        int total=0;for(int k=0;k<4;k++)total+=ordinary(c,k);
        return (total+4)/5;
    }
    private Stories.Option releaseTerms(Campaign c,int edit){
        int count=exits(c),capacity=c.capacity();
        var names=new java.util.StringJoiner("、");
        var men=c.roster.releases(c,count);
        for(var m:men){
            names.add(m.name);edit=(edit*1009+m.id)*31+m.revision();
            capacity-=4+(m.role==3?TroopKit.HORSE_LOAD:0);
        }
        String why=count==0?"没有可遣散的普通士兵":men.size()<count?"请先解除领队职务":
            Payroll.departure(c,capacity,c.company.escortFor(c.count()-count));
        return option(ARREARS,edit,3,"遣散愿走者","遣散两成普通士兵，共 "+count+" 人，清除欠饷"+
            (names.length()>0?"。离队名单为"+names:""),why);
    }
    private void arrears(Campaign c,int a){
        String text;
        if(a==1){pay(c);loyalty(c,5);text="“嗯，数目对。这可比听人夸你强多了。”";}
        else if(a==2){payday=c.day()+3;text="“三天就三天。日子我们也会数，你别装忘了。”";}
        else{
            c.roster.discharge(c,c.roster.releases(c,exits(c)));
            checkWitnesses(c);
            debt=0;text="“我不恨你。可家里也等着吃饭，我得回去了。”";
        }
        history(c,ARREARS,a,"士兵："+text);
    }
    private void chores(Campaign c,int id,int a){
        String reply="";
        switch(id){
            case MAIL->{
                if(a==1){
                    fame(c,1);reply=speech(c,2,"我写了四遍，想换个说法。换来换去，还是‘阵亡’。");
                    if(ration&&outcome[ACCOUNT-SERVICE]==2&&ComradeLook.present(c,2))
                        reply+="\n"+RanksTalk.mate(2,"信照实写了，册子上他可还活着。哪天他家里人找来，你自己说。");
                    if(ration)raise(ACCOUNT);
                }
                if(a==2){morale(c,5);reply=speech(c,2,"那就写平安。信走得比消息快，先让他们睡几天好觉。");}
                if(a==3){deliver(c,MAIL,recipient(c,MAIL));reply="亲自送信";}
            }
            case FLAG->{
                if(a==1){fame(c,1);reply=speech(c,1,"行，改就改。下回我真夺一面，你可得看着。");}
                else if(a==2){morale(c,-5);cohort.quicker=true;reply=speech(c,1,"赏钱倒是挺沉。就是揣在身上，怎么都不舒服。");}
                else{c.gold-=S/10;morale(c,5);reply=speech(c,1,"那我请人家喝酒去。旗本来就是人家夺的，算我还的。");}
            }
            case CAPTIVE->{
                if(a==1){c.company.drop(c,1);fame(c,1);c.compact.care++;reply="俘虏：“真放我走？那井水甜不甜，我回去替你尝一口。”";}
                else if(a==2){
                    int i=cohort.captive();
                    cohort.exchange(c,i);
                    reply="俘虏：“拿我换一个人？我还当自己不值这个价呢。”";
                    if(i>=0&&cohort.status[i]==Cohort.READY)reply+="\n"+RanksTalk.exchange(i);
                }
                else reply=speech(c,0,"我没跟那俘虏说实话。咱们村的井，去年就发苦了。");
            }
            case ALIAS->{
                if(a==1){fame(c,-2);morale(c,5);alias=false;reply="老妇：“你不是他，那他兴许还活着。我回家接着等。”";}
                else if(a==2){c.gold-=S/2;reply="老妇：“钱我收下。名字是借你的，用完了记得还。”";}
                else{deliver(c,ALIAS,recipient(c,ALIAS));reply="送达口信";}
            }
        }
        history(c,id,a,reply);
    }
    void choose(Campaign c,int id,int a,String label){
        if(id==EXILE){colours.answer(c,a);return;}
        if(id==OATH&&asked(OATH)&&colours.pending()){
            clear(OATH);
            if(a==6)c.career.enlist(c);else colours.reconsider(c);
            return;
        }
        if(id>=350&&id<=352){cohort.choose(c,id,a);checkWitnesses(c);return;}
        if(id==SERVICE&&a==4){
            if(directPay()&&c.gold>=debt){int paid=debt;pay(c);c.note("补发欠饷 "+paid+" 银");}
            return;
        }
        if(id==SERVICE){request(c,a==1?OATH:a==2?GRANT:BANNER);return;}
        if(id<301||id>RECORD||!asked(id))return;
        if(id!=RECORD&&!done(id))decisions[id-SERVICE]=label;
        int level=id-OATH;
        switch(id){
            case INTRO->{
                history(c,INTRO,a,DEPARTURE);
                if(a==1)request(c,OATH);
            }
            case OATH->{
                if(a==3){clear(OATH);if(asked(INTRO))clear(INTRO);c.note("募兵官：“册子明天还在这儿。想好了自己来，我可不去找你。” "+speech(c,0,"那咱们先做买卖吧。得先学会算本钱，别头一天就赔光。"));return;}
                if(asked(INTRO)){
                    decisions[INTRO-SERVICE]="申请投军";
                    history(c,INTRO,1,DEPARTURE);
                }
                arm(c,a,a==2?24:0);
            }
            case ROLL->roll(c,a);
            case REAR->rear(c,a);
            case SHARE->{
                String line;
                if(a==1){morale(c,5);line=speech(c,0,"一人少吃一口，就都有饭吃。碗拿过来，别挤。");}
                else if(a==2){c.gold-=S/10;loyalty(c,10);line=speech(c,1,c.career.rebel()?"你这头儿怎么当的？兜里比新兵还干净。":"你这队正怎么当的？兜里比新兵还干净。");}
                else{int v=village(c,-1,false);c.cargo[0]+=10;c.compact.localAid(c,v,-10);line="村民：“拿吧，拿吧。上回来的人，也说只拿这一次。”";}
                history(c,SHARE,a,line);if(ration)raise(ACCOUNT);
            }
            case ACCOUNT->{
                if(a==1){c.gold-=S/10;fame(c,1);ration=false;}else fame(c,-1);
                history(c,ACCOUNT,a,a==1?"军需官：“好，账平了。吴大槐的名字，今天才算真划掉。”":"军需官：“推给前任？人都死了，又不能来跟你们吵。真会挑。”");
            }
            case ORDERS->execute(c,a);
            case CHEERS->acclaim(c,a);
            case GRANT->grant(c,a);
            case CROWNED->crown(c,a);
            case BANNER->raiseBanner(c,a);
            case ARREARS->arrears(c,a);
            case MAIL,FLAG,CAPTIVE,ALIAS->chores(c,id,a);
            case RECORD->completeRecord(c,a);
        }
        if(level>=2&&level<=5&&done(id)&&c.career.rank<level)c.career.award(c,level);
        if(stationed(c)&&!c.mission.active())prepare(c);
    }
    /** Version zero saves keep property and old thresholds already earned. */
    public void migrate(Campaign c){
        if(c.storyVersion>=1)return;
        int rank=c.career.rank;
        int[] oldMerit={0,0,2,6,11,18},oldFame={0,0,2,6,12,20};
        if(serving(c)&&rank>=1&&rank<5&&c.career.merit>=oldMerit[rank+1]&&c.renown>=oldFame[rank+1]&&
            (rank<4||c.career.distinctions>0))c.career.rank=++rank;
        if(rank>=2){
            int band=Math.min(5,rank);
            c.renown=Math.max(c.renown,band==2?5:Career.STANDING[band]);
            c.career.merit=Math.max(c.career.merit,Career.NEED[band]);
            battles=Math.max(c.battles,Career.BATTLES[band]);
            sieges=Math.max(sieges,band==5?3:0);
        }else battles=c.battles;
        for(int k=0;k<8;k++){
            var bond=c.tales.links[k];
            bond.trust=Math.min(20,bond.trust);
            if(c.tales.with(k)){bond.trust=Math.max(3,bond.trust);c.stories.joined(k);}
        }
        oldRank=rank;
        if(c.career.lastJoin>=0||rank>=1){enlisted=true;former=c.career.realm;entered=battles;}
        cohort.bind(c);
        for(int id=OATH;id<=SHARE;id++)outcome[id-SERVICE]=1;
        for(int id=ORDERS;id<OATH+rank;id++)outcome[id-SERVICE]=1;
        if(rank==7)c.compact.decrees.legacy(c);
        recap=1;raise(RECORD);c.storyVersion=1;
    }
    private void record(Campaign c,Folio f){
        f.line(speech(c,2,"前头几页是空的。你慢慢想，记得多少，我就写多少。"))
            .line("这里只补记经历，不发奖励，也不改变兵力。");
        switch(recap){
            case 1->f.add(1,"逐条补写","投军姓名、首次点名、断后方式").add(2,"照常理补上","真名、如实报亡、自己断后");
            case 2->f.add(1,"用真名投军","军籍姓名").add(2,"替逃兵应名","韩二顺");
            case 3->f.add(1,"替吴大槐答到","军粮册").add(2,"如实报亡","首次点名").add(3,"垫付抚恤","首次点名");
            case 4->{for(int a=1;a<=3;a++)f.add(a,REAR_CHOICES[a-1],"断后方式");}
        }
    }
    private void completeRecord(Campaign c,int a){
        revision[RECORD-SERVICE]++;
        if(recap==1&&a==1){recap++;return;}
        if(recap==1){alias=ration=false;outcome[ROLL-SERVICE]=2;}
        if(recap==2){alias=a==2;outcome[OATH-SERVICE]=a;recap++;return;}
        if(recap==3){ration=a==1;outcome[ROLL-SERVICE]=a;recap++;return;}
        if(recap==4)outcome[REAR-SERVICE]=a;
        recap=0;
        replies[OATH-SERVICE]=alias?"韩二顺":"真名入伍";
        replies[ROLL-SERVICE]=ration?"替吴大槐答到":outcome[ROLL-SERVICE]==3?"垫付抚恤":"如实报亡";
        replies[REAR-SERVICE]=REAR_CHOICES[outcome[REAR-SERVICE]-1];
        history(c,RECORD,a,"前头几页是空的。你慢慢想，记得多少，我就写多少。");
        if(oldRank>=4&&oldRank<=7){
            storyKind=oldRank==7?1:0;raise(OATH+oldRank);
        }
    }
    public boolean valid(Campaign c){
        if(colours==null||!colours.valid(c,former,asked(OATH)))return false;
        if(cohort==null||!cohort.valid(c)||outcome==null||outcome.length!=19||replies==null||replies.length!=19||decisions==null||decisions.length!=19||
            revision==null||revision.length!=19||battles<0||sieges<0||entered<0||former< -1||former>8||recap<0||recap>4||
            oldRank<0||oldRank>7||firstDay<0||side< -1||side>8||deliverTo< -1||deliverTo>=48||shortfall<0||
            debt<0||payday<0||storyKind<0||storyKind>6||(pending&~((1<<19)-1))!=0||
            signal!=0&&(signal!=5&&signal!=-5||side<0||side>=CROWN)||signalAt<0||
            signalAt>0&&(signal!=5||signalAt>(long)c.time+PER_DAY)||
            mission!=-1&&mission!=MAIL&&mission!=ALIAS&&mission!=ORDERS||
            (mission==MAIL||mission==ALIAS)&&deliverTo<0||mission==-1&&deliverTo!=-1||
            mission==ORDERS&&(side<0||side>=8||countdown<0||!field&&deliverTo<0&&countdown==0))return false;
        for(int n=0;n<19;n++)if(outcome[n]<0||outcome[n]>5||revision[n]<0||
            decisions[n]!=null&&decisions[n].length()>100||replies[n]!=null&&replies[n].length()>256)return false;
        return true;
    }
}
