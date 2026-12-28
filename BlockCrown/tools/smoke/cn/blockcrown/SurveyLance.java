package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.FieldPlan;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Wardrobe;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** Ride a real saddled horse with W. The original paired damage test and
 * the physical brace key test each run in a fresh world, even when chained. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyLance {
    private static final int X=Realm.PLACES[0].bx()-3, Z=Realm.PLACES[0].bz()-170;
    private static int stage,age,frames;
    private static CameraType priorCamera;
    private static boolean priorGui,photo,recoveryHud,high,low;
    private static volatile boolean deployed,mounted,observing,finished,returned;
    private static volatile String failure;
    private static volatile double travelled;
    private static volatile int gauge;
    private static volatile int mountId;
    private static int useAttempts,lastUse,aimTicks;
    private static boolean checkingRide;
    private static SurveyBrace brace;
    private static String worldId,label;
    private static void init(Minecraft mc,boolean useKey){
        worldId=Survey.scratch;label=useKey?"BRACE":"LANCE";
        brace=useKey?new SurveyBrace():null;
        stage=age=frames=warm=gauge=0;contact=-1;travelled=hitDistance=0;
        mountId=-1;useAttempts=aimTicks=0;lastUse=-20;checkingRide=false;
        deployed=mounted=observing=finished=returned=false;
        photo=recoveryHud=high=low=false;
        failure=null;pending=null;eye=null;
        priorCamera=mc.options.getCameraType();priorGui=mc.options.hideGui;
    }

    // Read the actual session and delivered HUD packet without production test hooks.
    private static Object read(Class<?> type,Object owner,String key){
        try{
            var f=type.getDeclaredField(key);
            f.setAccessible(true);
            return f.get(owner);
        }catch(ReflectiveOperationException ex){throw new AssertionError("missing "+key,ex);}
    }
    private static Battle session(ServerPlayer p){
        var sessions=(Map<?,?>)read(CampaignServer.class,null,"FIELDS");
        return (Battle)sessions.get(p.getUUID());
    }
    private static Net.Field hud(){
        var ribbon=read(ClientEvents.class,null,"ribbon");
        return ribbon==null?null:(Net.Field)read(ribbon.getClass(),ribbon,"state");
    }
    private static void require(boolean test,String message){
        if(!test)throw new AssertionError(message);
    }
    private static void fail(Throwable ex){
        if(failure==null)failure=ex.getClass().getSimpleName()+" "+ex.getMessage();
        observing=false;
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{
            try{action.accept(p);}
            catch(RuntimeException|AssertionError e){fail(e);}
        });
    }

    // Everything below, including the horse and both targets, is server-owned.
    private static Wardrobe original;
    private static ListTag bag;
    private static int slot,battles,contact=-1;
    private static float health;
    private static boolean marker;
    private static Battle field;
    private static Horse horse;
    private static Vec3 start;
    private static Soldier first,second;
    private static double hitDistance;
    private static void deploy(ServerPlayer p){
        var world=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        require((brace==null?"lance":"brace").equals(System.getProperty("blockcrown.survey"))&&
            world.getFileName().toString().equals(Survey.scratch)&&
            p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
            !p.getPersistentData().contains(Battle.BACKUP),"wrong fixture");
        var c=CampaignData.get(p).state;
        require(c.seed==143748L,"unexpected campaign seed");
        var plan=FieldPlan.choose(Terrain.atlas(c.seed),X,Z,X,Z+25);
        require(!plan.choke()&&plan.dz()==1&&Realm.near(X,Z)<0,"road no longer open");
        var inventory=p.getInventory();
        slot=inventory.selected;health=p.getHealth();
        // Make the empty scratch player's round trip meaningful. Never replace an item.
        marker=inventory.getItem(22).isEmpty();
        if(marker)inventory.setItem(22,new ItemStack(Items.COMPASS).setHoverName(Component.literal("北道骑术演练")));
        bag=inventory.save(new ListTag());battles=c.battles;
        original=c.gear;c.gear=new Wardrobe();
        c.gear.color=1;c.gear.worn=new int[]{3,3,2,2,2};
        for(int i=0;i<5;i++)c.gear.grant(i,c.gear.worn[i]);
        c.troops=new int[]{0,3,0,0};c.time=105;c.paused=true;
        c.setFoot(X,Z,false);
        var band=c.parties.get(4);
        band.count=3;band.x=c.x;band.y=c.y+25./Terrain.SCALE;band.camp=-1;
        c.encounter=4;
        require(c.here<0&&c.defence()<0&&band.kind==1,"not a field encounter");
        Net.sendView(p,c,0);
        trace(label+"_START road="+X+","+Z+" allies=3 enemies=3");
        deployed=true;
    }
    private static void prepareMount(ServerPlayer p){
        field=session(p);
        require(field!=null&&!field.town&&p.getMainHandItem().is(Armoury.LANCE.get())&&
            p.getPersistentData().contains(Battle.BACKUP),"missing field kit");
        var level=p.serverLevel();
        var lane=new FieldGround(level,CampaignData.get(p).state.seed);
        var hitch=lane.required(X+3,Z-1);
        for(int z=Z-1;z<=Z+34;z++){
            var at=lane.exact(X+3,z,false);
            require(at!=null&&at.y==hitch.y&&lane.clearance(at),"blocked at "+z);
        }
        var mounts=level.getEntitiesOfClass(Horse.class,p.getBoundingBox().inflate(32),
            h->h.getTags().contains(Battle.MOUNT)&&p.getUUID().equals(h.getOwnerUUID()));
        require(mounts.size()==1&&mounts.get(0).isSaddled(),"personal horse missing");
        horse=mounts.get(0);
        horse.getNavigation().stop();
        horse.teleportTo(hitch.x,hitch.y,hitch.z);
        horse.setDeltaMovement(Vec3.ZERO);horse.setYRot(0);
        int allies=0,enemies=0;
        for(var s:level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(54))){
            // Keep formed ranks still on either side. All six actors were spawned by Battle.
            s.setNoAi(true);s.getNavigation().stop();s.nextStrike=Integer.MAX_VALUE;
            s.marked=null;s.impactAt=-1;
            if(s.friendly()){allies++;continue;}
            if(enemies==0)first=s;
            if(enemies==1)second=s;
            if(enemies++>=2){if(brace!=null)brace.witness(s);continue;}
            s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(36);
            s.getAttribute(Attributes.ARMOR).setBaseValue(0);
            s.setHealth(36);s.setDeltaMovement(Vec3.ZERO);
            double offset=brace==null?1.24:.6;
            s.moveTo(hitch.x+(s==first?-offset:offset),hitch.y,hitch.z+19,180,0);
            s.setYHeadRot(180);s.setYBodyRot(180);
        }
        require(allies==3&&enemies==3,"incomplete ranks");
        require(!p.isPassenger()&&!horse.isVehicle()&&horse.isTamed()&&!horse.isBaby(),"horse unavailable");
        mountId=horse.getId();
    }
    private static void verifyMount(ServerPlayer p){
        require(session(p)==field&&p.getVehicle()==horse&&horse.getControllingPassenger()==p&&horse.isSaddled(),
            "server did not confirm saddle");
        require(field.lanceHits==0&&field.lanceGauge()==0,"nonzero charge before riding");
        mounted=true;
    }
    // Let the regular crosshair pick and use-item loop drive the interaction.
    // The horse may still be arriving over the network when the world becomes live.
    private static void useSaddle(Minecraft mc){
        var p=mc.player;
        if(age>95)throw new AssertionError("mount timeout id="+mountId+" attempts="+useAttempts+
            " crosshair="+mc.hitResult+" awaitingServer="+checkingRide);
        if(mountId<0)return;
        if(p.isPassenger()){
            require(useAttempts>0&&p.getVehicle() instanceof Horse h&&h.getId()==mountId,"wrong mount");
            if(!checkingRide){checkingRide=true;server(mc,SurveyLance::verifyMount);}
            return;
        }
        if(age-lastUse<14)return;
        require(useAttempts<3,"three use-key clicks failed to mount horse "+mountId);
        if(!(mc.level.getEntity(mountId) instanceof Horse h)||!h.isAlive()||h.isVehicle()||
            h.isBaby()||!h.isTamed()||!h.isSaddled()||p.isUsingItem()||p.isShiftKeyDown()){
            aimTicks=0;return;
        }
        var offset=h.getBoundingBox().getCenter().subtract(p.getEyePosition());
        look(mc,(float)Math.toDegrees(Math.atan2(-offset.x,offset.z)),
            (float)Math.toDegrees(Math.atan2(-offset.y,offset.horizontalDistance())));
        if(!(mc.hitResult instanceof EntityHitResult hit)||hit.getEntity()!=h||!p.hasLineOfSight(h)){
            aimTicks=0;return;
        }
        if(++aimTicks<2)return;
        var use=mc.options.keyUse;
        require(!use.isUnbound(),"use key unbound");
        aimTicks=0;lastUse=age;useAttempts++;
        trace(label+"_USE key="+use.saveString()+" horse="+mountId+" attempt="+useAttempts);
        KeyMapping.click(use.getKey());
    }
    private static void begin(ServerPlayer p){
        require(p.getVehicle()==horse&&field.lanceGauge()==0,"standing horse charged");
        start=horse.position();observing=true;
        trace(label+"_MOUNT ready=true position="+start+" saddleConfirmed=true");
    }
    private static void hit(ServerPlayer p){
        double gap=first.getZ()-horse.getZ();
        require(gap>1&&gap<3.4&&p.hasLineOfSight(first)&&p.hasLineOfSight(second),"contact gap="+gap);
        require(first.getHealth()==36&&second.getHealth()==36,"targets already hurt");
        var source=p.damageSources().playerAttack(p);
        float raw=6;
        p.swing(InteractionHand.MAIN_HAND);
        require(first.hurt(source,raw)&&field.lanceHits==1&&field.lanceGauge()==0,"first hit did not spend charge");
        require(second.hurt(source,raw)&&field.lanceHits==1&&field.lanceGauge()==0,"second hit spent charge twice");
        float a=36-first.getHealth(),b=36-second.getHealth();
        double kickA=first.getDeltaMovement().z,kickB=second.getDeltaMovement().z;
        trace(String.format(Locale.ROOT,"LANCE_HIT run=%.2f gap=%.2f damage=%.2f/%.2f push=%.2f/%.2f hits=%d gauge=%d",
            travelled,gap,a,b,kickA,kickB,field.lanceHits,field.lanceGauge()));
        require(a>raw+3&&a<=raw+11.01&&Math.abs(b-raw)<.01,"wrong bonus or duplicate");
        require(kickA>kickB+.16&&kickB>=0,"missing forward knockback");
        hitDistance=travelled;contact=p.tickCount;gauge=0;
    }
    // Run after CampaignServer sampled the horse. Check every tick, even if a
    // slow render frame runs multiple game ticks before the next screenshot.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent ev){
        if(!observing||ev.phase!=TickEvent.Phase.END||!(ev.player instanceof ServerPlayer p))return;
        try{
            require(p.getVehicle()==horse&&p.getMainHandItem().is(Armoury.LANCE.get()),"lost horse or lance");
            travelled=horse.getZ()-start.z;
            gauge=field.lanceGauge();
            require(Math.abs(horse.getX()-start.x)<.42,"horse left road");
            if(contact<0){
                require(gauge!=100||travelled>=4.99,"charged early");
                if(brace!=null){
                    if(brace.contact(field,horse,first,second)){hitDistance=travelled;contact=p.tickCount;}
                }else if(first.getZ()-horse.getZ()<=3.2){
                    require(gauge==100&&field.lanceHits==0,"no charge at contact gauge="+gauge);
                    hit(p);
                }
                return;
            }
            int since=p.tickCount-contact;
            require(field.lanceHits==1,"extra hit");
            if(brace!=null)brace.checkCooldown(first,second);
            if(since<30)require(gauge==0,"cooldown ended early at "+since);
            else if(gauge>0){
                require(travelled-hitDistance>5&&since<=34,"failed sustained recovery");
                trace(label+"_COOLDOWN ticks="+since+" recharge="+gauge+" hits="+field.lanceHits);
                observing=false;finished=true;
            }else require(since<35,"stuck in cooldown");
        }catch(RuntimeException|AssertionError ex){fail(ex);}
    }
    private static void confirm(ServerPlayer p){
        var data=CampaignData.get(p);
        var c=data.state;
        c.gear=original;data.setDirty();
        var inv=p.getInventory();
        boolean restored=p.level()==p.getServer().overworld()&&!p.isPassenger()&&session(p)==null&&
            p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&p.getHealth()==health&&
            !p.getPersistentData().contains(Battle.BACKUP)&&inv.selected==slot&&bag.equals(inv.save(new ListTag()));
        require(restored,"failed inventory restore");
        if(marker){inv.setItem(22,ItemStack.EMPTY);p.inventoryMenu.broadcastFullState();}
        var area=new AABB(X-60,Terrain.LOW,Z-60,X+60,Terrain.LOW+Terrain.DEPTH,Z+75);
        int stray=p.getServer().getLevel(Battle.DIM).getEntities((net.minecraft.world.entity.Entity)null,area,
            e->e instanceof Soldier||e.getTags().contains(Battle.MOUNT)).size();
        require(c.encounter<0&&c.battles==battles+1&&stray==0,"failed retreat or actor leak");
        require(c.talents.lastGain(cn.blockcrown.sim.Talents.RIDE)==2&&
                c.talents.lastGain(cn.blockcrown.sim.Talents.BLADE)==0&&
                c.talents.lastGain(cn.blockcrown.sim.Talents.BOW)==0,"one charged rider strike only");
        trace(label+"_PROFICIENCY lance=2 melee=0 bow=0");
        trace(label+"_RETURN restored=true stray="+stray+" battles="+c.battles);
        // A combined survey can load another world in this JVM.
        field=null;horse=null;first=second=null;original=null;bag=null;
        returned=true;
    }

    // The temporary camera exists only between render START and END. Player
    // movement, vehicle packets and server samples always run with the player
    // controlling the horse. Keep both profiles on the lance side at one scale.
    private enum Profile { HIGH,LOW }
    private static Profile pending;
    private static ArmorStand eye;
    private static int warm;
    private static void request(Profile photo){pending=photo;warm=0;}
    private static void restoreView(Minecraft mc){
        if(eye!=null&&mc.getCameraEntity()==eye)mc.setCameraEntity(mc.player);
        eye=null;
    }
    @SubscribeEvent public static void profile(TickEvent.RenderTickEvent e){
        if(pending==null)return;
        var mc=Minecraft.getInstance();
        try{
            if(e.phase==TickEvent.Phase.START){
                if(!live(mc)||mc.getCameraEntity()!=mc.player||!(mc.player.getVehicle() instanceof Horse h))return;
                var at=h.getPosition(e.renderTickTime);
                int side=mc.player.getMainArm()==HumanoidArm.RIGHT?1:-1;
                // Third-person adds four blocks behind the eye. Leave space
                // in front of the horse for the point of the lowered lance.
                eye=new ArmorStand(mc.level,at.x-side*1.02,at.y+.18,at.z+.64);
                eye.setYRot(eye.yRotO=-90*side);
                eye.yHeadRot=eye.yHeadRotO=eye.yBodyRot=eye.yBodyRotO=eye.getYRot();
                eye.xo=eye.getX();eye.yo=eye.getY();eye.zo=eye.getZ();
                mc.getToasts().clear();
                mc.setCameraEntity(eye);
            }else if(eye!=null){
                // Give the terrain renderer a complete frame after turning 90 degrees.
                if(++warm<2)return;
                var note=hud();
                boolean running=pending==Profile.LOW;
                int expected=running?100:0;
                require(note!=null&&note.mode()==Net.Field.FIELD&&note.gauge()==expected&&gauge==expected,
                    "profile lost charge "+pending);
                require(mc.options.keyUp.isDown()==running,"wrong input for "+pending);
                capture(running?"lance-low":"lance-high");
                trace(String.format(Locale.ROOT,"LANCE_PROFILE %s gauge=%d distance=%.2f",pending,gauge,travelled));
                if(running)low=true;else high=true;
                pending=null;
            }
        }catch(RuntimeException|AssertionError ex){fail(ex);pending=null;}
        finally{if(e.phase==TickEvent.Phase.END||pending==null)restoreView(mc);}
    }
    private static void phase(int n){stage=n;age=0;}
    private static void reset(Minecraft mc){
        observing=false;mc.options.keyUp.setDown(false);
        pending=null;restoreView(mc);
        mc.options.hideGui=priorGui;mc.options.setCameraType(priorCamera);
    }
    private static void ride(Minecraft mc){
        look(mc,0,12);
        mc.options.keyUp.setDown(true);
        var note=hud();
        if(brace!=null)brace.ride(mc,note,gauge);
        else if(note!=null&&note.mode()==Net.Field.FIELD){
            if(note.gauge()==100&&note.task().contains("骑枪就绪")&&gauge==100){
                if(++frames>=3&&!photo&&travelled>=11){
                    capture("lance-run");photo=true;
                    trace("LANCE_HUD "+note.task()+" gauge="+note.gauge());
                    request(Profile.LOW);
                }
            }else if(note.gauge()==0&&note.task().contains("拨马再冲"))recoveryHud=true;
        }
        if(finished){
            if(brace!=null)brace.finish();
            else {
                require(photo&&recoveryHud,"missing readiness photo or cooldown HUD");
                require(high&&low&&mc.getCameraEntity()==mc.player,"profile pair or camera restoration");
            }
            reset(mc);Net.send("open",0,0);phase(5);
        }
    }
    static void tick(Minecraft mc,boolean useKey){
        if(!Survey.scratch.equals(worldId))init(mc,useKey);
        if(++age>175)failure="timeout stage="+stage+" run="+travelled+" gauge="+gauge;
        if(failure!=null){
            reset(mc);trace(label+"_ERROR "+failure);trace(label+"_END errors=1");mc.stop();return;
        }
        try{
            switch(stage){
                case 0 -> {
                    if(age>=8&&mc.screen instanceof CampaignScreen){server(mc,SurveyLance::deploy);phase(1);}
                }
                case 1 -> {
                    if(deployed&&age>=6){Net.send("fight",0,0);phase(2);}
                }
                case 2 -> {
                    if(live(mc)){
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        mc.options.keyUp.setDown(false);mc.options.hideGui=false;
                        server(mc,SurveyLance::prepareMount);phase(3);
                    }
                }
                case 3 -> {
                    if(!live(mc))return;
                    if(!mounted){useSaddle(mc);return;}
                    require(mc.player.getVehicle() instanceof Horse h&&h.getId()==mountId,"dismounted after use");
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);mc.options.hideGui=false;
                    mc.options.keyUp.setDown(false);
                    look(mc,0,12);
                    if(age>=10&&mc.player.getMainHandItem().is(Armoury.LANCE.get())){
                        // Wait for the opening order to give way to the idle lance meter.
                        if(brace!=null){
                            var note=hud();
                            if(note==null||note.mode()!=Net.Field.FIELD||note.gauge()!=0)return;
                            mc.getToasts().clear();
                        }else if(!high){
                            var note=hud();
                            if(pending==null&&note!=null&&note.mode()==Net.Field.FIELD&&note.gauge()==0)
                                request(Profile.HIGH);
                            return;
                        }
                        server(mc,SurveyLance::begin);phase(4);
                    }
                }
                case 4 -> {if(live(mc))ride(mc);}
                case 5 -> {
                    if(age==5&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){server(mc,SurveyLance::confirm);phase(6);}
                }
                case 6 -> {
                    if(returned){
                        if(brace==null)trace("LANCE_END photo=true ready=true cooldown=true restored=true errors=0");
                        else trace("BRACE_END photo=true ready=true armed=true presses=3 hits=1 cooldown=true restored=true errors=0");
                        phase(7);Survey.complete(mc);
                    }
                }
            }
        }catch(RuntimeException|AssertionError ex){fail(ex);}
    }
}
