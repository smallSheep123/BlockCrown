package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.GateControl;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Strategy;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** The same disposable town sees different final ticks. The fixture skips
 * only idle time before the last minute. No outcome, tally, crest progress,
 * strategic clock advance, inventory restore or guard loss is injected. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyReliefWatch {
    private static final int END=GateControl.WATCH_SECONDS*20;
    private static final int HERE=1;
    private enum Wave { CLOSED, BREACHED, CLEARED, FALLEN, WOUNDED, WITHDRAW }
    private static CameraType camera;
    private static boolean hidden;
    private static int age,page;
    private static volatile Run run;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Run {
        final String world=Survey.scratch;
        volatile boolean ready,active,over,back,tap;
        volatile String error,photo;
        volatile Net.Field hud;
        volatile Wave wave=Wave.CLOSED;
        private CompoundTag initial;
        private ListTag bag;
        private int slot,time,silver,wear;
        private float health;
        private double x,z;
        private int[] cargo;
        private final ArrayList<Soldier> enemies=new ArrayList<>();
        private Battle battle;
        private Siege wall;
        private boolean late,clock;
        private boolean held(){return wave==Wave.CLOSED||wave==Wave.BREACHED;}
        private boolean occupy(){return wave==Wave.BREACHED||wave==Wave.FALLEN;}
        private void fail(Throwable t){
            if(error==null)error=wave+" age="+age+" elapsed="+(battle==null?-1:battle.time())+" "+t;
            active=false;
        }
        void drive(Minecraft mc,Consumer<ServerPlayer> work){
            SurveyTowns.drive(mc,p->{try{work.accept(p);}catch(AssertionError|RuntimeException e){fail(e);}});
        }
        private void verify(ServerPlayer p){
            var server=p.getServer();
            check(server!=null&&"reliefwatch".equals(System.getProperty("blockcrown.survey"))&&
                world!=null&&world.startsWith("Survey")&&world.equals(Survey.scratch)&&
                server.isSingleplayerOwner(p.getGameProfile())&&p.level()==server.overworld()&&
                p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                !p.getPersistentData().contains(Battle.BACKUP)&&field(p)==null,"not a disposable world");
        }
        void prepare(ServerPlayer p){
            verify(p);
            var data=CampaignData.get(p);
            check(data!=null&&data.state.seed==143748&&data.state.paused&&data.state.encounter<0&&
                !data.state.mission.active(),"initial campaign");
            if(initial==null){
                check(data.state.battles==0,"fresh campaign");
                initial=data.save(new CompoundTag());slot=p.getInventory().selected;
                bag=p.getInventory().save(new ListTag());health=p.getHealth();
            }
            data=CampaignData.load(initial.copy());
            p.getServer().overworld().getDataStorage().set("blockcrown_"+p.getStringUUID(),data);
            check(CampaignData.get(p)==data,"reload");
            var c=data.state;
            c.time=95;c.career.realm=0;c.career.rank=6;c.gear.color=0;c.renown=60;c.gold=895;c.morale=87;
            c.troops=new int[]{2,3,0,0};c.roster.people(c);
            var site=Realm.PLACES[HERE];c.setFoot(site.bx(),site.bz(),true);
            var s=c.sites.get(HERE);s.lord=Dominion.HOLDER;s.wall=81;s.watch=new int[]{0,3,0,0};
            var party=Dominion.lord(c,4);
            party.count=7;party.camp=HERE;party.x=c.x;party.y=c.y;party.path.clear();
            party.expedition=false;party.intent=Strategy.ORDER;party.readyAt=c.time;
            c.command("relieve",HERE,0);
            check(c.defence()==HERE&&c.opposition()==7,"no encounter "+c.message);
            time=c.time;x=c.x;z=c.y;silver=c.gold;cargo=c.cargo.clone();
            data.setDirty();Net.sendView(p,c,0);
            late=clock=false;tap=false;hud=null;enemies.clear();ready=true;
        }
        static void hurt(Soldier target,Soldier attacker){
            target.stopUsingItem();target.invulnerableTime=0;
            target.hurt(attacker.damageSources().mobAttack(attacker),500);
            check(!target.isAlive()&&target.getHealth()<=0,"survivor "+target);
        }
        static void skipIdle(Battle battle,int ticks){
            try{
                var f=Battle.class.getDeclaredField("elapsed");f.setAccessible(true);f.setInt(battle,END-ticks);
            }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
        }
        private Soldier witness;
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing field");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending&&!wall.opened&&wall.objective.percent()==0,"unsealed watch");
            List<Soldier> friends=new ArrayList<>(),watch=new ArrayList<>();
            for(var actor:(List<Soldier>)member(battle,"men")){
                actor.getNavigation().stop();actor.setNoAi(true);actor.stopUsingItem();
                if(!actor.friendly())enemies.add(actor);
                else if(actor.watchman)watch.add(actor);
                else friends.add(actor);
            }
            check(friends.size()==5&&watch.size()==3&&enemies.size()==7,"deployment");
            witness=watch.get(0);
            hurt(enemies.get(6),witness);
            hurt(enemies.get(5),witness);
            hurt(watch.get(2),enemies.get(0));
            hurt(friends.get(1),enemies.get(0));
            if(occupy()){
                wall.damage(wall.hits());
                check(wall.opened,"gate did not break");
                int row=-4;
                for(var group:List.of(watch,friends))for(var s:group)if(s.isAlive()){
                    var here=wall.ground.required(wall.x+row++,wall.z+4);
                    battle.reposition(s,here,0);
                }
                var pylon=wall.ground.required(wall.x,wall.z+14);
                battle.reposition(enemies.get(0),pylon,180);
                var eye=wall.ground.required(wall.x+8,wall.z+15);
                var d=pylon.add(0,1,0).subtract(eye.add(0,p.getEyeHeight(),0));
                p.connection.teleport(eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                        (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
                p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
            }else wall.damage(17);
            wear=wall.damageToWall();
            int budget=occupy()?GateControl.HOLD-(wave==Wave.BREACHED?1:0):80;
            skipIdle(battle,budget);
            trace("RELIEF_WATCH_ENTER "+wave+" now="+battle.time()+" limit="+END+" seconds="+budget/20.0+
                " gate="+wall.hits()+" wear="+wear+" strategic="+time);
            active=true;
        }
        void step(ServerPlayer p){
            if(field(p)==null){active=false;over=true;return;}
            int left=END-battle.time();
            check(field(p)==battle&&left>=0&&CampaignData.get(p).state.time==time,"clock overrun");
            if(hud!=null&&hud.mode()==Net.Field.HOLD&&hud.clock()>0&&hud.clock()<=3)clock=true;
            if(occupy()&&left==36){
                check(wall.objective.percent()>80,"not claiming ground "+wall.objective.percent());
                if(wave==Wave.BREACHED)photo="reliefwatch-crest";
            }
            if(wave==Wave.WITHDRAW){
                if(left==50)tap=true;
                if(!late&&left<42&&(int)member(battle,"confirmUntil")>battle.time()){tap=true;late=true;}
            }
            if(left!=0)return;
            late=true;
            if(wave==Wave.CLEARED){
                for(var s:enemies)if(s.isAlive())hurt(s,witness);
            }else if(wave==Wave.WOUNDED){
                p.invulnerableTime=0;p.hurt(p.damageSources().genericKill(),512);
                check(battle.down,"no player injury");
            }else if(wave==Wave.BREACHED)check(wall.objective.percent()==99,"claim did not reach 239");
            else check(wave==Wave.CLOSED,"missed earlier outcome");
        }
        void finish(ServerPlayer p){
            verify(p);
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag()))&&
                Math.abs(p.getHealth()-health)<.01f,"inventory and health");
            check(clock&&(wave==Wave.FALLEN?battle.time()==END:late),"clock or precedence "+battle.time());
            var data=CampaignData.get(p);
            var c=data.state;var s=c.sites.get(HERE);var report=c.fieldRecord;var party=Dominion.lord(c,4);
            check(c.time==time&&c.battles==1&&c.encounter<0&&c.paused&&report.valid()&&report.number()==1,"settlement");
            check(c.count()==4&&report.dead()+report.wounded()+report.captured()==1,"own casualty");
            check(report.repulsed()==held()&&report.won()==(wave==Wave.CLEARED)&&
                wall.objective.taken()==(wave==Wave.FALLEN),"wrong result "+report.title());
            if(held()){
                check(c.career.wounds==0&&c.x==x&&c.y==z&&c.here==HERE&&party.count==5&&
                    c.victories==0&&s.guards()==2&&s.lord==Dominion.HOLDER&&s.wall==81-wear&&
                    party.readyAt==time+6*Campaign.PER_HOUR&&c.gold==silver&&Arrays.equals(cargo,c.cargo)&&
                    !c.spoils.can(report)&&c.battleNotice(),"holding "+c.message);
                var after=CampaignData.load(data.save(new CompoundTag())).state;
                after.command("relieve",HERE,0);
                check(after.encounter<0&&after.fieldRecord.repulsed()&&after.battles==1&&
                    after.fieldRecord.summary().equals(report.summary()),"replayed watch");
            }else if(wave==Wave.CLEARED){
                check(c.victories==1&&party.count==0&&c.gold>silver&&c.here==HERE,"final kill lost");
            }else{
                check(c.career.wounds>0&&c.here!=HERE&&c.gold<silver&&
                    (s.faction==2)==(wave==Wave.FALLEN)&&report.title().equals(wave==Wave.WITHDRAW?"撤军":"战败"),
                    "not defeated "+c.message);
            }
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                e.getTags().contains(Battle.MOUNT)),"entity retained "+e);
            trace("RELIEF_WATCH_RETURN "+wave+" tick="+battle.time()+" result="+report.title()+
                " claim="+wall.objective.percent()+" foes="+party.count+" owners="+s.faction+" silver="+c.gold+
                " location="+c.here+" watch="+s.guards()+" inventory=true clock="+c.time);
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=run;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.step(p);}catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
    private static void press(Minecraft mc){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.map")){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("M unbound");
    }
    private static void next(){page++;age=0;}
    private static void restore(Minecraft mc){mc.options.setCameraType(camera);mc.options.hideGui=hidden;run=null;}
    static void tick(Minecraft mc){
        if(run==null||!run.world.equals(Survey.scratch)){
            run=new Run();camera=mc.options.getCameraType();hidden=mc.options.hideGui;page=age=0;
        }
        var r=run;
        if(++age>(page==3?560:320))r.fail(new AssertionError("page "+page));
        if(r.error!=null){
            trace("RELIEF_WATCH_ERROR "+r.error);trace("RELIEF_WATCH_END errors=1");restore(mc);mc.stop();return;
        }
        try{
            switch(page){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){r.drive(mc,r::prepare);next();}}
                case 1->{if(r.ready&&age>=16){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.drive(mc,r::arrange);next();
                }}
                case 3->{
                    var hud=member(ClientEvents.class,"ribbon");
                    if(hud!=null)r.hud=(Net.Field)member(hud,"state");
                    if(r.tap){r.tap=false;press(mc);}
                    if(r.photo!=null){String image=r.photo;r.photo=null;capture(image);}
                    if(r.over&&mc.screen instanceof CampaignScreen){r.drive(mc,r::finish);next();}
                }
                case 4->{if(r.back&&age>=12&&mc.screen instanceof CampaignScreen map){
                    var state=(Campaign)member(map,"c");
                    check(state.fieldRecord.repulsed()==r.held()&&state.time==r.time,"unsynced report");
                    if(r.wave==Wave.CLOSED)capture("reliefwatch-map");
                    if(r.wave==Wave.BREACHED)map.showPage((int)member(CampaignScreen.class,"FIELD_RECORD"));
                    next();
                }}
                case 5->{
                    if(age==9&&r.wave==Wave.BREACHED)capture("reliefwatch-report");
                    if(age<15)return;
                    if(r.wave==Wave.WITHDRAW){
                        trace("RELIEF_WATCH_END intact=true partial=true cleared=true overrun=true down=true M=true restored=true errors=0");
                        restore(mc);Survey.complete(mc);return;
                    }
                    r.wave=Wave.values()[r.wave.ordinal()+1];
                    r.over=r.ready=r.back=false;page=age=0;
                }
            }
        }catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
}
