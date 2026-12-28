package cn.blockcrown;

import cn.blockcrown.sim.Blockade;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import java.util.ArrayList;
import java.util.List;

/** Single owner of the temporary air-to-timber patches for a scene. Siege,
 * relief and walking share the v1 shutter list in the player backup. */
final class GateShutters {
    private final FieldGround ground;
    private final ServerLevel level;
    private final ServerPlayer hero;
    private final int cx,cz,condition;
    private int sealed;
    final int site;
    final List<BlockPos> door=new ArrayList<>();

    GateShutters(FieldGround ground,ServerPlayer hero,int site,int condition){
        this.ground=ground;level=ground.level;this.hero=hero;
        this.site=site;this.condition=condition;
        cx=Realm.PLACES[site].bx();cz=Realm.PLACES[site].bz();
    }
    boolean complete(){return sealed==15;}
    boolean outside(int z){return z<cz-Realm.WALL-2;}
    void close(boolean field){
        if(complete()||!hero.getPersistentData().contains(Battle.BACKUP))return;
        for(int a=0;a<4;a++){
            if((sealed&(1<<a))!=0)continue;
            boolean horizontal=(a&1)==0;
            int x=cx+Blockade.dx(a)*Realm.WALL,z=cz+Blockade.dz(a)*Realm.WALL;
            int sx=horizontal?3:0,sz=horizontal?0:3;
            // Only the battlefield's main approach is requested eagerly.
            // A distant city on a walk must not load four new chunks.
            if((!field||a!=0)&&(!level.hasChunk((x-sx)>>4,(z-sz)>>4)||
                    !level.hasChunk((x+sx)>>4,(z+sz)>>4)))continue;
            int floor=ground.atlas.column(x,z).floor()+1;
            if(!field&&!level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(x-sx,floor,z-sz,x+sx+1,floor+7,z+sz+1)).isEmpty())continue;
            int start=door.size();
            for(int i=-3;i<=3;i++)for(int j=0;j<(Math.abs(i)==3?6:7);j++){
                var pos=new BlockPos(x+(horizontal?i:0),floor+j,z+(horizontal?0:i));
                if(level.getBlockState(pos).isAir())door.add(pos);
            }
            // Commit the undo record before changing the first block.
            hero.getPersistentData().getCompound(Battle.BACKUP).putLongArray("shutter",
                door.stream().mapToLong(BlockPos::asLong).toArray());
            for(int i=start;i<door.size();i++){
                var pos=door.get(i);
                int dy=pos.getY()-floor;
                boolean centre=horizontal?pos.getX()==x:pos.getZ()==z;
                board(pos,dy,centre,a!=0||SiegeLayout.board(condition,pos.getX()-x,dy));
            }
            sealed|=1<<a;
        }
    }
    void clear(){
        restore(level,hero.getPersistentData().getCompound(Battle.BACKUP));
        door.clear();sealed=0;
    }
    static boolean timber(Block b){
        return b==Blocks.SPRUCE_PLANKS||b==Blocks.STRIPPED_DARK_OAK_LOG||b==Blocks.DARK_OAK_PLANKS;
    }
    void board(BlockPos pos,int height,boolean centre,boolean solid){
        var current=level.getBlockState(pos);
        if(!solid){
            if(timber(current.getBlock()))level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }else if(current.isAir()){
            Block b=height==1||height==5?Blocks.STRIPPED_DARK_OAK_LOG:centre?Blocks.DARK_OAK_PLANKS:Blocks.SPRUCE_PLANKS;
            level.setBlock(pos,b.defaultBlockState(),Block.UPDATE_ALL);
        }
    }
    static void restore(ServerLevel level,CompoundTag t){
        if(level==null||!t.contains("shutter")||level.dimension()!=Battle.DIM)return;
        long[] positions=t.getLongArray("shutter");
        if(positions.length>4*49)return;
        for(long raw:positions){
            BlockPos pos=BlockPos.of(raw);var state=level.getBlockState(pos);
            if(timber(state.getBlock()))
                level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        }
        t.remove("shutter");
    }
}
