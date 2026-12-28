package cn.blockcrown.sim;

import static cn.blockcrown.sim.NavalGangway.*;
import static java.lang.Math.*;

/** Compare every collision rectangle with the visible planks in all four
 * alignments. Exercise the same lane choices and strides as the deck crew. */
public final class GangwayChecks {
    private GangwayChecks(){}
    private static int checks,routes;
    private static void check(boolean ok,String why){
        checks++;if(!ok)throw new AssertionError(why);
    }
    private static void deck(double x,double z,double ax,double az){
        double span=NavalDuel.BERTH;
        var d=new NavalGangway(x,z,x+ax*span,z+az*span);
        check(abs(d.u(x,z)+span/2)<1e-9&&abs(d.u(x+ax*span,z+az*span)-span/2)<1e-9,"reversed origin");
        Plate[] p=new Plate[16];
        double area=0;
        for(int i=0;i<p.length;i++){
            p[i]=d.plate(i);
            double w=halfX(p[i].flags()),h=halfZ(p[i].flags());
            check(w<2&&h<2&&w>0&&h>0&&p[i].flags()>=0&&p[i].flags()<=7,"too large for collision scan");
            area+=4*w*h;
        }
        check(abs(area-(NavalDuel.BERTH+NavalDuel.BEAM)*2*END+4*GAP*EDGE)<1e-6,"area");
        for(int i=-76;i<=76;i++)for(int j=-76;j<=76;j++){
            double u=(i+.123)*.1,v=(j+.276)*.1;
            double sx=d.x(u,v),sz=d.z(u,v);
            check(abs(d.u(sx,sz)-u)<1e-8&&abs(d.v(sx,sz)-v)<1e-8,"drifting local axes");
            int n=0;
            for(var plate:p)
                if(abs(plate.x()-sx)<=halfX(plate.flags())&&abs(plate.z()-sz)<=halfZ(plate.flags()))n++;
            check(n==(covered(u,v)?1:0),"unexpected collision");
        }
        for(int i=-7;i<=7;i++)for(int j=-7;j<=7;j++){
            check(direct(-4,i,4,j)==direct(4,j,-4,i),"one-way ramp");
            if(direct(-4,i,4,j)){
                for(int k=0;k<=100;k++)check(covered(-4+.08*k,i+(j-i)*.01*k),"diagonal over water");
            }
        }
        check(direct(-2.2,5,2.2,5)&&!direct(-1,3.9,1,4.0)&&!direct(-2,-5,2,5)&&
            !direct(-.9,0,.9,0)&&direct(1.4,-1,4,1),"plank clearance");
    }
    private static void route(int from,int file,double dest,int occupied,boolean near){
        double u=from*(near?1.87:5.83),v=5.02-(file/2)*2.24;
        int lane=choose(u,v,-from*3.8,dest,max(0,-occupied),max(0,occupied),file);
        int steps=0;
        while(from*u> -1.40&&steps++<125){
            var q=next(u,v,from,lane,file);
            double distance=hypot(q.u()-u,q.v()-v);
            double f=min(1,.17/distance);
            u+=(q.u()-u)*f;v+=(q.v()-v)*f;
            check(covered(u,v),"walker fell in water");
            if(abs(u)<GAP+.25)check(abs(v)>EDGE+.30&&abs(v)<END-.30,"straddled a plank edge");
        }
        check(steps<125,"stranded crew");
        routes++;
    }
    private static void watch(){
        check(abs(1.62+NavalWatch.perch(0)-NavalWatch.EYE_HEIGHT)<1e-8,"reticle eye height");
        check(NavalWatch.EYE_HEIGHT-tan(toRadians(9))*1.2>2.1,"quarter watch masks helm");
        double previous=NavalWatch.perch(0);
        for(int i=1;i<=NavalDuel.GRAPPLING;i++){
            double step=NavalWatch.perch(i);
            check(step<=previous&&step>=NavalWatch.STOOL&&previous-step<.04,"step lifted during hauling");
            previous=step;
        }
        check(previous==NavalWatch.STOOL,"standing on a vanished block");
        for(int i=0;i<14;i++){
            var p=seat(i);
            check(abs(p.u())<NavalDuel.BEAM*.5-.32&&abs(p.v())<END-.32,"outside deck");
            check(hypot(p.u()-NavalWatch.EYE_SIDE,p.v()+NavalWatch.EYE_AFT)>.92,"crowded tiller");
            check(abs(p.u()-NavalWatch.EYE_SIDE)>.8||p.v()<-2,"gunner blocks the helm");
            for(int j=0;j<i;j++)check(hypot(p.u()-seat(j).u(),p.v()-seat(j).v())>1,"stacked watch");
        }
        for(int side:new int[]{-1,1})for(int flip:new int[]{-1,1}){
            int ends=0;
            for(int i=0;i<4;i++){
                var p=seat(i);
                double u=-NavalDuel.BERTH*.5+p.u()*side,v=p.v()*flip;
                int lane=screened(u,v);
                if(lane!=0){
                    var post=guard(lane,0);
                    check(hypot(post.u()-u,post.v()-v)<.4,"guard cannot raise on boarding");
                    ends|=lane==1?1:2;
                }
            }
            check(ends==3,"unprotected end");
        }
    }
    public static void main(String...args){
        watch();
        for(int direction:new int[]{-1,1}){
            deck(12345.125,-130.35,direction,0);
            deck(-858.987,2576.2,0,direction);
            for(int file=0;file<10;file++)for(boolean near:new boolean[]{false,true})
                for(int crowd=-4;crowd<=4;crowd++)for(int end=-5;end<=5;end+=2)route(direction,file,end,crowd,near);
            check(choose(direction*2,0,-direction*3,0,0,2,0)<0&&choose(direction*2,0,-direction*3,0,2,0,1)>0,
                "ignored crowd");
            check(choose(.02,5,-4,-5,0,5,1)>0&&choose(.02,-5,-4,5,5,0,0)<0,"changed lane amidships");
        }
        System.out.println("GANGWAY_CHECKS orientations=4 plates=16 routes="+routes+" assertions="+checks);
    }
}
