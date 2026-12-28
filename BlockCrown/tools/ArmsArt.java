import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import java.util.Random;

/** Original palette and pixel artwork. java tools/ArmsArt.java */
public class ArmsArt {
    static final File OUT=new File("src/main/resources/assets/blockcrown/textures");
    static final int[] P={0x696d6c,0x919b9c,0xc2c9c4,0x394044,0xd5a64e,0x59392b,0x99613b,0xc3aa7c,
        0x91372d,0x265672,0x40593b,0x663552,0x957233,0x453d37,0xe2ceb2,0x875334,
        0x392923,0x6a7160,0xa97347,0xd3c8a3,0xa44b31,0x312422,0x77402b,0xb38a51,
        0x38281f,0x93694c,0xa29a88,0x292329,0x201c19,0xd9dbcf,0x925b3a,0xc99162,
        0x557992,0x1c736f,0xce8434,0x87342a,0x493d71,0xabafa9,0x3c2b20,0xd6b872};
    static int shift(int color,int d) {
        int v=0xff000000;
        for(int s=0;s<24;s+=8)v|=Math.max(0,Math.min(255,((color>>s)&255)+d))<<s;
        return v;
    }
    static void swatches() throws Exception{
        Random rng=new Random(78512);
        var im=new BufferedImage(256,512,2);
        for(int n=0;n<P.length;n++)for(int y=0;y<32;y++)for(int x=0;x<64;x++){
            int a=rng.nextInt(9)-4;
            if(n==0)a+=((x+y*2)%4<2?26:-23)+(y%2==0?3:-14);
            if(n>=1&&n<=4||n==18)a+=((x+y/3)%11==2?25:x%7==0?-8:0)+(y%6==1?8:0);
            if(n==5||n==6||n==16)a+=(y%4==3?-9:5)+(x%7==5?7:0);
            if(n>=7&&n<=13||n==17||n>=32)a+=((x/2)%3==0?-10:3)+(x%2==y%2?1:-3);
            if(n==14)a+=rng.nextInt(22)-9+(y%3==0&&x%5==0?-76:0);
            if(n>=21&&n<28)a+=x%3==0?-16:6;
            if(n==30)a+=((x+y)%4==0||Math.floorMod(x-y,4)==0?-21:8);
            im.setRGB((n%4)*64+x,(n/4)*32+y,shift(P[n],a));
        }
        // Keep the original item UVs. The worn models use the taller material chart.
        save(im.getSubimage(0,0,256,256),"item/steel.png");
        save(im,"entity/drapery.png");
        save(new BufferedImage(8,8,2),"entity/blank.png");
    }
    static void paint(BufferedImage im,int x,int y,int w,int h,int rgb){
        for(int i=0;i<w;i++)for(int j=0;j<h;j++)im.setRGB(x+i,y+j,0xff000000|rgb);
    }
    static void skin(int n)throws Exception{
        int[] faces={0xc99066,0xb78058,0x976346,0xd7a076,0xaa724b,0xc48c62,0x9f6847,0xdaa579,
                     0xbb815b,0xc88f5d,0xa96e49,0x80513b,0xc29472,0xd79e74,0xa17254,0xba835d,
                     0xd1a887,0xab7755,0xab724c,0xad744d,0x72432d,0x945c3f,0xb4784e,0xb17d59,
                     0xd09a71,0xb2845f,0xdba381,0x714531,0xc69570,0xb6794f,0x92583c,0xb47f58};
        int[] locks={21,22,23,24,25,26,27,22,26,22,27,21,23,21,25,29,23,25,27,29,28,27,28,28,22,26,22,28,29,27,28,27};
        boolean beard=switch(n){case 1,2,4,7,8,10,13,14,15,17,20,22,25,27,31->true;default->false;};
        int skin=faces[n],hair=P[locks[n]],brow=shift(hair,-32),rash=shift(skin,-31);
        var im=new BufferedImage(64,64,2);
        paint(im,0,0,32,16,hair);
        for(int k=0;k<4;k++)paint(im,8*k,12,8,4,skin);
        paint(im,24,12,8,4,hair);
        paint(im,8,9,8,7,skin);
        paint(im,8,0,8,8,hair);
        paint(im,16,0,8,8,rash);
        for(int i=0;i<8;i++){
            paint(im,8+i,8,1,1+((i+n)%5==0?1:0),shift(hair,(i*13+n*9)%24-11));
            paint(im,24+i,10,1,5-n%2,shift(hair,i%2==0?-9:9));
        }
        for(int i:new int[]{0,1}){
            int x=9+i*4;
            paint(im,x,11,2,1,brow);
            paint(im,x,12,2,1,0xe9d5b0);
            paint(im,x+1-i,12,1,1,n%3==0?0x243532:n%3==1?0x30221b:0x29373d);
            paint(im,8+7*i,9,1,n%3==1?4:2,hair);
            paint(im,8+7*i,13,1,1,rash);
            paint(im,5+13*i,12,2,2,shift(skin,-9));
            if(beard)paint(im,8+7*i,14,1,2,hair);
        }
        paint(im,11,13,2,1,rash);
        if(beard){
            paint(im,9,14,6,1,hair);paint(im,8,15,8,1,hair);
        }
        paint(im,11,14,2,1,0x7d4134);
        if(n==8||n==13){paint(im,14,10,1,2,0xd7ac91);paint(im,13,12,1,2,0xcf9b77);}
        if(n==10){paint(im,8,11,3,2,0x27211f);paint(im,11,10,3,1,0x41312a);}
        if(n==12)paint(im,11,14,2,1,0x983a32);
        if(n==14){paint(im,8,9,8,2,0x473735);paint(im,11,9,2,1,0xceb074);}
        switch(n){
            case 15,27->{paint(im,8,8,8,2,skin);paint(im,9,10,6,1,skin);}
            case 16,21,23,24,26,28,30->{paint(im,11,14,2,1,0x863428);paint(im,12,15,1,1,shift(skin,12));}
            case 17->{paint(im,13,11,1,2,0x754322);paint(im,14,13,1,1,0xbb7658);}
            case 18->{paint(im,9,11,2,1,0x2b1710);paint(im,13,11,2,1,0x2b1710);}
            case 19,29->{paint(im,9,14,6,1,hair);paint(im,11,14,2,1,0x70342a);}
            case 22,31->{paint(im,8,15,2,1,skin);paint(im,14,15,2,1,skin);}
        }
        if(n==26)for(int i:new int[]{8,10,13,15})paint(im,i,13,1,1,0xb5754d);
        if(n==27)paint(im,10,10,1,1,shift(skin,-25));
        if(n>=16&&n%3!=2)paint(im,13,12,1,1,n==16?0x50777c:0x3e2721);
        for(int k=0;k<3;k++){
            int y=k==0?16:k==1?48:32;
            if(k==2)continue;
            int leg=k==0?0:16,arm=k==0?40:32;
            paint(im,leg,y,16,16,0x493e32);paint(im,leg,y+12,16,4,0x38291f);
            paint(im,arm,y,16,16,0x907452);paint(im,arm,y+13,16,3,skin);
            paint(im,arm,y+12,16,1,0x4d342a);
        }
        paint(im,16,16,24,16,0x8c7357);paint(im,16,25,24,2,0x4c3627);
        paint(im,23,20,2,3,rash);
        save(im,"entity/face_"+n+".png");
    }
    static void icon(int slot,int id)throws Exception{
        BufferedImage im=new BufferedImage(32,32,2);
        Graphics2D g=im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
        int steel=id==1?5:id==3&&slot==1?18:1;
        switch(slot){
            case 0->{
                if(id==5){
                    polygon(g,4,4,10,9,15,14,7,18,15,26,10,24,24,7,24);
                    polygon(g,8,13,17,16,14,18,17,16,20);break;
                }
                polygon(g,steel,6,24,6,10,12,5,20,5,25,10,26,25,20,27,20,17,12,17,12,27);
                polygon(g,id==1?6:2,8,12,14,6,18,6,14,13,13,17,8,17);
                paint(im,id==2?3:6,14,id==2?26:20,3,id>=3?P[4]:P[3]);
                if(id>=3)paint(im,15,16,3,7,P[steel]);
                if(id==4)polygon(g,8,14,5,19,1,27,3,22,7,19,10);
            }
            case 1->{
                if(id==0){
                    polygon(g,19,4,8,12,4,16,8,20,4,28,8,27,16,24,15,25,28,7,28,8,15,4,16);
                    paint(im,8,22,16,3,P[5]);paint(im,14,22,4,3,P[4]);break;
                }
                polygon(g,steel,4,8,11,4,16,8,20,4,28,8,27,16,24,16,25,28,7,28,8,16,4,16);
                polygon(g,steel==5?6:2,9,9,13,10,15,19,9,17);
                for(int j=0;j<3;j++)paint(im,8,17+3*j,16,1,P[id>=3?4:3]);
                paint(im,8,23,16,3,P[5]);paint(im,14,23,4,3,P[4]);
            }
            case 2->{
                for(int d:new int[]{0,13}){
                    polygon(g,steel,5+d,5,14+d,5,13+d,20,15+d,26,1+d,26,1+d,23,6+d,19);
                    paint(im,5+d,5,10,3,P[id==3?4:6]);
                }
            }
            case 3->{
                polygon(g,7+id,4,27,8,6,16,4,23,6,29,27,16,24);
                polygon(g,id==3?14:5,7,6,15,3,24,6,23,11,16,14,8,11);
                paint(im,14,10,4,4,P[4]);
            }
            case 4->{
                polygon(g,15,1,29,24,6,26,8,3,31);
                polygon(g,2,19,10,23,4,31,1,28,9,22,12);
                polygon(g,1,21,11,30,3,28,9,22,12);
                polygon(g,8,21,10,15,10,10,6,6,7,11,12,18,13);
                polygon(g,4,16,13,19,16,18,17,15,14);
            }
        }
        g.dispose();
        for(int x=0;x<32;x++)for(int y=0;y<32;y++){
            if(im.getRGB(x,y)!=0)continue;
            for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
                if(x+i<0||x+i>31||y+j<0||y+j>31)continue;
                int val=im.getRGB(x+i,y+j);
                if(val!=0&&val!=0xff241b17)im.setRGB(x,y,0xff241b17);
            }
        }
        save(im,slot==4?"item/lance.png":"item/kit_"+slot+"_"+id+".png");
    }
    static void polygon(Graphics2D g,int code,int... pts){
        Polygon p=new Polygon();for(int i=0;i<pts.length;i+=2)p.addPoint(pts[i],pts[i+1]);
        g.setColor(new Color(P[code]));g.fill(p);
    }
    static void save(BufferedImage im,String path)throws Exception{
        File f=new File(OUT,path);
        f.getParentFile().mkdirs();ImageIO.write(im,"png",f);
    }
    // A three-dimensional ash lance. UV rectangles use the same steel/leather sheet
    // as the layered combat models, including the small linen pennon under the socket.
    static String segment(double w,double z,double low,double high,int swatch){
        return box(8-w/2,low,8-z/2,8+w/2,high,8+z/2,swatch);
    }
    static String box(double x,double y,double z,double x1,double y1,double z1,int n){
        double u=n%4*4+.25,v=n/4*2+.25;
        var faces=new java.util.StringJoiner(",");
        for(var side:new String[]{"north","east","south","west","up","down"})
            faces.add("\""+side+"\":{\"texture\":\"#metal\",\"uv\":["+u+","+v+","+(u+3.5)+","+(v+1.5)+"]}");
        return "    {\"from\":["+x+","+y+","+z+"],\"to\":["+x1+","+y1+","+z1+"],\"faces\":{"+faces+"}}";
    }
    static void lance()throws Exception{
        String parts=String.join(",\n",
            segment(1.42,1.42,-10,-8,3),segment(1.7,1.7,-8,-7.2,4),
            segment(1.32,1.32,-7.2,3.5,6),segment(1.52,1.52,3.5,8.5,5),
            segment(2.25,2.25,8.5,9.2,4),segment(1.8,1.8,9.2,10,3),
            segment(1.23,1.23,10,23.4,15),segment(1.54,1.54,23.4,24.4,4),
            segment(1.4,1.4,24.4,26.3,3),segment(2.45,1,26.3,28.4,1),
            segment(1.8,0.95,28.4,30.1,2),segment(.77,0.77,30.1,32,2),
            box(7.82,26.4,7.38,8.18,29.9,8.62,2),
            box(8.56,21.5,7.86,11.4,23.28,8.14,8),
            box(11.4,20.85,7.96,13.7,22.75,8.24,8),
            box(13.7,20.85,7.96,15.4,21.6,8.24,4),
            box(13.7,22.15,7.96,15.4,22.75,8.24,4)
        );
        String json="""
            {
              "parent": "minecraft:block/block",
              "textures": {"metal":"blockcrown:item/steel","particle":"blockcrown:item/steel"},
              "display": {
                "thirdperson_righthand":{"rotation":[36,0,0],"translation":[0,2,1.5],"scale":[1.07,1.07,1.07]},
                "thirdperson_lefthand":{"rotation":[36,0,0],"translation":[0,2,1.5],"scale":[1.07,1.07,1.07]},
                "firstperson_righthand":{"rotation":[-50,2,9],"translation":[0,1,-1],"scale":[0.92,0.92,0.92]},
                "firstperson_lefthand":{"rotation":[-50,2,9],"translation":[0,1,-1],"scale":[0.92,0.92,0.92]},
                "gui":{"rotation":[12,10,-43],"translation":[-1,-0.8,0],"scale":[0.44,0.44,0.44]},
                "ground":{"rotation":[0,0,-68],"translation":[0,4,0],"scale":[0.39,0.39,0.39]},
                "fixed":{"rotation":[0,0,-45],"translation":[0,0,0],"scale":[0.43,0.43,0.43]}
              },
              "elements": [
            """;
        java.nio.file.Files.writeString(OUT.toPath().getParent().resolve("models/item/lance.json"),json+parts+"\n  ]\n}\n");
    }
    public static void main(String[] args)throws Exception{
        swatches();icon(1,0);lance();
        for(int i=0;i<32;i++)skin(i);
        int[] all={5,5,3,3,1};
        for(int s=0;s<5;s++)for(int i=1;i<=all[s];i++)icon(s,i);
    }
}
