package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Net;
import cn.blockcrown.sim.Courtesy;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Single-player greetings work even in first person. Send an edge, never a tick stream. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class EmoteSignal {
    private EmoteSignal(){}
    private static int last;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();
        Player p=mc.player;
        if(p==null||!ClientEvents.travelling()||!mc.hasSingleplayerServer()
            ||!p.level().dimension().location().equals(FieldNames.MARCHES)){
            last=0;return;
        }
        if(mc.isPaused())return;
        int signal=EmoteBridge.signal(p);
        if(last==signal)return;
        // A gesture begun in combat stays consumed when V is pressed again.
        last=signal;
        if(!Courtesy.known(signal)||!p.isAlive()||p.isUsingItem()||p.swinging||p.isSpectator()
            ||p.isInvisible()||p.hurtTime>0)return;
        switch(EpicArmour.greeting(p)){
            case OPEN -> Net.send("greet",signal,0);
            case BATTLE -> mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal("切回行走姿态再向人致意"),false);
            case UNAVAILABLE -> {} // Patch not ready yet or an incompatible optional API.
        }
    }
}
