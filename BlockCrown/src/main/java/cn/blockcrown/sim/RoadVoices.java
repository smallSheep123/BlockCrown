package cn.blockcrown.sim;

/** Dialogue keyed by event time, approved in design/claude/36/全书一审与触发定稿.md §三. */
final class RoadVoices {
    private RoadVoices(){}
    private record Voice(String publicWord,String privateWord,String again,String road,
                         String arrive,String hurry,String decide){}
    private static final Voice[] CAST={
        // 桑禾
        new Voice("挂上去了，风一吹老翻面，我拿两针钉住了。营里要是还装看不见，我就站这儿念名字。",
            "钱你收好，我不数。这截红线我留着，别跟我要。",
            "来了？这回可别叫我等到天黑。十七件军衣，来领的还是十六个人，那件没人领的还在我包里。",
            "领口又敞着，过来，我给你别上。风硬，别着了凉。",
            "到了。你先擦把脸，再去见人家。","快走吧，去{地}，别耽误了时辰。","那件军衣怎么办，你想好了没有？"),
        // 老温
        new Voice("贴高点，省得哪个混账顺手揭了。行了，往后谁都能靠岸，我又得跟人抢地方。",
            "行，算我一股。桥底下那些筏子，明天就得叫人家挪。这话你去说，我不去。",
            "哟，还敢来？那趟空船的钱我可记着。税吏还咬定是七车，非要我赔。你去是不去？",
            "走稳点，别颠着我的腰。赶在日子前头到就行，别学小伙子瞎跑。",
            "到了。喘口气，我这腰可没你年轻。","{地}还没到呢，天可不等人。走！","凭据还在我怀里捂着呢，你倒是说句话。"),
        // 苔雁
        new Voice("他们看懂了。有个放羊的拿手指沿着山口描了两遍。走吧。",
            "他数钱，我看着他把皮子卷起来。走吧。",
            "你来了。林子里的套子还在，马蹄印又多了一行。这回别让我等。",
            "跟着我走。小点声，前头有鸟。",
            "到了。先办事。","去{地}。快些，别歇。","皮子还没给人。等你说。"),
        // 布岑
        new Voice("这才对！今晚就开炉，挂回去谁都能敲。别站那儿，过来拉风箱！",
            "行，卖。钱你去收，我不去。钟我照样好好铸，铸坏了丢的是我的脸！",
            "你还知道来！钟舌到现在也没影儿！这回说好哪天，我再生炉子！",
            "走啊！磨蹭什么？这点路还要歇两回？",
            "到了！办事，别东张西望！","去{地}！还磨蹭？","铜就在那儿，你倒是说往哪儿挂！"),
        // 赫娅
        new Voice("几户？报上来，我排个次序。头一户今晚就来拿钥匙，丢了照价赔。",
            "官价，一个子儿没多。钥匙他拿走了。你满意了？",
            "八把锁，九把钥匙，这事还没完。上回我替你圆了三回话，这回不圆了。哪天走，说个准日子。",
            "面包按天分好了，一天一份，别提前拿。到了地方还得剩一份。",
            "到了。东西先点清，再进去。","去{地}，剩下的工夫刚够，不能再停。","钥匙在你手里，拖着它也不会自己开门。"),
        // 弥罗
        new Voice("行，明早照实念。行会的人要是瞪我，你就站我边上，别真走开。",
            "那就再念错一回。钱你先拿着，明早别来听。",
            "又来了？行，我再信你一回，算我耳根子软。那张船契的事还没完，去不去，给个准日子。",
            "待会儿碰见人，你点头就行，话我来说。外乡口音一开口，人家就多收钱。",
            "到了。你先别开口，看我的。","去{地}，再晚我可圆不回来了。","船主等着听呢，你想好没有？"),
        // 泽娜
        new Voice("那我今晚先把尺寸算好，明早就去刻。你帮我扶着石头，刻歪了要从头来。",
            "图给他了。他没细看，先数了数有几口井。钱在这儿，你点点。",
            "上回我把你来的时辰算错了，这回你自己说。那口井我又量了一遍，还是只到膝盖。",
            "白天看影子，夜里看星星，丢不了。我算过，照这么走来得及。",
            "到了，跟我算的差不多。","去{地}，我算过，再歇一回就赶不上了。","那个商贩又来问了。图卖不卖，你说呀。"),
        // 乌岱
        new Voice("好！我这就挨家去喊，叫他们都来认。你的马借不借？",
            "赏钱领了，够换匹快的。扣子我留下一枚，这个你别管。",
            "可算来了！那匹空鞍马还拴着，铜扣也没人认。这回别磨蹭，说走就走！",
            "上路！快些走，别在半道上耽搁。",
            "到了！马我去拴，你先进去。","去{地}！别歇了，快！","铜扣还揣着呢。给谁，你快说。")
    };
    static String verdict(int id,int answer){
        return answer==Tales.PUBLIC?CAST[id].publicWord:CAST[id].privateWord;
    }
    static String memory(Campaign c,int id,Tales.Link link){
        if(link.day==c.day())return verdict(id,link.outcome);
        var p=Roadfolk.ALL[id];
        return link.outcome==Tales.PUBLIC?p.memoryA():p.memoryB();
    }
    static String again(int id){return CAST[id].again;}
    static String road(int id){return CAST[id].road;}
    /** Travelling as friends carries no deadline. Only an outstanding errand does. */
    static String together(int id){
        return switch(id){
            case 1 -> "走稳点，别颠着我的腰。我可不跟你们小伙子比腿脚。";
            case 6 -> "白天看影子，夜里看星星，丢不了。你管走，我管认路。";
            default -> road(id);
        };
    }
    static String arrive(int id){return CAST[id].arrive;}
    static String hurry(int id,String site){return CAST[id].hurry.replace("{地}",site);}
    static String decide(int id){return CAST[id].decide;}
    static String hurt(Campaign c,int id,Roadfolk.Camp voice){
        if(c.here>=0){
            if(id==2)return "那个瘸着的，别让他自己去找医官。我扶他去。";
            if(id==7)return "先扶他们进屋，屋里没风。马我来卸，你快去找医官。";
        }
        return voice.hurt();
    }
    static String hungry(Campaign c,int id,Roadfolk.Camp voice){
        if(id==2&&c.here>=0)return "趁天还亮，我去村外林边转一圈，看能不能打点野物补补粮草。";
        if(id==4&&!(c.stories.choice(4,4)==2&&c.stories.serving(id)))
            return "车底就剩这些了，再省也撑不了几天。从今晚起，一人一瓢。";
        return voice.hungry();
    }
    static String rest(Campaign c,int id){
        if(id==0&&c.career.wounds<=0)return road(id);
        if(id==1&&c.here>=0)return "岸上的汤还是这么咸。不过刚下船，总归比干嚼麦饼强。";
        if(id==6&&c.hour()>=6&&c.hour()<19){
            if(c.naval.afloat())return "船老晃，杆子立不住，今天量不准了。";
            return c.hour()<12?"影子还长着呢，没到正午。你先走，我量完这一根就跟上。":
                "影子转到东边去了，过了正午。你先走，我量完这一根就跟上。";
        }
        if(id==7&&c.here>=0)return "马拴好了，豆子也喂了。它不爱在这儿待着，我也不爱。什么时候走？";
        return Roadfolk.ALL[id].camp();
    }
}
