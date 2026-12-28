package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Terrain;
import net.minecraft.world.entity.animal.horse.Variant;

import java.util.Objects;

import static net.minecraft.world.entity.animal.horse.Variant.*;

/** A company keeps its horses when the same riders appear on the road and on the field. */
final class HorseCoats {
    private HorseCoats(){}
    private static final Variant[] LEAD={WHITE,GRAY,BLACK,CREAMY};
    private static final Variant[] LINE={BROWN,CHESTNUT,DARK_BROWN,BLACK,CHESTNUT,DARK_BROWN,BROWN,GRAY};

    // null denotes the player's company. Seat zero belongs to the captain, ordinary riders start at one.
    static Variant forSeat(long seed,Campaign.Party company,int seat){
        int lord=company==null?-1:company.hero;
        int key=company!=null&&lord<0?Objects.hashCode(company.name):lord;
        // The two lords of each realm share standards, so give their horses contrasting coats.
        int stud=lord<0?key:lord/2;
        int first=Terrain.hash(seed,stud,0)%LEAD.length;
        Variant lead=LEAD[lord>=0&&lord%2==1?(first+2)%LEAD.length:first];
        if(seat==0)return lead;
        // Vary the order of bays and chestnuts without touching the campaign's random sequence.
        int start=Terrain.hash(seed,key,1);
        int offset=(start&1)==0?seat:-seat;
        Variant coat=LINE[Math.floorMod((start>>>1)+offset,LINE.length)];
        return coat==lead?CREAMY:coat;
    }
}
