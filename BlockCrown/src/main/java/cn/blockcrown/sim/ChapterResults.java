package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.ChapterBattle.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;

/** Signed terms and the last settled attempt for one personal chapter.
 * The live fight belongs to FieldMission. A report is copied only on settlement,
 * so reopening the world at the pre-fight confirmation cannot grant a reward. */
final class ChapterResults {
    static final int SIGNED=0,RETRY=1,REPLACE=2,CART=3,STOREHOUSE=4,DELIVER=5,CLOSED=6;
    static final int RELEASE=13,TAKE_CART=14,SHARE=15,LOAD=16,RESERVE=17,CANCEL=18;
    private static final String[] WORDS={
        "他在我这儿讨过一碗水喝，说姓赫连，叫赫连生。",
        "牛是他赶走的，他自己认了。人家给的工钱还揣在怀里，一个铜子也没花。",
        "他说那边要关闸，他得赶回来报信，还叫我们快把剩下的牛牵走。",
        "追他的人躲在坡后头放的箭。我看见了，一直没敢跟人说。"};
    int code,phase,serial,outcome,until,deposit,decision,remaining;
    boolean captive,exiled;
    ChapterBattle report;

    ChapterResults(){}
    ChapterResults(int code,int deposit){this.code=code;this.deposit=deposit;}
    static int number(int k,Stories.Progress p){return k*100+(p.completed+1)*10+p.pending;}
    static boolean early(int code){return code==SNARE||code==REINS||code==STORE||code==SEAL;}
    static String blocked(Campaign c,int code){
        if(code==STORE&&c.fronts.ninth)return "局势已变，此路不通";
        if(code==WITNESS&&c.renown<10)return "需 R1 声望：牧户还信不过你";
        return ChapterBattle.blocked(c,code);
    }
    static String terms(Campaign c,int code){
        ChapterBattle b=ChapterBattle.create(c,code,c.stories.testimony());
        if(b==null)return "";
        String cost=switch(code){
            case CONVOY->"门闩一断，赫罗一方的猜忌增加 10 点";
            case GRAIN->"动手后赤岭声誉减少 10 点";
            case IRON->"动手后河誓声誉减少 10 点";
            case STORE->"开战即与玛蕾克决裂";
            case SEAL->"战败会使伊莎的交情减少 2 点，不能重试";
            case OAK->"交战后民心减少 20 点，阿莉芙的交情减少 4 点";
            default->b.defeat();
        };
        return cost+(b.disloyal(c)?"。对本国动武不计军功，忠诚减少 10 点":"")+(b.mayCommand()?"。可指挥作战。":"。须亲自出战。");
    }
    boolean waiting(){return phase==RETRY||phase==SIGNED;}
    boolean special(){return phase==CART||phase==STOREHOUSE||phase==REPLACE;}
    boolean stashed(){return phase==CLOSED&&code==STORE&&remaining>0;}
    boolean credit(){return phase==REPLACE&&code==IRON&&report.progress==1;}
    int portions(Campaign c){return Math.min(remaining,Math.max(0,c.capacity()-c.load()));}
    String cooldown(Campaign c){
        return phase==RETRY&&until>c.time?"还需 "+Stories.waitTime(until-c.time):"";
    }
    private boolean won(){return outcome==FieldMission.SUCCESS;}
    String statement(){
        if(report==null||code!=WITNESS)return "";
        StringBuilder words=new StringBuilder("证词 "+report.progress+"/4");
        for(int i=0;i<report.progress;i++)words.append("\n").append(WORDS[i]);
        return words.toString();
    }
    String response(String original){
        if(report==null)return original;
        if(!won())return switch(code){
            case SNARE->"人跑了，图在。他会去报信，说咱们知道这条道了。";
            case REINS->outcome==FieldMission.WITHDRAW?"先回去吧，马我牵着。明天再来，这条道它忘不了。":
                "别追了，它自己会跑回驿口。明天再来牵，它还认得你。";
            case WITNESS->outcome==FieldMission.WITHDRAW?"今天先到这儿吧。后头还有话没说完，过三天再来，人还在这儿。":
                "今天别问了，先给他包上伤。他肯开这一回口，等养好了还会说的。";
            case CONVOY->report.breached?"门闩你砸了，车也没过去。闩我能换，带上你的人，走吧。":
                "门还是那扇门，价也还是那个价。带上你的人，回去养伤吧。";
            case GRAIN->"粮车进了磨坊湾，追不上了。石泉村的磨今天还是没东西可磨。";
            case IRON->"我要的是铁，不是听你讲怎么打输的！还差多少，自己去数！";
            case STORE->"把伤兵抬进来，外头冷。谁输谁赢，等包好了伤再说。";
            case SEAL->"印还在我这儿，你没能拿走。我也没觉得松了口气。把你的伤兵带下去吧。";
            case OAK->"林子外头有路，你们一开始就可以走那边。";
            default->"";
        };
        return switch(code){
            case SNARE->"绳子松一点。勒坏了，他怎么说话。";
            case REINS->"瞧，蹄印在这儿！牛就是从这儿赶走的。";
            case STORE->switch(decision){
                case SHARE->"都领到了？那就好。往后仓里空了，你可别来问我拿什么过冬。";
                case RESERVE->"又锁上了？从前骂我的也是你。";
                default->"袋子数清楚。你搬走一袋，他们就少活几天，这账我算过。";
            };
            case SEAL->exiled?"印回来了。可替我守印的那个人，走了。":"回琥珀关。今晚就把关门闩上，防着日轮城那边。";
            default->original;
        };
    }
    String details(){
        if(report==null)return "";
        return switch(code){
            case SNARE->!won()?"取得鹿道图，赛尔逃走":captive?"取得鹿道图，赛尔暂由你看押，见乌尔夫后移交":"取得鹿道图，赛尔已移交乌尔夫";
            case REINS->won()?"获得 "+S/10+" 银":"一日后可重试";
            case WITNESS->statement();
            case CONVOY->"过关商车 "+report.progress+"/3 辆，酬金 "+(won()?S/5*report.progress/3:0)+" 银";
            case GRAIN->decision==RELEASE?"放走第四辆粮车":decision==TAKE_CART?"夺下第四辆粮车，获得 1 份面包":"粮车 "+report.progress+"/4 辆";
            case IRON->"铁车 "+report.progress+"/3 辆"+(won()&&report.progress==3?(remaining>0?"，还有 1 份铁锭待领":"，获得 1 份铁锭"):"");
            case STORE->switch(decision){
                case SHARE->"分给矿工和村民";case LOAD->"装上自己的车";case RESERVE->"暂时封存";
                default->won()?"第九仓已开门":"第九仓未开门";
            };
            case SEAL->!won()?"未取回国印，与伊莎的交情减少 2 点":exiled?"国印已归还，萨弥尔流亡":
                "伊莎说「印回来了。可替我守印的那个人，走了。」";
            case OAK->"寨民伤亡 "+report.fallen+" 人，其中死亡 "+report.dead+" 人";
            default->"";
        };
    }
    int speaker(){
        return code==SEAL&&report!=null&&won()&&exiled?Stories.key(true,13):code/100;
    }
    String credited(String line){
        int who=speaker();
        return who==code/100?line:Stories.name(who)+"：“"+line+"”";
    }
    String memory(String original,boolean changed){
        if(report==null)return original;
        String spoken=credited(response(original));
        String reason=early(code)&&!changed?RanksTalk.plus(original,spoken):spoken;
        if(changed)reason+= "\n"+original;
        return RanksTalk.plus(reason,details());
    }
    static int court(Campaign c,int k,int home){
        var actor=lord(c,k-8);
        if(actor!=null&&actor.faction==c.sites.get(home).faction)return home;
        if(actor!=null){
            int at=Realm.near(Terrain.blockX(actor.x),Terrain.blockZ(actor.y));
            if(at>=0&&c.sites.get(at).faction==actor.faction)return at;
        }
        int fallback=Stories.seat(c,k);
        return fallback>=0?fallback:home;
    }
    int retrySite(Campaign c){
        return switch(code){case GRAIN->court(c,12,8);case IRON->court(c,14,15);default->43;};
    }
    void transfer(Campaign c){
        if(!captive)return;
        var lord=lord(c,5);
        if(lord!=null&&!c.compact.absent(c,5)&&Audience.close(c,lord)){
            captive=false;
            c.note("赛尔已移交乌尔夫");
        }
    }

