package cn.blockcrown.sim;

import static cn.blockcrown.sim.Tales.*;

/** One personal decision per companion. Only facts and the selected answer are saved.
 * The field and the map use the same settlement, conversation and revision token. */
public final class Aftermath {
    public int day,dead,injured,allies,guards;
    public boolean won,defending,assault,deferred;
    public String opponent,place;
    public int choice,answered=-1,echoed=-1;
    // The first remark belongs to the dated entry. Later remarks are short-lived.
    // Battle numbers disambiguate two settlements within the same campaign minute.
    private int firstBattle,firstMark,lastMark,markBattle,markTime;

    int battleNumber(){return firstBattle;}
    public Aftermath() {}
    Aftermath(Campaign c,Campaign.Party p,boolean won,int dead,int injured,int allies,int defended,int guards){
        day=c.day();firstBattle=c.battles;this.won=won;this.dead=dead;this.injured=injured;this.allies=allies;
        defending=defended>=0;assault=p.kind==Dominion.GATE;
        this.guards=defending?guards:0; // A hostile garrison is never counted among our losses.
        opponent=p.name;
        if(defending||assault)place=c.sites.get(defending?defended:p.origin).name;
    }

    private static final int COVER=1,COUNTER=2,LANCE=3;
    private record Remark(String cover,String counter,String lance){}
    private static final Remark[] REMARKS={
        new Remark("替人挡刀，你倒不怕疼。袖口给我看看。","挡完还能立刻还手，你真稳得住。胳膊没拉着吧？","那一枪扎得真准。手麻了吧？伸过来我揉揉。"),
        new Remark("你替人挡那一刀，可把我这老头子吓得不轻。","挡开了还能顺势还手，年纪轻轻，手上真沉得住气。","马上那枪漂亮。换我，早从马背上掉下来了。"),
        new Remark("那一刀我都没看清，你倒替人挡了。","挡开就还手。比林子里的野猫还快。","骑着马颠成那样还能扎中，你的手怎么稳得住的？"),
        new Remark("你替人挡的那刀，当的一声，我都听见了！","挡得好，还得也好！就是脚底下站得太飘。","那枪扎中了！枪头拿来，我看看卷了没有。"),
        new Remark("你替人挡了一刀。他欠你一回，我记下了。","挡一下，还一下。没多费力气，不错。","那一枪扎得干脆，马也跑出了力气。"),
        new Remark("你替他挡了一刀，这份情他可得记在心里。","刚挡开就还手，对手怕是连气都没喘过来。","那一枪真干净，回去我得原原本本写进记录里。"),
        new Remark("你替人挡刀那一下，看得我心都提到了嗓子眼。真险。","从挡开到还手，前后也就一眨眼的工夫。","马在颠，枪怎么还能准？等会儿你得给我讲讲。"),
        new Remark("你光顾着替人挡刀，背后空着呢。我在后头直喊。","挡完就还手，痛快！下马以后教我两招。","那一枪扎得好！你的马也出了力，多喂它一把。")
    };
    /** Called once after Tales.afterBattle. Only confirmed actions in this engagement count.
     * A check without a successful answer is not a counterattack. */
    public static void witness(Campaign c,FieldDeeds deeds){
        if(deeds==null||c.battles<=0||c.encounter>=0)return;
        int id=-1;
        for(int k:c.tales.riders()){
            Aftermath event=c.tales.links[k].aftermath;
            if(event==null||c.stories.silent(k))continue;
            if(event.markBattle==c.battles)return;
            if(id<0||event.firstBattle==c.battles)id=k;
        }
        if(id<0)return;
        Link l=c.tales.links[id];
        Aftermath a=l.aftermath;
        if(l.phase!=FRIEND||a==null||a.markBattle==c.battles)return;
        int mark=deeds.cover()>0?COVER:deeds.answers()>0?COUNTER:deeds.lances()>0?LANCE:0;
        if(mark==0)return;
        if(a.firstBattle==c.battles)a.firstMark=mark;
        a.lastMark=mark;a.markBattle=c.battles;a.markTime=c.time;
    }
    private static String remark(int id,int mark){
        Remark voice=REMARKS[id];
        return switch(mark){case COVER->voice.cover;case COUNTER->voice.counter;case LANCE->voice.lance;default->"";};
    }
    private String recent(Campaign c,int id){
        return markBattle==c.battles&&c.time>=markTime&&c.time-markTime<2*Campaign.PER_DAY?remark(id,lastMark):"";
    }

