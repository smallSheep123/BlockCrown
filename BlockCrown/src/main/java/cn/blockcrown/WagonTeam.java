package cn.blockcrown;

import cn.blockcrown.sim.Visage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.phys.Vec3;

/** A cart and draught horse. No inventory, drops, world edits or pathfinding.
 * Call move with the wheel-centre and the actual point under the horse, and
 * clear the team on exit. An optional driver can leave the front bench. */
final class WagonTeam {
    final SiegeCart cart;
    final Horse horse;
    final Soldier driver;
    WagonTeam(ServerLevel level,long seed,int number,int kind,Vec3 axle,Vec3 lead,boolean manned){
        cart=BlockCrown.RAM.get().create(level);
        cart.cargo(kind);cart.addTag(Battle.MOUNT);
        horse=horse(level,seed,number,lead);
        driver=manned?BlockCrown.SOLDIER.get().create(level):null;
        if(manned){
            driver.uniform(0,-1,false);driver.friendly(true);driver.occupation(2);
            driver.visage(Visage.random(seed+571L*number+791));
            driver.setCustomName(Component.literal("车夫"));
            driver.setInvulnerable(true);driver.setNoAi(true);driver.setPersistenceRequired();
            driver.addTag(Battle.MOUNT);driver.moveTo(axle.x,axle.y+1,axle.z,0,0);
        }
        move(axle,lead);
        try{
            if(!level.addFreshEntity(cart)||manned&&(!level.addFreshEntity(driver)||!driver.startRiding(cart,true)))
                throw new IllegalStateException("Could not place wagon");
        }catch(RuntimeException ex){clear();throw ex;}
    }
    static Horse horse(ServerLevel level,long seed,int number,Vec3 at){
        Horse h=EntityType.HORSE.create(level);
        h.setVariant(HorseCoats.forSeat(seed,null,number+21));
        h.addTag(Battle.MOUNT);h.setNoAi(true);h.setInvulnerable(true);h.setTamed(true);
        h.setNoGravity(true);h.setPersistenceRequired();
        h.moveTo(at.x,at.y,at.z,0,0);
        if(!level.addFreshEntity(h))throw new IllegalStateException("Could not place draught horse");
        return h;
    }
    static void lead(Horse h,Vec3 p,float yaw){
        h.setPos(p);h.setYRot(yaw);h.setYBodyRot(yaw);h.setYHeadRot(yaw);h.setDeltaMovement(Vec3.ZERO);
    }
    void move(Vec3 axle,Vec3 lead){
        float yaw=TrailRoad.yaw(lead.subtract(axle));
        cart.setPos(axle);cart.setYRot(yaw);
        lead(horse,lead,yaw);
        if(driver!=null&&(driver.getVehicle()==cart||!driver.isAddedToWorld())){
            driver.setYRot(yaw);driver.setYBodyRot(yaw);driver.setYHeadRot(yaw);
        }
    }
    void leave(Vec3 at){
        if(driver==null||driver.getVehicle()!=cart)return;
        driver.stopRiding();driver.moveTo(at.x,at.y,at.z,cart.getYRot()+180,0);
        driver.motion(cn.blockcrown.sim.Motion.SHELTER);
    }
    void board(){
        if(driver!=null&&driver.isAlive()&&cart.isAlive()&&!driver.isPassenger())driver.startRiding(cart,true);
    }
    void clear(){
        if(driver!=null){driver.stopRiding();driver.discard();}
        cart.discard();horse.discard();
    }
}
