package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * One image per realm, cut on the loom at model bake time. The server's wool,
 * including its ordinary back-up heraldry, remains the entire physical flag.
 */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class LoomStandards {
    private static final int SIDES=cn.blockcrown.sim.Dominion.AMBER+1,WIDTH=5,HEIGHT=12,TOP=18,TAIL=7;
    private static final ModelProperty<Panel> PANEL=new ModelProperty<>();
    private static final Direction[] GATES={Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST};
    private LoomStandards(){}

    // offset is signed in world coordinates. Standard.dx alone would mirror
    // one of each pair of banners because it measures distance from the arch.
    private record Stripe(int base,int offset,int shift,boolean alongX){}
    private static final class Survey {
        final long seed;
        final Long2ObjectOpenHashMap<Stripe> columns=new Long2ObjectOpenHashMap<>(640);
        final Long2IntOpenHashMap sections=new Long2IntOpenHashMap();
        Survey(long seed){
            this.seed=seed;
            var map=Terrain.atlas(seed);
            int shift=0;
            // Keep this in step with Citadel.heraldry and Horizon.colors.
            // The four gates can stand on four different terraces.
            for(var town:Realm.PLACES)if(town.town()){
                for(Direction gate:GATES){
                    int u=gate.getStepX(),v=gate.getStepZ();
                    int x=town.bx()+Realm.WALL*u,z=town.bz()+Realm.WALL*v;
                    int base=map.column(x,z).bed()+1;
                    for(int sign:new int[]{-1,1})for(int k=-2;k<=2;k++){
                        int offset=sign*k;
                        int bx=x+7*u+(10*sign+offset)*Math.abs(v);
                        int bz=z+7*v+(10*sign+offset)*Math.abs(u);
                        columns.put(ChunkPos.asLong(bx,bz),new Stripe(base,offset,shift,v!=0));
                        for(int sy=(base+TAIL+Math.abs(k))>>4;sy<=((base+TOP)>>4);sy++)
                            sections.put(SectionPos.asLong(bx>>4,sy,bz>>4),shift);
                    }
                }
                shift+=4;
            }
        }
    }
    private record Snapshot(Survey survey,long colors){
        int index(BlockPos pos){
            Stripe strip=survey.columns.get(ChunkPos.asLong(pos.getX(),pos.getZ()));
            if(strip==null)return -1;
            int h=pos.getY()-strip.base;
            if(h<TAIL+Math.abs(strip.offset)||h>TOP)return -1;
            int side=(int)((colors>>>strip.shift)&15)-1;
            return side<0||side>=SIDES?-1:slot(side,TOP-h,strip.offset,strip.alongX);
        }
    }
    // Only this immutable reference crosses the chunk compiler boundary. An
    // Embeddium WorldSlice is not a Level and can expose just one border block.
    private static volatile Snapshot active;
    private static Snapshot pending;
    private static ClientLevel marches;

    static void colors(long seed,long colors){
        Snapshot old=pending;
        if(old!=null&&old.colors==colors&&old.survey.seed==seed)return;
        Survey survey=old!=null&&old.survey.seed==seed?old.survey:new Survey(seed);
        pending=new Snapshot(survey,colors);
        if(marches==null)return;
        active=pending;
        // A change of ruler can leave the old trim block unchanged. Rebuild
        // every affected section once, including the far side of a Y seam.
        Minecraft mc=Minecraft.getInstance();
        if(mc.level!=marches)return;
        long changed=old==null||old.survey!=survey?-1L:old.colors^colors;
        for(var pair:survey.sections.long2IntEntrySet()){
            if(((changed>>>pair.getIntValue())&15)==0)continue;
            long section=pair.getLongKey();
            int x=SectionPos.x(section),z=SectionPos.z(section);
            if(marches.hasChunk(x,z))mc.levelRenderer.setSectionDirty(x,SectionPos.y(section),z);
        }
    }
    @SubscribeEvent public static void enter(LevelEvent.Load event){
        if(!(event.getLevel() instanceof ClientLevel next))return;
        marches=next.dimension().location().equals(FieldNames.MARCHES)?next:null;
        active=marches==null?null:pending;
    }
    @SubscribeEvent public static void leave(LevelEvent.Unload event){
        if(event.getLevel() instanceof ClientLevel old&&old==marches){
            active=null;
            marches=null;
        }
    }
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event){
        active=null;
        pending=null;
        marches=null;
    }

    private static int slot(int side,int row,int offset,boolean alongX){
        return ((side*HEIGHT+row)*WIDTH+offset+2)*2+(alongX?0:1);
    }
    private static final class Panel {
        final Direction first,second;
        final List<BakedQuad> front,back;
        final ModelData data;
        Panel(BakedQuad a,BakedQuad b){
            first=a.getDirection();second=b.getDirection();
            front=List.of(a);back=List.of(b);
            data=ModelData.builder().with(PANEL,this).build();
        }
    }
    private static final class Cloth extends BakedModelWrapper<BakedModel> {
        private final Panel[] panels;
        Cloth(BakedModel original,Panel[] panels){
            super(original);
            this.panels=panels;
        }
        @Override public ModelData getModelData(BlockAndTintGetter view,BlockPos pos,BlockState state,ModelData existing){
            ModelData data=super.getModelData(view,pos,state,existing);
            Snapshot sites=active;
            if(sites==null||view.getHeight()!=Terrain.DEPTH||view.getMinBuildHeight()!=Terrain.LOW)return data;
            int index=sites.index(pos);
            if(index<0)return data;
            Panel p=panels[index];
            if(p==null)return data;
            return data==ModelData.EMPTY?p.data:data.derive().with(PANEL,p).build();
        }
        @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random,ModelData data,RenderType type){
            if(face!=null&&state!=null&&(type==null||type==RenderType.solid())){
                Panel p=data.get(PANEL);
                if(p!=null){
                    if(face==p.first)return p.front;
                    if(face==p.second)return p.back;
                }
            }
            return super.getQuads(state,face,random,data,type);
        }
    }

    @Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Models {
        private static ResourceLocation gate(int side){return BlockCrown.id("block/gate_"+side);}

        @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event){
            for(int side=0;side<SIDES;side++)event.register(gate(side));
        }
        @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
            // Use only this reload's models. The currently displayed atlas can
            // still be the previous one while the new models are baking.
            var models=event.getModels();
            Panel[] panels=new Panel[SIDES*WIDTH*HEIGHT*2];
            boolean any=false;
            for(int side=0;side<SIDES;side++){
                BakedModel cube=models.get(gate(side));
                if(cube!=null&&bakeSide(cube,side,panels))any=true;
            }
            if(!any)return;
            // Charter.FIELD plus its two additional trim colours. Never wrap
            // inventory models, uncoloured awnings or arbitrary block tags.
            for(Block wool:new Block[]{Blocks.RED_WOOL,Blocks.CYAN_WOOL,Blocks.GREEN_WOOL,
                Blocks.PURPLE_WOOL,Blocks.LIGHT_BLUE_WOOL,Blocks.BLUE_WOOL,Blocks.ORANGE_WOOL,
                Blocks.BROWN_WOOL,Blocks.YELLOW_WOOL,Blocks.WHITE_WOOL,Blocks.BLACK_WOOL}){
                var id=BlockModelShaper.stateToModelLocation(wool.defaultBlockState());
                models.computeIfPresent(id,(key,model)->new Cloth(model,panels));
            }
        }

        private static boolean bakeSide(BakedModel cube,int side,Panel[] panels){
            var faces=new BakedQuad[Direction.values().length];
            RandomSource random=RandomSource.create(1L);
            for(Direction face:GATES){
                var quads=cube.getQuads(null,face,random,ModelData.EMPTY,null);
                if(quads.size()!=1)return false;
                BakedQuad q=quads.get(0);
                var sheet=q.getSprite().contents();
                // Invalid or missing artwork leaves this realm on normal wool.
                if(!sheet.name().equals(gate(side))||sheet.width()%WIDTH!=0||
                    sheet.height()*WIDTH!=sheet.width()*HEIGHT||q.getDirection()!=face||
                    q.getVertices().length!=4*IQuadTransformer.STRIDE)return false;
                faces[face.ordinal()]=q;
            }
            for(int offset=-2;offset<=2;offset++)for(int row=0;row<=TOP-TAIL-Math.abs(offset);row++){
                for(boolean alongX:new boolean[]{true,false}){
                    Direction a=alongX?Direction.NORTH:Direction.EAST,b=a.getOpposite();
                    panels[slot(side,row,offset,alongX)]=new Panel(
                        cut(faces[a.ordinal()],row,offset),cut(faces[b.ordinal()],row,offset));
                }
            }
            return true;
        }
        private static BakedQuad cut(BakedQuad face,int row,int offset){
            Direction direction=face.getDirection();
            TextureAtlasSprite sprite=face.getSprite();
            // Screen right points towards negative X on the north face,
            // negative Z on the east face, and the reverse on the other two.
            boolean reverse=direction==Direction.NORTH||direction==Direction.EAST;
            int axis=direction.getAxis()==Direction.Axis.Z?0:2;
            int column=2+(reverse?-offset:offset);
            int[] vertices=face.getVertices().clone();
            for(int i=0;i<vertices.length;i+=IQuadTransformer.STRIDE){
                int base=i+IQuadTransformer.POSITION,uv=i+IQuadTransformer.UV0;
                float across=Float.intBitsToFloat(vertices[base+axis]);
                float y=Float.intBitsToFloat(vertices[base+1]);
                float u=(column+(reverse?1-across:across))/WIDTH,v=(row+1-y)/HEIGHT;
                // Contract the whole sheet just once. Internal edges of
                // adjacent blocks must land on exactly the same texel border.
                float shrink=sprite.uvShrinkRatio();
                vertices[uv]=Float.floatToRawIntBits(sprite.getU(16*(u+(.5f-u)*shrink)));
                vertices[uv+1]=Float.floatToRawIntBits(sprite.getV(16*(v+(.5f-v)*shrink)));
            }
            return new BakedQuad(vertices,face.getTintIndex(),direction,sprite,face.isShade(),face.hasAmbientOcclusion());
        }
    }
}
