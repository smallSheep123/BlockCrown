package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.Campaign.Site;
import static cn.blockcrown.sim.Dominion.*;

/** Deliberation is deliberately much slower than the movement tick. All information is
 * local to the campaign. A decision picks one destination before asking the atlas for a path. */
public final class Strategy {
    private Strategy(){}
    public static final int REST=0,PATROL=1,RECOVER=2,RELIEF=3,RAID=4,STORM=5,ORDER=6,STAFF=7,EVADE=8,HUNT=9,ESCORT=10,GUARD=11,MUSTER=12;
    private static final String[] ORDERS={"整队","巡防","补员","解围","截粮","攻城","奉令出征","增援","避匪绕道","追击","护商","应邀协防","集结"};
    public record Temperament(String name,int reserve,int risk,int reach,int aid,int fort,String saying) {}
    private static final Temperament[] TRAITS={
        new Temperament("先锋",12,16,285,74,48,"过桥别挤成一堆，会掉下去的。旗给我，我走前头。"),
        new Temperament("护民",15,6,220,158,5,"先把赶车的送出村子。人还在路上堵着，追什么追？"),
        new Temperament("逐利",14,8,238,92,-8,"先去问问，这条路明天还能不能走货。走不了货，我守着它做什么？"),
        new Temperament("守关",16,3,194,153,38,"我在关上熬过三个冬天。门该开多宽，不用谁来教我。"),
        new Temperament("谋攻",16,8,307,121,62,"先去弄清楚城里有几口井，再来跟我报带了多少箭。"),
        new Temperament("游猎",11,11,286,90,-18,"东西少带些，咱们走快点。别管告示上怎么写，看地上的车辙。"),
        new Temperament("破城",13,13,255,66,72,"那两匹驮马别动，是给木匠留的。撞车得靠它们拉。"),
        new Temperament("老练",17,4,263,131,29,"我年轻时军令背得一字不差，上了山照样迷路。听向导的吧。")
    };
    private static final int[] MIND={0,1,2,3,4,5,6,7,3,4,2,1,6,7,5,0};
    static int type(int id){return id>=0&&id<MIND.length?MIND[id]:7;}
    public static Temperament mind(int id){return TRAITS[type(id)];}
    public static String plan(Campaign c,Party p){
        if(p.kind==NOBLE&&c.compact.absent(c,p.hero))return switch(c.compact.detained(p.hero)){
            case Compact.PRISON->"被俘";
            case Compact.EXILE->"流亡";
            case Compact.HOUSE->"软禁";
            default->"卸任";
        };
        if(p.count==0)return "战败休整";
        if(p.faction==AMBER)return "驻守"+c.sites.get(AMBER_GATE).name;
        if(staleGuard(c,p))return ORDERS[REST];
        int a=p.camp>=0?p.camp:p.destination;
        if(p.denUntil>0&&Raid.hours(c,p)>0)return Raid.status(c,p);
        if(p.kind==1&&p.intent==HUNT)return "截路劫掠";
        if(p.kind==2&&p.intent==HUNT)return "追剿盗匪";
        if(p.kind==2&&p.intent==RECOVER)return "补员"+(a>=0&&a<c.sites.size()?"（"+c.sites.get(a).name+"）":"");
        if(p.kind==2&&p.intent==ESCORT)return "接应商队";
        if(p.intent==MUSTER&&p.destination<0)return ORDERS[MUSTER];
        String verb=p.kind==0&&p.intent==EVADE?"避匪绕道":p.kind==0?"行商":p.kind==1?"游荡":
            p.kind==2&&!c.compact.estates.deputy(c,p)?"巡逻":
            waitingForRelief(c,p)?"等候友军":
            p.camp>=0?"围攻":p.intent==STORM&&a>=0&&WarCouncil.side(p.faction)&&SiegeColumn.assigned(c,p,c.war.nations[p.faction])?
                (p.path.isEmpty()?"会师":"协攻"):p.intent==STORM&&a>=0&&!c.sites.get(a).town?"夺点":
            p.kind==SORTIE?"伏击":p.kind==GATE?"守门":ORDERS[Math.max(0,Math.min(ORDERS.length-1,p.intent))];
        return a>=0&&a<c.sites.size()?verb+"（"+c.sites.get(a).name+"）":verb;
    }
    private static boolean waitingForRelief(Campaign c,Party p){
        return p.intent==RELIEF&&p.readyAt>c.time&&p.destination>=0&&!p.path.isEmpty();
    }
    /** The movement order can outlive its promise until the next AI review.
     * Gate dispatch reports here without ever changing a path or an order. */
    static boolean staleGuard(Campaign c,Party p){
        return p.kind==NOBLE&&p.intent==GUARD&&p.faction!=AMBER&&p.camp<0&&
                (p.destination<0||c.audience.sentry(c,p)!=p.destination);
    }
    static boolean guarding(Campaign c,Party p){
        return p.kind==NOBLE&&p.intent==GUARD&&p.faction!=AMBER&&p.camp<0&&
                !staleGuard(c,p)&&atPost(c,p);
    }
    private static boolean atPost(Campaign c,Party p){
        if(p.destination<0||p.destination>=c.sites.size()||!p.path.isEmpty())return false;
        var town=c.sites.get(p.destination);
        return Math.hypot(p.x-town.x,p.y-town.y)<=1.5;
    }
    private static boolean strategyReport(Party p){
        return p.kind==NOBLE&&(p.intent==MUSTER||p.intent==RAID||p.intent==STORM);
    }
    /** Only the commander's own remarks in the noble register have a voice.
     * Captivity, camp timers, banners and campaign summaries are records. */
    public static boolean spokenReason(Campaign c,Party p){
        return p.kind==NOBLE&&p.faction!=AMBER&&p.count>0&&p.camp<0
            &&!c.compact.absent(c,p.hero)&&(!strategyReport(p)||!WarVoices.order(c,p).isEmpty());
    }
    public static String figures(Campaign c,Party p){
        return strategyReport(p)&&p.camp<0&&p.count>0&&!c.compact.absent(c,p.hero)?
            c.war.strategy(c,p.faction)+"，"+c.war.rationale(c,p.faction):"";
    }
    public static String reason(Campaign c,Party p){
        if(p.faction==AMBER)return Campaign.FACTIONS[AMBER]+"（"+LORDS[12]+"）";
        if(p.kind==NOBLE&&c.compact.absent(c,p.hero))return plan(c,p);
        if(p.kind==2&&c.compact.estates.deputy(c,p))return c.war.strategy(c,p.faction)+"，"+c.war.rationale(c,p.faction);
        if(p.count==0)return "主力已经溃散，正在寻找能收留伤兵的据点。";
        if(p.denUntil>0&&Raid.hours(c,p)>0)return "携带 "+p.purse+" 银，"+(Raid.night(c)?"夜哨 "+Raid.sentries(p.count)+" 人":"全营戒备")+"。击破后延迟三日重整。";
        if(p.kind==0)return p.intent==EVADE?"斥候说前头有埋伏。绕吧，多走半天，总比货全丢了强。":
            p.freight>0?"车里装着 "+p.freight+" 份"+Campaign.GOODS[p.good]+"，得赶在落市前送到。别挡道。":"这附近卖不上价，去前头的集市碰碰运气。";
        if(p.kind==1)return p.intent==HUNT?"瞧，有人落单了。抄近道，截住他们。":"都趴好，等下一辆车过来。";
        if(p.kind==SORTIE)return "藏在路边，等人走近。";
        if(p.kind==GATE)return "守在门后，没有出城。";
        if(p.kind==2&&p.intent==RECOVER)return plan(c,p)+"，现役 "+p.count+" 人";
        if(p.kind==2)return p.intent==ESCORT?"前头有人摇红布求救。快，跟我来！":p.intent==HUNT?"是贼人的马蹄印，还新鲜。跟紧点。":
            c.hour()<6||c.hour()>=19?"天黑成这样还得走。灯提高点，看着路边。":"沿路的村子都得走一遍，天黑前走不完又要挨骂。";
        if(p.camp>=0){
            int hours=(p.readyAt-c.time+Campaign.PER_HOUR-1)/Campaign.PER_HOUR;
            if(!c.sites.get(p.camp).town)
                return hours>0?"人马堵在村口，"+hours+" 小时内就会动手。":"人马堵在村口，随时可能动手。";
            return hours>0?"正在城外扎营备战，还要 "+hours+" 小时才能攻城。":"营寨已经扎好，随时可能攻城。";
        }
        if(strategyReport(p)){
            String spoken=WarVoices.order(c,p);
            return spoken.isEmpty()?figures(c,p):spoken;
        }
        return switch(p.intent){
            case GUARD->staleGuard(c,p)?mind(p.hero).saying():atPost(c,p)?"人我带来了，就守在这儿。到日子就得回去，我自己营里也缺人。":"我答应过去帮着守，就得去。还拿得动盾的，都跟我走。";
            case RECOVER->"名册上只剩 "+p.count+" 人，这怎么打？先把空额补上，再说出营的事。";
            case RELIEF->waitingForRelief(c,p)?"先等等后头那支，人凑齐了再过去。":"守军射出信来求救了。快些走，再晚就赶不上了。";
            case ORDER->"军令到了。叫弟兄们收拾东西，这就带队过去。";
            case STAFF->"城里缺哨兵。我挑几个老手过去，教教那些新兵怎么守夜，省得他们打盹误事。";
            default->mind(p.hero).saying();
        };
    }
    private static int dispatch(Party p,int where,int intent){
        p.intent=intent;return where;
    }
    private static boolean commanded(Campaign c,Party p){
        var d=c.domain;
        return d.armyOrder>=0&&d.armyOrder<c.sites.size()&&p.faction==c.career.realm&&c.time<d.orderUntil
            &&d.hostile(p.faction,c.sites.get(d.armyOrder).faction);
    }
    private static boolean freeRemnant(Campaign c,Party p){
        return WarCouncil.available(c,p)&&p.inactiveUntil<=c.time&&p.readyAt<=c.time+4*Campaign.PER_HOUR&&p.camp<0&&
            (c.career.attached<0||c.parties.get(c.career.attached)!=p)&&
            (c.career.join<0||c.parties.get(c.career.join)!=p)&&
            !commanded(c,p)&&c.audience.sentry(c,p)<0&&
            !(p.hero==7&&c.fronts.active(FrontEvents.B3));
    }
    /** A patrol or a second under-strength party may transfer its surplus to
     * a stationary lord. Use the same contact distance as a field battle.
     * Negative destination distinguishes this from assembling at a post. */
    static boolean remnants(Campaign c,Party donor){
        int side=donor.faction;
        var n=c.war.nations[side];
        boolean approaching=donor.intent==MUSTER&&donor.destination<0;
        if(!approaching&&(donor.rethink>c.time||donor.intent!=REST&&
            (donor.kind!=2||donor.intent!=PATROL)))return false;
        if(donor.count>1&&donor.readyAt<=c.time&&freeRemnant(c,donor)&&
            n.exile>c.day()+7&&n.general==-1&&n.food>=10&&n.restUntil<=c.day()&&
            !c.compact.budgetFrozen(c,side)&&!c.compact.congress.session(c)&&c.war.fighting(c,side)>0){
            if(approaching&&!donor.path.isEmpty()&&c.time<donor.rethink)return true;
            donor.rethink=c.time+Campaign.PER_DAY;
            Party chief=null;double best=Double.POSITIVE_INFINITY;
            int own=donor.kind==2&&!c.compact.estates.deputy(c,donor)?Integer.MAX_VALUE:
                mind(donor.hero).reserve()-donor.count;
            for(Party other:c.parties){
                if(other==donor||other.faction!=side||other.kind!=NOBLE||other.intent!=REST||
                    !other.path.isEmpty()||!freeRemnant(c,other))continue;
                int need=mind(other.hero).reserve()-other.count;
                if(need<=0){chief=null;break;}
                // Exactly one of two depleted columns can go to the other.
                if(need>=donor.count||need>own||need==own&&donor.hero<other.hero)continue;
                double distance=Math.hypot(donor.x-other.x,donor.y-other.y);
                if(distance>mind(other.hero).reach())continue;
                double cost=need*9+distance;
                if(cost<best){best=cost;chief=other;}
            }
            if(chief!=null)for(int id=0;id<c.sites.size();id++){
                if(!WarPlans.returnOrder(c,side,id,c.day()+7)||c.domain.besieger(c,id)>=0)continue;
                if(WorldAI.meets(donor,chief,1.41)){
                    int move=mind(chief.hero).reserve()-chief.count;
                    donor.count-=move;chief.count+=move;
                    donor.path.clear();donor.intent=REST;donor.destination=-1;
                    donor.readyAt=c.time+4*Campaign.PER_HOUR;
                    return true;
                }
                int at=Campaign.anchor(c.seed,chief.x,chief.y);
                if(at<0)break;
                var road=c.route(donor.x,donor.y,at%Terrain.W,at/Terrain.W);
                if(road.isEmpty())break;
                donor.path=road;donor.intent=MUSTER;donor.destination=-1;
                return true;
            }
        }
        if(approaching){donor.intent=REST;donor.path.clear();}
        return false;
    }
    private static int alarm(Campaign c,Party p,Temperament t){
        int target=-1;
        double best=0;
        for(var invader:c.parties){
            int id=invader.camp;
            if(id<0||invader.count<=0||WarPlans.officer(c,invader)==-1||id>=c.sites.size())continue;
            Site s=c.sites.get(id);
            if(s.faction!=p.faction||!c.domain.hostile(p.faction,invader.faction))continue;
            double d=Math.hypot(s.x-p.x,s.y-p.y);
            int advance=c.war.warned(c,id)?Campaign.PER_DAY:0;
            if(d>t.reach||d>(invader.readyAt-c.time+advance)*1.06+12)continue;
            double value=t.aid+(s.town?49:7)+(s.lord==p.hero?68:0)+(p.count-invader.count)*3.1-d;
            for(Party other:c.parties)if(other!=p&&other.kind==NOBLE&&other.count>0&&other.faction==p.faction&&
                other.intent==RELIEF&&other.destination==id){
                // A second relief column is useful against a combined host.
                // Keep the older preference for different fronts elsewhere.
                var wing=SiegeColumn.arrived(c,invader);
                if(wing==null||invader.count+wing.count<=other.count)value-=98;
                else value+=Math.min(30,invader.count+wing.count-other.count);
            }
            if(value>best){target=id;best=value;}
        }
        return target;
    }
    static int review(Campaign c,Party p){
        if(p.faction==AMBER)return AMBER_GATE;
        p.rethink=c.time+31+(p.hero%5)*3;
        if(p.destination<0||p.destination>=c.sites.size())return destination(c,p);
        Temperament t=mind(p.hero);
        Site current=c.sites.get(p.destination);
        if(p.count<t.reserve&&p.intent!=RECOVER)return destination(c,p);
        if(commanded(c,p)&&p.count>=t.reserve)return dispatch(p,c.domain.armyOrder,ORDER);
        int post=c.audience.sentry(c,p);
        if(post>=0)return dispatch(p,post,GUARD);
        if(p.intent==RELIEF&&c.compact.allied(p.faction,current.faction)&&c.domain.besieger(c,p.destination)>=0)return -1;
        if(p.intent==GUARD||p.intent==RELIEF&&c.domain.besieger(c,p.destination)<0||p.intent==ORDER||
            current.faction!=p.faction&&!c.domain.hostile(p.faction,current.faction))return destination(c,p);
        if(p.intent==RELIEF||p.intent==RECOVER||p.count<12)return -1;
        int emergency=alarm(c,p,t);
        if(emergency>=0){
            if(emergency!=p.destination)p.recalls++;
            return dispatch(p,emergency,RELIEF);
        }
        int slot=WarPlans.officer(c,p);
        if(p.intent==RAID||p.intent==STORM||p.intent==MUSTER||
            slot==c.war.nations[p.faction].general||slot==c.war.nations[p.faction].raider||SiegeColumn.assigned(c,p,c.war.nations[p.faction]))
            return destination(c,p);
        return -1;
    }
    static int destination(Campaign c,Party p){
        if(p.faction==AMBER)return dispatch(p,AMBER_GATE,GUARD);
        p.rethink=c.time+30+(p.hero%5)*3;
        Temperament t=mind(p.hero);
        int home=-1,defend=-1;
        double haven=Double.MAX_VALUE,need=Double.NEGATIVE_INFINITY;
        if(p.count>=t.reserve&&commanded(c,p))return dispatch(p,c.domain.armyOrder,ORDER);
        int post=c.audience.sentry(c,p);
        if(post>=0)return dispatch(p,post,GUARD);
        int aid=p.count>=12?alarm(c,p,t):-1;
        if(aid>=0)return dispatch(p,aid,RELIEF);
        if(p.count>=t.reserve){
            int ally=c.war.ally(c,p);
            if(ally>=0)return dispatch(p,ally,RELIEF);
            int front=WarPlans.order(c,p);
            if(front>=0)return front;
        }
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            double d=Math.hypot(p.x-s.x,p.y-s.y);
            if(s.faction==p.faction){
                boolean threatened=p.count<t.reserve?WarEconomy.exposed(c,i):
                    c.domain.siege==i||c.domain.besieger(c,i)>=0;
                double value=d-s.recruits*4+(threatened?220:0)-(s.town?17:0);
                if(value<haven){haven=value;home=i;}
                if(d<2||threatened)continue;
                int vacant=(s.town?17:6)-s.guards();
                value=vacant*6+(s.lord==p.hero?24:0)-d*.33+
                    Terrain.hash(c.seed+c.day(),i,p.hero)%42;
                if(value>need){need=value;defend=i;}
            }
        }
        if(home<0)return dispatch(p,-1,REST);
        if(p.count<t.reserve)return dispatch(p,home,RECOVER);
        if(c.war.nations[p.faction].policy==WarCouncil.REST)return dispatch(p,home,REST);
        if(defend<0)return dispatch(p,home,REST);
        Site dest=c.sites.get(defend);
        boolean staff=p.count>=t.reserve+3&&dest.guards()<(dest.town?12:4);
        return dispatch(p,defend,staff?STAFF:PATROL);
    }
    static void reinforce(Campaign c,Party p,Site site,int id){
        if(p.intent!=STAFF||site.lord==HOLDER||c.domain.besieger(c,id)>=0)return;
        int n=Math.min(Math.min(3,site.freeBunks()),p.count-mind(p.hero).reserve);
        if(n<=0)return;
        p.count-=n;
        site.watch[1]+=n;
    }
}
