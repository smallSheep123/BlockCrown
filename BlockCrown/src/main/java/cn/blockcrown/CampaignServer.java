package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.Practice;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid=BlockCrown.ID)
public final class CampaignServer {
    private static final Set<UUID> VIEWERS = new HashSet<>();
    private static final Map<UUID, Battle> FIELDS = new HashMap<>();
    private static final Map<UUID, Integer> RETURNING = new HashMap<>();
    private static final Map<UUID, Integer> PAGES = new HashMap<>();

    static void command(ServerPlayer p, String op, int a, int b) {
        if (!p.getServer().isSingleplayerOwner(p.getGameProfile()) || !p.isAlive()) return;
        UUID id = p.getUUID();
        Battle battle = FIELDS.get(id);
        if (battle != null) {
            if ("order".equals(op)) battle.order(-1);
            if ("command".equals(op))battle.order(a);
            if ("group".equals(op))battle.groupOrder();
            if ("bash".equals(op))battle.bash();
            if ("chopGate".equals(op))battle.chopGate();
            if ("signal".equals(op))battle.signal();
            if ("shipSight".equals(op)&&p.getVehicle() instanceof NavalShip n)n.sight(p,a==1,b==1);
            if ("hold".equals(op))battle.hold(a==1);
            if ("greet".equals(op))battle.greet(a);
            if ("open".equals(op)) battle.retreat();
            return;
        }
        // Restoration owns the player until the delayed map open. An early M press
        // must not enter another field while the return protection is still active.
        if (RETURNING.containsKey(id)) return;
        if ("close".equals(op)) {
            if (VIEWERS.remove(id)) {
                CampaignData data = CampaignData.get(p);
                if(data==null)return;
                data.state.endResidence();data.state.paused = true;
                data.setDirty();
            }
            return;
        }
        if ("open".equals(op)) {
            if (p.getPersistentData().contains(Battle.BACKUP)) {
                if (restore(p)) RETURNING.put(id,12);
                return;
            }
            if (p.level().dimension()!=Level.OVERWORLD || p.isSpectator() || p.isPassenger()
                || p.isSleeping() || p.isFallFlying() || p.isUnderWater() || p.isOnFire()
                || !p.onGround() || p.hurtTime > 0) {
                p.displayClientMessage(Component.literal("请在主世界安全地面下马后打开战役地图"), true);
                return;
            }
            CampaignData data = CampaignData.get(p);
            if(data==null)return;
            data.state.playerName=p.getGameProfile().getName();
            VIEWERS.add(id);
            data.setDirty();
            Net.sendView(p,data.state,1);
            return;
        }
        if (!VIEWERS.contains(id) || p.level().dimension()!=Level.OVERWORLD) return;
        CampaignData data = CampaignData.get(p);
        if(data==null){VIEWERS.remove(id);Net.sendView(p,null,2);return;}
        Campaign c = data.state;
        if(c.residing()){
            c.command(op,a,b);data.setDirty();Net.sendView(p,c,0);return;
        }
        cn.blockcrown.sim.Deployment.Order deployment=null;
        if("sortie".equals(op)){
            deployment=cn.blockcrown.sim.Deployment.authorize(c,a,b);
            if(deployment==null){c.message=cn.blockcrown.sim.Deployment.STALE;Net.sendView(p,c,0);return;}
            // Preserve the normal fight gates, player backup and safe return.
            op="fight";a=0;b=0;
        }
        boolean arena="tourney".equals(op)&&cn.blockcrown.sim.Tourney.field(a);
        if(c.naval.sailing()&&(arena||"enter".equals(op)||"foot".equals(op)||"inspect".equals(op)||"practice".equals(op))){
            c.message="船还在海上，靠港后才能上岸";Net.sendView(p,c,0);return;
        }
        if(c.mission.active()&&!("withdraw".equals(op)||"postpone".equals(op)||"direct".equals(op))&&
            !("fight".equals(op)&&a==c.mission.serial&&b==c.mission.type)&&
            !("hail".equals(op)&&c.mission.type==cn.blockcrown.sim.FieldMission.NAVAL&&a==c.mission.serial&&b>=1&&b<=3)){
            Net.sendView(p,c,0);return;
        }
        if(!c.mission.active()&&"fight".equals(op)&&(a!=0||b!=0))return;
        if("fight".equals(op)&&c.mission.chapter!=null){
            String gate=cn.blockcrown.sim.ChapterBattle.blocked(c,c.mission.chapter.code);
            if(!gate.isEmpty()){c.message=gate;Net.sendView(p,c,0);return;}
        }
        if((arena||"fight".equals(op)||"practice".equals(op))&&c.mission.convalescent(c)){
            c.message="伤退休养中，暂不能亲战";Net.sendView(p,c,0);return;
        }
        int bx=Terrain.blockX(c.x),bz=Terrain.blockZ(c.y),watch=-1;
        boolean foot="foot".equals(op),follow="inspect".equals(op)&&a>=0&&a<c.parties.size();
        boolean town=("enter".equals(op)||foot||follow)&&c.encounter<0;
        boolean survey=false;
        if("feast".equals(op)){
            if(c.naval.afloat()||c.here<0||c.encounter>=0||c.domain.siege>=0||c.career.attached>=0||
                !c.household.ceremony(c,c.here)||c.household.feast()==0||!c.household.present(c,c.household.partner())){
                c.message="须率队抵达婚礼地点并选定席面";Net.sendView(p,c,0);return;
            }
            var place=cn.blockcrown.sim.Realm.PLACES[c.here];
            bx=place.bx();bz=place.bz()-12;town=true;
        }
        if(town&&c.domain.siege>=0&&!foot&&!follow){
            c.message="围城中，请在领地簿决定强攻或撤围";Net.sendView(p,c,0);return;
        }
        if(town&&foot) {
            if(!Terrain.inside(a,b))return;
            var col=Terrain.atlas(c.seed).column(a,b);
            if(col.flooded()) {
                c.message="此处是水面，请选桥梁或岸边";
                Net.sendView(p,c,0);
                return;
            }
            survey=c.domain.siege>=0||Math.hypot(a-bx,b-bz)>1.5;
            bx=a;bz=b;
        }
        if(town&&follow) {
            var group=c.parties.get(a);
            if(group.count<=0)return;
            bx=Terrain.blockX(group.x);bz=Terrain.blockZ(group.y)-6;
            if(Terrain.atlas(c.seed).column(bx,bz).flooded())bz+=6;
            watch=a;survey=true;
        }
        Practice practice=null;
        if("practice".equals(op)){
            practice=Practice.get(a);
            if(practice==null||!Practice.allowed(c)){
                c.message="先了结手上的战事，再来演武场。";
                Net.sendView(p,c,0);
                return;
            }
        }
        if(arena&&!c.tourney.mayEnter(c,a,b)){Net.sendView(p,c,0);return;}
        if (town || arena || practice!=null || ("fight".equals(op) && c.encounter >= 0)) {
            if (p.getServer().getLevel(Battle.DIM) != null && p.containerMenu == p.inventoryMenu
                && p.inventoryMenu.getCarried().isEmpty() && !p.getPersistentData().contains(Battle.BACKUP)) {
                c.paused = true;
                data.setDirty();
                VIEWERS.remove(id);
                Net.sendView(p,null,2);
                Battle session=null;
                try {
                    session = new Battle(p,data,town,bx,bz,survey,watch);
                    if(deployment!=null)session.deployment(deployment);
                    if(practice!=null)session.practice(practice);
                    if(arena)session.contest(a,b);
                    FIELDS.put(id,session);
                    session.start();
                } catch (RuntimeException ex) {
                    com.mojang.logging.LogUtils.getLogger().error("Failed to start battlefield", ex);
                    if(session!=null)cancelField(p, session);
                    else RETURNING.put(id,12);
                    c.message="场景加载失败，已安全返回。请检查日志";
                }
                return;
            }
            c.message="场景未就绪，请用新建单人世界或在地图上操作";
        } else c.command(op,a,b);
        data.setDirty();
        Net.sendView(p,c,0);
    }

