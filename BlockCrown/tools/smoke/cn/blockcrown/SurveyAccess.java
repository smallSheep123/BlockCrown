package cn.blockcrown;

import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import java.util.*;
import static cn.blockcrown.SurveyTowns.check;

/** Walk on actual support blocks, including stair treads and single-block jumps.
 * A reachable floor tile inside each building is stronger evidence than a clear doorstep. */
final class SurveyAccess {
    private final FieldGround ground;
    private final Set<BlockPos> reached=new HashSet<>();
    private final int bx,bz,range;
    static int homes,publicRooms;
    private boolean clear(BlockPos p){
        var block=ground.level.getBlockState(p);
        return block.getFluidState().isEmpty()&&block.getCollisionShape(ground.level,p).isEmpty();
    }
    private boolean support(BlockPos p){
        var block=ground.level.getBlockState(p);
        return block.isCollisionShapeFullBlock(ground.level,p)||block.getBlock() instanceof StairBlock;
    }
    SurveyAccess(FieldGround g,int id){
        ground=g;var place=Realm.PLACES[id];bx=place.bx();bz=place.bz();range=place.town()?53:32;
        var start=BlockPos.containing(g.required(bx,bz)).below();
        var queue=new ArrayDeque<BlockPos>();
        queue.add(start);reached.add(start);
        while(!queue.isEmpty()){
            var pos=queue.removeFirst();
            for(var side:Direction.Plane.HORIZONTAL){
                var other=pos.relative(side);
                if(Math.abs(other.getX()-bx)>range||Math.abs(other.getZ()-bz)>range)continue;
                if(!clear(other.above(2)))continue;
                if(!clear(other.above())){
                    if(!clear(other.above(3))||!clear(pos.above(3)))continue;
                    other=other.above();
                }else if(clear(other))other=other.below();
                if(support(other)&&reached.add(other))queue.add(other);
            }
        }
        for(int s:new int[]{-1,1}){
            room(place,15*s,s<0?-9:-8,Blocks.SPRUCE_PLANKS);
            room(place,15*s,s<0?8:10,Blocks.SPRUCE_PLANKS);
            if(place.town()){
                for(int z:new int[]{-26,-12,12,26})room(place,27*s,z,Blocks.SPRUCE_PLANKS);
                room(place,11*s,-26,Blocks.SPRUCE_PLANKS);
                room(place,11*s,28,Blocks.SPRUCE_PLANKS);
                for(int z:new int[]{-23,-10,11,23})room(place,43*s,z,Blocks.SPRUCE_PLANKS);
                var q=Realm.quarters(g.atlas,id);
                for(int v:new int[]{-1,1}){
                    room(place,12*s,43*v,Blocks.SPRUCE_PLANKS);
                    if((39*s!=q.hallX()||39*v!=q.hallZ())&&(42*s!=q.yardX()||42*v!=q.yardZ()))
                        room(place,40*s,41*v,Blocks.SPRUCE_PLANKS);
                }
            }else room(place,22*s,s<0?-22:23,Blocks.SPRUCE_PLANKS);
        }
        if(place.town()){
            var q=Realm.quarters(g.atlas,id);
            room(place,q.hallX()-Integer.signum(q.hallX())*4,q.hallZ(),Blocks.POLISHED_ANDESITE);
        }else room(place,0,14,Blocks.COBBLESTONE);
    }
    private void room(Realm.Place place,int x,int z,Block tile){
        int y=ground.atlas.column(bx+x,bz+z).floor();
        for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)for(int h=y-5;h<=y+5;h++){
            var cell=new BlockPos(bx+x+i,h,bz+z+j);
            if(reached.contains(cell)&&ground.level.getBlockState(cell).is(tile)){
                if(tile==Blocks.SPRUCE_PLANKS)homes++;else publicRooms++;
                return;
            }
        }
        check(false,"inaccessible "+place.name()+" "+x+" "+z+" "+tile);
    }
}
