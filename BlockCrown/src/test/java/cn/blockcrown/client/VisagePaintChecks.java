package cn.blockcrown.client;

import cn.blockcrown.sim.Visage;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static cn.blockcrown.client.VisagePaint.*;

/** Offline checks on actual ARGB output, without requiring a renderer or frozen art hashes. */
public final class VisagePaintChecks {
    private static final int[] POSES={REST,BLINK,SPEAK,VOWEL,FIGHT,HURT,GRIN,SAD,QUESTION,SURPRISE,
                                     CONCERN,SOFT_REPLY,ASK,SMILE};
    private static final int ADMIRAL=-1-10; // Leather patch permanently covers one eye.
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static int[] render(int code,int pose){
        return code<0?paintNamed(-1-code,pose):paint(code,pose);
    }
    private static int[] front(int[] image){
        int[] face=new int[16*16];
        for(int y=0;y<16;y++)System.arraycopy(image,(16+y)*SIZE+16,face,16*y,16);
        return face;
    }
    private static int luma(int c){return (299*(c>>16&255)+587*(c>>8&255)+114*(c&255))/1000;}
    private static int contrast(int[] face,int x,int y,int width,int height){
        int lo=255,hi=0;
        for(int j=y;j<y+height;j++)for(int i=x;i<x+width;i++){
            int lum=luma(face[16*j+i]);
            lo=Math.min(lo,lum);hi=Math.max(hi,lum);
        }
        return hi-lo;
    }
    private static int changes(int[] a,int[] b,int x,int y,int width,int height){
        int n=0;
        for(int j=y;j<y+height;j++)for(int i=x;i<x+width;i++)
            if(a[16*j+i]!=b[16*j+i])n++;
        return n;
    }
    private static void pixels(int[] image,int[] rest,String label){
        check(image.length==SIZE*SIZE,label+" texture size");
        for(int i=0;i<image.length;i++){
            int u=i%SIZE,v=i/SIZE;
            if(u>=16&&u<32&&v>=16&&v<32){
                if((image[i]>>>24)!=255)throw new AssertionError(label+" hole in face "+u+","+v);
            }else if(image[i]!=rest[i])throw new AssertionError(label+" pose changed other UVs "+u+","+v);
        }
        // Mirrored left/right arm bases. Check the union of slim and classic end caps.
        if(image==rest)for(int start:new int[]{32*SIZE+80,96*SIZE+64}){
            int palm=image[start+17];
            check(palm!=image[start+10],label+" palm matches sleeve");
            for(int y=0;y<8;y++)for(int x=14;x<24;x++)
                check(image[start+y*SIZE+x]==palm,label+" palm UV "+x+","+y);
        }
        // The head, tunic and both hands share this image. Unused head overlay stays clear.
        check((image[24*SIZE+56]>>>24)==255&&(image[48*SIZE+48]>>>24)==255&&
              (image[60*SIZE+92]>>>24)==255&&(image[124*SIZE+76]>>>24)==255&&
              (image[24*SIZE+88]>>>24)==0,label+" skin UVs");
    }
    private static int eyeLight(int[] face,int x){
        int peak=0;
        for(int y=7;y<=9;y++)for(int i=x;i<x+4;i++)peak=Math.max(peak,luma(face[16*y+i]));
        return peak;
    }
    private static void expression(int code,int pose,int[][] faces,String label){
        int[] face=faces[pose],rest=faces[REST];
        for(int x:new int[]{2,10}){
            if(code==ADMIRAL&&x==2){
                check(changes(face,rest,x,7,4,3)==0,label+" missing eyepatch");
            }else if(pose==BLINK||pose==HURT){
                check(changes(face,rest,x,7,4,3)>=3&&eyeLight(rest,x)>eyeLight(face,x),label+" eye stayed open at "+x);
            }else{
                // A narrow gaze still has adjacent light and dark shapes on each visible side.
                check(contrast(face,x,7,4,3)>=70&&eyeLight(face,x)>eyeLight(faces[BLINK],x),label+" indistinct eye at "+x);
            }
        }
        check(contrast(face,6,12,4,2)>=16,label+" mouth lost in skin or beard");
    }
    private static void portrait(int code,String who,Map<IntBuffer,String> portraits){
        int[][] frames=new int[POSES.length][];
        int[][] faces=new int[POSES.length][];
        for(int pose:POSES){
            frames[pose]=render(code,pose);
            faces[pose]=front(frames[pose]);
        }
        for(int pose:POSES){
            String label=who+" pose "+pose;
            int[] image=frames[pose];
            pixels(image,frames[REST],label);
            check(Arrays.equals(image,render(code,pose)),label+" unstable pixels");
            expression(code,pose,faces,label);
            // Compare all 256 front texels, independent of costume or the rest of the head.
            String other=portraits.putIfAbsent(IntBuffer.wrap(faces[pose]),label);
            check(other==null,label+" duplicates "+other);
        }
        if(code>0)check(Arrays.equals(frames[REST],paint(code))&&Arrays.equals(frames[REST],paint(code,false))&&
                        Arrays.equals(frames[BLINK],paint(code,true)),who+" legacy pose");
        check(changes(faces[BLINK],faces[REST],4,11,8,4)==0,who+" blink moved mouth");
        check(changes(faces[SAD],faces[CONCERN],1,9,14,2)>0,who+" concern copied tears");
        check(changes(faces[CONCERN],faces[REST],1,7,14,4)==0,who+" listener shed tears");
        for(int pose:new int[]{SPEAK,VOWEL,FIGHT,HURT,GRIN,SURPRISE,SOFT_REPLY,ASK})
            check(changes(faces[pose],faces[REST],4,11,8,4)>=3,who+" missing mouth pose "+pose);
        for(int[] pair:new int[][]{{SPEAK,VOWEL},{CONCERN,SOFT_REPLY},{QUESTION,ASK},{SOFT_REPLY,ASK}}){
            int a=pair[0],b=pair[1];
            check(changes(faces[a],faces[b],5,11,6,4)>=3,who+" indistinct mouth "+a+" -> "+b);
        }
        check(changes(faces[CONCERN],faces[QUESTION],1,4,14,3)>0,who+" identical listening brows");
        check(changes(faces[CONCERN],faces[SOFT_REPLY],1,7,14,4)==0&&
              changes(faces[QUESTION],faces[ASK],1,7,14,4)==0,who+" changed gaze during reply");
    }
    private static int concernVariants(){
        int count=0;
        for(int eye=0;eye<16;eye++)for(int brow=0;brow<8;brow++)
            for(int beard=0;beard<8;beard++)for(int shape=0;shape<8;shape++){
                // Cycle the remaining features through real colour, fringe and scar combinations.
                int code=Visage.preset((eye+3*brow+5*beard+7*shape)%Visage.PRESETS);
                code=Visage.set(Visage.set(code,Visage.EYE,eye),Visage.BROW,brow);
                code=Visage.set(Visage.set(code,Visage.BEARD,beard),Visage.FACE,shape);
                int[] rest=front(paint(code,REST)),concern=front(paint(code,CONCERN));
                // A one-pixel speck or a near-invisible tint alone must not pass as an expression.
                int visible=0;
                for(int y=4;y<=14;y++)for(int x=1;x<=14;x++){
                    int i=16*y+x;
                    if(Math.abs(luma(rest[i])-luma(concern[i]))>=12)visible++;
                }
                check(visible>=2,"REST/CONCERN indistinct: eye="+eye+" brow="+brow+" beard="+beard+" face="+shape+" code="+code);
                count++;
            }
        return count;
    }
    // The eyelids have to survive all eight complexions AND irises. The eyelight
    // may be just one texel in a narrow eye, but it must remain visible at rest,
    // in a fight and in tears. Check the two inner corners as well as the centres.
    private static int irisVariants(){
        int count=0;
        for(int tone=0;tone<8;tone++){
            var lids=new HashSet<IntBuffer>();
            for(int eye=0;eye<16;eye++){
                var colours=new HashSet<IntBuffer>();
                for(int iris=0;iris<8;iris++){
                    int code=Visage.set(1,Visage.HAIR,3);
                    code=Visage.set(Visage.set(Visage.set(code,Visage.SKIN,tone),Visage.EYE,eye),Visage.IRIS,iris);
                    String label="skin "+tone+" eye "+eye+" iris "+iris;
                    int[] rest=front(paint(code)),blink=front(paint(code,BLINK)),wide=front(paint(code,SURPRISE));
                    var patch=IntBuffer.wrap(rest,6*16,4*16);
                    check(colours.add(patch),label+" absent iris");
                    if(iris==0)check(lids.add(patch),label+" duplicate lid");
                    for(int[] f:new int[][]{rest,front(paint(code,FIGHT)),front(paint(code,SAD)),wide}){
                        for(int x:new int[]{2,10}){
                            check(contrast(f,x,7,4,3)>=70&&eyeLight(f,x)>eyeLight(blink,x),label+" indistinct "+x);
                        }
                    }
                    for(int x:new int[]{2,10}){
                        int i=7*16+x;
                        check(wide[i+1]==wide[i+2]&&wide[i]==wide[i+3]&&luma(wide[i])-luma(wide[i+1])>100,label+" gaze shifted");
                        // A one-row iris must stay centred, even on the darkest skin.
                        if(eye==1||eye==8||eye==13){
                            int j=9*16+x;
                            int c=rest[j+1],base=skin(code);
                            int r=(c>>16&255)-(base>>16&255),g=(c>>8&255)-(base>>8&255),b=(c&255)-(base&255);
                            check(r*r+g*g+b*b>=1200,label+" pupil merges into skin "+x);
                            check(rest[j+1]==rest[j+2]&&rest[j]==rest[j+3]&&
                                luma(rest[j])-luma(rest[j+1])>=70,label+" narrow gaze shifted "+x);
                            if(eye==8)check(luma(rest[j])<luma(wide[i]),label+" eye corners too bright");
                        }
                        int bright=0,peak=eyeLight(rest,x);
                        for(int y=7;y<=9;y++)for(int j=x;j<x+4;j++)
                            if(luma(rest[16*y+j])==peak)bright++;
                        check(bright>0&&bright<=4,label+" sclera swamped the eye");
                    }
                    count++;
                }
            }
        }
        return count;
    }
    private static void colours(){
        var skins=new HashSet<Integer>();var dyes=new HashSet<Integer>();var irises=new HashSet<IntBuffer>();
        for(int value=0;value<8;value++){
            int code=Visage.set(1,Visage.HAIR,3);
            code=Visage.set(Visage.set(code,Visage.SKIN,value),Visage.DYE,value);
            int[] face=front(paint(code));
            int base=skin(code),locks=hair(code);
            check(skins.add(base)&&dyes.add(locks)&&(base>>>16)>(base&255),"palette "+value);
            check(Arrays.stream(face).anyMatch(c->c==(0xff000000|base))&&
                  Arrays.stream(face).anyMatch(c->c==(0xff000000|locks)),"skin or hair mismatch "+value);
            int[] eyes=front(paint(Visage.set(1,Visage.IRIS,value)));
            check(irises.add(IntBuffer.wrap(eyes,7*16,3*16)),"missing iris colour "+value);
        }
    }
    public static void main(String[] args){
        check(SIZE==128&&Visage.PRESETS==32,"skin format");
        for(int i=0;i<POSES.length;i++)check(POSES[i]==i,"pose id "+i);
        var codes=new HashSet<Integer>();var portraits=new HashMap<IntBuffer,String>();
        for(int i=0;i<Visage.PRESETS;i++){
            int code=Visage.preset(i);
            codes.add(code);
            portrait(code,"preset "+i,portraits);
        }
        for(int id=8;id<=31;id++){
            codes.add(-1-id);
            portrait(-1-id,"named "+id,portraits);
        }
        for(int id=32;id<48;id++){
            check(!household(id),"auxiliary profile collision "+id);
            try{paintNamed(id,REST);throw new AssertionError("unused id accepted "+id);}
            catch(IllegalArgumentException expected){/* no profile at a clock-only id */}
        }
        for(int id=48;id<56;id++){
            check(household(id),"missing family "+id);
            codes.add(-1-id);
            portrait(-1-id,"family "+id,portraits);
        }
        check(!household(56)&&codes.size()==64&&portraits.size()==64*POSES.length,"missing portrait");
        int variants=concernVariants();
        // Catch 32-bit shifts discarding upper appearance bits and collisions with negative names.
        for(int code:new int[]{1,0x10000001,0x20000001,0x30000001,0x3ffffff7,0x3fffffff})codes.add(code);
        var keys=new HashSet<Long>();
        for(int code:codes)for(int pose:POSES)
            check(keys.add(cacheKey(code,pose)),"cache collision "+code+"/"+pose);
        colours();
        int irises=irisVariants();
        for(int code:codes)for(int pose:POSES)
            check(keys.remove(cacheKey(code,pose)),"unstable cache key "+code+"/"+pose);
        System.out.printf("VISAGE_PAINT_OK presets=32 named=32 household=8 poses=%d frames=%d keys=%d palettes=3x8 unique=%d concern=%d eyes=%d%n",
                POSES.length,64*POSES.length,codes.size()*POSES.length,portraits.size(),variants,irises);
    }
}
