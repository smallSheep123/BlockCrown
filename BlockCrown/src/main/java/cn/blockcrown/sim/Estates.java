package cn.blockcrown.sim;

import java.util.List;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Eight domestic crises. Persist only causes, decisions and dates, not their text.
 * The war and the personal chapters remain authoritative for live conditions. */
public final class Estates {
    private static final int FIRST=600;
    private static final int QUIET=0,OPEN=1,MEDIATED=2,FROZEN=3,ATTACK=4,RECHECK=5,HELD=6,DONE=7,CLOSED=8;
    private static final int HUNGER=1,GATE=2,ROPES=4;
    private static final int MEDIATE=1,CROWN_SIDE=2,GENERAL_SIDE=3,INDEPENDENT=4,ADVANCE=5;
    private static final String[] TITLE={"砾丘闭门","两督推举","换粮契","荒钟逼宫","桶箍之冬","停印","还印","八束火"};
    private static final String[] OPENING={
        "芮娜关了砾丘镇的城门，只留一条路，放当兵的回家。",
        "守关的要选赫罗，跑船的要选莫德。河誓人把两只票箱搬上码头，叫大伙儿投票。",
        "乌尔夫私自签了张换粮契，拿林子里最老的那棵树抵账。女王一眼认出了他的字。",
        "格兰的旧部闯进大厅，剑还在鞘里，人已经把门口堵住了。",
        "玛蕾克把最后一块军粮掰开分了，指着地图上的桶箍村，说粮在那边。",
        "安瑟锁了印盒，不肯盖章。碧湾的饷银和货款一下子全停了。",
        "伊莎伸手要印。萨弥尔把印攥在手里，摸了好一会儿，没有马上给。",
        "阿莉芙点了八束火，七部各领一束。剩下那束，她说给没有部族的人。"
    };
    private static final String[] ANSWER={"",
        "两人谁也没认错，好歹肯坐下来了。今晚先不吵。",
        "你当众站到了王座这边。将军的人都看在眼里。",
        "你当众站到了将军这边。王座上的人扭过头，没再看你。",
        "他们还在厅里吵，你带着自己的人走了。",
        "你垫上了军饷。安瑟把银子数了两遍，收下了：“印先放桌上。椅子谁来坐，你们现在就定。”"
    };
    private static final String[][] NEWS={
        {"芮娜接了侯印，头一道命令就是叫人回去，先把麦子收完。","奥德里克还当他的侯爵，军令交给了芮娜。芮娜接过去，一个谢字也没说。",
            "芮娜被免了职。她出城那天，砾丘的人都在地里低头干活，没人敢送。"},
        {"赫罗连任。他说墙还得接着修，莫德说船也还得接着跑。","莫德当选。灰帆船队出了港，这回没带兵，送的是和书。",
            "两边票数一样，谁也不肯让。河誓从此有两位总督，议事的桌子也换了张长的。"},
        {"银杉把赛尔交了出去。押送的队伍穿过林子，路边站满了人，没人替他说话。","女王在换粮契上补了签名。粮船到了，林子里最老的那棵树也砍了。",
            "乌尔夫离开了林子。守门人等他走远了，才把门关上。","银杉没找到赛尔，只交出他的账册，还捎来一句话：这事早该说的。",
            "银杉派人来要赛尔。人在你手里，王廷只好先把他的账册交出去。","赛尔早就逃出了林子。银杉交出他的账册，别的什么也不肯说。"},
        {"斐里斯保住了位子，格兰被软禁在家。门外多了两个站岗的，都是他的旧部。","格兰戴上了冠。他坐下之前，先回头看了看门口。"},
        {"霜隘拿下了桶箍村。士兵顾不上换旗，先去搬粮。","铎林当众承认，冬天是他算错了。第九仓开了门，大家忙着领粮，没人骂他。",
            "桶箍村没打下来。霜隘的口粮又减了，一块面包要切成四份。","玛蕾克让了步，开了军仓。当晚城里好些人家又生起了火。",
            "铎林交回官印，卷起星图走了。那晚天晴，观星台上没有人。"},
        {"芙岚留任。她先掏钱赔了粮，又到议会上认了错，脸色很不好看。","行会接管了执政厅。椅子还是那把，坐的人每周换一个。"},
        {"萨弥尔还了印。伊莎接过来，头一道命令就是请他别走。","欠饷送到了琥珀关。守军点完钱，把吊桥放了下来。",
            "琥珀关挂出白旗，说不是投降，只是眼下谁也不帮。","萨弥尔放下了吊桥。他没要银子，只说守关的日子有多苦，叫王庭别忘了。"},
        {"托岚还是大汗，不过帐里的椅子围成了一圈，谁都能说话。他坐在当中，浑身不自在。","托岚摘下长角，交给阿莉芙。阿莉芙没戴，叫人挂在了大帐外头。"}
    };
    private int[] phase=new int[8],until=new int[8],cause=new int[8],vote=new int[8],outcome=new int[8];
    private int[] vacated=new int[8],deputies=filled(8,-1);
    private int crownDeputy=-1;
    private int lastLoss,amberUntil,stampUntil,deferred;
    private boolean bell,sealResolved,sairDelivered;
    public Estates(){}

