package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyEngines.field;
import static cn.blockcrown.SurveyEngines.member;

/** Real R opens the postern. The attacking lord's files are stationed
 * outside first. No re-positioning the selected runner, opening a traversable
 * door from the test, assigning targets, or editing a combat clock. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyPostern {
    /** Scratch world only. From the first fight packet until the campaign
     * has been restored. The second interval begins after warm-up and stops
     * before retreat. Both keep every combat screenshot, including stalls. */
    private static volatile Timings measured;
    private static final class Timings extends Battle.Probe {
        private final long[] frame=new long[16384],tick=new long[4096];
        private final long[] cpuTicks=new long[tick.length],fieldNanos=new long[tick.length],
            fieldCpu=new long[tick.length],navNanos=new long[tick.length];
        private final int[][] work=new int[9][tick.length];
        private final java.lang.management.ThreadMXBean meter=java.lang.management.ManagementFactory.getThreadMXBean();
        private final boolean hasCpu=meter.isCurrentThreadCpuTimeSupported()&&meter.isThreadCpuTimeEnabled();
        private long last,begin,prior;
        @Override long cpu(){return hasCpu?meter.getCurrentThreadCpuTime():0;}
        void start(){
            reset();prior=cpu();begin=System.nanoTime();
        }
        void finish(){
            int i=ticks;
            if(begin==0||i==tick.length)return;
            tick[i]=System.nanoTime()-begin;
            cpuTicks[i]=cpu()-prior;
            fieldNanos[i]=logic;fieldCpu[i]=logicCpu;navNanos[i]=navigation;
            work[0][i]=size;work[1][i]=paths;work[2][i]=missed;
            work[3][i]=seeks;work[4][i]=candidates;work[5][i]=nearby;
            work[6][i]=checked;work[7][i]=rays;work[8][i]=bodies;
            begin=0;ticks=i+1;
        }
        void stats(String tag,int from,int to){
            if(from>=to)return;
            String[] labels={"men","moveTo","miss","target","entries","near","checked","sweep","bodies"};
            var result=new StringBuilder();
            for(int i=0;i<labels.length;i++){
                long sum=0;int max=0;
                for(int j=from;j<to;j++){int value=work[i][j];sum+=value;max=Math.max(max,value);}
                result.append(' ').append(labels[i]).append('=')
                    .append(String.format(java.util.Locale.ROOT,"%.2f",sum/(double)(to-from))).append('/').append(max);
            }
            trace(tag+" scans mean/peak per tick"+result);
            trace(tag+" server-main-cpu ms "+(hasCpu?summary(cpuTicks,from,to):"unavailable"));
            trace(tag+" Battle.step wall ms "+summary(fieldNanos,from,to)+" cpu "+
                (hasCpu?summary(fieldCpu,from,to):"unavailable"));
            trace(tag+" navigation.moveTo wall ms "+summary(navNanos,from,to));
        }
        private volatile int frames,ticks;
        private volatile int startFrame=-1,startTick,endFrame=-1,endTick;
        private volatile int freeFrame=-1,freeTick;
        private static String summary(long[] samples,int from,int to){
            int n=to-from;
            if(n==0)return "n=0";
            var sorted=java.util.Arrays.copyOfRange(samples,from,to);
            java.util.Arrays.sort(sorted);
            long sum=0;int late=0;
            for(long v:sorted){sum+=v;if(v>50_000_000L)late++;}
            return String.format(java.util.Locale.ROOT,"n=%d median=%.2f p95=%.2f max=%.2f over50=%d mean=%.2f",
                n,sorted[(n-1)/2]/1e6,sorted[(n*95-1)/100]/1e6,sorted[n-1]/1e6,late,sum/1e6/n);
        }
    }
    static void beginSample(){measured=new Timings();}
    static void observe(Battle field){field.probe=measured;}
    static void steady(){
        var m=measured;if(m==null)return;
        m.startTick=m.ticks;m.startFrame=m.frames;
    }
    static void returning(){
        var m=measured;if(m==null)return;
        m.endTick=m.ticks;m.endFrame=m.frames;
    }
    static void allActive(){
        var m=measured;if(m==null)return;
        m.freeTick=m.ticks;m.freeFrame=m.frames;
    }
    static void endSample(String tag){
        var m=measured;measured=null;
        if(m==null)return;
        trace(tag+"_FRAMES raw incl-dimensions+shots ms frame "+Timings.summary(m.frame,0,m.frames)+
            " server-wall "+Timings.summary(m.tick,0,m.ticks));
        m.stats(tag+"_COST raw",0,m.ticks);
        if(m.startFrame>=0&&m.endFrame>=m.startFrame){
            trace(tag+"_FRAMES steady incl-shots ms frame "+Timings.summary(m.frame,m.startFrame,m.endFrame)+
                " server-wall "+Timings.summary(m.tick,m.startTick,m.endTick));
            m.stats(tag+"_COST steady",m.startTick,m.endTick);
        }
        if(m.freeFrame>=0&&m.endFrame>=m.freeFrame){
            trace(tag+"_FRAMES full-ai incl-shots ms frame "+Timings.summary(m.frame,m.freeFrame,m.endFrame)+
                " server-wall "+Timings.summary(m.tick,m.freeTick,m.endTick));
            m.stats(tag+"_COST full-ai",m.freeTick,m.endTick);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void render(TickEvent.RenderTickEvent e){
        var m=measured;
        if(m==null||e.phase!=TickEvent.Phase.END)return;
        long now=System.nanoTime();
        if(m.last!=0&&m.frames<m.frame.length)m.frame[m.frames++]=now-m.last;
        m.last=now;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void server(TickEvent.ServerTickEvent e){
        var m=measured;
        if(m==null)return;
        if(e.phase==TickEvent.Phase.START)m.start();
        else m.finish();
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static volatile Trial trial;
    private static CameraType camera;
    private static boolean hidden;
    private static int page,age;
    private static final class Trial {
        final String world=Survey.scratch;
        private volatile boolean prepared,active,press,exit,done;
        private volatile String photo,error;
        private ListTag bag;
        private int slot,stage,start,opened=-1,entered=-1,marked=-1,blocked=-1,relieved=-1;
        private float health;
        private Battle battle;
        private Siege wall;
        private SiegeDetail duty;
        private SiegePostern door;
        private Soldier wounded,original,replacement;
        private final List<Soldier> attackers=new ArrayList<>(),archers=new ArrayList<>(),
            sortie=new ArrayList<>(),watch=new ArrayList<>();
        private BlockPos left,right;
        private void checkWorld(ServerPlayer p){
            check("postern".equals(System.getProperty("blockcrown.survey"))&&world.equals(Survey.scratch)&&
                p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(world)&&
                p.level()==p.getServer().overworld()&&p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL&&
                !p.getPersistentData().contains(Battle.BACKUP),"outside disposable world");
        }
        void prepare(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(c.seed==143748&&c.encounter<0&&c.battles==0,"new campaign only");
            bag=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
            c.career.realm=0;c.career.rank=6;c.troops=new int[]{0,4,0,0};
            c.renown=86;c.gold=1050;c.morale=95;c.time=98;c.paused=true;c.cargo[0]=30;
            c.gear.worn=new int[]{3,3,2,2,0};
            c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
            var seat=c.sites.get(1);seat.watch=new int[]{0,8,3,0};seat.wall=100;
            seat.lord=Dominion.HOLDER;seat.work=2;
            c.command("siegeTrain",SiegeTrain.SORTIE,2);
            check(c.domain.siegeTrain.defencePlan(1)==SiegeTrain.SORTIE,"sortie "+c.message);
            var foe=Dominion.lord(c,4);
            foe.count=9;foe.camp=1;foe.x=c.x;foe.y=c.y;foe.expedition=false;
            c.command("relieve",1,0);
            check(c.defence()==1,"no real siege");
            Net.sendView(p,c,0);prepared=true;
        }
        private Vec3 at(int x,int z){return wall.ground.required(wall.x+x,wall.z+z);}
        private void face(ServerPlayer p,int x,int z,Vec3 focus){
            var here=at(x,z);var d=focus.subtract(here.add(0,p.getEyeHeight(),0));
            p.connection.teleport(here.x,here.y,here.z,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
            p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        }
        private void hold(Soldier s,int x,int z){
            check(s!=replacement,"moving the test subject");
            battle.disengage(s);s.hand.stop();s.stopUsingItem();s.setNoAi(true);
            battle.reposition(s,at(x,z),s.friendly()?180:0);
        }
        void arrange(ServerPlayer p){
            battle=field(p);
            check(battle!=null&&p.level().dimension()==Battle.DIM,"no field");
            SurveyPostern.observe(battle);
            wall=(Siege)member(battle,"siege");duty=wall.detail;door=duty.postern;
            check(wall.defending&&duty.plan==SiegeTrain.SORTIE&&wall.ladders.atWinch(p),"not a sortie");
            left=new BlockPos(wall.x-2,wall.y+1,wall.z);right=left.east();
            var old=wall.level.getBlockState(left);
            check(old.is(Blocks.STRIPPED_DARK_OAK_LOG),"missing side shutter");
            // The saved geometry no longer agrees with the current snapshot:
            // a foreign obstacle must stay in place, and the sortie stays idle.
            try{
                wall.level.setBlockAndUpdate(left,Blocks.STONE_BRICKS.defaultBlockState());
                check(!wall.port(true)&&!wall.port()&&wall.level.getBlockState(left).is(Blocks.STONE_BRICKS),"old opening overwritten");
            }finally{wall.level.setBlockAndUpdate(left,old);}
            int parked=0;
            for(var s:wall.artillery.men){
                if(s.friendly()){
                    if(s.parapet)archers.add(s);
                    else if(duty.stationed(s))sortie.add(s);
                    else if(s.watchman)watch.add(s);
                }else if(s.role==1&&!s.captain()&&attackers.size()<3){
                    check(s.file%3!=1,"unexpected lord file");
                    int i=attackers.size();
                    hold(s,i==0?-2:i==1?-1:-3,-7-i);
                    s.getAttribute(Attributes.MAX_HEALTH).setBaseValue(160);
                    s.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);s.setHealth(160);
                    attackers.add(s);
                }else hold(s,10+parked++,-24);
            }
            check(archers.size()==3&&watch.size()==8&&sortie.size()==4&&attackers.size()==3,"bad cast");
            trace("POSTERN_ARMED old=true watch="+watch.size()+" wall="+archers.size()+" files="+
                attackers.stream().map(s->s.file).toList());
            start=wall.age;active=true;
        }
        private void guards(){
            for(var s:archers)check(s.isAlive()&&s.parapet&&s.role==2&&s.getY()>=wall.y+Citadel.WALK-1&&
                !door.chosen(s)&&!duty.repelling(s),"archer left parapet "+s.position());
            if(opened<0)return;
            // Draw the actual outgoing file away once it is already outside.
            for(int i=0;i<sortie.size();i++){
                var s=sortie.get(i);
                if(!s.inside&&!s.isNoAi()&&s.getZ()<wall.z-.4)hold(s,-8-i*2,-18);
            }
        }
        private int count(){
            int n=0;
            for(var s:watch)if(duty.repelling(s)){
                check(door.assignment(s)==replacement,"wrong intruder");
                n++;
            }
            return n;
        }
        private void walk(ServerPlayer p){
            int t=wall.age-start;
            check(field(p)==battle&&p.level()==wall.level&&!wall.opened,"premature exit");
            if(t==26)steady();
            guards();
            check(t<=275,"stalled gate="+wall.port()+" out="+duty.crossed+" in="+entered+" marked="+marked+
                " shut="+blocked+" guard="+relieved+" n="+door.scans+
                " feet="+attackers.stream().map(s->s.file+"@"+s.position()+"/"+door.chosen(s)).toList());
            switch(stage){
                case 0->{
                    if(t<49)return;
                    check(!wall.port()&&door.scans==0&&duty.dispatched==0,"premature opening");
                    press=true;stage++;
                }
                case 1->{
                    if(!wall.port())return;
                    check(!press&&duty.dispatched==4&&wall.level.getBlockState(left).isAir()&&
                        wall.level.getBlockState(right).isAir(),"not a real R opening");
                    opened=t;stage++;
                }
                case 2->{
                    if(t-opened<22||duty.crossed<2)return;
                    check(wall.port(),"shut before sortie");
                    face(p,-1,4,at(-2,-5).add(0,1,0));health=p.getHealth();
                    for(var s:attackers){
                        check(wall.sheltered(s)&&s.getZ()<wall.z-4,"premature targeting");
                        s.setNoAi(false);
                    }
                    stage++;
                }
                case 3->{
                    var active=attackers.stream().filter(door::chosen).toList();
                    if(active.size()!=2)return;
                    wounded=active.get(0);original=active.get(1);
                    check(wounded.hurt(wall.level.damageSources().generic(),4)&&wounded.hurtTime>0&&
                        !door.chosen(wounded),"wounded runner not released");
                    stage++;
                }
                case 4->{
                    for(var s:attackers)if(s!=wounded&&s!=original&&door.chosen(s))replacement=s;
                    if(replacement==null)return;
                    check(door.swaps>0&&replacement.getZ()<wall.z-2,"late reserve");
                    trace("POSTERN_SWAP t="+t+" out="+duty.crossed+" wounded="+wounded.file+" next="+replacement.file);
                    // Isolate a single threat so the response size is unambiguous.
                    hold(wounded,12,-19);hold(original,14,-19);photo="postern-run";stage++;
                }
                case 5->{
                    if((t-opened)%8==0)trace("POSTERN_RUN t="+t+" at="+replacement.position()+" going="+
                        door.chosen(replacement)+" hurt="+replacement.hurtTime+" ray="+wall.port()+
                        " reserved="+duty.stationed(replacement)+" moved="+door.moved+" state="+replacement.gesture());
                    if(!duty.inCourtyard(replacement))return;
                    check(!wall.sheltered(replacement)&&wall.port(),"sheltered on same street");
                    entered=t;stage++;
                }
                case 6->{
                    int n=count();
                    check(n<=2,"single runner pulled whole watch");
                    if(marked<0&&replacement.opponent==p)marked=t;
                    if(relieved<0&&n==2&&wall.tactics.watch(0)!=null){
                        relieved=t;photo="postern-turn";
                        trace("POSTERN_MEET t="+t+" in="+entered+" guards="+n+" reserve="+wall.tactics.watch(0).position());
                    }
                    if(p.getHealth()<health&&health>0){
                        check(marked>=0,"wrong attacker");
                        trace("POSTERN_HIT t="+t+" target="+marked+" hp="+health+"->"+p.getHealth());
                        health=-1;
                        face(p,4,9,replacement.getEyePosition());
                    }
                    if(!wall.port()&&blocked<0){
                        check(!wall.level.getBlockState(left).isAir()&&!wall.level.getBlockState(right).isAir(),"not bolted");
                        blocked=t;
                    }
                    if(health>0||relieved<0||blocked<0||t-blocked<8)return;
                    check(duty.crossed>0&&marked>0&&replacement.isAlive(),"no fight");
                    trace("POSTERN_CLOSED t="+blocked+" out="+duty.crossed+" archers="+archers.size()+" scans="+door.scans);
                    active=false;exit=true;
                }
            }
        }
        void finish(ServerPlayer p){
            checkWorld(p);
            var c=CampaignData.get(p).state;
            check(field(p)==null&&c.battles==1&&c.encounter<0&&p.getInventory().selected==slot&&
                p.getInventory().save(new ListTag()).equals(bag),"retreat");
            check(wall.level.getBlockState(left).isAir()&&wall.level.getBlockState(right).isAir()&&
                door.scans==0&&count()==0,"live recovery");
            // A v1-v5 interrupted shutter stored just a list of air blocks.
            // Replaying it twice cannot remove a later non-timber structure.
            var old=new CompoundTag();
            old.putLongArray("shutter",new long[]{left.asLong(),right.asLong()});
            try{
                wall.level.setBlockAndUpdate(left,Blocks.SPRUCE_PLANKS.defaultBlockState());
                wall.level.setBlockAndUpdate(right,Blocks.BRICKS.defaultBlockState());
                Siege.restore(wall.level,old);Siege.restore(wall.level,old);
                check(!old.contains("shutter")&&wall.level.getBlockState(left).isAir()&&
                        wall.level.getBlockState(right).is(Blocks.BRICKS),"legacy recovery");
            }finally{
                wall.level.setBlockAndUpdate(left,Blocks.AIR.defaultBlockState());
                wall.level.setBlockAndUpdate(right,Blocks.AIR.defaultBlockState());
            }
            done=true;
        }
        void fail(Throwable ex){if(error==null)error="stage="+stage+" t="+(wall==null?-1:wall.age)+" "+ex;active=false;}
        void drive(Minecraft mc,Consumer<ServerPlayer> run){
            SurveyTowns.drive(mc,p->{try{run.accept(p);}catch(RuntimeException|AssertionError ex){fail(ex);}});
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        var r=trial;
        if(r==null||!r.active||e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p))return;
        try{r.walk(p);}catch(AssertionError|RuntimeException ex){r.fail(ex);}
    }
    private static void next(){page++;age=0;}
    private static void restore(Minecraft mc){measured=null;mc.options.setCameraType(camera);mc.options.hideGui=hidden;trial=null;}
    static void tick(Minecraft mc){
        if(trial==null||!trial.world.equals(Survey.scratch)){
            trial=new Trial();camera=mc.options.getCameraType();hidden=mc.options.hideGui;page=age=0;
        }
        var r=trial;
        if(++age>(page==3?890:420))r.fail(new AssertionError("page "+page));
        if(r.error!=null){trace("POSTERN_ERROR "+r.error);endSample("POSTERN");trace("POSTERN_END errors=1");restore(mc);mc.stop();return;}
        try{
            switch(page){
                case 0->{if(age>=18&&mc.screen instanceof CampaignScreen){r.drive(mc,r::prepare);next();}}
                case 1->{if(age>=16&&r.prepared){beginSample();Net.send("fight",0,0);next();}}
                case 2->{if(live(mc)){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();r.drive(mc,r::arrange);next();
                }}
                case 3->{
                    if(r.press){r.press=false;SurveyEngines.press(mc);}
                    if(r.photo!=null){String name=r.photo;r.photo=null;capture(name);}
                    if(r.exit){returning();Net.send("open",0,0);next();}
                }
                case 4->{
                    if(age==8&&live(mc))Net.send("open",0,0);
                    if(mc.screen instanceof CampaignScreen){r.drive(mc,r::finish);next();}
                }
                case 5->{if(r.done){
                    endSample("POSTERN");
                    trace("POSTERN_END R=true swap=true passage=true strike=true archers=true inventory=true legacy=true errors=0");
                    restore(mc);Survey.complete(mc);
                }}
            }
        }catch(RuntimeException|AssertionError ex){r.fail(ex);}
    }
}
