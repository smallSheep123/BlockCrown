package cn.blockcrown.client;

import java.util.Random;

public final class CameraClearanceChecks {
    private static int checks;
    private static void ok(boolean b){
        if(!b)throw new AssertionError("rear view case "+checks);
        checks++;
    }
    private static boolean body(CameraClearance c,int id,double x,double z){
        return c.cut(id,false,2.14,x,-1.62,z,0,-.18,4);
    }
    public static void main(String[] args){
        CameraClearance c=new CameraClearance();
        c.begin();
        ok(body(c,1,0,.72));
        ok(!body(c,2,.70,.72));
        ok(c.cut(3,true,3.35,.9,-1.62,1,0,-.18,4));
        ok(!body(c,4,0,2));
        ok(!body(c,5,0,4.1));
        ok(!c.cut(6,false,2.14,0,-3,1,0,-.18,4));
        ok(c.cut(7,false,2.14,0,-3,.04,0,-4,0));
        ok(!c.cut(8,false,2.14,0,-4,.04,0,-4,0));
        ok(c.cut(9,false,2.14,0,.35,.1,0,4,.1));
        ok(!c.cut(10,true,3.35,0,0,0,0,0,.2));
        ok(!c.cut(11,true,3.35,0,-1.62,1.1,0,-.18,.9));
        ok(!c.cut(12,true,3.35,0,0,1.4,0,0,1.4));
        // The same crowd half blocked by a pillar. Release after stepping
        // out of the extra margin. Missed frames must forget the prior mask.
        c.begin();
        ok(body(c,1,.74,.72)); ok(!body(c,2,.74,.72));
        c.begin();ok(!body(c,1,.83,.72));
        c.begin();ok(!body(c,1,.74,.72));ok(body(c,2,.6,1));
        c.begin();c.begin();ok(!body(c,2,.75,1));
        c.reset();c.begin();
        for(int i=0;i<96;i++)ok(body(c,i,0,.8));
        c.reset();
        Random r=new Random(41131);
        for(int i=0;i<16000;i++){
            boolean horse=r.nextBoolean();
            double angle=r.nextDouble()*Math.PI*2,ax=Math.cos(angle),az=Math.sin(angle);
            double depth=r.nextDouble()*7-2.6,side=r.nextDouble()*4-2;
            double X=depth*ax-side*az,Z=depth*az+side*ax;
            double err=depth<0?-depth:Math.max(0,depth-1.22);
            boolean actual=c.cut(i,horse,horse?3.35:2.14,X,-1.62,Z,4*ax,0,4*az);
            ok(actual==(Math.hypot(side,err)<=(horse?1.04:.64)));
            c.begin();
        }
        System.out.println("CAMERA_CLEARANCE_OK "+checks);
    }
}