    private static boolean country(int side){return side>=0&&side<8;}
    private static boolean settledByPlayer(Campaign c,int side){
        return c.stories.stage(8+KING[side])>=3||c.stories.stage(8+GENERAL[side])>=3;
    }
    private static int post(Campaign c,int side){
        int seat=SEATS[GENERAL[side]];
        if(c.sites.get(seat).faction==side)return seat;
        var p=lord(c,GENERAL[side]);
        if(p!=null&&p.faction==side)return closest(c,p.x,p.y,side,true);
        return WarRoutes.capital(c,side);
    }
    private static boolean present(Campaign c,int side){
        return here(c,WarRoutes.capital(c,side))||here(c,post(c,side))||c.career.realm==side&&c.career.rank>=5;
    }
    private int venue(Campaign c,int side){
        int at=post(c,side);
        return here(c,at)?at:WarRoutes.capital(c,side);
    }
    private String opening(Campaign c,int side){
        if(phase[side]==RECHECK)return "霜隘的口粮又减了，一块面包要切成四份。四周后再看。";
        if(phase[side]==MEDIATED)return "两人谁也没认错，好歹肯坐下来了。八周后再看。";
        if(phase[side]==ATTACK)return "霜隘的兵拔营出发，直奔桶箍村而去。";
        if(side==0&&c.sites.get(12).faction!=0)return "芮娜把征兵的文书扣下了，一个人也没往军营送。";
        if(side==4&&(cause[side]&HUNGER)==0)return "铎林关了霜镜城的城门，把粮仓钥匙往桌上一放，不肯再听调遣。";
        if(side==6&&(cause[side]&GATE)==0)return "琥珀关收起了吊桥。萨弥尔传话出来：“守关的弟兄欠饷多日，先把饷银送来。”";
        return OPENING[side];
    }
    public boolean acted(int side){return country(side)&&(phase[side]==DONE||phase[side]==CLOSED);}
    public int outcome(int side){return country(side)?outcome[side]:0;}
    public boolean sealReturned(){return outcome[6]==1;}
    public boolean sairDelivered(){return sairDelivered;}
    public boolean split(Campaign c,int side){
        return country(side)&&phase[side]!=QUIET&&!acted(side)&&!settledByPlayer(c,side);
    }
    public boolean indemnity(){return outcome[5]==1;}
    public boolean frozen(Campaign c,int side){return side==5&&c.day()<stampUntil;}
    public boolean neutral(Campaign c,int site){return site==36&&c.day()<amberUntil;}
    /** G6-3 consumes the survivors of the palace encounter once. His banner
     * and his party change together; the gate's garrison is a separate force. */
    public boolean secede(Campaign c,int survivors){
        int side=6,hero=GENERAL[side],queen=KING[side];
        var column=lord(c,hero);
        if(sealResolved||sealReturned()||column==null||column.faction!=side||c.compact.absent(c,hero)||
            c.compact.absent(c,queen)||c.sites.get(CAPITAL[side]).faction!=side)return false;
        sealResolved=true;amberUntil=0;cancel(c,side);
        int id=c.parties.indexOf(column);
        if(c.career.join==id||c.tracking==id)c.halt();
        if(c.career.attached==id){c.career.detach();c.halt();}
        if(c.resumeCompany==id)c.clearRoute();
        if(c.career.realm==side&&c.career.patron==hero)c.career.patron=queen;
        c.compact.decrees.pledged&=~(1<<hero);
        c.compact.ruler(c,side,queen);
        for(var site:c.sites)if(site.faction==side&&site.lord==hero)site.lord=queen;
        var court=c.war.nations[side];
        if(court.general==hero)court.target=court.general=-1;
        if(court.raider==hero)court.raid=court.raider=-1;
        if(court.decreeHero==hero)court.decree=court.decreeHero=court.decreeSite=-1;
        recall(c,column);column.count=Math.max(0,survivors);
        var gate=c.sites.get(AMBER_GATE);
        if(gate.faction!=side){
            c.compact.absentUntil(c,hero,Compact.EXILE,-1);
            return false;
        }
        c.domain.clearSite(c,AMBER_GATE);
        c.compact.decrees.occupied(AMBER_GATE);
        if(c.career.grant==AMBER_GATE)c.career.grant=-1;
        c.domain.amberFoe=side;
        gate.faction=AMBER;gate.lord=hero;gate.protectedUntil=0;
        c.war.changed(c,AMBER_GATE,AMBER);
        var palace=c.sites.get(CAPITAL[side]);
        column.faction=AMBER;column.origin=AMBER_GATE;
        column.x=palace.x;column.y=palace.y;
        column.inactiveUntil=0;column.readyAt=c.time;
        column.destination=AMBER_GATE;column.intent=Strategy.GUARD;
        if(column.count>0)column.path=c.route(column.x,column.y,gate.x,gate.y);
        WorldAI.divert(c,AMBER_GATE);
        c.compact.news(c,side,AMBER_GATE,TITLE[side],"琥珀关反了，不再听琥砂王庭的号令。两边都在调兵，内战开始了。");
        WarPlans.decide(c,side);
        return true;
    }
    /** The surviving guard marches home once. It cannot draw troops from
     * either the national muster or the garrison, even after a defeat. */
    void guardGate(Campaign c,Campaign.Party p){
        if(p.count<=0||p.readyAt>c.time)return;
        var gate=c.sites.get(AMBER_GATE);
        if(p.x==gate.x&&p.y==gate.y)return;
        if(p.path.isEmpty()){
            p.path=c.route(p.x,p.y,gate.x,gate.y);
            if(p.path.isEmpty()){p.readyAt=c.time+Campaign.PER_DAY;return;}
        }
        var next=c.advance(p.x,p.y,p.path,WorldAI.speed(p));
        p.x=next.x();p.y=next.y();
    }
    // The two leaders start the scene inside the same palace. The automatic
    // field encounter starts on the road, not on that shared departure tile.
    static boolean leavingCourt(Campaign c,Campaign.Party p){
        if(p.faction!=AMBER||p.destination!=AMBER_GATE)return false;
        var palace=c.sites.get(CAPITAL[6]);
        return Math.hypot(p.x-palace.x,p.y-palace.y)<=1.5;
    }
    void gateTaken(Campaign c){
        if(c.domain.amberFoe<0)return;
        var court=c.war.nations[c.domain.amberFoe];
        if(court.target==AMBER_GATE){
            court.target=court.general=-1;court.policy=REST;
            if(court.top[0]==AMBER_GATE)court.top[0]=-1;
        }
        if(court.decreeSite==AMBER_GATE)court.decree=court.decreeSite=court.decreeHero=-1;
        c.domain.amberFoe=FREE;
        int hero=GENERAL[6];
        var column=lord(c,hero);
        if(column!=null&&column.faction==AMBER){
            c.compact.absentUntil(c,hero,Compact.EXILE,-1);
            column.faction=6;
        }
    }
    public boolean stopped(Campaign c,int site){
        return neutral(c,site)||site==12&&phase[0]==OPEN&&c.sites.get(12).faction==0;
    }
    int modifier(int side,int plan){
        if(!country(side))return 0;
        return switch(side){
            case 0,5->outcome[side]==2&&plan==PEACE?10:0;
            case 1->outcome[side]==1&&plan==HOLD?5:0;
            case 3->outcome[side]==2&&plan==SIEGE?5:0;
            case 7->outcome[side]==1&&plan==HOLD?10:outcome[side]==2&&plan==PEACE?15:0;
            default->0;
        };
    }
    void loss(Campaign c,int side,int site){
        if(side==0)lastLoss=WarCouncil.week(c);
        if(side==3&&site==15)bell=true;
        if(site==34&&phase[4]==ATTACK)finishWinter(c,c.sites.get(34).faction==4);
    }
    void attack(Campaign c,int site){
        if(site==15&&c.sites.get(site).faction==3)bell=true;
    }
    private static boolean canReturn(Campaign c,int authority){
        return WarCouncil.week(c)>=17&&authority>=(c.stories.stage(8+KING[6])>=2?55:65);
    }
    private boolean trigger(Campaign c,int side){
        Nation n=c.war.nations[side];
        return n.discord>=80||switch(side){
            case 0,1->n.wear>=60;
            case 2->n.food<30||n.wear>=70;
            case 3->n.wear>=75||bell||c.domain.besieger(c,15)>=0&&c.sites.get(15).faction==3;
            case 4->c.war.hunger(4)>=2;
            case 5->n.treasury<S;
            case 6->canReturn(c,n.authority);
            case 7->c.war.streakLost(7)>=2||c.fronts.ropes()>=0&&c.fronts.ropes()<=2;
            default->false;
        };
    }
    private void recordCause(Campaign c,int side){
        cause[side]=0;
        Nation n=c.war.nations[side];
        if(side==2&&n.food<30||side==4&&c.war.hunger(4)>=2)cause[side]|=HUNGER;
        if(side==6&&canReturn(c,n.authority))cause[side]|=GATE;
        if(side==7&&c.fronts.ropes()>=0&&c.fronts.ropes()<=2)cause[side]|=ROPES;
    }
    private void start(Campaign c,int side){
        deferred&=~(1<<side);
        if(phase[side]==HELD&&vote[side]!=0){resolve(c,side);return;}
        if(side==3&&c.compact.detained(7)==Compact.PRISON){
            if(phase[3]!=HELD)c.compact.news(c,3,15,TITLE[3],"格兰还关在敌营里。旧部忙着凑赎金，王冠的事先放一放。");
            phase[3]=HELD;return;
        }
        recordCause(c,side);
        if(side==5)stampUntil=c.day()+28;
        phase[side]=OPEN;until[side]=c.day()+7;
        if(present(c,side))c.compact.news(c,side,venue(c,side),TITLE[side],opening(c,side));
        else resolve(c,side);
    }
    private void cancel(Campaign c,int side){
        deferred&=~(1<<side);
        if(side==4&&phase[side]==ATTACK)endMarch(c);
        if(side==5)stampUntil=0;
        phase[side]=CLOSED;until[side]=0;
    }
    public void week(Campaign c){
        for(int side=0;side<8;side++){
            if(acted(side))continue;
            if(settledByPlayer(c,side)){cancel(c,side);continue;}
            if(c.domain.lands(c,side)==0)continue;
            if(c.stories.holdCouncil(c,side)){
                if(phase[side]==QUIET&&trigger(c,side))deferred|=1<<side;
                continue;
            }
            if(phase[side]==OPEN||phase[side]==MEDIATED||phase[side]==FROZEN||phase[side]==ATTACK||phase[side]==RECHECK){
                due(c,side);continue;
            }
            if(phase[side]==HELD&&c.compact.detained(7)==Compact.PRISON)continue;
            if((phase[side]==HELD||trigger(c,side))&&c.compact.reserve(c,side))start(c,side);
        }
    }
    void day(Campaign c){
        var river=c.war.nations[c.compact.decrees.effective(1)];
        if(outcome[1]==3)river.discord=Math.min(50,river.discord);
        if(amberUntil>0&&c.day()>=amberUntil){
            amberUntil=0;
            c.compact.news(c,6,36,TITLE[6],"琥珀关又升起了琥砂的旗。这八周的事，两边都装作没发生过。");
        }
        for(int side=0;side<8;side++){
            if(vacated[side]>0&&c.day()>=vacated[side])appoint(c,side);
            if(acted(side)||phase[side]==QUIET&&(deferred&1<<side)==0)continue;
            if(settledByPlayer(c,side)||c.domain.lands(c,side)==0){cancel(c,side);continue;}
            if(c.stories.holdCouncil(c,side))continue;
            if(phase[side]==QUIET){
                if(c.compact.reserve(c,side))start(c,side);
                continue;
            }
            // On council mornings apply the new harvest and war weariness first.
            if(c.war.lastWeek==WarCouncil.week(c))due(c,side);
        }
    }
    private void due(Campaign c,int side){
        if(c.stories.holdCouncil(c,side))return;
        if(phase[side]==ATTACK&&!canMarch(c)){finishWinter(c,c.sites.get(34).faction==4);return;}
        if(until[side]<=0||until[side]>c.day())return;
        switch(phase[side]){
            case OPEN,FROZEN->resolve(c,side);
            case MEDIATED->{
                if(trigger(c,side)){recordCause(c,side);resolve(c,side);}
                else phase[side]=DONE;
            }
            case ATTACK->finishWinter(c,c.sites.get(34).faction==4);
            case RECHECK->{
                if(c.war.nations[4].food<10)granary(c);
                else phase[side]=DONE;
            }
            default->{}
        }
    }
    private void result(Campaign c,int side,int code){
        phase[side]=DONE;until[side]=0;outcome[side]=code;
        String line=NEWS[side][code-1];
        if(side==6&&(cause[side]&GATE)!=0){
            if(code==4)line="萨弥尔把印收了回去。伊莎没再要，只说了句：“那就再等等。”";
            if(code==2)line="伊莎没能要回印。王庭先把琥珀关的欠饷补上，守军点完钱，没再说什么。";
        }
        c.compact.news(c,side,venue(c,side),TITLE[side],line);
    }
    private static void peace(Campaign c,int side){
        c.war.proposal(c,side,PEACE,-1,7);
        if(c.domain.hostile(side,c.compact.decrees.effective(rival(side))))c.fronts.petition(c,side);
    }
    private static void loyalty(Campaign c,int side,int change){
        var n=c.war.nations[side];n.loyalty=bound(n.loyalty+change);
        for(int id=0;id<c.sites.size();id++)if(c.sites.get(id).faction==side)c.war.allegiance(id,change);
    }
    private void retire(Campaign c,int hero,int status){
        c.compact.absentUntil(c,hero,status,status==Compact.EXILE?112:-1);
        if(status!=Compact.EXILE)vacated[hero/2]=c.day()+112;
    }
    private void appoint(Campaign c,int side){
        if(c.mission.active())return;
        // In the successful palace coup it was the former king who lost his
        // office. A different officer held for ransom still owns his company.
        int hero=side==3&&outcome[3]==2?KING[side]:GENERAL[side];
        int status=c.compact.detained(hero);
        if((status!=Compact.RETIRED&&status!=Compact.HOUSE)||deputies[side]>=0){vacated[side]=0;return;}
        int post=WarRoutes.capital(c,side);
        if(post<0||WarEconomy.exposed(c,post))return;
        var seat=c.sites.get(post);
        // Transfer real soldiers, preserving every existing party index. If
        // the company was wiped out, even the deputy needs a paid local levy.
        int troops=c.war.handOver(hero);
        if(troops<=0)troops=WarEconomy.levy(c,seat,post,6);
        if(troops<=0)return;
        var p=new Campaign.Party(Campaign.FACTIONS[side]+"副将",2,side,troops,post,seat);
        p.purse=0;p.intent=Strategy.PATROL;
        deputies[side]=c.parties.size();vacated[side]=0;
        c.parties.add(p);
    }
    private int deputyIndex(int side){
        return side==CROWN?crownDeputy:country(side)?deputies[side]:-1;
    }
    boolean deputy(Campaign c,Campaign.Party p){
        int at=deputyIndex(p.faction);
        return at>=0&&at<c.parties.size()&&c.parties.get(at)==p;
    }
    /** Only this anonymous office has a generated national title. Keep named patrols intact. */
    boolean titleDeputy(Campaign c){
        if(crownDeputy<0||crownDeputy>=c.parties.size())return false;
        var p=c.parties.get(crownDeputy);
        String title=c.country(CROWN)+"副将";
        if(p.kind!=2||p.faction!=CROWN||title.equals(p.name))return false;
        p.name=title;
        return true;
    }
    /** Move an existing anonymous company in place, before ordinary patrols
     * change flags. A vacancy is not an army and cannot be inherited twice. */
    public void inherit(Campaign c,int former,int successor){
        if(!country(former)||!pair(former,successor))return;
        vacated[former]=0;
        int at=deputies[former];
        if(at<0||at>=c.parties.size())return;
        var p=c.parties.get(at);
        if(p.kind!=2||p.faction!=former)return;
        deputies[former]=-1;
        boolean officer=deputyIndex(successor)<0;
        if(officer){
            if(successor==CROWN)crownDeputy=at;
            else deputies[successor]=at;
        }
        p.faction=successor;p.name=Campaign.FACTIONS[successor]+(officer?"副将":"巡骑");
        int ready=p.readyAt;
        WarCouncil.recall(c,p);
        p.readyAt=Math.max(ready,p.readyAt);
    }
    private static void standDown(Campaign c,int side,int percent){
        int gone=c.war.armed(c,side)*percent/100;
        for(var p:c.parties)if(gone>0&&p.faction==side&&available(c,p)){
            int take=Math.min(gone,Math.max(0,p.count-1));
            p.count-=take;gone-=take;
        }
    }
    private void resolve(Campaign c,int side){
        if(acted(side)||c.stories.holdCouncil(c,side))return;
        if(settledByPlayer(c,side)){cancel(c,side);return;}
        Nation n=c.war.nations[side];
        int lean=vote[side]==CROWN_SIDE?1:vote[side]==GENERAL_SIDE?-1:0;
        int power=n.authority+20*lean;
        int prior=n.ruler;
        boolean present=ServiceColours.commander(c,side)>=0;
        switch(side){
            case 0->{
                int wear=n.wear-20*lean;
                if(power<40||wear>=80&&lastLoss>0&&lastLoss>WarCouncil.week(c)-4){
                    c.compact.ruler(c,0,1);n.discord=20;result(c,0,1);peace(c,0);
                }else if(wear>=60){
                    n.discord=bound(n.discord-30);result(c,0,2);
                }else{
                    retire(c,1,Compact.RETIRED);loyalty(c,0,-15);n.discord=40;result(c,0,3);
                }
            }
            case 1->{
                int verdict=c.war.wins(c,1)-c.war.losses(c,1)+lean;
                if(verdict>0){
                    c.compact.ruler(c,1,3);n.authority=bound(n.authority+10);result(c,1,1);
                }else if(verdict<0){
                    c.compact.ruler(c,1,2);n.wear=bound(n.wear-10);result(c,1,2);peace(c,1);
                }else{
                    n.discord=Math.min(50,n.discord);result(c,1,3);
                }
            }
            case 2->{
                if(n.wear-(lean>0?20:0)>=70){
                    int where=c.stories.sairWhere();
                    sairDelivered=where==0;
                    result(c,2,switch(where){case 0->1;case 1->5;case 2->6;default->4;});
                    int ridge=c.compact.decrees.effective(0);
                    if(c.domain.hostile(ridge,2)){
                        c.war.pause(c,2,ridge,28);
                        c.fronts.petition(c,2);
                    }
                }else if(n.food+20*lean<30){
                    int paid=Math.min(2,n.treasury/S),port=c.compact.decrees.effective(5);
                    n.treasury-=S*paid;c.war.nations[port].treasury+=S*paid;
                    n.food+=10*paid;c.war.relate(2,port,5);result(c,2,2);
                }else{
                    retire(c,5,Compact.EXILE);loyalty(c,2,-10);n.authority=bound(n.authority+5);result(c,2,3);
                }
            }
            case 3->{
                if(c.compact.detained(7)==Compact.PRISON){
                    phase[3]=HELD;until[3]=0;
                    c.compact.news(c,3,15,TITLE[3],"老狮还关在敌营里。旧部忙着凑赎金，王冠的事先搁下了。");
                }else if(power>=50){
                    retire(c,7,Compact.HOUSE);n.morale=bound(n.morale-10);n.discord=40;result(c,3,1);
                }else{
                    c.compact.ruler(c,3,7);retire(c,6,Compact.HOUSE);n.morale=bound(n.morale+10);result(c,3,2);
                }
            }
            case 4->{
                if((cause[4]&HUNGER)!=0){
                    if(canMarch(c)){
                        // Give the real company one assembly week and one
                        // marching week. A forced peace ends the attempt early.
                        c.war.snowRoad=true;phase[4]=ATTACK;until[4]=c.day()+14;
                        c.war.proposal(c,4,TAKE,34,7);
                    }else finishWinter(c,false);
                }else if(lean<0||lean==0&&(WarCouncil.week(c)-1)/4%4==3){
                    n.food+=10;n.morale=bound(n.morale-10);n.discord=bound(n.discord-30);result(c,4,4);
                }else{
                    retire(c,9,Compact.RETIRED);loyalty(c,4,-8);n.discord=40;result(c,4,5);
                }
            }
            case 5->{
                if(stampUntil>c.day()){phase[5]=FROZEN;until[5]=stampUntil;return;}
                if(power>=50){n.discord=bound(n.discord-30);result(c,5,1);}
                else{n.ruler=-1;n.treasury+=2*S;loyalty(c,5,-10);result(c,5,2);}
            }
            case 6->{
                if(canReturn(c,power)){
                    c.compact.ruler(c,6,13);n.authority=bound(n.authority+10);n.discord=bound(n.discord-20);
                    result(c,6,1);
                }else if(lean<0||n.treasury>=3*S){
                    if(lean>=0)n.treasury-=3*S;
                    n.discord=bound(n.discord-40);result(c,6,lean<0?4:2);
                }else{
                    if(c.sites.get(36).faction==6){
                        amberUntil=c.day()+56;
                        var gate=c.sites.get(36);
                        gate.protectedUntil=Math.max(gate.protectedUntil,(amberUntil-1)*Campaign.PER_DAY);
                        c.domain.clearSite(c,36);
                    }
                    n.discord=50;result(c,6,3);
                }
            }
            case 7->{
                if(power>=60){n.discord=bound(n.discord-40);result(c,7,1);}
                else{
                    c.compact.ruler(c,7,15);
                    if((cause[7]&ROPES)==0&&!(c.fronts.ropes()>=0&&c.fronts.ropes()<=2))standDown(c,7,15);
                    result(c,7,2);
                }
            }
            default->throw new IllegalArgumentException("country");
        }
        if(phase[side]==DONE)RanksTalk.verdict(c,side,prior,present);
    }
    private boolean canMarch(Campaign c){
        int defender=c.compact.decrees.effective(5);
        return c.sites.get(34).faction==defender&&c.domain.hostile(4,defender)&&c.war.truce(4,defender)<=c.day()&&
            (phase[4]==ATTACK||c.compact.congress.warAllowed(c,4,defender));
    }
    private void endMarch(Campaign c){
        c.war.snowRoad=false;
        var n=c.war.nations[4];
        if(n.decree==TAKE&&n.decreeSite==34){
            n.decree=n.decreeSite=-1;n.decreeUntil=0;
            if(n.target==34)n.target=n.general=-1;
        }
    }
    private void granary(Campaign c){
        if(c.fronts.ninth(c))result(c,4,2);
        else{
            phase[4]=DONE;until[4]=0;outcome[4]=2;
            c.compact.news(c,4,venue(c,4),TITLE[4],"铎林当众承认，冬天是他算错了。第九仓早就开过，这回谁也没法再拿它说事。");
        }
        peace(c,4);
    }
    private void finishWinter(Campaign c,boolean won){
        boolean sent=phase[4]==ATTACK,peace=!c.domain.hostile(4,c.compact.decrees.effective(5));
        endMarch(c);
        Nation n=c.war.nations[4];
        if(won){
            n.food+=20;n.wear=bound(n.wear+3);result(c,4,1);
        }else if(n.wear>=65)granary(c);
        else{
            n.wear=bound(n.wear+8);
            phase[4]=RECHECK;until[4]=c.day()+28;outcome[4]=3;
            String line=!sent?"桶箍村那趟没去成。霜隘的口粮又减了，一块面包要切成四份。":
                peace?"去桶箍村的兵半路给叫了回来。霜隘的口粮又减了，一块面包要切成四份。":NEWS[4][2];
            c.compact.news(c,4,34,TITLE[4],line);
        }
    }
    private boolean availableAt(Campaign c,int side){
        return country(side)&&until[side]>c.day()&&(phase[side]==OPEN||phase[side]==FROZEN)
            &&present(c,side)&&!settledByPlayer(c,side)&&!c.stories.holdCouncil(c,side);
    }
    private String blocked(Campaign c,int side,int action){
        if(!availableAt(c,side))return "当前无法处理";
        if(action==ADVANCE&&side==5&&frozen(c,5))return missing(c,3*S);
        if(phase[side]!=OPEN)return "等待表决";
        return switch(action){
            case MEDIATE->c.career.rank<3?"队正以上":
                c.audience.bonds[KING[side]].trust<10||c.audience.bonds[GENERAL[side]].trust<10?
                "双方交情各需 10 点":(cause[side]&HUNGER)!=0?missing(c,S):"";
            case CROWN_SIDE,GENERAL_SIDE->c.career.realm==side&&c.career.rank>=3||renown(c.renown)>=4?
                "":"本国队正以上或声望达到 60 点";
            case INDEPENDENT->c.career.realm==side&&c.compact.decrees.canFound(c)?"":"须符合本国独立建国条件";
            default->"无此选择";
        };
    }
    public void choose(Campaign c,int id,int action){
        int side=id-FIRST;
        if(c.encounter>=0||c.domain.underArms()||c.mission.active()||!country(side)||!blocked(c,side,action).isEmpty())return;
        int former=c.war.nations[side].ruler;
        if(action==ADVANCE){
            c.gold-=3*S;stampUntil=0;
        }else{
            if(action==INDEPENDENT&&!c.compact.decrees.found(c))return;
            vote[side]=action;
        }
        if(action==MEDIATE){
            Nation n=c.war.nations[side];
            n.discord=bound(n.discord-30);
            if((cause[side]&HUNGER)!=0){c.gold-=S;n.food+=10;}
            phase[side]=MEDIATED;until[side]=c.day()+56;
        }else{
            if(action==CROWN_SIDE||action==GENERAL_SIDE){
                trust(c,KING[side],action==CROWN_SIDE?15:-30);
                trust(c,GENERAL[side],action==GENERAL_SIDE?15:-30);
            }
            resolve(c,side);
        }
        boolean appointed=action==GENERAL_SIDE&&former!=GENERAL[side]&&c.war.nations[side].ruler==GENERAL[side];
        c.note(appointed?"你当众站到了将军这边。散场时，将军隔着人群朝你点了点头。":ANSWER[action]);
    }
    public boolean attention(Campaign c){
        for(int side=0;side<8;side++)if(availableAt(c,side))return true;
        return false;
    }
    private String status(Campaign c,int side){
        String step=switch(phase[side]){
            case OPEN->"待议";case FROZEN->"停印";case ATTACK->"桶箍村";
            case MEDIATED,RECHECK->"复议";default->"已决";
        };
        return step+"，剩余 "+Math.max(0,until[side]-c.day())+" 天";
    }
    private boolean visible(Campaign c,int side){
        return country(side)&&until[side]>c.day()&&phase[side]>=OPEN&&phase[side]<=RECHECK&&
            !settledByPlayer(c,side)&&(present(c,side)||vote[side]!=0);
    }
    public void list(Campaign c,List<Entry> out){
        for(int side=0;side<8;side++)if(visible(c,side))
            out.add(new Entry(FIRST+side,TITLE[side],status(c,side),side,availableAt(c,side)));
    }
    private Stories.Option button(Campaign c,int side,int action,String label,String hint){
        int edition=until[side]*8+phase[side];
        return option(FIRST+side,edition,action,label,hint,blocked(c,side,action));
    }
    public Sheet page(Campaign c,int id){
        int side=id-FIRST;
        if(!visible(c,side))return null;
        int k=KING[side],g=GENERAL[side],hero=c.compact.actor(c,g);
        int seat=WarRoutes.capital(c,side),quarters=post(c,side);
        if(seat<0)return null;
        String where=c.sites.get(seat).name;
        if(quarters>=0&&quarters!=seat)where+="或"+c.sites.get(quarters).name;
        var n=c.war.nations[side];
        String[] lines={
            opening(c,side),
            BookRows.line("王权",n.authority+" 点"),BookRows.line("离心",n.discord+" 点"),
            BookRows.line("厌战",n.wear+" 点"),BookRows.line("粮储",n.food/10+"."+n.food%10+" 周"),
            BookRows.line("与"+LORDS[k]+"的交情",c.audience.bonds[k].trust+" 点"),
            BookRows.line("与"+LORDS[g]+"的交情",c.audience.bonds[g].trust+" 点"),
            BookRows.line("办理地点",where),BookRows.line("当前进度",status(c,side))
        };
        var options=new java.util.ArrayList<Stories.Option>();
        if(phase[side]==OPEN){
            options.add(button(c,side,MEDIATE,"居中调停","离心 −30 点，8 周后复议"+((cause[side]&HUNGER)!=0?"，需付 120 银换取 1 周粮食":"")));
            options.add(button(c,side,CROWN_SIDE,"支持"+LORDS[k],"统治者交情 +3 点，将军交情 −6 点"));
            options.add(button(c,side,GENERAL_SIDE,"支持"+LORDS[g],"将军交情 +3 点，统治者交情 −6 点"));
            options.add(button(c,side,INDEPENDENT,"趁机自立","建立金穗王国，原国按缺席处理"));
        }
        if(frozen(c,side))options.add(button(c,side,ADVANCE,"垫付军饷","支付 360 银后立即表决"));
        return new Sheet(TITLE[side],nation(side),lines,venue(c,side),side,hero<0?-1:8+hero,
            options.toArray(Stories.Option[]::new));
    }
    public boolean valid(Campaign c){
        if(c==null||stampUntil<0||amberUntil<0||lastLoss<0)return false;
        int foe=c.domain.amberFoe;
        if(foe!=FREE&&foe!=6&&foe!=CROWN)return false;
        if(foe>=0&&!sealResolved)return false;
        int banners=0;
        for(var p:c.parties)if(p.faction==AMBER){
            if(p.kind==NOBLE&&p.hero==GENERAL[6]&&p.origin==AMBER_GATE)banners++;
            else if(p.kind!=Dominion.GATE||p.origin!=AMBER_GATE||p.count>0&&foe<0)return false;
        }
        if(banners!=(foe>=0?1:0))return false;
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            if((s.faction==AMBER)!=(foe>=0&&i==AMBER_GATE)||s.faction==AMBER&&s.lord!=GENERAL[6])return false;
        }
        for(int[] a:new int[][]{phase,until,cause,vote,outcome,vacated,deputies})if(a==null||a.length!=8)return false;
        if((deferred&~255)!=0||crownDeputy < -1||crownDeputy>=c.parties.size())return false;
        if(crownDeputy>=0){
            var p=c.parties.get(crownDeputy);
            if(p==null||p.kind!=2||p.faction!=CROWN)return false;
        }
        for(int side=0;side<8;side++){
            if(phase[side]<0||phase[side]>CLOSED||until[side]<0||cause[side]<0||cause[side]>7||
                outcome[side]<0||outcome[side]>NEWS[side].length||vote[side]<0||vote[side]>INDEPENDENT||
                vacated[side]<0||deputies[side]<-1||deputies[side]>=c.parties.size())return false;
            if(deputies[side]>=0){
                var p=c.parties.get(deputies[side]);
                if(p==null||p.kind!=2||p.faction!=side)return false;
            }
        }
        return true;
    }
}
