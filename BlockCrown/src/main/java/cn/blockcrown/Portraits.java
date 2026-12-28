package cn.blockcrown;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Travel props chosen for the range of movement of each pair of sleeves. */
final class Portraits {
    private Portraits(){}
    static Item keepsake(int id){
        return switch(id){
            case 0->Items.STRING;
            case 1->Items.LEAD;
            case 2->Items.BOW;
            case 3->Items.IRON_AXE;
            case 4->Items.RABBIT_HIDE;
            case 5->Items.WRITABLE_BOOK;
            case 6->Items.COMPASS;
            case 7->Items.SPYGLASS;
            default->Items.AIR;
        };
    }
}
