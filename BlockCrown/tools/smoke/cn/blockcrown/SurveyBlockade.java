package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;
import static cn.blockcrown.sim.Dominion.lord;

/** The sole gate fixture lives in a disposable Survey world. Cross on a
 * valid pass, lose the pass inside and leave without breaking any blocks. */
final class SurveyBlockade {
    private static final int TOWN=1,X=Realm.PLACES[TOWN].bx(),Z=Realm.PLACES[TOWN].bz();
    private static int step,age;
    private static Trial trial;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static final class Trial {
        final String world=scratch;
        volatile String error;
        volatile boolean ready;
        private ListTag bag;
        private int slot;
        private FieldGround ground;
        private long[] patched;
        private void drive(Minecraft mc,Consumer<ServerPlayer> work){
            ready=false;step++;age=0;
            SurveyTowns.drive(mc,p->{
                try{work.accept(p);ready=true;}
                catch(RuntimeException|AssertionError e){error=e.toString();}
            });
        }
        private void world(ServerPlayer p){
            var s=p.getServer();
            check(s!=null&&world.startsWith("Survey")&&world.equals(scratch)&&
                "blockade".equals(System.getProperty("blockcrown.survey"))&&s.isSingleplayerOwner(p.getGameProfile())&&
                s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==s.overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                field(p)==null&&!p.getPersistentData().contains(Battle.BACKUP),"not a fresh world");
        }
        private void assign(Object n,String key,int value){
            try{var f=n.getClass().getDeclaredField(key);f.setAccessible(true);f.setInt(n,value);}
            catch(ReflectiveOperationException e){throw new AssertionError("appointment "+key,e);}
        }
        private void prepare(ServerPlayer p){
            world(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.battles==0&&c.encounter<0&&c.paused,"unexpected ledger");
            slot=p.getInventory().selected;bag=p.getInventory().save(new ListTag());
            var town=c.sites.get(TOWN);
            c.time=95;c.setFoot(X,Z,true);c.career.realm=2;c.gear.color=2;c.career.rank=5;
            c.troops=new int[4];town.protectedUntil=0;
            var a=lord(c,4);var b=lord(c,5);
            // The opening relief army starts at this very gate. Barrack the
            // two lords elsewhere, or their genuine victory lifts the camp
            // at the first walking-clock turn, halfway through the circuit.
            var home=c.sites.get(0);
            for(var q:c.parties)if(q.kind==Dominion.NOBLE&&q.faction==town.faction){
                q.x=home.x;q.y=home.y;q.path.clear();q.readyAt=q.inactiveUntil=c.time+450;
            }
            for(var q:new Campaign.Party[]{a,b}){
                q.x=town.x;q.y=town.y;q.path.clear();q.inactiveUntil=0;q.readyAt=c.time+450;
                q.intent=Strategy.STORM;q.count=10;
            }
            a.camp=TOWN;a.destination=-1;b.camp=-1;b.destination=TOWN;
            var n=c.war.nations[2];n.policy=WarCouncil.SIEGE;n.target=TOWN;
            assign(n,"general",4);assign(n,"wing",5);
            check(Blockade.barred(c,TOWN)&&Blockade.post(c,b)!=null,"missing blockade");
            Net.sendView(p,c,0);
        }
        private void gate(ServerPlayer p,int side,boolean shut){
            check(field(p)!=null&&p.level().dimension()==Battle.DIM,"walk ended");
            var c=CampaignData.get(p).state;
            if(shut)check(Blockade.barred(c,TOWN),"siege lifted during walk at "+c.time+" side="+side);
            if(ground==null)ground=new FieldGround(p.serverLevel(),143748);
            int x=X+Blockade.dx(side)*Realm.WALL,z=Z+Blockade.dz(side)*Realm.WALL;
            int y=ground.atlas.column(x,z).floor()+1;
            for(int i=-3;i<=3;i++)for(int up=0;up<3;up++){
                var pos=new BlockPos(x+(side%2==0?i:0),y+up,z+(side%2==0?0:i));
                var block=p.serverLevel().getBlockState(pos);
                check(shut?GateShutters.timber(block.getBlock()):block.isAir(),side+" "+pos+" state="+block+" expected="+shut);
            }
            trace("BLOCKADE_GATE side="+side+" closed="+shut+" player="+p.blockPosition());
        }
        private void road(ServerPlayer p,int side,int d){
            int x=X+Blockade.dx(side)*(Realm.WALL+d),z=Z+Blockade.dz(side)*(Realm.WALL+d);
            Vec3 point=ground.required(x,z);
            p.connection.teleport(point.x,point.y,point.z,side*90,0);
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void fronts(ServerPlayer p){
            gate(p,0,true);
            check(p.getBlockZ()<=Z-Realm.WALL-6,"spawned inside");
            var c=CampaignData.get(p).state;
            for(int id:new int[]{4,5}){
                var post=Blockade.post(c,lord(c,id));check(post!=null,"missing camp "+id);
                var men=p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(35),s->s.face()==id+8);
                check(men.size()==1&&Math.hypot(men.get(0).getX()-post.x(),men.get(0).getZ()-post.z())<7&&
                      men.get(0).getZ()<Z-Realm.WALL,"army in market "+id+" "+men);
            }
            road(p,0,8);
        }
        private void stop(ServerPlayer p){
            gate(p,0,true);
            check(p.getBlockZ()>=Z-Realm.WALL-3&&p.getBlockZ()<Z-Realm.WALL,"W did not meet timber "+p.position());
            road(p,1,8);
        }
        private void permit(ServerPlayer p){
            gate(p,0,true);
            patched=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray("shutter");
            check(patched.length>=4*40&&patched.length<=4*49,"four gates "+patched.length);
            var c=CampaignData.get(p).state;
            c.compact.decrees.pass[0]=c.day()+1;
            check(!Blockade.barred(c,TOWN)&&!TradeGuide.open(c,TOWN),"pass reopened trade");
        }
        private void admitted(ServerPlayer p){
            gate(p,0,false);
            check(p.getBlockZ()>Z-Realm.WALL+1,"pass did not admit walker "+p.position());
            var c=CampaignData.get(p).state;c.compact.decrees.pass[0]=0;
            road(p,0,-9);
        }
        private void egress(ServerPlayer p){
            gate(p,0,false);
            check(Blockade.barred(CampaignData.get(p).state,TOWN),"expired pass");
            p.connection.teleport(p.getX(),p.getY(),p.getZ(),180,0);
        }
        private void released(ServerPlayer p){
            check(p.getBlockZ()<Z-Realm.WALL-6,"blocked inside "+p.position());
            gate(p,0,true);
            var c=CampaignData.get(p).state;
            lord(c,4).camp=-1;
            check(!Blockade.barred(c,TOWN),"stale camp");
        }
        private void settled(ServerPlayer p){
            gate(p,0,false);
            var c=CampaignData.get(p).state;
            lord(c,4).camp=TOWN;c.career.realm=Dominion.FREE;c.gear.color=Dominion.CROWN;
        }
        private void neutral(ServerPlayer p){
            gate(p,0,false);
            var c=CampaignData.get(p).state;c.career.realm=c.gear.color=2;
        }
        private void clean(ServerPlayer p){
            world(p);
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"backup");
            for(long raw:patched)check(ground.level.getBlockState(BlockPos.of(raw)).isAir(),"orphan "+BlockPos.of(raw));
            check(CampaignData.get(p).state.battles==0,"walking counted as battle");
        }
        private void login(ServerPlayer p){
            gate(p,0,true);
            var copy=p.getPersistentData().getCompound(Battle.BACKUP).copy();
            check(copy.getLongArray("shutter").length>=40,"no emergency snapshot");
            CampaignServer.left(new PlayerEvent.PlayerLoggedOutEvent(p));
            check(field(p)==null&&p.getPersistentData().contains(Battle.BACKUP),"disconnect moved player");
            // Exercise login with the snapshot that could already have
            // reached disk, before the integrated server finished cleanup.
            p.getPersistentData().put(Battle.BACKUP,copy);
            CampaignServer.entered(new PlayerEvent.PlayerLoggedInEvent(p));
            clean(p);
        }
    }
    private static void map(Minecraft mc){
        for(var k:mc.options.keyMappings)if(k.getName().equals("key.blockcrown.map")){
            KeyMapping.click(k.getKey());return;
        }
        throw new AssertionError("no map button");
    }
    static void tick(Minecraft mc){
        if(trial==null||!trial.world.equals(scratch)){trial=new Trial();step=age=0;}
        var t=trial;
        if(++age>380||t.error!=null){
            mc.options.keyUp.setDown(false);
            trace("BLOCKADE_ERROR step="+step+" t="+age+" "+t.error);
            trace("BLOCKADE_END errors=1");trial=null;mc.stop();return;
        }
        if(step>0&&!t.ready)return;
        try{
            switch(step){
                case 0->{if(age>=16&&mc.screen instanceof CampaignScreen)t.drive(mc,t::prepare);}
                case 1,17->{if(age>=14){Net.send("enter",0,0);step++;age=0;}}
                case 2->{if(age>=35&&live(mc)){mc.getToasts().clear();t.drive(mc,t::fronts);}}
                case 3->{
                    mc.options.keyUp.setDown(age>=4&&age<62);
                    if(age==21)capture("blockade-north");
                    if(age>=65)t.drive(mc,t::stop);
                }
                case 4,5,6->{if(age>=33){int d=step-3;t.drive(mc,p->{t.gate(p,d,true);t.road(p,(d+1)%4,8);});}}
                case 7->{if(age>=30)t.drive(mc,t::permit);}
                case 8->{
                    mc.options.keyUp.setDown(age>=30&&age<108);
                    if(age==37)capture("blockade-pass");
                    if(age>=109)t.drive(mc,t::admitted);
                }
                case 9->{if(age>=32)t.drive(mc,t::egress);}
                case 10->{
                    mc.options.keyUp.setDown(age>=5&&age<105);
                    if(age==12)capture("blockade-exit");
                    if(age>=132)t.drive(mc,t::released);
                }
                case 11->{if(age>=30)t.drive(mc,t::settled);}
                case 12->{if(age>=30)t.drive(mc,t::neutral);}
                case 13->{if(age>=32)t.drive(mc,p->t.gate(p,0,true));}
                case 14->{map(mc);step++;age=0;}
                case 15->{if(mc.screen instanceof CampaignScreen)t.drive(mc,t::clean);}
                case 16->{step++;age=0;}
                case 18->{if(age>=46&&live(mc))t.drive(mc,t::login);}
                case 19->{if(mc.player!=null&&mc.player.level().dimension()==net.minecraft.world.level.Level.OVERWORLD){
                    trace("BLOCKADE_END gates=4 walk=true permit=true release=true neutral=true exit=true M=true loginEvents=true restored=true errors=0");
                    trial=null;Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError e){t.error=e.toString();}
    }
}
