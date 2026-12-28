package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.Council.*;

/** Spoken only when an order takes effect. Opening the register and resuming
 * a save must never advance the speaker or recreate a receipt. */
final class RanksTalk {
    private RanksTalk(){}
    static String speak(String who,String line){return who+"：“"+line+"”";}
    static String mate(int id,String line){return speak(Cohort.NAME[id],line);}
    static String camp(Campaign c,String a,String b,String s){
        var group=c.roll.cohort;
        for(int offset=0;offset<3;offset++){
            int member=(group.voice+offset)%3;
            if(!ComradeLook.present(c,member))continue;
            group.voice=(member+1)%3;
            return mate(member,member==0?a:member==1?b:s);
        }
        return "";
    }
    static String camp(Campaign c,String[] words){return camp(c,words[0],words[1],words[2]);}
    static String plus(String text,String line){return line.isBlank()?text:text.isBlank()?line:text+"\n"+line;}
    static void record(Campaign c,String title,String state,String line){
        c.chronicle.reply(c,0,title,state,line);
        c.compact.news(c,c.career.realm,c.here,title,plus(state,line));
        c.note(state+" "+line);
    }

    private static final String[][] MOVES={
        {"那我先回村了。锅留在灶上，底薄，烧火的时候记得看着些。","我只是回去看看家里，可不是怕打仗。真到了要拼命的时候，派人来叫我。","没写完的信我都包好了，放在你铺上。送哪儿，背面写着。"},
        {"这回真是要走了。往后在营里，自己多留心着些。","别送了！以后有人问起来，你就说认识我。","我的名字你自己划吧。别人的我都划过，就这一行下不去手。"},
        {"我就知道你还得回来找我。等我一下，收拾好东西就跟你走。","可算来喊我了！我天天在村口转，他们都嫌我烦。","这回去哪儿？信头我先空着，你路上告诉我。"},
        {"我还以为这辈子出不来了。营里现在还缺不缺人手？","我没给他们低过头。这笔账，咱们迟早算回来。","为了赎我，营里破费了吧。这钱我记着，以后慢慢还。"},
        {"能换回来就好。刚从那边出来，腿还有点发软，先让我歇一会儿。","拿人换我出来的？回去我就操练，不叫你白费这趟工夫。","没想到真能回来。那边的事我都记着，等安顿下来再慢慢跟你说。"}
    };
    private static final String[] WITNESS={
        "阿粟的碗我收着呢。谁也别拿去用，听见没有？",
        "告示上没写他，名册上我写了。字比别人的大一号。",
        "他还欠着好几个人的信呢。这往后，谁来替大家写？"
    };
    private static final String[] FAMILY={
        "是他的勺子，柄上那排牙印还是小时候咬下的。进来坐吧，外头风凉。",
        "就剩这一截了？他走那天还说，要扛面旗回来。给我吧，我替他收着。",
        "我不识字，你念给我听。就这一句？那你再念一遍。"
    };
    private static final String[] PAY={
        "饷我数过了，对的。这半个月我就在{城}，要人就来喊。",
        "那我先走了。这双靴子能让我穿走吗？多谢。",
        "这么快又来喊我？行，先说好，饷照旧。"
    };

    static String exchange(int i){return mate(i,MOVES[4][i]);}
    static String witnesses(Campaign c,int i,String original){
        int first=(i+2)%3,second=(i+1)%3;
        if(ComradeLook.present(c,first))return mate(first,original);
        if(ComradeLook.present(c,second))return mate(second,WITNESS[i]);
        return Cohort.NAME[i]+"的名字念过了，没有人应。等了一会儿，才接着往下念。";
    }
    static String family(int i){return speak("村人",FAMILY[i]);}
    static String pay(String name,boolean rehired,boolean saved,String town){
        return speak(name,PAY[rehired?2:saved?0:1].replace("{城}",town));
    }
    static String moveTitle(int i,int action){return Cohort.NAME[i]+(action==1?"返乡":"归队");}
    static void moved(Campaign c,int i,int action,boolean recalled,String state){
        int event=switch(action){
            case 1->recalled?1:0;
            case 4->2;
            case 3->3;
            case 2->4;
            default->throw new IllegalArgumentException("Unknown change of service");
        };
        String line=mate(i,MOVES[event][i]);
        record(c,moveTitle(i,action),state,line);
    }

