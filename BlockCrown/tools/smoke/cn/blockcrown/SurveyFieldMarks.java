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
import java.util.List;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Real soldiers, a casualty pulse, a manual stop order, and saved command
 * credits in the disposable survey world. No movement or damage is faked in
 * the game code. The production signal key performs the actual recall. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyFieldMarks {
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
        private static final int X=7025,Z=5236;
        void fail(Throwable e){if(error==null)error="stage="+stage+" t="+t+" "+e;live=false;}
        void checkWorld(ServerPlayer p){
            check("fieldmarks".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                    p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                    !p.getPersistentData().contains(Battle.BACKUP),"not a fresh drill world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            round=c.battles;slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            check(c.seed==143748&&round==0&&c.encounter<0,"unexpected ledger");
            c.renown=85;c.gold=1850;c.xp=300;c.cargo[0]=20;c.paused=true;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            c.troops=new int[]{3,6,3,0};c.company.issued=6;c.company.contracts=15;
            for(int n=0;n<10;n++){
                c.roster.field(n<3?new int[]{4,5,10,11}:new int[]{4,10},new int[0],null);
                c.roll.operationLoss(c,true,new int[4],0);c.battles++;
            }
            for(int id:new int[]{4,5,10,11}){
                var man=c.roster.get(c,id);
                int study=id%2==0?Barracks.STUDY_A:Barracks.STUDY_B;
                c.command("soldier",id,Barracks.ticket(c,man,study));
                check(man.study()==1+id%2,"study "+id+" "+c.message);
            }
            c.command("lineup",4,c.lineup.ticket(Lineup.FOOT,Lineup.CHARGE));
            c.command("lineup",10,c.lineup.ticket(Lineup.BOW,Lineup.CHARGE));
            c.roster.field(new int[]{10},new int[]{10},null);
            c.roll.operationLoss(c,true,new int[]{0,0,1,0},0);c.battles++;round=c.battles;
            check(c.count()==11&&c.lineup.leading(c,1).id==4&&c.lineup.leading(c,2).id==11,"mistaken deputy");
            c.setFoot(X,Z,false);c.morale=24;
            var foe=Dominion.lord(c,0);
            foe.count=12;foe.x=c.x;foe.y=c.y+26./Terrain.SCALE;foe.camp=-1;
            c.war.nations[foe.faction].morale=28;
            c.encounter=c.parties.indexOf(foe);
            check(c.enemyWing()==null&&c.career.support(c)==0,"unexpected support");
            Net.sendView(p,c,0);prepared=true;
        }
        private Vec3 at(int dx,int dz){return ground.required(X+dx,Z+dz);}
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
            nerve=(FieldNerve)member(battle,"courage");
            check(nerve!=null&&men.size()==23,"not an open field");
            officers=(FieldOfficers)member(battle,"officers");
            int k=0;
            var c=CampaignData.get(p).state;
            for(var s:men){
                s.getNavigation().stop();s.setNoAi(true);
                if(s.friendly()){
                    var m=c.roster.get(c,s.rosterId);
                    check(m!=null&&s.equipped()==m.issued(c)&&s.unitClass()==m.role&&s.drill==Discipline.code(m)&&
                        s.serviceMarks()==ServiceMarks.design(c,m,m.role),"kit mismatch "+s.rosterId);
                    ours[m.id]=s;
                    ids[m.id]=s.getId();
                    expected[m.id]=s.serviceMarks();
                }else{
                    check(s.serviceMarks()==0,"enemy received a roster badge");
                    if(enemy==null&&!s.captain()&&s.role<=1)enemy=s;
                }
                battle.reposition(s,at(18+k%5*2,(s.friendly()?-1:1)*(13+k/5*2)),180);
                k++;
            }
            check(enemy!=null&&ours[10]==null&&officers.officer(ours[4])&&officers.officer(ours[11])&&
                !officers.officer(ours[5])&&ServiceMarks.rank(expected[4])==ServiceMarks.APPOINTED&&
                ServiceMarks.rank(expected[11])==ServiceMarks.ACTING&&ServiceMarks.grade(expected[6])==0,
                "wrong leadership");
            // The player's saddled horse normally waits at the field centre,
            // precisely between the lens and the captain's shoulder.
            for(var h:(java.util.Collection<net.minecraft.world.entity.animal.horse.Horse>)member(battle,"mounts"))
                if(p.getUUID().equals(h.getOwnerUUID())&&!h.isVehicle()){
                    var spot=at(-16,-12);
                    h.moveTo(spot.x,spot.y,spot.z,0,0);
                }
            pose(6,2,0);pose(5,0,0);pose(4,-2,0);
            face(p,at(0,-4),ours[5].position().add(0,1.03,0));
            // One non-officer keeps normal AI during the opening. This is
            // the only way a command can receive early-response credit.
            ours[3].setNoAi(false);
            live=true;
        }
        private final Soldier[] ours=new Soldier[13];
        final int[] ids=new int[13],expected=new int[13];
        volatile boolean visible;
        private FieldNerve nerve;
        private FieldOfficers officers;
        private Soldier enemy;
        private void pose(int id,int x,int z){battle.reposition(ours[id],at(x,z),180);}
        private void photo(String id){check(photo==null,"queued photo");photo="fieldmarks-"+id;advance();}
        private void perimeter(ServerPlayer p){
            var lead=ours[4];var peer=ours[6];
            pose(4,2,-5);pose(6,0,-5);pose(5,18,-10);
            pose(7,-1,-2);pose(8,1,-2);pose(9,0,-1);
            pose(11,17,-8);pose(12,16,-7);
            battle.reposition(enemy,at(0,6),180);
            face(p,at(-12,-5),at(0,-4).add(0,1,0));
            lead.setNoAi(false);peer.setNoAi(false);
            check(officers.covers(lead,peer,battle.time())&&battle.maySteady(peer)&&battle.maySteady(lead),
                "officer cannot see own division");
            check(!officers.covers(lead,ours[5],battle.time())&&!officers.covers(ours[11],peer,battle.time()),
                "covered the whole map or different arm");
            float hp=lead.getHealth();
            try{
                lead.setHealth(1);
                check(!officers.covers(lead,peer,battle.time()),"grievous injury ignored");
                lead.setHealth(hp);lead.hurtTime=3;
                check(!officers.covers(lead,peer,battle.time()),"impact ignored");
            }finally{lead.setHealth(hp);lead.hurtTime=0;}
            before=peer.getHealth();
            for(int i=7;i<=9;i++)strike(ours[i],enemy);
        }
        private float before;
        private void strike(Soldier fallen,Soldier attacker){
            fallen.hurt(attacker.damageSources().mobAttack(attacker),500);
            check(!fallen.isAlive()&&fallen.getHealth()<=0,"hit absorbed by "+fallen);
        }
        private void advance(){stage++;atStage=t;}
        private void tap(String name){check(key==null,"unsent command "+key);key=name;advance();}
        void tick(ServerPlayer p){
            int wait=++t-atStage;
            check(field(p)==battle&&p.level()==ground.level,"premature exit");
            check(wait<230,"timeout "+nerve.waves+"/"+nerve.paths+" hud="+hud+" feedback="+officers.notice(battle.time()));
            if(photo!=null)return;
            switch(stage){
                case 0->{if(wait>=20)photo("ranks");}
                case 1->{
                    if(wait<5)return;
                    face(p,at(-1,-2),ours[4].position().add(0,1.25,0));
                    advance();
                }
                case 2->{if(wait>=15)photo("braid");}
                case 3->{
                    if(wait<5)return;
                    pose(4,20,-12);pose(5,22,-12);pose(6,24,-12);
                    pose(11,-1,0);pose(12,1,0);
                    face(p,at(0,-3),ours[11].position().add(1,1.06,0));
                    advance();
                }
                case 4->{if(wait>=18)photo("acting");}
                case 5->{
                    if(battle.time()>50&&!ours[3].isNoAi()){
                        ours[3].setNoAi(true);ours[3].getNavigation().stop();pose(3,20,-19);
                    }
                    if(battle.time()<134||wait<8)return;
                    var counts=(FieldOrders.Tally[])member(officers,"counts");
                    check(counts[1].advanced()>0,"no accelerated decision");
                    check(nerve.waves==0&&nerve.paths==0,"unprovoked retreat");
                    perimeter(p);advance();
                }
                case 6->{
                    if(officers.notice(battle.time()).isEmpty())return;
                    check(nerve.fallen(true)==3&&nerve.moving(true)==0&&nerve.paths==0&&nerve.attempts>0,
                        "no real withdrawal prevented");
                    check(ours[6].getHealth()==before&&battle.fieldOrder(ours[6])==0,"leader healed or reassigned");
                    // Stage the next close-up far from the enemy. The original
                    // casualties and the actual deployed group remain unchanged.
                    battle.reposition(enemy,at(21,23),180);
                    pose(4,1,-5);pose(6,-1,-5);pose(5,4,-4);pose(11,-4,-4);pose(12,-5,-5);
                    ours[11].setNoAi(false);
                    face(p,at(0,-9),at(0,-5).add(0,1,0));
                    trace("FIELDMARKS_STEADY t="+battle.time()+" pressure="+nerve.attempts+" moves="+nerve.paths);
                    visible=true;advance();
                }
                case 7->{
                    if(wait<11||hud==null||!hud.task().contains("稳住"))return;
                    shift=true;photo("steady");
                }
                case 8->{if(wait>23&&p.isShiftKeyDown())tap("order");}
                case 9->{
                    if(battle.fieldOrder(ours[4])!=FieldOrders.STOP)return;
                    check(!battle.maySteady(ours[4])&&!battle.maySteady(ours[6]),"ignored stop");
                    shift=false;advance();
                }
                case 10->{
                    if(wait<8||p.isShiftKeyDown())return;
                    var entries=(FieldOrders.Tally[])member(officers,"counts");
                    check(entries[1].steadied()==1&&entries[1].relayed()==2&&entries[2].relayed()==1,
                        "relay "+entries[1].relayed()+"/"+entries[2].relayed());
                    photo("order");
                }
                case 11->{if(wait>=8){live=false;exit=true;}}
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var data=CampaignData.get(p);
            var c=data.state;
            check(field(p)==null&&c.battles==round+1&&c.encounter<0,"settled twice");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            var report=c.fieldRecord;
            check(report.valid()&&report.commands().size()==2&&report.command(4).steadied()==1&&
                report.command(4).advanced()>0&&report.command(4).relayed()==2&&!report.command(4).acting()&&report.command(11).acting()&&
                report.command(11).relayed()==1&&report.command(10)==null,"receipt "+report.summary());
            var tag=data.save(new net.minecraft.nbt.CompoundTag());
            var copy=CampaignData.load(tag);
            check(report.commands().equals(copy.state.fieldRecord.commands()),"lost commands on load");
            // Change only a detached NBT snapshot. Neither an old report
            // nor a malformed one may alter the living player's ledger.
            var charset=java.nio.charset.StandardCharsets.UTF_8;
            var json=com.google.gson.JsonParser.parseString(new String(tag.getByteArray("state"),charset)).getAsJsonObject();
            var history=json.getAsJsonObject("fieldRecord");
            var rows=history.getAsJsonArray("commands");
            rows.get(0).getAsJsonObject().addProperty("advanced","1");
            tag.putByteArray("state",json.toString().getBytes(charset));
            try{
                CampaignData.load(tag);
                throw new AssertionError("accepted a string as an opening response");
            }catch(IllegalArgumentException expected){
                check(expected.getMessage().contains("advanced"),"unrelated failure: "+expected);
            }
            for(var row:rows)row.getAsJsonObject().remove("advanced");
            tag.putByteArray("state",json.toString().getBytes(charset));
            var early=CampaignData.load(tag).state.fieldRecord;
            check(early.command(4).advanced()==0&&early.command(4).steadied()==1,"pre-opening report changed");
            history.remove("commands");
            tag.putByteArray("state",json.toString().getBytes(charset));
            var old=CampaignData.load(tag).state.fieldRecord;
            check(old.commands().isEmpty()&&old.roll().equals(report.roll()),"pre-command report changed");
            trace("FIELDMARKS_RECEIPT "+report.summary());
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
        if(r.error!=null){trace("FIELDMARKS_ERROR "+r.error);trace("FIELDMARKS_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(scene){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=20&&r.prepared){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%15==0)mc.getToasts().clear();
                    var hud=member(ClientEvents.class,"ribbon");
                    if(hud!=null)r.hud=(Net.Field)member(hud,"state");
                    mc.options.keyShift.setDown(r.shift);
                    mc.options.hideGui=!r.visible;
                    if(r.key!=null){var k=r.key;r.key=null;press(mc,k);}
                    if(r.photo!=null){
                        var k=r.photo;
                        if(k.endsWith("-ranks")||k.endsWith("-acting")){
                            int[] row=k.endsWith("-ranks")?new int[]{4,5,6}:new int[]{11,12};
                            for(int id:row)check(mc.level.getEntity(r.ids[id]) instanceof Soldier s&&
                                s.serviceMarks()==r.expected[id]&&s.equipped(),"missing client decoration "+id);
                        }
                        capture(k);r.photo=null;
                    }
                    if(r.exit){mc.options.keyShift.setDown(false);Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back&&mc.screen instanceof CampaignScreen page){page.showPage(38);next();}}
                case 6->{if(age>=12){
                    capture("fieldmarks-receipt");
                    trace("FIELDMARKS_END errors=0 officers=2 figures=5 relayed=3 steadied=1 opening=true saves=3 rejected=1 photos=6");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){r.fail(e);}
    }
}
