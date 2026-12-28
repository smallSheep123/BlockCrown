package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;
import cn.blockcrown.sim.Campaign.Site;
import static cn.blockcrown.sim.Campaign.PER_HOUR;
import static cn.blockcrown.sim.Dominion.*;

/** Contact on the roads. Only an actual merchant has merchandise to seize.
 * Use the moving armies themselves, never temporary copies or a reshuffled list. */
final class RoadSkirmish {
    private RoadSkirmish(){}
    private static final double RANGE=1.1;
    private static boolean outlaw(Campaign c,Party p){
        return p.kind==1&&p.count>0&&!p.expedition&&p.inactiveUntil<=c.time;
    }
    /** The company the player joined must be considered before a patrol or
     * wagon that happens to have an earlier map index. No abstract losses,
     * coin, or roll-call credit until the player has made the choice. */
    static boolean company(Campaign c){
        int id=c.career.attached;
        if(id<0||c.encounter>=0||c.naval.sailing()||c.mission.active()||!c.career.canJoin(c,id))return false;
        Party army=c.parties.get(id);
        if(army.camp>=0||army.inactiveUntil>c.time||Estates.leavingCourt(c,army))return false;
        int nearest=-1;
        double distance=RANGE;
        for(int i=0;i<c.parties.size();i++){
            Party band=c.parties.get(i);
            if(!outlaw(c,band)||!WorldAI.meets(army,band,distance)||!c.domain.enemy(c,band))continue;
            double d=Math.hypot(army.x-band.x,army.y-band.y);
            if(nearest<0||d<distance){nearest=i;distance=d;}
        }
        if(nearest<0)return false;
        c.intercept(nearest);
        return c.encounter==nearest;
    }
    static void resolve(Campaign c){
        if(c.encounter>=0||company(c))return;
        Party attached=c.career.attached>=0&&c.career.attached<c.parties.size()?c.parties.get(c.career.attached):null;
        for(Party band:c.parties){
            if(!outlaw(c,band))continue;
            // The closest available soldier screens the wagon regardless of
            // storage order. A personal pass must not start a remote battle.
            Party guard=null,cart=null;
            double best=RANGE,nearest=RANGE;
            for(Party other:c.parties){
                // An army committed to the walls is not on road duty.
                if(other==attached||other.camp>=0||other.count<=0||other.kind==1||other.kind>=SORTIE||
                        other.inactiveUntil>c.time||!WorldAI.meets(band,other,RANGE))continue;
                double d=Math.hypot(band.x-other.x,band.y-other.y);
                if(other.kind==0){
                    if(cart==null||d<nearest){cart=other;nearest=d;}
                }else if((guard==null||d<best)&&WarCouncil.available(c,other)&&
                        !Estates.leavingCourt(c,other)){
                    guard=other;best=d;
                }
            }
            if(guard!=null){fight(c,guard,band);continue;}
            if(cart==null||Raid.hours(c,band)>0)continue;
            if(cart.count>=band.count){
                cart.purse+=band.purse;band.purse=0;
                WorldAI.defeat(c,band);
                continue;
            }
            if(c.routes.safeConvoy(c,cart,band))continue;
            int took=Math.min(40,cart.purse);
            band.purse+=took;cart.purse-=took;
            Raid.camp(c,band,cart,took);
            cart.freight=0;cart.good=-1;
            WorldAI.defeat(c,cart);
        }
    }
    private static void fight(Campaign c,Party army,Party band){
        int side=army.faction;
        int spirit=WarCouncil.side(side)?c.war.nations[side].morale:60;
        int training=army.kind==NOBLE?12:6;
        // At ordinary morale a formed patrol has a modest edge. A camp gives
        // its defenders cover by daylight. Numbers still dominate the result.
        long soldiers=(long)army.count*(70+spirit/2+training)*WarPlans.strength(c,side);
        int cover=Raid.hours(c,band)>0&&!Raid.night(c)?12:0;
        long raiders=(long)band.count*(91+c.next(19)+cover)*100;
        boolean held=soldiers>=raiders;
        Party winner=held?army:band,loser=held?band:army;
        int routed=loser.count;
        int paid=Math.min(winner.count-1,Math.max(1,(routed+1)/3));
        winner.count-=paid;
        winner.purse+=loser.purse;
        loser.purse=0;
        boolean seen=Dispatches.seen(c,winner,loser);
        c.war.casualties(side,held?paid:routed);
        WorldAI.defeat(c,loser);
        // Banditry is not a war between nations. This must not change a
        // treaty, a siege score, an election or the player's own kill count.
        if(seen)c.note(winner.name+"击溃"+loser.name+"。胜方损失 "+paid+" 人，还剩 "+winner.count+" 人。");
    }
    /** A patrol returns to an actual safe recruitment post when depleted.
     * Allow a day's pause between attempts. Keep two volunteers for local use
     * and take at most four, against the normal kingdom budget and food rules. */
    static boolean muster(Campaign c,Party p){
        if(p.kind!=2||p.count<=0||!WarCouncil.side(p.faction))return false;
        if(p.intent==Strategy.RECOVER){
            int post=p.destination;
            if(post>=0&&post<c.sites.size()){
                Site home=c.sites.get(post);
                if(home.faction==p.faction&&p.count<12){
                    if(Math.hypot(home.x-p.x,home.y-p.y)<.6){
                        int wanted=Math.min(4,Math.min(12-p.count,home.recruits-2));
                        int levy=wanted>0&&!WarEconomy.exposed(c,post)?WarEconomy.levy(c,home,post,wanted):0;
                        p.count+=levy;p.path.clear();p.intent=Strategy.PATROL;
                        p.rethink=c.time+Campaign.PER_DAY;
                        if(levy>0){p.readyAt=c.time+4*PER_HOUR;return true;}
                        return false;
                    }
                    if(!p.path.isEmpty())return true;
                }
            }
            p.destination=-1;p.path.clear();p.intent=Strategy.PATROL;
        }
        if(p.count>7||p.rethink>c.time)return false;
        p.rethink=c.time+Campaign.PER_DAY;
        if(c.war.nations[p.faction].treasury<2||c.compact.budgetFrozen(c,p.faction))return false;
        int chosen=-1;
        double best=Double.POSITIVE_INFINITY;
        for(int i=0;i<c.sites.size();i++){
            Site s=c.sites.get(i);
            if(s.faction!=p.faction||s.recruits<=2)continue;
            double d=Math.hypot(p.x-s.x,p.y-s.y);
            if(d>=best||c.war.recruitPercent(c,i)==0||WarEconomy.exposed(c,i))continue;
            best=d;chosen=i;
        }
        if(chosen<0)return false;
        Site home=c.sites.get(chosen);
        var road=c.route(p.x,p.y,home.x,home.y);
        if(road.isEmpty()&&best>=.6)return false;
        p.intent=Strategy.RECOVER;p.destination=chosen;p.path=road;
        return true;
    }
}
