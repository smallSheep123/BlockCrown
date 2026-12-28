package cn.blockcrown.client;

import cn.blockcrown.sim.Exchange;
import static cn.blockcrown.sim.Motion.*;

/** No rendering context: sample both shoulder sockets, the belt, weapon
 * alignment and foot placement across repeated, interrupted and culled poses. */
public final class ExchangePoseChecks {
    private static int total;
    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        total++;
    }
    private static void stand(BattlePose b,int face,boolean spear,boolean mounted){
        b.stance(spear?3:1,face,true,!spear,spear,false,mounted,.25f,.47f,.21f,.19f,.12f,.4f,0);
    }
    private static float[] frame(BattlePose b){
        var p=b.pose;
        return new float[]{p.turn,p.lean,p.roll,p.hipX,p.hipZ,p.nod,p.glance,p.tilt,
            p.rx,p.ry,p.rz,p.wrist,p.edge,p.lx,p.ly,p.lz,p.cover,p.front,p.back,p.outR,p.outL,p.planted};
    }
    private static void same(float[] a,float[] b,float tolerance,String what){
        for(int i=0;i<a.length;i++)if(!(Math.abs(a[i]-b[i])<=tolerance))
            throw new AssertionError(what+" axis="+i+" "+a[i]+" -> "+b[i]);
        total++;
    }
    private static void handoff(BattlePose b,int face,int first,int next){
        boolean spear=next==JAB;
        stand(b,face,spear,false);
        int joined=delay(first)+Exchange.LINK;
        b.play(first,joined,CALM,0,1,99,0);
        float[] previous=frame(b);
        b.play(next,0,first,joined,1,99,0);
        same(previous,frame(b),.00001f,"handoff");
        for(int i=1;i<=duration(next)*20;i++){
            float t=i*.05f;
            b.play(next,t,first,joined,1,99,0);
            float[] pose=frame(b);
            same(previous,pose,.105f,"sharp handoff "+first+"->"+next+" at "+t);
            previous=pose;
            if(i==delay(next)*20&&spear){
                check(Math.abs(b.pose.wrist)<.16&&b.pose.rx<-1.05&&b.pose.hipZ<-.42,"off-line short point");
                check(b.pose.rx>-1.33&&b.pose.front>-.34,"full lunge repeated");
            }
        }
        b.play(CALM,0,CALM,0,1,99,0);
        same(previous,frame(b),.00001f,"stance recovery");
    }
    private static void impact(BattlePose b,int face){
        var left=Exchange.direction(1,0,0,false);
        var right=Exchange.direction(-1,0,0,false);
        var front=Exchange.direction(0,1,0,false);
        var back=Exchange.direction(0,-1,0,false);
        stand(b,face,false,false);
        b.play(CALM,20,CALM,0,1,99,0);
        float[] rest=frame(b);
        b.play(CALM,20,CALM,0,1,99,1,left);
        float[] l=frame(b);
        b.play(CALM,20,CALM,0,1,99,1,right);
        check(l[2]<rest[2]&&rest[2]<b.pose.roll&&l[3]<rest[3]&&rest[3]<b.pose.hipX,"lateral injury");
        check(l[7]<rest[7]&&rest[7]<b.pose.tilt&&l[16]<b.pose.cover,"shield-side recoil");
        check(l[17]==b.pose.front&&l[18]==b.pose.back,"sliding feet");
        b.play(CALM,20,CALM,0,1,99,1,front);
        float fore=b.pose.lean;
        b.play(CALM,20,CALM,0,1,99,1,back);
        check(fore<rest[1]&&b.pose.lean>rest[1],"frontal vs rear");
        b.play(CALM,20,CALM,0,1,99,1,Exchange.direction(0,1,0,true));
        check(b.pose.lean>fore&&b.pose.lean<rest[1],"arrow impulse");
        stand(b,face,true,true);
        b.play(COUCH,3,CALM,0,1,99,0);
        float seat=b.pose.lean,point=b.pose.wrist;
        b.play(COUCH,3,CALM,0,1,99,1,front);
        check(b.pose.lean<seat&&seat-b.pose.lean<.05f&&b.pose.wrist==point,"mounted attack stability");
        stand(b,face,false,false);
        b.play(CALM,20,CALM,0,1,99,0,front);
        same(rest,frame(b),0,"entity reuse after mounted impact");
    }
    public static void main(String[] args){
        BattlePose b=new BattlePose();
        check(BattlePose.combat(JAB),"jab excluded from combat pose");
        for(int face=0;face<32;face++){
            handoff(b,face,CUT,REVERSE);
            handoff(b,face,REVERSE,CUT);
            handoff(b,face,CHOP,THRUST);
            handoff(b,face,THRUST,REVERSE);
            handoff(b,face,THRUST,JAB);
            impact(b,face);
        }
        System.out.println("ExchangePoseChecks "+total+" assertions");
    }
}
