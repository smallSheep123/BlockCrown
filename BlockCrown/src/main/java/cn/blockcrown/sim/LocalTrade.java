package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Enterprise.BAKER;
import static cn.blockcrown.sim.Enterprise.ARMOURER;

/** The hire desk, post and workshop read the actual local books. This class
 * owns no campaign state. Visits are counted by the current street scene.
 * Dialogue from design/claude/36/市镇与招募差事.md. */
public final class LocalTrade {
    private LocalTrade(){}
    public static final int MUSTER=20;
    private static final String[] HIRE_LINES={
        "上头不让招了，桌子我都收起来了。你去别处问问。",
        "一听是你来招人，都说家里走不开。过几天再看吧。",
        "今天一个也没有。过几天再来吧。",
        "你那边都挤满了，再带人，晚上睡哪儿？先安顿好了再来。",
        "一人 {价} 银，这钱是留给家里的。你手头不够，先去挣点。",
        "他们听说过你，说你待人不坏，少拿点也肯去。一人 {价} 银，有 {N} 个。",
        "本来还有几个，一听是你，又都回去了。就剩这 {N} 个，一人 {价} 银。",
        "有 {N} 个肯去的，一人 {价} 银。先说好，都没打过仗，你得教。",
        "今天有 {N} 个，一人 {价} 银。有个说自己会骑马，我看悬。"
    };
    private static final String[] JOB={"搬面粉","挖水沟","码木头","洗羊毛","晒皮子","背木炭","滚油桶"};
    private static final String[] PAY={
        "面包师：“都搬完了？十五银。袖子拍一拍，别带着一身白出去。”",
        "农户：“沟挖得还算直。十五银，你数数。”",
        "木匠：“码得挺齐，底下那根头尾放反了，下次留神。十五银，拿好。”",
        "织工：“洗得还行。手泡皱了吧？明天就好。十五银，拿着。”",
        "鞣皮匠：“味儿大吧？我早闻不出来了。十五银，回去先洗手。”",
        "铁匠：“炭都背进来了？手脚挺利索。十五银，拿去吧。”",
        "修船匠：“一桶没掉水里？那就好。十五银。”"
    };
    private static final String[] RECIPIENT={
        "“可算来了，我等了好几天，还以为这封信半路出了岔子。”",
        "“给我的？你先留步，我不识字，劳驾帮我念念是谁寄来的。”",
        "“没人拆过吧？没拆过就好。钱拿着。”",
        "“放桌上就行，这一路辛苦你了。”",
        "“签条我看见了。晾一晾，还能认。”",
        "“前些天都说这条路走不得，你还真给送来了？”"
    };
    private static int local(int site){
        return site==HarbourPlan.SITE?6:Realm.PLACES[site].produce();
    }
    public static String work(int site){return JOB[local(site)];}
    static String paid(int site,int loaves){
        String line=PAY[local(site)];
        return loaves<=0?line:line.replace("”","面包在桌上，自己拿。”");
    }
    static String delivery(int site,boolean wet,boolean danger){
        return RECIPIENT[wet?4:danger?5:site%4];
    }
    static String mailGesture(Campaign c){
        return c.questTo>=0?"信还没送到吧？快去，别在我这儿晃。":c.lastQuest==c.day()?"今天没信了，明天早点来。":"来接信的？正好，这儿有一封。";
    }
    static String post(Campaign c){
        int at=c.here;
        if(at<0)return c.questText();
        if(!TradeGuide.open(c,at)&&c.questTo<0)return Civic.watchWord(c,at);
        String line;
        if(c.questTo>=0){
            line=c.deadline-c.time<PER_DAY?"去{地}那封信，剩不到一天了。你怎么还站在这儿？":"去{地}的信还在你包里吧？还有 {N} 天，别误了。";
            line=line.replace("{地}",Folio.site(c,c.questTo)).replace("{N}",Integer.toString(c.questDays()));
        }else if(c.lastQuest==c.day())line="今天的信发完了，明天再来。";
        else{
            int to=c.offer();
            line="有封信去{地}，{N} 天里送到，给 {银} 银。你跑不跑？".replace("{地}",Folio.site(c,to))
                .replace("{N}",Integer.toString(c.postDays(to))).replace("{银}",Integer.toString(c.reward(to)));
        }
        String other=c.compact.decrees.commons.rumour(c,at,true);
        if(!other.isBlank())return line+"对了，"+other;
        if(c.workSite>=0||!TradeGuide.open(c,at))return line;
        return line+(c.lastWork==c.day()?"短工你今天也做过了，歇着吧。":"不想跑远路，这儿也缺人{活计}，六个钟头，十五银。".replace("{活计}",work(at)));
    }
    public static String enlist(Campaign c,int site){
        Site s=c.sites.get(site);
        if(!TradeGuide.open(c,site))return Civic.watchWord(c,site);
        int n=s.recruits,price=c.hirePrice();
        boolean loss=!s.town&&c.compact.popularity(site)<40&&c.honour.standing(c,Honour.CARE)<0;
        int kind=c.compact.draftFrozen(c,site)?0:n==0?loss?1:2:
            c.company.occupied(c)>=c.limit()?3:c.gold<price?4:
            price<HIRE?5:loss?6:s.town?8:7;
        return HIRE_LINES[kind].replace("{N}",Integer.toString(n)).replace("{价}",Integer.toString(price));
    }

