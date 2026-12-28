package cn.blockcrown;

import cn.blockcrown.sim.Wardrobe;
import cn.blockcrown.sim.Visage;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import java.util.*;
import java.util.function.Supplier;
import static net.minecraft.world.item.DyeColor.*;
import static net.minecraft.world.level.block.entity.BannerPatterns.*;

/** Individual, removable pieces. The same item stacks drive the portrait and the real player. */
public final class Armoury {
    private Armoury(){}
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,BlockCrown.ID);
    private static final List<List<RegistryObject<Piece>>> KIT=new ArrayList<>();
    public static final RegistryObject<Item> LANCE=ITEMS.register("lance",Lance::new);
    private static final RegistryObject<Piece> LINEN=ITEMS.register("kit_1_0",()->new Piece(1,0));
    private static final EquipmentSlot[] SLOTS={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.FEET,EquipmentSlot.LEGS};
    private static final ArmorItem.Type[] TYPES={ArmorItem.Type.HELMET,ArmorItem.Type.CHESTPLATE,ArmorItem.Type.BOOTS,ArmorItem.Type.LEGGINGS};
    private static final ArmorMaterials[][] BASE={
        {ArmorMaterials.LEATHER,ArmorMaterials.IRON,ArmorMaterials.IRON,ArmorMaterials.DIAMOND,ArmorMaterials.GOLD},
        {ArmorMaterials.LEATHER,ArmorMaterials.CHAIN,ArmorMaterials.IRON,ArmorMaterials.DIAMOND,ArmorMaterials.DIAMOND},
        {ArmorMaterials.LEATHER,ArmorMaterials.IRON,ArmorMaterials.DIAMOND},
        {ArmorMaterials.LEATHER,ArmorMaterials.CHAIN,ArmorMaterials.IRON}
    };
    static void bind(IEventBus bus){
        for(int i=0;i<SLOTS.length;i++){
            List<RegistryObject<Piece>> values=new ArrayList<>();
            for(int j=1;j<Wardrobe.PIECES[i].length;j++){
                final int slot=i,item=j;
                values.add(ITEMS.register("kit_"+i+"_"+j,()->new Piece(slot,item)));
            }
            KIT.add(List.copyOf(values));
        }
        ITEMS.register(bus);
    }
    private static final class Lance extends SwordItem {
        private static final UUID REACH=UUID.fromString("347e1dc1-c07a-4da3-a330-1b257441b604");
        Lance(){super(Tiers.IRON,4,-2.9f,new Properties());}
        // A couched point cannot do a sword's area sweep on the second rank.
        @Override public boolean canPerformAction(ItemStack stack,net.minecraftforge.common.ToolAction action){
            return action!=net.minecraftforge.common.ToolActions.SWORD_SWEEP&&super.canPerformAction(stack,action);
        }
        @Override public Multimap<Attribute,AttributeModifier> getAttributeModifiers(EquipmentSlot slot,ItemStack stack){
            if(slot!=EquipmentSlot.MAINHAND||!ForgeMod.ENTITY_REACH.isPresent())return super.getAttributeModifiers(slot,stack);
            return ImmutableMultimap.<Attribute,AttributeModifier>builder()
                    .putAll(super.getAttributeModifiers(slot,stack))
                    .put(ForgeMod.ENTITY_REACH.get(),new AttributeModifier(REACH,"Lance reach",1.6,AttributeModifier.Operation.ADDITION)).build();
        }
        @Override public Component getName(ItemStack s){return Component.literal("骑枪");}
    }
    // A tunic carries the insignia even when every armour slot is unequipped.
    private static final ArmorMaterial CLOTH=new ArmorMaterial(){
        @Override public int getDurabilityForType(ArmorItem.Type type){return 65;}
        @Override public int getDefenseForType(ArmorItem.Type type){return 0;}
        @Override public int getEnchantmentValue(){return 0;}
        @Override public net.minecraft.sounds.SoundEvent getEquipSound(){return net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER;}
        @Override public net.minecraft.world.item.crafting.Ingredient getRepairIngredient(){return net.minecraft.world.item.crafting.Ingredient.EMPTY;}
        @Override public String getName(){return "blockcrown:linen";}
        @Override public float getToughness(){return 0;}
        @Override public float getKnockbackResistance(){return 0;}
    };
    public static final class Piece extends ArmorItem {
        public final int slot,design;
        Piece(int slot,int design){
            super(design==0?CLOTH:BASE[slot][design-1],TYPES[slot],new Properties());
            this.slot=slot;this.design=design;
            if(getDefense()!=Wardrobe.DEFENCE[slot][design])throw new IllegalArgumentException("piece rating "+slot+"/"+design);
        }
        @Override public Component getName(ItemStack s){return Component.literal(Wardrobe.PIECES[slot][design]);}
        @Override public String getArmorTexture(ItemStack s,Entity user,EquipmentSlot pos,String type){
            return "blockcrown:textures/entity/blank.png";
        }
        @Override public boolean isFoil(ItemStack stack){return false;}
    }
    public static int get(LivingEntity e,int slot){
        return e.getItemBySlot(SLOTS[slot]).getItem() instanceof Piece p&&p.slot==slot?p.design:0;
    }
    // A visual change on the temporary field shirt. The outfit and its
    // attributes, item id and binding remain untouched until the original
    // inventory is restored. 2 also displays the seamstress's mending.
    private static final String FEAST="blockcrown:wedding";
    public static int ceremony(LivingEntity e){
        if(e.level().dimension()!=Battle.DIM)return 0;
        var shirt=e.getItemBySlot(EquipmentSlot.CHEST);
        if(!(shirt.getItem() instanceof Piece p)||p.slot!=1||!shirt.hasTag())return 0;
        int day=shirt.getTag().getByte(FEAST);
        return day==1||day==2?day:0;
    }
    static void ceremony(LivingEntity e,int mode){
        if(e.level().dimension()!=Battle.DIM||ceremony(e)==mode)return;
        var shirt=e.getItemBySlot(EquipmentSlot.CHEST);
        if(!(shirt.getItem() instanceof Piece p)||p.slot!=1)return;
        if(mode==0)shirt.removeTagKey(FEAST);
        else shirt.getOrCreateTag().putByte(FEAST,(byte)mode);
    }
    public static int colors(LivingEntity e){
        for(var slot:SLOTS){
            var stack=e.getItemBySlot(slot);
            if(stack.getItem() instanceof Piece)return stack.hasTag()?stack.getTag().getInt("colors"):cn.blockcrown.sim.Dominion.CROWN;
        }
        return -2;
    }
    public static int visage(LivingEntity e){
        if(e instanceof Soldier s)return s.visage();
        // Real players only wear the portrait during a visit or battle. The editor uses a local stand-in.
        if(e.getId()>=0&&e.level().dimension()!=Battle.DIM)return 0;
        for(var slot:SLOTS){
            var stack=e.getItemBySlot(slot);
            if(stack.getItem() instanceof Piece&&stack.hasTag()){
                int code=stack.getTag().getInt("visage");
                if(code!=0&&Visage.valid(code))return code;
            }
        }
        return 0;
    }
    public static void dress(LivingEntity target,Wardrobe gear){
        for(int i=0;i<SLOTS.length;i++){
            int id=gear.worn[i];
            ItemStack stack=ItemStack.EMPTY;
            if((id>0||i==1)&&Wardrobe.valid(i,id)){
                stack=new ItemStack(id==0?LINEN.get():KIT.get(i).get(id-1).get());
                stack.getOrCreateTag().putBoolean("Unbreakable",true);
                stack.getOrCreateTag().putInt("colors",gear.color);
                if(gear.visage!=0&&Visage.valid(gear.visage))stack.getOrCreateTag().putInt("visage",gear.visage);
                // During a field visit pieces are changed through the campaign, never lost on death.
                stack.enchant(Enchantments.BINDING_CURSE,1);
            }
            target.setItemSlot(SLOTS[i],stack);
        }
    }
    public static ItemStack weapon(int id){
        ItemStack stack=new ItemStack(switch(id){case 1->Items.IRON_AXE;case 2->LANCE.get();case 3->Items.BOW;default->Items.IRON_SWORD;});
        stack.getOrCreateTag().putBoolean("Unbreakable",true);
        if(id==3)stack.enchant(Enchantments.POWER_ARROWS,1);
        return stack;
    }

    // The same fields and charges as the town standards in Charter, simplified for a shield.
    private static final DyeColor[] FIELDS={RED,CYAN,GREEN,PURPLE,LIGHT_BLUE,BLUE,ORANGE,BROWN,YELLOW,BROWN};
    static ItemStack shield(int side){
        ItemStack stack=new ItemStack(Items.SHIELD);
        if(side<0||side>=FIELDS.length)return stack;
        BannerPattern.Builder b=new BannerPattern.Builder();
        // A layer in the field colour cuts away part of the preceding charge.
        switch(side){
            case 0 -> b.addPattern(STRIPE_CENTER,YELLOW).addPattern(HALF_HORIZONTAL,RED)
                    .addPattern(RHOMBUS_MIDDLE,YELLOW); // spearhead
            case 1 -> b.addPattern(CROSS,WHITE).addPattern(HALF_HORIZONTAL_MIRROR,CYAN)
                    .addPattern(STRIPE_CENTER,WHITE); // river forks
            case 2 -> b.addPattern(RHOMBUS_MIDDLE,WHITE).addPattern(TRIANGLE_BOTTOM,WHITE)
                    .addPattern(STRIPE_BOTTOM,GREEN).addPattern(STRIPE_CENTER,WHITE); // fir
            case 3 -> b.addPattern(CROSS,YELLOW).addPattern(SQUARE_TOP_LEFT,YELLOW)
                    .addPattern(SQUARE_TOP_RIGHT,YELLOW).addPattern(BORDER,PURPLE); // crossed hammers
            case 4 -> b.addPattern(CROSS,WHITE).addPattern(STRAIGHT_CROSS,WHITE)
                    .addPattern(BORDER,LIGHT_BLUE); // snow star
            case 5 -> b.addPattern(TRIANGLE_TOP,WHITE).addPattern(HALF_VERTICAL,BLUE)
                    .addPattern(STRIPE_CENTER,WHITE).addPattern(STRIPE_BOTTOM,WHITE); // sail and keel
            case 6 -> b.addPattern(CIRCLE_MIDDLE,BLACK).addPattern(STRIPE_BOTTOM,BLACK); // sun on the horizon
            case 7 -> b.addPattern(CROSS,ORANGE).addPattern(HALF_HORIZONTAL_MIRROR,BROWN)
                    .addPattern(RHOMBUS_MIDDLE,ORANGE).addPattern(TRIANGLES_TOP,ORANGE); // antlers
            case 8 -> b.addPattern(STRIPE_SMALL,BROWN).addPattern(STRIPE_MIDDLE,RED)
                    .addPattern(BORDER,YELLOW); // tied sheaf
            case 9 -> b.addPattern(HALF_HORIZONTAL_MIRROR,YELLOW).addPattern(TRIANGLES_BOTTOM,YELLOW)
                    .addPattern(TRIANGLE_BOTTOM,BROWN).addPattern(STRIPE_DOWNLEFT,BLACK)
                    .addPattern(BORDER,BROWN); // breached amber gate
        }
        CompoundTag banner=new CompoundTag();
        banner.putInt("Base",FIELDS[side].getId());
        banner.put("Patterns",b.toListTag());
        BlockItem.setBlockEntityData(stack,BlockEntityType.BANNER,banner);
        return stack;
    }
}
