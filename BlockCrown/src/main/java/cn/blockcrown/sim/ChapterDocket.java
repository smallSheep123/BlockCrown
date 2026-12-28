package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.ChapterTasks.*;
import static cn.blockcrown.sim.Stories.*;

/** The actionable page of a signed expedition. A displayed option is never
 * treated as authority: Stories chooses from a newly constructed page. */
final class ChapterDocket {
    private ChapterDocket(){}
    static final String SUNK="船没了，人倒是都会游回来。得，欠他们的钱又添了一笔。";
    static final String LOST="船没了，人也没能全回来。欠下的饷先记在账上，我得先去他们家里报信。";
    static String sunk(Campaign c){return c.routes.sailorLosses()>0?LOST:SUNK;}
    static final String[] GRAIN={"你来了，我们直接说正事吧。",
        "仓里还有四十一袋麦子，九袋受了潮，筛一筛还能吃。一天出三袋，撑不过十四天。数是九户人一起点的，我那份也在里头。",
        "再要省，就得先写下来让谁少吃一口。九户人里没人肯动这个笔。",
        "请拨六十袋麦子来。没有六十，三十也行。要是三十也没有，就早点回信说没有，趁路还没封，我让带孩子的人家先走。",
        "粮到那天，至少会有五户人来开门。","关口丢了，九户人把钥匙都藏了起来，人在雪脂村。粮直接送到村里来。","赫娅"};
    static String grain(int place){
        return String.join("\n",GRAIN[0],GRAIN[1],GRAIN[2],GRAIN[3],GRAIN[place==24?4:5],GRAIN[6]);
    }
    static final String PLEA="先别卸鞍。和约破了。桥上又站了兵，昨晚他们还烧了对岸两条渡船。渡口那边还有人肯谈，可只等两天。";
    static final String PLEA_LETTER="和约破了。桥上又站了兵，昨晚他们还烧了对岸两条渡船。渡口那边还有人肯谈，可只等两天。";
    static final String LANTERN="别点灯，伸手摸就是了。";
    static String plea(boolean here){return here?PLEA:PLEA_LETTER;}
    static final String LETTER="我托人去问他们的统领，为什么说话不算话。他的回话我照抄在这儿，一个字没改：\n“墨是你们的，纸也是你们的，就这把刀是我们自己的。";
    static final String[] ENDING={"冬天要到了，我手下的人不能靠一张纸过冬。","粮仓都见底了，我手下的人不能拿一张纸当饭吃。",
        "对岸的火把一夜比一夜多，光凭一张纸，我手下的人睡不着觉。"};
    static String letter(Campaign c){
        var d=c.compact.decrees;
        boolean hungry=c.war.nations[d.effective(1)].food<30||c.war.nations[d.effective(3)].food<30;
        return LETTER+ENDING[FrontEvents.season(c)==3?0:hungry?1:2]+"”";
    }
    static final String LATE="不用赶了。你听，渡口的钟停了。那边的人都走了。";
    static final String[] ISSUES={"停战线","战俘","渡口税"};
    static final String[] WORDS={
        "河你们看着，桥归我们守。谁的兵敢踩上桥板，我就当他是来打仗的。",
        "你们还回来的人，十个里有四个站都站不起来。我们还你们的，可都是自己走过去的。",
        "税对半分，行。可数钱得用我们的人。上回让你们数，数着数着少了一条船。"};
    static final String[] GENTLE={
        "我们提议以河为界，桥由我们派人守着。还请贵方的士兵先别上桥，免得闹出误会。",
        "贵方送回来的人里，有不少带着伤病。剩下的那些，还请多多照看。",
        "税钱两家平分。为了对账方便，我们想派自己的人来清点。"};
    static final String[] BLUNT={
        "河给你们看，桥是我们的。你们的兵踩上桥一步，就算开战。",
        "你们还回来的人，十个有四个站不住。我们还的人，个个自己走回去。这事我们记着呢。",
        "对半分可以，钱得我们来数。上回交给你们，连船都数没了一条。"};
    private static final String[] REASONS={"在仓里。门是我开的。","在营里，早睡下了。","您是想问那扇门，还是仓里少了什么？"};
    static final String FLIGHT="守夜的说，后半夜有人从仓区往外跑，天太黑，没看清脸。从上半夜锁门到那会儿，你在哪儿？";
    static final String FISHER="渔民：“车往桶箍村去了。赶车的我没见过，给的是现钱。那双手白白净净的，哪像赶车的。”";
    static final String[] REMARKS={"总算有个不说自己在睡觉的。仓里有什么，你都亲手摸过了，就别跟我说是听来的。",
        "守夜人在门边捡到一颗落下的铜扣，和你衣襟上的样式一模一样。我再问你一遍。你若还这么敷衍，下回就换别人来审了。",
        "我可没说过仓里少了东西。行了，从头讲吧。","总算有个不说自己在睡觉的。不过你没亲眼见到的事，别指望从我嘴里套出来。"};
    static final int ENTER=19,WAIT=20,SOFT=21,HARD=22,WHEAT30=23,WHEAT60=24,SOUP=25,
        RETURN=26,FIRST=27,LAST=30,EXTRA=31;
    private static Option button(Campaign c,int k,int id,String title,String hint,String block){
        return new Option(title,hint,block,c.stories.packet(c,k,id));
    }
    private static String here(Campaign c,int site){return c.here==site?"":"请到"+c.sites.get(site).name;}
    private static String waitFor(Campaign c,int time){
        return time>c.time?"还需 "+waitTime(time-c.time):"";
    }
    static int opening(Campaign c,int code){
        int hour=c.hour();var t=c.stories.tasks;
        return switch(code){
            case 122->hour>=4&&hour<22?nextHour(c,22):0;
            case 123->hour<6||hour>=19?nextHour(c,6):0;
            case 423->hour>=6&&hour<19?nextHour(c,19):0;
            case 521->t.nextTide>c.time?t.nextTide:hour<5||hour>=22?nextHour(c,5):
                hour>=10&&hour<17?nextHour(c,17):0;
            case 721->hour==20?0:nextHour(c,20);
            case 1412->t.deadline()>0?t.deadline():t.watchman()?t.newDoor:
                hour>=3&&hour<21?nextHour(c,21):0;
            default->0;
        };
    }
    static int place(Campaign c,int code){
        if(route(code))return code==1013&&c.stories.tasks.sailorRetry>0?4:c.routes.next(c,code);
        if(code==1412&&c.stories.tasks.watchman())return 21;
        return site(code);
    }
    static String goal(Campaign c,int code){
        var t=c.stories.tasks;
        if(route(code))return code==1013&&t.sailorRetry>0?"在双桅镇"+waitFor(c,t.sailorRetry):c.routes.progress(c,code);
        if(code==1412&&t.deadline()>0)return "等到次日清晨，"+waitFor(c,t.deadline());
        String result=c.sites.get(place(c,code)).name;
        int time=opening(c,code);
        if(time>c.time)result+="，"+waitFor(c,time);
        return result;
    }
    private static String enter(Campaign c,int code){
        String lock=here(c,place(c,code));
        if(lock.isEmpty())lock=waitFor(c,opening(c,code));
        if(lock.isEmpty())lock=c.mission.blocked(c);
        return lock;
    }
    static boolean ready(Campaign c,int code){
        if(code==1013&&c.stories.tasks.sailorRetry>0)return c.time>=c.stories.tasks.sailorRetry&&c.here==4;
        if(route(code))return c.routes.engagement(code/100)==code&&c.mission.blocked(c).isEmpty()||
            code==1322&&c.routes.pauseQuestion();
        return field(code)?enter(c,code).isEmpty():c.here==21;
    }
    private static Option waitHere(Campaign c,int k,int target){
        int hours=Math.min(24,(target-c.time+PER_HOUR-1)/PER_HOUR);
        String reason=c.waitUntil>c.time?"正在等待":c.career.attached>=0?"先离开随军":"";
        return button(c,k,WAIT,"等候 "+hours+" 小时","原地等候，战役时间照常推进。",reason);
    }
    static Page pending(Campaign c,int k,String title,String label,String block,String[] past){
        int code=c.stories.taskCode(k),act=code/10%10;
        int site=place(c,code);
        var answer=c.stories.script(c,k,act).answers()[code%10-1];
        var t=c.stories.tasks;
        String speech=switch(code){
            case 123->answer.reply();
            case 423->c.fronts.ninth?"":LANTERN;
            default->answer.undertaking();
        };
        String guide=goal(c,code);
        var choices=new ArrayList<Option>();
        if(code==1013&&t.sailorRetry>0){
            speech=sunk(c);
            String reason=waitFor(c,t.sailorRetry);
            if(reason.isEmpty())reason=here(c,4);
            for(int i=1;i<=2;i++){
                var plan=StoryWork.plan(c,k,1,i);
                var a=StoryText.ALL[k].chapters()[0].answers()[i-1];
                choices.add(button(c,k,i,a.label(),plan.hint(c,0),reason.isEmpty()?plan.blocked(c,0):reason));
            }
        }else if(code==1322&&c.routes.pauseQuestion()){
            speech=c.stories.hiddenPath()?"那条鹿道是谁踩熟的？你是没敢问，还是问了没敢说？":"绳子给我松一扣吧，我不跑。我一跑，挨骂的还不是乌尔夫？";
            String[] words={"不答","喝止","追问","动手"};
            for(int i=0;i<4;i++)choices.add(button(c,k,FIRST+i,words[i],
                i==3?"与乌尔夫的交情减少 1 点":i==2?"赛尔证言（证力 2 点）":"继续押送",""));
        }else if(route(code)){
            if(c.routes.engagement(k)==code)choices.add(button(c,k,ENTER,code==1013?"护住商船":"护住赛尔",
                code==1013?"护航遇袭，守住商船或击退来敌。":"押送遇劫，突围或击退来敌。",c.mission.blocked(c)));
        }else if(t.talks()&&k==5){
            int topic=t.topic();
            speech=WORDS[topic];
            label+="（"+(t.renewal?"续约":"议和")+"第 "+(topic+1)+"/3 题）";
            guide="白石渡议题  "+ISSUES[topic]+"\n"+envoy(c,topic==1);
            String lock=block.isEmpty()?here(c,21):block;
            if(code<=542)choices.add(button(c,k,HARD,"照原话念",BLUNT[topic]+"\n一字不改，不留隐患。",lock));
            else{
                choices.add(button(c,k,SOFT,"磨平",GENTLE[topic]+"\n会留下隐患。",lock));
                choices.add(button(c,k,HARD,"留棱角",BLUNT[topic]+"\n不会增加隐患。",lock));
            }
        }else{
            int time=opening(c,code);
            if(code==1412&&t.deadline()>0)guide+= "\n"+t.clues();
            else{
                String lock=block.isEmpty()?enter(c,code):block;
                if(code==521)guide+="\n已查到的线索    "+Integer.bitCount(t.shoal)+"/3";
                if(code==1412&&t.watchman())guide+= "\n"+t.clues();
                if(code==423)guide+="\n守卫在 0 时换岗。";
                boolean changed=code==423&&c.fronts.ninth;
                if(!changed)choices.add(button(c,k,ENTER,"实地前往",answer.label()+"\n"+StoryWork.plan(c,k,act,code%10).how,lock));
                else guide="第九仓已开";
            }
            if(time>c.time&&block.isEmpty()&&c.here==site&&!(code==423&&c.fronts.ninth))choices.add(waitHere(c,k,time));
            if(optional(code)&&!c.mission.active())choices.add(button(c,k,ChapterResults.CANCEL,"解除约定",
                code==123?"退回 "+FEE+" 银":"重新选择本章答复",""));
        }
        return new Page(title,label,speech,answer.label()+"\n"+guide,site,choices.toArray(Option[]::new),past);
    }
    private static boolean audience(Campaign c){
        if(c.compact.absent(c,8))return false;
        var lord=Dominion.lord(c,8);
        return lord!=null&&(Audience.close(c,lord)||c.here>=0&&Stories.seat(c,16)==c.here);
    }
    static Page follow(Campaign c,int k,Page page){
        var t=c.stories.tasks;
        if(k==16&&t.done(423)&&t.questioned==0&&audience(c)){
            Option[] replies=new Option[3];
            for(int j=0;j<3;j++)replies[j]=button(c,k,FIRST+j,new String[]{"直说","隐瞒","反问"}[j],REASONS[j],"");
            return new Page(page.title(),"夜里的仓库",
                t.passed(423)?"那就说说仓库。守夜的告诉我，那天上半夜锁的门，后半夜门就开着了。从锁门到那会儿，你在哪儿？":FLIGHT,
                "玛蕾克",-1,replies,page.history());
        }
        if(k==5&&t.revisiting(c)){
            String lock=here(c,21);
            String lead="白石渡  "+(t.negotiateUntil>c.time?"剩余 "+waitTime(t.negotiateUntil-c.time):"");
            var request=c.tales.with(5)?Stories.Reading.voice(PLEA):Stories.Reading.written(PLEA_LETTER);
            return new Page(page.title(),"停战线上的毁约",request,lead+ "\n"+WORDS[0],21,new Option[]{
                button(c,k,SOFT,"磨平",GENTLE[0]+"\n无需付钱，隐患仍在。",lock),
                button(c,k,HARD,"留棱角",BLUNT[0]+"\n赔礼需 "+FEE+" 银，可消除隐患。",
                    lock.isEmpty()?Council.missing(c,FEE):lock)},page.history());
        }
        if(c.stories.busy(k))return page;
        String guide=page.guide();
        var speech=page.reading();
        int site=page.place();
        var buttons=new ArrayList<>(Arrays.asList(page.options()));
        if(k==1&&t.passed(122)&&!t.returned&&c.compact.publicCase(1)){
            buttons.add(button(c,k,RETURN,"归还原账","落帆村民心增加 3 点，老温的信任增加 1 点。",here(c,19)));
            if(site<0||page.options().length==0)site=19;
        }else if(k==2&&t.done(232)&&!t.disclosed&&!t.exposed&&c.compact.outcome(0)==0&&
                c.tales.with(2)&&c.tales.links[2].trust>=12){
            buttons.add(button(c,k,EXTRA,"让苔雁自己说","白桦驿民心减少 3 点，鹿道图升为证言，赛尔不再有把柄。",""));
        }else if(k==4&&t.keys()){
            site=t.keyHome(c);
            guide=c.sites.get(site).name+(site==24?"的九户守仓":"的九户暂藏钥匙");
            if(site==24)buttons.add(button(c,k,SOUP,"喝热粥","每七天一次，全队士气增加 3 点。",
                c.here==24?waitFor(c,t.nextSoup):here(c,24)));
            if(t.requests){
                guide+="\n"+grain(site);
                for(int n:new int[]{30,60})buttons.add(button(c,k,n==30?WHEAT30:WHEAT60,"送小麦 "+n+" 袋",
                    "当地民心 +5",c.here!=site?here(c,site):c.cargo[1]<n?"还缺小麦 "+(n-c.cargo[1])+" 袋":""));
            }
        }else if(k==5&&t.taught()){
            site=32;
            buttons.add(button(c,k,EXTRA,"查看潮时","四港水上任务时限延长两成",here(c,32)));
            if(c.here==32)guide+="\n退潮从 5 时到 10 时、17 时到 22 时。";
        }else if(k==5&&c.stories.stage(k)==2&&t.done(521)&&t.shoal!=7&&!t.asked&&buttons.size()>0){
            return new Page(page.title(),"搁浅后的车辙",t.response(521),"到沉锚村追查付钱的人。",32,
                new Option[]{button(c,k,EXTRA,"打听付钱的人","追查粮货去向",here(c,32))},page.history());
        }else if(k==12&&c.routes.opened()&&c.routes.active(1221)){
            return new Page(page.title(),page.chapter(),speech,guide+"\n"+c.routes.progress(c,1221),
                c.routes.next(c,1221),page.options(),page.history());
        }else if(k==12&&c.routes.opened()){
            buttons.add(button(c,k,EXTRA,"再走秘密商路","付 "+FEE+" 银，五天内为雾峡堡运麦。",c.routes.blocked(c,1221)));
            if(site<0||page.options().length==0)site=8;
        }else if(k==14&&t.done(1412)&&t.watchman()&&t.guardQuestions()<3){
            buttons.add(button(c,k,ENTER,"再问守夜人","在白石渡问话需 2 小时，已问 "+t.guardQuestions()+"/3 个问题。",enter(c,1412)));
            if(t.newDoor>c.time&&c.here==21)buttons.add(waitHere(c,k,t.newDoor));
            if(site<0||page.options().length==0)site=21;
        }
        if(buttons.size()==page.options().length&&site==page.place()&&guide.equals(page.guide()))return page;
        return new Page(page.title(),page.chapter(),speech,guide,site,buttons.toArray(Option[]::new),page.history());
    }
    static void choose(Campaign c,int k,int action){
        var t=c.stories.tasks;
        int code=c.stories.taskCode(k);
        if(action==ENTER){
            if(route(code))c.routes.engage(c,k);
            else c.mission.begin(c,FieldMission.ESCORT,k,place(c,code==0?1412:code));
        }else if(action==WAIT){
            int target=opening(c,code==0?1412:code);
            if(target>c.time)c.waitHours(Math.min(24,(target-c.time+PER_HOUR-1)/PER_HOUR),false);
        }else if(action==SOFT||action==HARD){
            if(t.revisiting(c))t.repair(c,action==SOFT);
            else if(t.interpret(c,action==SOFT)){
                c.stories.taskFinished(c,code,false);
                c.spendHours(4);
            }
        }else if(action==WHEAT30||action==WHEAT60)t.aid(c,action==WHEAT30?30:60);
        else if(action==SOUP)t.soup(c);
        else if(action==RETURN)t.giveBack(c);
        else if(action>=FIRST&&action<=LAST){
            if(k==16){
                int n=action-FIRST;t.questioned=n+1;
                String answer=REMARKS[n==0&&t.warehouse<2?3:n];
                c.chronicle.choice(c,0,"玛蕾克与仓库",answer,REASONS[n]);
                c.note(RanksTalk.plus("玛蕾克",answer));
            }else c.routes.answer(c,1+action-FIRST);
        }else if(action==EXTRA)switch(k){
            case 2->t.disclose(c);
            case 5->{
                if(t.taught())t.readTide(c);
                else{
                    t.asked=true;
                    c.chronicle.add(c,0,"搁浅后的车辙",FISHER);c.note(FISHER);
                }
            }
            case 12->c.routes.start(c,1221);
        }
    }
}
