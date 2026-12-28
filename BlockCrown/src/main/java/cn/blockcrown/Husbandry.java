package cn.blockcrown;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Decorative, non-ticking stands of grain. Market yields are accounted for in the ledger. */
final class Husbandry {
    static final DeferredRegister<Block> FIELDS=DeferredRegister.create(ForgeRegistries.BLOCKS,BlockCrown.ID);
    static final RegistryObject<Block> BARLEY=FIELDS.register("barley",()->crop(MapColor.COLOR_YELLOW));
    static final RegistryObject<Block> FLAX=FIELDS.register("flax",()->crop(MapColor.PLANT));
    private static Block crop(MapColor color){
        return new Block(BlockBehaviour.Properties.of().mapColor(color).noCollission().noOcclusion()
                .instabreak().sound(SoundType.CROP).noLootTable());
    }
    private Husbandry(){}
}