    private static void cancelField(ServerPlayer p, Battle b) {
        FIELDS.remove(p.getUUID());
        try {
            b.cleanup();
        } catch (RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().error("Field cleanup failed",ex);
        }
        if (!restore(p)) return;
        RETURNING.put(p.getUUID(), 12);
        PAGES.put(p.getUUID(), b.returnPage);
    }

    private static boolean restore(ServerPlayer p) {
        try {
            return Battle.restore(p);
        } catch (RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().error("Failed to restore field backup",ex);
            p.sendSystemMessage(Component.literal("§c无法完成返程，已保留背包备份。按 ").append(Component.keybind("key.blockcrown.map")).append(" 重试。"));
            return false;
        }
    }

    // More than five slow frames in the last 100 server ticks puts p95 above 40 ms.
    private static final boolean[] slowTicks=new boolean[100];
    private static int tickCursor,slowCount;
    private static long tickStart;
    @SubscribeEvent public static void pace(TickEvent.ServerTickEvent e){
        if(e.phase==TickEvent.Phase.START){tickStart=System.nanoTime();return;}
        if(tickStart==0)return;
        boolean slow=System.nanoTime()-tickStart>40_000_000L;
        if(slowTicks[tickCursor]!=slow)slowCount+=slow?1:-1;
        slowTicks[tickCursor]=slow;tickCursor=(tickCursor+1)%slowTicks.length;
        tickStart=0;
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        UUID id=p.getUUID();
        Battle battle=FIELDS.get(id);
        if (battle!=null) {
            try {
                if (!battle.step()) return;
                battle.settle();
            } catch (RuntimeException ex) {
                com.mojang.logging.LogUtils.getLogger().error("Field interrupted",ex);
            }
            cancelField(p,battle);
            return;
        }
        Integer delay=RETURNING.get(id);
        if (delay!=null) {
            if (delay>0) RETURNING.put(id,delay-1);
            else {
                RETURNING.remove(id);
                int page=PAGES.getOrDefault(id,0);
                PAGES.remove(id);
                if (p.isAlive() && p.level().dimension()==Level.OVERWORLD) {
                    CampaignData data=CampaignData.get(p);
                    if(data==null)return;
                    VIEWERS.add(id);
                    Net.sendView(p,data.state,page==0?1:page+2);
                }
            }
            return;
        }
        if (!VIEWERS.contains(id)) return;
        if (p.level().dimension()!=Level.OVERWORLD || !p.isAlive()) {
            VIEWERS.remove(id);
            Net.sendView(p,null,2);
            return;
        }
        CampaignData data=CampaignData.get(p);
        if(data==null){VIEWERS.remove(id);Net.sendView(p,null,2);return;}
        if (data.state.paused) return;
        int priorTime=data.state.time;
        data.state.tick(slowCount>5);
        data.setDirty();
        if (data.state.paused || (data.state.residing()?p.tickCount%4==0:data.state.speed==1?data.state.time!=priorTime:p.tickCount%3==0))
            Net.sendView(p,data.state,0);
    }

