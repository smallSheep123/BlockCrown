package cn.blockcrown.sim;

import static cn.blockcrown.sim.RanksTalk.*;
import static cn.blockcrown.sim.RoadDuty.*;

/** 军令前线与四门实务 §三. Only signed orders consume a first line. */
final class RoadWords {
    private RoadWords(){}
    static final int FIRST=1, ALIAS=2, GHOST=4;
    static final String SCOUT="斥候",RUNNER="传令兵";
    private static final String[] CLERK={
        "今天的单子都在这儿，自己看。",
        "又是你？行，先看单子，别急着走。",
        "挑吧。挑完在底下按个手印。"
    };
    private static final String[] ENEMY={
        "去{城}的路边蹲着一伙人，{N} 个。夜里还换哨，不像是劫道的。",
        "我趴在草里数的，{N} 个，没一个打盹的。再不去，{城}的车就别想过了。",
        "{N} 个人，老在{城}那边的路口转。赶车的不敢走，我也没敢靠太近。"
    };
    private static final String[] GRAIN_CART={
        "{城}的面包架子空了一半。等批条下来还早着呢，你车上匀五份，行不行？",
        "{城}缺面包，得从你车上拨五份过去。我仓库里也早见底了，实在匀不出来。",
        "送粮这活没人爱接，又沉又招贼。{城}还等着呢，要不你跑一趟？"
    };
    private static final String[] BARN={
        "五份，我点过了。你们自己留了没有？别回去饿着。",
        "可算来了。别搁地上，有耗子。",
        "是送粮的啊？我还当又来要粮了。快进来，门口风大。"
    };
    private static final String[] SHOP={
        "搁柜上吧。先给带孩子的，别的人明天再说。",
        "烤得硬了点，不过能顶饿，放下吧。",
        "来得正好，前头排着队呢。你从后门进，省得他们抢。"
    };
    private static final String[][] MATES={
        {"他们身上带的面饼倒还新鲜，我收缴了一块留着路上吃。","这回总该写我了吧？我离领头的就差两步！","去{城}的车能走了。我给家里也写一句，就说路通了。"},
        {"伤号先挪到背风处，大伙儿把兵器清点一下，原地歇口气。","他们怎么不乱啊？我喊那么大声，一个回头的都没有。","{城}那边还等信呢。我就写，路还没通。"},
        {"面包我都查过了，只压扁了一个，照样能交差。","刚打完仗还得搬粮，真是没个歇的时候。给我一袋，剩下的你找别人扛。","时辰我记了。明天这时候之前得到{城}，别歇太久。"}
    };
    // 押粮补交与三门实务 §§三–五. The retreat site and available stores
    // are known only after the battle, not when the order was signed.
    private static final String[][] FALLBACK={
        {"{城}要的那五份我去清点，你先坐下歇口气。","{城}那五份我来搬。眼下我心里乱，让我静一会儿。","先把人记下。{城}那边，明天这时候之前送到就行，来得及。"},
        {"总算到{城}了。车上要还凑得够五份就搬进去，不够只能去别处补。","一路撤下来，倒先到了{城}。车上的粮还在吗？凑够五份就赶紧交了。","已经到{城}了。先数车上的，够五份就交。不够的别在这儿买，买了也不算。"},
        {"翻出几份面包，外皮沾了点泥，拍掉还能凑数。{城}那五份够了，咱们接着走吧？","打输了就不用送了？凭什么！五份还在呢，我去送，谁也别拦我。","仗没打赢，{城}那边照样缺面包。五份还凑得出来，明天这时候之前得送到。"},
        {"面包我数了两遍，给了{城}五份，咱们自己就不够吃。先买点吧。","这帮劫道的真够狠的。{城}那边还等着救命呢，咱们再买几份送过去吧？","车上剩的不够送了。{城}那份我没划掉，明天这时候之前补上，还算数。"}
    };
    private static final String[] VETERAN={"到{城}了。车上还有几份面包？有五份就先给人家。","面包还够五份。{城}那趟，还送不送？","剩的面包不够送了。要送{城}，还得先买。"};
    private static final String[][] RESCUED={
        {"听说你们在路上吃了亏，我还当今天等不着了。快进来坐下歇歇。","你们这是打了一架过来的？面包搁那儿，先坐下。"},
        {"五份？路上打成那样，还带着呢。搁这儿吧，我给你们舀碗热的。","五份，没少。有两个压扁了，切开一样吃。"}
    };
    static final String HERE="送粮的吧？进去吧，里头有人等着收。",ROAD_FIRST="你倒是绕过来了，后头的车还过不来呢。先把路上那伙人打发了，再来卸。";
    static final String RETURNED="听说你们那天是打输了，还来送的粮？我家那口子念叨了好几天。";
    static final String WATCH="给{城}送粮的？那你还站这儿？";
    static final String ROAD="路上那伙人是你们赶走的？我家那口子总算敢出门拉货了。";
    static final String LOAVES_IN="上回送面包来的是你吧？我排到了。硬是硬了点，吃着挺香。";
    private static String at(String words,String city){return words.replace("{城}",city);}
    private static String quartermaster(Campaign c){return c.stories.partyRole(c,4)?"营中军需官":"军需官";}
    private static String issuer(Campaign c){
        return c.here>=0&&c.sites.get(c.here).town?"领主使节":"军籍官";
    }
    static int opener(Campaign c,int told){
        return (told&FIRST)==0?FIRST:c.roll.alias&&(told&ALIAS)==0?ALIAS:0;
    }
    static boolean ghost(Campaign c,int told){return (told&GHOST)==0&&c.roll.falseRations();}
    private static String message(Campaign c,String who,String words){
        if(c.career.rank>=5)words=words.replace("你","您").replace("您们","你们");
        return speak(who,words);
    }
    private static String clerk(boolean town){return town?"面包师":"管仓的";}
    static String early(boolean town){return speak(clerk(town),ROAD_FIRST);}
    static String invitation(Campaign c,int turn,int told,String town){
        if(c.career.rank>=5&&!town.isEmpty())
            return speak(issuer(c),at("{军阶}，今天就两样。原来那张，还有往{城}送面包。您看哪样？",town).replace("{军阶}",c.career.position()));
        return speak(issuer(c),switch(opener(c,told)){
            case FIRST->"{军阶}，往后单子你自己挑。先听完再拿，拿了可不许换。".replace("{军阶}",c.career.position());
            case ALIAS->"韩二顺，手印按这儿。韩二顺！叫你呢，发什么愣。";
            default->CLERK[turn%3];
        });
    }
    static String waiting(Campaign c,String city){return speak(issuer(c),at("上一趟粮还没交呢。先送到{城}，回来再领。",city));}
    static String report(Campaign c,Offer selection,int turn,int told,int enemy){
        if(selection.site()<0)return "";
        String city=c.sites.get(selection.site()).name;
        if(selection.mode()==GRAIN){
            String words=!selection.available()?"你车上就这么点？先去集市凑够了再来，我可没法替你垫。":
                c.career.rank>=5?"{城}缺五份面包。按说不该劳动您跑这一趟，可营里实在抽不出人手了。您车上带着吗？":
                ghost(c,told)?"{城}缺面包，我这儿也紧。吴大槐倒天天派人来领他那份，我就只能找你凑五份了。":GRAIN_CART[turn%3];
            return message(c,quartermaster(c),at(words,city));
        }
        // An enemy next to a road does not prove that an unmarked band belongs to it.
        String line=enemy>=0&&c.domain.hostile(c.career.realm,enemy)?
            "是{敌国}的人，{N} 个，穿着号衣就过来了。去{城}的车都不敢走。".replace("{敌国}",c.country(enemy)):ENEMY[turn%3];
        return message(c,SCOUT,at(line,city).replace("{N}",Integer.toString(selection.foes())));
    }
    static String signed(Campaign c,int mode,String city,int turn){
        if(mode==LOCAL)return speak(issuer(c),"老差事，你熟。办完就回来，别在外头逛。");
        if(mode==FRONT)return message(c,SCOUT,at(turn%2==0?"往{城}那条路去。旗先卷起来，老远就看得见。":"别追太远。我看他们退的时候，后头总留着人。",city));
        int rest=c.cargo[0]-LOAVES;
        String words=message(c,quartermaster(c),"五份，别在路上吃了。真吃了，到地方前得补上。");
        if(!c.tales.with(4)||c.stories.silent(4)||c.stories.vanished(4))return words;
        return plus(words,speak(Stories.name(4),"五份给他们，剩下的够咱们吃 {天数} 天。我算过了。"
            .replace("{天数}",Integer.toString(rest/Math.max(1,c.dailyFood())))));
    }
    static String result(Campaign c,int kind,String city,boolean won){
        return at(camp(c,MATES[kind==FRONT?(won?0:1):2]),city);
    }
    static String defeated(Campaign c,String city,boolean death,boolean here,boolean enough){
        if(c.count()==0)return "";
        int state=here?1:enough?2:3;
        String soldier=camp(c,FALLBACK[death?0:state]);
        return at(soldier.isEmpty()?speak("老卒",VETERAN[state-1]):soldier,city);
    }
    static String reject(boolean town,boolean local,boolean packed){
        return speak(clerk(town),packed?"五份是够了，那你们明天吃什么？自己吃的在这儿买就行，买好了再卸。":local?
            "这不是刚从我这儿买走的吗？一买一还，还是那几份。上别处弄去。":"就这几份？不够五份呢。你先拿回去，凑齐了再来，我等着。");
    }
    static String receive(Campaign c,boolean town,int turn,boolean salvage){
        if(!salvage)return speak(clerk(town),(town?SHOP:BARN)[turn%3]);
        return plus(speak(clerk(town),RESCUED[turn%2][town?1:0]),
                camp(c,"他们给我舀了碗热汤。我喝了一半，剩下的给你留着。","咱们输是输了，粮可送到了。你回去就这么说，先说后半句。","我记上了：仗没打赢，粮送到了。写得有点挤，一行没写下。"));
    }
    static String decline(Campaign c,String city){
        return message(c,RUNNER,at("那我先去回{城}那边一声，就说路上难走，怕是赶不上时候了。",city));
    }
    static String late(Campaign c,String city,int turn,boolean salvage,boolean here,boolean town){
        if(salvage&&here)return speak(clerk(town),"时候过了，我也不能老给你留着门。粮你带走吧，路上吃。");
        if(salvage)return message(c,RUNNER,at(turn%2==0?"{城}那边说不用补了，他们已从别处凑了几份。倒没怪你什么，我也没多问。":"{城}那边不收了，过了时候了。粮你们自己留着吃吧。",city));
        return message(c,RUNNER,at(turn%2==0?"{城}那边不等了。来人问过两回，问你走到哪儿了，我没法答。":"{城}捎话来说过了时候，不用再送了，口气倒还算客气。",city));
    }
    static String noContact(Campaign c,int kind,String city){
        return kind==FRONT?message(c,SCOUT,"那伙人不在那儿了。往哪边走的，我还在找。"):message(c,quartermaster(c),at("{城}那趟我另找人了。你那边一直没动静。",city));
    }
    static String gone(Campaign c,String city,boolean carrying,boolean hostile,boolean ash,boolean won){
        String line=ash?"{城}遭了火，仓也烧了。粮先留在车上吧。":!carrying?"别去{城}了，那边换旗了。先回来。":hostile?"{城}丢了。粮别送了，送过去也是喂他们。":"{城}归人家管了。粮不用送了，你们自己留着吧。";
        String result=message(c,RUNNER,at(line,city));
        if(!carrying||ash)return result;
        if(!won)return plus(result,at(camp(c,"那五份不用再凑了。话虽这么说，我倒宁可咱们还在路上奔波着送粮。","路没打通，城也没保住。今儿这事堵得我心里发沉，让我自个儿待着吧。","{城}那一行我划掉了。划完才想起来，那边还有人托我捎过信。"),city));
        return plus(result,at(camp(c,"城既没了，这五份粮今晚就留着自己吃吧？","那咱们刚才那一仗算什么？","{城}管仓的叫什么，我还没来得及问呢。"),city));
    }
    static String waitOutside(Campaign c,String city){return message(c,SCOUT,at("{城}叫人围上了，车过不去。先在外头等等，别硬闯。",city));}
}