    private static void guards(Campaign c,int id,ChapterBattle battle){
        Site post=c.sites.get(id);
        int before=post.guards(),rest=battle.fallen;
        for(int i=0;i<post.watch.length;i++){
            int n=Math.min(battle.losses[i],post.watch[i]);post.watch[i]-=n;rest-=n;
        }
        // Reinforcements can be of a different class from the remaining roster.
        if(rest>0)Dominion.lose(post,rest);
        if(post.guards()<before)c.roster.reconcile(c,id,true,false);
    }
    private static void stock(Site s,int taken){s.stock[0]=Math.max(0,s.stock[0]-taken);}
    static int target(int code){
        return switch(code){case WITNESS->4;case CONVOY,IRON->2;case GRAIN,OAK->3;default->1;};
    }
    /** Consume the server's ticket exactly once. Army casualties, injury recovery
     * and service penalties belong to FieldMission and are not repeated here. */
    boolean settle(Campaign c,int result){
        ChapterBattle battle=c.mission.chapter;
        if(battle==null||battle.code!=code||serial>=c.mission.serial||!waiting())return false;
        int previous=report==null?0:report.progress;
        report=battle.copy();serial=c.mission.serial;deposit=0;until=0;
        outcome=result==FieldMission.SUCCESS&&report.progress<target(code)?FieldMission.FAILURE:result;
        phase=CLOSED;
        var q=c.compact;
        switch(code){
            case SNARE->captive=won()&&(c.sites.get(16).faction!=q.decrees.effective(2)||ChapterBattle.gone(c,5));
            case REINS,WITNESS->{
                if(!won()){
                    phase=RETRY;until=c.time+(code==REINS?PER_DAY:3*PER_DAY);
                    if(code==WITNESS)report.progress=Math.min(3,Math.max(previous,report.progress));
                }
            }
            case CONVOY->{
                int side=report.side(c);
                if(report.breached)q.suspicion[side]=bound(q.suspicion[side]+10);
                guards(c,17,report);
                if(won())c.gold+=S/5*report.progress/3;
            }
            case GRAIN->{
                if(report.alarm)q.reputation(report.side(c),-10);
                stock(c.sites.get(11),won()?3:report.progress);
                phase=!won()?REPLACE:report.progress==4?CART:DELIVER;
            }
            case IRON->{
                if(report.alarm)q.reputation(report.side(c),-10);
                guards(c,17,report);
                if(won()&&report.progress==3){
                    if(c.load()<c.capacity())c.cargo[5]++;
                    else remaining=1;
                }
                phase=won()?DELIVER:REPLACE;
            }
            case STORE->{
                trust(c,8,-200);guards(c,29,report);
                if(report.extra>0)for(int i=24;i<=29;i++)q.localAid(c,i,-5*report.extra);
                if(won()&&c.fronts.ninth(c,false)){
                    phase=STOREHOUSE;
                    // Six local half-week shipments, valued as in FrontActions.batch.
                    remaining=6*Math.max(1,Math.round((S/2f)/c.sites.get(29).buy(0)));
                }
            }
            case SEAL->{
                if(won())exiled=!q.estates.secede(c,Math.max(0,report.foes-report.fallen));
                else trust(c,13,-10);
            }
            case OAK->{
                if(report.alarm){q.localAid(c,43,-20);trust(c,15,-20);}
                q.localAid(c,43,-5*Math.min(5,report.dead));
                Site s=c.sites.get(43);
                s.prosperity=bound(s.prosperity-report.fallen);
                guards(c,43,report);
                if(!won())phase=REPLACE;
            }
        }
        return true;
    }
    void cart(Campaign c,int action){
        if(action==TAKE_CART){
            Site s=c.sites.get(11);stock(s,1);s.prosperity=bound(s.prosperity-5);c.cargo[0]++;
        }
        decision=action;phase=DELIVER;
    }
    void warehouse(Campaign c,int action){
        Site camp=c.sites.get(29);
        if(action==SHARE){
            FrontEvents.food(c,4,30);
            camp.prosperity=bound(camp.prosperity+10);c.gainRenown(5);remaining=0;
        }else if(action==LOAD){
            int n=portions(c);remaining-=n;c.cargo[0]+=n;
            if(decision!=LOAD)camp.prosperity=bound(camp.prosperity-10);
        }
        decision=action;phase=CLOSED;
    }
    boolean valid(int k,int act){
        if(!known(code)||ChapterTasks.field(code)||ChapterTasks.route(code)||code/100!=k||code/10%10!=act||phase<SIGNED||phase>CLOSED||
            deposit<0||deposit>S/2||until<0||remaining<0||remaining>6*S||serial<0)return false;
        if(phase==SIGNED)return report==null&&serial==0&&decision==0&&remaining==0;
        if(report==null||report.code!=code||serial==0||outcome<FieldMission.WITHDRAW||outcome>FieldMission.SUCCESS||
            report.progress<0||report.progress>4||report.own<0||report.own>report.cap()||report.foes<=0||
            report.foes>40||report.fallen<0||report.dead<0||report.dead>report.fallen||report.stage<0||
            report.stage>16||report.extra<0||report.extra>12||report.fallen>report.foes+(code==IRON?report.extra:0)||
            report.losses==null||report.losses.length!=4)return false;
        int sum=0;
        for(int n:report.losses){if(n<0||n>40)return false;sum+=n;}
        if(sum!=report.fallen||won()&&report.progress<target(code)||captive&&(code!=SNARE||!won()))return false;
        if(remaining>0&&!(code==STORE&&won()||code==IRON&&won()&&remaining==1))return false;
        if(decision!=0&&!(code==GRAIN&&(decision==RELEASE||decision==TAKE_CART)||
            code==STORE&&(decision==SHARE||decision==LOAD||decision==RESERVE)))return false;
        return switch(phase){
            case RETRY->!won()&&(code==REINS||code==WITNESS)&&until>0;
            case REPLACE->!won()&&(code==GRAIN||code==IRON||code==OAK);
            case CART->won()&&code==GRAIN&&report.progress==4&&decision==0;
            case STOREHOUSE->won()&&code==STORE&&remaining>0&&decision==0;
            case DELIVER->won()&&(code==GRAIN||code==IRON);
            default->phase==CLOSED;
        };
    }
}
