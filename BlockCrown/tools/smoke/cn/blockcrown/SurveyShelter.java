package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import cn.blockcrown.sim.Hoarding;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;
/** Three physical drops over a live infantryman. Hold by J, then the X
 * charge, then the final catch over an occupied gate. Only the onlookers
 * are parked. The runner is never repositioned after the first order. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyShelter {
    private static volatile Trial current;
    private static int age,scene;
    private static boolean hidden;
    private static CameraType camera;
    private static void check(boolean v,String why){if(!v)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile boolean ready,active,exit,back;
        volatile String error,photo,key;
        volatile int warningId=-1,runnerId=-1,segments,raised;
        volatile boolean seenStep;
        Battle battle;
        Siege wall;
        SiegeGallery gallery;
        Soldier foot,bow,witness;
        ListTag bag;
        float hp;
        int slot,t,last,stage,hull,wood,blows;
        boolean crossed,serverStep;
        Vec3 red;
        void fail(Throwable e){active=false;error=e.toString();}
        void phase(int n){stage=n;last=t;}
        private void checkWorld(ServerPlayer p){
            check("shelter".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch world");
        }
        void setup(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.battles==0&&c.encounter<0,"ledger");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.troops=new int[]{6,0,0,0};c.renown=80;c.cargo[0]=50;c.gold=2000;c.morale=94;
            c.gear.worn=new int[]{3,3,2,2,0};c.time=96;c.paused=true;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var seat=c.sites.get(1);seat.wall=100;
            c.command("invest",0,0);
            check(c.domain.siege==1,"camp "+c.message);
            c.command("siegeTrain",SiegeTrain.POTS,3);
            for(int i=0;i<800&&!c.paused;i++)c.tick();
            check(c.domain.siegeTrain.has(SiegeTrain.POTS),"pot stores "+c.message);
            seat.watch=new int[]{3,0,1,0};
            c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm");
            Net.sendView(p,c,0);ready=true;
        }
        private Vec3 at(int dx,int dz){return wall.ground.required(wall.x+dx,wall.z+dz);}
        private void face(ServerPlayer p,Vec3 spot,Vec3 subject){
            var d=subject.subtract(spot.add(0,p.getEyeHeight(),0));
            p.connection.teleport(spot.x,spot.y,spot.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void park(Soldier s,Vec3 at,float yaw){
            battle.disengage(s);s.hand.stop();s.stopUsingItem();s.setNoAi(true);
            battle.reposition(s,at,yaw);
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"field");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");gallery=wall.gallery;
            check(!wall.defending&&wall.cart==null&&gallery.rack.left()==3&&
                (int)member(gallery,"sockets")==7,"unavailable gallery");
            int n=0;hull=wall.hits();
            for(var s:wall.artillery.men){
                if(!s.friendly()&&s.parapet&&s.role==2&&bow==null)bow=s;
                if(s.friendly()&&s.role==0&&battle.commands(s)){
                    if(foot==null)foot=s;else if(witness==null)witness=s;
                }
                if(s==bow)park(s,s.position(),180);
                else if(s==foot)park(s,at(3,-9),0);
                else park(s,at(-11+n%5*2,14+(n++/5)*3),180);
            }
            check(foot!=null&&bow!=null&&witness!=null,"fixtures");
            foot.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
            foot.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            foot.setHealth(160);hp=foot.getHealth();
            face(p,at(0,-15),at(0,-8));
            active=true;
        }
        String state(){
            return " loc="+foot.position().subtract(wall.x+.5,wall.y,wall.z)+" hp="+foot.getHealth()+
                " order="+battle.fieldOrder(foot)+" alive="+foot.isAlive()+" foe="+bow.position()+
                " rocks="+gallery.releases+"/"+gallery.impacts+" hits="+gallery.hits+
                " moves="+gallery.scatter.attempts+"/"+gallery.scatter.stepped+"/"+gallery.scatter.trapped+
                " gate="+wall.hits()+" blows="+wall.axes.blows;
        }
        void observe(ServerPlayer p){
            int elapsed=++t-last;
            check(field(p)==battle&&foot.isAlive()&&t<900&&elapsed<280,"stalled"+state());
            check(!wall.opened&&!wall.port(),"premature gate");
            if(t==60)SurveyPostern.steady();
            if(t%60==0)trace("SHELTER_TICK t="+t+" stage="+stage+state());
            var flag=(FieldPennant)member(battle,"pennant");
            switch(stage){
                case 0->{if(t>=15){
                    foot.setNoAi(false);key="signal";phase(1);
                }}
                case 1->{
                    if(flag==null||flag.post(foot)==null||flag.arrived()<1||t<70)return;
                    check(battle.fieldOrder(foot)==3&&foot.distanceToSqr(at(0,-8))<3,"hold location"+state());
                    face(p,at(-2,-14),foot.position().add(0,.65,0));
                    bow.setNoAi(false);phase(2);
                }
                case 2->{
                    if(gallery.rack.pulling()&&photo==null&&gallery.rack.due()-wall.age==5)photo="shelter-hold";
                    if(gallery.releases>=1)bow.setNoAi(true);
                    check(battle.signalled(foot)&&battle.fieldOrder(foot)==3&&gallery.scatter.attempts==0,"broke order"+state());
                    if(gallery.impacts==0)return;
                    check(gallery.hits==1&&foot.getHealth()<hp&&foot.distanceToSqr(at(0,-8))<4,"hold lost"+state());
                    trace("SHELTER_HOLD t="+t+state());
                    phase(3);
                }
                case 3->{
                    if(gallery.rack.wait(wall.age)>0)return;
                    bow.setNoAi(false);
                    if(!gallery.rack.pulling())return;
                    check(gallery.working(bow)&&battle.signalled(foot),"no live release");
                    hp=foot.getHealth();red=(Vec3)member(gallery,"chute");
                    runnerId=foot.getId();warningId=((SiegeCart)member(gallery,"stone")).getId();
                    key="charge";phase(4);
                }
                case 4->{
                    if(gallery.releases>=2)bow.setNoAi(true);
                    if(gallery.scatter.moving(foot))crossed=true;
                    if(foot.gesture()==cn.blockcrown.sim.Motion.STEP)serverStep=true;
                    if(elapsed==9)photo="shelter-dodge";
                    if(elapsed==16)photo="shelter-step";
                    if(gallery.impacts<2)return;
                    double distance=foot.position().subtract(red).horizontalDistance();
                    check(!battle.signalled(foot)&&battle.fieldOrder(foot)==0&&crossed&&
                        gallery.scatter.stepped==1&&gallery.scatter.attempts==1&&distance>=Hoarding.RADIUS&&
                        gallery.hits==1&&foot.getHealth()==hp,"failed clearance "+distance+state());
                    check(segments==8&&(raised&1<<4)!=0,"red ring "+segments+" rise="+raised);
                    check(serverStep&&seenStep,"step not visible server="+serverStep+" client="+seenStep+" act="+foot.gesture());
                    trace("SHELTER_STEP t="+t+" distance="+distance+" clientGesture="+seenStep+" tiles="+segments+state());
                    warningId=runnerId=-1;
                    face(p,at(-3,-13),at(0,-2).add(0,.85,0));phase(5);
                }
                case 5->{
                    if(wall.axes.blows<1||gallery.rack.wait(wall.age)>0)return;
                    check(wall.hits()<hull&&!gallery.scatter.moving(foot),"no return"+state());
                    // No actor is moved from the gate. The reserve now stands
                    // under the inner chute to keep the third catch occupied.
                    park(witness,at(0,-6),0);
                    bow.setNoAi(false);phase(6);
                }
                case 6->{
                    if(!gallery.rack.pulling())return;
                    check(gallery.working(bow)&&gallery.rack.left()==1,"wrong crew");
                    wood=wall.hits();blows=wall.axes.blows;phase(7);
                }
                case 7->{
                    if(gallery.releases>=3)bow.setNoAi(true);
                    if(elapsed==12)photo="shelter-axe";
                    if(gallery.impacts<3||wall.axes.blows<=blows)return;
                    check(wall.hits()<wood&&gallery.rack.left()==0&&gallery.scatter.stepped==1&&
                        !gallery.scatter.moving(foot),"failed resumed work"+state());
                    trace("SHELTER_AXE t="+t+state());
                    phase(8);
                }
                case 8->{if(elapsed>15){active=false;exit=true;}}
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.battles==1&&c.encounter<0&&field(p)==null&&
                member(gallery,"stone")==null&&!gallery.scatter.moving(foot),"cleanup");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            back=true;
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=current;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
    private static void drive(Minecraft mc,Trial t,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{try{action.accept(p);}catch(RuntimeException|AssertionError e){t.fail(e);}});
    }
    private static void send(Minecraft mc,String id){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+id)){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("no "+id);
    }
    private static void next(){age=0;scene++;}
    private static void restore(Minecraft mc){
        mc.options.hideGui=hidden;mc.options.setCameraType(camera);
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=scene=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1600:285))r.fail(new AssertionError("scene "+scene));
        if(r.error!=null){
            trace("SHELTER_ERROR stage="+r.stage+" t="+r.t+" "+r.error);SurveyPostern.endSample("SHELTER");trace("SHELTER_END errors=1");
            restore(mc);mc.stop();return;
        }
        try{
            switch(scene){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::setup);next();}}
                case 1->{if(age>=18&&r.ready){SurveyPostern.beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%20==0)mc.getToasts().clear();
                    if(r.runnerId>=0&&!r.seenStep&&mc.level.getEntity(r.runnerId) instanceof Soldier runner)
                        r.seenStep=runner.gesture()==cn.blockcrown.sim.Motion.STEP;
                    if(r.warningId>=0&&r.segments<8&&mc.level.getEntity(r.warningId) instanceof SiegeCart stone){
                        var ring=member(mc.getEntityRenderDispatcher().getRenderer(stone),"warning");
                        if(ring!=null&&(int)member(ring,"entity")==stone.getId()){
                            r.raised=(int)member(ring,"raised");
                            r.segments=(int)member(ring,"count");
                            trace("SHELTER_RED tiles="+r.segments+" raised="+r.raised+" floor="+java.util.Arrays.toString((double[])member(ring,"y")));
                        }
                    }
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.key!=null){String k=r.key;r.key=null;send(mc,k);}
                    if(r.exit){SurveyPostern.returning();Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    SurveyPostern.endSample("SHELTER");
                    trace("SHELTER_END held=true charge=true movement=true resumed=true inventory=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
