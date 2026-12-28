package cn.blockcrown;

import cn.blockcrown.sim.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/** Deterministic stage dressing. The field is a reserved dimension, not part of the player's base. */
final class FieldScenery {
    static void arrange(ServerLevel level, int type) {
        if (level.dimension()!=Battle.DIM) throw new IllegalArgumentException("Not a battlefield");
        Hinterland.arrange(level,0,17);
        var wanted = layout(type);
        // Touch only positions used by a prop in at least one layout.
        Set<BlockPos> area = new LinkedHashSet<>(wanted.keySet());
        for (int t : new int[]{0,1,2,4,5}) if(t!=type) area.addAll(layout(t).keySet());
        for (BlockPos p:area) {
            Block b=wanted.getOrDefault(p,p.getY()==63?Blocks.GRASS_BLOCK:Blocks.AIR);
            BlockState s=b.defaultBlockState();
            if(b instanceof LeavesBlock) s=s.setValue(LeavesBlock.PERSISTENT,true);
            if (level.getBlockState(p)!=s) level.setBlock(p,s,2|16);
        }
    }
    static Map<BlockPos,Block> layout(int type) {
        Map<BlockPos,Block> m=new LinkedHashMap<>();
        Random r=new Random(757+type);
        for (int z=-28;z<=28;z++) for(int x=-28;x<=28;x++) {
            if (type==Terrain.SAND) m.put(new BlockPos(x,63,z), r.nextInt(14)==0?Blocks.RED_SAND:Blocks.SAND);
            if (Math.abs(x-2*Math.sin(z*.19))<1.8)
                m.put(new BlockPos(x,63,z),r.nextInt(3)==0 ? Blocks.GRAVEL : Blocks.COARSE_DIRT);
            if (type==Terrain.BRIDGE && Math.abs(z)<=4) {
                m.put(new BlockPos(x,63,z), Math.abs(x)<=3 ? Blocks.STONE_BRICKS : Blocks.WATER);
                if(Math.abs(x)==4) m.put(new BlockPos(x,64,z),Blocks.STONE_BRICK_WALL);
            }
        }
        for (int side:new int[]{-1,1}) {
            Block flag=side<0?Blocks.CYAN_WOOL:Blocks.RED_WOOL;
            for (int x:new int[]{-13,13}) {
                int z=side*21;
                for (int h=0;h<8;h++) m.put(new BlockPos(x,64+h,z),Blocks.STRIPPED_SPRUCE_LOG);
                for (int k=1;k<=5;k++) for (int h=0;h<3;h++) {
                    if (h==1&&k==5) continue;
                    m.put(new BlockPos(x+k,71-h,z),k==2 ? Blocks.YELLOW_WOOL:flag);
                }
            }
            for (int x:new int[]{-17,17}) {
                int z=side*15;
                for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++) {
                    m.put(new BlockPos(x+dx,67-Math.abs(dx),z+dz), dz==0?flag:Blocks.WHITE_WOOL);
                    if (dz==-side*3 && Math.abs(dx)==2) m.put(new BlockPos(x+dx,64,z+dz),Blocks.SPRUCE_LOG);
                }
                m.put(new BlockPos(x,64,z),Blocks.HAY_BLOCK);
            }
        }
        for(int i=0;i<52;i++) {
            int x=(i%2==0 ? -1 : 1)*(20+r.nextInt(9)),z=r.nextInt(54)-27;
            if (Math.abs(z)<6 && type==Terrain.BRIDGE) continue;
            if(type==Terrain.HIGH || type==Terrain.SAND) rock(m,x,z,r.nextInt(5)+2,type==Terrain.SAND);
            else pine(m,x,z,r.nextInt(4)+4);
        }
        if(type==Terrain.FOREST) {
            for(int i=0;i<27;i++) pine(m,(i%2==0 ? -1 : 1)*(4+r.nextInt(14)),r.nextInt(19)-9,5+r.nextInt(3));
        } else if(type==Terrain.HIGH) {
            for(int i=0;i<12;i++) rock(m,(i%2==0 ? -1 : 1)*(6+r.nextInt(12)),r.nextInt(17)-8,2+r.nextInt(3),false);
        } else if(type!=Terrain.BRIDGE) {
            for (int i=0;i<5;i++) rock(m,(i%2==0?-1:1)*(8+r.nextInt(10)),r.nextInt(15)-7,2,type==Terrain.SAND);
        }
        return m;
    }
    private static void pine(Map<BlockPos,Block> m,int x,int z,int h) {
        for (int y=0;y<h;y++) m.put(new BlockPos(x,64+y,z),Blocks.SPRUCE_LOG);
        for (int y=3;y<=h+1;y++) {
            int radius=y>h?0:y==h?1:2;
            for (int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++)
                if (Math.abs(dx)+Math.abs(dz)<=radius+1) m.putIfAbsent(new BlockPos(x+dx,64+y,z+dz),Blocks.SPRUCE_LEAVES);
        }
    }
    private static void rock(Map<BlockPos,Block> m,int x,int z,int h,boolean sand) {
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++)
            for(int j=0;j<h-Math.abs(dx)-Math.abs(dz);j++)
                m.put(new BlockPos(x+dx,64+j,z+dz),sand?Blocks.SANDSTONE : j>4?Blocks.SNOW_BLOCK : (dx+dz+j)%3==0 ? Blocks.COBBLESTONE:Blocks.ANDESITE);
    }
}
