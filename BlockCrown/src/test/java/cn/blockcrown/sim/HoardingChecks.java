package cn.blockcrown.sim;

import static cn.blockcrown.sim.Hoarding.*;

/** Fixed architectural constraints plus the timings shared by the
 * defensive player and the opposing AI. No Forge setup is required. */
public final class HoardingChecks {
    private static int total;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        total++;
    }
    private static void architecture(){
        check(approach(21.01)==10&&approach(21)==9&&approach(12.01)==1&&approach(12)==0&&
            approach(7.9)==0,"gallery approach window");
        for(int i=0;i<SECTORS;i++){
            double r=Math.hypot(rimX(i),rimZ(i));
            check(Math.abs(r-RADIUS)<.0001,"inaccurate danger ring");
            check(damage((r-.005)*(r-.005),0,false)>0&&damage((r+.005)*(r+.005),0,false)==0,"false refuge");
            double neighbour=Math.hypot(rimX(i)-rimX(i+1),rimZ(i)-rimZ(i+1));
            check(neighbour>.62&&neighbour<2.3,"adjacent marks");
        }
        for(int d=-250;d<=250;d++){
            double x=d*.01;
            int slot=lane(x),outlet=offset(slot);
            check(Math.abs(slot)<=1&&Math.abs(x-outlet)<=1,"catch out of reach");
            check(lane(-x)==-slot,"asymmetric");
            for(int i:new int[]{-3,-1,1,3})check(Math.abs(i-outlet)>=1,"supporting beam");
        }
        check(row(23.5)==OUTER&&row(6)==INNER,"wrong row");
        // A staged ram with a 2.4-block half-length projects just under the
        // inner row. The hit still depends on the actual first swept contact.
        check(Math.abs(row(3.05)-3.05)<2.4,"misses stationary ram");
        check(height(0)<Realm.WALK-1.31&&height(0)>Realm.WALK-2,"inside wooden deck");
        double speed=0;
        for(int i=1;i<=FALL;i++){
            double step=height(i-1)-height(i);
            check(step>speed&&step<3,"nonphysical drop");
            speed=step;
        }
        check(height(FALL)>0&&height(FALL+1)<0&&height(FALL+3)<-4,"ground sweep");
        check(damage(7,0,false)<damage(3,0,false)&&damage(3,0,false)<damage(0,0,false),"falloff");
        check(damage(9,0,false)==0&&damage(0,3,false)==0&&damage(0,-4,false)==0,"next floor");
        check(damage(0,0,true)==7.5f&&damage(Double.NaN,1,false)==0,"impact bounds");
    }
    private static void rush(){
        int counted=0,early=0;
        for(int crew=1;crew<=4;crew++)for(double pace:new double[]{.061+.018*crew,SiegeLayout.pushRate(crew,1)}){
            for(int k=0;k<=Math.ceil(20.45/pace);k++){
                double gap=Math.max(3.05,23.5-k*pace);
                if(gap>=OUTER+2.4)continue;
                double outlet=ramRow(gap,pace);
                if(entering(gap,pace)){
                    check(Math.abs(gap-outlet)>=2.4&&outlet==INNER,"false lead");early++;
                }
                for(int road=-1;road<=1;road++){
                    int fall=0;
                    while(height(fall)>3.03+road)fall++;
                    for(int order=0;order<=1;order++){
                        double impact=Math.max(3.05,gap-(PULL+fall+order)*pace);
                        check(Math.abs(impact-outlet)<2.4,"ran past aperture");
                        counted++;
                    }
                }
                check(ramRow(gap,0)==row(gap)&&!entering(gap,0),"stationary target");
            }
        }
        check(early>0&&counted>3000,"rush coverage");
    }
    private static void stock(){
        for(int delay=0;delay<=PULL;delay++){
            var rack=new Rack();
            check(!rack.fire(0)&&rack.begin(0)&&rack.percent(0)==0&&rack.left()==STOCK,"initial pull");
            check(rack.cancel(delay)&&!rack.cancel(delay)&&!rack.fire(delay+PULL)&&rack.left()==STOCK,"interrupt");
            int now=delay+BRACE;
            for(int i=0;i<STOCK;i++){
                check(!rack.begin(now-1)&&rack.begin(now)&&!rack.begin(now),"concurrent operators");
                for(int t=0;t<PULL;t++){
                    check(!rack.fire(now+t)&&rack.percent(now+t)==100*t/PULL,"early release");
                }
                check(rack.fire(now+PULL)&&rack.left()==STOCK-1-i&&!rack.fire(now+PULL),"double charge");
                check(!rack.cancel(now+PULL+1)&&rack.wait(now+PULL)==REST-PULL,"refund after release");
                check(rack.percent(now+PULL)==0&&rack.percent(now+REST)==100,"recovery");
                now+=REST;
            }
            check(!rack.begin(now+1000)&&!rack.fire(now+2000)&&rack.left()==0,"infinite supply");
        }
    }
    private static void sidestep(){
        check(MOVE<RETRY&&RETRY<32,"bounded diversion");
        check(!threatened(0,-4,1)&&threatened(0,-4,-1)&&threatened(0,4,1),"forward detection");
        check(!threatened(3,.2,1)&&!threatened(.3,Double.NaN,1),"far edge");
        check(side(.2,6)==-side(.2,7)&&side(1,1)<0&&side(-1,0)>0,"file split");
        int escapes=0;
        for(int i=-25;i<=25;i++)for(int j=-25;j<=45;j++){
            double dx=i*.1,dz=j*.1;
            boolean danger=threatened(dx,dz,1);
            check(danger==threatened(-dx,-dz,-1),"approach symmetry");
            if(!danger)continue;
            int first=side(dx,i+j);
            for(int n=0;n<STEPS;n++){
                double x=lateral(n,first)*2.91,z=advance(n);
                if(!escapes(dx,dz,x,z))continue;
                check((x-dx)*(x-dx)+(z-dz)*(z-dz)>FIRE_RADIUS_SQ,"failed to leave spill");
                double dist=dx*dx+dz*dz;
                for(int k=1;k<=16;k++){
                    double t=k/16.,next=(t*x-dx)*(t*x-dx)+(t*z-dz)*(t*z-dz);
                    check(next>=Math.min(FIRE_RADIUS_SQ,dist)-.00001,"crossed the flames");
                    dist=next;
                }
                escapes++;
                break;
            }
        }
        check(escapes>2000&&!escapes(0,0,0,0)&&!escapes(0,3,0,6),"invalid route");
    }
    private static void drops(){
        check(rimHeight(2,3,3.2)==3&&rimHeight(2,1.5,2.5)==2.5,"slope and post");
        check(rimHeight(2,Double.NaN,3.5)==2&&Double.isNaN(rimHeight(Double.NaN,2,2)),"gap");
        check(rimHeight(1,2,3)==2&&rimHeight(1,3,2)==2,"edge ceiling anchored at centre");
        check(uphill(4,0,-1,140,140)&&!uphill(4,0,1,140,140)&&!uphill(4,1,0,140,140),"northern stair");
        check(uphill(1,1,0,140,140)&&!uphill(1,1,0,140,141)&&!uphill(1,1,0,140.5,140),"stair edge");
        // Red Ridge gate: z=-13.5, eye 2.62 above the low road. The outer
        // tread ends at -11.5 and masks the closest segment at -10.4.
        double occluded=2.62-1.62*(13.5-OUTER-RADIUS-.09)/2;
        check(.064<occluded&&EDGE_HEIGHT+.034>occluded,"full near edge clears the tread");
        check(Hoarding.sidestep(Motion.SIGNAL,1)&&Hoarding.sidestep(Motion.GUARD,1)&&Hoarding.sidestep(Motion.CALM,0),"gesture yields to stone");
        for(int mode:new int[]{Motion.STAGGER,Motion.CHOP,Motion.CLIMB,Motion.BREAK,Motion.STEP,Motion.WINDLASS}){
            check(!Hoarding.sidestep(mode,Motion.duration(mode)-1)&&Hoarding.sidestep(mode,Motion.duration(mode)),"keep pose "+mode);
        }
        for(int file=0;file<28;file++){
            int start=3+file%4;
            check(!warned(start-1,file,0,0)&&warned(start,file,0,0),"stagger "+file);
            check(warned(PULL,file,0,RADIUS+1)&&!warned(PULL,file,0,-RADIUS-1),"approaching "+file);
            check(!warned(PULL+1,file,0,0)&&!warned(PULL,file,RADIUS,0),"late / outside "+file);
        }
        for(int d:new int[]{-1,1}){
            check(clears(0,0,d*3,2)&&clears(0,.35,d*4,0),"drop centre");
            check(clears(d,1,-d*3,0)&&!clears(d,1,d*3,2),"wrong side");
            check(!clears(0,0,d*3,-1)&&!clears(0,0,d*5,0),"no retreat or long route");
            check(!clears(0,0,d*2,2)&&!clears(d*.9,-2,d*4,0),"ends in danger or runs across");
        }
        check(PULL+FALL+3<REST&&REST-(PULL+FALL)>50,"work window");
        check(clears(.48,-.1,0,SIDESTEP)&&!clears(.48,.7,0,SIDESTEP),"gate buttress");
        for(int x=-35;x<=35;x++)for(int z=-35;z<=57;z++){
            double dx=x/12.0,dz=z/12.0;
            if(!warned(7,x,dx,dz))continue;
            int side=side(dx,x);
            check(clears(dx,dz,side*SIDESTEP,0)||clears(dx,dz,-side*SIDESTEP,0),
                "open road lateral exit");
        }
    }
    public static void main(String[] args){
        architecture();rush();stock();sidestep();drops();
        System.out.println("HoardingChecks "+total+" assertions");
    }
}
