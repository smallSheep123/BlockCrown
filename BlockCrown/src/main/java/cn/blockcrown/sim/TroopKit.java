package cn.blockcrown.sim;

/** One source of truth for the real soldier, equipment preview and roster.
 * Displayed health is a maximum. Armour is the Minecraft armour attribute. */
public final class TroopKit {
    private TroopKit(){}
    private static final int[] HEALTH={18,23,17,24},ARMOUR={1,6,2,8},PAY={1,2,2,4};
    private static final int[][] HELM={{1,3,6,4},{2,3,6,4}},COAT={{1,2,1,3},{1,3,2,4}},
        BOOTS={{1,2,1,2},{1,2,2,3}},CLOAK={{0,0,0,2},{0,2,1,3}};
    private static final String[] TRAINING={"生手","熟手","老手"};
    private static final int MOURNING=0;
    private static final String[][] WORDS={
        {"还是按四个人的分量做的，一时改不过来。你多吃些吧。","他那个位置我来站。你别派新来的。","名册上那一页我没划。给家里的信，还没想好怎么写。"},
        {"伤好得差不多了，只是使不上劲，重活还得找个人搭把手。","疤在身前，可不在背上。谁问起来，你得给我作证。","好了。伤的不是写字那只手，算走运。"},
        {"听说如今连你用膳都要先让人试毒。我经手的东西，可没出过半点岔子。","我说跟你一个锅里吃过饭，他们不信。你过来让他们瞧瞧。","信里写了你的官名，家里人当是公文，没敢拆。"},
        {"人一多，灶上的事就顾不过来了。谁刚领过粮、谁还在岗上，我差点记混。","也给我一队人带带。不放心的话，先给两个。","十个名字我都写对了。你念一遍，念错了我告诉你。"},
        {"跟紧队伍，别走丢。开饭了我喊你。","下回让我站前头。站后面净看别人的后脑勺了。","你的名字在最后一行。我去看过了，那字写得真难看。"},
        {"天快黑了，先找个避风的地方歇脚。明天走哪条路，夜里再商量。","去投军吧。光这么赶路，谁知道咱们是谁？","信的开头还空着。咱们到底去哪儿？我好写上。"}
    };
    private static final String[] HOMECOMING={"井水还是苦的。我一口气喝了两碗，你也来点？","村口那帮小子问我立过什么功。你去说两句，往大了说。","都到家门口了，那封信还差一句。你说我还寄不寄？"};
    private static final String[] CROWN={"宫里的规矩太繁琐，菜端到跟前都凉了。想吃口热乎的，尽管告诉我。","满殿的人齐声喊陛下，我差点也跟着跪下去。一时真没转过弯来。","家信里我还是写你的名字。写‘陛下’，他们当我胡说。"};
    private static final String[] HUNGRY={
        "粮快没了。今晚先给伤号盛，你那碗稀，别嫌。","饿着我也能站前头。就是别让我站太久。","信上原来写‘吃得好’，我改成‘吃过了’。这样不算撒谎。"
    };
    private static final String[][] PROMOTION={
        {"这盾沉是沉了点，拿在手里却踏实。能挡住箭就行，我不挑。","这回总算排在前排了。你放心，阵脚我替你守住。","木盾背面刻了我自己的记号，哪怕混战丢了，也认得回来。"},
        {"一袋箭就这么几支？那我瞄准了再放。","站后头放箭也算本事吧？射中了，你可得说是我射的。","拉完弓手直抖，字都写歪了。我歇会儿再写。"},
        {"这匹战马吃得可不少，草料得单算一份，别和人的口粮混在一块儿。","头一回骑这么高的战马，心里还真有点打鼓。你帮我牵稳缰绳，容我先适应适应。","马背上没法写字，写出来自己都认不得。晚上再补。"}
    };
    private static final String[][] ROLL={
        {"吴大槐那份面包还在我这儿。谁都不好意思吃，怎么办？","下回点到我，我自己答。你可别抢着替我应。","你应得太快了。我刚想说，名册不是这么记的。"},
        {"他的碗我洗了，还搁在外头。我不知道该收哪儿。","死在沟里，连个看见的人都没有。我可不要那样。","他那个村名是我写的。我描了两遍，怕信送错地方。"},
        {"十二银够买好几袋面粉了。我不是说不该给，只是心里替他算了笔账。","要是我哪天也折在阵上，你也会把这份抚恤送到我家里吗？","那笔抚恤我另起了一行，字写大了点。不算写错。"}
    };
    private static final int[] WISH={3,1,2};
    private static final String[] REASON={
        "我想当骑兵。有匹马驮着行囊和干粮，赶路能省下不少力气。","当然是步兵，站最前头的那种。这还用问？","射手吧。离得远，看得清楚，回来也好写信。"
    };
    private static final String[][] SOLDIER={
        {"能站稳了，就是阴天还酸。别跟医官说。","医帐里整夜有人喊，没法睡。我宁可回来听打呼噜。"},
        {"守城守惯了，一出门脚就起泡。过几天就好。","以前守城，夜里好歹有个屋檐。咱们今晚睡哪儿？"},
        {"先说好，我没打过仗。站哪儿你告诉我，别让我猜。","我头一回走这么远。家在哪个方向来着？"},
        {"手还抖呢，水囊塞子都拔不出来。你帮我一把。","打完了？真打完了？那我坐会儿，先别叫我。"},
        {"新来的老问我怎么活下来的。我哪知道，跑得快吧。","别把我排最前头，也别排最后。中间就挺好。"},
        {"现在听见号声，我知道该往哪边去了。头一回我跑反了。","鞋底我垫了两层。你那双也该补了，要不要皮子？"},
        {"旁边那个人叫什么？我问过一回，忘了，不好意思再问。","饷钱我都先攒着，还没想好要寄回家里，还是留着以后置点田产。"}
    };
    public static int wish(Roster.Man m){
        return m!=null&&m.status==Roster.READY&&m.role==0&&m.member>=0&&m.member<WISH.length?WISH[m.member]:-1;
    }
    public static String wishTalk(Roster.Man m){return wish(m)<0?"":REASON[m.member];}

