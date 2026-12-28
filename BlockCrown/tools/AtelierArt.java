import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Twilight Iron & Flax. The cloth and iron workshop.
 * New pixels are laid down directly at the target resolution. No external
 * texture input. Coordinates for the modular kit are given in Regalia.Shape.
 */
public final class AtelierArt {
    private static Path root;
    private static int written;
    private static final int N=32;
    private static final String[] DYES={"white","orange","magenta","light_blue","yellow","lime","pink","gray",
        "light_gray","cyan","purple","blue","brown","green","red","black"};
    // Natural dyes. Leave the upper end of the range free for sunlight.
    private static final int[] TONE={0xe4d5b6,0xbd7135,0x995372,0x6284a0,0xd1a342,0x8f9f4b,0xbb7e70,0x525254,
        0xaaa69a,0x2e706d,0x674260,0x344e79,0x67432d,0x526d41,0x9b382e,0x282423};
    private static final int[] C={
        0x6e716e,0x848b8b,0xb0b8b5,0x414649,0xbc9045,0x563427,0x915831,0xc9af82,
        TONE[14],TONE[9],TONE[13],TONE[10],TONE[4],0x50443d,0xe2ceb2,0x875532,
        0x38271e,0x677862,0xa56b39,0xd3c8a3,0xa44b31,0x342321,0x74412e,0xad8350,
        0x392920,0x876247,0xa29a88,0x2b2528,0x25211e,0xd6d4c7,0x855136,0xbe8f67,
        TONE[3],TONE[11],TONE[1],TONE[12],0x493d71,0xabafa9,0x3c2b20,0xd6b872
    };
    private static final int INK=0x2d2826,DEEP=0x3d4245,TIN=0x777c78,PALE=0xb7b3a1,
        RUSSET=0x67432e,BRASS=0xba8941,STRAW=0xe6bb68;
    static int clip(int c){return Math.min(255,Math.max(0,c));}
    static int rgb(int r,int g,int b){return clip(r)<<16|clip(g)<<8|clip(b);}
    static int shade(int c,int k){return rgb((c>>16&255)+k,(c>>8&255)+k,(c&255)+k);}
    static int mix(int a,int b,int p){
        int q=100-p;
        return rgb(((a>>16&255)*q+(b>>16&255)*p+50)/100,
                   ((a>>8&255)*q+(b>>8&255)*p+50)/100,((a&255)*q+(b&255)*p+50)/100);
    }
    static int dice(int x,int y,int salt,int n){
        int h=x*0x7f4a7c15+y*0x1c69b3f5+salt*0x3c6ef373;
        h=(h^(h>>>16))*0x85ebca6b;h=(h^(h>>>13))*0xc2b2ae35;
        return ((h^(h>>>16))&0x7fffffff)%n;
    }
    static int grain(int x,int y,int salt,int d){return dice(x,y,salt,d*2+1)-d;}
    static int mod(int value,int repeat){return Math.floorMod(value,repeat);}
    static int edge(int x,int n){return Math.min(x,n-1-x);}
    static double wave(int v,int span){return Math.cos((2.0*Math.PI/span)*v);}
    static BufferedImage canvas(int n){return new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);}
    static void put(BufferedImage out,int x,int y,int color){
        if(x>=0&&y>=0&&x<out.getWidth()&&y<out.getHeight())out.setRGB(x,y,0xff000000|color);
    }
    static void fill(BufferedImage out,int x,int y,int w,int h,int color){
        for(int i=0;i<w;i++)for(int j=0;j<h;j++)put(out,x+i,y+j,color);
    }
    static void line(BufferedImage im,int x,int y,int xx,int yy,int c){
        int dx=Math.abs(xx-x),sx=x<xx?1:-1,dy=-Math.abs(yy-y),sy=y<yy?1:-1,e=dx+dy;
        for(;;){put(im,x,y,c);if(x==xx&&y==yy)break;
            int twice=e*2;if(twice>=dy){e+=dy;x+=sx;}if(twice<=dx){e+=dx;y+=sy;}}
    }
    private static void save(BufferedImage im,String namespace,String key)throws Exception{
        Path file=root.resolve("assets/"+namespace+"/textures/"+key+".png");
        Files.createDirectories(file.getParent());
        if(!ImageIO.write(im,"png",file.toFile()))throw new java.io.IOException(key);
        written++;
    }
    static void block(BufferedImage im,String name)throws Exception{save(im,"minecraft","block/"+name);}
    static void item(BufferedImage im,String name)throws Exception{save(im,"minecraft","item/"+name);}

    // A broken twill, not a separate framed panel for every metre of flag.
    static int yarn(int x,int y,int id,boolean banner){
        int rib=mod(x+((x/8&1)==0?y:-y),4);
        int warp=(x%2==0?-2:2)+(rib==0?5:rib==3?-3:0);
        int slub=grain(x/2,y,id+22,3)+grain(x,y/5,id+3,2);
        int crease=(int)Math.round(2.8*wave(x+id,16)+2.4*wave(x*3-y+id,32)+2.0*wave(2*y+x,32));
        return warp+slub+(banner?crease:crease/2);
    }
    static BufferedImage cloth(int id){
        var im=canvas(N);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int own=yarn(x,y,id,true);
            int faded=grain(x/4,y/4,id+38,2);
            put(im,x,y,shade(TONE[id],own+faded));
        }
        return im;
    }

    // Leaded lozenges and green bottle glass. Keep holes truly transparent
    // for thin glass, and use the original tinted block's translucent pass.
    static BufferedImage glass(int id){
        var im=canvas(N);
        int tone=id<0?0x72918a:mix(TONE[id],0x687e77,24);
        boolean dark=id==15,amber=id==1||id==4;
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int a=mod(x+y,16),b=mod(x-y,16),u=(x+y)/16,v=Math.floorDiv(x-y,16);
            int px=Math.min(a,b),q=Math.min(16-a,16-b);
            int col=shade(tone,grain(mod(u+2*v,4),mod(u+v,2),39,9)+grain(x/3,y/3,9,3));
            int alpha=id<0?0:dark?147:amber?125:104;
            if(px==0){alpha=248;col=shade(0x373932,grain(x,y,id+53,4));}
            else if(q==1){alpha=167;col=0x858574;}
            else if(px==1&&q<8){col=mix(col,0xfdeacb,15);alpha+=13;}
            else if(a==4&&b>=4&&b<9&&((u+v)&1)==0){alpha+=18;col=mix(col,0xd0d8c9,19);}
            if(px==0&&q==16){alpha=255;col=0x736248;}
            if(id<0&&alpha<135)alpha=0;
            im.setRGB(x,y,alpha<<24|col);
        }
        return im;
    }
    static BufferedImage lamp(int base,int metal,boolean ribs){
        var im=canvas(N);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int i=edge(x,N),j=edge(y,N),e=Math.min(i,j);
            int t=grain(x,y,342,3)+grain(x/3,y/2,3,5);
            int v=shade(base,Math.min(18,2*e)-12+t);
            int arch=Math.abs(i+j-12);
            if(e==0||e==2||e==3)v=shade(metal, e==2?33+t: t-7);
            else if(e==1)v=shade(metal,14+t);
            else if(ribs&&(i==15||j==15||arch==0))v=shade(metal,15+t);
            if(i==j&&i==1)v=BRASS;
            put(im,x,y,v);
        }
        return im;
    }
    static BufferedImage lantern(){
        var im=canvas(N);
        // Body, cover and foot follow the lantern model's UV charts.
        for(int y=0;y<30;y++)for(int x=0;x<12;x++){
            int i=edge(x,12),t=grain(x,y,69,5);
            int c=shade(DEEP,t);
            if(y>=4&&y<18){
                int j=edge(y-4,14);
                if(i>0&&j>1)c=mix(0xbd662a,0xfbc268,Math.min(95,10+i*7+j*6));
                if(i==0||j==0)c=shade(DEEP,t);
                else if(j==1||i==1)c=shade(j==1?0x9d6e3a:0x5a4637,t);
                else if((i==2&&j==2)||(i==3&&j==2)||(i==2&&j==3))c=0x94542d;
                else if(i==5&&j==6&&y==10)c=0xffe6aa;
                if(i==1&&j==1)c=STRAW;
            }else if(y>=18){
                int j=edge(y-18,12);
                c=shade(i<1||j<1?DEEP:i+j>=9?BRASS:0x674b32,t);
            }else if(y==1||y==3)c=shade(0x8e663a,t);
            put(im,x,y,c);
        }
        for(int y=1;y<25;y++)for(int x=22;x<28;x++){
            int h=(y+1)%8,u=edge(x-22,6);
            if(u<2||h<2)put(im,x,y,u==0?DEEP:TIN);
        }
        return im;
    }
    static BufferedImage links(boolean bars){
        var im=canvas(N);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int t=grain(x,y,73,4),c=-1;
            if(bars){
                int u=mod(x+6,11),v=mod(y+2,16);
                if(v<=2)c=v==0?TIN:v==1?0x555753:0x383733;
                if(u<3)c=u==0?0x81847c:u==1?0x51534e:0x383936;
                if(u==1&&v==1)c=0x957148;
            }else if(x<12){
                int xx=x%6,v=mod(y+(x>=6?8:0),16);
                if(v<=10){
                    int e=edge(xx,6);
                    if(v==0||v==10){if(e>0)c=TIN;}
                    else if(v==1||v==9||e<2)c=e==0?DEEP:TIN;
                }
                if((v<3||v>7)&&(xx==2||xx==3))c=xx==2?0x8a8880:0x424641;
            }
            if(c>=0)put(im,x,y,shade(c,t));
        }
        return im;
    }
    static BufferedImage iron(int base,int strike){
        var im=canvas(N);
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int i=edge(x,N),j=edge(y,N);
            int n=grain(x/2,y/2,5,4)+grain(x,y,64,4);
            int shade=n+(int)(5*wave(x+y*2,32)+3*wave(y+4,16));
            if(strike>0){
                if(Math.min(i,j)==0)shade-=17;
                if(Math.min(i,j)==1)shade+=14;
                if((i==3||i==4)&&(j==3||j==4))shade+=i==j?-12:18;
            }
            if(dice(x/3,y,25,74)==0)shade+=13;
            put(im,x,y,shade(base,shade));
        }
        return im;
    }

    // 128 by 64 pixels per swatch. A 16-model-unit height now occupies
    // 32 texels. Keep the swatches at the same normalized UV addresses.
    private static int fabric(int id,int x,int y){
        int color=C[id],n=grain(x,y,230+id,3),k=n;
        if(id==0){
            // Linked rows of alternating half rings, no actual transparent holes.
            int u=mod(x+2*(y/3),5),v=mod(y,3);
            k+=(v==0?(u<3?-19:4):v==1?(u==0||u==3?19:-14):(u<3?11:-7))+grain(x/6,y/6,8,3);
        }else if(id<=4||id==18){
            int seam=mod(x+(y/6)+3*(x/17),27);
            int polish=(int)(8*wave(x+y/6,17)+5*wave(x-y/5,9)+3*wave(y,13));
            k+=polish+grain(x/5,y/4,75,5);
            if(seam==2)k+=8;
            if(seam==0&&y%18<9)k-=5;
            if(dice(x+y,y/4,91,77)==1)k+=14;
            if(id==1&&dice(x/4,y/3,13,57)==0)color=mix(color,0x765038,19);
            if(id==2&&mod(x+y,26)<2)k+=12;
        }else if(id==5||id==6||id==16){
            // Tanned hides with a few light scratches.
            k+=grain(x/3,y/4,3,6)+grain(x,y/3,9,3);
            if(mod(y,13)==1&&x%5<3)k+=9;
            if(mod(y,13)==0)k-=6;
            if(dice(x+y,y/5,21,60)==0)k+=13;
        }else if(id==15){
            k+=grain(x/3,y/12,97,8)+grain(x,y/15,99,5)+(x%8==2?6:0);
        }else if(id==14){
            int length=dice(x/2,y/6,839,4);
            k+=grain(x/2,(y+length)/6,118,15)+grain(x,y,129,7);
            if((y+length)%6==0)k-=18;
        }else if(id>=21&&id<28){
            k+=grain(x/2,y/9,89,8)+grain(x,y/14,98,7);
        }else if(id==30){
            int a=mod(x+y,10),b=mod(x-y,10);
            k+=a==0||b==0?-21:a==1||b==1?5:9;
        }else{
            k+=yarn(x,y,id,false)+(int)(4*wave(x,11))+grain(x/5,y/5,133,4);
        }
        return shade(color,k);
    }
    private static void kit()throws Exception{
        var cloth=new BufferedImage(512,1024,BufferedImage.TYPE_INT_ARGB);
        for(int id=0;id<C.length;id++){
            int x0=(id%4)*128,y0=(id/4)*64;
            for(int y=0;y<64;y++)for(int x=0;x<128;x++)
                put(cloth,x0+x,y0+y,fabric(id,x,y));
        }
        // Item metal is an independent eight-row chart with the same first 32 swatches.
        save(cloth.getSubimage(0,0,512,512),"blockcrown","item/steel");
        for(int id:new int[]{8,9,10,11,12,13,32,33,34,35}){
            int sx=(id%4)*128,sy=(id/4)*64;
            // The long cloak's rear occupies (12.44,1.72)..(22.44,1.72+h).
            // Sun-bleached folds. The player-only patch is a separate shape.
            for(int x=25;x<45;x++)for(int y=4;y<43;y++){
                int ox=x-25;
                int fold=(int)(6*wave(ox+1,7)+4*wave(ox,19))+Math.max(0,y-21)/3;
                int c=shade(fabric(id,x,y),fold);
                if(y==39)c=mix(c,0x997239,52);
                if(y==40&&ox%3!=0)c=mix(c,0xe8cd94,54);
                put(cloth,sx+x,sy+y,c);
            }
        }
        save(cloth,"blockcrown","entity/drapery");
    }

    private static void rivet(BufferedImage im,int x,int y,int color){
        fill(im,x,y,2,2,shade(color,-20));put(im,x,y,shade(color,25));put(im,x+1,y,color);
    }
    private static BufferedImage shield(){
        var im=canvas(128);
        for(int y=0;y<46;y++)for(int x=0;x<52;x++){
            int c=shade(DEEP,grain(x,y,97,5));
            int x0=x>=28?28:2,u=x-x0,v=y-2;
            if(y>=2&&u>=0&&u<24){
                int i=edge(u,24),j=edge(v,44);
                int t=grain(u,v,23,5)+grain(u,v/12,56,9)+grain(u/6,v/22,19,8);
                c=shade(0x855436,t);
                if(u%6==0)c=shade(0x553628,t/2);
                // A campaign shield is shared by both sides. Its wood, straps and
                // umbo are undecorated so it never claims the wrong allegiance.
                if(x0==2&&i>=2&&j>=2){
                    int wear=dice(u/2,v/3,61,47);
                    int oil=shade(0x694129,t/2-3*(u/6));
                    if(wear>2)c=mix(c,oil,u%6==0?23:54);
                    if((u+2*v==63||u+2*v==64)&&u>=13&&u<=18)c=mix(c,0xb28052,55);
                    if((u==5||u==18)&&j>6)c=mix(c,0x332c24,36);
                }
                if(i==0||j==0)c=shade(DEEP,t/3);
                else if(i==1||j==1)c=shade(0x918667,t/3);
                else if(j==4||x0==28&&(j==12||j==13))c=shade(0x574537,t/3);
                if((v==4||v==39)&&u>=3&&u<21)c=shade(0x454543,t/3);
                int d=(2*u-23)*(2*u-23)+(2*v-43)*(2*v-43);
                if(x0==2&&d<=64)c=shade(d>40?DEEP:d>13?TIN:PALE,t/2);
            }
            put(im,x,y,c);
        }
        for(int sx:new int[]{2,28})for(int v:new int[]{5,40})for(int u:new int[]{3,18})
            rivet(im,sx+u,v,BRASS);
        for(int x=52;x<84;x++)for(int y=0;y<28;y++)
            put(im,x,y,shade(0x67402a,grain(x,y/6,551,9)+(y%5==0?15:0)));
        return im;
    }
    // All items are drawn on a 32-unit square. Their diagonal goes from the
    // hand in the bottom-left toward the tip in the top-right.
    static void blade(BufferedImage im,int x,int y,int len,int radius,int base){
        for(int p=0;p<len;p++){
            int w=Math.min(radius,len-p-1);
            for(int j=-w;j<=w;j++){
                int c=Math.abs(j)==w?shade(base,-35):j==0?shade(base,38):j<0?shade(base,19):shade(base,-9);
                put(im,x+p,y-p+j,c);
            }
        }
    }
    static BufferedImage sword(int base,int detail){
        var im=canvas(N);
        blade(im,2,29,8,2,0x754328);
        blade(im,9,22,21,3,base);
        for(int s=-1;s<=1;s++){
            line(im,4,17+s,14,27+s,s==0?detail:0x503c2c);
        }
        line(im,4,16,4,19,detail);line(im,12,27,15,27,detail);
        line(im,5,18,9,22,shade(detail,20));
        fill(im,8,21,3,3,0x563f29);rivet(im,8,21,detail);
        fill(im,1,27,4,4,INK);rivet(im,2,28,detail);
        for(int p=0;p<3;p++)line(im,3+2*p,26-2*p,5+2*p,28-2*p,0x9b6743);
        return im;
    }
    static BufferedImage axe(int blade,int handle){
        var im=canvas(N);
        for(int j=-2;j<=2;j++)line(im,2,28+j,26,4+j,shade(handle,15-j*9));
        for(int i=0;i<9;i+=2)line(im,2+i,27-i,4+i,29-i,0x512e1d);
        for(int k=0;k<12;k++){
            int first=k<3?14-k:k<7?11-k/2:8-(k-6)/2;
            int end=k<6?20+k:20+(10-k);
            int rise=2+Math.max(k-8,0);
            for(int u=first;u<=end;u++)put(im,u,k+rise,shade(blade,
                (u==first||k==0)?-36:u<first+3?42:u<first+6?19:grain(k,u,33,7)-12));
        }
        for(int j=-2;j<=2;j++)line(im,23,7+j,28,12+j,shade(blade,j*9-18));
        for(int j=0;j<3;j++)line(im,19+j,6,24+j,11,shade(DEEP,j*9));
        rivet(im,21,8,BRASS);
        return im;
    }

    static BufferedImage bow(int pull){
        var im=canvas(N);
        int lo=1+pull,hi=30-pull;
        int a=lo,b=hi;
        for(int step=0;step<=28;step++){
            double phi=Math.PI*step/56;
            int i=(int)Math.round(lo+(hi-lo)*Math.sin(phi));
            int j=(int)Math.round(lo+(hi-lo)*Math.cos(phi));
            int wood=step==2||step==26||step==10||step==18?BRASS:Math.abs(step-14)<=3?0x462d20:0x835637;
            line(im,a,31-b,i,31-j,wood);
            put(im,i-1,31-j,shade(wood,-20));put(im,i,32-j,shade(wood,-23));
            put(im,i,30-j,shade(wood,26));
            if(step%2==0&&Math.abs(step-14)<=3)put(im,i,31-j,0x9d6736);
            a=i;b=j;
        }
        // String joins the tips of the stave, with a separate drawn nock.
        int n=15-4*pull;
        line(im,lo,31-hi,n,31-n,0xcdbe98);
        line(im,n,31-n,hi,31-lo,0xcdbe98);
        if(pull>0){
            int m=Math.min(30,n+24);
            line(im,n,31-n,m,31-m,0xc5a064);line(im,n,32-n,m,32-m,0x82562d);
            blade(im,m-3,34-m,4,2,0x949d9c);
            for(int i=0;i<4;i++){put(im,n+i,29-n-i,0xd6cdb1);put(im,n+i+1,32-n-i,0xd6cdb1);}
        }
        return im;
    }
    public static void main(String[] args)throws Exception{
        Locale.setDefault(Locale.ROOT);
        if(args.length!=1)throw new IllegalArgumentException("Expected a pack root");
        root=Path.of(args[0]);
        for(int i=0;i<DYES.length;i++){
            block(cloth(i),DYES[i]+"_wool");
            block(glass(i),DYES[i]+"_stained_glass");
        }
        block(glass(-1),"glass");block(lantern(),"lantern");
        block(lamp(0xe8af5b,0x7c482a,true),"shroomlight");
        block(lamp(0xaad1bb,0x385854,true),"sea_lantern");
        block(lamp(0xedc279,0x8c633a,true),"ochre_froglight_side");
        block(lamp(0xedd195,0x8c633a,false),"ochre_froglight_top");
        block(links(true),"iron_bars");block(links(false),"chain");
        block(iron(0xb89148,1),"gold_block");
        block(iron(0x939894,1),"iron_block");block(iron(0x50504d,0),"anvil");
        block(iron(0x61635e,0),"anvil_top");
        block(iron(0xaf8342,0),"raw_gold_block");
        save(shield(),"minecraft","entity/shield_base_nopattern");
        item(sword(0x929a9b,BRASS),"iron_sword");
        item(sword(0x70716a,0x9e8360),"stone_sword");
        item(sword(0x95623b,0x7a4628),"wooden_sword");
        item(axe(0x858f90,0x80502f),"iron_axe");
        item(axe(0x815332,0x694027),"wooden_axe");
        item(bow(0),"bow");
        for(int i=0;i<3;i++)item(bow(i+1),"bow_pulling_"+i);
        kit();
        System.out.println("AtelierArt • "+written+" original textures");
    }
}
