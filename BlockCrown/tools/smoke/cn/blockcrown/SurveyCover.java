package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Tales;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.SurveyVoices;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** Field intervention. Arrange combatants on a road. A normal bandit chooses
 * the archer and attacks. Only the player's normal attack can stop the blow. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyCover {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static volatile String fail;
    private static volatile boolean contact,registered,ready,placed,returned;
    private static volatile int enemy,clock;
    private static int age,phase,strikeAt=-100;
    private static Soldier soldier,bow;
    private static float health;
    private static ListTag gear;
    private static int merit,battles,width,height,scale;
    private static final String RECALLED=SurveyVoices.cover();
    private static void compact(Minecraft mc,boolean tiny){
        if(tiny){
            width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();scale=mc.options.guiScale().get();
        }
        mc.getWindow().setWidth(tiny?640:width);
        mc.getWindow().setHeight(tiny?480:height);
        mc.options.guiScale().set(tiny?2:scale);
        mc.resizeDisplay();
    }
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void drive(Minecraft mc,Consumer<ServerPlayer> action){
        SurveyTowns.drive(mc,p->{
            try{action.accept(p);}
            catch(AssertionError|RuntimeException error){fail=error.toString();}
        });
    }
    private static void seed(ServerPlayer p){
        check("cover".equals(System.getProperty("blockcrown.survey"))&&
              p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
              p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a scratch world");
        var c=CampaignData.get(p).state;
        check(c.seed==143748L&&c.here==0&&c.battles==0,"seed or settlement");
        // Use real dialogue tickets to start the campaign with Sanghe beside the player.
        var bond=c.tales.links[0];
        c.command("buy",3,4);
        c.command("talk",0,Tales.token(bond,Tales.VILLAGE));
        var site=Realm.PLACES[Roadfolk.ALL[0].refuge()];
        c.setFoot(site.bx(),site.bz(),true);
        for(int code:new int[]{Tales.PROOF,Tales.PUBLIC,Tales.INVITE})
            c.command("talk",0,Tales.token(bond,code));
        check(c.tales.with(0)&&bond.outcome==Tales.PUBLIC,"companion unavailable");
        c.career.realm=0;c.career.rank=1;c.troops=new int[]{0,0,1,0};c.time=108;c.paused=true;
        c.setFoot(X,Z,false);
        var band=c.parties.get(4);
        band.count=1;band.x=c.x;band.y=c.y+25./Terrain.SCALE;band.camp=-1;c.encounter=4;
        check(c.here<0&&c.defence()<0&&band.kind==1,"field");
        battles=c.battles;merit=c.career.merit;gear=p.getInventory().save(new ListTag());
        Net.sendView(p,c,0);ready=true;
    }
    private static void place(ServerPlayer p){
        var level=p.serverLevel();
        var ground=new FieldGround(level,143748L);
        var road=ground.required(X+3,Z+7);
        for(var s:level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(70))){
            if(s.friendly())bow=s;else soldier=s;
        }
        check(bow!=null&&soldier!=null&&soldier.hand!=null&&bow.archery!=null,"actors");
        double clearance=bow.station.subtract(p.position()).horizontalDistance();
        check(clearance>=1.9,"lone bow overlaps player "+clearance);
        trace("COVER_DEPLOY archer="+bow.station+" hero="+p.position()+" gap="+clearance);
        enemy=soldier.getId();
        bow.getNavigation().stop();bow.setNoAi(true);
        bow.moveTo(road.x,road.y,road.z,0,0);
        soldier.moveTo(road.x,road.y,road.z+1.62,180,0);
        soldier.getNavigation().stop();
        soldier.setYHeadRot(180);soldier.setYBodyRot(180);
        soldier.setDeltaMovement(Vec3.ZERO);bow.setDeltaMovement(Vec3.ZERO);
        p.teleportTo(level,road.x+2.24,road.y,road.z+1.62,90,9);
        health=bow.getHealth();
        trace("COVER_START attacker="+enemy+" archer="+bow.getId()+" held="+p.getMainHandItem());
        placed=true;
    }
    @SubscribeEvent public static void watch(TickEvent.PlayerTickEvent event){
        if(!placed||fail!=null||event.phase!=TickEvent.Phase.END||!(event.player instanceof ServerPlayer p)||p.level().dimension()!=Battle.DIM)return;
        clock++;
        if(!contact&&soldier.marked==bow){
            trace("COVER_AIM head="+soldier.gesture()+" time="+clock+" range="+soldier.distanceTo(bow));
            contact=true;
        }
        if(!registered&&soldier.hand.field.covered>0){
            registered=true;
            trace("COVER_STOP interrupted="+soldier.hand.field.interrupted+" actual="+soldier.hand.field.covered+" bowHp="+bow.getHealth());
            if(soldier.marked!=null||soldier.impactAt>=0||bow.getHealth()!=health)fail="contact not interrupted";
        }
    }
    private static void verify(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(registered&&contact&&c.battles==battles+1&&c.encounter<0&&c.victories==1,"not a win "+c.message);
        check(c.career.covered>=1&&c.career.merit-merit==3,"actual merit="+(c.career.merit-merit));
        check(c.chronicle.pages.stream().anyMatch(a->a.detail.contains("截刀")&&a.detail.contains("护援军功")),"missing entry");
        check(gear.equals(p.getInventory().save(new ListTag()))&&!p.getPersistentData().contains(Battle.BACKUP),"kit leaked");
        check(c.tales.waiting()==0&&c.tales.scene(c,0).speech().startsWith(RECALLED),"companion did not see the rescue");
        trace("COVER_RECORDED "+c.career.recordOfArms()+" merit="+c.career.merit+" rank="+c.career.position()+" message="+c.message);
        returned=true;placed=false;soldier=null;bow=null;
    }
    private static void advance(){phase++;age=0;}
    static void tick(Minecraft mc){
        if(++age>400||fail!=null){
            trace("COVER_END errors=1 stage="+phase+" fail="+fail+" time="+clock);
            mc.stop();return;
        }
        switch(phase){
            case 0->{if(mc.screen instanceof CampaignScreen&&age>8){drive(mc,SurveyCover::seed);advance();}}
            case 1->{if(ready&&age>5){Net.send("fight",0,0);advance();}}
            case 2->{if(live(mc)&&age>=15){mc.getToasts().clear();drive(mc,SurveyCover::place);advance();}}
            case 3->{
                if(mc.screen instanceof CampaignScreen){drive(mc,SurveyCover::verify);advance();return;}
                if(!live(mc)||!placed)return;
                if(!(mc.level.getEntity(enemy) instanceof Soldier actor)||!actor.isAlive())return;
                var p=mc.player;
                double dx=actor.getX()-p.getX(),dz=actor.getZ()-p.getZ();
                look(mc,(float)-Math.toDegrees(Math.atan2(dx,dz)),(float)Math.toDegrees(Math.atan2(p.getEyeY()-actor.getY(.63),Math.hypot(dx,dz))));
                if(contact&&clock-strikeAt>=15&&p.distanceToSqr(actor)<8.8&&p.hasLineOfSight(actor)){
                    strikeAt=clock;trace("COVER_STRIKE t="+clock+" gap="+p.distanceTo(actor));
                    mc.gameMode.attack(p,actor);p.swing(InteractionHand.MAIN_HAND);
                }
                if(registered&&clock-strikeAt==5&&actor.getHealth()>6)capture("cover-strike");
            }
            case 4->{
                if(returned&&age>7&&mc.screen instanceof CampaignScreen chart){
                    capture("cover-return");chart.keyPressed(GLFW.GLFW_KEY_J,0,0);advance();
                }
            }
            case 5->{
                if(age==9)capture("cover-service");
                if(age>14&&mc.screen instanceof CampaignScreen chart){
                    chart.keyPressed(GLFW.GLFW_KEY_P,0,0);advance();
                }
            }
            case 6->{
                if(age<10||!(mc.screen instanceof CampaignScreen chart))return;
                Campaign c=(Campaign)SurveyFaces.read(chart,"c");
                var book=SurveyFaces.read(chart,"people");
                check((int)SurveyFaces.read(chart,"tab")==8&&(int)SurveyFaces.read(book,"id")==0
                     &&c.tales.scene(c,0).speech().startsWith(RECALLED),"deserialized witness or book");
                trace("COVER_WITNESS "+c.tales.scene(c,0).speech());
                capture("cover-witness");compact(mc,true);advance();
            }
            case 7->{
                if(!(mc.screen instanceof CampaignScreen chart)||age<10)return;
                check(chart.width==320&&chart.height==240,"compact resolution");
                if(age==10){capture("cover-witness-small");chart.keyPressed(GLFW.GLFW_KEY_F7,0,0);}
                if(age==22){capture("cover-witness-serif");chart.keyPressed(GLFW.GLFW_KEY_L,0,0);}
                if(age==32){capture("cover-school-serif");chart.keyPressed(GLFW.GLFW_KEY_F7,0,0);}
                if(age==46){capture("cover-school-small");chart.keyPressed(GLFW.GLFW_KEY_I,0,0);}
                if(age==57){
                    capture("cover-kit-small");
                    check(chart.mouseClicked(103,49,0),"small wardrobe button");
                }
                if(age>66){
                    check((int)SurveyFaces.read(chart,"tab")==10,"wrong page from small wardrobe");
                    compact(mc,false);advance();
                }
            }
            case 8->{
                if(age>8){
                    trace("COVER_END errors=0 verified=true witness=true compact=320x240");Survey.complete(mc);
                }
            }
        }
    }
}
