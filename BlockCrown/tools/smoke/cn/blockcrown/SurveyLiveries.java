package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Variant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.function.Consumer;

import static cn.blockcrown.Survey.*;
import static net.minecraft.world.item.DyeColor.*;

/** A muster on the open south road. Only the disposable survey world gets these extra actors. */
final class SurveyLiveries {
    private static final long SEED=143748L;
    private static final int X=1920,Z=709;
    private static final DyeColor[] BASE={RED,CYAN,GREEN,PURPLE,LIGHT_BLUE,BLUE,ORANGE,BROWN,YELLOW};
    private static final DyeColor[] INK={YELLOW,WHITE,WHITE,YELLOW,WHITE,WHITE,BLACK,ORANGE,BLACK};
    // Vanilla NBT pattern IDs in painting order. A minus sign cuts back to the field colour.
    private static final String[] LAYERS={"cs -hh mr","cr -hhb cs","mr bt -bs cs","cr tl tr -bo",
            "cr sc -bo","tt -vh cs bs","mc bs","cr -hhb mr tts","cs -hh flo"};
    private static final int[] LORD={0,3,4,6,9,10,12,14,-1},SEAT={0,0,0,1,0,5,1,0,0};
    private static final int[] men=new int[3],horses=new int[3];
    private static final Variant[] coats=new Variant[3];
    private static final EnumSet<Variant> seen=EnumSet.noneOf(Variant.class);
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
        seen.clear();Arrays.fill(men,0);Arrays.fill(horses,0);next(0);
    }
    private static void server(Minecraft mc,Consumer<ServerPlayer> task){
        pending=true;
        SurveyTowns.drive(mc,p->{
            try{
                var root=p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
                require("liveries".equals(System.getProperty("blockcrown.survey"))&&world.startsWith("Survey")&&
                        root.getFileName().toString().equals(world)&&p.getServer().overworld().getSeed()==SEED&&
                        p.getServer().isSingleplayerOwner(p.getGameProfile()),"outside disposable world");
                task.accept(p);
            }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
            finally{pending=false;}
        });
    }
    private static void shield(ItemStack item,int side){
        require(item.is(Items.SHIELD)&&item.getCount()==1&&!item.isDamaged(),"shield type "+side);
        var tag=BlockItem.getBlockEntityData(item);
        if(side<0||side>=BASE.length){require(tag==null,"bandit has heraldry");return;}
        require(tag!=null&&tag.contains("Base",Tag.TAG_INT)&&tag.getInt("Base")==BASE[side].getId(),"base "+side);
        var list=tag.getList("Patterns",Tag.TAG_COMPOUND);
        var expect=LAYERS[side].split(" ");
        require(list.size()==expect.length,"layers "+side);
        for(int n=0;n<expect.length;n++){
            var part=list.getCompound(n);
            int paint=(expect[n].startsWith("-")?BASE[side]:INK[side]).getId();
            require(part.getString("Pattern").equals(expect[n].replace("-",""))&&
                    part.contains("Color",Tag.TAG_INT)&&part.getInt("Color")==paint,"pattern "+side+"/"+n+" "+part);
        }
    }
    private static void prepare(ServerPlayer p){
        var c=CampaignData.get(p).state;
        require(p.level().dimension()==Level.OVERWORLD&&c.seed==SEED&&!p.getPersistentData().contains(Battle.BACKUP),"initial world");
        home=new Home(c.time,c.paused,c.random,c.x,c.y,p.position(),p.getInventory().save(new ListTag()),p.getInventory().selected);
        for(int side=-1;side<=9;side++){
            var a=Armoury.shield(side);var b=Armoury.shield(side);
            shield(a,side);shield(b,side);require(a!=b,"shared item");
            if(side>=0&&side<=8)BlockItem.getBlockEntityData(a).getList("Patterns",Tag.TAG_COMPOUND).getCompound(0).putInt("Color",-1);
            a.shrink(1);shield(b,side);shield(Armoury.shield(side),side);
        }
        var all=EnumSet.noneOf(Variant.class);
        for(int id=-1;id<16;id++){
            var party=id<0?null:Dominion.lord(c,id);
            var copy=id<0?null:new Campaign.Party();
            if(id>=0){require(party!=null,"missing company");copy.hero=id;copy.name="renamed";copy.origin=44;}
            var leader=HorseCoats.forSeat(c.seed,party,0);
            if(id>=0&&id%2==1)require(leader!=HorseCoats.forSeat(c.seed,Dominion.lord(c,id-1),0),"paired lords");
            Variant last=null;
            for(int seat=0;seat<=32;seat++){
                var coat=HorseCoats.forSeat(c.seed,party,seat);
                require(coat==HorseCoats.forSeat(c.seed,copy,seat)&&coat!=last&&(seat==0||coat!=leader),"coat "+id+"/"+seat);
                all.add(coat);last=coat;
            }
        }
        require(c.random==home.random&&all.size()==7&&HorseCoats.forSeat(SEED,null,0)==Variant.BLACK,"random/coat drift");
        trace("LIVERIES_CHECK shields=9 plain=true independent=true coats="+all+" seats=561 rng=true");
        c.time=105;c.paused=true;
    }
    private static void place(LivingEntity e,double x,double y,double z,float yaw){
        e.moveTo(x,y,z,yaw,0);e.setYHeadRot(yaw);e.setYBodyRot(yaw);e.setNoGravity(true);e.setInvulnerable(true);
    }
    private static void line(ServerPlayer p,boolean riding){
        require(p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"missing field");
        var level=p.serverLevel();var c=CampaignData.get(p).state;
        var ground=new FieldGround(level,SEED);
        for(int i=0;i<3;i++){
            int side=group*3+i,hero=LORD[side];
            double dx=(1-i)*(riding?2.35:1.76);
            double x=X+.5+dx,z=Z+.5+(i==1?-.26:.13);
            var at=ground.exact((int)Math.floor(x),(int)Math.floor(z),false);
            require(at!=null&&at.y==p.getY(),"uneven road "+side);
            float yaw=180-(1-i)*(riding?23:17);
            if(!riding){
                var s=BlockCrown.SOLDIER.get().create(level);
                place(s,x,at.y,z,yaw);s.setNoAi(true);s.friendly(true);
                boolean chief=SEAT[side]==0;
                s.uniform(1,side,chief);s.occupation(chief&&hero>=0?5:0);
                s.identity(chief&&hero>=0?hero+8:side%8);s.issue(!chief);
                s.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));
                s.setItemSlot(EquipmentSlot.OFFHAND,Armoury.shield(side));
                require(level.noCollision(s)&&level.addFreshEntity(s),"infantry space "+side);men[i]=s.getId();
            }else{
                var party=hero<0?null:Dominion.lord(c,hero);
                require(party==null?side==8:party.faction==side,"wrong cavalry colours");
                var h=EntityType.HORSE.create(level);
                coats[i]=HorseCoats.forSeat(c.seed,party,SEAT[side]);
                h.setVariant(coats[i]);h.setTamed(true);h.setNoAi(true);h.equipSaddle(SoundSource.NEUTRAL);
                place(h,x,at.y,z,yaw+(i==1?13:0));
                require(ground.clearance(h.position())&&level.noCollision(h)&&level.addFreshEntity(h),"mount space "+side);
                horses[i]=h.getId();
            }
        }
    }
    private static void clear(ServerPlayer p){
        if(p.level().dimension()!=Battle.DIM)return;
        for(int i=0;i<3;i++){
            if(p.serverLevel().getEntity(men[i]) instanceof Soldier s){s.stopRiding();s.discard();}
            if(p.serverLevel().getEntity(horses[i]) instanceof Horse h)h.discard();
            men[i]=horses[i]=0;
        }
    }
    private static boolean ready(Minecraft mc,boolean mounted,boolean posed){
        if(!live(mc))return false;
        for(int i=0;i<3;i++){
            if(!(mc.level.getEntity(men[i]) instanceof Soldier s)||s.side()!=group*3+i||!s.getOffhandItem().is(Items.SHIELD))return false;
            if(posed&&!s.isBlocking())return false;
            if(mounted&&(!(mc.level.getEntity(horses[i]) instanceof Horse h)||h.getVariant()!=coats[i]||
                    !h.isSaddled()||posed&&s.getVehicle()!=h))return false;
        }
        return true;
    }
    private static void frame(Minecraft mc,boolean riding){
        double y=mc.player.getY(),d=riding?6.95:5.55;
        double aspect=mc.getWindow().getWidth()/(double)mc.getWindow().getHeight();
        double height=Math.max(riding?4.30:3.04,(riding?7.75:5.82)/aspect);
        Vec3 from=new Vec3(X+.37,y+(riding?1.53:1.25),Z+.5-d);
        require(mc.level.noCollision(new AABB(from,from).inflate(.22)),"camera inside terrain");
        camera=new ArmorStand(mc.level,from.x,from.y,from.z);
        camera.setPos(from.x,from.y-camera.getEyeHeight(),from.z);
        camera.setYRot(camera.yRotO=0);camera.yHeadRot=camera.yHeadRotO=0;
        camera.setXRot(camera.xRotO=(float)Math.toDegrees(Math.atan2(from.y-y-(riding?1.76:1.17),d)));
        camera.xo=camera.getX();camera.yo=camera.getY();camera.zo=camera.getZ();
        mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
        mc.options.fov().set(Math.max(30,(int)Math.ceil(Math.toDegrees(2*Math.atan(height/(2*d))))));
        mc.setCameraEntity(camera);
    }
    private static void release(Minecraft mc){
        if(camera!=null&&mc.player!=null)mc.setCameraEntity(mc.player);
        camera=null;mc.options.setCameraType(oldCamera);mc.options.hideGui=oldGui;mc.options.fov().set(oldFov);
    }
    private static boolean photo(Minecraft mc,boolean mounted){
        if(!ready(mc,mounted,true)){steady=0;return false;}
        if(++steady<25)return false;
        require(mc.getCameraEntity()==camera,"camera displaced");
        for(int i=0;i<3;i++){
            var s=(Soldier)mc.level.getEntity(men[i]);shield(s.getOffhandItem(),group*3+i);
            if(mounted)seen.add(coats[i]);
        }
        String label=(mounted?"steeds-":"shields-")+(group+1);
        capture(label);photos++;
        trace("LIVERIES_PHOTO "+label+" sides="+(group*3)+".."+(group*3+2)+" blocking=3"+
                (mounted?" mounted="+Arrays.toString(coats):"")+" eye="+camera.getEyePosition());
        return true;
    }
    private static void restore(ServerPlayer p){
        if(home==null)return;
        var data=CampaignData.get(p);var c=data.state;
        c.time=home.time;c.paused=home.paused;data.setDirty();
        require(p.level().dimension()==Level.OVERWORLD&&!p.getPersistentData().contains(Battle.BACKUP)&&
                p.position().distanceToSqr(home.pos)<.25&&home.items.equals(p.getInventory().save(new ListTag()))&&
                p.getInventory().selected==home.slot&&c.x==home.x&&c.y==home.z&&c.random==home.random,"return state");
        trace("LIVERIES_RETURN inventory=true position=true rng=true");
    }
    static void tick(Minecraft mc){
        if(!scratch.equals(world))begin(mc);
        age++;total++;
        if(pending)return;
        if(failure!=null||age>260){
            trace("LIVERIES_ERROR phase="+phase+" group="+group+" "+(failure==null?"timeout":failure));
            failure=null;errors++;next(phase<8?8:phase+1);
        }
        try{
            switch(phase){
                case 0 -> {if(age>=12&&mc.screen instanceof CampaignScreen){server(mc,SurveyLiveries::prepare);next(1);}}
                case 1 -> {Net.send("foot",X,Z-8);next(2);}
                case 2 -> {
                    if(!live(mc)||age<12||!mc.level.hasChunk(X>>4,Z>>4))return;
                    server(mc,p->line(p,false));next(3);
                }
                case 3 -> {
                    if(!ready(mc,false,false))return;
                    frame(mc,false);
                    server(mc,p->{for(int id:men)((Soldier)p.serverLevel().getEntity(id)).startUsingItem(InteractionHand.OFF_HAND);});
                    next(4);
                }
                case 4 -> {
                    if(!photo(mc,false))return;
                    server(mc,p->{
                        for(int id:men){var s=p.serverLevel().getEntity(id);s.moveTo(s.getX(),s.getY(),Z+3.5,s.getYRot(),0);}
                        line(p,true);
                    });next(5);
                }
                case 5 -> {
                    if(!ready(mc,true,false))return;
                    frame(mc,true);
                    server(mc,p->{
                        for(int i=0;i<3;i++){
                            var s=(Soldier)p.serverLevel().getEntity(men[i]);
                            var h=(Horse)p.serverLevel().getEntity(horses[i]);
                            require(s.startRiding(h,true),"mount rejected "+i);
                            if(!s.isUsingItem())s.startUsingItem(InteractionHand.OFF_HAND);
                        }
                    });next(6);
                }
                case 6 -> {if(photo(mc,true)){server(mc,SurveyLiveries::clear);next(7);}}
                case 7 -> {if(++group<3)next(2);else next(8);}
                case 8 -> {release(mc);if(live(mc))server(mc,SurveyLiveries::clear);next(9);}
                case 9 -> {if(live(mc))Net.send("open",0,0);next(10);}
                case 10 -> {if(mc.screen instanceof CampaignScreen){server(mc,SurveyLiveries::restore);next(11);}}
                default -> {
                    release(mc);if(photos!=6||seen.size()!=7)errors++;
                    trace("LIVERIES_END photos="+photos+" coats="+seen.size()+" errors="+errors+" ticks="+total);
                    Survey.complete(mc);
                }
            }
        }catch(RuntimeException|AssertionError ex){failure=ex.toString();}
    }
}
