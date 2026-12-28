package cn.blockcrown.sim;

import java.util.List;
import java.util.StringJoiner;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** National reports are projections, not a second set of armies, prices, or war goals.
 * The player's pledge and the small, personal council record live here. */
public final class Statecraft {
    static final int FIRST=200,PROPOSAL=209,ARMY=210;
    private static final int PAY=1,GRAIN=2,BOND=3,FOLLOW=4,PURSUE=5,INVEST=6,RANSOM=8;
    private static final int PRICE=5*S,TERM=28;
    private int revision,next,promised=-1,forSide=-1,forFoe=-1;
    CampaignCouncil council=new CampaignCouncil();
    boolean promised(){return promised>=0;}
    public static boolean referred(Campaign c){return motions(c)&&of(c).council.referred();}
    public static String immediateHint(){return CampaignVoices.URGENT;}
    public static String fieldHint(){return CampaignVoices.MARCH;}
    private static Statecraft of(Campaign c){return c.compact.decrees.orders;}
    static String country(Campaign c,int side){
        if(side!=CROWN)return nation(side);
        return c.career.rebel()?"义军":c.compact.decrees.name();
    }
    private static int land(Campaign c,int side){
        int total=0;
        for(int i=0;i<c.sites.size();i++)
            if(c.sites.get(i).faction==side&&!c.compact.decrees.autonomous(i))total++;
        return total;
    }
    private static int seat(Campaign c,int side){
        if(side==CROWN&&c.career.rank==7)return c.compact.decrees.seat(c);
        int capital=WarRoutes.capital(c,side);
        if(capital>=0&&!c.compact.decrees.autonomous(capital))return capital;
        int last=-1;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.faction!=side||c.compact.decrees.autonomous(i))continue;
            if(s.town)return i;
            last=i;
        }
        return last;
    }
    private static boolean visible(Campaign c,int side){
        return side>=0&&(side<CROWN||side==CROWN&&(c.career.realm==CROWN||c.domain.lands(c,CROWN)>0||
            c.war.nations[CROWN].exile>c.day()||c.compact.decrees.bond[side]>0));
    }
    private static String standing(Campaign c,int side,int held){
        var n=c.war.nations[side];
        if(c.compact.decrees.effective(side)!=side)return "席位由"+c.country(CROWN)+"继承";
        if(held>0)return c.war.strategy(c,side)+"，领地 "+held+" 处";
        if(n.exile>c.day())return "流亡剩余 "+(n.exile-c.day())+" 天";
        if(c.domain.lands(c,side)>0)return "各地自治";
        if(side==CROWN&&c.career.realm==side)return c.career.rank==7?"流亡":"义军";
        return "覆亡";
    }
    static boolean motions(Campaign c){
        int s=c.career.realm,r=c.career.rank;
        return s>=0&&s<CROWN&&r>=4&&r<7;
    }
    private static boolean orders(Campaign c){
        return side(c.career.realm)&&c.career.rank>=5;
    }
    public static void list(Campaign c,List<Entry> out){
        Statecraft book=of(c);int home=c.career.realm;
        book.council.list(c,out);
        for(int side=0;side<=CROWN;side++)if(visible(c,side)){
            int held=land(c,side);
            out.add(new Entry(FIRST+side,country(c,side),standing(c,side,held),side,false));
            if(side!=home)continue;
            if(motions(c)||book.forSide==side){
                int remaining=book.next-c.day();
                String status=book.promised>=0?"军令状":remaining>0?"余 "+remaining+" 天":"四周一议";
                out.add(new Entry(PROPOSAL,"主攻提案",status,home,book.promised>=0));
            }
            if(orders(c))out.add(new Entry(ARMY,"本军调度",c.war.strategy(c,home),home,false));
        }
        if(book.forSide>=0&&book.forSide!=home&&!motions(c))
            out.add(new Entry(PROPOSAL,"主攻提案","军令状",book.forSide,true));
    }
    public static Sheet page(Campaign c,int id){
        if(id==CampaignCouncil.TENT||id==CampaignCouncil.AFTER)return of(c).council.page(c,id);
        if(id==PROPOSAL)return motions(c)||of(c).promised>=0?of(c).motion(c):null;
        if(id==ARMY)return orders(c)?of(c).army(c):null;
        int side=id-FIRST;
        return visible(c,side)?of(c).report(c,side):null;
    }
    private static String chief(int hero){
        return hero==WarPlans.DEPUTY?"无名副将":hero>=0&&hero<LORDS.length?LORDS[hero]:"暂无领军";
    }
    private static String officer(Campaign c,int side){
        if(side==CROWN)return c.playerName;
        int ruler=c.war.nations[side].ruler;
        return ruler>=0?chief(ruler):side==5?"行会代理":"临时执政";
    }
    private static int general(Campaign c,int side){
        var n=c.war.nations[side];
        if(n.general!=-1)return n.general;
        for(Party p:c.parties)if(p.faction==side&&p.hero!=n.ruler&&WarCouncil.available(c,p)){
            int hero=WarPlans.officer(c,p);
            if(hero!=-1)return hero;
        }
        return -1;
    }
    private static void armyLines(Folio f,Campaign c,String task,int site,int leader,int leave){
        f.line(BookRows.line(task+"目标",Folio.site(c,site))).line(BookRows.line(task+"主将",chief(leader)));
        if(leader==-1)return;
        if(leave>c.day()){f.line(BookRows.line(task+"出发日期","第 "+leave+" 天"));return;}
        int camp=c.domain.besieger(c,site);
        f.line(BookRows.line(task+"进度",camp>=0&&WarPlans.officer(c,c.parties.get(camp))==leader?"围攻中":"已出发"));
    }
    private static void diplomacy(Campaign c,int side,Folio f){
        var w=c.war;StringJoiner friends=new StringJoiner("、");
        int wars=0;
        for(int other=0;other<=CROWN;other++){
            if(other==side||!visible(c,other))continue;
            String name=country(c,other);
            if(c.compact.allied(side,other))friends.add(name);
            if(c.domain.hostile(side,other)||w.suspended(side,other)){
                int goal=w.goal(side,other);
                String state=w.suspended(side,other)?"停战 "+Math.max(0,w.truce(side,other)-c.day())+" 天":"交战中";
                f.line(BookRows.line("对"+name+"战线",state))
                    .line(BookRows.line("对"+name+"战争分",w.score(side,other)+" 点"))
                    .line(BookRows.line("与"+name+"关系",w.relation(side,other)+" 点"));
                if(goal>=0)f.line(BookRows.line("战线目标",Folio.site(c,goal)));
                wars++;
            }else if(w.truce(side,other)>c.day())f.line(BookRows.line("与"+name+"休战剩余",(w.truce(side,other)-c.day())+" 天"));
        }
        if(c.domain.hostile(side,AMBER))f.line(BookRows.line("内战",Campaign.FACTIONS[AMBER]+"（"+LORDS[12]+"）"))
            .line(BookRows.line("琥珀关驻军",c.sites.get(AMBER_GATE).guards()+" 人"));
        else if(wars==0)f.line("当前无战事");
        if(wars>1)f.line("战争分按战线分别结算，议和移交与其他战线的得失另计。");
        f.line(BookRows.line("盟国",friends.length()==0?"无":friends.toString()));
    }
    private static void preference(Campaign c,int side,Folio f){
        var n=c.war.nations[side];
        if(c.war.fighting(c,side)==0)return;
        int cap=seat(c,side);
        if(n.restUntil>c.day())f.line(BookRows.line("重整期限","至第 "+n.restUntil+" 天"));
        else if(cap>=0&&(c.domain.besieger(c,cap)>=0||c.domain.siege==cap))f.line("都城被围，优先固守。");
        else if(n.food<10&&!WarEconomy.canBuy(c,side)&&n.policy==PEACE)f.line("缺粮且无从购粮，转而求和。");
        else if(c.compact.budgetFrozen(c,side))f.line("停印期间军费暂停。");
        else if(n.decree==n.policy&&n.decreeUntil>c.day())
            f.line(BookRows.line("军令",c.war.strategy(c,side)+(n.decreeSite<0?"":"（"+Folio.site(c,n.decreeSite)+"）")));
        else{
            int bias=WarPlans.bias(side,n.policy,week(c));
            f.line(BookRows.line("战略评分",n.grade+" 点")).line(BookRows.line("目标价值",n.value+" 点"));
            if(bias!=0)f.line(BookRows.line("国势修正",(bias>0?"+":"")+bias+" 点"));
        }
    }
    private static int focus(Campaign c,int side){
        var n=c.war.nations[side];
        if(n.target>=0)return n.target;
        if(n.raid>=0)return n.raid;
        return seat(c,side);
    }
    private static int nearby(Campaign c,int side){
        var blocs=c.compact.congress.blocs;
        int field=blocs.fieldSide(c);
        if(!blocs.permits(c,side)||!c.domain.hostile(field,side)||!c.compact.congress.warAllowed(c,field,side))return -1;
        int found=-1;double best=Double.MAX_VALUE;
        for(int i=0;i<c.parties.size();i++){
            var p=c.parties.get(i);
            if(p.faction!=side||!WarCouncil.available(c,p)||p.camp>=0)continue;
            double distance=Math.hypot(p.x-c.x,p.y-c.y);
            if(distance<best){best=distance;found=i;}
        }
        return found;
    }
    private static int cohort(Campaign c,int side){
        if(side!=c.compact.congress.blocs.fieldSide(c)||side==CROWN)return -1;
        if(side!=c.career.realm)return c.career.appointment(c);
        int chief=commander(c);
        if(chief>=0)return c.parties.indexOf(lord(c,chief));
        int nearest=c.career.appointment(c);
        return nearest>=0&&WarCouncil.available(c,c.parties.get(nearest))?nearest:-1;
    }
    private static int captive(Campaign c,int hero){
        if(hero<0||hero>=LORDS.length||!c.compact.absent(c,hero)||c.compact.detained(hero)!=Compact.PRISON)return -1;
        return c.compact.holder(hero);
    }
    private static int captives(Campaign c,int side){
        int mask=0;
        for(int hero=0;hero<LORDS.length;hero++){
            int holder=captive(c,hero);
            if(!side(holder)||holder==side)continue;
            Party p=lord(c,hero);
            if((p==null?hero/2:p.faction)==side)mask|=1<<hero;
        }
        return mask;
    }
    private int edition(Campaign c,int side,int... extra){
        int hash=(revision*31+side)*31+c.day();
        hash=(hash*31+c.career.rank)*31+c.career.realm;
        for(int value:extra)hash=hash*101+value;
        return hash;
    }
    private Sheet report(Campaign c,int side){
        int held=land(c,side),cap=seat(c,side);
        var w=c.war;var n=w.nations[side];int ruler=n.ruler,chief=general(c,side);
        int actor=held>0&&CampaignCouncil.speaking(c,side,ruler)?ruler+8:-1;
        boolean hostile=c.domain.hostile(c.career.realm,side);
        int local=c.here>=0&&c.sites.get(c.here).faction==side&&(hostile||c.domain.canAttack(c,c.here))?c.here:-1;
        int hunt=nearby(c,side),join=cohort(c,side),prisoners=captives(c,side);
        int debt=c.compact.decrees.bond[side];
        int seller=held>0?ArmyProvisions.market(c,side,true):-1;
        int stamp=edition(c,side,ruler,local,hunt,join,prisoners,debt,seller,n.food);
        for(int mask=prisoners;mask!=0;mask&=mask-1)stamp=stamp*11+captive(c,Integer.numberOfTrailingZeros(mask));
        int place=hostile&&local>=0?local:side==c.career.realm?focus(c,side):cap;
        var f=new Folio(FIRST+side,stamp,country(c,side),standing(c,side,held),place,side,actor);
        if(held>0){
            if(actor>=0)f.line(WarVoices.say(c,side,cap));
            f.line(BookRows.line("执政者",officer(c,side)+(ruler>=0&&actor<0?"（不在位）":"")))
                .line(BookRows.line("都城",Folio.site(c,cap)));
            f.line(BookRows.line("可调军力",w.armed(c,side)+" 人")).line(BookRows.line("军队士气",n.morale+" 点"));
            if(chief!=-1)f.line(BookRows.line("主将",chief(chief)));
            f.line(BookRows.line("国库",n.treasury+" 银")).line(BookRows.line("王权",n.authority+" 点"))
                .line(BookRows.line("离心",n.discord+" 点")).line(BookRows.line("忠诚",n.loyalty+" 点"));
            if(n.shipment!=null&&c.day()-n.shipment.day()<7)f.line(n.shipment.account(c));
            if(n.target>=0){armyLines(f,c,"主攻",n.target,n.general,n.muster);f.line(SiegeColumn.detail(c,n));}
            if(n.raid>=0)armyLines(f,c,"破袭",n.raid,n.raider,n.raidMuster);
            for(String row:w.rationaleRows(c,side))f.line(row);
            preference(c,side,f);
            diplomacy(c,side,f);
            if(side==c.career.realm){
                if(motions(c))f.line("校尉以上每四周可提议一次主攻目标。");
                if(orders(c))f.line(BookRows.line("本军调度",c.career.rank==7?"全国军团":chief(commander(c))));
            }
        }else{
            if(n.exile>c.day())f.line("王廷流亡至第 "+n.exile+" 天");
            f.line(BookRows.line("原都城",Folio.site(c,side<CROWN?CAPITAL[side]:-1)));
        }
        if(debt>0)f.line(BookRows.line("持有国债",debt+" 银"));
        if(debt>=PRICE)f.line(BookRows.line("国债提案加成","+10 点"));
        if(join>=0&&join!=c.career.attached){
            Party p=c.parties.get(join);
            f.add(FOLLOW,"随军（"+p.name+"）",p.count+" 人，"+Strategy.plan(c,p));
        }
        if(hunt>=0){
            Party p=c.parties.get(hunt);
            f.add(PURSUE,"截击"+p.name,p.count+" 人，追踪至接战，可亲战或指挥");
        }
        if(local>=0){
            var s=c.sites.get(local);
            String lock=c.domain.siegeRequirement(c,local);
            String order=lock.isEmpty()&&c.domain.campSupport(c,local)>0?
                c.domain.control(c,local):"驻军 "+s.guards()+" 人，在当地扎营";
            f.add(INVEST,"围攻"+s.name,order,lock);
        }
        if(held>0){
            f.add(PAY,"垫军饷","支付 120 银，士气 +"+Math.max(0,Math.min(10,100-n.morale))+" 点",n.morale>=100?"士气已满":missing(c,S))
             .add(GRAIN,"买粮","支付 120 银，粮储 +1 周"+(seller<0?"":"，由"+Folio.site(c,seller)+"供粮"),
                n.food>ArmyProvisions.MAX-ArmyProvisions.WEEK?"粮仓已满":seller<0?"暂无可供粮的市场":missing(c,S))
             .add(BOND,"认购国债","支付 600 银，国库 +600 银。持有满 600 银时提案 +10 点，灭国时损失本金。",
                debt>Integer.MAX_VALUE-PRICE||n.treasury>Integer.MAX_VALUE-PRICE?"国库已满":missing(c,PRICE));
        }
        for(int mask=prisoners;mask!=0;mask&=mask-1){
            int hero=Integer.numberOfTrailingZeros(mask);
            f.add(RANSOM+hero,"赎回"+LORDS[hero],"支付 60 银，与"+country(c,captive(c,hero))+"关系 +3 点",missing(c,S/2));
        }
        return f.sheet();
    }

    // A national offensive is proposed to the court. A field order instead
    // commits one named commander. Neither path creates an extra army.
    private static int plan(Campaign c,int site){return c.sites.get(site).town?SIEGE:TAKE;}
    private static boolean conflict(Campaign c,int side,int site){
        return WarPlans.bias(side,plan(c,site),week(c))<0;
    }
    private static int score(Campaign c,int side,int site){
        return c.compact.proposal(c,side,conflict(c,side,site));
    }
    private static int price(int support){return ((50-support+4)/5)*S;}
    private static String fieldBlock(Campaign c,int side,int site,int policy){
        var n=c.war.nations[side];
        if(!site(site)||!c.domain.hostile(side,c.sites.get(site).faction))return "目标已非敌方领地";
        if(policy==RAID&&c.sites.get(site).faction==AMBER)return "对琥珀关叛军只能攻城";
        if(c.compact.estates.neutral(c,site))return "中立据点";
        if(!c.compact.congress.warAllowed(c,side,c.sites.get(site).faction))return "须先处理盟约";
        String delay=Dominion.assaultDelay(c,site);
        if(!delay.isEmpty())return delay;
        if(policy!=RAID&&WarPlans.lastTown(c,site))return "第 32 周前攻打最后一城须亲自参战";
        if(policy==SIEGE&&n.food<60)return "围城需要 6 周军粮";
        if(c.domain.besieger(c,site)>=0)return "目标暂不可出兵";
        if(n.restUntil>c.day()||c.compact.budgetFrozen(c,side))return "暂缓出兵";
        if(n.food<10&&!WarEconomy.canBuy(c,side))return "军粮不足";
        int cap=WarRoutes.capital(c,side);
        if(cap<0)return "本国无领地";
        if(c.domain.besieger(c,cap)>=0||c.domain.siege==cap)return "都城被围";
        if((WarRoutes.border(c,WarRoutes.owned(c,side))&(1L<<site))==0)return "无相邻前线";
        for(Party p:c.parties)if(p.faction==side&&p.camp>=0&&p.count>0)return "本国已有主攻战场";
        return "";
    }
    private static boolean deployable(Campaign c,int side){
        for(Party p:c.parties)
            if(p.faction==side&&WarCouncil.available(c,p)&&WarPlans.officer(c,p)!=-1&&
                p.camp<0&&c.audience.sentry(c,p)<0&&p.count>=Strategy.mind(p.hero).reserve())return true;
        return false;
    }
    private int orderVersion(Campaign c,int side,int hero){
        var n=c.war.nations[side];
        int stamp=edition(c,side,hero,n.ruler,CampaignCouncil.ruler(c,side),n.decree,n.decreeSite,n.decreeHero,n.decreeUntil,next);
        for(int site:n.top){
            stamp=stamp*53+site;
            if(site>=0)stamp=(stamp*11+c.sites.get(site).faction)*211+score(c,side,site);
        }
        return stamp;
    }
    private Sheet motion(Campaign c){
        int side=promised<0?c.career.realm:forSide;
        var n=c.war.nations[side];
        int ruler=CampaignCouncil.ruler(c,side),actor=ruler<0?-1:ruler+8;
        int place=promised>=0?promised:n.top[0]>=0?n.top[0]:seat(c,side);
        var f=new Folio(PROPOSAL,orderVersion(c,side,-1),"主攻提案",country(c,side)+"（"+CampaignCouncil.chair(c,side,ruler)+"）",place,side,actor);
        if(promised>=0)return f.line(BookRows.line("军令状目标",Folio.site(c,promised)))
            .line(BookRows.line("占领期限","第 "+next+" 天前"))
            .line(BookRows.line("兑现后威望","+5 点")).line(BookRows.line("兑现后守信","+1 点"))
            .line(BookRows.line("逾期后威望","−10 点")).line(BookRows.line("逾期后守信","−2 点"))
            .line("临时停战暂缓结算，正式停战后军令状作废。").sheet();
        f.line(CampaignCouncil.rulerText(c,side,0,place));
        f.line("校尉以上每四周可提一次主攻目标，最多三选一。");
        if(next>c.day())f.line("第 "+next+" 天可再议");
        if(n.top[0]<0)return f.line("本次军议没有可选的主攻目标。").sheet();
        f.line("提案值达到 50 点即采纳，35 至 49 点可出资或立军令状，低于 35 点则驳回。");
        boolean normal=false,opposed=false;
        for(int site:n.top)if(site>=0){
            if(conflict(c,side,site))opposed=true;else normal=true;
        }
        for(String row:c.compact.proposalRows(c,side,!normal))f.line(row);
        if(normal&&opposed)f.line(BookRows.line("性格分歧","−15 点"))
            .line(BookRows.line("有分歧时的提案值",c.compact.proposal(c,side,true)+" 点"));
        for(int i=0;i<n.top.length;i++){
            int site=n.top[i];if(site<0)continue;
            String city=Folio.site(c,site);
            int value=score(c,side,site);
            String reason=next>c.day()?Folio.delay(c,next):fieldBlock(c,side,site,plan(c,site));
            if(reason.isEmpty()&&!deployable(c,side))reason="本国军团须先补员";
            String hint="提案值 "+value+" 点";
            f.line(BookRows.line(city+(conflict(c,side,site)?"（性格分歧）":""),hint));
            if(value>=50||value<35){
                f.add(1+i,"提议攻取"+city,hint+(value>=50?"，可采纳":"，将驳回，四周后可再议"),reason);
            }else{
                int cost=price(value);
                f.add(1+i,"出资攻取"+city,hint+"，出资 "+cost+" 银",reason.isEmpty()?missing(c,cost):reason);
                f.add(4+i,"军令状攻取"+city,hint+"，四周内占领，威望 +5 点、守信 +1 点。逾期威望 −10 点、守信 −2 点。",reason);
            }
        }
        return f.sheet();
    }
    private String orderReason(Campaign c,int side,int hero,int site,int policy){
        if(c.career.influence<5)return "调兵需 5 点威望";
        String block=fieldBlock(c,side,site,policy);
        if(!block.isEmpty())return block;
        if(c.career.rank<7)return orderBlock(c,hero,site,policy);
        var n=c.war.nations[side];
        if(n.decree==policy&&n.decreeSite==site&&n.decreeUntil>c.day())return "这道军令仍在执行";
        return deployable(c,side)?"":"没有可调动的军团";
    }
    private Sheet army(Campaign c){
        int side=c.career.realm,hero=commander(c);var n=c.war.nations[side];
        boolean king=c.career.rank==7;
        String unit=king?"全国军团":hero<0?"暂无可调主将":LORDS[hero]+"军团";
        var f=new Folio(ARMY,orderVersion(c,side,hero),"本军调度",country(c,side)+"（"+unit+"）",focus(c,side),side,
            king||hero<0?-1:8+hero);
        f.line(BookRows.line("现有威望",c.career.influence+" 点")).line(fieldHint());
        f.line(BookRows.line("国家方略",c.war.strategy(c,side)));
        for(String row:c.war.rationaleRows(c,side))f.line(row);
        if(n.target>=0){armyLines(f,c,"主攻",n.target,n.general,n.muster);f.line(SiegeColumn.detail(c,n));}
        if(n.raid>=0)armyLines(f,c,"破袭",n.raid,n.raider,n.raidMuster);
        if(n.top[0]<0)f.line("本次军议没有可选的主攻目标。");
        for(int i=0;i<n.top.length;i++){
            int site=n.top[i];if(site<0)continue;
            String city=Folio.site(c,site);
            int policy=plan(c,site);
            String cost=unit+"，消耗 5 点威望，"+(policy==SIEGE?"围城须有 6 周粮储":"夺取据点");
            f.add(i+1,(policy==SIEGE?"围城":"夺点")+city,cost,orderReason(c,side,hero,site,policy));
            f.add(i+4,"破袭"+city,unit+"，消耗 5 点威望，截断补给",orderReason(c,side,hero,site,RAID));
        }
        if(king&&c.war.fighting(c,side)>0){
            for(int i=0;i<2;i++){
                int policy=i==0?HOLD:REST;
                String reason=c.career.influence<5?"调兵需 5 点威望":
                    n.decree==policy&&n.decreeUntil>c.day()?"这道军令仍在执行":
                    n.food<10&&!WarEconomy.canBuy(c,side)?"缺粮须先求和":"";
                if(reason.isEmpty()&&policy==REST){
                    int cap=seat(c,side);
                    if(n.restUntil>c.day()||c.compact.budgetFrozen(c,side)||cap<0||c.domain.besieger(c,cap)>=0)
                        reason="目前须固守";
                    for(Party p:c.parties)if(p.faction==side&&p.camp>=0&&p.count>0)reason="本国已有主攻战场";
                }
                f.add(7+i,i==0?"固守":"休整","调动全国军团 7 天，消耗 5 点威望",reason);
            }
        }
        return f.sheet();
    }

    public static void choose(Campaign c,int id,int action){
        if(c.encounter>=0||c.domain.underArms()||c.mission.active())return;
        Sheet sheet=page(c,id);
        if(sheet==null)return;
        for(var option:sheet.options())if((option.packet()&31)==action){
            if(!option.available()){c.message=option.blocked();return;}
            Statecraft book=of(c);
            book.revision=(book.revision+1)&0x03ffffff;
            if(id==PROPOSAL)book.propose(c,action);
            else if(id==ARMY)deploy(c,action);
            else if(id==CampaignCouncil.TENT||id==CampaignCouncil.AFTER)book.council.choose(c,id,action);
            else act(c,id-FIRST,action);
            return;
        }
    }
    private void propose(Campaign c,int action){
        int side=c.career.realm;
        int site=c.war.nations[side].top[(action-1)%3],value=score(c,side,site);
        String goal=Folio.site(c,site);
        next=c.day()+TERM;
        if(value<35){
            Folio.reply(c,side,site,goal+"提案被驳回",RanksTalk.plus(CampaignCouncil.rulerText(c,side,4,site),"第 "+next+" 天可再议。"));
            return;
        }
        if(action>=4){promised=site;forSide=side;forFoe=c.sites.get(site).faction;}
        else if(value<50)c.gold-=price(value);
        council.direct(c,side,-1,plan(c,site),site,TERM);
        String result=action>=4?"须在第 "+next+" 天前完成军令状。":value<50?"已出资 "+price(value)+" 银。":"";
        Folio.reply(c,side,site,goal+"提案获采纳",RanksTalk.plus(CampaignCouncil.rulerText(c,side,action>=4?3:value<50?2:1,site),result));
    }
    private static void deploy(Campaign c,int action){
        int side=c.career.realm;
        int site=action>6?-1:c.war.nations[side].top[(action-1)%3];
        int policy=action==8?REST:action==7?HOLD:action>=4?RAID:plan(c,site);
        int hero=commander(c);c.career.influence-=5;
        of(c).council.direct(c,side,c.career.rank==7?-1:hero,policy,site,7);
        String name=c.career.rank==7?country(c,side):chief(hero);
        c.note(name+"领命"+c.war.strategy(c,side)+(site<0?"":"（"+Folio.site(c,site)+"）")+"，消耗 5 点威望。");
        c.chronicle.add(c,Chronicle.ORDER,"调动军团",c.message);
    }
    private static void act(Campaign c,int side,int action){
        var n=c.war.nations[side];
        String label=country(c,side);
        switch(action){
            case PAY->{
                c.gold-=S;n.morale=bound(n.morale+10);
                c.note("为"+label+"垫军饷 120 银，士气现为 "+n.morale+" 点。");
            }
            case GRAIN->{
                if(!ArmyProvisions.buy(c,side,true)){c.message="粮价有变，请重新查看";return;}
                c.note("为"+label+"在"+Folio.site(c,n.shipment.seller())+"买粮，支付 120 银，粮储现为 "+Folio.tenths(n.food)+" 周。");
            }
            case BOND->{
                c.gold-=PRICE;c.compact.decrees.bond[side]+=PRICE;n.treasury+=PRICE;
                c.note("认购"+label+"国债 "+PRICE+" 银，现持有 "+c.compact.decrees.bond[side]+" 银。");
            }
            case FOLLOW->c.career.attach(c,cohort(c,side));
            case PURSUE->c.command("chase",nearby(c,side),0);
            case INVEST->c.domain.begin(c);
            default->{
                int hero=action-RANSOM,holder=captive(c,hero);
                if(!side(holder))return;
                c.gold-=S/2;c.compact.release(hero);c.war.relate(side,holder,3);
                Party p=lord(c,hero);if(p!=null)c.war.absent(c,p);
                c.note("花费 60 银赎回"+LORDS[hero]+"，"+label+"与"+country(c,holder)+"关系 +3 点。");
            }
        }
    }
    public void day(Campaign c){
        int[] debt=c.compact.decrees.bond;
        for(int side=0;side<debt.length;side++){
            if(debt[side]==0||c.war.nations[side].exile>c.day()||c.domain.lands(c,side)>0)continue;
            int principal=debt[side];debt[side]=0;
            Folio.reply(c,side,-1,"国债",country(c,side)+"覆亡，国债本金损失 "+principal+" 银");
        }
        settle(c);
        council.day(c);
    }
    void peace(Campaign c,int a,int b){
        if(promised>=0&&(forSide==a||forSide==b))settle(c);
        council.day(c);
    }
    void captured(Campaign c,int site){
        if(site==promised)settle(c);
        council.day(c);
    }
    private void settle(Campaign c){
        if(promised<0)return;
        int owner=c.sites.get(promised).faction;
        int enemy=forFoe>=0?forFoe:owner;
        boolean taken=owner==forSide&&!c.compact.decrees.autonomous(promised);
        if(!taken&&c.war.suspended(forSide,enemy))return;
        boolean ended=!taken&&!c.domain.hostile(forSide,enemy);
        if(!taken&&!ended&&c.day()<next)return;
        int side=forSide,site=promised;
        promised=forSide=forFoe=-1;
        String city=Folio.site(c,site);
        if(taken){
            c.career.influence+=5;
            c.honour.mark(c,Honour.WORD,1,city+"军令状兑现");
        }else if(!ended){
            c.career.influence=Math.max(0,c.career.influence-10);
            c.honour.mark(c,Honour.WORD,-2,city+"军令状逾期");
        }
        String result=taken?"已攻取，威望 +5 点，守信 +1 点。":ended?"停战后军令状作废。":"已逾期，威望 −10 点，守信 −2 点。";
        Folio.reply(c,side,site,city+"军令状",RanksTalk.plus(CampaignCouncil.rulerText(c,side,taken?5:ended?7:6,site),result));
    }
    public boolean valid(Campaign c){
        return c!=null&&revision>=0&&revision<=0x03ffffff&&next>=0&&next<=c.day()+TERM&&
            council!=null&&council.valid(c)&&
            (promised==-1&&forSide==-1&&forFoe==-1||site(promised)&&forSide>=0&&forSide<CROWN&&next>0&&
                (forFoe==-1||pair(forSide,forFoe)));
    }
}
