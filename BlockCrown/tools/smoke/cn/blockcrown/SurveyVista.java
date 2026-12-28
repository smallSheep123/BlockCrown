package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Realm;
import cn.blockcrown.sim.Terrain;
import java.lang.reflect.Field;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import static cn.blockcrown.Survey.*;

/** Identical in-world viewpoints for seam checks. Disable only the background
 * draw for the middle exposure. The replacement hook is survey-only, never
 * registered in a playable world, and the GPU object is never closed. */
final class SurveyVista {
    private SurveyVista(){}
    private static final int[] SITES={31,42,1,30};
    private static volatile String fault;
    private static volatile Vec3 at;
    private static CameraType camera;
    private static boolean oldGui,raw,installed;
    private static int scene,phase,ticks,photos,hidden,first,limit,frames,handoff;
    private static String world,theme;
    private static Field buffer,focus,worker;
    private static Object retained;
    private static Campaign initial;
    private static final Consumer<RenderLevelStageEvent> REMOVE=event->{
        if(!raw||event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY)return;
        try{
            ensure(retained==null&&worker.get(null)==null,"changing surface");
            retained=buffer.get(null);
            ensure(retained!=null,"no terrain");
            buffer.set(null,null);hidden++;
        }catch(Exception|AssertionError e){fault=e.toString();}
    },RESTORE=event->{
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SKY)return;
        if(retained!=null)try{
            buffer.set(null,retained);retained=null;
        }catch(Exception e){fault=e.toString();}
        frames++;
    };
    private static void ensure(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void phase(int next){ticks=0;phase=next;}
    private static Field field(String key)throws Exception{
        var slot=Class.forName("cn.blockcrown.client.Horizon").getDeclaredField(key);
        slot.setAccessible(true);return slot;
    }
    private static void begin(Minecraft mc)throws Exception{
        ensure(scratch!=null&&scratch.startsWith("Survey")&&mc.hasSingleplayerServer()&&
            "vista".equals(System.getProperty("blockcrown.survey")),"not a disposable survey");
        buffer=field("surface");focus=field("current");worker=field("worker");
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST,false,RenderLevelStageEvent.class,REMOVE);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,RenderLevelStageEvent.class,RESTORE);
        installed=true;camera=mc.options.getCameraType();oldGui=mc.options.hideGui;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        theme=mc.getResourcePackRepository().getSelectedIds().stream().anyMatch(x->x.contains("TwilightFlax"))?"flax":
            mc.options.mipmapLevels().get()==0?"mip0":"base";
        trace("VISTA_START pack="+theme+" mips="+mc.options.mipmapLevels().get()+" view="+mc.options.getEffectiveRenderDistance());
        scene=photos=frames=hidden=0;fault=null;raw=false;world=scratch;phase(0);
    }
    private static void clean(Minecraft mc){
        raw=false;
        if(!installed)return;
        if(retained!=null)try{buffer.set(null,retained);retained=null;}catch(Exception e){trace("VISTA_ERROR "+e);}
        MinecraftForge.EVENT_BUS.unregister(REMOVE);MinecraftForge.EVENT_BUS.unregister(RESTORE);installed=false;
        mc.options.setCameraType(camera);mc.options.hideGui=oldGui;
    }
    private static void observe(ServerPlayer p,int i,int mode){
        try{
            Campaign c=CampaignData.get(p).state;
            ensure(c.seed==143748L&&p.level().dimension()==Battle.DIM&&p.getPersistentData().contains(Battle.BACKUP),"off field");
            var site=Realm.PLACES[i];var atlas=Terrain.atlas(c.seed);
            p.getAbilities().mayfly=true;p.getAbilities().flying=true;p.onUpdateAbilities();
            if(mode==0||mode==1)SurveyTowns.hillside(p,i,mode==1);
            else if(mode==2){
                int x=site.bx()+18,z=site.bz()-60;
                p.teleportTo(x+.5,atlas.column(x,z).floor()+Realm.WALK+2.3,z+.5);
            }else{
                int x=site.bx(),z=site.bz()-96;
                p.teleportTo(x+.5,atlas.column(x,z).floor()+42.0,z+.5);
            }
            p.setDeltaMovement(Vec3.ZERO);
            at=p.position();
        }catch(Exception|AssertionError e){fault=e.toString();}
    }
    private static void move(Minecraft mc,int site,int pass){
        raw=false;at=null;handoff=pass;
        SurveyTowns.drive(mc,p->observe(p,site,pass));phase(2);
    }
    private static void aim(Minecraft mc){
        float yaw=switch(handoff){case 0->SurveyTowns.outerYaw;case 1->SurveyTowns.streetYaw;case 2->-167;default->0;};
        float pitch=switch(handoff){case 0->-12;case 1->-9;case 2->12;default->16;};
        look(mc,yaw,pitch);
    }
    private static boolean steady(Minecraft mc)throws Exception{
        if(at==null||mc.player.position().distanceToSqr(at)>.25||worker.get(null)!=null||buffer.get(null)==null)return false;
        var current=focus.get(null);
        if(current==null)return false;
        return Math.abs(SurveyChapters.number(current,"x")-at.x)<35&&Math.abs(SurveyChapters.number(current,"z")-at.z)<35;
    }
    private static void snap(int site,String id){
        String shot="vista-"+theme+"-"+site+"-"+id;
        trace("VISTA_FRAME "+shot+" pos="+at+" frames="+frames+" hidden="+hidden);
        capture(shot);photos++;
    }
    static void tick(Minecraft mc){
        try{
            if(!scratch.equals(world))begin(mc);
            if(fault!=null)throw new IllegalStateException(fault);
            ensure(++ticks<440,"stalled "+phase+"/"+scene+" at "+at+" observer "+(mc.player!=null?mc.player.position():"off"));
            if(phase==0){
                if(ticks<14||!(mc.screen instanceof CampaignScreen map))return;
                var c=(Campaign)SurveyFaces.read(map,"c");
                if(scene==0)initial=c;
                ensure(c.here==initial.here&&c.time==initial.time&&c.random==initial.random&&c.gold==initial.gold&&
                    c.count()==initial.count()&&c.paused,"survey changed campaign");
                if(scene==SITES.length){
                    ensure(photos==5*SITES.length&&hidden>=SITES.length,"missing plates");
                    clean(mc);trace("VISTA_OK photos="+photos+" frames="+frames+" masked="+hidden+" pack="+theme);complete(mc);return;
                }
                var place=Realm.PLACES[SITES[scene]];
                Net.send("foot",place.bx(),place.bz()-89);phase(1);return;
            }
            if(phase==5){if(mc.screen instanceof CampaignScreen){scene++;phase(0);}return;}
            if(!live(mc))return;
            int site=SITES[scene];
            mc.options.hideGui=true;
            if(phase==1){if(ticks>=36)move(mc,site,0);return;}
            aim(mc);
            if(phase==2){
                // During the first chunk handoff a grounded ability update can
                // cancel spectator flight. Retake only the original position.
                if((ticks==105||ticks==225)&&at!=null&&mc.player.position().distanceToSqr(at)>.25){
                    Vec3 expected=at;int mode=handoff;
                    trace("VISTA_RESET site="+site+" pass="+mode+" tick="+ticks+" pos="+mc.player.position()+" requested="+expected);
                    at=null;
                    SurveyTowns.drive(mc,p->{
                        observe(p,site,mode);
                        if(at!=null&&!at.equals(expected))fault="inconsistent camera terrain "+at+" requested "+expected;
                    });
                    return;
                }
                if(ticks<65||!steady(mc))return;
                first=frames;limit=hidden;phase(3);return;
            }
            if(phase==3){
                if(frames-first<7||!steady(mc))return;
                snap(site,new String[]{"wall","street","pines","gate"}[handoff]);
                if(handoff==0){first=frames;raw=true;phase(4);return;}
                if(handoff<3){move(mc,site,handoff+1);return;}
                mc.options.hideGui=false;
                SurveyTowns.drive(mc,p->{p.getAbilities().mayfly=false;p.getAbilities().flying=false;p.onUpdateAbilities();});
                Net.send("open",0,0);phase(5);return;
            }
            if(phase==4&&frames-first>=4&&hidden>limit){
                ensure(steady(mc)&&retained==null,"unmatched viewpoint");
                snap(site,"no-background");raw=false;move(mc,site,1);
            }
        }catch(Exception|AssertionError ex){
            trace("VISTA_ERROR stage="+phase+" pass="+handoff+" site="+scene+" "+ex);
            clean(mc);mc.stop();
        }
    }
}
