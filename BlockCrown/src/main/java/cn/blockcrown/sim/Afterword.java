package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;

/** A single dated ending. Reading it, including after a reload, never takes a new
 * census of a changing world. Only the three officer decisions have side effects. */
public final class Afterword {
    public static final int ID=680;
    public static final int ONE=1,TRUE=2,GOLD=3,NEW=4,BROKEN=5;
    public static final int CROWNED=1,SWORD=2,OUTSIDE=3,ROLL=4;
    private static final int WORLD=1,FORK=2,OFFICE=3,PERSON=4,CALL=5,ARCHIVE=6;
    private static final int NEXT=1,OFFICER=2,FRIENDS=3,SWEAR=4,RESIGN=5,LEAD=6,REVIEW=7;
    private static final String[] END={"","一冠","真约","金穗","新约","碎约"};
    private static final String[] CODA={"","戴冠之人","执剑之臣","账外之人","名册中人"};
    private static final String[] COHORT=Cohort.NAME;
    private static final String[] ALIVE={"到。饭也好了，先吃吧。","到！姓石，别念错了！","到。这一页写满了，等我翻个面。"};
    private static final String[] HURT={"在伤兵营呢。先给我留一碗。","在伤兵营！还活着呢！","在伤兵营。不碍事，左手也能写。"};
    private static final String[] RELIC={"木勺还搁在空碗边上。","那支断矛靠在队尾。","那封家书只写了一半，后头空着。"};
    private static final String[] RETURNED={"木勺早送回青禾村了。","断矛早送回青禾村了。","那半封家书早送回青禾村了。"};
    private static final String[][] PARTNERS={
        {"桑禾。没有人应。针还别在你袖口上，线头也没剪。","桑禾。“到。十七个名字都绣完了，线头我也收好了。”"},
        {"老温。没有人应。渡口拴着条空船，绳结是他的打法。","老温。“到。船靠岸了，这回一个也没落下。”"},
        {"苔雁。没有人应。雪地上有一行脚印，歪歪扭扭的，像是故意不走直。","苔雁。“到。我站远点，鹿也来了，怕人。”"},
        {"布岑。没有人应。远处敲了一下钟，不知道是谁敲的。","布岑。“到！”钟先响的，他后答的，嗓门比钟还大。"},
        {"赫娅。没有人应。钥匙串上少了一把，也没人去催她还。","赫娅。“到。九把钥匙都在各家手里，我刚问过，一把不少。”"},
        {"弥罗。码头上倒有人应了一声，说的是外乡话。","弥罗。“到。这句总不用我译了吧。”"},
        {"泽娜。没有人应。井里映着颗星，水桶一放下去就散了。","泽娜。“到。今晚不算星星了，歇一晚。”"},
        {"乌岱。没有人应。马铃响了一声，往草深的地方去了。","乌岱。“到。旧马鞍换了新铜扣，你快来看看。”"}
    };

    private int world,epilogue,phase,choice,sealed,echo,winner=-1,realm=-1,rank;
    private boolean pen,iron,golden,many,merciful,ghost,alias;
    private String dynasty="",player="";
    private int joined,answered,returned;
    // 0 in an earlier, already closed book means there was no household entry.
    // Keep only the person and whereabouts on the day the book was closed.
    private int family,apart,children,childAge;
    private int childEnding,sealName;
    private boolean childrenAway;
    private ChildCoda[] personal;
    private String cityAtSeal="",marchedTo="",marchedWith="";
    // The old two bitsets remain the stored source for legacy endings. A zero
    // variant means the original line, even if the companion later changes.
    private static final int SEARCH=1,ANVIL=2,SPEARS=4,SCALES=8,OAR=16,BOAT=32;
    private int variants;
    private int[] cohort=new int[3],autonomy=new int[9];
    private static final class Loss {
        String name,city="";
        int site,together;
        boolean nearby;
    }
    private ArrayList<Loss> losses=new ArrayList<>();

