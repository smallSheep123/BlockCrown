package cn.blockcrown.sim;

/** Short, non-transactional street lines. No prices, rewards, actions or campaign RNG here. */
public final class Courtesy {
    private Courtesy(){}
    public static final int SALUTE=1,WAVE=2,CLAP=3,CALL=4,CRY=5,PALM=6;
    public static boolean known(int gesture){return gesture>=SALUTE&&gesture<=PALM;}
    public record Reply(int motion,String words) {}
    // Roadfolk order. The two memories are only spoken after choosing an outcome.
    private record Voice(String first,String road,String missed,String publicMemory,String privateMemory,
                         String comfort,String ponder){}
    private static final Voice[] VOICES={
        new Voice("先别动，你袖口那根红线松了。","军衣包好了。你走慢点，别给我淋湿。",
            "袖口我拆了又缝，天都黑了，你人呢？","今早又有人来问那三截红线。","袖口这截红线还没缝牢呢，我手头正忙，待会儿再跟你说。",
            "过来，拿我袖子擦擦。反正要洗的。","线打结了？别硬扯，给我。"),
        new Voice("要过河？先说好，牲口另算钱。","催什么，等我把缆绳盘好。",
            "那趟我空船划回来的，船钱找谁要？","摆筏那丫头又找我赛船，净欺负老头。","桥底下没几条筏子了，光剩水声。",
            "坐这儿吧。船板硬，凑合一下。","慌什么，先把船稳住再说。"),
        new Voice("站那儿。你快踩着脚印了。","等等，前头有脚印，我去看看。",
            "我在雪里等到脚印都没了。","那两头小鹿长角了。别嚷，会吓跑。","山口我又去过，没有鹿群。",
            "你坐着，我看着路。没人过来。","走岔了？往回走，找上一个脚印。"),
        new Voice("大点声！冲这边说，这只耳朵好使！","锤子带了！你还磨蹭什么？",
            "炉子都凉透了！你上哪儿去了？","那俩孩子又搬凳子敲钟去了，胡闹！","又敲钟！准是货栈要关库门了。",
            "哭吧，我不敲了。谁惹的你？","先别下锤！看准了再敲，笨不了你。"),
        new Voice("来领粮的？几个人？照实报。","袋口扎紧。路上漏的，算你的。",
            "仓里问了我三回，三回我都说你快到了。","昨天六个孩子都领到粮了，我数了两遍。","库门钥匙管得严，就算我想通融也没辙。",
            "先把饼吃了。你那份，我没分给别人。","从头数。你念，我记。"),
        new Voice("外乡人吧？在南港打招呼，得请酒的。","待会儿听不懂就点头，我来说。",
            "这回倒见着人了，上回我可是白等了一趟。","那条船回港了，满船口音都在喊我。","那条船？漆换了。没认出来。",
            "不想说就别说，我也歇歇嘴。","话还没出口吧？那就还能改。"),
        new Voice("劳驾让一让，你踩着我量的影子了。","图带了，木簪也带了。我再查一遍。",
            "我从天黑等到星星落下去，你没来。","井边栽了一排树，你要不要去看看？","城里卖水论勺，我今天只买了两勺。",
            "你去睡吧，这一更我替你。我本来也醒着。","云太厚，我也认不出方向。等一等吧。"),
        new Voice("你也骑马？正好，这铜扣你见过没有？","我去紧一紧鞍带，说走就走！",
            "空鞍子都回来了，你怎么还没到？","那匹小马驹又跑了，主人在后头追呢！","新马快是快，过那片牧场我可不敢松缰。",
            "走，看看马去。马不笑话人。","先勒住马，前头听着不对劲。")
    };

