package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.SiegeCalls;
import cn.blockcrown.sim.SiegeVoices;
import cn.blockcrown.sim.SiegeVoices.Cue;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Set;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;
/** Four battles in an isolated world. Read actual system messages. No
 * writing to the reaction clock, climbing state, shot or kill counters. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyWallVoices {
    private static volatile Trial current;
    private static int age,stage;
    private static CameraType camera;
    private static boolean hidden;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    @SubscribeEvent public static void message(ClientChatReceivedEvent.System e){
        var t=current;
        if(t==null)return;
        var text=e.getMessage().getString();
        if(text.contains("：“"))t.heard.add(text);
    }
    private static final class Trial {
        final int round;
        final String world=Survey.scratch;
        final List<String> heard=new CopyOnWriteArrayList<>(),expected=new ArrayList<>();
        final List<Integer> times=new ArrayList<>();
        final Set<BlockPos> journal=new HashSet<>();
        volatile boolean ready,active,exit,back,press,forward;
        volatile String photo,error;
        Battle battle;
        Siege wall;
        SiegeLadders.Run west,east;
        Soldier runner,second,bow,victim;
        ListTag bag;
        int t,slot,complete,stepAt;
        boolean playerLadder,playerDeck,hand,hand2,freed;
        boolean grave(){return round==3;}
        Trial(int round){this.round=round;}
        void fail(Throwable e){if(error==null)error=e.toString();active=false;forward=false;}
        void scratch(ServerPlayer p){
            check("wallvoices".equals(System.getProperty("blockcrown.survey"))&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"scratch only");
        }
        static void supply(Campaign c,int round){
            c.renown=80;c.gold=2200;c.cargo[0]=48;c.morale=85;c.career.wounds=0;c.paused=true;
            c.troops=round==2?new int[]{1,2,4,0}:round==3?new int[]{14,2,2,0}:new int[]{3,1,4,0};
            c.roll.cohort.role=round==2?new int[]{1,0,2}:new int[]{0,1,2};
            var fort=Realm.PLACES[1];
            c.setFoot(fort.bx(),fort.bz(),true);
            var site=c.sites.get(1);site.wall=100;site.work=1;site.watch=new int[]{3,0,1,0};
            c.command("invest",0,0);
            check(c.domain.siege==1,"investment "+round+" "+c.message);
            if(round==3){
                c.command("ram",1,0);
                for(int i=0;i<800&&!c.paused;i++)c.tick();
                check(c.domain.ram==2,"ram");
            }
            for(int kit:round==3?new int[]{SiegeTrain.ENGINE,SiegeTrain.LADDERS,SiegeTrain.POTS}:new int[]{SiegeTrain.LADDERS}){
                c.command("siegeTrain",kit,3);
                for(int n=0;n<800&&!c.paused;n++)c.tick();
                check(c.domain.siegeTrain.has(kit),"stores "+kit+" "+c.message);
            }
            site.watch=new int[]{3,0,1,0};
            c.command("storm",0,0);
            check(c.encounter>=0&&c.parties.get(c.encounter).kind==Dominion.GATE,"storm "+c.message);
        }
        void prepare(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748L&&c.battles==round&&c.encounter<0,"new campaign");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            supply(c,round);
            var gear=new SiegeCalls(c,false,1);
            for(int clock=0;clock<270;clock++){
                var line=gear.take(clock,grave(),grave()?5:0,true,grave()?4:0,7);
                if(line!=null)expected.add(line.text());
            }
            check(expected.size()==(grave()?4:1),"supply roster");
            if(round<2){
                var voice=new SiegeVoices(c,false,1).landing(320,1,round==1,false);
                expected.add(voice.by()+"："+voice.words());
            }
            Net.sendView(p,c,0);ready=true;
        }
        private void face(ServerPlayer p,Vec3 from,Vec3 target){
            var d=target.subtract(from.add(0,p.getEyeHeight(),0));
            p.connection.teleport(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void pause(Soldier s){
            battle.disengage(s);s.setNoAi(true);s.getNavigation().stop();s.stopUsingItem();
        }
        Vec3 at(int x,int z){return wall.ground.required(wall.x+x,wall.z+z);}
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"not in field");
            wall=(Siege)member(battle,"siege");
            west=wall.ladders.flank(-1);east=wall.ladders.flank(1);
            check(wall!=null&&!wall.defending&&west!=null&&east!=null,"two towers");
            if(grave()){
                check(wall.cart!=null&&wall.artillery.pots.left()==4&&wall.artillery.guns.size()==1,"stores missing");
                for(Soldier s:wall.artillery.men){
                    pause(s);
                    if(!s.friendly()&&s.parapet&&s.role==2)bow=s;
                    if(!s.friendly()||s.comrade()>=0||s.role!=0||wall.ladders.detailed(s)||wall.artillery.operator(s))continue;
                    if(runner==null)runner=s;
                    else if(victim==null)victim=s;
                }
                check(bow!=null&&runner!=null&&victim!=null,"no test detail");
                face(p,at(-2,-15),at(0,-8));
            }else{
                runner=west.carrier;second=round==2?east.carrier:null;
                check(runner!=null&&runner.comrade()==(round==2?0:1),"west roll "+(runner==null?"none":runner.comrade()));
                if(round==2)check(second!=null&&second.comrade()==1,"east roll "+(second==null?"none":second.comrade()));
                for(Soldier s:wall.artillery.men)if(s!=runner&&s!=second)pause(s);
                if(round==1){
                    face(p,west.foot,new Vec3(west.foot.x,west.foot.y+4,west.foot.z+4));
                }else{
                    battle.reposition(runner,wall.ground.required(west.p.x(),wall.z-13),0);
                    if(second!=null)battle.reposition(second,wall.ground.required(east.p.x(),wall.z-42),0);
                    face(p,wall.ground.required(west.p.x()+3,wall.z-14),west.foot.add(0,7,1));
                }
            }
            active=true;
        }
        private void catalogue(ServerPlayer p){
            long[] saved=p.getPersistentData().getCompound(Battle.BACKUP).getLongArray(SiegeLadders.SAVED);
            check(saved.length==west.parts.size()+east.parts.size()&&saved.length<=84,"journal drift");
            for(long n:saved)journal.add(BlockPos.of(n));
        }
        private boolean real(SiegeLadders.Run r){
            return r.carrier!=null&&r.carrier.gesture()==Motion.CLIMB&&r.carrier.onClimbable()&&
                r.carrier.getBlockX()==r.p.x()&&r.carrier.getBlockZ()==r.p.z()-5&&
                wall.level.getBlockState(r.carrier.blockPosition()).is(Blocks.LADDER);
        }
        void assault(ServerPlayer p){
            if(round==1){
                if(t==8)press=true;
                if(west.up&&!playerDeck){
                    forward=true;
                    if(p.onClimbable()&&p.getY()>=west.p.foot()+2)playerLadder=true;
                    if(p.getY()>=west.p.deck()+.8&&p.getZ()>=wall.z-1.85){
                        forward=false;
                        if(p.onGround()&&!p.onClimbable()&&(boolean)member(wall.voices,"above")){
                            var base=p.blockPosition().below();
                            check(base.getX()==west.p.x()&&base.getZ()>=wall.z-2&&base.getZ()<=wall.z+1&&
                                base.getY()==west.p.deck()&&!west.parts.contains(base)&&
                                wall.level.getBlockState(base).isCollisionShapeFullBlock(wall.level,base),"not stone "+base);
                            check(playerLadder&&wall.ladders.landed==0,"climb order");
                            playerDeck=true;
                            // Look between the sword and shield, one row behind
                            // the wall walk so the eastern route stays open.
                            var spot=wall.route.deck(west.p.x(),wall.z+1);
                            check(spot!=null,"observation post");
                            face(p,spot,new Vec3(west.foot.x,west.p.deck()+2.18,wall.z-1.4));
                            trace("WALLVOICES_PLAYER t="+t+" climbed=true base="+base+" d="+(base.getZ()-wall.z));
                        }
                    }
                }
                check(t<50||west.up,"R failed "+wall.status());
            }
            if(real(west))hand=true;
            if(real(east))hand2=true;
            if(west.up||east.up)catalogue(p);
            if(west.arrivals<1){
                check(east.arrivals==0,"late western crew");
                return;
            }
            check(hand&&runner.isAlive()&&wall.voices.script.spent(Cue.LANDING),"missing first climber");
            if(round==1)check(playerDeck,"player not first");
            if(round==2&&east.arrivals<1)return;
            if(round==2)check(hand2&&second.isAlive(),"no second climb");
            finishEvent(round==2?0:1);
        }
        void casualty(ServerPlayer p){
            var gallery=wall.gallery;
            if(wall.age>=271&&stepAt==0){
                check(times.size()==4&&wall.age-times.get(3)>=60,"crowded stock "+times);
                check(gallery.impacts==0&&!gallery.rack.pulling(),"premature stone");
                stepAt=wall.age;
                battle.reposition(victim,at(0,-8),0);battle.reposition(runner,at(1,-8),0);
                victim.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);victim.setHealth(1);
                bow.setNoAi(false);
            }
            if(gallery.rack.pulling()&&!freed){runner.setNoAi(false);freed=true;}
            if(gallery.releases>0)bow.setNoAi(true);
            if(gallery.impacts==0)return;
            check(!victim.isAlive()&&runner.isAlive()&&gallery.scatter.stepped==1&&wall.voices.script.spent(Cue.SCATTER),
                "no real combined fatality and escape "+victim.getHealth()+"/"+runner.getHealth()+"/"+gallery.scatter.stepped);
            finishEvent(0);
        }
        void finishEvent(int count){
            check(wall.voices.script.count()==count&&times.size()==expected.size(),"reaction "+times+" "+wall.voices.last);
            if(complete==0){complete=t;return;}
            if(t-complete==9)photo=switch(round){
                case 0->"wallvoices-first";case 1->"wallvoices-behind";case 2->"wallvoices-quiet";default->"wallvoices-loss";
            };
            if(t-complete<25)return;
            check(heard.containsAll(expected)&&heard.stream().filter(expected::contains).toList().equals(expected),
                "chat mismatch "+heard+" expected "+expected);
            trace("WALLVOICES_CONFIRM round="+round+" t="+t+" chat="+expected.size()+" ticks="+times+
                " player="+playerDeck+" count="+count+" first="+runner.comrade()+" landed="+wall.ladders.landed+
                " died="+(victim!=null&&!victim.isAlive())+" voice="+wall.voices.last);
            active=false;exit=true;
        }
        void observe(ServerPlayer p){
            if(p!=wall.hero)return;
            var script=wall.voices.script;
            if(!script.ready(wall.age+59)){
                check(times.isEmpty()||wall.age-times.get(times.size()-1)>=60,"too close");
                times.add(wall.age);
            }
            t++;
            if(t%64==0)trace("WALLVOICES_TICK round="+round+" t="+t+" actor="+runner.position()+
                " W="+west.stage+" E="+east.stage+" p="+p.position()+" lines="+times+
                " dodge="+wall.gallery.scatter.stepped+" calls="+wall.voices.script.count());
            check(field(p)==battle&&!wall.opened&&t<920,"stalled "+times+" "+wall.status());
            if(grave())casualty(p);else assault(p);
        }
        void finish(ServerPlayer p){
            scratch(p);
            var c=CampaignData.get(p).state;
            check(c.battles==round+1&&c.encounter<0&&field(p)==null,"settlement");
            check(c.domain.siegeTrain.assault()==1&&c.domain.siege<0,"stores reused");
            check(slot==p.getInventory().selected&&bag.equals(p.getInventory().save(new ListTag())),"inventory");
            for(var at:journal)check(wall.level.getBlockState(at).isAir(),"left behind "+at);
            for(var actor:wall.level.getAllEntities())check(actor.isRemoved()||
                !(actor instanceof Soldier||actor instanceof SiegeCart||actor.getTags().contains(Battle.MOUNT)),"actor left");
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
        SurveyTowns.drive(mc,p->{try{action.accept(p);}catch(RuntimeException|AssertionError ex){t.fail(ex);}});
    }
    private static void next(){age=0;stage++;}
    private static void restore(Minecraft mc){
        mc.options.keyUp.setDown(false);
        mc.options.hideGui=hidden;
        mc.options.setCameraType(camera);
    }
    static void tick(Minecraft mc){
        if(current==null||!Survey.scratch.equals(current.world)){
            current=new Trial(0);age=stage=0;camera=mc.options.getCameraType();hidden=mc.options.hideGui;
        }
        Trial r=current;
        if(++age>(stage==3?1600:330))r.fail(new AssertionError("screen "+stage));
        if(r.error!=null){
            trace("WALLVOICES_ERROR round="+r.round+" stage="+stage+" t="+r.t+" "+r.error);
            trace("WALLVOICES_END errors=1");restore(mc);mc.stop();return;
        }
        try{
            switch(stage){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){drive(mc,r,r::prepare);next();}}
                case 1->{if(age>=18&&r.ready){Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    drive(mc,r,r::arrange);next();
                }}
                case 3->{
                    if(age%20==0)mc.getToasts().clear();
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.press){
                        r.press=false;
                        for(var key:mc.options.keyMappings)if(key.getName().equals("key.blockcrown.bash")){
                            KeyMapping.click(key.getKey());break;
                        }
                    }
                    mc.options.keyUp.setDown(r.forward);
                    if(r.exit){mc.options.keyUp.setDown(false);Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){drive(mc,r,r::finish);next();}
                }
                case 5->{if(r.back){
                    if(r.round<3){current=new Trial(r.round+1);age=stage=0;return;}
                    trace("WALLVOICES_END climbs=3 stocks=4 first=true player=true silent=true fatal=true restored=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
