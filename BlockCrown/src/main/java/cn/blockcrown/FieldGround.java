package cn.blockcrown;

import cn.blockcrown.sim.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.StairBlock;

/** Terrain-aware spawn search. Never spawn on treetops or rooftops returned by a heightmap. */
final class FieldGround {
    final Terrain.Atlas atlas;
    final ServerLevel level;
    FieldGround(ServerLevel level,long seed){
        this.level=level;
        this.atlas=Terrain.atlas(seed);
        if(!(level.getChunkSource().getGenerator() instanceof MarchGenerator))
            throw new IllegalStateException("Missing Marches generator");
    }
    private boolean empty(BlockPos p) {
        var state=level.getBlockState(p);
        return state.getFluidState().isEmpty()&&state.getCollisionShape(level,p).isEmpty();
    }
    Vec3 exact(int x,int z,boolean loaded){
        if(!Terrain.inside(x,z)||loaded&&!level.hasChunk(x>>4,z>>4))return null;
        var column=atlas.column(x,z);
        if(column.flooded())return null;
        int y=column.floor();
        // A pre-existing chunk may still have its intact bank instead of
        // the top plank. Only the two ferries permit this lower landing.
        var ford=atlas.ferry(column.site());
        int first=ford!=null&&ford.raised(x,z)?-1:0;
        for(int dy=first;dy<=2;dy++){
            BlockPos base=new BlockPos(x,y+dy,z);
            var state=level.getBlockState(base);
            // Centre a visitor on the high half of a street stair. Never lift them
            // onto overhanging roofs when looking for a place to stand.
            if(!state.isCollisionShapeFullBlock(level,base)&&!(state.getBlock() instanceof StairBlock&&dy==1))continue;
            if(empty(base.above())&&empty(base.above(2))&&empty(base.above(3)))
                return new Vec3(x+.5,y+dy+1,z+.5);
        }
        return null;
    }
    boolean clearance(Vec3 at){
        var volume=new net.minecraft.world.phys.AABB(at.x-.71,at.y,at.z-.71,at.x+.71,at.y+3.26,at.z+.71);
        return !level.getBlockCollisions(null,volume).iterator().hasNext();
    }
    Vec3 mountSpace(Vec3 desired,int radius,boolean loaded){
        if(clearance(desired))return desired;
        int x=(int)Math.floor(desired.x),z=(int)Math.floor(desired.z);
        for(int k=1;k<=radius;k++)for(int i=-k;i<=k;i++)for(int side:new int[]{-k,k}){
            Vec3 p=exact(x+i,z+side,loaded);
            if(p!=null&&clearance(p))return p;
            if(Math.abs(i)==k)continue;
            p=exact(x+side,z+i,loaded);
            if(p!=null&&clearance(p))return p;
        }
        return null;
    }
    Vec3 nearest(int x,int z,int radius,boolean loaded){
        Vec3 first=exact(x,z,loaded);
        if(first!=null)return first;
        for(int r=1;r<=radius;r++){
            for(int d=0;d<=r;d++)for(int s:new int[]{-1,1}){
                for(int sign:new int[]{1,-1}){
                    Vec3 pick=exact(x+s*r,z+d*sign,loaded);
                    if(pick!=null)return pick;
                    pick=exact(x+d*sign,z+s*r,loaded);
                    if(pick!=null)return pick;
                    if(d==0)break;
                }
            }
        }
        return null;
    }
    Vec3 required(int x,int z){
        var p=nearest(x,z,12,false);
        if(p==null)throw new IllegalStateException("No walkable ground within 12 blocks of "+x+" "+z);
        return p;
    }
}
