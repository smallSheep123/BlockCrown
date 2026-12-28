package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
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

/** Fresh campaign only. Real S to vacate the kill zone, crouch-R against
 * exposed infantry, R on each deck station. No writes to machinery, damage,
 * shot clocks, collision results, ammo, or success values. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyHoarding {
    private static volatile Trial current;
    private static CameraType camera;
    private static ArmorStand tripod;
    private static int frames;
    private static boolean hidden;
    private static int page,age;
    private static void check(boolean ok,String issue){if(!ok)throw new AssertionError(issue);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean defending;
        private volatile boolean ready,active,exit,back,walk,crouch,press;
        private volatile int threatened=-1,shown=-1,segments;
        private volatile int wide=-1,framesSaved;
        private Vec3 centre;
        private int mark,hitAt,escapedAt;
        private volatile String error,photo;
        private Battle battle;
        private Siege wall;
        private SiegeGallery gallery;
        private SiegeOil oil;
        private Soldier bow,foot,friend;
        private int phase,since,slot,row,dx;
        private float before,protectedHp;
        private ListTag bag;
        private Vec3 start;
        private Trial(boolean defending){this.defending=defending;}
        private void checkWorld(ServerPlayer p){
            check("hoarding".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch world");
        }
        void setup(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.battles==(defending?1:0)&&c.encounter<0,"ledger");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.troops=new int[]{6,0,0,0};c.renown=80;c.cargo[0]=50;c.gold=2000;c.morale=94;
            c.gear.worn=new int[]{3,3,2,2,0};c.time=96;c.paused=true;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var seat=c.sites.get(1);seat.wall=100;
            if(!defending){
                c.command("invest",0,0);
                check(c.domain.siege==1,"camp "+c.message);
                c.command("siegeTrain",SiegeTrain.POTS,3);
                for(int i=0;i<800&&!c.paused;i++)c.tick();
                check(c.domain.siegeTrain.has(SiegeTrain.POTS),"pot stores "+c.message);
                seat.watch=new int[]{3,0,1,0};
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm");
            }else{
                c.career.realm=0;c.career.rank=6;
                seat.lord=Dominion.HOLDER;seat.work=2;seat.watch=new int[]{5,3,2,0};
                var enemy=Dominion.lord(c,4);
                enemy.count=8;enemy.camp=1;enemy.x=c.x;enemy.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"relief "+c.message);
            }
            Net.sendView(p,c,0);ready=true;
        }
        private Vec3 at(int dx,int dz){return wall.ground.required(wall.x+dx,wall.z+dz);}
        private void face(ServerPlayer p,Vec3 spot,Vec3 subject){
            var d=subject.subtract(spot.add(0,p.getEyeHeight(),0));
            p.connection.teleport(spot.x,spot.y,spot.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void deck(ServerPlayer p,int side){
            var point=new Vec3(wall.x+.5+side*2,wall.y+Citadel.WALK,wall.z-4.68);
            face(p,point,point.add(0,0,-2.75));
        }
        private void park(Soldier s,Vec3 at,float yaw){
            battle.disengage(s);s.hand.stop();s.stopUsingItem();s.setNoAi(true);
            battle.reposition(s,at,yaw);
        }
        private void chooseLane(){
            for(int r=16;r<=25;r++)for(int x=-1;x<=1;x++){
                Vec3 centre=wall.ground.exact(wall.x+x,wall.z-r,true);
                if(centre==null)continue;
                boolean valid=true;
                for(int k=-3;k<=3&&valid;k++){
                    var floor=wall.ground.exact(wall.x+x+k,wall.z-r,true);
                    valid=floor!=null&&floor.y==centre.y;
                }
                if(valid){row=r;dx=x;return;}
            }
            throw new AssertionError("no level demonstration lane");
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"no actual field");
            wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending==defending,"wrong side");
            gallery=wall.gallery;oil=wall.artillery.missiles.oil;
            check((int)member(gallery,"sockets")==7&&gallery.rack.left()==3,"inaccessible catches");
            int n=0;
            for(var s:wall.artillery.men){
                if(!s.friendly()&&s.parapet&&s.role==2&&bow==null)bow=s;
                if(s.friendly()&&s.role==0&&friend==null)friend=s;
                if(!s.friendly()&&!s.parapet&&!s.captain()&&s.role<2&&foot==null)foot=s;
                if(s==bow)park(s,s.position(),180);
                else park(s,at(-11+n%5*2,14+(n++/5)*3),180);
            }
            check(foot!=null&&friend!=null,"absent fighters");
            foot.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
            foot.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            foot.setHealth(160);
            if(!defending){
                check(bow!=null&&bow.parapet&&wall.cart==null&&wall.artillery.pots.left()==4,"archer and pots");
                chooseLane();
                start=at(0,-8);before=p.getHealth();
                face(p,start,start.add(0,11.75,4.5));
            }else{
                check(wall.cart!=null&&wall.ramHull==105,"no real ram");
                deck(p,-1);
                park(foot,at(-2,-23),0);foot.setNoAi(false);
            }
            trace("HOARDING_FIELD defend="+defending+" gate="+wall.x+","+wall.y+","+wall.z+" t="+wall.age);
            since=wall.age;active=true;
        }
        private void next(){phase++;since=wall.age;}
        private void throwOil(ServerPlayer p){
            start=at(dx,-row);
            park(foot,start,180);
            int side=-Hoarding.side(0,foot.file);
            park(friend,at(dx+side*3,-row),0);
            protectedHp=friend.getHealth();before=foot.getHealth();
            face(p,at(dx,-row-11),foot.getBoundingBox().getCenter());next();
        }
        private void assault(ServerPlayer p,int elapsed){
            switch(phase){
                case 0->{
                    if(elapsed<68)return;
                    check(gallery.releases==0&&!gallery.rack.pulling(),"unmanned barrage");
                    bow.setNoAi(false);next();
                }
                case 1->{
                    if(!gallery.rack.pulling())return;
                    check(gallery.working(bow)&&bow.gesture()==Motion.LANYARD&&gallery.rack.left()==3,
                        "independent release");
                    check(gallery.danger()&&wall.status().contains("离开红圈"),"late server warning");
                    threatened=0;walk=true;next();
                }
                case 2->{
                    threatened=elapsed<Hoarding.PULL+Hoarding.FALL+2?elapsed:-1;
                    if(elapsed==14)photo="hoard-warning";
                    if(elapsed>=Hoarding.PULL){
                        check(gallery.releases==1&&gallery.rack.left()==2,"missing drop");
                        bow.setNoAi(true);
                    }
                    if(elapsed==Hoarding.PULL+10)photo="hoard-fall";
                    if(elapsed==Hoarding.PULL+Hoarding.FALL+2){walk=false;threatened=-1;}
                    if(elapsed<36)return;
                    trace("HOARDING_RING firstHud="+shown+" tiles="+segments+" live="+gallery.danger());
                    check(shown>=0&&shown<=5&&segments==8&&!gallery.danger()&&member(gallery,"stone")==null,
                        "warning "+shown+" tiles "+segments);
                    check(gallery.impacts==1&&p.getHealth()==before&&start.z-p.getZ()>3.1&&gallery.hits==0,
                        "failed evasion at "+p.position()+" hp="+p.getHealth());
                    trace("HOARDING_AVOID realS="+(start.z-p.getZ())+" hp="+before+" release="+gallery.releases);
                    crouch=true;next();
                }
                case 3->{if(p.isShiftKeyDown()&&elapsed>=10)throwOil(p);}
                case 4->{
                    if(elapsed<20)return;
                    var preview=wall.artillery.missiles.aimed(null);
                    check(p.isShiftKeyDown()&&preview!=null&&preview.contact().actor()==foot&&
                        !preview.blocked()&&wall.status().contains("友军在旁"),"no caution "+wall.status()+" "+preview);
                    photo="hoard-pot";press=true;next();
                }
                case 5->{
                    if(oil.active()==0)return;
                    check(foot.getHealth()<before&&friend.getHealth()==protectedHp&&wall.artillery.thrown==1&&
                        wall.artillery.pots.left()==3,"bad oil splash");
                    foot.setNoAi(false);crouch=false;next();
                }
                case 6->{
                    if(elapsed==16)photo="hoard-fire";
                    if(elapsed==22){
                        double gap=foot.position().distanceTo(start);
                        check(oil.escaped==1&&oil.attempts==1&&gap>1.22,
                            "no withdrawal attempts="+oil.attempts+" escaped="+oil.escaped+
                            " stuck="+oil.noPath+" delta="+gap+" foot="+foot.position()+" start="+start);
                        trace("HOARDING_OIL attempts="+oil.attempts+" distance="+gap+" friendly="+friend.getHealth());
                    }
                    if(elapsed<65)return;
                    check(friend.getHealth()==protectedHp&&oil.avoiding()==0&&oil.active()==0&&
                        !oil.guide(foot)&&foot.isAlive(),"fire or command leak");
                    // Keep the original, first-person dodge and all its timings.
                    // Spend the second stone on a fresh approach, placing a
                    // stationary shield in the threatened row for comparison.
                    park(foot,at(-12,14),180);
                    park(friend,at(0,-8),0);
                    start=at(0,-9);face(p,start,start.add(0,0,2.4));
                    before=p.getHealth();protectedHp=friend.getHealth();
                    next();
                }
                case 7->{
                    if(elapsed<15)return;
                    check(gallery.rack.left()==2&&gallery.impacts==1,"second shot not available");
                    bow.setNoAi(false);next();
                }
                case 8->{
                    if(!gallery.rack.pulling())return;
                    check(gallery.working(bow)&&gallery.danger()&&wall.status().contains("离开红圈"),
                        "no danger on second approach");
                    var stone=(SiegeCart)member(gallery,"stone");
                    centre=new Vec3(stone.getX(),stone.dropFloor(),stone.getZ());
                    mark=stone.getId();
                    check(p.position().subtract(centre).horizontalDistanceSqr()<4&&
                        friend.position().subtract(centre).horizontalDistanceSqr()<.25,"wrong outlet");
                    threatened=0;walk=true;next();
                }
                case 9->{
                    double d=p.position().subtract(centre).horizontalDistance();
                    threatened=elapsed;
                    if(elapsed>=Hoarding.PULL)bow.setNoAi(true);
                    if(walk&&d>Hoarding.RADIUS+.33){
                        escapedAt=elapsed;walk=false;
                    }
                    // The observer never drives movement. Only detach after
                    // S has carried the player clear of the actual radius.
                    if(!walk&&elapsed<31)wide=elapsed;
                    if(gallery.impacts==2&&hitAt==0){
                        hitAt=elapsed;
                        check(!walk&&p.getHealth()==before&&gallery.hits==1&&friend.getHealth()<protectedHp,
                            "standing / evading damage "+p.getHealth()+" / "+friend.getHealth());
                    }
                    if(elapsed<31)return;
                    wide=-1;threatened=-1;
                    if(elapsed<38)return;
                    check(escapedAt>0&&escapedAt<hitAt&&hitAt<=Hoarding.PULL+Hoarding.FALL+2&&
                        framesSaved>=1&&gallery.releases==2&&gallery.rack.left()==1,"missing second impact "+hitAt);
                    trace("HOARDING_WIDE id="+mark+" frames="+framesSaved+" clear="+escapedAt+" hit="+hitAt+
                        " distance="+d+" hp="+before+" shield="+protectedHp+"->"+friend.getHealth());
                    end();
                }
            }
        }
        private void defence(ServerPlayer p,int elapsed){
            switch(phase){
                case 0->{
                    // A live marcher, close to a real ram. Control the escort's
                    // spacing; only Siege.tick can advance the wheels.
                    if(wall.z-wall.cartZ()>8.4){
                        if(elapsed%6==0)battle.reposition(foot,at(-2,(int)Math.floor(wall.cartZ())-wall.z),0);
                        return;
                    }
                    park(foot,at(6,-16),0);park(friend,at(-2,-8),0);
                    protectedHp=friend.getHealth();
                    check(wall.status().contains("己方挡住"),"own ranks not detected "+wall.status());
                    trace("HOARDING_RAM actual="+(wall.z-wall.cartZ())+" t="+wall.age);
                    press=true;next();
                }
                case 1->{
                    if(elapsed<17)return;
                    check(!press&&!gallery.rack.pulling()&&gallery.rack.left()==3&&friend.getHealth()==protectedHp,
                        "charged for blocked lane");
                    park(friend,at(4,-15),0);park(foot,at(-2,-8),0);
                    next();
                }
                case 2->{
                    if(elapsed<15)return;
                    check(wall.status().contains("西孔")&&wall.status().contains("敌军"),"wrong lane "+wall.status());
                    photo="hoard-west";press=true;next();
                }
                case 3->{
                    if(!gallery.rack.pulling())return;
                    deck(p,0);next();
                }
                case 4->{
                    if(elapsed<22)return;
                    check(gallery.stopped==1&&gallery.rack.left()==3&&wall.status().contains("中孔")&&
                        wall.status().contains("撞车"),"premature ammo or no ram "+wall.status());
                    photo="hoard-centre";press=true;next();
                }
                case 5->{
                    if(gallery.ramHits==0)return;
                    check(gallery.rack.left()==2&&gallery.releases==1&&wall.ramHull==69,"wrong ram damage");
                    trace("HOARDING_HIT hull="+wall.ramHull+" remaining="+gallery.rack.left()+" stopped="+gallery.stopped);
                    deck(p,1);park(foot,at(3,-8),0);
                    before=foot.getHealth();next();
                }
                case 6->{
                    if(gallery.rack.wait(wall.age)>0)return;
                    check(wall.status().contains("东孔"),"east lane "+wall.status());
                    press=true;next();
                }
                case 7->{
                    if(gallery.releases<2)return;
                    park(friend,at(2,-8),0);next();
                }
                case 8->{
                    if(elapsed<21)return;
                    check(gallery.saved==1&&gallery.rack.left()==1&&wall.ramHull==69&&foot.getHealth()==before&&
                        friend.getHealth()==protectedHp,"late friendly crossing");
                    park(friend,at(4,-15),0);park(foot,at(-2,-8),0);
                    deck(p,-1);next();
                }
                case 9->{
                    if(gallery.rack.wait(wall.age)>0)return;
                    before=foot.getHealth();press=true;next();
                }
                case 10->{
                    if(gallery.impacts<2)return;
                    check(gallery.hits>=1&&foot.getHealth()<before&&gallery.rack.left()==0&&
                        wall.ramHull==69&&wall.status().contains("落石已尽"),"last stone "+wall.status());
                    press=true;next();
                }
                case 11->{
                    if(elapsed<18)return;
                    check(gallery.releases==3&&gallery.rack.left()==0&&friend.getHealth()==protectedHp,"reload exploit");
                    trace("HOARDING_STOCK fired="+gallery.releases+" blocked="+gallery.saved+" hurt="+gallery.hits);
                    end();
                }
            }
        }
        private void end(){active=false;exit=true;}
        void observe(ServerPlayer p){
            check(field(p)==battle&&p.level()==wall.level&&!wall.opened,"premature exit");
            int elapsed=wall.age-since;
            check(elapsed<(phase==0?370:180),"stalled "+wall.status()+" shots="+gallery.releases+
                " pulls="+gallery.rack.pulling()+" saved="+gallery.saved+" impacts="+gallery.impacts+
                " drops="+gallery.stopped+" oil="+oil.active()+" guard="+(bow==null?"none":bow.position()));
            if(defending)defence(p,elapsed);else assault(p,elapsed);
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.battles==(defending?2:1)&&c.encounter<0&&field(p)==null&&
                slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            check(!gallery.rack.pulling()&&member(gallery,"stone")==null&&oil.active()==0&&oil.avoiding()==0,"operator left");
            for(var e:wall.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
                e.getTags().contains(Battle.MOUNT)),"uncleared "+e);
            back=true;
        }
        void fail(Throwable ex){
            if(error==null)error="guard="+defending+" phase="+phase+" age="+(wall==null?-1:wall.age)+" "+ex;
            active=false;
        }
        void drive(Minecraft mc,Consumer<ServerPlayer> task){
            SurveyTowns.drive(mc,p->{try{task.accept(p);}catch(AssertionError|RuntimeException ex){fail(ex);}});
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent event){
        var r=current;
        if(r==null||!r.active||event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p))return;
        try{r.observe(p);}catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
    private static void next(){page++;age=0;}
    private static void normal(Minecraft mc){
        if(tripod!=null&&mc.getCameraEntity()==tripod)mc.setCameraEntity(mc.player);
        tripod=null;
    }
    private static void wide(Minecraft mc,Trial r){
        int time=r.wide;
        if(time<0||mc.level==null){normal(mc);return;}
        if(tripod==null){
            var eye=r.centre.add(-6.3,7.1,-6.8);
            var d=r.centre.add(0,1.95,-.4).subtract(eye);
            tripod=new ArmorStand(mc.level,eye.x,eye.y-1.7775,eye.z);
            tripod.xo=tripod.getX();tripod.yo=tripod.getY();tripod.zo=tripod.getZ();
            float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
            tripod.setXRot(tripod.xRotO=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            tripod.setYRot(tripod.yRotO=yaw);
            tripod.yHeadRot=tripod.yHeadRotO=tripod.yBodyRot=tripod.yBodyRotO=yaw;
            mc.setCameraEntity(tripod);frames=0;
        }
        if(++frames<3)return;
        if(time>=26&&r.framesSaved==2){capture("hoard-strike");r.framesSaved++;return;}
        if(time<18||r.framesSaved>=2||r.framesSaved==1&&time<22)return;
        if(mc.level.getEntity(r.mark) instanceof SiegeCart stone&&stone.dropFloor()!=SiegeCart.NO_FLOOR){
            var ring=member(mc.getEntityRenderDispatcher().getRenderer(stone),"warning");
            if(ring==null||(int)member(ring,"count")!=8)return;
            capture(r.framesSaved==0?"hoard-ring":"hoard-impact");
            trace("HOARDING_FRAME n="+(++r.framesSaved)+" t="+time+" y="+(stone.getY()-stone.dropFloor()));
        }
    }
    private static void restore(Minecraft mc){
        normal(mc);
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
        mc.options.keyDown.setDown(false);mc.options.keyShift.setDown(false);
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);page=age=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        var r=current;
        if(++age>(page==3?1700:410))r.fail(new AssertionError("page "+page));
        if(r.error!=null){trace("HOARDING_ERROR "+r.error);trace("HOARDING_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(page){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){r.drive(mc,r::setup);next();}}
                case 1->{if(age>=16&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.drive(mc,r::arrange);next();
                }}
                case 3->{
                    mc.options.keyDown.setDown(r.walk);mc.options.keyShift.setDown(r.crouch);
                    wide(mc,r);
                    int danger=r.threatened;
                    if(r.walk&&danger>=0&&mc.player!=null&&mc.level!=null){
                        // Look down at the escape lane, then back at the
                        // outlet. Backing out is still the actual S key.
                        mc.player.setXRot(danger<17?33:-54);
                        if(r.shown<0){
                            var hud=member(cn.blockcrown.client.ClientEvents.class,"ribbon");
                            if(hud!=null&&member(hud,"mission").toString().contains("离开红圈"))r.shown=danger;
                        }
                        if(r.segments<8)for(var e:mc.level.entitiesForRendering()){
                            if(!(e instanceof SiegeCart stone)||stone.dropFloor()==SiegeCart.NO_FLOOR)continue;
                            Object ring=member(mc.getEntityRenderDispatcher().getRenderer(stone),"warning");
                            if(ring!=null)r.segments=(int)member(ring,"count");
                        }
                    }
                    if(age%20==0)mc.getToasts().clear();
                    if(r.press){r.press=false;SurveyEngines.press(mc);}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){r.drive(mc,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.defending){current=new Trial(true);page=age=0;return;}
                    trace("HOARDING_END S=true R=true oil=true shielded=true ram=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
}
