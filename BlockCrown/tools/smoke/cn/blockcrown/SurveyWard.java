package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Fencing;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** A shield-bearer protects the unguarded player. Only positions and the warm-up
 * are staged. Both AI decisions, both weapon clocks and the HUD cue are live. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyWard {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static final String LINE="同袍替你截住了来刀";
    private static final float YAW=-2,PITCH=5;
    private static volatile Trial current;

    private static void require(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void stand(Soldier man,Vec3 at,Vec3 facing){
        float yaw=(float)Math.toDegrees(Math.atan2(at.x-facing.x,facing.z-at.z));
        man.getNavigation().stop();man.moveTo(at.x,at.y,at.z,yaw,0);
        man.setYHeadRot(yaw);man.setYBodyRot(yaw);man.setDeltaMovement(Vec3.ZERO);
    }
    private static final class Trial {
        final String world=scratch;
        volatile String failure;
        volatile boolean ready,placed,stopped,returned;
        volatile int clock;
        // These combatants are read only by the server. Publish their IDs via placed.
        Soldier foe,guard;
        Vec3 road,edge;
        ListTag bag;
        int slot,merit,foeId,guardId,aim,impact;
        float hp,foeHp;
        boolean answering,safe,withdrew;
        // Render and tick events share the client thread.
        int phase,age,fov,frames;
        boolean hidden,debug,framed,raised,saved;
        CameraType camera;

        void drive(Minecraft mc,Consumer<ServerPlayer> action){
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                try{action.accept(server.getPlayerList().getPlayers().get(0));}
                catch(AssertionError|RuntimeException ex){failure=ex.toString();}
            });
        }
        void seed(ServerPlayer p){
            require("ward".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)
                &&p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a scratch world");
            var c=CampaignData.get(p).state;
            require(c.seed==143748L&&c.here==0&&c.battles==0&&c.career.covered==0,"fresh campaign");
            c.career.realm=0;c.career.rank=1;c.troops=new int[]{0,1,0,0};c.time=108;c.paused=true;
            c.setFoot(X,Z,false);
            var band=c.parties.get(4);
            band.count=1;band.x=c.x;band.y=c.y+25./Terrain.SCALE;band.camp=-1;c.encounter=4;
            require(c.here<0&&c.defence()<0&&band.kind==1&&!band.expedition,"road bandit");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;merit=c.career.merit;
            Net.sendView(p,c,0);ready=true;
        }
        void place(ServerPlayer p){
            var level=p.serverLevel();
            var ground=new FieldGround(level,143748L);
            road=ground.required(X+3,Z+7);edge=ground.required(X+3,Z-3);
            var men=level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(70));
            for(var s:men){
                if(s.friendly()&&s.role==1)guard=s;
                if(!s.friendly()&&s.role==0)foe=s;
            }
            require(men.size()==2&&foe!=null&&guard!=null&&guard.hand.field==foe.hand.field&&
                !foe.isNoAi()&&!guard.isNoAi()&&foe.combo==0&&guard.combo==0,"expected two fresh fighters");
            guardId=guard.getId();foeId=foe.getId();
            stand(foe,road.add(1.03,0,1.8),road);
            stand(guard,road.add(-1.17,0,2.05),foe.position());
            // Allow chunk and HUD warm-up. Five-tick AI cohorts can choose the first
            // chop on ticks 80..84. The infantryman's normal swing cannot go first.
            foe.nextStrike=80;guard.nextStrike=86;
            p.teleportTo(level,road.x,road.y,road.z,YAW,PITCH);
            // Stow the issued shield and select an empty hand, leaving the player's
            // real kit in the normal battle backup. Never set invulnerability.
            require(p.getInventory().getItem(3).isEmpty()&&p.getInventory().getItem(4).isEmpty(),"occupied kit slots");
            p.getInventory().setItem(3,p.getOffhandItem());p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            p.getInventory().selected=4;p.connection.send(new ClientboundSetCarriedItemPacket(4));
            p.inventoryMenu.broadcastFullState();
            hp=p.getHealth();foeHp=foe.getHealth();
            require(foe.distanceToSqr(p)<foe.distanceToSqr(guard)&&guard.distanceToSqr(foe)<5.55&&
                guard.hasLineOfSight(p)&&guard.hasLineOfSight(foe)&&foe.hasLineOfSight(p),"bad triangle");
            trace("WARD_START guard="+guardId+" foe="+foeId+" reach="+foe.distanceTo(p)+
                " gap="+guard.distanceTo(foe)+" hp="+hp+" enemyHp="+foeHp);
            placed=true;
        }
        void observe(ServerPlayer p){
            if(++clock==12)place(p);
            if(!placed)return;
            var blades=guard.hand.field;
            require(blades.covered==0&&blades.checks==0&&blades.answers==0,"player credited with a defence");
            require(p.getHealth()==hp&&p.hurtTime==0&&p.getAbsorptionAmount()==0,"player took damage");
            if(withdrew)return;
            if(aim==0){
                require(clock<92,"no opening chop");
                if(foe.marked==null)return;
                require(foe.marked==p&&foe.gesture()==Motion.CHOP&&foe.combo==1&&guard.combo==0&&
                    blades.rescues==0&&foe.getHealth()==foeHp,"wrong opener");
                aim=clock;impact=foe.impactAt;
                trace("WARD_CHOP tick="+clock+" impact="+impact+" target=hero range="+foe.distanceTo(p));
            }
            int t=clock-aim,delay=Motion.delay(Motion.CHOP);
            if(t<delay-1){
                // Check the same bearing, range and visibility used at impact, up
                // to the tick immediately preceding the guard's actual contact.
                require(foe.marked==p&&foe.impactAt==impact&&foe.gesture()==Motion.CHOP&&foe.hurtTime==0&&
                    foe.hasLineOfSight(p)&&Motion.within(Motion.CHOP,foe.distanceToSqr(p),foe.strikeLine.dot(Battle.line(foe,p))),
                    "would have missed at +"+t);
                require(p.gameMode.getGameModeForPlayer()==GameType.ADVENTURE&&!p.isInvulnerableTo(foe.damageSources().mobAttack(foe))
                    &&!p.isUsingItem()&&!p.isPassenger()&&p.getOffhandItem().isEmpty()&&p.getMainHandItem().isEmpty()
                    &&p.position().distanceToSqr(road)<.05,"hero already safe or moved");
                if(!answering&&guard.marked!=null){
                    require(t==delay-Motion.delay(Motion.RIPOSTE)-1&&guard.marked==foe&&guard.hand.ward==p&&
                        guard.gesture()==Motion.RIPOSTE&&guard.impactAt==impact-1,"wrong assist at +"+t);
                    answering=true;trace("WARD_RIPOSTE at=+"+t+" impact="+guard.impactAt);
                }
            }
            if(t==delay-1){
                require(answering&&blades.rescues==1&&foe.getHealth()<foeHp&&foe.marked==null&&foe.impactAt<0
                    &&foe.hand.recover>impact,"blow not cancelled by guard");
                trace("WARD_STOP at=+"+t+" rescues="+blades.rescues+" covered="+blades.covered+
                    " enemyHp="+foe.getHealth()+" hp="+p.getHealth()+" originalImpact="+impact+" now="+foe.impactAt);
                stopped=true;
            }
            if(t==delay+2){
                require(stopped&&foe.marked==null&&foe.impactAt<0&&p.position().distanceToSqr(road)<.05,"late hit");
                safe=true;trace("WARD_SAFE originalImpactPassed=true hp="+p.getHealth());
            }
            if(t==delay+12){
                // The first exchange is over. Leave the road before the next swing,
                // then let the two fighters settle the battle without player input.
                p.teleportTo(p.serverLevel(),edge.x,edge.y,edge.z,0,4);withdrew=true;
            }
        }
        void verify(ServerPlayer p){
            var c=CampaignData.get(p).state;
            require(safe&&stopped&&guard.hand.field.rescues==1&&guard.hand.field.covered==0,"missing rescue");
            require(p.level()==p.getServer().overworld()&&c.battles==1&&c.victories==1&&c.encounter<0,
                "battle did not resolve normally "+c.message);
            require(c.career.covered==0&&c.career.parries==0&&c.career.replies==0&&c.career.personalKills==0&&
                c.career.merit-merit==2&&c.chronicle.pages.stream().noneMatch(a->a.detail.contains("护援军功")||
                    a.detail.contains("替同袍截刀")),"false credit "+c.career.recordOfArms()+" merit="+(c.career.merit-merit));
            require(!p.getPersistentData().contains(Battle.BACKUP)&&p.getInventory().selected==slot&&
                bag.equals(p.getInventory().save(new ListTag())),"inventory not restored");
            trace("WARD_RETURN merit="+(c.career.merit-merit)+" covered="+c.career.covered+
                " kills="+c.career.personalKills+" inventory=true");
            ready=false;returned=true;
        }
        void frame(Minecraft mc){
            hidden=mc.options.hideGui;debug=mc.options.renderDebug;
            camera=mc.options.getCameraType();fov=mc.options.fov().get();
            mc.getToasts().clear();mc.options.hideGui=false;mc.options.renderDebug=false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(75);
            look(mc,YAW,PITCH);framed=true;
        }
        void restore(Minecraft mc){
            if(!framed)return;
            framed=false;mc.options.hideGui=hidden;mc.options.renderDebug=debug;
            mc.options.setCameraType(camera);mc.options.fov().set(fov);
        }
        // Inspect the actual first-person framebuffer. The cue's pale green text
        // sits under the orders, with one extra line on the narrow ribbon.
        int lettering(Minecraft mc){
            try(var image=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                double sx=image.getWidth()/(double)mc.getWindow().getGuiScaledWidth();
                double sy=image.getHeight()/(double)mc.getWindow().getGuiScaledHeight();
                int mid=image.getWidth()/2,r=(int)(56*sx),left=mid,right=mid,count=0;
                for(int y=(int)(41*sy);y<72*sy;y++)for(int x=mid-r;x<mid+r;x++){
                    int pixel=image.getPixelRGBA(x,y);
                    if(Math.abs((pixel&255)-181)>12||Math.abs((pixel>>8&255)-223)>12||
                        Math.abs((pixel>>16&255)-206)>12)continue;
                    count++;left=Math.min(left,x);right=Math.max(right,x);
                }
                return right-left>32*sx&&count>10*sx*sy?count:0;
            }
        }
        void photo(Minecraft mc){
            if(!live(mc)||saved||mc.getOverlay()!=null||mc.getCameraEntity()!=mc.player||mc.options.hideGui||
                !mc.options.getCameraType().isFirstPerson()||!(mc.level.getEntity(guardId) instanceof Soldier front)||
                !(mc.level.getEntity(foeId) instanceof Soldier attacker))return;
            float elapsed=attacker.gestureTime(attacker.tickCount+mc.getFrameTime());
            if(!raised&&attacker.gesture()==Motion.CHOP&&elapsed>=5&&elapsed<Motion.delay(Motion.CHOP)){
                capture("ward-raised");raised=true;
                trace("WARD_RAISED elapsed="+elapsed+" firstPerson=true");
            }
            if(!stopped||front.gesture()!=Motion.RIPOSTE||attacker.getHealth()>=foeHp||
                (int)SurveyFaces.read("CombatCue","kind")!=Fencing.SAVED)return;
            long age=mc.level.getGameTime()-(long)SurveyFaces.read("CombatCue","start");
            require((int)SurveyFaces.read("CombatCue","actor")==guardId&&
                LINE.equals(SurveyFaces.read("CombatCue","label"))&&
                (int)SurveyFaces.read("CombatCue","duration")==20,"wrong received cue");
            if(age<1||age>12||frames++>=4)return;
            int ink=lettering(mc);
            if(ink==0)return;
            capture("ward-saved");saved=true;
            trace("WARD_SAVED actor="+guardId+" text="+LINE+" elapsed="+age+" pixels="+ink+
                " firstPerson=true hurt="+attacker.hurtTime);
        }
        void nextStep(){phase++;age=0;}
        void run(Minecraft mc){
            if(++age>420||failure!=null){
                restore(mc);trace("WARD_END errors=1 phase="+phase+" clock="+clock+" fail="+failure+
                    " raised="+raised+" saved="+saved+" frames="+frames);mc.stop();return;
            }
            switch(phase){
                case 0->{if(mc.screen instanceof CampaignScreen&&age>8){drive(mc,this::seed);nextStep();}}
                case 1->{if(ready&&age>5){Net.send("fight",0,0);nextStep();}}
                case 2->{if(placed&&live(mc)){frame(mc);nextStep();}}
                case 3->{
                    if(mc.screen instanceof CampaignScreen){restore(mc);drive(mc,this::verify);nextStep();}
                }
                case 4->{
                    if(!returned||age<7)return;
                    if(!raised||!saved){failure="missing live first-person frames";return;}
                    trace("WARD_END errors=0 verified=true raised=true saved=true");current=null;Survey.complete(mc);
                }
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent event){
        Trial t=current;
        if(t==null||!t.ready||t.failure!=null||event.phase!=TickEvent.Phase.END||
            !(event.player instanceof ServerPlayer p)||p.level().dimension()!=Battle.DIM)return;
        try{t.observe(p);}catch(AssertionError|RuntimeException ex){t.failure=ex.toString();}
    }
    @SubscribeEvent public static void render(TickEvent.RenderTickEvent event){
        Trial t=current;
        if(t==null||!t.framed||t.failure!=null||event.phase!=TickEvent.Phase.END)return;
        try{t.photo(Minecraft.getInstance());}catch(AssertionError|RuntimeException ex){t.failure=ex.toString();}
    }
    static void tick(Minecraft mc){
        if(current==null)current=new Trial();
        current.run(mc);
    }
}
