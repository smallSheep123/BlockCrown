package cn.blockcrown;

import cn.blockcrown.sim.FerryPlan;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Terrain.Atlas.Column;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import static cn.blockcrown.sim.FerryPlan.*;
import static net.minecraft.world.level.block.Blocks.*;

/** One permanent crossing on both sides of a chunk boundary. New terrain
 * gets the works in the generator. Existing terrain is recognised by its
 * exact old seed-dependent surface, then dressed in small loaded-only batches.
 * No excavation under the original top block, chunk tickets or save flags. */
final class FerryWorks {
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static final int WIDTH=2*HALF+1,AREA=WIDTH*(2*DEPTH+1);
    private final FieldGround ground;
    private FerryPlan plan;
    private int cursor,next,chunkX,chunkZ;
    private boolean partial,retried;
    FerryWorks(FieldGround ground){this.ground=ground;}

    static BlockState surface(FerryPlan p,int x,int z,int style){
        int r=Terrain.hash(702,x,z)%32;
        return switch(style){
            case POOL->(r<12?GRAVEL:r<20?CLAY:r<25?COBBLESTONE:ANDESITE).defaultBlockState();
            case DECK->(r<5?SPRUCE_PLANKS:OAK_PLANKS).defaultBlockState();
            case RAMP->(Math.abs(x-p.x)==HALF_DECK?(r<8?MOSSY_STONE_BRICKS:STONE_BRICKS)
                :r<5?COARSE_DIRT:r<14?PACKED_MUD:r<25?ANDESITE:COBBLESTONE).defaultBlockState();
            case TIE->STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                Math.abs(x-p.x)==HALF_DECK?Direction.Axis.Z:Direction.Axis.X);
            case PILE,FerryPlan.LIGHT->DARK_OAK_LOG.defaultBlockState();
            default->(r<8?ANDESITE:r<16?TUFF:r<22?MOSSY_COBBLESTONE:r<29?COBBLESTONE:GRAVEL).defaultBlockState();
        };
    }
    static int height(int style){return style==FerryPlan.LIGHT?4:style==PILE?1:0;}
    static BlockState post(int h){
        return (h==1?STRIPPED_DARK_OAK_LOG:h==2?SPRUCE_FENCE:h==3?DARK_OAK_FENCE:LANTERN).defaultBlockState();
    }

    void tick(int x,int z,int tick){
        if(tick>=next){
            next=tick+20;
            var nearby=ground.atlas.ferry(ground.atlas.place(x,z));
            if(nearby!=null&&(Math.abs(nearby.x-x)>90||Math.abs(nearby.z-z)>92))nearby=null;
            // One second pass catches chunks that were still loading on
            // arrival. Never rescan an out-of-range bank every second.
            boolean moved=chunkX!=x>>4||chunkZ!=z>>4;
            if(nearby!=plan||partial&&cursor>=AREA&&(moved||!retried)){
                retried=nearby==plan&&!moved;
                plan=nearby;cursor=0;partial=false;
                chunkX=x>>4;chunkZ=z>>4;
            }
        }
        if(plan==null||cursor>=AREA)return;
        // Draw from the centre outward. Even a completely old crossing has
        // a fixed per-tick update budget. Never fetch an unloaded neighbour.
        int blocks=72,checks=240;
        while(cursor<AREA&&checks-->0&&blocks>=6){
            int i=cursor++,u=i%(2*DEPTH+1),v=i/(2*DEPTH+1);
            int bx=plan.x+signed(v),bz=plan.z+signed(u);
            int style=plan.material(bx,bz);
            if(style==PLAIN)continue;
            blocks-=install(bx,bz,style);
        }
    }
    private static int signed(int n){return (n&1)==0?n/2:-(n+1)/2;}
    private boolean loaded(int x,int z){
        if(ground.level.getChunkSource().getChunkNow(x>>4,z>>4)!=null)return true;
        partial=true;return false;
    }
    private boolean wall(BlockPos pos){
        if(!loaded(pos.getX(),pos.getZ()))return false;
        var level=ground.level;
        var state=level.getBlockState(pos);
        return state.isCollisionShapeFullBlock(level,pos)||state.is(WATER)&&state.getFluidState().isSource();
    }
    private boolean contained(BlockPos pos){
        if(!wall(pos.below()))return false;
        for(Direction d:Direction.Plane.HORIZONTAL)if(!wall(pos.relative(d)))return false;
        return true;
    }
    private boolean matches(Column old,int x,int z,BlockState top,BlockState above){
        Block type=MarchGenerator.skin(old,x,z);
        int crop=type==SNOW_BLOCK?0:ground.atlas.originalCrop(x,z,old);
        if(crop!=0){
            int r=Terrain.hash(ground.atlas.seed+202,x,z)%151;
            type=crop>=4?(r<54?MOSSY_COBBLESTONE:COARSE_DIRT):
                crop==3?(r<92?COARSE_DIRT:ROOTED_DIRT):crop==2?PODZOL:PACKED_MUD;
            if(!above.isAir()){
                if(crop>2||!above.is((crop==2?Husbandry.FLAX:Husbandry.BARLEY).get()))return false;
            }
        }else if(!above.isAir()&&!above.is(GRASS)&&!above.is(FERN)&&!above.is(POPPY)&&
                !above.is(OXEYE_DAISY)&&!above.is(DANDELION)&&!above.is(DEAD_BUSH))return false;
        return top.is(type);
    }
    private int install(int x,int z,int style){
        if(!loaded(x,z))return 0;
        ServerLevel level=ground.level;
        Column existing=ground.atlas.column(x,z);
        var pos=new BlockPos(x,existing.floor(),z);
        var actual=level.getBlockState(pos);
        var target=style==POOL?WATER.defaultBlockState():surface(plan,x,z,style);
        if(actual==target||actual.hasBlockEntity()||!actual.getFluidState().isEmpty())return 0;
        boolean raised=plan.raised(x,z);
        var base=raised?pos.below():pos;
        var above=raised?actual:level.getBlockState(pos.above());
        var old=ground.atlas.original(x,z);
        if(!matches(old,x,z,raised?level.getBlockState(base):actual,above)||
                !level.getBlockState(base.below()).isCollisionShapeFullBlock(level,base.below()))
            return 0;
        if(raised){
            if(!level.getBlockState(pos.above()).isAir()||!level.getEntities(null,new AABB(pos)).isEmpty()){
                partial=true;return 0;
            }
            return level.setBlock(pos,target,FLAGS)?1:0;
        }
        if(style==POOL&&!contained(pos))return 0;
        int height=height(style);
        if(height>0){
            for(int h=2;h<=height;h++)if(!level.getBlockState(pos.above(h)).isAir())return 0;
            if(!level.getEntities(null,new AABB(pos.above()).expandTowards(0,height-1,0)).isEmpty())return 0;
        }
        int writes=0;
        if(!above.isAir()){level.setBlock(pos.above(),AIR.defaultBlockState(),FLAGS);writes++;}
        if(level.setBlock(pos,target,FLAGS)){
            writes++;
            for(int h=1;h<=height;h++){level.setBlock(pos.above(h),post(h),FLAGS);writes++;}
        }
        return writes;
    }
}
