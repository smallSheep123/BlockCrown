package cn.blockcrown.client;

import java.util.HashSet;

import static cn.blockcrown.client.HousePattern.*;
import static cn.blockcrown.sim.Motion.*;

/** Check the actual baked inputs, not screenshots or counts of strings in the sources. */
public final class HousePatternChecks {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Cut implements Needle {
        int n;
        long hash=1,garment=1;
        double top;
        boolean face;
        String label;
        @Override public void rot(int material,float x,float y,float z,float w,float h,float d,
                                  float rx,float ry,float rz){
            n++;
            check(material>=0&&material<36,label+" material");
            check(w>0&&h>0&&d>0&&2*(w+d)+1<=64&&h+d+1<=32,label+" swatch");
            hash=hash*31+material;
            for(float value:new float[]{x,y,z,w,h,d,rx,ry,rz}){
                check(Float.isFinite(value),label+" non-finite geometry");
                hash=hash*31+Float.floatToIntBits(value);
                if(!face)garment=garment*31+Float.floatToIntBits(value);
            }
            if(!face)return;
            // Same centred ZYX transform as Regalia.Shape, in model pixels.
            double cx=Math.cos(rx),cy=Math.cos(ry),cz=Math.cos(rz);
            double sx=Math.sin(rx),sy=Math.sin(ry),sz=Math.sin(rz);
            double height=(Math.abs(sz*cy)*w+Math.abs(sz*sy*sx+cz*cx)*h+Math.abs(sz*sy*cx-cz*sx)*d)/2;
            top=Math.max(top,24-y-h*.5+height);
            // Ray samples at every visible eye and lip texel. No hat,
            // curl or braid should occlude a speaker head-on.
            if(z>-1)return;
            for(int v=6;v<=13;v++)for(int u=2;u<=13;u++){
                if(v==10||v<10&&u>5&&u<10||v>10&&(u<5||u>10))continue;
                double px=(u-7.5)/2-x-w*.5,py=(v-15.5)/2-y-h*.5;
                double a=px*cz+py*sz,b=py*cz-px*sz;
                for(double depth=-4;depth>=-9;depth-=.07){
                    double pz=depth-z-d*.5,tx=a*cy-pz*sy,c=pz*cy+a*sy;
                    if(Math.abs(tx)>=w*.5||Math.abs(b*cx+c*sx)>=h*.5||Math.abs(c*cx-b*sx)>=d*.5)continue;
                    throw new AssertionError(label+" covers ("+u+","+v+")");
                }
            }
        }
    }
    private static int peak,farPeak;
    private static long cut(int id,int dress,boolean near,HashSet<Long> hair,HashSet<Long> garments){
        Cut mesh=new Cut();
        for(int part=0;part<PARTS;part++){
            int old=mesh.n;
            mesh.label=id+"/"+dress+"/"+part+"/"+near;
            mesh.face=part==HAIR||part==HEAD;
            HousePattern.cut(mesh,id,dress,part,near);
            if(near&&part==HAIR&&dress==WORK)check(hair.add(mesh.hash),mesh.label+" repeated haircut");
            if(part!=MANTLE&&(near||part!=HEAD))check(mesh.n>old,mesh.label+" absent layer");
            check(mesh.top<=16*headroom(id,dress)+.01,mesh.label+" top clipped "+mesh.top);
        }
        if(dress==ROAD){
            travelling(mesh,9,true);
            travelling(mesh,9,false);
        }
        if(near){
            // Leave out materials, head, hair, rings and wedding threads.
            // The clothing itself must still be cut differently for each role.
            check(garments.add(mesh.garment),mesh.label+" colour-only variant");
            if(dress==FEAST)redThread(mesh);
            else weddingBand(mesh); // Marriage may leave her at her original work.
            peak=Math.max(peak,mesh.n);
            check(mesh.n<=112,mesh.label+" near budget "+mesh.n);
        }else{
            farPeak=Math.max(farPeak,mesh.n);
            check(mesh.n<=18,mesh.label+" road budget "+mesh.n);
        }
        return mesh.hash;
    }

    private static float[] channels(HouseMotion p){
        return new float[]{p.rx,p.ry,p.rz,p.lx,p.ly,p.lz,p.left,p.right,p.nod,p.tilt,p.glance,p.turn,p.lean,
                           p.itemPitch,p.itemYaw,p.itemRoll,p.itemScale};
    }
    private static int samples;
    private static long motion(int id,int dress){
        long fingerprint=1;
        var p=new HouseMotion();
        for(int act:new int[]{CALM,GREET,WAVE,PONDER,COMFORT})for(float walk:new float[]{0,.125f,.8f}){
            float[] previous=null;
            for(int j=0;j<=200;j++){
                float t=j*.25f;
                p.sample(id,dress,act,t,140+t,walk);
                float[] a=channels(p);
                check(p.left>=0&&p.left<=1&&p.right>=0&&p.right<=1,"invalid blend");
                check(p.itemScale>.6&&p.itemScale<1.4,"prop scale");
                for(int k=0;k<a.length;k++){
                    check(Float.isFinite(a[k]),"pose");
                    if(previous!=null&&Math.abs(a[k]-previous[k])>.24)
                        throw new AssertionError("discontinuity "+id+"/"+dress+" act="+act+" time="+t+" channel="+k);
                    if(act==GREET&&walk==0&&k<12)fingerprint=31*fingerprint+Float.floatToIntBits(a[k]);
                }
                previous=a;samples++;
            }
        }
        return fingerprint;
    }
    public static void main(String[] args){
        float[] heights={.98f,1,.96f,1.04f,.97f,.95f,1.01f,.99f};
        int[] skin={0xcb946c,0xb27850,0xdba985,0xcf9a70,0xe6ba94,0xc08a62,0x8a5a3e,0xbe8051};
        int[] dye={0x5a3a28,0x312830,0xb48955,0x8e5a30,0xc39350,0x79432a,0x251e1b,0x2a211f};
        var outfits=new HashSet<Long>();var hair=new HashSet<Long>();var motions=new HashSet<Long>();
        var garments=new HashSet<Long>();var shared=new HouseMotion();
        for(int id=0;id<8;id++){
            check(height(id)==heights[id]&&width(id)>.9&&width(id)<1.1,"profile "+id);
            int[] pixels=VisagePaint.paintNamed(48+id,VisagePaint.REST);
            check((pixels[24*128+23]&0xffffff)==skin[id],"skin "+id);
            check(VisagePaint.hairOf(48+id)==dye[id],"hair dye "+id);
            for(int dress=WORK;dress<=HOME;dress++){
                check(outfits.add(cut(id,dress,true,hair,garments)),"duplicate outfit "+id+"/"+dress);
                cut(id,dress,false,hair,garments);
                long key=motion(id,dress);
                if(dress==WORK)check(motions.add(key),"repeated gesture "+id);
                shared.sample(3,WORK,GREET,13,52,0);
                shared.sample(id,dress,CALM,0,163,0);
                var alone=new HouseMotion();
                alone.sample(id,dress,CALM,0,163,0);
                check(java.util.Arrays.equals(channels(shared),channels(alone)),"previous weapon or stance leaked");
            }
        }
        System.out.printf("HOUSE_PATTERN_OK faces=8 cuts=%d outfits=%d gestures=%d samples=%d peak=%d far=%d garments=%d%n",
            hair.size(),outfits.size(),motions.size(),samples,peak,farPeak,garments.size());
    }
}