    @SubscribeEvent public static void track(PlayerEvent.StartTracking e){
        if(e.getEntity() instanceof ServerPlayer p){
            Battle field=FIELDS.get(p.getUUID());
            if(field!=null)field.tracked(e.getTarget(),true);
        }
    }
    @SubscribeEvent public static void untrack(PlayerEvent.StopTracking e){
        if(e.getEntity() instanceof ServerPlayer p){
            Battle field=FIELDS.get(p.getUUID());
            if(field!=null)field.tracked(e.getTarget(),false);
        }
    }
    @SubscribeEvent public static void interact(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Battle session=FIELDS.get(p.getUUID());
        if (session!=null && session.town) {
            session.interact(e.getTarget());
            e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void plaque(PlayerInteractEvent.EntityInteractSpecific e){
        if(!(e.getEntity() instanceof ServerPlayer p)||!(e.getTarget() instanceof net.minecraft.world.entity.Interaction)||
            !e.getTarget().getTags().contains(Doorstep.TAG))return;
        Battle session=FIELDS.get(p.getUUID());
        if(session!=null&&session.town){
            session.interact(e.getTarget());e.setCanceled(true);
        }
    }
    // Soldiers, mounts and ammunition belong to the live simulation. Discard any that
    // survived in an unloaded chunk, including the result of an interrupted session.
    @SubscribeEvent public static void oldActor(net.minecraftforge.event.entity.EntityJoinLevelEvent e){
        if(!e.loadedFromDisk()||e.getLevel().dimension()!=Battle.DIM||e.getLevel().isClientSide())return;
        var actor=e.getEntity();
        if(actor instanceof Soldier||actor instanceof SiegeCart||actor.getTags().contains(Battle.MOUNT)||
                actor instanceof net.minecraft.world.entity.projectile.Arrow||actor instanceof net.minecraft.world.entity.item.ItemEntity||
                actor instanceof net.minecraft.world.entity.ExperienceOrb)e.setCanceled(true);
    }
    @SubscribeEvent public static void keepKit(net.minecraftforge.event.entity.item.ItemTossEvent e){
        if(!(e.getPlayer() instanceof ServerPlayer p)||!FIELDS.containsKey(p.getUUID()))return;
        // Forge fires this event after removing the item from the slot.
        var stack=e.getEntity().getItem();
        if(p.getInventory().add(stack)&&stack.isEmpty()){
            p.inventoryMenu.broadcastFullState();
            e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void door(PlayerInteractEvent.LeftClickBlock e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.level().dimension()!=Battle.DIM)return;
        Battle b=FIELDS.get(p.getUUID());
        if(b!=null)b.strikeBlock(e.getPos());
        e.setCanceled(true);
    }
    @SubscribeEvent public static void seal(PlayerInteractEvent.RightClickBlock e){
        if(e.getLevel().dimension()==Battle.DIM)e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void contact(ShieldBlockEvent e){
        if(e.getEntity().level().dimension()!=Battle.DIM||e.getBlockedDamage()<=0||
                !(e.getDamageSource().getDirectEntity() instanceof LivingEntity attacker))return;
        if(e.getEntity() instanceof Soldier s&&s.hand!=null){
            Battle b=FIELDS.get(s.hand.field.hero.getUUID());
            if(b!=null&&b.blades==s.hand.field)b.blades.guarded(s,attacker,b.time());
        }else if(e.getEntity() instanceof ServerPlayer p&&attacker instanceof Soldier s){
            Battle b=FIELDS.get(p.getUUID());
            if(b!=null&&!b.town)b.blades.heroBlocked(s,b.time());
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void struck(LivingDamageEvent e){
        if(e.getEntity().level().dimension()==Battle.DIM&&!e.getEntity().level().isClientSide()&&e.getAmount()>0)
            for(Battle b:FIELDS.values()){
                if(b.contestDamage(e))return;
                if(!b.inChapter()||b.chapter().scene.level!=e.getEntity().level())continue;
                float amount=b.chapter().damage(e.getEntity(),e.getSource(),e.getAmount());
                if(amount<=0){e.setCanceled(true);return;}
                e.setAmount(amount);break;
            }
        if(e.getEntity() instanceof Soldier s&&s.hand!=null&&!s.friendly()&&e.getAmount()>0&&
                e.getSource().getEntity() instanceof ServerPlayer p&&p.level().dimension()==Battle.DIM){
            Battle b=FIELDS.get(p.getUUID());
            if(b!=null&&b.blades==s.hand.field){
                float extra=b.proficiency(s,e.getSource(),e.getAmount());
                if(extra>0)e.setAmount(e.getAmount()+extra);
                b.blades.struck(s,e.getAmount(),b.time());
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void charge(net.minecraftforge.event.entity.living.LivingHurtEvent e){
        if(e.getEntity().level().dimension()!=Battle.DIM)return;
        var attacker=e.getSource().getDirectEntity();
        if(attacker instanceof ServerPlayer p&&!p.isPassenger()&&e.getEntity() instanceof Soldier target&&!target.friendly()){
            Battle b=FIELDS.get(p.getUUID());
            if(b!=null&&!b.town){
                float add=b.counter(target,e.getSource(),e.getAmount());
                if(add>0)e.setAmount(e.getAmount()+add);
            }
        }
        if(attacker instanceof ServerPlayer p&&p.getVehicle() instanceof net.minecraft.world.entity.animal.horse.Horse&&
                p.getMainHandItem().is(Armoury.LANCE.get())&&e.getEntity() instanceof Soldier target&&!target.friendly()){
            Battle battle=FIELDS.get(p.getUUID());
            float bonus=battle==null?0:battle.lanceHit(target);
            if(bonus>0){
                e.setAmount(e.getAmount()+bonus);
                target.knockback(1.22,p.getX()-target.getX(),p.getZ()-target.getZ());
            }
        }
    }
    @SubscribeEvent public static void altercation(net.minecraftforge.event.entity.player.AttackEntityEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player)||!(event.getTarget() instanceof Soldier))return;
        Battle field=FIELDS.get(player.getUUID());
        if(field!=null&&field.inChapter()&&field.chapter().scene instanceof ErrandOperation err)err.attack();
    }
    @SubscribeEvent public static void protect(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            Battle session=FIELDS.get(p.getUUID());
            if (VIEWERS.contains(p.getUUID()) || RETURNING.containsKey(p.getUUID()) ||
                    session!=null&&(session.town||session.inChapter()&&session.chapter().down()))
                e.setCanceled(true);
        }
        if (e.getEntity().level().dimension()==Battle.DIM) {
            var source=e.getSource().getEntity();
            if(source instanceof ServerPlayer attacker){
                var session=FIELDS.get(attacker.getUUID());
                if(session!=null&&session.inChapter()&&session.chapter().down())e.setCanceled(true);
            }
            if (e.getEntity() instanceof Soldier s && source instanceof Soldier other && s.friendly()==other.friendly())
                e.setCanceled(true);
            if (e.getEntity() instanceof Soldier s && s.friendly() && source instanceof ServerPlayer)
                e.setCanceled(true);
            if (e.getEntity() instanceof ServerPlayer && source instanceof Soldier s && s.friendly())
                e.setCanceled(true);
        }
    }

    @SubscribeEvent public static void down(LivingDeathEvent e) {
        if(e.getEntity() instanceof Soldier foe&&!foe.friendly()&&foe.hand!=null&&
           e.getSource().getEntity() instanceof Soldier ally&&ally.rosterId>0&&ally.friendly()&&
           ally.hand!=null&&ally.hand.field==foe.hand.field)ally.victories++;
        if(e.getEntity() instanceof Soldier s&&e.getSource().getEntity() instanceof ServerPlayer killer){
            Battle session=FIELDS.get(killer.getUUID());
            if(session!=null)session.kill(s);
        }
        if (e.getEntity() instanceof ServerPlayer p) {
            Battle battle=FIELDS.get(p.getUUID());
            if (battle!=null) {
                e.setCanceled(true);
                p.setHealth(Math.min(4, p.getMaxHealth()));
                battle.playerFell();
            }
        }
    }

    @SubscribeEvent public static void entered(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.getServer().isSingleplayerOwner(p.getGameProfile())) return;
        if (p.getPersistentData().contains(Battle.BACKUP)) {
            if (restore(p)) p.sendSystemMessage(Component.literal("已从上次离开的场景返回原处，按 ").append(Component.keybind("key.blockcrown.map")).append(" 继续战役。"));
        } else p.displayClientMessage(Component.literal("方块与王冠    按 ").append(Component.keybind("key.blockcrown.map")).append(" 打开战役地图"),true);
    }
    @SubscribeEvent public static void left(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id=e.getEntity().getUUID();
        VIEWERS.remove(id);
        RETURNING.remove(id);
        PAGES.remove(id);
        Battle b=FIELDS.remove(id);
        // Recovery runs from the player NBT on login. Do not move a disconnecting player.
        if (b!=null) b.cleanup();
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e) {
        VIEWERS.clear(); FIELDS.clear(); RETURNING.clear(); PAGES.clear();
    }
}
