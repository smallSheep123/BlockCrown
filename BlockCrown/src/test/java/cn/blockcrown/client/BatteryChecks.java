package cn.blockcrown.client;

import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.BatteryOrder;
import cn.blockcrown.sim.SiegeBallistics;

import static cn.blockcrown.sim.Motion.*;

/** No client, GPU or resource pack required. The arming frame, release
 * point, hand line, weapon recovery and re-attachment use the real clocks. */
public final class BatteryChecks {
    private static int checked;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checked++;
    }
    private static void sample(EngineHands h,int action,float t,float w,float height){
        h.sample(action,t);h.hand(w,height);
        check(Double.isFinite(h.x+h.y+h.z)&&h.y>.48&&h.y<2.21,"hand left the actor");
        check(h.hipY>=12&&h.hipY<12.68,"foot height");
    }
    public static void main(String[] args){
        var h=new EngineHands();
        for(int i=0;i<128;i++){
            check(EngineHands.works(i)==(i==HURL||i==LANYARD||i==WINDLASS),"overlap "+i);
            if(!EngineHands.works(i))continue;
            check(BattlePose.combat(i),"idle face during fire");
            check(!Motion.within(i,1,1)&&Motion.delay(i)==0,"extra melee hit");
            long stamp=Motion.stamp(0,137,i);
            check(Motion.elapsedOnAttach(stamp,137)==0&&Motion.elapsedOnAttach(stamp,140)==3,"late attach");
            check(Motion.elapsedOnAttach(stamp,300)>=Motion.duration(i),"infinite action");
        }
        check(!EngineHands.carries(CHOP,4)&&!EngineHands.carries(HURL,-1),"wrong item");
        check(Motion.duration(WINDLASS)==SiegeBallistics.RESET,"windlass desync");
        check(Motion.duration(LANYARD)==SiegeBallistics.PULL,"trigger desync");
        for(int group=-1;group<=4;group++)for(int role=0;role<=3;role++){
            boolean ok=group==0||group==Math.max(1,role);
            check(!BatteryOrder.command(group,role,false),"wrong authority");
            check(BatteryOrder.command(group,role,true)==ok,"wrong group");
        }
        for(var target:BatteryOrder.Target.values())for(boolean side:new boolean[]{false,true}){
            boolean ownTarget=target==BatteryOrder.Target.GATE||target==BatteryOrder.Target.STAKES;
            boolean opponent=target==BatteryOrder.Target.ENGINE?!side:ownTarget;
            check(BatteryOrder.enemy(true,target,side)==opponent,"attacker "+target);
            check(BatteryOrder.enemy(false,target,side)!=opponent,"defender "+target);
        }
        for(int idle=-1;idle<=130;idle++){
            check(!BatteryOrder.answer(false,100,8,true,idle),"ram at the threshold");
            check(!BatteryOrder.answer(true,47,15,true,idle),"last blow at gate");
            check(BatteryOrder.answer(false,100,14,false,idle)==(idle>=0&&idle<110),"unseen threat");
            check(BatteryOrder.answer(true,90,-1,true,idle),"ignore armed gun");
            int delay=BatteryOrder.expires(90,idle)-90;
            check(delay>=70&&delay<=70+SiegeBallistics.recovery(false),"overlong queue");
        }
        for(double x:new double[]{-2,2})for(double z:new double[]{-1,0,1})
            for(double y:new double[]{-1,0,1})check(SiegeBallistics.inReach(x,y,z),"usable curb");
        check(!SiegeBallistics.inReach(0,0,0)&&!SiegeBallistics.inReach(2,2,0)&&
                !SiegeBallistics.inReach(3,0,.1)&&!SiegeBallistics.inReach(Double.NaN,0,0),"remote crew");
        for(float width:new float[]{.99f,1.045f})for(float height:new float[]{.984f,1f,1.016f}){
            for(int action:new int[]{HURL,LANYARD,WINDLASS}){
                double px=0,py=0,pz=0;
                for(int i=0;i<=Motion.duration(action)*20;i++){
                    float t=i/20f;
                    sample(h,action,t,width,height);
                    double dist=Math.sqrt((h.x-px)*(h.x-px)+(h.y-py)*(h.y-py)+(h.z-pz)*(h.z-pz));
                    check(i==0||dist<.046,"skipped arc "+action+" t="+t);
                    if(action==HURL){
                        check(EngineHands.carries(action,t)==(t<SiegeBallistics.THROW),"two or no pots");
                        if(t==SiegeBallistics.THROW)
                            check(Math.abs(h.x+SiegeBallistics.PALM_RIGHT)<.04&&Math.abs(h.z-SiegeBallistics.PALM_FRONT)<.05
                                    &&Math.abs(h.y-1.59)<.054,"launch detached from palm");
                        if(t>=3&&t<10)check(Math.max(Math.abs(h.x),Math.abs(h.z))>.36,"jar across the face");
                    }else check(h.z>.28&&h.z<1.03&&h.y<1.42,"cord outside grip");
                    px=h.x;py=h.y;pz=h.z;
                }
                if(action==LANYARD){
                    sample(h,WINDLASS,0,width,height);
                    check(Math.abs(h.x-px)+Math.abs(h.y-py)+Math.abs(h.z-pz)<.0001,"kick on release");
                }
            }
        }
        System.out.println("BATTERY_OK checks="+checked);
    }
}
