package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** Real patrol, same opposing captain and weather. No edits to poses,
 * ammunition, sight, speed or incoming fire between branches. */
public final class NavalHookChecks {
    private static int checks,manual,evaded,warnings,longest;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void issue(Campaign c,int code){
        var q=c.naval.offer(c,code);
        check(q.enabled(),"quote "+code+" "+q.block());
        c.command("naval",code,q.stamp());
    }
    private static Campaign patrol(){
        var c=Campaign.create(143748);
        var place=Realm.PLACES[30];c.setFoot(place.bx(),place.bz(),true);
        c.command("hire",3,0);check(c.count()==6,"full watch");
        issue(c,Naval.BUY);issue(c,NavalFleet.BELT);issue(c,Naval.patrol(35,3));
        c.command("speed",4,0);
        for(int i=0;i<1200&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        check(c.naval.engaged(c)&&c.naval.contact()==3&&c.naval.fleet.belt()&&
            c.mission.forecast(c)==4,"first patrol");
        return c;
    }
    private static void forecast(){
        var c=patrol();long random=c.random;
        var idle=new NavalDuel(c);var evade=new NavalDuel(c);var counter=new NavalDuel(c);var ended=new NavalDuel(c);
        for(int i=0;i<800&&idle.hooks.left()==0;i++){
            for(var d:new NavalDuel[]{idle,evade,counter,ended})d.step(0,0,false,4);
        }
        int flight=NavalHooks.FLIGHT,window=NavalHooks.WINDOW;
        check(idle.hooks.left()==window&&idle.close()&&idle.now()>400&&idle.hooks.turn()!=0,"no warning");
        int turn=idle.hooks.turn();double x=idle.hooks.x(),z=idle.hooks.z();
        check(abs(x-evade.hooks.x())<1e-8&&abs(z-evade.hooks.z())<1e-8&&evade.hooks.turn()==turn,"mismatch");
        counter.step(0,0,true,4);
        check(counter.phase()==Phase.HAUL&&counter.hooks.left()==0&&!counter.hooks.slipped(),"manual counter");
        ended.step(0,0,false,0);
        check(ended.phase()==Phase.WON&&ended.hooks.left()==0&&!ended.hooks.slipped(),"stale after victory");
        double last=0;
        for(int t=0;t<window;t++){
            int left=window-t;
            check(evade.hooks.left()==left&&idle.hooks.left()==left,"early enemy boarding");
            check(evade.hooks.x()==x&&evade.hooks.z()==z,"guided grapple");
            double model=NavalHooks.flight(left,.5f);
            check(model>=last&&model<=1&&(left<=flight)==(model>0),"rope flight");
            last=model;
            idle.step(0,0,false,4);
            evade.step(t<13?0:turn,0,false,4);
        }
        check(last>.94&&idle.phase()==Phase.HAUL&&idle.own.contains(x,z,0),"idle did not catch");
        check(!evade.own.contains(x,z,0)&&evade.close()&&evade.hooks.missed()&&
            evade.hooks.slipped()&&evade.phase()==Phase.SAIL,"timely turn cannot shake off a grapple");
        for(int t=0;t<10;t++)evade.step(0,0,false,4);
        check(evade.hooks.slipped()&&!evade.hooks.missed(),"duplicate splash");
        evade.step(0,0,true,4);
        check(evade.phase()==Phase.HAUL&&!evade.hooks.slipped(),"counter during recovery");
        for(var d:new NavalDuel[]{idle,counter,evade}){
            for(int t=0;t<GRAPPLING;t++)d.step(0,0,false,4);
            check(d.phase()==Phase.BOARD&&abs(d.distance()-BERTH)<1e-7,"locked deck position");
        }
        check(c.random==random&&c.naval.valid(c),"prediction perturbed campaign");
    }
    private static void pursuit(){
        // A beginner can still board immediately on reaching either rail.
        // After a single dodge, an unattended vessel is not left becalmed.
        for(int seed=0;seed<8;seed++)for(int wind=0;wind<8;wind++)for(int hull=0;hull<2;hull++){
            int strength=1+(seed+wind)%3;
            var first=new NavalDuel(seed,hull!=0,hull!=0?132:96,seed%3==0,wind,strength);
            var late=new NavalDuel(seed,hull!=0,hull!=0?132:96,seed%3==0,wind,strength);
            int start=-1;
            for(int t=0;t<1400&&!first.boarded()&&!first.ended();t++){
                boolean reached=first.close();first.step(0,0,reached,4);
                if(first.phase()==Phase.HAUL&&first.grapple()==0&&reached)manual++;
            }
            check(first.boarded()||first.ended(),"cannot approach actively");
            for(int t=0;t<1400&&!late.boarded()&&!late.ended();t++){
                if(late.hooks.left()==NavalHooks.WINDOW&&start<0){start=t;warnings++;}
                boolean firstTry=start>=0&&t>=start+6&&t<start+NavalHooks.WINDOW;
                late.step(firstTry?late.hooks.turn():0,0,false,4);
                if(late.hooks.missed()&&firstTry)evaded++;
                if(late.phase()==Phase.HAUL)check(start>=0&&late.now()-start>=NavalHooks.WINDOW,"unannounced attack");
            }
            longest=max(longest,late.now());
            check(late.boarded()||late.ended(),"stale pursuit");
        }
        check(manual>=80&&warnings>70&&evaded*4>warnings*3,"unresponsive helm");
    }
    private static void ladders(){
        for(int sx:new int[]{-1,1})for(int sz:new int[]{-1,1}){
            var deck=new NavalGangway(3,3,3+sx*BERTH,3);
            for(boolean outer:new boolean[]{true,false}){
                double u=sx*(outer?7.4:.4),v=sz*.01;
                var r=NavalGangway.ladder(u,v);
                check(!r.within(u,v)&&r.within(u,sz*NavalGangway.RUNG),"swim distance");
                check(r.v()==sz*NavalGangway.RUNG&&r.deck()*sx>0&&
                    (abs(r.deck())>BERTH*.5)==outer,"not on the nearest rail");
                check(!NavalGangway.covered(r.u(),r.v())&&NavalGangway.covered(r.deck(),r.v()),"wrong landing");
                check(abs(deck.u(deck.x(r.deck(),v),deck.z(r.deck(),v))-r.deck())<1e-7,"rotated deck");
            }
            check(abs(NavalGangway.ladder(sx*.17,sz*9).u())>BERTH*.5,"climbs through end");
        }
    }
    public static void main(String[] args){
        forecast();pursuit();ladders();
        System.out.printf("NAVAL_HOOK_CHECKS %d manual=%d warned=%d turnAway=%d max=%d%n",checks,manual,warnings,evaded,longest);
    }
}
