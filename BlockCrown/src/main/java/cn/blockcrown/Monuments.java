package cn.blockcrown;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import static net.minecraft.world.level.block.Blocks.*;

/** Frontier public buildings. +x always points away from the central street.
 * The surveyed plinth is 11 by 11. The middle three blocks of the west edge stay clear.
 * These plans emit stable blocks only, no scheduled fluids, fire spread or ticking entities. */
final class Monuments {
    @FunctionalInterface interface Plot {void put(int x,int y,int z,BlockState state);}
    private final Plot plot;
    private final Block colors;
    private final Direction in;
    private static final int[] BOTH={-1,1};
    Monuments(Plot plot,Block colors,int side){
        this.plot=plot;this.colors=colors;in=side>0?Direction.WEST:Direction.EAST;
    }
    private void p(int x,int y,int z,Block b){plot.put(x,y,z,b.defaultBlockState());}
    private void post(int x,int z,int start,int end,Block b){for(int y=start;y<=end;y++)p(x,y,z,b);}
    private void ladder(int x,int z,int h){
        var step=LADDER.defaultBlockState().setValue(LadderBlock.FACING,in);
        for(int y=0;y<=h;y++)plot.put(x,y,z,step);
    }
    private void flag(int x,int y,int z,int height){
        post(x,z,y,y+height,STRIPPED_SPRUCE_LOG);p(x,y+height+1,z,GOLD_BLOCK);
        for(int i=1;i<=4;i++){
            p(x+i,y+height,z,i==2?YELLOW_WOOL:colors);
            if(i<=2)p(x+i,y+height-1,z,colors);
        }
    }
    void build(int site){
        switch(site){
            case 24->pyres();
            case 25->orrery();
            case 30->beacon();
            case 31->kilns();
            case 36->conduit();
            case 37->dial();
            case 42->pavilion();
            case 43->longhouse();
            default->throw new IllegalArgumentException("Missing district for "+site);
        }
    }
    private void pyres(){
        // Three white-gold baskets on a stone platform. The back ladder opens onto the platform.
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            int u=Math.abs(x),v=Math.abs(z),r=Math.max(u,v);
            if(r<=3&&r>=2&&(u>=2&&v>=2||x==3)){
                post(x,z,0,9,DEEPSLATE_BRICKS);
                for(int i=1;i<=9;i+=4)p(x,i,z,POLISHED_ANDESITE);
            }
            if(r==3&&u*v==0)p(x,8,z,CHISELED_DEEPSLATE);
            if(x==2&&z==1)continue;
            p(x,10,z,r==4?POLISHED_BLACKSTONE:STONE_BRICKS);
            if(r==4&&((x+z)&1)==0)p(x,11,z,SNOW_BLOCK);
        }
        ladder(2,1,10);
        for(int i=-1;i<=1;i++){
            int x=i==0?1:-2,z=i*3,h=i==0?23:17;
            post(x,z,11,h,POLISHED_BASALT);
            for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){
                p(x+a,h-1,z+b,CHISELED_POLISHED_BLACKSTONE);
                p(x+a,h,z+b,a*b!=0?IRON_BARS:SHROOMLIGHT);
                if(a*b==0)p(x+a,h+1,z+b,ORANGE_STAINED_GLASS);
            }
            p(x,h+1,z,OCHRE_FROGLIGHT);p(x,h+2,z,YELLOW_STAINED_GLASS);
        }
        for(int i:BOTH){post(-3,i*3,4,8,colors);p(-3,3,3*i,YELLOW_WOOL);}
    }
    private void orrery(){
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            int d=x*x+z*z;
            if(d>21)continue;
            if(d>=12){
                for(int y=0;y<8;y++){
                    if(x<0&&z==0&&y<4)continue;
                    boolean window=y>=2&&y<=5&&(x==0||z==0);
                    p(x,y,z,window?LIGHT_BLUE_STAINED_GLASS:y==0||y==6?DEEPSLATE_TILES:CALCITE);
                }
            }
            if(x!=3||z!=1)p(x,8,z,d>15?WAXED_WEATHERED_CUT_COPPER:SPRUCE_PLANKS);
            if(d>=16)p(x,9,z,d==16?SEA_LANTERN:DEEPSLATE_BRICK_WALL);
        }
        ladder(3,1,8);
        for(int k=0;k<80;k++){
            double a=k*Math.PI/40;int u=(int)Math.round(4*Math.cos(a)),v=(int)Math.round(4*Math.sin(a));
            p(0,14+v,u,WAXED_WEATHERED_CUT_COPPER);
            p(u,14+v,0,k%10==0?GOLD_BLOCK:WAXED_CUT_COPPER);
            p(u,14+v/2,v,OXIDIZED_COPPER);
        }
        post(0,0,9,12,POLISHED_BLACKSTONE);post(0,0,13,15,GOLD_BLOCK);
        p(0,19,0,SEA_LANTERN);
        p(1,0,0,CARTOGRAPHY_TABLE);p(1,1,0,LANTERN);p(-3,4,0,SEA_LANTERN);
    }
    private void beacon(){
        // The spiral of two coloured courses makes the sea tower legible in profile.
        for(int y=0;y<=24;y++){
            int radius=y<7?4:y<15?3:2;
            for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
                int r=Math.max(Math.abs(x),Math.abs(z));
                if(r==radius&&Math.abs(x)==Math.abs(z))continue;
                if(r==radius){
                    if(x<0&&z==0&&y<4)continue;
                    boolean stripe=Math.floorMod(y+(int)Math.round(Math.atan2(z,x)*4/Math.PI),8)<3;
                    boolean slit=(x==0||z==0)&&y>3&&y%7<2;
                    p(x,y,z,slit?LIGHT_BLUE_STAINED_GLASS:stripe?DARK_PRISMARINE:CALCITE);
                }else if((y==6||y==14)&&!(x==0&&z==1))p(x,y,z,SPRUCE_PLANKS);
            }
        }
        post(1,1,0,25,STRIPPED_DARK_OAK_LOG);ladder(0,1,25);
        for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
            int r=Math.max(Math.abs(x),Math.abs(z));
            if(r==3&&Math.abs(x*z)==9)continue;
            if(x!=0||z!=1)p(x,25,z,PRISMARINE_BRICKS);
            if(r==3)p(x,26,z,DARK_OAK_FENCE);
            else if(r==2)post(x,z,26,30,Math.abs(x*z)==4?DARK_OAK_LOG:YELLOW_STAINED_GLASS);
            else if(x==0&&z==0)post(x,z,26,30,OCHRE_FROGLIGHT);
            p(x,31+(3-r),z,WAXED_OXIDIZED_CUT_COPPER);
        }
        flag(0,35,0,3);
        p(-2,0,2,BARREL);p(-2,1,2,LANTERN);
    }
    private void kilns(){
        for(int sign:BOTH){
            int z=sign*2,top=sign>0?16:20;
            for(int y=0;y<=top;y++){
                int r=y<5?2:1;
                for(int a=-r;a<=r;a++)for(int b=-r;b<=r;b++){
                    if(Math.max(Math.abs(a),Math.abs(b))!=r||r==2&&Math.abs(a*b)==4)continue;
                    if(a==-r&&b==0&&(y==1||y==2))continue;
                    p(2+a,y,z+b,y==top-1||y%6==4?WAXED_OXIDIZED_CUT_COPPER:
                        (y>=6&&y<9)?PRISMARINE_BRICKS:BRICKS);
                }
            }
            post(1,z,1,2,SHROOMLIGHT);post(0,z,1,2,IRON_BARS);
            post(-4,4*sign,0,5,SPRUCE_LOG);p(-2,0,4*sign,BARREL);
            p(-2,1,4*sign,CYAN_GLAZED_TERRACOTTA);p(-3,1,4*sign,SEA_LANTERN);
        }
        for(int a=-5;a<=0;a++)for(int b=-5;b<=5;b++)
            p(a,6+(5+a)/3,b,b%4==0?PRISMARINE_BRICKS:WAXED_OXIDIZED_CUT_COPPER);
        for(int b=-3;b<=3;b++){
            p(-1,0,b,STRIPPED_OAK_LOG);
            p(-1,1,b,(b&1)==0?LIGHT_BLUE_GLAZED_TERRACOTTA:WHITE_GLAZED_TERRACOTTA);
        }
    }
    private void conduit(){
        // Two-storey arched feeder and a recessed blue tiled cistern, safe on a slope.
        for(int z=-5;z<=5;z++)for(int x=1;x<=3;x++){
            int a=Math.abs(z);
            int spring=a==0||a==5?0:a==1||a==4?5:7;
            post(x,z,spring,10,x==2?SANDSTONE:CUT_SANDSTONE);
            if(spring>0)p(x,spring,z,a==2||a==3?CHISELED_SANDSTONE:SMOOTH_RED_SANDSTONE);
            if(spring==0){p(x,1,z,CUT_RED_SANDSTONE);p(x,5,z,CUT_RED_SANDSTONE);}
            p(x,10,z,SMOOTH_RED_SANDSTONE);p(x,11,z,x==2?CYAN_STAINED_GLASS:SMOOTH_SANDSTONE);
            if(x!=2)p(x,12,z,z%2==0?SANDSTONE_WALL:SMOOTH_SANDSTONE_SLAB);
        }
        for(int x=-4;x<=0;x++)for(int z=-4;z<=4;z++){
            boolean edge=x==-4||x==0||Math.abs(z)==4;
            if(edge)p(x,0,z,CUT_SANDSTONE_SLAB);
            else{
                p(x,-1,z,(x-z)%3==0?SEA_LANTERN:PRISMARINE_BRICKS);
                p(x,0,z,CYAN_STAINED_GLASS);
            }
        }
        for(int d:BOTH){
            post(-4,d*4,0,5,SMOOTH_SANDSTONE);
            p(-4,6,d*4,LANTERN);p(0,9,4*d,colors);
        }
        // A stepped spillway of glazed tiles at the central pier.
        for(int k=0;k<3;k++){
            post(-k,0,1,3-k,CUT_RED_SANDSTONE);
            p(-k,4-k,0,CYAN_GLAZED_TERRACOTTA);
        }
    }
    private void dial(){
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            int d=x*x+z*z;
            if(d>26)continue;
            boolean ray=x==0||z==0||Math.abs(x)==Math.abs(z);
            p(x,-1,z,ray?GOLD_BLOCK:d>18?CUT_RED_SANDSTONE:SMOOTH_SANDSTONE);
            if(d>=20&&ray)p(x,0,z,CHISELED_RED_SANDSTONE);
        }
        for(int k=0;k<12;k++){
            double phase=k*Math.PI/6;int x=(int)Math.round(5*Math.cos(phase)),z=(int)Math.round(5*Math.sin(phase));
            if(x<0&&z==0)continue;
            int h=k%3==0?8:5;
            post(x,z,0,h,CUT_SANDSTONE);p(x,1,z,RED_SANDSTONE);
            p(x,h-1,z,CHISELED_SANDSTONE);p(x,h+1,z,OCHRE_FROGLIGHT);
            p(x,h+2,z,SMOOTH_RED_SANDSTONE_SLAB);
        }
        // Sloping gnomon. Its real shadow turns with the shader's sun.
        for(int y=0;y<=13;y++){
            int z=-(y/4);
            p(0,y,z,y==13?GOLD_BLOCK:POLISHED_BLACKSTONE);
            if(y<8)p(0,y,z-1,CUT_RED_SANDSTONE);
            if(y<8)for(int d:BOTH){
                p(d,y,z,y==7?GOLD_BLOCK:CHISELED_SANDSTONE);
                if(y<6)p(d,y,z-1,y==5?CUT_RED_SANDSTONE:CUT_SANDSTONE);
            }
            // A pair of carved limestone cheeks support the needle as it leans north.
            if(y>=4&&y<=10)for(int d:BOTH)p(d,y,z+1,WAXED_CUT_COPPER);
        }
        for(int d:BOTH){
            for(int side:BOTH){
                post(3*side,d*3,0,7,SMOOTH_SANDSTONE);
                p(3*side,6,d*3,CHISELED_RED_SANDSTONE);
                p(3*side,8,d*3,OCHRE_FROGLIGHT);
                p(3*side,9,d*3,SANDSTONE_SLAB);
            }
            for(int i=-3;i<=3;i++){
                p(i,7,d*3,STRIPPED_ACACIA_LOG);
                p(i,7,d*4,i%3==0?RED_WOOL:WHITE_WOOL);
                if(Math.abs(i)<3)p(i,6,d*4,i%3==0?RED_WOOL:WHITE_WOOL);
            }
        }
    }
    private void pavilion(){
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            int d=Math.max(Math.max(Math.abs(x),Math.abs(z)),(int)Math.ceil(.70*(Math.abs(x)+Math.abs(z))));
            if(d>5)continue;
            p(x,-1,z,d==3?RED_TERRACOTTA:SPRUCE_PLANKS);
            if(d==4&&!(x<0&&Math.abs(z)<=1)){
                post(x,z,0,4,WHITE_WOOL);
                p(x,1,z,RED_TERRACOTTA);p(x,4,z,colors);
            }
            if(d==3&&(x==0||z==0))post(x,z,0,7,STRIPPED_SPRUCE_LOG);
            int high=10-d;
            p(x,high,z,d==5||d==2?RED_TERRACOTTA:Math.abs(x)==Math.abs(z)?LIGHT_GRAY_WOOL:WHITE_WOOL);
            if(d==0){p(x,high-1,z,OCHRE_FROGLIGHT);flag(x,high+1,z,6);}
        }
        // A long pair of carved, upturned tusks frames the entrance.
        for(int d:BOTH){
            post(-4,d*2,0,6,DARK_OAK_LOG);
            p(-4,5,d*2,GOLD_BLOCK);
            for(int i=0;i<=2;i++){
                int z=(2+i)*d;
                post(-4,z,6+i,7+i,BONE_BLOCK);
            }
            post(-4,4*d,9,11,BONE_BLOCK);
            p(-4,3,2*d,LANTERN);
            p(2,0,d,DARK_OAK_SLAB);
        }
    }
    private void longhouse(){
        for(int x=-5;x<=5;x++)for(int z=-4;z<=4;z++){
            int a=Math.abs(x),b=Math.abs(z),roof=12-b*2;
            if(a<5&&b<4){
                p(x,-1,z,DARK_OAK_PLANKS);
                if(a==4||b==3){
                    boolean opening=x==-4&&b<=1;
                    for(int y=0;y<roof;y++){
                        if(opening&&y<4)continue;
                        boolean wnd=b==3&&a==2&&(y==2||y==3);
                        p(x,y,z,wnd?YELLOW_STAINED_GLASS:y%4==1?DARK_OAK_LOG:STRIPPED_SPRUCE_LOG);
                    }
                }else if(b==2)p(x,0,z,SPRUCE_SLAB);
            }
            post(x,z,roof-1,roof,a==5||b==4?DARK_OAK_LOG:SPRUCE_PLANKS);
            if(b==0)plot.put(x,13,0,STRIPPED_DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
        }
        for(int d:BOTH){
            int x=d*5;
            for(int a:BOTH){
                for(int i=0;i<3;i++)post(x,i*a,13+i,14+i,STRIPPED_OAK_LOG);
                p(x,17,a*2,BONE_BLOCK);
                post(x,2*a,0,7,STRIPPED_DARK_OAK_LOG);
                p(x,5,2*a,colors);
            }
            post(2*d,0,6,11,CHAIN);p(2*d,5,0,SHROOMLIGHT);
            p(d,0,0,STRIPPED_OAK_LOG);p(d,1,0,LANTERN);
        }
        flag(0,14,0,4);
    }
}
