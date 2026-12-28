package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.WarCouncil.Nation;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.Dominion.*;

/** A second lord marches, gets intercepted, and pays losses as a real party.
 * The marshal owns the investment. A supporting column never duplicates its camp. */
final class SiegeColumn {
    private SiegeColumn(){}
    private static boolean free(Campaign c,int side,Party p){
        return p.kind==NOBLE&&p.faction==side&&p.hero>=0&&!c.compact.absent(c,p.hero)
            &&p.count>=Math.max(10,Strategy.mind(p.hero).reserve())&&p.camp<0
            &&c.audience.sentry(c,p)<0&&p.intent!=Strategy.ORDER&&p.intent!=Strategy.RECOVER
            &&p.intent!=Strategy.RELIEF&&p.inactiveUntil<=c.time;
    }
    private static int officer(Campaign c,int side,int except){
        int id=-1,force=0;
        for(Party p:c.parties)if(p.hero!=except&&free(c,side,p)&&p.count>force){id=p.hero;force=p.count;}
        return id;
    }
    /** Compare only the two deployable forces, the actual wall and relief nearby.
     * Protect the last capital and never ignore a decree, famine or siege at home. */
    static double priority(Campaign c,int side,int id,int old,double base,long home){
        if(id<0||side>=CROWN||WarPlans.lastTown(c,id)||WarCouncil.week(c)<2)return Double.NEGATIVE_INFINITY;
        var n=c.war.nations[side];var t=c.sites.get(id);
        if(!t.town||n.food<36||n.morale<42||n.wear>=68||n.treasury<WarCouncil.S||
                (home&WarRoutes.links(c,id))==0||!c.compact.congress.warAllowed(c,side,t.faction))
            return Double.NEGATIVE_INFINITY;
        int first=officer(c,side,-1),second=officer(c,side,first);
        if(second<0)return Double.NEGATIVE_INFINITY;
        int men=0,aid=0,risk=0;double march=0;
        for(Party p:c.parties)if(p.kind==NOBLE&&WarCouncil.available(c,p)){
            double dist=Math.hypot(t.x-p.x,t.y-p.y);
            if(p.hero==first||p.hero==second){
                men+=p.count;risk+=Strategy.mind(p.hero).fort();march=Math.max(march,dist);
            }else if(p.faction==t.faction&&p.camp<0&&dist<Strategy.mind(p.hero).reach())aid+=p.count;
        }
        double strength=men*n.morale/60.*WarPlans.strength(c,side)/100;
        double wall=t.guards()*c.war.morale(id)/60.0+t.wall/12.+t.work;
        if(c.domain.siegeTrain.fortified(id))wall*=c.domain.siegeTrain.defence(id);
        double balance=strength/Math.max(1,wall+aid*.44);
        if(balance<1.06||men<30)return Double.NEGATIVE_INFINITY;
        int claim=c.war.goal(side,t.faction);
        boolean recovered=WarCouncil.site(claim)&&c.sites.get(claim).faction==side;
        boolean homeland=c.compact.congress.legal(id)==side;
        double gain=(recovered?14:0)+(homeland?12:0)+Math.max(0,Math.min(13,base*.3));
        return 21+gain+Math.min(29,36*(balance-1))+.052*risk-.04*march+
            Math.min(12,(n.food-36)*.20)-n.wear*.24+(old==id?9:0);
    }
    static void assemble(Campaign c,int side,Party leader,Nation n){
        if(n.target<0||n.general<0||n.policy!=WarCouncil.SIEGE||!c.sites.get(n.target).town||
                c.sites.get(n.target).faction==AMBER||n.food<20||side>=CROWN)return;
        if(leader==null&&n.general>=0)leader=lord(c,n.general);
        if(leader==null||leader.faction!=side||leader.count<1||leader.intent==Strategy.ORDER)return;
        n.wing=officer(c,side,n.general);
    }
    static String detail(Campaign c,Nation n){
        if(n.target<0||n.wing<0||n.general<0||n.policy!=WarCouncil.SIEGE)return "";
        var p=lord(c,n.wing);
        if(p==null||!assigned(c,p,n))return "";
        boolean arrived=at(c,p,n.target);
        return LORDS[n.wing]+"率 "+p.count+" 人协攻，"+(arrived?"已会师":c.day()<n.muster?"集结中":"行军中");
    }
    static boolean assigned(Campaign c,Party p,Nation n){
        if(p.kind!=NOBLE||p.hero<0||p.hero!=n.wing||p.count<=0||n.target<0||
            n.policy!=WarCouncil.SIEGE||n.general<0||c.compact.absent(c,p.hero)||
            !WarCouncil.side(p.faction)||c.war.nations[p.faction]!=n||c.audience.sentry(c,p)>=0||
            p.intent==Strategy.ORDER||p.intent==Strategy.RELIEF||n.food<10)return false;
        var general=lord(c,n.general);
        if(general==null||general.faction!=p.faction||general.count<=0||c.compact.absent(c,n.general))return false;
        var town=c.sites.get(n.target);
        return town.town&&town.protectedUntil<=c.time&&c.domain.hostile(p.faction,town.faction)
            &&c.compact.congress.warAllowed(c,p.faction,town.faction);
    }
    private static boolean at(Campaign c,Party p,int id){
        if(p==null||p.count<=0||p.kind!=NOBLE||p.intent!=Strategy.STORM||p.camp>=0||p.destination!=id||
                !p.path.isEmpty()||c.compact.absent(c,p.hero)||c.audience.sentry(c,p)>=0)return false;
        var s=c.sites.get(id);
        return p.x==s.x&&p.y==s.y;
    }
    static Party arrived(Campaign c,Party leader){
        if(leader.camp<0||leader.kind!=NOBLE||!WarCouncil.side(leader.faction))return null;
        Nation n=c.war.nations[leader.faction];
        if(leader.hero!=n.general||n.wing<0||n.target!=leader.camp||leader.hero==n.wing)return null;
        Party p=lord(c,n.wing);
        return at(c,p,leader.camp)&&p.faction==leader.faction&&assigned(c,p,n)?p:null;
    }
    /** Formation membership is local to the camp, not to the kingdom.
     * A relief column must fight both units even when it first meets the wing. */
    static Party partner(Campaign c,Party p){
        if(p.kind!=NOBLE||p.count<=0||p.hero<0||!WarCouncil.side(p.faction))return null;
        if(p.camp>=0)return arrived(c,p);
        var n=c.war.nations[p.faction];
        if(n.wing!=p.hero||n.general<0)return null;
        var lead=lord(c,n.general);
        return lead!=null&&arrived(c,lead)==p?lead:null;
    }
    static int size(Party p){return p==null?0:p.count;}
    /** Disband a broken expedition without teleporting the surviving party.
     * Only a physically present successor can retain the blockade and its clock.
     * Do not reset a newer order to garrison, relieve an ally or serve the player. */
    static void routed(Campaign c,Party p){
        if(p.kind!=NOBLE||p.hero<0||!WarCouncil.side(p.faction))return;
        var n=c.war.nations[p.faction];
        if(n.target<0||n.policy!=WarCouncil.SIEGE||!c.sites.get(n.target).town||n.wing<0)return;
        if(p.hero==n.wing){n.wing=-1;return;}
        if(p.hero!=n.general)return;
        var wing=lord(c,n.wing);
        if(p.camp==n.target&&arrived(c,p)!=null){
            succeed(c,p,wing);
        }else cancel(c,n);
    }
    static void succeed(Campaign c,Party p,Party wing){
        var n=c.war.nations[p.faction];
        wing.camp=p.camp;wing.destination=-1;wing.readyAt=Math.max(c.time+PER_HOUR,p.readyAt);
        n.general=wing.hero;n.wing=-1;
    }
    /** Manual fights use the fallen soldiers' actual files. Autoresolve
     * distributes only its committed contingent, never unspawned reserves. */
    static int share(int total,int first,int second,int reported){
        if(total<=0||second<=0)return 0;
        int fromWing=reported>=0?reported:(int)Math.round((double)total*second/Math.max(1,first+second));
        return Math.min(Math.min(total,second),Math.max(total-first,fromWing));
    }
    private static void cancel(Campaign c,Nation n){
        var wing=n.wing<0?null:lord(c,n.wing);
        int id=n.target;
        n.general=n.wing=n.target=-1;
        if(wing!=null&&wing.count>0&&wing.camp<0&&
            (wing.intent==Strategy.STORM&&wing.destination==id||wing.intent==Strategy.MUSTER))
            WarCouncil.recall(c,wing);
    }
    static void end(Campaign c,Party leader){
        if(leader.kind!=NOBLE||leader.hero<0||!WarCouncil.side(leader.faction))return;
        var n=c.war.nations[leader.faction];
        if(n.general==leader.hero&&n.wing>=0&&n.target==leader.camp&&leader.camp>=0)cancel(c,n);
    }
    static boolean obsolete(Campaign c,Party p,int id){
        if(p.kind!=NOBLE||p.hero<0||p.intent!=Strategy.STORM||!WarCouncil.side(p.faction)||
            !c.sites.get(id).town||c.sites.get(id).faction==AMBER)return false;
        var n=c.war.nations[p.faction];
        return n.target!=id||n.general!=p.hero&&!assigned(c,p,n);
    }
    /** Relief columns join only on the same final approach. A company still
     * crossing the map, or inside a different pass, cannot add combat power. */
    private static final double APPROACH=3.35;
    static boolean approaching(Party p,Party camp){return WorldAI.meets(p,camp,APPROACH);}
    private static boolean relieving(Campaign c,Party p,int id){
        return p.kind==NOBLE&&p.hero>=0&&p.intent==Strategy.RELIEF&&p.camp<0&&p.count>0&&
            p.destination==id&&p.faction==c.sites.get(id).faction&&!c.compact.absent(c,p.hero)&&
            c.audience.sentry(c,p)<0&&p.inactiveUntil<=c.time;
    }
    private static boolean close(Party p,Party camp){
        return p.path.size()<=5&&approaching(p,camp);
    }

