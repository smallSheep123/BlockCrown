package cn.blockcrown;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

import static net.minecraft.world.level.block.Blocks.*;

/** Permanent ridgeline and tree silhouettes. Only the playable foreground changes between battles. */
final class Hinterland {
    private static final int FLAGS=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private final ServerLevel level;
    private final int origin;
    private final boolean field;
    private final Random rng;
    private final BlockState needles=SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
    private final BlockState oak=OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);

    static void arrange(ServerLevel level,int baseX,int seed) {
        if(level.dimension()!=Battle.DIM) throw new IllegalArgumentException("Wrong dimension");
        BlockPos mark=new BlockPos(baseX,61,1);
        if(level.getBlockState(mark).is(GILDED_BLACKSTONE)) return;
        new Hinterland(level,baseX,seed).generate();
        level.setBlock(mark,GILDED_BLACKSTONE.defaultBlockState(),FLAGS);
    }

    private Hinterland(ServerLevel level,int baseX,int seed) {
        this.level=level;
        origin=baseX;
        field=baseX==0;
        rng=new Random(seed*193L);
    }

    private void place(int x,int h,int z,BlockState state) {
        if(field) {
            int edge=Math.max(Math.abs(x),Math.abs(z));
            if(edge<=34 || edge>47) return;
        } else if(x*x+z*z>26*26) return;
        BlockPos pos=new BlockPos(origin+x,64+h,z);
        if(level.getBlockState(pos)!=state) level.setBlock(pos,state,FLAGS);
    }

    private void generate() {
        // North-facing rock facets vary in both height and depth. Only the visible shell
        // is built, keeping the first visit cheap and avoiding any per-tick terrain logic.
        int span=field?42:17;
        int last=field?44:24;
        for(int x=-span;x<=span;x++) {
            int edge=field ? 43+(int)Math.round(2*Math.sin(x*.18)+Math.sin(x*.71))
                    : (int)Math.sqrt(26*26-x*x)-1;
            int height=field ? ridge(x) : 5+(int)Math.round(2*Math.sin(x*.6)+6*Math.exp(-Math.pow((Math.abs(x)-9)*.26,2)));
            height+=rng.nextInt(3)-1;
            int cut=field ? 14+rng.nextInt(4) : 12;
            int low=2+rng.nextInt(3);
            // Stagger the faces of adjacent crags and close each step on its inside.
            int front=field ? 37+(int)Math.round(Math.sin(x*.35)) : edge-1;
            for(int z=front;z<=edge;z++) {
                double t=(z-front)/(double)(edge-front);
                int top=z==edge ? height : low+(int)((height-low)*t*.78);
                int previous=z==front?0:low+(int)((height-low)*(z-front-1)/(edge-front)*.78);
                int bottom=Math.max(0,previous-2);
                if(z==edge && edge!=last) bottom=0;
                for(int y=bottom;y<=top;y++) {
                    Block rock;
                    if(y>=cut && (y==top || y>cut+1)) rock=SNOW_BLOCK;
                    else if(y==top && y<=6) rock=MOSS_BLOCK;
                    else if(y<low) rock=rng.nextInt(5)==0?MOSSY_COBBLESTONE:TUFF;
                    else if((x+y/3)%5==0) rock=ANDESITE;
                    else rock=rng.nextInt(7)==0 ? COBBLESTONE : STONE;
                    place(x,y,z,rock.defaultBlockState());
                }
            }
            last=edge;
        }
        if(field) {
            // Fir layers stand behind the battle limit, including the flag corridor.
            for(int x=-39;x<=39;x+=3+rng.nextInt(3)) {
                int h=4+rng.nextInt(7);
                tree(x,36+rng.nextInt(2),h,true);
            }
            for(int side:new int[]{-1,1}) {
                for(int z=-35;z<=30;z+=5+rng.nextInt(3))
                    tree(side*(36+rng.nextInt(4)),z,6+rng.nextInt(7),true);
            }
            for(int x=-35;x<=35;x+=4+rng.nextInt(3))
                tree(x,-36-rng.nextInt(3),5+rng.nextInt(7),true);
        } else {
            // Keep the market, crop stacks and the central gate's view unobstructed.
            for(int side:new int[]{-1,1}) {
                tree(side*5,20,6+rng.nextInt(3),true);
                tree(side*9,20,8+rng.nextInt(3),true);
                tree(side*13,17,5+rng.nextInt(2),false);
                tree(side*16,16,7+rng.nextInt(3),true);
                for(int z=-11;z<13;z+=6)
                    tree(side*22,z,7+rng.nextInt(3),z>0);
                tree(side*7,-21,7,true);
                tree(side*13,-19,8,true);
            }
        }
    }

    private int ridge(int x) {
        double crest=Math.max(Math.max(20-Math.abs(x+13)*.85,16-Math.abs(x+28)*.9),
                              Math.max(24-Math.abs(x-18)*1.05,15-Math.abs(x-31)*.65));
        return Math.max(6,(int)Math.round(crest+1.5*Math.sin(x*.92)+1.2*Math.cos(x*1.61)));
    }

    private void tree(int x,int z,int height,boolean pine) {
        for(int y=0;y<height;y++) place(x,y,z,SPRUCE_LOG.defaultBlockState());
        for(int y=pine?2:height-3;y<=height+1;y++) {
            int down=height+1-y;
            int r=down==0 ? 0 : !pine ? 2 : down>3 && down%2==1 ? 2 : 1;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if((dx==0 && dz==0 && y<height) || Math.abs(dx)+Math.abs(dz)>r) continue;
                place(x+dx,y,z+dz,pine?needles:oak);
            }
        }
    }
}
