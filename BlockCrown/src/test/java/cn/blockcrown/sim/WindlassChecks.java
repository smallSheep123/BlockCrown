package cn.blockcrown.sim;

import static cn.blockcrown.sim.SiegeBallistics.*;

public final class WindlassChecks {
    private static int checked;
    private static void check(boolean ok,String msg){
        if(!ok)throw new AssertionError(msg);
        checked++;
    }
    private static void magazine(){
        for(int t=-3;t<=RESET+15;t++){
            int start=147;
            var gun=new Magazine(false,3);
            check(!gun.assist(start),"unfired");
            check(gun.use(start),"first release");
            boolean allowed=t>=25&&t<=61;
            check(gun.assist(start+t)==allowed,"help window "+t);
            int interval=allowed?88:112;
            check(gun.left()==2&&gun.remaining(start)==interval,"changed stock");
            if(allowed)for(int i=t;i<interval;i++)check(!gun.assist(start+i),"repeat advance");
            for(int i=0;i<interval;i++)check(!gun.use(start+i),"early release");
            check(gun.use(start+interval)&&gun.left()==1,"missed next release");
            check(gun.remaining(start+interval)==112,"carried into another round");
            check(gun.assist(start+interval+25),"independent round");
            check(gun.use(start+interval+88)&&gun.left()==0,"final release");
            check(!gun.assist(start+interval+114)&&!gun.use(10000),"empty");
            var pot=new Magazine(true,2);
            check(pot.use(start)&&!pot.assist(start+t)&&pot.remaining(start)==47,"firepot");
        }
    }
    private static void fixtures(){
        for(int degree=0;degree<360;degree++){
            double a=Math.toRadians(degree),c=Math.cos(a),s=Math.sin(a);
            for(int end:new int[]{1,-1}){
                int gunner=Windlass.side(end*2*c,end*2*s,c,s);
                check(gunner==end,"which end");
                check(Windlass.socket(end,-end*2*c,1,-end*2*s,c,s),"other crank");
                check(!Windlass.socket(end,-end*2*c,-1.02,-end*2*s,c,s),"another level");
                check(!Windlass.socket(end,-end*3*c,0,-end*3*s,c,s),"too far");
                check(!Windlass.socket(end,-end*c,0,-end*s,c,s),"inside");
                check(!Windlass.socket(end,end*2*c,0,end*2*s,c,s),"shared crank");
                check(!Windlass.socket(end,2*s,0,-2*c,c,s),"release slot");
            }
        }
        for(int a=0;a<112;a++){
            check(Windlass.join(a)==(a>0&&a<38),"join");
            check(Windlass.gain(a)==(a>24&&a<62),"complete");
            check(Windlass.percent(a)==Math.min(100,a*100/24),"gauge");
        }
        check(Windlass.next(148,0)==124,"automatic");
        check(Windlass.next(64,3)==64,"ordered");
        check(Windlass.next(181,2)==181,"cancelled");
    }
    public static void main(String[] args){
        magazine();fixtures();
        System.out.println("WINDLASS_OK checks="+checked+" sockets=720 reload=88 auto=124 pot=47");
    }
}
