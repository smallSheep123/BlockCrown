import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.util.Random;
import java.io.File;
import javax.imageio.ImageIO;
/**
 * Original atlas miniatures, modelled after hand-coloured woodcuts.
 * All pigments, contours and hatching are generated here. java tools/Engraver.java
 */
public class Engraver {
    static final int INK=0x2b2018,UMBER=0x5b3b27,RUST=0x994323,TAN=0xbe8d53,LIGHT=0xffedbd,
        GREY=0x858073,STEEL=0x536068,SILVER=0xc0c0aa,MID=0xc9ad7c,GOLD=0xd7a64d,BLACK=0x201916;
    static final int[] LIVERY={0xa23c2c,0x2f657b,0x496339,0x673755,0x517d9d,0x147265,0xd08c37,0x872f27,0xc99739,0x754622};
    static final BufferedImage atlas=new BufferedImage(1280,1024,2);
    static final File out=new File("src/main/resources/assets/blockcrown/textures/gui");
    static Graphics2D g;
    static int side,coat;
    static void ink(int rgb){g.setColor(new Color(rgb));}
    static void pen(double w){g.setStroke(new BasicStroke((float)w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));}
    static void tile(int x,int y){
        if(g!=null)g.dispose();
        g=atlas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(x*128,y*128);g.scale(2,2);g.clipRect(1,1,62,62);side=y>=5?x%4:x;coat=LIVERY[side];
    }
    static void line(double size,int c,int... xy){
        pen(size);ink(c);for(int i=2;i<xy.length;i+=2)g.drawLine(xy[i-2],xy[i-1],xy[i],xy[i+1]);
    }
    static void plate(Shape shape,int c,double size){
        ink(c);g.fill(shape);if(size!=0){pen(size);ink(INK);g.draw(shape);}
    }
    static void p(int c,double w,int... xy){
        Polygon q=new Polygon();for(int i=0;i<xy.length;i+=2)q.addPoint(xy[i],xy[i+1]);plate(q,c,w);
    }
    static void disk(int x,int y,int w,int h,int c,double s){
        plate(new Ellipse2D.Float(x,y,w,h),c,s);
    }
    static void shadow(){
        g.setColor(new Color(57,30,12,79));g.fillOval(4,48,56,11);
        g.setColor(new Color(40,22,14,76));g.fillOval(10,51,44,5);
    }
    static void flag(int x,int y,int h){
        line(2.2,INK,x,y,x,y+h);
        p(coat,1.55,x,y+3,x+9,y+2,x+18,y+4,x+14,y+8,x+18,y+12,x+9,y+10,x,y+11);
        line(1.2,GOLD,x+2,y+5,x+8,y+4,x+13,y+6);
        disk(x-1,y-1,3,3,GOLD,.7);
    }
    static void tower(int x,int y,int w,int h,boolean pointed){
        p(0xdac194,2,x,y,x+w,y,x+w,y+h,x,y+h);
        p(0x86745c,0,x+w*2/3,y,x+w-1,y,x+w-1,y+h-1,x+w*2/3,y+h-1);
        line(1.3,UMBER,x,y+h-4,x+w,y+h-4);
        line(1.3,INK,x+w/2-1,y+4,x+w/2-1,y+8);
        if(h>17)line(1.4,INK,x+w/2-1,y+11,x+w/2-1,y+14);
        if(pointed){
            p(0x623729,1.8,x-2,y+1,x+w/2,y-12,x+w+2,y+1);
            p(RUST,0,x,y,x+w/2,y-9,x+w/2,y);
            disk(x+w/2-1,y-13,2,3,GOLD,.7);
        }else{
            int q=w/2;
            p(0xd7c296,1.45,x-1,y+2,x-1,y-3,x+2,y-3,x+2,y,x+q-1,y,x+q-1,y-3,x+q+1,y-3,
                    x+q+1,y,x+w-2,y,x+w-2,y-3,x+w+1,y-3,x+w+1,y+2);
        }
    }
    static void town(){
        shadow();flag(31,3,25);
        tower(8,side==4?25:32,10,side==4?23:16,side!=6);
        tower(47,side==5?22:31,9,side==5?26:17,side!=6);
        tower(21,20,21,23,side==4||side==7);
        if(side==6){
            disk(20,10,22,12,0xceb976,1.5);
            line(1.6,INK,31,12,31,5);
            disk(29,4,4,4,GOLD,1);
        }
        if(side==7)for(int i=0;i<3;i++)line(1,INK,8+i*4,37,8+i*4,44);
        p(coat,1,30,22,37,22,37,33,34,36,30,33);
        line(1.75,LIGHT,33,25,33,31);
        p(MID,2,5,40,21,35,42,35,59,40,58,51,39,55,23,55,6,51);
        p(0x937651,0,40,37,57,41,57,50,40,54);
        for(int i=0;i<4;i++)line(1,UMBER,8+i*3,44-i,8+i*3,48-i);
        tower(16,33,11,21,false);tower(38,33,11,21,false);
        p(INK,1,28,55,28,46,31,42,34,42,37,46,37,55);
        line(1.3,LIGHT,27,53,27,45,31,41,34,41,38,45,38,53);
    }
    static void house(int x,int y,int w,int h){
        p(0xe6c78e,1.9,x,y,x+w,y,x+w,y+h,x,y+h);
        p(0xac885c,0,x+w/2,y,x+w-1,y,x+w-1,y+h-1,x+w/2,y+h-1);
        p(0x8e4026,1.9,x-2,y+1,x+w/3,y-h,x+w-4,y-h+1,x+w+2,y+1);
        p(0xf1d192,1.1,x,y+1,x+w/3,y-h+2,x+2*w/3,y+1);
        line(2,INK,x+w/3,y+3,x+w/3,y+h);
        line(2,INK,x+w-4,y+3,x+w-4,y+5);
    }
    static void village(){
        shadow();flag(28,9,25);
        house(18,32,25,12);
        house(38,39,18,10);
        house(7,40,21,12);
        for(int i=0;i<6;i++)line(1.8,INK,31+4*i,47,31+4*i,53);
        line(1.5,UMBER,29,51,53,49);
    }
    static void horse(boolean commander){
        shadow();
        if(commander)flag(38,4,42);
        int brown=commander?0x513327:0x815136;
        p(INK,1,24,39,18,47,13,56,18,56,30,41,43,43,49,54,55,54,50,50,47,37);
        p(brown,1.9,6,28,14,22,14,17,20,20,26,26,30,35,47,32,53,36,56,43,59,48,53,47,48,40,
            44,45,43,54,47,56,40,57,37,45,26,43,20,47,24,54,28,55,24,57,14,50,18,39,17,31,8,35,4,34);
        line(1.5,TAN,18,24,24,36,31,38,45,36);
        line(1.4,INK,9,27,12,32,28,31);
        disk(12,25,2,2,LIGHT,0);
        p(coat,1.7,25,32,44,31,42,44,34,49,25,43);
        line(1.5,GOLD,26,41,34,46,41,42);
        p(commander?coat:STEEL,2.3,26,19,34,19,39,28,48,34,35,34,32,39,26,38,29,32,24,30,21,28);
        line(2.7,INK,28,32,31,46,27,47);
        disk(24,12,9,10,0xc48e60,1.9);
        p(commander?GOLD:SILVER,1.7,22,16,24,12,28,9,33,12,35,16);
        line(1.9,INK,26,23,22,29,16,29);
        if(!commander)line(2,INK,30,30,57,6);
        if(commander)line(1.6,GOLD,31,23,35,29,38,25);
    }
    static void shield(){
        p(GOLD,3,10,9,32,4,54,9,52,35,47,46,32,58,17,46,12,35);
        p(coat,1.3,14,12,32,8,50,12,48,35,43,44,32,53,21,44,16,35);
        int color=side==6||side==8?INK:LIGHT;
        if(side==4){
            for(int k=0;k<3;k++){
                var tr=g.getTransform();g.rotate(k*Math.PI/3,32,30);
                line(3.1,LIGHT,32,15,32,45);
                line(2.1,LIGHT,28,18,32,22,36,18);
                line(2.1,LIGHT,28,42,32,38,36,42);g.setTransform(tr);
            }
            disk(29,27,6,6,GOLD,1);return;
        }
        if(side==5){
            p(LIGHT,1.2,30,14,30,32,19,32,27,17);p(GOLD,1,33,15,45,32,33,32);
            p(LIGHT,0,19,35,45,35,39,40,25,40);line(2,LIGHT,27,44,31,42,36,44);return;
        }
        if(side==6){
            for(int i=0;i<8;i++){var tr=g.getTransform();g.rotate(Math.PI/4*i,32,30);
                p(INK,0,29,22,32,15,35,22);g.setTransform(tr);}
            disk(24,22,16,16,LIGHT,2.7);disk(29,27,6,6,INK,0);return;
        }
        if(side==7){
            for(int k:new int[]{-1,1}){
                line(3,LIGHT,32,36,32+9*k,26,32+10*k,17);
                line(2.5,LIGHT,32+6*k,33,32+4*k,21);
                line(2.5,LIGHT,32+9*k,26,32+14*k,22);
            }
            p(GOLD,0,32,46,26,35,32,30,38,35);return;
        }
        if(side==9){
            p(0xf6bc4d,1.3,20,18,26,18,26,23,31,23,31,17,36,17,36,23,41,23,41,18,45,18,43,39,35,44,35,33,31,30,28,33,28,43,21,38);
            line(2.5,INK,42,13,31,26,35,28,24,41);
            return;
        }
        if(side==8){
            line(3,INK,32,16,32,44);
            for(int k:new int[]{-1,1})for(int y:new int[]{21,28,35})
                line(3.5,INK,32,y+5,32+8*k,y);return;
        }
        line(3.8,color,32,18,32,43);
        if(side==0){
            p(color,0,32,14,40,23,32,30,24,23);line(3.2,color,22,32,42,32);
        }else if(side==1){
            line(3,color,22,19,25,27,32,31,39,27,42,19);
            line(3,color,22,32,32,42,42,32);
        }else if(side==2){
            for(int i=0;i<3;i++)line(3,color,22,25+i*6,32,16+i*6,42,25+i*6);
        }else{
            line(4,color,22,19,42,38);line(4,color,22,38,42,19);
        }
    }
    static void cart(){
        shadow();
        line(3.3,INK,5,48,33,39,57,40);
        p(LIGHT,2.4,16,37,15,22,21,15,45,15,52,23,52,37);
        p(0x9d7756,1.7,15,37,15,23,20,18,25,23,25,37);
        for(int i=0;i<3;i++)line(1.7,TAN,27+i*8,16,31+i*8,22,31+i*8,34);
        p(TAN,2.5,14,32,55,32,53,42,19,43);
        for(int x:new int[]{24,46}){
            disk(x-9,36,17,17,0xbc965c,2.5);line(1.8,INK,x,37,x,53);line(1.8,INK,x-8,45,x+8,45);
            disk(x-3,42,6,6,GOLD,1);
        }
    }
    static void compass(){
        for(int r:new int[]{24,22,14}){
            pen(1);ink(UMBER);g.drawOval(32-r,32-r,2*r,2*r);
        }
        for(int i=0;i<32;i++){
            g.rotate(Math.PI/16,32,32);
            line(.72,UMBER,32,8,32,12);
        }
        for(int i=0;i<8;i++){
            int reach=i%2==0?2:14;
            p(i==0?RUST:UMBER,.65,32,reach,32,34,26,31);
            p(0xe7d4a4,.65,32,reach,38,31,32,34);
            g.rotate(Math.PI/4,32,32);
        }
        disk(28,28,8,8,GOLD,1);
    }
    static void sheet(int k){
        p(0xedd298,2.4,9,16,47,8,56,46,16,55);
        if(k==0){
            for(int i=0;i<3;i++)line(1.6,UMBER,13+i*12,16,20+i*12,51);
            line(2.7,RUST,16,32,23,38,33,24,40,29,46,16);
        }else{
            for(int i=0;i<4;i++)line(1.5,UMBER,18+2*i,23+i*7,43+2*i,17+i*7);
            if(k==1){disk(36,32,19,19,RUST,2);disk(40,36,11,11,GOLD,1.1);}
            else{line(3,INK,23,51,51,6);p(LIGHT,1.4,31,37,35,20,51,5,49,18);}
        }
    }
    static void swords(boolean raid){
        for(int i=0;i<2;i++){
            if(raid)g.rotate(.22,32,32);
            p(SILVER,2.3,8,6,18,10,45,40,40,45,12,17);
            line(2.5,INK,34,49,49,34);
            line(5,UMBER,43,43,53,53);disk(49,50,8,7,GOLD,1.5);
            g.translate(64,0);g.scale(-1,1);
        }
        if(raid){disk(19,20,28,28,LIVERY[0],2);line(4,LIGHT,33,25,33,34);disk(31,37,4,4,LIGHT,0);}
    }
    static void helm(){
        p(STEEL,2,9,53,10,26,16,17,31,10,43,14,53,26,54,55,42,51,41,34,20,34,20,50);
        p(SILVER,0,12,26,17,18,30,13,44,17,21,21,19,26);
        p(GOLD,1.6,6,26,56,26,56,32,35,32,34,47,28,47,28,32,6,32);
        line(3,GOLD,31,26,31,9);
    }
    static void crown(){
        p(GOLD,2.4,7,17,20,30,32,9,44,30,57,17,50,49,14,49);
        line(2,LIGHT,16,40,49,40);
        disk(27,29,10,10,RUST,1.4);
        for(int i=0;i<3;i++)disk(4+25*i,i==1?5:13,7,7,LIGHT,1.4);
    }
    static void gold(){
        for(int j=0;j<4;j++)disk(6,34-j*5,32,15,GOLD,2);
        disk(23,16,34,36,0xecc770,2);
        disk(28,21,24,26,0xb78432,1);
        p(LIGHT,0,40,24,46,34,40,44,34,34);
    }
    static void bread(){
        p(0xd19846,2,6,46,8,32,17,22,29,16,47,14,56,23,57,35,42,44,19,51);
        for(int i=0;i<3;i++){
            line(5,UMBER,16+10*i,26-4*i,23+10*i,33-4*i);
            line(2,LIGHT,15+10*i,27-4*i,21+10*i,34-4*i);
        }
        line(2,LIGHT,12,41,21,44,35,39,49,31);
    }
    static void star(){
        for(int i=0;i<8;i++){
            g.rotate(Math.PI/4,32,32);
            p(GOLD,1,32,3,37,26,27,26);
        }
        disk(20,20,24,24,RUST,1.8);disk(25,25,14,14,LIGHT,1);
    }
    static void grain()throws Exception{
        Random rand=new Random(51105);
        int w=1024,h=512;
        BufferedImage sheet=new BufferedImage(w,h,2);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            boolean oak=y<128;
            double streak=Math.sin(y*.49+1.9*Math.sin(x*.012+y*.23));
            double fade=Math.min(Math.min(y-128,h-1-y),Math.min(x,w-1-x));
            double d=oak?6*streak+3*Math.sin(y*2.8+Math.sin(x*.038)):
                     Math.min(0,(fade-55)*.69)+5*Math.sin(y*.089+Math.sin(x*.08))+Math.sin(x*.104)*3;
            int t=(int)(d+rand.nextGaussian()*(oak?4.66:6.8));
            sheet.setRGB(x,y,0xff000000|Math.min(255,Math.max(0,(oak?52:228)+t))<<16|Math.min(255,Math.max(0,(oak?40:210)+t))<<8|Math.min(255,Math.max(0,(oak?31:168)+t)));
        }
        ImageIO.write(sheet,"png",new File(out,"vellum.png"));
    }
    /** Small silhouettes for sites which actually changed in the campaign.
     * The contrasting outlines remain legible at a village's normal map scale. */
    static void waymarks(){
        tile(2,7);shadow(); // The barge and its ochre foresail
        p(0x375969,2.5,5,50,53,46,60,54,13,57);
        line(2.4,0x96b5b5,8,54,24,51,35,53,54,51);
        line(4.6,INK,32,5,32,42);
        p(0x923929,1.7,32,5,50,10,32,14);
        p(LIGHT,2.6,28,11,29,36,7,38,17,30);
        p(0xdb9f49,2.4,36,13,55,34,35,36);
        p(UMBER,3,4,35,20,39,43,38,60,32,53,46,45,50,14,49);
        line(2.6,GOLD,10,40,31,44,54,39);
        tile(3,7);shadow(); // Scout's watch
        p(0x384c35,3,4,36,13,23,30,16,49,21,61,33,48,46,31,50,15,46);
        p(LIGHT,2,9,34,20,25,33,23,47,25,56,33,45,41,33,44,20,41);
        disk(23,22,20,21,INK,2.4);disk(26,24,6,6,LIGHT,.8);
        line(3,INK,14,18,10,10);line(3,INK,32,12,32,4);line(3,INK,48,16,53,8);
        tile(4,7);shadow(); // Mill
        p(MID,3,23,21,41,21,49,56,15,56);
        p(RUST,2.5,11,27,32,7,54,27);
        p(INK,1,29,55,29,45,33,42,36,45,36,55);
        for(int i=0;i<4;i++){
            var tr=g.getTransform();g.rotate(Math.PI/2*i,32,31);
            p(LIGHT,2.5,34,30,44,6,55,13,39,29);
            line(1.6,TAN,39,22,45,13);
            line(3,INK,32,31,45,5);
            g.setTransform(tr);
        }
        disk(26,25,12,12,GOLD,2.5);
        tile(5,7);shadow(); // The keys are distinct from a key-shaped quest prompt
        line(12,INK,15,51,43,23);line(6,GOLD,15,51,43,23);
        for(int i:new int[]{0,10}){
            line(10,INK,17+i,49-i,23+i,55-i);line(5,GOLD,16+i,48-i,23+i,55-i);
        }
        disk(27,4,31,31,GOLD,3.1);disk(36,13,13,13,UMBER,2);
        tile(6,7);shadow(); // Slate and tide table
        p(UMBER,3,6,12,57,6,58,48,7,54);
        p(0x244640,1.8,10,16,53,12,54,43,11,49);
        line(3,LIGHT,15,25,46,21);line(2.4,LIGHT,16,33,29,31);
        line(3,0x9acac0,15,41,23,37,31,39,46,31);
        p(LIGHT,2.3,30,53,46,20,60,12,56,34,43,40);
        line(2.1,GOLD,29,55,53,23);
        tile(7,7);shadow(); // Facing delegations
        p(LIGHT,3,5,17,29,24,56,16,60,46,31,53,6,46);
        line(2.5,TAN,31,24,31,46);
        disk(7,6,19,20,LIVERY[1],3);disk(37,6,19,20,LIVERY[3],3);
        line(3.3,UMBER,11,31,22,34);line(3.3,UMBER,50,29,39,33);
        disk(25,36,13,13,RUST,2.3);
        tile(8,7);coat=0x423832;side=-1;shield();
        tile(9,7);shadow();
        for(int x:new int[]{9,29}){
            line(4,INK,x,56,x+15,15);
            p(SILVER,2.6,x+7,28,x+21,4,x+19,30,x+14,25);
        }
        side=4;coat=LIVERY[4];
        var t=g.getTransform();g.translate(13,16);g.scale(.68,.68);shield();g.setTransform(t);
    }
    public static void main(String[] a)throws Exception{
        out.mkdirs();if(a.length==0||!"--crests".equals(a[0]))grain();
        for(int i=0;i<LIVERY.length;i++){
            tile(i,0);town();tile(i,1);village();tile(i,2);horse(true);
            tile(i,3);horse(false);tile(i,4);shield();
        }
        tile(0,5);cart();tile(1,5);swords(true);tile(2,5);coat=LIVERY[8];horse(true);
        tile(3,5);compass();tile(4,5);crown();tile(5,5);sheet(0);tile(6,5);sheet(1);tile(7,5);sheet(2);
        tile(0,6);gold();tile(1,6);helm();tile(2,6);bread();tile(3,6);shield();tile(4,6);star();
        tile(5,6);swords(false);tile(6,6);helm();
        // The ledger tab is only 15 pixels high. Give it a separate, light
        // staff and a broad swallowtail; keep the smaller map flags intact.
        tile(7,6);coat=LIVERY[0];
        line(4.5,LIGHT,15,6,15,59);
        p(coat,2.2,17,8,54,12,45,22,54,33,17,30);
        line(3,GOLD,22,15,42,18);
        disk(11,2,8,8,GOLD,1.2);
        tile(0,7);
        disk(21,6,22,27,MID,2.4);p(TAN,2.3,9,47,16,36,25,32,32,37,40,32,50,36,57,47,50,55,15,55);
        p(UMBER,1.9,19,20,22,9,32,5,43,8,46,22,39,17,33,16,26,20);
        line(2.1,INK,26,23,29,23);line(2.1,INK,35,23,38,23);
        p(RUST,1.9,13,42,24,36,33,47,42,35,53,41,55,54,10,54);
        disk(28,41,9,9,GOLD,1.5);
        tile(1,7);p(LIGHT,2,5,16,22,9,40,14,58,9,58,48,41,55,23,49,6,56);
        line(1.5,TAN,22,9,23,49);line(1.5,TAN,40,14,41,55);
        p(0x758461,1.5,9,24,21,18,33,26,42,23,51,32,39,39,28,44,19,38,11,40);
        line(2.6,RUST,15,42,29,31,37,36,50,22);disk(45,17,9,9,GOLD,1.8);
        waymarks();g.dispose();ImageIO.write(atlas,"png",new File(out,"crests.png"));
    }
}
