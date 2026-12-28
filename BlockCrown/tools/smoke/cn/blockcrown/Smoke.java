package cn.blockcrown;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Present only in isolated runClient tests, never in the distributable jar. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class Smoke {
    private static boolean ready;
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e){
        if(e.phase==TickEvent.Phase.END)SurveyRide.frame();
        else SurveyCivic.beforeRender();
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();
        if(!mc.gameDirectory.toPath().toAbsolutePath().normalize().endsWith(java.nio.file.Path.of(".localbuild","playtest")))return;
        if(!ready){
            ready=true;
            mc.options.pauseOnLostFocus=false;
            mc.options.tutorialStep=net.minecraft.client.tutorial.TutorialSteps.NONE;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            org.lwjgl.glfw.GLFW.glfwHideWindow(mc.getWindow().getWindow());
        }
        mc.getToasts().clear();
        Survey.tick(mc);
    }
}
