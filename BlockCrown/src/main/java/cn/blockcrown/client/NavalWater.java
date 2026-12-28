package cn.blockcrown.client;

import cn.blockcrown.NavalShip;
import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.Terrain;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Feather the fast-water renderer into the distant sound. Near water and wake
 * remain vanilla. A single world-anchored annulus hides the square boundary of
 * short render distances, without adding fluids, entities or opaque depth. */
final class NavalWater {
    private static final int SECTORS=96;
    private static final float[] STOP={.18f,.41f,.68f,1.00f,1.52f,2.08f,2.48f,2.97f};
    private static final int[] ALPHA={0,29,168,248,252,236,125,0};
    private static final int[] TONE={0x325591,0x2b518d,0x284b87,0x234684,0x1f427f,0x1d3d7a,0x1c3d7a,0x1c3d7a};
    private static int helm=-1,cx,cz,radius;
    private static boolean distant;
    private static BufferBuilder staging;
    private static VertexBuffer band;
    static void close(){
        helm=-1;
        if(band!=null){band.close();band=null;}
    }
    private static void vertex(int ring,int angle){
        double a=angle*(Math.PI*2/SECTORS);
        float r=distant&&ring==0?0:radius*STOP[ring];
        float x=r*(float)Math.cos(a),z=r*(float)Math.sin(a);
        // Follow the terrain grain's phase, not the camera. Render just above
        // a source block and below both the deck and the moving foam sheets.
        float u=x+cx,v=z+cz;
        int rgb=TONE[ring];
        staging.vertex(x,Terrain.SEA+.912f,z)
            .uv(u*(distant?3:1)/Horizon.REPEAT,v*(distant?8:1)/Horizon.REPEAT)
            .color((rgb>>16&255)*29/25,(rgb>>8&255)*29/25,(rgb&255)*29/25,distant&&ring<3?250:ALPHA[ring]).endVertex();
    }
    private static void build(int x,int z,int distance){
        cx=x;cz=z;radius=distance;
        if(staging==null)staging=new BufferBuilder(13_000);
        staging.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        for(int ring=0;ring+1<STOP.length;ring++)for(int k=0;k<SECTORS;k++){
            vertex(ring,k);vertex(ring,k+1);vertex(ring+1,k+1);vertex(ring+1,k);
        }
        if(band==null)band=new VertexBuffer(VertexBuffer.Usage.STATIC);
        band.bind();
        try{band.upload(staging.end());}
        finally{VertexBuffer.unbind();}
    }
    static void draw(RenderLevelStageEvent e,Minecraft mc,ResourceLocation grain,int distance){
        if(mc.player==null||mc.level==null||e.getCamera().getFluidInCamera()!=FogType.NONE)return;
        if(mc.player.getVehicle() instanceof NavalShip n&&n.kind()==NavalDuel.OWN)helm=n.getId();
        else if(helm<0||!(mc.level.getEntity(helm) instanceof NavalShip mast)||!mast.locked()&&!mast.ended()){
            if(helm>=0||band!=null)close();
            return;
        }
        var eye=e.getCamera().getPosition();
        if(eye.y<Terrain.SEA+1||mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
            ||mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))return;
        // Chunks stream around the helmsman, not a detached camera. There
        // may be no block water directly beneath a distant spectator at all.
        double away=eye.distanceToSqr(mc.player.position());
        // A high viewpoint can already see several rows of streaming
        // sections at normal view distance. Do not expose their rectangular
        // edges. At the rail and on deck retain the native moving water.
        boolean elevated=e.getCamera().getEntity()!=mc.player&&eye.y>Terrain.SEA+14&&away>16*16;
        boolean detached=elevated||away>distance*distance*.55;
        if(band==null||distance!=radius||distant!=detached||Math.abs(eye.x-cx)>radius*.19||Math.abs(eye.z-cz)>radius*.19){
            distant=detached;
            build((int)Math.round(eye.x),(int)Math.round(eye.z),distance);
        }
        Matrix4f view=new Matrix4f(e.getPoseStack().last().pose()).translate((float)(cx-eye.x),(float)-eye.y,(float)(cz-eye.z));
        float sun=.25f+.75f*mc.level.getSkyDarken(e.getPartialTick());
        float[] old=RenderSystem.getShaderColor().clone();
        int texture=RenderSystem.getShaderTexture(0);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try{
            RenderSystem.setShaderColor(sun,sun,Math.min(1,.07f+sun),1);
            RenderSystem.setShaderTexture(0,grain);
            band.bind();
            band.drawWithShader(view,e.getProjectionMatrix(),GameRenderer.getPositionTexColorShader());
        }finally{
            VertexBuffer.unbind();
            RenderSystem.setShaderTexture(0,texture);
            RenderSystem.setShaderColor(old[0],old[1],old[2],old[3]);
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }
}
