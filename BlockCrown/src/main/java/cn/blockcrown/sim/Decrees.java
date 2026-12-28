package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.S;
import static cn.blockcrown.sim.WarCouncil.week;
import static cn.blockcrown.sim.Compact.has;

/** State held by the player's court. A rebel company can hold land but does not
 * receive a ruler's powers. Neither a town's local popularity nor a carried crown
 * stone automatically changes its allegiance. */
public final class Decrees {
    static final int FOUND=220,NAME=221,LAW=222,SHEAF=223,SEAL=224,ROYAL=225,RESTORE=226;
    private static final String[] REASON={"领主决裂","封地遭弃守","公开四份抄本","受让","夺位","推举"};
    private static final String[] STORY={"旧主那边还在吵谁说了算。你在田边竖起了麦穗旗，不再听他们的号令。",
            "援军一直没来。留下的人收起了旧旗，转而听你的号令。",
            "四份粮约都让人改过。你把原来的那句话写到了旗上。",
            "{人}把王冠递到你手里，却没有马上松开。你等了一会儿，那只手才放下。",
            "门开了，{人}从椅子上起来，让到一边。你坐下去，椅子冰凉。",
            "冠石在你门前摆了一排。送来的人说，别人家的王他们伺候够了，这回要自己推一个。"};
    private static final String[][] REPLIES={{"赤岭","赤岭来信承认你是国王。信封里还装了一把麦种。","赤岭把国书退了回来，还扣下了信使的马鞍。"},
            {"河誓","河誓承认了你，港口升起了金穗旗。港务官照例把国名抄进了来往船簿。","河誓回信说，他们的海图上没有这个国家，暂时也不打算添。"},
            {"银杉","银杉承认了金穗，送来一棵树苗，叮嘱你赶在上冻前栽好。","银杉说，新国家跟新枝一样，先熬过一个冬天再谈。"},
            {"暮砧","暮砧承认了金穗，送来一口小钟。铁匠们试过音，敲着很正。","暮砧的回信只有一句：先看看你能守多久。"},
            {"霜隘","霜隘承认了金穗，信后面还附着一张去年的欠粮清单。","霜隘说，等雪化了，你要是还在，再来谈。"},
            {"碧湾","碧湾承认了你，还给你的国家编了个号，说是归档要用。","碧湾要求补交七份文书。书吏翻遍旧档，有三份从没见人拟过。"},
            {"琥砂","琥砂承认了金穗，请使者喝了一碗水。在他们那儿，这比国书还郑重。","琥砂没给答复，只叫使者自己带够水，早点上路。"},
            {"枫原","枫原承认了金穗，邀使者在主帐火边坐下，按待客的礼数分了肉。","枫原人问你有几顶帐，又问你有几匹马。问完就没有下文了。"}};
    private static final String[][] LAWS={{"开公仓","首次开仓时各地忠诚 +15 点，每周消耗 0.3 周粮储。存粮不足 1 周时暂停开仓。","粮仓开了门。头一个进去的人只装了半袋，走时还回头看你，怕你反悔。"},
            {"免渡税","贸易 +15%，税收 −15%","告示贴上了渡口，收税的吏员收起了钱箱。船夫凑近反复看了两遍，问：“明天也不要钱？”"},
            {"授军田","兵源 +20%，粮产 −10%","士兵分到了田。有人把枪往地上一放，蹲下去抓了把土看。"}};
    private static final String[][] SUPPORT={{"赏旧部","士气 +15 点，忠诚 −10 点","旧部领了赏，穿着新靴子在街上走。村民看见了，都在算自己交了多少税。"},
            {"减村税","忠诚 +15 点，士气 −10 点","村里减了税，晚上多点了几盏灯。营里有人抱怨，下回也该轮到当兵的了。"},
            {"各给一半","支付 360 银，士气 +5 点，忠诚 +5 点","两边都领了东西，也都嫌少。书吏说，没打起来就算办成了。"}};
    private static final String[][] NINTH={{"请刻第九枚印","承认值永久 +20 点，取得会盟席位","粮约上盖下了第九枚印。它比旁边的八枚小一圈，字倒更清楚。"},
            {"宣布旧约作废","士气 +10 点，与各国关系 −15 点，失去会盟席位","你宣布旧约作废。各国的使者马上翻出各自的抄本，一条一条念给你听。"},
            {"暂不决定","4 周后再问，最多两次","书吏把粮约仔细折好，留白的那一角压在内侧，收回匣中。"}};
    public int[] bond=new int[9],pass=new int[9];
    public int support,exiles,pledged,landPromise,engines;
    public Statecraft orders=new Statecraft();
    public Commons commons=new Commons();
    private long autonomy,foundation;
    private int[] exemption=new int[48],waiver=new int[48];
    public int old=-1;
    int inherited=-1,route,law;
    private int born,renew,seal,sealDay,delay,deferrals,checked,acknowledged,verdict,issued;
    private int shareDay,lost,court=-1,edition;
    private boolean choseName,keptName,split,abandoned,contest,rebellion,once,diaspora,oldSave;
    private boolean hearing,ledgerTransferred;
    private String formerName="";
    boolean usurped(int hero){
        return route==5&&hero>=0&&hero<LORDS.length&&formerName.equals(LORDS[hero]);
    }
    private static boolean king(Campaign c){return c.career.rank==7&&c.career.realm==CROWN;}
    private static boolean before(Campaign c){return c.career.rank<7;}
    public int origins(){return Long.bitCount(foundation);}
    public boolean foundingSite(int site){return site>=0&&site<48&&(foundation&(1L<<site))!=0;}
    public boolean recognizes(int n){return n>=0&&n<8&&has(acknowledged,n);}
    public int recognized(){return Integer.bitCount(acknowledged);}
    public boolean sealed(){return succeeded()||seal==1||seal==4;}
    public boolean succeeded(){return (route==4||route==5)&&inherited>=0&&inherited<8;}
    /** Story and evidence indices stay fixed. Only map the actual office-holder. */
    public int effective(int side){return succeeded()&&side==inherited?CROWN:side;}
    public int original(int side){return succeeded()&&side==CROWN?inherited:side;}
    /** Earlier records already transferred armies, cash and war scores. Fill
     * only the missing diplomatic posts; never replay the coronation. */
    public boolean resumeSuccession(Campaign c){
        if(!succeeded())return false;
        boolean renamed=keptName&&c.compact.estates.titleDeputy(c);
        if(ledgerTransferred)return renamed;
        ledgerTransferred=true;
        sealDay=0;deferrals=0;
        var world=c.compact.congress;
        c.compact.inherit(inherited);
        for(int i=0;i<c.sites.size();i++)if(world.legal(i)==inherited)world.adopt(i,CROWN);
        c.war.inheritRevenue(inherited,CROWN);
        world.assembly.inherit(inherited);
        world.blocs.inherit(c,inherited,born);
        return true;
    }
    // A restored ruler can be queried by the ledger before the first daily tick.
    // Only succession with an identified predecessor can offer the previous name.
    private boolean mayRename(){
        return !choseName&&route>0&&route<=STORY.length&&inherited>=0&&inherited<8;
    }
    public String name(){return keptName&&inherited>=0?nation(inherited):nation(CROWN);}
    public int seat(Campaign c){
        if(!king(c))return -1;
        if(court>=0&&court<c.sites.size()&&!autonomous(court)&&c.sites.get(court).faction==CROWN)return court;
        int seat=-1;
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).faction==CROWN&&!autonomous(i)){
            if(c.sites.get(i).town)return i;
            if(seat<0)seat=i;
        }
        return seat;
    }
    public int levy(int side){return side==CROWN&&law==3?120:100;}
    public int grain(int side){return side==CROWN&&law==3?90:100;}
    public int tax(int side){return side==CROWN&&law==2?85:100;}
    public int trade(int side){return side==CROWN&&law==2?115:100;}
    public boolean exempt(Campaign c,int site){return site>=0&&site<48&&exemption[site]>c.day();}
    public boolean taxFree(Campaign c,int site){return site>=0&&site<48&&waiver[site]>c.day();}
    public void exempt(Campaign c,int site,int days){exemption[site]=c.day()+days;}
    public void waive(Campaign c,int site,int days){waiver[site]=c.day()+days;}
    boolean directPass(int side,int day){return side>=0&&side<9&&pass[side]>day;}
    public boolean passage(Campaign c,int side){return side>=0&&side<9&&(directPass(side,c.day())||c.household!=null&&c.household.invitation(c,side));}
    public boolean autonomous(int site){return site>=0&&site<48&&(autonomy&1L<<site)!=0;}
    public void autonomy(Campaign c,int site){
        if(site<0||site>=c.sites.size())return;
        autonomy|=1L<<site;c.sites.get(site).lord=-1;
    }
    public void defeat(Campaign c,int site){
        if(c.career.grant==site||site==court)abandoned=true;
        if(site==court){
            c.compact.news(c,CROWN,site,name(),"王庭所在的城丢了。有人临走前剪下一角旗子，塞进了袖口。");
            court=WarRoutes.capital(c,CROWN);
        }
        checkExile(c);
    }
    void occupied(int site){
        exemption[site]=waiver[site]=0;autonomy&=~(1L<<site);
    }
    private int value(Campaign c,int i){
        return c.war.relation(CROWN,i)+c.renown/2+3*(c.compact.kept-c.compact.profit)+(seal==1?20:seal==4?10:0);
    }
    private void loyal(Campaign c,int add){
        var country=c.war.nations[CROWN];country.loyalty=bound(country.loyalty+add);
        for(int i=0;i<48;i++)if(c.sites.get(i).faction==CROWN)c.war.allegiance(i,add);
    }
    private void morale(Campaign c,int d){
        c.morale=bound(c.morale+d);var kingdom=c.war.nations[CROWN];
        kingdom.morale=bound(kingdom.morale+d);
    }
    private String sheaf(){return keptName?"谁的王国":"谁的金穗";}
    private String letter(Campaign c,int side,boolean prev,boolean now){
        if(prev&&!now){
            if(c.domain.lands(c,side)==0&&c.war.nations[side].exile<=c.day())
                return nation(side)+"已经亡了。那封国书还压在匣子里，书吏问你要不要留。";
            return nation(side)+"收回了国书，说先前的承认不作数了。";
        }
        String line=REPLIES[side][now?1:2];
        if(!keptName)return line;
        if(side==5&&now)return "碧湾承认了你。旧档案不用重编，只把国王那一栏划掉重写。";
        if(side==1&&!now)return "河誓回信说，国名他们认得，你的名字还不认得。";
        if(side==2&&!now)return "银杉说，先看看你怎么过头一个冬天。";
        return line.replace("金穗",name().substring(0,2));
    }
    private void recognition(Campaign c){
        int before=recognized();
        for(int side=0;side<8;side++){
            boolean present=c.domain.lands(c,side)>0;
            int score=value(c,side);
            boolean prev=recognizes(side),now=present&&score>=(prev?20:40);
            if(now)acknowledged|=1<<side;else acknowledged&=~(1<<side);
            if(prev==now&&checked!=0||!present&&!prev)continue;
            String line=letter(c,side,prev,now);
            c.compact.news(c,side,seat(c),"国书（"+nation(side)+"）",line);
        }
        if(before<5&&recognized()>=5)c.compact.news(c,CROWN,seat(c),"五国承认","第五封国书到了，已有五国承认你。书吏翻了翻，这回总算没人把国名写错。");
        checked=c.day()+28;
    }
    private int muster(Campaign c){
        int food=c.cargo[0]+c.cargo[1];
        for(var s:c.sites)if(s.lord==HOLDER)food+=s.stock[0]+s.stock[1];
        return food;
    }
    private boolean have(Campaign c,boolean town){
        for(Site s:c.sites)if(s.lord==HOLDER&&s.town==town)return true;
        return false;
    }
    private int reason(Campaign c){
        if(split||old>=0&&c.compact.estates.split(c,old)||c.career.realm>=0&&c.career.realm<8&&c.compact.estates.split(c,c.career.realm))return 1;
        if(abandoned)return 2;
        if(c.compact.revealed()>=4)return 3;
        return 0;
    }
    private List<String> gaps(Campaign c){
        List<String> needs=new ArrayList<>();
        if(!have(c,true))needs.add("还缺一座城镇");
        if(!have(c,false))needs.add("还缺一个村庄");
        int pay=c.wages()*28-c.gold,bread=c.dailyFood()*28-muster(c);
        if(pay>0)needs.add("四周军饷还缺 "+pay+" 银");
        if(bread>0)needs.add("四周军粮还缺 "+bread+" 份，可用封地库存");
        if(c.renown<60&&(c.renown<40||c.gold<10*S))needs.add("须有 60 点声望，或 40 点声望并持有 1200 银");
        if(reason(c)==0)needs.add("须发生领主决裂或封地弃守，也可公开 4 份抄本（已公开 "+c.compact.revealed()+" 份）");
        return needs;
    }
    public boolean canFound(Campaign c){return before(c)&&gaps(c).isEmpty();}
    public boolean found(Campaign c){
        if(!canFound(c))return false;
        found(c,reason(c),-1);return true;
    }
    /** Personal fiefs change banners with their existing guards. No virtual
     * garrison, victory score, or second batch of conquest rewards is created. */
    void rise(Campaign c,int prior,boolean broke){
        if(prior>=0&&prior<8)old=prior;
        split|=broke;
        if(c.resumeCompany>=0)c.clearRoute();
        c.halt();c.career.detach();
        c.career.realm=CROWN;c.gear.color=CROWN;c.career.loyalty=0;
        c.career.patron=-1;
        for(int i=0;i<48;i++){
            Site s=c.sites.get(i);
            if(s.lord==HOLDER){s.faction=CROWN;c.domain.clearSite(c,i);}
        }
        if(broke&&old>=0){
            if(c.war.truce(old,CROWN)<=c.day()&&c.compact.congress.warAllowed(c,old,CROWN))
                c.war.startWar(c,old,CROWN);
            contest=true;
        }
    }
    private static boolean sameSide(Campaign c,int side){
        return c.career.realm==side&&side>=0&&side<CROWN&&c.domain.lands(c,side)>0;
    }
    private boolean succession(Campaign c,int n){
        if(!sameSide(c,n)||c.career.rank<5)return false;
        int king=c.war.nations[n].ruler;
        return king>=0&&!c.compact.absent(c,king)&&king==KING[n]&&c.stories.stage(king+8)>=3&&
            c.audience.bonds[king].trust>=14&&c.compact.broken==0;
    }
    private boolean seize(Campaign c,int n){
        return sameSide(c,n)&&c.career.rank>=5&&c.morale>=70&&
            (has(support,n)||has(pledged,GENERAL[n])||c.stories.stage(GENERAL[n]+8)==3&&c.audience.bonds[GENERAL[n]].trust>=14)&&
            here(c,WarRoutes.capital(c,n));
    }
    private void inherit(Campaign c,int n){
        int lord=c.war.nations[n].ruler;
        for(int i=0;i<48;i++){
            Site s=c.sites.get(i);
            if(s.faction!=n)continue;
            s.faction=CROWN;
            if(!autonomous(i))s.lord=HOLDER;
            c.domain.clearSite(c,i);
        }
        // Deputies have their own appointment ledger. Transfer it first,
        // then recall the existing household troops and ordinary patrols.
        c.compact.estates.inherit(c,n,CROWN);
        for(Party p:c.parties)if((p.kind==NOBLE||p.kind==2)&&p.faction==n){
            int ready=p.readyAt;
            p.faction=CROWN;WarCouncil.recall(c,p);
            p.readyAt=Math.max(ready,p.readyAt);
        }
        var previous=c.war.nations[n];
        var crown=c.war.nations[CROWN];
        crown.treasury+=previous.treasury;previous.treasury=0;
        crown.food+=previous.food;previous.food=0;
        crown.wear=previous.wear;crown.morale=previous.morale;crown.discord=previous.discord;
        crown.authority=previous.authority;crown.loyalty=previous.loyalty;
        if(lord>=0&&lord!=GENERAL[n])c.compact.absentUntil(c,lord,Compact.RETIRED,-1);
        previous.ruler=-1;previous.exile=0;
        // Succession transfers the same war, including suspensions and
        // occupation points. It is neither a peace treaty nor a new attack.
        for(int i=0;i<=CROWN;i++)if(i!=n){
            if(i!=CROWN)c.war.relate(CROWN,i,c.war.relation(n,i)-c.war.relation(CROWN,i));
            c.war.inherit(c,n,CROWN,i);
        }
    }
    private void found(Campaign c,int path,int from){
        int lord=from<0?-1:c.war.nations[from].ruler;
        c.halt();c.clearRoute();c.career.detach();
        formerName=lord>=0?LORDS[lord]:Folio.officer(c,from<0?CROWN:from);
        if(c.career.realm!=CROWN)rise(c,c.career.realm,false);
        route=path;inherited=from;
        if(path==4||path==5)inherit(c,from);
        if(path==6)for(int i=0;i<48;i++)if(c.compact.stone(i)==1&&!c.war.burned(c,i)){
            if(c.sites.get(i).faction!=CROWN)c.war.cede(c,i,CROWN);
            autonomy&=~(1L<<i);c.sites.get(i).lord=HOLDER;
        }
        c.career.realm=CROWN;c.career.rank=7;c.career.rankDay=c.day();
        c.gear.color=CROWN;c.career.influence+=20;
        c.gear.grant(0,5);c.gear.grant(1,5);c.gear.worn[0]=5;c.gear.worn[1]=5;
        c.war.nations[CROWN].exile=0;
        court=path==4||path==5?CAPITAL[from]:WarRoutes.capital(c,CROWN);
        if(court>=0&&c.sites.get(court).faction!=CROWN)court=WarRoutes.capital(c,CROWN);
        born=c.day();foundation=WarRoutes.owned(c,CROWN);
        if(resumeSuccession(c)){
            boolean war=c.war.fighting(c,CROWN)>0;
            for(int other=0;other<CROWN;other++)war|=c.war.suspended(CROWN,other);
            if(war)c.compact.news(c,CROWN,court,"继承战争","王冠换了人，仗还是原来的仗。今早送到你桌上的，是昨天的阵亡册。");
            c.compact.news(c,CROWN,court,"继承席位","会盟桌上的名牌没换，座位也还是那个座位。从今天起由你来坐。");
        }
        keptName=false;choseName=inherited<0;lost=0;
        contest=path!=4&&old>=0&&c.domain.lands(c,old)>0;
        if(contest&&court>=0){
            c.war.claim(old,CROWN,court);
            c.compact.news(c,old,court,"原宗主来信",WarVoices.letter(c,old,court));
        }
        CourtActs.acceptRetainers(c);edition++;hearing=false;
        c.roll.crowned(c,path);
        String line=STORY[path-1].replace("{人}",formerName);
        Folio.reply(c,CROWN,court,REASON[path-1],line);
        c.chronicle.add(c,Chronicle.CROWN,"加冕为王",line);
    }
    void legacy(Campaign c){
        if(!king(c))return;
        oldSave=c.domain.lands(c,CROWN)==0;
        route=1;born=c.day();choseName=true;court=WarRoutes.capital(c,CROWN);
        foundation=WarRoutes.owned(c,CROWN);
    }
    public void request(Campaign c){
        if(!before(c)){c.message="在议事簿查看法令与国书";return;}
        hearing=true;c.note("前往议事簿查看建国条件。");edition++;
    }
    private void checkExile(Campaign c){
        if(!king(c)||born==0)return;
        if(c.domain.lands(c,CROWN)>0){
            oldSave=false;
            if(lost>0){
                lost=0;once=true;diaspora=true;court=WarRoutes.capital(c,CROWN);
                c.war.nations[CROWN].exile=0;
                Folio.reply(c,CROWN,court,"复国",name().substring(0,2)+"旗又升起来了。破的地方都补过，来帮忙缝的人比上回还多。");
            }
            return;
        }
        if(oldSave)return;
        if(lost==0){
            lost=c.day()+(once?0:112);c.war.nations[CROWN].exile=lost;
            Folio.reply(c,CROWN,-1,"流亡","你一座城、一个村都没有了。跟着你的人还叫你陛下，没人肯先改口。");
        }
        if(c.day()<lost)return;
        lost=0;c.career.rank=5;c.career.realm=FREE;c.career.detach();c.career.grant=c.career.yearOfSeal=-1;
        law=born=seal=acknowledged=checked=renew=delay=deferrals=shareDay=sealDay=verdict=issued=0;
        contest=rebellion=once=diaspora=ledgerTransferred=false;route=0;foundation=0;court=-1;old=-1;
        c.war.nations[CROWN].exile=0;
        for(int i=0;i<8;i++)if(c.domain.hostile(i,CROWN)||c.war.suspended(i,CROWN))c.war.peace(c,i,CROWN,112);
        Folio.reply(c,CROWN,-1,"流亡","你把王冠包好，压进行囊最底下。往后每一天，都得重新谋生。");
        // The final armistice and exile dispatches still refer to the former crown.
        inherited=-1;keptName=false;
    }
    private void rebellion(Campaign c){
        if(!contest||old<0||!king(c))return;
        if(c.domain.lands(c,old)==0){contest=false;return;}
        if(rebellion&&!c.domain.hostile(old,CROWN)&&!c.war.suspended(old,CROWN)){
            if(c.war.score(CROWN,old)>=0)c.compact.news(c,old,-1,"平叛失败","旧主退兵了。听说退营那天，连他自己麾下都有人直呼他的名字，没人再去制止。");
            contest=false;return;
        }
        if(!rebellion&&(c.domain.hostile(old,CROWN)||c.war.declare(c,old,CROWN))){
            rebellion=true;c.war.claim(old,CROWN,seat(c));
            c.compact.news(c,old,seat(c),"平叛开战","旧主发了兵。探子回来说，敌军前排有几张熟面孔，从前在同一面旗下并肩守过夜。");
        }
    }
    private int age(Campaign c){return born==0?0:1+Math.max(0,c.day()-born-delay)/7;}
    private void dayOfRule(Campaign c){
        if(mayRename()||law==0||lost>0){delay++;return;}
        int w=age(c);
        if(w>=2&&checked<=c.day())recognition(c);
        if(w>=8&&shareDay==0){
            shareDay=c.day()+7;
            c.compact.news(c,CROWN,seat(c),sheaf(),"旧部来讨封赏，村民来求减税。两边都说，这个国是他们撑起来的。");
        }
        if(verdict==0&&shareDay>0&&shareDay<=c.day()){
            verdict=4;loyal(c,-5);morale(c,-5);
            Folio.reply(c,CROWN,seat(c),sheaf(),"你一直没有答复。旧部和村民难得说到了一块儿：国王把他们忘了。");
        }
        if(w>=16&&!succeeded()&&seal==0&&sealDay==0){
            sealDay=c.day();
            c.compact.news(c,CROWN,seat(c),"第九枚印","粮约上已有八处印痕，纸边还空着一小块，够再盖一枚。");
        }
        if(sealDay>0&&seal==0&&deferrals==2&&c.day()>=sealDay+7){
            seal=3;edition++;
            Folio.reply(c,CROWN,seat(c),"第九枚印","你一直没拿定主意。书吏把粮约锁回柜子，说再想盖印，得重新递文书。");
        }
    }
    private void expireGrant(Campaign c){
        int site=c.career.grant;
        if(site<0||site>=waiver.length)return;
        boolean tax=waiver[site]==c.day()&&c.roll.firstGrantDue(c,site,1);
        boolean service=exemption[site]==c.day()&&c.roll.firstGrantDue(c,site,2);
        if(!tax&&!service)return;
        if(tax)waiver[site]=0;else exemption[site]=0;
        String title=Folio.site(c,site)+(tax?"免税期满":"免役期满");
        String line=tax?"村老：“四周到了，税吏今早就站在村口。大人，今年能不能少收点？”":
            "村老：“免役的日子过了。村里有两家连夜把儿子送去了亲戚家。大人若要查人，还请莫让人知道是我报的信。”";
        String hint=tax?"恢复收税，可在领地簿改为薄税。":"恢复征兵";
        Folio.reply(c,c.sites.get(site).faction,site,title,line+"\n"+hint);
        c.chronicle.reply(c,0,title,hint,line);
    }
    public void day(Campaign c){
        expireGrant(c);
        orders.day(c);commons.day(c);
        if(!king(c))return;
        if(born==0)legacy(c);
        checkExile(c);
        if(king(c)){rebellion(c);dayOfRule(c);}
    }
    public void week(Campaign c){
        if(!king(c))return;
        var n=c.war.nations[CROWN];
        if(law==1&&n.food>=10&&lost==0&&(issued==0||(issued-1)/7<(c.day()-1)/7)){
            n.food-=3;
            if(issued==0)loyal(c,15);
            issued=c.day();
        }
    }
    public boolean attention(Campaign c){
        if(!king(c))return hearing||commons.attention(c);
        return mayRename()||law==0||verdict==0&&shareDay>0||sealDay>0&&sealDay<=c.day()&&seal==0||
            diaspora||commons.attention(c);
    }
    void list(Campaign c,List<Entry> out){
        if(!king(c)){
            out.add(new Entry(FOUND,"建国","自立、受让、夺位或推举",CROWN,hearing||canFound(c)||c.compact.stones(c,1,false)>=5));
            return;
        }
        if(mayRename())out.add(new Entry(NAME,"国号",formerName,CROWN,true));
        else out.add(new Entry(LAW,law==0?"第一道法令":"现行法令",law==0?"待颁布":LAWS[law-1][0],CROWN,law==0));
        if(shareDay>0)out.add(new Entry(SHEAF,sheaf(),verdict>0?"已处置":"第八周",CROWN,verdict==0));
        if(sealDay>0&&!succeeded())out.add(new Entry(SEAL,"第九枚印",sealed()?"会盟有席":seal==0?"待议":"未入席",CROWN,seal==0&&sealDay<=c.day()));
        out.add(new Entry(ROYAL,"国书",recognized()+" 国承认",CROWN,false));
        if(lost>0||diaspora)out.add(new Entry(RESTORE,lost>0?"流亡":"复国",name(),CROWN,diaspora));
    }
    private Sheet founding(Campaign c){
        int side=c.career.realm;
        int site=side<0?-1:WarRoutes.capital(c,side);
        var f=new Folio(FOUND,edition*41+side+1,"建国","自立、受让、夺位或推举",site,CROWN,-1);
        List<String> needs=gaps(c);
        f.line(BookRows.line("持有现银",c.gold+" 银")).line(BookRows.line("四周军饷所需",c.wages()*28+" 银"))
            .line(BookRows.line("军粮及封地库存",muster(c)+" 份")).line(BookRows.line("四周军粮所需",c.dailyFood()*28+" 份"));
        for(String text:needs)f.line(text);
        if(!needs.isEmpty())f.line(c.gold<c.wages()*28||muster(c)<c.dailyFood()*28?
            "军需官：“现在称王还太早。粮和饷都没备齐，旗一竖起来，拿什么养兵？”":"军需官：“粮和饷都够。可人家问您凭什么称王，我怎么答？”");
        int stones=c.compact.stones(c,1,false);
        f.line(BookRows.line("献石聚落",stones+" 处")).line("推举须有 5 处聚落自愿献石，强取的冠石不计入。");
        f.add(1,"自立为王","原宗主可发动平叛",needs.isEmpty()?"":needs.get(0));
        f.add(2,"接受让位","继承原国及军团",succession(c,side)?"":"须为本国将军以上，原君主在位并完成其三幕，交情至少 14 点，且未破约");
        f.add(3,"与将军结盟夺位","继承原国及军团",seize(c,side)?"":"须在本国都城，官至将军以上，士气达到 70 点且获主将支持");
        f.add(4,"接受推举","献石聚落组成新国",stones>=5?"":"须有五地献石");
        if(hearing)f.add(5,"暂缓建国","保留已有条件");
        return f.sheet();
    }
    private boolean available(Campaign c,int id){
        if(id==FOUND)return !king(c);
        if(!king(c))return false;
        return switch(id){
            case NAME->mayRename();case LAW->!mayRename();
            case SHEAF->shareDay>0;case SEAL->!succeeded()&&sealDay>0;
            case ROYAL->true;case RESTORE->lost>0||diaspora;default->false;
        };
    }
    Sheet page(Campaign c,int id){
        if(!available(c,id))return null;
        if(id==FOUND)return founding(c);
        String title=switch(id){
            case NAME->"国号";case LAW->law==0?"第一道法令":"现行法令";case SHEAF->sheaf();
            case SEAL->"第九枚印";case ROYAL->"国书";default->lost>0?"流亡":"复国";
        };
        var f=new Folio(id,edition,title,name()+"（第 "+age(c)+" 周）",seat(c),CROWN,-1);
        switch(id){
            case NAME->f.line(STORY[route-1].replace("{人}",formerName))
                .add(1,"沿用旧国名",nation(inherited)).add(2,"改名金穗王国","金穗王国");
            case LAW->{
                if(law==0)f.line("这是你当上国王后的第一道命令，抄好就要贴到各处去。大家都等着看你先顾谁。");
                else f.line(BookRows.line("现行法令",LAWS[law-1][0])).line(LAWS[law-1][1])
                    .line(BookRows.line("可换令日期","第 "+renew+" 日起")).line(BookRows.line("换令费用",S+" 银"));
                String block=law==0?"":c.day()<renew?Folio.delay(c,renew):missing(c,S);
                for(int n=0;n<3;n++)if(n+1!=law)f.add(n+1,LAWS[n][0],(law==0?"":"支付 120 银，")+LAWS[n][1],block);
            }
            case SHEAF->{
                f.line("旧部来讨封赏，村民来求减税。两边都说，这个国是他们撑起来的。");
                if(verdict==0){
                    f.line(BookRows.line("答复期限","第 "+shareDay+" 日前")).line("逾期不答，士气 −5 点，忠诚 −5 点。");
                    for(int n=0;n<3;n++)f.add(n+1,SUPPORT[n][0],SUPPORT[n][1],n==2?missing(c,3*S):"");
                }else f.line(verdict==4?"你一直没有答复。旧部和村民难得说到了一块儿：国王把他们忘了。":SUPPORT[verdict-1][2]);
            }
            case SEAL->{
                f.line("粮约上已有八处印痕，纸边还空着一小块，够再盖一枚。");
                if(seal==0){
                    if(c.day()<sealDay)return f.line(Folio.delay(c,sealDay)).sheet();
                    for(int n=0;n<(deferrals>=2?2:3);n++)
                        f.add(n+1,n==0&&c.compact.finalPeace()?"加入现行条约":NINTH[n][0],NINTH[n][1]);
                }else if(seal==3)f.add(4,"补申请","支付 120 银，承认值 +10 点，取得会盟席位",!here(c,seat(c))?"须在王庭":missing(c,S));
                else f.line(NINTH[seal==2?1:0][2]);
            }
            case ROYAL->{
                f.line("仍有领地的国家，承认值达到 40 点即承认，之后低于 20 点才撤回。")
                    .line(BookRows.line("已获承认",recognized()+" 国"));
                if(checked>c.day())f.line(BookRows.line("下次审议","第 "+checked+" 日"));
                f.line("承认值按两国外交关系和以下各项之和计算。")
                    .line(BookRows.line("声望折半",c.renown/2+" 点"))
                    .line(BookRows.line("守约加成","+"+c.compact.kept*3+" 点"))
                    .line(BookRows.line("逐利扣分",c.compact.profit*(-3)+" 点"))
                    .line(BookRows.line("印信加成","+"+(seal==1?20:seal==4?10:0)+" 点"));
                for(int i=0;i<8;i++)f.line(BookRows.line(nation(i)+"（"+
                    (recognizes(i)?"承认":c.domain.lands(c,i)==0?"失地":"待议")+"）","承认值 "+value(c,i)+" 点"));
            }
            case RESTORE->{
                if(lost>0)f.line("掌旗人：“旗杆断了，旗面我贴身收着。您什么时候打算打回去，我就再削一根新杆子。”")
                    .line("第 "+lost+" 日前收复领地，保留君主身份。");
                else f.line(f.place>=0&&!c.sites.get(f.place).town?
                        "看门的老兵：“您的旗我没烧，垫在褥子底下睡了这么久。喏，就是压皱了。”":
                        "守城老兵：“城门的锁换了三回，他们也没想起来问我要旧钥匙。喏，一直在我这儿。”")
                    .add(1,"开门，既往不咎","忠诚 +10 点").add(2,"先交出叛徒","旧臣交情 +2 点，忠诚 −10 点")
                    .add(3,"旧国没了，咱们从头再来","重建国号与法令");
            }
        }
        return f.sheet();
    }
    void choose(Campaign c,int id,int a){
        if(!available(c,id))return;
        edition++;
        if(id==FOUND){
            switch(a){
                case 1->found(c);case 2,3->found(c,a+2,c.career.realm);case 4->found(c,6,-1);case 5->hearing=false;
            }
            return;
        }
        switch(id){
            case NAME->{
                keptName=a==1;choseName=true;
                c.compact.estates.titleDeputy(c);
                Folio.reply(c,CROWN,court,"国号",keptName?"国名照旧。书吏不用重抄文书，只把国王的名字改成了你的。":"旧旗收进了箱子。新旗赶得急，上面的麦穗缝得有点歪。");
            }
            case LAW->{
                boolean first=law==0;if(!first)c.gold-=S;
                law=a;renew=c.day()+112;issued=0;
                if(a==1&&c.war.nations[CROWN].food>=10){loyal(c,15);issued=c.day();}
                String reply=a==1&&issued==0?"令贴出去了，粮仓的门还锁着。管仓的说，里头剩的还不够自己人吃一周。":
                    first||a==2?LAWS[a-1][2]:"旧告示揭了下来，墙上留了个印子。新告示贴上去，刚好盖住。";
                Folio.reply(c,CROWN,court,LAWS[a-1][0],reply);
            }
            case SHEAF->{
                verdict=a;if(a==3)c.gold-=3*S;
                morale(c,a==1?15:a==2?-10:5);loyal(c,a==1?-10:a==2?15:5);
                Folio.reply(c,CROWN,court,sheaf(),SUPPORT[a-1][2]);
            }
            case SEAL->{
                if(a==3){deferrals++;sealDay=c.day()+28;}
                else{
                    seal=a;
                    if(a==2){morale(c,10);for(int n=0;n<8;n++)c.war.relate(CROWN,n,-15);}
                    if(a==4)c.gold-=S;
                }
                Folio.reply(c,CROWN,court,"第九枚印",NINTH[a==4?0:a-1][2]);
            }
            case RESTORE->{
                diaspora=false;
                if(a==1)loyal(c,10);
                if(a==2){
                    loyal(c,-10);
                    for(Party p:c.parties)if(p.kind==NOBLE&&p.faction==CROWN)trust(c,p.hero,10);
                }
                if(a==3){keptName=false;law=0;renew=issued=0;}
                Folio.reply(c,CROWN,seat(c),"复国",switch(a){
                    case 1->"老兵：“那我去叫人。有几个躲在后巷不敢出来，我让他们都回家。”";
                    case 2->"名单当天就交了上来。交名单的人站着不走，问自己算不算。";
                    default->"书吏卷起旧国书，另铺了一张。国名写上金穗，法令那一栏先空着。";
                });
            }
        }
    }
    boolean valid(Campaign c){
        if(bond==null||pass==null||exemption==null||waiver==null||bond.length!=9||pass.length!=9||
            exemption.length!=48||waiver.length!=48||old< -1||old>=8||inherited< -1||inherited>=8||
            court< -1||court>=48||route<0||route>6||law<0||law>3||born<0||born>c.day()||seal<0||seal>4||
            issued<0||issued>c.day()||
            sealDay<0||delay<0||deferrals<0||deferrals>2||verdict<0||verdict>4||edition<0||
            (acknowledged&~255)!=0||((autonomy|foundation)>>>48)!=0||formerName==null||formerName.length()>72)return false;
        for(int i:bond)if(i<0)return false;
        return orders!=null&&orders.valid(c)&&commons!=null&&commons.valid(c);
    }
}
