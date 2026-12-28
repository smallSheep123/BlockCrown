package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.ComradeLook;
import cn.blockcrown.sim.Lineup;
import cn.blockcrown.sim.ServiceMarks;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.level.Level;
import java.util.function.Consumer;
import java.util.Arrays;

import static cn.blockcrown.Survey.*;


/** Fixed-camera, warmed steady-state render comparison. The same armour
 * and attributes stay on 80 actual soldiers and their 15 mounts. The two
 * independent game launches differ only in the decorative layer switch. */
final class SurveyRegiment {
    private static final long SEED=143748L;
    private static final int X=2158,Z=1910;
    private static final int[] men=new int[80],horses=new int[80];
    private static final Variant[] coats={Variant.BROWN,Variant.BLACK,Variant.CREAMY};
    private static final boolean plain=Boolean.getBoolean("blockcrown.simpleArmour");
    private static final String name=plain?"plain80":"brigade80";
    private static long hash;
    private static int phase,age,total,steady,photos,errors,oldFov;
    private static String world;
    private static boolean oldGui;
    private static CameraType oldCamera;
    private static ArmorStand camera;
    private static volatile boolean pending;
    private static volatile String failure;
    private record Home(int time,boolean paused,long random,double x,double z,Vec3 pos,ListTag items,int slot){}
    private static Home home;
    private static void require(boolean ok,String why){if(!ok)throw new IllegalStateException(why);}
    private static void next(int n){phase=n;age=steady=0;}
    private static void begin(Minecraft mc){
        world=scratch;total=photos=errors=0;pending=false;home=null;failure=null;camera=null;
        oldCamera=mc.options.getCameraType();oldGui=mc.options.hideGui;oldFov=mc.options.fov().get();
        next(0);
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var root=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                require(name.equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                        root.getFileName().toString().equals(world)&&p.getServer().overworld().getSeed()==SEED&&
                        p.getServer().isSingleplayerOwner(p.getGameProfile()),"outside disposable world");
                task.accept(p);
            }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
            finally{pending=false;}
        });
    }
    private static void prepare(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(p.level().dimension()==Level.OVERWORLD&&c.seed==SEED&&!p.getPersistentData().contains(Battle.BACKUP),"initial world");
        home=new Home(c.time,c.paused,c.random,c.x,c.y,p.position(),p.getInventory().save(new ListTag()),p.getInventory().selected);
        c.time=105;c.paused=true;
    }
    private static void place(LivingEntity e,double x,double y,double z,float yaw){
        e.moveTo(x,y,z,yaw,0);e.setYHeadRot(yaw);e.setYBodyRot(yaw);e.setNoGravity(true);e.setInvulnerable(true);
    }
    private static void line(ServerPlayer p){
        require(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"missing field");
        var level=p.serverLevel();
        var ground=new FieldGround(level,SEED);
        var c=Campaign.create(SEED);c.renown=210;
        c.troops=new int[]{5,16,11,8};c.company.contracts=c.company.issued=15;
        var list=c.roster.people(c);
        require(list.size()==40&&c.count()==40,"roll");
        for(var m:list)m.fights=11;
        for(int i=1;i<=3;i++){
            int candidate=i==1?6:i==2?22:33;
            require(c.roster.get(c,candidate).role==i,"branch");
            c.command("lineup",candidate,c.lineup.ticket(i,Lineup.CHARGE));
            require(c.lineup.leader(i)==candidate,"leadership");
        }
        hash=0;
        for(int i=0;i<80;i++){
            int row=i/10,col=i%10;
            boolean us=col<5;
            int n=row*5+col%5;
            // Mounts in the last rows of both formations, three named soldiers
            // nearest the camera. Every actor stays within 42 blocks.
            int arm=us?list.get(n).role:n<5?0:n<22?1:n<33?2:3;
            float yaw=us?170:192;
            var at=ground.exact(X+col*2-9,Z+row*2-7,false);
            require(at!=null&&Math.abs(at.y-120)<.1,"ground "+i+" "+at);
            var s=BlockCrown.SOLDIER.get().create(level);
            place(s,at.x,at.y,at.z,yaw);s.setNoAi(true);s.friendly(us);
            s.uniform(arm,us?0:3,false);
            if(us){
                var m=list.get(n);
                s.roster(c,new ComradeLook.Slot(arm,m.id,m.member));
                s.setCustomName(null);s.setCustomNameVisible(false);
            }else s.enlisted(SEED+17,null,n+1,0);
            s.issue(true);s.arms(arm,true,false,us);
            if(arm==3){
                var h=EntityType.HORSE.create(level);
                h.setVariant(coats[i%3]);h.setTamed(true);h.setNoAi(true);h.equipSaddle(SoundSource.NEUTRAL);
                place(h,at.x,at.y,at.z,yaw);
                require(ground.clearance(at)&&level.noCollision(h)&&level.addFreshEntity(h),"mount space "+i);
                horses[i]=h.getId();
                require(level.addFreshEntity(s)&&s.startRiding(h,true),"mount "+i);
                require(h.getArmor().isEmpty()&&h.getAttributeValue(Attributes.ARMOR)==0,"mounted armour");
            }else require(level.noCollision(s)&&level.addFreshEntity(s),"infantry space "+i);
            men[i]=s.getId();
            hash=31*hash+java.util.Objects.hash(arm,at,us,s.face(),s.visage(),s.comrade(),s.serviceMarks());
        }
    }
    private static void clear(ServerPlayer p){
        if(p.level().dimension()!=Battle.DIM)return;
        for(int i=0;i<men.length;i++){
            if(p.serverLevel().getEntity(men[i]) instanceof Soldier s){s.stopRiding();s.discard();}
            if(p.serverLevel().getEntity(horses[i]) instanceof Horse h)h.discard();
            men[i]=horses[i]=0;
        }
    }
    private static boolean ready(Minecraft mc){
        if(!live(mc))return false;
        int riders=0,leaders=0,comrades=0;
        for(int i=0;i<80;i++){
            if(!(mc.level.getEntity(men[i]) instanceof Soldier s)||!s.equipped()||s.side()!=(i%10<5?0:3)||
                s.friendly()!=(i%10<5)||!s.isAlive()||s.getMainHandItem().isEmpty())return false;
            if(s.comrade()>=0)comrades++;
            if(ServiceMarks.rank(s.serviceMarks())>0)leaders++;
            if(camera!=null&&camera.position().distanceToSqr(s.position())>=41*41)return false;
            if(horses[i]!=0){
                riders++;
                if(!(mc.level.getEntity(horses[i]) instanceof Horse h)||s.getVehicle()!=h||!h.getArmor().isEmpty()||
                    h.getAttributeValue(Attributes.ARMOR)!=0||h.getVariant()!=coats[i%3])return false;
            }
        }
        return riders==15&&leaders==3&&comrades==3;
    }
    private static void frame(Minecraft mc){
        Vec3 from=new Vec3(X+.5,134.5,Z+.5-22);
        require(mc.level.noCollision(new AABB(from,from).inflate(.22)),"camera inside terrain");
        camera=new ArmorStand(mc.level,from.x,from.y,from.z);
        camera.setPos(from.x,from.y-camera.getEyeHeight(),from.z);
        camera.setYRot(camera.yRotO=0);camera.yHeadRot=camera.yHeadRotO=0;
        camera.setXRot(camera.xRotO=32.25f);
        camera.xo=camera.getX();camera.yo=camera.getY();camera.zo=camera.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
        mc.options.fov().set(42);
        mc.setCameraEntity(camera);
    }
    private static void release(Minecraft mc){
        if(camera!=null&&mc.player!=null)mc.setCameraEntity(mc.player);
        camera=null;mc.options.setCameraType(oldCamera);mc.options.hideGui=oldGui;mc.options.fov().set(oldFov);
    }
    private static void restore(ServerPlayer p){
        if(home==null)return;
        var data=CampaignData.get(p);var c=data.state;
        c.time=home.time;c.paused=home.paused;data.setDirty();
        require(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
                p.position().distanceToSqr(home.pos)<.25&&home.items.equals(p.getInventory().save(new ListTag()))&&
                p.getInventory().selected==home.slot&&c.x==home.x&&c.y==home.z&&c.random==home.random,"return state");
        trace("REGIMENT_RETURN inventory=true position=true rng=true");
    }
    private static void summary(){
        SurveyRide.measuring=false;
        int n=SurveyRide.count;
        require(n>150&&n<SurveyRide.frames.length,"insufficient intervals "+n);
        long[] a=Arrays.copyOf(SurveyRide.frames,n);Arrays.sort(a);
        double seconds=Arrays.stream(a).sum()*.000000001;
        require(seconds>=18&&seconds<=50,"wall clock "+seconds);
        long over=Arrays.stream(a).filter(v->v>50000000).count();
        trace(String.format(java.util.Locale.ROOT,"REGIMENT_STATS name=%s actors=80 horses=15 officers=3 comrades=3 placement=%d frames=%d seconds=%.3f fps=%.3f p50=%.3f p95=%.3f p99=%.3f max=%.3f over50=%d",
              name,hash,n,seconds,n/seconds,a[n/2]*1e-6,a[(n*95)/100]*1e-6,a[(n*99)/100]*1e-6,a[n-1]*1e-6,over));
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world))begin(mc);
        age++;total++;
        if(pending)return;
        if(failure!=null||age>800){
            trace("REGIMENT_ERROR phase="+phase+" "+(failure==null?"timeout":failure));
            SurveyRide.measuring=false;failure=null;errors++;next(phase<8?8:phase+1);
        }
        try{
            switch(phase){
                case 0 -> {if(age>=12&&mc.screen instanceof CampaignScreen){server(mc,SurveyRegiment::prepare);next(1);}}
                case 1 -> {Net.send("foot",X,Z-13);next(2);}
                case 2 -> {
                    if(!live(mc)||age<20||!mc.level.hasChunk(X>>4,Z>>4))return;
                    server(mc,SurveyRegiment::line);next(3);
                }
                case 3 -> {if(ready(mc)){frame(mc);next(4);}}
                case 4 -> {
                    if(!ready(mc)){steady=0;return;}
                    if(++steady==66)capture(name+"-line");
                    if(steady<175)return;
                    require(mc.getCameraEntity()==camera,"camera displaced");
                    trace("REGIMENT_START dist="+mc.options.getEffectiveRenderDistance()+" size="+mc.getWindow().getWidth()+"x"+mc.getWindow().getHeight());
                    SurveyRide.count=0;SurveyRide.last=0;SurveyRide.measuring=true;next(5);
                }
                case 5 -> {
                    require(ready(mc)&&mc.getCameraEntity()==camera,"actor or camera lost");
                    if(age<400)return;
                    summary();capture(name+"-final");photos++;next(8);
                }
                case 8 -> {release(mc);if(live(mc))server(mc,SurveyRegiment::clear);next(9);}
                case 9 -> {if(live(mc))Net.send("open",0,0);next(10);}
                case 10 -> {if(mc.screen instanceof CampaignScreen){server(mc,SurveyRegiment::restore);next(11);}}
                default -> {
                    release(mc);if(photos!=1)errors++;
                    trace("REGIMENT_END reports="+photos+" errors="+errors+" ticks="+total);
                    Survey.complete(mc);
                }
            }
        }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
    }
}
