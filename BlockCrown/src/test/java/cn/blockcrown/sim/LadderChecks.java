package cn.blockcrown.sim;

import static cn.blockcrown.sim.LadderDrill.*;
import static cn.blockcrown.sim.LadderDrill.Move.*;

/** The server supplies the physical rung. Geometry alone may start a
 * grounded approach or a step over the lip, never an airborne ascent. */
public final class LadderChecks {
    private static int checked;
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checked++;
    }
    private static void route(double offset,double back,int gap){
        int t=405;
        var grip=new Grip();
        grip.enter(t);
        double x=offset,z=-back,y=-gap;
        boolean met=false;
        for(;t<590;){
            boolean rung=Math.abs(x)<.5&&z>=-.5&&z<.5&&y<0;
            Move move=grip.step(++t,x,z,y,rung);
            if(move==LANDED){
                check(x*x<.01&&z>=2.5&&met&&y>=-.04&&!onTimber(x,z,y,gap),"invalid landing");
                return;
            }
            if(move==SEEK){
                check(!met,"reattached after falling");
                x-=Math.max(-.13,Math.min(.13,x*.42));
                z-=Math.max(-.14,Math.min(.14,z*.48));
            }else if(move==CLIMB){
                check(rung,"climb without rungs");
                met=true;
                y+=.215;
                x-=Math.max(-.13,Math.min(.13,x*.42));
                z=Math.min(.01,z+.045);
            }else if(move==CROSS){
                check(met&&y>=-.04,"crossed through parapet");
                y=0;z+=.16;
            }else throw new AssertionError("fell on an intact ladder "+offset+" "+back+" "+gap+" "+x+" "+z+" "+y);
        }
        throw new AssertionError("no landing");
    }
    private static void forcedOff(){
        for(int stop=1;stop<=64;stop++)for(int cause=0;cause<4;cause++){
            var g=new Grip();
            g.enter(17);
            double h=-15;
            for(int i=0;i<stop;i++,h+=.2)
                check(g.step(i+18,0,.01,h,true)==CLIMB,"no contact");
            Move m=g.step(stop+18,cause==1?.9:0,cause==2?-1.23:0,cause==3?h-1:h,cause>0);
            check(m==DROP,"air climbing "+cause);
            g.enter(500);
            check(g.step(501,0,-1,-15,false)==SEEK,"new bearer");
            check(g.step(502,0,0,-15,true)==CLIMB,"could not return with fresh bearer");
        }
        var g=new Grip();
        g.enter(0);
        for(int i=1;i<=24;i++)check(g.step(i,0,0,-10,false)==SEEK,"start bound");
        check(g.step(25,0,0,-10,false)==DROP,"unreachable foot");
        g.enter(0);
        for(int i=1;i<=18;i++)check(g.step(i,0,0,-5,true)==CLIMB,"short pause");
        check(g.step(19,0,0,-5,true)==DROP,"wedged against another body");
        g.enter(0);g.step(1,0,0,-.14,true);
        check(g.step(2,0,0,.01,false)==CROSS,"last step");
        check(g.step(31,0,0,.01,false)==DROP,"blocked lip");
        g.enter(0);
        check(g.step(1,0,.7,.04,false)==DROP,"no contact at top");
    }
    private static void strength(){
        for(int n=0;n<=120;n++){
            check(volunteer(n,false,false)==(n>=2),"maintain gate");
            check(volunteer(n,true,false)==(n>=3),"ram team stripped");
            check(volunteer(n,true,true)==(n>=1),"player's selected side");
        }
    }
    private static void footing(){
        for(int rise=10;rise<=20;rise++){
            for(int dy=-rise;dy<=0;dy++)check(onTimber(.18,0,dy,rise),"body on ladder");
            check(onTimber(0,1,0,rise)&&onTimber(0,2,0,rise),"temporary bridge");
            check(onTimber(0,2.4999,0,rise)&&!onTimber(0,2.5,0,rise),"stone lip");
            check(!onTimber(0,3,0,rise)&&!onTimber(1,2,0,rise),"permanent battlement");
            check(!onTimber(0,-1,0,rise)&&!onTimber(0,0,-rise-1,rise),"nearby soldiers");
        }
    }
    public static void main(String[] args){
        int n=0;
        for(int x=-16;x<=16;x+=2)for(int z=0;z<=27;z+=3)for(int h=10;h<=20;h++){
            if(x*x+(z-10)*(z-10)>280)continue;
            route(x/10.,z/10.,h);n++;
        }
        forcedOff();strength();footing();
        System.out.println("LADDERS_OK checks="+checked+" approaches="+n+" heights=10..20 air=false");
    }
}
