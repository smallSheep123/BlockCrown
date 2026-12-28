package cn.blockcrown.sim;

/**
 * Locked strength of one accepted chapter encounter. The live field receives
 * a copy. A logout discards that copy and leaves the original ticket untouched.
 * The map command and the Minecraft field deliver the same receipt exactly once.
 */
public final class ChapterBattle {
    public static final int SNARE=222,REINS=712,WITNESS=722,CONVOY=1113,GRAIN=1223,
        IRON=1421,STORE=1633,SEAL=2034,OAK=2313;
    public static final int LEDGER=122,INK=123,INN=232,LOFT=423,KEYS=441,TIDE=521,
        TRACK=721,SHIP=1013,HART=1311,PRISONER=1322,BELLTOWER=1412;
    private record Rules(int own,int tenths,int low,int high,int rout,int side,
                         String title,String goal,String success,String defeat){}
    private static final Rules[] TABLE={
        new Rules(6,10,4,7,0,-1,"带路钱","捉活的：别让赛尔跑进林口","捆住赛尔，取得鹿道图","赛尔逃走，图仍到手，队伍负伤"),
        new Rules(10,12,6,12,60,-1,"空鞍","殿后：别让人碰到缰绳","找到牛道入口，获得财物","一日后可重试"),
        new Rules(8,12,6,10,70,-1,"替人赶牛","护住牧户，听他说完","听完四段证词","保留证词，三日后可重试"),
        new Rules(24,10,12,24,50,1,"过关价","砸断门闩，护送商车过关","至少两辆过关，按车领取酬金","没有酬金，商队留在关内"),
        new Rules(20,9,8,18,50,0,"冬粮","夺下粮车","夺下至少三辆，运到石泉村","失去粮车，回雾峡堡另选办法"),
        new Rules(24,10,10,24,60,1,"再铸","把铁车拖出山道","至少两辆离开，运回荒钟堡","保留已运出的铁料，余下另筹"),
        new Rules(24,10,14,24,60,4,"开门","突破外栏","打开仓门，处置存粮","仓门不开，存粮仍归玛蕾克"),
        new Rules(20,11,14,22,75,6,"还印","攻上长阶","取印，得抄本。琥珀关可能叛离","未能还印，不能重试"),
        new Rules(24,12,16,28,40,7,"不借的林子","打开林路","通过林口，省下两日","改走绕行或修路"),
        new Rules(0,0,1,1,0,-1,"夜里偷走原账","进入账房","携原账离开院子","被撞见改取抄本，逃往渡口"),
        new Rules(0,0,0,0,0,-1,"买通账房","领取渡账和口供","渡账与口供可供对证","账房可能改口"),
        new Rules(0,0,0,0,0,-1,"白桦驿","随苔雁走过三处旧迹","鹿道图成为副证","未走完可再来"),
        new Rules(0,0,4,4,0,-1,"夜访第九仓","摸清三垛粮，按原路离开","取得粮袋封条","保留已查到的证据，增加猜忌"),
        new Rules(0,0,0,0,0,-1,"九把钥匙","将第一把钥匙交到九户手中","赫娅离队，失去调粮权","未交完可再来"),
        new Rules(0,0,0,0,0,-1,"退潮查船","核对水痕，退潮时查探船舱","取得两处线索并及时返回","涨潮迟归将受伤两日，保留线索"),
        new Rules(0,0,3,5,0,-1,"循蹄印","天亮前循七段蹄印找到鞍布","查明姓名和死因","次日只得鞍布，死因待查"),
        new Rules(16,7,14,26,0,-1,"水手护航","守住商船一百八十秒或击退登船者","酬金归水手，抵欠饷","欠饷仍在，五日后可另择办法"),
        new Rules(0,0,0,0,0,-1,"林中客","追踪、背人、静步","银杉巡哨免查，可报乌尔夫之名","仍救回伤者，交情小升"),
        new Rules(12,11,6,14,0,-1,"亲自押送赛尔","保护赛尔，击退来敌或带他突围","将赛尔送往雾峡堡","赛尔被劫，伊蕾娜交情下降"),
        new Rules(0,0,3,3,0,-1,"夜访守夜人","避开巡卫，询问守夜人","得警钟线索","已得线索保留，斐里斯猜忌上升")
    };
    private static final int[] INDEX={SNARE,REINS,WITNESS,CONVOY,GRAIN,IRON,STORE,SEAL,OAK,
        LEDGER,INK,INN,LOFT,KEYS,TIDE,TRACK,SHIP,HART,PRISONER,BELLTOWER};
    public int code,own,foes,progress,stage,fallen,dead,extra,flags;
    public boolean alarm,breached,commanded;
    public int[] losses=new int[4];
    public ChapterBattle(){}
    public static int index(int code){
        for(int i=0;i<INDEX.length;i++)if(INDEX[i]==code)return i;
        return -1;
    }
    public static boolean known(int code){return index(code)>=0;}
    private Rules rules(){return TABLE[index(code)];}
    public int cap(){return rules().own;}
    /** Historical origin of the chapter. The active banner can change independently. */
    public int side(){return rules().side;}
    public int side(Campaign c){return c.compact.decrees.effective(side());}
    public int rout(){return rules().rout;}
    public int breakAt(){return rout()==0?Integer.MAX_VALUE:(foes*rout()+99)/100;}
    public String title(){return rules().title;}
    public String goal(){return rules().goal;}
    public String success(){return rules().success;}
    public String defeat(){return rules().defeat;}
    public boolean mayCommand(){return code==REINS||code==CONVOY||code==GRAIN||code==IRON||code==SHIP;}
    public boolean errand(){return ChapterTasks.field(code);}
    public boolean escort(){return code==SHIP||code==PRISONER;}
    public boolean peaceful(Campaign c){
        return code==CONVOY&&own>=24&&!c.domain.hostile(c.career.realm,side(c));
    }
    public boolean disloyal(Campaign c){return side()>=0&&side(c)==c.career.realm;}
    public static String blocked(Campaign c,int code){
        if(code==SEAL&&(StoryVariants.seal(c)||c.compact.decrees.effective(6)==Dominion.CROWN))return "国印已还";
        if(code==GRAIN&&!StoryVariants.fighting(c,0,2)||code==IRON&&!StoryVariants.fighting(c,1,3))
            return "两国已停战，另择他法";
        if(code==STORE&&c.fronts.ninth)return "第九仓已开";
        if(code==LOFT&&c.fronts.ninth)return "第九仓已经开过";
        boolean closed=switch(code){
            case CONVOY->lost(c,17,1)||gone(c,3);
            case GRAIN->lost(c,11,0);
            case IRON->lost(c,17,1)||gone(c,6)||c.war.nations[c.compact.decrees.effective(3)].ruler!=6;
            case STORE->lost(c,29,4)||gone(c,8);
            case SEAL->lost(c,37,6)||gone(c,12)||gone(c,13);
            case OAK->lost(c,43,7)||gone(c,15);
            default->false;
        };
        return closed?"局势已变，此路不通":"";
    }
    private static boolean lost(Campaign c,int site,int origin){
        return c.sites.get(site).faction!=c.compact.decrees.effective(origin);
    }
    static boolean gone(Campaign c,int hero){
        var lord=Dominion.lord(c,hero);
        int side=c.compact.decrees.effective(hero/2);
        // The former holder's field army is recalled on retirement. A personal
        // audience can still involve that person, but never a captive or exile.
        boolean retired=Council.KING[hero/2]==hero&&c.compact.detained(hero)==Compact.RETIRED;
        return lord==null||lord.faction!=side||c.domain.lands(c,side)==0||
            c.compact.absent(c,hero)&&!retired;
    }
    private int count(){
        Rules r=rules();
        int detachment=code==SHIP?own+20:own;
        return Math.max(r.low,Math.min(r.high,(detachment*r.tenths+5)/10))+(code==SNARE?1:0);
    }
    private int maximum(){
        return switch(code){case KEYS->9;case TRACK->7;case SHIP->180;default->4;};
    }
    static ChapterBattle create(Campaign c,int code,int witness){
        if(!known(code))return null;
        var ch=new ChapterBattle();ch.code=code;
        Rules r=ch.rules();
        ch.own=Math.min(r.own,c.count());
        ch.foes=ch.count();
        if(code==BELLTOWER)ch.progress=c.stories.tasks.guardQuestions();
        if(code==TIDE){ch.flags=c.stories.tasks.tideClues();ch.progress=Integer.bitCount(ch.flags);}
        if(code==TRACK)ch.foes=3+Math.floorMod(Terrain.hash(c.seed,c.day(),code),3);
        if(code==LOFT&&c.stories.tasks.doubled(c))ch.foes*=2;
        if(code==WITNESS)ch.progress=Math.max(0,Math.min(witness,3));
        return ch;
    }
    public ChapterBattle copy(){
        var n=new ChapterBattle();
        n.code=code;n.own=own;n.foes=foes;n.progress=progress;n.stage=stage;
        n.fallen=fallen;n.dead=dead;n.extra=extra;n.alarm=alarm;n.breached=breached;n.commanded=commanded;
        n.flags=flags;n.losses=losses.clone();
        return n;
    }
    /** The only rolls are made after committing the ticket. A preview does
     * not advance the campaign RNG, mobilise reserves or debit the roster. */
    void direct(Campaign c){
        if(!mayCommand()||commanded)return;
        int[] troops=ComradeLook.deployment(c,own);
        int strength=30+troops[0]*10+troops[1]*16+troops[2]*17+troops[3]*22;
        for(int arm=0;arm<4;arm++)strength+=3*c.company.equipped(c,arm,troops[arm]);
        if(code==SHIP)strength+=20*12;
        double ratio=strength*(.75+c.morale/200.)/(foes*(code==IRON?16.:13.));
        boolean parley=peaceful(c);
        int roll=c.next(100);
        boolean win=parley||roll<Math.max(4,Math.min(96,(ratio-.28)*78));
        boolean great=parley||win&&roll<Math.max(0,(ratio-.9)*50);
        commanded=true;alarm=!parley;
        breached=code==CONVOY;
        progress=!win?0:switch(code){
            case CONVOY,IRON->great?3:2;
            case GRAIN->great?4:3;
            default->1;
        };
        if(!parley){
            fallen=Math.min(foes,win?breakAt():Math.max(0,(int)(foes*Math.min(.45,ratio*.35))));
            for(int i=0;i<fallen;i++)losses[i%5==4?2:1]++;
        }
        int[] taken=new int[4];
        int[] deployed=new int[parley?0:java.util.Arrays.stream(troops).sum()],down=new int[deployed.length];
        int total=0,mask=0,used=0,loss=0;
        for(int arm=0;!parley&&arm<4;arm++)for(int seat=0;seat<troops[arm];seat++){
            var man=ComradeLook.slot(c,arm,seat);
            deployed[used++]=man.number();
            if(c.next(100)>=(win?18:54))continue;
            if(great&&((++total&1)!=0))continue;
            down[loss++]=man.number();
            int friend=man.member();
            if(friend>=0)mask|=1<<friend;
            taken[arm]++;
        }
        c.roster.field(deployed,java.util.Arrays.copyOf(down,loss),null);
        c.note(title()+"指挥结算（"+(great?"大胜":win?"胜利":"战败")+"）\n我方倒下 "+
            java.util.Arrays.stream(taken).sum()+" 人，敌军倒下 "+fallen+" 人。");
        int sailors=-1;
        if(code==SHIP){
            sailors=0;
            for(int i=0;i<20;i++)if(c.next(100)<(great?9:win?29:63))sailors++;
            c.note("随行水手折损 "+sailors+"/20 人。");
        }
        c.mission.settle(c,win?FieldMission.SUCCESS:FieldMission.FAILURE,progress,false,taken,mask,sailors,null);
    }
    public boolean valid(Campaign c,int speaker){
        if(!known(code)||code/100!=speaker||own<0||own>cap()||own>c.count()||
           progress<0||progress>maximum()||stage<0||stage>16||extra<0||extra>12||fallen<0||flags<0||flags>7||
           fallen>foes+(code==IRON?extra:0)||dead<0||dead>fallen||losses==null||losses.length!=4)return false;
        if(code==TRACK){if(foes<3||foes>5)return false;}
        else if(foes!=count()&&!(code==LOFT&&foes==8))return false;
        int n=0;
        for(int a:losses){if(a<0||a>40)return false;n+=a;}
        return n==fallen;
    }
}
