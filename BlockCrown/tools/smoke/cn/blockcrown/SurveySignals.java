package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** The server chooses the actual ray, living archers and ground slots.
 * The observer aims; inputs are the user's registered signal key. In the
 * second battle the AI alone has to raise, climb, relieve and contest. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveySignals {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age,sent;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean siege;
        Trial(boolean siege){this.siege=siege;}
        volatile String photo,error;
        volatile boolean live,exit,prepared,back;
        volatile int taps;
        private ListTag bag;
        private int slot,round,t,markAt=-1,rallyAt=-1,best;
        private Battle battle;
        private FieldGround ground;
        private Siege wall;
        private Soldier target,other,borrowed;
        private Soldier climber;
        private ItemStack sword,shield;
        private Soldier retreat;
        private ItemStack carried,carriedShield;
        private volatile boolean closeup;
        private int grip=-1;
        private boolean recovered;
        private final ArrayList<Soldier> foot=new ArrayList<>(),bows=new ArrayList<>();
        private Vec3 eye;
        private boolean hit,relay;
        private int x=7025,z=5236;
        void fail(Throwable e){if(error==null)error=(siege?"wall ":"field ")+"t="+t+" "+e;live=false;}
        void checkWorld(ServerPlayer p){
            check("signals".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a fresh drill world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748,"seed");
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            c.renown=80;c.gold=1000;c.cargo[0]=50;c.morale=88;c.paused=true;
            c.gear.worn=new int[]{3,3,2,2,0};
            if(siege){
                c.troops=new int[]{7,8,0,0};
                var castle=Realm.PLACES[1];
                c.setFoot(castle.bx(),castle.bz(),true);
                var seat=c.sites.get(1);seat.wall=100;seat.work=3;
                c.command("invest",0,0);
                c.command("siegeTrain",SiegeTrain.LADDERS,3);
                for(int step=0;step<800&&!c.paused;step++)c.tick();
                c.command("siegeTrain",SiegeTrain.WEST,2);
                check(c.domain.siegeTrain.has(SiegeTrain.LADDERS)&&
                        c.domain.siegeTrain.assaultPlan()==SiegeTrain.WEST,"no ladder company "+c.message);
                seat.watch=new int[]{0,0,4,0};
                c.command("storm",0,0);
                check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm "+c.message);
            }else{
                c.troops=new int[]{3,0,4,0};
                c.setFoot(x,z,false);
                var foe=Dominion.lord(c,0);
                foe.count=6;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
                c.encounter=c.parties.indexOf(foe);
            }
            Net.sendView(p,c,0);prepared=true;
        }
        Vec3 at(int dx,int dz){return ground.required(x+dx,z+dz);}
        void face(ServerPlayer p,Vec3 from,Vec3 to){
            var d=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                    (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        void dummy(Soldier s,Vec3 at){
            battle.reposition(s,at,180);
            s.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
            s.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            s.setHealth(160);
        }
        void faceGround(ServerPlayer p){
            for(int i=9;i<=15;i++)for(int j=4;j<=10;j++){
                Vec3 destination=at(-i,j);
                var hit=ground.level.clip(new ClipContext(eye.add(0,1.62,0),destination.add(0,-.02,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
                if(hit.getType()!=HitResult.Type.BLOCK||hit.getDirection()!=Direction.UP||
                        destination.distanceToSqr(hit.getLocation())>1)continue;
                face(p,eye,destination.add(0,-.02,0));
                trace("SIGNALS_SIGHT origin="+eye+" flag="+destination);return;
            }
            throw new AssertionError("no clear ground");
        }
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            ground=new FieldGround(p.serverLevel(),143748);
            var men=(List<Soldier>)member(battle,"men");
            if(siege){
                wall=(Siege)member(battle,"siege");
                check(wall!=null&&!wall.defending,"assault missing");
                x=wall.x;z=wall.z;
                // Leave a real sentry on the eastern parapet, free the western
                // approach. Neither ladders nor climbing are scripted here.
                for(var s:men)if(!s.friendly()&&s.parapet&&s.getX()<x)s.setNoAi(true);
                face(p,at(-26,-12),new Vec3(x-18.5,wall.y+8,z-4));
                trace("SIGNALS_WALL attack="+men.size()+" gate="+wall.max);
            }else{
                battle.order(3);battle.groupOrder();
                int n=0;
                for(var s:men){
                    s.getNavigation().stop();s.setNoAi(true);
                    if(s.friendly()){
                        if(s.role==2)bows.add(s);else foot.add(s);
                    }else if(!s.isPassenger()&&s.role!=2&&target==null)target=s;
                    else if(!s.isPassenger()&&s.role!=2&&other==null)other=s;
                    else battle.reposition(s,at(22,25+n++),180);
                }
                check(foot.size()==3&&bows.size()==4&&other!=null&&target!=null,"field members");
                borrowed=bows.get(3);borrowed.auxiliary=true;
                check(!battle.commands(borrowed),"fixture requires an independent allied archer");
                dummy(target,at(0,17));dummy(other,at(10,12));
                for(int i=0;i<3;i++){
                    Soldier man=foot.get(i);
                    battle.reposition(man,at(3+i*2,0),0);man.setNoAi(false);
                }
                for(int i=0;i<4;i++)battle.reposition(bows.get(i),at(-5+i*3,-6),0);
                eye=at(0,-1);faceGround(p);
            }
            live=true;
        }
        void siegeTick(ServerPlayer p){
            var ladders=wall.ladders;
            if(climber==null){
                for(var s:wall.artillery.men)if(s.isAlive()&&s.getX()<x&&s.gesture()==Motion.CLIMB&&s.onClimbable()&&
                        s.getY()>ground.atlas.column(s.getBlockX(),s.getBlockZ()).floor()+2.4){
                    climber=s;grip=t;
                    sword=s.getMainHandItem().copy();shield=s.getOffhandItem().copy();
                    check(!sword.isEmpty(),"missing climber weapon");
                    face(p,at(s.getBlockX()-x-3,-7),s.position().add(0,1.66,0));
                    closeup=true;
                    trace("SIGNALS_GRIP t="+t+" at="+s.position()+" items="+sword+"/"+shield);
                    break;
                }
            }else{
                if(t==grip+6)photo="signals-grip";
                if(t==grip+12){
                    closeup=false;
                    face(p,at(-26,-12),new Vec3(x-18.5,wall.y+8,z-4));
                }
                if(!recovered&&(climber.parapet||!climber.isAlive())){
                    check(climber.gesture()!=Motion.CLIMB&&ItemStack.isSameItemSameTags(sword,climber.getMainHandItem())&&
                            ItemStack.isSameItemSameTags(shield,climber.getOffhandItem()),"climber gear lost");
                    recovered=true;trace("SIGNALS_GRIP_END t="+t+" parapet="+climber.parapet);
                }
            }
            if(t%90==0)trace("SIGNALS_WALL_TICK t="+t+" gate="+wall.hits()+" raised="+ladders.raised+
                    " landed="+ladders.landed+" relays="+ladders.relays+" sentries="+ladders.responders+" cut="+ladders.broken);
            if(!relay&&ladders.landed>0&&ladders.relays>0&&ladders.responders>0){
                relay=true;markAt=t;
                trace("SIGNALS_RELIEF t="+t+" landed="+ladders.landed+" volunteers="+ladders.relays+
                        " posted="+ladders.responders+" gate="+wall.hits());
            }
            if(ladders.raised>0&&rallyAt<0)rallyAt=t;
            if(rallyAt>=0&&t==rallyAt+46)photo="signals-ascent";
            // Withdraw while the replacement is still on live timber.
            // The first man's ascent and the second man's aborted one must
            // both preserve the actual equipment, including shield colours.
            if(relay&&recovered&&t-markAt>=3){
                for(var s:wall.artillery.men)if(s!=climber&&s.isAlive()&&s.gesture()==Motion.CLIMB&&
                        s.onClimbable()&&s.getY()<wall.y+9){
                    retreat=s;carried=s.getMainHandItem().copy();carriedShield=s.getOffhandItem().copy();
                    check(!carried.isEmpty(),"replacement weapon");
                    trace("SIGNALS_RETREAT_GRIP t="+t+" y="+s.getY()+" weapon="+carried);
                    live=false;exit=true;break;
                }
            }
            if(t>760)throw new AssertionError("no physical ladder relief "+ladders.raised+"/"+ladders.landed+
                    "/"+ladders.relays+"/"+ladders.responders);
        }
        void tick(ServerPlayer p){
            if(field(p)!=battle)throw new AssertionError("early field exit");
            t++;
            if(siege){siegeTick(p);return;}
            FieldPennant flag=(FieldPennant)member(battle,"pennant");
            if(t==18)taps+=2;
            if(flag==null){check(t<65,"no key packet");return;}
            if(rallyAt<0){
                check(flag.rallies==1&&flag.posted()==3,"ground assignment "+flag.rallies+"/"+flag.posted());
                for(var s:bows)check(flag.post(s)==null,"non-selected group moved");
                rallyAt=t;
                trace("SIGNALS_RALLY spot="+flag.post(foot.get(0))+" assigned="+flag.posted());
            }
            if(markAt==-1){
                int close=0;
                for(var s:foot)if(s.distanceToSqr(flag.post(s))<8)close++;
                best=Math.max(best,close);
                // The action bar starts to fade after 40 ticks.
                if(t-rallyAt==37)photo="signals-rally";
                if(t-rallyAt>=80&&best>=2){
                    check(flag.rallies==1,"duplicate edge");
                    battle.order(3);check(flag.posted()==0,"rally not cancelled");
                    for(int i=0;i<3;i++){
                        var s=foot.get(i);s.setNoAi(true);
                        battle.reposition(s,at(-22,-6+i*2),0);
                    }
                    battle.groupOrder();battle.order(0);
                    for(int i=0;i<4;i++){
                        var bow=bows.get(i);
                        battle.reposition(bow,at(-4+i*3,1),0);bow.setNoAi(false);
                    }
                    face(p,eye,target.getBoundingBox().getCenter());
                    trace("SIGNALS_MOVED count="+best+" target="+target.position());
                    markAt=-t;
                }
                if(t>280)throw new AssertionError("no movement "+best+" "+foot.get(0).position());
                return;
            }
            if(markAt<0){
                if(t+markAt==9)taps++;
                if(flag.volleys==1){
                    markAt=t;
                    check(flag.focus()==target&&flag.shooters()>=2&&flag.shooters()<=3,"wrong volley selection "+flag.shooters());
                    check(!((List<?>)member(flag,"bowmen")).contains(borrowed),"took allied command");
                    trace("SIGNALS_VOLLEY t="+t+" bows="+flag.shooters()+" target="+target.getId());
                }else check(t+markAt<42,"no volley");
                return;
            }
            if(t-markAt==20)photo="signals-volley";
            if(target.getHealth()<160)hit=true;
            if(t-markAt>=95){
                check(hit&&flag.focus()==null&&flag.shooters()==0&&flag.volleys==1,"no real wound or expiry "+target.getHealth());
                trace("SIGNALS_HIT hp="+target.getHealth()+" other="+other.getHealth());
                live=false;exit=true;
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            if(siege){
                check(recovered&&retreat!=null&&retreat.isRemoved()&&retreat.gesture()!=Motion.CLIMB,"hanging after withdrawal");
                check(ItemStack.isSameItemSameTags(carried,retreat.getMainHandItem())&&
                        ItemStack.isSameItemSameTags(carriedShield,retreat.getOffhandItem()),"gear after withdrawal");
                trace("SIGNALS_RETREAT_RETURN grip=false items=true");
            }
            for(var e:ground.level.getAllEntities())check(e.isRemoved()||!(e instanceof Soldier||e instanceof SiegeCart||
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
    private static void press(Minecraft mc){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.signal")){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing signal mapping");
    }
    private static void packet(Net.Field expected){
        var wire=new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try{
            expected.write(wire);
            check(Net.Field.read(wire).equals(expected)&&wire.readableBytes()==0,"tactical packet lost state");
        }finally{wire.release();}
    }
    private static void display(Minecraft mc,String shot){
        var hud=SurveyFaces.read("ClientEvents","ribbon");
        check(hud!=null,"missing field HUD "+shot);
        var state=(Net.Field)SurveyFaces.read(hud,"state");
        packet(state);
        if(current.siege){
            check(state.mode()==Net.Field.STORM&&state.controls().signal(),"assault command missing "+state);
            return;
        }
        check(state.mode()==Net.Field.FIELD&&state.controls().signal()&&
            state.controls().shooters()==shot.equals("signals-volley"),"wrong active unit "+state);
        if(!shot.equals("signals-rally"))return;
        String key=null;
        for(var button:mc.options.keyMappings)if(button.getName().equals("key.blockcrown.signal"))
            key=button.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
        check(key!=null,"missing signal key");
        try{
            var type=hud.getClass();
            var constructor=type.getDeclaredConstructor(Net.Field.class,type);constructor.setAccessible(true);
            var dark=type.getDeclaredMethod("darkRoom");dark.setAccessible(true);
            // Identical placeholder strings, deliberately unrelated to any title or order.
            // These offscreen HUDs never replace the active client ribbon.
            for(var controls:List.of(state.controls(),FieldSignals.Controls.NONE,FieldSignals.Controls.NONE.brace(),
                    FieldSignals.Controls.visit(false),FieldSignals.Controls.visit(true),
                    FieldSignals.Controls.exercise(Practice.BLADE,true),
                    FieldSignals.Controls.arena(false,false,true,false))){
                var note=new Net.Field(controls.visit()?Net.Field.CHAPTER:Net.Field.FIELD,"#",0,4,7,30,"#","#","#",100,1L,controls);
                packet(note);
                Object view=constructor.newInstance(note,null);
                var keys=(List<?>)SurveyFaces.read(SurveyFaces.read(view,"hints"),"cells");
                boolean shown=false;
                for(var cell:keys)if(key.equals(SurveyFaces.read(cell,"key")))shown=true;
                check(shown==controls.signal()&&(boolean)dark.invoke(view)==(controls.activity()==FieldSignals.Activity.INTERIOR)&&
                    (boolean)SurveyFaces.read(view,"couched")==controls.braced()&&
                    (boolean)SurveyFaces.read(view,"arena")==controls.arena()&&
                    (boolean)SurveyFaces.read(view,"duel")== (controls.activity()==FieldSignals.Activity.SHIELD),
                    "caption determined action "+controls);
            }
            trace("SIGNALS_CONTROLS packet=true variants=7 key="+key);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static void next(){scene++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=scene=sent=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1250:320))r.fail(new AssertionError("stage "+scene));
        if(r.error!=null){trace("SIGNALS_ERROR "+r.error);trace("SIGNALS_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(scene){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=20&&r.prepared){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%15==0)mc.getToasts().clear();
                    if(r.siege)mc.options.hideGui=r.closeup;
                    while(sent<r.taps){press(mc);sent++;}
                    if(r.photo!=null){String k=r.photo;r.photo=null;display(mc,k);capture(k);}
                    if(r.exit){Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.siege){current=new Trial(true);age=scene=sent=0;return;}
                    trace("SIGNALS_END ground=true shots=true post=true authority=true ladders=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
