package cn.blockcrown.sim;

import cn.blockcrown.sim.Campaign.Party;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.FieldMission.*;
import static cn.blockcrown.sim.FrontEvents.*;

/** W2-3 owns the march and, only at physical contact, one battle. A field
 * ticket pins the original parties; its temporary encounter is never paid
 * as a second, ordinary victory. */
final class FrontCrossing {
    private FrontCrossing(){}
    static final int GLAN=7, HAMMER=3, RIVER=1;
    private static final double REACH=1.41;
    /** A negative enemy denotes the actual watch at the crossing. */
    static final class Contact {
        int army,enemy,defenders;
        Contact(){}
        Contact(Campaign c,Party leader,int site,int index){
            army=leader.count;enemy=index;
            defenders=index<0?c.sites.get(site).guards():c.parties.get(index).count;
        }
        boolean valid(Campaign c,FieldMission m){
            Party p=lord(c,GLAN);
            if(m.type<LION||m.type>PINCER||army<=0||defenders<=0||enemy< -1||enemy>=m.slot||
                p==null||p.faction!=side(c,HAMMER)||p.count!=army||c.parties.get(m.slot).count!=defenders)return false;
            if(enemy<0){
                var station=c.sites.get(m.site);
                return station.faction==side(c,RIVER)&&station.guards()==defenders;
            }
            Party foe=c.parties.get(enemy);
            return foe.faction==side(c,RIVER)&&foe.count==defenders&&WarCouncil.available(c,foe);
        }
    }
    private static boolean fit(Campaign c,Party p){
        return p!=null&&p.hero==GLAN&&p.faction==side(c,HAMMER)&&p.camp<0&&p.inactiveUntil<=c.time&&
            WarCouncil.available(c,p)&&c.domain.hostile(side(c,HAMMER),side(c,RIVER));
    }
    static int venue(Campaign c){
        return usable(c,23)?23:usable(c,19)?19:-1;
    }
    private static boolean usable(Campaign c,int id){
        return c.sites.get(id).faction==side(c,RIVER)&&FrontTreaties.usable(c,id);
    }
    static boolean ready(Campaign c){
        int site=venue(c);
        return fit(c,lord(c,GLAN))&&c.war.ratio(c,side(c,HAMMER),site<0?23:site)>=.9;
    }
    private static double distance(Campaign c,Party p,int site){
        var place=c.sites.get(site);
        return Math.hypot(p.x-place.x,p.y-place.y);
    }
    /** An officer on the far side of the map, or a patrol merely passing
     * through the province, contributes neither bodies nor combat power. */
    private static int opponent(Campaign c,int site,Party leader,boolean forecast){
        for(int i=0;i<c.parties.size();i++){
            Party q=c.parties.get(i);
            if(q.faction==side(c,RIVER)&&q.camp<0&&q.inactiveUntil<=c.time&&WarCouncil.available(c,q)
                    &&distance(c,q,site)<=REACH&&(forecast||WorldAI.meets(leader,q,REACH)))return i;
        }
        return -1;
    }
    static double estimate(Campaign c,int act){
        Party leader=lord(c,GLAN);
        int site=venue(c);
        if(site<0||!fit(c,leader))return 0;
        return ratio(c,site,new Contact(c,leader,site,opponent(c,site,leader,true)),act,0,0);
    }
    private static double ratio(Campaign c,int site,Contact line,int act,int fallen,int slain){
        int hammer=side(c,HAMMER),river=side(c,RIVER);
        double allies=(line.army-fallen)*Math.max(10,c.war.nations[hammer].morale)*WarPlans.strength(c,hammer)/100.;
        if(act==1||act==3)allies+=(1+FieldMission.detachment(c))*c.morale;
        double defence=(line.defenders-slain)*(line.enemy<0?c.war.morale(site):
            Math.max(10,c.war.nations[river].morale)*WarPlans.strength(c,river)/100.);
        return allies/Math.max(1,defence);
    }
    private static int limit(Event e){return (e.until-1)*PER_DAY;}
    static void stopWaiting(Campaign c,Event e){
        if(e.order!=0&&c.waitUntil==limit(e)&&c.workSite<0)c.halt();
    }
    /** No contact means no army to route or capture. Close the order without
     * manufacturing a victory when the war, officer or both sites are gone. */
    static void cancel(Campaign c,Event e){
        stopWaiting(c,e);
        Party leader=lord(c,GLAN);
        if(leader!=null&&leader.faction==side(c,HAMMER)&&leader.intent==Strategy.ORDER&&leader.destination==e.site)
            WarCouncil.recall(c,leader);
        e.closed=c.day();e.choice=e.order&15;e.order=0;e.edition++;
    }
    static boolean march(Campaign c,Event e,Party p){
        if(!e.active(c)||!fit(c,p))return false;
        int site=venue(c);
        if(site<0){cancel(c,e);return true;}
        if(e.site!=site){e.site=site;e.edition++;e.called=false;}
        if(p.readyAt>c.time)return true;
        if(p.intent!=Strategy.ORDER||p.destination!=site||p.path.isEmpty()&&distance(c,p,site)>0){
            p.intent=Strategy.ORDER;p.destination=site;
            p.path=WarRoutes.march(c,p,site);
            if(p.path.isEmpty()&&distance(c,p,site)>0){cancel(c,e);return true;}
        }
        if(!p.path.isEmpty()){
            var pos=c.advance(p.x,p.y,p.path,WorldAI.speed(p));
            p.x=pos.x();p.y=pos.y();
        }
        return true;
    }
    static void request(Campaign c,Event e,int order){
        e.site=venue(c);e.order=order;
        c.halt();c.clearRoute();c.career.detach();
        if(!meet(c,e,false)&&e.open()){
            c.waitUntil=limit(e);c.paused=false;
            c.message=FrontReport.TITLE[B3]+"，等待格兰军团抵达"+c.sites.get(e.site).name;
        }
    }
    static boolean meet(Campaign c,Event e,boolean worldStep){
        Party leader=lord(c,GLAN);
        int site=venue(c);
        if(!e.active(c)||site<0||!fit(c,leader)){cancel(c,e);return false;}
        int act=e.order&15;
        boolean present=here(c,site);
        if(act!=0&&(!present||c.career.realm!=side(c,act==4?RIVER:HAMMER)||c.domain.siege>=0)){
            e.withdrawn=true;stopWaiting(c,e);
        }
        double range=distance(c,leader,site);
        if(range>REACH)return false;
        int enemy=opponent(c,site,leader,false);
        if(enemy<0&&(range>0||c.sites.get(site).guards()<=0))return false;
        // At midnight the economic sweep, including the watch and payroll,
        // runs after this hook. Pin the roster once that sweep has completed.
        if(worldStep&&c.time%PER_DAY==0&&c.war.lastDay<c.day())return true;
        if(site!=e.site){e.site=site;e.edition++;}
        // A player marching alongside the commander must get one map input
        // before the AI consumes the very tick on which both reached the ford.
        if(act==0&&!e.called&&present&&c.domain.siege<0&&
                (c.career.realm==side(c,HAMMER)&&c.career.rank>=1||c.career.realm==side(c,RIVER)&&c.career.rank>=3)){
            e.called=true;c.halt();c.message=FrontReport.TITLE[B3]+"，请按 U 选择行动。";
            return true;
        }
        Contact line=new Contact(c,leader,site,enemy);
        boolean joint=act==3;
        // Arrival was recorded at the verified council click. The player's
        // two-day window does not run out while waiting for the other army.
        if(joint&&10*c.count()<3*leader.count)e.withdrawn=true;
        if(e.withdrawn)act=0;
        stopWaiting(c,e);
        if(act>0&&act<4&&e.order<16){
            if(c.mission.beginCrossing(c,FrontBattle.type(B3,act),B3*32+act,site,line)){
                c.fronts.mission=B3;
                return true;
            }
            act=0;
        }
        double r=ratio(c,site,line,act,0,0);
        int result=r>=1?SUCCESS:r>=.8?PARTIAL:FAILURE;
        settle(c,line,act,result,0,-1,null);
        return true;
    }
    private static void lose(Campaign c,Party p,int amount){
        if(amount>=p.count)WorldAI.defeat(c,p);
        else{p.count-=amount;WarCouncil.recall(c,p);}
    }
    /** The field provides actual casualties. For a guard detachment the
     * outcome at the flag is independent of the relative strength left on
     * the main bank. A commander order instead uses the ordinary field loss
     * rule, calculated once from the forces that actually arrived. */
    static void settle(Campaign c,Contact line,int act,int outcome,int own,int support,int[] foes){
        var f=c.fronts;
        Event e=f.events[B3];
        Party leader=lord(c,GLAN);
        int site=e.site;
        boolean field=support>=0;
        int fallen=field?Math.min(line.army,support):0,slain=0;
        if(foes!=null)for(int n:foes)slain+=Math.max(0,n);
        slain=Math.min(line.defenders,slain);
        boolean direct=act==1||act==3;
        boolean won=direct&&outcome>=0?outcome==SUCCESS:
            ratio(c,site,line,0,fallen,slain)>=1;
        if(act==4){
            f.grace=true;trust(c,2,5);trust(c,3,-5);
        }
        if(!field||outcome<0){
            // A withdrawal does not rewind blows already landed. Only the
            // remainder, without the player's men, fights on automatically.
            if(won)fallen+=Math.min(Math.max(0,line.army-fallen-1),Math.max(1,(line.defenders-slain)/3));
            else slain+=Math.min(Math.max(0,line.defenders-slain-1),Math.max(1,(line.army-fallen)/3));
        }
        if(won)slain=line.defenders;
        else{
            int rate=act!=2?0:outcome==SUCCESS?(together(c,1)?50:40):20;
            fallen=line.army-(line.army-fallen)*rate/100;
        }
        lose(c,leader,fallen);
        if(line.enemy>=0)lose(c,c.parties.get(line.enemy),slain);
        else{
            var station=c.sites.get(site);
            int before=station.guards();
            if(foes!=null)for(int i=0;i<4&&i<foes.length;i++)
                station.watch[i]-=Math.min(station.watch[i],Math.max(0,foes[i]));
            Dominion.lose(station,station.guards()-(line.defenders-slain));
            // The defenders fought on the other bank, never in the player's
            // party. Settle the old post before any occupation changes flags.
            if(station.guards()<before)c.roster.reconcile(c,site,true,false);
        }
        if(!won&&leader.count>0){
            int home=Dominion.closest(c,leader.x,leader.y,side(c,HAMMER),false);
            if(home>=0){
                leader.intent=Strategy.RECOVER;leader.destination=home;
                leader.path=WarRoutes.march(c,leader,home);
                leader.rethink=c.time+PER_DAY;
            }
            if(line.enemy>=0){f.partedFrom=line.enemy;f.partedUntil=c.time+PER_DAY;}
        }
        int hammer=side(c,HAMMER),river=side(c,RIVER);
        c.war.casualties(hammer,fallen+own);c.war.casualties(river,slain);
        c.war.crossing(c,won?hammer:river,won?river:hammer,won?slain:fallen+own,!won&&act==4);
        c.domain.battles++;
        FrontBattle.lion(c,act,won,outcome);
    }
}
