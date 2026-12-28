package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Net;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=BlockCrown.ID, value=Dist.CLIENT)
public final class ClientEvents {
    private static final KeyMapping MAP = binding("map", GLFW.GLFW_KEY_M);
    private static final KeyMapping ORDER = binding("order", GLFW.GLFW_KEY_G);
    private static final KeyMapping GROUP=binding("group",GLFW.GLFW_KEY_H);
    private static final KeyMapping CHARGE=binding("charge",GLFW.GLFW_KEY_X);
    private static final KeyMapping WALL=binding("wall",GLFW.GLFW_KEY_Z);
    private static final KeyMapping BASH=binding("bash",GLFW.GLFW_KEY_R);
    private static final KeyMapping SIGNAL=binding("signal",GLFW.GLFW_KEY_J);
    private static KeyMapping binding(String id, int key) {
        return new KeyMapping("key.blockcrown." + id, InputConstants.Type.KEYSYM, key, "key.categories.blockcrown");
    }

    @Mod.EventBusSubscriber(modid=BlockCrown.ID, value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent public static void combat(net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent e){
            e.enqueueWork(EpicArmour::install);
        }
        @SubscribeEvent public static void effects(net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent e){
            // A high cloud deck leaves the hill towns clear and snow summits above cloud.
            e.register(BlockCrown.id("marches"),new net.minecraft.client.renderer.DimensionSpecialEffects(
                414,true,net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.NORMAL,false,false){
                @Override public net.minecraft.world.phys.Vec3 getBrightnessDependentFogColor(net.minecraft.world.phys.Vec3 c,float sun){
                    return c.multiply(.94*sun+.06,.94*sun+.06,.91*sun+.09);
                }
                @Override public boolean isFoggyAt(int x,int z){return false;}
            });
        }
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e) {
            e.register(MAP);
            e.register(ORDER);
            e.register(GROUP);e.register(CHARGE);e.register(WALL);e.register(BASH);e.register(SIGNAL);
        }
        @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers e){
            net.minecraft.client.renderer.entity.HorseRenderer horse=e.getRenderer(net.minecraft.world.entity.EntityType.HORSE);
            if(horse!=null&&Regalia.RAISED)horse.addLayer(new Caparison(horse,e.getEntityModels()));
            for(String key:e.getSkins()){
                net.minecraft.client.renderer.entity.player.PlayerRenderer renderer=e.getSkin(key);
                if(renderer!=null)renderer.addLayer(new Regalia<>(renderer,key.equals("slim")));
            }
        }
        @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(BlockCrown.SHIP.get(),NavalRenderer::new);
        e.registerEntityRenderer(BlockCrown.RAM.get(),SiegeCartRenderer::new);
            e.registerEntityRenderer(BlockCrown.SOLDIER.get(), SoldierRenderer::new);
        }
    }

    private static FieldHud ribbon;
    private static int holding;
    private static long sun,goal;
    static boolean travelling(){return ribbon!=null&&ribbon.travelling();}
    static boolean storming(){return ribbon!=null&&ribbon.storming();}
    public static void clash(Net.Clash note){
        if(ribbon!=null&&!ribbon.travelling())CombatCue.receive(note);
    }
    public static void reply(Net.Reply reply){
        if(ribbon!=null&&ribbon.walking())FieldReply.receive(reply);
        else if(ribbon!=null&&ribbon.chapter())ChapterCaption.receive(reply);
        else if(ribbon!=null&&!ribbon.travelling())RelayCaption.receive(reply);
    }
    public static boolean heard(int actorId,String words){
        return actorId==0?RelayCaption.heard(words):FieldReply.heard(actorId,words);
    }
    public static void field(Net.Field note){
        if(note.mode()!=Net.Field.WALK)FieldReply.clear();
        if(note.mode()!=Net.Field.CHAPTER)ChapterCaption.clear();
        if(note.mode()<Net.Field.FIELD||note.mode()==Net.Field.CHAPTER)RelayCaption.clear();
        if(note.mode()<Net.Field.FIELD){
            CombatCue.clear();
            RearView.reset();
        }
        goal=note.daylight();
        if(ribbon==null||Math.abs(goal-sun)>100)sun=goal;
        ribbon=new FieldHud(note,ribbon);
        LanceView.field(note);
    }

    // Server time packets use the overworld clock in every dimension. Override only
    // the local sky in the marches, without touching daylightCycle, weather or game time.
    private static void sky(Minecraft mc,boolean step){
        if(ribbon==null||mc.level==null||!mc.level.dimension().location().equals(FieldNames.MARCHES))return;
        if(step&&!mc.isPaused())sun+=Long.compare(goal,sun);
        if(mc.level.getDayTime()!=sun)mc.level.getLevelData().setDayTime(sun);
    }
    // Inside the chart, match the binding even when gameplay controls are inactive.
    // KeyMapping.matches checks only the physical key. Use this event's modifiers
    // so that binding Shift+F7 leaves plain F7 available to change the typeface.
    static boolean mapKey(int code,int scan,int mods){
        if(!MAP.matches(code,scan))return false;
        return switch(MAP.getKeyModifier()){
            case NONE -> true;
            case SHIFT -> (mods&GLFW.GLFW_MOD_SHIFT)!=0;
            case CONTROL -> (mods&(Minecraft.ON_OSX?GLFW.GLFW_MOD_SUPER:GLFW.GLFW_MOD_CONTROL))!=0;
            case ALT -> (mods&GLFW.GLFW_MOD_ALT)!=0;
        };
    }
    static boolean mapMouse(int button){
        // Screen.mouseClicked has no modifier argument.
        return MAP.matchesMouse(button)&&MAP.getKeyModifier().isActive(KeyConflictContext.UNIVERSAL);
    }
    static String key(char code){
        var binding=switch(code){case 'G'->ORDER;case 'H'->GROUP;case 'X'->CHARGE;case 'Z'->WALL;case 'R'->BASH;case 'J'->SIGNAL;default->MAP;};
        return binding.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
    }
    @SubscribeEvent public static void dark(net.minecraftforge.client.event.RenderGuiEvent.Pre e){
        if(ribbon==null||!ribbon.darkRoom())return;
        var g=e.getGuiGraphics();
        g.fillGradient(0,0,g.guiWidth(),g.guiHeight(),0xcf060a13,0x96070a13);
    }
    @SubscribeEvent public static void hud(net.minecraftforge.client.event.RenderGuiEvent.Post e){
        if(ribbon!=null)ribbon.render(e);
        if(ribbon!=null)NavalHud.render(e.getGuiGraphics(),Minecraft.getInstance());
        FieldReply.render(e.getGuiGraphics());
        if(ribbon!=null&&ribbon.chapter())ChapterCaption.draw(e.getGuiGraphics());
        else if(ribbon!=null&&!ribbon.travelling())RelayCaption.draw(e.getGuiGraphics());
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void arm(net.minecraftforge.client.event.RenderArmEvent e){
        Regalia.sleeve(e);
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void clearLens(net.minecraftforge.client.event.RenderLivingEvent.Pre<?,?> e){
        if(ribbon!=null&&!ribbon.travelling()&&RearView.blocked(Minecraft.getInstance(),e.getEntity(),e.getPartialTick()))e.setCanceled(true);
    }
    @SubscribeEvent public static void hideName(net.minecraftforge.client.event.RenderNameTagEvent e) {
        // Near a blade, the eyes and the weapon must remain visible even if
        // another renderer handles this soldier. Keep distant officers legible.
        if(e.getEntity().getId()==-16017||ribbon!=null&&!ribbon.travelling()
            &&e.getEntity() instanceof cn.blockcrown.Soldier s
            &&s.level().dimension().location().equals(FieldNames.MARCHES)
            &&(!s.captain()||s.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())<20.25))
            e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void frame(TickEvent.RenderTickEvent e){
        if(e.phase!=TickEvent.Phase.START)return;
        // Network tasks can reset the sky to the overworld between two ticks.
        // Restore it before shaders sample the sun, without advancing per frame.
        sky(Minecraft.getInstance(),false);
        FieldNames.beginFrame();
        RearView.frame(ribbon!=null&&!ribbon.travelling()&&
            Minecraft.getInstance().options.getCameraType()==net.minecraft.client.CameraType.THIRD_PERSON_BACK);
    }
    @SubscribeEvent public static void joined(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingIn e){
        var server=Minecraft.getInstance().getSingleplayerServer();
        if(server!=null)ChartRaster.prepare(server.getWorldData().worldGenOptions().seed());
    }
    @SubscribeEvent public static void left(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){
        ribbon=null;
        ChapterCaption.clear();
        RelayCaption.clear();
        RearView.reset();
        CombatCue.clear();
        FieldReply.clear();
        LanceView.clear();
        FieldNames.clear();
        ChartRaster.release();
        ReliefMap.release();
        Horizon.close();
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc=Minecraft.getInstance();
        // Start protects the lightmap update. End is the only clock step.
        sky(mc,e.phase==TickEvent.Phase.END);
        if(e.phase!=TickEvent.Phase.END)return;
        FieldReply.tick(mc);
        FieldNames.clear();
        HarbourSounds.tick(mc);
        LoweredShield.tick(mc);
        while (MAP.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            if (mc.hasSingleplayerServer()) Net.send("open", 0, 0);
            else mc.player.displayClientMessage(Component.literal("方块与王冠当前仅支持单人存档"), true);
        }
        dispatch(mc,ORDER,"order",0);dispatch(mc,GROUP,"group",0);
        dispatch(mc,CHARGE,"command",0);dispatch(mc,WALL,"command",2);
        dispatch(mc,BASH,"bash",0);dispatch(mc,SIGNAL,"signal",0);
        if(ribbon!=null&&ribbon.chapter()&&mc.player!=null&&mc.hasSingleplayerServer()){
            if(BASH.isDown()&&mc.screen==null){
                if(holding++%3==0)Net.send("hold",1,0);
            }else if(holding!=0){holding=0;Net.send("hold",0,0);}
        }else holding=0;
    }
    private static void dispatch(Minecraft mc,KeyMapping key,String op,int arg){
        while(key.consumeClick())if(mc.player!=null&&mc.hasSingleplayerServer()&&mc.screen==null
                &&mc.player.level().dimension().location().equals(BlockCrown.id("marches")))Net.send(op,arg,0);
    }

    public static void view(Net.View v) {
        ribbon=null;
        ChapterCaption.clear();
        RelayCaption.clear();
        RearView.reset();
        CombatCue.clear();
        FieldReply.clear();
        LanceView.clear();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (v.mode() == 2) {
            if (mc.screen instanceof CampaignScreen) mc.setScreen(null);
        } else if (mc.screen instanceof CampaignScreen map) {
            map.update(v.campaign());
        } else if (v.mode() >= 1 && (mc.screen == null || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen)) {
            CampaignScreen map=new CampaignScreen(v.campaign());
            mc.setScreen(map);
            if(v.mode()>=3) map.showPage(v.mode()-2);
        } else if (v.mode()>=1) {
            Net.send("close",0,0);
        }
    }
}
