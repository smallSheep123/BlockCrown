package cn.blockcrown.sim;

import static cn.blockcrown.sim.Naval.*;
import static cn.blockcrown.sim.NavalDuel.*;
import static java.lang.Math.*;

/** The forecast uses current speed. The second, per-tick sweep is authoritative. */
public final class NavalScreenChecks {
    private NavalScreenChecks(){}
    private static int checks,loose,scouted,clear,avoided,repositioned,late,merchant,wing,volleys;
    private static void check(boolean value,String why){
        checks++;if(!value)throw new AssertionError(why);
    }
    private static Volley path(Hull h,double side,double forward,double step,int ticks,double height){
        double x=h.x()-h.dz()*side+h.dx()*forward,z=h.z()+h.dx()*side+h.dz()*forward;
        return new Volley(OWN,RAIDER,x-h.dx()*step,z-h.dz()*step,x+h.dx()*step,z+h.dz()*step,
            ticks,0,20,NavalWatch.AUTO,height);
    }
    private static void surfaces(){
        var d=new NavalDuel(7,false,96,true,3,2);
        Hull h=d.merchant;
        Volley low=path(h,2.1,0,6,8,.17),wide=path(h,3.4,0,6,8,.17);
        check(NavalScreen.blocking(d,low)==MERCHANT&&NavalScreen.blocking(d,wide)==-1,"beam clearance");
        var over=path(h,1.8,0,22,13,.65);
        check(NavalScreen.blocking(d,over)<0,"arc should clear the deck and reefed sail");
        check(NavalScreen.blocking(d,path(h,0,.72,16,22,1.24))==MERCHANT,"mast");
        check(NavalScreen.blocking(d,path(h,3.3,1.6,28,34,1.42))==MERCHANT,"canvas");
        check(NavalScreen.blocking(d,path(h,3.3,1.6,28,34,11.4))<0,"over sail");
        Volley narrow=path(h,0,.72,35,17,1.42);
        double t=NavalScreen.contact(narrow,h,-1);
        check(t>0&&t<1,"clear the hull, hit the mast");
        for(int tick=1;tick<=narrow.flight();tick++){
            double at=NavalScreen.contact(narrow,h,tick);
            check(tick==(int)ceil(t*narrow.flight())?abs(at-t)<.002:!Double.isFinite(at),"swept mast at "+tick);
        }
        var empty=new NavalDuel(7,false,96,false,3,2);
        check(NavalScreen.blocking(empty,low)<0,"missing vessel");
        var other=new Volley(RAIDER,MERCHANT,low.x(),low.z(),low.aimX(),low.aimZ(),8,0,4);
        check(NavalScreen.blocking(d,other)<0,"raider overwrote normal enemy collision rules");
        check(NavalScreen.blocking(d,path(d.own,0,0,6,8,.17))<0,"muzzle struck itself");
    }
    private static Campaign convoy(int count){
        var c=Campaign.create(143748);
        var p=Realm.PLACES[30];c.setFoot(p.bx(),p.bz(),true);
        c.gold=520;
        if(count==2)c.command("hire",2,0);
        for(int i=0;i<count+2;i++){
            int code=i==0?BUY:i<=count?NavalFleet.BUILD:sail(35,CONVOY);
            var q=c.naval.offer(c,code);check(q.enabled(),q.block());
            c.command("naval",code,q.stamp());
        }
        while(!c.mission.active()&&c.naval.sailing()&&c.time<900)c.tick();
        check(c.mission.type==FieldMission.NAVAL&&c.naval.fleet.manned(c)==count,"fixture");
        return c;
    }
    private static void drill(Campaign c,int variant){
        var d=new NavalDuel(c);long rng=c.random;
        int delay=variant%2==0?240+variant*5%150:variant*5%128;
        boolean seen=false,firedAfter=false;
        for(int n=0;n<540&&d.phase()==Phase.SAIL;n++){
            int screen=d.screen(),aim=d.bearing();
            if(screen>=0){
                check(!d.canFire()&&screen!=OWN&&screen!=RAIDER&&d.hull(screen).hp()>0&&
                    d.own.reload()==0&&!d.close()&&screen==d.screen(),"bad warning");
                if(screen==MERCHANT)merchant++;else wing++;
                seen=true;scouted++;
            }
            if(d.canFire())clear++;
            int cycle=50+(variant%8)*18;
            int turn=abs(aim)>23?Integer.signum(aim):0;
            if(n<delay)turn=(variant&1)==1?variant%3-1:((n/cycle+variant/2)%2==0?1:-1);
            double sail=n<delay&&(variant&1)==0?1:-1;
            for(int i=0;i<d.escorts();i++)d.order(i,2,variant%5);
            // Deliberately sight through a friendly mast from a turning
            // flagship. Then release manual aim and resume a normal volley.
            if(variant%4==0&&n<delay){
                var h=d.own;var target=d.hull(d.escorts()==0||variant%8==0?MERCHANT:CUTTER);
                double ex=h.x()-h.dz()*NavalWatch.EYE_SIDE-h.dx()*NavalWatch.EYE_AFT;
                double ez=h.z()+h.dx()*NavalWatch.EYE_SIDE-h.dz()*NavalWatch.EYE_AFT;
                d.watch.inputs(true,180+toDegrees(atan2(target.x()-ex,ez-target.z())),0,2);
            }else d.watch.inputs(false,0,0,2);
            boolean shoot=screen>=0||n>delay&&n%3==0;
            d.step(turn,sail,shoot,c.mission.forecast(c));
            if(d.screen()>=0&&shoot){
                check(d.own.reload()==0,"blocked gun spent reload");
                avoided++;
            }
            for(var e:d.events()){
                if(e.kind()==Event.LOOSE&&e.ship()!=RAIDER){
                    if(e.ship()==OWN){loose++;if(seen)firedAfter=true;}
                    else volleys++;
                    check(e.shot().target()==RAIDER,"ally targeted");
                }
                if(e.kind()==Event.INTERPOSE){
                    check(e.ship()!=RAIDER&&e.shot().source()!=RAIDER&&e.shot().source()!=e.ship()&&
                        e.fraction()>=0&&e.fraction()<=1&&!d.bolts().contains(e.shot()),"invalid last-second block");
                    late++;
                }
                if(e.kind()==Event.HIT&&e.shot().source()!=RAIDER)check(e.ship()==RAIDER,"friendly damage");
                if(e.kind()==Event.HIT&&e.ship()!=e.shot().target()){
                    int surface=surface(d.hull(e.ship()),e.shot(),d.now()-e.shot().launched(),e.fraction());
                    check(surface!=0&&e.rigging()==(surface>1),"bolt outside swept hull "+variant+" t="+d.now());
                }
            }
        }
        if(firedAfter)repositioned++;
        check(c.random==rng&&c.naval.hp()==96,"duel changed the campaign");
    }
    /** Independently evaluate the geometry at a reported fraction, including
     * motion since the start of the tick. A sunk guard is still testable here. */
    private static int surface(Hull h,Volley v,int age,double f){
        double back=age-f*v.flight(),sx=v.x(f)+h.vx()*back,sz=v.z(f)+h.vz()*back;
        double side=abs(h.cross(sx,sz))/NavalScreen.width(h.id);
        double fore=h.along(sx,sz)/NavalScreen.length(h.id),y=v.height(f)/NavalScreen.rise(h.id);
        if(side<=BEAM/2+.002&&abs(fore)<=HALF_LENGTH+.002&&y>=-1.75&&y<=1.9)return 1;
        if(side<=.262&&abs(fore-.72)<=.262&&y>=0&&y<=12.2)return 2;
        if(side<=4.802&&abs(fore-1.6)<=2.802&&y>=9.92-6.56*(.18+.82*h.trim())&&y<10.03)return 3;
        return 0;
    }
    private static void inbound(){
        var c=convoy(0);
        long random=c.random;
        int diverted=0,over=0,wide=0,on=0;
        // Replay the two actual controls from SurveyVolley with different
        // release times and aim delays, not a fixed resolution or HP call.
        for(int route=0;route<2;route++)for(int delay=0;delay<10;delay++){
            var d=new NavalDuel(c);
            Volley passed=null;
            boolean missed=false,aimed=false,defended=false;
            for(int t=1;t<=325;t++){
                boolean shoot=route==0&&t>=215+delay;
                var h=d.own;
                if(shoot){
                    double dx=d.foe.x()-(h.x()-h.dz()*NavalWatch.EYE_SIDE-h.dx()*NavalWatch.EYE_AFT);
                    double dz=d.foe.z()-(h.z()+h.dx()*NavalWatch.EYE_SIDE-h.dz()*NavalWatch.EYE_AFT);
                    d.watch.inputs(true,toDegrees(atan2(-dx,dz))+(missed?0:16),
                        toDegrees(atan2(NavalWatch.EYE_HEIGHT-.52,hypot(dx,dz))),2);
                }
                int hp=h.hp(),cargo=d.merchant.hp(),foe=d.foe.hp();
                d.step(route==1&&t<99+delay?.98:0,t<130?route==1?.98:-.98:0,
                    shoot&&!aimed&&t%3==0,c.mission.forecast(c));
                if(route==0&&passed==null)for(var v:d.bolts()){
                    double f=(t-v.launched())/(double)v.flight();
                    if(v.source()==RAIDER&&v.target()==MERCHANT&&f>.30&&h.contains(v.x(f),v.z(f),.35)){
                        check(surface(h,v,t-v.launched(),f)==0&&v.height(f)>3.3&&h.hp()==hp,"phantom screen");
                        passed=v;
                    }
                }
                for(var e:d.events()){
                    Volley v=e.shot();
                    if(v==null||e.kind()!=Event.HIT&&e.kind()!=Event.MISS)continue;
                    if(v.source()==OWN){
                        check(shoot&&v.aim()==NavalWatch.HULL,"automatic aim replaced input");
                        if(e.kind()==Event.MISS){
                            check(!missed&&foe==d.foe.hp(),"missed bolt damaged hull");
                            missed=true;wide++;
                        }else{
                            check(missed&&d.foe.hp()==foe-29,"wrong manual damage");
                            aimed=true;on++;
                        }
                    }
                    if(v.source()==RAIDER&&v.target()==MERCHANT){
                        check(!defended&&e.kind()==Event.HIT&&!d.bolts().contains(v),"unresolved merchant bolt");
                        if(route==0){
                            check(passed==v&&e.ship()==MERCHANT&&hp==h.hp()&&cargo-d.merchant.hp()==19,
                                "overhead bolt did not reach merchant");
                            over++;
                        }else{
                            int age=t-v.launched();
                            check(e.ship()==OWN&&e.rigging()&&e.fraction()*v.flight()<=age&&e.fraction()*v.flight()>=age-1&&
                                surface(h,v,age,e.fraction())==3&&hp-h.hp()==16&&d.merchant.hp()==cargo,
                                "raised sail did not shield merchant");
                            diverted++;
                        }
                        defended=true;
                    }
                }
                if(defended&&(route==1||aimed))break;
            }
            check(defended&&(route==1||missed&&aimed)&&c.random==random,"incomplete helm path");
        }
        System.out.printf("NAVAL_VOLLEY over=%d screened=%d wide=%d on=%d%n",over,diverted,wide,on);
    }
    private static void hookRoom(){
        var c=convoy(2);
        int joined=0,samples=0;
        double least=100;
        // The second cutter and the tender previously passed within
        // 13.95 blocks on turn 418 as the two main hulls swung together.
        for(int v=384;v<448;v++){
            var d=new NavalDuel(c);
            int delay=v%30*13;
            for(int n=0;n<900&&!d.ended()&&!d.boarded();n++){
                int turn=n<delay?(n/(37+v%5)+v/3)%3-1:abs(d.bearing())>4?Integer.signum(d.bearing()):0;
                d.order(0,2,v%5);d.order(1,2,v/5%5);
                d.step(turn,n<delay&&v%3==0?-1:1,n>=delay&&d.close(),7);
                if(!d.boarded()&&d.phase()!=Phase.HAUL)continue;
                for(int i=MERCHANT;i<d.size();i++)for(int j=0;j<i;j++){
                    var a=d.hull(i);var b=d.hull(j);
                    if(a.hp()<=0||b.hp()<=0)continue;
                    double gap=a.distance(b);least=min(least,gap);
                    check(gap>18,"oars fouled on turn "+v+" t="+n+" hulls "+i+"/"+j+" gap="+gap);
                    samples++;
                }
            }
            if(d.boarded()){
                joined++;
                check(abs(d.distance()-BERTH)<.001,"pulled walking deck off its axis");
            }
        }
        check(joined>=50&&samples>10000,"too few full fleet encounters");
        System.out.println("NAVAL_SPACE locked="+joined+" samples="+samples+" least="+least);
    }
    public static void main(String...args){
        inbound();
        hookRoom();
        surfaces();
        for(int escorts=0;escorts<=2;escorts++){
            var c=convoy(escorts);
            for(int variant=0;variant<64;variant++)drill(c,variant);
        }
        System.out.printf("NAVAL_SCREEN pairs=192 clear=%d blocked=%d merchant=%d cutter=%d cancelled=%d later=%d bolts=%d wings=%d crossing=%d%n",
            clear,scouted,merchant,wing,avoided,repositioned,loose,volleys,late);
        check(merchant>0&&wing>0&&avoided>0&&repositioned>0&&loose>0&&volleys>0&&clear>0&&late>0,"not exercised");
        System.out.println("NAVAL_SCREEN_CHECKS assertions="+checks);
    }
}