    private record Answer(String label,int trust,int morale,int training,String words,String echo,String entry){
        private static String change(String name,int n){return n==0?"":"，"+name+(n>0?" +":" −")+Math.abs(n);}
        String effect(Campaign c){
            int gain=Math.min(morale,100-c.morale);
            String text=change("信任",trust)+change("士气",gain)+change("经验",training);
            return text.isEmpty()?"士气已满":text.substring(1);
        }
    }
    static String reserved(Campaign c,int good,int amount){
        if(c.cargo[good]<amount)return "还缺"+Campaign.GOODS[good]+" "+(amount-c.cargo[good])+" 份";
        int active=c.tales.active;
        if(active>=0&&c.tales.links[active].path==VILLAGE){
            var task=Roadfolk.ALL[active];
            if(task.good()==good&&c.cargo[good]-amount<task.amount())return "给"+task.name()+"留出"+task.parcel();
        }
        return "";
    }
    private record Story(String title,String question,String call,int good,int amount,Answer aid,Answer other){
        String cost(){return good<0?amount+" 银":Campaign.GOODS[good]+" "+amount+" 份";}
        String blocked(Campaign c){
            if(good<0)return c.gold<amount?"还缺 "+(amount-c.gold)+" 银":"";
            return reserved(c,good,amount);
        }
    }
    // Same order as Roadfolk.ALL. These are decisions about how to look after the party,
    // not a second verdict on the companion's original petition.
    private static final Story[] STORIES={
        new Story("袖里的名字","拆旧衣裳的时候，我摸到里子上绣了个‘安’字。咱们也把名字和住处缝进袖口吧，万一出事，好给家里送个信。",
            "你来一下，袖口的事，我想跟你商量商量。",3,1,
            new Answer("捻线绣名，先绣我的",1,5,0,"手伸直，别动。你家在哪条巷子？光催着别人报，你自己还没说呢。","袖子一翻，就知道该找谁了。",
                "我拿了一束羊毛给桑禾捻线。她拉过我的袖口，先绣了我的名字。"),
            new Answer("两人一组，互记住处",0,0,3,"那你记我的。青禾村，门前有两棵桑树，矮的那棵是我栽的。记住没有？说一遍我听听。","你家怎么走，我还记着呢。不信你考我。",
                "我们约好两人一组，互相记住对方家怎么走。桑禾捡了根树枝，先把青禾村画在地上。")),
        new Story("勒肩的绳","这担架绳是我从船上拆来的。拴船没得挑，勒在人肩膀上，走一里地就见血。得换。",
            "你来摸摸这绳子，硬得跟铁条似的。",-1,16,
            new Answer("买宽肩带，换下旧绳",1,5,0,"你摸摸，软和吧？接缝朝外，磨不着肉。十六银，哼，那卖带子的可没少赚。","肩膀没再磨破。那十六银，花得不算冤。",
                "我出了十六银。老温拆下担架上的旧船绳，换了两条宽肩带，抬起来能平铺在肩上。"),
            new Answer("留钱发饷，练换肩抬",0,0,3,"也成，不花钱。我喊号子，数到三才许松手。谁提前松，担架上那位可饶不了他。","我喊到三，他们真一块儿换了肩。难得。",
                "饷钱没动。老温自己扛起担架，喊着船工的号子，教我怎么踩着步子换肩。")),
        new Story("林边的脚印","收队的时候，我看见一行脚印，绕了个大圈才跟上来。林子里岔路多，得给落在后头的人留个记号。",
            "林子里有行脚印。你跟我去看看。",4,1,
            new Answer("剪皮条，系在低枝上",1,4,0,"系低点。累了的人只看脚底下。我走最后，边走边收，省得敌人也跟来。","最后一根皮条也收了。鸟啄过，还能用。",
                "苔雁把一张皮子剪成细条。前队一路系在低枝上，她走在最后，挨根收了回来。"),
            new Answer("不留记号，教打鸟哨",0,0,4,"两短一长。吹完停一会儿，留神听有没有人回。","刚才那声山雀是咱们的人。吹得走调，倒是一听就能认出来。",
                "我们没在树上留记号。苔雁拢起手，教我吹一种鸟哨，走散的人听见就能找回来。")),
        new Story("两种响声","锣一响，有人往前冲，有人回头找担架，全乱了！喊破嗓子也没人听得清。我想打两块响铁，让他们听声办事。",
            "过来听！我敲两下，你说哪个是哪个。",5,1,
            new Answer("打两副响铁，一高一低",1,0,6,"薄的声高，叫人往前冲。厚的传得远，喊抬担架的。谁再说没听见，我就在他耳边敲！","低的那声一响，担架就过来了。管用！",
                "布岑把一块铁锭分成两半，打了两副响铁。薄的叫人上前，厚的招呼抬担架的人。"),
            new Answer("先敲盾背，分长短",0,2,0,"行，省块铁。你敲，我闭眼听。隔着一排人，要是还听得清，就算你敲得像样。","没等你敲第三下，我就听懂了！",
                "我翻过盾，敲盾背给布岑听。他闭着眼分长短，一次也没猜错。")),
        new Story("锅底的三份","值哨的总是最后来吃，锅里只剩汤水，能照见脸。开饭前先给他们留几份，行不行？",
            "锅里就这么点东西。你过来，咱俩算算。",0,3,
            new Answer("拨三份面包给值哨的",1,6,0,"三份，我数过了。拿块布来盖严，别让它干了。谁伸手，我就记谁的名字。","最后下哨的也吃上热饭了。三份，没人偷拿。",
                "开锅前，赫娅和我先数出三份面包，用布盖好，压上一把木勺。大家都知道那是留给夜哨的。"),
            new Answer("先给下一队上阵的吃",-1,0,4,"照你说的办。夜里有人饿醒了，我就叫他来找你，你自己跟他说。","后半夜的人没剩饭了，我给他们添了碗水。",
                "我让下一队上阵的人先吃。赫娅把勺子搁在锅沿上，好一会儿没理我。")),
        new Story("报平安","有个兵托我写信报平安。可他家里看不懂官话，信送到了，谁念给他们听？",
            "有空吗？听我念封信，看像不像人话。",-1,12,
            new Answer("雇个懂乡音的信使",1,5,0,"怎么念，我都写在纸边上了。他母亲一听那熟悉的乡音，准能听出是自家孩子说的话。","信使回来了。家里听懂了，还骂他不早写。",
                "我付了十二银，让弥罗找个懂乡音的信使。信里就一句平安，得用家乡话念给家里听。"),
            new Answer("让同乡互相捎口信",0,0,3,"那再说一遍。地名照你们老家的叫法说，别学我念。要是捎错了村子，家里人可收不到信。","这回连小名都捎对了，家里人放心了不少。",
                "我们托同乡捎口信。弥罗让他们挨个说了一遍。有个村名很拗口，我也跟着念了三回。")),
        new Story("看不见星的夜里","守后半夜的人问我，阴天看不见星，怎么知道几时换岗。我拿碗试过漏水，还算准，就缺根刻时辰的木尺。",
            "阴天守过整夜吗？我有件事想问你。",2,1,
            new Answer("锯根木尺，刻上时辰",1,0,5,"头一道你来刻，我数水滴。先别跟我说话，数乱了，最后一班就得多守半个时辰。","阴天也能按时换岗了。我还多睡了一会儿。",
                "泽娜守着那碗水数水滴，点了头我才下刀。水漏尺上的第一道是我刻的。"),
            new Answer("两人一班，互相叫醒",0,3,0,"那头一班算我一个。困了我就给你背星星的名字，阴天也背得出来。","有人陪我守到天亮，还听我背完了星星。",
                "我把夜哨改成两人一班。泽娜拿过名册，在头一行写上了自己的名字。")),
        new Story("鞍后的绳圈","空马从身边跑过去，徒步的人干着急，抓不着。我想在鞍后拴个皮圈，弯腰就能拉人一把。",
            "你那马鞍后头，借我拴个东西行不行？",4,2,
            new Answer("裁两条皮带，拴个皮圈",1,2,4,"你在底下拽住，使劲拽，马不怕。还得收短一指，不然要套住脚。","皮圈吃得住劲。我挂上去试的，马直瞪我。",
                "乌岱在鞍后拴了两条皮带。我站在地上试了试，一抬手正好抓得住。"),
            new Answer("不拴了，斥候轻装探路",-1,0,5,"行，听你的，我去探路。要是有人跟不上，我就下马陪他走，你别催我。","我勒着马等了等后头的人。它不乐意，我乐意。",
                "我让斥候轻装先走。乌岱把那两张没裁的皮子卷好，上马前又回头看了看队尾。"))
    };
    private record Counsel(String purse,String orders){}
    private static final Counsel[] COUNSEL={
        new Counsel("饷不够发？我给人缝几天衣裳，还能贴补点。","要跟大队走了？等等，袖口这针还没收。"),
        new Counsel("饷还差多少？我的可以晚点给，别说出去。","过河跟紧我，浅滩我认得，踩偏了可深着呢。"),
        new Counsel("银子先给大家发饷。我进林子打些猎物，饿不着。","你看旗走。林子那边我盯着。"),
        new Counsel("先发饷！磨刀石还能用，翻个面就是了。","听清号角再拔刀！别一响就往前冲。"),
        new Counsel("饷钱不够。买粮那份别动，我看着呢。","走慢些，粮车没跟上。你想饿着肚子打仗？"),
        new Counsel("没钱发饷就直说，别又让我去说‘明天’。","军令我听懂了。后头那几个没有，我去说。"),
        new Counsel("我数了三遍，饷银还是不够。不是我数错。","夜里行军，跟着旗尖上头那颗星。我指给你看。"),
        new Counsel("饷不够也别卖马！别的都好商量。","前队跑得太快了。路窄，给后头的留点地方。")
    };

