package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;
import static cn.blockcrown.sim.Dominion.lord;

/** Fight a real two-column relief engagement while attached to the junior
 * company. Read the briefing, check the actual four captains, wound unequal
 * contingents, and verify the persistent result after two physical M taps. */
final class SurveyColumnContact {
    private static Trial trial;
    private static CameraType camera;
    private static boolean hidden;
    private static int step,age;
    private static net.minecraft.server.level.ServerLevel court;
    private static long[] shutter;
    private static void check(boolean ok,String problem){if(!ok)throw new AssertionError(problem);}
    private static final class Trial {
        final String world=scratch;
        volatile String error;
        volatile boolean ready,formed,hit,confirmed,complete;
        volatile Vec3 centre,side;
        private ListTag bag;
        private int selected,guards,allyLoss,rivalLoss;
        private Battle battle;
        private final ArrayList<Soldier> vanguard=new ArrayList<>(),reserve=new ArrayList<>(),
            enemy=new ArrayList<>(),wing=new ArrayList<>();
        private void fail(Throwable e){if(error==null)error=e.toString();}
        private void drive(Minecraft mc,Consumer<ServerPlayer> work){
            SurveyTowns.drive(mc,p->{try{work.accept(p);}catch(RuntimeException|AssertionError e){fail(e);}});
        }
        private void world(ServerPlayer p){
            var server=p.getServer();
            check(server!=null&&"columncontact".equals(System.getProperty("blockcrown.survey"))&&
                world!=null&&world.startsWith("Survey")&&world.equals(scratch)&&
                server.isSingleplayerOwner(p.getGameProfile())&&p.level()==server.overworld()&&
                p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                !p.getPersistentData().contains(Battle.BACKUP)&&field(p)==null,"not a survey world");
        }
        private void assign(Object n,String key,int hero){
            try{
                var slot=n.getClass().getDeclaredField(key);slot.setAccessible(true);slot.setInt(n,hero);
            }catch(ReflectiveOperationException e){throw new AssertionError("no siege appointment "+key,e);}
        }
        private void prepare(ServerPlayer p){
            world(p);
            var data=CampaignData.get(p);var c=data.state;
            check(c.seed==143748&&c.battles==0&&c.paused&&c.encounter<0&&!c.mission.active(),"fresh ledger");
            bag=p.getInventory().save(new ListTag());selected=p.getInventory().selected;
            c.time=95;c.renown=85;c.gold=1400;c.morale=90;c.cargo[0]=50;
            c.troops=new int[]{4,5,2,1};c.gear.color=2;
            c.career.realm=2;c.career.rank=5;
            c.roster.people(c);
            var town=c.sites.get(1);guards=town.guards();town.protectedUntil=0;
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var a=lord(c,0);var b=lord(c,1);var x=lord(c,4);var y=lord(c,5);
            for(var actor:new Campaign.Party[]{a,b,x,y}){
                actor.x=town.x;actor.y=town.y;actor.path.clear();actor.count=10;actor.camp=-1;
                actor.inactiveUntil=actor.readyAt=0;actor.destination=1;
            }
            a.x+=1.2;b.x+=2.5;a.intent=b.intent=Strategy.RELIEF;
            x.camp=1;x.readyAt=c.time+120;x.destination=-1;x.intent=y.intent=Strategy.STORM;
            var n=c.war.nations[2];n.target=1;n.policy=WarCouncil.SIEGE;
            assign(n,"general",4);assign(n,"wing",5);
            c.career.attached=c.parties.indexOf(y);
            c.meet(c.parties.indexOf(a));
            check(c.defence()<0&&c.enemyWing()==b&&c.career.reinforcement(c)==x&&
                c.opposition()==20&&c.career.support(c)==18&&Deployment.available(c),"contact "+c.message);
            check(Battle.mayLead(c,y)&&!Battle.mayLead(c,x),"vassal authority "+Dominion.commander(c));
            allyLoss=(int)member(n,"loss");rivalLoss=(int)member(c.war.nations[0],"loss");
            c.paused=true;data.setDirty();Net.sendView(p,c,0);ready=true;
        }
        @SuppressWarnings("unchecked")
        private void inspect(ServerPlayer p){
            battle=field(p);
            var c=CampaignData.get(p).state;
            check(battle!=null&&member(battle,"siege")==null&&member(battle,"lineup")!=null&&
                member(battle,"plan").equals(Deployment.preview(c).field()),"incorrect field");
            court=p.serverLevel();shutter=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray("shutter");
            int outside=Realm.PLACES[1].bz()-Realm.WALL-2;
            int north=0;
            for(long pos:shutter){
                var block=net.minecraft.core.BlockPos.of(pos);
                if(block.getZ()==outside+2)north++;
                check(Blockade.radius(block.getX(),block.getZ(),1)==Realm.WALL&&GateShutters.timber(court.getBlockState(block).getBlock()),"incomplete gate "+block);
            }
            check(Blockade.field(c,1)&&p.getBlockZ()<outside&&north>=40&&north<=49&&shutter.length<=4*49,"relief gate, origin="+p.position());
            var seen=new HashSet<Integer>();var heads=new HashSet<Integer>();
            int horses=0,bows=0;
            var men=(List<Soldier>)member(battle,"men");
            for(var s:men){
                check(s.isAlive()&&!s.watchman&&s.side()==(s.friendly()?2:0),"watch, flag or premature injury");
                check(s.getBlockZ()<outside,"inside gate "+s.position());
                s.getNavigation().stop();s.setNoAi(true);s.stopUsingItem();
                if(s.friendly()&&!s.auxiliary){
                    check(s.rosterId>0&&seen.add(s.rosterId)&&battle.commands(s),"roster or authority");
                    continue;
                }
                check(s.rosterId==0,"borrowed identity");
                int local=s.friendly()?s.file-c.count():s.file;
                boolean second=local>=10;
                int leader=s.friendly()?(second?4:5):(second?1:0);
                var company=s.friendly()?(second?reserve:vanguard):(second?wing:enemy);
                check(battle.commands(s)==(s.friendly()&&!second),"command leak file="+s.file);
                if(local==0||local==10)check(s.captain()&&s.face()==8+leader&&heads.add(leader),"wrong leader "+s.file);
                else if(s.role!=3)company.add(s);
                if(!s.friendly()){if(s.role==2)bows++;if(s.role==3)horses++;}
            }
            check(men.size()==50&&seen.size()==12&&heads.size()==4&&horses==4&&bows==6&&
                vanguard.size()==9&&reserve.size()==7&&enemy.size()==8&&wing.size()==8,"army split "+heads+" "+men.size());
            var plan=(FieldPlan)member(battle,"plan");
            centre=enemy.get(2).position().add(wing.get(2).position()).scale(.5).add(0,1,0);
            side=new Vec3(-plan.dz()*8+plan.dx()*13,7,plan.dx()*8+plan.dz()*13);
            trace("COLUMN_CONTACT_FILES captains="+heads+" own="+seen.size()+" support=10/8 command=10/0 foe=10/10 bows="+bows+" horse="+horses);
            formed=true;
        }
        private static void strike(Soldier victim,Soldier attacker){
            victim.stopUsingItem();victim.invulnerableTime=0;
            victim.hurt(attacker.damageSources().mobAttack(attacker),500);
            check(!victim.isAlive()&&victim.getHealth()<=0,"missed file "+victim.file);
        }
        private void fight(ServerPlayer p){
            check(field(p)==battle,"early battle end");
            strike(vanguard.get(1),enemy.get(2));
            strike(reserve.get(1),wing.get(2));strike(reserve.get(2),wing.get(2));
            strike(enemy.get(1),vanguard.get(4));
            strike(wing.get(0),reserve.get(4));strike(wing.get(1),reserve.get(4));strike(wing.get(2),reserve.get(4));
            hit=true;
        }
        private void first(ServerPlayer p){
            if(field(p)==battle&&(int)member(battle,"confirmUntil")>battle.time()){
                check(CampaignData.get(p).state.battles==0,"double settlement");
                confirmed=true;
            }
        }
        private void returnToMap(ServerPlayer p){
            world(p);
            var data=CampaignData.get(p);var c=data.state;
            check(c.encounter<0&&c.battles==1&&c.career.attached<0&&c.count()==12&&c.roster.valid(c)&&
                c.sites.get(1).guards()==guards&&c.sites.get(1).faction==0,"unrelated losses");
            check(lord(c,5).count==9&&lord(c,4).count==8&&lord(c,0).count==9&&lord(c,1).count==7,"column receipts");
            check((int)member(c.war.nations[2],"loss")==allyLoss+3&&
                (int)member(c.war.nations[0],"loss")==rivalLoss+4,"wartime bill");
            var log=c.fieldRecord;
            check(log.valid()&&log.personal()&&!log.walled()&&log.opponents()==20&&log.title().equals("撤军")&&
                log.summary().contains("友军阵亡 3 人")&&log.enemy().contains(lord(c,1).name),"wrong receipt "+log.summary());
            check(selected==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            for(long pos:shutter)check(court.getBlockState(net.minecraft.core.BlockPos.of(pos)).isAir(),"stale relief gate "+pos);
            court=null;shutter=null;
            var copy=CampaignData.load(data.save(new CompoundTag())).state;
            check(copy.fieldRecord.valid()&&Net.JSON.toJson(copy.fieldRecord).equals(Net.JSON.toJson(log))&&
                lord(copy,4).count==8&&lord(copy,1).count==7,"reload");
            trace("COLUMN_CONTACT_RETURN result="+log.title()+" ally=9/8 enemy=9/7 watch="+guards+" restored=true");
            complete=true;
        }
    }
    private static void menu(CampaignScreen map,int which){
        var actions=(List<?>)member(map,"actions");
        int i=which<0?actions.size()-1:which;
        check(i>=0&&i<actions.size(),"missing action");
        new SurveyChapters.Box(member(actions.get(i),"box")).hit(map);
    }
    private static void tap(Minecraft mc){
        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.map")){
            KeyMapping.click(key.getKey());return;
        }
        throw new AssertionError("no M");
    }
    private static void view(Minecraft mc,Trial t){
        var from=t.centre.add(t.side);
        var eye=new ArmorStand(mc.level,from.x,from.y,from.z);
        var look=t.centre.subtract(eye.getEyePosition());
        eye.setYRot(eye.yRotO=(float)Math.toDegrees(Math.atan2(-look.x,look.z)));
        eye.yHeadRot=eye.yHeadRotO=eye.getYRot();
        eye.setXRot(eye.xRotO=(float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
        eye.xo=from.x;eye.yo=from.y;eye.zo=from.z;
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;mc.setCameraEntity(eye);
    }
    private static void reset(Minecraft mc){
        mc.setCameraEntity(mc.player);mc.options.setCameraType(camera);mc.options.hideGui=hidden;
    }
    private static void next(){step++;age=0;}
    static void tick(Minecraft mc){
        if(trial==null||!trial.world.equals(scratch)){
            trial=new Trial();step=age=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        var t=trial;
        if(++age>420)t.fail(new AssertionError("timeout"));
        if(t.error!=null){
            trace("COLUMN_CONTACT_ERROR step="+step+" t="+age+" "+t.error);reset(mc);
            trace("COLUMN_CONTACT_END errors=1");trial=null;mc.stop();return;
        }
        try{
            switch(step){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen){t.drive(mc,t::prepare);next();}}
                case 1->{if(t.ready&&age>=16&&mc.screen instanceof CampaignScreen map){
                    var c=(Campaign)member(map,"c");
                    check(c.career.support(c)==18&&c.opposition()==20,"client source");
                    capture("columncontact-map");next();
                }}
                case 2->{if(age>=5&&mc.screen instanceof CampaignScreen map){menu(map,1);next();}}
                case 3->{if(age>=12&&mc.screen instanceof CampaignScreen map){
                    var plan=(Deployment.Brief)member(member(map,"brief"),"view");
                    check(plan!=null&&plan.enemyHorse()==4&&plan.enemyArchers()==6&&plan.enemyFoot()==10,"briefing");
                    capture("columncontact-plan");next();
                }}
                case 4->{if(age>=5&&mc.screen instanceof CampaignScreen map){menu(map,-1);next();}}
                case 5->{if(live(mc)){mc.getToasts().clear();t.drive(mc,t::inspect);next();}}
                case 6->{if(t.formed&&age>=5){view(mc,t);next();}}
                case 7->{if(age>=40){capture("columncontact-line");next();}}
                case 8->{if(age>=4){reset(mc);t.drive(mc,t::fight);next();}}
                case 9->{if(age>=12&&t.hit){tap(mc);next();}}
                case 10->{
                    if(age>=4&&t.confirmed){tap(mc);next();}
                    else if(age%3==0)t.drive(mc,t::first);
                }
                case 11->{if(mc.screen instanceof CampaignScreen){t.drive(mc,t::returnToMap);next();}}
                case 12->{if(t.complete&&age>=10&&mc.screen instanceof CampaignScreen map){
                    map.showPage((int)member(CampaignScreen.class,"FIELD_RECORD"));next();
                }}
                case 13->{if(age>=12){
                    capture("columncontact-report");reset(mc);
                    trace("COLUMN_CONTACT_END caps=4 own=12 split=10+8/10+10 restored=true errors=0");
                    trial=null;Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){t.fail(e);}
    }
}