    public int world(){return world;}
    public int epilogue(){return epilogue;}
    public int sealedWeek(){return sealed;}
    public boolean attention(){return phase>=WORLD&&phase<ARCHIVE;}
    private static boolean name(String s){
        return s!=null&&!s.isBlank()&&s.length()<=32&&s.indexOf('\n')<0&&s.indexOf('\r')<0;
    }
    /** A named loss is supplied by a battle record, never inferred from missing
     * troops, a ransom, a vanished field army or a retired companion. Ties preserve order. */
    public void fallen(String person,int site,int together){
        recordLoss(person,site,together,false);
    }
    public void fieldLoss(String person,int near,int together){
        recordLoss(person,near,together,true);
    }
    private void recordLoss(String person,int site,int together,boolean nearby){
        if(world!=0||!name(person)||site<0||site>=48||together<0)return;
        for(String peer:COHORT)if(peer.equals(person))return;
        for(int i=0;i<8;i++)if(Stories.name(i).equals(person))return;
        int at=0;
        for(Loss lost:losses){
            if(lost.name.equals(person))return;
            if(lost.together>=together)at++;
        }
        if(at>=5)return;
        Loss loss=new Loss();loss.name=person;loss.site=site;loss.together=together;loss.nearby=nearby;
        losses.add(at,loss);
        if(losses.size()>5)losses.remove(5);
    }

