package cn.blockcrown;

import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import java.util.function.BiConsumer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.world.level.block.Blocks.*;

/** Full-scale fortifications. An open gate has a seven-metre throat and an eight-metre vault. */
final class Citadel {
    static final int WALL=Realm.WALL, WALK=Realm.WALK;
    private final Realm.Stair[] stairs=new Realm.Stair[8];
    final int x0,z0;
    final Block cloth,tile,base,foot,course;
    final int culture;
    final boolean spire;
    Citadel(int x,int z,int side,int motif,Terrain.Atlas map) {
        x0=x;z0=z;
        culture=side;cloth=Charter.FIELD[side];
        tile=switch(side){
            case 0,3->BRICKS;case 4->DEEPSLATE_BRICKS;case 5->WAXED_OXIDIZED_CUT_COPPER;
            case 6->RED_SANDSTONE;case 7->DARK_OAK_PLANKS;default->DEEPSLATE_TILES;
        };
        base=switch(side){case 3,6->SANDSTONE;case 4->DEEPSLATE_BRICKS;case 5->SMOOTH_SANDSTONE;
            case 7->MUD_BRICKS;default->STONE_BRICKS;};
        foot=side==6?CUT_RED_SANDSTONE:side==4?COBBLED_DEEPSLATE:COBBLESTONE;
        course=side==6?RED_SANDSTONE:side==5?DARK_PRISMARINE:side==7?DARK_OAK_LOG:POLISHED_ANDESITE;
        spire=side==4||side!=6&&(motif&1)==0;
        for(int i=0;i<8;i++)stairs[i]=Realm.stair(map,x,z,(i&1)==0?-1:1,(i&2)==0?-1:1,i<4);
    }
    /** The same surveyed coordinates are used on first generation and every change of ruler. */
    void heraldry(Terrain.Atlas map,BiConsumer<BlockPos,Block> place){
        for(int a=0;a<4;a++){
            int u=a==1?1:a==3?-1:0,v=a==0?-1:a==2?1:0;
            int x=x0+u*WALL,z=z0+v*WALL;
            int y=map.column(x,z).bed()+1;
            boolean front=a==0;
            // Hang the arms from the outside beam, below the defenders' line of sight.
            for(int i=9;i<=12;i++)place.accept(new BlockPos(x+9*u,y+i,z+9*v),i==10?GOLD_BLOCK:cloth);
            place.accept(new BlockPos(x+9*u,y+13,z+9*v),CHISELED_STONE_BRICKS);
            for(int s:new int[]{-1,1}){
                for(int k=-2;k<=2;k++){
                    int width=Math.abs(k),bottom=7+width;
                    int bx=x+7*u+(10+k)*s*Math.abs(v),bz=z+7*v+(10+k)*s*Math.abs(u);
                    place.accept(new BlockPos(bx,y+19,bz),DARK_OAK_LOG);
                    for(int i=bottom;i<19;i++){
                        boolean gold=Math.abs(i-14)+width==2||width==0&&i>=10&&i<=14||i==bottom;
                        place.accept(new BlockPos(bx,y+i,bz),gold?YELLOW_WOOL:cloth);
                    }
                }
                int dx=Math.abs(v)*s,dz=Math.abs(u)*s;
                pennon(x+dx*10,y+apex(true,front),z+dz*10,dx,dz,place);
                if(v!=0){
                    int cx=x+s*WALL;
                    pennon(cx,map.column(cx,z).bed()+1+apex(false,false),z,s,0,place);
                }
            }
        }
    }
    private int apex(boolean gate,boolean front){
        return Realm.towerHeight(gate,front)+Realm.spireHeight(gate,front,spire);
    }
    private void pennon(int x,int y,int z,int dx,int dz,BiConsumer<BlockPos,Block> place){
        for(int i=1;i<=5;i++)for(int j=5;j<=7;j++){
            if(i==5&&j==6)continue;
            place.accept(new BlockPos(x+dx*i,y+j,z+dz*i),i==2&&j==6?YELLOW_WOOL:cloth);
        }
    }
    void paint(MarchGenerator.Painter out) {
        int dx=out.x0-x0,dz=out.z0-z0;
        if(dx>WALL+11||dz>WALL+11||dx+15<-WALL-11||dz+15<-WALL-11)return;
        if(Math.max(Math.abs(dx+8),Math.abs(dz+8))<WALL-20)return;
        new Mason(out).trace(dx,dz);
    }
    private final class Mason {
        final MarchGenerator.Painter out;
        int x,z,y;
        Mason(MarchGenerator.Painter out){this.out=out;}
        void set(int h,Block b){out.put(x,y+h,z,b);}
        void set(int h,BlockState s){out.put(x,y+h,z,s);}
        void pile(int a,int b,Block blk){for(int i=a;i<=b;i++)set(i,blk);}
        void brick(int low,int high){brick(low,high,true);}
        void brick(int low,int high,boolean band){
            for(int v=low;v<=high;v++) {
                int grain=Terrain.hash(281+v*53L,x,z)%47;
                Block b=v<2?foot:band&&(v==3||v==11)?course:base;
                if(v>=4&&v!=11&&grain<5)b=switch(culture){
                    case 4->grain<2?POLISHED_DEEPSLATE:CRACKED_DEEPSLATE_BRICKS;
                    case 5,6->grain<2?CUT_SANDSTONE:SANDSTONE;
                    case 7->grain<2?PACKED_MUD:base;
                    default->grain<2?CRACKED_STONE_BRICKS:grain<4?ANDESITE:base;
                };
                set(v,b);
            }
        }
        void trace(int dx,int dz){
            for(int i=dx;i<dx+16;i++)for(int j=dz;j<dz+16;j++){
                int ax=Math.abs(i),az=Math.abs(j);
                if(Math.max(ax,az)<WALL-10||Math.max(ax,az)>WALL+10)continue;
                x=x0+i;z=z0+j;
                y=out.map.column(x,z).bed()+1;
                boolean along=az>=ax;
                int d=(along?az:ax)-WALL;
                int a=along?i:j;
                int f=Math.abs(a);
                // Walking level is constant across a gate, including the banners and the arch.
                if(f<=16)y=out.map.column(x0+(along?0:Integer.signum(i)*WALL),z0+(along?Integer.signum(j)*WALL:0)).bed()+1;
                if(f<=4)arch(f,d);
                else if(f<17&&oct(f-10,d,6))tower(f-10,d,true,j<0&&along);
                else if(f>=WALL-7&&oct(ax-WALL,az-WALL,7))tower(ax-WALL,az-WALL,false,false);
                else if(f<=WALL)curtain(i,j,f,d);
                if(f==4&&d==6){pile(0,1,POLISHED_ANDESITE);set(2,CHISELED_STONE_BRICKS);set(3,LANTERN);}
            }
        }
        boolean oct(int a,int b,int r){return Math.max(Math.abs(a),Math.abs(b))<=r&&Math.abs(a)+Math.abs(b)<=r+r/2;}
        void arch(int a,int d){
            // A timber hoarding projects beyond the gate drums. Its floor and shooting
            // slits line up with the gallery, so the approach can be seen from above.
            if(d>=5&&d<=8){
                if(a<=3){
                    if(a==3||a==1)set(WALK-2,STRIPPED_DARK_OAK_LOG);
                    if(a==3&&d<=6)set(WALK-3,DARK_OAK_STAIRS);
                    set(WALK-1,SPRUCE_PLANKS);
                    // The front beam is flush with the deck. Even a bottom slab across the
                    // embrasure would block the rampart archers' steep line of fire.
                    if(d==8)set(WALK-1,STRIPPED_DARK_OAK_LOG);
                    if(a==3){
                        if(d==8||d==5){pile(WALK,WALK+1,STRIPPED_DARK_OAK_LOG);set(WALK+2,LANTERN);}
                        else set(WALK,SPRUCE_FENCE);
                    }
                }
                return;
            }
            if(Math.abs(d)>4)return;
            boolean outside=d==4;
            int arch=a==4?0:a==3?6:a==2?7:8;
            if(a!=4) {
                set(-1,Math.abs(d)<=2?STONE_BRICKS:POLISHED_ANDESITE);
                pile(0,arch-1,AIR);
            }
            brick(arch,17);
            // An enclosed passage connects both drums at the level of the wall walk.
            if(Math.abs(d)<=1){
                set(WALK-1,SMOOTH_STONE);
                pile(WALK,WALK+2,AIR);
            }
            if(outside) {
                if(a==4)pile(0,7,POLISHED_ANDESITE);
                else pile(arch,arch+1,CHISELED_STONE_BRICKS);
                if(a==2){pile(12,14,BLACK_STAINED_GLASS);set(15,POLISHED_ANDESITE);}
                set(17,SMOOTH_STONE);
                if(a%3!=1)pile(18,19,STONE_BRICKS);
            }
            if(a<=2&&d>=2){
                set(WALK-1,DARK_OAK_PLANKS);
                pile(WALK,WALK+2,AIR);
            }
            if(Math.abs(d)==3&&a<=3)set(arch-1,IRON_BARS);
            if(d==0&&a==0)set(7,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            if(a==0&&d==4)set(9,GOLD_BLOCK);
        }
        void curtain(int i,int j,int a,int d){
            boolean buttress=a%13<3;
            boolean horizontal=Math.abs(j)>=Math.abs(i);
            Realm.Stair stair=stairs[(i>0?1:0)+(j>0?2:0)+(horizontal?0:4)];
            if(d>=-2 && d<=2){
                // d grows outward from the town centre. Keep the band off the sloping inside face.
                brick(-2,WALK-1,d==2);
                if(d==2){
                    set(WALK,CHISELED_STONE_BRICKS);
                    if(a%4<2)set(WALK+1,STONE_BRICKS);
                    if(a%6==2){set(8,GRAY_TERRACOTTA);set(9,BLACK_STAINED_GLASS);}
                }else if(d==-2){
                    if(a<stair.top()-1||a>stair.top()+1)set(WALK,STONE_BRICK_SLAB);
                }else {
                    set(WALK-1,SMOOTH_STONE);
                    if(a>=17&&a<53){
                        int u=Math.abs(j)>=Math.abs(i)?Integer.signum(i):0;
                        int v=u==0?Integer.signum(j):0;
                        int up=out.map.column(x+u,z+v).bed()+1;
                        int down=out.map.column(x-u,z-v).bed()+1;
                        int sign=up>y?1:down>y?-1:0;
                        if(sign!=0)set(WALK,STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,
                            u!=0?(u*sign>0?Direction.EAST:Direction.WEST):(v*sign>0?Direction.SOUTH:Direction.NORTH)));
                    }
                }
            }else if(d==3){
                brick(-1,buttress?10:2);
                set(buttress?11:3,STONE_BRICK_SLAB);
                if(a%3==0)set(WALK-2,POLISHED_ANDESITE);
                set(WALK-1,STONE_BRICK_SLAB);
            }else if(d==4&&buttress){
                brick(0,4);set(5,STONE_BRICK_SLAB);
            }
            // The stairs interpolate between two *absolute* levels. A hillside cannot cause
            // a double riser or a gap between the top landing and the wall walk.
            if(d>=-6&&d<=-3&&a>=17&&a<=stair.top()+1){
                int u=horizontal?Integer.signum(i):0,v=horizontal?0:Integer.signum(j);
                int level=stair.level(a,y-1);
                int prev=stair.level(a-1,out.map.column(x-u,z-v).bed());
                int h=level-y;
                brick(-1,h-1,false);
                if(a>17&&level>prev)set(h,STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,
                        horizontal?(i>0?Direction.EAST:Direction.WEST):(j>0?Direction.SOUTH:Direction.NORTH)));
                else set(h,STONE_BRICKS);
            }
        }
        void tower(int a,int b,boolean gate,boolean front){
            int r=gate?6:7,h=Realm.towerHeight(gate,front);
            boolean edge=!oct(a,b,r-1);
            // Hollow drum with three floors and deep arrow loops.
            if(edge){
                brick(-3,h);
                for(int v:new int[]{6,13,h-5}){
                    if((Math.abs(a)==r&&Math.abs(b)%3==0)||(Math.abs(b)==r&&Math.abs(a)%3==0)){
                        pile(v,v+1,BLACK_STAINED_GLASS);
                        set(v-1,POLISHED_ANDESITE);
                    }
                }
                set(h-3,POLISHED_ANDESITE);set(h-1,CHISELED_STONE_BRICKS);
                if(Math.floorMod(a+b,4)<2)set(h+1,STONE_BRICKS);
                if((Math.abs(a)==r&&Math.abs(b)<=1||Math.abs(b)==r&&Math.abs(a)<=1)){
                    if(gate?a==r:a==-r||b==-r)pile(WALK,WALK+2,AIR);
                    if(gate&&b==-r)pile(0,3,AIR);
                }
            }else{
                for(int v:new int[]{-1,6,13,h-1})set(v,DARK_OAK_PLANKS);
                if(!oct(a,b,r-2)&&((a*b)&1)==0)set(h,LANTERN);
            }
            if(!gate&&a==-4&&b==-6)pile(0,3,AIR);
            // Oak spine and ladders cut through each intermediate planked landing.
            if(b==2){
                if(a==r-2)pile(0,h-2,DARK_OAK_LOG);
                if(a==r-3){
                    boolean eastWest=!gate||Math.abs(z-z0)>=Math.abs(x-x0);
                    Direction face=eastWest?(x>x0?Direction.WEST:Direction.EAST):(z>z0?Direction.NORTH:Direction.SOUTH);
                    var ladder=LADDER.defaultBlockState().setValue(LadderBlock.FACING,face);
                    for(int v=0;v<h-2;v++)set(v,ladder);
                }
            }
            double radial=Math.max(Math.max(Math.abs(a),Math.abs(b)),(Math.abs(a)+Math.abs(b))*.70);
            int roof=(int)Math.round((r-1-radial)*(front||spire?1.68:1.05));
            if(roof>=0) {
                if(culture==6){
                    double fraction=Math.min(1,radial/(r-1));
                    roof=(int)Math.round(Realm.spireHeight(gate,front,spire)*Math.sqrt(1-fraction*fraction));
                    pile(h-1,h+roof,roof<2?CUT_SANDSTONE:Math.abs(a*b)==0?CUT_RED_SANDSTONE:tile);
                }else pile(h+roof-1,h+roof,tile);
                if(culture==4&&roof>0&&(radial>2&&roof%3==1||radial<=1))set(h+roof,SNOW_BLOCK);
                if(culture==5&&roof>1&&roof%4==2)set(h+roof,PRISMARINE_BRICKS);
                if(culture==7&&roof==1)set(h+roof,RED_TERRACOTTA);
                if(roof==0)set(h,STRIPPED_DARK_OAK_LOG);
            }
            int top=apex(gate,front);
            if(a==0&&b==0){
                set(top+1,GOLD_BLOCK);pile(top+2,top+7,STRIPPED_DARK_OAK_LOG);
            }

        }
    }
}
