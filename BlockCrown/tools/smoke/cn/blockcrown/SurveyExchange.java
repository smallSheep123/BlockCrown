package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.LoweredShield;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Two real roster fighters and one dismounted lord. Stage only the opener
 * and the available ground. Both contacts and the decision to return are live.
 * Player stop, off-hand block, breach and retreat use the ordinary inputs. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyExchange {
    private static volatile Trial current;
    private static void check(boolean test,String why){if(!test)throw new AssertionError(why);}
    private static final int X=7025,Z=5236;
    private static final class Trial {
        final String world=Survey.scratch;
        private int page,tick,fov;
        private boolean hidden;
        private CameraType camera;
        private volatile String failure;
        private volatile boolean ready,live,shift,tap,use,exit,back;
        private volatile boolean wound,cut,jab,blocked,broken;
        private volatile int swordId,lordId,targetId;
        private int slot,phase,origin,when,first,due;
        private float initial,one;
        private ListTag bag;
        private FieldGround ground;
        private Battle battle;
        private Soldier sword,target,lord,ally;
        private Vec3 centre;
        void checkWorld(ServerPlayer p){
            check("exchange".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"not a fresh test world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==0&&c.encounter<0,"ledger");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.renown=80;c.morale=90;c.gear.worn=new int[]{3,3,2,2,0};
            c.time=122;c.paused=true;c.troops=new int[]{3,3,0,0};
            c.company.issued=c.company.contracts=15;
            c.setFoot(X,Z,false);
            var foe=Dominion.lord(c,0);
            foe.count=6;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
            c.encounter=c.parties.indexOf(foe);
            Net.sendView(p,c,0);ready=true;
        }
        private Vec3 at(int dx,int dz){return ground.required(X+dx,Z+dz);}
        private void face(ServerPlayer p,Vec3 spot,Vec3 subject){
            Vec3 d=subject.subtract(spot.add(0,p.getEyeHeight(),0));
            p.connection.teleport(spot.x,spot.y,spot.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void park(Soldier s,Vec3 point,float yaw){
            battle.disengage(s);s.hand.stop();s.stopUsingItem();s.setNoAi(true);
            battle.reposition(s,point,yaw);
        }
        private void expose(Soldier s){
            s.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
            s.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            s.setHealth(160);
        }
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            ground=new FieldGround(p.serverLevel(),143748);
            var men=(List<Soldier>)member(battle,"men");
            int i=0;
            for(var s:men){
                park(s,at(12+(i%4)*2,12+(i++/4)*3),180);
                if(s.friendly()){
                    if(s.role==1&&s.hand.skill>=2&&sword==null)sword=s;
                    if(s.role==0&&ally==null)ally=s;
                }else if(s.role==3&&s.captain())lord=s;
                else if(s.role==1&&target==null)target=s;
            }
            check(sword!=null&&target!=null&&lord!=null&&ally!=null&&battle.commands(sword),"missing fighter");
            check(sword.getMainHandItem().is(Items.IRON_SWORD)&&lord.getMainHandItem().is(Armoury.LANCE.get()),"kit");
            swordId=sword.getId();lordId=lord.getId();targetId=target.getId();
            expose(target);expose(ally);
            centre=at(0,0);
            park(sword,at(-1,0),-90);park(target,at(1,0),180);
            face(p,at(0,-4),centre.add(0,1.08,0));
            trace("EXCHANGE_FIELD sword="+swordId+" target="+targetId+" lord="+lordId+" skill="+sword.hand.skill);
            live=true;
        }
        private void advance(){phase++;origin=battle.time();}
        private void start(Soldier actor,LivingEntity foe,int move){
            int time=battle.time();
            actor.setNoAi(false);
            actor.stopUsingItem();
            // A valid first beat for this face, without forcing an attack,
            // secondary action, target damage or a guard outcome.
            actor.combo=actor==sword?Math.floorMod(actor.face(),4)*3:0;
            actor.nextStrike=time;
            check(actor.hasLineOfSight(foe)&&actor.distanceToSqr(foe)<5.55&&actor.hurtTime==0&&
                !actor.hand.cease&&actor.marked==null&&battle.blades.start(actor,foe,time,false,false),
                "opener "+actor.position()+" -> "+foe.position()+" d="+actor.distanceTo(foe));
            first=Motion.delay(move);
            check(actor.gesture()==move&&actor.impactAt==time+first,"wrong opener "+actor.gesture());
            initial=foe.getHealth();due=actor.nextStrike;
            when=first+Exchange.LINK+Motion.delay(actor==sword?Motion.REVERSE:Motion.JAB);
            advance();
        }
        private void pair(Soldier actor,Soldier victim,int move,int index,int age){
            if(age<first)check(victim.getHealth()==initial,"early wound");
            if(age==first){
                one=victim.getHealth();
                check(one<initial&&actor.hand.follow==victim,"no return after first contact "+initial+"/"+one+
                    " move="+actor.gesture()+" combo="+actor.combo+" gap="+actor.distanceTo(victim));
            }
            if(age==first+Exchange.LINK){
                check(actor.gesture()==move&&actor.marked==victim&&actor.hand.second&&
                    actor.nextStrike>=due+Motion.duration(move)+5,"missing return or short recovery move="+actor.gesture()+
                    " next="+actor.nextStrike+" orig="+due+" waiting="+(actor.hand.follow==victim)+
                    " gap="+actor.distanceTo(victim)+" use="+actor.isUsingItem()+" health="+actor.getHealth());
            }
            if(age>=first&&age<when)check(victim.getHealth()==one,"duplicate damage");
            if(age==when){
                check(victim.getHealth()<one&&actor.hand.follow==null&&battle.blades.pairs==index,"second contact");
                trace("EXCHANGE_PAIR move="+move+" hp="+initial+" -> "+one+" -> "+victim.getHealth()+
                    " gap="+(when-first)+" ready="+(actor.nextStrike-battle.time()));
                actor.setNoAi(true);advance();
            }
        }
        void observe(ServerPlayer p){
            int time=battle.time(),age=time-origin;
            check(field(p)==battle&&p.level()==ground.level,"premature exit");
            check(age<220,"stalled use="+p.getTicksUsingItem()+" client="+wound+"/"+cut+"/"+jab+"/"+blocked+"/"+broken);
            switch(phase){
                case 0->{
                    if(time>=72&&lord.isPassenger()){
                        var mount=lord.getVehicle();lord.stopRiding();battle.retireMount(mount);
                        check(!lord.isPassenger()&&mount.isRemoved(),"not dismounted");
                        start(sword,target,Motion.CUT);
                    }
                }
                case 1->pair(sword,target,Motion.REVERSE,1,age);
                case 2->{
                    shift=true;
                    if(age>=26&&p.isShiftKeyDown()&&wound&&cut){
                        park(sword,at(-1,0),-90);park(target,at(1,0),180);
                        start(sword,target,Motion.CUT);
                    }
                }
                case 3->{
                    if(age==first){
                        one=target.getHealth();
                        check(one<initial&&sword.hand.follow==target,"missing queued attack");
                        tap=true;
                    }
                    if(age>when+3){
                        check(!tap&&sword.hand.cease&&sword.hand.follow==null&&sword.marked==null&&
                            one==target.getHealth()&&battle.blades.pairs==1,"stop did not cancel return");
                        trace("EXCHANGE_HALT stop=true hp="+one);
                        shift=false;advance();
                    }
                }
                case 4->{
                    if(age>5&&!p.isShiftKeyDown()){
                        battle.order(0);
                        park(sword,at(9,12),180);park(target,at(9,15),180);
                        park(lord,at(1,0),90);park(ally,at(-1,0),-90);
                        advance();
                    }
                }
                case 5->{if(age>=25)start(lord,ally,Motion.THRUST);}
                case 6->pair(lord,ally,Motion.JAB,2,age);
                case 7->{if(age>=25&&jab)start(lord,ally,Motion.THRUST);}
                case 8->{
                    if(age==first){
                        one=ally.getHealth();
                        check(one<initial&&lord.hand.follow==ally,"missing queued point");
                        park(ally,at(-6,0),-90);
                    }
                    if(age==first+2){
                        check(lord.hand.follow==null&&lord.marked==null,"chased a vanished target");
                        lord.setNoAi(true);
                    }
                    if(age>when){
                        check(one==ally.getHealth()&&battle.blades.pairs==2,"phantom jab");
                        trace("EXCHANGE_RETREAT lostTarget=true");
                        park(lord,at(0,1),180);
                        face(p,at(0,-1),lord.position().add(0,1.5,0));use=true;advance();
                    }
                }
                case 9->{if(age>22&&p.isBlocking()&&p.getTicksUsingItem()>=17)start(lord,p,Motion.THRUST);}
                case 10->{
                    if(age==first){
                        check(battle.blades.playerBlock==time&&p.getHealth()==initial&&lord.hand.follow==null&&
                            battle.blades.checks==0&&battle.blades.openings==0,"ordinary block");
                        lord.setNoAi(true);
                    }
                    if(age>=first+14&&blocked){
                        park(lord,at(9,18),180);park(target,at(0,1),180);advance();
                    }
                }
                case 11->{if(age>=14&&p.isBlocking()&&p.getTicksUsingItem()>=17)start(target,p,Motion.BREAK);}
                case 12->{
                    if(age==first){
                        check(battle.blades.playerBlock==time&&p.getHealth()==initial&&battle.blades.openings==1&&
                            p.getCooldowns().isOnCooldown(Items.SHIELD)&&target.hand.follow==null,"guard breach");
                        target.setNoAi(true);use=false;
                    }
                    if(age>first+20&&broken){
                        trace("EXCHANGE_SHIELD block=true open=true hp="+p.getHealth()+" pairs="+battle.blades.pairs);
                        live=false;exit=true;
                    }
                }
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==1&&c.encounter<0&&p.getInventory().selected==slot&&
                bag.equals(p.getInventory().save(new ListTag())),"battle or inventory restore");
            for(var e:ground.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||
                e.getTags().contains(Battle.MOUNT)),"lingering combatant");
            back=true;
        }
        void photo(Minecraft mc){
            if(!live||mc.level==null||mc.player==null||mc.screen!=null||mc.getOverlay()!=null)return;
            if(!wound&&mc.level.getEntity(targetId) instanceof Soldier t&&t.hurtTime>0&&Math.abs(t.incoming().side())>.62){
                trace("EXCHANGE_WOUND side="+t.incoming().side()+" front="+t.incoming().front());wound=true;
            }
            if(!cut&&mc.level.getEntity(swordId) instanceof Soldier s&&s.gesture()==Motion.REVERSE&&
               s.gestureTime(s.tickCount+mc.getFrameTime())>=4){
                capture("exchange-return");cut=true;
            }
            if(!jab&&mc.level.getEntity(lordId) instanceof Soldier s&&s.gesture()==Motion.JAB&&
               s.gestureTime(s.tickCount+mc.getFrameTime())>=6){
                capture("exchange-point");jab=true;
            }
            if(!use&&!blocked||broken||(int)member(LoweredShield.class,"carrier")!=mc.player.getId())return;
            boolean breach=(boolean)member(LoweredShield.class,"broken");
            float age=mc.level.getGameTime()-(long)member(LoweredShield.class,"contactAt")+mc.getFrameTime();
            if(Exchange.shield(age,breach)<.21f)return;
            if(!breach&&!blocked){capture("exchange-shield");blocked=true;}
            if(breach&&!broken){capture("exchange-open");broken=true;}
        }
        void fail(Throwable ex){if(failure==null)failure="phase="+phase+" page="+page+" "+ex;live=false;}
        void drive(Minecraft mc,Consumer<ServerPlayer> task){
            SurveyTowns.drive(mc,p->{try{task.accept(p);}catch(AssertionError|RuntimeException e){fail(e);}});
        }
        void next(){page++;tick=0;}
        void restore(Minecraft mc){
            mc.options.keyUse.setDown(false);mc.options.keyShift.setDown(false);
            if(camera!=null){mc.options.setCameraType(camera);mc.options.hideGui=hidden;mc.options.fov().set(fov);}
            current=null;
        }
        void run(Minecraft mc){
            if(++tick>(page==3?1300:390))fail(new AssertionError("client timeout"));
            if(failure!=null){trace("EXCHANGE_ERROR "+failure);trace("EXCHANGE_END errors=1");restore(mc);mc.stop();return;}
            switch(page){
                case 0->{if(tick>=16&&mc.screen instanceof CampaignScreen){drive(mc,this::prepare);next();}}
                case 1->{if(tick>=16&&ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    camera=mc.options.getCameraType();hidden=mc.options.hideGui;fov=mc.options.fov().get();
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.fov().set(59);mc.options.hideGui=true;
                    mc.getToasts().clear();drive(mc,this::arrange);next();
                }}
                case 3->{
                    if(tick%20==0)mc.getToasts().clear();
                    mc.options.keyShift.setDown(shift);mc.options.keyUse.setDown(use);
                    if(use&&mc.options.hideGui)mc.options.hideGui=false;
                    if(tap){
                        tap=false;
                        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.order")){
                            KeyMapping.click(key.getKey());break;
                        }
                    }
                    photo(mc);
                    if(exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(tick==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,this::finish);next();}
                }
                case 5->{if(back){
                    check((int)member(LoweredShield.class,"carrier")==-1,"shield pulse left in world");
                    trace("EXCHANGE_END pair=true point=true wound=true stop=true block=true broken=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent event){
        var r=current;
        if(r==null||!r.live||event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(AssertionError|RuntimeException e){r.fail(e);}
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world))current=new Trial();
        var r=current;try{r.run(mc);}catch(AssertionError|RuntimeException e){r.fail(e);}
    }
}
