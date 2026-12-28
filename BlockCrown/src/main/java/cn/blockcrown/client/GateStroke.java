package cn.blockcrown.client;

import cn.blockcrown.BlockCrown;
import cn.blockcrown.Net;
import cn.blockcrown.sim.GatePressure;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Adventure mode rejects block mining before the vanilla digging packet.
 * Observe a bound attack press without consuming it. The raw edge also
 * survives combat mods replacing startAttack; the server acquires its own
 * target and never accepts block coordinates from this request. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class GateStroke {
    private GateStroke(){}
    private static int player=-1,sent=-1;
    private static void request(Minecraft mc){
        var p=mc.player;
        if(p==null||mc.level==null||mc.gameMode==null||mc.screen!=null||mc.getOverlay()!=null||
            !mc.hasSingleplayerServer()||mc.isPaused()||!mc.isWindowActive()||
            !mc.level.dimension().location().equals(FieldNames.MARCHES)||
            mc.getCameraEntity()!=p||mc.gameMode.getPlayerMode()!=GameType.ADVENTURE||
            !p.isAlive()||p.isUsingItem()||p.isPassenger()||mc.options.keyUse.isDown()||
            !(mc.hitResult instanceof BlockHitResult hit)||hit.getType()!=HitResult.Type.BLOCK||
            p.getEyePosition().distanceToSqr(hit.getLocation())>GatePressure.REACH*GatePressure.REACH)return;
        var tool=p.getMainHandItem().getItem();
        if(!(tool instanceof SwordItem||tool instanceof AxeItem))return;
        var plank=mc.level.getBlockState(hit.getBlockPos());
        if(!plank.is(Blocks.STRIPPED_DARK_OAK_LOG)&&!plank.is(Blocks.SPRUCE_PLANKS)&&
            !plank.is(Blocks.DARK_OAK_PLANKS))return;
        if(player==p.getId()&&p.tickCount>=sent&&p.tickCount-sent<3)return;
        player=p.getId();sent=p.tickCount;
        Net.send("chopGate",0,0);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true)
    public static void mouse(InputEvent.MouseButton.Pre e){
        if(e.getAction()!=GLFW.GLFW_PRESS||!ClientEvents.storming())return;
        var mc=Minecraft.getInstance();
        if(mc.mouseHandler.isMouseGrabbed()&&mc.options.keyAttack.isActiveAndMatches(
            InputConstants.Type.MOUSE.getOrCreate(e.getButton())))request(mc);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void key(InputEvent.Key e){
        if(e.getAction()!=GLFW.GLFW_PRESS||!ClientEvents.storming())return;
        var mc=Minecraft.getInstance();
        if(mc.options.keyAttack.isActiveAndMatches(InputConstants.getKey(e.getKey(),e.getScanCode())))request(mc);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true)
    public static void click(InputEvent.InteractionKeyMappingTriggered e){
        if(!e.isAttack()||!ClientEvents.storming())return;
        var mc=Minecraft.getInstance();
        // A queued short tap can already have been released. Ignore the
        // continuous mining callback for held keys.
        if(e.getKeyMapping()==mc.options.keyAttack&&!e.getKeyMapping().isDown())request(mc);
    }
}
