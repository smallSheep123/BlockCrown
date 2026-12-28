package cn.blockcrown.sim;

import static cn.blockcrown.sim.StoryVariants.*;

/** Postscript and warnings from the companion continuity review, sections 2.3–2.4.
 * A posting is a place to visit, not a broken friendship. */
final class CompanionLines {
    private CompanionLines(){}
    static final String INSPECTED="封条我验完又贴回去了。背面还写着第二个地名，旧矿营。";
    // Only these appendices are not the companion's own spoken reply.
    // Mask zero is the pre-variant manuscript, still used by older saves.
    static String postscript(int code,int mask){
        if(mask==0)return "";
        return switch(code){
            case 231->has(mask,FIRST)?"陆仓：‘那晚带路的脚印，我认得。比你的大，踩得也比你深。’":"";
            case 421,422,424->has(mask,FIRST|SECOND)?"":INSPECTED;
            default->"";
        };
    }
    // 前情、替换与特定选项的答复见《八位伙伴_对照项目复审》第三节。
    static int context(Campaign c,int k,int act){
        Tales.Link link=c.tales.links[k];
        Stories s=c.stories;
        int path=link.path==Tales.VILLAGE?FIRST:link.path==Tales.COURT?SECOND:0;
        int old=link.outcome==Tales.PUBLIC?FIRST:link.outcome==Tales.SELL?SECOND:0;
        return switch(k*10+act){
            case 1->c.war.burned(c,9)?FOURTH:path;
            case 12,21,61,62->path;
            case 3->c.war.burned(c,9)?FOURTH:old;
            case 22,52,71->old;
            case 32->old|flag(s.tasks.watchman(),THIRD);
            case 4->path|flag(s.failed(0,3),THIRD)|flag(s.choice(0,3)==1&&!s.failed(0,3),FOURTH);
            case 11->link.aftermath==null?0:link.aftermath.choice==Tales.AID?FIRST:
                flag(link.aftermath.choice==Tales.ALTERNATIVE,SECOND);
            case 13->flag(!fighting(c,1,3),FIRST);
            case 14->flag(s.choice(1,1)==2,FIRST)|flag(old==SECOND&&s.choice(1,3)!=4,SECOND);
            case 23->flag(s.luAtRelay(),FIRST)|flag(c.war.burned(c,9),FOURTH);
            case 24->flag(s.tasks.exposed(c),FIRST);
            case 31->path==SECOND?FIRST:0;
            case 33->s.choice(3,1);
            case 42->s.stores(c)==0?(old==FIRST?THIRD:FOURTH):s.stores(c)==1?FIRST:SECOND;
            case 43->switch(s.stores(c)){case 1->FIRST;case 2->SECOND;case 3->THIRD;default->0;};
            case 44->FIRST;
            case 73->flag(path==FIRST,FIRST)|flag(s.tasks.done(721)&&!s.tasks.passed(721),SECOND);
            default->0;
        };
    }
    static void apply(Edit v,int k,int act,int mask){
        boolean first=has(mask,FIRST),second=has(mask,SECOND);
        if((k==0&&act==1||k==0&&act==3)&&has(mask,FOURTH)){
            v.preface("木场烧了。陆仓跟着驿民撤到了林边，人没事。");
            return;
        }
        switch(k*10+act){
            case 1->v.preface(first?"石鹿村那位母亲说过，她儿子使左手。你看陆仓端碗，也是左手。":"阵亡册上写着‘逃’的那个人，我找着了。");
            case 3->v.preface(first?"营门上挂的那件，我取回来了。":"管事给钱只叫我们闭嘴，军衣他可没要走。");
            case 4->{
                if(has(mask,FOURTH))v.words="陆仓作完证，把第十七件还给我了，说家里有衣裳穿。我缝了拆，拆了缝，手闲不下来。仗还没完，伤兵还在往回抬。你说吧，往后我上哪儿干活？";
                if(first||second){
                    String end=first?"对了，石鹿村那床羊毛被，今晚有人盖上了。":"阵亡册上那个‘逃’字，我也找人划掉了。";
                    v.append(1,end);v.append(2,end);
                }
                if(has(mask,THIRD))v.change(3,null,"路是咱们一块儿挑的，别全往自己身上揽。衣裳你先收着，我去找人。活的死的，总得找着。");
            }
            case 11->v.words=first?
                "上回你出钱换的宽肩带，今天用上了，抬的人不勒，躺的人也不晃。至于我这肩膀，早年的老毛病了，不碍事。眼下先顾着担架上的人。":
                "饷钱你都发下去了，手头没闲钱，我只好夜里拆了根纤绳，改出两条宽肩带。抬的人不勒，躺的人也不晃。我这肩膀是老毛病了，不用惦记，先照看担架上的人吧。";
            case 12->v.preface(first?
                "栈桥底下那副车架，我下水摸过了，冻得够呛。轮子上一点泥没有，是空着沉下去的，好叫人当第七辆翻在了河里。":
                "鸦岭关那张皮纸你还记得吧，六道刻痕，七个印。拿村里这本账一对，应该对得上。");
            case 13->v.words="仗停了，逃出去的人要回来，你的兵也要过河。船还是这几条，两边都冲我嚷嚷。我撑了半辈子船，就怕人问我先渡谁。你说吧。";
            case 14->{
                if(first)v.preface("你问过我这肩膀。那年河上断粮，我拉了一夜的船，跟岸上人说里头有粮。其实是空的。跟着走的人，天亮少了两个。");
                if(second)v.append(1,"不过得先把那张契撕了，再钉牌子。");
            }
            case 21->v.preface(first?"围栏补好那夜，来开门的人牵着马，马蹄上裹了布。我一路跟着找，就到了这儿。":
                "要锯兽栏里那些鹿角，得先把鹿赶过来。他们怎么赶的，你看这儿就知道。");
            case 22->v.preface(first?"牧户家那张皮子上，没有这条弯路。":"底下压着两张皮子。新的是咱们卖给猎官的那张。你看旧的，旧的要紧。");
            case 23->{
                if(has(mask,FOURTH))v.preface("木场也烧了。那边的灰是新的，别跟从前的弄混。");
                if(first)v.append(1,postscript(231,mask));
            }
            case 24->{
                String preface="你刚才那些话，整个驿站都听见了。瞒不住就不瞒。往后立石头，头一块刻我的名字。";
                var stone=v.original.answers()[0];
                v.change(1,null,preface+stone.undertaking(),stone.reply()+"头一块刻的是我的名字。");
                v.change(2,null,preface+v.original.answers()[1].reply());
            }
            case 31->v.preface("军器监那堆矛头里，我认出过钟上的豁口。今天这批也别急着搬，我得听一遍。");
            case 32->{
                if(has(mask,THIRD)){
                    v.words="守夜人给调走了，临走托人捎了话：敌人没碰过钟楼。绳没断，钟也没坏，可里头是空的，钟舌没了！";
                    v.objective="在荒钟堡找遗属";
                }
                if(first||second)v.preface(first?"街口那口小钟是响了，孩子都够得着。可楼上那口大的还哑着。那夜该响的是它！":
                    "货栈屋顶那口是新铸的，成天给粮价报时。楼上那口呢？还是空的！");
            }
            case 33->v.preface(first?"咱们手里有一支了，还差两支。":"库里那支早就发下去了。得，三支都从头找。");
            case 42->{
                if(first||second){
                    v.words=first?"仓门是开过了，可那八座仓的账还是齐得不像话，准是一个人坐着编的。开了门，假账也还是假账。走，挨家挨户对一遍。":
                        "仓门是你开的，粮也是你收的。可那八座仓的账还是一个人坐着编出来的。先跟我挨家对账，你收的那些，对完了再算。";
                    v.objective="到白炬关请各户对账";
                    v.change(1,"请各户对账","每户报一个数，加起来正好是那八座仓缺的。他们早就知道少了多少，就是没人敢说。");
                }else{
                    if(has(mask,THIRD))v.preface("各户手里那把，只能开取粮口，一回伸得进一只手。里头有多深，谁也没见过。");
                    v.objective="到白炬关验仓";
                    for(int n:new int[]{1,2,4})v.append(n,postscript(420+n,mask));
                }
            }
            case 43->v.preface(first?"第九仓的粮分过一轮，撑到今天，又见底了。":second?
                "第九仓的封条换成了你的。里头还有粮，三个村的锅可都空着。":
                "第九仓空了，粮上了你的车。今天这一车，就算是还他们的。");
            case 44->v.append(2,"九把钥匙都交给关上的人轮着管，我就带走这杆秤。");
            case 52->v.preface(first?"回港的那条是织网村的渔船。滩上还躺着一条装粮的，同一天、同一个潮时搁浅的。":
                "刷了新漆的是那条渔船。滩上这条装粮的，可没人来刷。");
            case 61->v.preface(first?"影子我量对了，对了三遍。可水就是不照着影子走。":"老闸图上画着第三道闸，我问了一圈，谁也说不清归谁开。先记下来吧。");
            case 62->v.preface(first?"测影杆底下那排井，用的就是这道闸的水。":"图上的第三道闸，就是这一道。画了一百年了，也没人来认。");
            case 71->v.preface(first?"凭那些铜扣找着了七家人，人都接回来了。就剩这匹马，没人来领。":
                "赏钱领过了，扣子我留了一枚。七副鞍子都有主了，就剩这匹马。");
            case 73->{
                if(second)v.preface("他怎么死的，家里人不敢说，光把这句口信塞到我手里。");
                else if(first)v.preface("那封信，老人当初只肯念开头的‘母亲’。后头还有一行，家里人今天才拿给我看。");
            }
        }
    }
    static String failedReply(int code){
        return code==31?"人冲散了。我数了三遍，还是少那一个。军衣掉在路边，我捡回来了，线都好好的。":"";
    }
    private static final String[][] LATEST={
        {"衣裳都点过了，一件没多，一件没少。你一路赶回来，也该歇口气了。","今天来了九个伤兵，包扎完走了七个。剩下两个伤得重，先留在炉火边缓一夜。","那件衣裳还在你那儿吧？天冷，别压箱底。"},
        {"今天水不急，能过。要是急了，我会喊你。","今天摆了三十几趟，两趟抬担架的没收钱。唉。","要过河就上来。钱照收，我也不问你是谁。"},
        {"前头没新脚印。有了，我先跟你说。","第四个弯也立了石头。昨天有个孩子自己走了来回。","雪地上有一行脚印，出了村就断了。"},
        {"昨晚又有人拉钟绳。我跑上去一看，原来是个睡不着的老兵，说就想再听一声钟响。","",""},
        {"今天将军和小兵都是一勺。谁来说情也没用。","粥在锅里，自己拿碗。今天五户到齐，仓也开了。","钥匙还没找着？雪化以前，你慢慢翻吧。"},
        {"刚才那人谢了你三遍，就最后一遍是真的。","今天教到退潮。这帮孩子记得比我准，还不收钱。",""},
        {"今晚有风，咱们往北避一避。水囊先灌满。","来打水？先喝一碗，刻度待会儿我教你看。","你来做什么？这井里没有你要的东西了。"},
        {"那马昨晚自己跑回牧鹿村，天亮又回来了。真行。","","它不认得你了。走吧。"}
    };
    private static final String[][] BOUNDARY={
        {"后头还有人喘着气呢！你回头数过没有？","上回我当你没看见。这回你看见了。我不跟了。"},
        {"岸上还有人呢，你叫我装没看见？就这一回。","船你留着。只渡一边的活，我不干。"},
        {"那棵树底下有窝。你砍之前，也不看一眼。","林子都没了，还用我看什么路。我走了。"},
        {"那是人家做饭的锅！你熔了它，今晚拿什么煮粥？","这炉子里全是硬收来的铁。这活我不干了，走了！"},
        {"人家等着这袋粮下锅。这一笔，我给你记上了。","账本还你，算到今天为止。往后的你自己记。"},
        {"‘一言为定’是我昨天替你说的！今天叫我怎么译？","你的话我译不下去了。另找个会撒谎的吧。"},
        {"那口井还有人在喝呢。你那道闸，先松一格吧。","水位不用再测了，往下就是干的。我走了。"},
        {"人不是琥砂杀的，你我都知道。叫我怎么跟他的马说？","你又改了死人的话。马我牵走，不等第三回了。"}
    };
    static String warning(int k,boolean leaving){return BOUNDARY[k][leaving?1:0];}
    static String recent(Stories s,int k){
        if(k<0||k>=8)return "";
        if(s.estranged(k)){
            String last=LATEST[k][2];
            return last.isEmpty()?warning(k,true):last;
        }
        if(!s.completed(k))return "";
        if(s.searching(k))return "有人看见个左撇子往苇塘村去了。我再走一趟。";
        if(s.retained(k))return LATEST[k][1];
        if(s.silent(k))return "……";
        if(k==3&&s.choice(k,4)==3)return "风一大，三支矛头叮当响。有人问，就有人给他讲。";
        if(k==7&&s.choice(k,4)==2)return "今天三道令都送到了。收令的人还问你好呢。";
        return LATEST[k][0];
    }
}
