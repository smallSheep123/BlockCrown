package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Practice;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Map;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** Scratch worlds only. Interact with the real map and the same equipment /
 * client attack code a player uses. The server observations never fix the
 * distance, force an action or set damage. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveySchool {
    private static volatile Check test;
    private static int stage,timer,round;
    private static boolean lifted,released,clicked,seen,still,respond;
    private static int hit,goAt;
    private static CameraType camera;
    private static boolean hidden;
    private enum Drill {
        PARRY(Practice.BLADE),SUSTAIN(Practice.BLADE),FALL(Practice.BLADE),
        ARCHERS(Practice.VOLLEY),CAVALRY(Practice.PASS),WIN(Practice.BLADE);
        final Practice kind;
        Drill(Practice kind){this.kind=kind;}
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Battle battle(ServerPlayer p){
        try{
            var f=CampaignServer.class.getDeclaredField("FIELDS");f.setAccessible(true);
            return (Battle)((Map<?,?>)f.get(null)).get(p.getUUID());
        }catch(ReflectiveOperationException ex){throw new AssertionError("session",ex);}
    }
    private static final class Check {
        final String id=Survey.scratch;
        volatile String failure;
        volatile boolean ready,back;
        volatile int elapsed,checks,answers,opened,timeOfCheck;
        volatile Drill drill;
        String snapshot;
        ListTag gear;
        int slot;
        float life,hearts,checkDistance;
        Battle field;
        AABB area;
        int initial;
        void start(ServerPlayer p){
            check("school".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(id)&&
                p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.paused&&Practice.allowed(c),"initial state");
            p.getInventory().setItem(4,new ItemStack(Items.AMETHYST_SHARD,7));p.getInventory().selected=4;
            p.setAbsorptionAmount(3);p.setHealth(16);
            p.getFoodData().setFoodLevel(15);
            life=p.getHealth();hearts=p.getAbsorptionAmount();
            gear=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            String before=c.message;c.message="";snapshot=Net.JSON.toJson(c);c.message=before;
            ready=true;
        }
        void observe(ServerPlayer p){
            if(!ready||drill==null||p.level().dimension()!=Battle.DIM)return;
            var b=battle(p);
            if(b==null)return;
            // Nearby sectors can become visible to entity queries after the first
            // player tick. All actors must be present before the AI clock opens.
            if(b!=field&&b.time()<24)return;
            var kind=drill.kind;
            if(b!=field){
                field=b;initial=0;area=p.getBoundingBox().inflate(95);
                var men=p.serverLevel().getEntitiesOfClass(Soldier.class,area);
                check(!b.town&&b.returnPage==10&&men.size()==kind.count(false)+kind.count(true),
                    "roster "+men.size()+" t="+b.time()+" expected="+(kind.count(false)+kind.count(true)));
                check(p.getMainHandItem().is(Armoury.weapon(kind.blade).getItem())&&p.getOffhandItem().is(Items.SHIELD),"loan");
                check(p.getPersistentData().contains(Battle.BACKUP)&&p.getAbsorptionAmount()==0,"no player backup");
                if(kind==Practice.PASS){
                    var horses=p.serverLevel().getEntitiesOfClass(Horse.class,area,h->p.getUUID().equals(h.getOwnerUUID()));
                    check(horses.size()==1&&horses.get(0).isSaddled(),"rider has no horse");
                    var mount=horses.get(0);
                    trace("SCHOOL_HORSE distance="+p.distanceTo(mount)+" horses="+p.serverLevel().getEntitiesOfClass(Horse.class,area).size());
                }
                trace("SCHOOL_IN "+drill+" at="+p.blockPosition()+" actors="+men.size()+" yaw="+p.getYRot());
            }
            elapsed=b.time();
            if(kind==Practice.BLADE){
                Soldier s=p.serverLevel().getEntitiesOfClass(Soldier.class,area).stream().findFirst().orElse(null);
                if(s!=null&&s.combo!=initial){
                    initial=s.combo;
                    trace("SCHOOL_BLADE "+drill+" t="+elapsed+" id="+s.gesture()+" range="+p.distanceTo(s)+" hp="+p.getHealth()+" other="+s.getHealth()+" held="+p.getTicksUsingItem());
                    check(initial!=1||s.gesture()==Motion.BREAK||s.gesture()==Motion.RIPOSTE,"first telegraph");
                }
            }
            Bladeplay f=b.blades;
            if(f.checks>checks){
                timeOfCheck=elapsed;
                var rival=p.serverLevel().getEntitiesOfClass(Soldier.class,area).get(0);
                checkDistance=p.distanceTo(rival);
            }
            if(drill==Drill.PARRY&&checks>0&&elapsed-timeOfCheck==4){
                var rival=p.serverLevel().getEntitiesOfClass(Soldier.class,area).get(0);
                trace("SCHOOL_SPACE before="+checkDistance+" after="+p.distanceTo(rival));
                check(p.distanceTo(rival)>checkDistance,"parried sword pulled toward player");
            }
            if(f.answers>answers||f.checks>checks||f.openings>opened){
                trace("SCHOOL_GUARD "+drill+" t="+elapsed+" checks="+f.checks+" answers="+f.answers+" open="+f.openings+" held="+p.getTicksUsingItem()+" cd="+p.getCooldowns().isOnCooldown(Items.SHIELD));
                if(f.openings>opened&&drill==Drill.SUSTAIN)check(p.getCooldowns().isOnCooldown(Items.SHIELD),"no cooldown");
            }
            checks=f.checks;answers=f.answers;opened=f.openings;
        }
        void verify(ServerPlayer p){
            var c=CampaignData.get(p).state;
            check(field!=null&&field.time()>0&&battle(p)==null&&!p.getPersistentData().contains(Battle.BACKUP),"session left open");
            check(p.level()==p.getServer().overworld()&&!p.getCooldowns().isOnCooldown(Items.SHIELD),"cooldown leaked");
            check(gear.equals(p.getInventory().save(new ListTag()))&&p.getInventory().selected==slot,"kit changed");
            check(p.getHealth()==life&&p.getAbsorptionAmount()==hearts&&p.getFoodData().getFoodLevel()==15,"life changed");
            check(p.getServer().getLevel(Battle.DIM).getEntities((net.minecraft.world.entity.Entity)null,area,
                e->e instanceof Arrow||e instanceof Soldier||e.getTags().contains(Battle.MOUNT)).isEmpty(),"actors remained");
            String note=c.message;c.message="";String after=Net.JSON.toJson(c);c.message=note;
            check(snapshot.equals(after),"campaign changed, before="+snapshot.length()+" after="+after.length());
            var f=field.blades;
            check(note.startsWith("演武　"+drill.kind.title),"no report "+note);
            switch(drill){
                case PARRY->check(f.checks==1&&f.answers==1&&!field.down,"parry outcome");
                case SUSTAIN->check(f.openings>0&&f.checks==0&&!field.down,"held too early");
                case FALL->check(field.down,"did not lose");
                case WIN->check(!field.down&&note.contains("操演得胜")&&f.answers==0&&f.interrupted>0,
                    "could not win by interrupting attacks: "+note+" interrupts="+f.interrupted+" hp="+p.getHealth());
                default->check(field.time()>=130,"battle short");
            }
            trace("SCHOOL_RETURN "+drill+" time="+field.time()+" checks="+f.checks+" replies="+f.answers+" blocks="+f.shields+" counters="+f.counters+" heavy="+f.heavy+" steps="+f.steps+" interrupted="+f.interrupted+" missed="+f.slipped+" note="+note);
            field=null;drill=null;back=true;
        }
        void fail(Throwable t){if(failure==null)failure=drill+" "+t;}
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void tickServer(TickEvent.PlayerTickEvent e){
        var t=test;
        if(t==null||t.failure!=null||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{t.observe(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}
    }

    private static void server(Minecraft mc,Check t,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{
            try{action.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}
        });
    }
    private static void stage(int n){stage=n;timer=0;}
    private static void lift(Minecraft mc){
        mc.options.keyUse.setDown(true);
        mc.gameMode.useItem(mc.player,InteractionHand.OFF_HAND);
        lifted=true;
        trace("SCHOOL_LIFT t="+test.elapsed);
    }
    private static void drop(Minecraft mc){
        mc.options.keyUse.setDown(false);
        if(mc.player!=null&&mc.player.isUsingItem())mc.gameMode.releaseUsingItem(mc.player);
        released=true;
    }
    private static void strike(Minecraft mc,Soldier actor){
        mc.gameMode.attack(mc.player,actor);
        mc.player.swing(InteractionHand.MAIN_HAND);
        hit=test.elapsed;
        trace("SCHOOL_STRIKE t="+hit+" range="+mc.player.distanceTo(actor));
    }
    private static void observe(Minecraft mc,Check t){
        if(mc.screen instanceof CampaignScreen){
            drop(mc);stage(4);return;
        }
        if(!live(mc)||t.elapsed<2)return;
        int tick=t.elapsed;
        var d=t.drill;
        boolean leave=false;
        if(d.kind==Practice.BLADE){
            var list=mc.level.getEntitiesOfClass(Soldier.class,mc.player.getBoundingBox().inflate(16));
            if(list.size()!=1)return;
            var actor=list.get(0);
            var p=mc.player;
            var dx=actor.getX()-p.getX();var dz=actor.getZ()-p.getZ();
            float face=(float)-Math.toDegrees(Math.atan2(dx,dz));
            float pitch=(float)Math.toDegrees(Math.atan2(p.getEyeY()-actor.getY(.68),Math.hypot(dx,dz)));
            look(mc,face,pitch);
            int pose=actor.gesture();
            int age=(int)actor.gestureTime(actor.tickCount);
            if(d==Drill.PARRY){
                if(!seen&&tick>41){mc.getToasts().clear();capture("school-approach");seen=true;}
                if(!lifted&&pose==Motion.BREAK&&age>=5&&age<11){
                    capture("school-cut");
                    trace("SCHOOL_SEE break age="+age+" range="+p.distanceTo(actor));lift(mc);
                }
                if(lifted&&!released&&t.checks>0&&tick-t.timeOfCheck>=3){
                    capture("school-check");drop(mc);goAt=tick+3;
                }
                if(released&&!clicked&&tick>=goAt&&p.distanceToSqr(actor)<3.35*3.35){
                    clicked=true;strike(mc,actor);
                }
                if(t.answers>0&&tick-hit>=4&&!respond){capture("school-answer");respond=true;}
                leave=respond&&tick-hit>=11;
                if(tick>155&&!leave)t.failure="timed check never paid off, checks="+t.checks+", answers="+t.answers;
            }else if(d==Drill.SUSTAIN){
                if(!lifted&&tick>12)lift(mc);
                if(t.opened>0&&!released){drop(mc);goAt=tick+6;}
                if(released&&!seen&&tick>=goAt-3){capture("school-open");seen=true;}
                leave=released&&tick>=goAt;
                if(tick>165&&!leave)t.failure="sustained shield not opened";
            }else if(d==Drill.WIN){
                // Swing through an opening in the teacher's guard. Hitting a raised shield
                // on a fixed timer feeds the opponent ripostes, especially at long reach.
                // Read only the client's visible motion and use ordinary charged attacks.
                int windup=Motion.delay(pose);
                boolean exposed=windup>0&&age>=1&&age<windup;
                if(!actor.isUsingItem()&&exposed&&p.distanceToSqr(actor)<2.9*2.9&&
                        tick-hit>=13&&p.getAttackStrengthScale(0)>.96&&actor.isAlive()&&p.hasLineOfSight(actor))
                    strike(mc,actor);
            }else if(!still&&pose==Motion.BREAK&&age>=7){
                capture("school-blow");still=true;
            }
        }else{
            if(tick>=60&&!seen){
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                look(mc,mc.player.getYRot(),12);
                capture(d==Drill.ARCHERS?"school-shields":"school-riders");
                seen=true;
            }
            if(tick>=146&&!still){
                mc.options.hideGui=true;
                capture(d==Drill.ARCHERS?"school-volley":"school-cavalry");
                still=true;
            }
            leave=tick>178;
        }
        if(leave){
            drop(mc);mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
            Net.send("open",0,0);stage(4);
        }
    }
    private static void finish(Minecraft mc,Check t){
        drop(mc);mc.options.setCameraType(camera);mc.options.hideGui=hidden;
        if(t.failure!=null)trace("SCHOOL_ERROR "+t.failure);
        trace("SCHOOL_END rounds="+round+" errors="+(t.failure==null?0:1));
        test=null;
        if(t.failure==null)Survey.complete(mc);else mc.stop();
    }
    static void tick(Minecraft mc){
        if(test==null){
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
            round=stage=timer=0;
            test=new Check();
        }
        var t=test;
        if(++timer>(stage==3?800:210))t.failure="timeout round "+round+" stage "+stage+" clock="+t.elapsed;
        if(t.failure!=null){finish(mc,t);return;}
        switch(stage){
            case 0->{
                if(!(mc.screen instanceof CampaignScreen map)||timer<9)return;
                mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                mc.getToasts().clear();server(mc,t,t::start);
                map.keyPressed(GLFW.GLFW_KEY_L,0,0);stage(1);
            }
            case 1->{
                if(!t.ready||!(mc.screen instanceof CampaignScreen map)||timer<8)return;
                t.back=false;t.checks=t.answers=t.timeOfCheck=t.opened=t.elapsed=0;
                lifted=released=clicked=seen=still=respond=false;hit=-100;goAt=0;
                t.drill=Drill.values()[round];
                if(round==0){
                    capture("school");
                    int w=Math.min(472,map.width-12),h=Math.min(234,map.height-83);
                    int x=(map.width-w)/2,y=40+(map.height-77-h)/2;
                    map.mouseClicked(x+w-39,y+39+(h-60)/6,0);
                }else map.keyPressed(GLFW.GLFW_KEY_1+t.drill.kind.ordinal(),0,0);
                stage(2);
            }
            case 2->{if(live(mc))stage(3);}
            case 3->observe(mc,t);
            case 4->{
                if(mc.screen instanceof CampaignScreen&&timer>=7){
                    server(mc,t,t::verify);
                    if(round==0)capture("school-report");
                    stage(5);
                }
            }
            case 5->{
                if(t.back){
                    if(++round==Drill.values().length){finish(mc,t);return;}
                    stage(1);
                }
            }
        }
    }
}
