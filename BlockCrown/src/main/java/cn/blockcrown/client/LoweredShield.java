package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.sim.Exchange;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The projection changes only between the item's own push and pop. No
 * RenderHandEvent translation can leak to the main hand, particles or HUD. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class LoweredShield {
    private LoweredShield(){}
    private static float previous,raised;
    private static long contactAt;
    private static int carrier=-1;
    private static boolean broken;
    static void clearContact(){carrier=-1;}
    static void contact(Minecraft mc,boolean breach){
        var player=mc.player;
        if(player==null||!player.level().dimension().location().equals(FieldNames.MARCHES)
            ||!player.getOffhandItem().is(Items.SHIELD))return;
        carrier=player.getId();
        contactAt=player.level().getGameTime();
        broken=breach;
    }
    static float impulse(Minecraft mc,float partial){
        if(carrier<0||mc.player==null||mc.player.getId()!=carrier)return 0;
        return Exchange.shield(mc.player.level().getGameTime()-contactAt+partial,broken);
    }
    static void tick(Minecraft mc){
        var p=mc.player;
        if(p==null||!p.level().dimension().location().equals(FieldNames.MARCHES)||!p.getOffhandItem().is(Items.SHIELD)){
            previous=raised=0;clearContact();return;
        }
        if(carrier>=0){
            long age=p.level().getGameTime()-contactAt;
            if(carrier!=p.getId()||age<0||age>=Exchange.BREAK_TIME)clearContact();
        }
        if(mc.isPaused()){previous=raised;return;}
        boolean up=p.isBlocking()||p.isUsingItem()&&p.getUsedItemHand()==InteractionHand.OFF_HAND;
        previous=raised;
        raised=up?Math.min(1,raised+1f/3):Math.max(0,raised-.25f);
    }
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        var key=new ModelResourceLocation(new ResourceLocation("minecraft","shield"),"inventory");
        event.getModels().computeIfPresent(key,(k,model)->new Choice(model));
    }
    private static final class Choice extends BakedModelWrapper<BakedModel>{
        private final ItemOverrides select;
        Choice(BakedModel base){
            super(base);
            select=new ItemOverrides(){
                private final BakedModel inactive=new Hold(base);
                private BakedModel current,other;
                @Override public BakedModel resolve(BakedModel root,ItemStack stack,ClientLevel level,LivingEntity person,int seed){
                    var model=base.getOverrides().resolve(base,stack,level,person,seed);
                    if(model==null||level==null||person==null||!level.dimension().location().equals(FieldNames.MARCHES)||
                        person!=Minecraft.getInstance().player||!person.getOffhandItem().is(Items.SHIELD)||
                        !ItemStack.isSameItemSameTags(person.getOffhandItem(),stack))return model;
                    if(model==base)return inactive;
                    if(current!=model){current=model;other=new Hold(model);}
                    return other;
                }
            };
        }
        @Override public ItemOverrides getOverrides(){return select;}
    }
    private static final class Hold extends BakedModelWrapper<BakedModel>{
        Hold(BakedModel base){super(base);}
        @Override public BakedModel applyTransform(ItemDisplayContext view,PoseStack pose,boolean left){
            if(view==ItemDisplayContext.FIRST_PERSON_LEFT_HAND||view==ItemDisplayContext.FIRST_PERSON_RIGHT_HAND){
                var mc=Minecraft.getInstance();
                if(mc.player!=null&&left==(mc.player.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT)){
                    float partial=mc.getFrameTime();
                    float t=previous+(raised-previous)*partial;
                    float down=1-t*t*(3-2*t),k=impulse(mc,partial);
                    float sign=left?-1:1;
                    pose.translate(sign*(.085*down+.017*k),-.184*down-(broken?.084:.021)*k,.041*k);
                    if(k!=0){
                        pose.mulPose(Axis.ZP.rotationDegrees(sign*(broken?12:5)*k));
                        pose.mulPose(Axis.XP.rotationDegrees((broken?9:4)*k));
                    }
                }
            }
            return super.applyTransform(view,pose,left);
        }
    }
}