    private static final String[] CART={
        "你的车回来了，路上叫人劫过。还剩 {银} 银，单子在这儿，你自己对。",
        "你的车回来了，路上叫人劫过。就剩 {n} 份{货}，都在后头。",
        "你的车回来了，货款 {银} 银。单子上写着，在哪儿领都行。",
        "你的车回来了，货款 {银} 银。还有 {n} 份{货}没卖掉，在后头堆着。",
        "你的车回来了，捎回 {n} 份{货}，还剩 {银} 银。",
        "那边封了市，车又原样回来了。{n} 份{货}一份没少。",
        "后头那 {n} 份{货}还占着我的地方呢，你什么时候来搬？"
    };
    private static String returnTrip(Campaign c,int site){
        var f=c.enterprise.arrived();
        if(f==null||site!=f.home()||f.cargo()<=0&&f.balance()<=0)return "";
        int n=f.ambushed()?f.balance()>0?0:1:f.balance()>0?f.cargo()==0?2:f.loadedBack()?4:3:
            f.barred()&&f.sent()==f.cargo()&&!f.loadedBack()?5:6;
        return CART[n].replace("{银}",Integer.toString(f.balance())).replace("{n}",Integer.toString(f.cargo()))
            .replace("{货}",GOODS[f.item()]);
    }
    private static String wanted(Campaign c,int site){
        var board=c.domain.siegeTrain.supply;
        String answer="";
        double best=Double.POSITIVE_INFINITY;
        Site s=c.sites.get(site);
        for(int i=0;i<c.sites.size();i++){
            if(!board.posted(c,i)||board.domestic(c,i))continue;
            Site town=c.sites.get(i);
            if(c.domain.hostile(c.career.realm,town.faction)||!TradeGuide.open(c,i))continue;
            if(site==i)return "城里在收守城的料，原木五份、铁锭两份，一车 {银} 银。是官府掏钱，不是我。".replace("{银}",Integer.toString(board.price(c,i,false)));
            double d=Math.hypot(s.x-town.x,s.y-town.y);
            if(d>=best)continue;
            best=d;
            answer="{城}在收守城的原木和铁锭，还收 {N} 天。要去就快些，人家自己也在买。".replace("{城}",town.name).replace("{N}",Integer.toString(board.left(c,i)));
        }
        return answer;
    }
    private static int bestItem(Campaign c,Site s){
        int best=-1,value=0;
        for(int i=1;i<GOODS.length;i++){
            if(c.cargo[i]<=0||s.space(i)<=0||s.cash<s.sell(i))continue;
            var quote=Enterprise.sale(s,i,c.cargo[i],s.cash);
            if(quote.n()!=c.cargo[i])continue;
            int sum=quote.value();
            if(sum>value){best=i;value=sum;}
        }
        return best;
    }
    public static String merchant(Campaign c,int site,int visit){
        if(!TradeGuide.open(c,site))return Civic.watchWord(c,site);
        String cart=returnTrip(c,site);
        if(!cart.isEmpty()&&visit--==0)return cart;
        Site s=c.sites.get(site);
        int item=Realm.PLACES[site].produce(),bid=bestItem(c,s);
        String demand=wanted(c,site);
        int phase=Math.floorMod(visit,2+(bid<0?0:1)+(demand.isEmpty()?0:1));
        if(phase--==0)return Civic.price(c,site,item);
        if(bid>=0&&phase--==0)
            return "你车上那 {n} 份{货}，我出 {价} 银一份。卖多了价要往下掉，先跟你说一声。".replace("{n}",Integer.toString(c.cargo[bid]))
                .replace("{货}",GOODS[bid]).replace("{价}",Integer.toString(s.sell(bid)));
        return phase==0?Civic.marketRoad(c,site,item):demand;
    }

