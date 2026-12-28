package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeCalls;
import cn.blockcrown.sim.SiegeLayout;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;

/** Scratch-only siege drills. Move the observer and set a stationary target,
 * but use the real campaign, use key, climb physics, ammunition, AI and settlement. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyEngines {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int age,stage,sent;
    private static void check(boolean ok,String info){if(!ok)throw new AssertionError(info);}
    /** Observe only expected system messages from these two scratch runs.
     * The assault in sortie has a ram alone, the one in engines has three
     * other kits. The second round in both has a newly commissioned store. */
    private record Receipt(List<String> expected,List<String> heard){}
    private static volatile Receipt receipt;
    static void orders(Campaign c,boolean guard,boolean ram){
        check(receipt==null,"equipment from previous field");
        var calls=new SiegeCalls(c,guard,1);
        List<String> lines=new ArrayList<>();
        for(int t=0;t<240;t++){
            var line=calls.take(t,ram,guard?6:ram?0:5,!ram&&!guard,guard?6:ram?0:4,7);
            if(line!=null)lines.add(line.text());
        }
        check(lines.size()==(guard||ram?1:3),"bad field stores");
        receipt=new Receipt(List.copyOf(lines),new CopyOnWriteArrayList<>());
    }
    @SubscribeEvent public static void receipt(ClientChatReceivedEvent.System event){
        Receipt r=receipt;
        if(r==null)return;
        String text=event.getMessage().getString();
        if(r.expected.contains(text))r.heard.add(text);
    }
    static void readBack(){
        Receipt r=receipt;
        receipt=null;
        check(r!=null&&r.expected.equals(r.heard),"equipment missing or repeated "+r);
        trace("ENGINES_CALLS count="+r.heard.size()+" heard="+r.heard);
    }
    static Object member(Object obj,String name){
        try{
            Class<?> owner=obj instanceof Class<?> cl?cl:obj.getClass();
            var f=owner.getDeclaredField(name);f.setAccessible(true);
            return f.get(obj instanceof Class<?>?null:obj);
        }catch(ReflectiveOperationException ex){throw new AssertionError(name,ex);}
    }
    static Battle field(ServerPlayer p){
        return (Battle)((Map<?,?>)member(CampaignServer.class,"FIELDS")).get(p.getUUID());
    }
    static void arsenal(Minecraft mc,boolean assault,boolean drill){
        try{
            var screen=(CampaignScreen)mc.screen;
            var go=CampaignScreen.class.getDeclaredMethod("showPage",int.class);go.setAccessible(true);go.invoke(screen,7);
            var page=member(member(screen,"court"),"engines");
            var open=page.getClass().getDeclaredMethod("open",int.class,boolean.class);open.setAccessible(true);
            open.invoke(page,1,assault);
            if(drill){
                var tab=page.getClass().getDeclaredField("drill");tab.setAccessible(true);tab.setBoolean(page,true);
            }
        }catch(ReflectiveOperationException ex){throw new AssertionError("arsenal",ex);}
    }
    private enum Phase { STONE, POT, RAISE, SCALE, LEVER, COUNTER, PUSH }
    private static final class Trial {
        final String world=Survey.scratch;
        volatile String error,photo;
        volatile boolean ready,prepared,active,exit,shift,up,returned,guard,beauty;
        volatile int taps;
        private final Set<BlockPos> temporary=new HashSet<>();
        private Battle battle;
        private Siege wall;
        private SiegeArtillery guns;
        private SiegeArtillery.Gun ours,rival;
        private Phase step;
        private ListTag bag;
        private Soldier friend,mark;
        private SiegeLayout.Ladder ladder;
        private float hp,friendHp;
        private int since,battles,expectedWall,hitGate=-1,first=-1,pushAt=-1,slot;
        private int stoneFired=-1;
        void fail(Throwable e){
            if(error==null)error=step+" "+e;
            active=false;up=shift=false;
        }
        private void scope(ServerPlayer p){
            check("engines".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"refusing non-scratch field");
        }
        private Campaign state(ServerPlayer p){
            var c=CampaignData.get(p).state;
            check(c.seed==143748L,"unexpected seed");
            return c;
        }
        void prepare(ServerPlayer p){
            scope(p);
            var c=state(p);
            if(!guard){
                p.getInventory().setItem(4,new ItemStack(Items.APPLE,13));
                bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
                c.time=10; // Complete the 13 hours of real work during daylight.
            }
            expectedWall=100;battles=c.battles;
            c.troops=new int[]{6,0,0,0};
            c.renown=80;c.gold=1700;c.cargo[0]=42;c.morale=88;
            c.gear.worn=new int[]{3,3,2,2,0};
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var seat=c.sites.get(1);seat.wall=expectedWall;
            if(!guard){
                c.command("invest",0,0);
                check(c.domain.siege==1&&c.domain.siegeTrain.valid(c),"camp");
                Net.sendView(p,c,7);
            }else{
                c.career.realm=0;c.career.rank=6;
                seat.lord=Dominion.HOLDER;seat.work=3;seat.watch=new int[]{6,6,4,0};
                c.command("siegeTrain",SiegeTrain.MAGAZINE,3);
                check(c.domain.siegeTrain.fortified(1),"garrison supply");
                var foe=Dominion.lord(c,4);
                foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"real relief");
                orders(c,true,false);
                Net.sendView(p,c,0);prepared=true;
            }
            ready=true;
        }
        void order(ServerPlayer p){
            scope(p);var c=state(p);
            for(int kit:new int[]{SiegeTrain.ENGINE,SiegeTrain.LADDERS,SiegeTrain.POTS}){
                int before=c.time;
                c.command("siegeTrain",kit,3);
                for(int n=0;n<800&&!c.paused;n++)c.tick();
                check(c.domain.siegeTrain.has(kit)&&c.time-before==10*SiegeTrain.hours(kit),"order "+kit+" "+c.message);
            }
            // Small garrison to isolate the inspection. The second round
            // uses a full real assault, including the opposing ladder crews.
            c.sites.get(1).watch=new int[]{4,0,0,0};
            c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm");
            orders(c,false,false);
            Net.sendView(p,c,0);prepared=true;
        }
        private void set(Phase phase){step=phase;since=wall.age;trace("ENGINES phase="+step+" t="+wall.age);}
        private void face(ServerPlayer p,Vec3 from,Vec3 target){
            Vec3 delta=target.subtract(from.add(0,p.getEyeHeight(),0));
            float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            float pitch=(float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance()));
            p.connection.teleport(from.x,from.y,from.z,yaw,pitch);
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private Vec3 ground(int dx,int dz){return wall.ground.required(wall.x+dx,wall.z+dz);}
        private void journal(ServerPlayer p){
            var backup=p.getPersistentData().getCompound(Battle.BACKUP);
            for(String key:new String[]{"shutter",SiegeLadders.SAVED})
                for(long value:backup.getLongArray(key))temporary.add(BlockPos.of(value));
        }
        private Vec3 lip(int x){
            int z=wall.z-2;
            int y=wall.ground.atlas.column(x,z).bed()+1+Citadel.WALK;
            while(y<=wall.y+Citadel.WALK+9&&!wall.level.getBlockState(new BlockPos(x,y,z)).isAir())y++;
            return new Vec3(x+.5,y,z+.5);
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"no actual battle");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending==guard,"missing siege");
            guns=wall.artillery;ours=rival=null;
            for(var gun:guns.guns)if(gun.own())ours=gun;else rival=gun;
            check(ours!=null&&ours.ammo.left()==(guard?6:5),"wrong battery supply");
            check(wall.ladders.waiting(),"no legal ladder pads");
            journal(p);
            if(!guard){
                int i=0;
                for(Soldier unit:guns.men){
                    // Keep a lane clear; disable only the static test company.
                    unit.setNoAi(true);unit.getNavigation().stop();
                    if(unit.friendly()){
                        battle.reposition(unit,ground(-13+i++,-38),0);
                        friend=unit;
                    }else if(mark==null){
                        mark=unit;mark.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
                        battle.reposition(mark,ground(-10,-14),0);
                    }else battle.reposition(unit,ground(-6-i++,9),0);
                }
                // Leave the wing clear while the surrounding wall meshes build.
                // The idle crewman supplies scale for the machine's side view.
                int x=ours.rig.getBlockX(),z=ours.rig.getBlockZ();
                battle.reposition(friend,wall.ground.required(x+2,z+2),-140);
                face(p,wall.ground.required(x+5,z-3),ours.rig.position().add(0,1.1,0));
                beauty=true;
                hp=mark.getHealth();friendHp=friend.getHealth();
                set(Phase.STONE);
            }else{
                check(rival!=null&&rival.crew!=null&&wall.cart!=null,"missing AI engines");
                // Make the enemy actually advance, build and fire before the
                // inspection ends. The real detachment order keeps our watch home.
                battle.order(3);
                Vec3 sight=lip(ours.rig.getBlockX()-2);
                face(p,sight,rival.rig.position().add(0,1.1,0));
                check(ours.rig.distanceToSqr(sight)<20,"outside rampart station "+sight);
                set(Phase.COUNTER);
            }
            trace("ENGINES deployed side="+guard+" gun="+ours.rig.position()+" eye="+p.getEyePosition()+" left="+ours.ammo.left());
            active=true;
        }
        private void raise(ServerPlayer p){
            ladder=SiegeLayout.ladder(wall.ground.atlas,wall.x,wall.z,-1,q->true);
            Vec3 at=wall.ground.required(ladder.x(),wall.z-8);
            face(p,at,new Vec3(ladder.x()+.5,ladder.foot()+8,wall.z-4.3));
            set(Phase.RAISE);
        }
        private void end(ServerPlayer p){
            journal(p);expectedWall-=wall.damageToWall();
            trace("ENGINES round="+guard+" shots="+guns.launched+" pots="+guns.thrown+
                    " cooldown=true enemyShots="+guns.volleys+" enemyPots="+guns.enemyThrows+
                    " ladders="+wall.ladders.raised+" cut="+wall.ladders.broken+" broken="+guns.destroyed+
                    " gate="+wall.hits()+" wall="+expectedWall+" journal="+temporary.size());
            active=false;exit=true;shift=up=false;
        }
        void observe(ServerPlayer p){
            if(p!=wall.hero)return;
            int t=wall.age-since;
            check(field(p)==battle&&p.level()==wall.level,"unexpected auto-return");
            check(t<420,"stalled t="+t+" player="+p.position()+" hint="+wall.status()+" ai="+guns.volleys+
                    " hp="+ours.hp+" rival="+(rival==null?-1:rival.hp)+" raised="+wall.ladders.raised);
            switch(step){
                case STONE->{
                    if(t==88)photo="engines-machine";
                    if(t==96){
                        battle.reposition(friend,ground(-8,-38),0);
                        beauty=false;
                        face(p,wall.ground.required(ours.rig.getBlockX()+3,ours.rig.getBlockZ()-3),
                                new Vec3(wall.x+.5,wall.y+1.4,wall.z+.35));
                        check(p.distanceToSqr(ours.rig.position())<20,"outside firing position");
                    }
                    if(t==116){trace("ENGINES_SIGHT "+wall.status());photo="engines-aim";}
                    if(t==123||t==128)taps++;
                    if(guns.launched>0){
                        check(guns.launched==1&&ours.ammo.left()==4,"repeated shot");
                        if(stoneFired<0)stoneFired=wall.age;
                    }
                    if(stoneFired>0&&wall.age-stoneFired==8)photo="engines-shot";
                    if(t>50&&guns.gateHits==1){
                        hitGate=wall.hits();
                        check(hitGate==wall.max-47&&guns.impacts==1&&guns.missiles.active()==0,"ballistic gate loss");
                        battle.reposition(friend,ground(-8,-14),0);
                        face(p,ground(-10,-26),mark.position().add(0,1.25,0));
                        shift=true;set(Phase.POT);
                    }
                }
                case POT->{
                    if(t==15){trace("ENGINES_POT crouch="+p.isShiftKeyDown()+" "+wall.status());photo="engines-pot";}
                    if(t==21||t==26)taps++;
                    if(t>82){
                        check(guns.thrown==1&&guns.pots.left()==3&&mark.getHealth()<hp&&friend.getHealth()==friendHp,
                                "pot hit or friendly fire "+mark.getHealth()+"/"+friend.getHealth()+" n="+guns.thrown);
                        shift=false;raise(p);
                    }else if(t==50)photo="engines-fire";
                }
                case RAISE->{
                    if(t==15)taps++;
                    if(wall.ladders.raised>0&&t>=35){
                        var bottom=new BlockPos(ladder.x(),ladder.foot(),wall.z-5);
                        check(wall.level.getBlockState(bottom).is(Blocks.LADDER)&&
                            p.getPersistentData().getCompound(Battle.BACKUP).getLongArray(SiegeLadders.SAVED).length>=20,"rungs not backed up");
                        journal(p);photo="engines-ladder";up=true;set(Phase.SCALE);
                    }
                }
                case SCALE->{
                    if(t%55==0)trace("ENGINES_CLIMB "+p.position()+" on="+p.onClimbable());
                    if(p.getY()>=ladder.deck()-.75&&p.getZ()>wall.z-2.2){
                        up=false;
                        check(wall.hits()==hitGate&&!wall.opened,"gate opened during climb");
                        trace("ENGINES_CLIMBED height="+(p.getY()-ladder.foot()));
                        set(Phase.LEVER);
                    }
                }
                case LEVER->{
                    if(t==8){
                        // At eye level both landing planks and the stone edge
                        // must form one continuous step, with two clear feet.
                        for(int dz=-4;dz<=-2;dz++){
                            BlockPos pos=new BlockPos(ladder.x(),ladder.deck(),wall.z+dz);
                            check(wall.level.getBlockState(pos).isCollisionShapeFullBlock(wall.level,pos)&&
                                    wall.level.getBlockState(pos.above()).isAir()&&wall.level.getBlockState(pos.above(2)).isAir(),
                                    "uneven parapet approach "+pos);
                        }
                        trace("ENGINES_LANDING deck="+ladder.deck()+" crest="+(int)(lip(ladder.x()).y-1));
                        beauty=true;
                        face(p,lip(ladder.x()-5),new Vec3(ladder.x()+.5,ladder.deck()+.6,wall.z-3.1));
                    }
                    if(t==26)photo="engines-landing";
                    if(t==34){
                        beauty=false;
                        face(p,new Vec3(wall.x+2.35,wall.y+Citadel.WALK,wall.z+.66),
                                new Vec3(wall.x+.5,wall.y+Citadel.WALK+1.47,wall.z-.45));
                    }
                    if(t==50)photo="engines-winch";
                    if(t==55||t==79)taps++;
                    if(wall.opened&&t>=86){
                        var backup=p.getPersistentData().getCompound(Battle.BACKUP);
                        check(!backup.contains("shutter")&&backup.contains(SiegeLadders.SAVED)&&wall.hits()==hitGate,
                                "winch must not knock down ladders");
                        end(p);
                    }
                }
                case COUNTER->{
                    if(t==19)trace("ENGINES_COUNTER "+wall.status());
                    if(t==88)photo="engines-counter";
                    if(t==24)taps++;
                    if(guns.launched==1&&first<0)first=wall.age;
                    if(t%48==0)trace("ENGINES_COUNTER_TICK t="+t+" hp="+rival.hp+" crew="+(rival.crew==null?"-":rival.crew.position())+" working="+rival.working+" fired="+guns.volleys+
                            " gate="+wall.hits()+" raised="+wall.ladders.raised+" "+wall.status());
                    if(guns.launched==1&&guns.volleys>0&&wall.age-first>=116&&t%6==0)taps++;
                    if(guns.destroyed>0){
                        check(!rival.intact()&&rival.rig.isRemoved()&&guns.launched==2&&ours.ammo.left()==4&&guns.volleys>0,"counter battery");
                        set(Phase.PUSH);
                    }
                }
                case PUSH->{
                    check(!wall.opened,"gate already lost");
                    if(pushAt<0&&wall.ladders.raised>0){
                        var log=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray(SiegeLadders.SAVED);
                        check(log.length>20,"AI ladder not present");
                        journal(p);
                        int x=BlockPos.of(log[0]).getX();
                        Vec3 top=lip(x);
                        face(p,top,new Vec3(x+.5,top.y-.66,wall.z-5.4));
                        pushAt=wall.age;
                    }
                    if(pushAt>=0){
                        int d=wall.age-pushAt;
                        if(d==12)photo="engines-push";
                        if(d==17||d==38)taps++;
                        if(d>=45){
                            check(wall.ladders.broken>=1,"defender push failed "+wall.status());
                            end(p);
                        }
                    }
                }
            }
        }
        void confirm(ServerPlayer p){
            scope(p);
            var c=state(p);
            check(field(p)==null&&c.battles==battles+1&&c.encounter<0,"settlement count");
            readBack();
            for(int i=0;i<3;i++)check(c.talents.lastGain(i)==0,"siege weapons gave weapon points");
            check(!c.domain.underArms()&&!c.domain.siegeTrain.fortified(1)&&c.domain.siegeTrain.assault()==1,
                    "stores restored or duplicated");
            check(c.sites.get(1).wall==expectedWall,"incorrect campaign wall "+c.sites.get(1).wall+"/"+expectedWall);
            check(bag.equals(p.getInventory().save(new ListTag()))&&slot==p.getInventory().selected,"inventory");
            for(var pos:temporary)check(wall.level.getBlockState(pos).isAir(),"block left behind "+pos);
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||
                    !(e instanceof Soldier||e instanceof SiegeCart||e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            check(guns.missiles.active()==0,"flying projectile survived retreat");
            trace("ENGINES_RETURN defender="+guard+" battles="+c.battles+" restored="+temporary.size());
            temporary.clear();returned=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    static void press(Minecraft mc){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.bash")){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing bash mapping");
    }
    private static void nextStage(){age=0;stage++;}
    private static void restore(Minecraft mc){
        mc.options.keyShift.setDown(false);mc.options.keyUp.setDown(false);
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();sent=stage=age=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(stage==4?1960:260))r.fail(new AssertionError("timeout stage="+stage));
        if(r.error!=null){
            trace("ENGINES_ERROR "+r.error);trace("ENGINES_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);nextStage();}}
                case 1->{
                    if(!r.ready)return;
                    if(r.guard){nextStage();return;}
                    if(age==14)arsenal(mc,true,false);
                    if(age==27)capture("engines-camp");
                    if(age==31){drive(mc,r,r::order);nextStage();}
                }
                case 2->{if(r.prepared&&age>=14){Net.send("fight",0,0);nextStage();}}
                case 3->{
                    if(live(mc)){
                        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                        mc.getToasts().clear();drive(mc,r,r::arrange);nextStage();
                    }
                }
                case 4->{
                    if(!live(mc))return;
                    mc.options.hideGui=r.beauty;
                    mc.options.keyShift.setDown(r.shift);mc.options.keyUp.setDown(r.up);
                    if(r.taps>sent){press(mc);sent++;}
                    if(r.photo!=null){String shot=r.photo;r.photo=null;capture(shot);}
                    if(r.exit){Net.send("open",0,0);nextStage();}
                }
                case 5->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::confirm);nextStage();}
                }
                case 6->{
                    if(!r.returned)return;
                    if(!r.guard){
                        r.guard=true;r.exit=r.ready=r.prepared=r.returned=false;
                        age=stage=0;
                    }else{
                        trace("ENGINES_END assault=true defence=true R=true W=true ammo=true gate=true ladder=true hero=true ai=true restored=true errors=0");
                        restore(mc);Survey.complete(mc);
                    }
                }
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