    /** Reconstruct the very same contact that clashes() would fight without
     * the player. Only armies in front of this camp can join. In particular
     * a royal relief order is not a licence to summon a distant army. */
    static Party supporting(Campaign c,Party side,Party foe){
        if(side==null||side.kind!=NOBLE||side.hero<0||side.count<=0||c.compact.absent(c,side.hero))return null;
        if(foe==null)return side.camp>=0&&Math.hypot(c.x-side.x,c.y-side.y)<=APPROACH?arrived(c,side):null;
        if(foe==side||foe.count<=0||foe.kind!=NOBLE&&foe.kind!=2||
                !c.domain.hostile(side.faction,foe.faction)||!approaching(side,foe))return null;
        Party wing=partner(c,side);
        if(wing!=null)return wing;
        if(side.intent!=Strategy.RELIEF)return null;
        Party other=partner(c,foe);
        Party camp=foe.camp>=0?foe:other;
        return other!=null&&camp!=null&&close(side,camp)?relief(c,side,foe,other):null;
    }
    static boolean hold(Campaign c,Party p){
        int id=p.destination;
        if(id<0||p.path.isEmpty()||p.path.size()>5||!relieving(c,p,id))return false;
        int idx=c.domain.besieger(c,id);
        if(idx<0)return false;
        Party camp=c.parties.get(idx);
        if(!close(p,camp)||camp.readyAt-c.time<=PER_HOUR||!c.domain.hostile(p.faction,camp.faction))return false;
        Party wing=arrived(c,camp);
        if(wing==null||p.count*5>=4*(camp.count+wing.count))return false;
        int patience=Math.min(14,6+Strategy.mind(p.hero).aid()/20)*PER_HOUR;
        for(Party q:c.parties)if(q!=p&&relieving(c,q,id)){
            if(close(q,camp))return false;
            if(q.path.isEmpty())continue;
            double steps=Math.max(q.path.size(),Math.hypot(q.x-camp.x,q.y-camp.y));
            int eta=(int)Math.ceil(steps*1.2*PER_HOUR/WorldAI.speed(q))+Math.max(0,q.readyAt-c.time);
            if(eta>patience||c.time+eta+PER_HOUR>camp.readyAt)continue;
            p.readyAt=c.time+3;
            return true;
        }
        return false;
    }
    static Party relief(Campaign c,Party defender,Party enemy,Party attackerWing){
        if(attackerWing==null||defender.intent!=Strategy.RELIEF)return null;
        Party camp=enemy.camp>=0?enemy:attackerWing;
        if(camp.camp<0||!relieving(c,defender,camp.camp))return null;
        for(Party q:c.parties)if(q!=defender&&relieving(c,q,camp.camp)&&close(q,camp))return q;
        return null;
    }
    /** The faster party may reach the walls first, regardless of rank.
     * Let that party keep the camp unless the player is already serving in the other one. */
    static void first(Campaign c,Party p,int id){
        if(!WarCouncil.side(p.faction)||p.kind!=NOBLE||p.hero<0)return;
        Nation n=c.war.nations[p.faction];
        if(n.target!=id||!assigned(c,p,n))return;
        n.wing=n.general;n.general=p.hero;
    }
    static boolean join(Campaign c,Party p,int id){
        if(p.kind!=NOBLE||p.hero<0||p.intent!=Strategy.STORM||!WarCouncil.side(p.faction))return false;
        var n=c.war.nations[p.faction];
        if(!assigned(c,p,n)||n.target!=id)return false;
        int index=c.domain.besieger(c,id);
        if(index<0)return false;
        var lead=c.parties.get(index);
        if(lead.faction!=p.faction||lead.hero!=n.general||!c.domain.hostile(p.faction,c.sites.get(id).faction))return false;
        if(c.career.attached>=0&&c.parties.get(c.career.attached)==p&&c.domain.siege<0){
            lead.camp=-1;lead.destination=id;lead.intent=Strategy.STORM;
            p.camp=id;p.destination=-1;p.readyAt=lead.readyAt;lead.readyAt=c.time+PER_HOUR;
            n.general=p.hero;n.wing=lead.hero;
        }else{
            p.destination=id;p.readyAt=c.time+PER_HOUR;
        }
        return true;
    }
    /** A rout is charged to the party that was actually present. Never debit future
     * recruits, the player's roster or a lord recalled before the walls were reached. */
    static int losses(Party leader,Party other,int lost,int leave){
        if(other==null||lost<=0)return 0;
        int portion=(int)Math.round((double)lost*other.count/Math.max(1,leader.count+other.count));
        int charge=Math.max(lost-Math.max(0,leader.count-leave),portion);
        charge=Math.min(Math.max(0,other.count-1),charge);
        other.count-=charge;return charge;
    }
    static void release(Campaign c,Party other){
        if(other==null)return;
        WarCouncil.recall(c,other);
        var n=c.war.nations[other.faction];
        if(n.wing==other.hero)n.wing=-1;
    }
}