    private static String familiar(Campaign c,int id,Voice voice){
        var link=c.tales.links[id];
        return switch(link.phase){
            case Tales.ROAD -> {
                int goal=c.tales.destination(id);
                if(c.here==goal)yield RoadVoices.arrive(id);
                if(c.tales.active==id&&c.tales.hours(c)<=9)yield RoadVoices.hurry(id,Realm.PLACES[goal].name());
                yield voice.road;
            }
            case Tales.VERDICT -> RoadVoices.decide(id);
            case Tales.FRIEND -> {
                if(id==0&&c.tales.with(id)&&c.company.injured(c)>0)yield "剪子给我，那边还有伤兵没换药。";
                if(link.day==c.day())yield RoadVoices.together(id);
                yield switch(link.outcome){
                    case Tales.PUBLIC -> voice.publicMemory;
                    case Tales.SELL -> voice.privateMemory;
                    default -> id==0?"袖口我看过了，没松。走你的吧。":voice.road;
                };
            }
            default -> link.broken>0?"这回说好日子，可别又让我白等。":voice.first;
        };
    }
    private static String address(Campaign c){
        if(c.career.rebel())return c.career.position();
        int rank=c.career.rank;
        return switch(rank){case 3,4,5->Career.RANK[rank];case 6->"大人";case 7->"陛下";default->"";};
    }
    private static String passing(int hour){
        if(hour<6||hour>=19)return "这么黑还赶路？看着点脚下。";
        if(hour<11)return "早啊，这么早就上路？";
        if(hour<14)return "吃了没有？酒馆的汤还热着。";
        return hour<17?"日头还高呢，坐会儿再走吧。":"天快黑了，今晚有地方住吗？";
    }
    /** Station 1 is a recruiter while a roaming guard has occupation 1.
     * Station 7 sells arms, while gesture role 7 works at the forge.
     * Keep original jobs intact for honour and the normal use-key pages. */
    public static Reply counter(Campaign c,int gesture,int station){
        if(!known(gesture))return null;
        boolean here=c.here>=0&&c.here<c.sites.size();
        boolean trade=here&&TradeGuide.open(c,c.here);
        if(station==1&&trade&&(gesture==WAVE||gesture==CALL)&&
                (c.compact.draftFrozen(c,c.here)||c.sites.get(c.here).recruits==0))
            return new Reply(Motion.GREET,LocalTrade.enlist(c,c.here));
        int role=switch(station){
            case 1->trade?LocalTrade.MUSTER:4;
            case 2->trade?2:4;
            case 3->trade||c.questTo>=0?3:4;
            case 7->trade&&Wardrobe.merchant(c).isEmpty()?2:4;
            default->station;
        };
        return answer(c,gesture,role,-1,false);
    }
    public static Reply answer(Campaign c,int gesture,int job,int companion,boolean attendant){
        if(!known(gesture))return null;
        Voice peer=companion>=0&&companion<VOICES.length?VOICES[companion]:null;
        if(peer!=null){
            // Both active gestures and passive greetings share the chapter outcome.
            if(c.stories.vanished(companion))return null;
            if(c.stories.silent(companion))return new Reply(Motion.CALM,"……");
            if(gesture==WAVE||c.stories.retired(companion)){
                String line=c.stories.recent(c,companion);
                if(!line.isBlank())return new Reply(c.stories.estranged(companion)?Motion.PONDER:
                    gesture==WAVE?Motion.WAVE:Motion.GREET,line);
            }
        }
        boolean guard=peer==null&&(job==1||job==5||job==6||job==LocalTrade.MUSTER);
        int rank=c.career.rank;
        if(peer!=null&&c.tales.links[companion].phase==Tales.BROKEN)
            return gesture==CRY?new Reply(Motion.COMFORT,"行了，先擦擦脸。那笔账以后再算。"):new Reply(Motion.PONDER,peer.missed);
        if(gesture==CRY)return new Reply(Motion.COMFORT,peer!=null?peer.comfort:
            attendant?"我就在边上，有事您叫我。":guard?"去屋檐底下坐会儿，没人撵你。":job==7?"炉子边上暖和，坐那只木墩吧。":"哎哟，怎么了？先坐下。");
        if(gesture==PALM)return new Reply(Motion.PONDER,peer!=null?peer.ponder:
            attendant?"要不先歇歇脚？路又不会跑。":guard?"迷路了？要去哪儿，我给你指。":"怎么了这是？丢东西了？");
        if(peer!=null){
            var link=c.tales.links[companion];
            // A wave still recalls the original petition. A salute can recall a shared battle.
            if(gesture==SALUTE&&link.phase==Tales.FRIEND&&c.tales.with(companion)&&link.aftermath!=null){
                Reply line=link.aftermath.salute(c,companion);
                if(line!=null)return line;
            }
            if(gesture==SALUTE&&link.phase==Tales.FRIEND){
                String line=c.stories.salute(c,companion);
                if(!line.isEmpty())return new Reply(Motion.GREET,line);
            }
            if(gesture==SALUTE||gesture==WAVE){
                boolean wary=link.phase==Tales.VERDICT||link.phase==Tales.FRIEND&&link.outcome==Tales.SELL&&link.trust<3;
                int motion=wary?Motion.PONDER:gesture==SALUTE||attendant?Motion.GREET:Motion.WAVE;
                return new Reply(motion,familiar(c,companion,peer));
            }
        }
        int action=guard||attendant||gesture==SALUTE?Motion.GREET:Motion.WAVE;
        String line=switch(gesture){
            case SALUTE -> {
                if(attendant)yield rank>=3?address(c)+"，您吩咐。":"哟，这礼行得比我还像样。";
                if(guard)yield rank>=3?address(c)+"，路上辛苦了。":
                    rank==2?"老兄，一看你就打过仗。":rank==1?"新来的吧？盔带系歪了。":"你好，过路的。别惹事就行。";
                if(job==7)yield "行礼站远些，当心炉子燎了袖子。";
                if(job==3)yield LocalTrade.mailGesture(c);
                yield c.renown>=20?"您就是那位？我还当要高些呢。":"哟，这么客气。您也平安。";
            }
            case WAVE -> {
                if(job==LocalTrade.MUSTER)yield "要人？过来说，别隔着街喊。";
                if(guard)yield job==5?"有公事？到这边来说。":job==6?"城墙上风大，帽子抓牢了。":"靠边走，别挡着大车。";
                if(attendant)yield "在呢在呢，没走丢。";
                if(job==7)yield "进来看吧，刚打好的，别上手摸。";
                if(job==2)yield "过来瞧瞧，刚到的货，看看不要钱。";
                if(job==3)yield LocalTrade.mailGesture(c);
                yield passing(c.hour());
            }
            case CLAP -> guard?"小点声，换班的才刚睡下。":job==7?"怎么样，这手艺不赖吧？":
                peer!=null?"行了行了，大伙儿都看着呢。":
                attendant?"别光拍手啊，赏口酒喝吧。":"拍什么手，有空来帮我搬东西。";
            case CALL -> job==LocalTrade.MUSTER?"来了来了，我把名册合上！":attendant?"来了来了，跟着呢！":guard?"听见了！我在站岗，走不开！":peer!=null?"听见了，什么事？":"等一下，我手上还有活呢！";
            default -> throw new IllegalArgumentException();
        };
        if(gesture==CALL&&(attendant||guard))action=Motion.SIGNAL;
        return new Reply(action,line);
    }
}
