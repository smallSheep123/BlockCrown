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

import static cn.blockcrown.Survey.*;


/** Ordinary company soldiers, from three angles. Actual campaign gear and horses,
 * no renderer overrides or hand-authored stand-in skins. */
final class SurveyArmour {
    private static final long SEED=143748L;
    private static final int X=2158,Z=1910;
    private static final String[] ARMS={"levy","foot","bow","horse"};
    private static final int[] men=new int[7],horses=new int[7];
    private static final Variant[] coats={Variant.BROWN,Variant.BLACK,Variant.CREAMY};
    private static int role;
    private static boolean issued;
    private static String world;
    private static int phase,age,total,group,steady,photos,errors,oldFov;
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
        world=scratch;group=total=photos=errors=0;pending=false;home=null;failure=null;camera=null;
        oldCamera=mc.options.getCameraType();oldGui=mc.options.hideGui;oldFov=mc.options.fov().get();
        next(0);
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var root=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                require("armour".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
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
    private static final int[] BRANCHES={0,1,1,2,2,3,3};
    private static final double[] OFFSETS={5.82,4.25,2.68,-6.25,-4.90,0,-2.35};
    private static final int[] LEDGER={1,5,4,8,7,10,9};
    private static final String[] LAST={"twenty","cook","lance","scribe"};
    private static int seen(){return group<9?3:group==9?BRANCHES.length:1;}
    private static int branch(int i){return group==9?BRANCHES[i]:role;}
    private static boolean kit(int i){return group==9?i==2||i==4||i==6:issued;}
    private static Campaign sample(){
        var c=Campaign.create(SEED);
        if(group!=9)return c;
        c.renown=60;
        c.troops=new int[]{3,2,3,2};
        c.roster.people(c);
        for(int i:new int[]{4,6,7,8,9})c.roster.get(c,i).fights=10;
        for(int i=1;i<=3;i++)c.command("lineup",i==1?4:i==2?6:9,c.lineup.ticket(i,Lineup.CHARGE));
        c.roster.field(new int[]{6},new int[]{6},null);
        c.roll.operationLoss(c,true,new int[]{0,0,1,0},0);
        require(c.lineup.leading(c,1).id==4&&c.lineup.leading(c,2).id==7&&c.lineup.leading(c,3).id==9,"mixed command");
        return c;
    }
    private static void line(ServerPlayer p){
        require(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"missing field");
        var level=p.serverLevel();
        var ground=new FieldGround(level,SEED);
        var c=group>=9?sample():null;
        boolean band=group==8;
        int side=group>=8?0:role*2;
        for(int i=0;i<seen();i++){
            int arm=branch(i);
            boolean riding=arm==3,issuedHere=kit(i);
            double x=X+.5+(group==9?OFFSETS[i]:group>=10?0:(1-i)*(riding?2.35:1.76)),z=Z+.5+(i==1?-.26:.13);
            var at=ground.exact((int)Math.floor(x),(int)Math.floor(z),false);
            require(at!=null&&(group==9?Math.abs(at.y-p.getY())<=1:at.y==p.getY()),"uneven road "+i);
            float yaw=group>=9?group==9&&arm==3?148:173:band?180-(1-i)*16:new float[]{168,92,349}[i];
            var s=BlockCrown.SOLDIER.get().create(level);
            place(s,x,at.y,z,yaw);s.setNoAi(true);s.friendly(true);
            s.uniform(arm,side,false);
            if(group>=9){
                var m=c.roster.get(c,group==9?LEDGER[i]:group-9);
                require(m!=null&&m.role==arm,"role mismatch "+i);
                s.roster(c,new ComradeLook.Slot(arm,m.id,m.member));s.setCustomName(null);s.setCustomNameVisible(false);
            }else{
                for(int seat=1;seat<150;seat++){
                    s.enlisted(SEED,null,seat,0);
                    if(s.face()%3==(band?i:role%3))break;
                }
                require(s.face()%3==(band?i:role%3),"candidate "+i);
            }
            s.issue(issuedHere);s.arms(arm,issuedHere,false,true);
            if(riding){
                var h=EntityType.HORSE.create(level);
                h.setVariant(coats[i%3]);h.setTamed(true);h.setNoAi(true);h.equipSaddle(SoundSource.NEUTRAL);
                place(h,x,at.y,z,yaw);
                require(ground.clearance(h.position())&&level.noCollision(h)&&level.addFreshEntity(h),"mount space "+i);
                horses[i]=h.getId();
                require(level.addFreshEntity(s)&&s.startRiding(h,true),"mount "+i);
                require(h.getArmor().isEmpty()&&h.getAttributeValue(Attributes.ARMOR)==0,"mounted armour invariant");
            }else require(level.noCollision(s)&&level.addFreshEntity(s),"infantry space "+i);
            men[i]=s.getId();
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
        for(int i=0;i<seen();i++){
            int arm=branch(i);
            if(!(mc.level.getEntity(men[i]) instanceof Soldier s)||s.unitClass()!=arm||s.equipped()!=kit(i)||
                s.side()!=role*2||!s.getMainHandItem().is(arm==2?Items.BOW:Soldier.blade(arm,kit(i))))return false;
            if(group==9&&ServiceMarks.rank(s.serviceMarks())!=(i==2||i==6?1:i==4?2:0))return false;
            if(group>=10&&s.comrade()!=group-10)return false;
            if(arm==3&&(!(mc.level.getEntity(horses[i]) instanceof Horse h)||h.getVariant()!=coats[i%3]||
                !h.getArmor().isEmpty()||h.getAttributeValue(Attributes.ARMOR)!=0||!h.isSaddled()||s.getVehicle()!=h))return false;
        }
        return true;
    }
    private static void frame(Minecraft mc,boolean riding){
        double y=mc.player.getY(),d=group==9?20:group>=10?4.42:riding?6.95:5.55;
        double aspect=mc.getWindow().getWidth()/(double)mc.getWindow().getHeight();
        double height=group==9?Math.max(5.8,16/aspect):group>=10?2.23:Math.max(riding?4.30:3.04,(riding?7.75:5.82)/aspect);
        Vec3 from=new Vec3(X+(group==9?1.35:.37),y+(group==9?6.05:riding?1.53:1.25),Z+.5-d);
        require(mc.level.noCollision(new AABB(from,from).inflate(.22)),"camera inside terrain");
        camera=new ArmorStand(mc.level,from.x,from.y,from.z);
        camera.setPos(from.x,from.y-camera.getEyeHeight(),from.z);
        float yaw=group==9?(float)Math.toDegrees(Math.atan2(from.x-X-.8,d)):0;
        camera.setYRot(camera.yRotO=yaw);camera.yHeadRot=camera.yHeadRotO=yaw;
        camera.setXRot(camera.xRotO=(float)Math.toDegrees(Math.atan2(from.y-y-(group==9?1.48:riding?1.76:1.17),d)));
        camera.xo=camera.getX();camera.yo=camera.getY();camera.zo=camera.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
        mc.options.fov().set(Math.max(30,(int)Math.ceil(Math.toDegrees(2*Math.atan(height/(2*d))))));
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
        trace("ARMOUR_RETURN inventory=true position=true rng=true");
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world))begin(mc);
        age++;total++;
        if(pending)return;
        if(failure!=null||age>260){
            trace("ARMOUR_ERROR phase="+phase+" group="+group+" "+(failure==null?"timeout":failure));
            failure=null;errors++;next(phase<8?8:phase+1);
        }
        try{
            switch(phase){
                case 0 -> {if(age>=12&&mc.screen instanceof CampaignScreen){server(mc,SurveyArmour::prepare);next(1);}}
                case 1 -> {Net.send("foot",X,Z-8);next(2);}
                case 2 -> {
                    if(!live(mc)||age<10||!mc.level.hasChunk(X>>4,Z>>4))return;
                    role=group>=8?0:group/2;issued=group<8&&group%2==1;
                    server(mc,SurveyArmour::line);next(3);
                }
                case 3 -> {
                    if(!ready(mc))return;
                    frame(mc,role==3);next(4);
                }
                case 4 -> {
                    if(!ready(mc)){steady=0;return;}
                    if(++steady<24)return;
                    require(mc.getCameraEntity()==camera,"camera displaced");
                    String label="armour-"+(group>=9?LAST[group-9]:group==8?"muster":ARMS[role]+(issued?"-issued":"-plain"));
                    capture(label);photos++;trace("ARMOUR_PHOTO "+label+" roles="+role+" issued="+issued);
                    server(mc,SurveyArmour::clear);next(7);
                }
                case 7 -> {if(age>=5){if(++group<13)next(2);else next(8);}}
                case 8 -> {release(mc);if(live(mc))server(mc,SurveyArmour::clear);next(9);}
                case 9 -> {if(live(mc))Net.send("open",0,0);next(10);}
                case 10 -> {if(mc.screen instanceof CampaignScreen){server(mc,SurveyArmour::restore);next(11);}}
                default -> {
                    release(mc);if(photos!=13)errors++;
                    trace("ARMOUR_END photos="+photos+" errors="+errors+" ticks="+total);
                    Survey.complete(mc);
                }
            }
        }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
    }
}