    private static final String[][] WORKSHOP={
        {"炉子都凉了。您什么时候再开？天天有人来问。","炉子灭了，我手都痒了。什么时候再开？","锯子我上了油，挂墙上了。您说开就开。"},
        {"集市上缺{货}，炉子空着呢。您有就拉到集市上卖，我自己去买。","缺{货}，打不了。您路上看见有，拉来集市卖，我去买。","{货}买不着，活停了。您有就卖到集市上，我去买。"},
        {"账上的钱不够买料了。您添一点，明天就能开炉。","没钱买料。您添点本钱，我马上生火。","账上不够买料了。您添点，我好接着干。"},
        {"架子都堆满了，再烤没地方放。您先拿走些。","做好的都堆到门口了。要么拿去用，要么卖掉。","棚子里转不开身了。先用掉些，要么就卖。"},
        {"麦子贵，面包贱，烤一炉赔一炉。我先停了，您别怪我。","料钱比卖价还高，打一件赔一件。我先不打了。","这价钱卖船材，连木头钱都收不回来。先停几天吧。"},
        {"集市上面包堆成山了，再烤也没人要。","这儿一个兵都没剩，打出来给谁穿？",""},
        {"头一炉得等明天。料我自己去买，您别操心。","头一批明天才有。您别站这儿等，怪热的。","今天刚支起架子，明天才出活。"},
        {"都给您留着呢，一共 {n} 份。放久了可就硬了。","{n} 份军料，都给您锁着。钥匙在我这儿。","{n} 份船材，都拿布盖着，没淋着雨。"},
        {"今早都卖完了，收了 {银} 银。账在那儿，您自己看。","今早守军拿走 {售} 份，给了 {银} 银。没赊账。","今早船坞来人，拿了 {售} 份，付了 {银} 银，还嫌我刨得慢。"},
        {"炉子支好了，可眼下烤一炉不划算。明早我再看看价钱。","家伙都摆好了，就是这价钱打了没赚头。明早再看吧。","架子搭好了，可这会儿做了不合算。明早我再去问问价。"},
        {"集市上没现钱了，拿什么买面包？等他们有了钱，我再开炉。","他们想要，就是掏不出现银。赊账我可不干。","船坞说先欠着，我没答应。等他们有现银再说。"},
        {"今早卖掉 {售} 份，收了 {银} 银，还剩 {n} 份。先卖剩的，卖完再烤。","守军今早只拿走 {售} 份，给了 {银} 银。还有 {n} 份在架上，等他们来拿。","船坞今早只要了 {售} 份，付了 {银} 银。剩的 {n} 份我拿布盖着呢。"},
        {"架上有 {n} 份，明早就摆出去卖。","{n} 份都擦好了，明早守军来了就给他们。","{n} 份都搬到门口了，明早等船坞的人来拿。"},
        {"今早都卖完了，收了 {银} 银。可这会儿再烤就不赚了，明早先不开炉。","今早守军拿走 {售} 份，给了 {银} 银。眼下的料钱不划算，明早我先不打。","今早船坞拿了 {售} 份，付了 {银} 银。可这会儿买料不合算，明早先不刨了。"},
        {"炉子凉了 {天} 天，价钱还是不行。您要不改成留货，给自己人吃？","停了 {天} 天，打一件还是赔一件。您要军料自己用我就打，拿去卖就不必开了。","都歇了 {天} 天，这价钱还是不成。您自己修船要用，我就刨几份留着。"},
        {"料钱、工钱加一块儿，正好等于卖的钱。白忙一炉，我先不开了。","花多少，卖多少，打了等于没打。先停着吧。","刨完卖掉，刚好把本钱换回来。白出力气，我先歇了。"},
        {"集市上只肯再收 {收} 份，一炉出来是八份。剩的卖不掉，我先不烤。","",""},
        {"钱箱都塞不下了。您先拿走些，我再开炉。","钱箱满了，盖子都合不上。您先拿走些。","钱箱满了，我这儿可没地方藏。您先拿走些。"},
        {"今早没开炉。这会儿料和本钱都够了，明早就烤。","今早炉子没点。现在料和本钱都够，明早就打。","今早没动工。现在料有了，本钱也够，明早我就刨。"}
    };
    static String shop(Campaign c,int site,int worker){
        var firm=c.enterprise;
        var shop=firm.shop(firm.find(site));
        if(shop==null||!TradeGuide.open(c,site))return "";
        int kind=shop.kind(),good=Civic.product(site,worker);
        if(good!=(kind==BAKER?0:kind==ARMOURER?5:2))return "";
        var status=firm.state(c,shop);
        boolean opening=shop.opening()==c.day(),sold=shop.last()!=null&&shop.moved()>0;
        int state=switch(status.reason()){
            case REST->0;
            case MISSING->1;
            case NO_CUSTOMERS->5;
            case NO_COIN->opening?9:10;
            case CLEARING->sold?11:12;
            case FULL->3;
            case NO_MARGIN->opening?9:sold?13:shop.idle()>=7?14:4;
            case EVEN->opening?9:sold?13:15;
            case FEW->opening?9:sold?13:16;
            case SHORT->2;
            case TILL_FULL->17;
            case CLOSED,INLAND,SATED->-1;
            case KEEP,SELL->opening?6:shop.hold()&&shop.stock()>0?7:
                !shop.hold()&&sold?8:shop.last()!=null&&!shop.last().running()&&!sold?18:-1;
        };
        return state<0?"":WORKSHOP[state][kind]
            .replace("{货}",state==1?Campaign.GOODS[status.quote().material()]:"")
            .replace("{收}",Integer.toString(status.quote().accepted())).replace("{天}",Integer.toString(shop.idle()))
            .replace("{售}",Integer.toString(shop.moved())).replace("{n}",Integer.toString(shop.stock()))
            .replace("{银}",Integer.toString(shop.sold()));
    }
    /** Use the same intent as the map. Captains retain their own meetings. */
    public static String road(Campaign c,Party p){return road(c,p,false,false);}
    public static String road(Campaign c,Party p,boolean carryingLance,boolean horses){
        boolean target=p.destination>=0&&p.destination<c.sites.size();
        String there=target?c.sites.get(p.destination).name:"";
        if(p.kind==0){
            if(p.intent==Strategy.EVADE)return "后头有人跟着，我得绕路。你一路过来，看见什么人没有？";
            if(!target)return "哪儿都关着门，只好在这儿干等。你有吃的没有？";
            if(p.freight>0&&p.good>=0&&p.good<GOODS.length)
                return "拉的{货}，去{地}。别问价钱，到了那边才卖。".replace("{货}",GOODS[p.good]).replace("{地}",there);
            return "空车，没什么好看的。我去{地}，那边路上太平吗？".replace("{地}",there);
        }
        if(p.kind==2){
            if(p.intent==Strategy.HUNT)return "脚印还新鲜着呢。你靠边，别踩了。";
            if(p.intent==Strategy.ESCORT)return "有商队叫人撵着跑，我们得赶过去。让一让！";
            if(target&&p.intent==Strategy.RECOVER)return "少了好几个人，先回{地}补上。路上你自己当心。".replace("{地}",there);
            if(target&&p.intent==Strategy.PATROL)return "往{地}那边巡。夜里别在路边生火，老远就看得见。".replace("{地}",there);
            return horses&&p.intent==Strategy.REST?"还没接到令，先歇歇马。":"";
        }
        if(p.kind==Dominion.NOBLE&&p.hero>=0&&p.hero<Dominion.LORDS.length&&carryingLance)return "有话跟我们大人说去，我就是个扛枪的。";
        return "";
    }
}
