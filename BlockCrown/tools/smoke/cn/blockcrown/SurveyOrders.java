package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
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

/** Client inputs only. Controlled sparring partners let us count the exact
 * number of arrows and stones released before and after the same order. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyOrders {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        final boolean siege;
        Trial(boolean siege){this.siege=siege;}
        volatile String photo,error,key;
        volatile boolean live,exit,prepared,back,shift;
        volatile Net.Field hud;
        private ListTag bag;
        private int slot,round,t,stage,atStage,appointed;
        private Battle battle;
        private FieldGround ground;
        private Soldier target,guest,foot,rider,captain;
        private String officer;
        private Vec3 still;
        private final ArrayList<Soldier> bows=new ArrayList<>();
        private SiegeArtillery.Gun gun;
        private int stock;
        private boolean received,restarted;
        private static final int X=7025,Z=5236;
        void fail(Throwable e){if(error==null)error=(siege?"wall ":"field ")+"stage="+stage+" t="+t+" "+e;live=false;}
        void checkWorld(ServerPlayer p){
            check("orders".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a fresh drill world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            check(c.seed==143748&&round==(siege?1:0)&&c.encounter<0,"unexpected ledger");
            c.renown=85;c.morale=90;c.gold=1850;c.cargo[0]=50;c.gear.worn=new int[]{3,3,2,2,0};c.paused=true;
            if(siege){
                c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
                c.career.realm=0;c.career.rank=6;
                var seat=c.sites.get(1);seat.wall=100;seat.lord=Dominion.HOLDER;
                seat.work=3;seat.watch=new int[]{6,6,4,0};
                c.command("siegeTrain",SiegeTrain.MAGAZINE,3);
                check(c.domain.siegeTrain.fortified(1),"no stores "+c.message);
                var foe=Dominion.lord(c,4);foe.count=22;foe.camp=1;foe.x=c.x;foe.y=c.y;
                c.command("relieve",1,0);
                check(c.defence()==1,"no relief "+c.message);
                appointed=c.lineup.leader(Lineup.FOOT);
                check(appointed!=0&&FieldOrders.leading(c,Lineup.FOOT)!=null,"lost foot officer");
                officer=FieldOrders.leading(c,Lineup.FOOT).name();
            }else{
                c.troops=new int[]{3,2,4,1};c.company.issued=c.company.contracts=15;
                for(var m:c.roster.people(c))m.fights=m.together=3+m.id;
                int front=c.roster.slot(c,1,0).id;
                c.command("lineup",front,c.lineup.ticket(Lineup.FOOT,Lineup.WALL));
                var absent=c.roster.slot(c,2,3);appointed=absent.id;
                c.command("lineup",appointed,c.lineup.ticket(Lineup.BOW,Lineup.CHARGE));
                check(c.lineup.leader(Lineup.FOOT)==front&&c.lineup.leader(Lineup.BOW)==appointed,"commission "+c.message);
                absent.wounds++;absent.lastWound=c.day();absent.status=Roster.WOUNDED;
                c.troops[2]--;c.company.wounded[2]++;
                var deputy=FieldOrders.leading(c,Lineup.BOW);
                check(deputy!=null&&deputy.acting()&&c.roster.valid(c),"acting commission");
                officer=deputy.name();
                c.setFoot(X,Z,false);
                var foe=Dominion.lord(c,0);
                foe.count=6;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
                c.encounter=c.parties.indexOf(foe);
            }
            Net.sendView(p,c,0);prepared=true;
        }
        private Vec3 at(int dx,int dz){return ground.required(X+dx,Z+dz);}
        /** Stay beyond the manual-control radius, with a real view of the
         * operator. The gatehouse blocks the view from the starting balcony. */
        private Vec3 platform(Siege wall,List<Soldier> men){
            var aim=gun.rig.position().add(0,1.5,0);
            for(int span=10;span<=16;span++)for(int side:new int[]{1,-1})for(int depth:new int[]{1,-1,0}){
                var at=wall.route.deck(gun.rig.getBlockX()+side*span,wall.z+depth);
                if(at==null||!wall.artillery.missiles.clear(at.add(0,1.27,0),aim))continue;
                if(men.stream().noneMatch(s->s!=gun.crew&&(s.distanceToSqr(at)<2||
                        s.getBoundingBox().inflate(.25).clip(at.add(0,1.5,0),aim).isPresent())))return at;
            }
            throw new AssertionError("no safe view of winch");
        }
        private void face(ServerPlayer p,Vec3 from,Vec3 to){
            var d=to.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        @SuppressWarnings("unchecked")
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"missing battle");
            ground=new FieldGround(p.serverLevel(),143748);
            var men=(List<Soldier>)member(battle,"men");
            if(siege){
                var wall=(Siege)member(battle,"siege");
                check(wall!=null&&wall.defending,"missing defence");
                for(var g:wall.artillery.guns)if(g.own())gun=g;
                check(gun!=null&&gun.crew!=null&&gun.intact()&&gun.crew.watchman&&battle.commands(gun.crew),"no gun authority");
                for(var s:men){
                    if(s.friendly()&&!s.watchman&&s.getName().getString().contains(officer)&&
                        s.getName().getString().contains("队长"))captain=s;
                    if(s!=gun.crew){s.getNavigation().stop();s.setNoAi(true);}
                }
                check(captain!=null,"missing officer at wall");
                stock=gun.ammo.left();
                face(p,platform(wall,men),gun.rig.position().add(0,1.35,0));
                check(p.distanceToSqr(gun.rig)>81&&stock>0,"player too near winch");
                trace("ORDERS_WALL t="+battle.time()+" leader="+officer+" stock="+stock+" crew="+gun.crew.getId());
            }else{
                int n=0,a=0;
                for(var s:men){
                    s.getNavigation().stop();s.setNoAi(true);
                    if(!s.friendly()){
                        if(s.role<2&&target==null)target=s;
                        else battle.reposition(s,at(22,25+n++),180);
                    }else if(s.role==2){
                        if(s.getName().getString().contains(officer)&&s.getName().getString().contains("代领"))captain=s;
                        battle.reposition(s,at(-4+bows.size()*3,1),0);bows.add(s);
                    }else if(s.role==3){rider=s;battle.reposition(s,at(-11,-4),0);}
                    else{
                        if(s.role==0&&guest==null)guest=s;
                        if(s.role==1&&foot==null)foot=s;
                        battle.reposition(s,at(8+2*a++,1),0);
                    }
                }
                check(target!=null&&bows.size()==3&&guest!=null&&captain!=null&&foot!=null&&rider!=null,"missing ranks");
                guest.auxiliary=true;
                check(!battle.commands(guest)&&battle.fieldOrder(foot)==Lineup.WALL,"wrong authority or deployment");
                battle.reposition(target,at(0,17),180);
                target.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
                target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
                target.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                target.setHealth(160);
                face(p,at(0,-6),target.getBoundingBox().getCenter());
                trace("ORDERS_FIELD t="+battle.time()+" deputy="+officer+" bows="+bows.size()+" guest="+guest.getId());
            }
            shift=true;live=true;
        }
        private void advance(){stage++;atStage=t;}
        private void tap(String name){check(key==null,"unsent command "+key);key=name;advance();}
        private int selected(){return (int)member(battle,"selected");}
        private boolean stopped(Soldier s){return battle.fieldOrder(s)==FieldOrders.STOP;}
        private int shots(){int n=0;for(var s:bows)n+=s.archery.releases;return n;}
        private boolean reading(String name,String command){
            var note=hud;
            return note!=null&&note.unit().contains(name)&&note.order().startsWith(command);
        }
        private void fieldTrial(ServerPlayer p){
            int age=t-atStage;
            check(!battle.commands(guest)&&!guest.hand.cease&&battle.fieldOrder(guest)==0,"took a guest's command");
            check(!target.hand.cease,"issued stop to opposition");
            if(stage>=3&&stage<13){
                check(stopped(foot)&&stopped(rider)&&foot.impactAt<0&&rider.impactAt<0,"other ranks released");
                check(foot.isBlocking()&&rider.position().distanceToSqr(still)<1.7,"shield down or rider ran");
            }
            if(stage>=3&&stage<9)for(var s:bows)check(stopped(s)&&s.archery.releases<=1,"unauthorised repeat");
            switch(stage){
                case 0->{
                    if(!p.isShiftKeyDown()||battle.time()<53)return;
                    for(var s:bows)s.setNoAi(false);
                    foot.setNoAi(false);rider.setNoAi(false);advance();
                }
                case 1->{
                    if(bows.stream().anyMatch(s->s.drawnAt>=0&&s.isUsingItem()))tap("order");
                }
                case 2->{
                    if(!stopped(captain))return;
                    shift=false;
                    check(stopped(foot)&&stopped(rider)&&shots()==0,"late stop");
                    received|=captain.gesture()==Motion.SIGNAL&&captain.gestureTime(captain.tickCount)<12;
                    if(age<12)return;
                    check(rider.isPassenger(),"unmounted halt");
                    still=rider.position();
                    trace("ORDERS_HOLD t="+t+" signal="+received+" shield="+foot.isBlocking()+" horse="+rider.isPassenger());
                    advance();
                }
                case 3->{
                    check(shots()==0&&bows.stream().noneMatch(s->s.isUsingItem()||s.drawnAt>=0),"drawn after stop");
                    if(age>35&&!p.isShiftKeyDown()&&reading("全军","停手"))tap("group");
                }
                case 4->{if(age>=5&&selected()==Lineup.FOOT)tap("group");}
                case 5->{
                    if(selected()==Lineup.BOW&&reading(officer+"代领","停手")){
                        check(received,"captain did not answer the command");
                        face(p,at(-6,-4),at(-1,1).add(0,1.1,0));
                        advance();
                    }
                }
                case 6->{
                    if(age==13){check(!hud.task().contains("射手突击"),"obsolete opening");photo="orders-wait";}
                    if(age==18)face(p,at(0,-6),target.getBoundingBox().getCenter());
                    if(age>=28&&photo==null)tap("signal");
                }
                case 7->{
                    var flag=(FieldPennant)member(battle,"pennant");
                    if(flag==null||flag.volleys==0)return;
                    check(flag.focus()==target&&flag.shooters()==3&&flag.volleys==1,"wrong target or rank");
                    // Observe from the side after J. Keep the player out of
                    // every arrow lane and retain the same living target.
                    face(p,at(-7,5),at(-1,1).add(0,1.1,0));
                    trace("ORDERS_SIGNAL t="+t+" shooters="+flag.shooters()+" officer="+officer);
                    advance();
                }
                case 8->{
                    if(age==11){
                        check(reading(officer,"单轮齐射")&&!hud.task().contains("射手突击"),"stale volley HUD "+hud);
                        photo="orders-volley";
                    }
                    if(age<105)return;
                    var flag=(FieldPennant)member(battle,"pennant");
                    check(flag.focus()==null&&shots()==3&&target.getHealth()<160&&reading(officer,"停手"),
                        "volley not finite "+shots()+" health="+target.getHealth()+" HUD="+hud);
                    trace("ORDERS_VOLLEY t="+t+" realShots="+shots()+" hp="+target.getHealth()+" focus="+flag.focus());
                    tap("order");
                }
                case 9->{
                    if(stopped(captain)||shots()<=3)return;
                    for(var s:bows)check(battle.fieldOrder(s)==Lineup.CHARGE,"lost bow order");
                    check(stopped(foot)&&stopped(rider),"restored others");
                    trace("ORDERS_RELEASE t="+t+" shots="+shots()+" foot=stop horse=stop");
                    captain.hurt(target.damageSources().mobAttack(target),500);
                    check(!captain.isAlive(),"officer still alive");
                    advance();
                }
                case 10->{
                    if(reading(officer+"倒下，改由你指挥","突击")){
                        trace("ORDERS_SUCCESSION "+hud.unit()+" "+hud.order());
                        tap("group");
                    }
                }
                case 11->{if(age>4&&selected()==Lineup.HORSE)tap("group");}
                case 12->{if(age>4&&selected()==0&&reading("全军","部分停手"))tap("order");}
                case 13->{
                    if(stopped(foot)||stopped(rider))return;
                    check(battle.fieldOrder(foot)==Lineup.WALL&&battle.fieldOrder(rider)==Lineup.CHARGE,
                        "mixed orders did not return");
                    guest.auxiliary=false;live=false;exit=true;
                    trace("ORDERS_RESUMED mixed=true guest=true acting=true HUD=true");
                }
            }
        }
        private void wallTrial(ServerPlayer p){
            int age=t-atStage;
            check(gun.crew!=null&&gun.intact()&&gun.attended(),"lost gunner");
            switch(stage){
                case 0->{
                    if(gun.pulling()&&p.isShiftKeyDown()){
                        check(gun.ammo.left()==stock,"no first pull");
                        trace("ORDERS_PULL t="+t+" stock="+stock);
                        tap("order");
                    }
                }
                case 1->{
                    if(!stopped(gun.crew)||gun.pulling())return;
                    shift=false;advance();
                }
                case 2->{
                    check(!gun.pulling()&&gun.rig.tender()==0&&gun.ammo.left()==stock,"uncommanded stone");
                    if(age==20)photo="orders-gun";
                    if(age>=60&&!p.isShiftKeyDown()&&reading("全军","停手"))tap("order");
                }
                case 3->{
                    if(age>=6&&gun.pulling()&&!restarted){photo="orders-restart";restarted=true;}
                    if(gun.ammo.left()==stock)return;
                    check(restarted&&!stopped(gun.crew)&&gun.ammo.left()==stock-1,"wrong stone count");
                    trace("ORDERS_FIRED t="+t+" stock="+gun.ammo.left()+" watch=true");
                    tap("group");
                }
                case 4->{
                    if(selected()==Lineup.FOOT&&reading(officer+"领队","突击")){
                        trace("ORDERS_WATCH "+hud.unit()+" "+hud.order());
                        live=false;exit=true;
                    }
                }
            }
        }
        void tick(ServerPlayer p){
            ++t;
            check(field(p)==battle&&p.level()==ground.level,"premature exit");
            check(t-atStage<(siege?420:180),"stalled key="+key+" shift="+p.isShiftKeyDown()+" hud="+hud+
                (siege?" stones="+gun.ammo.left()+" winding="+gun.pulling():" arrows="+shots()+" group="+selected()));
            if(siege)wallTrial(p);else fieldTrial(p);
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            check(c.lineup.leader(siege?Lineup.FOOT:Lineup.BOW)==appointed&&c.lineup.order(Lineup.FOOT)==Lineup.WALL,
                "temporary command leaked into ledger");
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
    private static void press(Minecraft mc,String binding){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown."+binding)){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("missing mapping "+binding);
    }
    // Replay the exact field packet in an isolated ribbon. No input or font
    // change survives the check; the live ribbon remains attached throughout.
    private static void layout(Minecraft mc,Object live,Net.Field packet,String photo){
        check(live!=null&&packet!=null,"missing order ribbon");
        boolean stopped=packet.order().endsWith("停手")||packet.order().startsWith("单轮齐射");
        var keys=member(live,"hints");
        var cells=(List<?>)member(keys,"cells");
        boolean change=false,halt=false,point=false,withdraw=false;
        for(var cell:cells){
            var key=(String)member(cell,"key");
            var label=(String)member(cell,"action");
            if(key.isEmpty()){check(label.contains(packet.unit())&&label.contains(packet.order()),"missing order text");continue;}
            check(!label.isBlank()&&!label.contains("  "),"grouped control "+label);
            if(label.equals(stopped?"复令":"换令"))change=true;
            if(label.equals("停手"))halt=true;
            if(label.equals("指地集结")||label.equals("单轮齐射")||label.startsWith("集结/"))point=true;
            if(label.equals("撤退"))withdraw=true;
        }
        check(change&&halt!=stopped&&point&&withdraw,"unusable orders "+packet);
        try{
            var ctor=live.getClass().getDeclaredConstructor(Net.Field.class,live.getClass());ctor.setAccessible(true);
            var toggle=Class.forName("cn.blockcrown.client.CampaignType").getDeclaredMethod("toggle");toggle.setAccessible(true);
            var measure=keys.getClass().getDeclaredMethod("measure",net.minecraft.client.gui.Font.class);measure.setAccessible(true);
            var lines=keys.getClass().getDeclaredMethod("lines",int.class);lines.setAccessible(true);
            boolean changed=false;
            int widest=0;
            try{
                for(int i=0;i<2;i++){
                    if(i==1){toggle.invoke(null);changed=true;}
                    var copy=member(ctor.newInstance(packet,null),"hints");
                    int all=(int)measure.invoke(copy,mc.font);
                    var items=(List<?>)member(copy,"cells");
                    check(items.size()==cells.size(),"keys missing on font switch");
                    for(int room:new int[]{320-28,720-28}){
                        int rows=(int)lines.invoke(copy,room),split=(int)member(copy,"breakAt");
                        check(rows==(all>room?2:1)&&split>=0&&split<items.size(),"bad wrapping "+rows+" at "+room);
                        int w=0;
                        for(int k=0;k<items.size();k++){
                            if(k==split)w=0;
                            int cell=(int)member(items.get(k),"width");
                            check(cell>0,"empty key");
                            w+=(w==0?0:4)+cell;
                            check(w<=room,"native keys overflow "+w+"/"+room+" "+packet);
                            if(room==292)widest=Math.max(widest,w);
                        }
                    }
                }
            }finally{if(changed)toggle.invoke(null);}
            trace("ORDERS_LAYOUT scene="+photo+" cells="+cells.size()+" max320="+widest+" fonts=2");
        }catch(ReflectiveOperationException ex){throw new AssertionError(ex);}
    }
    private static void next(){scene++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.keyShift.setDown(false);mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(false);age=scene=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1200:360))r.fail(new AssertionError("client stage "+scene));
        if(r.error!=null){trace("ORDERS_ERROR "+r.error);trace("ORDERS_END errors=1");restore(mc);mc.stop();return;}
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
                    var hud=member(ClientEvents.class,"ribbon");
                    if(hud!=null)r.hud=(Net.Field)member(hud,"state");
                    mc.options.keyShift.setDown(r.shift);
                    if(r.key!=null){var k=r.key;r.key=null;press(mc,k);}
                    if(r.photo!=null){var k=r.photo;r.photo=null;layout(mc,hud,r.hud,k);capture(k);}
                    if(r.exit){mc.options.keyShift.setDown(false);Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(!r.siege){current=new Trial(true);age=scene=0;return;}
                    trace("ORDERS_END shift=true resume=true volley=true guest=true watch=true succession=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