    private static boolean recent(int today,int date,int days){
        return date>0&&date<=today&&today-date<days;
    }
    private static boolean recovered(int today,Roster.Man m){
        int date=m.lastRecovery;
        // Old books recorded every kind of return together. Only reuse the
        // last date if every documented return was accounted for by a wound.
        if(date==0&&m.wounds>0&&m.wounds==m.returns&&m.lastWound>0&&m.lastWound<=m.lastReturn)
            date=m.lastReturn;
        return recent(today,date,7);
    }
    private static String ordinary(int today,Roster.Man m){
        int line;
        if(recovered(today,m))line=0;
        else if(m.joined>0&&m.fights==0){
            // The field ledger tracks fights under this banner only. A new
            // name may already have served elsewhere, and a retiree's
            // return does not prove that they served on a wall.
            boolean transferred=m.fromWatch()||m.returns>m.wounds+(m.rejoined()>0?1:0);
            boolean novice=m.rejoined()==0&&m.newLevy();
            line=transferred?1:novice?2:6;
        }
        else if(m.fights>0&&recent(today,m.lastBattle,2))line=3;
        else line=switch(grade(m.fights)){case 2->4;case 1->5;default->6;};
        return SOLDIER[line][m.id&1];
    }
    /** B, roadside subtitles and the body controller share this event row.
     * Do not infer grief from a keyword. The same event can be phrased
     * without mentioning death, and its wording can change with the script. */
    public static boolean mourningLine(String words){
        if(words==null||words.isBlank())return false;
        for(String reply:WORDS[MOURNING])if(reply.equals(words))return true;
        return false;
    }
    public static String talk(Campaign c,Roster.Man m){
        if(m==null||m.status!=Roster.READY)return "";
        int today=c.day(),id=m.member;
        if(id<0)return ordinary(today,m);
        if(!ComradeLook.present(c,id))return "";
        for(int i=0;i<ComradeLook.COUNT;i++)if(i!=id&&c.roll.status(i)==Cohort.DEAD){
            Roster.Man peer=c.roster.get(c,i+1);
            if(peer!=null&&recent(today,peer.left,14))return WORDS[MOURNING][id];
        }
        if(recovered(today,m))return WORDS[1][id];
        if(c.foodDays()<2)return id==0&&c.company.injured(c)==0?"粮快没了。今晚的粥稀，你别嫌。":HUNGRY[id];
        if(m.role>0&&m.role<=PROMOTION.length&&recent(today,m.promoted,7))return PROMOTION[m.role-1][id];
        int rank=c.career.rank,answer=c.roll.rollDecision();
        if(rank>=2&&Tales.safeHome(c,0))return HOMECOMING[id];
        if(rank==7)return id==0&&c.compact.decrees.seat(c)<0?"宫城虽然丢了，但咱们带的干粮和炊具还都在。先过来喘口气，喝口热的。":CROWN[id];
        if(rank==1&&answer>0&&answer<=ROLL.length)return ROLL[answer-1][id];
        if(id==2&&rank>=3&&rank<5&&c.count()!=10)return WORDS[2][id];
        if(id==1&&rank>=3&&rank<5){
            var lead=c.lineup.leading(c,Lineup.group(m.role));
            if(lead!=null&&lead.id==m.id)return WORDS[2][id];
        }
        return WORDS[rank>=5?2:rank>=3?3:rank>0?4:5][id];
    }
    /** Previous callers passed a lifetime wound count, not the recovery date. */
    public static String talk(Campaign c,int id,int wounds){
        return id>=0&&id<ComradeLook.COUNT?talk(c,c.roster.get(c,id+1)):"";
    }
    public static int grade(int fights){return fights>=10?2:fights>=3?1:0;}
    public static String training(int fights){return TRAINING[grade(fights)];}
    public static int health(int role,boolean issued,int fights){
        return HEALTH[role]+(issued?role==3?4:2:0)+grade(fights);
    }
    public static int armour(int role,boolean issued){return ARMOUR[role]+(issued?3:0);}
    public static int pay(int role,boolean issued){return PAY[role]+(issued?1:0);}
    private static final double[] MARCH={1,1.6,1.65,2.2},GARRISON={1,1.45,1.85,1.45};
    public static final double UPGRADE=.34;
    public static final int HORSE_LOAD=6;
    public static double command(int role,boolean issued){return MARCH[role]+(issued?UPGRADE:0);}
    public static double garrison(int role){return GARRISON[role];}
    public static final int BOW_NEAR=3;
    public static int bowRange(boolean wall){return wall?37:26;}
    public static double aimError(boolean issued){return issued?.021:.031;}
    public static double pace(int role){return role==1?.249:.268;}
    public static double footAttack(int role){return role==0?.7:1;}
    public static float charge(boolean issued){return issued?11.5f:9.5f;}
    public static double arrow(boolean issued,boolean wall){return (wall?1.85:2.18)+(issued?.44:0);}
    public static int helm(int role,boolean issued){return HELM[issued?1:0][role];}
    public static int coat(int role,boolean issued){return COAT[issued?1:0][role];}
    public static int boots(int role,boolean issued){return BOOTS[issued?1:0][role];}
    public static int cloak(int role,boolean issued){return CLOAK[issued?1:0][role];}
    public static String head(int role,boolean issued,int face){
        if(role!=0||issued)return head(role,issued);
        return switch(Math.floorMod(face,3)){case 0->"护耳棉帽";case 1->"宽檐草帽";default->"垂肩兜帽";};
    }
    public static String head(int role,boolean issued){
        int id=helm(role,issued);return id==6?"射手兜帽":Wardrobe.PIECES[0][id];
    }
    public static String body(int role,boolean issued){return Wardrobe.PIECES[1][coat(role,issued)];}
    public static String feet(int role,boolean issued){return Wardrobe.PIECES[2][boots(role,issued)];}
    public static String wrap(int role,boolean issued){
        int id=cloak(role,issued);
        return role==2&&id==1?"猎人披肩":Wardrobe.PIECES[3][id];
    }
    public static String weapon(int role,boolean issued){
        return switch(role){
            case 1->"铁剑和盾";
            case 2->issued?"强弓和箭囊":"弓和箭囊";
            case 3->"骑枪和战马";
            default->issued?"石剑和盾":"木剑和盾";
        };
    }
}
