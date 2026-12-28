package cn.blockcrown.client;

/** The gate faces north. One model unit is 1/16 block. A change of camera
 * or a shadow pass samples the same absolute foot height, never a local timer. */
final class FieldWorkPose {
    boolean active;
    final EngineHands gunner=new EngineHands();
    float turn,lean,roll,hipX,hipY,hipZ;
    float right,left,bootR,bootL,lift;
    private static final double TOE=Math.hypot(12.32,2.38),BOOT=Math.atan2(2.38,12.32);
    private static float forearm(float pitch){
        return (float)(-10*Math.sin(pitch)-2*Math.cos(pitch));
    }
    private static float foot(float reach){
        return (float)(BOOT-Math.asin(Math.max(.12,Math.min(.96,reach/TOE))));
    }
    void climb(double altitude,double z,float width){
        // Grip each rail with a straight cuboid forearm. Solve the shoulder
        // line from the front corners of both fists. The body pivots between
        // them instead of extending the wrists through the ladder.
        float wave=(float)Math.cos(altitude*(Math.PI*4/3));
        float pull=(float)Math.sin(altitude*(Math.PI*4/3));
        float gap=(float)Math.max(5.08,Math.min(10.2,(Math.floor(z)+.938-z)*16/width-.67));
        right=-2.262f-.374f*wave;
        left=-2.262f+.374f*wave;
        float a=forearm(right),b=forearm(left);
        turn=(float)Math.asin((a-b)*.1);
        lean=.073f+.027f*pull;
        roll=.068f*wave;
        hipX=-.51f*wave;
        hipY=12.25f+.26f*pull;
        hipZ=(a+b)*.5f-gap+(float)(10*Math.cos(turn)*Math.sin(lean));
        lift=.93f*wave;
        // The boot on the opposite side rises; keep the free toe off the
        // next rung on the upstroke, and bring it back to bear on the rail.
        float reach=gap+hipZ-.53f;
        bootR=foot(reach-.7f*Math.max(0,pull));
        bootL=foot(reach-.7f*Math.max(0,-pull));
    }
}
