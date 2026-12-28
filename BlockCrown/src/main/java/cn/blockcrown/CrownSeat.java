package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.world.level.block.Blocks.*;

/** Each settlement has a permanent position in the pavement and in the chart.
 * A blank socket is copper. The stone at the compass centre belongs to the
 * settlement itself, independently of whether the visitor can count it. */
public final class CrownSeat {
    public static final int WIDTH=9,HEIGHT=7,SLOTS=48;
    static final int LOCAL=SLOTS;
    private static final int[] SOCKETS=new int[WIDTH*HEIGHT];
    static {
        // North points up. Keep the courier's spot at (0,6) clear.
        String[] rows={"#...#...#","##.###.##","#########","#########",
                       ".###.###.",".#######.",".#######."};
        int n=0;
        for(int r=0;r<HEIGHT;r++)for(int col=0;col<WIDTH;col++)
            SOCKETS[r*WIDTH+col]=rows[r].charAt(col)=='#'?n++:-1;
        if(n!=SLOTS)throw new IllegalStateException("Incomplete crown pavement");
    }
    public static int socket(int column,int row){return SOCKETS[row*WIDTH+column];}
    static int paving(int x,int z){
        if(x==0&&z==1)return LOCAL;
        return x< -4||x>4||z<2||z>8?-1:socket(x+4,z-2);
    }
    public static int seat(Campaign c){
        if(c.career.rank!=7)return -1;
        int site=c.compact.decrees.seat(c);
        return site>=0&&site<c.sites.size()&&c.compact.controls(c,site)?site:-1;
    }
    public static int counted(Campaign c,int site){
        return c.career.rank==7&&c.compact.controls(c,site)?c.compact.stone(site):0;
    }
    // The same six material families as the local produce in Realm.PLACES.
    private static final Block[] OFFERED={SMOOTH_SANDSTONE,CUT_SANDSTONE,SMOOTH_QUARTZ,
        CALCITE,QUARTZ_BRICKS,END_STONE_BRICKS};
    private static final Block[] SEIZED={DEEPSLATE_BRICKS,CRACKED_DEEPSLATE_BRICKS,
        POLISHED_BLACKSTONE_BRICKS,CHISELED_POLISHED_BLACKSTONE,POLISHED_DEEPSLATE,DEEPSLATE_TILES};
    private static final Block EMPTY=WAXED_CUT_COPPER;
    private static Block material(int site,int kind){
        return (kind==1?OFFERED:SEIZED)[Realm.PLACES[site].produce()];
    }
    record Tile(BlockPos position,BlockState original){}
    private final FieldGround ground;
    private final int site;
    private final Tile[] paving;
    private boolean throne;
    private long ivory,basalt;
    private static final long ALL=(1L<<SLOTS)-1;
    private long dirty=ALL|(1L<<LOCAL);

    CrownSeat(FieldGround ground,int site){
        this.ground=ground;this.site=site;
        var generator=(MarchGenerator)ground.level.getChunkSource().getGenerator();
        this.paving=generator.townPlan(site).paving;
    }

    // Journey calls once on entering the district and once per second thereafter.
    // Recheck ungenerated chunks later. No chunk tickets, block entities or extra lights.
    void refresh(Campaign c){
        boolean here=seat(c)==site;
        int local=c.compact.stone(site);
        long gifts=local==1?1L<<LOCAL:0,taken=local==2?1L<<LOCAL:0;
        if(here)for(int i=0;i<SLOTS&&i<c.sites.size();i++){
            int kind=counted(c,i);
            if(kind==1)gifts|=1L<<i;
            if(kind==2)taken|=1L<<i;
        }
        if(throne!=here)dirty|=ALL;
        dirty|=(ivory^gifts)|(basalt^taken);
        ivory=gifts;basalt=taken;throne=here;
        if(dirty==0)return;
        var level=ground.level;
        for(long bits=dirty;bits!=0;bits&=bits-1){
            int n=Long.numberOfTrailingZeros(bits);
            long bit=1L<<n;
            var tile=paving[n];
            if(tile==null){dirty&=~bit;continue;}
            var pos=tile.position();
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null)continue;
            dirty&=~bit;
            int source=n==LOCAL?site:n;
            var old=chunk.getBlockState(pos);
            if(old!=tile.original()&&!old.is(EMPTY)&&!old.is(material(source,1))&&!old.is(material(source,2)))continue;
            BlockState wanted=(ivory&bit)!=0?material(source,1).defaultBlockState():
                (basalt&bit)!=0?material(source,2).defaultBlockState():
                n!=LOCAL&&here?EMPTY.defaultBlockState():tile.original();
            if(old!=wanted)level.setBlock(pos,wanted,
                Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
        }
    }
}
