package cn.blockcrown;

import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraftforge.network.NetworkHooks;

/** A crewed siege engine. The battle simulation controls the wheels and each impact. */
public final class SiegeCart extends Entity {
    public static final int RAM=0,MARKET=1,SACKS=2,BILLETS=3,
        SHIP7=4,SHIP9=5,SHIP11=6,WRECK=7,HIND=8,TERN=9,
        CATAPULT=10,BOULDER=11,FIREPOT=12,CANVAS=13,HORN=14;
    private static final EntityDataAccessor<Byte> CARGO=SynchedEntityData.defineId(SiegeCart.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> SHOT=SynchedEntityData.defineId(SiegeCart.class,EntityDataSerializers.BYTE);
    // The release cord is drawn only between a live operator and his own
    // station. No nearby-entity searches, and no updates for other carts.
    private static final EntityDataAccessor<Integer> TENDER=SynchedEntityData.defineId(SiegeCart.class,EntityDataSerializers.INT);
    // A gallery stone is visible in its socket during the pull. This same
    // projectile carries a single floor datum until landing or cancellation.
    public static final int NO_FLOOR=Integer.MIN_VALUE;
    private static final EntityDataAccessor<Integer> FLOOR=SynchedEntityData.defineId(SiegeCart.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ASSIST=SynchedEntityData.defineId(SiegeCart.class,EntityDataSerializers.INT);
    public int recoil;
    private int steps;
    private double tx,ty,tz;
    private float heading,rotation,prior;
    public SiegeCart(EntityType<? extends SiegeCart> type,Level level){
        super(type,level);noPhysics=true;setNoGravity(true);
    }
    @Override protected void defineSynchedData(){
        entityData.define(CARGO,(byte)RAM);entityData.define(SHOT,(byte)0);
        entityData.define(TENDER,0);entityData.define(FLOOR,NO_FLOOR);entityData.define(ASSIST,0);
    }
    public int dropFloor(){return entityData.get(FLOOR);}
    void dropFloor(int y){entityData.set(FLOOR,y);}
    public int cargo(){return entityData.get(CARGO);}
    public int stones(){return entityData.get(SHOT);}
    public int tender(){return entityData.get(TENDER);}
    public int assistant(){return entityData.get(ASSIST);}
    void assistant(LivingEntity s){entityData.set(ASSIST,s==null?0:s.getId());}
    void tender(Soldier s){entityData.set(TENDER,s==null?0:s.getId());}
    void stones(int count){entityData.set(SHOT,(byte)Mth.clamp(count,0,6));}
    void cargo(int type){entityData.set(CARGO,(byte)Mth.clamp(type,RAM,HORN));}
    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling(){
        if(dropFloor()!=NO_FLOOR)return getBoundingBox().inflate(2.1,0,2.1)
            .expandTowards(0,Math.min(0,dropFloor()-getY()-4),0);
        if(cargo()==CATAPULT||cargo()==CANVAS)return getBoundingBox().inflate(1.25,1.15,1.25);
        return cargo()>=SHIP7&&cargo()<=WRECK?getBoundingBox().inflate(21,18,7):super.getBoundingBoxForCulling();
    }
    public float wheel(float partial){return Mth.lerp(partial,prior,rotation);}
    @Override protected void positionRider(Entity rider,Entity.MoveFunction move){
        if(cargo()==RAM){super.positionRider(rider,move);return;}
        double angle=Math.toRadians(getYRot());
        move.accept(rider,getX()-Math.sin(angle)*1.08,getY()+1.33+rider.getMyRidingOffset(),getZ()+Math.cos(angle)*1.08);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag){}
    @Override protected void addAdditionalSaveData(CompoundTag tag){}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int n,boolean teleport){
        if(distanceToSqr(x,y,z)>16){
            steps=0;super.lerpTo(x,y,z,yaw,pitch,n,teleport);return;
        }
        tx=x;ty=y;tz=z;heading=yaw;steps=2;
    }
    @Override public void tick(){
        super.tick();if(recoil>0)recoil--;
        if(!level().isClientSide)return;
        prior=rotation;
        if(steps<=0)return;
        double dx=(tx-getX())/steps,dz=(tz-getZ())/steps;
        setPos(getX()+dx,getY()+(ty-getY())/steps,getZ()+dz);
        setYRot(Mth.rotLerp(1f/steps,getYRot(),heading));
        rotation+=(float)(Math.hypot(dx,dz)/.54);steps--;
    }
    @Override public void handleEntityEvent(byte id){
        if(id==52)recoil=13;
        else if(id==53)recoil=cn.blockcrown.sim.SiegeBallistics.RESET;
        else super.handleEntityEvent(id);
    }
}
