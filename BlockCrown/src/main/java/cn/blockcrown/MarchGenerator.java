package cn.blockcrown;

import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Provinces;
import cn.blockcrown.sim.HarbourPlan;
import cn.blockcrown.sim.FerryPlan;
import cn.blockcrown.sim.Terrain.Atlas;
import cn.blockcrown.sim.Terrain.Atlas.Column;
import com.mojang.serialization.Codec;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

import static net.minecraft.world.level.block.Blocks.*;

/**
 * The Marches is a continuous, seed-bound dimension. Each job owns one chunk. No neighbouring
 * chunk queries, server entity calls, feature tickets or mutable global world access occur here.
 */
public final class MarchGenerator extends ChunkGenerator {
    static final Codec<MarchGenerator> CODEC=BiomeSource.CODEC.fieldOf("biome_source")
            .xmap(MarchGenerator::new,MarchGenerator::getBiomeSource).codec();
    private volatile long seed;
    private volatile Atlas atlas;
    private volatile Harbour harbour;
    private final Map<Integer,TownScenery> plans=new java.util.concurrent.ConcurrentHashMap<>();
    public MarchGenerator(BiomeSource biomes){super(biomes,h->BiomeGenerationSettings.EMPTY);}
    @Override protected Codec<? extends ChunkGenerator> codec(){return CODEC;}
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures,RandomState state,long worldSeed) {
        seed=worldSeed;
        atlas=null;
        harbour=null;
        plans.clear();
        return ChunkGeneratorStructureState.createForFlat(state,worldSeed,biomeSource,Stream.empty());
    }
    private Atlas map(){
        Atlas a=atlas;
        if(a==null)atlas=a=Terrain.atlas(seed);
        return a;
    }
    TownScenery townPlan(int id){
        return plans.computeIfAbsent(id,key->new TownScenery(key,map()));
    }
    private Harbour port(){
        Harbour cached=harbour;
        if(cached!=null)return cached;
        synchronized(this){
            if(harbour==null)harbour=new Harbour(map());
            return harbour;
        }
    }
    @Override public int getSeaLevel(){return Terrain.SEA;}
    @Override public int getMinY(){return Terrain.LOW;}
    @Override public int getGenDepth(){return Terrain.DEPTH;}
    @Override public void applyCarvers(WorldGenRegion r,long s,RandomState a,BiomeManager m,StructureManager structures,ChunkAccess c,GenerationStep.Carving v){}
    @Override public void buildSurface(WorldGenRegion r,StructureManager m,RandomState a,ChunkAccess c){}
    @Override public void applyBiomeDecoration(WorldGenLevel l,ChunkAccess c,StructureManager m){}
    @Override public void spawnOriginalMobs(WorldGenRegion r){}
    @Override public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> b,StructureManager s,MobCategory cat,BlockPos p){
        return WeightedRandomList.create();
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor level,RandomState a) {
        Column c=map().column(x,z);
        boolean floor=type==Heightmap.Types.OCEAN_FLOOR||type==Heightmap.Types.OCEAN_FLOOR_WG;
        return 1+(floor&&!c.span()?c.bed():c.floor());
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor level,RandomState a) {
        Column c=map().column(x,z);
        var state=new BlockState[Terrain.DEPTH];
        Arrays.fill(state,AIR.defaultBlockState());
        Arrays.fill(state,0,c.bed()-Terrain.LOW+1,STONE.defaultBlockState());
        state[0]=BEDROCK.defaultBlockState();
        var crossing=map().ferry(c.site());
        int style=crossing==null?0:crossing.material(x,z);
        state[c.bed()-Terrain.LOW]=style==0?skin(c,x,z).defaultBlockState():FerryWorks.surface(crossing,x,z,style);
        if(c.flooded()||c.bed()<Terrain.SEA)
            Arrays.fill(state,c.bed()-Terrain.LOW+1,(c.span()?Terrain.SEA:c.floor())-Terrain.LOW+1,WATER.defaultBlockState());
        if(c.span())state[c.floor()-Terrain.LOW]=STONE_BRICKS.defaultBlockState();
        return new NoiseColumn(Terrain.LOW,state);
    }
    @Override public void addDebugScreenInfo(List<String> lines,RandomState a,BlockPos p){
        lines.add("Marches "+Terrain.cellX(p.getX())+" / "+Terrain.cellY(p.getZ())+"   "+Terrain.name(map().column(p.getX(),p.getZ()).kind()));
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor,Blender b,RandomState a,StructureManager s,ChunkAccess c) {
        return CompletableFuture.supplyAsync(()->{
            var painter=new Painter(c,map());
            painter.fill();
            painter.forest();
            int site=painter.map.place(painter.x0+8,painter.z0+8);
            if(site>=0)townPlan(site).paint(painter);
            if(site==HarbourPlan.SITE&&Harbour.intersects(painter.x0,painter.z0))port().paint(painter);
            Heightmap.primeHeightmaps(c,EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG,Heightmap.Types.WORLD_SURFACE_WG));
            return c;
        },Util.backgroundExecutor());
    }
    static Block skin(Column col,int x,int z) {
        int y=col.bed(),r=Terrain.hash(571,x,z)%32;
        if(col.road()<=2.75&&y>Terrain.SEA&&!col.span()){
            if(col.road()>2)return r<12?GRAVEL:r<24?COARSE_DIRT:GRASS_BLOCK;
            return r<4?GRAVEL:r<10?PACKED_MUD:r<21?COARSE_DIRT:ROOTED_DIRT;
        }
        if(y<=Terrain.SEA+2)return r<8?GRAVEL:r<11?CLAY:SAND;
        int zone=Provinces.at(x,z);
        if(zone==Provinces.FROST&&Provinces.snow(x,z,y)){
            if(y>208&&Terrain.noise(131,x,z,12)<.34)return r<17?ANDESITE:STONE;
            return r<2?CALCITE:SNOW_BLOCK;
        }
        if(zone==Provinces.DUNES){
            if(y>285)return r<7?TERRACOTTA:RED_SANDSTONE;
            if(y>186&&Terrain.noise(47,x,z,38)<.72)
                return Math.floorMod(y/4,5)==3?YELLOW_TERRACOTTA:r<11?SMOOTH_RED_SANDSTONE:RED_SANDSTONE;
            if(col.kind()==Terrain.SAND)return Terrain.noise(41,x,z,43)<.39?RED_SAND:r<3?SANDSTONE:SAND;
        }
        if(Terrain.alpineSnow(x,z,y))return r<2?CALCITE:SNOW_BLOCK;
        if(Terrain.bareRock(x,z,y))return r<4?ANDESITE:r<7?TUFF:STONE;
        if(col.kind()==Terrain.SAND)return r<3?RED_SAND:r<10?COARSE_DIRT:r<18?PACKED_MUD:SAND;
        if(zone==Provinces.COAST&&Terrain.noise(71,x,z,37)<.20)return r<5?CALCITE:SMOOTH_SANDSTONE;
        if(zone==Provinces.COPSE&&col.kind()==Terrain.FOREST&&Terrain.noise(88,x,z,16)<.49)
            return r<14?PODZOL:r<17?ROOTED_DIRT:COARSE_DIRT;
        if(col.kind()==Terrain.FOREST && Terrain.noise(91,x,z,14)<.48)return r<12?PODZOL:r<16?COARSE_DIRT:GRASS_BLOCK;
        return GRASS_BLOCK;
    }

    /** All writes are clipped to the owner chunk, even for canopies and buildings crossing its border. */
    static final class Painter {
        final Atlas map;
        final ChunkAccess chunk;
        final int x0,z0;
        final LevelChunkSection[] sections;
        Painter(ChunkAccess c,Atlas atlas){
            chunk=c;map=atlas;sections=c.getSections();x0=c.getPos().getMinBlockX();z0=c.getPos().getMinBlockZ();
        }
        boolean owns(int x,int z){return (x&~15)==x0&&(z&~15)==z0;}
        void put(int x,int y,int z,BlockState b){
            if(owns(x,z)&&y>=Terrain.LOW&&y<Terrain.LOW+Terrain.DEPTH)
                sections[(y-Terrain.LOW)>>4].setBlockState(x&15,y&15,z&15,b,false);
        }
        void put(int x,int y,int z,Block b){put(x,y,z,b.defaultBlockState());}
        private void pile(int x,int z,int low,int high,Block b){
            if(!owns(x,z))return;
            var state=b.defaultBlockState();
            int u=x&15,v=z&15;
            for(int y=low;y<=high;){
                int hi=Math.min(high,y|15);
                var section=sections[(y-Terrain.LOW)>>4];
                for(;y<=hi;y++)section.setBlockState(u,y&15,v,state,false);
            }
        }
        private void fill() {
            for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++){
                Column c=map.column(x,z);
                int h=c.bed();
                Block surface=skin(c,x,z);
                put(x,Terrain.LOW,z,BEDROCK);
                pile(x,z,Terrain.LOW+1,Math.min(-1,h-3),DEEPSLATE);
                pile(x,z,0,h-3,STONE);
                Block layer=h<=Terrain.SEA?GRAVEL:surface==SAND||surface==RED_SAND?SANDSTONE:
                    h>194||c.kind()==Terrain.HIGH&&Terrain.hash(map.seed,x/6,z/6)%5<3?STONE:DIRT;
                pile(x,z,h-2,h-1,layer);
                FerryPlan ford=map.ferry(c.site());
                int style=ford==null?0:ford.material(x,z);
                if(style!=FerryPlan.PLAIN){
                    put(x,h,z,FerryWorks.surface(ford,x,z,style));
                    for(int i=1;i<=FerryWorks.height(style);i++)put(x,h+i,z,FerryWorks.post(i));
                    if(c.flooded())put(x,c.floor(),z,WATER);
                    continue;
                }
                put(x,h,z,surface);
                if(h<Terrain.SEA)pile(x,z,h+1,Terrain.SEA,WATER);
                if(c.span())riverBridge(x,z,c);
                else if(h>Terrain.SEA&&c.road()>3)meadow(x,h,z,c,surface);
            }
        }
        private void riverBridge(int x,int z,Column c) {
            int mid=map.crossingX(Terrain.cellY(z));
            int dx=x-Terrain.blockX(mid),dz=z-Terrain.blockZ(Terrain.cellY(z));
            int height=Terrain.SEA+5;
            int bay=Math.floorMod(dx+8,16)-8;
            int arch=height-(Math.abs(bay)>=7?12:Math.abs(bay)>=6?4:Math.abs(bay)>=5?3:Math.abs(bay)>=4?2:1);
            pile(x,z,Math.max(c.bed()+1,arch),height-1,STONE_BRICKS);
            put(x,height,z,Terrain.hash(4,x,z)%8==0?ANDESITE:STONE_BRICKS);
            if(Math.abs(dz)==4){
                put(x,height+1,z,POLISHED_ANDESITE);
                if(bay==0&&Math.abs(dx)<63){
                    put(x,height+2,z,CHISELED_STONE_BRICKS);
                    put(x,height+3,z,LANTERN);
                }
            }
        }
        private void meadow(int x,int y,int z,Column c,Block surface){
            int r=Terrain.hash(map.seed+202,x,z)%151;
            if(c.site()>=0){
                var p=Realm.PLACES[c.site()];
                int dx=x-p.bx(),dz=z-p.bz();
                if(c.site()==HarbourPlan.SITE&&HarbourPlan.district(dx,dz))return;
                var crossing=map.ferry(c.site());
                if(crossing!=null&&crossing.apron(x,z))return;
                double radius=Math.hypot(dx,dz);
                // Keep all four approach lanes clear. Strips run along the gentler contour;
                // their ends turn with the slope. No levelling, water updates or ticking plants.
                int crop=surface==SNOW_BLOCK?0:map.crop(x,z,c);
                if(crop!=0){
                    if(crop>=4){
                        put(x,y,z,r<54?MOSSY_COBBLESTONE:COARSE_DIRT);
                        if(crop==5)put(x,y+1,z,HAY_BLOCK);
                    }else if(crop==3){
                        put(x,y,z,r<92?COARSE_DIRT:ROOTED_DIRT);
                    }else{
                        put(x,y,z,crop==2?PODZOL:PACKED_MUD);
                        if(r>=7)put(x,y+1,z,(crop==2?Husbandry.FLAX:Husbandry.BARLEY).get());
                    }
                    return;
                }
                if(radius<p.radius()+2){
                    if(p.town()&&Math.max(Math.abs(dx),Math.abs(dz))>=70&&Math.min(Math.abs(dx),Math.abs(dz))>=6&&
                        surface==GRASS_BLOCK&&r<19)put(x,y+1,z,r==0?POPPY:GRASS);
                    return;
                }
            }
            if(surface==GRASS_BLOCK||surface==PODZOL){
                if(r<24)put(x,y+1,z,c.kind()==Terrain.FOREST?FERN:GRASS);
                else if(r==27||r==28)put(x,y+1,z,r==27?POPPY:OXEYE_DAISY);
                else if(r==30&&y<185)put(x,y+1,z,DANDELION);
                else if(r==31&&y<145)put(x,y+1,z,CORNFLOWER);
            }else if(surface==SAND&&y>64&&r==34)put(x,y+1,z,DEAD_BUSH);
        }
        private void palm(int x,int base,int z,int h){
            int top=base+h;
            pile(x,z,base,top-1,JUNGLE_LOG);
            var leaf=JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
            put(x,top,z,leaf);
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                if(dx==0&&dz==0)continue;
                int reach=dx*dz==0?3:2;
                for(int i=1;i<=reach;i++){
                    int u=x+i*dx,v=z+i*dz,y=top-(i==reach?1:0);
                    if(!owns(u,v))continue;
                    if(sections[(y-Terrain.LOW)>>4].getBlockState(u&15,y&15,v&15).isAir())put(u,y,v,leaf);
                }
            }
        }
        // Jittered anchor cells guarantee that the same tree grows on both sides of a chunk border.
        private void forest(){
            for(int a=Math.floorDiv(x0-5,6);a<=Math.floorDiv(x0+20,6);a++)
                for(int b=Math.floorDiv(z0-5,6);b<=Math.floorDiv(z0+20,6);b++){
                    int rnd=Terrain.hash(map.seed+43,a,b),x=a*6+rnd%5,z=b*6+rnd/7%5;
                    Column c=map.column(x,z);
                    if(c.bed()<Terrain.SEA+3||c.bed()>215||c.road()<6||c.span()||c.kind()==Terrain.SAND)continue;
                    if(c.site()>=0) {
                        Realm.Place p=Realm.PLACES[c.site()];
                        if(Math.hypot(x-p.bx(),z-p.bz())<p.radius()+13)continue;
                        if(c.site()==HarbourPlan.SITE&&HarbourPlan.district(x-p.bx(),z-p.bz()))continue;
                        var ford=map.ferry(c.site());
                        if(ford!=null&&ford.treeless(x,z))continue;
                    }
                    int zone=Provinces.at(x,z),density=Provinces.density(zone,c.kind());
                    if(rnd/57%100>=density)continue;
                    boolean pine=Provinces.pine(zone,c.bed(),z,rnd);
                    boolean light=!pine&&rnd%11==4;
                    int h=Provinces.height(zone,pine,rnd);
                    int start=c.bed()+1;
                    if(zone==Provinces.DUNES&&!pine){
                        palm(x,start,z,h);
                        continue;
                    }
                    boolean bloom=Provinces.bloom(zone,pine,rnd);
                    Block leaves=pine?SPRUCE_LEAVES:bloom?CHERRY_LEAVES:light?BIRCH_LEAVES:
                        zone==Provinces.COPSE?DARK_OAK_LEAVES:zone==Provinces.COAST?AZALEA_LEAVES:OAK_LEAVES;
                    BlockState crown=leaves.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
                    for(int l=pine?3:h-3;l<=h+1;l++){
                        int radius=pine?Math.min(3,(h+2-l)/3+(l%2==0?1:0)):l>=h?2:3;
                        if(l==h+1)radius=pine?0:1;
                        for(int i=-radius;i<=radius;i++)for(int j=-radius;j<=radius;j++){
                            if(i*i+j*j>radius*radius+1||i==0&&j==0&&l<h-1)continue;
                            int u=x+i,v=z+j,y=start+l;
                            if(!owns(u,v))continue;
                            var sec=sections[(y-Terrain.LOW)>>4];
                            if(sec.getBlockState(u&15,y&15,v&15).isAir()){
                                put(u,y,v,crown);
                                if(zone==Provinces.FROST&&(l==h+1||l>=h-3&&i*i+j*j>=3))
                                    put(u,y+1,v,SNOW);
                            }
                        }
                    }
                    pile(x,z,start,start+h-2,pine?SPRUCE_LOG:bloom?CHERRY_LOG:light?BIRCH_LOG:OAK_LOG);
                }
        }
    }
}
