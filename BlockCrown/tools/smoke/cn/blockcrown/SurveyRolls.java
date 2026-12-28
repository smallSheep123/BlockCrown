package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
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
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Disposable siege. The fixture appoints two armies, but only damage and the normal M confirmation can settle it. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyRolls {
    private static volatile Trial current;
    private static CameraType camera;
    private static boolean hidden;
    private static int scene,age;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=Survey.scratch;
        volatile String photo,error,key;
        volatile boolean live,exit,prepared,back,shift;
        volatile Net.Field hud;
        private ListTag bag;
        private int slot,round,t,stage,atStage;
        private Battle battle;
        private FieldGround ground;
        void fail(Throwable e){if(error==null)error="stage="+stage+" t="+t+" "+e;live=false;}
        void checkWorld(ServerPlayer p){
            check("rolls".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a fresh drill world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            check(c.seed==143748&&round==0&&c.encounter<0,"unexpected ledger");
            c.renown=85;c.morale=90;c.gold=1850;c.cargo[0]=50;c.paused=true;
            c.troops=new int[]{7,5,0,0};c.gear.color=0;
            c.time=95;c.career.realm=0;c.career.rank=6;
            var town=Realm.PLACES[1];c.setFoot(town.bx(),town.bz(),true);
            var site=c.sites.get(1);site.lord=Dominion.HOLDER;site.wall=100;site.watch=new int[]{0,1,0,0};
            c.roster.people(c);
            c.command("garrison",1,1);c.command("garrison",1,1);
            check(site.watch[1]==3&&c.count()==10,"missing local posts");
            stationed=c.roster.postedSlot(c,1,1,0).number();
            survivor=c.roster.postedSlot(c,1,1,1).number();
            var ally=Dominion.lord(c,0);
            ally.x=c.x;ally.y=c.y;ally.count=7;
            c.career.attached=c.parties.indexOf(ally);
            var lead=Dominion.lord(c,4);lead.x=c.x;lead.y=c.y;lead.count=6;lead.camp=1;
            var wing=Dominion.lord(c,5);wing.x=c.x;wing.y=c.y;wing.count=5;
            wing.path.clear();wing.destination=1;wing.intent=Strategy.STORM;
            var n=c.war.nations[2];n.policy=WarCouncil.SIEGE;n.target=1;
            assign(n,"general",4);assign(n,"wing",5);
            c.command("relieve",1,0);
            check(c.defence()==1&&c.career.support(c)==7&&c.opposition()==11,"no joint siege "+c.message);
            ordinary=site.recruits;prosperity=site.prosperity;health=p.getHealth();
            ourLoss=(int)member(c.war.nations[0],"loss");
            theirLoss=(int)member(n,"loss");
            valour=c.honour.value(c,Honour.VALOUR);
            Net.sendView(p,c,0);prepared=true;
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
            var wall=(Siege)member(battle,"siege");
            check(wall!=null&&wall.defending&&!wall.opened,"wrong gate");
            int own=0,unnamed=0,waiting=0;
            for(var s:men){
                s.getNavigation().stop();s.setNoAi(true);
                if(s.watchman){
                    check(s.friendly()&&!s.auxiliary&&s.role==1,"watch overlap");
                    if(s.rosterId==stationed)fallen=s;
                    else if(s.rosterId==survivor)remain=s;
                    else if(s.rosterId==0)unnamed++;
                }else if(s.friendly()&&s.auxiliary){
                    check(s.rosterId==0,"borrowed a player billet");
                    help.add(s);
                }else if(s.friendly()){
                    check(s.rosterId>0,"anonymous household soldier");
                    own++;if(s.role==1)personal.add(s);
                }else if(s.file<6)front.add(s);
                else second.add(s);
                if(s.friendly()&&s.inside)waiting++;
            }
            check(men.size()==31&&own==10&&personal.size()==3&&help.size()==7&&fallen!=null&&remain!=null&&
                unnamed==1&&front.size()==6&&second.size()==5&&waiting>0,"battle ledger mismatch");
            check(front.get(0).face()==12&&second.get(0).face()==13&&help.get(0).face()==8,"not the three captains");
            trace("ROLLS_ENTER home="+own+" support="+help.size()+" watch=2+1 away="+front.size()+"+"+second.size()+
                " inside="+waiting+" posted="+stationed+"/"+survivor);
            int x=wall.x+8,z=wall.z+15;
            var eye=ground.required(x,z);
            face(p,eye,fallen.getBoundingBox().getCenter());
            live=true;
        }
        private int stationed,survivor,ourLoss,theirLoss,ordinary,prosperity,valour;
        private float health;
        private final ArrayList<Soldier> help=new ArrayList<>(),personal=new ArrayList<>(),front=new ArrayList<>(),second=new ArrayList<>();
        private Soldier fallen,remain;
        private static void assign(Object obj,String slot,int value){
            try{
                var f=obj.getClass().getDeclaredField(slot);f.setAccessible(true);f.setInt(obj,value);
            }catch(ReflectiveOperationException ex){throw new AssertionError("no siege appointment",ex);}
        }
        private void strike(Soldier victim,Soldier attacker){
            victim.stopUsingItem();
            victim.hurt(attacker.damageSources().mobAttack(attacker),500);
            check(!victim.isAlive()&&victim.getHealth()<=0,"missed target "+victim);
        }
        private void advance(){stage++;atStage=t;}
        private void tap(String name){check(key==null,"unsent command "+key);key=name;advance();}
        void tick(ServerPlayer p){
            int wait=++t-atStage;
            check(field(p)==battle&&p.level()==ground.level&&!battle.retiring&&!battle.down,"premature return");
            check(wait<190,"stalled "+hud);
            switch(stage){
                case 0->{
                    if(wait<30||hud==null||hud.mode()!=Net.Field.HOLD)return;
                    photo="rolls-watch";advance();
                }
                case 1->{
                    if(wait<10||photo!=null)return;
                    var officer=front.get(0);
                    for(var s:personal)strike(s,officer);
                    strike(fallen,officer);
                    strike(help.get(1),officer);strike(help.get(2),officer);
                    strike(front.get(1),remain);strike(front.get(2),remain);
                    strike(second.get(1),remain);strike(second.get(2),remain);strike(second.get(3),remain);
                    p.hurt(officer.damageSources().mobAttack(officer),6);
                    check(p.isAlive()&&p.getHealth()<p.getMaxHealth(),"player not wounded");
                    trace("ROLLS_HIT home=3 watch=1 support=2 away=2+3 hp="+p.getHealth()+" active="+remain.isAlive());
                    advance();
                }
                case 2->{
                    if(wait<23)return;
                    check(remain.isAlive()&&remain.victories==5,"survivor credit "+remain.victories);
                    tap("map");
                }
                case 3->{
                    if((int)member(battle,"confirmUntil")<=battle.time()||wait<5)return;
                    check(CampaignData.get(p).state.battles==0,"first M settled prematurely");
                    live=false;exit=true;
                }
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            var record=c.fieldRecord;var site=c.sites.get(1);
            check(record.number()==1&&record.walled()&&!record.won()&&record.personal()&&record.opponents()==11&&
                record.title().equals("撤军")&&record.dead()==2&&record.wounded()==1&&record.captured()==0,"receipt "+record.summary());
            check(c.count()==7&&c.company.injured()==1&&Dominion.lord(c,0).count==5,"own or attached bill");
            check(Dominion.lord(c,4).count==4&&Dominion.lord(c,5).count==2,"split damage");
            check((int)member(c.war.nations[0],"loss")==ourLoss+6&&
                (int)member(c.war.nations[2],"loss")==theirLoss+5,"wartime attrition");
            check(c.career.attached<0&&c.career.wounds==2&&c.here!=1&&p.getHealth()==health&&
                c.honour.value(c,Honour.VALOUR)==valour-2,"campaign vs original health or withdrawal");
            check(site.faction==0&&site.guards()==2&&site.recruits==ordinary&&site.prosperity==prosperity,
                "uninvolved citizen, post or town lost");
            var dead=c.roster.get(c,stationed);var ready=c.roster.get(c,survivor);
            check(dead.status==Roster.DEAD&&dead.uniformSide()==0&&dead.fights==1,"guard loss identity");
            check(ready.status==Roster.POSTED&&ready.post==1&&ready.fights==0&&ready.kills==5,"guard credit");
            check(c.roster.valid(c)&&record.valid(),"report validity");
            var loaded=CampaignData.load(CampaignData.get(p).save(new net.minecraft.nbt.CompoundTag())).state;
            check(loaded.battles==1&&loaded.roster.get(loaded,stationed).status==Roster.DEAD&&
                loaded.roster.get(loaded,survivor).kills==5&&loaded.company.injured()==1&&
                Net.JSON.toJson(loaded.fieldRecord).equals(Net.JSON.toJson(record)),"reload");
            trace("ROLLS_RECEIPT "+record.summary()+" homeHealth="+p.getHealth()+" post="+ready.name+
                " postedKills="+ready.kills+" saved=true");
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
    private static void next(){scene++;age=0;}
    private static void restore(Minecraft mc){
        mc.options.keyShift.setDown(false);mc.options.setCameraType(camera);mc.options.hideGui=hidden;current=null;
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial();age=scene=0;
            camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(scene==3?1200:360))r.fail(new AssertionError("client stage "+scene));
        if(r.error!=null){trace("ROLLS_ERROR "+r.error);trace("ROLLS_END errors=1");restore(mc);mc.stop();return;}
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
                    if(r.photo!=null){var k=r.photo;r.photo=null;capture(k);}
                    if(r.exit){mc.options.keyShift.setDown(false);press(mc,"map");next();}
                }
                case 4->{
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    trace("ROLLS_END own=true posted=true support=true wings=true civilians=true wound=true map=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
