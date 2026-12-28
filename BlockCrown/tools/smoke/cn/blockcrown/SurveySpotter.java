package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeTrain;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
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
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Independent scratch-world crossing tests for J fire control. The
 * moving blocker is a real friendly soldier, never an artificial hit
 * result. All firing and ammo changes go through registered key mappings. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveySpotter {
    private static volatile Run current;
    private static CameraType camera;
    private static boolean hidden;
    private static int stage,age,sent,manual;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Run {
        final String world=Survey.scratch;
        final boolean defence;
        volatile boolean ready,active,exit,back;
        volatile int keys,bash;
        volatile String photo,error;
        Battle battle;
        Siege wall;
        SiegeArtillery guns;
        SiegeArtillery.Gun own,other;
        BatterySignals orders;
        Soldier friend,operator;
        Vec3 safe,lane;
        float healthy;
        int battles,initial,slot,clock,placed=-1,released=-1;
        boolean interrupted;
        ListTag bag;
        Run(boolean defence){this.defence=defence;}
        void fail(Throwable ex){if(error==null)error=(defence?"guard ":"assault ")+clock+" "+ex;active=false;}
        Campaign state(ServerPlayer p){
            check("spotter".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"not the scratch world");
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.encounter<0,"wrong campaign");
            return c;
        }
        void prepare(ServerPlayer p){
            var c=state(p);
            if(!defence){
                check(c.battles==0&&c.time<120,"not new");
                p.getInventory().setItem(5,new ItemStack(Items.IRON_NUGGET,5));
                c.time=63;
            }
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;battles=c.battles;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            c.troops=new int[]{8,0,0,0};c.renown=80;c.gold=2400;c.cargo[0]=48;
            c.morale=89;c.gear.worn=new int[]{3,3,2,2,0};
            var site=c.sites.get(1);site.wall=100;
            if(!defence){
                c.command("invest",0,0);
                check(c.domain.siege==1,"no siege "+c.message);
                c.command("siegeTrain",SiegeTrain.ENGINE,3);
                for(int i=0;i<550&&!c.paused;i++)c.tick();
                check(c.domain.siegeTrain.has(SiegeTrain.ENGINE),"gun not built");
                site.watch=new int[]{4,0,0,0};
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"no storm");
            }else{
                c.career.realm=0;c.career.rank=6;
                site.lord=Dominion.HOLDER;site.work=3;site.watch=new int[]{6,6,4,0};
                c.command("siegeTrain",SiegeTrain.MAGAZINE,3);
                check(c.domain.siegeTrain.fortified(1),"fortification");
                var foe=Dominion.lord(c,4);
                foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"relief");
            }
            Net.sendView(p,c,0);ready=true;
        }
        void face(ServerPlayer p,Vec3 eye,Vec3 aim){
            Vec3 d=aim.subtract(eye.add(0,p.getEyeHeight(),0));
            p.connection.teleport(eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        void place(ServerPlayer p){
            battle=field(p);check(battle!=null&&!battle.town&&p.level().dimension()==Battle.DIM,"wrong field");
            wall=(Siege)member(battle,"siege");guns=wall.artillery;orders=guns.signals;
            for(var g:guns.guns)if(g.own())own=g;else other=g;
            check(wall.defending==defence&&own!=null&&own.crew!=null&&battle.commands(own.crew),"no commandable crew");
            operator=own.crew;
            initial=own.ammo.left();
            int row=0;
            for(Soldier s:guns.men)if(s!=own.crew){
                s.setNoAi(true);s.getNavigation().stop();
                if(!defence&&s.friendly()){
                    var reserve=wall.ground.required(wall.x-13+row++,wall.z-37);
                    battle.reposition(s,reserve,0);
                    friend=s;safe=reserve;healthy=s.getHealth();
                }
            }
            if(!defence){
                lane=wall.ground.required(wall.x,wall.z-1);
                face(p,wall.ground.required(wall.x-4,wall.z-19),new Vec3(wall.x+.5,wall.y+.56,wall.z+.13));
                var sight=guns.missiles.designated();
                check(sight!=null&&sight.block()!=null&&wall.atDoor(sight.block())&&p.distanceToSqr(own.rig)>81,
                        "no visible door "+sight);
                for(int i=0;i<3;i++)battle.groupOrder();
                check(!battle.receivesOrder(own.crew),"wrong-group drill");
            }else{
                check(other!=null&&other.intact(),"no enemy rig");
                int x=own.rig.getBlockX()-2,z=wall.z-2;
                int y=wall.ground.atlas.column(x,z).bed()+1+Citadel.WALK;
                while(y<wall.y+Citadel.WALK+10&&!wall.level.getBlockState(new BlockPos(x,y,z)).isAir())y++;
                face(p,new Vec3(x+.5,y,z+.5),other.rig.position().add(0,1.10,0));
                var sight=guns.missiles.designated();
                check(sight!=null&&sight.rig()==other.rig&&p.distanceToSqr(own.rig)<20,"no visible enemy engine "+sight);
            }
            trace("SPOTTER_PLACE defence="+defence+" stock="+initial+" eye="+p.position()+" rig="+own.rig.position());
            active=true;
        }
        void attack(){
            if(clock==11)keys++;
            if(clock==35){
                check(member(battle,"pennant")!=null&&orders.accepted==0&&own.ammo.left()==initial,"mounted order reached infantry");
                battle.groupOrder();check(battle.receivesOrder(own.crew),"group wrap");keys++;
            }
            if(clock>61)check(orders.accepted>0,"command missed "+wall.status());
            if(placed<0&&own.pulling()){
                check(orders.directed(own),"not ordered");
                placed=clock;
                trace("SPOTTER_PULL t="+clock+" lane="+lane+" "+wall.status());
            }
            if(placed<0)return;
            int t=clock-placed;
            if(t==4){
                battle.reposition(friend,lane,180);
                var laid=(SiegeProjectiles.Aim)member(own,"laid");
                var blocked=guns.missiles.sweep(own.crew,own.rig,laid.arc());
                check(blocked!=null&&blocked.blocked()&&blocked.contact().actor()==friend,"blocker outside trajectory "+blocked);
            }
            if(t==16){
                check(orders.held==1&&orders.rounds==0&&!own.pulling()&&own.ammo.left()==initial,"early consumption");
                trace("SPOTTER_WAIT stock="+own.ammo.left()+" "+wall.status());
            }
            if(t==22)photo="spotter-yield"; // let the next ordinary HUD report reach the observer
            if(t==25)battle.reposition(friend,safe,0);
            if(released<0&&orders.rounds==1){
                check(orders.accepted==1&&own.ammo.left()==initial-1,"retry did not fire exactly once");
                released=clock;
            }
            if(released<0)return;
            int delta=clock-released;
            if(delta==7){
                check(guns.missiles.active()>0,"no flight");
                battle.reposition(friend,lane,180);
            }
            check(friend.getHealth()==healthy,"friendly fire");
            if(delta==52){
                check(guns.missiles.active()==0&&wall.hits()==wall.max&&guns.gateHits==0,"blast through friendly");
                interrupted=true;
                trace("SPOTTER_SHIELD hp="+friend.getHealth()+" door="+wall.hits());
                battle.reposition(friend,safe,0);keys++;
            }
            if(delta==75){
                check(orders.accepted==2&&orders.directed(own)&&own.ammo.remaining(wall.age)>0,"reload queue");
                photo="spotter-door";
            }
            if(guns.gateHits>0){
                check(interrupted&&orders.rounds==2&&guns.volleys==2&&guns.launched==0&&own.ammo.left()==initial-2&&
                        wall.hits()==wall.max-47&&guns.gateHits==1,"gate damage or stock");
                finish();
            }
        }
        void defend(){
            if(clock==21)keys++;
            if(clock>46)check(orders.accepted>0,"no distant command");
            if(placed<0&&own.pulling())placed=clock;
            if(placed>=0){
                int step=clock-placed;
                if(step==3){
                    check(orders.directed(own)&&own.rig.tender()==operator.getId(),"missing first pull");
                    battle.order(3);
                }
                if(step==8){
                    check(!orders.directed(own)&&!own.pulling()&&own.rig.tender()==0&&own.crew==operator&&
                        !guns.crewing(operator)&&orders.rounds==0&&own.ammo.left()==initial,"hold lost gunner or spent stone");
                    battle.order(0);
                }
                if(step==24){
                    check(guns.crewing(operator)&&own.attended()&&own.crew==operator&&
                        orders.accepted==1&&!orders.directed(own)&&guns.volleys==0,"crew did not resume");
                    trace("SPOTTER_REARM operator="+operator.getId()+" remaining="+own.ammo.left());
                    keys++;
                }
            }
            if(orders.rounds==1&&released<0)released=clock;
            if(released<0)return;
            int t=clock-released;
            if(t==51){
                check(other.hp==43&&own.ammo.left()==initial-1&&guns.volleys==1,"countershot did not hit "+other.hp);
                keys++;
            }
            if(t==77){
                check(orders.directed(own)&&orders.accepted==3,"no second assignment");
                photo="spotter-target";
            }
            if(t==112||t==116)bash++;
            if(!other.intact()){
                check(guns.launched==1&&orders.rounds==1&&guns.volleys==1&&!orders.directed(own)&&
                        own.ammo.left()==initial-2&&guns.destroyed==1,"manual takeover double charged");
                finish();
            }
        }
        void observe(ServerPlayer p){
            if(p!=wall.hero)return;
            clock++;
            check(clock<415&&field(p)==battle&&!wall.opened,"stalled "+wall.status()+" rounds="+orders.rounds+
                    " stock="+own.ammo.left()+" requests="+orders.accepted+" role="+own.crew);
            if(defence)defend();else attack();
        }
        void finish(){
            trace("SPOTTER_ROUND defence="+defence+" issued="+orders.accepted+" rounds="+orders.rounds+
                    " blocked="+orders.held+" player="+guns.launched+" left="+own.ammo.left());
            active=false;exit=true;
        }
        void verify(ServerPlayer p){
            var c=state(p);
            check(c.battles==battles+1&&field(p)==null&&guns.missiles.active()==0&&orders.status()==null,"settlement or marks");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                    e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void observe(TickEvent.PlayerTickEvent event){
        Run r=current;
        if(r==null||!r.active||event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Run r,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}});
    }
    private static void direct(Minecraft mc){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.signal")){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing signal mapping");
    }
    private static void next(){stage++;age=0;}
    private static void start(boolean defending){stage=age=sent=manual=0;current=new Run(defending);}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            start(false);camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Run r=current;
        if(++age>(stage==3?900:360))r.fail(new AssertionError("timeout stage="+stage));
        if(r.error!=null){
            trace("SPOTTER_ERROR "+r.error);trace("SPOTTER_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=18&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();drive(mc,r,r::place);next();
                }}
                case 3->{
                    if(sent<r.keys){direct(mc);sent++;}
                    if(manual<r.bash){SurveyEngines.press(mc);manual++;}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==9&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::verify);next();}
                }
                case 5->{if(r.back){
                    if(!r.defence)start(true);
                    else{
                        trace("SPOTTER_END J=true permission=true guard=true retry=true stock=true takeover=true restored=true errors=0");
                        restore(mc);Survey.complete(mc);
                    }
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
