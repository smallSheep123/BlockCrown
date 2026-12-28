package cn.blockcrown;

import cn.blockcrown.sim.Smithy;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.UUID;

/** Preserve the original item identity, vanilla tags, shield breaking, attack
 * classes and animation selectors. Only issued weapons have a maker's stamp. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID)
public final class SmithSteel {
    private SmithSteel(){}
    private static final String MARK="blockcrown:forge";
    private static final UUID EDGE=UUID.fromString("1ce88c3b-c1e4-4fb6-b5f8-62030720c991");
    private static final UUID GRIP=UUID.fromString("19631748-45aa-4953-982b-0ee8b5171763");
    private static final UUID POINT=UUID.fromString("94c43c57-4a06-4bc6-9bc3-1ce926075a96");
    private static final Smithy.Weapon[] profiles=new Smithy.Weapon[Smithy.FORMS*3];
    static {
        for(int i=0;i<profiles.length;i++)profiles[i]=new Smithy.Weapon(i%Smithy.FORMS,i/Smithy.FORMS,0,-1);
    }
    public static ItemStack issue(Smithy.Weapon weapon){
        var stack=Armoury.weapon(weapon.type());
        stack.getOrCreateTag().putInt(MARK,1+weapon.form()+Smithy.FORMS*weapon.grade());
        stack.setHoverName(Component.literal(weapon.name()));
        return stack;
    }
    public static Smithy.Weapon read(ItemStack stack){
        var tag=stack.getTag();
        if(tag==null)return null;
        int stamp=tag.getInt(MARK);
        if(stamp<1||stamp>profiles.length)return null;
        Smithy.Weapon w=profiles[stamp-1];
        return stack.is(switch(w.type()){case 0->Items.IRON_SWORD;case 1->Items.IRON_AXE;default->Armoury.LANCE.get();})?w:null;
    }
    private static AttributeModifier extra(UUID id,String name,int amount){
        return new AttributeModifier(id,name,amount*.01,AttributeModifier.Operation.ADDITION);
    }
    @SubscribeEvent public static void attributes(ItemAttributeModifierEvent event){
        if(event.getSlotType()!=EquipmentSlot.MAINHAND)return;
        Smithy.Weapon w=read(event.getItemStack());
        if(w==null)return;
        event.addModifier(Attributes.ATTACK_DAMAGE,extra(EDGE,"Tempered edge",w.edge()));
        event.addModifier(Attributes.ATTACK_SPEED,extra(GRIP,"Weapon balance",w.tempo()));
        if(w.reach()>0&&ForgeMod.ENTITY_REACH.isPresent())
            event.addModifier(ForgeMod.ENTITY_REACH.get(),extra(POINT,"Extended haft",w.reach()));
    }
}
