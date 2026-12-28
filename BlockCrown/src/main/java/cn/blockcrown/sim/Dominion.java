package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.Campaign.Site;
import static cn.blockcrown.sim.Campaign.*;

/** Political ownership is mutable. Stone, timber and customs belong to the original culture.
 * The controllers use the very same Party objects viewed and fought by the player.
 */
public final class Dominion {
    public static final int FREE=-1, CROWN=8, HOLDER=16, NOBLE=3, SORTIE=4, GATE=5;
    public static final int AMBER=9, AMBER_GATE=36;
    // G6-3 is a local revolt, not a tenth country in the diplomatic matrix.
    int amberFoe=FREE;
    public static final int[] SEATS={1,12,4,17,8,16,15,22,24,25,30,31,36,37,42,43};
    public static final String[] LORDS={"奥德里克","芮娜","灰帆·莫德","赫罗","伊蕾娜","乌尔夫","斐里斯","老狮·格兰",
        "玛蕾克","铎林","芙岚","老陶·安瑟","萨弥尔","伊莎","托岚","阿莉芙"};
    public static final String[] TITLES={"赤岭侯","河谷女伯","海军统领","关隘总督","银杉女王","山林伯","荒钟公","暮砧亲王",
        "守隘公","观星侯","碧湾执政","掌印官","沙海监国","日轮女王","长角大汗","栎林首领"};
    public static final String[] HOUSE={"铁炬","缰绳","三叉戟","潮石","白鹿","苍狼","夜鸦","金狮","白炬","寒星","飞鱼","青瓷","长虹","金轮","雄鹿","红栎"};
    public static final String[] WORKS={"烽灯旗柱","军需工棚","木石哨塔"};
    public static final String[] TROOP={"赤岭枪卫","河誓岸卫","银杉猎卫","暮砧重卫","霜隘斧卫","碧湾弩卫","琥砂枪卫","枫原弓骑","王家卫队"};
    public int[] enemies={1<<2,1<<3,1,1<<1,1<<5,1<<4,1<<7,1<<6,0};
    public int nextTreaty=7,cycle;
    public int siege=-1,buildUntil=-1,invested=-1,ram,skirmish=-1;
    public SiegeTrain siegeTrain=new SiegeTrain();
    public int garrisonEngaged=-1,marshal=-1;
    public int sieges,battles,treaties,conquests;
    public int armyOrder=-1,orderUntil;
    public boolean hostile(int a,int b){
        if(a==AMBER||b==AMBER)return amberFoe>=0&&(a==AMBER?b:a)==amberFoe;
        return a>=0&&b>=0&&a<enemies.length&&b<enemies.length&&(enemies[a]&(1<<b))!=0;
    }
    public void war(int a,int b,boolean active){
        if(a<0||b<0||a==b||a>CROWN||b>CROWN)return;
        if(active){enemies[a]|=1<<b;enemies[b]|=1<<a;}
        else{enemies[a]&=~(1<<b);enemies[b]&=~(1<<a);}
    }
    public static String owner(Site s){
        return s.lord==HOLDER?"你的封地":s.lord>=0&&s.lord<LORDS.length?LORDS[s.lord]:"议事会";
    }
    public int lands(Campaign c,int faction){
        int num=0;
        for(Site s:c.sites)if(s.faction==faction)num++;
        return num;
    }
    public int held(Campaign c){
        int n=0;for(Site s:c.sites)if(s.lord==HOLDER)n++;return n;
    }
    public int home(Campaign c){
        int village=-1;
        for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).lord==HOLDER){
            if(c.sites.get(i).town)return i;
            village=i;
        }
        return village;
    }
    public static Party lord(Campaign c,int id){
        for(Party p:c.parties)if(p.kind==NOBLE&&p.hero==id)return p;
        return null;
    }
    private static boolean commands(Campaign c,int side,Party p){
        return p!=null&&p.kind==NOBLE&&p.faction==side&&p.hero>=0&&p.hero<LORDS.length&&
            p.hero!=c.war.nations[side].ruler&&WarCouncil.available(c,p);
    }
    /** The same named field commander is used by the council and the direct
     * fief order. A vassal's authority does not extend to the sovereign. */
    public static int commander(Campaign c){
        int side=c.career.realm,company=c.career.attached;
        if(!WarCouncil.side(side))return -1;
        Party p=company>=0&&company<c.parties.size()?c.parties.get(company):null;
        if(commands(c,side,p))return p.hero;
        p=lord(c,c.war.nations[side].general);
        if(commands(c,side,p))return p.hero;
        if(side<CROWN){
            p=lord(c,Council.GENERAL[side]);
            if(commands(c,side,p))return p.hero;
        }
        for(Party q:c.parties)if(commands(c,side,q))return q.hero;
        return -1;
    }
    public static String orderBlock(Campaign c,int hero,int site){
        return orderBlock(c,hero,site,WarCouncil.TAKE);
    }
    public static String orderBlock(Campaign c,int hero,int site,int policy){
        int side=c.career.realm;
        var p=lord(c,hero);
        if(!WarCouncil.side(side)||hero<0||!commands(c,side,p))return "没有可调动的主将";
        var n=c.war.nations[side];
        if(n.decreeHero==hero&&n.decreeSite==site&&n.decree==policy&&n.decreeUntil>c.day())
            return "这道军令仍在执行";
        if(p.camp>=0||c.audience.sentry(c,p)>=0)return "主将正围城或协防";
        for(Party q:c.parties)if(q.faction==side&&q.camp>=0&&q.count>0)return "本国已有主攻战场";
        if(p.count<Strategy.mind(hero).reserve())return "军团须先补员";
        if(!WarCouncil.site(site)||!c.domain.hostile(side,c.sites.get(site).faction))return "只能号令军团攻打交战国";
        if(policy==WarCouncil.RAID&&c.sites.get(site).faction==AMBER)return "对琥珀关叛军只能攻城";
        if(policy!=WarCouncil.RAID&&WarPlans.lastTown(c,site))return "第 32 周前攻打最后一城须亲自参战";
        if(!c.compact.congress.warAllowed(c,side,c.sites.get(site).faction))return "须先在议事簿处置盟约";
        String delay=assaultDelay(c,site);
        if(!delay.isEmpty())return delay;
        if(c.domain.besieger(c,site)>=0||c.domain.siege==site)return "目标暂不可出兵";
        if((WarRoutes.border(c,WarRoutes.owned(c,side))&(1L<<site))==0)return "没有相连的前线据点";
        int seat=WarRoutes.capital(c,side);
        if(seat>=0&&(c.domain.besieger(c,seat)>=0||c.domain.siege==seat))return "都城被围";
        if(c.compact.budgetFrozen(c,side)||c.war.nations[side].restUntil>c.day())return "暂缓出兵";
        if(c.war.nations[side].food<10&&!WarEconomy.canBuy(c,side))return "军粮不足";
        return "";
    }
    public static int closest(Campaign c,double x,double y,int side,boolean city){
        int idx=-1;double best=1e20;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.faction!=side||city&&!s.town)continue;
            double dist=Math.hypot(x-s.x,y-s.y);
            if(dist<best){best=dist;idx=i;}
        }
        return idx;
    }
    public static void init(Campaign c){init(c,0,0);}
    static void init(Campaign c,int startSite,int startLord){
        for(int i=startSite;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            int first=s.faction*2;
            Site a=c.sites.get(SEATS[first]),b=c.sites.get(SEATS[first+1]);
            s.lord=first+(Math.hypot(s.x-a.x,s.y-a.y)<Math.hypot(s.x-b.x,s.y-b.y)?0:1);
            s.watch=s.town?new int[]{6,6,4,0}:new int[]{3,1,1,0};
            s.prosperity=52+(i*17%28);s.wall=s.town?100:0;
        }
        for(int i=startLord;i<LORDS.length;i++){
            int seat=SEATS[i];
            Party p=new Party(LORDS[i]+"军团",NOBLE,i/2,19+i%3*3,seat,c.sites.get(seat));
            p.hero=i;p.purse=60+p.count*2;p.readyAt=c.time+(i%3+1)*8;
            c.parties.add(p);
        }
    }
    public static int due(Site s){
        int levy=(s.town?34:13)+s.prosperity/(s.town?2:4);
        return levy*(s.tax==0?6:s.tax==1?10:14)/10;
    }
    public enum Collection { NORMAL, BESIEGED, NEUTRAL, AUTONOMOUS, WAIVED }
    private Collection collection(Campaign c,int i,boolean under){
        if(under)return Collection.BESIEGED;
        if(c.compact.estates.neutral(c,i))return Collection.NEUTRAL;
        if(c.compact.decrees.autonomous(i))return Collection.AUTONOMOUS;
        if(c.sites.get(i).lord==HOLDER&&c.compact.decrees.taxFree(c,i))return Collection.WAIVED;
        return Collection.NORMAL;
    }
    public Collection collection(Campaign c,int i){
        return collection(c,i,i==siege||besieger(c,i)>=0);
    }
    private int assessment(Campaign c,int i,Collection status){
        if(status!=Collection.NORMAL)return 0;
        Site s=c.sites.get(i);
        int tax=WarCouncil.side(s.faction)?c.compact.decrees.tax(s.faction):100;
        if(c.household.steward(5,i))tax=tax*110/100;
        return WarCouncil.portion(due(s),c.war.yieldPercent(c,i)*tax/100,c.day(),i);
    }
    /** Current snapshot. The next dawn can change prosperity, ownership or cash. */
    public int collectible(Campaign c,int i){
        return Math.min(c.sites.get(i).cash,assessment(c,i,collection(c,i)));
    }
    public static int upkeep(Site s){
        return (s.guards()+s.watch[1]+s.watch[2]+s.watch[3]*3+1)/2;
    }
    static void lose(Site s,int quantity){
        for(int i=0;i<4&&quantity>0;i++){
            int k=i==1?2:i==2?1:i;
            int n=Math.min(s.watch[k],quantity);s.watch[k]-=n;quantity-=n;
        }
    }
    void day(Campaign c){
        c.war.day(c);
        int income=0;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            boolean ours=s.lord==HOLDER;
            boolean under=i==siege||besieger(c,i)>=0;
            s.prosperity=Math.min(100,Math.max(8,s.prosperity+(under?-c.war.civilianCost(c,i,6):s.tax==2?-4:s.tax==0?3:1)));
            if(!under){
                if(!ours&&s.guards()<(s.town?17:6)&&c.war.recruitPercent(c,i)>0&&
                    WarCouncil.portion(1,c.war.recruitPercent(c,i),c.day(),i)>0)s.watch[c.next(3)]++;
                if(s.town)s.wall=Math.min(100,s.wall+5+s.work*2);
            }
            int incomeDue=assessment(c,i,collection(c,i,under));
            if(!ours)WarEconomy.collect(c,i,incomeDue);
            if(ours){
                int levy=Math.min(s.cash,incomeDue);
                s.cash-=levy;
                s.net=levy-upkeep(s);
                income+=s.net;
                if(s.prosperity<17&&s.tax==2&&s.guards()<8){
                    s.tax=0; s.prosperity=27;s.recruits=0;
                    c.renown=Math.max(0,c.renown-4);
                    c.honour.mark(c,Honour.CARE,-3,s.name+"抗税");
                    c.note(s.name+"的乡民闹起抗税，把税卡推倒了。声望 −4，改收薄税");
                }
            }
        }
        if(income!=0){
            if(c.gold+income<0)for(int i=0;i<c.sites.size();i++)if(c.sites.get(i).lord==HOLDER){
                lose(c.sites.get(i),1);c.roster.reconcile(c,i,false);
            }
            c.gold=Math.max(0,c.gold+income);
            c.note("封地收支扣除驻防开支后为 "+(income>=0?"+":"")+income+" 银");
        }
        siegeTrain.supply.day(c);
    }
    public int besieger(Campaign c,int id){
        for(int j=0;j<c.parties.size();j++){
            Party p=c.parties.get(j);
            if(p.count>0&&p.camp==id&&WarPlans.officer(c,p)!=-1)return j;
        }
        return -1;
    }
    /** The troops still present fall back to available beds in order of distance.
     * Move the roster entries with each detachment. Overflow disperses, it
     * does not become fictitious deaths, extra recruits or spoils. */
    int evacuate(Campaign c,int index){
        Site seat=c.sites.get(index);
        if(seat.guards()==0)return 0;
        int n=0,first=-1,posts=0;
        while(seat.guards()>0){
            int refuge=-1;
            double best=Double.POSITIVE_INFINITY;
            for(int i=0;i<c.sites.size();i++){
                Site other=c.sites.get(i);
                if(i==index||other.faction!=seat.faction||c.freeBunks(other)==0||!Household.safe(c,i))continue;
                double d=Math.hypot(other.x-seat.x,other.y-seat.y);
                if(d<best){best=d;refuge=i;}
            }
            if(refuge<0)break;
            if(first<0)first=refuge;
            posts++;
            var safe=c.sites.get(refuge);
            for(int k=0;k<4;k++){
                int send=Math.min(c.freeBunks(safe),seat.watch[k]);
                c.roster.evacuate(c,index,refuge,k,send);
                safe.watch[k]+=send;seat.watch[k]-=send;n+=send;
            }
        }
        if(Dispatches.seen(c,seat.faction,-1,index)){
            if(n==0)c.note(seat.name+"守军失去退路，余部溃散");
            else c.note(seat.name+"有 "+n+" 名守军撤往"+c.sites.get(first).name+(posts>1?"等 "+posts+" 地":"")+
                (seat.guards()>0?"，另有 "+seat.guards()+" 人溃散":""));
        }
        return n;
    }
    void conquer(Campaign c,int index,int side,int lord,int left){
        conquer(c,index,side,lord,left,Dispatches.Entry.ASSAULT);
    }
    void conquer(Campaign c,int index,int side,int lord,int left,Dispatches.Entry cause){
        Site s=c.sites.get(index);int before=s.faction;
        siegeTrain.spent(index);
        if(before!=side&&before==c.compact.congress.legal(index))siegeTrain.supply.attacked(index);
        if(s.lord==HOLDER&&lord!=HOLDER&&side!=before)c.roll.colours.fief(c,before,index,cause);
        if(s.lord==HOLDER&&lord!=HOLDER)c.chronicle.add(c,Chronicle.LOSS,"失去"+s.name,
            c.country(side)+"接管了"+s.name+"。那边换了旗，封地的税银也收不到了。");
        c.roster.release(c,index);
        s.lord=lord;s.faction=side;
        s.watch=new int[]{Math.max(0,left),0,0,0};
        s.tax=1;s.net=0;
        s.wall=s.town?Math.min(35,s.wall):0;s.recruits=0;s.protectedUntil=c.time+PER_DAY*4;
        conquests++;
        if(lord==HOLDER||Dispatches.seen(c,side,before,index))c.note(s.name+"易主，"+c.country(before)+"撤旗，"+c.country(side)+"进驻");
        c.war.conquered(c,index,before,side,lord==HOLDER,cause);
        if(lord!=HOLDER)FamilyLife.lost(c,index);
        clearSite(c,index);
    }
    void clearSite(Campaign c,int index){
        if(index==siege)lift(c,false);
        if(index==armyOrder)armyOrder=-1;
        for(Party p:c.parties)if(p.camp==index&&WarPlans.officer(c,p)!=-1)WarCouncil.recall(c,p);
    }
    private void march(Campaign c,Party p,int target){
        if(target<0){p.destination=-1;p.path.clear();p.intent=Strategy.REST;p.readyAt=c.time+40;return;}
        Site s=c.sites.get(target);
        p.destination=target;
        p.path=WarRoutes.march(c,p,target);
        if(p.path.isEmpty()&&(p.x!=s.x||p.y!=s.y))WarCouncil.recall(c,p);
    }
    void commander(Campaign c,Party p){
        if(c.war.absent(c,p))return;
        if(p.faction==AMBER){c.compact.estates.guardGate(c,p);return;}
        if(p.count<=0){
            WarEconomy.regroup(c,p,6);
            return;
        }
        if(p.hero==7&&c.fronts.march(c,p))return;
        if(p.camp>=0){
            int id=p.camp;
            Site s=c.sites.get(id);
            // The attached commander waits with us while the engineers work.
            if(id==siege&&c.career.attached>=0&&c.parties.get(c.career.attached)==p)return;
            if(!hostile(s.faction,p.faction)||s.protectedUntil>c.time||id==siege){
                WarCouncil.recall(c,p);return;
            }
            if(c.time<p.readyAt)return;
            boolean follows=c.career.attached>=0&&c.parties.get(c.career.attached)==p&&
                c.compact.congress.blocs.permits(c,s.faction);
            boolean fallen=c.war.starved(c,p);
            Party supporting=SiegeColumn.arrived(c,p);
            if(!follows&&s.lord!=HOLDER&&WarPlans.lastTown(c,id)){
                WarCouncil.recall(c,p);
                c.war.proposal(c,p.faction,WarCouncil.PEACE,-1,7);
                return;
            }
            if(!follows&&s.town&&!fallen&&p.intent!=Strategy.ORDER){
                if(c.war.nations[p.faction].food<10){
                    Dispatches.of(c).withdraw(c,id,p.faction);
                    WarCouncil.recall(c,p);return;
                }
                int ready=p.count+(supporting==null?0:supporting.count);
                double local=ready*c.war.nations[p.faction].morale/60.*WarPlans.strength(c,p.faction)/100;
                double barrier=s.guards()*c.war.morale(id)/60.+s.wall/12.+s.work;
                if(siegeTrain.fortified(id))barrier*=siegeTrain.defence(id);
                if(supporting==null?c.war.ratio(c,p.faction,id)<1.8:local<barrier*.94){
                    p.readyAt=c.time+PER_DAY;return;
                }
            }
            if(follows&&siege<0&&c.encounter<0&&s.guards()>0){
                // Even a recruit can follow the assault. The commander has already spent
                // the marching and siege time. The company, not the recruit, pays for the ram.
                c.here=id;c.x=p.x;c.y=p.y;
                siegeTrain.abandon();
                marshal=c.career.attached;siege=id;invested=c.time;ram=s.town?2:0;
                storm(c);
                if(c.encounter>=0)c.note((p.hero>=0?LORDS[p.hero]:p.name)+"吹响号角，随军攻打"+s.name+"，由军团负责驻防");
                return;
            }
            c.fronts.contact(c,id);
            if(p.camp!=id||!hostile(s.faction,p.faction))return;
            if(s.lord==HOLDER&&c.here==id&&c.encounter<0&&c.compact.congress.blocs.permits(c,p.faction)){
                p.readyAt=c.time+60;
                c.intercept(c.parties.indexOf(p));return;
            }
            int guard=s.guards();
            int roll=82+c.next(41);
            int strength=(int)((WarPlans.force(c,p,roll)+(supporting==null?0:WarPlans.force(c,supporting,roll)))/600000);
            int fort=s.town?s.wall/12+s.work:1;
            int defence=guard*c.war.morale(id)/60+fort;
            if(siegeTrain.fortified(id)){
                defence=(int)Math.round(defence*siegeTrain.defence(id));
                siegeTrain.spent(id);
            }
            if((fallen||strength>defence)&&p.count>1){
                int total=p.count+(supporting==null?0:supporting.count-1);
                int lost=fallen?0:Math.min(Math.max(0,total-3),guard/2+fort/2);
                int charged=SiegeColumn.losses(p,supporting,lost,3);
                int own=lost-charged;
                if(!fallen&&guard>0)CampaignCouncil.of(c).record(c,id,p.faction,p.hero,own,supporting==null?-1:supporting.hero,charged,false,true);
                int stationed=Math.min(p.count-own-1,Math.max(2,(p.count-own)/4));
                p.count-=own+stationed;
                SiegeColumn.release(c,supporting);
                c.war.casualties(p.faction,lost);
                if(fallen)evacuate(c,id);
                else c.roster.overrun(c,id);
                if(!fallen)c.war.casualties(s.faction,s.guards());
                int old=s.faction;
                conquer(c,id,p.faction,p.hero,stationed,guard==0?Dispatches.Entry.VACANT:
                    !fallen?Dispatches.Entry.ASSAULT:c.war.supply[id]==0?Dispatches.Entry.STARVED:Dispatches.Entry.TERMS);
                c.fronts.clash(c,p.faction,old,p.hero,-1);
            }else{
                int losses=Math.max(0,Math.min(guard-1,(p.count+(supporting==null?0:supporting.count))/3));
                int wingLoss=0;
                if(supporting!=null){
                    int other=Math.min(supporting.count-1,Math.max(1,supporting.count/3));
                    wingLoss=other;supporting.count-=other;c.war.casualties(p.faction,other);
                    SiegeColumn.release(c,supporting);
                }
                CampaignCouncil.of(c).record(c,id,p.faction,p.hero,p.count,supporting==null?-1:supporting.hero,wingLoss,false,false);
                lose(s,losses);
                c.roster.reconcile(c,id,true);
                c.war.casualties(s.faction,losses);
                c.war.casualties(p.faction,p.count);
                if(s.town)s.wall=Math.max(0,s.wall-19);
                if(Dispatches.seen(c,p.faction,s.faction,id))c.note(s.name+"守军击退了"+p.name);
                WorldAI.defeat(c,p);
                c.war.repulsed(c,s,p);
                return;
            }
            p.camp=-1;p.destination=-1;p.intent=Strategy.REST;p.readyAt=c.time+40;
            return;
        }
        if(p.readyAt>c.time||p.intent==Strategy.RELIEF&&SiegeColumn.hold(c,p))return;
        if(p.path.isEmpty()&&p.destination>=0){
            int id=p.destination;
            Site s=c.sites.get(id);p.destination=-1;
            if(p.x!=s.x||p.y!=s.y){march(c,p,id);return;}
            if(s.faction==p.faction){
                if(p.intent==Strategy.GUARD&&c.audience.sentry(c,p)==id){
                    p.destination=id;
                    p.readyAt=Math.min(c.time+20,c.audience.bonds[p.hero].until);
                    return;
                }
                Strategy.reinforce(c,p,s,id);
                if(besieger(c,id)<0)p.count+=WarEconomy.levy(c,s,id,26-p.count);
                int departure=p.intent==Strategy.MUSTER?WarPlans.departure(c,p):0;
                if(c.day()<departure){
                    p.readyAt=Math.min(c.time+PER_DAY,(departure-1)*PER_DAY);
                }else{
                    p.readyAt=c.time+(p.intent==Strategy.REST?PER_DAY:40);p.intent=Strategy.REST;
                }
            }else if(p.intent==Strategy.RELIEF&&besieger(c,id)>=0&&c.war.aid(c,p,id)){
                WarCouncil.recall(c,p);
            }else if(SiegeColumn.obsolete(c,p,id)){
                WarCouncil.recall(c,p);return;
            }else if(s.town&&SiegeColumn.join(c,p,id)){
                return;
            }else if(hostile(s.faction,p.faction)&&s.protectedUntil<=c.time&&id!=siege&&besieger(c,id)<0&&
                (p.intent==Strategy.ORDER||p.intent==Strategy.STORM||p.intent==Strategy.RAID)){
                boolean follows=c.career.attached>=0&&c.parties.get(c.career.attached)==p&&
                    c.compact.congress.blocs.permits(c,s.faction);
                if(p.intent==Strategy.RAID&&!follows&&s.lord!=HOLDER){
                    c.fronts.contact(c,id);
                    if(hostile(s.faction,p.faction))c.war.raid(c,p,id);
                    WarCouncil.recall(c,p);return;
                }
                p.camp=id;p.rethink=0;
                SiegeColumn.first(c,p,id);
                p.readyAt=c.time+(s.town?38:1)*PER_HOUR;sieges++;
                c.war.besieged(c,id,p.faction);
                if(p.camp!=id)return;
                if(Dispatches.seen(c,p.faction,s.faction,id))c.note(p.name+(s.town?"正在围攻":"兵临")+s.name);
                if(s.lord==HOLDER){
                    c.paused=true;c.household.table.newCamp(c,c.household,id);
                    c.note(s.name+"告急。"+(c.household.table.alarm==1&&c.household.table.castle==id?
                        "按 U 在" + Council.TABS[Council.KINSHIP] + "中查看围城来信。":"请前往救援或增派驻军。"));
                }
            }
            return;
        }
        if(p.path.isEmpty()){
            int target=Strategy.destination(c,p);
            if(!c.career.patrolRoad(c,p,target))march(c,p,target);
        }
        else if(c.time>=p.rethink){
            int diversion=Strategy.review(c,p);
            if(diversion>=0&&diversion!=p.destination)march(c,p,diversion);
        }
        if(p.path.isEmpty())return;
        double speed=WorldAI.speed(p);
        if(p.intent==Strategy.RELIEF&&c.war.warned(c,p.destination))speed*=2;
        Campaign.Position pos=c.advance(p.x,p.y,p.path,speed);
        p.x=pos.x();p.y=pos.y();
    }
    private static boolean marching(Party p){return p.count>0&&(p.kind==NOBLE||p.kind==2);}
    void clashes(Campaign c){
        for(int i=0;i<c.parties.size();i++){
            Party p=c.parties.get(i);
            if(!marching(p))continue;
            for(int j=i+1;j<c.parties.size();j++){
                Party other=c.parties.get(j);
                if(!marching(other)||!hostile(p.faction,other.faction)||!WorldAI.meets(p,other,1.41))continue;
                if(Estates.leavingCourt(c,p)||Estates.leavingCourt(c,other))continue;
                if(c.fronts.parted(c,p,other))continue;
                Party pw=SiegeColumn.partner(c,p),ow=SiegeColumn.partner(c,other);
                if(pw==null&&ow!=null)pw=SiegeColumn.relief(c,p,other,ow);
                else if(ow==null&&pw!=null)ow=SiegeColumn.relief(c,other,p,pw);
                Party retinue=c.career.attached<0?null:c.parties.get(c.career.attached);
                if(retinue!=null&&(retinue==p||retinue==other||retinue==pw||retinue==ow)){
                    int foe=retinue==p||retinue==pw?j:i;
                    if(c.routes.passed(c,c.parties.get(foe)))continue;
                    if(c.compact.congress.blocs.permits(c,c.parties.get(foe).faction)){
                        c.intercept(foe);return;
                    }
                }
                int roll=84+c.next(32);
                long first=WarPlans.force(c,p,roll)+(pw==null?0:WarPlans.force(c,pw,roll));
                long second=WarPlans.force(c,other,100)+(ow==null?0:WarPlans.force(c,ow,100));
                Party win=first>=second?p:other,miss=win==p?other:p;
                Party help=win==p?pw:ow,back=win==p?ow:pw;
                // Always report the leader irrespective of party list order.
                if(help!=null&&help.camp>=0){Party swap=win;win=help;help=swap;}
                if(back!=null&&back.camp>=0){Party swap=miss;miss=back;back=swap;}
                int defeated=miss.count+SiegeColumn.size(back);
                int available=win.count-1+(help==null?0:help.count-1);
                int lost=Math.min(available,Math.max(1,defeated/3));
                int share=SiegeColumn.losses(win,help,lost,1);
                win.count-=lost-share;
                if(back!=null){
                    win.purse+=back.purse/2;back.purse=0;
                    WorldAI.defeat(c,back);
                }
                win.purse+=miss.purse/2;miss.purse=0;
                WorldAI.defeat(c,miss);battles++;
                c.war.clash(c,win,miss,lost,defeated);
                if(Dispatches.seen(c,win,miss))c.note(win.name+(help==null?"":"与"+help.name)+"在野外击败了"+miss.name+(back==null?"":"与"+back.name));
                break;
            }
        }
    }
    public boolean enemy(Campaign c,Party p){
        return !c.relations.wall.quiet(c,p)&&attackable(c,p);
    }
    private boolean attackable(Campaign c,Party p){
        if(p.count<=0||p.kind==GATE||p.kind==0)return false;
        if(c.relations.field.passed(c,p))return false;
        if(p.kind==1||p.kind==SORTIE)return true;
        if(c.routes.passed(c,p))return false;
        var blocs=c.compact.congress.blocs;
        if(!blocs.permits(c,p.faction)||!hostile(blocs.fieldSide(c),p.faction))return false;
        return p.camp>=0||c.tracking>=0&&c.tracking<c.parties.size()&&c.parties.get(c.tracking)==p||
            !c.compact.decrees.passage(c,p.faction);
    }
    public boolean canAttack(Campaign c,int id){
        if(id<0||id>=c.sites.size()||c.compact.estates.neutral(c,id))return false;
        var blocs=c.compact.congress.blocs;
        int a=blocs.fieldSide(c),b=c.sites.get(id).faction;
        if(!blocs.permits(c,b))return false;
        if(siege!=id&&!c.compact.congress.warAllowed(c,a,b))return false;
        return a==FREE||a==CROWN&&c.career.realm==CROWN&&a!=b&&c.career.rank<7||hostile(a,b);
    }
    public void lift(Campaign c,boolean tell){
        siegeTrain.abandon();
        siege=-1;invested=-1;ram=0;buildUntil=-1;marshal=-1;
        if(tell)c.note("收起营帐，撤去包围");
    }
    public boolean underArms(){return siege>=0;}
    /** Only blocks a new investment or order. A battle already in progress,
     * including one restored from an older save, may still finish normally. */
    public static String assaultDelay(Campaign c,int site){
        if(site<0||site>=c.sites.size()||c.domain.siege==site)return "";
        long ticks=(long)c.sites.get(site).protectedUntil-c.time;
        return ticks<=0?"":"据点刚易主，还需 "+((ticks+PER_HOUR-1)/PER_HOUR)+" 小时才能进攻";
    }
    private int followedCamp(Campaign c,int site){
        int leader=c.career.attached;
        if(site<0||site!=c.here||!c.career.canJoin(c,leader))return -1;
        var p=c.parties.get(leader);var s=c.sites.get(site);
        return p.camp==site&&Math.hypot(p.x-s.x,p.y-s.y)<1.5&&Math.hypot(c.x-p.x,c.y-p.y)<1.5?leader:-1;
    }
    public boolean canJoinCamp(Campaign c,int leader){
        return c.career.canJoin(c,leader)&&c.parties.get(leader).camp==c.here&&
            c.career.attached!=leader&&siege<0;
    }
    public String siegeRequirement(Campaign c,int site){
        if(!canAttack(c,site))return "双方未开战，不能起兵攻打";
        String delay=assaultDelay(c,site);
        if(!delay.isEmpty())return delay;
        // An army can only open one investment. Its attached officers may
        // attack early, but outsiders cannot displace it by making a new camp.
        int leader=besieger(c,site);
        if(siege!=site&&leader>=0&&leader!=followedCamp(c,site))
            return canJoinCamp(c,leader)?"请先加入"+c.parties.get(leader).name+"，再随军攻城":"已有军团围攻，不能另立营地";
        if(c.career.realm==FREE||c.career.rebel())
            return c.renown<10||c.count()<5?"自行起兵需要 10 声望与 5 名部下":"";
        return c.career.rank<3?"队正以上才可领兵围城":"";
    }
    public void begin(Campaign c){
        if(c.here<0||siege>=0)return;
        String lock=siegeRequirement(c,c.here);
        if(!lock.isEmpty()){c.message=lock;return;}
        Site s=c.sites.get(c.here);
        c.halt();
        int leader=followedCamp(c,c.here);
        if(c.career.attached>=0&&leader<0)c.career.detach();
        int side=c.compact.congress.blocs.fieldSide(c);
        if(side==CROWN&&c.career.realm==CROWN)c.war.breach(c,CROWN,s.faction);
        siegeTrain.abandon();
        siege=c.here;marshal=leader;invested=c.time;ram=0;buildUntil=-1;
        c.relations.pursuit(c,siege,true);
        // The marshal has already started the siege and reported it to the
        // council. Entering his camp must not reset aid, food or its deadline.
        if(marshal>=0){c.note("加入"+s.name+"围城战。"+control(c,siege));return;}
        c.war.besieged(c,siege,side);
        if(siege<0)return;
        c.note("扎营包围"+s.name+"，驻军 "+s.guards()+" 人");
    }
    public void prepare(Campaign c,int funds){
        if(siege<0||c.here!=siege||!c.sites.get(siege).town||ram!=0)return;
        if(siegeTrain.building()!=0){c.message="工匠正忙";return;}
        if(funds==1){
            int amount=c.professions.buildingCost(0);
            if(c.gold<amount){c.message="雇佣木匠需 "+amount+" 银";return;}
            c.gold-=amount;
        }else{
            if(c.cargo[2]<6||c.cargo[5]<2){c.message="撞车需原木 6、铁锭 2";return;}
            c.cargo[2]-=6;c.cargo[5]-=2;
        }
        int hours=c.professions.hours(0);
        ram=1;buildUntil=c.time+hours*PER_HOUR;c.waitHours(hours,false);
        c.note("木匠正在包铁装轮，"+hours+" 小时后可用撞车");
    }
    void maintain(Campaign c){
        siegeTrain.maintenance(c);
        if(siege<0)return;
        if(c.here!=siege||!canAttack(c,siege)||marshal>=0&&!led(c,siege)){lift(c,true);return;}
        siegeTrain.tick(c);
        Site s=c.sites.get(siege);
        if(ram==1&&c.time>=buildUntil){
            ram=2;buildUntil=-1;c.professions.made(c,0);c.note("撞车完工，发起强攻时会部署在正门前");
        }
        if((c.time-invested)%(8*PER_HOUR)==0&&c.time>invested){
            int n=Math.min(s.stock[0],Math.max(1,s.guards()/3));s.stock[0]-=n;
            if((c.time-invested>=PER_DAY||n==0)&&c.routes.scarcity(c,siege,c.time)){
                lose(s,Math.max(0,Math.min(s.guards()-2,2)));
                c.roster.reconcile(c,siege,false);
                s.wall=Math.max(0,s.wall-8);
                c.note(s.name+"粮道断绝，尚有 "+s.guards()+" 人坚守");
            }
        }
    }
    public void storm(Campaign c){
        if(siege<0||c.here!=siege)return;
        if(marshal>=0&&!led(c,siege)){lift(c,false);c.note("已退出军团，不能指挥原围城队伍");return;}
        Site s=c.sites.get(siege);
        if(ram==1){c.message="撞车仍在建造";return;}
        if(siegeTrain.building()!=0){c.message=SiegeTrain.name(siegeTrain.building())+"仍在准备";return;}
        c.fronts.contact(c,siege);
        if(siege<0)return;
        if(s.guards()==0){
            capture(c,siege,Dispatches.Entry.VACANT);
            c.chronicle.add(c,Chronicle.ATTACK,"进驻"+s.name,
                "守军早就跑散了。部队一仗没打，直接"+(s.town?"进了城。":"进了村。"));
            return;
        }
        Party det=new Party(s.name+"守军",GATE,s.faction,s.guards(),siege,s);
        det.purse=Math.min(65,s.cash/8);
        det.hero=-1;
        garrisonEngaged=temporary(c,det);
        c.intercept(garrisonEngaged);
    }
    static int temporary(Campaign c,Party det){
        for(int i=0;i<c.parties.size();i++)if(c.parties.get(i).kind==det.kind){
            c.parties.set(i,det);return i;
        }
        c.parties.add(det);return c.parties.size()-1;
    }
    private boolean led(Campaign c,int site){
        return marshal>=0&&marshal==followedCamp(c,site);
    }
    /** Count only the vanguard and the arrived wing. The same 16/8
     * contingents deploy when the gate party is created by storm(). */
    public int campSupport(Campaign c,int site){
        int lead=followedCamp(c,site);
        if(lead<0)return 0;
        return c.career.vanguard(c)+Math.min(8,SiegeColumn.size(SiegeColumn.arrived(c,c.parties.get(lead))));
    }
    private static boolean personal(Campaign c,int side){
        return side==FREE||side==c.career.realm&&(side==CROWN||c.career.rank>=5);
    }
    public String control(Campaign c,int site){
        int lead=followedCamp(c,site);
        if(lead>=0){
            Party p=c.parties.get(lead),wing=SiegeColumn.arrived(c,p);
            return LORDS[p.hero]+"主攻 "+c.career.vanguard(c)+" 人"+
                (wing==null?"":"，"+LORDS[wing.hero]+"协攻 "+Math.min(8,wing.count)+" 人")+"。主将接管，本队不留守";
        }
        int side=c.compact.congress.blocs.fieldSide(c);
        if(!personal(c,side))return c.country(side)+"接管，本队不留守";
        return (side==FREE?"自立领主":"归你治理")+"，本队至多留守 "+(c.sites.get(site).town?4:2)+" 人";
    }
    void capture(Campaign c,int id){capture(c,id,Dispatches.Entry.ASSAULT);}
    void capture(Campaign c,int id,Dispatches.Entry cause){
        int side=c.compact.congress.blocs.fieldSide(c);
        if(side==FREE){
            side=CROWN;c.career.realm=CROWN;c.career.rank=6;c.gear.color=CROWN;
            c.career.yearOfSeal=-1; // conquest by a free company does not revive an old commission
            c.war.breach(c,CROWN,c.sites.get(id).faction);
            String response=RanksTalk.banner(c);
            c.chronicle.reply(c,Chronicle.INDEPENDENCE,"自立为领主","凭自己的军队拿下"+c.sites.get(id).name+"。从今天起，你打的是金旗。",response);
            if(!response.isEmpty())Folio.reply(c,side,id,"自立为领主",response);
        }
        // Auxiliary casualties and any change of command are already settled.
        // Only the surviving, present commander can transfer a garrison here.
        int occupying=led(c,id)?marshal:marshal>=0?besieger(c,id):-1;
        // A surviving wing can inherit the same camp on the final blow.
        // A defeated or distant leader cannot donate a replacement garrison.
        if(occupying>=0&&c.career.canJoin(c,occupying)&&
            Math.hypot(c.parties.get(occupying).x-c.sites.get(id).x,c.parties.get(occupying).y-c.sites.get(id).y)<1.5){
            Party company=c.parties.get(occupying);
            int hold=Math.min(Math.max(0,company.count-1),c.sites.get(id).town?4:2);
            company.count-=hold;
            conquer(c,id,side,company.hero,hold,cause);
            c.note(LORDS[company.hero]+"接管"+c.sites.get(id).name+"，军团留守 "+hold+" 人");
            return;
        }
        Site s=c.sites.get(id);
        int limit=s.town?4:2;
        if(marshal>=0||!personal(c,side)){
            // The lord who takes possession may be far away. Only a column
            // present at this siege can post guards before normal recruitment.
            int lord=-1,hold=0;
            for(Party q:c.parties){
                if(q.kind!=NOBLE||q.faction!=side||q.count<=0||q.hero<0||q.hero>=LORDS.length||c.compact.absent(c,q.hero))continue;
                if(lord<0)lord=q.hero;
                if(q.camp!=id||Math.hypot(q.x-s.x,q.y-s.y)>=1.5)continue;
                int available=q.count-Math.max(1,Strategy.mind(q.hero).reserve());
                if(available<=0)continue;
                lord=q.hero;hold=Math.min(available,limit);q.count-=hold;
                break;
            }
            conquer(c,id,side,lord,hold,cause);
            c.note(owner(s)+"接管"+s.name+"，驻军 "+s.guards()+" 人，本队不留守");
            return;
        }
        conquer(c,id,side,HOLDER,0,cause);
        c.roster.occupy(c,id,limit);
        c.note("接管"+s.name+"，驻军 "+s.guards()+" 人，可在领地簿调防、定税和修建工事");
    }
    public void command(Campaign c,String op,int a,int b){
        Site local=c.here<0?null:c.sites.get(c.here);
        boolean ours=local!=null&&local.lord==HOLDER;
        switch(op){
            case "relieve" -> {
                if(a<0||a!=c.here)return;
                int attacker=besieger(c,a);
                if(attacker>=0&&attackable(c,c.parties.get(attacker))){
                    c.intercept(attacker);
                    if(c.encounter==attacker)c.relations.wall.broke(c,c.parties.get(attacker));
                }
            }
            case "invest" -> begin(c);
            case "ram" -> prepare(c,a);
            case "siegeTrain" -> siegeTrain.prepare(c,a,b);
            case "storm" -> storm(c);
            case "lift" -> {if(siege>=0)lift(c,true);}
            case "garrison" -> {
                if(!ours||a<0||a>=4||(b!=1&&b!=-1))return;
                if(b==1&&c.roll.ordinary(c,a)<=0){c.message="没有可调防的"+UNITS[a];return;}
                if(b==1&&c.freeBunks(local)==0){c.message="营房已满";return;}
                if(b<0&&c.governor.lastGuard(c,c.here,a)){c.message="请在总督页选择卸任并召回";return;}
                if(b==-1&&(local.watch[a]==0||c.company.occupied(c)>=c.limit())){c.message="没有可调动的兵员或编制";return;}
                c.roster.garrison(c,c.here,a,b);
                c.message=UNITS[a]+(b>0?"进驻":"离开")+local.name;
            }
            case "tax" -> {
                if(!ours||a<0||a>2)return;
                local.tax=a;c.note(local.name+"改征"+new String[]{"薄税","常税","重税"}[a]);
            }
            case "works" -> {
                if(!ours||local.work>=3)return;
                if(c.cargo[2]<8||c.cargo[5]<3||c.gold<55){c.message="工料不足，需要原木 8 份、铁锭 3 份和 55 银";return;}
                c.cargo[2]-=8;c.cargo[5]-=3;c.gold-=55;local.work++;
                if(local.town)local.wall=Math.min(100,local.wall+28);
                local.prosperity=Math.min(100,local.prosperity+8);
                c.note(local.name+"建成"+WORKS[local.work-1]+"，在北面官道可见，繁荣提升");
                c.chronicle.add(c,Chronicle.WORKS,"修建"+WORKS[local.work-1],c.message);
            }
            case "decree" -> {
                if(c.career.rank<5||a<0||a>=c.sites.size()||c.career.realm<0)return;
                if(c.compact.estates.neutral(c,a)){c.message="琥珀关中立，不能进攻";return;}
                if(!c.compact.congress.warAllowed(c,c.career.realm,c.sites.get(a).faction)){c.message="须先在议事簿处置盟约";return;}
                if(!hostile(c.career.realm,c.sites.get(a).faction)){c.message="只能号令军团攻打交战国";return;}
                String delay=assaultDelay(c,a);
                if(!delay.isEmpty()){c.message=delay;return;}
                if(c.career.influence<5){c.message="调兵需 5 威望";return;}
                if(c.career.rank<7){
                    int hero=commander(c);
                    String reason=orderBlock(c,hero,a);
                    if(!reason.isEmpty()){c.message=reason;return;}
                    CampaignCouncil.of(c).direct(c,c.career.realm,hero,WarCouncil.TAKE,a,7);
                    c.career.influence-=5;
                    c.note(LORDS[hero]+"集结攻打"+c.sites.get(a).name);
                    c.chronicle.add(c,Chronicle.ORDER,"调动军团",c.message);
                    return;
                }
                if(armyOrder==a&&orderUntil>c.time){c.message="这道军令仍在执行";return;}
                if(c.parties.stream().noneMatch(p->p.kind==NOBLE&&p.faction==c.career.realm&&p.count>0)){
                    c.message="尚无可调动的领主";return;
                }
                c.career.influence-=5;armyOrder=a;orderUntil=c.time+2*PER_DAY;
                CampaignCouncil.of(c).urgent(c,a);
                for(Party p:c.parties)if(p.kind==NOBLE&&p.faction==c.career.realm&&p.count>0){
                    p.camp=-1;p.destination=-1;p.path.clear();p.readyAt=0;
                }
                c.note("传令各军集结攻打"+c.sites.get(a).name);
                c.chronicle.add(c,Chronicle.ORDER,"调动军团",c.message);
            }
            case "treaty" -> {
                if(c.career.rank!=7||a<0||a>=CROWN||c.compact.decrees.effective(a)!=a||
                   b<0||b>1||hostile(CROWN,a)==(b==1))return;
                if(b==1&&!c.compact.congress.warAllowed(c,CROWN,a)){c.message="须先在议事簿处置盟约";return;}
                if(b==0){c.message="请在" + Council.TABS[Council.POLICY] + "中派使者，拟定停战条款";return;}
                c.war.breach(c,CROWN,a);
                c.roll.colours.declared(c,a);
            }
        }
    }
}
