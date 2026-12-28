package cn.blockcrown.client;

import cn.blockcrown.sim.SiegeBallistics;
import static cn.blockcrown.sim.Motion.*;

/** One actor clock drives the hand, its pot or cord, and the release.
 * Inputs are ticks, lengths in the same sixteenths as the armour mesh. */
final class EngineHands {
    float rx,ry,rz,lx,ly,lz;
    float hipX,hipY,hipZ,turn,lean,roll,front,back,nod;
    double x,y,z;
    static boolean works(int motion){return motion==HURL||motion==LANYARD||motion==WINDLASS;}
    static boolean carries(int motion,float age){return motion==HURL&&age>=0&&age<SiegeBallistics.THROW;}
    private static float lerp(float a,float b,float t){return a+(b-a)*t;}
    void sample(int motion,float age){
        if(motion==HURL)cast(age);
        else rope(motion==WINDLASS,age);
        hipY=12+Math.min(.64f,Math.min(front*front,back*back)*3.7f);
    }
    private void cast(float t){
        // The elbow goes outside the temple. The jar comes over the
        // shoulder, before the trailing foot follows the weight shift.
        float draw=curve(t/6),release=curve((t-7)/(SiegeBallistics.THROW-7)),
                follow=curve((t-SiegeBallistics.THROW)/2.8f),finish=curve((t-SiegeBallistics.THROW-3)/5);
        float wound=draw-release;
        rx=-.66f-2.92f*draw+1.66f*release+1.42f*follow-.07f*finish;
        ry=-.06f+.35f*wound-.20f*release-.3f*follow+.42f*finish;
        rz=.18f-.55f*wound-.16f*release+.18f*finish;
        lx=-.66f-1.01f*wound+.26f*release-.24f*finish;
        ly=.06f+.28f*wound+.57f*release-.48f*finish;
        lz=-.14f-.16f*draw+.15f*finish;
        turn=.43f*wound-.36f*release-.17f*follow+.48f*finish;
        lean=.08f-.20f*wound+.067f*release+.25f*follow-.30f*finish;
        roll=.056f*wound-.084f*release+.07f*finish;
        hipX=-.68f*wound+.51f*release-.47f*finish;
        hipZ=.87f*wound-.86f*release+.76f*finish;
        front=.15f+.09f*draw+.11f*follow-.28f*finish;
        back=-.12f-.19f*wound+.06f*release;
        nod=-.125f*draw-.092f*release+.18f*finish;
    }
    private void rope(boolean winding,float age){
        // The two return strokes follow the turning drum; at release a
        // single deliberate backward pull takes the slack out of the line.
        float angle=winding?(float)(SiegeBallistics.spoon(age).lift()*Math.PI*4):0;
        float effort=winding?curve((age-7)/6)*curve((SiegeBallistics.RESET-age)/7):0;
        float pull=winding?curve(1-age/7):curve((age-5)/(SiegeBallistics.PULL-5));
        float brace=winding?1-curve((age-SiegeBallistics.RESET+5)/5):curve(age/4);
        float twist=effort*(float)Math.sin(angle),haul=effort*(float)Math.cos(angle);
        rx=-.43f-.74f*brace+.48f*pull-.31f*twist;
        ry=-.12f-.41f*brace-.08f*haul;
        rz=.11f+.13f*pull;
        lx=-.59f-.45f*brace+.25f*pull+.30f*twist;
        ly=.16f+.35f*brace+.07f*haul;
        lz=-.11f-.13f*pull;
        turn=.08f*brace-.36f*pull-.19f*haul;
        lean=.06f+.28f*brace-.42f*pull+.09f*haul;
        roll=.037f*twist;
        hipX=-.43f*haul-.2f*brace;
        hipZ=-.55f*brace+1.24f*pull+.39f*haul;
        front=.09f+.15f*brace;
        back=-.07f-.12f*brace;
        nod=.15f+.11f*brace+.088f*twist;
    }

    /** World-local centre of the grip, relative to the feet. This is the
     * right shoulder/socket basis used by Gestures.anchor and the fist
     * position used by the carried jar. Nothing retained across frames. */
    void hand(float width,float height){
        double sy=Math.sin(turn),cy=Math.cos(turn),sx=Math.sin(lean),cx=Math.cos(lean);
        double sz=Math.sin(roll),cz=Math.cos(roll);
        double px=hipX-10*(cz*sy*sx-sz*cx)-5*cz*cy;
        double py=hipY-10*(sz*sy*sx+cz*cx)-5*sz*cy;
        double pz=hipZ-10*cy*sx+5*sy;
        double ay=10.6*Math.cos(rx)+.4*Math.sin(rx),az=10.6*Math.sin(rx)-.4*Math.cos(rx);
        double ax=-Math.cos(ry)+az*Math.sin(ry);
        x=(px+ax*Math.cos(rz)-ay*Math.sin(rz))*width/16;
        y=(24.016-py-ax*Math.sin(rz)-ay*Math.cos(rz))*height/16;
        z=(-pz-Math.sin(ry)-az*Math.cos(ry))*width/16;
    }
}
