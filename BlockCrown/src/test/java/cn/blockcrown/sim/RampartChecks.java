package cn.blockcrown.sim;

import java.util.HashSet;

import static cn.blockcrown.sim.Rampart.*;

/** No world or pathfinder required. Exercise the actual pins against both
 * flights on the seeded maps, including the projected level of the ramp. */
public final class RampartChecks {
    private static int checks,walls,low=99,high=0;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checks++;
    }
    private static void walkAcross(int x,int z,int end,int depth){
        for(int n=0;n<20;n++){
            var p=along(x,z,end,depth);
            check(p!=null&&walk(p.x(),p.z()),"step outside corridor");
            check(Math.abs(p.x()-x)<=RUN&&Math.abs(p.z()-z)<=RUN+1,"long waypoint");
            if(p.x()==end&&p.z()==depth)return;
            check(p.x()!=x||p.z()!=z,"stalled");
            x=p.x();z=p.z();
        }
        throw new AssertionError("cannot change sides");
    }
    private static int bed(Terrain.Atlas atlas, Realm.Place town,int side,int a,int d){
        return atlas.column(town.bx()+side*a,town.bz()-Realm.WALL+d).bed();
    }
    private static void flight(Terrain.Atlas atlas,Realm.Place town,int side){
        walls++;
        var ramp=Realm.stair(atlas,town.bx(),town.bz(),side,-1,true);
        int top=ramp.top(),h=ramp.topY()-ramp.baseY();
        low=Math.min(low,h); high=Math.max(high,h);
        int x=side*2,z=-8;
        boolean turned=false;
        for(int n=0;n<18;n++){
            var p=down(x,z,side,top);
            check(p!=null&&Math.abs(p.x()-x)<=RUN&&Math.abs(p.z()-z)<=RUN,"flight stride");
            if(z<3&&p.z()>=3){
                check(Math.abs(x-side*top)<=1&&p.x()==side*top,"missed opening");
                turned=true;
            }
            if(!turned)check(walk(p.x(),p.z()),"walked through parapet");
            else check(p.z()>=3&&p.z()<=6&&side*p.x()>=17,"outside stair");
            x=p.x();z=p.z();
            if(turned&&x==side*17)break;
        }
        check(turned&&x==side*17,"never descended");
        for(int lane:new int[]{4,6}){
            int prior=0;
            boolean up=false;
            for(int n=0;n<10;n++){
                var step=Rampart.flight(side,top,lane,prior,false);
                check(step!=null&&step.x()*side>=17&&step.x()*side<=top,"ascent off the flight");
                if(step.z()==0){
                    check(prior==top&&step.x()==side*top,"cut through inner parapet");up=true;break;
                }
                int a=step.x()*side;
                check(step.z()==lane&&a>prior&&(prior==0?a==17:a-prior<=RUN),"ascent stride");
                int reverse=a;
                for(int back=0;back<9;back++){
                    var exit=Rampart.flight(side,top,lane,reverse,true);
                    check(exit!=null&&side*exit.x()>=17&&side*exit.x()<=reverse,"reverse off the stairs");
                    if(exit.z()==8){check(reverse==17,"cut the corner");reverse=0;break;}
                    check(exit.z()==lane&&reverse-side*exit.x()<=RUN,"changed stair file");
                    reverse=side*exit.x();
                }
                check(reverse==0,"did not return to the yard");
                prior=a;
            }
            check(up,"never climbed");
        }
        for(int d=3;d<=6;d++){
            int last=ramp.level(top,bed(atlas,town,side,top,d));
            check(Math.abs(last-(bed(atlas,town,side,top,0)+Realm.WALK))<=1,"broken landing");
            for(int a=top-1;a>=17;a--){
                int y=ramp.level(a,bed(atlas,town,side,a,d));
                check(Math.abs(y-last)<=1,"two-block drop "+town.name());last=y;
            }
            check(Math.abs(last-bed(atlas,town,side,17,d))<=1,"blocked foot");
        }
    }
    private static void doorway(){
        check(vacancies(0,1,12,0,false)==0,"whole company needlessly replaced its posts");
        check(vacancies(1,0,12,0,false)==2&&vacancies(2,1,12,0,false)==1,"fill only vacancies");
        check(vacancies(1,0,3,0,false)==1&&vacancies(1,0,2,0,false)==0,"last gate detail");
        check(vacancies(3,0,12,0,false)==0&&vacancies(2,0,12,1,false)==1,"horse or occupied files");
        check(vacancies(0,0,5,0,true)==1&&vacancies(0,0,4,0,true)==0&&
            vacancies(0,0,5,1,true)==0&&vacancies(0,1,6,0,true)==0,"automatic response must be spare");
        for(int file=0;file<60;file++)for(int bank:new int[]{1,-1})for(int x=-25;x<=25;x++){
            var sealed=crossing(file,x,bank*10,-x,-bank*6,false,false);
            check(sealed!=null&&Math.abs(sealed.x())<=2&&sealed.z()*bank>=4,"sealed gate");
            var opened=crossing(file,x,bank*10,-x,-bank*6,true,false);
            check(opened!=null&&Math.abs(opened.x())<=2,"wrong gate lane");
            if(bank*opened.z()>0)opened=crossing(file,opened.x(),opened.z(),-x,-bank*6,true,false);
            check(opened!=null&&opened.z()*bank<0,"stuck in doorway");
            check(crossing(file,x,bank*10,-x,-bank*6,false,true)==null,"postern intercepted");
            check(crossing(file,x,bank*10,-x,bank*6,false,false)==null,"same bank redirected");
        }
        check(!arrived(0,14,0,false)&&!arrived(0,3,0,true),"counted wrong deck");
        check(arrived(.5,.5,1,false)&&arrived(1.9,1,1,true),"missed arrival");
    }
    private static void riders(){
        for(int side:new int[]{-1,1}){
            var pins=new HashSet<Pin>();
            for(int i=0;i<RallyTrail.EXTRA;i++){
                var pin=new Pin(RallyTrail.x(i,side),RallyTrail.z(i));
                check(pins.add(pin)&&Math.abs(pin.x())+Math.abs(pin.z())<=4,"rider spacing");
                check(Math.max(Math.abs(pin.x()),Math.abs(pin.z()))>1,"same trunk");
            }
            var halt=new RallyTrail.Halt();
            for(int i=0;i<120;i+=5)check(halt.check(i,i/4.,0,65,0,side)==0,"moving rider redirected");
            halt.clear();
            int attempts=0;
            for(int t=0;t<150;t++){
                int direction=halt.check(t,3,4,3,30,side);
                if(direction==0)continue;
                check(t>=34&&direction==(attempts==0?side:-side),"wrong attempt");
                var p=RallyTrail.pass(3,4,3,30,direction);
                check(p!=null&&Math.hypot(p.x()-3,p.z()-4)<4&&p.z()>4,"reckless detour");
                attempts++;
            }
            check(attempts==2,"retry limit");
            for(int t=150;t<350;t++)check(halt.check(t,3,4,3,6,side)==0,"wandering at post");
            check(RallyTrail.pass(0,0,1,1,side)==null,"side step at post");
        }
    }
    public static void main(String[] args){
        for(int x=-50;x<=50;x++)for(int d=-8;d<=1;d++)if(walk(x,d)){
            for(int target:new int[]{-48,-22,0,24,48})walkAcross(x,d,target,0);
            walkAcross(x,d,1,-7);
        }
        check(along(0,0,23,-2)==null&&!walk(21,2)&&!walk(0,3),"unavailable target");
        for(long seed:new long[]{143748L,143749L,42L,2026L}){
            var m=Terrain.atlas(seed);
            for(var town:Realm.PLACES)if(town.town())for(int sign:new int[]{-1,1})flight(m,town,sign);
        }
        doorway();riders();
        check(walls==128&&high>=22&&low<=7,"terrain sample");
        System.out.println("RAMPART_OK checks="+checks+" stairs="+walls+" rise="+low+".."+high+
                " both=true gate=true riders=true");
    }
}
