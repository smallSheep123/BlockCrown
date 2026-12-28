package cn.blockcrown.sim;

import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** Public information about a place. Reading it never advances the economy, consumes RNG,
 * moves a party, or completes an errand. Locals retain their names after a change of lord. */
public final class Civic {
    private Civic(){}
    public enum Duty {
        HOME("归家"),MARKET("赶集"),WORK("开工"),MEAL("吃饭"),PATROL("巡街"),WATCH("值更"),
        ALARM("守门"),SHELTER("避难");
        public final String label;
        Duty(String label){this.label=label;}
    }
    public record Exchange(String call,String response){}
    private static final String[] OCCUPATIONS={"面包师","农户","木匠","织工","鞣皮匠","铁匠"};
    private static final String[][] NAMES={
        "石松 阿梨 陶川 芦花 郁生 桑婶 火生 芹娘 檀爷 陈麦 二荻 银枝 茂叔 大满 秋凤 小芹 石英 纪良 阿桥 夏野 梁荆 铁生 闻栎 孟舟".split(" "),
        "科岚 阿棠 阿榆 温海 阿葵 老涂 潮生 江禾 渔娘 闻澜 程石 阿堰 老鲍 江柳 司渡 叶渠 汀风 泉叔 卫舟 海砚 船平 冯源 韩汐 罗岸".split(" "),
        "菲雁 桦枝 澄夏 西岚 阿茴 牧苇 阿松 芳蕨 银羽 陶栗 阿禾 兰笙 乔龄 祈山 艾苔 林雀 桐枝 牧槐 山弥 林津 阿蕊 鹿安 焦木 桑临".split(" "),
        "赫姆 艾妲 老孟 辛尔 卢恩 茉茵 洛恩 米莎 艾佛 老葛 莉娜 法恩 赫莉 弥娅 陆嵩 乔安 伯恩 莫尔 格温 老罗 欧泽 泽妮 铁梧 奥蓝".split(" "),
        "米格 泰尔 冬芽 赛伦 伊芙 芙莉 阿洛 安雅 桑克 海蒂 从霜 茵洛 佩娅 赫泽 阿朔 雁临 祁宁 霍兰 雷姆 芬娅 弗罗 冬昆 达尔 雪佑".split(" "),
        "宁舟 海黎 阿螺 青珑 冯沙 小翡 郁帆 岑娘 蓝渔 舷牙 老葛 阿珀 桂婶 阿鲤 海棠 桅平 齐江 沈潮 江竹 罗宛 周缆 阿珊 钟瓷 余桥".split(" "),
        "拉法 诺尔 莎弥 赛迪 玛雅 希尔 哈赞 莱雅 苏赫 塔芙 提亚 赞沙 黎拉 巴烈 菲尔 迪雅 扎兰 沙罗 星弥 奥玛 哈柯 米拉 托法 艾缇".split(" "),
        "白泉 伊索 牧野 楚安 沙勒 达丽 阿木 珂儿 红霜 牧金 赞喀 鄂尔 伊南 馨儿 余鹿 伯勒 达那 额林 鸦青 祁峰 光野 岱青 阿翎 燕风".split(" ")
    };
    // 7 is coprime with 24. Fourteen trades and ten watch posts never share a
    // name, regardless of which chunks happened to load first.
    public static String name(int site,int worker,boolean guard){
        String[] names=NAMES[Realm.PLACES[site].side()];
        return names[Math.floorMod(site*5+(worker+(guard?14:0))*7,names.length)];
    }
    private static final String[] LORE={
        "石鹿村那边拿羊毛能换面包。我女儿也去了，头一匹布就卖了好价钱。",
        "河里那根桩子刻着水位。最底下那道是大旱那年的，我蹚着就过了河。",
        "下过雪进林子，先把铃铛摘了。山上的雪一震就塌，可不是吓唬你。",
        "钟响了先数数。三声是着火，六声就抄家伙上城墙。别数错了。",
        "睡前拿薄灰把炭盖上，第二天一拨还是红的。省得再去邻家借火。",
        "闻见松脂味没有？船坞又在补船底了。你要有木头，趁早拉过去卖。",
        "水罐晒裂了别扔，埋到树根边上，里头的水慢慢渗，树就活了。",
        "有人说换季得给马改个名。改什么呀，我家那匹只听豆子响。"
    };
    public static int product(int site,int worker){
        if(site==HarbourPlan.SITE&&worker>=12)return worker==12?2:3;
        return Math.floorMod(Realm.PLACES[site].produce()+worker,GOODS.length);
    }
    public static String role(int site,int worker){
        if(site==HarbourPlan.SITE&&worker>=12)return worker==12?"修船匠":"缆绳工";
        return OCCUPATIONS[product(site,worker)];
    }
    public static int threat(Campaign c,int id){
        int siege=c.domain.besieger(c,id);
        if(siege>=0)return siege;
        Site s=c.sites.get(id);
        int best=-1;
        double limit=5.5*5.5;
        for(int i=0;i<c.parties.size();i++){
            Party p=c.parties.get(i);
            if(p.count<=0||p.kind>=SORTIE||p.kind==0)continue;
            if(p.kind!=1&&!c.domain.hostile(s.faction,p.faction))continue;
            double u=p.x-s.x,v=p.y-s.y,d=u*u+v*v;
            if(d<limit){limit=d;best=i;}
        }
        return best;
    }
    public static Duty duty(int hour,int worker,boolean guard,boolean danger){
        if(danger)return guard?Duty.ALARM:Duty.SHELTER;
        if(guard)return Math.floorMod(hour+worker*3,8)<4?Duty.WATCH:Duty.PATROL;
        int t=Math.floorMod(hour+(worker&1),24);
        if(t<6||t>=20)return Duty.HOME;
        if(t<9||t>=17)return Duty.MARKET;
        if(t==12||t==13)return Duty.MEAL;
        return Duty.WORK;
    }
    private static final String[] CRAFT={
        "前两炉都叫当兵的买走了，第三炉才轮到自家。两天的路，还不肯多带。",
        "我就剩一瓮麦子过冬，军需官还盯着，说正好够喂马。喂马！",
        "过旧桥先瞧瞧桩脚。水底下的木头都是从里头烂的，外面看不出来。",
        "军衣的襟口我只拿活线缝，伤了一扯就开。缝死了，还得满处找剪子。",
        "靴底的线都起毛了，还敢往雨里踩？我自己那双都缝过三回了。",
        "我打的马蹄钉上都有道凹槽。掉在半路你捡回来，我认账。"
    };
    private static final String[] THANKS={
        "那件军衣挂上营门了。营里把名字挨个念了一遍，我站着听完的。",
        "渡口的账贴出来了，谁都能看。我家那条小筏子，如今也让靠岸了。",
        "看了那张皮子才知道，我们赶羊的道正穿过鹿群的山口。今年得绕着走。",
        "钟又装回去了。昨晚一响，我家老小都知道该往哪边跑。",
        "仓门钥匙下回轮到我家管。我那口子已经在找绳子拴了。",
        "弥罗把船契又念了一遍，这回说的是人话，我们都听懂了。",
        "井位都刻在石头上了。沙子把脚印埋了也不怕，照样找得着水。",
        "我表弟揣着铜扣去接人，赶在天黑前就把人领回来了，一家人总算放下了心。"
    };
    private static String greeting(Campaign c,int id,int worker){
        Site s=c.sites.get(id);
        int nativeSide=Realm.PLACES[id].side();
        if(s.lord==HOLDER&&s.tax==1&&s.work==0&&s.town)return hail(c,id);
        if(s.lord==HOLDER)return s.tax==2?"大人，税吏都来过两回了。再收，明年下地的种子就不够了。":
            s.tax==0?"领主大人，今年税收得轻，我家总算换了副新犁。":
            "领主大人。"+(s.work==0?"咱们这儿连个放哨的地方都没有，夜里心慌。":"我赶车回来，老远就瞧见那座"+WORKS[s.work-1]+"。");
        if(nativeSide!=s.faction)return "屋檐下挂旧旗的钉子还在呢。如今归"+c.country(s.faction)+"管了，可盖着旧印的欠条还算不算数，问谁谁不吭声。";
        var link=c.tales.links[nativeSide];
        var person=Roadfolk.ALL[nativeSide];
        if(c.stories.vanished(nativeSide))return report(c,id);
        if(worker%4==0&&link.phase==Tales.BROKEN)return person.name()+"托我捎句话，问你们上回说好的事，你还记不记得。";
        if(worker%4==0&&link.day<c.day()&&link.phase==Tales.FRIEND&&link.outcome==Tales.PUBLIC)return THANKS[nativeSide];
        if(worker%4==0&&link.day<c.day()&&link.phase==Tales.FRIEND&&link.outcome==Tales.SELL)return "从那以后，"+person.name()+"就不大提那件事了，我们也不好问。你们路上说开了没有？";
        if(worker%4==0&&c.tales.travelling(nativeSide))return "跟你一道来的，是"+person.name()+"吧？我们这儿谁不认得。你可别亏待了人家。";
        if(c.career.rank==7)return "邻居说有位国王要来，我还笑话人家。您真是从村里出去的？";
        if(c.career.realm==s.faction&&c.career.rank>=3&&c.roll.colours.first>=0&&c.roll.colours.first!=s.faction)
            return ColoursText.get("civic.newcoat").replace("{职衔}",c.career.position());
        if(c.career.rank==1&&c.career.realm==s.faction&&c.roll.battles>=3)return ColoursText.get("civic.again");
        if(c.career.realm==s.faction&&c.career.rank>=3)
            return c.career.position()+"，您这身军衣真气派。当年来报到那会儿，可不是这副模样。";
        if(c.company.injured()>0&&(worker&1)==0)return "后头还有 "+c.company.injured()+" 个伤员吧？快去军伍里安排医治，夜里凉，别叫人在车上硬熬。";
        if(c.company.pardoned>0&&worker%3==1)return "听说你把抓来的俘虏给放了？我表哥也在当兵，真叫人逮着，也盼他碰上你这样的。进来喝口水吧。";
        if(c.renown>=12&&c.battles>=2)return "原来是你啊。酒馆里把那几仗说得神乎其神，有一半是真的没有？";
        if(c.sales>=90&&worker%3==0)return "商贩都说你最近赚了几笔。车上还有什么？给我瞧瞧。";
        if(c.career.rank==1&&c.career.realm==s.faction&&
                (c.roll.colours.first<0||c.roll.colours.first==s.faction))return "头一回穿军装吧？裹脚布抻平了再穿靴子，磨出泡来可没人背你。";
        if(c.gold>=350&&worker%2==0)return "钱袋这么鼓，还挂在外头？分两处收着吧，路上手快的人多。";
        if(id==HarbourPlan.SITE&&worker>=12)return worker==12?"龙骨响别慌，先下去摸摸舱底。是干的，就接着睡你的觉。":"泡过海水的绳子，晒干了也得拆开瞧。外头好好的，里头兴许早烂了。";
        return CRAFT[product(id,worker)];
    }
    /** Keep a local answer and its subtitle on the same clock. */
    public static int replyTicks(String words){
        return Math.max(76,4+4*words.codePointCount(0,words.length()));
    }
    public static String price(Campaign c,int id,int good){
        if(!TradeGuide.open(c,id))return report(c,id);
        Site s=c.sites.get(id);
        String buy=s.stock[good]>0?"买一份 "+s.buy(good)+" 银":"卖光了";
        String sell=s.space(good)==0?"仓里堆满了，不收":s.cash<s.sell(good)?"眼下没现钱，收不了":
            "你要卖，我给 "+s.sell(good)+" 银";
        return GOODS[good]+"啊，"+buy+"。"+sell+"。";
    }
    /** Read the same offer as the local errands page. Enquiries never accept a
     * contract, start work, move the company or consume a daily opportunity. */
    public static String errands(Campaign c){
        if(c.here<0)return c.questText();
        return LocalTrade.post(c);
    }
    /** A scout or an escort can report a route or a cargo, but never speaks
     * the lord's private first-person lines from Strategy.reason. */
    public static String roadReport(Campaign c,Party p){
        String route=Strategy.plan(c,p);
        if(p.kind==0){
            String load=p.freight>0&&p.good>=0&&p.good<GOODS.length?"载有 "+p.freight+" 份"+GOODS[p.good]:"空车";
            return "商情  "+p.name+"，"+load+"，"+route;
        }
        if(p.kind==1)return "路报  "+p.name+"，"+route+"。"+Strategy.reason(c,p);
        return "军情  "+p.name+"带兵 "+p.count+" 人，"+route;
    }
    public static String caravan(Campaign c,int id){
        Site s=c.sites.get(id);
        Party nearest=null;double range=Double.MAX_VALUE;
        for(Party p:c.parties)if(p.kind==0&&p.count>0&&p.destination>=0&&p.destination<c.sites.size()){
            double u=p.x-s.x,v=p.y-s.y,d=u*u+v*v;
            if(d<range){range=d;nearest=p;}
        }
        if(nearest==null)return "驿使那儿没有商队的消息。你要卖货，先去市集问问价吧。";
        String stock=nearest.good>=0&&nearest.good<GOODS.length&&nearest.freight>0?
            "带着"+GOODS[nearest.good]:"赶着空车";
        String danger=nearest.intent==Strategy.EVADE?"，正绕路躲劫匪呢":"";
        if(nearest.destination==id)return nearest.name+stock+"，正往咱们这儿来呢"+danger+"。";
        return nearest.name+stock+"往"+c.sites.get(nearest.destination).name+"去了"+danger+"。";
    }
    public static String report(Campaign c,int id){
        Site s=c.sites.get(id);
        Party commander=s.lord>=0&&s.lord<LORDS.length?lord(c,s.lord):null;
        // A paused levy can retain a full head count. Report an actual
        // caravan rather than promise men a recruiting officer cannot release.
        if(commander==null&&(c.compact.draftFrozen(c,id)||!TradeGuide.open(c,id)))return caravan(c,id);
        if(commander==null&&s.recruits==0)return "募兵官那边一个人也没剩，过几天再来吧。";
        if(commander==null)return "募兵官那边还有 "+s.recruits+" 个肯跟着走的。要领人就快些，记得管饭。";
        String leader=LORDS[s.lord];
        if(commander.count==0)return leader+"的队伍打散了，人还没找齐，一时半会儿动不了身。";
        int to=commander.camp>=0?commander.camp:commander.destination;
        if(to<0||to>=c.sites.size()||Strategy.staleGuard(c,commander))return leader+"刚点过名，手下一共 "+commander.count+" 人。";
        String there=c.sites.get(to).name;
        if(commander.camp>=0)return leader+"正围着"+there+"呢，夜里营火一大片，城上的人怕是睡不着。";
        return leader+switch(commander.intent){
            case Strategy.RECOVER->"往"+there+"招人去了，手底下缺人缺得厉害。";
            case Strategy.RELIEF->"急着去给"+there+"解围，今晚队伍都不歇了。";
            case Strategy.RAID->"要在"+there+"附近截粮车。你要是做买卖的，这几天别往那边去。";
            case Strategy.STORM->"把攻城的人马都往"+there+"调了，路上全是兵。";
            case Strategy.STAFF,Strategy.GUARD->"带人去帮着守"+there+"了。";
            case Strategy.PATROL->"正往"+there+"那边巡路，沿途都要看一看。";
            case Strategy.ESCORT->"给去"+there+"的商队押车去了。";
            default->"手下有 "+commander.count+" 人，听说要往"+there+"去。";
        };
    }
    /** Adjacent road markets only. This is a quote for one unit, not a promised profit. */
    public static String marketRoad(Campaign c,int id,int good){
        if(!TradeGuide.open(c,id))return report(c,id);
        Site here=c.sites.get(id);
        if(here.stock[good]<=0)return price(c,id,good);
        Site buyer=null;
        int bid=here.buy(good);
        for(var edge:Realm.ROUTES){
            int target=edge[0]==id?edge[1]:edge[1]==id?edge[0]:-1;
            if(target<0||target>=c.sites.size())continue;
            Site there=c.sites.get(target);
            if(!TradeGuide.open(c,target)||there.space(good)<=0)continue;
            int offer=there.sell(good);
            if(offer>bid&&there.cash>=offer){buyer=there;bid=offer;}
        }
        if(buyer==null)return "这边的"+GOODS[good]+"就别往邻近的集市拉了，赚的还不够喂马。";
        return "咱们这儿一份"+GOODS[good]+"卖 "+here.buy(good)+" 银。听说"+buyer.name+"肯出 "+bid+" 银收。我也是听来的，等你到了，价钱变了可别怪我。";
    }
    public static boolean barred(Campaign c,int id){
        int side=c.sites.get(id).faction;
        return c.domain.hostile(side,c.career.realm)&&!c.compact.decrees.passage(c,side);
    }
    /** An unremarkable arrival needs a nod, not an announcement. */
    public static String hail(Campaign c,int id){
        Site s=c.sites.get(id);
        if(barred(c,id))return "站住！哪儿来的？";
        if(s.faction==c.career.realm&&c.career.rank==7)return "陛下回来了！让开，都让开！";
        if(s.lord==HOLDER)return "领主大人，您可回来了。";
        if(s.faction==c.career.realm&&c.career.rank>=3)return "都站直了！向"+c.career.position()+"行礼！";
        if(c.renown>=20&&c.victories>=3)return "是你啊，你打的那几仗我们都听说了。进去吧。";
        return "";
    }
    public static String traffic(int id,Party cart){
        if(cart.intent==Strategy.EVADE)return "快把车赶进来，后面有追兵！";
        if(cart.destination!=id)return "借道的往前走，别把车停在路口！";
        if(cart.good>=0&&cart.good<GOODS.length&&cart.freight>0)return GOODS[cart.good]+"到了！来两个人，腾地方卸货。";
        return "空车靠边，让人先过去。";
    }
    public static String watchWord(Campaign c,int id){
        Site s=c.sites.get(id);
        int alert=threat(c,id);
        if(alert>=0)return c.parties.get(alert).name+"打过来了！别堵着路，让人进去！";
        if(c.domain.siege==id)return "把门守住！挑两个腿快的去报信。";
        if(barred(c,id))return "站住！敌国的通行印在这儿不管用。";
        if(s.faction==c.career.realm){
            String road=c.career.roads.watch(c,id);
            if(!road.isEmpty())return road;
        }
        if(s.lord==HOLDER)return (c.career.rank==7?"陛下":"领主大人")+"，在册守军 "+s.guards()+" 人。"+
            (s.town?"城墙还剩 "+s.wall+" 点坚固。":s.guards()==0?"":"村口白天夜里都有人守着。");
        if(s.faction==c.career.realm){
            if(c.career.rank>=5)return c.career.position()+"，这班哨没出事。"+report(c,id);
            if(c.career.rank>=2&&c.career.roads.special())return report(c,id);
            if(c.career.rank>=2)return "都是领一份饷的，不跟你客套。"+(c.career.duty>=0?"你身上还有巡剿的军令，快去办吧。":
                "闲着就去"+(s.town?"领主使节":"军籍官")+"那儿问问，看有没有军令。");
            return "新来的？先把集合的地方记住，跑错了要挨骂的。"+report(c,id);
        }
        if(c.career.rank==7)return "陛下，我不敢拦您。可进了门，就得照"+c.country(s.faction)+"的规矩来。";
        if(c.compact.draftFrozen(c,id)||!TradeGuide.open(c,id))return report(c,id);
        if(c.victories>=3&&s.recruits==0)return "你打赢的那几仗，弟兄们都在说。可惜这儿没有新兵了，过几天再来。";
        if(c.victories>=3)return "你打赢的那几仗，弟兄们都在说。还缺人吧？这儿有 "+s.recruits+" 个新兵。";
        return "这地方归"+c.country(s.faction)+"管，别惹事就行。"+report(c,id);
    }
    public static String news(Campaign c,int id,int worker,int visit){
        int danger=threat(c,id);
        Site s=c.sites.get(id);
        if(c.relations.wall.hours(c,id)>0)return Homecoming.TIME[s.town?0:1];
        if(danger>=0)return c.parties.get(danger).name+"就在外头！孩子都进屋了，你还站在路口干什么？";
        if(id==c.domain.siege)return "外头有人扎营了。年轻的都上去守着，剩下的跟我去井边提水。";
        if(visit==0){
            if(s.town&&product(id,worker)==0){
                String first=c.career.roads.baker(c,id);
                if(!first.isEmpty())return first;
            }
            return greeting(c,id,worker);
        }
        if(visit==1){
            String war=Dispatches.of(c).street(c,id,worker);
            if(!war.isEmpty())return war;
            String memory=WarVoices.street(c,id,worker);
            if(!memory.isEmpty())return memory;
            String road=c.career.roads.news(c,id,worker);
            if(!road.isEmpty())return road;
            String shop=LocalTrade.shop(c,id,worker);
            if(!shop.isBlank())return shop;
            if(worker%4==2){
                String rumour=c.compact.decrees.commons.rumour(c,id,false);
                if(!rumour.isBlank())return rumour;
            }
        }
        int origin=Realm.PLACES[id].side();
        int item=product(id,worker);
        Duty d=duty(c.hour(),worker,false,false);
        String tip=switch(Math.floorMod(visit-1+worker,8)){
            case 0->id==10?"咱们村拿羊毛能换面包。我女儿也去了，头一匹布就卖了好价钱。":LORE[origin];
            case 1->price(c,id,item);
            case 2->{
                if(c.stories.vanished(origin))yield report(c,id);
                var p=Roadfolk.ALL[origin];
                if(c.tales.travelling(origin))yield p.name()+"不是跟你一道来的吗？既然路过，就一起进来歇歇脚。";
                int where=c.tales.where(origin);
                if(c.stories.estranged(origin))yield p.name()+"？听说在"+c.sites.get(where).name+"。你们不是闹翻了吗？";
                if(c.stories.retired(origin))yield p.name()+"？如今在"+c.sites.get(where).name+"呢。你路过就去看看。";
                if(where==id)yield "找"+p.name()+"？就在咱们这儿。去市集边上转转，准能碰见。";
                yield "找"+p.work()+"？得去"+c.sites.get(where).name+"。到了就问"+p.name()+"在哪儿，那边的人都认得。";
            }
            case 3->caravan(c,id);
            case 4->report(c,id);
            case 5->marketRoad(c,id,item);
            case 6->s.town?"找军械商？去"+Realm.landmark(id)+"门口就是。":"走累了就去风磨边上坐会儿。别张嘴说话，要吃一嘴面粉的。";
            default->c.foodDays()<2&&TradeGuide.open(c,id)?"你那点面包只够吃 "+c.foodDays()+" 天了。还聊什么，先买粮去。":
                c.questTo>=0&&c.questTo<c.sites.size()?"你替驿使送信吧？是去"+c.sites.get(c.questTo).name+"的那封？别误了交期，驿使可不听你解释。":
                "天没亮就开铺，关了门还有一堆活。哪像你们，还能出去走走。";
        };
        return (d==Duty.HOME?"都这么晚了，还不去睡？":d==Duty.MEAL?"坐下吃两口？":"")+tip;
    }

