package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.BowShot;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** Real field AI and vanilla projectiles. The single-player scratch fixture
 * positions the targets but never calls the bow logic or creates an arrow. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyArchery {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static volatile Range current;
    private static int stage,age;
    private static CameraType camera;
    private static boolean hidden,photo;

    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Battle battle(ServerPlayer p){
        try{
            var f=CampaignServer.class.getDeclaredField("FIELDS");f.setAccessible(true);
            return (Battle)((Map<?,?>)f.get(null)).get(p.getUUID());
        }catch(ReflectiveOperationException e){throw new AssertionError("field lookup",e);}
    }
    private enum Test { PLAYER, FOOT, HORSE, OPEN, FIRST, CROSS, STOP, HURT, CANCEL, RETRY, FINAL }
    private static final class Range {
        final String world=Survey.scratch;
        volatile String failure;
        volatile boolean deployed,running,finished,returned,takePhoto;
        private Test test=Test.PLAYER;
        private Battle field;
        private Soldier bow,foot,target;
        private Horse horse;
        private Arrow arrow;
        private Vec3 line;
        private ListTag bag;
        private int slot,battles,arrows,started,nock=-1,release,injury,first;
        private float life,hp,rider,friend,mount,after;
        private boolean stopped;

        void fail(Throwable ex){
            if(failure==null)failure=test+" "+ex;
            running=false;
        }
        void deploy(ServerPlayer p){
            check("arrows".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a fresh arrows scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L,"unexpected road seed");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            life=p.getHealth();battles=c.battles;
            c.troops=new int[]{1,0,1,0};c.paused=true;c.time=105;c.setFoot(X,Z,false);
            var band=c.parties.get(4);
            band.count=1;band.x=c.x;band.y=c.y+25./Terrain.SCALE;band.camp=-1;
            c.encounter=4;
            check(c.here<0&&c.defence()<0&&band.kind==1,"wrong encounter");
            Net.sendView(p,c,0);deployed=true;
        }
        private void place(Mob man,int depth){
            man.getNavigation().stop();
            man.moveTo(line.x,line.y,line.z+depth,man==target?180:0,0);
            man.setDeltaMovement(Vec3.ZERO);
        }
        void arrange(ServerPlayer p){
            field=battle(p);
            check(field!=null&&!field.town&&p.level().dimension()==Battle.DIM,"no arena");
            var level=p.serverLevel();
            var ground=new FieldGround(level,143748L);
            line=ground.required(X+3,Z+4);
            for(int i=-3;i<=26;i++){
                var at=ground.exact(X+3,Z+4+i,false);
                check(at!=null&&at.y==line.y&&ground.clearance(at),"road blocked at "+i);
            }
            for(var s:level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(60))){
                if(!s.friendly())target=s;
                else if(s.role==2)bow=s;
                else foot=s;
            }
            var mounts=level.getEntitiesOfClass(Horse.class,p.getBoundingBox().inflate(30),
                    h->h.getTags().contains(Battle.MOUNT)&&p.getUUID().equals(h.getOwnerUUID()));
            check(bow!=null&&bow.archery!=null&&foot!=null&&target!=null&&mounts.size()==1,"missing actors");
            horse=mounts.get(0);
            // Make a late crossing a real damage test. Personal horses normally
            // have invulnerability, which could hide a broken impact handler.
            horse.setInvulnerable(false);horse.setNoAi(true);
            for(Soldier s:new Soldier[]{foot,target}){
                s.setNoAi(true);s.nextStrike=Integer.MAX_VALUE;
            }
            bow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
            target.setHealth(60);horse.setHealth(horse.getMaxHealth());
            place(bow,0);place(target,16);place(foot,21);place(horse,26);
            // Hold the actual archer rank five blocks behind its anchor.
            bow.lane=0;
            p.teleportTo(level,line.x,line.y,line.z+5,0,0);
            field.order(3);
            p.teleportTo(level,line.x,line.y,line.z+12,180,0);
            hp=target.getHealth();rider=p.getHealth();friend=foot.getHealth();mount=horse.getHealth();
            check(bow.hasLineOfSight(target)&&bow.getMainHandItem().is(Items.BOW),"no clear baseline");
            trace("ARROWS_START line="+line+" archer="+bow.getId()+" range=16 block=12 order=hold");
            started=p.tickCount;running=true;
        }
        private int released(int now){
            int held=now-nock;
            check(nock>=0&&held>=BowShot.DRAW&&held<=BowShot.DRAW+BowShot.WAIT+5&&
                    !bow.isUsingItem()&&bow.gesture()==Motion.LOOSE,"bad release held="+held);
            check(arrow.getOwner()==bow&&arrow.getTags().contains("blockcrown.arrow.ally"),"wrong projectile");
            trace("ARROWS_RELEASE index="+arrows+" held="+held+" gap="+(release==0?0:now-release));
            nock=-1;release=now;return held;
        }
        void observe(ServerPlayer p){
            int now=p.tickCount;
            check(p.level()==bow.level()&&now-started<360,"range stalled at "+test+" arrows="+arrows);
            check(p.getHealth()==rider&&foot.getHealth()==friend&&horse.getHealth()==mount,"friendly damage");
            check(bow.distanceToSqr(line)<.16&&bow.archery.step==null,"archer left station");
            boolean using=bow.isUsingItem()&&bow.getUseItem().is(Items.BOW);
            if(using&&nock<0)nock=now;
            int held=nock<0?0:now-nock;
            if(test==Test.PLAYER||test==Test.FOOT||test==Test.HORSE){
                check(arrows==0&&target.getHealth()==hp,"shot through "+test);
                if(test==Test.FOOT&&using&&held>=14)takePhoto=true;
                if(test==Test.HORSE){
                    if(held<26)return;
                    check(using,"lost full draw before crossing");
                    trace("ARROWS_WAIT horse held="+held);
                    place(horse,26);test=Test.OPEN;return;
                }
                if(using||nock<0)return;
                check(held>=BowShot.DRAW+BowShot.WAIT&&held<=35,"early abort "+held);
                trace("ARROWS_WAIT "+test+" held="+held+" arrows="+arrows);
                nock=-1;
                if(test==Test.PLAYER){
                    // Front three-quarter view, two blocks clear of the shot.
                    // Look between the bow grip and the archer's breastbone.
                    p.teleportTo(p.serverLevel(),line.x+2.0,line.y,line.z+1.65,121,11);
                    place(foot,12);test=Test.FOOT;
                }else{
                    place(foot,21);place(horse,12);test=Test.HORSE;
                }
                return;
            }
            switch(test){
                case OPEN -> {
                    if(arrows==0)return;
                    check(arrows==1&&released(now)>=26,"first shot timing");
                    first=release;test=Test.FIRST;
                }
                case FIRST,FINAL -> {
                    check(now-release<=16,"missed target");
                    float before=test==Test.FIRST?hp:after;
                    if(target.getHealth()==before)return;
                    check(target.getHealth()<before&&target.getHealth()>0,"bad target damage");
                    trace("ARROWS_HIT index="+arrows+" flight="+(now-release)+" damage="+(before-target.getHealth()));
                    if(test==Test.FIRST){after=target.getHealth();test=Test.CROSS;}
                    else{
                        check(arrows==3&&stopped,"extra release");
                        running=false;finished=true;
                    }
                }
                case CROSS -> {
                    if(arrows==1)return;
                    check(arrows==2&&now-first>=42&&now-first<=52,"reload interval "+(now-first));
                    released(now);
                    place(horse,12);test=Test.STOP;
                }
                case STOP -> {
                    check(now-release<=15&&target.getHealth()==after,"late horse failed to stop shot");
                    if(!stopped)return;
                    check(arrow.isRemoved(),"projectile continued");
                    trace("ARROWS_STOP crossing=true horseHP="+horse.getHealth()+" targetHP="+after);
                    place(horse,26);test=Test.HURT;
                }
                case HURT -> {
                    check(arrows==2&&target.getHealth()==after,"unexpected shot before interruption");
                    if(!using||held<14)return;
                    check(bow.hurt(target.damageSources().mobAttack(target),2f),"damage rejected");
                    injury=now;test=Test.CANCEL;
                }
                case CANCEL -> {
                    check(arrows==2&&now-injury<=6,"hurt did not interrupt");
                    if(using)return;
                    check(bow.drawnAt<0,"old draw retained");
                    trace("ARROWS_CANCEL held="+(injury-nock)+" delay="+(now-injury));
                    nock=-1;test=Test.RETRY;
                }
                case RETRY -> {
                    if(arrows==2)return;
                    check(arrows==3&&nock>injury,"stale arrow released");
                    released(now);test=Test.FINAL;
                }
            }
        }
        void confirm(ServerPlayer p){
            var c=CampaignData.get(p).state;
            var area=new AABB(X-55,Terrain.LOW,Z-55,X+55,Terrain.LOW+Terrain.DEPTH,Z+70);
            check(p.getServer().getLevel(Battle.DIM).getEntities((net.minecraft.world.entity.Entity)null,area,
                    e->e instanceof Arrow||e instanceof Soldier||e.getTags().contains(Battle.MOUNT)).isEmpty(),"actors leaked");
            check(battle(p)==null&&p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP)&&
                    c.encounter<0&&c.battles==battles+1&&life==p.getHealth()&&slot==p.getInventory().selected&&
                    bag.equals(p.getInventory().save(new ListTag())),"return failed");
            returned=true;
        }
    }
    @SubscribeEvent public static void arrow(EntityJoinLevelEvent event){
        var r=current;
        if(r!=null&&r.running&&!event.getLevel().isClientSide&&event.getEntity() instanceof Arrow a&&a.getOwner()==r.bow){
            r.arrows++;r.arrow=a;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void contact(ProjectileImpactEvent event){
        var r=current;
        if(r!=null&&r.running&&event.getProjectile()==r.arrow&&
                event.getRayTraceResult() instanceof EntityHitResult hit&&hit.getEntity()==r.horse)
            r.stopped=event.getImpactResult()==ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.running||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void server(Minecraft mc,Range r,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{
            try{action.accept(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
        });
    }
    private static void nextStage(){stage++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Range();age=stage=0;photo=false;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        var r=current;
        if(++age>(stage==3?415:135))r.failure="timeout stage="+stage+" test="+r.test;
        if(r.failure!=null){
            trace("ARROWS_ERROR "+r.failure);trace("ARROWS_END errors=1");
            restore(mc);mc.stop();return;
        }
        switch(stage){
            case 0 -> {if(age>=8&&mc.screen instanceof CampaignScreen){server(mc,r,r::deploy);nextStage();}}
            case 1 -> {if(r.deployed&&age>=6){Net.send("fight",0,0);nextStage();}}
            case 2 -> {
                if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
                    mc.getToasts().clear();server(mc,r,r::arrange);nextStage();
                }
            }
            case 3 -> {
                if(!live(mc))return;
                if(r.takePhoto&&!photo){capture("arrows-draw");photo=true;}
                if(r.finished){mc.options.hideGui=hidden;Net.send("open",0,0);nextStage();}
            }
            case 4 -> {
                if(age==5&&live(mc))Net.send("open",0,0);
                if(mc.screen instanceof CampaignScreen){server(mc,r,r::confirm);nextStage();}
            }
            case 5 -> {
                if(r.returned){
                    trace("ARROWS_END player=true foot=true horse=true released=3 hits=2 stopped=1 interrupt=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }
            }
        }
    }
}