    private static final String[][] DISPATCH={
        {"赤岭托人去问{敌}还打不打。派去的人嘴硬，非说是顺路经过。","赤岭把人马收了回去。路上的兵边走边骂，说还没打够，脚倒走得挺快。","赤岭这一阵不出兵。有些兵下地帮人修犁，换顿饱饭。"},
        {"河誓派人去找{敌}说话。使者出门带了两双鞋，怕一趟谈不成。","河誓把人马收回来守着。各处关门比平时早，赶车的晚到一步，只好睡在外头。","河誓这一阵不出兵。当兵的都在补船、晒缆绳，找人帮忙得等他们干完活。"},
        {"银杉托人给{敌}捎话，想停战。林子边上的人家听说了，把藏起来的羊牵了出来。","银杉的人马退回林子里守着。砍柴的走不了几步，就有人问去哪儿。","银杉这一阵不出兵。猎户说，夜里林子里总算听不见磨刀声了。"},
        {"暮砧在找人去跟{敌}谈。派谁去，他们自己先吵了半天。","暮砧把人马收了回去。城门口查得严，面粉袋子都要拿棍子捅一捅。","暮砧这一阵不出兵。铁匠铺改打锅了，价钱可没比刀便宜多少。"},
        {"霜隘派人去问{敌}肯不肯停战。使者只领了去程的干粮，回程的要等谈完再说。","霜隘的人马都撤回去守着。守哨的轮流烤火，谁多烤一会儿，后头的人就敲门。","霜隘这一阵不出兵。营里少煮一顿饭，省下的柴都堆在门口。"},
        {"碧湾想停战，托商人去探{敌}的口风。商人说跑腿可以，路费先付。","碧湾把人马收回去看着货栈和路口。做买卖的都在打听，过路钱会不会涨。","碧湾这一阵不出兵。送靴子的商人在营门口等着结账，等了一上午。"},
        {"琥砂派人去见{敌}的人，先送了两囊水。水收下了，话还没回。","琥砂的人马退回去守着井和路口。过路的能打水，打完得马上走。","琥砂这一阵不出兵。当兵的白天在墙根睡觉，傍晚才出来喂牲口。"},
        {"枫原请{敌}的人来喝酒，说有话好商量。人来不来还不知道，羊已经宰了。","枫原把人马收回去守着草场。年轻人嫌没意思，天天在外头赛马。","枫原这一阵不出兵。马都放出去吃草了，鞍子堆了一地，孩子们爬上去当马骑。"}
    };
    private static final String[][] CAMP={
        {"要是真不打了，头一顿我想吃咱们村的豆子。","不打了？我还想着再挣份功劳呢。不过真能歇口气，也挺好。","他们问我信上怎么写。我说先别写，等真停了再说。"},
        {"不走了？那我把灶垒高点，省得天天蹲着。","守着有什么意思，旗又不会自己送上门。","守着好。信寄得出去，也等得到回信。"},
        {"能歇几天？我先睡一觉，饭你们自己盛。","这阵子跑得脚都肿了，总算能喘口气。","趁这几天，我把欠的信写完。还有十一封。"},
        {"真停了？那剩的盐够吃好一阵。今天的汤我多放点。","这就停了？那我回村跟人说什么？","这回能写‘不打了’。我写了两遍，怕写错。"},
        {"上头换了主君，往后的饷钱和口粮，该不会跟着断了吧？","不管是谁坐在上头，咱们该守的哨还得照守。","往后文书上得换个名字了。旧印泥和旧告示都得收起来。"},
        {"{将}就这么被撤了，不知道往后日子怎么过。咱们要不要托人去探个口信？","打仗的时候没见谁挑理，这会儿倒把{将}撤了，真是寒心。","册子上{将}那一行叫我划掉。我说墨还没干，明天再划。"}
    };
    private static final String[] GRANT={
        "{城}给你了。那儿的人最爱哭穷，往后找你哭去，别来找我。",
        "{城}归你。锁是旧的，头一件事先换锁。钥匙多配一把，放我这儿。",
        "{城}交给你了。冬天总有几户缺柴，你多照看着点，别等人家开口。",
        "{城}交给你了。之前好几个人来讨过，我都没松口，怕他们另有心思。你应该不会让我失望吧。",
        "{城}归你。存粮多少，几口人吃饭，到了先数清楚，写一张给我。",
        "{城}归你了，修桥补路也归你掏钱。恭喜。这句是真心的。",
        "{城}给你。地方是我自己挑的，没问别人。你去看看，不好就跟我说。",
        "{城}！拿去！地不大，够你养几匹马的。头一年的酒得请我喝！",
        "{城}往后归你管。地契收好，那边的麻烦也归你了。"
    };
    private static final String[] LEAVE={
        "要自己立旗？我一手把你提起来，你就这么谢我？走吧，把剑留着，往后的路上用得着。",
        "走可以，走正门，别翻墙。出了这道门，再进来就得通报了。",
        "你肯当面来说，我就不拦你。只是往后在阵前撞见你的旗，你叫我怎么下令？",
        "敢当着我的面说，胆子不小。现在就走，趁我还没改主意。",
        "你的人你带走，往后他们吃什么，也归你管了。我这儿不借粮。",
        "自己当家？过几个月你就知道账有多难算了。真周转不开了，还是可以写信来。",
        "连你也要走。好吧。要是真有一天立了国，头一封国书记得写给我。",
        "自己扯旗？有胆子！来，把这杯酒干了，出了这顶帐，咱们可就各走各的路了。",
        "走吧。下次见面，我先看你打的什么旗，再看认不认得你。",
        "连你也要走。去吧，只是以后扎营，旗别跟我的插在一块儿。"
    };

