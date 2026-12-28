import cn.blockcrown.client.VisagePaint;
import cn.blockcrown.sim.Visage;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Contact sheets drawn straight from the live painter. JDK 17 only, no Minecraft needed. */
public final class FaceStudies {
    private static final int PITCH=VisagePaint.SIZE;
    private static final Color PAPER=new Color(0xe9d9b6), FINE=new Color(0xbba67e),
            INK=new Color(0x211e1b), LIGHT=new Color(0xf2e7cd), RULE=new Color(0x6d5b42);
    private static final Font FONT=new Font("Dialog",Font.PLAIN,16);
    private static void label(Graphics2D g,int x,int y,int size,String text,Color color){
        g.setColor(color);g.setFont(FONT.deriveFont((float)size));
        g.drawString(text,x,y);
    }
    private static void pixels(Graphics2D g,int[] argb,int left,int top,int w,int h,int x,int y,int px){
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            int c=argb[(top+j)*PITCH+left+i];
            if(c>>>24!=255)throw new AssertionError("Hole "+left+","+top+" "+i+","+j);
            g.setColor(new Color(c));g.fillRect(x+i*px,y+j*px,px,px);
        }
    }
    private static int[] options(int... values){
        int code=1;
        for(int i=0;i<values.length;i++)code=Visage.set(code,i,values[i]);
        return VisagePaint.paint(code);
    }
    private static void art(Path out,boolean eyes)throws Exception{
        int cols=eyes?4:8,n=eyes?Visage.count(Visage.EYE):Visage.PRESETS;
        int dx=eyes?308:157,dy=eyes?147:171,width=cols*dx+48,height=((n+cols-1)/cols)*dy+126;
        var board=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        var g=board.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(INK);g.fillRect(0,0,width,height);
        label(g,37,47,25,eyes?"方眼与眼尾":"边境百姓",LIGHT);
        label(g,eyes?207:181,46,16,eyes?"同一张脸，只改变眼型":"行装里随时可换的三十二副面容",FINE);
        label(g,width-239,45,15,"方块与王冠    /    人物志",PAPER);
        g.setColor(RULE);g.drawLine(36,69,width-36,69);
        var distinct=new HashSet<List<Integer>>();
        for(int i=0;i<n;i++){
            int[] tex=eyes?options(i,3,0,2,1,7,4,0,0):VisagePaint.paint(Visage.preset(i));
            int x=37+(i%cols)*dx,y=91+(i/cols)*dy;
            g.setColor(RULE);
            if(eyes){
                g.drawRect(x-1,y-1,16*17+1,6*17+1);
                pixels(g,tex,16,20,16,6,x,y,17);
            }else{
                g.drawRect(x-1,y-1,129,129);
                pixels(g,tex,16,16,16,16,x,y,8);
            }
            int line=y+(eyes?126:152);
            label(g,x,line,15,"%02d".formatted(i+1),FINE);
            label(g,x+29,line,16,eyes?Visage.option(0,i):Visage.name(i),PAPER);
            List<Integer> visible=new ArrayList<>();
            for(int v=eyes?6:0;v<(eyes?10:16);v++)for(int u=0;u<16;u++)visible.add(tex[(16+v)*PITCH+16+u]);
            if(!distinct.add(visible))throw new AssertionError("Repeated portrait "+i);
        }
        g.dispose();
        ImageIO.write(board,"png",out.resolve(eyes?"eyes.png":"presets.png").toFile());
        System.out.println("Distinct "+(eyes?"eye drawings ":"portraits ")+distinct.size());
    }
    private static void test(int code){
        int[] open=VisagePaint.paint(code),closed=VisagePaint.paint(code,true);
        if(!Arrays.equals(open,VisagePaint.paint(code)))throw new AssertionError("Unstable "+code);
        if(open.length!=PITCH*PITCH)throw new AssertionError("Layout "+code);
        int changed=0;
        for(int i=0;i<open.length;i++){
            int x=i%PITCH,y=i/PITCH;
            if((y<16&&x>=16&&x<48||y>=16&&y<32&&x<64)&&open[i]>>>24!=255)
                throw new AssertionError("Hole in head "+code);
            if(open[i]==closed[i])continue;
            if(x<17||x>30||y<22||y>25)throw new AssertionError("Outside lids "+code+" "+x+","+y);
            changed++;
        }
        if(changed<6)throw new AssertionError("Missing blink "+code);
    }
    private static void acting(Path out)throws Exception{
        int width=1330,height=766;
        var board=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        var g=board.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(INK);g.fillRect(0,0,width,height);
        label(g,39,44,25,"喜怒哀乐",LIGHT);
        label(g,183,44,16,"同一副面孔下的眉眼与口型",FINE);
        label(g,width-243,43,15,"方块与王冠    /    人物志",PAPER);
        g.setColor(RULE);g.drawLine(38,66,width-38,66);
        String[] states={"平静","眨眼","说话","开口","迎战","受伤","微笑","难过","疑惑","惊讶"};
        String[] roles={"新兵","风笛手","铁匠","船匠","旅伴"};
        int[] codes={Visage.preset(0),Visage.preset(1),Visage.preset(14),Visage.preset(10),-24};
        for(int p=0;p<states.length;p++){
            int x=109+p*119;
            label(g,x+35,101,17,states[p],PAPER);
            for(int j=0;j<roles.length;j++){
                int y=118+j*127;
                if(p==0)label(g,35,y+63,16,roles[j],FINE);
                int code=codes[j];
                var face=code<0?VisagePaint.paintNamed(-code,p):VisagePaint.paint(code,p);
                g.setColor(RULE);g.drawRect(x-1,y-1,113,113);
                pixels(g,face,16,16,16,16,x,y,7);
            }
        }
        g.dispose();
        ImageIO.write(board,"png",out.resolve("expressions.png").toFile());
    }
    private static void compare(Path out,Path previous)throws Exception{
        int width=1328,height=639;
        var board=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);
        var g=board.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(INK);g.fillRect(0,0,width,height);
        label(g,38,46,26,"旅人小像",LIGHT);
        label(g,178,45,16,"八位旅伴的正脸   /   暂不戴帽饰与立体发须",FINE);
        label(g,width-232,44,15,"方块与王冠   /   人物志",PAPER);
        g.setColor(RULE);g.drawLine(38,67,width-38,67);
        String[] labels={"初版皮肤","上版细绘","新版方脸","新版交谈"};
        String[] subs={"8 × 8","0.3.2  ·  增强","0.3.3  ·  平时","表情与口型"};
        for(int j=0;j<4;j++){
            int y=89+j*137;
            label(g,38,y+55,20,labels[j],j<2?PAPER:LIGHT);
            label(g,38,y+80,15,subs[j],FINE);
            for(int i=0;i<8;i++){
                int x=179+i*140;
                g.setColor(RULE);g.drawRect(x-1,y-1,113,113);
                if(j<2){
                    Path src=j==0?Path.of("src/main/resources"):previous;
                    var img=ImageIO.read(src.resolve("assets/blockcrown/textures/entity/face_"+(24+i)+".png").toFile());
                    int s=img.getWidth()/8;
                    for(int u=0;u<s;u++)for(int v=0;v<s;v++){
                        g.setColor(new Color(img.getRGB(u+s,v+s)));int k=112/s;
                        g.fillRect(x+u*k,y+v*k,k,k);
                    }
                }else{
                    int pose=j==2?0:new int[]{6,2,4,8,9,3,6,5}[i];
                    pixels(g,VisagePaint.paintNamed(24+i,pose),16,16,16,16,x,y,7);
                }
            }
        }
        g.dispose();ImageIO.write(board,"png",out.resolve("compare.png").toFile());
    }
    public static void main(String[] args)throws Exception{
        if(args.length<1||args.length>2)throw new IllegalArgumentException("FaceStudies <output-directory> [older-paintings]");
        var out=Path.of(args[0]);Files.createDirectories(out);
        for(int i=0;i<Visage.PRESETS;i++)test(Visage.preset(i));
        for(int f=0;f<Visage.FIELDS;f++)
            for(int v=0;v<Visage.count(f);v++)test(Visage.set(1,f,v));
        for(int i=0;i<512;i++)test(Visage.random(i*175L+731));
        art(out,true);
        art(out,false);acting(out);
        if(args.length==2)compare(out,Path.of(args[1]));
        System.out.println("FACE_STUDIES_OK");
    }
}