    private static final Exchange[] TRADE={
        new Exchange("饼给你烤硬点？","硬点好，路上吃。拿布多包一层。"),
        new Exchange("这麦子里还尽是壳呢。","别急，我回去拿筛子。"),
        new Exchange("这凳子谁给坐塌的？","不是我。你先钉上，我去问问。"),
        new Exchange("线团滚你脚边了，快捡一下。","接着！差点掉泥里。"),
        new Exchange("你那靴子又开口了。","先缝左脚吧，右脚还能凑合。"),
        new Exchange("钉子要短的？","短的。钉箱盖，别给我扎穿了。")
    };
    private static final Exchange[] CHAT={
        new Exchange("带汤了没有？","带了。碗你自己找去。"),
        new Exchange("我家小的说要当骑兵。","上回见了马，不是还躲你身后吗？"),
        new Exchange("我那杆秤呢？你借谁了？","磨坊借去了。明早我去要。"),
        new Exchange("你家柴还够烧一炉吗？","够。你抱两捆走，回头还我。"),
        new Exchange("你去歇会儿，摊子我看着。","行，我喝口水就回来。"),
        new Exchange("新来的兵往哪边走？","走大道。你靠边些，别叫人撞着。"),
        new Exchange("回家给你捎点什么？","干酪。挑大块的，别又拿小的糊弄我。"),
        new Exchange("听见马蹄声没有？","听见了。有只铁掌松了，也不知道换。")
    };
    public static Exchange chatter(Campaign c,int id,int worker,int other,int turn){
        Site s=c.sites.get(id);
        int choice=Math.floorMod(c.day()+worker*3+other+turn,8);
        int item=product(id,worker);
        if(choice==0&&s.tax==2)return new Exchange("税吏又来了？","小声点，人还没走远呢。");
        if(choice==1&&c.here==id&&c.renown>=20&&c.victories>=3)return new Exchange("哎，那不是老打胜仗的那位？","别拿手指，人家看过来了。");
        if(choice==2&&s.stock[item]<5)return new Exchange(GOODS[item]+"又快卖没了。","商队到底哪天来？");
        if(choice==3&&s.town)return new Exchange("军械商在哪儿？",Realm.landmark(id)+"那边，你走过头了。");
        if(choice==4&&s.prosperity<40)return new Exchange("又有一家收摊不干了。","唉，先把今年熬过去吧。");
        if(duty(c.hour(),worker,false,false)==Duty.MEAL)return CHAT[(choice&1)==0?0:6];
        return choice%3==0?TRADE[item]:CHAT[choice];
    }
}
