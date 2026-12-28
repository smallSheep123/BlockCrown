package cn.blockcrown.client;

import cn.blockcrown.sim.Motion;

/** Verify the actor's rail and boot contacts at intermediate render frames.
 * Model units, independent of Minecraft, framebuffer and integration mods. */
public final class FieldWorkPoseChecks {
    private static int checked;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
        checked++;
    }
    public static void main(String[] args){
        var p=new FieldWorkPose();
        for(float width:new float[]{.99f,1.045f})
            for(double pos:new double[]{-2368.4875,-2368.56,2544.5})for(int i=0;i<=240;i++){
                double height=135+i/80.;
                p.climb(height,pos,width);
                double face=(Math.floor(pos)+.938-pos)*16/width;
                double shoulder=p.hipZ-10*Math.sin(p.lean)*Math.cos(p.turn);
                check(Double.isFinite(shoulder)&&p.right<0&&p.left<0,"impossible angle");
                for(int side:new int[]{-1,1}){
                    double angle=side<0?p.right:p.left;
                    double tip=-(10*Math.sin(angle)+2*Math.cos(angle));
                    double distance=face+shoulder-side*5*Math.sin(p.turn)-tip;
                    check(distance>.48&&distance<.8,"knuckles through timber "+distance);
                    double leg=side<0?p.bootR:p.bootL;
                    double toe=-12.32*Math.sin(leg)+2.38*Math.cos(leg);
                    double gap=face+p.hipZ-toe;
                    check(gap>1&&gap<2.1,"boot through timber "+gap);
                }
                double lead=p.right-p.left;
                p.climb(height+.75,pos,width);
                check(Math.abs(lead+p.right-p.left)<.0001,"opposite grip");
            }
        for(int action:new int[]{Motion.LEVEL,Motion.CLIMB,Motion.HAUL_EAST,Motion.HAUL_WEST}){
            check(Motion.delay(action)==0&&!Motion.within(action,.5,1),"spurious attack");
            long stamp=Motion.stamp(0,20,action);
            check(Motion.elapsedOnAttach(stamp,404)>=Motion.duration(action),"expired action on reload");
        }
        var gesture=new BattlePose();
        gesture.stance(3,4,true,false,true,false,true,1,0,0,0,0,0,0);
        gesture.play(Motion.CALM,1,0,0,1,100,0);
        float up=gesture.pose.wrist;
        gesture.play(Motion.LEVEL,9,0,0,1,100,0);
        float down=gesture.pose.wrist;
        check(down>up+.25&&Math.abs(down)<.10,"tip not level");
        gesture.play(Motion.COUCH,0,Motion.LEVEL,9,1,100,0);
        check(Math.abs(gesture.pose.wrist-down)<.0001,"visible handoff");
        gesture.play(Motion.LEVEL,Motion.duration(Motion.LEVEL),0,0,1,100,0);
        check(Math.abs(gesture.pose.wrist-up)<.0001,"stale charge");
        System.out.println("FIELD_WORK_POSE_OK checks="+checked);
    }
}
