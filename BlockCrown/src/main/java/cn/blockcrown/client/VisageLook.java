package cn.blockcrown.client;

import cn.blockcrown.Armoury;
import cn.blockcrown.BlockCrown;
import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Motion;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import static cn.blockcrown.client.VisagePaint.*;

/** Render-thread wardrobe. No replacement of the skin manager, account or player profile. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class VisageLook {
    private VisageLook(){}
    private static final int MAX_SKINS=192;
    private static long frame;
    private static int pinned;
    private static final class Slot {
        final ResourceLocation path;
        final DynamicTexture texture;
        long frame=-1;
        Slot(ResourceLocation path,DynamicTexture texture){this.path=path;this.texture=texture;}
    }
    // The render type cache is keyed by ResourceLocation. Reuse a fixed set of
    // paths as well as pixel buffers, even after thousands of editor changes.
    private static final Long2ObjectLinkedOpenHashMap<Slot> CACHE=new Long2ObjectLinkedOpenHashMap<>(MAX_SKINS);
    // The family has no face_N.png in the 32-entry static skin collection. Keep
    // at most eight neutral skins as stable GUI icons and overflow fallbacks.
    private static final ResourceLocation[] HOUSE=new ResourceLocation[Soldier.HOUSE_COUNT];
    private static final IdentityHashMap<PlayerModel<?>,Mask> MASKS=new IdentityHashMap<>();
    private static final ModelPart[] ARMS=new ModelPart[4];
    private static Soldier preview;
    private static int expression;
    static void previewPose(Soldier sitter,int pose){
        if(sitter==null||sitter.getId()!=-16017&&!ConversationActor.isPortrait(sitter))return;
        expression=pose>=REST&&pose<=LOW_VOWEL?pose:REST;
        preview=expression==0?null:sitter;
    }

    private static void fill(NativeImage image,int code,int pose){
        int[] pixels=code<0?VisagePaint.paintNamed(-1-code,pose):VisagePaint.paint(code,pose);
        for(int y=0,i=0;y<SIZE;y++)for(int x=0;x<SIZE;x++,i++){
            int c=pixels[i];
            image.setPixelRGBA(x,y,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));
        }
    }
    static ResourceLocation texture(int code){return texture(code,REST,null);}
    static ResourceLocation householdStill(int face){
        int slot=face-Soldier.HOUSE_FACE;
        ResourceLocation path=HOUSE[slot];
        if(path==null){
            path=BlockCrown.id("dynamic/household/"+slot);
            NativeImage pixels=new NativeImage(SIZE,SIZE,false);
            fill(pixels,-1-face,REST);
            Minecraft.getInstance().getTextureManager().register(path,new DynamicTexture(pixels));
            HOUSE[slot]=path;
        }
        return path;
    }
    private static ResourceLocation texture(int code,int pose,LivingEntity subject){
        if(pose==REST&&code<0&&Soldier.isHousehold(-1-code))return householdStill(-1-code);
        long key=VisagePaint.cacheKey(code,pose);
        Slot entry=CACHE.getAndMoveToFirst(key);
        if(entry==null){
            // A submitted draw may remain in a shader's deferred batch. Never
            // replace its pixels this frame. Leave four slots for the hero/UI.
            if(pinned>=MAX_SKINS-4&&subject instanceof Soldier s&&s.getId()>=0)
                return SoldierRenderer.still(s.face());
            if(CACHE.size()==MAX_SKINS){
                if(CACHE.get(CACHE.lastLongKey()).frame==frame){
                    if(subject instanceof AbstractClientPlayer p)return p.getSkinTextureLocation();
                    return SoldierRenderer.still(subject instanceof Soldier s?s.face():0);
                }
                entry=CACHE.removeLast();
                fill(entry.texture.getPixels(),code,pose);
                entry.texture.upload();
            }else{
                ResourceLocation path=BlockCrown.id("dynamic/visage/"+CACHE.size());
                NativeImage image=new NativeImage(SIZE,SIZE,false);
                fill(image,code,pose);
                DynamicTexture texture=new DynamicTexture(image);
                Minecraft.getInstance().getTextureManager().register(path,texture);
                entry=new Slot(path,texture);
            }
            CACHE.putAndMoveToFirst(key,entry);
        }
        if(entry.frame!=frame){entry.frame=frame;pinned++;}
        return entry.path;
    }
    static ResourceLocation skin(LivingEntity person,int code){
        return texture(code,pose(person,code,true),person);
    }
    static ResourceLocation epicSkin(AbstractClientPlayer player,int code){
        // A non-combat emote has already been routed to vanilla. Never give a
        // combat stance a second, unrelated motion source.
        return texture(code,pose(player,code,false),player);
    }
    private static int parting(int face){
        return switch(face){
            case 10,15,22,27,29,31->GRIN;
            case 8,11,13,16,19,20,25,26,28->REST;
            case 14,17->CONCERN;
            case 21->QUESTION;
            default->SMILE;
        };
    }
    private static int pose(LivingEntity person,int code,boolean emotes){
        if(person.getId()<0)return person==preview?expression:REST;
        if(person.hurtTime>0||person.deathTime>0)return HURT;
        if(person.isUsingItem()&&person.getUseItem().isEdible())
            return (person.getTicksUsingItem()%8)<3?VOWEL:REST;
        if(person instanceof Soldier s){
            int motion=s.gesture();
            int elapsed=(int)s.gestureTime(s.tickCount),duration=Motion.duration(motion);
            if(s.isAggressive()&&(s.shieldImpactAge()==1||s.shieldImpactAge()==2))return BLINK;
            if(elapsed<duration&&(motion==Motion.RECOIL||motion==Motion.STAGGER&&elapsed<8))return HURT;
            if(elapsed<duration&&motion==Motion.SHELTER)return SAD;
            int lip=FieldReply.lip(s);
            if(lip>=0&&!s.isAggressive())return lip;
            if(elapsed<duration){
                if(motion==Motion.COMFORT||motion==Motion.PONDER){
                    // Listen, answer, then settle. The listener does not shed
                    // the player's tears or smile at the end of a sad reply.
                    if(elapsed==5||elapsed==6)return BLINK;
                    boolean quiet=motion==Motion.COMFORT;
                    boolean answer=elapsed>=10&&elapsed<duration-8&&(elapsed-10)%11<6;
                    return quiet?(answer?SOFT_REPLY:CONCERN):(answer?ASK:QUESTION);
                }
                // The delegate also strikes the table between spoken
                // replies. The live line above already supplies its lips.
                if(motion==Motion.CRAFT&&s.envoyPosture()==1)return CONCERN;
                if(motion==Motion.CRAFT&&s.seated()&&s.occupation()==5)
                    return elapsed<4||elapsed>=duration-5?CONCERN:elapsed%6<3?VOWEL:SPEAK;
                if(motion==Motion.WAVE||motion==Motion.GREET||motion==Motion.SIGNAL){
                    // A direct reply already supplied a mouth above. A silent
                    // salute still has the speaker's own nod and expression.
                    if(motion==Motion.WAVE&&s.houseId()>=0&&!s.voicedGesture()){
                        if(elapsed==5||elapsed==6)return BLINK;
                        return s.houseId()==1||s.houseId()==5||s.houseId()==7?SMILE:REST;
                    }
                    if(motion!=Motion.SIGNAL&&!s.voicedGesture()){
                        if(elapsed==5||elapsed==6)return BLINK;
                        int expression=elapsed>=duration-12?parting(s.face()):REST;
                        return expression==GRIN?SMILE:expression;
                    }
                    if(motion==Motion.SIGNAL&&elapsed<4)return SURPRISE;
                    if(motion==Motion.SIGNAL&&elapsed>=duration-7)return FIGHT;
                    if(motion!=Motion.SIGNAL&&elapsed>=duration-12)return parting(s.face());
                    return switch((elapsed+(motion==Motion.SIGNAL?0:s.face()*5))%12){
                        case 0,1,2,8,9 -> SPEAK;
                        case 3,4,5 -> VOWEL;
                        default -> REST;
                    };
                }
                if(BattlePose.combat(motion)||motion==Motion.DRILL)return FIGHT;
            }
            if(s.isAggressive())return FIGHT;
        }
        if(person.swinging||person.isUsingItem()||person.isBlocking())return FIGHT;
        if(emotes&&person instanceof AbstractClientPlayer&&ClientEvents.travelling()){
            int p=EmoteBridge.pose(person);
            if(p>REST&&p<=SMILE)return p;
        }
        int hash=person.getId()*0x9e3779b9+code*0x27d4eb2d;
        hash^=hash>>>16;
        int period=90+(hash&0xffff)%61;
        int age=person.tickCount+(hash>>>16);
        return age%period<3&&!person.isSprinting()&&
            Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(person)<24*24?BLINK:REST;
    }

    // Hide only the vanilla skin pass. Visibility and the joint transforms
    // remain intact for armour, held items, capes and the player's animation.
    // Restore exactly the skipDraw bits observed before this render.
    private static final class Mask {
        final ModelPart[] parts;
        LivingEntity wearer;
        int saved,code;
        Mask(PlayerModel<?> m){
            parts=new ModelPart[]{m.head,m.hat,m.body,m.jacket,m.leftArm,m.leftSleeve,m.rightArm,m.rightSleeve,
                m.leftLeg,m.leftPants,m.rightLeg,m.rightPants};
        }
        void hide(LivingEntity entity,int value){
            wearer=entity;code=value;saved=0;
            for(int k=0;k<parts.length;k++){
                if(parts[k].skipDraw)saved|=1<<k;
                parts[k].skipDraw=true;
            }
        }
        void restore(){
            if(wearer==null)return;
            for(int k=0;k<parts.length;k++)parts[k].skipDraw=(saved&(1<<k))!=0;
            wearer=null;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void before(RenderLivingEvent.Pre<?,?> event){
        if(!(event.getEntity() instanceof AbstractClientPlayer player)||
            !(event.getRenderer() instanceof PlayerRenderer renderer))return;
        var model=renderer.getModel();
        Mask mask=MASKS.get(model);
        if(mask!=null)mask.restore();
        if(player.isInvisible()||player.isSpectator()||player.isBaby())return;
        int code=Armoury.visage(player);
        if(code==0)return;
        if(mask==null){mask=new Mask(model);MASKS.put(model,mask);}
        mask.hide(player,code);
    }

    static void playerSkin(LivingEntity player,PlayerModel<?> model,PoseStack pose,MultiBufferSource src,int light){
        Mask mask=MASKS.get(model);
        if(mask==null||mask.wearer!=player)return;
        mask.restore();
        var skin=src.getBuffer(RenderType.entityCutoutNoCull(skin(player,mask.code)));
        model.renderToBuffer(pose,skin,light,LivingEntityRenderer.getOverlayCoords(player,0),1,1,1,1);
    }
    @SubscribeEvent public static void after(RenderPlayerEvent.Post event){
        Mask mask=MASKS.get(event.getRenderer().getModel());
        if(mask!=null&&mask.wearer==event.getEntity())mask.restore();
        EpicArmour.finished(event.getEntity());
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event){
        if(event.phase==TickEvent.Phase.START){frame++;pinned=0;return;}
        // A third party may have cancelled the render after the pre event.
        for(Mask mask:MASKS.values())mask.restore();
        EpicArmour.finished(null);
    }

    // Recreate only the stock posed arm, never the held item or camera swing.
    static void hand(RenderArmEvent event,int code){
        var player=event.getPlayer();
        boolean right=event.getArm()==HumanoidArm.RIGHT,slim="slim".equals(player.getModelName());
        int index=(slim?2:0)+(right?1:0);
        ModelPart arm=ARMS[index];
        if(arm==null){
            var root=LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE,slim),64,64).bakeRoot();
            arm=root.getChild(right?"right_arm":"left_arm");
            arm.zRot=right?.1f:-.1f;
            ARMS[index]=arm;
        }
        var vertex=event.getMultiBufferSource().getBuffer(RenderType.entityCutoutNoCull(texture(code)));
        arm.render(event.getPoseStack(),vertex,event.getPackedLight(),OverlayTexture.NO_OVERLAY);
        event.setCanceled(true);
    }

    @Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Reload {
        @SubscribeEvent public static void layers(net.minecraftforge.client.event.EntityRenderersEvent.AddLayers event){
            release();
        }
    }
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event){release();}
    private static void release(){
        preview=null;
        pinned=0;
        for(Mask mask:MASKS.values())mask.restore();
        MASKS.clear();
        EpicArmour.finished(null);
        var manager=Minecraft.getInstance().getTextureManager();
        for(int i=0;i<HOUSE.length;i++)if(HOUSE[i]!=null){
            manager.release(HOUSE[i]);
            HOUSE[i]=null;
        }
        for(var slot:CACHE.values())manager.release(slot.path);
        CACHE.clear();
    }
}
