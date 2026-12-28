package cn.blockcrown.sim;

import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FrontEvents.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** News and conversations from 八国战事与人物. Reports are snapshots,
 * never inputs to the weekly target scoring or to an NPC's decision. */
final class WarVoices {
    private WarVoices(){}

    static String march(Campaign c,int side,int id,boolean raid,int day){
        int rival=c.sites.get(id).faction,product=Realm.PLACES[id].produce();
        int reason;
        if(raid)reason=WarCouncil.side(rival)&&c.war.nations[rival].food<60?8:9;
        else if(c.war.nations[side].exile>c.day())reason=0;
        else if(c.compact.congress.legal(id)==side)reason=1;
        else if(side==7&&id==40)reason=2;
        else if(c.war.goal(side,rival)==id)reason=3;
        else if((WarPlans.output(c,WarRoutes.owned(c,side))&(1<<product))==0&&
                c.war.productPercent(c,id,product)>0)reason=4;
        else if(WarCouncil.side(rival)&&WarRoutes.cuts(c,rival,id))reason=5;
        else if(WarPlans.ratio(c,side,id)>=1.3)reason=6;
        else reason=7;
        return MARCH[reason].replace("{国}",c.country(side)).replace("{敌}",c.country(rival))
            .replace("{货}",Campaign.GOODS[product]).replace("{城}",Folio.site(c,id))+"第 "+day+" 天出发。";
    }

    static void change(Campaign c,int side,int rival,int seat,int old){
        var n=c.war.nations[side];
        int day=c.day();
        if(old==n.policy||day<=7||!c.domain.hostile(side,rival)||
                n.reportDay>0&&day-n.reportDay<14)return;
        int k;
        if(n.policy==PEACE)k=n.food<30?0:n.lostSites>=2?1:n.wear>=60?2:3;
        else if(n.policy==REST)k=5;
        else if(n.policy==HOLD&&seat>=0&&!c.compact.budgetFrozen(c,side)&&n.restUntil<=day&&
                c.domain.siege!=seat&&c.domain.besieger(c,seat)<0)k=4;
        else return;
        String title=c.country(side)+(k==5?"休整":k==4?"收兵":"想停战");
        String text=RanksTalk.policy(c,side,rival,k,POLICY[k]);
        c.compact.bulletins.post(c,side,seat,title,text,-1,false,true);
        n.reportDay=day;
    }

    private static int voice(int hero){
        for(int i=0;i<CROWN;i++)if(CROWNS[i]==hero)return i;
        return CROWN;
    }
    static String say(Campaign c,int side,int cap){
        var n=c.war.nations[side];
        int hero=n.ruler;
        if(hero<0||c.compact.absent(c,hero)||c.war.fighting(c,side)==0||
           !(side==c.career.realm&&c.career.rank>=3||
             cap>=0&&c.here==cap&&!c.domain.hostile(c.career.realm,side)))return "";
        int order=switch(n.policy){
            case RAID->site(n.raid)&&c.domain.hostile(side,c.sites.get(n.raid).faction)?0:-1;
            case HOLD->1;
            case REST->2;
            case PEACE->3;
            default->-1;
        };
        if(order<0)return "";
        String said=SPEECH[voice(hero)][order];
        if(hero==3&&c.sites.get(17).faction!=side){
            if(order==1)said="先守着手里这几处。关都丢了，还往哪儿跑。";
            if(order==3)said="去问问他们还想不想打。不想打，就坐下说。";
        }
        return LORDS[hero]+"：“"+(order==0?said.replace("{城}",Folio.site(c,n.raid)):said)+"”";
    }
    static String letter(Campaign c,int old,int court){
        int hero=c.war.nations[old].ruler;
        int who=hero<0||c.compact.absent(c,hero)?CROWN:voice(hero);
        String line=old==5&&hero<0?"行会来信：你带走的地，我们一笔笔都记着。先还地，再谈别的。":
            (who==CROWN?"":LORDS[hero]+"：")+"“"+SPEECH[who][4].replace("{城}",Folio.site(c,court))+"”";
        return c.roll.slippedAway()&&ComradeLook.present(c,2)?line+"\n小杵：“咱们那晚走的是小路，信倒走大路来了。他们到底还是找着了。”":line;
    }
    static String order(Campaign c,Campaign.Party p){
        if(p.faction!=c.career.realm||p.kind!=NOBLE||p.camp>=0||p.count<=0||c.compact.absent(c,p.hero))return "";
        if(p.intent==Strategy.MUSTER)return ORDERS[0];
        if(!site(p.destination))return "";
        var site=c.sites.get(p.destination);
        if(p.intent==Strategy.RAID)return ORDERS[1].replace("{城}",site.name);
        if(p.intent==Strategy.STORM)return ORDERS[site.town?2:3].replace("{城}",site.name);
        return "";
    }

