package cn.blockcrown;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;

@Mod(BlockCrown.ID)
public final class BlockCrown {
    public static final String ID = "blockcrown";
    public static ResourceLocation id(String path) { return new ResourceLocation(ID, path); }
    private static final DeferredRegister<EntityType<?>> TYPES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR,ID);
    public static final RegistryObject<EntityType<Soldier>> SOLDIER = TYPES.register("soldier",
        () -> EntityType.Builder.of(Soldier::new, MobCategory.MISC).sized(.6f, 1.85f)
                    .clientTrackingRange(10).updateInterval(2).noSave().build(ID + ":soldier"));

    public static final RegistryObject<EntityType<SiegeCart>> RAM=TYPES.register("ram",
        ()->EntityType.Builder.of(SiegeCart::new,MobCategory.MISC).sized(3.18f,3.04f)
            .clientTrackingRange(10).updateInterval(2).noSave().build(ID+":ram"));
    public static final RegistryObject<EntityType<NavalShip>> SHIP=TYPES.register("ship",
        ()->EntityType.Builder.of(NavalShip::new,MobCategory.MISC).sized(5.8f,2.2f)
            .clientTrackingRange(12).updateInterval(1).noSave().build(ID+":ship"));
    public BlockCrown() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        TYPES.register(bus);
        Armoury.bind(bus);
        Husbandry.FIELDS.register(bus);
        GENERATORS.register("marches",()->MarchGenerator.CODEC);
        GENERATORS.register(bus);
        bus.addListener(this::attributes);
        Net.register();
    }

    private void attributes(EntityAttributeCreationEvent event) {
        event.put(SOLDIER.get(), Soldier.stats().build());
    }
}