    private static int controlled(Campaign c,int side){
        int count=0;
        for(int i=0;i<c.sites.size();i++)
            if(c.sites.get(i).faction==side&&!c.compact.decrees.autonomous(i))count++;
        return count;
    }
    private static int united(Campaign c){
        for(int side=0;side<=CROWN;side++){
            if(controlled(c,side)<32)continue;
            int capitals=0;
            for(int site:CAPITAL)if(c.sites.get(site).faction==side&&!c.compact.decrees.autonomous(site))capitals++;
            if(capitals>=5)return side;
        }
        return -1;
    }
    private static int wars(Campaign c){
        int result=0;
        for(int a=0;a<CROWN;a++)for(int b=a+1;b<=CROWN;b++)
            if(c.domain.hostile(a,b))result++;
        return result;
    }
    /** A regional armistice is not a signature. A siege completed earlier in
     * the signing week can already meet the higher-priority unification condition. */
    public void signed(Campaign c,boolean truePact,boolean chairedByPlayer,int votes){
        if(world!=0||votes<5||votes>9)return;
        int king=united(c);
        if(king>=0){seal(c,ONE,king);return;}
        boolean proof=truePact&&c.compact.copies==255&&c.compact.discarded()==0&&c.compact.publicCount()>=3;
        golden=chairedByPlayer&&c.career.rank==7&&c.compact.decrees.recognized()>=5;
        seal(c,proof?TRUE:golden?GOLD:NEW,-1);
    }
    public void week(Campaign c){
        int now=WarCouncil.week(c);
        if(world==0){
            int king=united(c);
            if(king>=0)seal(c,ONE,king);
            else if(now>=64&&c.compact.congress.assembly.failures>=2&&wars(c)>=3)seal(c,BROKEN,-1);
            else if(now==64&&!pen){
                pen=true;
                Folio.reply(c,-1,-1,"第六十四周","第六十四周过完了。史官没有停笔，只是换了支新的。");
            }
        }else if(now>echo&&(now-sealed)%8==0&&(iron||world==BROKEN)){
            echo=now;
            if(iron)revolt(c);else fracture(c);
        }
    }
    private void seal(Campaign c,int result,int king){
        world=result;winner=king;sealed=echo=WarCouncil.week(c);
        phase=WORLD;realm=c.career.realm;rank=c.career.rank;
        player=name(c.playerName)?c.playerName:"旅人";
        marchedTo=CampaignCouncil.of(c).rememberedCity();
        marchedWith=CampaignCouncil.of(c).rememberedChief();
        var home=c.household;
        if(home!=null&&home.married()){
            family=1+home.partner();
            apart=home.held>=0?2:home.separated>0?1:home.homecoming>=0?3:0;
            if(apart!=0){
                int site=home.place(c,family-1);
                cityAtSeal=Household.site(site)?c.sites.get(site).name:"下落不明";
            }
        }
        if(home!=null&&home.issue>0){
            children=home.issue;
            childAge=FamilyGrowth.years(c,home,FamilyGrowth.byAge(home,0));
            childrenAway=family==0||apart!=0;
            for(int i=0;i<children;i++)if(home.mother[i]!=family-1)childrenAway=true;
            // A second or adopted child can hold the seal. Take the name now.
            // A later reversal or an absent spouse cannot revoke that history.
            int keeper=home.growth.keeper;
            if(keeper>=0&&keeper<children){
                childEnding=3;
                sealName=home.growth.frozenAddress(home,keeper);
            }else if(!childrenAway)childEnding=childAge>=16?2:childAge>=12?1:0;
            if(ChildCoda.needed(c,home,childrenAway))personal=ChildCoda.capture(c,home,childEnding==3?keeper:-1);
        }
        dynasty=c.compact.decrees.name();
        if(!name(dynasty))dynasty=nation(CROWN);
        merciful=c.compact.care>=c.compact.profit;
        int offered=c.compact.stones(c,1,true),seized=c.compact.stones(c,2,true);
        iron=ownCrown()&&seized>offered;
        many=golden&&offered>=10&&10*offered>=7*(offered+seized);
        boolean officer=rank==5||rank==6;
        for(int i=0;i<8;i++){
            if(c.tales.with(i)||c.stories.ever(i))joined|=1<<i;
            if(c.stories.completed(i))answered|=1<<i;
        }
        if(Compact.has(answered,0)&&c.stories.searching(0))variants|=SEARCH;
        if(Compact.has(answered,3))variants|=switch(c.stories.choice(3,4)){
            case 2->ANVIL;case 3->SPEARS;default->0;
        };
        if(Compact.has(answered,4)&&c.stories.choice(4,4)==2)variants|=SCALES;
        variants|=switch(c.relations.oar.seal()){case 1->OAR;case 2->BOAT;default->0;};
        boolean outside=Integer.bitCount(answered)>=5;
        epilogue=rank==7?CROWNED:officer?(outside?0:SWORD):outside?OUTSIDE:ROLL;
        for(int i=0;i<3;i++){
            cohort[i]=c.roll.status(i);
            if(cohort[i]==Cohort.DEAD&&c.roll.cohort.keepsake[i]==3)returned|=1<<i;
        }

        for(Loss lost:losses)lost.city=Folio.site(c,lost.site);
        ghost=c.roll.ghost();alias=c.roll.falseName();
        if(world==ONE&&!iron){
            for(int a=0;a<CROWN;a++)for(int b=a+1;b<=CROWN;b++)
                if(c.domain.hostile(a,b)||c.war.suspended(a,b))c.war.peace(c,a,b,1);
        }
        Folio.reply(c,faction(),-1,title(),opening());
    }
    private boolean ownCrown(){return world==ONE&&rank==7&&winner==realm;}
    private int faction(){return world==ONE?winner:world==GOLD?realm:-1;}
    private boolean restored(){return !dynasty.equals(nation(CROWN))&&!dynasty.equals("金穗");}
    private String country(int side){return side==CROWN?dynasty:nation(side);}
    private String goldenTitle(){
        if(restored())return dynasty+"之冠"+(many?"（众石之冠）":"");
        return many?"众石之冠":END[GOLD];
    }
    public String title(){return iron?"铁冠":world==GOLD?goldenTitle():END[world];}
    private static boolean capital(Campaign c,int site){
        for(int original:CAPITAL)if(original==site)return true;
        return c.career.rank==7&&c.compact.decrees.seat(c)==site;
    }
    private void revolt(Campaign c){
        int lowest=-1,limit=30;
        for(int i=0;i<c.sites.size();i++){
            if(c.sites.get(i).faction!=winner||c.compact.decrees.autonomous(i))continue;
            int value=c.war.loyalty(i);
            if(value<limit){lowest=i;limit=value;}
        }
        if(lowest<0)return;
        int lawful=c.compact.congress.legal(lowest);
        if(lawful!=winner){
            c.war.cede(c,lowest,lawful);
            c.compact.decrees.occupied(lowest);
            c.compact.decrees.defeat(c,lowest);
        }
        else c.compact.decrees.autonomy(c,lowest);
        Folio.reply(c,winner,lowest,"铁冠",Folio.site(c,lowest)+"又关上了门。墙上原先放冠石的地方还空着。");
    }
    private void fracture(Campaign c){
        for(int side=0;side<=CROWN;side++){
            if(autonomy[side]>=3)continue;
            int lowest=-1,limit=35,remaining=0,free=0;
            for(int i=0;i<c.sites.size();i++){
                if(c.sites.get(i).faction!=side)continue;
                if(c.compact.decrees.autonomous(i)){free++;continue;}
                remaining++;
                if(capital(c,i))continue;
                int value=c.war.loyalty(i);
                if(value<limit){lowest=i;limit=value;}
            }
            if(lowest<0||remaining<=1||free>=3)continue;
            c.compact.decrees.autonomy(c,lowest);autonomy[side]++;
            c.compact.news(c,side,lowest,"碎约",Folio.site(c,lowest)+"摘下"+country(side)+"的旗，换上一块白布。上头写什么，还没商量好。");
        }
    }

