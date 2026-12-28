package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.PER_DAY;

/** Travellers stay with the wagon. A witness cannot remember an event that
 * predates joining the party. Source: design/claude/36/同行与营中.md. */
public final class CampVoices {
    private CampVoices(){}
    static final String[][] FAREWELL={
        {"那我就在这儿等着。换下来的绷带别乱扔，攒一包，回来给我洗。","回来了？站好，我看看。还行，就是又瘦了。这身衣裳几天没洗了？","这么久才回来！袜子我都给你补好两双了，就等你来拿。坐下歇歇吧，刚烧好热水。"},
        {"行，我正好歇歇腰。过河找别人可以，别找那种先收钱的。","才几天就想起我了？我还当你们找着便宜船夫了呢。","总算回来了。这地方的麦酒寡淡得很，没一口喝得惯。你们要是再不来，我就自己先走了。"},
        {"嗯。夜里扎营，先看风往哪边刮。没别的了。","老远就听见你们了。人都在？","好些天了。我去路口看过几回，没看见你们。"},
        {"留我一个？行！你们那些刀别乱磨，等我回来磨！","可算来了！这地方连块像样的铁砧都没有，锤下去全是闷响。走不走？","你把我忘了是不是？这儿能修的兵器和马具我都收拾完了，一件没落下！"},
        {"车上的面包我数过了，数写在袋口上。少了别赖我，我人在这儿。","我走的时候车上有几天的粮，现在还剩几天？别猜，去数。","{天数}天。我按日子划的记号，一天没差。这几天的开销我自己垫了，不用算在队里。"},
        {"这就把我撂下了？行。外头有人跟你说‘自己人好商量’，你先捂住钱袋。","我在这儿听了不少市井里的牢骚，顺道把周边各家的价钱也摸了个底。你呢，这几天没让人占便宜吧？","我差点就在这儿改行了。真的，人家请我代写情书，给得还不少。"},
        {"水囊都灌满了。喝到一半就得找井，别等喝干了再找。","我算你后天才到。早了也好，水刚打上来，喝一口。","这几天傍晚我都去路口站一会儿，星象倒没怎么变，就是一直没见着你们的影子。"},
        {"拉车那匹左前蹄该换铁了，别忘了。走吧走吧，别回头，它看见了要跟。","听见车轱辘响，我就出来了！拉车那匹瘦了，谁喂的？","再不来我就骑马沿路找你们去了。这匹畜生歇了几天，脾气都见长，再不溜达就要闹了。"}
    };
    static final String[][] AFTER={
        {"{名}那件外衣还在我筐里，袖子才补了一半。我先把它补完，别的事等会儿再说。","别站着，坐下，胳膊抬起来我看看。骨头没伤着，只是皮肉破了，我给你缠上绷带。"},
        {"给{名}留的那口酒，我倒路边了。也不知道倒得对不对。","船翻了先数人，东西回头再捞。人齐不齐？你去数，我看车。"},
        {"前几天的脚印里还有{名}的，鞋跟磨歪了，我认得。今天我找了两遍。","后头没人追了，我走回去看过两遍。睡吧。"},
        {"我答应给{名}磨刀的！磨好了，就搁在那儿！谁也不许拿！","输就输了！刀都拿来，卷了刃的今晚别往鞘里插！"},
        {"少了一个人的口粮。账我先记下了，等大伙儿静下来再念吧。","车上还剩什么，我正在点。你先别过来问，点完我叫你。"},
        {"到了青禾村，总得有人去{名}家里报个信。这种话最难开口，但我比你们更知道怎么说，届时我去吧。","我替人圆了半辈子的话，可今天这事，实在找不出什么像样的说法。你先歇着，明早我再想。"},
        {"夜哨的名单上，{名}就排在我后头。我还没划，那一班我先守着。","我把今天的时辰从头排了一遍，想看看是哪儿慢了。只是到现在还没理出头绪。"},
        {"拉车那匹今天老往后看，{名}喂过它两回。走吧，别让牲口一直在原地耗着。","马牵回来了，腿上全是泥。你也去洗洗，水我打好了。"}
    };
    private static final int[] SPEAKER={4,1,0,6,2,7,3,5};
    static final String[][] CAUTION={
        {"他们{敌}个，咱们{我}个。我数了两遍。","{敌}个对{我}个。数我报了，主意你拿。"},
        {"人太多了。撤也不丢人。","咱们就这几个人，你可想好了。"},
        {"还有{伤}个伤着呢。再添，车上没地方了。","能不打就先别打，伤的还没好呢。"},
        {"昨晚好多人没睡着，我都看见了。","大伙儿今天话很少。你去说两句吧。"},
        {"路窄。骑兵得下马。","这儿摆不开人。"},
        {"他们有{骑}匹马！看好两边！","听见蹄子了，{骑}匹。弓手往后站！"},
        {"弓手有{弓}个！盾都举起来，别心疼！","箭雨要来了！把盾举齐，护住头脸！"},
        {"那边是{将}。想说话就趁现在。","要是有话想对{将}说，趁还没动手先过去吧。"}
    };

    static String parted(Campaign c,int mate){
        var link=c.tales.links[mate];
        if(link.parted<=0||link.phase!=Tales.FRIEND||link.trust<3||c.tales.travelling(mate)||
            c.stories.retired(mate)||c.stories.wartimeReport(c,mate))return "";
        if(c.stories.silent(mate))return "……";
        int days=(c.time-(link.parted-1))/PER_DAY;
        int version=c.here!=c.tales.where(mate)||days<1?0:days<14?1:2;
        return FAREWELL[mate][version].replace("{天数}",Integer.toString(days));
    }

    /** Same unit counts, ground and turn of battle as the deployment screen.
     * Pure: reopening either sheet cannot change the speaker or the variant. */
    public static String caution(Campaign c){
        if(c.tales.seats()==0||!Deployment.available(c))return "";
        return caution(c,Deployment.preview(c));
    }
    static String caution(Campaign c,Deployment.Brief brief){
        if(brief==null)return "";
        var party=c.parties.get(c.encounter);
        int own=c.count()+1+c.career.support(c),opponent=c.opposition(),hurt=c.company.injured(c);
        for(int row=0;row<SPEAKER.length;row++){
            int mate=SPEAKER[row];
            if(!c.tales.with(mate)||c.stories.silent(mate)||c.stories.retired(mate))continue;
            boolean meets=switch(row){
                case 0,1->2*opponent>=3*own;
                case 2->3*hurt>=own;
                case 3->c.morale<40;
                case 4->brief.field().choke();
                case 5->brief.enemyHorse()>=3;
                case 6->brief.enemyArchers()>=4&&c.troops[0]+c.troops[1]>0;
                case 7->party.kind==Dominion.NOBLE&&party.hero>=0&&party.hero<Dominion.LORDS.length&&c.relations.mayParley(c);
                default->false;
            };
            if(!meets)continue;
            String words=CAUTION[row][c.battles&1].replace("{敌}",Integer.toString(opponent))
                .replace("{我}",Integer.toString(own)).replace("{伤}",Integer.toString(hurt))
                .replace("{骑}",Integer.toString(brief.enemyHorse())).replace("{弓}",Integer.toString(brief.enemyArchers()));
            if(row==7)words=words.replace("{将}",Dominion.LORDS[party.hero]);
            return Stories.name(mate)+"：“"+words+"”";
        }
        return "";
    }
}
