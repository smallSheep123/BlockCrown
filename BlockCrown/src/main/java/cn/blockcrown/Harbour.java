package cn.blockcrown;

import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.blockcrown.sim.HarbourPlan.*;
import static net.minecraft.world.level.block.Blocks.*;

/**
 * A cargo wharf below the south gate of Windward Harbour. Local x points to the bow
 * of the merchantman, z is seaward and y=0 is the top course of the quay, three blocks
 * above mean high water. No world reads, block ticks, entities or neighbour chunk writes.
 */
final class Harbour {
    private static final int[] SIGNS={-1,1};
    private static final Realm.Place PORT=Realm.PLACES[SITE];
    private static final int LEVEL=SHIP_DECK-DECK;
    private static final int WATERLINE=Terrain.SEA-DECK;
    private record Piece(int x,int y,int z,BlockState state){}
    private final Map<Long,List<Piece>> lots=new HashMap<>();
    // A plan exists only while composing this one district. Repeated positions (hatches,
    // windows, rigging crossing sails) are resolved before generating any chunk.
    private Map<BlockPos,BlockState> writes=new HashMap<>();
    private final Terrain.Atlas map;
    static boolean intersects(int x0,int z0){
        int a=x0-PORT.bx(),b=z0-PORT.bz();
        return a>=-52&&a<=40&&b>=70&&b<=170;
    }
    Harbour(Terrain.Atlas atlas){
        map=atlas;
        apron();pontoons();customsHouse();cargo();crane();lighter();merchantman();
        writes.forEach((p,s)->lots.computeIfAbsent(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4),k->new ArrayList<>())
            .add(new Piece(p.getX(),p.getY(),p.getZ(),s)));
        writes=null;
    }
    void paint(MarchGenerator.Painter painter){
        var batch=lots.get(painter.chunk.getPos().toLong());
        if(batch!=null)for(var e:batch)painter.put(e.x,e.y,e.z,e.state);
    }
    private void put(int x,int y,int z,Block block){put(x,y,z,block.defaultBlockState());}
    private void put(int x,int y,int z,BlockState state){
        writes.put(new BlockPos(PORT.bx()+x,DECK+y,PORT.bz()+z),state);
    }
    private int bed(int x,int z){return map.column(PORT.bx()+x,PORT.bz()+z).bed()-DECK;}
    private void post(int x,int z,int low,int high,Block b){
        for(int y=low;y<=high;y++)put(x,y,z,b);
    }
    private void axis(int x,int y,int z,Block b,Direction.Axis axis){
        put(x,y,z,b.defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis));
    }
    private void cross(int x,int y,int z,Block b){axis(x,y,z,b,Direction.Axis.X);}
    private void along(int x,int y,int z,Block b){axis(x,y,z,b,Direction.Axis.Z);}
    private void stair(int x,int y,int z,Block b,Direction toward){
        put(x,y,z,b.defaultBlockState().setValue(StairBlock.FACING,toward));
    }
    private void lamp(int x,int y,int z){
        put(x,y,z,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
    }
    private void rail(int x,int y,int z,boolean eastWest){
        put(x,y,z,DARK_OAK_FENCE.defaultBlockState().setValue(FenceBlock.EAST,eastWest)
            .setValue(FenceBlock.WEST,eastWest).setValue(FenceBlock.NORTH,!eastWest)
            .setValue(FenceBlock.SOUTH,!eastWest));
    }
    private void rope(int x,int y,int z,BlockState cord){
        // The line passes behind sailcloth and spars. Its cleats must never punch
        // through an existing sail, the yard, or the bow lantern's supporting timber.
        writes.putIfAbsent(new BlockPos(PORT.bx()+x,DECK+y,PORT.bz()+z),cord);
    }
    private void stay(int x0,int y0,int x1,int y1,int z){
        int last=y0;
        var strand=CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        var left=DARK_OAK_FENCE.defaultBlockState().setValue(FenceBlock.WEST,true);
        var right=DARK_OAK_FENCE.defaultBlockState().setValue(FenceBlock.EAST,true);
        for(int x=x0+1;x<x1;x++){
            int y=y0+Math.round((y1-y0)*(x-x0)/(float)(x1-x0));
            if(y==last)rope(x,y,z,strand);
            else{
                rope(x,last,z,left);
                rope(x,y,z,right);
            }
            last=y;
        }
        if(last!=y1)rope(x1,last,z,left);
    }
    private void ladder(int x,int z,int y0,int y1,Direction face){
        var rung=LADDER.defaultBlockState().setValue(LadderBlock.FACING,face);
        for(int y=y0;y<=y1;y++)put(x,y,z,rung.setValue(LadderBlock.WATERLOGGED,y<=WATERLINE));
    }
    private void swimLadder(int x,int z,Direction face){
        // Start at a swimmer's feet, not a block above the water where the bottom
        // rung is unreachable. The shallow ledge at the quay only takes one wet rung.
        ladder(x,z,Math.max(WATERLINE-1,bed(x,z)+1),0,face);
    }

    private void apron(){
        // Continue the seven-block street over the last rise. The stone sill of each
        // stair is evaluated against the same heightfield as the street inside the gates.
        for(int x=-3;x<=3;x++)for(int z=86;z<98;z++){
            int h=bed(x,z);
            put(x,h,z,Math.abs(x)==2?POLISHED_ANDESITE:STONE_BRICKS);
            if(bed(x,z-1)>h)stair(x,h+1,z,STONE_BRICK_STAIRS,Direction.NORTH);
            else if(bed(x,z+1)>h)stair(x,h+1,z,STONE_BRICK_STAIRS,Direction.SOUTH);
        }
        for(int x=-33;x<=33;x++)for(int z=98;z<SHORE;z++){
            int wear=Terrain.hash(map.seed+214,x,z)%37;
            boolean stripe=Math.abs(x)==2||z==107||z==SHORE-1;
            put(x,0,z,stripe?POLISHED_ANDESITE:wear<3?ANDESITE:wear==4?CRACKED_STONE_BRICKS:STONE_BRICKS);
            if(z==SHORE-1){
                post(x,z,-6,-1,x%6==0?POLISHED_ANDESITE:STONE_BRICKS);
                if(x%6==0&&x!=0&&Math.abs(x)<30)put(x,1,z,POLISHED_BLACKSTONE_WALL);
            }
        }
        for(int sign:SIGNS){
            for(int z:new int[]{87,95}){
                int x=sign*5,h=bed(x,z);
                post(x,z,h,h+1,CHISELED_STONE_BRICKS);
                post(x,z,h+2,h+4,DARK_OAK_FENCE);
                put(x,h+5,z,LANTERN);
            }
            // Ladders also run down the stone quay. A swimmer cannot get trapped below it.
            swimLadder(sign*12,SHORE,Direction.SOUTH);
            put(sign*12,1,SHORE-1,AIR);
        }
    }
    private void piles(int x,int z){
        int bottom=bed(x,z);
        put(x,bottom,z,COBBLESTONE);
        post(x,z,bottom+1,-1,DARK_OAK_LOG);
    }
    private void pontoon(int x0,int x1,int z0,int z1){
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++){
            boolean side=x==x0||x==x1,end=z==z1||z==z0;
            boolean joist=(z-z0)%5==0||end;
            if(joist&&(side||(x-x0)%6==0))piles(x,z);
            if(joist)cross(x,-1,z,STRIPPED_DARK_OAK_LOG);
            else if(side||(x-x0)%3==0)along(x,-1,z,STRIPPED_SPRUCE_LOG);
            if(end)cross(x,0,z,STRIPPED_SPRUCE_LOG);
            else if(side)along(x,0,z,STRIPPED_SPRUCE_LOG);
            else put(x,0,z,(x+17*z)%9==0?OAK_PLANKS:SPRUCE_PLANKS);
        }
    }
    private void pontoons(){
        pontoon(-3,3,SHORE,MOLE-8);
        pontoon(-33,33,MOLE-7,MOLE);
        pontoon(-28,-24,SHORE,MOLE-8);
        pontoon(24,28,SHORE,MOLE-8);
        for(int side:SIGNS){
            for(int z:new int[]{SHORE,122,132}){
                int x=3*side;
                post(x,z,0,1,STRIPPED_DARK_OAK_LOG);
                post(x,z,2,3,SPRUCE_FENCE);
                put(x,4,z,LANTERN);
            }
            for(int z:new int[]{117,127,137}){
                int x=3*side;
                piles(x,z);
                swimLadder(x+side,z,side>0?Direction.EAST:Direction.WEST);
            }
            for(int z:new int[]{117,127,137}){
                int x=24*side;
                piles(x,z);
                swimLadder(x-side,z,side<0?Direction.EAST:Direction.WEST);
            }
            piles(30*side,MOLE);
            swimLadder(30*side,MOLE+1,Direction.SOUTH);
            for(int x:new int[]{10,16,23,31}){
                piles(x*side,MOLE);
                post(x*side,MOLE,0,1,STRIPPED_DARK_OAK_LOG);
                put(x*side,2,MOLE,x==31?LANTERN:POLISHED_BLACKSTONE_SLAB);
            }
            for(int z:new int[]{MOLE-7,MOLE}){
                post(33*side,z,0,4,DARK_OAK_LOG);
                put(33*side,5,z,LANTERN);
            }
            for(int z=MOLE-6;z<MOLE;z++)rail(33*side,1,z,false);
        }
    }
    private void customsHouse(){
        // The sail loft has a clear eastern entrance and an open loading bay on the quay.
        for(int x=-30;x<=-16;x++)for(int z=98;z<=107;z++){
            boolean gable=x==-30||x==-16;
            int d=Math.min(z-98,107-z);
            if(gable||d==0){
                for(int y=1;y<=6+(gable?d:0);y++){
                    if(x==-16&&z>=101&&z<=104&&y<=4||z==107&&x>=-26&&x<=-22&&y<=4)continue;
                    boolean window=(y==3||y==4)&&(gable?z==100||z==105:x%4==0);
                    boolean beam=y==1||y==5||gable&&(z==100||z==105||d==0)||x%5==0;
                    put(x,y,z,window?CYAN_STAINED_GLASS:beam?STRIPPED_DARK_OAK_LOG:CALCITE);
                }
            }
        }
        for(int x=-31;x<=-15;x++)for(int z=97;z<=108;z++){
            int d=Math.min(z-97,108-z);
            stair(x,6+d,z,d==0?DARK_PRISMARINE_STAIRS:WAXED_OXIDIZED_CUT_COPPER_STAIRS,
                z<=102?Direction.SOUTH:Direction.NORTH);
            if(d==5)put(x,12,z,SPRUCE_SLAB);
        }
        for(int x=-28;x<=-18;x+=5){
            for(int z=98;z<=107;z++)along(x,6,z,STRIPPED_SPRUCE_LOG);
            lamp(x,5,102);
        }
        for(int z:new int[]{100,105}){
            put(-28,1,z,LOOM);put(-27,1,z,CRAFTING_TABLE);
            post(-18,z,1,2,WHITE_WOOL);put(-19,1,z,LIGHT_GRAY_WOOL);
        }
        for(int x:new int[]{-26,-22}){cross(x,5,108,STRIPPED_OAK_LOG);lamp(x,4,108);}
        // Spare spars rest on the slope outside the sail loft, clear of its two doors.
        for(int x=-22;x<=-13;x++){
            for(int z=94;z<=96;z++)cross(x,bed(x,z)+1,z,STRIPPED_SPRUCE_LOG);
            if(x>-22&&x<-13)cross(x,bed(x,95)+2,95,STRIPPED_OAK_LOG);
        }
    }
    private void cargo(){
        // Blue striped market awning and stacked finished canvas. Only inert props.
        for(int x:new int[]{16,23,30})for(int z:new int[]{99,105})post(x,z,1,5,SPRUCE_LOG);
        for(int x=15;x<=31;x++)for(int z=98;z<=106;z++){
            int y=5+Math.min(z-98,106-z)/2;
            if(x==16||x==23||x==30)along(x,y-1,z,STRIPPED_SPRUCE_LOG);
            put(x,y,z,(x&3)<2?CYAN_WOOL:WHITE_WOOL);
        }
        for(int x=17;x<30;x++){
            if(x==20||x==21||x==26||x==27)continue;
            cross(x,1,104,STRIPPED_OAK_LOG);
            put(x,2,104,(x&1)==0?WHITE_WOOL:BLUE_WOOL);
        }
        for(int x:new int[]{17,29}){
            post(x,100,1,2,HAY_BLOCK);put(x,1,101,SMITHING_TABLE);
            put(x,2,101,LANTERN);
        }
        for(int x=13;x<=16;x++){
            int ground=bed(x,95);
            cross(x,ground+1,95,STRIPPED_OAK_LOG);
            put(x,ground+2,95,x<=14?HAY_BLOCK:WHITE_WOOL);
            put(x,bed(x,94)+1,94,x==14?WHITE_WOOL:STRIPPED_SPRUCE_LOG);
        }
        for(int side:SIGNS){
            for(int x=15;x<=18;x++){
                put(x*side,1,MOLE-6,x==18?HAY_BLOCK:STRIPPED_OAK_LOG);
                put(x*side,1,MOLE-5,STRIPPED_OAK_LOG);
                if(x!=15)put(x*side,2,MOLE-6,x==16?OAK_PLANKS:WHITE_WOOL);
            }
            put(15*side,2,MOLE-6,LANTERN);
        }
    }

    private void crane(){
        // Timber derrick on a four-pile footing. The tongue projects west over the water.
        for(int x:new int[]{25,28})for(int z:new int[]{114,118}){
            piles(x,z);
            post(x,z,0,3,STRIPPED_DARK_OAK_LOG);
            put(x,4,z,WAXED_EXPOSED_COPPER);
        }
        for(int x=25;x<=28;x++)for(int z=114;z<=118;z++)put(x,3,z,DARK_OAK_PLANKS);
        for(int z=115;z<=117;z++){
            post(27,z,4,18,STRIPPED_SPRUCE_LOG);
            for(int x=12;x<=32;x++)if(z==116||x>=22)cross(x,14,z,STRIPPED_DARK_OAK_LOG);
        }
        // A continuous knee brace starts under the tongue and bears on the kingpost.
        for(int x=17;x<27;x++){
            int y=14-(x-16)/2;
            cross(x,y,116,STRIPPED_OAK_LOG);
            if((x&1)==0)cross(x,y+1,116,STRIPPED_OAK_LOG);
        }
        for(int z:new int[]{115,117}){
            post(31,z,11,13,STONE_BRICKS);post(32,z,11,13,STONE_BRICKS);
            post(13,z,6,13,CHAIN);put(13,14,z,WAXED_CUT_COPPER);
            for(int x=12;x<=14;x++)cross(x,5,z,STRIPPED_SPRUCE_LOG);
        }
        for(int x=12;x<=14;x++)put(x,5,116,SPRUCE_PLANKS);
        put(12,6,116,HAY_BLOCK);put(13,6,116,STRIPPED_OAK_LOG);put(14,6,116,LIGHT_GRAY_WOOL);
        stay(13,14,27,18,116);
        put(27,19,116,LANTERN);
    }

    private void lighter(){
        // Low clinker-built tender in the west basin. Its oars remain inboard.
        for(int z=117;z<=133;z++){
            int d=Math.abs(z-125),beam=d==8?0:d>=6?1:d==5?2:3;
            for(int x=-beam;x<=beam;x++){
                int u=x-18;
                put(u,-4,z,DARK_OAK_PLANKS);put(u,-3,z,SPRUCE_PLANKS);
                put(u,-2,z,Math.abs(x)==beam?STRIPPED_SPRUCE_LOG:OAK_PLANKS);
                if(Math.abs(x)==beam&&z!=122)along(u,-1,z,STRIPPED_DARK_OAK_LOG);
                else if((z-119)%4==0)cross(u,-1,z,STRIPPED_OAK_LOG);
            }
        }
        for(int x=-20;x<=-16;x++)cross(x,5,125,STRIPPED_SPRUCE_LOG);
        for(int x=-20;x<=-16;x++)put(x,4,125,(x&1)==0?WHITE_WOOL:LIGHT_GRAY_WOOL);
        post(-18,125,-1,7,SPRUCE_LOG);put(-18,8,125,LANTERN);
        put(-19,-1,129,HAY_BLOCK);put(-18,-1,129,WHITE_WOOL);
        put(-23,-1,122,SPRUCE_PLANKS);
        stair(-23,0,122,SPRUCE_STAIRS,Direction.WEST);
        stair(-22,-1,122,SPRUCE_STAIRS,Direction.WEST);
        put(-22,-2,122,DARK_OAK_PLANKS);
    }

    private static int beam(int x){
        if(x<-21)return 5;
        if(x<-14)return 6;
        if(x<=12)return 7;
        if(x<=17)return 6;
        if(x<=20)return 5;
        return Math.max(1,5-(x-20+1)/2);
    }
    private void hull(){
        for(int x=-25;x<=28;x++){
            int r=beam(x);
            // Narrow the underwater frames progressively into the keel.
            for(int y=-8;y<=LEVEL;y++){
                int width=Math.max(0,r-(y<-6?7:y<-5?4:y<-4?2:y<-3?1:0));
                for(int t=-width;t<=width;t++){
                    int z=VESSEL+t;
                    boolean rim=Math.abs(t)==width;
                    if(y==LEVEL){
                        if(rim)cross(x,y,z,STRIPPED_SPRUCE_LOG);
                        else put(x,y,z,(x+26)%5==0?SPRUCE_PLANKS:OAK_PLANKS);
                    }else if(y==-8)cross(x,y,z,DARK_OAK_LOG);
                    else if(rim){
                        if(y==1)cross(x,y,z,STRIPPED_DARK_OAK_LOG);
                        else put(x,y,z,y<-3?DARK_OAK_PLANKS:y==-3?SPRUCE_PLANKS:
                            y==0?(x%7==0?WAXED_CUT_COPPER:CYAN_TERRACOTTA):
                            x%5==0?STRIPPED_DARK_OAK_LOG:SPRUCE_PLANKS);
                    }else put(x,y,z,y<WATERLINE?DARK_OAK_PLANKS:SPRUCE_PLANKS);
                }
            }
            for(int s:SIGNS){
                int z=VESSEL+r*s;
                if(x>=-16&&x<=18&&!(s<0&&x>=3&&x<=8)){
                    if(x%5==0||x==-16||x==18)put(x,3,z,DARK_OAK_LOG);
                    else rail(x,3,z,true);
                }
                if(x==-16||x==10)put(x,4,z,LANTERN);
            }
        }
        // A four-wide, stepped gangway joins the mole directly to the open deck.
        for(int x=4;x<=7;x++){
            along(x,0,MOLE+1,STRIPPED_SPRUCE_LOG);
            stair(x,1,MOLE+1,SPRUCE_STAIRS,Direction.SOUTH);
            along(x,1,MOLE+2,STRIPPED_SPRUCE_LOG);
            along(x,1,MOLE+3,STRIPPED_SPRUCE_LOG);
            stair(x,2,MOLE+3,SPRUCE_STAIRS,Direction.SOUTH);
        }
        for(int x:new int[]{-20,20}){
            int last=VESSEL-beam(x);
            post(x,MOLE,0,2,DARK_OAK_LOG);
            for(int z=MOLE+1;z<last;z++)along(x,1,z,CHAIN);
            post(x,last,0,3,STRIPPED_DARK_OAK_LOG);
        }
    }
    private void stern(){
        // Quarterdeck over a walk-in stern cabin, with two companionways clear of the doors.
        for(int x=-25;x<=-17;x++)for(int t=-5;t<=5;t++){
            int z=VESSEL+t;
            if(x==-25||x==-17||Math.abs(t)==5)for(int y=3;y<=6;y++){
                if(x==-17&&Math.abs(t)<=1&&y<=5)continue;
                boolean window=(y==4||y==5)&&(x==-25&&Math.abs(t)<5&&t%3!=0||Math.abs(t)==5&&x<-18&&x>-25&&x%3!=0);
                boolean timber=x==-25&&t%3==0||x==-17&&t%2==0||x%3==0&&Math.abs(t)==5;
                put(x,y,z,window?YELLOW_STAINED_GLASS:timber?STRIPPED_DARK_OAK_LOG:
                    y==3||y==6?DARK_OAK_PLANKS:BLUE_TERRACOTTA);
            }
            put(x,7,z,SPRUCE_PLANKS);
            if(x==-25)rail(x,8,z,false);
            else if(Math.abs(t)==5)rail(x,8,z,true);
        }
        for(int s:SIGNS){
            for(int i=0;i<5;i++){
                int x=-13-i,z=VESSEL+s*3;
                post(x,z,3,2+i,SPRUCE_PLANKS);
                stair(x,3+i,z,DARK_OAK_STAIRS,Direction.WEST);
            }
            post(-25,VESSEL+s*5,3,9,STRIPPED_DARK_OAK_LOG);
            put(-25,10,VESSEL+s*5,LANTERN);
            put(-23,3,VESSEL+s*3,CARTOGRAPHY_TABLE);put(-23,4,VESSEL+s*3,LANTERN);
            for(int x=-24;x<=-20;x++)put(x,8,VESSEL+s*3,DARK_OAK_SLAB);
        }
        for(int t=-4;t<=4;t++){
            along(-26,6,VESSEL+t,STRIPPED_OAK_LOG);
            if((t&1)==0)put(-26,5,VESSEL+t,WAXED_CUT_COPPER);
        }
        post(-26,VESSEL,-5,1,STRIPPED_DARK_OAK_LOG);
        post(-27,VESSEL,-5,-1,DARK_OAK_PLANKS);
        // A shipowner's swallowtail hangs from the stern gaff, independent of the
        // city colours and the three smaller wind pennants at the mastheads.
        post(-24,VESSEL,8,18,STRIPPED_SPRUCE_LOG);
        for(int i=1;i<=7;i++)cross(-24-i,18,VESSEL,STRIPPED_SPRUCE_LOG);
        for(int i=-2;i<=2;i++)for(int k=1;k<=7;k++){
            if(k>5&&Math.abs(i)<k-5)continue;
            put(-28+i,18-k,VESSEL,Math.abs(i)+Math.abs(k-3)==2?WHITE_WOOL:CYAN_WOOL);
        }
    }
    private void bow(){
        for(int x=19;x<=28;x++)for(int t=-beam(x);t<=beam(x);t++){
            int z=VESSEL+t;
            post(x,z,3,4,Math.abs(t)==beam(x)?DARK_OAK_PLANKS:SPRUCE_PLANKS);
            put(x,5,z,OAK_PLANKS);
            if(Math.abs(t)==beam(x))rail(x,6,z,true);
        }
        for(int s:SIGNS){
            for(int i=0;i<3;i++){
                int x=16+i,z=VESSEL+s*2;
                post(x,z,3,2+i,SPRUCE_PLANKS);
                stair(x,3+i,z,SPRUCE_STAIRS,Direction.EAST);
            }
            post(23,VESSEL+s*beam(23),4,6,STRIPPED_OAK_LOG);
            put(23,7,VESSEL+s*beam(23),LANTERN);
            post(27,VESSEL+s*2,1,4,WAXED_CUT_COPPER);
        }
        for(int x=24;x<=37;x++){
            int y=6+(x-24)/2;
            cross(x,y,VESSEL,STRIPPED_OAK_LOG);
            if(x>24)cross(x,y-1,VESSEL,STRIPPED_SPRUCE_LOG);
        }
        post(29,VESSEL,2,6,STRIPPED_OAK_LOG);
        post(30,VESSEL,4,6,GOLD_BLOCK);
        put(37,13,VESSEL,LANTERN);
        for(int x=8;x<=10;x++)for(int z=VESSEL+2;z<=VESSEL+4;z++)
            put(x,3,z,(x+z)%3==0?STRIPPED_OAK_LOG:WHITE_WOOL);
    }

    private static int yardX(int mast,int n){return mast-(int)Math.round(n*.72);}
    private static Block canvas(int n,int row,int depth,int half,boolean arms){
        int u=Math.abs(n),v=Math.abs(row-depth/2);
        if(row==depth-1)return CYAN_WOOL;
        if(arms){
            // Eight-pointed wind rose on the lower course of the mainmast.
            if(u+v<=1)return WAXED_CUT_COPPER;
            if(u+v==4||u==0&&v<=5||v==0&&u<=5||u==v&&u<=3)return CYAN_WOOL;
            if(u+v==3)return LIGHT_BLUE_WOOL;
        }
        if(u==half)return LIGHT_GRAY_WOOL;
        return WHITE_WOOL;
    }
    private void sail(int mast,int y,int half,int depth,boolean arms){
        // Square yards are braced round to port, so the woven face is visible both
        // from the south gate and from the end of the pier. Carry each joint over
        // to the previous rail for continuous cloth even at a diagonal.
        for(int n=-half-1;n<=half+1;n++){
            int x=yardX(mast,n);
            along(x,y,VESSEL+n,STRIPPED_SPRUCE_LOG);
            if(n>-half-1&&yardX(mast,n-1)!=x)along(x+1,y,VESSEL+n,STRIPPED_SPRUCE_LOG);
        }
        int previous=0;
        for(int row=1;row<=depth;row++){
            int edge=half-(int)Math.floor(row*1.9/depth);
            int wind=1+(int)Math.round(2*Math.sin(row*Math.PI/depth));
            for(int n=-edge;n<=edge;n++){
                int x=yardX(mast,n),z=VESSEL+n;
                Block fabric=canvas(n,row,depth,edge,arms);
                int seam=n>-edge&&yardX(mast,n-1)!=x?1:0;
                int first=row==depth?0:Math.min(previous,wind);
                for(int d=first;d<=Math.max(previous,wind)+seam;d++)put(x+d,y-row,z,fabric);
            }
            previous=wind;
        }
    }
    private void mast(int x,int base,int top){
        post(x,VESSEL,base,top,STRIPPED_DARK_OAK_LOG);
        put(x,top+1,VESSEL,WAXED_CUT_COPPER);
        for(int dir:SIGNS){
            post(x,VESSEL+dir,base,base+1,STRIPPED_SPRUCE_LOG);
            put(x,base+2,VESSEL+dir,WAXED_EXPOSED_COPPER);
            int span=beam(x)-1,h=top-10,last=span;
            var outer=DARK_OAK_FENCE.defaultBlockState().setValue(dir>0?FenceBlock.NORTH:FenceBlock.SOUTH,true);
            var inner=DARK_OAK_FENCE.defaultBlockState().setValue(dir>0?FenceBlock.SOUTH:FenceBlock.NORTH,true);
            for(int y=base;y<h;y++){
                int r=(int)Math.round(span*(h-y)/(double)(h-base));
                if(r==last)rope(x,y,VESSEL+dir*r,CHAIN.defaultBlockState());
                else{
                    rope(x,y,VESSEL+dir*last,outer);
                    rope(x,y,VESSEL+dir*r,inner);
                }
                last=r;
            }
        }
        for(int k=1;k<=6;k++){
            put(x+k,top,VESSEL,k==2?WHITE_WOOL:CYAN_WOOL);
            if(k<=4)put(x+k,top-1,VESSEL,k==2?WHITE_WOOL:CYAN_WOOL);
        }
    }
    private void merchantman(){
        hull();stern();bow();
        int main=MAIN_TOP-DECK,fore=FORE_TOP-DECK;
        sail(-19,23,5,9,false);
        sail(MAIN_MAST,main-10,10,16,true);
        sail(MAIN_MAST,main-3,7,6,false);
        sail(FORE_MAST,fore-9,7,11,false);
        sail(FORE_MAST,fore-3,5,5,false);
        mast(-19,8,26);
        mast(MAIN_MAST,3,main);
        mast(FORE_MAST,3,fore);
        // A real ladder reaches the crow's nest behind the braced yards.
        for(int a=-2;a<=2;a++)for(int b=-2;b<=2;b++){
            if(Math.abs(a*b)==4||a==0&&b==0)continue;
            int x=MAIN_MAST+a,z=VESSEL+b;
            put(x,main-12,z,DARK_OAK_PLANKS);
            if(Math.max(Math.abs(a),Math.abs(b))==2)rail(x,main-11,z,Math.abs(b)==2);
        }
        ladder(MAIN_MAST-1,VESSEL,3,main-12,Direction.WEST);
        // Fore stay over the projecting oak bowsprit.
        stay(FORE_MAST,fore-1,36,12,VESSEL);
    }
}