    private static boolean serving(Campaign c,int side){
        return side>=0&&side<CROWN&&c.career.realm==side&&c.career.rank>0;
    }
    static String policy(Campaign c,int side,int rival,int reason,String standard){
        String words=side>=0&&side<CROWN&&reason>=3?DISPATCH[side][reason-3]:standard;
        String report=words.replace("{国}",c.country(side)).replace("{敌}",c.country(rival));
        if(!serving(c,side))return report;
        return plus(report,camp(c,CAMP[Math.max(0,reason-3)]));
    }
    static String peace(Campaign c,int a,int b,String report){
        if(!(serving(c,a)||serving(c,b))||CampaignCouncil.of(c).peaceReport(c,a,b))return report;
        return plus(report,camp(c,CAMP[3]));
    }
    static void verdict(Campaign c,int side,int before,boolean present){
        if(!serving(c,side)||c.career.rank>4)return;
        int chief=GENERAL[side];
        String words="";
        if(before!=c.war.nations[side].ruler)words=camp(c,CAMP[4]);
        else if(present&&c.compact.absent(c,chief)&&
                (c.compact.detained(chief)==Compact.HOUSE||c.compact.detained(chief)==Compact.RETIRED))
            words=camp(c,CAMP[5]).replace("{将}",LORDS[chief]);
        if(!words.isEmpty())Folio.reply(c,side,c.here,"营中",words);
    }
    static String grant(Campaign c,int place){
        int side=c.career.realm,who=ServiceColours.monarch(c,side);
        if(who<0||place<0)return ColoursText.get("grant.away");
        return speak(LORDS[who],GRANT[who==KING[side]?side:8].replace("{城}",Folio.site(c,place)));
    }
    static boolean audience(Campaign c){
        return ServiceColours.nearby(c)||ServiceColours.unpaid(c)&&ServiceColours.monarch(c,c.career.realm)>=0;
    }
    static String leave(Campaign c){
        int side=c.career.realm,who=ServiceColours.monarch(c,side);
        return speak(LORDS[who],LEAVE[ServiceColours.unpaid(c)?9:who==KING[side]?side:8]);
    }
    static String banner(Campaign c){
        if(ComradeLook.present(c,2))return mate(2,"旗上得有个名字。你想好没有？没想好，我先画个麦穗。");
        if(ComradeLook.present(c,1))return mate(1,"这地方真是咱们打下来的？算不算真归咱们管了？");
        if(ComradeLook.present(c,0))return mate(0,"咱们这就算有地方了？那我能不能垒个正经灶？");
        return "";
    }
    static String restore(int rank){
        return switch(rank){
            case 2->"队官：“你那几仗册上都记着呢。新兵那排别站了，往前挪。”";
            case 3,4->"队官：“旧册上写着你带过人。行，还照旧，别让我再教一遍。”";
            case 5->"军需官：“您的旧印我翻出来了，擦擦还能用。这回别乱放。”";
            default->"";
        };
    }
    static String restored(int rank){return "恢复军阶为"+Career.RANK[rank]+"，不重发赏银与军装";}

    // Same source of identity and target on the order, confirmation seal and signed answer.
    static int objective(Campaign c,int side){
        var n=c.war.nations[side];
        int site=n.target;
        return (n.policy==WarCouncil.TAKE||n.policy==WarCouncil.SIEGE)&&site>=0&&site<c.sites.size()&&
                c.domain.hostile(side,c.sites.get(site).faction)?site:-1;
    }
    static String first(Campaign c,int side){
        int who=ServiceColours.monarch(c,side);
        return who>=0?LORDS[who]:ServiceColours.office(c,side,"临时执政");
    }
    static String second(Campaign c,int side){
        int who=ServiceColours.commander(c,side);
        return who>=0?LORDS[who]:"副将";
    }
    static String scout(Campaign c,int side,boolean road){
        String act=road?"你决定自己去路口看看。打赢一仗":"你决定亲自去侦察。打赢这一仗";
        boolean crown=ServiceColours.monarch(c,side)>=0,staff=ServiceColours.commander(c,side)>=0;
        return act+(staff&&crown?"，与君主、将军的交情各 +1。":staff?"，与将军的交情 +1。":crown?"，与君主的交情 +1。":"。");
    }
}
