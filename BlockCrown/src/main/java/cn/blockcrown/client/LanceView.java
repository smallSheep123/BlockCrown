package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.SmithSteel;
import cn.blockcrown.sim.Smithy;
import net.minecraft.resources.ResourceLocation;
import cn.blockcrown.Net;
import cn.blockcrown.sim.Motion;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Rotate the actual shaft about its grip. Only the lance's hand transforms
 * change; the player skin, armour, third-party arm poses and GUI stay native. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class LanceView {
    private LanceView(){}
    private static float from,to,at;
    private static float lower(float now){
        return Mth.lerp(Motion.curve((now-at)/3f),from,to);
    }
    static void clear(){from=to=at=0;}
    static void field(Net.Field note){
        var mc=Minecraft.getInstance();
        if(note.mode()!=Net.Field.FIELD||note.gauge()<0||mc.player==null){clear();return;}
        float next=note.gauge()*.01f;
        if(next==to)return;
        float now=mc.player.tickCount+mc.getFrameTime();
        from=lower(now);to=next;at=now;
    }
    private static ResourceLocation model(int i){return BlockCrown.id("item/workshop/steel_"+i);}
    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event){
        for(int i=0;i<Smithy.FORMS;i++)event.register(model(i));
    }
    @SubscribeEvent public static void bake(ModelEvent.ModifyBakingResult event){
        var models=event.getModels();
        for(int type=0;type<3;type++){
            boolean lance=type==2;
            var item=lance?BlockCrown.id("lance"):new ResourceLocation("minecraft",type==1?"iron_axe":"iron_sword");
            var key=new ModelResourceLocation(item,"inventory");
            BakedModel[][] steel=new BakedModel[8][];
            for(int i=0;i<8;i++){
                var form=models.get(model(type*8+i));
                if(form!=null)steel[i]=angles(form,lance);
            }
            models.computeIfPresent(key,(k,base)->new ItemModel(base,steel,lance));
        }
    }
    private static BakedModel[] angles(BakedModel base,boolean lance){
        BakedModel[] choices=new BakedModel[lance?73:1];
        choices[0]=base;
        for(int i=1;i<choices.length;i++)choices[i]=new Tilt(base,i);
        return choices;
    }
    /** The overrides resolver has the holder. Select a cached angle here,
     * without stashing an entity on a shared model or changing the ItemStack. */
    private static final class ItemModel extends BakedModelWrapper<BakedModel>{
        private final ItemOverrides poses;
        ItemModel(BakedModel base,BakedModel[][] steel,boolean lance){
            super(base);
            BakedModel[] plain=angles(base,lance);
            poses=new ItemOverrides(){
                @Override public BakedModel resolve(BakedModel root,ItemStack stack,ClientLevel level,LivingEntity holder,int seed){
                    var w=SmithSteel.read(stack);
                    BakedModel[] angles=w==null?null:steel[w.form()&7];
                    if(angles==null){
                        BakedModel normal=base.getOverrides().resolve(base,stack,level,holder,seed);
                        if(normal!=base)return normal;
                        angles=plain;
                    }
                    if(!lance||holder==null||!(holder.getVehicle() instanceof Horse))return angles[0];
                    var mc=Minecraft.getInstance();
                    float now=holder.tickCount+mc.getFrameTime(),angle=0;
                    if(holder==mc.player&&level!=null&&level.dimension().location().equals(FieldNames.MARCHES)){
                        angle=72f*lower(now);
                    }
                    // SoldierRenderer now levels the shaft about its hand, on foot and mounted.
                    return angles[Mth.clamp(Math.round(angle),0,angles.length-1)];
                }
            };
        }
        @Override public ItemOverrides getOverrides(){return poses;}
    }
    private static final class Tilt extends BakedModelWrapper<BakedModel>{
        private final int pitch;
        Tilt(BakedModel base,int degrees){super(base);pitch=degrees;}
        @Override public BakedModel applyTransform(ItemDisplayContext view,PoseStack pose,boolean left){
            BakedModel drawn=super.applyTransform(view,pose,left);
            switch(view){
                case THIRD_PERSON_LEFT_HAND,THIRD_PERSON_RIGHT_HAND->pose.mulPose(Axis.XP.rotationDegrees(-pitch));
                case FIRST_PERSON_LEFT_HAND,FIRST_PERSON_RIGHT_HAND->pose.mulPose(Axis.XP.rotationDegrees(-pitch*.44f));
                default->{}
            }
            return drawn;
        }
    }
}
