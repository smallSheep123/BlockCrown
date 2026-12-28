import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;

/**
 * Original walnut and beech wheels for the eight sectors of the Emotecraft
 * modern 512px UI atlas. Both the idle ring and the eight hover sprites are
 * generated from analytic geometry. No other texture is read or repacked.
 * java EmoteWheel <dark.png> [light.png]
 */
public final class EmoteWheel {
    private static final double TURN=Math.PI/4;
    private static final int EDGE=0xff211610, DARK=0xff392418;
    private static final int[] COPPER={0x73442b,0xb07943,0xe4b96c,0xeacca0,0xad7442,0x714229};
    private static final int[] AGED={0x553420,0x946033,0xd5a153,0xeccc89,0x9e6c3c,0x553420};
    private static int clamp(double c){return Math.max(0,Math.min(255,(int)Math.round(c)));}
    private static int tint(int rgb,double light){
        return 0xff000000|clamp((rgb>>16&255)+light)<<16|clamp((rgb>>8&255)+light*.86)<<8|clamp((rgb&255)+light*.66);
    }
    private static int grain(int x,int y){
        int n=(x*32192+y*67417)^0x416fd;
        n^=n>>>15;n*=0x7feb352d;n^=n>>>13;
        return (n&7)-4;
    }
    private static int quadrant(double x,double y){
        return (int)Math.floor((Math.atan2(x,y)+TURN*.5)/TURN)&7;
    }
    // The light wheel writes black captions into the same sectors as the icons.
    // Keep a quiet, pale face on each stave and put the deep shadows in the joins.
    private static int beech(double u,double v,double r,double radial,int index,
                             boolean lit,double light,int noise){
        double bevel=light*15+noise*.7+(lit?21:0);
        if(r>=126.65||r<44.85)return EDGE;
        if(r>=121.65||r<49.05){
            if(radial<.85)return EDGE;
            int band=(int)(r>=121.65?r-121.65:49.05-r);
            return tint(AGED[band],bevel);
        }
        if(radial<.92||r>120.55||r<50.3)return EDGE;
        if(radial<1.88)return tint(lit?0xffd57a:0x946135,bevel);
        if(radial<3.05)return tint(lit?0x85431c:0x56351f,bevel*.55);

        // Icons are centred at 36% of the diameter, captions at 40%. Split
        // the two lateral pins to keep four-character captions clear of brass.
        boolean sides=(index&3)==2;
        double pin=sides?Math.abs(Math.abs(u)-12):Math.abs(u);
        double boss=pin+Math.abs(v-(sides?116:117));
        if(boss<4.25){
            if(boss>3.25)return EDGE;
            if(boss>1.7)return tint(lit?0xffdf76:0xd4a556,bevel);
            return tint(lit?0xfff9cf:(index&1)==0?0x8c3021:0x215256,light*10);
        }
        if((pin<1.05&&v>111)||(Math.abs(u)<1.05&&v<55))return tint(lit?0xffe495:0x865127,bevel);
        boolean margin=(sides&&Math.abs(u)<7)||((index&1)==1&&Math.abs(u)>7&&r<119);
        if((!margin&&r>117.1&&r<118.6)||(r<53.8&&r>52.4)){
            boolean stitch=((int)Math.floor((Math.atan2(u,v)+TURN/2)*r+1)%5)<3;
            if(stitch)return tint(lit?0xfcd16d:0x88542c,bevel*.48);
        }
        if(lit){
            if(r<55.2||(r>115.55&&!margin)||radial<4.8)return tint(0xc66a21,light*12);
            if(r<56.9||(r>114.0&&!margin)||radial<6.3)return tint(0xfff6be,light*8);
        }
        // Quartersawn beech with thin rays running across the long growth lines.
        double board=v+.92*Math.sin(u*.115+v*.08)+1.16*Math.sin(v*.47+u*.043);
        double figure=3.6*Math.sin(board*.76)+1.7*Math.sin(board*2.17)+noise*.65;
        double ray=u*.66+Math.sin(v*.09)*1.6;
        if(Math.sin(ray)>.84&&Math.cos(v*.27+u*.86)>.64)figure-=7;
        double edge=Math.min(1,Math.min(Math.min(r-50,121-r)/9,(radial-3)/6));
        int ground=lit?0xffdc83:(index&1)==0?0xdcc298:0xcfb184;
        return tint(ground,figure+(lit?5:8)*light+22*(edge-1));
    }
    private static int pixel(double x,double y,int index,boolean lit,boolean pale){
        double r=Math.hypot(x,y);
        if(r>=128)return 0;
        if(r<43.5){
            // The page number stays white in both modes, unlike the gesture captions.
            if(r<10)return r>=9?EDGE:r>8?0xffbb8847:r>7?0xff513621:0xf5251914;
            if(Math.abs(y)<=6.5&&Math.abs(x)<37)return Math.abs(y)>5.5?0xff815833:0xc5201511;
            return 0;
        }
        double theta=TURN*index,cs=Math.cos(theta),sn=Math.sin(theta);
        double u=x*cs-y*sn,v=x*sn+y*cs;
        double radial=v*Math.sin(TURN/2)-Math.abs(u)*Math.cos(TURN/2);
        double light=-.36*x/r-.82*y/r;
        double slope=(-x*.34-y*.93)/r;
        int noise=grain((int)(x+128),(int)(y+128));
        if(pale)return beech(u,v,r,radial,index,lit,light,noise);
        double brass=light*20+noise+(lit?36:0);
        if(r>=127||r<44.5)return EDGE;
        if(r>=122||r<48.5){
            int q=(int)(r>=122?r-122:48.5-r);
            int color=COPPER[Math.max(0,Math.min(COPPER.length-1,q))];
            if(radial<.76)return DARK;
            return tint(color,brass+(r>=122?-1:1)*slope*4);
        }
        if(radial<.72||r>121.15||r<49.6)return EDGE;
        if(radial<1.72)return tint(lit?0xffde8b:0x976436,brass*.76);
        if(radial<2.72)return tint(lit?0xd78639:0x563824,brass*.61);
        // Rays, small nails and square-cut enamel in the brass collar.
        double boss=Math.abs(u)+Math.abs(v-117.0);
        if(boss<4.0){
            if(boss>3.1)return EDGE;
            if(boss>1.5)return tint(0xd6a661,brass);
            return tint(lit?0xfff4b8:index%2==0?0xb7492b:0x355e55,light*15);
        }
        if(Math.abs(u)<1.05&&(v>110||v<54))return tint(lit?0xffde81:0xb07c44,brass);
        if(r>117.6&&r<119.1||r<52.4&&r>51.2){
            boolean stitch=((int)Math.floor((Math.atan2(u,v)+TURN/2)*r+1)%5)<3;
            if(stitch)return tint(lit?0xffe29a:0xa77d4b,brass*.63);
        }
        if(lit&&(r<54.8||r>115.3||radial<4.2))return tint(0xe2ad5c,brass*.48);
        // Very low contrast quartersawn grain, to give the icons a quiet ground.
        double board=v+.84*Math.sin(u*.1+v*.14)+1.2*Math.sin(v*.58+u*.022);
        double texture=Math.sin(board*.89)*2+Math.sin(board*2.81)*1.3+noise*.54;
        double shade=Math.min(1,Math.min((r-49)/10,(122-r)/12));
        double edge=Math.min(1,radial/7);
        int ground=lit?0x8c4729:(index&1)==0?0x422c20:0x37251c;
        return tint(ground,texture+(lit?7:4)*light+15*(shade*edge-1));
    }
    private static void write(Path file,boolean pale)throws Exception{
        BufferedImage atlas=new BufferedImage(512,512,BufferedImage.TYPE_INT_ARGB);
        // Hover UV and size are the external widget's interface. Four square
        // corner clips, two horizontal halves and two vertical halves.
        int[] offsetX={0,256,256,256,0,256,256,256};
        int[] offsetY={256,256,0,256,256,256,0,256};
        int[] counts=new int[8];
        for(int j=0;j<256;j++)for(int i=0;i<256;i++){
            double x=i-127.5,y=j-127.5;
            int id=quadrant(x,y);
            atlas.setRGB(i,j,pixel(x,y,id,false,pale));
            if(Math.hypot(x,y)<43.5||Math.hypot(x,y)>=128)continue;
            int u=i+offsetX[id],v=j+offsetY[id];
            if(atlas.getRGB(u,v)!=0)throw new AssertionError("Overlapping selection");
            atlas.setRGB(u,v,pixel(x,y,id,true,pale));counts[id]++;
        }
        // Integer rasterization repeats after a quarter turn. Diagonal cells
        // can differ by a few pixels from vertical cells at the same radius.
        for(int i=0;i<8;i++)if(counts[i]!=counts[i%2]||counts[i]<5650||counts[i]>5750)
            throw new AssertionError(Arrays.toString(counts));
        Files.createDirectories(file.getParent());
        if(!ImageIO.write(atlas,"png",file.toFile()))throw new IllegalStateException();
        System.out.println("Eight brass sectors "+Arrays.toString(counts)+" / "+Files.size(file)+" bytes");
    }
    public static void main(String[] args)throws Exception{
        if(args.length<1||args.length>2)throw new IllegalArgumentException("EmoteWheel <dark.png> [light.png]");
        Path dark=Path.of(args[0]).toAbsolutePath().normalize();
        Path light=args.length>1?Path.of(args[1]).toAbsolutePath().normalize():null;
        if(dark.equals(light))throw new IllegalArgumentException("Use distinct wheel outputs");
        write(dark,false);
        if(light!=null)write(light,true);
    }
}
