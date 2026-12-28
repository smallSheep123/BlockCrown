package cn.blockcrown.client;

import cn.blockcrown.SiegeCart;
import cn.blockcrown.sim.Hoarding;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A bounded projection on the gate apron. At most one stone can be over
 * the road. Sample once per pull, draw in the projectile's normal (depth
 * tested) material pass, and retain neither the level nor the projectile. */
final class DropRing {
    private static final int N=Hoarding.SECTORS;
    private final ModelPart tile,edge;
    private final double[] x=new double[N],y=new double[N],z=new double[N];
    private int entity=Integer.MIN_VALUE,count,raised;
    DropRing(){
        var shape=new Regalia.Shape();
        shape.box(29,-5,0,-1.44f,10,.48f,2.88f);
        tile=shape.bake();
        var lip=new Regalia.Shape();
        lip.box(29,-5,0,-1.44f,10,(float)(Hoarding.EDGE_HEIGHT*16),2.88f);
        edge=lip.bake();
        for(int i=0;i<N;i++){x[i]=Hoarding.rimX(i);z[i]=Hoarding.rimZ(i);}
    }
    private double floor(SiegeCart stone,Vec3 start){
        var hit=stone.level().clip(new ClipContext(start,start.add(0,-6.7,0),
            ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,stone));
        return hit.getType()==HitResult.Type.BLOCK?hit.getLocation().y:Double.NaN;
    }
    private void place(SiegeCart stone){
        entity=stone.getId();count=raised=0;
        for(int i=0;i<N;i++){
            Vec3 start=new Vec3(stone.getX()+x[i],stone.dropFloor()+2.65,stone.getZ()+z[i]);
            double dx=.27*z[i]/Hoarding.RADIUS,dz=-.27*x[i]/Hoarding.RADIUS;
            y[i]=Hoarding.rimHeight(floor(stone,start),floor(stone,start.add(dx,0,dz)),
                floor(stone,start.add(-dx,0,-dz)))+.034;
            if(!Double.isFinite(y[i]))continue;
            count++;
            var out=BlockPos.containing(start.x+1.16*x[i]/Hoarding.RADIUS,y[i],start.z+1.16*z[i]/Hoarding.RADIUS);
            if(!stone.level().hasChunkAt(out))continue;
            var state=stone.level().getBlockState(out);
            if(!(state.getBlock() instanceof StairBlock)||state.getValue(StairBlock.HALF)!=Half.BOTTOM)continue;
            var facing=state.getValue(StairBlock.FACING);
            if(Hoarding.uphill(i,facing.getStepX(),facing.getStepZ(),y[i]-.034,out.getY()))raised|=1<<i;
        }
    }
    void draw(SiegeCart stone,float partial,PoseStack stack,VertexConsumer output){
        if(stone.getId()!=entity)place(stone);
        double high=Mth.lerp(partial,stone.yOld,stone.getY());
        for(int i=0;i<N;i++){
            if(!Double.isFinite(y[i]))continue;
            stack.pushPose();
            stack.translate(x[i],y[i]-high,z[i]);
            stack.mulPose(Axis.YP.rotationDegrees(i*360f/N));
            ((raised&1<<i)!=0?edge:tile).render(stack,output,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY,1,.105f,.065f,1);
            stack.popPose();
        }
    }
}
