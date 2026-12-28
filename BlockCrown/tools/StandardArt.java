import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * The gate workshops. A single cartoon for a hanging of five widths and
 * twelve courses. The two outer courses end early, leaving a stepped point.
 * Each charge was drawn here for legibility from the other side of a field.
 */
public final class StandardArt {
    static final int[] FIELD={0x9b382e,0x2e706d,0x526d41,0x674260,0x6284a0,
            0x344e79,0xbd7135,0x67432d,0xd1a342,0x754622};
    static final int[] PLAIN={0xac362e,0x237376,0x607b37,0x664174,0x6399ba,
            0x37518b,0xcc7134,0x704a33,0xe0ac3e,0x824c25};
    private static final int FLAX=0xe6d5aa,GOLD=0xd5a94e,IVORY=0xe5dbc3,
            INK=0x37251e,DUSK=0x293847,WOOD=0x4c3226,OXIDE=0x873722;
    private final int nation;
    private final int scale;
    private final int field,charge,inlay;
    private final BufferedImage pattern;
    private final Graphics2D g;
    private StandardArt(int index,int pixels){
        nation=index;scale=pixels;
        field=(scale==16?PLAIN:FIELD)[index];
        charge=switch(nation){
            case 0,3->GOLD;case 6,8->INK;case 7->0xe1a96c;case 9->0xf6bc4d;default->IVORY;
        };
        inlay=switch(nation){
            case 4->DUSK;case 6,8->FLAX;case 0,3,7,9->0xf2d891;default->GOLD;
        };
        pattern=new BufferedImage(5*scale,12*scale,BufferedImage.TYPE_INT_RGB);
        g=pattern.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
        g.scale(pixels/32.,pixels/32.);
    }
    private void fill(int c,int... xy){
        Polygon q=new Polygon();
        for(int i=0;i<xy.length;i+=2)q.addPoint(xy[i],xy[i+1]);
        g.setColor(new Color(c));g.fill(q);
    }
    private void ring(int c,int x,int y,int radius){
        g.setColor(new Color(c));g.fillOval(x-radius,y-radius,2*radius,2*radius);
    }
    private void line(int c,float weight,int... xy){
        g.setColor(new Color(c));
        g.setStroke(new BasicStroke(weight,BasicStroke.CAP_SQUARE,BasicStroke.JOIN_BEVEL));
        for(int i=2;i<xy.length;i+=2)g.drawLine(xy[i-2],xy[i-1],xy[i],xy[i+1]);
    }
    private void gem(int c,int x,int y,int r,int tall){fill(c,x-r,y,x,y-tall,x+r,y,x,y+tall);}
    private void mirrored(Runnable paint){
        paint.run();var initial=g.getTransform();
        g.translate(160,0);g.scale(-1,1);paint.run();g.setTransform(initial);
    }
    // Red Ridge. A hollow socket, a wing-shaped cross guard and a steel point.
    private void pike(){
        gem(charge,80,122,34,51);
        fill(inlay,80,83,80,157,55,123);
        gem(field,80,123,11,22);
        fill(charge,71,157,89,157,86,231,80,251,74,231);
        fill(inlay,75,164,79,168,79,236,75,225);
        mirrored(()->{
            fill(charge,82,168,61,167,37,157,23,162,30,180,34,171,57,183,82,183);
            line(inlay,3,33,161,58,172,72,173);
            gem(inlay,42,117,5,9);
        });
        gem(field,80,176,6,6);
        line(field,3,72,208,87,202);line(field,3,72,216,87,210);
        gem(charge,80,263,5,7);
    }
    // River Oath. A forked stream held by a pair of interlocking arms.
    private void river(){
        mirrored(()->{
            fill(charge,24,92,44,104,50,136,80,159,80,179,37,146,31,115);
            fill(charge,31,169,51,177,80,206,80,229,36,188);
            fill(inlay,39,202,56,219,80,230,80,243,55,232);
            gem(field,42,135,3,6);gem(inlay,55,153,4,4);
            line(charge,5,24,254,41,249,60,254,79,249);
        });
        fill(charge,73,110,87,110,85,207,80,227,75,207);
        gem(inlay,80,103,16,27);
        gem(field,80,105,6,11);
        ring(inlay,80,169,11);ring(field,80,169,6);
    }
    // Silver Fir. Three broken boughs, pale needles and a pair of roots.
    private void fir(){
        fill(charge,80,73,114,131,95,127,126,170,103,164,136,213,
             89,198,88,229,106,243,84,239,80,252,76,239,54,243,72,229,
             71,198,24,213,57,164,34,170,65,127,46,131);
        mirrored(()->{
            fill(field,52,166,75,145,75,155);
            fill(field,38,207,74,180,74,190);
            fill(field,58,128,76,111,76,119);
            gem(inlay,42,111,4,8);gem(inlay,29,145,3,5);
        });
        gem(inlay,80,165,7,20);gem(field,80,165,3,9);
    }
    // Gloaming Forge. Two smith's hammers crossed over a riveted anvil.
    private void forge(){
        mirrored(()->{
            fill(charge,26,115,55,85,72,100,40,131);
            fill(inlay,25,114,54,82,59,87,30,120);
            fill(charge,48,120,57,110,128,183,120,194);
            fill(inlay,24,117,33,125,26,133,18,124);
            gem(charge,43,170,5,7);
        });
        gem(field,80,143,13,13);gem(inlay,80,143,8,9);
        fill(charge,30,194,126,194,121,210,99,213,93,230,107,239,107,246,
             53,246,53,239,67,230,61,214,44,208);
        line(inlay,5,31,194,126,194);
        gem(field,80,216,8,10);gem(inlay,80,216,4,5);
    }
    // Frost Gate. The dark underlay keeps the pale ice needles clear against blue.
    private void frost(){
        for(int layer=0;layer<2;layer++){
            int w=layer==0?13:7,c=layer==0?DUSK:charge;
            var initial=g.getTransform();
            for(int i=0;i<6;i++){
                line(c,w,80,166,80,104);
                line(c,w,65,115,80,130,95,115);
                line(c,w-2,70,137,80,148,90,137);
                g.rotate(Math.PI/3,80,166);
            }
            g.setTransform(initial);
        }
        ring(DUSK,80,166,17);ring(IVORY,80,166,12);gem(DUSK,80,166,7,9);
        gem(DUSK,80,82,6,12);gem(DUSK,80,250,6,12);
        gem(IVORY,80,82,3,6);gem(IVORY,80,250,3,6);
    }
    // Bay League. Open sails, a high prow and a foam line below the keel.
    private void sails(){
        line(charge,7,76,92,76,205);
        fill(inlay,78,87,120,80,108,90,119,99,78,100);
        fill(charge,67,107,67,185,23,187,28,163,44,137);
        fill(inlay,85,106,118,136,136,178,104,173,85,181);
        fill(field,47,151,58,137,42,176,33,178);
        fill(field,95,120,111,142,116,161);
        fill(charge,16,194,48,199,112,196,142,181,130,205,111,222,49,222,29,213);
        line(field,4,39,207,107,208,125,200);
        for(int x:new int[]{56,76,96})ring(field,x,215,3);
        line(charge,6,34,238,48,231,64,238,80,231,96,238,112,231,126,238);
        line(inlay,4,59,250,76,245,93,250);
    }
    private void sun(){
        var initial=g.getTransform();
        for(int i=0;i<12;i++){
            fill(charge,70,124,80,i%2==0?96:107,90,124,80,121);
            g.rotate(Math.PI/6,80,164);
        }
        g.setTransform(initial);
        ring(charge,80,164,40);ring(inlay,80,164,32);
        ring(charge,80,164,22);gem(field,80,164,9,16);
        gem(charge,80,77,6,11);gem(charge,80,251,6,11);
    }
    private void antlers(){
        mirrored(()->{
            fill(charge,79,186,53,166,49,136,39,120,42,152,30,139,
                 31,110,27,93,23,105,20,144,32,165,57,182,72,199);
            fill(charge,62,165,68,121,58,132,54,166);
            fill(charge,28,130,16,114,18,137,29,144);
            fill(inlay,80,192,58,177,65,214,80,240);
            gem(field,70,203,4,7);
        });
        gem(charge,80,119,10,18);gem(field,80,119,4,8);
        gem(field,80,224,4,5);
        line(inlay,4,72,247,80,253,88,247);
    }
    private void wheat(){
        line(charge,8,80,98,80,245);
        gem(charge,80,91,12,26);gem(inlay,80,90,3,12);
        for(int j=0;j<3;j++){
            int d=33*j;
            mirrored(()->{
                fill(charge,37,101+d,59,109+d,72,126+d,72,139+d,53,131+d,42,116+d);
                line(inlay,3,49,112+d,63,125+d);
            });
        }
        mirrored(()->fill(charge,79,230,55,216,28,183,37,211,62,234,79,242));
        gem(inlay,80,222,9,13);gem(charge,80,222,4,6);
        gem(charge,80,254,7,7);
    }
    // Amber Gate. The split battlement on the map shield, stitched large
    // enough to show the open arch and the break through the middle tower.
    private void gate(){
        int wall=mix(charge,field,38);
        fill(INK,25,108,48,108,48,131,65,131,65,99,95,99,95,131,112,131,112,108,135,108,
            129,210,96,234,96,188,80,176,64,188,64,234,31,210);
        fill(charge,30,113,44,113,44,136,70,136,70,104,90,104,90,136,116,136,116,113,130,113,
            124,208,101,224,101,185,80,169,59,185,59,224,36,208);
        mirrored(()->{
            fill(wall,34,157,63,157,60,168,52,176,52,205,39,201);
            line(inlay,3,32,114,43,114,43,137,69,137,69,105,80,105);
            line(INK,4,45,178,45,188);
            line(inlay,3,63,175,80,162);
        });
        line(INK,9,123,83,73,151,91,159,40,229);
        line(field,4,124,81,77,149,96,158,44,228);
    }
    private void mount(){
        g.setColor(new Color(field));g.fillRect(0,0,160,384);
        // An outer band follows the five-width stepped cut, even on the reverse.
        int tape=mix(field,charge,74);
        int selvage=mix(field,INK,43);
        mirrored(()->{
            line(selvage,12,5,4,5,314,37,314,37,346,69,346,69,378,79,378);
            line(tape,5,9,10,9,310,41,310,41,342,73,342,73,374,80,374);
            line(tape,2,15,17,15,304,47,304,47,336,79,336);
            for(int y=57;y<300;y+=51){
                gem(tape,9,y,6,9);
                gem(field,9,y,3,4);
            }
            line(charge,4,8,18,57,18,80,35);
            line(tape,3,16,27,54,27,80,44);
            gem(inlay,29,19,7,7);
            gem(field,29,19,3,3);
            gem(tape,27,294,7,9);
            gem(tape,58,324,6,7);
            line(tape,3,32,267,58,284,80,284);
            line(tape,2,31,276,57,293,80,293);
        });
        gem(charge,80,29,14,18);
        gem(field,80,29,9,11);gem(inlay,80,29,4,6);
        gem(charge,80,286,12,12);gem(field,80,286,7,7);
        gem(inlay,80,309,4,7);gem(inlay,80,357,4,7);
        switch(nation){
            case 0->pike();case 1->river();case 2->fir();case 3->forge();
            case 4->frost();case 5->sails();case 6->sun();case 7->antlers();case 8->wheat();case 9->gate();
            default->throw new IllegalArgumentException("No such banner");
        }
        if(nation==8){
            // A mend in the flax facing. The single red thread is a token of the
            // seamstress's story, and belongs only on the player kingdom's arms.
            fill(0xc3a268,43,295,66,292,68,308,45,312);
            line(FLAX,2,46,296,64,294,66,307,46,310,46,296);
            line(OXIDE,2,45,305,49,300,53,305,57,299,62,304,66,299);
        }
        g.dispose();
    }
    static int mix(int a,int b,int q){
        int c=0;
        for(int shift=0;shift<=16;shift+=8){
            int u=a>>shift&255,v=b>>shift&255;
            c|=((u*(100-q)+v*q+50)/100)<<shift;
        }
        return c;
    }
    static int hash(int x,int y){
        int n=(x*92837111)^(y*689287499);
        n=(n^(n>>>16))*0x7feb352d;n=(n^(n>>>15))*0x846ca68b;
        return (n^(n>>>16))&0x7fffffff;
    }
    static int shade(int c,int add){
        int value=0;
        for(int shift=0;shift<=16;shift+=8){
            int n=c>>shift&255;
            value|=Math.min(255,Math.max(0,n+add))<<shift;
        }
        return value;
    }
    BufferedImage dye(){
        mount();
        int w=pattern.getWidth(),h=pattern.getHeight();
        var cloth=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        double unit=32./scale;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            double q=y/(double)h;
            double drift=Math.sin(5.3*q+.33)*q+Math.sin(14*q)*.31;
            double u=Math.PI*2*(x/(double)w);
            double turn=u*3.8+Math.cos(q*5.4)*.32+drift;
            double raised=Math.sin(turn);
            double furrow=Math.pow(.5+.5*Math.cos(2.9*u-.8-drift*.46),5);
            int relief=(int)Math.round((7*raised+4*Math.sin(.98*u+drift)-10*furrow)*(1.06-.16*q));
            double travel=(q*.95+.7)*Math.sin(turn+.45)+.9*drift;
            double sag=(y<32?2:1)*Math.sin(u*2+.4);
            int sx=Math.min(w-1,Math.max(0,x+(int)Math.round(travel/unit)));
            int sy=Math.min(h-1,Math.max(0,y+(int)Math.round(sag/unit)));
            int color=pattern.getRGB(sx,sy)&0xffffff;
            int xx=(int)(x*unit),yy=(int)(y*unit);
            int spool=hash(xx/3,yy/31)%6-2;
            int grain=hash(x,y)%9-4+hash(x/3,y/7)%5-2;
            int thread=((x+y)&1)==0?2:-2;
            if(yy<9)relief-=(9-yy)*2;
            // Two seams across the full hanging. There is no seam at the tile boundary.
            int distance=Math.min(Math.abs(xx-51),Math.abs(xx-107));
            if(distance==0)relief-=9;
            if(distance==1&&(yy+2)%7<=2)color=mix(color,FLAX,24);
            if((xx==5||xx==154)&&yy%5<3)color=mix(color,FLAX,36);
            if(yy>272)color=mix(color,0xcdb88b,Math.min(15,(yy-272)/8));
            if(yy>280&&hash(x/2,y/3)%71==1)color=mix(color,field,24);
            cloth.setRGB(x,y,shade(color,relief+spool+grain+thread));
        }
        return cloth;
    }
    public static void main(String[] args)throws Exception{
        if(args.length==0||args.length>2||args.length==2&&!"--base".equals(args[1]))
            throw new IllegalArgumentException("StandardArt <root> [--base]");
        Path target=Path.of(args[0]).resolve("assets/blockcrown/textures/block");
        Files.createDirectories(target);
        int pixels=args.length==2?16:32;
        for(int i=0;i<FIELD.length;i++){
            var im=new StandardArt(i,pixels).dye();
            if(!ImageIO.write(im,"png",target.resolve("gate_"+i+".png").toFile()))
                throw new java.io.IOException("PNG encoder unavailable");
        }
        System.out.println("StandardArt: "+FIELD.length+" hangings, "+5*pixels+"x"+12*pixels);
    }
}
