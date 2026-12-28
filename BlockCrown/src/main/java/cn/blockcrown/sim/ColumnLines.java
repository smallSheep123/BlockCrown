package cn.blockcrown.sim;

/** 军旅成长与人生 §四 3–4. Lord, outcome and order indices match
 * Dominion.LORDS, the signed result, and Lineup / FieldOrders respectively. */
public final class ColumnLines {
    private ColumnLines(){}
    private static final String[] ROAD={
        "{城}那条路有人劫粮车。我的路，轮得到他们收钱？带上人，跟我走。",
        "{城}的粮车该到没到，城里正等着米粮入仓。走，看看堵在哪儿。",
        "听说去{城}的路上有人蹲着收买路钱。抢生意抢到我头上来了？走，瞧瞧去。",
        "路上不干净。巡到{城}就回，别追远了。回来我点人数。",
        "{城}的人捎话来，说不敢走那条路了。咱们去一趟吧，别等出了人命。",
        "去{城}的路边，草倒了一片。有人趴过。跟着我，别出声。",
        "去{城}的路上藏了人。消息准不准，去了才知道。别说是我派你去的。",
        "坐久了筋骨都发僵。往{城}那边走一趟，把劫粮车的人清干净再回营。",
        "粮到不了{城}，就有人挨饿。去把路清了。口粮按来回算的，别绕路。",
        "我看路上多半有埋伏。就算猜错了，咱们权当巡一趟路，总比干坐着强。",
        "{城}这条路一天不通，我就少收一天税。去清干净，比加税省事。",
        "单子到了，粮没到。咳，你陪我往{城}走一趟，账上总得有个交代。",
        "往{城}去。水囊灌满，正午不赶路。见了劫道的，先抢他们的水。",
        "他们劝我派别人去，我说我自己去。你走我旁边，往{城}那边。",
        "有人敢在去{城}的路上劫我的粮？上马！回来晚了可没酒喝！",
        "劫道的多半也是没饭吃。能抓活的就抓活的，先把去{城}的路让出来。"
    };
    private static final String[][] CAMP={
        {"营火还没灭，这帮人走得匆忙。派两个人把周围搜一遍，别漏了藏着的弓手。","领头那个刚照面就往林子里钻了，没追上。先把散落的人收拢起来，别在这儿久留。","押车的问咱们是哪一队的，好回去禀报。我把旗号告诉他了，也嘱咐他早点进城。"},
        {"先清点一下人数，把受伤的扶过来包扎。","他们埋伏的人比预想的多，刚照面就撞上了。先退回营里再说。","回去少不了要向上头交代。实话实说便是，这一仗是咱们大意了。"}
    };
    private static final String[][] RELAY={
        {"上！都上！","上啊，别丢下我！","跟我上！我走头一个！","往前！排齐了再跑！"},
        {"跟着走！","跟紧，谁也别掉队！","跟上！别让我等！","一个跟一个，别挤！"},
        {"盾靠盾！","盾举起来！挡着脸！","靠过来！挨着我！","左边补上，还差一面盾！"},
        {"站住，别追！","别动，就站这儿！","谁也不许退！","原地站好！别追出去！"},
        {"散开！","散开点，别扎堆！","都离我远点，碍手！","隔开两步！"},
        {"绕过去！走侧面！","绕、绕过去！别撞上！","绕到后头，吓死他们！","从边上走，别踩着自己人！"},
        {"停！都住手！","停停停，别打了！","行，都先停手！","收手！听见没有，收手！"},
        {"还照刚才的来！","还来？行，照刚才的！","早该接着干了！","还照刚才那道令！"}
    };
    static final String EXPIRED="斥候：“他们夜里拔营走了，灶还是温的。追不上，先回吧。” 今日可再领军令";
    static String departure(int hero,String town){
        return hero<0||hero>=ROAD.length?"":RanksTalk.speak(Dominion.LORDS[hero],ROAD[hero].replace("{城}",town));
    }
    static String reminder(int count,boolean expedition){
        return "随军截击敌军 "+count+" 人，获胜可得 "+Career.DUTY_PAY+" 银"+
            (expedition?"。胜负均计远征 1 次，撤离不算。":"");
    }
    static String result(Campaign c,boolean won){return RanksTalk.camp(c,CAMP[won?0:1]);}

    public static String relay(int order,int comrade){
        if(order<Lineup.CHARGE||order>FieldOrders.RESUME)return "";
        return RELAY[order][comrade>=0&&comrade<3?comrade+1:0];
    }
    /** A fresh gate for each field officer, never shared between battles.
     * Neither a busy officer nor a call heard by nobody spends the cooldown. */
    public static final class Voice {
        private int next;
        public String call(int now,int order,int comrade,boolean free,boolean heard){
            if(now<next||!free||!heard)return "";
            String words=relay(order,comrade);
            if(!words.isEmpty())next=now+8*20;
            return words;
        }
    }
}