    /** Only the most recent applicable memory. A signed pact supersedes
     * every result on its front, including after the pact itself goes quiet. */
    static String street(Campaign c,int id,int worker){
        if(worker<0||worker%4!=3)return "";
        int faction=c.sites.get(id).faction,day=c.day(),last=Math.max(1,day-27);
        String text="";
        for(int f=0;f<4;f++){
            int a=FrontTreaties.a(c,f),b=FrontTreaties.b(c,f);
            boolean local=faction==a||faction==b;
            var deal=c.fronts.deals[f];
            if(deal.term>0){
                var place=c.fronts.events[treaty(f)];
                if(deal.day>=last&&deal.day<=day&&
                    (local||FrontTreaties.land(f)==id||place!=null&&place.site==id)){
                    last=deal.day;
                    text=TREATIES[f*3+deal.term-1];
                }
                continue;
            }
            for(int n=f*4;n<treaty(f);n++){
                var event=c.fronts.events[n];
                if(event==null||event.closed<last||event.closed>day||!local&&event.site!=id||
                   n==D1&&event.result==4&&!c.domain.hostile(a,b))continue;
                String remark=outcome(n,event.result);
                if(!remark.isEmpty()){text=remark;last=event.closed;}
            }
        }
        return text;
    }

    private static final String[] MARCH={
        "{国}剩下的人马聚到了一块儿，要去拿回{城}。没有粮仓，口粮都背在身上。",
        "{国}在点兵，要去把{城}拿回来。那儿原先就是他们的。",
        "枫原在点兵，要去赭岩驿。井在那儿，牲口等不得。",
        "{国}在点兵，还是要去{城}。两国打起来就为了这儿，谁也不肯先松手。",
        "{国}在点兵，要去{城}。{国}自己不出{货}，{城}出。",
        "{国}在点兵，要去{城}。{城}一丢，{敌}的路就断了一截。",
        "{国}在点兵，要去{城}。来往的商人说，那边守军不多。",
        "{国}在点兵，要去{城}。铁匠铺夜里也没熄火。",
        "{敌}存粮不多了。{国}在凑人，要去{城}截粮车。",
        "{国}在凑人，要去{城}截粮车。赶车的听说了，都在打听别的路。"
    };
    private static final String[] POLICY={
        "{国}不想打了，在托人打听{敌}的口风。粮仓扫一遍，也扫不出几袋了。",
        "{国}不想打了，在托人打听{敌}的口风。接连丢了几处地方，没人再提进攻。",
        "{国}不想打了，在托人打听{敌}的口风。出征的鼓敲了两遍，人才慢慢站起来。",
        "{国}不想打了，在托人打听{敌}的口风。仗还没停，边上的村子已经有人去补篱笆了。",
        "{国}把人马收了回去，各处先守着。边上的哨兵见谁都盘问。",
        "{国}这一阵不打算出兵。营门口晾着一排靴子，都等着补。"
    };
    private static final String[][] SPEECH={
        { // 奥德里克
            "挑一队骑兵去{城}截粮车。旗子照常打出来，我要让那边知道是谁干的，别再把守军都压在城墙上。",
            "这阵子先守住防线。时机没到，白白折损人马不是本事。营里若有谁不服，叫他当面来跟我说。",
            "让弟兄们歇几天，把伤养好。记住，外面只说整军，别传成赤岭打不动了。",
            "派使者去谈停战。信里写清楚，是边关连年耗损，我们才肯给他们一个坐下来的机会。",
            "你在我这儿领过饷，扭头就把{城}拿走了？等着，我会来要的。"
        },
        { // 赫罗
            "去{城}截几车粮就撤回来，别贪功恋战。天黑前必须进关，误了时辰，城门不会一直为你们开着。",
            "守着就好。门关严，锁上油，别没事往外跑。",
            "歇着。靴子该补的补，墙该补的也补。闲着的来找我，我这儿有活。",
            "去探探他们还想不想打。若是愿谈，我准他们的使者进关。",
            "你带着钥匙把门开了，这笔账我记着。{城}我迟早会收回来，到时不必等我先递信。"
        },
        { // 伊蕾娜
            "去{城}截粮，别碰赶车的人。他们也是替别人干活的。",
            "先守着吧。林子边上的人家，叫他们夜里往里头挪一挪。",
            "让大家睡几天吧。我去营里看过，有人坐着就睡着了。",
            "我想跟他们谈谈。早就该谈的，是我拖到了今天。",
            "你要是先跟我说，我未必不肯。……现在大家都看着我，{城}我不能不要回来。对不起。"
        },
        { // 斐里斯
            "{城}那边有车队。走哪条路，出了门再告诉他们。",
            "都按兵不动，他们等的就是我们先露破绽。今晚岗哨另换一拨人，别先透风给原来的守卫。",
            "歇可以歇，刀放手边。我反正也睡不着，夜里我替你们听着。",
            "派个嘴严的使者去谈。把底细全抖出去的人，留在营里看马都嫌误事。",
            "你会走，我早就写下来了，连日子都差不多。{城}里头有我的人，你慢慢找。"
        },
        { // 玛蕾克
            "{城}的粮，截一车，他们少一车，咱们多一车。空车别带回来。",
            "守着。守城的口粮比行军省，我算过。",
            "歇下来吧。不赶路，每日能省下一截口粮。",
            "打一天要吃一天的粮。去谈吧，我能让几袋，单子上写了。",
            "你吃过的粮，我不要你还。{城}种出来的，得还。"
        },
        { // 芙岚
            "去{城}截粮，比围城便宜多了。带回来的要过秤，别先往自己兜里塞。",
            "先不出兵。不出兵就少花钱，议会总算没来敲我的门。",
            "歇吧。靴子、帐篷，哪样不要钱？先把这批账结了再打。",
            "去开个价，看他们还不还。别一上来就把底交了。",
            "恭喜。{城}的税，还有修墙的钱，单子附在后头。不付也行，我派人来取。"
        },
        { // 伊莎
            "去{城}截粮车。天亮前回来，我在门口等着点人数。",
            "我说了先守着。有人嫌我胆小，你听见了也不用来告诉我。",
            "我去问过他们累不累，都说不累。那就是累了，歇吧。",
            "是我要谈的。往后有人说是谁替我拿的主意，你别信。",
            "他们说我看错了人。我没看错，你就是敢做我不敢做的事。……可{城}，我还是得拿回来。"
        },
        { // 托岚
            "去{城}！跑快点，截了就走，别跟他们缠！",
            "光守着不动，我骨头都快生锈了！你们先把马牵去遛一圈，马憋坏了，开战那天怎么冲锋？",
            "都歇着吧，今夜把营里的存酒分了。喝完早点睡，明天还有的是硬仗。",
            "派人去问问，愿不愿坐下来喝一杯谈停战。打到这份上，两边的弟兄都累了，总得喘口气。",
            "自己立旗倒挺利索，也不提前跟我打声招呼。{城}我是要拿回来的，等这仗打完，你得请我喝一顿。"
        },
        { // 其他
            "派一队人去{城}截粮，截了就回。",
            "先守住手里的地方。",
            "都歇几天，把缺的补上。",
            "派人去谈吧，能停就停。",
            "你带走的地方，我们都记着。{城}先还回来，再谈别的。"
        }
    };
    private static final String[] ORDERS={
        "还没到日子，人先凑齐。缺鞋的、缺刀的，今天都来报。",
        "截住{城}的运粮车。没了粮，他们的马先挨饿。",
        "守军几时换班，已经打听清楚了。到了先扎营，别急着往墙底下跑。",
        "到了{城}先堵路口，别踩人家的菜地。"
    };
    private static final String[] TREATIES={
        "头一车粮我看着拆的，一粒沙都没有。这才像话。",
        "界碑挪了，我家的地一半在这边，一半在那边。税交给谁？两边都来要。",
        "白桦驿是花钱买的。早知道能买，打它干什么？",
        "链子拆了，对岸的亲戚总算来了。一进门就问有没有铁锅卖。",
        "过河要交钱了。我兄弟想把猪算成行李，税吏没答应。",
        "绞盘换了暮砧人守。说话听不大懂，骂人倒是一听就懂。",
        "账清了。老矿工逢人就讲，那两趟粮是他背的。我听八遍了。",
        "矿上的工钱袋换了印，数目倒没少。先干着吧。",
        "契约烧了，债也没了。我家还留着张欠条，你说我要不要也烧了？",
        "今天轮到我们打水。木牌上写着，我不识字，叫孩子念了两遍。",
        "羊过界不用躲着走了。那张皮纸谁也不敢弄丢，夜里压在枕头底下。",
        "赭岩驿换了旗，井还是那口井。桶得自己带，他们不借了。"
    };
    private static String outcome(int event,int result){
        return switch(event){
            case A1->switch(result){ // 掺沙的粮
                case 1->"听说芮娜拿着那袋沙，挨个问是谁装的。粮站的人走路都贴着墙。";
                case 2->"林子里的人都知道粮里掺沙了。谁说出去的？反正不是我。";
                case 3->"新封条倒是挺漂亮。我家那袋没敢拆，拆了真是沙，找谁去？";
                case 4->"那天过秤的是你吧？我表弟在场，回来学给我们听，学了三遍。";
                case 5->"倒在界碑那儿的沙，孩子们拿去堆房子了。大人看着都不吭声。";
                default->"";
            };
            case A2->switch(result){ // 第二把火
                case 1->"驿站里的人是你带出来的？我妹妹一家都在里头。……进来坐，别站着。";
                case 3->"木场没烧成。冬天的柴有了，价钱可没见掉。";
                case 7->"木场那场火，灰飘了三天。晾的衣裳全白洗了。";
                case 8->"火没放成，自己人灭的。木头还在，两边都还惦记着。";
                default->"";
            };
            case A3->switch(result){ // 秋收令
                case 1->"麦子收回来了。听说有个当兵的也下了地，割得真慢。";
                case 3->"我家老二准假回来收麦了。头一天割到手，第二天就嚷着要回营。";
                case 5->"收麦的工钱是你掏的？我手还肿着，钱倒是一个子儿没少。";
                case 6->"我家那个没等准假就回来了。麦子收完了，人还不敢出门。";
                case 7->"麦子烂在地里了。站这儿都看得见，就是没人割。";
                default->"";
            };
            case B1->switch(result){ // 沉船里的铁
                case 1->"莫德把军需处的人骂了一早上，码头上都听得见。也不知道谁给的单子。";
                case 2->"格兰查起自家军需官了。活该，铁都卖到对岸去了。";
                case 3->"那条沉船？没听说。……真没听说。你怎么也打听这个？";
                case 5->"贴货单那天，挤掉我一只鞋。两边都在卖，你说我们还打个什么？";
                case 6->"捞上来那船铁，堆了几天，没了。谁搬的？大伙儿都说没看见。";
                default->"";
            };
            case B2->switch(result){ // 无声的警钟
                case 1->"那晚是你砸的门？我家门闩到现在还是坏的。……坏得好。";
                case 4->"钟一响，街上乱成一团，我拖着孩子就往巷口跑，鞋跑掉一只也没敢回头捡。";
                case 5->"听说钟不熔了。铁匠直骂白忙活，我家老太太倒松了口气，说夜里总算听得见报平安的声儿。";
                case 7->"钟楼上什么也没有了。再有事怎么办？喊呗，看谁嗓门大。";
                default->"";
            };
            case C1->switch(result){ // 第九页
                case 2->"会馆这几天锁着门对账。问他们缺什么，都说什么也不缺。";
                case 3->"契约真少了一页，当着大伙儿认的。我家掌柜把自己那几张全翻出来数了一遍。";
                case 5->"碧湾要拿旧矿营抵债。矿上的人说，要搬先把他们搬走。";
                default->"";
            };
            case C2->switch(result){ // 松针驿断炊
                case 1->"那几车粮是你拉来的吧？我家排在老后头，还真排到了。";
                case 2->"你那粮我也买了，是好粮。……就是我婆婆的镯子没了。";
                case 3->"沉锚村的人说，有个带兵的把他们送过去的。就是你？没他们说的那么高嘛。";
                case 4->"去沉锚村的那些人，没到齐。……你别问我了。";
                case 5->"军仓开了。当兵的自己少吃一口，也没抢回去。";
                case 6->"第九仓的袋子上真有名字。我舅舅的也在，人都没了七年了。";
                case 8->"仓锁砸坏了，现在拿绳子拴着。没人去偷，怪了。";
                case 9->"面包又薄了。我跟切面包的吵了一架，他说他也没多吃。";
                default->"";
            };
            case C3->switch(result){ // 封港表决
                case 5->"港一封，船上的粮都快发霉了。北边的人还饿着呢。";
                case 6->"封港没封成。我儿子那条船当晚就走了，跑得比税吏还快。";
                default->"";
            };
            case D1->switch(result){ // 空鞍
                case 1->"铜扣认出来了，缺口是他自己咬的。他母亲说，他从小就爱乱咬东西。";
                case 2->"听说那牧工是你找回来的。外头乱成这样，人还活着就好。坐下歇歇，给你倒碗奶。";
                case 3->"都说骑手是琥砂杀的。可鞍子上怎么一点血也没有？我就问问。";
                case 4->"空鞍还挂着呢。仗打起来了，找人的事倒没人提了。";
                default->"";
            };
            case D2->switch(result){ // 赭岩断水
                case 1->"夜里有人往帐篷里送水。人没看清，桶落下了，你认得不？";
                case 4,6,7,10->"水回来了！头一桶是黄的，我们也舍不得倒。";
                case 9->"井又落了一截。我们几家轮着打，夜里也得有人排着。";
                default->"";
            };
            default->"";
        };
    }
}
