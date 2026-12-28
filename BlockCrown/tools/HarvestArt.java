import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Random;

/** Paint the tiny, unlit cutout sheets for the field crops, with a stable seed per sheet. */
public final class HarvestArt {
    private static final Path OUT=Path.of("src/main/resources/assets/blockcrown/textures/block");
    static BufferedImage sheet;
    // MC 1.20.1 picks its transparent-pixel reducer for the entire sprite
    // when even one texel is zero-alpha. Keep gaps below the mipped cutout
    // threshold (128) but carry nearby paint into the RGB of distant mips.
    private static void matte(BufferedImage image){
        int w=image.getWidth(),h=image.getHeight();
        int[] paint=image.getRGB(0,0,w,h,null,0,w);
        for(int i=0;i<paint.length;i++)if((paint[i]>>>24)==0){
            int best=Integer.MAX_VALUE,source=-1;
            for(int j=0;j<paint.length;j++)if((paint[j]>>>24)==255){
                int dx=i%w-j%w,dy=i/w-j/w,distance=dx*dx+dy*dy;
                if(distance<best){best=distance;source=j;}
            }
            if(source<0)throw new IllegalStateException("Empty crop sheet");
            image.setRGB(i%w,i/w,0x01000000|(paint[source]&0xffffff));
        }
    }
    static void dab(int x,int y,int color){
        if(x>=0&&x<32&&y>=0&&y<32)sheet.setRGB(x,31-y,color|0xff000000);
    }
    static void paint(boolean blue,int form)throws Exception{
        Random dice=new Random(117L+form*103+(blue?11:0));
        sheet=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        int[] stems=blue?new int[]{0x394723,0x4e5e30,0x5e773e,0x86a951,0xb4bd65}:
            new int[]{0x61411f,0x765423,0x997236,0xb88c41,0xd8af51};
        int count=blue?11:14;
        for(int i=0;i<count;i++){
            int x=dice.nextInt(32),slope=dice.nextBoolean()?1:-1;
            int lean=dice.nextInt(3)+4;
            int h=(blue?12:14)+dice.nextInt(i<count/2?9:7)-(i>=count/2?3:0);
            for(int j=0;j<=h;j++){
                int tx=x+slope*(j/lean);
                int tone=Math.min(3,(j+dice.nextInt(6))/6);
                dab(tx,j,stems[tone]);
                if(j%5==0){
                    int side=dice.nextBoolean()?1:-1;
                    for(int k=1;k<=4;k++){
                        dab(tx+k*side,j+(k+1)/2,stems[tone+1]);
                        if(k<3)dab(tx+k*side,j+k/2,stems[tone]);
                    }
                }
            }
            int tx=x+slope*(h/lean);
            if(blue){
                for(int t=0;t<2;t++){
                    int u=tx+t*slope*3,v=h+1-t*3;
                    dab(u-1,v,0x615399);dab(u+1,v,0x8072b0);dab(u,v+1,0xb7b6dc);
                    dab(u,v-1,0x534589);dab(u,v,0xffdc88);
                }
            }else{
                int tint=dice.nextInt(3);
                int[] husk={0x91632b,0xb37930,0xd6963f,0xe3ae53,0xf1c96b,0xffe29c};
                for(int k=0;k<7;k++){
                    int a=tx+slope*(k/4);
                    dab(a,h+k,husk[Math.min(4,tint+k/2+1)]);
                    if(k<6)dab(a+(k%2==0?-1:1),h+k,husk[tint+(k%2==0?1:3)]);
                }
                dab(tx+slope*2,h+7,0xecc364);
                dab(tx+slope*3,h+8,0xf0d789);
            }
        }
        matte(sheet);
        ImageIO.write(sheet,"PNG",OUT.resolve((blue?"flax":"barley")+form+".png").toFile());
    }
    public static void main(String[] args)throws Exception{
        Files.createDirectories(OUT);
        for(int f=0;f<2;f++){paint(false,f);paint(true,f);}
    }
}
