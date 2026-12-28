package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import java.util.Arrays;
import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** The weekly strategic estimate. Only the winning orders are handed to the
 * existing moving parties. No pathfinder calls in the target scoring loop. */
final class WarPlans {
    private WarPlans(){}
    private static final double INVALID=Double.NEGATIVE_INFINITY;
    /** Internal command slot only. A deputy has no hero identity, biography,
     * portrait or invitation rights. Never assign the slot to Party.hero. */
    static final int DEPUTY=-2;
    static int officer(Campaign c,Party p){
        if(p.kind==NOBLE)return p.hero;
        return p.kind==2&&c.compact.estates.deputy(c,p)?DEPUTY:-1;
    }
    /** The hired riders are a temporary combat modifier. Do not put them in
     * the garrison, prisoner pool, payroll, or the player's travelling army. */
    static int strength(Campaign c,int side){
        return side(side)?100+c.compact.congress.blocs.cavalry(c,side):100;
    }
    static long force(Campaign c,Party p,int roll){
        int morale=p.faction==AMBER?c.war.morale(AMBER_GATE):c.war.nations[p.faction].morale;
        return (long)p.count*roll*Math.max(10,morale)*strength(c,p.faction);
    }
    static double ratio(Campaign c,int side,int site){
        var target=c.sites.get(site);
        int men=0,help=0;
        for(Party p:c.parties){
            if((p.faction!=side&&p.faction!=target.faction)||!available(c,p))continue;
            if(p.faction==side){
                if(p.camp<0||p.camp==site)men+=p.count;
            }else if(p.camp<0){
                int ticks=7*PER_DAY-Math.max(0,p.readyAt-c.time);
                if(ticks>0&&Math.hypot(p.x-target.x,p.y-target.y)<=ticks*WorldAI.speed(p)/Campaign.PER_HOUR)
                    help+=p.count;
            }
        }
        double attack=men*c.war.nations[side].morale/60.*strength(c,side)/100;
        double defence=target.guards()*(target.town?1.5:1)+help*.5*strength(c,target.faction)/100;
        return Math.min(3,Math.max(.3,attack/Math.max(1,defence)));
    }
    static boolean lastTown(Campaign c,int site){
        var s=c.sites.get(site);
        if(!s.town||s.faction==AMBER||week(c)>=32)return false;
        for(var other:c.sites)if(other!=s&&other.town&&other.faction==s.faction)return false;
        return true;
    }
    static int output(Campaign c,long home){
        int mask=0;
        for(long m=home;m!=0;m&=m-1){
            int i=Long.numberOfTrailingZeros(m);
            int good=Realm.PLACES[i].produce();
            if(!c.compact.decrees.autonomous(i)&&!c.compact.estates.neutral(c,i)&&c.war.productPercent(c,i,good)>0)
                mask|=1<<good;
        }
        return mask;
    }
    private static double value(Campaign c,int side,int id,int supplies,long home,long land,long border){
        var s=c.sites.get(id);int enemy=s.faction;
        int good=Realm.PLACES[id].produce();
        // The border wells are supplied by the sluice at 赭岩驿 even though
        // the market entry there represents hides, not a seventh trade good.
        boolean missing=(supplies&(1<<good))==0||side==7&&id==40;
        boolean homeland=c.compact.congress.legal(id)==side;
        int objective=c.war.goal(side,enemy);
        // Where the original objective is now inaccessible, the first
        // necessary objective is to reopen a severed domestic road. Either
        // end can stage the actual counterattack. This does not fabricate
        // extra treaty points or discard the country's underlying claim.
        long neighbours=WarRoutes.links(c,id);
        boolean reopen=homeland&&objective>=0&&((border|home)&(1L<<objective))==0&&
            (((land&~home)|(1L<<objective))&neighbours)!=0;
        double distance=Double.MAX_VALUE;
        for(long m=(reopen?land:home)&neighbours;m!=0;m&=m-1){
            var post=c.sites.get(Long.numberOfTrailingZeros(m));
            distance=Math.min(distance,Math.hypot(post.x-s.x,post.y-s.y));
        }
        boolean claim=objective==id||reopen||side==5&&enemy==4&&objective==28&&id==29;
        double base=(claim?30:0)+(missing?25:0)+(WarRoutes.cuts(c,enemy,id)?15:0)+(s.town?15:0)
            +(homeland?20:0)+(id==PREFERRED[side]?10:0)-distance/4;
        return Math.max(base,counterTarget(c,side,id,missing,distance,home));
    }
    /** A country controlling the contested crossing need not abandon its
     * original war goal to cut the enemy's line of reinforcement. This is an
     * operational priority only. It never earns hold points or changes a treaty. */
    static double counterTarget(Campaign c,int side,int id,boolean missing,double distance,long home){
        if(!side(side)||!site(id)||id!=PREFERRED[side])return INVALID;
        var target=c.sites.get(id);
        int enemy=target.faction;
        int held=c.war.goal(side,enemy);
        if(!site(held)||(home&(1L<<held))==0||!c.domain.hostile(side,enemy)||
            c.domain.siege==held||c.domain.besieger(c,held)>=0||c.war.unsettled(held))return INVALID;
        var n=c.war.nations[side];
        if(n.wear>=80||n.food<30||n.morale<25||c.sites.get(held).guards()<3)return INVALID;
        double strength=ratio(c,side,id);
        if(strength<.8)return INVALID;
        // Existing war scoring is retained for claims. For a secondary objective,
        // compare value, priority, feasibility, urgency and cost on a 0..100 scale.
        int links=Long.bitCount(WarRoutes.links(c,id)&WarRoutes.owned(c,enemy));
        boolean crossing=(WarRoutes.links(c,id)&(1L<<held))!=0;
        double value=Math.min(30,Math.min(12,target.prosperity*.15)+Math.min(8,links*2)+
            (target.town?6:0)+(missing?8:0));
        double feasible=Math.min(25,25*(strength-.4));
        double urgency=crossing?10:0;
        double cost=Math.min(30,distance/8+Math.max(0,60-n.food)/5.);
        double score=value+20+feasible+urgency-cost;
        return score>=50?score:INVALID;
    }
    static int bias(int side,int policy,int week){
        int season=(week-1)/4%4;
        return switch(side){
            case 0->policy==TAKE?10:season==2&&policy==REST?15:0;
            case 1->policy==HOLD||policy==RAID?8:0;
            case 2->policy==RAID?15:policy==SIEGE?-15:0;
            case 3->policy==SIEGE?15:policy==PEACE?-5:0;
            case 4->policy==HOLD?15:season==3&&policy==TAKE?10:0;
            case 5->policy==PEACE?10:policy==RAID?5:0;
            case 6->policy==SIEGE?8:policy==HOLD?5:0;
            case 7->policy==RAID?18:policy==HOLD?-10:0;
            default->0;
        };
    }
    static double grade(Nation n,int plan,double r,int food,int score,double worth,boolean city){
        return switch(plan){
            case HOLD->40+(1-r)*40+n.discord*.2;
            case TAKE->30+(r-1)*50+worth*.3-n.wear*.3;
            case SIEGE->city&&n.food>=60?15+(r-1.3)*90+n.food*.2-n.wear*.3:INVALID;
            case RAID->35+(food<60?15:0)+(r<1?15:0);
            case REST->n.wear*.4+Math.max(0,60-n.morale)*.8+(n.food<40?25:0);
            case PEACE->n.wear*.7-score*.4+(n.food<30?25:0)-20;
            default->INVALID;
        };
    }
    private static void insert(Nation n,double[] rank,int id,double value){
        for(int k=0;k<3;k++)if(value>rank[k]){
            for(int j=2;j>k;j--){rank[j]=rank[j-1];n.top[j]=n.top[j-1];}
            rank[k]=value;n.top[k]=id;break;
        }
    }
    private static int appoint(Campaign c,int side,int site,int except,boolean raider){
        if(site<0)return -1;
        var goal=c.sites.get(site);
        int best=-1;double high=INVALID;
        var n=c.war.nations[side];
        for(Party p:c.parties){
            if(p.faction!=side||!available(c,p)||p.camp>=0||
                c.audience.sentry(c,p)>=0||p.count<Strategy.mind(p.hero).reserve())continue;
            int slot=officer(c,p);
            if(slot==-1||slot==except)continue;
            if(n.decreeHero>=0&&n.decreeUntil>c.day()&&(n.decree==RAID)==raider&&
                (n.decreeSite<0||n.decreeSite==site)){
                if(slot==n.decreeHero)return slot;
                continue;
            }
            var character=Strategy.mind(p.hero);
            double fit=p.count*3-Math.hypot(p.x-goal.x,p.y-goal.y)*.25+
                (raider?character.reach()*.12:goal.town?character.fort()*.32:character.risk());
            if(fit>high){best=slot;high=fit;}
        }
        return best;
    }
    // The royal army needs a reachable gate and a real commander. Use the
    // normal muster, siege and withdrawal rules, not a diplomatic war slot.
    private static boolean recoverGate(Campaign c,int side,Nation n,int oldTarget,boolean hadGeneral,long land){
        if(!c.domain.hostile(side,AMBER))return false;
        int assault=c.domain.besieger(c,AMBER_GATE);
        if(assault>=0&&c.parties.get(assault).faction!=side)return false;
        if(assault<0){
            int seat=WarRoutes.capital(c,side);
            if(seat<0||c.domain.siege==seat||c.domain.siege==AMBER_GATE||c.domain.besieger(c,seat)>=0||
                n.restUntil>c.day()||c.compact.budgetFrozen(c,side)||n.food<10||
                !c.compact.congress.warAllowed(c,side,AMBER)||
                (WarRoutes.border(c,WarRoutes.linked(c,land,seat))&1L<<AMBER_GATE)==0)return false;
            if(n.decree>=0&&n.decreeUntil>c.day()&&n.decreeSite!=AMBER_GATE)return false;
            for(Party p:c.parties)if(p.faction==side&&p.camp>=0&&p.count>0)return false;
        }
        n.policy=SIEGE;n.target=n.top[0]=AMBER_GATE;
        n.ratio=(int)Math.round(ratio(c,side,AMBER_GATE)*100);
        if(assault>=0)return true;
        n.general=appoint(c,side,AMBER_GATE,-1,false);
        if(n.general!=-1&&(!hadGeneral||oldTarget!=AMBER_GATE||n.muster==0)){
            n.muster=c.day()+7;
            announce(c,side,AMBER_GATE,false,n.muster);
        }
        return true;
    }
    /** A landless column needs an existing war and a legal homeland.  The
     * ordinary protection clock still applies at departure and on arrival. */
    static boolean returnOrder(Campaign c,int side,int site,int day){
        if(!side(side)||side==CROWN||!site(site))return false;
        var n=c.war.nations[side];var place=c.sites.get(site);
        return n.exile>day&&n.restUntil<=c.day()&&n.food>=10&&!c.compact.budgetFrozen(c,side)&&
            c.compact.congress.legal(site)==side&&pair(side,place.faction)&&c.domain.hostile(side,place.faction)&&
            !c.war.suspended(side,place.faction)&&c.compact.congress.warAllowed(c,side,place.faction)&&
            place.protectedUntil<=Math.max(c.time,(day-1)*PER_DAY)&&site!=c.domain.siege&&
            !lastTown(c,site)&&!c.compact.estates.neutral(c,site)&&!c.compact.decrees.autonomous(site);
    }
    private static void returnMarch(Campaign c,int side,Nation n,int oldSite,int oldChief){
        if(side==CROWN||n.exile<=c.day()||c.war.fighting(c,side)==0)return;
        // A camp already on the map has first claim. Do not order a second
        // expedition or replace its clock, commander or actual support.
        for(Party p:c.parties)if(p.faction==side&&p.camp>=0&&available(c,p)&&officer(c,p)!=-1){
            if(!returnOrder(c,side,p.camp,c.day()))return;
            n.general=officer(c,p);n.policy=c.sites.get(p.camp).town?SIEGE:TAKE;
            n.target=n.top[0]=p.camp;n.focus=c.sites.get(p.camp).faction;
            n.ratio=(int)Math.round(ratio(c,side,p.camp)*100);
            SiegeColumn.assemble(c,side,p,n);return;
        }
        boolean decree=n.decree>=0&&c.day()<n.decreeUntil;
        if(decree&&n.decree!=TAKE&&n.decree!=SIEGE)return;
        double best=INVALID;
        for(int id=0;id<c.sites.size();id++){
            if(c.compact.congress.legal(id)!=side||decree&&n.decreeSite>=0&&id!=n.decreeSite||
                c.domain.besieger(c,id)>=0)continue;
            var s=c.sites.get(id);
            if(s.town&&n.food<20)continue;
            for(Party p:c.parties){
                if(p.faction!=side||!available(c,p)||p.camp>=0||p.inactiveUntil>c.time||
                    p.intent==Strategy.ORDER||p.intent==Strategy.RELIEF||c.audience.sentry(c,p)>=0)continue;
                int slot=officer(c,p);
                if(slot==-1||decree&&n.decreeHero>=0&&slot!=n.decreeHero)continue;
                var mind=Strategy.mind(p.hero);
                if(p.count<mind.reserve())continue;
                boolean retain=id==oldSite&&oldChief==slot&&n.muster>0;
                int depart=retain?Math.max(c.day(),n.muster):c.day()+7;
                if(!returnOrder(c,side,id,depart))continue;
                double distance=Math.hypot(p.x-s.x,p.y-s.y);
                double wall=s.guards()*c.war.morale(id)/60.+(s.town?s.wall/12.+s.work:1);
                if(c.domain.siegeTrain.fortified(id))wall*=c.domain.siegeTrain.defence(id);
                double power=force(c,p,100)/600000.;
                if(!s.town&&power<=wall)continue;
                // The second lord must still travel and join the siege in person.
                if(s.town&&power<=wall&&ratio(c,side,id)<1.1)continue;
                double merit=power-wall-distance*.08+(s.town?mind.fort()*.07:6)+
                    (c.war.goal(side,s.faction)==id?3:0)+(retain?12:0);
                if(merit<=best)continue;
                n.target=id;n.general=slot;best=merit;
            }
        }
        if(n.target<0)return;
        var place=c.sites.get(n.target);
        n.policy=place.town?SIEGE:TAKE;n.top[0]=n.target;n.focus=place.faction;
        n.grade=n.value=(int)Math.round(best);n.ratio=(int)Math.round(ratio(c,side,n.target)*100);
        SiegeColumn.assemble(c,side,null,n);
        if(n.target!=oldSite||n.general!=oldChief||n.muster<=0){
            n.muster=c.day()+7;announce(c,side,n.target,false,n.muster);
        }
    }
    /** Assemble on a safe road outside the occupying country's borders.
     * Neutral markets neither provide recruits nor count as a home base. */
    private static int refuge(Campaign c,Party p,int goal){
        var front=c.sites.get(goal);int pick=-1;double best=Double.POSITIVE_INFINITY;
        for(int id=0;id<c.sites.size();id++){
            var s=c.sites.get(id);
            if(!side(s.faction)||c.domain.hostile(p.faction,s.faction)||c.domain.siege==id||
                c.domain.besieger(c,id)>=0||c.war.burned(c,id))continue;
            double d=Math.hypot(s.x-front.x,s.y-front.y);
            if(d>Strategy.mind(p.hero).reach())continue;
            double cost=d+Math.hypot(s.x-p.x,s.y-p.y)*.4-(c.compact.allied(p.faction,s.faction)?30:0);
            if(cost<best){best=cost;pick=id;}
        }
        if(pick>=0&&p.x==c.sites.get(pick).x&&p.y==c.sites.get(pick).y)return -1;
        return pick;
    }
    static void decide(Campaign c,int side){
        var war=c.war;
        Nation n=war.nations[side];
        int old=n.policy,oldTarget=n.target,oldRaid=n.raid,oldChief=n.general;
        boolean hadGeneral=n.general!=-1,hadRaider=n.raider!=-1;
        n.target=n.raid=n.general=n.raider=n.wing=n.focus=-1;n.value=n.grade=0;n.ratio=100;
        Arrays.fill(n.top,-1);
        long land=WarRoutes.owned(c,side);
        if(land!=0&&recoverGate(c,side,n,oldTarget,hadGeneral,land))return;
        int wars=war.fighting(c,side);
        if(land==0){n.policy=REST;returnMarch(c,side,n,oldTarget,oldChief);return;}
        if(wars==0){n.policy=REST;return;}
        int seat=WarRoutes.capital(c,side);
        long home=WarRoutes.linked(c,land,seat);
        int supplies=output(c,home);
        boolean decree=n.decree>=0&&c.day()<n.decreeUntil;
        if(decree&&site(n.decreeSite)&&(n.decree==TAKE||n.decree==RAID||n.decree==SIEGE)){
            int foreign=c.sites.get(n.decreeSite).faction;
            decree=foreign!=AMBER&&c.domain.hostile(side,foreign)&&c.compact.congress.warAllowed(c,side,foreign);
        }
        double[] ranking={INVALID,INVALID,INVALID};
        int camp=-1,weakest=101,enemy=-1;
        for(Party p:c.parties)if(p.faction==side&&p.camp>=0&&p.count>0&&officer(c,p)!=-1&&
            c.sites.get(p.camp).faction!=AMBER){camp=p.camp;break;}
        for(int foe=0;foe<SIDES;foe++)if(c.domain.hostile(side,foe)&&war.score(side,foe)<weakest){
            weakest=war.score(side,foe);enemy=foe;
        }
        int town=-1;
        double cityValue=INVALID,combined=INVALID;
        int joint=-1;
        long border=WarRoutes.border(c,home);
        for(long m=border;m!=0;m&=m-1){
            int id=Long.numberOfTrailingZeros(m);
            if(id>=c.sites.size())continue;
            var s=c.sites.get(id);
            if(s.faction==AMBER||!c.domain.hostile(side,s.faction)||s.protectedUntil>c.time||c.domain.siege==id||
                id!=camp&&!c.compact.congress.warAllowed(c,side,s.faction)||
                c.domain.besieger(c,id)>=0&&id!=camp)continue;
            double v=value(c,side,id,supplies,home,land,border);
            if(s.town&&v>cityValue){cityValue=v;town=id;}
            if(!decree&&camp<0&&s.town){
                double priority=SiegeColumn.priority(c,side,id,oldTarget,v,home);
                if(priority>combined){combined=priority;joint=id;}
            }
            insert(n,ranking,id,v);
        }
        int best=n.top[0];
        if(!side(enemy)){n.policy=REST;return;}
        int choice=best;
        if(decree&&site(n.decreeSite)&&c.domain.hostile(side,c.sites.get(n.decreeSite).faction))choice=n.decreeSite;
        if(camp>=0)choice=camp;
        if(choice>=0)enemy=c.sites.get(choice).faction;
        n.focus=enemy;
        int enemyFood=war.nations[enemy].food;
        double r=choice<0?1:ratio(c,side,choice);
        double worth=best<0?0:ranking[0];
        n.value=(int)Math.round(worth);n.ratio=(int)Math.round(r*100);
        double[] scores=new double[6];
        int plan=HOLD;
        for(int k=0;k<6;k++){
            double strength=k==SIEGE&&town>=0?ratio(c,side,town):r;
            double weight=grade(n,k,strength,enemyFood,weakest,worth,town>=0);
            if(k==SIEGE&&cityValue<35||(k==TAKE||k==RAID)&&worth<35)weight=INVALID;
            if(k==TAKE&&best>=0&&c.sites.get(best).town&&n.food<60)weight=INVALID;
            if(k==SIEGE&&combined>weight){weight=combined;town=joint;}
            scores[k]=weight+bias(side,k,week(c))+c.compact.estates.modifier(side,k)+
                (n.expires[k]>c.day()?n.bias[k]:0);
            if(side==1&&k==RAID&&c.routes.launched(c))scores[k]+=10;
            if(scores[k]>scores[plan])plan=k;
        }
        if(scores[plan]<scores[old]+8)plan=old;
        if(decree)plan=n.decree;
        if(camp>=0&&plan!=PEACE)plan=SIEGE;
        if(c.compact.budgetFrozen(c,side)&&plan!=PEACE)plan=HOLD;
        if(n.food<10&&!WarEconomy.canBuy(c,side)&&!(side==4&&war.snowRoad&&choice==34&&decree))plan=PEACE;
        if(c.domain.siege==seat||c.domain.besieger(c,seat)>=0)plan=HOLD;
        if(n.restUntil>c.day())plan=HOLD;
        if(plan==SIEGE&&camp<0&&!decree)choice=town;
        if((plan==TAKE||plan==RAID||plan==SIEGE)&&choice<0)plan=HOLD;
        if(choice>=0&&(plan==TAKE||plan==SIEGE)&&lastTown(c,choice)&&camp<0)plan=PEACE;
        n.policy=plan;
        WarVoices.change(c,side,enemy,seat,old);
        n.grade=Double.isFinite(scores[plan])?(int)Math.round(scores[plan]):0;
        if(plan==TAKE||plan==SIEGE){
            n.target=choice;
            if(choice>=0){
                n.focus=c.sites.get(choice).faction;
                n.ratio=(int)Math.round(ratio(c,side,choice)*100);
            }
        }
        if(plan==RAID)n.raid=choice;
        if(camp>=0){
            if(plan==SIEGE&&c.sites.get(camp).town){
                int index=c.domain.besieger(c,camp);
                if(index>=0){
                    var leader=c.parties.get(index);
                    n.general=officer(c,leader);
                    SiegeColumn.assemble(c,side,leader,n);
                }
            }
            if(plan==HOLD||plan==PEACE)for(Party p:c.parties)
                if(p.faction==side&&p.camp==camp&&officer(c,p)!=-1&&p.intent!=Strategy.ORDER&&
                    (c.career.attached<0||c.parties.get(c.career.attached)!=p))recall(c,p);
            return;
        }
        if(n.target<0&&n.raid<0)return;
        if(n.target>=0&&(!decree||n.decreeHero<0)&&ranking[1]>=35&&scores[RAID]>=scores[HOLD]&&n.top[1]!=n.target)n.raid=n.top[1];
        n.general=appoint(c,side,n.target,-1,false);
        SiegeColumn.assemble(c,side,null,n);
        if(n.wing>=0)n.raid=-1;
        n.raider=appoint(c,side,n.raid,n.general,true);
        // A secondary raid must neither postpone an existing expedition nor
        // be announced after its start date. Missing officers have no march.
        if(n.general!=-1&&(n.target!=oldTarget||!hadGeneral||n.muster==0)){
            n.muster=c.day()+7;
            announce(c,side,n.target,false,n.muster);
        }
        if(n.raider!=-1&&(n.raid!=oldRaid||!hadRaider||n.raidMuster==0)){
            n.raidMuster=c.day()+7;
            announce(c,side,n.raid,true,n.raidMuster);
        }
    }
    private static void announce(Campaign c,int side,int id,boolean raid,int departure){
        c.fronts.approach(c,id,side,raid);
        if(!raid)CampaignCouncil.of(c).begin(c,side,id);
        c.compact.bulletins.post(c,side,id,"集结",WarVoices.march(c,side,id,raid,departure),-1,false,true);
    }
    static int departure(Campaign c,Party p){
        if(p.faction==AMBER)return 0;
        int slot=officer(c,p);
        Nation n=c.war.nations[p.faction];
        return slot==-1?0:slot==n.general||SiegeColumn.assigned(c,p,n)?n.muster:slot==n.raider?n.raidMuster:0;
    }
    static int order(Campaign c,Party p){
        int slot=officer(c,p);
        if(!side(p.faction)||slot==-1)return -1;
        Nation n=c.war.nations[p.faction];
        boolean raid=slot==n.raider;
        boolean wing=SiegeColumn.assigned(c,p,n);
        int site=raid?n.raid:slot==n.general||wing?n.target:-1;
        if(site<0||site==c.domain.siege)return -1;
        int at=c.domain.besieger(c,site);
        if(at>=0&&(!wing||c.parties.get(at).faction!=p.faction||c.parties.get(at).hero!=n.general))return -1;
        var s=c.sites.get(site);
        boolean exile=n.exile!=0&&p.faction!=CROWN;
        if(exile&&(raid||!returnOrder(c,p.faction,site,Math.max(c.day(),n.muster))))return -1;
        if(!c.domain.hostile(p.faction,s.faction)||!exile&&s.protectedUntil>c.time||c.compact.absent(c,p.hero)||
            !c.compact.congress.warAllowed(c,p.faction,s.faction))return -1;
        if(c.day()<(raid?n.raidMuster:n.muster)){
            int post=exile?refuge(c,p,site):closest(c,s.x,s.y,p.faction,false);
            if(post>=0)p.intent=Strategy.MUSTER;
            return post;
        }
        p.intent=raid?Strategy.RAID:Strategy.STORM;
        return site;
    }
}
