package cn.blockcrown.sim;

import java.util.SplittableRandom;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.StoryWork.*;
import static cn.blockcrown.sim.ChapterResults.number;

/** Persistent facts of the personal expeditions. Only the accepted order or an
 * authenticated field receipt changes these facts. Map portraits, evidence pages
 * and signed offers are read-only, even while a deadline is counting down. */
public final class ChapterTasks {
    public static final int FEE=160;
    static final String LITERAL="弥罗的信任增加 1 点。他同行时，签驿信前会直接念原话。";
    static final String SELECTIVE="弥罗同行时，国家提案接受值增加 10 点。他只说驿信大意，签字前可问原话。";
    static final String SELECTIVE_ENTRY="弥罗同行时，提案接受值增加 10 点。签驿信前可问原话。";
    static final String CONNECTION="赫连生赶回来要报的那道闸，和牵着井水涨落的是同一道。";
    // New entries append: these positions are the saved signature and receipt bits.
    private static final int[] CODES={122,123,232,423,441,512,521,543,544,721,1013,1221,1311,1322,1412,541,542};
    static boolean translation(int code){return code>=541&&code<=544;}
    private static int bit(int code){
        for(int i=0;i<CODES.length;i++)if(CODES[i]==code)return 1<<i;
        return 0;
    }
    static boolean route(int code){return code==1013||code==1221||code==1322;}
    static boolean field(int code){return switch(code){
        case 122,123,232,423,441,521,721,1311,1412->true;
        default->false;
    };}
    static int site(int code){return switch(code){
        case 122,123->19;case 232->9;case 423,441->24;case 521->32;
        case 541,542,543,544->21;case 721->46;case 1013->4;case 1221->8;
        case 1311->18;case 1322->16;case 1412->15;
        default->-1;
    };}
    private int started,finished,successful,serial;
    boolean signed(int code){return (started&bit(code))!=0;}
    boolean done(int code){return (finished&bit(code))!=0;}
    boolean passed(int code){return (successful&bit(code))!=0;}
    private int clerkRoll,pathRoll;
    // Keep each witness's first roll across withdrawal and re-signing.
    private boolean clerkDrawn,pathDrawn;
    private int punishedAt,ledgerExit;
    boolean thumb,recanted,punished,returned;
    int bereaved;
    boolean disclosed,exposed,statement;
    private int prisoner;
    private int guardUntil;
    int warehouse,questioned;
    boolean causedLoss,requests;
    // Record the situation on the day the ninth key changed hands. Older
    // saves contain the original reply only. The current post stays dynamic.
    private boolean keysHidden;
    int nextSoup;
    private int nextRequest;
    int shoal,nextTide;
    boolean late,asked;
    int trackHours;
    boolean badge,joinedSluice;
    private int saddleAt;
    int trial;
    boolean waived;
    int sailorRetry;
    boolean halfPay;
    private int questions,bellUntil;
    boolean displaced,spotted;
    int newDoor;
    private int sessions,hot,soft,concessions,termsAt,inspection,breachRolls;
    int negotiateUntil;
    boolean accord,renewal,repaired,broken;
    private boolean tideRead,legacyTeacher,assemblyTreaty;
    private static int roll(Campaign c,int code){
        // Each signature has its own immutable draw, independent of menu reads
        // and unrelated random events in the campaign.
        return new SplittableRandom(c.seed^((long)code<<32)^c.time).nextInt(100);
    }
    private static void log(Campaign c,String title,String detail){
        c.note(RanksTalk.plus(title,detail));
        c.chronicle.add(c,0,title,detail);
    }
    private static void faith(Campaign c,int k,int delta){
        var link=c.tales.links[k];
        link.trust=Math.min(20,Math.max(0,link.trust+delta));link.revision++;
    }
    private static void evidence(Campaign c,int side){
        ChapterTasks t=c.stories.tasks;
        int extra=side==2&&t.statement?2:side==1&&t.done(123)&&!t.recanted||side==7&&t.badge?1:0;
        c.compact.exhibit(side,t.evidence(side),extra);
    }
    public int evidence(int side){
        return switch(side){
            case 1->done(122)?passed(122)?3:2:done(123)?recanted?2:4:0;
            case 2->(statement?2:0)+(disclosed?2:exposed?0:done(232)?1:0);
            case 4->warehouse;
            case 7->(done(721)?passed(721)?3:saddleAt==0?1:0:0)+(badge?1:0);
            default->0;
        };
    }
    String exhibit(int side){
        return switch(side){
            case 1->done(122)?passed(122)?"渡账原件（证力 3 点）"+(returned?"，已归还":""):"渡账誊抄（证力 2 点）":
                done(123)?(recanted?"渡账（证力 2 点），口供作废":"渡账原件（证力 3 点）、口供（证力 1 点）")+
                    (thumb?"，已按手印":"，未按手印"):"";
            case 2->(statement?"赛尔证言（证力 2 点）":"")+(statement&&done(232)?"、":"")+
                (disclosed?"鹿道图与苔雁证言（证力 2 点）":exposed?"鹿道图作废":done(232)?"鹿道图（证力 1 点）":"");
            case 4->switch(warehouse){
                case 3->"粮袋封条（证力 3 点）";case 2->"满仓证言（证力 2 点）";
                case 1->"第九仓有重兵（证力 1 点）";default->"";};
            case 7->done(721)?(passed(721)?"鞍布（证力 3 点）":saddleAt>0?"鞍布（待送达）":"鞍布（证力 1 点）")+
                (badge?"、大户腰牌（证力 1 点）":""):"";
            default->"";
        };
    }
    public boolean keys(){return passed(441);}
    public boolean doubled(Campaign c){return guardUntil>c.time;}
    public boolean taught(){return done(542)||done(544)||legacyTeacher;}
    boolean restoreTeacher(Stories stories){
        if(!stories.retained(5)||taught())return false;
        // The older book kept the decision to teach, without a meeting receipt.
        // This is a local service only: never replay a truce or a town reward.
        legacyTeacher=true;
        return true;
    }
    public boolean watchman(){return displaced;}
    public int guardQuestions(){return questions;}
    public int tideClues(){return shoal;}
    public boolean forest(){return passed(1311);}
    public boolean canPass(Campaign c){return forest()&&!waived&&c.domain.hostile(c.career.realm,c.compact.decrees.effective(2));}
    public boolean pass(Campaign c){
        if(!canPass(c))return false;
        waived=true;return true;
    }
    public static boolean heldPass(Campaign c){
        Site pass=c.sites.get(24);
        return pass.faction==4||pass.faction==c.compact.decrees.effective(4)||pass.lord==Dominion.HOLDER;
    }
    public double shortage(Campaign c,int site){
        if(!keys()||site<24||site>29)return 1;
        Site place=c.sites.get(site);
        if(place.faction!=4&&place.faction!=c.compact.decrees.effective(4)&&place.lord!=Dominion.HOLDER)return 1;
        return heldPass(c)?.5:.75;
    }
    public double caravan(int site){
        return taught()&&isPort(site)?.7:1;
    }
    private static boolean isPort(int site){return site==30||site==32||site==33||site==35;}
    public int waterSeconds(int site,int seconds){return tideRead&&isPort(site)?seconds*6/5:seconds;}
    public boolean selective(Campaign c){return c.tales.with(5)&&c.stories.choice(5,1)==2;}
    public int bonus(Campaign c,boolean diplomacy){
        return selective(c)||diplomacy&&c.stories.serving(5)&&c.tales.with(5)?10:0;
    }
    public boolean talks(){return sessions>0&&sessions<=3;}
    public static String envoy(Campaign c,boolean second){
        var d=c.compact.decrees;
        int faction=d.effective(second?3:1);
        String country=faction==Dominion.CROWN?d.name():nation(faction);
        return country.substring(0,2)+"使者";
    }
    public int topic(){return Math.max(0,Math.min(2,sessions-1));}
    public int posture(){return hot<=45?0:hot<=65?1:2;}
    int deadline(){return bellUntil;}
    static int nextHour(Campaign c,int hour){
        return c.time+1+Math.floorMod(hour*PER_HOUR-c.time-1,PER_DAY);
    }