    public String summary(){
        String event=defending?(won?"守住":"撤离")+place:assault?(won?"攻下"+place:"攻"+place+"受挫"):
            (won?"击退":"败于")+opponent;
        return "第"+day+"日    "+event+"，本队阵亡 "+dead+" 人，负伤 "+injured+" 人"+
            (allies>0?"，援军阵亡 "+allies+" 人":"")+(guards>0?"，守军阵亡 "+guards+" 人":"");
    }

    /** A single earned entry for the person whose page is open, including former companions.
     * No new save data. Dates and casualties stay anchored to their actual events. */
    public record Memory(String name,String title,String event,String note,String quote) {}
    public static Memory journal(Campaign c,int id){
        if(id<0||id>=c.tales.links.length)return null;
        Link l=c.tales.links[id];
        if(l.phase!=FRIEND||l.outcome!=PUBLIC&&l.outcome!=SELL)return null;
        var p=Roadfolk.ALL[id];
        Aftermath a=l.aftermath;
        if(a==null){
            // Use the archived decision. Earlier versions also rewrote Link.day on rejoining.
            for(var page:c.chronicle.pages)if(page.key==Chronicle.TALE+id&&page.answer!=null&&!page.answer.isBlank()){
                String event="第"+page.day+"日    "+Realm.PLACES[c.tales.destination(id)].name();
                return new Memory(p.name(),p.title(),event,page.answerRole!=Chronicle.CHOICE?page.answer:"我那天答的是“"+page.answer+"”。",page.detail);
            }
            return null;
        }
        Story s=STORIES[id];
        if(a.choice==0){
            // The open question is already the body of the page. A postponed one gets a bookmark.
            return a.deferred?new Memory(p.name(),s.title,a.summary(),"我和"+p.name()+"说好了，有空再谈这件事。",remark(id,a.firstMark)):null;
        }
        if(a.choice!=AID&&a.choice!=ALTERNATIVE||a.answered<0||a.answered>c.time)return null;
        Answer selected=a.answer(id);
        int decisionDay=a.answered/Campaign.PER_DAY+1;
        String note=(decisionDay==a.day?"":"第"+decisionDay+"日，")+selected.entry;
        String heard=a.echoed>=a.answered&&a.echoed<=c.time?selected.echo:remark(id,a.firstMark);
        return new Memory(p.name(),s.title,a.summary(),note,heard);
    }
    Scene scene(Campaign c,int id){
        Story s=STORIES[id];
        boolean today=day==c.day();
        String lead=dead>0?(today?"刚点过名，少了 ":"那天点名，少了 ")+dead+" 个人。":
            injured>0?(today?"这一仗，咱们伤了 ":"那一仗，咱们伤了 ")+injured+" 个人。":
            guards>0?"守城的有 "+guards+" 个人没回来。":allies>0?"来帮忙的死了 "+allies+" 个人。":
            !won?(today?"刚撤下来，我还没喘过气。":"那天撤下来，我半天没喘过气。"):
            defending?(today?place+"守住了，正好跟你说件事。":"守住"+place+"那天，我就想跟你说了。"):"";
        if(firstMark!=0)lead=remark(id,firstMark);
        String warning=s.good<0&&c.gold-s.amount<c.wages()?"。会动用军饷":
            s.good==0&&c.cargo[0]-s.amount<c.dailyFood()?"。剩余口粮不足一天":"";
        String risk=s.other.trust<0&&c.tales.links[id].trust<=3?"。离队后须重获信任":"";
        String question=id==1&&c.stories.stage(1)>0?
            "宽肩带只够两副担架。剩下的还捆着旧船绳，抬一趟肩膀就磨掉一层皮。得再换一批。":s.question;
        return new Scene(s.title,lead+question,summary(),
            new Reply(AID,s.aid.label+"（"+s.cost()+"）",s.aid.effect(c)+warning,s.blocked(c)),
            new Reply(ALTERNATIVE,s.other.label,s.other.effect(c)+risk,""),
            new Reply(LATER,"先放一放，回头再说","保留这件事，日后可在人物簿重提",""));
    }
    private Answer answer(int id){return choice==AID?STORIES[id].aid:STORIES[id].other;}
    void choose(Campaign c,int id,int code){
        // Tales.choose validates the current page and ticket before consuming its revision.
        Story s=STORIES[id];
        if(code==LATER){
            deferred=!deferred;
            c.message=deferred?"有空了，到人物簿里找"+Roadfolk.ALL[id].name()+"。":summary();
            return;
        }
        choice=code;answered=c.time;
        Answer a=answer(id);
        String effect=a.effect(c);
        if(code==AID){
            if(s.good<0)c.gold-=s.amount;
            else c.cargo[s.good]-=s.amount;
        }
        c.tales.links[id].trust+=a.trust;
        c.morale=Math.min(100,c.morale+a.morale);
        c.xp+=a.training;
        String name=Roadfolk.ALL[id].name();
        String decision=a.label+(code==AID?"，支出 "+s.cost():"")+"。"+effect;
        c.note(RanksTalk.plus(name,decision));
        String picked=code==AID?a.label+"（"+s.cost()+"）":a.label;
        c.chronicle.choice(c,0,name+"（"+s.title+"）",RanksTalk.plus(RanksTalk.plus(summary()+"。",a.words),effect),picked);
    }
    String echo(int id){return answer(id).echo;}
    public String counsel(Campaign c,int id){
        if(c.gold<c.wages())return COUNSEL[id].purse;
        if(c.career.support(c)>0||c.career.duty>=0)return COUNSEL[id].orders;
        return null;
    }
    public String response(Campaign c,int id){
        if(echoed>=0&&c.time-echoed<6*Campaign.PER_HOUR)return echo(id);
        if(echoed<0&&c.time-answered<6*Campaign.PER_HOUR)return answer(id).words;
        return null;
    }
    Courtesy.Reply salute(Campaign c,int id){
        if(choice==0)return deferred?null:new Courtesy.Reply(dead+injured+allies+guards>0?Motion.COMFORT:Motion.PONDER,STORIES[id].call);
        if(echoed>=0&&c.time-echoed<Campaign.PER_DAY)
            return new Courtesy.Reply(answer(id).trust<0?Motion.PONDER:Motion.GREET,echo(id));
        String seen=recent(c,id);
        if(!seen.isEmpty())return new Courtesy.Reply(Motion.GREET,seen);
        String tip=counsel(c,id);
        return tip==null?null:new Courtesy.Reply(c.gold<c.wages()?Motion.PONDER:Motion.GREET,tip);
    }
}