    private String opening(){
        return switch(world){
            case ONE->"最后一座城开门那天，"+country(winner)+"的旗都不够挂了。";
            case TRUE->"八份抄本在桌上摆成一排。哪一句改过，都当场念了出来。";
            case GOLD->"第九把椅子是临时搬来的。你坐下以后，没有人再把它搬走。";
            case NEW->"新约签了。有几句话没写进去，大家都知道，谁也没提。";
            case BROKEN->"八份粮约都还在，只是每一份都给烧掉了一角。";
            default->"";
        };
    }
    private void goldLines(Folio f){
        f.line("第九把椅子是临时搬来的。你坐下以后，没有人再把它搬走。")
         .line("公仓门口挂着一束麦穗。旧的干了，就有人换上新的。")
         .line((restored()?dynasty+"重入史册":"金穗入了史册")+"。史官问你怎么写，你说照实写。");
        if(many)f.line("各处送来的石头拼成了一顶冠。样子不太圆，戴着倒不硌人。");
        f.line(many?"“哪块石头打哪儿来，都有人认得。大半是人家自己送来的。”":"“五个国家念了你的国名。有一个念错了，又重念了一遍。”");
    }
    private void worldLines(Folio f){
        if(world==GOLD){goldLines(f);return;}
        f.line(opening());
        switch(world){
            case ONE->{
                f.line(!ownCrown()?"八国归到了一顶冠下面。路上的关卡少了，能听见的口音也少了几种。":
                    merciful?"你戴上了新冠，各地的炉灶一处也没动。到了晚上，家家照常生火。":"各地的账本都送到了你桌上。每一本，你都算得很清楚。");
                if(iron)f.line("冠做好了，上头镶着许多石头，摸着没有一块是温的。");
                f.line(iron?"“石头一块也没少。来看的人可不多。”":"“八种旗布缝成了一面。翻到背面，针脚都看得见。”");
            }
            case TRUE->f.line("没人提要砍谁的头。大家先问的是，仓里还有多少粮。")
                .line("这一回，八份都从头到尾念了一遍。")
                .line("“八份抄本放在一块儿，句句对得上。二十年了，这还是头一回。”");
            case NEW->f.line("士兵们陆续回了家。有一个进门就撞了头，直说门框矮了，家里人笑他，是你长高了。")
                .line("新约定了六十四周的和平。有人嫌短，也有人当天就去种树了。")
                .line("“谁都不满意。那这回多半是真谈过了。”");
            case BROKEN->f.line("城里关了门，村里也关了门。后来，连水井边上都插了旗。")
                .line("没有人出来说天下散了。只是出门问路的人，一天比一天少。")
                .line("“会场拆了，木料都拉去修城墙了。”");
        }
    }
    private String swordLine(){
        return world==BROKEN?"仗还在打，军旗还立着。你的君主来问，还能守多久。":"仗打完了，军旗还立着。你的君主来问，接下来怎么办。";
    }
    private String caller(){
        for(int peer:new int[]{2,1,0})if(cohort[peer]==0)return COHORT[peer];
        return "文书";
    }
    private void personalLines(Folio f){
        switch(epilogue){
            case CROWNED->{
                if(world==TRUE&&golden){f.line("《"+goldenTitle()+"》");goldLines(f);}
                f.line("你当过新兵，记得营门有多矮。如今头上多了顶冠，进门还是得低头。");
                if(world==TRUE)f.line("你把自己的名字签在最后，纸上剩的地方刚好够。");
                if(world==BROKEN)f.line("冠还在你头上。城里没剩几盏灯了，你叫人夜里都看着，别让它们灭了。");
                f.line(caller()+"：“陛下，该点名了。”").line("你：“别叫陛下，叫名字。”");
            }
            case SWORD->{
                f.line(swordLine());
                switch(choice){
                    case SWEAR->f.line("你把剑挂回墙上，比从前挂得低些，伸手就够得着。")
                        .line("君主：“这回的军令，写你的名字。”");
                    case RESIGN->f.line("你交回官印，出了城。守卫还是照旧向你行了礼。")
                        .line("士兵：“将军，那明天谁来点名？”").line("你：“你来。”");
                    case LEAD->f.line("军旗交到了你手里。王座那边，半天没人说话。")
                        .line("将领：“印在这儿，人也都在这儿。您发话吧。”");
                }
            }
            case OUTSIDE->f.line("你回到最初的村庄。桌上有本新名册，封皮还没装上。")
                .line("伙伴们围过来，你一句我一句，把漏掉的名字都补上了。")
                .line("写到最后还空着一行，有人把笔塞给了你。")
                .line("募兵官：“叫什么名字？”").line("你：“先写他们的。”");
            case ROLL->{
                if(!marchedTo.isEmpty())f.line(CampaignVoices.RECORD[world==ONE||world==BROKEN?1:0]
                    .replace("{城}",marchedTo).replace("{将}",marchedWith));
                else f.line(world==ONE||world==BROKEN?"书吏念到一场仗。你站在人群里听着，想起那天下着雨，书吏没有提。":
                    "会场里念到一场仗。你在门外听着，想起那天下着雨，里头没有人提。");
                List<String> dead=new ArrayList<>();
                for(int i=0;i<3;i++)if(cohort[i]==4)dead.add(COHORT[i]);
                if(!dead.isEmpty())f.line("名册上有"+String.join("、",dead)+"。书吏念得很快，你自己又小声念了一遍。");
                f.line("没有人认出你。你戴好帽子，又上了路。").line("点名官念到了你的名字。你答：“到。”");
            }
        }
        if(family!=0){
            String label=Household.name(family-1);
            if(apart==0)f.line(FamilyGrowth.word("chapterTitle").replace("{名}",label)).line(FamilyWords.get(family-1,"ending"));
            else f.line(label+(apart==2?"被扣留在":apart==3?"已返乡，现居":"已分居，现居")+cityAtSeal);
        }
        if(childEnding==3){
            String name=FamilyGrowth.savedName(sealName);
            f.line(BookRows.line(FamilyGrowth.word("sitting"),name));
            String sentence=FamilyWords.get(8,"sealend").replace("{孩}",name);
            if(!sentence.isBlank())f.line(sentence);
        }
        if(personal!=null){
            for(var one:personal)f.line(one.say());
        }else if(children>0&&childEnding!=3){
            // Use only sealed facts. An absent second household does not
            // establish that the other child is also away. The younger
            // child's age, location, gender and given name were never saved.
            String key=childrenAway?(children==1?"awayEnding":"mixedEnding"):
                children==1?"homeEnding":"twoEnding";
            int age=childAge>=16?4:childAge>=12?3:childAge>=6?2:childAge>=1?1:0;
            f.line(FamilyGrowth.word(key+age));
        }
    }
    /** 跨线裁定 §3 / 八位伙伴 §3. Read only what was sealed at roll call. */
    private String companionLine(int id){
        if(id==0&&(variants&SEARCH)!=0)return "桑禾。“到。十七件军衣还剩一件，得等人回来穿。”";
        if(id==3&&(variants&ANVIL)!=0)return "布岑。没有人应，只听见铁砧响了一下。";
        if(id==3&&(variants&SPEARS)!=0)return "布岑。“到！”三支矛头给风吹得叮当乱碰，他听着，没有伸手去扶。";
        if(id==4&&(variants&SCALES)!=0)return "赫娅。“到。秤先空着，等你们把碗排好了再说。”";
        return PARTNERS[id][Compact.has(answered,id)?1:0];
    }
    private void rollLines(Folio f){
        boolean scribe=cohort[0]==4&&cohort[1]==4&&cohort[2]==4;
        if(scribe)f.line("文书点名");
        for(int i=0;i<3;i++){
            String call=COHORT[i]+"。";
            f.line(call+switch(cohort[i]){
                case 0->"“"+ALIVE[i]+"”";
                case 1->"“"+HURT[i]+"”";
                case 2->"没有人应。旁边有人说：“还在敌营呢。”";
                case 3->"没有人应。旁边有人说：“回家去了。”";
                default->"没有人应。大家还是照平时那样等了一会儿。"+(Compact.has(returned,i)?RETURNED[i]:RELIC[i]);
            });
        }
        if(cohort[0]==0&&cohort[1]==0&&cohort[2]==0)f.line("三个人的声音，都比从前老了些。");
        for(int i=0;i<8;i++)if(Compact.has(joined,i))f.line(companionLine(i));
        if((variants&(OAR|BOAT))!=0)f.line(LandingWords.ROLL[(variants&OAR)==0?1:0]);
        for(Loss loss:losses)
            f.line(loss.name+"，"+loss.city+(loss.nearby?"附近":"")+"一战阵亡。名册上写着，也还有人记得。");
        if(ghost)f.line("吴大槐。没有人应。“这回，没人替吴大槐答到了。”");
        if(family!=0&&apart==0)f.line(FamilyWords.get(family-1,"roll"));
        if(alias)f.line("“韩二顺。”").line("……");
        f.line("最后念到"+player+"。——到。").line((scribe?"文书：":"")+"“念完了。还有谁没写上吗？”");
    }

