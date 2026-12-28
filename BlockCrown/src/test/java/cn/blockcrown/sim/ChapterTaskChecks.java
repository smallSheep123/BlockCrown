package cn.blockcrown.sim;

import java.util.Arrays;
import java.util.SplittableRandom;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.ChapterDocket.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.PersonStoryChecks.*;

/** Verifies player-visible outcomes of the fifteen extra routes, including
 * negative receipts, delayed consequences and save-bound random decisions. */
public final class ChapterTaskChecks {
    private static int tests,loads;
    private static void check(boolean ok,String what){
        tests++;
        if(!ok)throw new AssertionError(what);
    }
    private static Campaign save(Campaign c){
        check(c.routes.valid(c)&&c.compact.valid(c),"invalid route or evidence");
        loads++;return reload(c);
    }
    private static boolean has(Campaign c,int k,int id){
        return Arrays.stream(c.stories.page(c,k).options()).anyMatch(o->(o.packet()&31)==id);
    }
    private static void use(Campaign c,int k,int id){choose(c,k,option(c,k,id));}
    private static Campaign before(int code){
        int k=code/100,act=code/10%10,n=code%10;
        Campaign c=prior(k,act,n);turn(c,k,act);
        if(code==123)pass(c,14*PER_HOUR);
        return c;
    }
    private static Campaign sign(int code){
        Campaign c=before(code);
        use(c,code/100,code%10);
        return save(c);
    }
    private static Campaign field(Campaign c,int code){
        int k=code/100;
        int time=ChapterDocket.opening(c,code);
        if(time>c.time){
            pass(c,time-c.time-1);
            check(!option(c,k,ENTER).available(),"entered before appointment "+code);
            pass(c,1);
        }
        use(c,k,ENTER);
        check(c.mission.active()&&c.mission.chapter.code==code,"no ticket "+code);
        return save(c);
    }
    private static Campaign field(int code){return field(sign(code),code);}
    private static Campaign leave(Campaign c,int outcome,int progress){
        int code=c.mission.chapter.code,stamp=c.mission.serial;
        if(code==123&&outcome==SUCCESS)c.mission.chapter.stage=2;
        int before=c.time,charged=c.stories.tasks.hoursAfter(c,c.mission.chapter,outcome);
        c.mission.settle(c,outcome,progress,false,new int[4],0,0,null);
        check(!c.mission.active()&&c.time==before+charged*PER_HOUR,"incorrect elapsed time "+code);
        int count=c.chronicle.pages.size(),gold=c.gold;
        c.command("postpone",stamp,ESCORT);
        c.mission.settle(c,outcome,progress,false,new int[4],0);
        c.stories.operation(c,code/100,outcome);
        check(c.time==before+charged*PER_HOUR&&c.gold==gold&&c.chronicle.pages.size()==count,
            "replayed receipt "+code);
        return save(c);
    }
    private static void arrangeRoll(Campaign c,int code,int low,int high){
        // Vary only the signing date, never the terrain seed of an active world.
        for(int days=0;days<10000;days++){
            int when=c.time+days*PER_DAY;
            int value=new SplittableRandom(c.seed^((long)code<<32)^when).nextInt(100);
            if(value>=low&&value<high){pass(c,days*PER_DAY);return;}
        }
        throw new AssertionError("draw");
    }
    private static Campaign inherit(Campaign c,int side){
        c.career.realm=side;c.career.rank=6;c.career.influence=95;
        c.compact.decrees.choose(c,Decrees.FOUND,2);
        check(c.compact.decrees.effective(side)==Dominion.CROWN&&c.domain.lands(c,side)==0,
            "succession setup "+side);
        return save(c);
    }
    private static void record(Campaign c,int code,String answer,String detail){
        int k=code/100,index=code/10%10-1;
        var page=c.stories.page(c,k);
        String past=page.history()[index];
        captions(c,k);
        check(page.speech().equals(answer)&&c.stories.lastReply(k).equals(answer),"stale response "+code+" / "+page.speech());
        check(past.contains(answer)&&past.contains(detail)&&c.stories.tasks.details(code).contains(detail),
            "inconsistent record "+code+" / "+past);
        check(c.message.contains(answer)&&c.message.contains(detail),"wrong return "+code+" / "+c.message);
    }
    private static void revisedReceipts(){
        for(int ink=0;ink<2;ink++){
            Campaign c=sign(123);
            check(c.stories.page(c,1).speech().equals(StoryText.ALL[1].chapters()[1].answers()[2].reply()),
                "handprint instruction missing before entering");
            c=leave(field(c,123),SUCCESS,ink);
            String reply=ink==1?taskLine("行，手印按了，墨也干了。往后这人要是想改口，叫他先看看自己那根手指头。"):
                taskLine("话是说了，手印可没按。你给钱他就开口，换个人给钱，他也能改口。这份口供先别太当真。");
            String strength=taskLine("渡账原件（证力 3 点）、口供（证力 1 点）")+(ink==1?taskLine("，已按手印"):taskLine("，未按手印"));
            record(c,123,reply,strength);
            check(!c.stories.page(c,1).history()[1].contains(story("C1 老温/2/3/结果","花钱好办事，就怕那人明天又不认了。趁墨没干，叫账房按个手印。要我说，价钱给高了。"))&&
                String.join(" ",Council.page(c,402).lines()).contains(strength),"stale evidence "+ink);
        }
        for(int choice:new int[]{1,2}){
            Campaign c=field(232);c.mission.chapter.extra=choice;
            c=leave(c,SUCCESS,3);
            String line=choice==1?taskLine("你答「路过」，遗属没有再问。赛尔也认得这条路。"):
                taskLine("你答「来看看」，遗属指给你看地上的灰，没有再问。赛尔也认得这条路。");
            record(c,232,StoryText.ALL[2].chapters()[2].answers()[1].reply(),line);
            check(c.stories.tasks.exhibit(2).contains(taskLine("鹿道图（证力 1 点）")),"path strength");
        }
        for(boolean caught:new boolean[]{false,true}){
            Campaign c=sign(423);
            check(c.stories.page(c,4).speech().equals(revised("ChapterDocket","别点灯，伸手摸就是了。")),"warehouse instruction");
            c=field(c,423);c.mission.chapter.alarm=caught;
            c=leave(c,caught?FAILURE:SUCCESS,3);
            record(c,423,caught?taskLine("先喘口气。满满一仓，你亲手摸过的，这就算数。封条丢了就丢了，你手上还沾着麦灰呢。"):
                taskLine("全是粮，满满一仓，老鼠都比矿工吃得胖。封条你收好，别沾了雪，上头的字还有用。"),
                caught?taskLine("满仓证言（证力 2 点）"):taskLine("粮袋封条（证力 3 点）"));
            check(!c.stories.page(c,4).history()[1].contains(LANTERN),"warehouse prelude in receipt");
        }
    }
    private static void keyHistory(){
        // Losing the pass after signing, then taking it back after leaving:
        // neither the signature nor a later audience sets the historical state.
        Campaign c=sign(441);
        c.war.cede(c,24,2);
        c=leave(field(c,441),SUCCESS,9);
        String reply=taskLine("钥匙他们都藏好了，锁还挂在仓门上。我跟大伙儿在雪脂村守着账本，你路过就进来喝碗热粥。");
        String detail=taskLine("九户各持一钥，钥匙暂藏。赫娅在雪脂村守账，不能调粮。");
        record(c,441,reply,detail);
        var page=c.stories.page(c,4);
        String memory=page.history()[3];
        check(c.tales.where(4)==27&&page.place()==27&&!has(c,4,SOUP)&&
                !(memory+page.guide()).contains(taskLine("九户各持一钥，至少五户到齐才能开仓。赫娅守账，不能调粮。"))&&
                !c.stories.recent(c,4).equals(revised("CompanionLines","粥在锅里，自己拿碗。今天五户到齐，仓也开了。")),"lost pass still using the lock");
        c.war.cede(c,24,4);pass(c,1);c=save(c);
        page=c.stories.page(c,4);
        check(page.speech().equals(reply)&&page.history()[3].equals(memory)&&
            page.place()==24&&c.tales.where(4)==24&&has(c,4,SOUP),"recovery rewrote the handover");
        c=leave(field(441),SUCCESS,9);
        page=c.stories.page(c,4);
        memory=page.history()[3];
        check(memory.contains(taskLine("九户各持一钥，至少五户到齐才能开仓。赫娅守账，不能调粮。")),"held pass lost its old record");
        c.war.cede(c,24,2);pass(c,1);c=save(c);
        check(c.stories.page(c,4).history()[3].equals(memory)&&c.stories.page(c,4).speech().equals(page.speech())&&
            c.tales.where(4)==27&&!has(c,4,SOUP),"later conquest rewrote the handover");
        c=save(withoutKeySnapshot(c));
        check(c.stories.page(c,4).history()[3].equals(memory)&&c.tales.where(4)==27&&c.stories.tasks.keys(),
            "legacy handover was guessed from the current flag");
    }
    private static void exhibits(){
        Campaign c=before(123);
        c.gold=ChapterTasks.FEE-1;
        check(!option(c,1,3).available()&&option(c,1,3).blocked().contains("1 银"),"bribe deficit");
        c.gold++;pass(c,9*PER_HOUR);
        check(!option(c,1,3).available(),"bribe after dark");
        pass(c,11*PER_HOUR);
        use(c,1,3);check(c.gold==0,"bribe charged");
        c=field(c,123);
        c.command("postpone",c.mission.serial,ESCORT);
        c=field(save(c),123);
        check(c.gold==0,"bribe charged twice");
        c=leave(c,SUCCESS,1);
        check(c.stories.tasks.thumb&&c.stories.tasks.evidence(1)==4,"no handprint");

        for(int roll:new int[]{9,10,19,20,39,40,49,50})for(int ink:new int[]{0,1}){
            c=before(123);arrangeRoll(c,123,roll,roll+1);long rng=c.random;
            for(int i=0;i<4;i++)c.stories.page(c,1);
            check(c.random==rng,"offer advanced RNG");
            use(c,1,3);c=leave(field(c,123),SUCCESS,ink);
            c.compact.trace(3,2);check(c.compact.weight(1)==6,"missing independent confession");
            Campaign saved=save(c);
            for(Campaign run:saved==c?new Campaign[]{c}:new Campaign[]{saved,c}){
                check(run.compact.publish(run,1),"failed hearing");
                boolean changed=roll<(ink==1?20:50);
                check(run.stories.tasks.recanted==changed&&run.compact.weight(1)==(changed?4:6),
                    "clerk decision "+roll+"/"+ink);
                check(!run.compact.publish(run,1),"double hearing");
            }
        }
        c=before(123);arrangeRoll(c,123,12,18);
        use(c,1,3);c=leave(field(c,123),SUCCESS,1);
        c.war.cede(c,19,0);c.compact.trace(3,2);c.compact.publish(c,1);
        check(!c.stories.tasks.recanted,"occupier incorrectly backed the old official");
        for(int change=0;change<3;change++){
            c=before(123);arrangeRoll(c,123,10,20);
            use(c,1,3);c=leave(field(c,123),SUCCESS,1);
            if(change==0)c.war.nations[1].ruler=Council.GENERAL[1];
            if(change==1)c.compact.absentUntil(c,Council.KING[1],Compact.EXILE,c.day()+7);
            if(change==2){
                c=inherit(c,1);
                check(c.sites.get(19).faction==Dominion.CROWN,"the port did not pass to the player");
            }
            c=save(c);c.compact.trace(3,2);
            check(c.compact.publish(c,1)&&!c.stories.tasks.recanted,"deposed sponsor "+change);
        }

        for(int extra=0;extra<=1;extra++){
            c=field(122);int t=c.time,pop=c.compact.popularity(19),trust=c.tales.links[1].trust;
            c.mission.chapter.alarm=true;c.mission.chapter.extra=extra;
            c=leave(c,FAILURE,2);
            check(c.time-t==(3+extra*4)*PER_HOUR&&c.stories.tasks.evidence(1)==2&&
                c.compact.popularity(19)==pop&&c.tales.links[1].trust==trust&&
                    c.stories.lastReply(1).equals(extra==1?taskLine("没跑过巡夜的吧？还好账本没丢。得，咱们还是老实抄一份吧。"):
                            taskLine("偷东西不行，跑得倒挺快。得，咱们还是老实抄一份吧。")),"caught at the ledger");
        }
        c=field(122);int pop=c.compact.popularity(19);
        c=leave(c,SUCCESS,3);
        check(c.stories.tasks.evidence(1)==3&&c.compact.popularity(19)==pop-5&&c.tales.links[1].trust==19,
            "stolen original");
        pass(c,2*PER_DAY-1);check(!c.stories.tasks.punished,"early punishment");
        pass(c,1);check(c.stories.tasks.punished&&!has(c,1,RETURN),"pre-hearing return");
        c.compact.trace(3,2);check(c.compact.publish(c,1),"public charges");
        use(c,1,RETURN);c=save(c);
        check(!has(c,1,RETURN)&&c.compact.popularity(19)==pop-2&&c.tales.links[1].trust==20,
            "ledger return");
    }
    private static void successors(){
        int crown=Dominion.CROWN;
        for(int code:new int[]{321,343,424,631,632,741}){
            int k=code/100,act=code/10%10,n=code%10;
            // Both signatories gain standing at the common well, regardless
            // of which party has passed its seat to the player.
            int[] sides=code==631?new int[]{6,7}:new int[]{code==632?7:k};
            for(int side:sides){
                Campaign c=prior(k,act,n);
                boolean trust=k>=6;
                int delta=code==321||code==631?5:10;
                c.compact.suspicion[side]=c.compact.standing[side]=11;
                c=inherit(c,side);
                int other=c.compact.standing[side==6?7:6];
                c=save(play(c,k,act,n,true));
                int[] values=trust?c.compact.standing:c.compact.suspicion;
                check(values[side]==11&&values[crown]==11+delta,"wrong court "+code+"/"+side);
                if(code==631)check(values[side==6?7:6]==other+5,"other signatory "+side);
                if(act==3)check(c.compact.proof(k)>0,"moved the original exhibit "+code);
            }
        }
        for(int code:new int[]{1412,423}){
            int side=code==1412?3:4;
            // The throne changes after the commission and before the field receipt.
            Campaign c=sign(code);c.compact.suspicion[side]=7;
            c=field(inherit(c,side),code);
            c.mission.chapter.alarm=true;
            c=leave(c,FAILURE,1);
            check(c.compact.suspicion[side]==7&&c.compact.suspicion[crown]==7+(code==1412?3:8),
                "receipt on old flag "+code);
            if(code==423)check(c.stories.tasks.evidence(4)==1&&c.compact.proof(4)==1,"moved warehouse exhibit");
        }
        // Pre-field saves still settle 423 through PartnerActs, never a second receipt.
        Campaign c=inherit(world(),4);
        PartnerActs.finish(c,4,2,3,new Stories.Progress());
        check(c.compact.suspicion[4]==0&&c.compact.suspicion[crown]==5,"legacy inspection");
    }
    private static Campaign hidden(boolean held,boolean low){
        Campaign c=prior(2,2,held?2:1);
        c=play(c,2,2,held?2:1,true);
        turn(c,2,3);
        arrangeRoll(c,232,low?0:30,low?30:100);
        c.tales.links[2].trust=12;
        // A long journey to the hearing may qualify for a separate trust point.
        Campaign travelling=save(c);int began=c.time;
        use(c,2,2);c=field(c,232);
        int atSite=c.tales.links[2].trust;
        c.mission.chapter.extra=2;c=leave(c,SUCCESS,3);
        pass(travelling,c.time-began);
        check(c.stories.hiddenPath()&&c.stories.heldSair()==held&&
            c.tales.links[2].trust==travelling.tales.links[2].trust+1,
            "unrecorded concealment hidden="+c.stories.hiddenPath()+" held="+c.stories.heldSair()+"/"+held+
            " trust=12/"+atSite+"/"+c.tales.links[2].trust+" time="+began+"/"+c.time);
        c.compact.trace(0,2);
        return c;
    }
    private static void path(){
        for(int mode=0;mode<5;mode++){
            Campaign c=hidden(mode==0||mode==4,mode==1||mode==3);
            int support=c.compact.popularity(9),trust=c.tales.links[2].trust;
            if(mode==3)c.stories.tasks.custody(222,true);
            if(mode==4){
                c.tales.links[2].trust=11;check(!has(c,2,EXTRA),"early confidence");
                c.tales.links[2].trust=12;use(c,2,EXTRA);
                check(c.stories.tasks.evidence(2)==2&&!c.stories.hiddenPath(),"disclosure");
            }
            c=save(c);
            check(c.compact.publish(c,0),"first hearing");
            boolean exposed=mode<=1||mode==3;
            check(c.stories.tasks.exposed==exposed&&c.compact.popularity(9)==support-(exposed?8:mode==4?3:0)&&
                c.tales.links[2].trust==(mode==4?12:trust-(exposed?1:0)),"disclosure consequence "+mode);
            check(c.stories.tasks.evidence(2)==(exposed?0:mode==4?2:1),"map evidence "+mode);
            check(!has(c,2,EXTRA),"post-hearing disclosure");
        }
        Campaign c=field(232);
        c=leave(c,WITHDRAW,0);
        check(c.stories.busy(2)&&!c.stories.hiddenPath(),"skipped three stops");
    }
    private static void stores(){
        for(int visited=0;visited<=3;visited++)for(int violent=0;violent<2;violent++){
            Campaign c=field(423);int suspicion=c.compact.suspicion[4];
            var b=c.mission.chapter;b.alarm=true;b.fallen=b.losses[1]=violent;
            c=leave(c,FAILURE,visited);
            check(c.stories.tasks.evidence(4)==(visited==3?2:1)&&c.compact.suspicion[4]==suspicion+8+3*violent,
                "interrupted inspection");
            check(c.stories.lastReply(4).equals(visited==3?
                    taskLine("先喘口气。满满一仓，你亲手摸过的，这就算数。封条丢了就丢了，你手上还沾着麦灰呢。"):
                    taskLine("要真是空仓，用得着这么多人守？先记下来，光这一条就够他们头疼的。")),"wrong grain response");
            pass(c,3*PER_DAY-1);check(c.stories.tasks.doubled(c),"guard detail expired early");
            pass(c,1);check(!c.stories.tasks.doubled(c),"guard detail never relieved");
        }
        Campaign c=leave(field(423),SUCCESS,3);visit(c,Dominion.SEATS[8]);
        check(c.stories.tasks.evidence(4)==3&&has(c,16,FIRST),"missing ledger interrogation");
        use(c,16,FIRST+1);c=save(c);
        check(c.stories.tasks.questioned==2&&!has(c,16,FIRST),"replayed interrogation");
        c=field(441);c=leave(c,WITHDRAW,1);check(!c.stories.tasks.keys(),"one key counted as nine");
        c=leave(field(c,441),SUCCESS,9);
        check(c.stories.tasks.keys()&&!c.tales.with(4)&&c.stories.retired(4)&&c.tales.where(4)==24&&
            c.stories.tasks.shortage(c,29)==.5&&c.stories.tasks.shortage(c,30)==1,"shared keys");
        c.morale=50;use(c,4,SOUP);pass(c,7*PER_DAY-1);
        check(c.morale==53&&!option(c,4,SOUP).available(),"hot porridge repeated");
        pass(c,1);use(c,4,SOUP);check(c.morale==56,"porridge cooldown");
        c.war.cede(c,24,2);pass(c,1);c=save(c);
        check(c.tales.where(4)==27&&!has(c,4,SOUP)&&c.stories.tasks.shortage(c,24)==1&&
            c.stories.tasks.shortage(c,26)==.75,"lost pass");
        c.war.nations[4].food=18;c.stories.day(c);visit(c,27);int old=c.compact.popularity(27);
        c.cargo[1]=29;check(!option(c,4,WHEAT30).available(),"pledge without wheat");
        c.cargo[1]++;use(c,4,WHEAT30);
        check(c.cargo[1]==0&&!c.stories.tasks.requests&&c.compact.popularity(27)==old+5,"grain relief");
        c.war.cede(c,24,4);pass(c,1);
        check(c.tales.where(4)==24&&c.stories.tasks.shortage(c,24)==.5,"return to watch");
    }
    private static void shore(){
        Campaign c=before(512);int trust=c.tales.links[5].trust;
        check(option(c,5,1).hint().equals(ChapterTasks.LITERAL)&&option(c,5,2).hint().equals(ChapterTasks.SELECTIVE),
            "letters not explained before choosing");
        use(c,5,2);
        check(c.stories.page(c,5).history()[0].contains(ChapterTasks.SELECTIVE_ENTRY),"missing offer record");
        check(c.stories.tasks.selective(c)&&c.stories.tasks.bonus(c,false)==10&&
            c.tales.links[5].trust==trust,"selective interpretation");
        turn(c,5,2);use(c,5,1);c=field(c,521);
        c.mission.chapter.flags=1;c.mission.chapter.alarm=true;
        c=leave(c,FAILURE,1);check(c.stories.busy(5)&&c.mission.cold(c)&&
            c.stories.tasks.shoal==1&&!option(c,5,ENTER).available(),"washed ashore");
        pass(c,2*PER_DAY-1);check(c.mission.cold(c),"surf injury cleared early");
        pass(c,1);check(!c.mission.cold(c),"surf injury persisted");
        c=field(c,521);
        check(c.mission.chapter.flags==1&&c.mission.chapter.progress==1,"lost beach landmarks on return");
        c.mission.chapter.flags|=2;c=leave(c,SUCCESS,2);
        check(c.stories.tasks.shoal==3&&c.stories.stage(5)==2,"partial clues lost");
        pass(c,Stories.DAYS);use(c,5,EXTRA);check(c.stories.tasks.asked&&has(c,5,1),"no inquiry");
        c=field(521);int t=c.time;
        c.mission.chapter.flags=4;c=leave(c,FAILURE,1);
        check(c.stories.tasks.nextTide==t+12*PER_HOUR,"missed tide");
        c=field(c,521);c.mission.chapter.flags=7;c=leave(c,SUCCESS,3);
        pass(c,Stories.DAYS);check(has(c,5,1)&&!has(c,5,EXTRA),"full clues need unnecessary inquiry");
    }
    private static Campaign meeting(int code,int soft,int roll){
        Campaign c=before(code);
        arrangeRoll(c,code,roll,roll+1);int initial=c.time;
        use(c,5,code%10);
        check(c.stories.tasks.talks()&&c.stories.tasks.posture()==1,"missing diplomatic session");
        for(int i=0;i<3;i++){
            check(c.stories.page(c,5).speech().equals(WORDS[i]),"envoy statement");
            String who=i==1?"暮砧使者":"河誓使者";
            check(ChapterTasks.envoy(c,i==1).equals(who)&&c.stories.page(c,5).guide().endsWith(who),"envoy "+i);
            use(c,5,i<soft?SOFT:HARD);c=save(c);
        }
        check(!c.stories.tasks.talks()&&c.time==initial+4*PER_HOUR&&
            c.stories.tasks.accord==(soft!=0),"last topic");
        return c;
    }
    private static void diplomacy(){
        for(int side:new int[]{1,3})for(int name:new int[]{1,2}){
            Campaign court=inherit(sign(543),side);
            court.compact.decrees.choose(court,Decrees.NAME,name);
            court=save(court);
            String expected=name==2?"金穗使者":side==1?"河誓使者":"暮砧使者";
            check(ChapterTasks.envoy(court,side==3).equals(expected)&&
                ChapterTasks.envoy(court,side!=3).equals(side==1?"暮砧使者":"河誓使者"),"new envoy title "+side+"/"+name);
            if(side==3)use(court,5,SOFT);
            check(court.stories.page(court,5).guide().endsWith(expected),"wrong ruler at the table");
        }
        for(int code:new int[]{543,544}){
            Campaign c=meeting(code,0,0);
            check(c.domain.hostile(1,3)&&c.stories.lastReply(5).contains(code==543?
                    taskLine("好听的我都替他们说了，人家还是要动刀。我不走，下回接着磨。"):
                    taskLine("人不听劝，潮水倒是说来就来。我回去教孩子们看水。")),
                "false truce");
            check(c.tales.with(5)==(code==543)&&c.stories.tasks.taught()==(code==544),"wrong destination");
            if(code==544){
                visit(c,32);
                check(c.tales.where(5)==32&&c.stories.tasks.caravan(30)==.7&&c.stories.tasks.caravan(34)==1,
                    "tide school");
                check(c.stories.tasks.waterSeconds(32,100)==100,"bonus before consulting tide");
                use(c,5,EXTRA);c=save(c);
                for(int site:new int[]{30,32,33,35})check(c.stories.tasks.waterSeconds(site,100)==120,"tide chart");
                check(c.stories.tasks.waterSeconds(34,100)==100,"inland extension");
            }else check(c.stories.tasks.bonus(c,true)==10&&c.stories.tasks.bonus(c,false)==0,"diplomatic bonus");
        }
        Campaign c=meeting(543,1,5);pass(c,10*PER_DAY);
        check(c.stories.tasks.negotiateUntil==0&&!c.domain.hostile(1,3),"rounded up five percent");
        for(boolean nearby:new boolean[]{true,false}){
            c=meeting(543,3,14);
            if(!nearby)c.command("talk",5,Tales.token(c.tales.links[5],Tales.PART));
            pass(c,10*PER_DAY);c=save(c);
            var request=c.stories.page(c,5);
            check(c.tales.with(5)==nearby&&c.stories.tasks.revisiting(c)&&
                    request.speech().equals(nearby?PLEA:PLEA_LETTER)&&
                    request.reading().spoken().equals(nearby?PLEA:"")&&c.stories.inPerson(c,5,request)==nearby,
                    "wrong messenger at the ford "+nearby);
        }
        for(int mode=0;mode<4;mode++){
            c=meeting(mode==3?544:543,3,14);int renown=c.renown;
            pass(c,10*PER_DAY-1);check(c.stories.tasks.negotiateUntil==0,"premature breach");
            pass(c,1);c=save(c);
            if(mode<3)check(c.stories.tasks.negotiateUntil==c.time+2*PER_DAY&&has(c,5,SOFT),"no request");
            if(mode==0||mode==1){
                visit(c,30);check(!option(c,5,SOFT).available(),"remote repair");
                visit(c,21);c.gold=159;check(!option(c,5,HARD).available(),"unfunded apology");
                c.gold++;use(c,5,mode==0?SOFT:HARD);
                check(c.gold==(mode==0?160:0)&&c.stories.tasks.repaired&&!has(c,5,SOFT),"repair receipt");
                pass(c,20*PER_DAY);
                check(c.stories.tasks.negotiateUntil==0,"second rescue");
                if(mode==1)check(!c.domain.hostile(1,3)&&c.renown==renown,"paid apology ignored");
            }else{
                if(mode==2){
                    pass(c,2*PER_DAY);check(has(c,5,SOFT),"deadline ended early");
                    pass(c,1);
                }
                check(c.domain.hostile(1,3)&&c.renown==renown-3&&c.stories.tasks.broken,"treaty did not collapse");
                pass(c,10*PER_DAY);check(c.renown==renown-3,"double penalty");
            }
        }
        c=before(543);c.routes.fought(c,1,3);c.career.realm=1;
        use(c,5,3);check(c.stories.tasks.posture()==2,"recent battle and employment ignored");
        use(c,5,SOFT);use(c,5,SOFT);use(c,5,HARD);check(!c.stories.tasks.accord,"80 − 33 should not conclude");
    }
    private static void tracks(){
        for(int extra=7;extra<=9;extra++){
            Campaign c=field(721);int base=c.sites.get(46).buy(0);
            c.mission.chapter.extra=extra;c.mission.chapter.flags=7;
            c=leave(c,SUCCESS,7);
            check(c.stories.tasks.passed(721)==(extra!=9),"5 o'clock boundary");
            check(c.message.contains(extra==9?taskLine("鞍布（待送达）"):taskLine("鞍布（证力 3 点）"))&&
                c.message.contains(taskLine("、大户腰牌（证力 1 点）")),"lost saddle receipt "+c.message);
            if(extra==9){
                check(c.stories.lastReply(7).contains(taskLine("名字打听着了，怎么死的还没有。先别跟他家里人什么都说，等咱们弄清楚。"))&&c.stories.tasks.evidence(7)==1,
                    "witness claimed unknown cause of death");
                pass(c,PER_HOUR);check(c.stories.tasks.evidence(7)==2,"next morning saddle");
            }else check(c.stories.tasks.evidence(7)==4,"saddle and badge");
            check(c.sites.get(46).premiumUntil>c.time&&c.sites.get(46).buy(0)>=base,"no surcharge");
            pass(c,c.sites.get(46).premiumUntil-c.time-1);c.advanceOnFoot();
            check(c.sites.get(46).premiumUntil==0,"surcharge never expires");
        }
    }
    private static void gatehouse(){
        for(int answered=0;answered<=3;answered++){
            Campaign c=field(1412);c.mission.chapter.alarm=true;
            int old=c.compact.suspicion[3];c=leave(c,FAILURE,answered);
            int wait=c.stories.tasks.deadline()-c.time;
            check(wait>0&&c.stories.tasks.watchman()&&c.compact.suspicion[3]==old+3,"gatehouse alarm");
            pass(c,wait-1);
            check(c.stories.busy(14)&&!has(c,14,ENTER),"confession before dawn");
            pass(c,1);c=save(c);
            check(c.stories.stage(14)==1&&c.stories.lastReply(14).contains(answered==0?
                    taskLine("昨晚有人在门房外头转悠。门房换了人，你也少往那边走。"):
                    taskLine("昨晚有人在门房外头转悠，守夜的也多了嘴。人我打发走了。你听见什么，都给我烂在肚子里。")),
                "duke reply");
            String original=c.stories.lastReply(14);
            if(answered==3){check(!has(c,14,ENTER),"fourth question");continue;}
            visit(c,21);c=field(c,1412);
            check(c.mission.chapter.progress==answered&&c.mission.site==21,"displaced watchman progress");
            c=leave(c,SUCCESS,3);
            check(c.stories.tasks.guardQuestions()==3&&c.stories.stage(14)==1&&
                !has(c,14,ENTER)&&c.stories.page(c,14).history()[0].contains(taskLine("\n锁门的命令来自堡内。"))&&
                c.stories.lastReply(14).equals(original)&&c.compact.suspicion[3]==old+3,"lost answers or duplicate audience");
        }
    }
    private static void routes(){
        Campaign c=sign(1221);int old=c.sites.get(2).prosperity;
        pass(c,5*PER_DAY);c.routes.tick(c);
        check(c.stories.busy(12),"cargo expired before deadline");
        pass(c,1);c.routes.tick(c);c=save(c);
        check(c.stories.failed(12,2)&&c.stories.stage(12)==2&&c.sites.get(2).prosperity==old-3&&
                !Compact.has(c.compact.copies,2)&&c.stories.page(c,12).history()[1].contains(taskLine("日子过了，石泉村的磨还空着。送不到，你该早点叫人告诉我。"))&&
                !c.stories.page(c,12).history()[1].contains(story("K2 伊蕾娜/2/1/结果","敌国的麦子，磨出来也一样白。我记你这份情，诏书里可不能写。你也别到处说。")),
            "undelivered wheat");
        c=sign(1221);visit(c,0);visit(c,2);c=save(c);
        check(Compact.has(c.compact.copies,2)&&has(c,12,EXTRA),"no repeat order");
        visit(c,8);int silver=c.gold;use(c,12,EXTRA);
        check(c.gold==silver-ChapterTasks.FEE&&c.stories.page(c,12).place()==0,"repeat charge and destination");
        visit(c,0);visit(c,2);check(c.stories.stage(12)==2,"extra chapter awarded");

        c=before(1013);c.seed=143749;use(c,10,3);
        for(int i=0;i<3000&&c.routes.engagement(10)==0;i++){
            c.x=c.routes.shipX();c.y=c.routes.shipY();c.here=-1;
            pass(c,1);c.routes.tick(c);
        }
        check(c.routes.engagement(10)==1013,"no ambush");
        use(c,10,ENTER);c=leave(c,WITHDRAW,0);
        check(c.stories.stage(10)==0&&c.stories.busy(10)&&c.stories.page(c,10).speech().equals(SUNK),
            "sunken ship");
        visit(c,4);pass(c,5*PER_DAY-1);check(!option(c,10,2).available(),"early replacement");
        pass(c,1);use(c,10,2);c=save(c);
        check(c.stories.choice(10,1)==2&&!c.stories.busy(10),"could not repay sailors");

        c=before(1322);c.seed=143749;use(c,13,2);
        check(c.stories.heldSair(),"missing prisoner");
        visit(c,8);check(c.routes.pauseQuestion(),"no roadside question");
        use(c,13,FIRST+2);c=save(c);
        check(c.stories.tasks.evidence(2)==2&&c.routes.engagement(13)==1322,"testimony before raid");
        use(c,13,ENTER);c=leave(c,FAILURE,0);
        check(!c.stories.heldSair()&&c.stories.stage(13)==2&&c.stories.page(c,13).speech().contains(taskLine("我求你放人，你不肯。如今跑了，外头倒都以为是我干的。")),
            "kidnapped prisoner");
        check(c.stories.page(c,13).history()[1].contains(
                story("G2 乌尔夫/2/2/应下","绳子绑牢，别打人。我不拦你。酒就不请了，今天我没好脸色给你。"))&&
                c.stories.tasks.evidence(2)==2,
            "earlier testimony or acceptance reply lost");
    }
    private static void banner(){
        for(int code:new int[]{122,423}){
            for(int stage:new int[]{0,1,2}){
                Campaign c=field(code);
                c.mission.chapter.stage=stage;
                c=leave(c,WITHDRAW,3);
                boolean clear=stage==2;
                check(c.stories.tasks.passed(code)==clear&&c.stories.busy(code/100)!=clear,"flag stage "+code+"/"+stage);
                if(clear)check(c.stories.tasks.evidence(code/100)==3,"lost evidence at flag "+code);
                else check(c.message.contains(code==122?
                        taskLine("老温：「人家没发觉就好。账还在屋里，改天夜里再来吧。」\n约定保留"):
                        taskLine("赫娅：「没惊动人就好。仓又不会长腿，改天夜里再来。」\n猜忌不变")),"unfinished at flag "+code);
            }
            Campaign c=field(code);
            c.mission.chapter.stage=2;c.mission.chapter.alarm=true;
            c=leave(c,WITHDRAW,code==122?0:3);
            check(c.stories.tasks.done(code)&&!c.stories.tasks.passed(code),"alarm erased by flag "+code);
        }
        for(int count=0;count<=9;count++){
            Campaign c=field(441);
            c.mission.chapter.stage=count==0?0:1;
            c=leave(c,WITHDRAW,count);
            check(c.stories.tasks.keys()==(count==9)&&c.tales.with(4)==(count<9),"handed out "+count);
            String none=taskLine("赫娅：「一把还没发呢，先都放我这儿。改天人齐了再来。」\n约定保留");
            String partial=taskLine("赫娅：「发出去的先还给我。少发一把，这仓就还是一个人说了算。」\n钥匙已收回");
            if(count==0)check(c.message.contains(none)&&!c.message.contains(partial),"empty handover "+c.message);
            else if(count<9)check(c.message.contains(partial)&&!c.message.contains(none),"partial handover "+c.message);
            else check(c.tales.where(4)==24&&c.stories.lastReply(4).equals(
                    story("C4 赫娅/4/1/结果","九把都发出去了。往后开仓，得大伙儿到场。我留下看账，你路过就进来，锅里有热粥。"))&&
                c.stories.page(c,4).history()[3].contains(taskLine("九户各持一钥，至少五户到齐才能开仓。赫娅守账，不能调粮。")),"complete handover");
        }
    }
    private static void fieldContinuity(){
        // Distinguish leaving quietly from a failure with witnesses. The new
        // receipt must be stamped by a different, later ticket after a reload.
        for(int code:new int[]{122,123,232,423,441}){
            Campaign c=field(code);int k=code/100,now=c.time,gold=c.gold;
            int suspicion=c.compact.suspicion[k],strength=c.stories.tasks.evidence(k);
            int hours=code==122||code==423?3:code==123?1:2;
            if(code==123)c.mission.chapter.stage=1;
            c=leave(c,WITHDRAW,code==441?8:code==123?0:2);
            String expected=switch(code){
                case 122->taskLine("老温：「人家没发觉就好。账还在屋里，改天夜里再来吧。」\n约定保留");
                case 123->taskLine("账房：「钱先放我这儿。你想好了再来问。」\n不再收钱");
                case 232->taskLine("苔雁：「今天就到这儿吧。梁在那儿，跑不了。」\n下回从焦梁重来");
                case 423->taskLine("赫娅：「没惊动人就好。仓又不会长腿，改天夜里再来。」\n猜忌不变");
                case 441->taskLine("赫娅：「发出去的先还给我。少发一把，这仓就还是一个人说了算。」\n钥匙已收回");
                default->throw new AssertionError("unexpected errand "+code);
            }+taskLine("，已过去 ")+hours+taskLine(" 小时");
            check(c.message.equals(expected)&&c.log.stream().filter(entry->entry.endsWith(expected)).count()==1,
                "withdrawal notice "+code+" / "+c.message);
            check(c.stories.taskCode(k)==code&&!c.stories.tasks.done(code)&&c.time==now+hours*PER_HOUR&&
                !c.stories.tasks.doubled(c)&&c.compact.suspicion[k]==suspicion&&c.stories.tasks.evidence(k)==strength&&
                c.tales.with(k)&&(code!=123||c.gold==gold),"quiet exit "+code+" · "+c.stories.taskCode(k)+" · "+c.gold+"/"+gold);
            c=field(c,code);
            check(c.mission.chapter.progress==0&&c.mission.chapter.stage==0,"carried unfinished scene "+code);
            if(code==232)c.mission.chapter.extra=2;
            c=leave(c,SUCCESS,code==441?9:code==123?0:3);
            check(c.stories.tasks.passed(code)&&!c.stories.busy(k)&&(code!=123||c.gold==gold),"re-entry "+code);
            if(code==123)check(!c.stories.tasks.thumb,"invented handprint");
            if(code==423)check(!c.fronts.ninth&&c.stories.tasks.details(code).startsWith(ChapterTasks.STOCK_NOTE)&&
                c.stories.lastReply(4).equals(taskLine("全是粮，满满一仓，老鼠都比矿工吃得胖。封条你收好，别沾了雪，上头的字还有用。"))&&
                c.stories.page(c,4).history()[1].contains(ChapterTasks.STOCK_NOTE),"seal and second store");
        }
        for(int type=0;type<=2;type++){
            Campaign c=field(122);int t=c.time;
            c.mission.chapter.extra=type;c.mission.chapter.alarm=type<2;
            c=leave(c,FAILURE,2);
            String reply=ChapterTasks.ledgerFailure(type);
            check(c.message.contains(reply)&&c.log.stream().filter(item->item.contains(reply)).count()==1,
                "lost or repeated return after world tick "+type+" / "+c.message);
            check(c.time==t+(type==1?7:3)*PER_HOUR&&c.stories.tasks.evidence(1)==2&&
                c.stories.lastReply(1).equals(ChapterTasks.ledgerFailure(type))&&
                c.stories.page(c,1).history()[1].contains(ChapterTasks.ledgerFailure(type)),
                "withdrawal record "+type);
        }
        for(int code:new int[]{122,123,232,423,441}){
            int k=code/100;
            Campaign c=before(code);int gold=c.gold;
            if(code==123)arrangeRoll(c,code,0,10);
            if(code==232)arrangeRoll(c,code,0,20);
            int old=option(c,k,code%10).packet();
            use(c,k,code%10);c=save(c);
            check(c.stories.busy(k),"missing order "+code);
            var enter=option(c,k,ENTER);
            if(code==423){
                c.fronts.ninth(c);
                c.command("story",k,enter.packet());
                check(!c.mission.active()&&!has(c,k,ENTER)&&c.stories.engagement(c,k)==0,"stale warehouse order");
            }
            use(c,k,ChapterResults.CANCEL);
            c=save(c);check(!c.stories.busy(k)&&!c.stories.tasks.signed(code)&&c.gold==gold,"cancellation "+code);
            if(code==423){
                for(int i=2;i<=4;i++)check(option(c,k,i).blocked().equals(revised("StoryWork","第九仓已经开过")),"opened store "+i);
                check(option(c,k,1).label().equals(revised("CompanionLines","请各户对账"))&&option(c,k,1).available(),"replacement ledger");
                use(c,k,1);pass(c,PER_DAY);use(c,k,10);
                check(c.stories.lastReply(k).startsWith(
                        revised("CompanionLines","每户报一个数，加起来正好是那八座仓缺的。他们早就知道少了多少，就是没人敢说。"))&&
                        c.gold==gold,"double opening");
            }else{
                if(code==123)arrangeRoll(c,code,75,100);
                if(code==232)arrangeRoll(c,code,70,100);
                c.command("story",k,old);
                check(!c.stories.busy(k)&&c.gold==gold,"replayed signature "+code);
                use(c,k,code%10);
                check(c.stories.busy(k)&&c.gold==gold-(code==123?ChapterTasks.FEE:0),"rebook after cancellation "+code);
                if(code==123){
                    c=leave(field(c,123),SUCCESS,1);
                    c.compact.trace(3,2);
                    check(c.compact.publish(c,1)&&c.stories.tasks.recanted,"new roll on re-signing");
                }else if(code==232){
                    c=field(c,code);c.mission.chapter.extra=2;c=leave(c,SUCCESS,3);
                    c.compact.trace(0,2);
                    check(!c.stories.heldSair()&&c.compact.publish(c,0)&&c.stories.tasks.exposed,"new forest roll");
                }
            }
        }
    }
    private static void literal(){
        for(int code=541;code<=542;code++)for(int pressure=0;pressure<3;pressure++){
            Campaign c=before(code);
            if(pressure==1)c.routes.fought(c,1,3);
            captions(c,5);
            if(pressure==2)c.career.realm=3;
            c.war.points(1,3,13);
            int base=c.war.score(1,3),date=c.day(),t=c.time;
            check(option(c,5,code%10).hint().contains(taskLine("。七日内两国交过战，或你正为其中一国效力，照实译谈不成。")),"pressure undisclosed");
            use(c,5,code%10);
            for(int n=0;n<3;n++){
                check(c.stories.tasks.topic()==n&&option(c,5,HARD).label().equals(revised("ChapterDocket","照原话念"))&&
                    !has(c,5,SOFT)&&c.stories.page(c,5).options().length==1,"literal choice");
                use(c,5,HARD);c=save(c);
            }
            check(c.time==t+4*PER_HOUR&&!c.stories.tasks.talks()&&c.tales.with(5)==(code==541)&&
                c.stories.tasks.taught()==(code==542)&&c.stories.tasks.accord==(pressure==0),"literal outcome "+pressure);
            if(pressure>0){
                check(c.domain.hostile(1,3)&&c.stories.lastReply(5).equals(ChapterTasks.failedTranslation(code)),"false signature");
                var page=c.stories.page(c,5);
                var line=page.reading();
                check(line.before().equals(ChapterTasks.UNSIGNED)&&!line.spoken().isBlank()&&line.after().isEmpty()&&
                        page.speech().equals(ChapterTasks.UNSIGNED+line.spoken())&&page.history()[3].contains(page.speech()),
                        "unsigned agreement attributed to interpreter "+code);
            }else{
                check(c.war.suspended(1,3)&&c.war.truce(1,3)==date+30&&c.war.score(1,3)==base,"suspension");
                pass(c,10*PER_DAY);
                check(c.stories.tasks.negotiateUntil==0&&!c.stories.tasks.broken,"literal hidden breach");
            }
        }
        Campaign c=meeting(543,3,14);pass(c,10*PER_DAY);
        check(c.stories.tasks.negotiateUntil>0,"pending appeal");
        var stale=option(c,5,HARD);int gold=c.gold;
        c.routes.ratified();c.command("story",5,stale.packet());pass(c,1);
        c=save(c);check(c.gold==gold&&c.stories.tasks.negotiateUntil==0&&!has(c,5,HARD),"appeal after signature");
        pass(c,21*PER_DAY);check(!c.stories.tasks.broken,"ratified accord reopened");
        for(int code=541;code<=544;code++){
            c=before(code);c.compact.congress.pact=true;
            int t=c.time;use(c,5,code%10);
            check(!c.stories.tasks.talks()&&!c.stories.busy(5)&&c.time==t&&c.stories.tasks.accord&&
                c.stories.tasks.passed(code),"ratified world "+code);
        }
    }
    private static void breakPeace(Campaign c,int side){
        c.career.rank=7;c.career.realm=Dominion.CROWN;
        c.war.peace(c,Dominion.CROWN,side,30);
        int broken=c.compact.broken;
        c.command("treaty",side,1);
        check(c.compact.broken==broken+1&&c.domain.hostile(Dominion.CROWN,side),"truce was not broken");
    }
    private static void interruptedTalks(){
        for(int code=541;code<=544;code++){
            Campaign c=sign(code);
            String[] past=c.stories.page(c,5).history();
            breakPeace(c,0);c=save(c);
            check(c.tales.with(5)&&c.stories.tasks.talks(),"first warning ended the meeting");
            use(c,5,code<543?HARD:SOFT);
            c.command("talk",5,Tales.token(c.tales.links[5],Tales.PART));
            c=save(c);
            check(!c.tales.with(5)&&c.stories.busy(5)&&!option(c,5,HARD).available()&&
                !c.stories.restoreDepartures(c),"a temporary parting cancelled or permitted the talks");
            c.command("talk",5,Tales.token(c.tales.links[5],Tales.INVITE));
            check(c.tales.with(5)&&c.stories.tasks.topic()==1,"lost the envoy's place");
            use(c,5,HARD);c=save(c);
            int stale=option(c,5,HARD).packet(),prosperity=c.sites.get(32).prosperity;
            breakPeace(c,2);c=save(c);
            check(c.stories.estranged(5)&&!c.tales.with(5)&&!c.stories.busy(5)&&
                !c.stories.tasks.talks()&&!c.stories.tasks.signed(code),"abandoned desk "+code);
            c.command("story",5,stale);
            // Exercise the same final-peace transition as literal(). Only the
            // actual congress can save an active pact with its complete vote.
            c.compact.congress.pact=true;pass(c,PER_DAY);c.compact.congress.pact=false;
            c=save(c);
            var page=c.stories.page(c,5);
            check(page.options().length==0&&Arrays.equals(past,page.history())&&c.stories.stage(5)==3&&
                !c.stories.tasks.accord&&!c.stories.tasks.taught()&&!c.stories.serving(5)&&
                c.sites.get(32).prosperity==prosperity&&!Compact.has(c.compact.copies,5),
                "the congress signed on behalf of a former companion "+code);
        }
        for(boolean requested:new boolean[]{false,true}){
            Campaign c=meeting(543,3,14);
            String[] history=c.stories.page(c,5).history();
            if(requested)pass(c,10*PER_DAY);
            int until=c.stories.tasks.negotiateUntil;
            check(requested==(until>0),"appeal setup");
            breakPeace(c,0);breakPeace(c,2);c=save(c);
            check(!c.stories.tasks.revisiting(c)&&Arrays.equals(history,c.stories.page(c,5).history())&&
                Compact.has(c.compact.copies,5)&&!c.stories.completed(5)&&c.stories.page(c,5).speech().equals(c.stories.recent(5)),
                "lost the record of a signed settlement");
            if(requested){
                pass(c,until-c.time);check(!c.stories.tasks.broken,"prior deadline cut short");
                pass(c,1);
            }else pass(c,10*PER_DAY);
            check(c.stories.tasks.broken&&c.stories.tasks.negotiateUntil==0&&c.domain.hostile(1,3),
                "unanswerable request or forgotten treaty risk");
        }
    }
    private static void oldDepartures()throws ReflectiveOperationException{
        // Reproduce the earlier saved pair of flags after a real signature.
        // No chapter, money, clock, treaty or evidence is injected.
        var ledger=Stories.class.getDeclaredField("ledger");ledger.setAccessible(true);
        for(int code:new int[]{31,122,123,222,232,423,441,521,542,543,611,712,721,722}){
            int k=code/100;
            Campaign c=before(code);int purse=c.gold;
            use(c,k,code%10);
            if(ChapterTasks.translation(code))use(c,k,HARD);
            check(c.stories.busy(k),"missing historical signature "+code);
            int paid=c.gold;
            String[] history=c.stories.page(c,k).history();
            c.stories.warn(c,k);c.stories.depart(c,k,false);
            Stories.Progress departed=((Stories.Progress[])ledger.get(c.stories))[k];
            departed.warnings=2;departed.retired=true;
            c=save(c);
            check(c.stories.restoreDepartures(c),"old signature ignored "+code);
            c=save(c);int restored=c.gold;
            check(!c.stories.restoreDepartures(c)&&!c.stories.busy(k)&&c.stories.estranged(k)&&
                c.stories.engagement(c,k)==0&&!c.stories.tasks.talks()&&!c.stories.tasks.signed(code)&&
                Arrays.equals(history,c.stories.page(c,k).history())&&c.stories.page(c,k).options().length==0&&
                restored==(code==123?purse:paid)&&c.gold==restored,"incomplete or repeated repair "+code);
        }
        for(int code=541;code<=544;code++){
            Campaign c=sign(code);
            for(int i=0;i<3;i++)use(c,5,HARD);
            c.stories.tasks=new ChapterTasks(); // Before the expedition receipts were introduced.
            c=save(c);
            int clock=c.time,old=c.sites.get(32).prosperity,copies=c.compact.copies;
            boolean home=code%2==0;
            check(c.stories.restoreDepartures(c)==home&&c.stories.tasks.taught()==home&&
                has(c,5,EXTRA)==home&&!c.stories.tasks.signed(code)&&!c.stories.tasks.accord,
                "pre-meeting occupation "+code);
            c=save(c);
            check(!c.stories.restoreDepartures(c)&&c.stories.tasks.caravan(32)==(home?.7:1)&&
                c.sites.get(32).prosperity==old&&c.compact.copies==copies&&c.time==clock,
                "replayed local effects "+code);
        }
    }
    public static void main(String[] args)throws Exception{
        gson();
        exhibits();path();stores();shore();diplomacy();tracks();gatehouse();routes();banner();fieldContinuity();literal();
        interruptedTalks();oldDepartures();successors();revisedReceipts();keyHistory();
        System.out.println("CHAPTER_TASKS_OK choices=17 checks="+tests+" saveChecks="+loads+captionReport());
    }
}
