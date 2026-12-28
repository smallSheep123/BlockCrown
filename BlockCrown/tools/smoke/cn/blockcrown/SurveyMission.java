package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.client.ClientEvents;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.FerryPlan;
import cn.blockcrown.sim.FieldMission;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import static cn.blockcrown.Survey.*;

/** Three council tickets in the same disposable world. Remove opposition only
 * after deployment to test that objectives, not army size, settle the field. */
final class SurveyMission {
    private static final int DAY=240;
    private static String world;
    private static int phase,age,goal,serial,kind,slot,merit,care,battles,count,fallen;
    private static int began,army,guard,points,polls;
    private static volatile boolean arrived;
    private static Soldier runner;
    private static FerryPlan crossing;
    private static volatile String error;
    private static volatile boolean ready;
    private static ListTag bag;
    private static FieldOperation operation;
    private static Vec3[] piles;
    private static List<Display> marks;
    private static boolean marker;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static Object read(Class<?> type,Object owner,String name){
        try{
            var field=type.getDeclaredField(name);field.setAccessible(true);return field.get(owner);
        }catch(ReflectiveOperationException e){throw new AssertionError(name,e);}
    }
    private static Battle session(ServerPlayer p){
        return (Battle)((Map<?,?>)read(CampaignServer.class,null,"FIELDS")).get(p.getUUID());
    }
    private static Net.Field hud(){
        var bar=read(ClientEvents.class,null,"ribbon");
        return bar==null?null:(Net.Field)read(bar.getClass(),bar,"state");
    }
    private static void phase(int n){phase=n;age=0;}
    private static void server(Minecraft mc,Consumer<ServerPlayer> fn,int next){
        ready=false;phase(next);
        SurveyTowns.drive(mc,p->{
            try{
                check("mission".equals(System.getProperty("blockcrown.survey"))&&
                    p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                    .getFileName().toString().equals(Survey.scratch),"wrong world");
                fn.accept(p);ready=true;
            }catch(RuntimeException|AssertionError e){error=e.toString();}
        });
    }
    private static void ticket(ServerPlayer p,boolean bell){
        var c=CampaignData.get(p).state;
        check(c.seed==143748L&&p.level()==p.getServer().overworld()&&
            p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&!p.getPersistentData().contains(Battle.BACKUP),"fixture");
        if(!bell){
            var inv=p.getInventory();slot=inv.selected;marker=inv.getItem(22).isEmpty();
            if(marker)inv.setItem(22,new ItemStack(Items.COMPASS));
            bag=inv.save(new ListTag());battles=c.battles;
            c.time=105;c.paused=true;c.career.realm=0;c.career.rank=3;c.gear.color=0;
            c.troops=new int[]{8,0,0,0};c.roll.enlisted(c,0);
            count=c.count();merit=c.career.merit;
        }
        int page=bell?105:101,action=bell?1:2,site=bell?15:9;
        Campaign.Site at=c.sites.get(site);
        c.x=at.x;c.y=at.y;c.here=site;
        c.fronts.besieged(c,site,bell?1:0);
        for(var o:Council.page(c,page).options())if((o.packet()&31)==action){
            check(o.available(),"locked "+o.blocked());
            c.command("council",page,o.packet());
            break;
        }
        check(c.mission.valid(c)&&c.mission.type==(bell?FieldMission.BELL:FieldMission.TIMBER),"ticket "+c.message);
        serial=c.mission.serial;kind=c.mission.type;care=c.compact.care;
        trace("MISSION_TICKET serial="+serial+" type="+kind+" troops="+count);
        Net.sendView(p,c,0);
    }
    /** Reserve the crossing before the actual army gets there. The ordinary
     * campaign viewer advances time, not a server-thread busy loop. */
    private static void reserveCrossing(ServerPlayer p){
        var c=CampaignData.get(p).state;
        c.time=7*DAY+60;c.speed=4;c.fraction=0;
        c.career.realm=c.gear.color=3;c.career.rank=5;
        c.war.nations[3].discord=40;
        var spot=c.sites.get(23);
        c.x=spot.x;c.y=spot.y;c.here=23;
        var captain=Dominion.lord(c,7);
        captain.readyAt=c.time+8;
        check(Math.hypot(captain.x-spot.x,captain.y-spot.y)>5,"captain already here");
        c.fronts.week(c);
        began=c.time;army=captain.count;guard=spot.guards();points=c.war.score(3,1);
        arrived=false;polls=0;
        for(var o:Council.page(c,106).options())if((o.packet()&31)==3){
            check(o.available(),"joint order "+o.blocked());
            c.command("council",106,o.packet());
            break;
        }
        check(!c.mission.active()&&c.encounter<0&&c.waitUntil>began&&!c.paused,"instant army "+c.message);
        trace("MISSION_RESERVED time="+began+" army="+army+" watch="+guard);
        Net.sendView(p,c,0);
    }
    private static void inspectMarch(ServerPlayer p){
        var c=CampaignData.get(p).state;
        var captain=Dominion.lord(c,7);
        if(!c.mission.active()){
            check(!c.paused&&c.encounter<0&&c.time-began<DAY,"march stopped "+c.message);
            return;
        }
        check(c.time>began&&c.paused&&c.mission.valid(c)&&c.mission.type==FieldMission.PINCER&&
            c.mission.escorts()==army&&c.mission.watch()&&c.parties.get(c.encounter).count==guard&&
            captain.x==c.x&&captain.y==c.y,"false meeting");
        serial=c.mission.serial;kind=c.mission.type;
        trace("MISSION_CONTACT elapsed="+(c.time-began)+" army="+army+" watch="+guard);
        arrived=true;
    }
    private static void crossingRanks(Battle b,ServerPlayer p,boolean fight){
        int allies=0,foes=0,chief=0;
        Soldier target=null;
        var positions=new HashSet<BlockPos>();
        for(Object actor:(List<?>)read(Battle.class,b,"men")){
            Soldier s=(Soldier)actor;
            check(s.isAlive(),"premature casualty");
            if(!fight){
                check(positions.add(BlockPos.containing(s.station)),"overlapping ranks");
                if(s.friendly())check(s.station.z>p.getZ()&&s.station.distanceToSqr(p.position())>=4,"blocked entry");
            }
            s.setNoAi(true);s.getNavigation().stop();s.nextStrike=Integer.MAX_VALUE;
            if(!s.friendly()){
                foes++;
                check(s.watchman,"wrong garrison");
                if(!fight&&s.role<=1&&runner==null)runner=s;
                if(fight)s.hurt(p.damageSources().genericKill(),128);
            }else if(s.auxiliary){
                allies++;
                if(s.captain()&&s.face()==15)chief++;
                else target=s;
            }
        }
        check(chief==1&&allies==army&&foes==guard&&target!=null,"crossing roster "+chief+"/"+allies+"/"+foes);
        if(fight){
            target.hurt(p.damageSources().genericKill(),128);
            check(!target.isAlive(),"allied casualty");
        }else trace("MISSION_JOINT leader=7 men="+allies+" guards="+foes);
    }
    private static void ford(ServerPlayer p){
        var ground=(FieldGround)read(FieldOperation.class,operation,"ground");
        var atlas=ground.atlas;var level=p.serverLevel();
        crossing=atlas.ferry(FerryPlan.CLIFF);
        check(crossing.field().x()==p.getBlockX()&&crossing.field().z()==p.getBlockZ(),"wrong bank");
        int wet=0,lamps=0,plates=0,deckY=-1;
        BlockPos old=null,keep=null,plank=null;
        for(int x=crossing.x-17;x<=crossing.x+17;x++)for(int z=crossing.z-9;z<=crossing.z+9;z++){
            var col=atlas.column(x,z);
            int style=crossing.material(x,z);
            var pos=new BlockPos(x,col.floor(),z);
            var state=level.getBlockState(pos);
            if(style==FerryPlan.LIGHT){
                check(level.getBlockState(pos.above(4)).is(Blocks.LANTERN),"missing ferry light");lamps++;
            }
            if(!col.flooded()){
                check(state.getFluidState().isEmpty(),"water outside bank");
                if(Math.abs(x-crossing.x)<=4){
                    check(ground.exact(x,z,true)!=null,"blocked crossing");
                    if(style==FerryPlan.DECK||style==FerryPlan.TIE){
                        if(deckY==-1)deckY=col.floor();
                        check(col.floor()==deckY&&state==FerryWorks.surface(crossing,x,z,style),"deck step");
                        plates++;
                        if(plank==null&&crossing.raised(x,z)&&atlas.originalCrop(x,z,atlas.original(x,z))==0)
                            plank=pos;
                    }
                }
                continue;
            }
            check(state.is(Blocks.WATER)&&state.getFluidState().isSource(),"missing water");
            wet++;
            if(atlas.originalCrop(x,z,atlas.original(x,z))==0){
                if(old==null)old=pos;
                else if(keep==null)keep=pos;
            }
        }
        check(wet>=80&&lamps>=2&&old!=null&&keep!=null&&plank!=null&&plates>=40,"dry crossing");
        // In the disposable survey only, emulate an untouched legacy
        // column, a protected build and an unraised bank.
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
        int x=old.getX(),z=old.getZ();
        var original=MarchGenerator.skin(atlas.original(x,z),x,z).defaultBlockState();
        int px=plank.getX(),pz=plank.getZ();
        var top=level.getBlockState(plank);
        var foot=level.getBlockState(plank.below());
        try{
            level.setBlock(old,original,flags);
            level.setBlock(keep,Blocks.POLISHED_DEEPSLATE.defaultBlockState(),flags);
            level.setBlock(plank,Blocks.AIR.defaultBlockState(),flags);
            level.setBlock(plank.below(),MarchGenerator.skin(atlas.original(px,pz),px,pz).defaultBlockState(),flags);
            var landing=ground.exact(px,pz,true);
            check(landing!=null&&landing.y==plank.getY(),"no fallback in old chunk");
            var works=new FerryWorks(ground);
            for(int i=1;i<=15;i++)works.tick(p.getBlockX(),p.getBlockZ(),i);
            check(level.getBlockState(old).is(Blocks.WATER)&&level.getBlockState(keep).is(Blocks.POLISHED_DEEPSLATE),
                "unsafe old terrain projection");
            landing=ground.exact(px,pz,true);
            check(level.getBlockState(plank)==top&&landing!=null&&landing.y==plank.getY()+1,"old landing not raised");
        }finally{
            level.setBlock(old,Blocks.WATER.defaultBlockState(),flags);
            level.setBlock(keep,Blocks.WATER.defaultBlockState(),flags);
            level.setBlock(plank.below(),foot,flags);
            level.setBlock(plank,top,flags);
        }
        trace("MISSION_FERRY source="+wet+" lights="+lamps+" plates="+plates+" old=true raised=true protected=true");
        check(runner!=null&&runner.getBlockZ()<crossing.z-8,"no far bank infantry");
        runner.setNoAi(false);runner.nextStrike=Integer.MAX_VALUE;
        arrived=false;polls=0;
    }
    private static void follow(ServerPlayer p){
        check(session(p)!=null&&runner.isAlive()&&!runner.isInWater(),"lost soldier in stream");
        if(runner.getZ()<crossing.z+4)return;
        runner.getNavigation().stop();runner.setNoAi(true);
        trace("MISSION_FORD_AI dry=true x="+runner.getBlockX()+" z="+runner.getBlockZ());
        arrived=true;
    }
    private static void inspect(ServerPlayer p){
        Battle b=session(p);
        check(b!=null&&!b.town&&b.returnPage==11&&p.getPersistentData().contains(Battle.BACKUP),"missing field");
        operation=(FieldOperation)read(Battle.class,b,"operation");
        marks=p.serverLevel().getEntitiesOfClass(Display.class,p.getBoundingBox().inflate(88),
            e->e.getTags().contains(Battle.MOUNT));
        if(kind==FieldMission.PINCER){runner=null;crossingRanks(b,p,false);return;}
        check(operation!=null&&marks.size()>=10,"missing props "+marks.size());
        if(kind==FieldMission.BELL)return;
        piles=((List<?>)read(FieldOperation.class,operation,"goals")).toArray(Vec3[]::new);
        check(piles.length==3,"oil stacks");
        Soldier[] friends=(Soldier[])read(Battle.class,b,"cohort");
        for(int i=0;i<3;i++)check(friends[i]!=null&&friends[i].getName().getString()
                .contains(new String[]{"阿粟","石满","小杵"}[i]),"cohort "+i);
        for(Soldier s:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(76))){
            s.setNoAi(true);s.getNavigation().stop();s.nextStrike=Integer.MAX_VALUE;
        }
        trace("MISSION_DEPLOY cohort=3 markers="+marks.size()+" piles=3");
    }
    private static void clear(ServerPlayer p){
        var b=session(p);
        Soldier[] friends=(Soldier[])read(Battle.class,b,"cohort");
        fallen=1;
        int enemies=0;
        for(Soldier s:p.serverLevel().getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(76))){
            if(!s.friendly()){s.discard();enemies++;}
        }
        friends[fallen].hurt(p.damageSources().genericKill(),128);
        check(enemies>=6&&!friends[fallen].isAlive(),"no field casualty");
        trace("MISSION_FALL enemy="+enemies+" cohortMask="+(1<<fallen));
    }
    private static void approach(ServerPlayer p){
        check(session(p)!=null&&CampaignData.get(p).state.mission.active(),"auto-settled after last enemy");
        var at=piles[goal];
        var ground=(FieldGround)read(FieldOperation.class,operation,"ground");
        Vec3 feet=ground.exact((int)Math.floor(at.x),(int)Math.floor(at.z)+2,false);
        if(feet==null||feet.distanceToSqr(at)>10)feet=at;
        p.connection.teleport(feet.x,feet.y,feet.z,180,14);p.setDeltaMovement(Vec3.ZERO);
    }
    private static void returned(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(session(p)==null&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL,"return");
        check(!c.mission.active()&&c.mission.serial==serial&&c.encounter<0&&c.mission.valid(c)&&
            c.battles==battles&&c.fronts.valid(c),"duplicate or generic settlement");
        check(bag.equals(p.getInventory().save(new ListTag()))&&p.getInventory().selected==slot,"inventory");
        check(marks.stream().noneMatch(Display::isAlive),"surviving props");
        int status=c.roll.status(fallen);
        check(c.count()==count-1&&status==1&&c.roll.status(0)==0&&c.roll.status(2)==0,
            "casualty transfer count="+c.count()+" status="+status);
        check(c.career.merit==merit+10,"merit "+c.career.merit);
        if(kind==FieldMission.BELL){
            check(c.compact.care==care,"retreat awarded care");
            trace("MISSION_WITHDRAW clean=true inventory=true");
        }else if(kind==FieldMission.PINCER){
            int score=points+10+Math.max(3,Math.min(12,guard/2));
            check(Dominion.lord(c,7).count==army-1&&c.sites.get(23).guards()==0&&
                c.war.score(3,1)==score&&c.war.wins(c,3)==1&&c.here==23,"joint outcome");
            if(marker)p.getInventory().setItem(22,ItemStack.EMPTY);
            trace("MISSION_SETTLED auxiliary=1 watch="+guard+" score="+score+" inventory=true");
        }else trace("MISSION_SUCCESS oil=3 merit=10 cohortWounded="+fallen+" inventory=true");
    }
    private static boolean live(Minecraft mc){
        return mc.player!=null&&mc.screen==null&&mc.player.level().dimension()==Battle.DIM;
    }
    private static void press(int key){KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(key));}
    static void tick(Minecraft mc){
        if(!Survey.scratch.equals(world)){world=Survey.scratch;phase(0);goal=0;error=null;}
        if(++age>260)error="timeout "+phase+" goal="+goal;
        if(error!=null){trace("MISSION_ERROR "+error);trace("MISSION_END errors=1");mc.stop();return;}
        try{
            switch(phase){
                case 0->{if(age>=10&&mc.screen instanceof CampaignScreen)server(mc,p->ticket(p,false),1);}
                case 1->{if(ready&&age>=7){Net.send("fight",serial,kind);phase(2);}}
                case 2->{if(live(mc)){
                    // A dimension change precedes both the display spawn packets
                    // and the first full tick for the destination chunks.
                    if(kind!=FieldMission.PINCER){
                        int shown=mc.level.getEntitiesOfClass(Display.class,mc.player.getBoundingBox().inflate(88)).size();
                        if(shown<10){if(age>=252)throw new AssertionError("client props "+shown+" type="+kind);return;}
                        trace("MISSION_VIEW type="+kind+" clientProps="+shown);
                    }
                    mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.getToasts().clear();server(mc,SurveyMission::inspect,3);
                }}
                case 3->{
                    Net.Field hud=hud();
                    if(kind==FieldMission.PINCER){
                        if(ready&&live(mc)&&age>=55&&hud!=null&&hud.task().contains("合击")
                                &&runner!=null&&mc.level.getEntity(runner.getId())!=null){
                            capture("mission-crossing");
                            server(mc,SurveyMission::ford,13);
                        }
                        return;
                    }
                    if(!ready||!live(mc)||age<30||hud==null||!hud.task().contains("R "))return;
                    if(kind==FieldMission.BELL){
                        check(hud.clock()<=180&&hud.task().contains("叫醒"),"bell HUD");
                        capture("mission-bell");press(GLFW.GLFW_KEY_M);phase(9);
                    }else{
                        check(hud.gauge()==0&&hud.clock()<=300&&hud.task().contains("油堆"),"oil HUD");
                        capture("mission-yard");server(mc,SurveyMission::clear,4);
                    }
                }
                case 4->{if(ready&&age>=15&&live(mc))server(mc,SurveyMission::approach,5);}
                case 5->{
                    Net.Field hud=hud();
                    if(ready&&age>=14&&live(mc)&&hud!=null&&hud.gauge()==goal*100/3){
                        if(goal==1)capture("mission-oil");
                        trace("MISSION_KEY R "+hud.task());press(GLFW.GLFW_KEY_R);goal++;
                        phase(goal==3?7:6);
                    }
                }
                case 6->{if(live(mc)&&hud()!=null&&hud().gauge()==goal*100/3)server(mc,SurveyMission::approach,5);}
                case 7->{if(mc.screen instanceof CampaignScreen&&age>=14)server(mc,SurveyMission::returned,8);}
                case 8->{if(ready&&age>=10){
                    if(kind==FieldMission.TIMBER){capture("mission-report");server(mc,p->ticket(p,true),1);}
                    else if(kind==FieldMission.BELL)server(mc,SurveyMission::reserveCrossing,10);
                    else{trace("MISSION_END oil=3 wounded=1 withdraw=true inventory=true joint=true errors=0");phase(12);Survey.complete(mc);}
                }}
                case 9->{if(age==10&&live(mc)){press(GLFW.GLFW_KEY_M);phase(7);}}
                case 10->{if(ready&&age>=7){
                    check(++polls<=55,"campaign clock did not reach crossing");
                    server(mc,SurveyMission::inspectMarch,11);
                }}
                case 11->{if(ready)phase(arrived?1:10);}
                case 13->{if(ready&&age>=5){
                    check(++polls<=45,"guard could not cross");
                    server(mc,SurveyMission::follow,14);
                }}
                case 14->{if(ready&&age>=3){
                    if(arrived){
                        capture("mission-ford");
                        server(mc,p->crossingRanks(session(p),p,true),7);
                    }else phase(13);
                }}
            }
        }catch(RuntimeException|AssertionError e){error=e.toString();}
    }
}
