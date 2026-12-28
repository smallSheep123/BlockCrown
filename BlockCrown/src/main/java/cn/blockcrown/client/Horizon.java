package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Provinces;
import cn.blockcrown.sim.ForestCanopy;
import cn.blockcrown.sim.HarbourPlan;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.concurrent.CompletableFuture;

/**
 * A concentric, depth-tested far surface for the campaign dimension. Rebuilt on a worker when
 * crossing a sector, never reads chunks, entities, player or render objects from that worker.
 * Nearby blocks draw in front of it using the normal Minecraft depth range.
 */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class Horizon {
    private static final int SIDES=300,RINGS=104;
    private static VertexBuffer surface;
    private static final net.minecraft.resources.ResourceLocation GRAIN=BlockCrown.id("textures/terrain/grain.png");
    private static int originX,originZ;
    // BufferBuilder in 1.20.1 allocates six bytes per size unit. Reuse one staging buffer
    // across sector changes instead of repeatedly reserving native memory on the render thread.
    private static BufferBuilder staging;
    private static CompletableFuture<Mesh> worker;
    private static Focus current;
    private static long colors,politicalSeed;
    static void colors(cn.blockcrown.sim.Campaign c){
        long banner=0;int k=0;
        for(var s:c.sites)if(s.town){banner|=(s.faction+1L)<<(4*k);k++;}
        colors=banner;politicalSeed=c.seed;
        LoomStandards.colors(c.seed,banner);
    }
    // A campaign clock continues while walking. The existing field report
    // carries the current town's owner, even if this visit began before a
    // siege resolved. Update just its four bits without reopening the map.
    static void standard(String place,int side){
        if(colors==0||side<0||side>cn.blockcrown.sim.Dominion.AMBER)return;
        int shift=0;
        for(var town:Realm.PLACES)if(town.town()){
            if(town.name().equals(place)){
                long banner=(colors&~(15L<<shift))|((side+1L)<<shift);
                if(banner!=colors){
                    colors=banner;
                    LoomStandards.colors(politicalSeed,banner);
                }
                return;
            }
            shift+=4;
        }
    }
    private record Focus(long seed,int x,int z,int radius,long flags) {
        boolean valid(Focus other){
            return other!=null&&seed==other.seed&&radius==other.radius&&flags==other.flags&&
                    Math.abs(x-other.x)<=Math.max(13,radius/4)&&Math.abs(z-other.z)<=Math.max(13,radius/4);
        }
    }
    private record Mesh(Focus center,float[] points,int[] colors,int[] faces,java.util.List<Solid> landmarks,int seaBed){}
    private static boolean active(Minecraft mc) {
        return mc.level!=null&&mc.hasSingleplayerServer()&&mc.level.dimension().location().equals(BlockCrown.id("marches"));
    }
    @SubscribeEvent public static void mist(ViewportEvent.RenderFog e){
        if(e.getType()!=FogType.NONE||e.getMode()!=FogRenderer.FogMode.FOG_TERRAIN||surface==null)return;
        var mc=Minecraft.getInstance();
        if(!active(mc)||mc.player==null||mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
            ||mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))return;
        float original=e.getFarPlaneDistance();
        if(original<32)return;
        e.setNearPlaneDistance(original*.56f);
        e.setFarPlaneDistance(original*2.75f);
        e.setCanceled(true);
    }
    static void close(){
        if(surface!=null){surface.close();surface=null;}
        NavalWater.close();
        worker=null;current=null;
    }
    @SubscribeEvent public static void draw(RenderLevelStageEvent e) {
        if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS){
            var mc=Minecraft.getInstance();
            if(surface!=null&&current!=null&&active(mc))NavalWater.draw(e,mc,GRAIN,current.radius);
            return;
        }
        if(e.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY)return;
        var mc=Minecraft.getInstance();
        if(!active(mc)){close();return;}
        if(e.getCamera().getFluidInCamera()!=FogType.NONE||mc.player==null||
            mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)||
            mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))return;
        var camera=e.getCamera().getPosition();
        int distance=Math.max(22,(int)(mc.options.getEffectiveRenderDistance()*16*.61));
        var next=new Focus(mc.getSingleplayerServer().getWorldData().worldGenOptions().seed(),
                (int)Math.floor(camera.x),(int)Math.floor(camera.z),distance,colors);
        if(worker!=null&&worker.isDone()){
            if(!worker.isCompletedExceptionally()){
                Mesh mesh=worker.getNow(null);
                if(mesh!=null&&mesh.center.seed==next.seed&&
                    Math.hypot(mesh.center.x-next.x,mesh.center.z-next.z)<distance)upload(mesh);
            }
            worker=null;
        }
        if(!next.valid(current)&&worker==null)worker=CompletableFuture.supplyAsync(()->generate(next));
        if(surface==null||current.seed!=next.seed||Math.hypot(current.x-next.x,current.z-next.z)>distance*.92)return;
        float sun=.25f+.75f*mc.level.getSkyDarken(e.getPartialTick());
        var old=RenderSystem.getShaderColor().clone();
        int oldTexture=RenderSystem.getShaderTexture(0);
        // Leave an infinite perspective depth interval for terrain, without changing chunk culling
        // or camera FOV. Near clipping is much closer than the near plane of vanilla geometry.
        Matrix4f projection=new Matrix4f(e.getProjectionMatrix()).m22(-1).m32(-.056f);
        Matrix4f view=new Matrix4f(e.getPoseStack().last().pose()).translate(
            (float)(current.x-camera.x),(float)-camera.y,(float)(current.z-camera.z));
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(sun,sun,Math.min(1,.07f+sun),1);
        try{
            RenderSystem.setShaderTexture(0,GRAIN);
            surface.bind();
            surface.drawWithShader(view,projection,GameRenderer.getPositionTexColorShader());
        }finally{
            VertexBuffer.unbind();
            RenderSystem.setShaderTexture(0,oldTexture);
            RenderSystem.enableCull();
            RenderSystem.setShaderColor(old[0],old[1],old[2],old[3]);
        }
    }
    private static void upload(Mesh mesh){
        if(staging==null)staging=new BufferBuilder(1_090_000);
        originX=mesh.center.x;originZ=mesh.center.z;
        BufferBuilder builder=staging;
        builder.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        // When the camera pans off a ship the distant ring can arrive before
        // the nearest ocean chunks. The backdrop uses a different near plane.
        // A cone on the real 85-block seabed intersects the opaque ocean floor
        // in depth space. Cap this wet-only backdrop below the swimmers instead.
        if(mesh.seaBed<Terrain.SEA)for(int k=0;k<SIDES;k++){
            int next=(k+1)%SIDES;
            if(mesh.points[k*3+1]!=Terrain.SEA+.7f||mesh.points[next*3+1]!=Terrain.SEA+.7f)continue;
            vertex(builder,mesh,k);vertex(builder,mesh,next);
            for(int i=0;i<2;i++)textured(builder,0,Math.max(mesh.seaBed,Terrain.SEA-12),0,17,46,93);
        }
        for(int j=0;j<RINGS-1;j++)for(int k=0;k<SIDES;k++){
            int n=j*SIDES+k,t=k==SIDES-1?n+1-SIDES:n+1;
            ledge(builder,mesh,n,t);
        }
        for(Solid piece:mesh.landmarks)block(builder,piece);
        var buffer=builder.end();
        if(surface==null)surface=new VertexBuffer(VertexBuffer.Usage.STATIC);
        surface.bind();
        surface.upload(buffer);
        VertexBuffer.unbind();
        current=mesh.center;
    }
    // Use one dominant plane for the whole face. Using a different plane for
    // each vertex would interpolate between unrelated UVs on a steep ridge.
    static final float REPEAT=512f;
    // Pre-baked on the terrain worker. The high byte stores the projection plane;
    // 3 is water (keep the original smooth depth gradient at every vertex).
    private static final int WATER=3;
    private static void ledge(BufferBuilder b,Mesh m,int i,int j){
        int k=j+SIDES,l=i+SIDES,word=m.faces[i],plane=word>>>24;
        if(plane==WATER){
            vertex(b,m,i);vertex(b,m,j);vertex(b,m,k);vertex(b,m,l);return;
        }
        int c=word&0xffffff;float[] a=m.points;
        facet(b,a,i*3,plane,c);facet(b,a,j*3,plane,c);
        facet(b,a,k*3,plane,c);facet(b,a,l*3,plane,c);
    }
    private static int mix4(int a,int b,int c,int d){
        int rb=((a&0xff00ff)+(b&0xff00ff)+(c&0xff00ff)+(d&0xff00ff)+0x20002)>>>2;
        int g=((a&0xff00)+(b&0xff00)+(c&0xff00)+(d&0xff00)+0x200)>>>2;
        return (rb&0xff00ff)|(g&0xff00);
    }
    private static int[] faces(float[] p,int[] base,float[] shade,float[] fog){
        int[] result=new int[SIDES*(RINGS-1)];
        int[] pigment=new int[SIDES],tmp=new int[SIDES];
        float[] light=new float[SIDES],soft=new float[SIDES];
        for(int ring=0;ring<RINGS-1;ring++){
            int start=ring*SIDES;
            for(int n=0;n<SIDES;n++){
                int i=start+n,j=n+1==SIDES?start:i+1,k=j+SIDES,l=i+SIDES;
                int s=i*3,t=j*3,u=k*3,v=l*3;
                float ax=p[u]-p[s],ay=p[u+1]-p[s+1],az=p[u+2]-p[s+2];
                float bx=p[v]-p[t],by=p[v+1]-p[t+1],bz=p[v+2]-p[t+2];
                float nx=Math.abs(ay*bz-az*by),ny=Math.abs(az*bx-ax*bz),nz=Math.abs(ax*by-ay*bx);
                int plane=ny>=.93f*Math.max(nx,nz)?0:nx>nz?1:2;
                if(plane==0&&p[s+1]==Terrain.SEA+.7f&&p[t+1]==p[s+1]&&p[u+1]==p[s+1]&&p[v+1]==p[s+1])plane=WATER;
                result[i]=plane;
                pigment[n]=mix4(base[i],base[j],base[k],base[l]);
                float value=(shade[i]+shade[j]+shade[k]+shade[l])*.25f;
                light[n]=plane==1||plane==2?.5f*(value+1):value;
            }
            // Cylindrical convolution wraps from the last wedge to the first. Don't
            // bleed river colours through the shore or flatten farm boundaries.
            for(int pass=0;pass<2;pass++){
                for(int n=0;n<SIDES;n++){
                    int plane=result[start+n],a=n==0?SIDES-1:n-1,b=n+1==SIDES?0:n+1;
                    if(plane==0||plane==WATER){tmp[n]=pigment[n];soft[n]=light[n];continue;}
                    if(result[start+a]==WATER||result[start+a]==0)a=n;
                    if(result[start+b]==WATER||result[start+b]==0)b=n;
                    tmp[n]=mix4(pigment[a],pigment[n],pigment[n],pigment[b]);
                    soft[n]=(light[a]+2*light[n]+light[b])*.25f;
                }
                int[] old=pigment;pigment=tmp;tmp=old;
                float[] swap=light;light=soft;soft=swap;
            }
            for(int n=0;n<SIDES;n++){
                int i=start+n,plane=result[i];
                if(plane==WATER){result[i]=plane<<24;continue;}
                int j=n+1==SIDES?start:i+1;
                double mist=(fog[i]+fog[j]+fog[i+SIDES]+fog[j+SIDES])*.25;
                double step=(plane==0?.118:.075);
                double value=1+step*Math.max(-3,Math.min(1,Math.round((light[n]-1)/step)));
                int tint=tint(pigment[n],value,mist);
                result[i]=plane<<24|gain(tint>>16)<<16|gain(tint>>8&255)<<8|gain(tint&255);
            }
        }
        return result;
    }
    private static int gain(int c){return Math.min(255,c*29/25);}
    private static void facet(BufferBuilder b,float[] p,int i,int plane,int color){
        float x=p[i],y=p[i+1],z=p[i+2];
        float u=plane==1?z+originZ:x+originX,v=plane==0?z+originZ:-y;
        b.vertex(x,y,z).uv(u/REPEAT,v/REPEAT).color(color>>16,color>>8&255,color&255,255).endVertex();
    }
    private static void vertex(BufferBuilder builder,Mesh m,int i){
        int t=3*i,c=m.colors[i];
        textured(builder,m.points[t],m.points[t+1],m.points[t+2],c>>16&255,c>>8&255,c&255);
    }
    // Water and the base of distant buildings share the same world phase.
    private static void textured(BufferBuilder b,float x,float y,float z,int r,int g,int blue){
        float u=x+originX,v=z+originZ;
        float a=u/REPEAT,t=v/REPEAT;
        b.vertex(x,y,z).uv(a,t).color(Math.min(255,r*29/25),Math.min(255,g*29/25),Math.min(255,blue*29/25),255).endVertex();
    }
    private static int tint(int c,double light,double haze) {
        int r=channel(c>>16&255,178,light,haze);
        int g=channel(c>>8&255,201,light,haze);
        int b=channel(c&255,223,light,haze);
        return r<<16|g<<8|b;
    }
    private static int channel(int c,int sky,double light,double haze){
        return Math.max(0,Math.min(255,(int)(c*light*(1-haze)+sky*haze)));
    }
    /** A roof occupies its own footprint. A wall never lifts neighbouring mountain vertices. */
    private record Solid(float x,float y,float z,float dx,float dz,float height,float peak,int wall,int roof,boolean turned,int faces) {
        Solid(float x,float y,float z,float dx,float dz,float height,float peak,int wall,int roof,boolean turned){
            this(x,y,z,dx,dz,height,peak,wall,roof,turned,ForestCanopy.BOX);
        }
        Solid(float x,float y,float z,float dx,float dz,float height,float peak,int wall,int roof){
            this(x,y,z,dx,dz,height,peak,wall,roof,false);
        }
    }
    private static void quad(BufferBuilder b,int color,float x0,float y0,float z0,float x1,float y1,float z1,
                             float x2,float y2,float z2,float x3,float y3,float z3){
        int r=color>>16&255,g=color>>8&255,blue=color&255;
        textured(b,x0,y0,z0,r,g,blue);
        textured(b,x1,y1,z1,r,g,blue);
        textured(b,x2,y2,z2,r,g,blue);
        textured(b,x3,y3,z3,r,g,blue);
    }
    private static void block(BufferBuilder b,Solid s){
        float x=s.x,z=s.z,y=s.y,r=s.dx,d=s.dz,x1=x-r,x2=x+r,z1=z-d,z2=z+d,h=y+s.height,t=h+s.peak;
        int c=s.wall,top=s.roof;
        if(s.height>0){
            int shade=tint(c,.82,0);
            if((s.faces&ForestCanopy.NORTH)!=0)quad(b,c,x1,y,z1,x1,h,z1,x2,h,z1,x2,y,z1);
            if((s.faces&ForestCanopy.SOUTH)!=0)quad(b,c,x2,y,z2,x2,h,z2,x1,h,z2,x1,y,z2);
            if((s.faces&ForestCanopy.WEST)!=0)quad(b,shade,x1,y,z1,x1,h,z1,x1,h,z2,x1,y,z2);
            if((s.faces&ForestCanopy.EAST)!=0)quad(b,shade,x2,y,z2,x2,h,z2,x2,h,z1,x2,y,z1);
            if((s.faces&ForestCanopy.BASE)!=0)quad(b,tint(c,.61,0),x1,y,z1,x1,y,z2,x2,y,z2,x2,y,z1);
        }
        if(s.peak<0){
            // A gabled roof. Negative pitch stores the rise, parallel to local X.
            t=h-s.peak;
            if(s.turned){
                quad(b,top,x1,h,z1,x,t,z1,x,t,z2,x1,h,z2);
                quad(b,tint(top,.79,0),x2,h,z1,x,t,z1,x,t,z2,x2,h,z2);
                quad(b,c,x1,h,z1,x2,h,z1,x,t,z1,x,t,z1);
                quad(b,c,x1,h,z2,x2,h,z2,x,t,z2,x,t,z2);
                return;
            }
            quad(b,top,x1,h,z1,x1,t,z,x2,t,z,x2,h,z1);
            quad(b,tint(top,.83,0),x2,h,z2,x2,t,z,x1,t,z,x1,h,z2);
            quad(b,c,x1,h,z1,x1,h,z2,x1,t,z,x1,t,z);
            quad(b,c,x2,h,z1,x2,h,z2,x2,t,z,x2,t,z);
        }else if(s.peak==0){
            if((s.faces&ForestCanopy.TOP)!=0)quad(b,top,x1,h,z1,x1,h,z2,x2,h,z2,x2,h,z1);
        }
        else{
            int shade=tint(top,.84,0);
            quad(b,top,x1,h,z1,x,t,z,x,t,z,x2,h,z1);
            quad(b,top,x2,h,z2,x,t,z,x,t,z,x1,h,z2);
            quad(b,shade,x1,h,z1,x,t,z,x,t,z,x1,h,z2);
            quad(b,shade,x2,h,z2,x,t,z,x,t,z,x2,h,z1);
        }
    }
    private static void house(Focus f,Realm.Place p,Realm.Home plan,boolean hall,
                              double fog,int roof,int oak,int stone,java.util.List<Solid> out){
        float x=p.bx()+plan.x()+.5f-f.x,z=p.bz()+plan.z()+.5f-f.z;
        double distance=Math.hypot(x,z);
        if(distance<f.radius*1.52)return;
        float r=hall?7.5f:plan.cottage()?3.5f:4.5f,d=hall?8.5f:r;
        int y=plan.floor(),h=plan.eave(),tiles=plan.timber()?oak:roof;
        int wall=tint(switch(p.side()){case 0->0xb49968;case 1->0xc0b5aa;case 2->0xb69482;case 4->0xb2b6b4;
            case 5->0xddd4bb;case 6->0xe3bf81;case 7->0xa2774e;default->0xc5a571;},1,fog);
        int trim=tint(0x37271c,1,fog),glass=tint(0xd4a752,1,fog);
        int masonry=hall?6:1;
        out.add(new Solid(x,y-5,z,r,d,5+masonry,0,stone,stone));
        out.add(new Solid(x,y+masonry,z,r,d,h-masonry,0,wall,oak));
        if(p.side()==6){
            out.add(new Solid(x,y+h,z,r+.7f,d+.7f,1.55f,0,roof,wall));
            if(hall)cupola(out,x,y+h+1,z,6.1f,7.8f,roof);
            else out.add(new Solid(x,y+h+1,z,1.4f,1.4f,3.3f,0,wall,roof));
        }else out.add(new Solid(x,y+h,z,r+1,d+1,.54f,-(d+.53f)*(p.side()==4?1.43f:1),trim,tiles,plan.turned()));
        if(distance>610)return;
        out.add(new Solid(x,y+(hall?6:3),z,r+.16f,d+.16f,.86f,0,trim,oak));
        out.add(new Solid(x,y+h-.72f,z,r+.16f,d+.16f,.75f,0,trim,oak));
        float chimney=plan.turned()?2.1f:plan.depth()*2;
        int brick=tint(0x724130,1,fog);
        if(p.side()!=6)out.add(new Solid(x+chimney,y+h+1,z+(plan.turned()?2.12f:-2.12f),.57f,.57f,(hall?9:5)+(p.side()==4?2:0),0,brick,stone));
        if(distance>395)return;
        for(int a:new int[]{-1,1})for(int b:new int[]{-1,1}){
            out.add(new Solid(x+(r-.38f)*a,y,z+(d-.38f)*b,.54f,.54f,h,0,trim,oak));
            out.add(new Solid(x+r*a,y+1,z+b*2,.08f,.47f,1.88f,0,glass,oak));
            out.add(new Solid(x+a*2,y+1,z+d*b,.47f,.08f,1.88f,0,glass,oak));
        }
        int sign=plan.depth();
        out.add(new Solid(x+(plan.turned()?0:-r*sign),y,z+(plan.turned()?-d*sign:0),
            plan.turned()?.74f:.22f,plan.turned()?.22f:.74f,hall?5:3,0,trim,oak));
    }
    private static void cupola(java.util.List<Solid> out,float x,float y,float z,float width,float height,int tile){
        for(int i=0;i<4;i++){
            float radius=(float)(width*Math.sqrt(1-i*i/16.));
            out.add(new Solid(x,y+i*height/4,z,radius,radius,height/4+.05f,0,tile,tile));
        }
    }
    /** The vessel is part of the shoreline, independent of the city LOD cull. Keep
     * the lower hull just below the sampled tide so a passing player sees no gap. */
    private static void anchorage(Focus f,Realm.Place place,double fog,int oak,int pennant,java.util.List<Solid> out){
        float x=place.bx()+.5f-f.x,z=place.bz()+.5f-f.z,m=z+HarbourPlan.MOLE;
        float ship=z+HarbourPlan.VESSEL,sea=Terrain.SEA,deck=HarbourPlan.DECK;
        if(Math.hypot(x,ship)<f.radius*1.58)return;
        int planks=tint(0x98704d,1,fog),dark=tint(0x3f312b,1,fog),linen=tint(0xede2c4,1,fog);
        float middle=(m+z+HarbourPlan.SHORE)*.5f;
        if(Math.hypot(x,middle)>f.radius*1.60){
            out.add(new Solid(x,sea-1,middle,3.55f,(HarbourPlan.MOLE-HarbourPlan.SHORE)/2+.6f,deck-sea+2,0,oak,planks));
            out.add(new Solid(x,sea-1,m-3.5f,33.5f,4,deck-sea+2,0,oak,planks));
        }
        float high=HarbourPlan.SHIP_DECK+1;
        for(int i=-24;i<=26;i+=2){
            float span=(float)(7.7-6.8*Math.pow(Math.abs(i-.5)/26,3.5));
            float rise=i<-17?2.8f:i>21?1.3f:0;
            out.add(new Solid(x+i,sea-2,ship,1.16f,span,high-sea+2+rise,0,dark,planks));
            out.add(new Solid(x+i,high+rise,ship,1.17f,span+.1f,1,0,oak,planks));
        }
        // Mizzen and its flag are separate from the two large square rigs.
        out.add(new Solid(x-19,high,ship,.54f,.54f,sea+29-high+1,0,dark,planks));
        out.add(new Solid(x-16,sea+27,ship,2.89f,.50f,2,0,pennant,pennant));
        out.add(new Solid(x-19,sea+26,ship,.5f,6.5f,.72f,0,oak,oak));
        for(int band=0;band<3;band++)
            out.add(new Solid(x-18+band*.31f,sea+17+3*band,ship,.68f,6,3.04f,0,linen,linen));
        for(boolean main:new boolean[]{false,true}){
            float mast=x+(main?HarbourPlan.MAIN_MAST:HarbourPlan.FORE_MAST),top=main?HarbourPlan.MAIN_TOP:HarbourPlan.FORE_TOP;
            out.add(new Solid(mast,high,ship,.65f,.65f,top-high+1,0,dark,planks));
            out.add(new Solid(mast+3,top-2,ship,2.89f,.5f,2,0,pennant,pennant));
            // Two cloth panels hung from separate yards. The visible belly faces east.
            for(int level=0;level<2;level++){
                float width=(main?11:8)-2*level;
                float y=sea+(main?(level==0?15:32):(level==0?12:24));
                float ht=main?(level==0?16:6):(level==0?11:5);
                out.add(new Solid(mast,y+ht,ship,.5f,width+1,.72f,0,oak,oak));
                for(int band=0;band<4;band++){
                    float belly=band==0||band==3?1.5f:2.6f;
                    int color=band==0&&level==0?pennant:linen;
                    out.add(new Solid(mast+belly,y+band*ht/4,ship,.74f,width,ht/4+.02f,0,color,color));
                }
            }
        }
    }
    private static void skyline(Focus f,Terrain.Atlas map,java.util.List<Solid> solids){
        int index=0;
        int[] dyes={0x9d3025,0x246580,0x36643c,0x783967,0x6899c8,0x197460,0xd18b2b,0x9f3322,0xd4a62f,0x754622};
        for(int site=0;site<Realm.PLACES.length;site++){
            var p=Realm.PLACES[site];
            int side=p.town()?(int)(f.flags>>>(4*index++)&15)-1:-1;
            float distance=(float)Math.hypot(p.bx()-f.x,p.bz()-f.z);
            if(distance<Math.max(5,f.radius-103)||distance>1810)continue;
            int roof=switch(p.side()){
                case 0->0x853f2a;case 2->0x503222;case 3->0x825031;case 4->0x9ba7b1;
                case 5->0x438377;case 6->0xb36135;case 7->0x583728;default->0x453e41;
            };
            double fog=.045+.86*Math.pow(distance/2090.,.92);
            int stone=tint(switch(p.side()){case 3->0xae9965;case 4->0x535867;case 5->0xb7b7a0;
                case 6->0xcfa572;case 7->0x87624b;default->0x686364;},1,fog);
            int tile=tint(roof,1,fog),course=tint(stone,.81,0),oak=tint(0x523829,1,fog);
            int cloth=tint(dyes[side<0?p.side():side],1,fog);
            if(site==HarbourPlan.SITE)anchorage(f,p,fog,oak,cloth,solids);
            var q=Realm.quarters(map,site);
            int battlement=p.side()>=4?tile:tint(p.side()==0||p.side()==3?0x823e31:0x37353c,1,fog);
            if(p.town())for(int a:new int[]{-1,1})for(int path=0;path<2;path++){
                int sx=path==0?1:0,sz=1-sx;
                for(int u=-60;u<=60;u+=2){
                    int x=p.bx()+sx*u+sz*60*a,z=p.bz()+sx*60*a+sz*u;
                    if(Math.hypot(x-f.x,z-f.z)<f.radius*1.61)continue;
                    float rx=x-f.x+.5f,rz=z-f.z+.5f;
                    int y=map.column(x,z).floor()+1;
                    int v=Math.abs(u);
                    if(v==60&&path==0||v==10){
                        boolean gate=v==10;
                        boolean front=gate&&a<0&&path==0;
                        int h=Realm.towerHeight(gate,front);
                        int peak=Realm.spireHeight(gate,front,p.side()==4||p.side()!=6&&(p.motif()&1)==0);
                        float radius=gate?6.1f:6.9f;
                        solids.add(new Solid(rx,y-2,rz,radius,radius,h+2,0,stone,course));
                        solids.add(new Solid(rx,y+h-2,rz,radius+.27f,radius+.27f,1.6f,0,course,stone));
                        if(distance<520){
                            int shade=tint(stone,.43,0);
                            for(int level:new int[]{5,13,h-3}){
                                solids.add(new Solid(rx,y+level,rz,radius+.16f,radius+.16f,.86f,0,course,stone));
                            }
                            for(int edge:new int[]{-1,1}){
                                for(int yy:new int[]{8,h-6}){
                                    solids.add(new Solid(rx+edge*radius,y+yy,rz,.17f,.48f,2.25f,0,shade,shade));
                                    solids.add(new Solid(rx,y+yy,rz+edge*radius,.48f,.17f,2.25f,0,shade,shade));
                                }
                                for(int n=-4;n<=4;n+=4){
                                    solids.add(new Solid(rx+edge*radius,y+h,rz+n,.65f,1,1.75f,0,stone,stone));
                                    solids.add(new Solid(rx+n,y+h,rz+edge*radius,1,.65f,1.75f,0,stone,stone));
                                }
                            }
                            if(gate){
                                float px=rx+sz*a*(radius+.2f),pz=rz+sx*a*(radius+.2f);
                                int gold=tint(0xd0a147,1,fog);
                                solids.add(new Solid(px,y+8,pz,.19f+sx*2.35f,.19f+sz*2.35f,10,0,cloth,cloth));
                                solids.add(new Solid(px,y+10,pz,.56f,.56f,6,0,gold,gold));
                                solids.add(new Solid(px,y+14,pz,.45f+sx*1.37f,.45f+sz*1.37f,1,0,gold,gold));
                            }
                        }
                        if(p.side()==6)cupola(solids,rx,y+h,rz,radius-.2f,peak,battlement);
                        else solids.add(new Solid(rx,y+h,rz,radius-.2f,radius-.2f,.9f,peak,battlement,battlement));
                        solids.add(new Solid(rx,y+h+peak,rz,.43f,.43f,7.6f,0,oak,oak));
                        float fx=gate?sx:1,fz=gate?sz:0;
                        solids.add(new Solid(rx+Math.signum(u)*fx*2.52f,y+h+peak+5.2f,rz+Math.signum(u)*fz*2.52f,
                            .31f+fx*2.1f,.31f+fz*2.1f,2.9f,0,cloth,cloth));
                    }else if(u==0){
                        solids.add(new Solid(rx,y+7,rz,4.55f,4.55f,11,0,stone,course));
                    }else if(v>=16&&v<56&&v%4==0){
                        int ash=tint(stone,.945+Terrain.hash(f.seed,x,z)%10*.01,0);
                        solids.add(new Solid(rx,y-3,rz,2+sz*.42f,2+sx*.42f,17,0,ash,stone));
                        if(distance<520){
                            for(int e:new int[]{3,11})solids.add(new Solid(rx,y+e,rz,2+sz*.6f,2+sx*.6f,.91f,0,course,stone));
                            if(v%12==0)solids.add(new Solid(rx+sz*a*2.8f,y-3,rz+sx*a*2.8f,1.3f,1.3f,13.2f,0,course,stone));
                        }
                        float bx=rx+sz*a*1.89f,bz=rz+sx*a*1.89f;
                        solids.add(new Solid(bx,y+14,bz,2-sz*1.3f,2-sx*1.3f,1,0,stone,stone));
                        solids.add(new Solid(bx,y+15,bz,1-sz*.29f,1-sx*.29f,1,0,stone,stone));
                    }
                }
            }
            if(p.town()){
                float ax=p.bx()+q.yardX()-f.x,az=p.bz()+q.yardZ()-f.z;
                int h=map.column(p.bx()+q.yardX()-Integer.signum(q.yardX())*6,p.bz()+q.yardZ()).floor()+1;
                if(Math.hypot(ax,az)>=f.radius*1.61){
                    switch(site){
                        case 24->{
                            solids.add(new Solid(ax,h-2,az,4,4,13,0,stone,course));
                            for(int i=-1;i<=1;i++){
                                float x=ax+(i==0?1:-2)*Math.signum(q.yardX());
                                int top=i==0?23:17;
                                solids.add(new Solid(x,h+11,az+3*i,.68f,.68f,top-11,0,stone,oak));
                                solids.add(new Solid(x,h+top-1,az+3*i,1.47f,1.47f,2,1,tint(0xe98232,1,fog),0xffd867));
                            }
                        }
                        case 25->{
                            solids.add(new Solid(ax,h-2,az,4,4,11,0,tint(0xb2bbc0,1,fog),tile));
                            int copper=tint(0x529082,1,fog);
                            for(int i=0;i<16;i++){
                                double theta=i*Math.PI/8;
                                solids.add(new Solid(ax,h+14+(float)Math.sin(theta)*4,az+(float)Math.cos(theta)*4,.6f,.85f,1.3f,0,copper,copper));
                            }
                        }
                        case 30->{
                            for(int i=0;i<3;i++)solids.add(new Solid(ax,h+8*i-2,az,4-i,4-i,11,0,
                                tint(i==1?0x367771:0xc6c7bf,1,fog),stone));
                            solids.add(new Solid(ax,h+25,az,2.8f,2.8f,6,3,tint(0xe7ba52,1,fog),tile));
                            solids.add(new Solid(ax,h+34,az,.46f,.46f,5,0,oak,cloth));
                        }
                        case 31->{
                            solids.add(new Solid(ax,h-2,az,5,5,8,-2,oak,tile));
                            for(int i:new int[]{-1,1})solids.add(new Solid(ax+Math.signum(q.yardX())*2,h+6,az+i*2,1.56f,1.56f,13-i*2,0,tint(0x9c5a46,1,fog),tile));
                        }
                        case 36->{
                            for(int i=-1;i<=1;i++)solids.add(new Solid(ax,h-2,az+i*4.5f,1.6f,.95f,10,0,stone,stone));
                            solids.add(new Solid(ax,h+7,az,1.6f,5.5f,5,0,stone,tile));
                        }
                        case 37->{
                            solids.add(new Solid(ax,h-1,az,.86f,.86f,14,0,oak,stone));
                            for(int i:new int[]{-4,4})solids.add(new Solid(ax,h-1,az+i,4,1,7,0,stone,tile));
                        }
                        case 42->{
                            solids.add(new Solid(ax,h-2,az,4.8f,4.8f,7,5,tint(0xddcaac,1,fog),tint(0xc7b899,1,fog)));
                            solids.add(new Solid(ax,h+10,az,.48f,.48f,7,0,oak,cloth));
                        }
                        case 43->solids.add(new Solid(ax,h-2,az,5.1f,4.3f,7,-8,oak,tile));
                        case 8,15,17->solids.add(new Solid(ax,h-3,az,4,4,site==15?28:19,site==8?0:9,stone,site==15?0x588272:tile));
                        case 16->solids.add(new Solid(ax,h,az,6,6,0,19,oak,tint(0x23442a,1,fog)));
                        case 4->{
                            for(int u:new int[]{-1,1}){
                                solids.add(new Solid(ax,h,az+3*u,.5f,.5f,20+u,0,oak,oak));
                                solids.add(new Solid(ax,h+9,az+2*u,4,.45f,7,0,tint(0xe6d3a7,1,fog),oak));
                            }
                        }
                        default->{
                            solids.add(new Solid(ax,h-1,az,5,5,7,-4,oak,tile));
                            if(site!=12)solids.add(new Solid(ax,h+4,az,2,2,site==22?18:12,0,tint(0x723e33,1,fog),stone));
                        }
                    }
                }
            }
            for(int a:new int[]{-1,1})for(var home:Realm.homes(map,p,q,a))
                house(f,p,home,false,fog,tile,oak,course,solids);
            if(p.town()){
                int dx=q.hallX()-Integer.signum(q.hallX())*8;
                var hall=new Realm.Home(q.hallX(),q.hallZ(),dx,q.hallZ(),map.column(p.bx()+dx,p.bz()+q.hallZ()).bed()+1,13,false,false);
                house(f,p,hall,true,fog,tile,oak,course,solids);
            }else{
                float x=p.bx()+.5f-f.x,z=p.bz()+15.5f-f.z;
                if(Math.hypot(x,z)>f.radius*1.52){
                    int y=map.column(p.bx(),p.bz()+12).floor()+1;
                    int sail=tint(0xe6dac3,1,fog);
                    solids.add(new Solid(x,y-2,z,3.5f,3.5f,6,0,stone,oak));
                    solids.add(new Solid(x,y+4,z,2.5f,2.5f,6,-3,oak,tile,true));
                    for(int a=-5;a<=5;a++)for(int b:new int[]{-1,1})
                        solids.add(new Solid(x+a,y+8+a*b,z-5,.69f,.51f,1.6f,0,sail,oak));
                }
            }
        }
    }
    /** Stable world anchors keep the silhouettes in place as the camera advances. Use
     * the same anchor hash as the block generator for close trees. Past the near tree
     * line thin whole cells, never isolated crowns, then merge into the canopy colour. */
    private static int contour(Focus f,float[] points,float u,float v,double distance){
        double radial=(Math.sqrt(2.4*2.4+4*.163*Math.max(0,distance-f.radius))-2.4)/(.326);
        int j=Math.min(RINGS-3,(int)radial);
        double bearing=Math.atan2(v,u)*SIDES/(Math.PI*2);
        if(bearing<0)bearing+=SIDES;
        int i=(int)bearing%SIDES,k=(j*SIDES+i)*3+1,next=k+(i==SIDES-1?3-3*SIDES:3);
        double x=bearing-Math.floor(bearing),z=radial-j;
        return (int)Math.floor((1-z)*((1-x)*points[k]+x*points[next])+
                z*((1-x)*points[k+SIDES*3]+x*points[next+SIDES*3]));
    }
    private static void groves(Focus f,Terrain.Atlas map,float[] points,java.util.List<Solid> out){
        ForestCanopy.Layers layers=(x,y,z,w,d,h,side,top,mask)->
            out.add(new Solid(x,y,z,w,d,h,0,side,top,false,mask));
        int min=(int)(f.radius*1.61);
        int range=814;
        for(int i=Math.floorDiv(f.x-range,6);i<=Math.floorDiv(f.x+range,6);i++){
            for(int j=Math.floorDiv(f.z-range,6);j<=Math.floorDiv(f.z+range,6);j++){
                int rand=Terrain.hash(f.seed+43,i,j),x=i*6+rand%5,z=j*6+rand/7%5;
                float u=x-f.x+.5f,v=z-f.z+.5f;
                double d2=u*u+v*v;
                if(d2<min*min||d2>range*range)continue;
                int keep=d2<252*252?1:d2<430*430?4:15;
                if((rand/827)%keep!=0)continue;
                var col=map.column(x,z);
                int y=col.bed();
                if(y<Terrain.SEA+3||y>215||col.road()<6||col.span()||col.kind()==Terrain.SAND)continue;
                if(col.site()>=0){
                    var crossing=map.ferry(col.site());
                    if(crossing!=null&&crossing.treeless(x,z))continue;
                    var site=Realm.PLACES[col.site()];
                    if(Math.hypot(x-site.bx(),z-site.bz())<site.radius()+13)continue;
                    if(col.site()==HarbourPlan.SITE&&HarbourPlan.district(x-site.bx(),z-site.bz()))continue;
                }
                int zone=Provinces.at(x,z),density=Provinces.density(zone,col.kind());
                if(rand/57%100>=density)continue;
                boolean pine=Provinces.pine(zone,y,z,rand);
                int height=Provinces.height(zone,pine,rand);
                double distance=Math.sqrt(d2);
                int surfaceY=contour(f,points,u,v,distance);
                if(Math.abs(y-surfaceY)>5||surfaceY<Terrain.SEA+2||surfaceY>217)continue;
                // Do not grow trees on the coarse triangles bridging a cliff. Their
                // trunks would visually hang off the face, even with deep roots.
                if(Math.abs(map.column(x+4,z).floor()-map.column(x-4,z).floor())>6||
                   Math.abs(map.column(x,z+4).floor()-map.column(x,z-4).floor())>6)continue;
                y=surfaceY;
                double haze=.082+.88*Math.pow(distance/1830.,.83);
                // Preserve the near canopy colour through the boundary with real leaf blocks.
                double uFade=Math.max(0,Math.min(1,(distance-252)/270.0));
                haze*=.5+.5*uFade*uFade*(3-2*uFade);
                int wood=tint(0x453727,1,haze),leaf=tint(zone==Provinces.FROST?0x4a6b5c:pine?0x25452f:Provinces.bloom(zone,pine,rand)?0xc68a81:rand%11==4?0x688140:0x385c2e,
                        .88+.015*(rand%20),haze),sun=tint(leaf,1.12,0);
                int bright=zone==Provinces.FROST?tint(0xd3dce3,1,haze):tint(leaf,1.21,0);
                int lift=col.kind()==Terrain.FOREST&&col.bed()<211?(distance>430?4:distance>255?2:0):0;
                // A valid mesh can be drawn from anywhere within .92*radius of its centre.
                ForestCanopy.emit(layers,f.radius+1,u,y,v,zone,pine,height,rand,keep,lift,wood,leaf,sun,bright);
            }
        }
    }
    private static Mesh generate(Focus f){
        var map=Terrain.atlas(f.seed);
        java.util.List<Solid> landmarks=new java.util.ArrayList<>();
        skyline(f,map,landmarks);
        float[] points=new float[SIDES*RINGS*3];
        int[] colors=new int[SIDES*RINGS],base=new int[SIDES*RINGS];
        float[] shade=new float[SIDES*RINGS],fog=new float[SIDES*RINGS];
        double[] cos=new double[SIDES],sin=new double[SIDES];
        for(int i=0;i<SIDES;i++){
            double theta=i*Math.PI*2/SIDES;
            cos[i]=Math.cos(theta);sin[i]=Math.sin(theta);
        }
        for(int j=0;j<RINGS;j++){
            double r=f.radius+2.4*j+.163*j*j;
            double haze=.065+.9*Math.pow(Math.min(1,r/2020.),.88);
            for(int i=0;i<SIDES;i++){
                int k=j*SIDES+i;
                double u=cos[i]*r,v=sin[i]*r;
                int x=(int)Math.round(f.x+u),z=(int)Math.round(f.z+v);
                var col=map.column(x,z);
                int h=col.floor();
                int c=col.flooded()?0x163571:
                    col.road()<=2?0x967e5d:Terrain.alpineSnow(x,z,h)?0xedf2ee:
                    Terrain.bareRock(x,z,h)?0x83857e:
                    col.kind()==Terrain.SAND?0xb9ab72:
                    col.kind()==Terrain.FOREST?0x376242:0x749355;
                int zone=Provinces.at(x,z);
                if(!col.flooded()&&col.road()>3){
                    if(zone==Provinces.FROST&&Provinces.snow(x,z,h))c=col.kind()==Terrain.FOREST?0x87a293:0xd3dce3;
                    else if(zone==Provinces.DUNES)c=h>186?0xb77340:col.kind()==Terrain.SAND?0xd5af69:c;
                    else if(zone==Provinces.COPSE&&h<176)c=col.kind()==Terrain.FOREST?0x565a2d:0x80964f;
                }
                if(col.kind()==Terrain.FOREST&&!col.flooded()&&h<211&&col.road()>5)h+=r>430?4:r>255?2:0;
                int crop=col.site()<0||zone==Provinces.FROST&&Provinces.snow(x,z,h)?0:map.crop(x,z,col);
                if(crop!=0)c=crop==1?0xb08e44:crop==2?0x637049:0x8c704f;
                double slope=0;
                if(j>0){
                    double behind=points[(k-SIDES)*3+1];
                    slope=(h-behind)/(2.4+.163*(2*j-1));
                }
                double light=col.flooded()?1:1+.19*Math.tanh(slope)*(sin[i]*.5-cos[i])-.12*Math.min(1,Math.abs(slope));
                if(!col.flooded()){
                    int scale=Math.max(4,(int)(r*.018));
                    double east=(map.column(x+scale,z).floor()-h)/(double)scale;
                    double south=(map.column(x,z+scale).floor()-h)/(double)scale;
                    double steep=Math.hypot(east,south);
                    if(steep>.8&&h<297){
                        double ledge=Terrain.noise(f.seed+770,x,z,22)+.22*Math.cos(h*.49+u*.09+v*.062);
                        c=steep>1.1?(ledge>.62?0x837e72:ledge<.26?0x5e615d:0x746e66):0x7c806b;
                    }
                    light*=1+.25*Math.tanh(.78*east+.57*south)-.10*Math.min(1,steep);
                }
                // Vanilla water is much darker than the far haze. Keep a broad,
                // low-contrast band behind the uneven outermost loaded chunks,
                // then blend gradually toward the horizon. Don't dither the seam.
                double mist=haze;
                if(col.flooded()){
                    double falloff=Math.min(1,Math.max(0,(r-f.radius*1.50)/325));
                    falloff*=falloff*(3-2*falloff);
                    mist=.027+(haze-.027)*falloff;
                    light=1+falloff*(.30+.04*Terrain.noise(f.seed+3101,x,z,36));
                    c+=((int)(29*falloff)<<8)+(int)(15*falloff);
                }else{
                    light*=.95+.10*Terrain.noise(f.seed+31,x,z,32);
                    }
                points[k*3]=(float)u;
                points[k*3+1]=(float)(h+.7-(j==RINGS-1?300:0));
                points[k*3+2]=(float)v;
                base[k]=c;shade[k]=(float)light;fog[k]=(float)mist;
                colors[k]=tint(c,light,mist);
            }
        }
        groves(f,map,points,landmarks);
        var center=map.column(f.x,f.z);
        int seaBed=center.flooded()&&center.floor()==Terrain.SEA?Math.min(Terrain.SEA-5,center.bed()-2):Terrain.SEA;
        return new Mesh(f,points,colors,faces(points,base,shade,fog),landmarks,seaBed);
    }
}
