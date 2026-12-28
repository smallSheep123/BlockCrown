package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** Patrol position, passenger order and clear opposing fields of fire.
 * No synthetic targets or deltas to a ship's position during an encounter. */
public final class NavalDeckChecks {
    private NavalDeckChecks(){}
    private static int checks,ships,rails,lanes;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static void issue(Campaign c,int code){
        var quote=c.naval.offer(c,code);
        check(quote.enabled(),"order "+code+" blocked "+quote.block());
        c.command("naval",code,quote.stamp());
    }
    static Campaign patrol(int wings,int order){
        var c=Campaign.create(143748);
        var port=Realm.PLACES[30];c.setFoot(port.bx(),port.bz(),true);
        c.gold=1000;
        c.roster.recruit(c,1,4,30,"市镇募兵");
        c.roster.recruit(c,2,4,30,"市镇募兵");
        issue(c,Naval.BUY);
        for(int i=0;i<wings;i++)issue(c,NavalFleet.BUILD);
        if(order!=0)issue(c,NavalFleet.AUTO+order);
        issue(c,Naval.patrol(35,4));c.command("speed",4,0);
        for(int i=0;i<1200&&!c.mission.active()&&c.naval.sailing();i++)c.tick();
        check(c.mission.active()&&c.naval.engaged(c)&&c.naval.contact()==4&&
            c.naval.fleet.manned(c)==wings&&c.mission.forecast(c)==7&&c.mission.allowed(c)==7+2*wings,
            "patrol");
        return c;
    }
    private static int spots(NavalCrew crew,NavalDuel d,int enemies){
        int[] aboard=new int[d.size()];
        long[] posts=new long[d.size()];
        int n=crew.size()+enemies;
        var placed=new NavalCrew.Berth[n];
        for(int i=0;i<n;i++){
            boolean ally=i<crew.size();
            int file=ally?i:i-crew.size(),id=ally?crew.vessel(file):RAIDER;
            var s=placed[i]=crew.station(d,ally,file);
            posts[id]=NavalGangway.embark(posts[id]);
            int post=NavalGangway.berth(posts[id],aboard[id]++);
            check(id==s.ship()&&post==s.post(),"rider number");
            var rail=NavalGangway.seat(id>=CUTTER,post);
            var h=d.hull(id);
            // The MC yaw is a float. This is NavalShip.station's transform,
            // independent from the double heading used to create a new sailor.
            double yaw=toRadians(h.yaw());
            double x=h.x()-cos(yaw)*rail.u()-sin(yaw)*rail.v();
            double z=h.z()-sin(yaw)*rail.u()+cos(yaw)*rail.v();
            check(hypot(s.x()-x,s.z()-z)<.00001,"initial tracking jump");
            for(int j=0;j<i;j++)check(hypot(s.x()-placed[j].x(),s.z()-placed[j].z())>.75,"overlapping ranks");
            rails++;
        }
        check(aboard[OWN]==crew.aboard()&&aboard[RAIDER]==enemies&&aboard[MERCHANT]==0,"flagship");
        for(int i=CUTTER;i<d.size();i++)check(aboard[i]==2,"empty cutter");
        ships+=d.size()-1;
        return n;
    }
    private static void posts(NavalDuel d){
        for(int i=0;i<d.size();i++){
            var h=d.hull(i);
            double x=h.x()+h.dx()*.72*NavalScreen.length(i),z=h.z()+h.dz()*.72*NavalScreen.length(i);
            check(d.mastBetween(x-3,z,x+3,z)==(h.hp()>0),"post missing");
            check(d.mastBetween(x+3,z,x-3,z)==(h.hp()>0),"reverse post missing");
            check(!d.mastBetween(x-3,z+.45,x+3,z+.45)&&!d.mastBetween(x-3,z,x-1,z)&&
                !d.mastBetween(x,z,x,z),"blocked off-axis or beyond target");
        }
    }
    private static void crossfire(Campaign c,NavalDuel d,NavalCrew watch){
        for(int i=0;i<d.escorts();i++)d.order(i,2,2);
        int foes=c.mission.forecast(c);
        for(int tick=0;tick<480&&!d.boarded()&&!d.ended();tick++)d.step(0,0,d.close(),foes);
        check(d.boarded()&&d.hull(CUTTER).hp()>0&&d.hull(CUTTER+1).hp()>0,"no boarding");
        int guards=0,arrows=0;
        for(int i=0;i<watch.size();i++)if(watch.vessel(i)>=CUTTER){
            check(watch.role(i)==2,"wrong gunnery watch");
            var s=watch.station(d,true,i);
            int guns=0;
            for(int j=2;j<foes;j+=4){
                var f=watch.station(d,false,j);
                double gap=hypot(s.x()-f.x(),s.z()-f.z());
                if(gap<=TroopKit.BOW_NEAR||gap>=TroopKit.bowRange(false))continue;
                boolean clear=!d.mastBetween(s.x(),s.z(),f.x(),f.z());
                check(clear==!d.mastBetween(f.x(),f.z(),s.x(),s.z()),"one-way visibility");
                if(clear){guns|=1<<j;lanes++;}
            }
            if(guns!=0){guards|=guns;arrows++;}
        }
        check(arrows==4&&Integer.bitCount(guards)==2,"no clear lanes from both decks");
    }
    private static void blocked(){
        var d=new NavalDuel(57,false,96,false,3,1);
        var bow=new NavalBow();
        check(bow.choose(d,OWN,0,0,0,0,1.5,8,0,1.1)==null,"stepped on a moving ship");
        for(int tick=0;tick<900&&!d.ended()&&!d.boarded();tick++)d.step(0,0,d.close(),5);
        check(d.boarded(),"gunwale fixture");
        for(int id:new int[]{OWN,RAIDER}){
            var h=d.hull(id);
            for(int side:new int[]{-1,1}){
                double x=h.x()+h.dz()*side*2.03+h.dx()*2.76;
                double z=h.z()-h.dx()*side*2.03+h.dz()*2.76;
                double dx=-h.dz()*side,dz=h.dx()*side;
                double tx=x+dx*8,tz=z+dz*8;
                bow.reset();
                check(bow.choose(d,id,0,0,x,z,1.5,tx,tz,1.1)==null,"clear lane should stand");
                bow.add(true,x+dx*1.81,z+dz*1.81,0,1.82,.3);
                for(int order=0;order<=6;order++)for(int hand=0;hand<2;hand++){
                    var p=bow.choose(d,id,order,hand,x,z,1.5,tx,tz,1.1);
                    if(order!=0&&order!=4&&order!=5){check(p==null,"abandoned post "+order);continue;}
                    check(p!=null&&h.contains(p.x(),p.z(),-.63)&&hypot(p.x()-x,p.z()-z)<1.55,"not on own rail");
                    check(!d.mastBetween(p.x(),p.z(),tx,tz)&&bow.choose(d,id,order,hand,p.x(),p.z(),1.5,tx,tz,1.1)==null,
                        "did not open a lane");
                }
                bow.add(false,x+dx*2.62,z+dz*2.62,0,1.82,.3);
                check(bow.choose(d,id,0,0,x,z,1.5,tx,tz,1.1)==null,"ignored melee attack");
                bow.reset();
                double a=h.x()+h.dz()*side*1.94+h.dx()*.72;
                double b=h.z()-h.dx()*side*1.94+h.dz()*.72;
                var point=bow.choose(d,id,0,1,a,b,1.5,a+dx*8,b+dz*8,1.1);
                check(d.mastBetween(a,b,a+dx*8,b+dz*8)&&point!=null&&
                    !d.mastBetween(point.x(),point.z(),a+dx*8,b+dz*8),"fired through mast");
                check(bow.choose(d,CUTTER,0,1,a,b,1.5,a+dx*8,b+dz*8,1.1)==null,"abandoned cutter");
                bow.add(true,a+h.dx()*.83,b+h.dz()*.83,0,1.82,.3);
                bow.add(true,a-h.dx()*.83,b-h.dz()*.83,0,1.82,.3);
                check(bow.choose(d,id,0,1,a,b,1.5,a+dx*8,b+dz*8,1.1)==null,"pushed through crew");
            }
        }
    }
    private static void target(){
        var bow=NavalCrew.bowMark(25.5*25.5,true,false,false);
        for(double rail:new double[]{3.4,3.7}){
            double d=rail*rail;
            check(bow<NavalCrew.bowMark(d,false,false,true),"ignored second shooting deck");
            check(bow<NavalCrew.bowMark(d,false,true,false),"shot into raised shield");
            check(bow>NavalCrew.bowMark(8.9,false,true,true),"ignored local threat");
            check(bow>BowShot.score(80,80,true,false)&&bow+310>NavalCrew.bowMark(d,false,false,true),
                "draw and obstruction handling");
        }
    }
    private static void colours(){
        var c=patrol(2,0);
        var fleet=c.naval.fleet;
        var pair=new NavalDuel(c);
        check(pair.cutterNumber(0)==1&&pair.cutterNumber(1)==2&&pair.cutterNumber(2)==0&&
            pair.cutterNumber(-1)==0,"cutter berth numbers");
        pair.order(0,2,2);pair.order(1,2,0);
        check(pair.pennant(0)==SCREEN&&pair.pennant(1)==ATTACK,"independent orders");
        pair.order(1,2,1);pair.order(0,0,2);
        check(pair.pennant(1)==FOLLOW&&pair.pennant(0)==0,"empty boat signals");
        fleet.damage(0,NavalFleet.MINIMUM-1);fleet.damage(1,NavalFleet.MINIMUM);
        var d=new NavalDuel(c);
        check(d.escorts()==1&&d.cutterNumber(0)==2&&d.cutterNumber(1)==0&&d.pennant(1)==0&&
            d.hull(CUTTER).hp()==NavalFleet.MINIMUM,"second cutter wrongly renumbered");
        d.order(0,2,0);
        check(d.pennant(0)==SCREEN,"damaged ship promises attack while covering");
        fleet.damage(0,12);
        d.account(c,c.mission.serial);
        check(fleet.hull(0)==12&&fleet.hull(1)==NavalFleet.MINIMUM,"damaged first berth overlaid");
    }
    public static void main(String[] args){
        colours();target();blocked();
        for(int wings=0;wings<=2;wings++)for(int order=0;order<=2;order++){
            Campaign c=patrol(wings,order);
            long rng=c.random;
            var crew=new NavalCrew(c);var d=new NavalDuel(c);
            check(spots(crew,d,c.mission.forecast(c))==14+2*wings,"missing initial file");
            posts(d);
            check(c.random==rng&&c.mission.valid(c)&&c.naval.valid(c),"mutated campaign");
            if(wings==2&&order==0)crossfire(c,d,crew);
        }
        System.out.println("NAVAL_DECK_CHECKS assertions="+checks+" ships="+ships+" positions="+rails+" reciprocal="+lanes);
    }
}
