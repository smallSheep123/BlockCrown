package cn.blockcrown;

import cn.blockcrown.sim.NavalDuel;
import cn.blockcrown.sim.NavalGangway;
import cn.blockcrown.sim.NavalWatch;
import cn.blockcrown.sim.Terrain;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * A server-driven vessel carries the actual participants, never cosmetic copies.
 * When grappled the ships stay put and an invisible grid of short-lived collision
 * surfaces replaces the seats. Each surface has radius below the engine's 2 block
 * entity-section query padding, including across arbitrary chunk boundaries.
 */
public final class NavalShip extends Entity {
    public static final int FLOOR=NavalDuel.SHIPS,BOLT=6,POST=7;
    public static final double WATER=Terrain.SEA+1,DECK=1.72,TILE=3.50;
    private static final EntityDataAccessor<Integer> TYPE=data(),STATE=data(),HELM=data(),TARGETS=data(),WINGS=data();
    private static EntityDataAccessor<Integer> data(){
        return SynchedEntityData.defineId(NavalShip.class,EntityDataSerializers.INT);
    }
    private static final EntityDataAccessor<Integer> GUN=data(),LIFELINE=data();
    // One packed seat list for 14 soldiers, changed only on embarkation or
    // loss. A late passenger packet must not shuffle everyone down the deck.
    private static final EntityDataAccessor<Long> POSTS=SynchedEntityData.defineId(NavalShip.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> LINES=SynchedEntityData.defineId(NavalShip.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> EMBER=data(),VOICE=data();
    private int blend;
    private double tx,ty,tz;
    private float targetYaw,targetPitch,previous;
    private boolean slab,pole;
    private int sightUntil=-1;
    private boolean pitch;
    /** Aim is just a momentary helm input. The server uses its own passenger
     * rotation, never a client target, range, weapon, hit or damage. */
    public void sight(Player rider,boolean down){sight(rider,down,false);}
    public void sight(Player rider,boolean down,boolean fire){
        if(level().isClientSide||kind()!=NavalDuel.OWN||rider.getVehicle()!=this||
            level().dimension()!=Battle.DIM||isRemoved()||locked()||hauling())return;
        sightUntil=down?tickCount+15:-1;pitch=down&&fire;
    }
    boolean fireOrder(){return pitch&&manual();}
    boolean manual(){return sightUntil>=tickCount&&!locked()&&!hauling();}
    public NavalShip(EntityType<? extends NavalShip> type,Level level){
        super(type,level);
        noPhysics=true;setNoGravity(true);setInvulnerable(true);
        addTag(Battle.MOUNT);
    }
    void rig(int kind,int faction,boolean large,boolean convoy,int escorts,boolean winch,boolean belt){
        entityData.set(TYPE,kind|((faction+1)&15)<<3|(large?128:0)|(convoy?256:0)|(escorts<<9)|
            (winch?1<<11:0)|(belt?1<<12:0));
        setBoundingBox(makeBoundingBox());
    }
    void floor(int flags){
        if(kind()!=FLOOR||(flags&~7)!=0)throw new IllegalArgumentException("floor");
        entityData.set(TYPE,entityData.get(TYPE)|(flags<<13));
    }
    @Override protected void defineSynchedData(){
        entityData.define(TYPE,0);entityData.define(STATE,0);entityData.define(HELM,0);entityData.define(TARGETS,0);
        entityData.define(WINGS,0);entityData.define(GUN,0);entityData.define(LIFELINE,0);
        entityData.define(POSTS,0L);entityData.define(LINES,0L);entityData.define(EMBER,0);entityData.define(VOICE,0);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(TYPE.equals(key)){
            slab=kind()==FLOOR;pole=kind()==POST;
            setBoundingBox(makeBoundingBox());
        }
    }
    @Override protected void readAdditionalSaveData(CompoundTag nbt){}
    @Override protected void addAdditionalSaveData(CompoundTag nbt){}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    @Override public boolean canBeCollidedWith(){return (slab||pole)&&!isRemoved();}
    @Override public boolean isPickable(){return false;}
    @Override public boolean shouldRiderSit(){return false;}
    @Override public boolean canRiderInteract(){return true;}
    @Override protected boolean canAddPassenger(Entity rider){
        // A full crew of ten, four people recovered from both escorts and
        // the captain. A surviving cutter has two spare rescue berths.
        // No new roster seat is allocated during a rescue.
        return kind()<FLOOR&&kind()!=NavalDuel.MERCHANT&&getPassengers().size()<(kind()==NavalDuel.OWN?15:cutter()?4:10);
    }
    private int positionOf(Entity rider){
        int n=0;
        for(Entity e:getPassengers()){
            if(e==rider)return n;
            if(!(e instanceof Player))n++;
        }
        return -1;
    }
    @Override protected void addPassenger(Entity rider){
        super.addPassenger(rider);
        if(!level().isClientSide&&!(rider instanceof Player))
            entityData.set(POSTS,NavalGangway.embark(entityData.get(POSTS)));
    }
    @Override protected void removePassenger(Entity rider){
        int n=level().isClientSide||rider instanceof Player?-1:positionOf(rider);
        super.removePassenger(rider);
        if(n>=0)entityData.set(POSTS,NavalGangway.disembark(entityData.get(POSTS),n));
    }
    void rescueLine(int side,int swimmer){
        int shift=side*32;
        entityData.set(LINES,(entityData.get(LINES)&~(0xffffffffL<<shift))|((swimmer&0xffffffffL)<<shift));
    }
    public int rescueLine(int side){return cutter()?(int)(entityData.get(LINES)>>>(side*32)):0;}
    // Only the two cutters ever carry rescue ropes. Reuse the same watched
    // long on the fighting pair, without an entity type or packet change.
    private void grapnel(NavalDuel duel,NavalDuel.Hull h){
        var shot=duel.hooks;
        long cable=0;
        if(shot.left()>0){
            long x=Math.round((shot.x()-h.x())*128)&65535;
            long z=Math.round((shot.z()-h.z())*128)&65535;
            cable=shot.left()|(shot.turn()>0?64:0)|(x<<8)|(z<<24);
        }else if(shot.slipped())cable=128;
        if(kind()==NavalDuel.OWN&&duel.phase()==NavalDuel.Phase.HAUL)
            cable|=(long)Math.min(28,duel.grapple())<<40;
        entityData.set(LINES,cable);
    }
    private long cable(){return kind()<=NavalDuel.RAIDER&&!locked()?entityData.get(LINES):0;}
    public double helmHeight(){
        return kind()!=NavalDuel.OWN||locked()?NavalWatch.STOOL:NavalWatch.perch((int)(cable()>>>40)&31);
    }
    public int castIn(){return (int)(cable()&63);}
    public boolean peelRight(){return (cable()&64)!=0;}
    public boolean slipped(){return (cable()&128)!=0;}
    public double castX(){return ((short)(cable()>>>8))/128.;}
    public double castZ(){return ((short)(cable()>>>24))/128.;}
    void ladder(int time){
        if(kind()==NavalDuel.OWN&&locked())entityData.set(LINES,(long)time);
    }
    /** Positive while swimming, -1 after climbing and -2 after a late rescue. */
    public int climb(){return kind()==NavalDuel.OWN&&locked()?entityData.get(LINES).intValue():0;}
    @Override public double getPassengersRidingOffset(){return DECK;}
    @Override protected AABB makeBoundingBox(){
        if(pole)return new AABB(getX()-.204,getY(),getZ()-.204,getX()+.204,getY()+3.4,getZ()+.204);
        if(!slab)return super.makeBoundingBox();
        int flags=(entityData.get(TYPE)>>13)&7;
        double hx=NavalGangway.halfX(flags)+.003,hz=NavalGangway.halfZ(flags)+.003;
        return new AABB(getX()-hx,getY()-.55,getZ()-hz,getX()+hx,getY(),getZ()+hz);
    }
    @Override public AABB getBoundingBoxForCulling(){
        return kind()>=FLOOR?super.getBoundingBoxForCulling():getBoundingBox().inflate(11,15,11);
    }
    public int kind(){return entityData.get(TYPE)&7;}
    public int side(){return ((entityData.get(TYPE)>>3)&15)-1;}
    public boolean heavy(){return (entityData.get(TYPE)&128)!=0;}
    public boolean convoy(){return (entityData.get(TYPE)&256)!=0;}
    public int escorts(){return entityData.get(TYPE)>>9&3;}
    // Local impact coordinates in quarter blocks. Only active fires
    // change this field, at a coarser rate than the ship's heading.
    public int voice(){return entityData.get(VOICE);}
    void voice(int id){if(voice()!=id)entityData.set(VOICE,id);}
    public int heat(){return entityData.get(EMBER)&31;}
    public int enemyHeat(){return entityData.get(EMBER)>>5&31;}
    public double brandU(){return ((entityData.get(EMBER)>>10&63)-32)*.25;}
    public double brandV(){return ((entityData.get(EMBER)>>16&63)-32)*.25;}
    public double brandY(){return (entityData.get(EMBER)>>22&63)*.25;}
    public boolean ignition(){return (entityData.get(EMBER)&1<<28)!=0;}
    public boolean supplied(){return (entityData.get(EMBER)&1<<29)!=0;}
    public boolean spent(){return (entityData.get(EMBER)&1<<30)!=0;}
    public boolean exposed(){return entityData.get(EMBER)<0;}
    void kindle(){if(kind()==BOLT)entityData.set(EMBER,1);}
    public boolean winch(){return kind()==NavalDuel.OWN&&(entityData.get(TYPE)&1<<11)!=0;}
    public boolean belt(){return kind()==NavalDuel.OWN&&(entityData.get(TYPE)&1<<12)!=0;}
    public boolean cutter(){return kind()>=NavalDuel.CUTTER&&kind()<FLOOR;}
    /** Bit 16 on a hull is constant from launch. Cutters also have three
     * free bits where only the flagship needs to advertise wing HP. */
    public int cutterNumber(int rank){
        return rank<0||rank>=escorts()?0:1+rank+(entityData.get(TYPE)>>>16&1);
    }
    public int pennant(){
        if(!cutter()||health()<=0)return 0;
        return rescueLine(0)!=0||rescueLine(1)!=0?NavalDuel.RESCUE:entityData.get(WINGS)&7;
    }
    // A cutter carries at most 68 hull points. The spare high bit of
    // each byte identifies an obstruction without adding packet fields.
    public int wingHP(int i){return entityData.get(WINGS)>>(8*i)&127;}
    public int screen(){
        int bits=entityData.get(WINGS);
        return (bits&128)!=0?NavalDuel.MERCHANT:(bits&32768)!=0?NavalDuel.CUTTER:-1;
    }
    public int health(){return entityData.get(STATE)&255;}
    public int maxHealth(){return kind()==NavalDuel.OWN?(heavy()?132:96):kind()==NavalDuel.RAIDER?
        NavalDuel.enemyMax(heavy()):cutter()?cn.blockcrown.sim.NavalFleet.FRAME:NavalDuel.FREIGHT;}
    public int speed(){return entityData.get(STATE)>>8&255;} // centimetres per second / 2
    public int canvas(){return entityData.get(STATE)>>16&127;}
    public boolean locked(){return (entityData.get(STATE)&1<<23)!=0;}
    public int joined(){return !locked()?0:(entityData.get(STATE)&1<<24)!=0?1:-1;}
    public boolean hauling(){return (entityData.get(STATE)&1<<25)!=0;}
    public float rudder(){return (entityData.get(STATE)>>26)/31f;}
    public boolean shoal(){return entityData.get(HELM)<0;}
    // Spare bits in existing telemetry. Nothing is remembered by a saved
    // entity or sent by a separate client packet.
    public boolean ready(){return (entityData.get(HELM)&1<<30)!=0;}
    public int toCentre(){return (entityData.get(WINGS)>>25)*3;}
    public boolean crossing(){return (entityData.get(TARGETS)&1<<27)!=0;}
    public boolean crossed(){return (entityData.get(TARGETS)&1<<28)!=0;}
    public boolean clearWater(){return (entityData.get(TARGETS)&1<<29)!=0;}
    public boolean leaving(){return (entityData.get(TARGETS)&1<<30)!=0;}
    public boolean incoming(){return entityData.get(TARGETS)<0;}
    public boolean ended(){return entityData.get(GUN)<0;}
    public int wind(){return entityData.get(HELM)&7;}
    /** The low bytes still describe the two escort hulls. Unset on old
     * entities, in which case the nearest compass point remains usable. */
    public int windDegrees(){
        int degrees=(entityData.get(WINGS)>>>16&511)-1;
        return degrees<0?wind()*45:degrees;
    }
    public int force(){return entityData.get(HELM)>>3&3;}
    public int bearing(){return (entityData.get(HELM)>>5&511)-180;}
    public int range(){return entityData.get(HELM)>>14&127;}
    public int reload(){return entityData.get(HELM)>>21&127;}
    public boolean fire(){return (entityData.get(HELM)&1<<28)!=0;}
    public boolean board(){return (entityData.get(HELM)&1<<29)!=0;}
    public int enemyHP(){return entityData.get(TARGETS)&255;}
    public int enemyMax(){return entityData.get(TARGETS)>>8&255;}
    public int merchantHP(){return entityData.get(TARGETS)>>16&255;}
    public int sighted(){return (entityData.get(TARGETS)>>24&7)-1;}

    public int aim(){return entityData.get(GUN)&7;}
    public int traverse(){return aim()==NavalWatch.AUTO?bearing():((entityData.get(GUN)>>3)&511)-180;}
    public int torn(){return entityData.get(GUN)>>12&255;}
    public int strike(){return entityData.get(GUN)>>20&3;}
    public boolean blocked(){return strike()==3;}
    public int repair(){return entityData.get(GUN)>>22&127;}
    public boolean mended(){return (entityData.get(GUN)&1<<29)!=0;}
    public boolean canMend(){return (entityData.get(GUN)&1<<30)!=0;}
    // Four castaways is the maximum when both cutters sink. Codes 5 and 6
    // are one or two survivors with the other cutter going to their aid.
    public boolean rescueBoat(){return (entityData.get(LIFELINE)&7)>4;}
    public int swimmers(){int n=entityData.get(LIFELINE)&7;return n>4?n-4:n;}
    public int rescued(){return entityData.get(LIFELINE)>>3&7;}
    public int swimmerBearing(){return ((entityData.get(LIFELINE)>>6)&511)-180;}
    public int swimmerRange(){return (entityData.get(LIFELINE)>>15)&127;}
    public int rescueWindow(){return (entityData.get(LIFELINE)>>22)&63;}
    // The lifeline uses 28 bits. The spare nibble is either the number of
    // timber slats lowered or a light raider moving abeam, never both.
    public int guardRows(){
        int value=entityData.get(LIFELINE)>>>28;
        return value<=cn.blockcrown.sim.NavalGuard.ROWS?value:0;
    }
    public int sweep(){
        return switch(entityData.get(LIFELINE)>>>28){case 11->-1;case 12->1;default->0;};
    }
    void lifeline(int left,int rescued,int bearing,int distance,int deadline,boolean underway){
        if(underway&&left>0&&left<=2)left+=4;
        entityData.set(LIFELINE,(entityData.get(LIFELINE)&0xf0000000)|left|(rescued<<3)|((180+Mth.clamp(bearing,-180,180))<<6)|
            (Mth.clamp(distance,0,127)<<15)|(Mth.clamp(deadline,0,63)<<22));
    }
    void place(NavalDuel duel,double originX,double originZ,boolean initial){
        var h=duel.hull(kind());
        if(initial&&duel.cutterNumber(0)==2)entityData.set(TYPE,entityData.get(TYPE)|1<<16);
        boolean lock=duel.boarded()&&kind()<NavalDuel.MERCHANT;
        if(lock&&!locked())entityData.set(LINES,0L);
        else if(!lock&&kind()<NavalDuel.MERCHANT)grapnel(duel,h);
        var other=h==duel.own?duel.foe:duel.own;
        int state=h.hp()|((int)Math.round(h.speed()*1000)<<8)|((int)Math.round(h.trim()*100)<<16);
        if(lock)state|=1<<23|(h.cross(other.x(),other.z())>0?1<<24:0);
        if(duel.phase()==NavalDuel.Phase.HAUL&&kind()<NavalDuel.MERCHANT)state|=1<<25;
        state|=(int)Math.round(h.rudder()*31)<<26;
        entityData.set(STATE,state);
        if(kind()==NavalDuel.OWN||kind()==NavalDuel.RAIDER){
            var fire=duel.fire;
            int mark=fire.heat(kind());
            if(mark!=0){
                mark|=(32+(int)Math.round(fire.across(kind())*4))<<10;
                mark|=(32+(int)Math.round(fire.along(kind())*4))<<16;
                mark|=(int)Math.round(fire.height(h)*4)<<22;
            }
            if(kind()==NavalDuel.OWN){
                mark|=fire.heat(NavalDuel.RAIDER)<<5;
                if(fire.armed())mark|=1<<28;
                if(fire.supplied())mark|=1<<29;
                if(fire.spent())mark|=1<<30;
                if(fire.exposed())mark|=Integer.MIN_VALUE;
            }
            entityData.set(EMBER,mark);
            int side=duel.guard.sweep();
            int value=side<0?11:side>0?12:duel.guard.rows();
            entityData.set(LIFELINE,(entityData.get(LIFELINE)&0x0fffffff)|(value<<28));
        }
        int wings=(1+Math.floorMod((int)Math.round(Math.toDegrees(duel.wind())),360))<<16;
        if(kind()==NavalDuel.OWN){
            var g=duel.watch;
            int gun=g.aim()|(g.aim()==NavalWatch.AUTO?0:(180+g.traversed())<<3)|
                (g.torn()<<12)|((duel.guard.blocked()?3:g.result())<<20)|(g.percent()<<22)|
                (g.patched()>0?1<<29:0)|(g.possible()?1<<30:0);
            if(duel.ended())gun|=Integer.MIN_VALUE;
            entityData.set(GUN,gun);
            int helm=duel.windPoint()|(duel.force()<<3)|((duel.bearing()+180)<<5)|
                ((int)Math.round(duel.distance())<<14)|(duel.own.reload()<<21);
            if(duel.canFire())helm|=1<<28;
            if(duel.close())helm|=1<<29;
            if(duel.now()==0)helm|=1<<30;
            if(Math.hypot(h.x(),h.z())>48){
                helm|=Integer.MIN_VALUE;
                wings|=Math.round(duel.toCentre()/3f)<<25;
            }
            int screen=duel.screen();
            if(screen==NavalDuel.MERCHANT)wings|=128;
            else if(screen>=NavalDuel.CUTTER)wings|=32768;
            entityData.set(HELM,helm);
            int mark=duel.foe.hp()|(duel.foe.max<<8)|(duel.merchant.hp()<<16)|((duel.sighted()+1)<<24);
            if(duel.crossing())mark|=1<<27;
            if(duel.crossed())mark|=1<<28;
            if(duel.clear())mark|=1<<29;
            if(duel.leaving())mark|=1<<30;
            for(int i=0;i<duel.bolts().size();i++)if(duel.bolts().get(i).source()==NavalDuel.RAIDER){
                mark|=Integer.MIN_VALUE;break;
            }
            entityData.set(TARGETS,mark);
            for(int i=0;i<duel.escorts();i++)wings|=duel.hull(NavalDuel.CUTTER+i).hp()<<(8*i);
        }else{
            if(cutter())wings|=duel.pennant(kind()-NavalDuel.CUTTER);
            if(kind()==NavalDuel.RAIDER)entityData.set(GUN,duel.watch.torn()<<12);
            int bearing=kind()==NavalDuel.RAIDER?duel.raiderBearing():cutter()?(int)Math.round(Math.toDegrees(h.bearing(duel.foe))):0;
            entityData.set(HELM,duel.windPoint()|(duel.force()<<3)|((180+bearing)<<5)|(h.reload()<<21));
        }
        entityData.set(WINGS,wings);
        double x=originX+h.x(),z=originZ+h.z();
        if(initial)moveTo(x,WATER,z,h.yaw(),0);
        else{setPos(x,WATER,z);setYRot(h.yaw());}
        for(Entity e:getPassengers())positionRider(e);
    }
    public Vec3 station(double side,double forward){
        double yaw=Math.toRadians(getYRot());
        return new Vec3(getX()-Math.cos(yaw)*side-Math.sin(yaw)*forward,
            getY()+DECK,getZ()-Math.sin(yaw)*side+Math.cos(yaw)*forward);
    }
    @Override protected void positionRider(Entity rider,Entity.MoveFunction move){
        int index=positionOf(rider);
        if(index<0)return;
        boolean captain=rider instanceof Player;
        int n=captain?0:NavalGangway.berth(entityData.get(POSTS),index);
        // A clear sight line on the quarterdeck, outside the mast and mainstay.
        double across=NavalWatch.EYE_SIDE,along=-NavalWatch.EYE_AFT;
        if(!captain){
            var seat=NavalGangway.seat(cutter(),n);
            across=seat.u();along=seat.v();
        }
        Vec3 p=station(across,along);
        move.accept(rider,p.x,p.y+(captain?helmHeight():0),p.z);
        if(captain&&level().isClientSide){
            float turn=Mth.wrapDegrees(getYRot()-previous);
            previous=getYRot();
            if(Math.abs(turn)<13){
                rider.setYRot(rider.getYRot()+turn);rider.yRotO+=turn;
                rider.setYHeadRot(rider.getYHeadRot()+turn);
            }
        }
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int n,boolean teleport){
        if(slab||pole||locked()||distanceToSqr(x,y,z)>49){
            blend=0;super.lerpTo(x,y,z,yaw,pitch,n,teleport);return;
        }
        tx=x;ty=y;tz=z;targetYaw=yaw;targetPitch=pitch;blend=kind()==BOLT?1:2;
    }
    @Override public void tick(){
        super.tick();
        if(!level().isClientSide||slab||pole)return;
        if(tickCount==1)previous=getYRot();
        if(blend>0){
            setPos(getX()+(tx-getX())/blend,getY()+(ty-getY())/blend,getZ()+(tz-getZ())/blend);
            setYRot(Mth.rotLerp(1f/blend,getYRot(),targetYaw));
            setXRot(Mth.rotLerp(1f/blend,getXRot(),targetPitch));
            blend--;
        }
    }
}
