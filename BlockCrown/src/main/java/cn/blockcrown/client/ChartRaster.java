package cn.blockcrown.client;

import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Provinces;
import cn.blockcrown.sim.HarbourPlan;
import cn.blockcrown.sim.FerryPlan;
import cn.blockcrown.sim.Realm;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** A relief engraving made from the exact same elevation and shore functions used by the generator. */
final class ChartRaster {
    static final int SCALE=5,WIDTH=Terrain.W*SCALE,HEIGHT=Terrain.H*SCALE;
    private final Terrain.Atlas atlas;
    private final long seed;
    private static volatile ChartRaster last;
    private final int[] pixels;
    private static ResourceLocation textureId;
    private static long textureSeed;
    // Never move the GL upload to the worker. Only the immutable chart pixels are prepared there.
    static void prepare(long seed){
        var chart=last;
        if(chart==null||chart.seed!=seed)
            java.util.concurrent.CompletableFuture.runAsync(()->forSeed(seed),net.minecraft.Util.backgroundExecutor());
    }
    ResourceLocation bind(){
        if(textureId!=null&&textureSeed==seed)return textureId;
        release();
        var chart=texture();
        chart.setFilter(true,false);
        textureSeed=seed;
        textureId=Minecraft.getInstance().getTextureManager().register("blockcrown_chart",chart);
        return textureId;
    }
    static void release(){
        if(textureId!=null)Minecraft.getInstance().getTextureManager().release(textureId);
        textureId=null;
    }
    static ChartRaster forSeed(long seed) {
        var chart=last;
        if(chart!=null&&chart.seed==seed)return chart;
        synchronized(ChartRaster.class){
            if(last==null||last.seed!=seed)last=new ChartRaster(seed);
            return last;
        }
    }
    ChartRaster(long seed) {
        this.seed=seed;
        atlas=Terrain.atlas(seed);
        BufferedImage img=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_ARGB);
        pixels=((DataBufferInt)img.getRaster().getDataBuffer()).getData();
        int[] north=new int[WIDTH];
        for(int py=0;py<HEIGHT;py++){
            int west=0;
            double y=(py+.5)/SCALE-.5;
            for(int px=0;px<WIDTH;px++){
                double x=(px+.5)/SCALE-.5;
                int i=py*WIDTH+px,t=atlas.land(px/SCALE,py/SCALE);
                double wet=atlas.water(x,y);
                int h=Math.round((float)atlas.surface(x,y));
                int grain=Terrain.hash(seed+1,px,py)%31-15;
                double pigment=Terrain.noise(seed+5,px,py,48)-.5;
                int delta=(int)(grain*.63+pigment*23);
                int color;
                if(wet<=0){
                    color=mix(0x8CA69B,0x456D76,Math.min(1,-wet*.41));
                    if(wet>-.22)color=0x47625B;
                    else if(wet>-.53)color=0xA7B7A0;
                    else if(wet<-1&&(int)(-wet*4.8)%17==0)delta+=11;
                    if((py+3*(px/16))%11==1&&Terrain.hash(seed+63,px/14,py)%7<2)delta+=23;
                }else{
                    int dx=px==0?0:h-west,dy=py==0?0:h-north[px];
                    double sun=Math.max(-1,Math.min(1,(dx*.65+dy*.78)*.16));
                    int meadow=mix(0xD5C599,0xBDAF72,Terrain.noise(seed+45,x,y,7));
                    // Watercolour the margins of a grove instead of outlining a grid square.
                    double u=x+pigment*.37,v=y+(Terrain.noise(seed+18,px,py,9)-.5)*.48;
                    int ix=(int)Math.floor(u),iz=(int)Math.floor(v);
                    double a=u-ix,b=v-iz;
                    int nw=atlas.land(ix,iz),ne=atlas.land(ix+1,iz),sw=atlas.land(ix,iz+1),se=atlas.land(ix+1,iz+1);
                    double trees=coverage(Terrain.FOREST,nw,ne,sw,se,a,b);
                    double sand=coverage(Terrain.SAND,nw,ne,sw,se,a,b);
                    if(trees>0)meadow=mix(meadow,0x849064,trees);
                    if(sand>0)meadow=mix(meadow,0xDCB677,sand);
                    if(Terrain.noise(seed+9,x,y,3)>.78&&h<146)meadow=mix(meadow,0xBD9049,.29);
                    color=mix(meadow,0x95866D,(h-128)/107.);
                    if(h>=215)color=mix(color,0xECE4CF,(h-215)/103.);
                    double region=Provinces.sample(x,y),strength=region-(int)region;
                    color=switch((int)region){
                        case Provinces.FROST->mix(color,mix(0xdddaca,0x829895,trees*.83),strength*(h>150?.75:.55));
                        case Provinces.COAST->mix(color,mix(0xd0c594,0x769778,trees),strength*.32);
                        case Provinces.DUNES->mix(color,mix(0xce985e,0xebc483,sand),strength*(h>210?.38:.62));
                        case Provinces.COPSE->mix(color,mix(0xc7a557,0x99643c,trees),strength*.54);
                        default->color;
                    };
                    if(wet<.4)color=mix(0xF3D69A,color,wet*2.5);
                    delta+=Math.round((float)(sun*(h<130?25:47)));
                    if(h>138&&((h/21!=west/21&&px>0)||(h/21!=north[px]/21&&py>0)))delta-=16;
                    if(h>132&&sun<-.15&&Math.floorMod(px+py+grain/8,6)==0)delta-=18;
                    if(h<129&&t==Terrain.PLAIN&&Terrain.hash(seed+2,px/17,py/18)%9==0&&(px+py/2)%4==0)delta-=12;
                }
                int edge=Math.min(Math.min(px,WIDTH-1-px),Math.min(py,HEIGHT-1-py));
                if(edge<25)delta-=(25-edge)*2;
                west=north[px]=h;
                pixels[i]=0xFF000000|tone(color,delta);
            }
        }
        trees();
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        for(int pass=0;pass<2;pass++){
            g.setColor(pass==0?new Color(84,54,31,160):new Color(250,221,157,225));
            g.setStroke(new BasicStroke(pass==0?3f:1.65f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            for(int j=0;j<Terrain.H;j++)for(int i=0;i<Terrain.W;i++){
                int links=atlas.connections(i,j);
                for(int bit=5;bit<9;bit++){
                    if((links&(1<<bit))==0)continue;
                    double x=(i+.5)*SCALE,y=(j+.5)*SCALE;
                    g.draw(new Line2D.Double(x,y,x+(bit%3-1)*SCALE,y+(bit/3-1)*SCALE));
                }
            }
        }
        for(int row:Terrain.Atlas.FORDS){
            int x=atlas.crossingX(row)*SCALE+SCALE/2,y=row*SCALE+SCALE/2;
            g.setColor(new Color(0x513924));g.fillRect(x-10,y-3,21,7);
            g.setColor(new Color(0xDFC39B));g.fillRect(x-10,y-1,21,3);
            g.setColor(new Color(0x8B6447));
            for(int i=-9;i<10;i+=3)g.drawLine(x+i,y-2,x+i,y+2);
        }
        crossing(g,atlas.ferry(FerryPlan.CLIFF));
        crossing(g,atlas.ferry(FerryPlan.SAIL));
        var port=Realm.PLACES[HarbourPlan.SITE];
        int ax=port.x()*SCALE+SCALE/2;
        int ay=(int)Math.round((port.y()+.5+HarbourPlan.VESSEL/(double)Terrain.SCALE)*SCALE);
        for(int pass=0;pass<2;pass++){
            g.setStroke(new BasicStroke(pass==0?3.35f:1.33f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.setColor(pass==0?new Color(28,56,61,201):new Color(247,224,170));
            g.drawOval(ax-2,ay-7,4,4);
            g.drawLine(ax,ay-3,ax,ay+6);g.drawLine(ax-3,ay-1,ax+3,ay-1);
            g.drawArc(ax-6,ay-2,12,8,180,180);
            for(int d=-1;d<=1;d+=2)g.drawLine(ax+6*d,ay+2,ax+4*d,ay+3);
        }
        g.dispose();
    }
    /** A hairline symbol for sub-tile water. The ford, bends and banks are
     * projected from their actual block coordinates, not from a site icon. */
    private static void crossing(Graphics2D g,FerryPlan p){
        double scale=SCALE/(double)Terrain.SCALE;
        double x=(Terrain.gridX(p.x)+.5)*SCALE,y=(Terrain.gridY(p.z)+.5)*SCALE;
        var outline=new Path2D.Double();
        for(int side:new int[]{1,-1})for(int i=-45;i<=45;i+=3){
            double u=i*side;
            double v=p.bend(u)+side*p.width(u)*1.4;
            if(side==1&&i==-45)outline.moveTo(x+u*scale,y+v*scale);
            else outline.lineTo(x+u*scale,y+v*scale);
        }
        outline.closePath();
        g.setStroke(new BasicStroke(.95f));
        g.setColor(new Color(0x354f4c));g.draw(outline);
        g.setColor(new Color(0x6e9b98));g.fill(outline);
        g.setColor(new Color(0x493622));g.setStroke(new BasicStroke(2.3f));
        g.draw(new Line2D.Double(x,y-2.05,x,y+2.05));
        g.setColor(new Color(0xf2cb89));g.setStroke(new BasicStroke(1.1f));
        g.draw(new Line2D.Double(x,y-2.2,x,y+2.2));
    }
    private static double coverage(int t,int nw,int ne,int sw,int se,double a,double b){
        return ((nw==t?1-a:0)+(ne==t?a:0))*(1-b)+((sw==t?1-a:0)+(se==t?a:0))*b;
    }
    private static int mix(int a,int b,double w){
        w=Math.max(0,Math.min(1,w));int f=(int)(w*256),k=256-f;
        int rb=((a&0xff00ff)*k+(b&0xff00ff)*f)>>>8;
        int g=((a&0xff00)*k+(b&0xff00)*f)>>>8;
        return (rb&0xff00ff)|(g&0xff00);
    }
    private static int tone(int c,int n) {
        int r=Math.min(255,Math.max(0,(c>>16)+n)),g=Math.min(255,Math.max(0,((c>>8)&255)+n));
        return r<<16|g<<8|Math.max(0,Math.min(255,(c&255)+n));
    }
    private void trees(){
        for(int y=2;y<Terrain.H-2;y++)for(int x=1;x<Terrain.W-1;x++) {
            if(atlas.land(x,y)!=Terrain.FOREST)continue;
            int n=Terrain.hash(seed+5,x,y);
            if(n%10<5)continue;
            int u=x*SCALE+n/21%5,v=y*SCALE+n/7%5,h=4+n%4;
            int zone=(int)Provinces.sample(x,y);
            int shade=zone==Provinces.FROST?0xff3e5959:zone==Provinces.COPSE?0xff6f4931:n%2==0?0xff415441:0xff46523B;
            int lit=zone==Provinces.FROST?0xffa0afa4:zone==Provinces.COPSE?0xffba793d:0xff869049;
            pixels[u+v*WIDTH]=0xff514729;
            for(int j=1;j<h;j++){
                int r=(h-j)/3;
                for(int k=-r;k<=r;k++)pixels[u+k+(v-j)*WIDTH]=k<0?lit:shade;
            }
        }
    }
    int cell(int x,int y){return atlas.kind(x,y);}
    DynamicTexture texture() {
        NativeImage out=new NativeImage(WIDTH,HEIGHT,false);
        for(int y=0;y<HEIGHT;y++)for(int x=0;x<WIDTH;x++){
            int c=pixels[x+y*WIDTH];
            out.setPixelRGBA(x,y,0xFF000000|(c<<16)|(c&0xff00)|((c>>>16)&255));
        }
        return new DynamicTexture(out);
    }
}
