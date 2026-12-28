package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Controlled attack then defence in a fresh survey. Activate the actual R
 * binding, observe real pathfinding and the full firepot flight. No changes
 * to gate, rail, progress, apparatus health, completion or reward counters. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyRedoubt {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age,sent;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean defending;
        Trial(boolean guard){defending=guard;}
        volatile String photo,error;
        volatile boolean live,exit,prepared,back;
        volatile int taps,sinceFire=-1,hudAt=-1;
        long lastFrame,slowest;
        int fireFrames,slowAt;
        private final ArrayList<Soldier> runners=new ArrayList<>();
        private ListTag bag;
        private int slot,round,t,openAt=-1,clearAt=-1,raisedAt=-1,launchAt=-1,fireAt=-1,stopped=-1;
        private Battle battle;
        private Siege wall;
        private SiegeRedoubt works;
        private SiegeArtillery.Gun gun;
        private Soldier builder,blocker,thrower;
        private Vec3 near,far;
        private long[] journal;
        private Entrenchment.Line line;
        void fail(Throwable e){if(error==null)error=(defending?"hold ":"storm ")+"t="+t+" "+e;live=false;}
        void safe(ServerPlayer p){
            check("redoubt".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"outside survey");
        }
        void prepare(ServerPlayer p){
            safe(p);var c=CampaignData.get(p).state;
            check(c.seed==143748,"seed");
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            c.renown=80;c.gold=1000;c.cargo[0]=50;c.morale=88;c.paused=true;
            c.gear.worn=new int[]{3,3,2,2,0};c.troops=new int[]{6,2,0,0};
            var castle=Realm.PLACES[1];
            c.setFoot(castle.bx(),castle.bz(),true);
            var seat=c.sites.get(1);seat.wall=100;seat.work=defending?3:0;
            seat.watch=new int[]{6,6,4,0};
            if(defending){
                c.career.realm=0;c.career.rank=6;seat.lord=Dominion.HOLDER;
                c.command("siegeTrain",SiegeTrain.MAGAZINE,3);
                check(c.domain.siegeTrain.fortified(1),"stores");
                var foe=Dominion.lord(c,4);
                foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);check(c.defence()==1,"relief");
            }else{
                c.command("invest",0,0);
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"no attack "+c.message);
            }
            Net.sendView(p,c,0);prepared=true;
        }
        Vec3 at(int dx,int dz){return wall.ground.required(wall.x+dx,wall.z+dz);}
        void face(ServerPlayer p,Vec3 from,Vec3 to){
            var d=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        Vec3 middle(){return new Vec3(line.x()+.5,line.y()+.83,line.z()+.5);}
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");check(wall!=null&&wall.defending==defending,"wrong seat");
            works=wall.redoubt;line=(Entrenchment.Line)member(works,"line");
            check(line!=null,"no safe gate road");
            int away=0,inside=0;
            for(var s:wall.artillery.men){
                s.setNoAi(true);s.getNavigation().stop();
                boolean assault=wall.attacking(s);
                if(!defending&&!assault&&s.inside&&s.role<2&&builder==null){
                    builder=s;battle.reposition(s,works.post(),180);s.setNoAi(false);continue;
                }
                if(!defending&&assault&&runners.size()<3)runners.add(s);
                if(defending&&assault&&thrower==null)thrower=s;
                if(defending&&!assault&&blocker==null)blocker=s;
                int i=assault?away++:inside++;
                var safe=at(i%8-4,assault?-21-i/8:22+i/8);
                battle.reposition(s,safe,assault?0:180);
            }
            if(defending){
                for(var g:wall.artillery.guns)if(g.own())gun=g;
                check(gun!=null&&blocker!=null&&thrower!=null,"missing equipment");
                battle.reposition(blocker,new Vec3(line.x()+.5,line.y(),line.z()+.5),180);
                face(p,works.post(),middle());
            }else{
                check(builder!=null&&runners.size()==3,"missing troops");
                face(p,at(0,-3),new Vec3(wall.x+.5,wall.y+1.5,wall.z+.5));
            }
            trace("REDOUBT_SETUP defence="+defending+" line="+line+" gate="+wall.hits());
            live=true;
        }
        void inspect(ServerPlayer p){
            journal=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray(SiegeRedoubt.SAVED);
            check(journal.length==2*line.wing()+1&&works.bar.up(),"missing recovery journal");
            for(long raw:journal){
                var q=BlockPos.of(raw);
                check(works.contains(q)&&wall.level.getBlockState(q).is(Blocks.SPRUCE_FENCE),"not a barrier "+q);
            }
            for(int d:new int[]{-1,1})for(int i=1;i<=2;i++)for(int k=-2;k<=2;k++){
                int x=line.x()+d*(line.wing()+i),z=line.z()+k;
                check(wall.ground.exact(x,z,true)!=null,"unsafe bypass");
            }
            raisedAt=t;trace("REDOUBT_RAIL t="+t+" timber="+journal.length+" clear=4");
        }
        void attack(ServerPlayer p){
            if(t%80==0)trace("REDOUBT_GATE t="+t+" gate="+wall.hits()+" hp="+works.bar.health()+" builder="+builder.position());
            if(raisedAt<0&&works.bar.up())inspect(p);
            if(!wall.opened){
                if(t%16==12)taps++;
                check(t<405,"gate not broken");return;
            }
            if(openAt<0){
                openAt=t;
                check(works.bar.up()&&works.raised==1&&raisedAt>=0,"no defensive AI assembly");
                builder.setNoAi(true);battle.reposition(builder,at(0,18),180);
                for(int k=0;k<3;k++){
                    var s=runners.get(k);
                    battle.reposition(s,at(k-1,2),0);s.setNoAi(false);
                }
                face(p,at(-3,line.z()-wall.z-3),middle());
                return;
            }
            if(t-openAt==11)photo="redoubt-flank";
            if(clearAt<0){
                for(var s:runners)if(s.getZ()>line.z()+1.3&&works.bar.up()){
                    clearAt=t;
                    trace("REDOUBT_BYPASS t="+t+" runner="+s.position()+" hp="+works.bar.health());
                    face(p,at(0,line.z()-wall.z-2),middle());break;
                }
                check(t-openAt<145&&works.bar.up(),"no open flank "+runners.get(0).position());return;
            }
            if(works.bar.up()&&(t-clearAt)%17==12)taps++;
            if(!works.bar.up()){
                check(works.broken==1&&!p.getPersistentData().getCompound(Battle.BACKUP).contains(SiegeRedoubt.SAVED),"destruction");
                check(taps>=1&&works.attacks>=2,"no actual blows");
                trace("REDOUBT_CUT t="+t+" contacts="+works.attacks);live=false;exit=true;
            }else check(t-clearAt<130,"manual removal");
        }
        void oil(ServerPlayer p){
            int gx=gun.rig.getBlockX(),gz=gun.rig.getBlockZ();
            double y=gun.rig.getY();
            var aim=gun.rig.position().add(0,1.15,0);
            int sign=gx>wall.x?1:-1;
            near=new Vec3(gx+.5-sign*3,y,gz+.5);
            far=new Vec3(gx+.5-sign*6,y,gz+.5);
            face(p,near,aim);
            SiegeProjectiles.Aim shot=null;
            aimLine:for(int side:new int[]{sign,-sign})for(int n=7;n<=11;n++){
                var start=new Vec3(gx+.5+side*n,y,gz+.5);
                battle.reposition(thrower,start,side>0?90:-90);
                var trial=wall.artillery.missiles.aim(thrower,null,aim);
                if(trial!=null&&!trial.blocked()&&trial.contact().rig()==gun.rig){shot=trial;break aimLine;}
            }
            check(shot!=null&&wall.artillery.enemyPots.use(wall.age),"throwing position");
            check(wall.artillery.missiles.launch(shot,thrower,null),"no actual flight");
            launchAt=t;trace("REDOUBT_POT t="+t+" flight="+shot.crossing()+" crew="+near);
        }
        void hold(ServerPlayer p){
            if(t==16)taps++;
            if(t==63){
                check(works.refused==1&&works.bar.available()&&
                        !p.getPersistentData().getCompound(Battle.BACKUP).contains(SiegeRedoubt.SAVED),"occupied rail");
                check(blocker.getHealth()==blocker.getMaxHealth(),"occupant hurt");
                battle.reposition(blocker,at(-4,18),0);
                taps++;
            }
            if(raisedAt<0&&works.bar.up()){
                inspect(p);face(p,at(-3,line.z()-wall.z+3),middle());
            }
            if(raisedAt<0){check(t<152,"second attempt");return;}
            if(t-raisedAt==18)photo="redoubt-rails";
            if(t-raisedAt==34)oil(p);
            if(launchAt<0)return;
            var fires=wall.fires;
            if(fireAt<0){
                if(fires.stalled(gun.rig)){
                    fireAt=t;sinceFire=0;
                    check(gun.hp==50&&fires.ignited==1,"impact "+gun.hp);
                    trace("REDOUBT_FIRE t="+t+" hp="+gun.hp+" msg="+wall.status());
                }else check(t-launchAt<45,"oil missed");return;
            }
            int dt=t-fireAt;sinceFire=dt;
            if(dt==6){
                check(p.distanceToSqr(gun.rig)<20.25&&fires.status()!=null&&fires.status().contains("R 扑救"),"near fire prompt");
                photo="redoubt-countdown";
            }
            if(dt==7)taps++;
            if(dt==15){
                check(hudAt>=0&&hudAt<=5,"late fire HUD +"+hudAt);
                photo="redoubt-fire";
            }
            if(dt==20)face(p,far,gun.rig.position().add(0,1.1,0));
            if(dt==26){
                check(p.distanceToSqr(gun.rig)>=20.25&&fires.status()==null&&fires.stalled(gun.rig),"distant fire");
                photo="redoubt-smoke";
            }
            if(dt==27){
                check(fires.interrupted==1&&fires.stalled(gun.rig),"short job did not interrupt");
                face(p,near,gun.rig.position().add(0,1.1,0));
            }
            if(dt==33)taps++;
            if(dt==49){
                check(p.distanceToSqr(gun.rig)<20.25&&fires.progress()>0&&fires.progress()<100,"near sand progress");
                trace("REDOUBT_DOUSE_VIEW range="+p.distanceTo(gun.rig)+" hud="+wall.status());
                photo="redoubt-sand";
            }
            if(fires.extinguished==1&&stopped<0){
                stopped=gun.hp;
                check(stopped<50&&gun.ammo.left()==6,"damage or false launch");
            }
            if(dt>=86){
                check(stopped>0&&stopped==gun.hp&&!fires.stalled(gun.rig)&&works.bar.up(),"fire not stopped "+wall.status());
                trace("REDOUBT_DOUSED t="+t+" hp="+gun.hp+" cancelled="+fires.interrupted+" ammo="+gun.ammo.left());
                live=false;exit=true;
            }
        }
        void tick(ServerPlayer p){
            check(field(p)==battle,"early exit");
            t++;if(t==28)SurveyPostern.steady();
            if(defending)hold(p);else attack(p);
        }
        void finish(ServerPlayer p){
            safe(p);var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settlement");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            for(long raw:journal)check(wall.level.getBlockState(BlockPos.of(raw)).isAir(),"rail residue");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                    e.getTags().contains(Battle.MOUNT)),"leftover "+e);
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var t=current;
        if(t==null||!t.live||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{t.tick(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> fn){
        SurveyTowns.drive(mc,p->{try{fn.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    private static void next(){scene++;age=0;}
    /** Frame-to-frame wall clock. Include capture ticks, exclude loading
     * and the gate scenes outside the point-blank impact interval. */
    @SubscribeEvent public static void impactFrames(TickEvent.RenderTickEvent event){
        var r=current;
        if(r==null||!r.defending||scene!=3||event.phase!=TickEvent.Phase.END)return;
        int dt=r.sinceFire;
        if(dt>26)return;
        long now=System.nanoTime();
        if(dt>=0&&r.lastFrame!=0){
            long interval=now-r.lastFrame;
            if(interval>r.slowest){r.slowest=interval;r.slowAt=dt;}
            r.fireFrames++;
        }
        r.lastFrame=now;
    }
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=scene=sent=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1150:320))r.fail(new AssertionError("stage "+scene));
        if(r.error!=null){trace("REDOUBT_ERROR "+r.error);SurveyPostern.endSample("REDOUBT");trace("REDOUBT_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(scene){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=20&&r.prepared){SurveyPostern.beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%15==0)mc.getToasts().clear();
                    while(sent<r.taps){SurveyEngines.press(mc);sent++;}
                    if(r.sinceFire>=0&&(r.hudAt<0||r.photo!=null)){
                        var hud=member(cn.blockcrown.client.ClientEvents.class,"ribbon");
                        String task=hud==null?"":member(hud,"mission").toString();
                        if(r.hudAt<0&&task.contains("扑救"))r.hudAt=r.sinceFire;
                        if(r.photo!=null)trace("REDOUBT_FRAME name="+r.photo+" dt="+r.sinceFire+" first="+r.hudAt+" HUD="+task);
                    }
                    if(r.photo!=null){String k=r.photo;r.photo=null;capture(k);}
                    if(r.exit){SurveyPostern.returning();Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    SurveyPostern.endSample(r.defending?"REDOUBT_FIRE":"REDOUBT_RAIL");
                    if(!r.defending){current=new Trial(true);age=scene=sent=0;return;}
                    trace("REDOUBT_IMPACT dt=0..26 frameN="+r.fireFrames+" maxMs="+r.slowest/1e6+" at="+r.slowAt);
                    trace("REDOUBT_END attack=true guard=true oil=true bypass=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
