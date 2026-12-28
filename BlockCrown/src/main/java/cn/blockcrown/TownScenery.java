package cn.blockcrown;

import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SunCourt;
import cn.blockcrown.sim.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

import static net.minecraft.world.level.block.Blocks.*;

/** Survey-aligned timber buildings on stepped foundations. Plans are split into chunk-local write lists. */
final class TownScenery {
    static final int WALL=Realm.WALL;
    private final Citadel fort;
    final List<Charter.Standard> dyes=new ArrayList<>();
    final CrownSeat.Tile[] paving=new CrownSeat.Tile[CrownSeat.SLOTS+1];
    private final Map<Long,List<Map.Entry<BlockPos,BlockState>>> lots=new HashMap<>();
    private final int baseX,baseZ,level;
    private final Terrain.Atlas map;
    private int lift;
    private short[] heights=new short[177*177];
    private static final int[] SIDES={-1,1};
    private final Map<BlockPos,BlockState> plan=new LinkedHashMap<>();
    private final boolean town;
    private final int motif,culture;
    private final Block cloth, trim, roof, plaster;

    TownScenery(int id,Terrain.Atlas map) {
        this.map=map;
        Realm.Place site=Realm.PLACES[id];
        baseX=site.bx();baseZ=site.bz();level=map.grade(id)+1;
        town=site.town();
        motif=site.motif();culture=site.side();
        fort=town?new Citadel(baseX,baseZ,site.side(),motif,map):null;
        cloth=Charter.TILE[culture];
        trim=switch(culture){case 0->ORANGE_TERRACOTTA;case 4->POLISHED_DIORITE;case 5->DARK_PRISMARINE;
            case 6->CUT_RED_SANDSTONE;case 7->BRICKS;default->BLUE_TERRACOTTA;};
        roof=switch(culture){
            case 0->BRICK_STAIRS;case 2,7->DARK_OAK_STAIRS;case 3->MUD_BRICK_STAIRS;
            case 5->WAXED_OXIDIZED_CUT_COPPER_STAIRS;case 6->RED_SANDSTONE_STAIRS;default->DEEPSLATE_TILE_STAIRS;
        };
        plaster=switch(culture){
            case 0->SMOOTH_SANDSTONE;case 2->WHITE_TERRACOTTA;case 3,6->CUT_SANDSTONE;
            case 4->POLISHED_DIORITE;case 5->CALCITE;case 7->STRIPPED_OAK_LOG;default->CALCITE;
        };
        street();
        lift=0;
        var quarters=Realm.quarters(map,id);
        int keepX=quarters.hallX(),keepZ=quarters.hallZ();
        for(int side:SIDES) {
            var homes=Realm.homes(map,site,quarters,side);
            for(var h:homes)if(h.cottage())house(h);
            lift=0;
            market(side);
            lamp(side*5,-10);
            lamp(side*5,7);
            tree(side*21,side*4,6+motif%3);
            garden(side*15,-18);
            garden(side*15,town?19:17);
            for(var h:homes)if(!h.cottage())lodge(h);
            if(town){
                for(int v:SIDES) {
                    if(keepX!=39*side||keepZ!=39*v) {
                        garden(25*side,42*v);
                        if(quarters.yardX()!=42*side||quarters.yardZ()!=42*v)tree(32*side,37*v,7+motif);
                    }
                    lamp(side*5,25*v);
                    lamp(side*5,49*v);
                    lamp(side*34,4*v);
                    if(id!=37||keepX!=39*side||keepZ!=39*v)tree(side*24,37*v,7+motif%3);
                }
                lift=0;
            }else{
                lift=0;
                orchard(side*26,0,side);
                gatePost(side);
            }
        }
        if(town) {
            if(id==37)sunCourt(keepX,keepZ);
            keep(keepX,keepZ);
            new Yard(id,quarters.yardX(),quarters.yardZ()).build();
            lift=ground(0,14);
            gatehouse();
            lift=0;
        }else {
            lift=ground(0,12);
            windmill();
            lift=0;
            lift=ground(0,-17);
            row(0,5,-17,3,beam(Direction.Axis.X));
            row(0,6,-17,4,SPRUCE_SLAB.defaultBlockState());
            hang(0,4,-17);
            if(id==29)ninthStore();
        }
        // Tag actual heraldic positions. Ordinary market awnings of the same wool colour
        // must keep their dye when a town changes hands.
        java.util.Set<BlockPos> arms=new java.util.HashSet<>();
        if(town)fort.heraldry(map,(pos,block)->{
            if(block==fort.cloth)arms.add(pos);
            plan.put(pos,block.defaultBlockState());
        });
        connectRails();
        for(var e:plan.entrySet()) {
            BlockPos p=e.getKey();
            if(e.getValue().is(cloth)||e.getValue().is(YELLOW_WOOL)||arms.contains(p)){
                int x=p.getX()-baseX,z=p.getZ()-baseZ;
                boolean front=Math.abs(z)>Math.abs(x);
                int f=Math.min(Math.abs(x),Math.abs(z));
                boolean banner=town&&Math.max(Math.abs(x),Math.abs(z))==WALL+7&&f>=8&&f<=12;
                int h=banner?p.getY()-level-ground(front?0:Integer.signum(x)*WALL,front?Integer.signum(z)*WALL:0):0;
                var dye=new Charter.Standard(p,e.getValue().is(cloth),e.getValue().is(YELLOW_WOOL),f-10,h);
                dyes.add(dye);
                e.setValue(dye.state(site.side()));
            }
            lots.computeIfAbsent(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4),k->new ArrayList<>()).add(Map.entry(p,e.getValue()));
        }
        plan.clear();
        heights=null;
    }
    // Chunk writes skip neighbouring block updates. Join wooden rails on the complete
    // plan so their shape remains independent of chunk order, even across grade changes.
    private void connectRails(){
        List<BlockPos> risers=new ArrayList<>();
        for(var e:plan.entrySet()){
            if(!e.getValue().is(OAK_FENCE))continue;
            var above=e.getKey().above();
            if(plan.containsKey(above))continue;
            for(Direction dir:Direction.Plane.HORIZONTAL)if(rail(above.relative(dir))){
                risers.add(above);break;
            }
        }
        for(var p:risers)plan.put(p,OAK_FENCE.defaultBlockState());
        for(var e:plan.entrySet())if(e.getValue().is(OAK_FENCE)){
            var p=e.getKey();
            e.setValue(e.getValue().setValue(FenceBlock.EAST,rail(p.east())).setValue(FenceBlock.WEST,rail(p.west()))
                    .setValue(FenceBlock.NORTH,rail(p.north())).setValue(FenceBlock.SOUTH,rail(p.south())));
        }
    }
    private boolean rail(BlockPos p){var state=plan.get(p);return state!=null&&state.is(OAK_FENCE);}
    void paint(MarchGenerator.Painter painter) {
        if(fort!=null)fort.paint(painter);
        var list=lots.get(painter.chunk.getPos().toLong());
        if(list!=null)for(var e:list){
            BlockPos p=e.getKey();
            painter.put(p.getX(),p.getY(),p.getZ(),e.getValue());
        }
    }
    private boolean turned;
    private int pivotX,pivotZ;
    private int ground(int x,int z){
        return turned?survey(pivotX+pivotZ-z,pivotZ+x-pivotX):survey(x,z);
    }
    private int survey(int x,int z){
        int index=x+88+(z+88)*177;
        int y=heights[index];
        if(y==0)heights[index]=(short)(y=map.column(baseX+x,baseZ+z).bed()+1);
        return y-level;
    }
    private void set(int x,int y,int z,BlockState state) {
        if(turned){
            int temp=x;
            x=pivotX+pivotZ-z;z=pivotZ+temp-pivotX;
            state=state.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90);
        }
        plan.put(new BlockPos(baseX+x,level+lift+y,baseZ+z),state);
    }
    private void set(int x,int y,int z,Block b) {
        set(x,y,z,b.defaultBlockState());
    }
    private void post(int x,int lo,int hi,int z,Block block) {
        for(int y=lo;y<=hi;y++) set(x,y,z,block);
    }
    private void row(int cx,int y,int z,int radius,BlockState state) {
        for(int dx=-radius;dx<=radius;dx++) set(cx+dx,y,z,state);
    }
    private static BlockState stair(Block b,Direction rise) {
        return b.defaultBlockState().setValue(StairBlock.FACING,rise);
    }
    private static BlockState beam(Direction.Axis axis) {
        return STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis);
    }
    private void hang(int x,int y,int z) {
        set(x,y,z,LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
    }
    private boolean sideLane(int ax,int z){
        int az=Math.abs(z);
        if(az<=2||ax<23&&(Math.abs(z+8)<=1||Math.abs(z-7)<=1))return true;
        return town&&az<=51&&ax<=51&&(Math.abs(ax-34)<=1||Math.abs(ax-20)<=1||Math.abs(az-34)<=1||
                ax>=31&&Math.abs(az-17)<=1||ax<21&&Math.abs(az-25)<=1);
    }
    private boolean paved(int x,int z){
        return Math.abs(x)<=(town?3:2)||x*x+(z-1)*(z-1)<=88||sideLane(Math.abs(x),z);
    }
    // Reinforce the exposed soil at the top edge of each cut. Replace surface material
    // in place, never stack a curb across a walkable lane or level a block of houses.
    private void bank(int x,int z){
        if(Math.max(Math.abs(x),Math.abs(z))>51)return;
        int h=ground(x,z),low=h;
        boolean verge=false;
        for(Direction d:Direction.Plane.HORIZONTAL){
            int u=x+d.getStepX(),v=z+d.getStepZ();
            if(!paved(u,v))continue;
            verge=true;
            low=Math.min(low,ground(u,v));
        }
        if(!verge)return;
        lift=h;
        int wear=Terrain.hash(map.seed+519,baseX+x,baseZ+z)%9;
        boolean trunk=Math.abs(z)==3||Math.abs(x)==4;
        if(low<h||trunk){
            set(x,-1,z,wear<1?CRACKED_STONE_BRICKS:wear<3?COBBLESTONE:trunk?POLISHED_ANDESITE:STONE_BRICKS);
            post(x,low-h,-2,z,COBBLESTONE);
        }else if(wear<3)set(x,-1,z,wear==0?GRAVEL:COARSE_DIRT);
    }
    private void street() {
        int n=town?85:36;
        for(int z=-n;z<=n;z++) for(int x=-n;x<=n;x++) {
            int ax=Math.abs(x),r=x*x+(z-1)*(z-1);
            boolean sideRoad=sideLane(ax,z);
            if(ax>(town?3:2)&&!sideRoad&&r>88){
                if(town)bank(x,z);
                continue;
            }
            lift=ground(x,z);
            int patch=Math.floorMod(31*x+17*z+x*z+motif,11);
            Block paving=town ? (patch<3 ? ANDESITE : STONE_BRICKS)
                    : (patch<3 ? COARSE_DIRT : PACKED_MUD);
            if((ax==2 && r>88 && !sideRoad) || (r>=73 && r<=88 && ax>2))
                paving=town ? POLISHED_ANDESITE : COBBLESTONE;
            if(r<73) paving=patch<2 ? COBBLESTONE : town ? POLISHED_ANDESITE : MUD_BRICKS;
            // Heraldic compass in the pavement keeps all NPC and approach cells flush.
            int ring=ax+Math.abs(z-1);
            if(ring==4) paving=SMOOTH_SANDSTONE;
            if(ring==3) paving=trim;
            if(ring==0 || (ring==1 && ax==0)) paving=YELLOW_TERRACOTTA;
            if(town&&ax<=3){
                int mark=ax+Math.abs(z+WALL-14);
                if(mark==3)paving=SMOOTH_SANDSTONE;
                else if(mark==2||mark==0)paving=YELLOW_TERRACOTTA;
                else if(mark==1)paving=POLISHED_BLACKSTONE;
            }
            set(x,-1,z,paving);
            int socket=CrownSeat.paving(x,z);
            if(socket>=0)this.paving[socket]=new CrownSeat.Tile(
                new BlockPos(baseX+x,level+lift-1,baseZ+z),paving.defaultBlockState());
            int az=Math.abs(z);
            if(r<=83)continue;
            // Half-height treads follow the surveyed rise of each street. Keep the gate
            // threshold, flat landings and the level market free of raised blocks.
            boolean mainLong=ax<=(town?3:2)&&az>7&&(town||z<=10||z>18);
            boolean mainCross=az<=2&&ax>7;
            boolean longLane=town&&(Math.abs(ax-34)<=1||Math.abs(ax-20)<=1)&&az<=50;
            boolean crossLane=town&&Math.abs(az-34)<=1&&ax<=50;
            if(mainLong||mainCross||longLane||crossLane){
                boolean along=mainLong||!mainCross&&longLane;
                Direction rise=riseAt(x,z,along);
                if(rise==null&&!mainLong&&!mainCross&&longLane&&crossLane)rise=riseAt(x,z,!along);
                if(rise!=null)set(x,0,z,stair(town?STONE_BRICK_STAIRS:MUD_BRICK_STAIRS,rise));
            }
        }
    }
    private Direction riseAt(int x,int z,boolean along){
        if(along){
            if(ground(x,z+1)==lift+1)return Direction.SOUTH;
            if(ground(x,z-1)==lift+1)return Direction.NORTH;
        }else{
            if(ground(x+1,z)==lift+1)return Direction.EAST;
            if(ground(x-1,z)==lift+1)return Direction.WEST;
        }
        return null;
    }
    private void lamp(int x,int z) {
        lift=ground(x,z);
        set(x,0,z,CHISELED_STONE_BRICKS);
        post(x,1,2,z,DARK_OAK_FENCE);
        set(x,3,z,LANTERN);
    }
    private void gatePost(int s) {
        int x=3*s;
        lift=ground(x,-17);
        post(x,0,1,-17,STONE_BRICKS);
        post(x,2,5,-17,SPRUCE_LOG);
        pennant(x,4,-18,3);
    }
    private void pennant(int x,int y,int z,int height) {
        for(int i=0;i<height;i++) set(x,y-i,z,i==1 ? YELLOW_WOOL : cloth);
    }

    private Block stanchion(){
        return switch(culture){case 4->STRIPPED_DARK_OAK_LOG;case 5->SMOOTH_SANDSTONE;
            case 6->CUT_RED_SANDSTONE;case 7->STRIPPED_SPRUCE_LOG;default->DARK_OAK_LOG;};
    }
    private Block glazing(){
        return switch(culture){case 4->LIGHT_BLUE_STAINED_GLASS;case 5->CYAN_STAINED_GLASS;
            case 6->ORANGE_STAINED_GLASS;default->YELLOW_STAINED_GLASS;};
    }
    /** A ridge follows the local X axis, and therefore rotates along with its doorway.
     * Southern parapets and the windcatcher sit on top of the house, not on a levelled hill. */
    private void cover(int cx,int cz,int rx,int rz,int h,int chimney,int offset,Block tiles,boolean hall){
        for(int a=-rx;a<=rx;a++)for(int b=-rz;b<=rz;b++){
            int x=cx+a,z=cz+b,d=Math.abs(b),rise=rz-d;
            boolean end=Math.abs(a)==rx;
            if(culture==6){
                set(x,h,z,end||rise==0?CUT_RED_SANDSTONE:SMOOTH_SANDSTONE);
                if(Math.abs(a)==rx-1&&d<rz||rise==1&&!end){
                    set(x,h+1,z,(a+b)%3==0?CHISELED_SANDSTONE:SMOOTH_SANDSTONE_SLAB);
                    if(Math.abs(a)==rx-1&&rise==1){
                        post(x,h+2,h+3,z,CUT_SANDSTONE);set(x,h+4,z,OCHRE_FROGLIGHT);
                        set(x,h+5,z,RED_SANDSTONE_SLAB);
                    }
                }
                if(hall){
                    int r2=a*a+b*b;
                    if(r2<=36){
                        int dy=(int)Math.round(7.5*Math.sqrt(1-r2/38.));
                        post(x,h+1,h+dy,z,RED_SANDSTONE);
                        set(x,h+dy,z,a*b==0||r2>=31?CHISELED_SANDSTONE:SMOOTH_RED_SANDSTONE);
                    }
                }
                continue;
            }
            int y=h+rise;
            if(culture==4){
                // A steep, continuous slate roof, with a broken crust of snow above it.
                int gap=rise/2;
                post(x,y,y+gap,z,DEEPSLATE_TILES);
                if(rise>=2&&(a*3+b+motif)%5!=0)set(x,y+gap+1,z,SNOW_BLOCK);
                else if(d!=0)set(x,y+gap,z,stair(tiles,b<0?Direction.SOUTH:Direction.NORTH));
                if(end&&gap>0)post(x,y-1,y+gap-1,z,STRIPPED_SPRUCE_LOG);
            }else if(d==0)set(x,y,z,culture==5?WAXED_OXIDIZED_CUT_COPPER_SLAB:DARK_OAK_SLAB);
            else if(culture==7&&end){
                set(x,y,z,STRIPPED_DARK_OAK_LOG);
                if(d<3)set(x,y+1,z,STRIPPED_OAK_LOG);
                if(d==1)post(x,y+2,y+3,z,BONE_BLOCK);
            }else{
                Block material=culture==5&&rise%4==0?DARK_PRISMARINE_STAIRS:tiles;
                set(x,y,z,stair(material,b<0?Direction.SOUTH:Direction.NORTH));
            }
        }
        if(culture==6){
            if(hall){
                post(cx,h+8,h+10,cz,GOLD_BLOCK);
                set(cx,h+11,cz,OCHRE_FROGLIGHT);
            }else{
                // Vented hood over a light shaft.
                for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++){
                    int x=cx+chimney+a,z=cz+offset+b;
                    if(a*b!=0)post(x,h+1,h+3,z,CUT_SANDSTONE);
                    set(x,h+4,z,RED_SANDSTONE_SLAB);
                }
                set(cx+chimney,h,cz+offset,OCHRE_FROGLIGHT);
            }
        }else for(int i=0;i<(hall?2:1);i++){
            int high=h+rz+1+(culture==4?rz/2:0),z=cz+offset*(i==0?1:-1);
            post(cx+chimney,h+(hall?1:0),high-1,z,culture==4?POLISHED_ANDESITE:BRICKS);
            set(cx+chimney,high,z,STONE_BRICK_SLAB);
        }
    }
    private void palm(int x,int z,int h){
        post(x,0,h,z,JUNGLE_LOG);
        var leaf=JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        set(x,h+1,z,leaf);
        for(int d:SIDES)for(int n=1;n<=3;n++){
            int y=h+(n==1?1:n==2?0:-1);
            set(x+n*d,y,z,leaf);set(x,y,z+n*d,leaf);
            if(n<3)for(int q:SIDES)set(x+n*d,y-1,z+q*n,leaf);
        }
    }
    /** Walk-in timber frame houses. The front porch always faces the central street. */
    private void house(Realm.Home home){
        int s=home.depth(),center=home.z(),h=home.eave(),front=12*s;
        boolean guild=h>4;
        lift=home.floor()-level;
        for(int depth=0;depth<=6;depth++) for(int width=-3;width<=3;width++) {
            int x=(12+depth)*s,z=center+width;
            footing(x,z,SPRUCE_PLANKS);
            boolean end=depth==0 || depth==6;
            if(!end && Math.abs(width)<3) continue;
            int top=h+(end&&culture!=6?3-Math.abs(width):0);
            for(int y=0;y<=top;y++) {
                if(depth==0 && width==0 && y<3) continue;
                Block b=plaster;
                if(y==0) b=COBBLESTONE;
                if(end && (Math.abs(width)==3 || Math.abs(width)==1) || Math.abs(width)==3 && depth==3)
                    b=stanchion();
                if(y==3 || y==h) b=STRIPPED_SPRUCE_LOG;
                if((y==1 || y==2 || guild && y==5)
                        && (end && Math.abs(width)==2 || !end && (depth==1 || depth==5)))
                    b=glazing();
                if(end && width==0 && y==h+1) b=OCHRE_FROGLIGHT;
                set(x,y,z,b);
            }
        }
        cover(s*15,center,4,4,h,2*s,2,home.timber()?SPRUCE_STAIRS:roof,false);
        for(int k=-2;k<=2;k++) set(s*11,3,center+k,beam(Direction.Axis.Z));
        for(int k:SIDES) {
            set(front-s,0,center+2*k,SPRUCE_SLAB);
            hang(front-s,2,center+2*k);
            set(s*17,0,center+k,stair(SPRUCE_STAIRS,s==1 ? Direction.EAST : Direction.WEST));
        }
        set(s*17,0,center,CRAFTING_TABLE);
        set(s*17,1,center,LANTERN);
        if(guild) pennant(front-s,h+1,center,4);
    }

    private void market(int s) {
        // The keeper stands at (±6,-1), in front of a counter, with three clear blocks overhead.
        int cx=s*6;
        for(int edge:SIDES) for(int z:new int[]{-3,1})
            post(cx+edge*3,0,3,z,SPRUCE_FENCE);
        for(int k=-3;k<=3;k++) {
            Block stripe=Math.abs(k)==3 ? (s<0?BROWN_WOOL:LIGHT_GRAY_WOOL) : (s<0?YELLOW_TERRACOTTA:WHITE_TERRACOTTA);
            for(int z=-3;z<=1;z++) set(cx+k,z==-1?4:3,z,stripe);
            if(k%2==0)set(cx+k,2,-3,stripe);
            if(Math.abs(k)<3) set(cx+k,0,0,STRIPPED_OAK_LOG);
        }
        for(int k:SIDES) {
            hang(cx+k*3,2,-3+1);
            // A short beam supports the lamps below the eaves.
            set(cx+k*3,3,-2,SPRUCE_PLANKS);
        }
        if(s<0) {
            set(cx-2,1,0,MELON);
            set(cx+2,1,0,PUMPKIN);
            set(cx-4,0,-2,HAY_BLOCK);
            post(cx-4,0,1,-1,HAY_BLOCK);
            set(cx-4,0,0,siteProduce());
        } else {
            set(cx-2,1,0,SMITHING_TABLE);
            set(cx+2,1,0,CHIPPED_ANVIL);
            post(cx+4,0,1,-1,IRON_BLOCK);
            set(cx+4,0,-2,SMOOTH_STONE_SLAB);
        }
    }
    private Block siteProduce() {
        return switch(motif) {
            case 0 -> MELON;
            case 1 -> PUMPKIN;
            case 2 -> WHITE_WOOL;
            case 3 -> OAK_LOG;
            default -> HAY_BLOCK;
        };
    }

    private void gatehouse() {
        int offset=ground(0,14);
        for(int s:SIDES) {
            for(int i=9;i<=17;i++) {
                lift=ground(s*i,15);
                post(s*i,0,3,15,STONE_BRICKS);
                if(i%2==0) set(s*i,4,15,CHISELED_STONE_BRICKS);
            }
            int cx=s*6;
            lift=ground(cx,14);
            for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
                if(Math.abs(dx)<2 && Math.abs(dz)<2) continue;
                int x=cx+dx,z=14+dz;
                footing(x,z,STONE_BRICKS);
                for(int y=0;y<=8;y++) {
                    Block wall=Math.abs(dx)==2 && Math.abs(dz)==2 ? POLISHED_ANDESITE : STONE_BRICKS;
                    if(y==4 || y==7) wall=DARK_OAK_LOG;
                    if(dz==-2 && dx==0 && y==6) wall=OCHRE_FROGLIGHT;
                    set(x,y,z,wall);
                }
            }
            pennant(cx,7,11,6);
            set(cx,3,11,YELLOW_WOOL);
            for(int radius=3;radius>=1;radius--) {
                int y=12-radius;
                for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++)
                    if(Math.max(Math.abs(x),Math.abs(z))==radius) set(cx+x,y,14+z,fort.tile);
            }
            set(cx,12,14,GOLD_BLOCK);
            post(cx,13,15,14,DARK_OAK_FENCE);
            for(int i=1;i<=3;i++) {
                set(cx+s*i,15,14,(i==1)?YELLOW_WOOL:cloth);
                if(i<3) set(cx+s*i,14,14,cloth);
            }
        }
        lift=offset;
        for(int x=-3;x<=3;x++) {
            int underside=Math.abs(x)==3 ? 3 : Math.abs(x)==2 ? 4 : 5;
            for(int z=13;z<=15;z++) post(x,underside,6,z,STONE_BRICKS);
            set(x,6,12,beam(Direction.Axis.X));
            if(x%2==0) set(x,7,13,STONE_BRICKS);
            if(Math.abs(x)==3) post(x,0,3,13,DARK_OAK_LOG);
        }
        set(0,6,12,GOLD_BLOCK);
        hang(0,4,13);
    }

    private void windmill() {
        int z=15;
        for(int i=-3;i<=3;i++)for(int j=-3;j<=3;j++)footing(i,z+j,COBBLESTONE);
        for(int y=0;y<10;y++) {
            int r=y<4?3:2;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))<r) continue;
                if(dz==-r && dx==0 && y<3) continue;
                Block wall=y<2 ? COBBLESTONE : plaster;
                if(Math.abs(dx)==r && Math.abs(dz)==r) wall=SPRUCE_LOG;
                if(y==4 || y==9) wall=SPRUCE_PLANKS;
                if(dz==-r && Math.abs(dx)==1 && y==6) wall=YELLOW_STAINED_GLASS;
                set(dx,y,z+dz,wall);
            }
        }
        // Flared stone band joins the wider ground floor to the narrower upper storey.
        for(int i=-3;i<=3;i++) for(int side:SIDES) {
            set(i,4,z+side*3,SPRUCE_SLAB);
            set(side*3,4,z+i,SPRUCE_SLAB);
        }
        for(int d=-3;d<=3;d++) for(int k=-3;k<=3;k++) {
            int y=13-Math.abs(k);
            if(k==0) set(k,y,z+d,DARK_OAK_SLAB);
            else set(k,y,z+d,stair(roof,k<0 ? Direction.EAST : Direction.WEST));
            if(Math.abs(d)==2 && y>10) post(k,10,y-1,z+d,plaster);
        }
        int hub=8;
        for(int d=10;d<=13;d++) set(0,hub,d,beam(Direction.Axis.Z));
        set(0,hub,9,CHISELED_STONE_BRICKS);
        for(int dx:SIDES) for(int dy:SIDES) {
            for(int n=1;n<=5;n++) {
                set(n*dx,hub+n*dy,10,DARK_OAK_PLANKS);
                set(n*dx,hub+(n-1)*dy,10,n==5?cloth:WHITE_WOOL);
                if(n>1) set((n-1)*dx,hub+n*dy,10,STRIPPED_SPRUCE_LOG);
            }
        }
        for(int s:SIDES) {
            tree(9*s,16,4+motif%3);
            lift=ground(6*s,13);
            for(int k=5;k<=7;k++) {
                set(k*s,0,13,HAY_BLOCK);
                if(k==6) set(k*s,1,13,HAY_BLOCK);
                set(k*s,0,14,siteProduce());
            }
        }
        lift=ground(0,17);
        set(0,0,17,CRAFTING_TABLE);
        set(0,1,17,LANTERN);
    }

    private void tree(int x,int z,int h) {
        lift=ground(x,z);
        if(culture==6){palm(x,z,h+1);return;}
        boolean frost=culture==4||level+lift>265;
        boolean pine=frost||culture!=7&&(level+lift>205||(motif&1)==0);
        BlockState leaves=(pine?SPRUCE_LEAVES:culture==7?((x+z)%3==0?CHERRY_LEAVES:DARK_OAK_LEAVES):OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        for(int y=h-3;y<=h+2;y++) {
            int r=pine ? (h+3-y)/2 : y<=h ? 2 : 1;
            for(int dx=-r;dx<=r;dx++) for(int dz=-r;dz<=r;dz++)
                if(Math.abs(dx)+Math.abs(dz)<=r+1&&lift+y>=ground(x+dx,z+dz)+4){
                    set(x+dx,y,z+dz,leaves);
                    if(frost&&(y==h+2||Terrain.hash(map.seed,baseX+x+dx,baseZ+z+dz)%4!=0))
                        set(x+dx,y+1,z+dz,SNOW);
                }
        }
        post(x,0,h,z,SPRUCE_LOG);
    }
    private void lodge(Realm.Home home){
        int cx=home.x(),cz=home.z(),side=home.depth(),eave=home.eave();
        boolean upper=eave>4;
        turned=home.turned();pivotX=cx;pivotZ=cz;
        lift=home.floor()-level;
        Block roofBlock=home.timber()?SPRUCE_STAIRS:roof;
        for(int a=-4;a<=4;a++)for(int b=-4;b<=4;b++){
            int x=cx+a,z=cz+b;
            footing(x,z,SPRUCE_PLANKS);
            if(upper&&!(a==2*side&&b>=-2&&b<=1))set(x,3,z,SPRUCE_PLANKS);
            if(upper&&a==2*side&&b>=-2&&b<=1)set(x,2+b,z,stair(SPRUCE_STAIRS,Direction.SOUTH));
            if(Math.abs(a)!=4&&Math.abs(b)!=4)continue;
            boolean end=Math.abs(a)==4;
            int top=eave+(end&&culture!=6?4-Math.abs(b):0);
            for(int y=0;y<=top;y++){
                if(a==-4*side&&b==0&&y<3)continue;
                boolean timber=y==3||y==eave||Math.abs(a)==4&&Math.abs(b)%4==0||!end&&a==0;
                boolean wnd=(y==1||y==2||upper&&y==5)&&(end?Math.abs(b)==2:Math.abs(a)==2);
                set(x,y,z,y==0?COBBLESTONE:wnd?glazing():timber?stanchion():plaster);
            }
        }
        cover(cx,cz,5,5,eave,2,-2,roofBlock,false);
        set(cx,0,cz,CRAFTING_TABLE);set(cx,1,cz,LANTERN);
        for(int d:SIDES) {
            int x=cx-side*5;
            set(x,3,cz+d,SPRUCE_PLANKS);
            hang(x,2,cz+d);
            set(cx+side*3,0,cz+2*d,HAY_BLOCK);
        }
        // Projecting beams and a small upper gallery interrupt long rows of gables.
        if(upper&&Math.floorMod(motif+cx+cz,3)!=0){
            for(int k=-3;k<=3;k++){
                set(cx-side*5,4,cz+k,SPRUCE_SLAB);
                if(k==-3||k==3)set(cx-side*5,5,cz+k,OAK_FENCE);
                if(k==-2||k==2)set(cx-side*5,5,cz+k,SPRUCE_TRAPDOOR);
            }
            set(cx-side*4,5,cz,AIR);set(cx-side*4,4,cz,AIR);
        }
        turned=false;
    }
    private void garden(int cx,int cz){
        for(int dx=-4;dx<=4;dx++)for(int dz=-3;dz<=3;dz++){
            int x=cx+dx,z=cz+dz;
            lift=ground(x,z);
            if(Math.abs(dx)==4||Math.abs(dz)==3) {
                if(dx!=0||Math.abs(dz)!=3)set(x,0,z,OAK_FENCE);
                continue;
            }
            if(level+lift>246){
                // Above the arable belt people store winter fuel along the contour.
                if(dx==0||Math.abs(dx)==1){set(x,-1,z,dx==0?GRAVEL:COARSE_DIRT);continue;}
                if(Math.abs(dz)<=1||dx*Integer.signum(cx)>0){
                    int h=Math.abs(dz)==0&&Math.abs(dx)==3?3:Math.abs(dz)<2?2:1;
                    for(int i=0;i<h;i++)set(x,i,z,SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
                    if(level+lift>271)set(x,h,z,SNOW);
                }
                continue;
            }
            set(x,-1,z,dx==0?COARSE_DIRT:PODZOL);
            if(dx!=0)set(x,0,z,Math.floorMod(dx*dz+motif,5)==0?PUMPKIN:FERN);
        }
        lift=0;
    }
    private void orchard(int x,int z,int side){
        for(int d=-1;d<=1;d+=2) {
            lift=ground(x,z+d*9);
            tree(x,z+d*9,5+motif%3);
            for(int k=-4;k<=4;k++){
                lift=ground(x+3*side,z+d*9+k);
                set(x+3*side,0,z+d*9+k,OAK_FENCE);
            }
        }
        lift=0;
    }
    /** A separate cut and fill for each lot. No district-sized artificial platform. */
    private void footing(int x,int z,Block floor){
        int offset=ground(x,z)-lift;
        post(x,Math.min(-2,offset-1),-2,z,COBBLESTONE);
        set(x,-1,z,floor);
        post(x,0,Math.max(0,offset),z,AIR);
    }
    /** Each seat has one public landmark, chosen by the local trade and the height survey. */
    private final class Yard {
        final int id,cx,cz,s;
        Yard(int id,int x,int z){this.id=id;cx=x;cz=z;s=Integer.signum(cx);}
        void p(int a,int y,int b,Block block){set(cx+s*a,y,cz+b,block);}
        void p(int a,int y,int b,BlockState state){set(cx+s*a,y,cz+b,state);}
        void pier(int a,int b,int low,int top,Block material){
            post(cx+s*a,low,top,cz+b,material);
        }
        void build(){
            if(id==16){
                for(int i:SIDES)for(int j:SIDES)tree(cx+4*i,cz+4*j,10+(i+1)*2+j+motif);
                tree(cx,cz,18);
                for(int i:SIDES){
                    lift=ground(cx-4*s,cz+2*i);
                    p(-4,0,i*2,MOSSY_COBBLESTONE);pier(-4,i*2,1,4,SPRUCE_LOG);
                    p(-4,5,i*2,LANTERN);
                    p(-4,2,i*2,cloth);
                }
                lift=0;
                return;
            }
            lift=ground(cx-s*6,cz);
            for(int u=-5;u<=5;u++)for(int v=-5;v<=5;v++){
                int x=cx+s*u,z=cz+v;
                footing(x,z,id==12?PACKED_MUD:id==4?SPRUCE_PLANKS:(u+v)%3==0?ANDESITE:STONE_BRICKS);
                if(u==-5&&Math.abs(v)<2)continue;
                if(Math.abs(u)==5||Math.abs(v)==5){
                    int high=Math.max(-1,ground(x,z)-lift);
                    if(high>=0)pier(u,v,0,high,COBBLESTONE);
                    if(id==12||id==4)pier(u,v,high+1,Math.max(high+1,0),SPRUCE_FENCE);
                }
            }
            switch(id){
                case 1,22->smithy();
                case 4->masts();
                case 12->stable();
                case 8,15,17->highTower();
                default->new Monuments(this::p,cloth,s).build(id);
            }
            lift=0;
        }
        void stable(){
            for(int j:new int[]{-4,0,4}){
                for(int i=-1;i<=4;i++)p(i,0,j,OAK_FENCE);
                for(int i:new int[]{-1,4})pier(i,j,0,4,DARK_OAK_LOG);
                p(-1,4,j,SPRUCE_LOG);
            }
            for(int j=-5;j<=5;j++)for(int i=-2;i<=5;i++){
                int h=5+(5-i)/3;
                p(i,h,j,i%3==2?SPRUCE_SLAB:SPRUCE_PLANKS);
                if(j%4==0&&i==-1)pier(i,j,4,h-1,STRIPPED_OAK_LOG);
            }
            for(int d:SIDES){
                p(3,0,d*3,HAY_BLOCK);p(3,1,d*3,HAY_BLOCK);
                p(2,0,d*3,HAY_BLOCK);
                p(-2,0,d*3,COMPOSTER);
                p(-3,0,d*4,HAY_BLOCK);
                p(0,1,d*4,LANTERN);
            }
        }
        void masts(){
            for(int d:SIDES){
                int b=3*d,top=d>0?21:17;
                pier(1,b,0,top,STRIPPED_SPRUCE_LOG);p(1,top+1,b,GOLD_BLOCK);
                for(int i=-4;i<=4;i++){
                    p(i,top-4,b,beam(Direction.Axis.X));
                    if(Math.abs(i)>3)continue;
                    for(int k=1;k<=7;k++){
                        int wind=k>=2&&k<6?2:1;
                        if(k==7&&Math.abs(i)==3)continue;
                        p(i,top-4-k,b-d*wind,k==6||i==0?cloth:WHITE_WOOL);
                    }
                }
                for(int i=2;i<=5;i++)p(i,top,b,i==3?YELLOW_WOOL:cloth);
                for(int i=-2;i<=3;i++){
                    p(i,0,b,STRIPPED_OAK_LOG);
                    p(i,1,b,i%3==0?HAY_BLOCK:SPRUCE_PLANKS);
                }
                p(-1,2,b,LANTERN);
            }
            for(int i=-3;i<4;i++)p(i,0,0,DARK_OAK_SLAB);
        }
        void smithy(){
            boolean pair=id==22;
            for(int d:SIDES)for(int a:new int[]{-4,4})pier(a,d*4,0,6,DARK_OAK_LOG);
            for(int i=-5;i<=5;i++)for(int j=-5;j<=5;j++){
                int h=9-Math.abs(j)/2;
                if(Math.abs(j)==4)p(i,6,j,STRIPPED_SPRUCE_LOG);
                if(Math.abs(i)==4)pier(i,j,6,h-1,DARK_OAK_LOG);
                p(i,h,j,(j&1)==0?DEEPSLATE_BRICK_SLAB:DEEPSLATE_BRICKS);
            }
            for(int d:SIDES){
                if(!pair&&d<0)continue;
                int top=pair?(d<0?22:18):16;
                int back=d*2;
                for(int u=-2;u<=2;u++)for(int v=-2;v<=2;v++){
                    int r=Math.max(Math.abs(u),Math.abs(v));
                    if(!pair&&back+v==0)continue;
                    int h=r==2?5:top;
                    for(int k=0;k<h;k++){
                        if(u==-2&&v==0&&k>=1&&k<=3)continue;
                        if(k>6&&r==0)continue;
                        p(2+u,k,back+v,k==0||k==5||k==top-2?POLISHED_ANDESITE:BRICKS);
                    }
                    if(r==1)p(2+u,top,back+v,STONE_BRICK_SLAB);
                }
                p(1,1,back,SHROOMLIGHT);p(1,2,back,OCHRE_FROGLIGHT);p(0,3,back,IRON_BARS);
                p(-1,0,back,ANVIL);
                p(-3,0,back,SMITHING_TABLE);
                p(-3,0,back+d,IRON_BLOCK);p(-3,1,back+d,LANTERN);
            }
            if(!pair)for(int i=-2;i<=3;i++){
                p(i,0,-3,COAL_BLOCK);
                if(i%2==0)p(i,1,-3,COAL_BLOCK);
            }
        }
        void highTower(){
            boolean bell=id==15,beacon=id==8;
            int h=bell?19:beacon?13:16;
            Block ashlar=bell?CUT_SANDSTONE:beacon?COBBLED_DEEPSLATE:STONE_BRICKS;
            for(int u=-3;u<=3;u++)for(int v=-3;v<=3;v++){
                int r=Math.max(Math.abs(u),Math.abs(v));
                if(r==3){
                    boolean corner=Math.abs(u)==3&&Math.abs(v)==3;
                    for(int k=0;k<h;k++){
                        if(u==-3&&v==0&&k<4)continue;
                        boolean slit=k>1&&k%5>=2&&k%5<=3&&(u==0||v==0);
                        p(u,k,v,slit?BLACK_STAINED_GLASS:corner?POLISHED_ANDESITE:k%5==0?STONE_BRICKS:ashlar);
                    }
                    p(u,h,v,STONE_BRICKS);
                    if(corner&&!beacon)pier(u,v,h+1,h+6,STRIPPED_DARK_OAK_LOG);
                }else if(u!=2||v!=1){
                    for(int k=h;k>=1;k-=5)p(u,k,v,SPRUCE_PLANKS);
                }
            }
            for(int k=0;k<=h;k++)p(2,k,1,LADDER.defaultBlockState().setValue(LadderBlock.FACING,s>0?Direction.WEST:Direction.EAST));
            for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++){
                int r=Math.max(Math.abs(i),Math.abs(j));
                if(r==4){
                    p(i,h,j,CHISELED_STONE_BRICKS);
                    p(i,h+1,j,beacon?COBBLESTONE_WALL:DARK_OAK_FENCE);
                    if((i+j)%4==0)p(i,h+2,j,LANTERN);
                }
                if(!beacon){
                    int yy=h+7+(4-r)*(bell?2:1);
                    p(i,yy,j,bell?OXIDIZED_COPPER:DEEPSLATE_TILES);
                    if(bell&&r<4)p(i,yy-1,j,WEATHERED_COPPER);
                    if(r==0){
                        pier(0,0,yy+1,yy+5,DARK_OAK_FENCE);
                        p(0,yy+6,0,GOLD_BLOCK);
                        for(int k=1;k<=4;k++)p(k,yy+5,0,k==3?YELLOW_WOOL:cloth);
                    }
                    if(bell&&r<=1)pier(i,j,h+3,h+5,r==0?GOLD_BLOCK:RAW_GOLD_BLOCK);
                }
            }
            if(bell){p(0,h+2,0,IRON_BLOCK);p(0,h+6,0,CHAIN);}
            if(beacon){
                for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
                    p(i,h+1,j,POLISHED_BLACKSTONE);p(i,h+2,j,MAGMA_BLOCK);
                    p(i,h+3,j,SHROOMLIGHT);
                    if(i*j==0)p(i,h+4,j,ORANGE_STAINED_GLASS);
                }
                p(0,h+5,0,YELLOW_STAINED_GLASS);
            }
            for(int d:SIDES)pennant(cx-s*4,h-1,cz+d*2,6);
        }
    }
    /** Sun court, surveyed from the actual hall door. The recessed stair
     * leaves the original threshold and the north/south ring lanes intact. */
    private void sunCourt(int cx,int cz){
        int s=Integer.signum(cx);
        int top=ground(cx-8*s,cz),soil=ground(22*s,cz);
        SunCourt[] aisles=new SunCourt[13];
        for(int dz=-6;dz<=6;dz++)
            aisles[dz+6]=new SunCourt(ground(SunCourt.ROAD*s,cz+dz),soil,top);
        for(int i=SunCourt.ROAD;i<=SunCourt.DOOR;i++){
            for(int dz=-6;dz<=6;dz++){
                if(i==SunCourt.ROAD&&Math.abs(dz)>1)continue;
                int x=i*s,z=cz+dz;
                int base=ground(x,z);
                SunCourt aisle=aisles[dz+6];
                lift=aisle.high(i);
                if(Math.abs(dz)>4)lift+=(int)Math.round((base-lift)*(Math.abs(dz)-4)/2.);
                int limit=Math.max(4,base-lift+2);
                post(x,0,limit,z,AIR);
                post(x,Math.min(-2,base-lift-1),-2,z,SANDSTONE);
                set(x,-1,z,Math.abs(dz)<=1?SMOOTH_SANDSTONE:CUT_SANDSTONE);
                int rise=aisle.rise(i);
                if(rise!=0&&Math.abs(dz)<=4)
                    set(x,-1,z,stair(SMOOTH_SANDSTONE_STAIRS,rise*s>0?Direction.EAST:Direction.WEST));
                if(Math.abs(dz)==5&&i>=22){
                    int h=top-lift+6;
                    if((i-22)%4==0){
                        set(x,0,z,CHISELED_RED_SANDSTONE);
                        post(x,1,h-2,z,SMOOTH_SANDSTONE);
                        set(x,h-1,z,CHISELED_SANDSTONE);
                        set(x,h-2,z-Integer.signum(dz),LANTERN);
                    }
                    set(x,h,z,CUT_RED_SANDSTONE);
                    set(x,h+1,z,SMOOTH_SANDSTONE_SLAB);
                }
                if(Math.abs(dz)==6&&i>=22&&i<=30)set(x,0,z,SANDSTONE_WALL);
            }
        }
        lift=0;
    }

    /** A permanent granary on the side of the mine track, leaving the
     * village gate, the road and all cottage thresholds accessible. */
    private void ninthStore(){
        lift=ground(3,-26);
        for(int x=4;x<=14;x++)for(int z=-32;z<=-20;z++){
            int d=Math.abs(z+26);
            footing(x,z,POLISHED_ANDESITE);
            boolean front=x==4;
            if((d==6||x==14||front)&&!(front&&d<=1)){
                post(x,0,4,z,d==6&&(x==4||x==9||x==14)||front&&d==2?STRIPPED_SPRUCE_LOG:STONE_BRICKS);
                if(d==6&&(x==6||x==12)){set(x,2,z,IRON_BARS);set(x,3,z,IRON_BARS);}
            }
            if(d>=3&&d<=5&&x>5&&x<14){
                post(x,0,(x+d)%3,z,(x+d)%4==1?BARREL:HAY_BLOCK);
            }
            set(x,5,z,DARK_OAK_PLANKS);
            for(int h=6;h<12-d;h++)if(front||x==14)set(x,h,z,SPRUCE_PLANKS);
        }
        for(int x=3;x<=15;x++)for(int dz=-7;dz<=7;dz++){
            int y=12-Math.abs(dz);
            if(dz==0)set(x,y,-26,DEEPSLATE_TILES);
            else set(x,y,-26+dz,stair(DEEPSLATE_TILE_STAIRS,dz<0?Direction.SOUTH:Direction.NORTH));
        }
        for(int d:SIDES){
            post(3,0,4,-26+d*3,STRIPPED_DARK_OAK_LOG);
            hang(3,4,-26+d*2);
        }
        for(int dz=-3;dz<=3;dz++)set(3,5,-26+dz,beam(Direction.Axis.Z));
        hang(9,4,-26);
        lift=0;
    }

    /** The lord's hall occupies the highest of the four quarters. A through stair reaches the gallery. */
    private void keep(int cx,int cz){
        int s=Integer.signum(cx);
        int doorX=cx-8*s;
        lift=ground(doorX,cz);
        for(int i=-7;i<=7;i++)for(int j=-8;j<=8;j++){
            int x=cx+s*i,z=cz+j;
            boolean end=Math.abs(i)==7;
            boolean edge=end||Math.abs(j)==8;
            footing(x,z,POLISHED_ANDESITE);
            if(edge) {
                int top=13+(end&&culture!=6?8-Math.abs(j):0);
                for(int y=0;y<=top;y++){
                    boolean window=(end?Math.abs(j)==4||j==0:Math.abs(i)==4||i==0)&&
                        ((y>=2&&y<=4)||(y>=8&&y<=11));
                    if(i==-7&&Math.abs(j)<=1&&y<5)continue;
                    Block material=window?glazing():y==6||y==12?CHISELED_STONE_BRICKS:
                        Math.abs(i)==7&&Math.abs(j)==8?POLISHED_ANDESITE:y<=6?fort.base:plaster;
                    if(y>6&&!window&&(y==13||end&&j%4==0||!end&&i%4==0))material=stanchion();
                    set(x,y,z,material);
                }
            }else{
                if(i==4&&j>=-3&&j<=3)set(x,j+3,z,stair(DARK_OAK_STAIRS,Direction.SOUTH));
                else set(x,6,z,DARK_OAK_PLANKS);
                if(Math.abs(i)==4&&Math.abs(j)==6){
                    post(x,0,5,z,STRIPPED_DARK_OAK_LOG);
                    post(x,7,13,z,DARK_OAK_LOG);
                }
                if(i==0&&Math.abs(j)==4){
                    for(int y:new int[]{5,12}){set(x,y,z,IRON_BARS);hang(x,y-1,z);}
                }
                if(Math.abs(i)==1&&Math.abs(j)<=5)set(x,0,z,stair(SPRUCE_STAIRS,i*s<0?Direction.WEST:Direction.EAST));
                if(i==0&&Math.abs(j)<6)set(x,0,z,SPRUCE_SLAB);
                if(Math.abs(j)==7&&i%3==0){set(x,0,z,CRAFTING_TABLE);set(x,1,z,LANTERN);}
            }
        }
        cover(cx,cz,8,9,13,5*s,4,roof,true);
        for(int d:SIDES){
            pennant(doorX,12,cz+d*3,9);
            post(doorX,ground(doorX,cz+2*d)-lift,6,cz+2*d,POLISHED_ANDESITE);
        }
        for(int j=-2;j<=2;j++)set(doorX,6,cz+j,beam(Direction.Axis.Z));
        hang(doorX,5,cz);
        lift=0;
    }
}