    // Return a specialized plan only for new signatures. Previously signed
    // journeys keep their original stops, payments and reporting action.
    static Plan plan(Campaign c,int code){
        if(bit(code)==0||c.stories.legacyTask(code))return null;
        if(code==423&&c.fronts.ninth)return new Plan().require(false,"第九仓已经开过");
        Plan p=new Plan().at(site(code));
        String how=switch(code){
            case 122->"22 时至次日 4 时可进，用时 3 小时。被擒另耗 4 小时。";
            case 123->"6 时至 19 时可进，用时 1 小时。账房可能改口。";
            case 232->"同行走访三处，用时 2 小时。";
            case 423->"19 时至次日 6 时可进，守卫在 0 时换岗。潜行耗时 3 小时，会增加猜忌。";
            case 441->"亲手交钥匙需 2 小时。赫娅将离队，你将不能调粮。";
            case 512->SELECTIVE;
            case 521->"退潮时下滩，用时 3 小时。迟归会受伤。";
            case 541,542->"议和共三题，用时 4 小时。"+(code==541?"弥罗留队":"弥罗将离队")+
                "。七日内两国交过战，或你正为其中一国效力，照实译谈不成。";
            case 543->"议和共三题，用时 4 小时。弥罗留队。磨平措辞有毁约之忧。";
            case 544->"议和共三题，用时 4 小时。弥罗将离队，毁约后无法补救。";
            case 721->"20 时出发，次日 5 时前走完七段路。提灯容易遇上打手。";
            case 1013->"从双桅镇护送到海崖村，酬金归水手。商船可能遇袭。";
            case 1221->"从雾峡堡经青禾村，五天内运到石泉村。载货会减速，提防巡兵。";
            case 1311->"追踪、背人、静步，共用 4 小时。失手也要救人。";
            case 1322->"从银杉镇押到雾峡堡，途中要防劫囚。与乌尔夫的交情减少 2 点。";
            case 1412->"21 时至次日 3 时可进，用时 2 小时。被撞见会增加猜忌。";
            default->throw new IllegalArgumentException("chapter "+code);
        };
        if(translation(code)&&c.compact.finalPeace())how="会盟已经签约，直接成约，不留隐患。";
        if(code==123||code==1221)p.purse=p.price=FEE;
        if(code==123)p.require(c.hour()>=6&&c.hour()<19,"白天 6–19 时再来");
        if(route(code))p.condition=c.routes.blocked(c,code);
        if(code==512)return p.trial(TASK,how);
        return p.trial(TASK,route(code)?how:c.sites.get(site(code)).name+"，"+how);
    }
    void sign(Campaign c,int code){
        started|=bit(code);
        if(route(code)){c.routes.start(c,code);return;}
        switch(code){
            case 512->mark(code,true);
            case 123->{if(!clerkDrawn)clerkRoll=roll(c,code);clerkDrawn=true;}
            case 232->{if(!pathDrawn)pathRoll=roll(c,code);pathDrawn=true;}
            case 541,542,543,544->{
                if(c.compact.finalPeace()){unanimous(code);return;}
                sessions=1;
                int a=c.compact.decrees.effective(1),b=c.compact.decrees.effective(3);
                renewal=!c.domain.hostile(a,b)&&!c.war.suspended(a,b);
                hot=60+(c.routes.recent(c)?10:0)+(c.career.realm==a||c.career.realm==b?10:0);
                breachRolls=roll(c,code)+100*roll(c,code+10000)+10000*roll(c,code+20000);
            }
        }
    }
    static boolean optional(int code){
        return code==122||code==123||code==232||code==423||code==441;
    }
    /** An unfinished personal signature can also lapse on permanent separation.
     * Settled evidence, timed consequences, and the court's own journeys survive. */
    boolean abandon(int code,boolean departing){
        if(!signed(code)||done(code)||!optional(code)&&(!departing||code>=800))return false;
        started&=~bit(code);
        // Older saves already contain these draws, but no dedicated marker.
        if(code==123)clerkDrawn=true;
        if(code==232)pathDrawn=true;
        if(translation(code)){
            // The chronicle keeps the actual exchanges. No treaty was signed.
            sessions=hot=soft=concessions=breachRolls=0;
            renewal=false;
        }
        if(code==521)nextTide=0;
        return true;
    }
    void mark(int code,boolean won){
        int mask=bit(code);finished|=mask;
        if(won)successful|=mask;
    }
    private static String reply(int code){
        return StoryText.ALL[code/100].chapters()[code/10%10-1].answers()[code%10-1].reply();
    }
    static final String HIDDEN_KEYS="钥匙大伙儿都藏好了，锁还挂在仓门上。我和他们留在雪脂村看守账本，你路过时可以来找我。";
    static final String HIDDEN_NOTE="九户各持一钥，钥匙暂藏。赫娅在雪脂村守账，不能调粮。";
    static String inkReply(boolean marked){
        return marked?"行，手印按了，墨也干了。往后这人要是想改口，叫他先看看自己那根手指头。":
            "话是说了，手印可没按。你给钱他就开口，换个人给钱，他也能改口。这份口供先别太当真。";
    }
    static String loftReply(int proof){
        return switch(proof){
            case 3->"仓里全是粮，堆得满满当当。封条你收好，别沾了雪，上面的字还有用。";
            case 2->"先歇口气。仓里装得满满的，你亲手查验过，这就作数。封条没了就没了吧，你手上还沾着麦灰呢。";
            default->"要真是空仓，用得着这么多人守？先记下来，光这一条就够他们头疼的。";
        };
    }
    static String pathNote(int answer){
        return answer==1?"你答‘路过’，遗属没有再问。赛尔也认得这条路。":
            "你答‘来看看’，遗属指给你看地上的灰，没有再问。赛尔也认得这条路。";
    }
    String response(int code){return reading(code).full();}
    Stories.Reading reading(int code){
        if((code==541||code==542)&&done(code)&&!passed(code))return unsigned(code);
        return Stories.Reading.voice(answerText(code));
    }
    private String answerText(int code){
        if(!done(code))return "";
        if(code==123)return inkReply(thumb);
        if(code==423)return loftReply(warehouse);
        if(code==441&&keysHidden)return HIDDEN_KEYS;
        // A visit to the ferry can recover clues, but cannot retrospectively
        // turn a silent night at the tower into a confession to the duke.
        if(code==1412&&spotted&&passed(code)&&questions>0)
            return "昨晚有人在门房外头转悠，守夜的也多了嘴。人我打发走了。你听见什么，都给我烂在肚子里。";
        if(passed(code))return reply(code);
        return switch(code){
            case 122->ledgerFailure(ledgerExit);
            case 543->"好听的我都替他们说了，人家还是要动刀。我不走，下回接着磨。";
            case 544->"两边都不肯听劝，再谈下去也没有用。我先回村教孩子们认潮水了。";
            case 721->"名字打听着了，怎么死的还没有。先别跟他家里人什么都说，等咱们弄清楚。";
            case 1221->"日子过了，石泉村的磨还空着。送不到，你该早点叫人告诉我。";
            case 1311->"人救回来了，就不算白跑一趟。至于驯鹿的事，等你歇过来，改天再接着练。";
            case 1322->"我求你放人，你不肯。如今跑了，外头倒都以为是我干的。";
            case 1412->"昨晚有人在门房外头转悠。门房换了人，你也少往那边走。";
            default->reply(code);
        };
    }
    static final String STOCK_NOTE="袋口的封条少了一张，背面写着第二个地名：旧矿营。";
    static String ledgerFailure(int result){
        return switch(result){
            case 1->"被巡夜的撞见了吧？幸好账本没丢。没办法，还是老老实实抄一份吧。";
            case 2->"动作倒是轻，可惜拿错了本子。看来还是得老老实实抄一份。";
            default->"东西没拿成，脱身倒挺快。看来还是得老老实实抄一份。";
        };
    }
    static final String UNSIGNED="两边的话都带到了，约没签成，刀还搁在桌上。这一回，谁也没说自己听错了。";
    static String failedTranslation(int code){return unsigned(code).full();}
    private static Stories.Reading unsigned(int code){
        return new Stories.Reading(UNSIGNED,
            code==541?"我一个字没改，人全走光了。好在桌子没掀。这差事我还干，下回再把他们请回来坐。":
            "话都译完了，没人肯签。好吧，这回总赖不到我头上。我回去教孩子们认潮水。", "");
    }
    String details(int code){
        if(!done(code))return "";
        return switch(code){
            case 122->exhibit(1)+(passed(code)?"\n落帆村民心减少 5 点，老温的信任减少 1 点。":"\n民心与信任不变。");
            case 123->exhibit(1)+"\n已付 "+FEE+" 银";
            case 232->pathNote(bereaved)+"\n苔雁的信任增加 1 点。\n"+exhibit(2);
            case 423->(passed(code)?STOCK_NOTE+"\n":"")+exhibit(4)+"\n霜隘猜忌增加 "+
                ((passed(code)?3:8)+(causedLoss?3:0))+" 点。";
            case 441->keysHidden?HIDDEN_NOTE:
                "九户各持一钥，至少五户到齐才能开仓。赫娅守账，不能调粮。";
            case 512->SELECTIVE_ENTRY;
            case 521->"粮货被分批运走，追查付钱的人。"+(shoal==7?"已记下车辙去向。":"")+(late?"涨潮迟归，负伤两天。":"");
            case 541,542,543,544->(assemblyTreaty?"会盟已签约":accord?"已成约，停战 30 天":"未成约")+"。\n"+
                (code%2==1?"弥罗任外交官":"弥罗回村教潮表，沉锚村繁荣增加 5 点。");
            case 721->"追踪 "+trackHours+" 小时。\n"+exhibit(7)+(badge?"\n七天内在牧鹿村买货要多付一成。":"")+
                (joinedSluice?"\n已关闸，详见泽娜《水位》。":"");
            case 1013->halfPay?"酬金抵半饷，莫德的交情增加 1 点。":"酬金抵全饷，莫德的交情增加 2 点。";
            case 1221->passed(code)?"石泉村已收粮，民心增加 5 点。":"未按期送达，石泉村繁荣减少 3 点，本幕未得抄本。";
            case 1311->"牧户获救。试炼完成 "+Integer.bitCount(trial)+"/3 项，乌尔夫的交情增加 "+
                (passed(code)?"2 点，银杉巡哨放行。":"1 点。");
            case 1322->(passed(code)?"赛尔在押，伊蕾娜的交情增加 2 点。":"赛尔在逃，伊蕾娜的交情减少 1 点。")+
                (statement?"\n赛尔证言（证力 2 点）":"");
            case 1412->clues()+(spotted?"\n斐里斯的猜忌增加 3 点，守夜人已调往白石渡。":"");
            default->"";
        };
    }
    String memory(int code){
        String spoken=response(code);
        if(code==1322&&!passed(code))
            spoken=StoryText.ALL[13].chapters()[1].answers()[1].undertaking()+"\n"+spoken;
        return RanksTalk.plus(spoken,details(code));
    }
    String clues(){
        String result=questions==0?"未取得警钟线索":"本来该响的，可它没响。";
        if(questions>=2)result+="\n钟舌早被人取走（布岑旧案）。";
        if(questions>=3)result+="\n锁门的命令来自堡内。";
        return result;
    }
    /** All elapsed time is charged by FieldMission after removing its ticket.
     * No mutable accumulator survives an interruption or another encounter. */
    public int hoursAfter(Campaign c,ChapterBattle b,int outcome){
        if(b==null)return 0;
        return switch(b.code){
            case 122->3+(b.extra==1?4:0);
            case 123->1;
            case 232,441,1412->2;
            case 423,521->3;
            case 721->Math.max(7,Math.min(9,b.extra));
            case 1311->4;
            default->0;
        };
    }
    // A quiet departure consumes only the current field ticket and time. Keep
    // the signature, its first roll and any fee until completion or cancellation.
    static String departure(int code,int hours,int progress){
        String note=switch(code){
            case 122->"老温：「人家没发觉就好。账还在屋里，改天夜里再来吧。」\n约定保留";
            case 123->"账房：「钱先放我这儿。你想好了再来问。」\n不再收钱";
            case 232->"苔雁：「今天就到这儿吧。梁在那儿，跑不了。」\n下回从焦梁重来";
            case 423->"赫娅：「没惊动人就好。仓又不会长腿，改天夜里再来。」\n猜忌不变";
            case 441->progress==0?"赫娅：「一把还没发呢，先都放我这儿。改天人齐了再来。」\n约定保留":
                "赫娅：「发出去的先还给我。少发一把，这仓就还是一个人说了算。」\n钥匙已收回";
            default->throw new IllegalArgumentException("Not an optional field task "+code);
        };
        return note+"，已过去 "+hours+" 小时";
    }
    private static boolean interrupted(Campaign c,ChapterBattle receipt,int hours){
        c.note(departure(receipt.code,hours,receipt.progress));
        return false;
    }
    boolean receipt(Campaign c,ChapterBattle b,int outcome){
        if(!field(b.code)||serial>=c.mission.serial||!signed(b.code))return false;
        serial=c.mission.serial;
        boolean won=outcome==FieldMission.SUCCESS;
        // Only the server's scene can advance these stages. A quiet retreat at
        // the blue banner is a valid exit after the objective, not after injury.
        boolean safe=outcome==FieldMission.WITHDRAW&&!b.alarm;
        int code=b.code;
        int hours=hoursAfter(c,b,outcome),end=c.time+hours*PER_HOUR;
        switch(code){
            case 122->{
                won|=safe&&b.progress==3&&b.stage==2&&b.extra==0;
                if(!won&&!b.alarm&&b.extra==0)return interrupted(c,b,hours);
                ledgerExit=b.extra==1?1:b.extra==2?2:0;
                won&=b.progress>=3&&!b.alarm&&ledgerExit==0;
                if(won){
                    c.compact.localAid(c,19,-5);faith(c,1,-1);
                    punishedAt=end+2*PER_DAY;
                }
            }
            case 123->{
                if(b.stage<2)return interrupted(c,b,hours);
                thumb=b.progress>0;won=true;
            }
            case 232->{
                if(!won||b.progress<3||b.extra<1||b.extra>2)return interrupted(c,b,hours);
                bereaved=b.extra;faith(c,2,1);
            }
            case 423->{
                won|=safe&&b.progress==3&&b.stage==2;
                if(!won&&!b.alarm)return interrupted(c,b,hours);
                won&=b.progress>=3&&!b.alarm;
                warehouse=won?3:b.progress>=3?2:1;causedLoss=b.fallen>0;
                PartnerActs.suspect(c.compact,4,(won?3:8)+(causedLoss?3:0));
                guardUntil=end+3*PER_DAY;
            }
            case 441->{
                won|=safe&&b.progress==9;
                if(!won||b.progress<9)return interrupted(c,b,hours);
                keysHidden=!heldPass(c);
            }
            case 521->{
                shoal|=b.flags&7;
                if(b.alarm)late=true;
                if(Integer.bitCount(shoal)<2){
                    nextTide=c.time+12*PER_HOUR;
                    c.note("沉锚村还留有 "+Integer.bitCount(shoal)+"/3 条线索，下次退潮再来。");
                    return false;
                }
                won=true;nextTide=0;
            }
            case 721->{
                trackHours=hoursAfter(c,b,outcome);
                won&=b.progress>=7&&end<nextHour(c,5);
                if(!won)saddleAt=nextHour(c,6);
                badge=(b.flags&4)!=0;
                if(badge){
                    var village=c.sites.get(46);
                    village.premiumUntil=Math.max(village.premiumUntil,end+7*PER_DAY);
                }
            }
            case 1311->{
                if(outcome==FieldMission.WITHDRAW){c.note("试炼尚未走完");return false;}
                trial=b.flags&7;won=trial==7;trust(c,5,won?8:3);
            }
            case 1412->{
                questions=Math.max(questions,Math.min(3,b.progress));
                if(b.alarm&&c.mission.site==15){
                    displaced=spotted=true;PartnerActs.suspect(c.compact,3,3);
                    if(questions==0)newDoor=end+3*PER_DAY;
                }
                if(done(1412)){
                    log(c,"白石渡的守夜人",clues());
                    return false;
                }
                if(!b.alarm&&questions==0){c.note("尚未向守夜人问话。");return false;}
                bellUntil=nextHour(c,6);
                if(bellUntil<end)bellUntil+=PER_DAY;
                c.note(clues()+"\n次日清晨再见斐里斯。");return false;
            }
        }
        mark(code,won);
        switch(code){
            case 122,123->evidence(c,1);
            case 232->evidence(c,2);
            case 423->evidence(c,4);
            case 721->evidence(c,7);
        }
        return true;
    }
    void routeResult(Campaign c,int code,boolean success){
        if(code==1013){
            if(!success){
                sailorRetry=c.time+5*PER_DAY;
                log(c,"莫德的护送任务失利",ChapterDocket.sunk(c));
                return;
            }
            halfPay=c.routes.sailorLosses()>10;
        }
        mark(code,success);
    }
    void after(Campaign c,int code){
        switch(code){
            case 441,542,544->{
                int mate=code==441?4:5;
                c.stories.depart(c,mate,true);
                c.tales.links[mate].site=mate==4?keyHome(c):32;
                if(mate==5){
                    var home=c.sites.get(32);
                    home.prosperity=bound(home.prosperity+5);
                }
            }
            case 541,543->c.stories.appoint(5);
        }
        if(!joinedSluice&&(code==721||code==722||code==723||code==611||code==612)&&
           c.stories.stage(6)>0&&c.stories.stage(7)>=2&&!c.stories.failed(7,2)&&(!done(721)||passed(721))){
            joinedSluice=true;log(c,"关闸",CONNECTION);
        }
    }
    void testify(Campaign c){statement=true;evidence(c,2);}
    void hearing(Campaign c,int front){
        if(front==1&&done(123)){
            int realm=c.compact.decrees.effective(1);
            boolean backed=c.war.nations[realm].ruler==KING[1]&&!c.compact.absent(c,KING[1])&&
                c.sites.get(19).faction==realm;
            int limit=(thumb?10:40)+(backed?10:0);
            if(clerkRoll<limit){
                recanted=true;evidence(c,1);
                log(c,"账房的口供作废",thumb?"手印是按着我的手按的":"那天收了钱，让我说什么，我就说什么。");
            }
        }
        if(front==0&&done(232)&&!disclosed&&!exposed&&(c.stories.heldSair()||c.compact.estates.sairDelivered()||pathRoll<30)){
            exposed=true;c.compact.localAid(c,9,-8);faith(c,2,-1);evidence(c,2);
            log(c,"赛尔的鹿道图作废","鹿道图作废了。不过赛尔为了拆穿你，把那天夜里走的路从头说了一遍。");
            if(c.tales.with(2))log(c,"苔雁","赛尔没说谎。那条路是我踩熟的。我一直没敢说。");
        }
    }
    boolean exposed(Campaign c){
        return done(232)?exposed:c.stories.choice(2,3)==2&&c.compact.publicCase(0);
    }
    // Military orders and a personal handover may share an act number.
    // New journeys record actual custody separately from the chapter label.
    boolean prisonerKnown(){return prisoner!=0;}
    boolean prisonerHeld(){return prisoner==1;}
    // Old value 3 now means escaped. The prisoner remains eligible for a later ambush.
    boolean escaped(){return prisoner==3;}
    void order(int choice){prisoner=choice==2?2:1;}
    void custody(int code,boolean failed){
        switch(code){
            case 222,1322->prisoner=failed?3:1;
            case 1323,1231->{if(!failed)prisoner=1;}
            case 1321,1232->{if(!failed)prisoner=2;}
        }
    }
    void disclose(Campaign c){
        disclosed=true;c.compact.localAid(c,9,-3);evidence(c,2);
        log(c,"苔雁的鹿道图","白桦驿民心减少 3 点。苔雁证言（证力 2 点）");
    }
    void giveBack(Campaign c){
        returned=true;c.compact.localAid(c,19,3);faith(c,1,1);
        log(c,"归还原账","落帆村民心增加 3 点，老温的信任增加 1 点。");
    }
    int keyHome(Campaign c){return heldPass(c)?24:27;}
    void aid(Campaign c,int amount){
        int site=keyHome(c);
        c.cargo[1]-=amount;
        var place=c.sites.get(site);
        place.stock[1]+=Math.min(place.space(1),amount);
        if(place.faction==c.compact.decrees.effective(4))FrontEvents.food(c,place.faction,amount/3);
        requests=false;c.compact.localAid(c,site,5);
        log(c,"给赫娅送粮","向"+place.name+"送去 "+amount+" 份小麦，民心增加 5 点。");
    }
    void soup(Campaign c){
        nextSoup=c.time+7*PER_DAY;c.morale=bound(c.morale+3);
        log(c,"白炬关的热粥","全队士气增加 3 点。");
    }
    void readTide(Campaign c){
        tideRead=true;c.note("沉锚村退潮时间为 5 时至 10 时和 17 时至 22 时。四港水上任务时限延长两成。");
    }
    private void unanimous(int code){
        sessions=4;accord=assemblyTreaty=true;
        concessions=inspection=negotiateUntil=0;mark(code,true);
    }
    boolean interpret(Campaign c,boolean soften){
        if(!talks())return false;
        int code=c.stories.taskCode(5);
        if(!translation(code)||code<=542&&soften)return false;
        int index=topic();
        if(soften){soft|=1<<index;concessions++;}
        hot-=code<=542?5:soften?15:3;
        c.chronicle.choice(c,0,ChapterDocket.ISSUES[index],ChapterDocket.WORDS[index],
            (soften?ChapterDocket.GENTLE:ChapterDocket.BLUNT)[index]);
        if(++sessions<=3)return false;
        accord=hot<=45;
        if(accord){
            c.routes.peace(c);
            termsAt=c.time+4*PER_HOUR;inspection=concessions>0?1:0;
        }
        mark(code,accord);
        return true;
    }
    private int remaining(Campaign c){
        // termsAt is set before the four-hour meeting has advanced the clock.
        return Math.max(0,Math.floorDiv(termsAt-4*PER_HOUR,PER_DAY)+31-c.day());
    }
    boolean revisiting(Campaign c){
        return negotiateUntil>0&&!c.stories.estranged(5)&&!c.routes.signedAccord(c)&&remaining(c)>0&&!StoryVariants.fighting(c,1,3);
    }
    void repair(Campaign c,boolean soften){
        if(!revisiting(c))return;
        if(!soften){c.gold-=FEE;concessions=0;}
        repaired=true;negotiateUntil=0;
        // This restores the original treaty. It does not mint a second
        // intervention or restart the checks that have already been made.
        c.routes.restorePeace(c,remaining(c));
        log(c,"白石渡和约恢复",soften?"磨平措辞":"保留棱角，赔礼花了 "+FEE+" 银。");
    }
    private void breach(Campaign c){
        negotiateUntil=0;inspection=0;
        if(!c.routes.breach(c))return;
        broken=true;c.renown=Math.max(0,c.renown-3);
        String detail=taught()?ChapterDocket.letter(c):ChapterDocket.LATE;
        log(c,"毁约，声望减少 3 点",detail);
        c.compact.news(c,1,21,"毁约",detail);
    }
    void tick(Campaign c){
        if(started==0)return;
        if(c.compact.finalPeace()&&talks()&&translation(c.stories.taskCode(5))){
            int code=c.stories.taskCode(5);unanimous(code);c.stories.taskFinished(c,code,false);
        }
        if(bellUntil>0&&c.time>=bellUntil){
            bellUntil=0;mark(1412,questions>0);
            c.stories.taskFinished(c,1412,false);
        }
        if(saddleAt>0&&c.time>=saddleAt){
            saddleAt=0;evidence(c,7);
            log(c,"送达牧鹿村的鞍布","赫连生的死因待查。鞍布（证力 1 点）");
        }
        if(punishedAt>0&&c.time>=punishedAt){
            punishedAt=0;
            if(!returned){punished=true;log(c,"落帆村","账房因丢账被罚");}
        }
        if(keys()){
            var link=c.tales.links[4];
            int place=keyHome(c);
            if(link.site!=place){link.site=place;link.revision++;c.note("赫娅已到"+c.sites.get(place).name);}
        }
        if((negotiateUntil>0||inspection>0)&&(c.routes.signedAccord(c)||remaining(c)==0||StoryVariants.fighting(c,1,3))){
            inspection=negotiateUntil=0;
            return;
        }
        if(negotiateUntil>0){
            if(c.time>negotiateUntil)breach(c);
            return;
        }
        if(inspection>0&&c.time>=termsAt+inspection*10*PER_DAY){
            int r=breachRolls%100;breachRolls/=100;
            if(++inspection==4)inspection=0;
            // A ratified replacement or an expired pause was handled before the draw.
            if(r<concessions*5){
                if(done(543)&&!repaired&&!c.stories.estranged(5)){
                    negotiateUntil=c.time+2*PER_DAY;
                    String plea=ChapterDocket.plea(c.tales.with(5));
                    log(c,"弥罗请你两天内赶到白石渡",plea);
                    c.compact.news(c,1,21,"重谈和约",plea);
                }else breach(c);
            }
        }
    }
    void day(Campaign c){
        if(keys()&&!requests&&c.time>=nextRequest&&c.war.nations[c.compact.decrees.effective(4)].food<30){
            requests=true;nextRequest=c.time+14*PER_DAY;
            String message=ChapterDocket.grain(keyHome(c));
            c.compact.news(c,4,keyHome(c),"赫娅求粮",message);
            log(c,"赫娅求粮",message);
        }
    }
    boolean valid(Campaign c){
        if((started>>>CODES.length)!=0||(finished&~started)!=0||(successful&~finished)!=0||
           serial<0||serial>c.mission.serial||signed(122)&&signed(123)||
           Integer.bitCount(started&(bit(541)|bit(542)|bit(543)|bit(544)))>1||
           clerkRoll<0||clerkRoll>=100||pathRoll<0||pathRoll>=100||punishedAt<0||
           thumb&&!done(123)||recanted&&!done(123)||returned&&!passed(122)||
           bereaved<0||bereaved>2||prisoner<0||prisoner>3||disclosed&&exposed||disclosed&&!done(232)||exposed&&!done(232)||
           ledgerExit<0||ledgerExit>2||ledgerExit!=0&&!done(122)||
           guardUntil<0||warehouse<0||warehouse>3||questioned<0||questioned>3||
           (keysHidden||requests)&&!keys()||nextSoup<0||nextRequest<0||shoal<0||shoal>7||nextTide<0||trackHours<0||trackHours>9||
           saddleAt<0||trial<0||trial>7||waived&&!forest()||sailorRetry<0||questions<0||questions>3||
           bellUntil<0||newDoor<0||sessions<0||sessions>4||hot<0||hot>80||soft<0||soft>7||
           concessions<0||concessions>3||termsAt<0||inspection<0||inspection>3||breachRolls<0||
           breachRolls>=1000000||negotiateUntil<0||tideRead&&!taught())return false;
        for(int code:CODES){
            if(!signed(code))continue;
            int k=code/100,act=code/10%10;
            if(done(code)){
                if(c.stories.choice(k,act)!=code%10)return false;
            }else if(code!=1013||sailorRetry==0){
                if(c.stories.taskCode(k)!=code)return false;
            }
        }
        return true;
    }
}
