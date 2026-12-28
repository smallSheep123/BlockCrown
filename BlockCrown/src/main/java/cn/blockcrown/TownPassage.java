package cn.blockcrown;

import cn.blockcrown.sim.Blockade;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Walks share the physical gate but never acquire the assault objective.
 * Existing visitors can leave in any direction before the doors close. */
final class TownPassage {
    private final Campaign campaign;
    private final FieldGround ground;
    private final ServerPlayer hero;
    private GateShutters shutters;
    private boolean leaving;
    TownPassage(Campaign campaign,FieldGround ground,ServerPlayer hero){
        this.campaign=campaign;this.ground=ground;this.hero=hero;
    }
    Vec3 entry(int x,int z){
        int id=Realm.near(x,z);
        if(Blockade.barred(campaign,id)&&Blockade.radius(x,z,id)<Realm.WALL+6){
            var road=approach(id,x,z);
            if(road!=null)return road;
        }
        return ground.required(x,z);
    }
    private Vec3 approach(int site,int x,int z){
        var town=Realm.PLACES[site];
        int side=Blockade.side(x-town.bx(),z-town.bz());
        for(int i=0;i<4;i++){
            int s=(side+i)&3;
            int a=town.bx()+(Realm.WALL+11)*Blockade.dx(s);
            int b=town.bz()+(Realm.WALL+11)*Blockade.dz(s);
            var place=ground.nearest(a,b,4,false);
            if(place!=null)return place;
        }
        // An old world may no longer have the projected road. Do not
        // manufacture a platform, destroy blocks or trap an arriving visitor.
        return null;
    }
    void refresh(int id){
        if(shutters!=null&&(shutters.site!=id||!Blockade.barred(campaign,id)))clear();
        if(shutters==null){
            if(!Blockade.barred(campaign,id))return;
            shutters=new GateShutters(ground,hero,id,campaign.sites.get(id).wall);
            leaving=radius()<=Realm.WALL+4;
        }
        if(leaving&&radius()>Realm.WALL+5)leaving=false;
        if(!leaving)shutters.close(false);
    }
    private int radius(){return Blockade.radius(hero.getBlockX(),hero.getBlockZ(),shutters.site);}
    /** A horse, wagon or old, offset gate can make a safe closure impossible
     * for a few ticks. Do not bill a town entry through that gap. */
    Vec3 correction(){
        if(shutters==null||leaving||radius()>=Realm.WALL||!Blockade.barred(campaign,shutters.site))return null;
        return approach(shutters.site,hero.getBlockX(),hero.getBlockZ());
    }
    String notice(){
        if(shutters==null)return "";
        return leaving?"围城期间只许出城，请沿大路离开":"这座城正受围攻，敌方须持通行印才能入城";
    }
    void clear(){
        if(shutters!=null)shutters.clear();
        shutters=null;leaving=false;
    }
}