    private String heading(){
        return switch(phase){
            case WORLD->"世界结局";
            case FORK,OFFICE->"主角抉择";
            case PERSON->"主角尾声";
            case CALL->"最后点名";
            default->"重读";
        };
    }
    public void list(Campaign c,List<Entry> out){
        if(world==0)return;
        Entry item=new Entry(ID,"结局《"+title()+"》",heading(),faction(),attention());
        if(attention())out.add(0,item);else out.add(item);
    }
    private int ruler(Campaign c){
        if(realm<0||realm>=CROWN||controlled(c,realm)==0)return -1;
        int hero=c.war.nations[realm].ruler;
        if(hero<0||hero>=LORDS.length||c.compact.absent(c,hero))return -1;
        var p=lord(c,hero);
        return p!=null&&p.faction==realm?hero:-1;
    }
    private boolean inOffice(Campaign c){
        return realm>=0&&realm<=CROWN&&c.career.realm==realm&&(c.career.rank==5||c.career.rank==6);
    }
    public Sheet page(Campaign c,int id){
        if(id!=ID||world==0)return null;
        int lord=phase==OFFICE?ruler(c):-1;
        // Bind the officer's signature to the current ruler as well as the page.
        int revision=phase*64+(lord+1)*2+(inOffice(c)?1:0);
        String date="第 "+sealed+ " 周  ";
        String subject=switch(phase){
            case FORK->"主角尾声";
            case OFFICE,PERSON->CODA[epilogue];
            case CALL->"最后点名";
            default->title();
        };
        int side=phase==OFFICE||phase==PERSON?realm:faction();
        String view=phase==OFFICE&&!inOffice(c)||choice==REVIEW?"（原军职已卸任，回看）":"";
        Folio f=new Folio(ID,revision,subject,date+(phase==WORLD?heading():title())+view,-1,side,-1);
        switch(phase){
            case WORLD->{
                worldLines(f);
                f.add(NEXT,"主角尾声",epilogue==0?"在「执剑之臣」和「账外之人」中选择":CODA[epilogue]);
            }
            case FORK->f.line(swordLine()).line("你回到最初的村庄。桌上有本新名册，封皮还没装上。")
                .add(OFFICER,"执剑之臣",inOffice(c)?"以将军或封臣身份决定去留":"回看封存时的军职")
                .add(FRIENDS,"账外之人","五名伙伴完成第四章");
            case OFFICE->{
                f.line(swordLine());
                if(!inOffice(c)){
                    f.add(REVIEW,"主角尾声","仅回看，不改变现职、交情或国政。");
                    break;
                }
                if(lord>=0)f.add(SWEAR,"继续效忠","与"+LORDS[lord]+"的交情增加 3 点");
                f.add(RESIGN,"辞去官职","成为自由民，保留声望。")
                 .add(LEAD,"接管军权","离心增加 30 点，王权减少 20 点。不会直接称王。");
            }
            case PERSON->{personalLines(f);f.add(NEXT,"最后点名","依次点到同期、伙伴、阵亡者、"+(family>0&&apart==0?Household.name(family-1)+"、":"")+"主角");}
            case CALL->{rollLines(f);f.add(NEXT,"继续上路","结局与名册可重读");}
            case ARCHIVE->{
                worldLines(f);
                f.line("主角尾声《"+CODA[epilogue]+"》");personalLines(f);
                f.line("最后点名");rollLines(f);
            }
        }
        return f.sheet();
    }
    private void resign(Campaign c){
        // A historical choice must not dismiss a newly earned commission in another army.
        if(!inOffice(c))return;
        Career job=c.career;
        if(c.resumeCompany>=0)c.clearRoute();
        c.roll.left(c,job.realm,false);c.halt();job.detach();job.rank=0;job.realm=FREE;
        job.cooldown=c.time+Campaign.PER_DAY;
        job.patron=job.grant=job.yearOfSeal=-1;c.gear.color=CROWN;
        if(job.duty>=0&&job.duty<c.parties.size())c.parties.get(job.duty).count=0;
        job.duty=-1;
        c.chronicle.add(c,Chronicle.RELEASE,"辞去官职","你交回官印，出了城。守卫还是照旧向你行了礼。");
    }
    public void choose(Campaign c,int id,int action){
        if(id!=ID||!attention()||c.encounter>=0||c.domain.underArms()||c.mission.active())return;
        switch(phase){
            case WORLD->{
                if(action!=NEXT)return;
                phase=epilogue==0?FORK:epilogue==SWORD?OFFICE:PERSON;
            }
            case FORK->{
                if(action!=OFFICER&&action!=FRIENDS)return;
                epilogue=action==OFFICER?SWORD:OUTSIDE;
                phase=epilogue==SWORD?OFFICE:PERSON;
            }
            case OFFICE->{
                // A player may finish reading weeks after a change of crown,
                // dismissal or defection. The old seal is not a live warrant.
                if(action==REVIEW?inOffice(c):!inOffice(c))return;
                switch(action){
                    case REVIEW->{}
                    case SWEAR->{
                        int lord=ruler(c);if(lord<0)return;
                        trust(c,lord,15);
                    }
                    case RESIGN->resign(c);
                    case LEAD->{
                        if(realm>=0&&realm<=CROWN){
                            var nation=c.war.nations[realm];
                            nation.discord=bound(nation.discord+30);nation.authority=bound(nation.authority-20);
                        }
                    }
                    default->{return;}
                }
                choice=action;phase=PERSON;
            }
            case PERSON->{if(action==NEXT)phase=CALL;}
            case CALL->{
                if(action!=NEXT)return;
                phase=ARCHIVE;
                c.note("“念完了。还有谁没写上吗？”");
            }
        }
    }
    public boolean valid(Campaign c){
        if(c==null)return false;
        if(marchedTo==null||marchedWith==null||marchedTo.isEmpty()!=marchedWith.isEmpty()||
            !marchedTo.isEmpty()&&(world==0||!name(marchedTo)||!name(marchedWith)))return false;
        if(children<0||children>2||childAge<0||children==0&&(childAge>0||childrenAway)||
            children>0&&(world==0||!childrenAway&&(family==0||apart>0)))return false;
        if(childEnding<0||childEnding>3||sealName<0||sealName>FamilyGrowth.YOUNGEST||
            sealName==FamilyGrowth.YOUNGEST&&children!=2||
            childEnding!=3&&sealName!=0||childEnding!=0&&(children<1||childEnding!=3&&childrenAway||childAge<(childEnding==1?12:16)))return false;
        if(personal!=null){
            if(children==0||personal.length!=children-(childEnding==3?1:0))return false;
            int previous=-1;
            for(var one:personal){
                if(one==null||!one.valid(c,childAge,children)||one.address()==sealName||one.address()==previous)return false;
                previous=one.address();
            }
        }
        if(family<0||family>8||family!=0&&world==0||apart<0||apart>3||family==0&&apart!=0||
           cityAtSeal==null||(apart==0?!cityAtSeal.isEmpty():!name(cityAtSeal)))return false;
        if(c==null||world<0||world>BROKEN||epilogue<0||epilogue>ROLL||phase<0||phase>ARCHIVE||
            winner< -1||winner>CROWN||realm< -1||realm>CROWN||rank<0||rank>7||
            cohort==null||cohort.length!=3||autonomy==null||autonomy.length!=9||
            (joined&~255)!=0||(answered&~joined)!=0||losses==null||losses.size()>5)return false;
        if((returned&~7)!=0||world==0&&returned!=0)return false;
        for(int i=0;i<3;i++)if(Compact.has(returned,i)&&cohort[i]!=Cohort.DEAD)return false;
        if((variants&~(SEARCH|ANVIL|SPEARS|SCALES|OAR|BOAT))!=0||
            (variants&(OAR|BOAT))==(OAR|BOAT)||world==0&&(variants&(OAR|BOAT))!=0||(variants&(ANVIL|SPEARS))==(ANVIL|SPEARS)||
            (variants&SEARCH)!=0&&!Compact.has(answered,0)||
            (variants&(ANVIL|SPEARS))!=0&&!Compact.has(answered,3)||
            (variants&SCALES)!=0&&!Compact.has(answered,4))return false;
        for(int status:cohort)if(status<0||status>4)return false;
        for(int count:autonomy)if(count<0||count>3||world!=BROKEN&&count!=0)return false;
        int previous=Integer.MAX_VALUE;
        for(int i=0;i<losses.size();i++){
            Loss loss=losses.get(i);
            if(loss==null||!name(loss.name)||loss.site<0||loss.site>=48||loss.together<0||
                loss.together>previous||loss.city==null||(world==0?!loss.city.isEmpty():!name(loss.city)))return false;
            for(int j=0;j<i;j++)if(losses.get(j).name.equals(loss.name))return false;
            previous=loss.together;
        }
        if(world==0)return phase==0&&sealed==0&&echo==0&&epilogue==0&&choice==0&&winner==-1&&
            !iron&&!golden&&!many&&joined==0&&answered==0;
        if(phase==0||!name(player)||!name(dynasty)||sealed<1||sealed>echo||echo>WarCouncil.week(c)||
            (echo-sealed)%8!=0||(world==ONE)!=(winner>=0)||iron&&!ownCrown()||world==BROKEN&&sealed<64||
            world==GOLD&&!golden||golden&&(rank!=7||world!=GOLD&&world!=TRUE)||many&&!golden)return false;
        boolean officer=rank==5||rank==6;
        if((rank==7)!=(epilogue==CROWNED)||epilogue==0&&(!officer||phase>FORK)||phase==FORK&&epilogue!=0||
            epilogue==SWORD&&!officer||phase==OFFICE&&epilogue!=SWORD||epilogue==ROLL&&officer)return false;
        return epilogue==SWORD&&phase>=PERSON?choice>=SWEAR&&choice<=REVIEW:choice==0;
    }
}
