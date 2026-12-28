package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

import static net.minecraft.world.level.block.Blocks.*;

/** Only these surveyed flag cloths and works may change with the political ledger.
 * This runs on the server thread. The generator never looks at a player's campaign.
 */
final class Charter {
    static final Block[] FIELD={RED_WOOL,CYAN_WOOL,GREEN_WOOL,PURPLE_WOOL,LIGHT_BLUE_WOOL,BLUE_WOOL,ORANGE_WOOL,BROWN_WOOL,YELLOW_WOOL,BROWN_WOOL};
    private static final Block[] TRIM={YELLOW_WOOL,WHITE_WOOL,WHITE_WOOL,YELLOW_WOOL,WHITE_WOOL,WHITE_WOOL,BLACK_WOOL,ORANGE_WOOL,BLACK_WOOL,YELLOW_WOOL};
    static final Block[] TILE={RED_TERRACOTTA,CYAN_TERRACOTTA,GREEN_TERRACOTTA,PURPLE_TERRACOTTA,LIGHT_BLUE_TERRACOTTA,BLUE_TERRACOTTA,ORANGE_TERRACOTTA,BROWN_TERRACOTTA,YELLOW_TERRACOTTA,BROWN_TERRACOTTA};
    record Standard(BlockPos pos,boolean ceramic,boolean accent,int dx,int h) {
        BlockState state(int side){
            if(ceramic)return TILE[side].defaultBlockState();
            boolean highlight=accent;
            if(h>0){
                int k=Math.abs(dx);
                highlight=h==7+k||switch(side){
                    case 1 -> h==13&&k<2||k==0&&h>=10&&h<=17||k==2&&h>=14&&h<=16||k==1&&h==14;
                    case 2 -> k==0&&h>=10&&h<=14||k==1&&h>=14&&h<=17||k==2&&(h==15||h==17);
                    case 3 -> k==0&&h>=11&&h<=15||k==1&&h>=13&&h<=15||k==2&&(h==15||h==16);
                    case 4 -> k==0&&h>=10&&h<=17||h==14||Math.abs(h-14)==k;
                    case 5 -> h==11&&k<=1||h==12||k==0&&h>=13&&h<=17||dx==-1&&h>=13&&h<=16||dx==1&&h==13;
                    case 6 -> Math.abs(h-14)+k==2||k==0&&(h==10||h==17||h==14);
                    case 7 -> k==0&&h>=10&&h<=13||k==1&&(h==13||h==15)||k==2&&h>=14&&h<=17;
                    case 8 -> k==0&&h>=10&&h<=16||k==1&&h>=12&&h<=14||k==2&&h>=13&&h<=16;
                    case 9 -> h==15&&k!=1||h==14&&dx!=1||h==13&&k!=0||h==12&&dx!=-1&&k!=0||h==11&&k==2;
                    default -> Math.abs(h-14)+k==2||k==0&&h>=10&&h<=14;
                };
            }
            return (highlight?TRIM:FIELD)[side].defaultBlockState();
        }
    }
    private record Change(BlockPos pos,BlockState state,boolean cloth) {}
    private final Map<Long,ArrayDeque<Change>> batches=new LinkedHashMap<>();
    private final FieldGround ground;
    private final int x,z,side;
    boolean owns(int faction){return side==faction;}
    private int age;
    Charter(FieldGround ground,Campaign.Site site,int index){
        this.ground=ground;
        var p=Realm.PLACES[index];
        x=p.bx();z=p.bz()-(p.town()?76:30);side=site.faction;
        var generator=(MarchGenerator)ground.level.getChunkSource().getGenerator();
        for(Standard s:generator.townPlan(index).dyes)put(s.pos,s.state(side),true);
        if(site.work>=1)beacons();
        if(site.work>=2)depot();
        if(site.work>=3)watch();
    }
    private void put(BlockPos pos,BlockState b,boolean cloth){
        batches.computeIfAbsent(ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4),a->new ArrayDeque<>()).add(new Change(pos,b,cloth));
    }
    private int groundY(int dx,int dz){return ground.atlas.column(x+dx,z+dz).floor()+1;}
    private void set(int dx,int y,int dz,BlockState state){put(new BlockPos(x+dx,y,z+dz),state,false);}
    private void set(int dx,int y,int dz,Block block){set(dx,y,dz,block.defaultBlockState());}
    private void floor(int dx,int dz,int h){
        int surface=groundY(dx,dz);
        for(int yy=Math.min(h-1,surface-1);yy<h;yy++)set(dx,yy,dz,yy==h-1?STONE_BRICKS:COBBLESTONE);
        for(int yy=h;yy<surface;yy++)set(dx,yy,dz,AIR);
    }
    private void beacons(){
        for(int d:new int[]{-1,1}){
            int dx=5*d,h=groundY(dx,3);
            set(dx,h,3,CHISELED_STONE_BRICKS);
            for(int i=1;i<6;i++)set(dx,h+i,3,DARK_OAK_LOG);
            set(dx,h+6,3,STONE_BRICK_SLAB);
            set(4*d,h+4,3,DARK_OAK_FENCE);set(4*d,h+3,3,LANTERN);
            for(int n=1;n<=3;n++)set((5+n)*d,h+5,3,n==2?TRIM[side]:FIELD[side]);
            for(int n=1;n<=2;n++)set((5+n)*d,h+4,3,FIELD[side]);
        }
    }
    private void depot(){
        int h=groundY(8,0);
        for(int i=8;i<=14;i++)for(int j=-3;j<=3;j++){
            floor(i,j,h);
            boolean corner=(i==8||i==14)&&Math.abs(j)==3;
            if(corner||i==14||Math.abs(j)==3)for(int k=0;k<5;k++)
                set(i,h+k,j,corner?DARK_OAK_LOG:k<2?COBBLESTONE:SPRUCE_PLANKS);
            if(i==8)set(i,h+4,j,DARK_OAK_LOG);
            if(i==13&&j!=0)set(i,h,j,j==1?SMITHING_TABLE:j==-2?ANVIL:STRIPPED_OAK_LOG);
            if((i==10||i==11)&&Math.abs(j)==2)set(i,h,j,j<0?HAY_BLOCK:OAK_LOG);
        }
        for(int i=7;i<=15;i++)for(int j=-4;j<=4;j++){
            int yy=h+8-Math.abs(j);
            if((i==8||i==14)&&Math.abs(j)<3)for(int k=h+5;k<yy;k++)set(i,k,j,SPRUCE_PLANKS);
            set(i,yy,j,j==0?DARK_OAK_SLAB.defaultBlockState():DARK_OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING,j>0?Direction.NORTH:Direction.SOUTH));
        }
        set(13,h+1,0,LANTERN);set(13,h,0,CRAFTING_TABLE);
        set(8,h+6,0,FIELD[side]);set(8,h+5,0,TRIM[side]);
    }
    private void watch(){
        int h=groundY(-9,0);
        for(int i=-14;i<=-8;i++)for(int j=-3;j<=3;j++){
            floor(i,j,h);
            boolean corner=(i==-14||i==-8)&&Math.abs(j)==3;
            boolean edge=i==-14||i==-8||Math.abs(j)==3;
            if(corner){
                for(int k=0;k<=12;k++)set(i,h+k,j,DARK_OAK_LOG);
                set(i,h+13,j,LANTERN);
            }else if(edge){
                if(i!=-8||j!=0)for(int k=0;k<3;k++)set(i,h+k,j,COBBLESTONE);
                for(int k=3;k<=9;k++)set(i,h+k,j,k==4||k==8?STRIPPED_OAK_LOG:SPRUCE_PLANKS);
                set(i,h+11,j,OAK_FENCE);
            }
            if(i!=-13||j!=0)set(i,h+10,j,DARK_OAK_PLANKS);
        }
        for(int k=0;k<=10;k++)set(-13,h+k,0,LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.EAST));
        for(int k=11;k<=17;k++)set(-11,h+k,0,SPRUCE_LOG);
        set(-11,h+18,0,GOLD_BLOCK);
        for(int i=1;i<=4;i++)for(int k=15;k<=17;k++)set(-11-i,h+k,0,k==16&&i==2?TRIM[side]:FIELD[side]);
        set(-10,h,2,CRAFTING_TABLE);set(-10,h+1,2,LANTERN);
    }
    private static boolean banner(BlockState old){
        for(int i=0;i<FIELD.length;i++)if(old.is(FIELD[i])||old.is(TRIM[i])||old.is(TILE[i]))return true;
        return false;
    }
    void tick(){
        if(batches.isEmpty()||--age>0)return;
        ServerLevel level=ground.level;
        int checks=320,writes=100;
        for(var it=batches.entrySet().iterator();it.hasNext();){
            var entry=it.next();
            long key=entry.getKey();
            var chunk=level.getChunkSource().getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key));
            if(chunk==null)continue;
            var q=entry.getValue();
            while(!q.isEmpty()){
                Change c=q.removeFirst();
                var old=chunk.getBlockState(c.pos);
                if(old!=c.state&&(!c.cloth||banner(old))){
                    level.setBlock(c.pos,c.state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
                    writes--;
                }
                if(--checks<=0||writes<=0)return;
            }
            it.remove();
        }
        age=20;
    }
}
