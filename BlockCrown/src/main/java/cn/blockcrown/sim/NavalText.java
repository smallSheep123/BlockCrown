package cn.blockcrown.sim;

import java.util.HashMap;
import java.util.Map;

/** 海上城下与再见面 · 三。Identity, occasion and exact text columns are
 * separate; only the keys appear in rules, never fragments of dialogue. */
public final class NavalText {
    private NavalText(){}
    public static final String VOUCHER="瑞夫的条子可免本次修船费，每 28 天一次";
    private static final String SCRIPT="""
        选项|1|钱给你，让我们过去
        选项|2|你先看看我这船
        选项|3|是瑞夫叫我报他名字的
        选项|4|不谈了
        海寇|开口快艇|前头的船，落帆！钱拿来，人我们不要！
        海寇|开口重弩|弩都上好弦了。给钱就放你们过去，别磨蹭。
        海寇|开口无名|落帆落帆！别逼我们过去拿！
        海寇|开口无名重弩|弩对着你们呢！落帆，把钱备好！
        海寇|撤后快艇|上回见着我们就掉头，今天倒敢喊话了？
        海寇|撤后重弩|上回溜得挺快。弩还上着弦呢，这回给钱，还是再溜一次？
        海寇|收钱|扔过来！数目没差。走吧，今天权当没见过你们。
        海寇|退走|头儿，这条船啃不动。快掉头！
        海寇|谈崩|船是不赖。待会儿就是我们的了！
        海寇|报名字|瑞夫？他还活着？行，看在他的面上，就放你们这一回。
        船主|签单一|货都捆好了。到了再给钱，你别先开口要。
        船主|签单二|我这船慢，你别一个人跑前头去。
        船主|全酬交货|一件没少。来，钱你点点。
        船主|商船受损|船板裂了两块，修船钱我得先扣下。你别瞪我，木头不是我卖的。
        船主|补修后交货|补得还行，钉子有点歪。钱照数给你。
        船主|商船沉没|船没了。我还得回去跟东家交代。你先走吧，今天我不想说话。
        船主|中途返港|又回来了？那这趟没钱。货我自己卸，不用你搭手。
        船主|对岸仓满|仓里堆不下了，等等吧。我去问问谁家能腾块地方。
        归还|铎林|真送回来了？我都把这批货划掉了，等着，我重新记回账上。
        归还|芙岚|送回来，不要钱？你这人真不会做买卖。坐，茶算我的。
        归还|安瑟|哎，还在啊。单子我还没舍得销。来，签个名，写清楚是送回来的。
        归还|其他领主|东西送回来了？好，我叫人入库。你的名字我记下了。
        归还|仓吏|放那边吧。一份都没少？从前丢在海上的货，可从来没人给送回来过。
        旅伴|桑禾|湿衣裳都脱下来，别嫌难看。不洗，明天硬得能自己站着。|先烤火，别说话。谁的袖子划破了，搁我这儿。
        旅伴|老温|撑了一辈子船，头一回有人拿弩射我。晚上你得请酒。|船还浮着吧？浮着就行。愁什么，先把水舀出去。|又是重弩。我这把年纪，躲得一回比一回慢了。收了队，可得让我喝口酒压压惊。
        旅伴|苔雁|海上没留脚印，我一路帮不上什么忙。好在打赢了。|我吐了三回。别告诉布岑。
        旅伴|布岑|听见没有？弩打在船板上，咚的一声，那是好木头！|这船钉谁打的？一受力全松了！叫他来见我！
        旅伴|赫娅|缴来的东西我点过了，湿了两袋。湿的先吃。|丢了多少，我还在点。你先去看人。
        旅伴|弥罗|他们落水前喊的那句，是冲着领头那条船骂的。看来他们自己也不是一条心。|上了岸若有人打听，我就说是顺风跑商路过。你别先说漏了。
        旅伴|泽娜|风转了两回，我都记下了。你转舵慢了一点。真的，就一点。|早上我把风向报错了半格。也许不是这个缘故，可我得告诉你。
        旅伴|乌岱|赢了？那快靠岸。船晃得我腿软，我宁可骑没鞍的马。|难怪马不肯上船。走，上岸。
        同袍|阿粟|船晃得这么厉害，好在灶台上的锅我死死按住了，没翻。|汤全洒了。你先啃块饼，我再烧。|我顺手多盛了一碗。先放那儿吧，别急着倒。
        同袍|石满|看见没有？搭板刚落我就冲上去了，头一个！好吧，前头还有一个，可我是紧跟着他的。|下回让我站船头！今天站船尾，什么也够不着。|他就站我边上。我一回头，人就没了。
        同袍|小杵|战报写‘大胜’还是‘胜’？就一条船，写‘胜’吧。|纸湿了，字都糊了。这一仗，我就写‘回来了’。|他家里不知道他上了船。这信我得从头写。
        海寇|再遇快艇|又是你？上回给得痛快。来，扔过来！
        海寇|再遇重弩|是给过钱的那条船！弩先别放，问问今天带了多少。
        海寇|再喊快艇|又是你在喊？上回掉头，弟兄们笑了我好几天。
        海寇|再喊重弩|上回喊得挺凶，一箭也没放。今天放一箭我看看？
        海寇|再退走|行，又算你狠！掉头！
        海寇|识破|又来这套！弟兄们，靠上去！
        海寇|巡缉|你给过钱的！怎么还追来了？
        海寇|抢舷|钩子！往那边船舷上扔！
        船主|求援|这边！这边！他们要上我的船了！
        船主|受击|我这船挨了一下！你人呢？靠过来啊！
        船主|驰援|真退走了？我明明没雇你，你还肯靠过来解围。这回算我欠你个人情。
        小杵|落空|没勾着！他们在收绳子了，别停船！
        水手|落空|没勾着！他们收绳子了，别停！
        老温|拢船单|绳子别往手上绕！要拽掉指头的！
        老温|拢船双|慢点拽！这么撞过去，我牙都要磕掉了。
        石满|拢船|勾住了！使劲拽！等船靠拢，我头一个过去！
        水手|拢船|勾住了！拽！
        阿粟|敌钩|他们要过来了！板子那头谁看着？
        石满|敌钩|让他们来！我就站这儿！
        小杵|敌钩|待会儿两头都搭板，别都挤一边。
        水手|敌钩|挂上了！他们在拽绳子！
        仓吏|异地|封签上写着{原港}呢。既是你拿来卖的，我只管点数收货，旁的不管。
        仓吏|原港|这不就是我们港里丢的那批货吗？行，花钱赎回来也总比没了强。你点点银子。
        赫娅|拆封|封签撕了？那这批算咱们自己的，我记到船账上。往后可别又说要送回去。
        """;
    private static final Map<String,String[]> words=new HashMap<>();
    static {
        for(String row:SCRIPT.lines().toList()){
            String[] fields=row.split("[|]",-1);
            if(fields.length<3||words.put(fields[0]+"|"+fields[1],fields)!=null)
                throw new IllegalStateException("Invalid naval speech row "+row);
        }
    }
    static String line(String type,String id,int col){
        String[] text=words.get(type+"|"+id);
        if(text==null||col<0||col+2>=text.length)throw new IllegalArgumentException(type+" "+id+" "+col);
        return text[col+2];
    }
    // Stable manuscript keys by seat, independent of character display names.
    private static final String[] SHORE_KEYS={
        "桑禾","老温","苔雁","布岑","赫娅","弥罗","泽娜","乌岱","阿粟","石满","小杵"
    };
    static String ashore(int seat,int variant){
        if(seat<0||seat>=SHORE_KEYS.length)throw new IllegalArgumentException("seat "+seat);
        return line(seat<8?"旅伴":"同袍",SHORE_KEYS[seat],variant);
    }
    static String onDeck(int seat,String event){return line(SHORE_KEYS[seat],event);}
    static String speaker(int seat){return seat<8?Roadfolk.ALL[seat].name():ComradeLook.name(seat-8);}
    static String line(String type,String id){return line(type,id,0);}
    public static String option(int number){return line("选项",Integer.toString(number));}
    static int count(){return words.size();}
}
