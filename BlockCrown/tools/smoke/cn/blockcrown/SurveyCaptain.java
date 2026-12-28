package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.FieldDeeds;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.function.Consumer;
import static cn.blockcrown.Survey.*;

/** Two real commanders, one intervention. The rival chooses the officer herself.
 * Only the ordinary player damage event and battle settlement may award credit. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyCaptain {
    private static final int X=Realm.PLACES[0].bx()-3,Z=Realm.PLACES[0].bz()-170;
    private static final int CHIEF=0,RIVAL=4;
    private static volatile String failure;
    private static volatile boolean ready,placed,release,returned;
    private static int phase,age,frames,chiefId,rivalId;
    // Server thread only. Client rendering uses its own tracked actors.
    private static Soldier chief,rival;
    private static ListTag inventory;
    private static int slot,friendship,hostility,attacks,clock,lastHit;
    private static float life;
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static void drive(Minecraft mc,Consumer<ServerPlayer> task){
        SurveyTowns.drive(mc,p->{
            try{task.accept(p);}
            catch(AssertionError|RuntimeException error){failure=error.toString();}
        });
    }
    private static void seed(ServerPlayer p){
        check("captain".equals(System.getProperty("blockcrown.survey"))&&
            p.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
            p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP),"not a scratch world");
        var c=CampaignData.get(p).state;
        check(c.seed==143748L&&c.here==0&&c.battles==0,"unexpected campaign");
        inventory=p.getInventory().save(new ListTag());slot=p.getInventory().selected;
        c.command("oath",0,0);
        c.command("council",301,Council.page(c,301).options()[0].packet());
        for(int id:new int[]{351,352})c.command("council",id,Council.page(c,id).options()[0].packet());
        check(c.count()==1,"single comrade");
        c.time=108;
        c.setFoot(X,Z,false);
        var ally=Dominion.lord(c,CHIEF);
        var foe=Dominion.lord(c,RIVAL);
        ally.count=1;ally.x=c.x;ally.y=c.y;ally.camp=-1;
        c.command("enrol",c.parties.indexOf(ally),0);
        check(c.career.support(c)==1&&c.domain.hostile(c.career.realm,foe.faction),"could not join allied army");
        foe.count=1;foe.x=c.x;foe.y=c.y+25./Terrain.SCALE;foe.camp=-1;
        c.encounter=c.parties.indexOf(foe);c.paused=true;
        check(c.here<0&&c.defence()<0,"not in the field");
        friendship=c.audience.bonds[CHIEF].trust;hostility=c.audience.bonds[RIVAL].trust;
        trace("CAPTAIN_MUSTER "+ally.name+" vs "+foe.name+" trust="+friendship+"/"+hostility);
        Net.sendView(p,c,0);ready=true;
    }
    private static void position(Soldier s,Vec3 at,float yaw){
        s.moveTo(at.x,at.y,at.z,yaw,0);
        s.setYHeadRot(yaw);s.setYBodyRot(yaw);s.setDeltaMovement(Vec3.ZERO);
    }
    private static void place(ServerPlayer p){
        var level=p.serverLevel();
        var ground=new FieldGround(level,143748L);
        var road=ground.required(X+3,Z+7);
        var box=p.getBoundingBox().inflate(75);
        for(var s:level.getEntitiesOfClass(Soldier.class,box)){
            s.getNavigation().stop();s.setNoAi(true);s.stopRiding();
            if(!s.captain())position(s,ground.required(X+3,Z+17),180);
            else if(s.friendly())chief=s;
            else rival=s;
        }
        // A mounted charge cannot be interrupted. Dismount both officers and
        // remove their loose horses, including any still waiting for tracking.
        for(var h:level.getEntitiesOfClass(Horse.class,box))if(h.getTags().contains(Battle.MOUNT)&&!h.isInvulnerable())h.discard();
        check(chief!=null&&rival!=null&&chief.face()==8+CHIEF&&rival.face()==8+RIVAL&&chief.auxiliary&&
            chief.hand.field==rival.hand.field&&rival.hand.field.hero==p,"missing field commanders");
        chiefId=chief.getId();rivalId=rival.getId();
        position(chief,road,-28);position(rival,road.add(0,0,1.9),-152);
        // Keep the wounded rival within sword reach for a second, finishing
        // blow. Normal armour, damage reduction and attack cooldown still apply.
        rival.setHealth(8);rival.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        life=chief.getHealth();
        p.teleportTo(level,road.x+2.48,road.y,road.z+.95,90,8);
        p.setDeltaMovement(Vec3.ZERO);
        trace("CAPTAIN_FIELD ally="+chiefId+" rival="+rivalId+" ground="+road+" blade="+p.getMainHandItem());
        placed=true;
    }
    private static void strike(ServerPlayer p){
        check(p.getMainHandItem().is(Items.IRON_SWORD)&&p.getAttackStrengthScale(.5f)>.99f&&
            p.distanceToSqr(rival)<9&&p.hasLineOfSight(rival)&&
            p.getLookAngle().dot(rival.getEyePosition().subtract(p.getEyePosition()).normalize())>.92,"blade not ready or off target");
        float before=rival.getHealth();
        p.attack(rival);p.swing(InteractionHand.MAIN_HAND,true);
        lastHit=clock;attacks++;
        var b=rival.hand.field;
        trace("CAPTAIN_HIT n="+attacks+" hp="+before+"->"+rival.getHealth()+" stopped="+b.interrupted+
            " saved="+b.savedLord+" fought="+b.foughtLord+" cover="+b.covered+" allyHp="+chief.getHealth());
        check(rival.getHealth()<before&&b.covered==1&&b.savedLord==CHIEF&&b.foughtLord==RIVAL&&
            b.interrupted==1&&rival.marked==null&&rival.impactAt<0&&chief.getHealth()==life,"missed rescue");
        if(attacks==1)check(rival.isAlive(),"first hit should interrupt before victory");
        else check(!rival.isAlive(),"finishing blow failed");
    }
    // Act after Battle.step on the server. The impact window is seven ticks
    // even if a slow capture causes the client to miss several rendered frames.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void watch(TickEvent.PlayerTickEvent e){
        if(!placed||!release||failure!=null||e.phase!=TickEvent.Phase.END||
            !(e.player instanceof ServerPlayer p)||p.level().dimension()!=Battle.DIM||rival.hand.field.hero!=p)return;
        try{
            if(++clock==1)rival.setNoAi(false);
            check(clock<=100&&chief.getHealth()==life,"attack timed out or officer was hurt");
            if(attacks==0&&rival.marked!=null){
                check(rival.marked==chief&&!rival.isPassenger(),"rival did not threaten the officer on foot");
                // The player tick has just advanced the same field clock that
                // schedules the attack. Wait for a visible committed wind-up.
                if(lastHit==0){
                    lastHit=clock;
                    trace("CAPTAIN_AIM action="+rival.gesture()+" reach="+rival.distanceTo(chief)+" impact="+rival.impactAt);
                }
                if(clock-lastHit>=4)strike(p);
            }else if(attacks==1&&clock-lastHit>=15)strike(p);
        }catch(AssertionError|RuntimeException error){failure=error.toString();}
    }
    private static void memory(Campaign c,int id){
        var b=c.audience.bonds[id];
        // Service and cover award two and one. Losing the engagement costs two.
        // The rival remembers the personal blow without a second penalty.
        int expected=id==CHIEF?friendship+3:hostility-2;
        String detail=id==CHIEF?FieldDeeds.rescue(id):FieldDeeds.rival(id);
        check(b.trust==expected&&(id==CHIEF?b.served==1:b.defeats==1)&&b.memory.equals(detail)&&
            c.audience.scene(c,id).speech().contains(b.memory),"wrong memory for "+id+" trust="+b.trust+" line="+b.memory);
    }
    private static void verify(ServerPlayer p){
        var c=CampaignData.get(p).state;
        check(attacks==2&&c.battles==1&&c.encounter<0&&c.victories==1&&c.career.personalKills==1,"battle did not settle");
        check(c.career.covered==1&&c.career.merit==7&&c.chronicle.pages.stream().anyMatch(a->
            a.detail.contains("替"+Dominion.LORDS[CHIEF]+"截住一刀")&&a.detail.contains("护援军功")),"missing citation");
        memory(c,CHIEF);memory(c,RIVAL);
        check(p.level()==p.getServer().overworld()&&!p.getPersistentData().contains(Battle.BACKUP)&&
            p.getInventory().selected==slot&&inventory.equals(p.getInventory().save(new ListTag())),"kit not restored");
        trace("CAPTAIN_WON "+c.career.recordOfArms()+" merit="+c.career.merit+" inventory=true");
        placed=false;chief=null;rival=null;returned=true;
    }
    private static void page(CampaignScreen chart,int id){
        var c=(Campaign)SurveyFaces.read(chart,"c");
        var book=SurveyFaces.read(chart,"people");
        check((int)SurveyFaces.read(chart,"tab")==8&&(boolean)SurveyFaces.read(book,"nobles")&&
            !(boolean)SurveyFaces.read(book,"index")&&(int)SurveyFaces.read(book,"id")==id,"wrong lord page "+id);
        memory(c,id);
        trace("CAPTAIN_BOOK "+Dominion.LORDS[id]+" trust="+c.audience.bonds[id].trust+" "+c.audience.scene(c,id).speech());
        capture(id==CHIEF?"captain-rescued":"captain-rival");
    }
    private static void advance(){phase++;age=0;}
    static void tick(Minecraft mc){
        if(++age>440||failure!=null){
            trace("CAPTAIN_END errors=1 phase="+phase+" failure="+failure+" frames="+frames);
            mc.stop();return;
        }
        try{
            switch(phase){
                case 0->{if(mc.screen instanceof CampaignScreen&&age>8){drive(mc,SurveyCaptain::seed);advance();}}
                case 1->{if(ready&&age>6){Net.send("fight",0,0);advance();}}
                case 2->{if(live(mc)&&age>15){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=false;
                    mc.getToasts().clear();drive(mc,SurveyCaptain::place);advance();
                }}
                case 3->{
                    if(mc.screen instanceof CampaignScreen){drive(mc,SurveyCaptain::verify);advance();return;}
                    if(!live(mc)||!placed||mc.getOverlay()!=null)return;
                    if(!(mc.level.getEntity(chiefId) instanceof Soldier ally)||!(mc.level.getEntity(rivalId) instanceof Soldier foe)||
                        ally.distanceToSqr(mc.player)>9||foe.distanceToSqr(mc.player)>9)return;
                    frames++;
                    double dx=foe.getX()-mc.player.getX(),dz=foe.getZ()-mc.player.getZ();
                    float turn=Math.min(1,Math.max(0,(frames-29)/8f));
                    look(mc,90+turn*((float)Math.toDegrees(Math.atan2(-dx,dz))-90),8);
                    if(frames==26){
                        check(ally.captain()&&foe.captain()&&ally.face()==CHIEF+8&&foe.face()==RIVAL+8&&
                            ally.isCustomNameVisible()&&foe.isCustomNameVisible(),"officers not synchronized");
                        capture("captain-field");
                    }
                    if(frames==41)release=true;
                }
                case 4->{if(returned&&age>8&&mc.screen instanceof CampaignScreen chart){
                    mc.getToasts().clear();chart.showPage(20+CHIEF);advance();
                }}
                case 5->{if(age>12&&mc.screen instanceof CampaignScreen chart){
                    page(chart,CHIEF);chart.showPage(20+RIVAL);advance();
                }}
                case 6->{if(age>12&&mc.screen instanceof CampaignScreen chart){page(chart,RIVAL);advance();}}
                case 7->{if(age>12){trace("CAPTAIN_END errors=0 rescued=true rival=true book=true");Survey.complete(mc);}}
            }
        }catch(AssertionError|RuntimeException error){failure=error.toString();}
    }
}
