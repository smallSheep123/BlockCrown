package cn.blockcrown.client;

import cn.blockcrown.Armoury;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.function.Consumer;

/**
 * Optional Epic Fight 20.9 adapter for our own modular armour. Epic Fight replaces
 * the vanilla player model in combat mode, so ordinary RenderLayers are not enough.
 * Use only public renderer events and the player's native pose. There
 * is no compile-time dependency, no animator replacement and no second damage path.
 */
final class EpicArmour {
    private static final String PREFIX="yesman.epicfight.";
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static boolean installed;
    private static boolean checkGreetings;
    private static Method patchFor,greetingBattle;
    private static Class<?> playerPatch;
    static void install(){
        if(installed||!ModList.get().isLoaded("epicfight"))return;
        try{
            var type=Class.forName(PREFIX+"api.client.forgeevent.PrepareModelEvent").asSubclass(Event.class);
            register(type);
            installed=true;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            LOG.warn("BlockCrown could not attach the optional Epic Fight armour layer",ex);
        }
        if(!ModList.get().isLoaded("emotecraft"))return;
        checkGreetings=true;
        try{
            var type=Class.forName(PREFIX+"api.client.forgeevent.RenderEpicFightPlayerEvent").asSubclass(Event.class);
            route(type);
            playerPatch=type.getMethod("getPlayerPatch").getReturnType();
            greetingBattle=playerPatch.getMethod("isBattleMode");
            patchFor=Class.forName(PREFIX+"world.capabilities.EpicFightCapabilities",false,EpicArmour.class.getClassLoader())
                .getMethod("getEntityPatch",Entity.class,Class.class);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            LOG.warn("BlockCrown could not connect optional emotes to Epic Fight",ex);
        }
    }
    // Only a new greeting asks for the current patch. First person need not
    // have rendered the player, and a dimension change can replace the patch.
    enum Greeting { OPEN, BATTLE, UNAVAILABLE }
    static Greeting greeting(Player player){
        if(!checkGreetings)return Greeting.OPEN;
        if(patchFor==null||player==null)return Greeting.UNAVAILABLE;
        try{
            Object patch=patchFor.invoke(null,player,playerPatch);
            if(patch==null)return Greeting.UNAVAILABLE;
            return (boolean)greetingBattle.invoke(patch)?Greeting.BATTLE:Greeting.OPEN;
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            patchFor=null;
            LOG.warn("BlockCrown skipped greetings because Epic Fight's combat mode was unavailable",failure);
            return Greeting.UNAVAILABLE;
        }
    }
    // Epic's published gate is evaluated for each render. Yield just the
    // current draw to PlayerModel while a voluntary street emote is running.
    // Never alter Epic's mode, input bindings, player patch or animation stack.
    private static <E extends Event> void route(Class<E> type)throws ReflectiveOperationException{
        Method patch=type.getMethod("getPlayerPatch");
        Method actor=patch.getReturnType().getMethod("getOriginal");
        Method battle=patch.getReturnType().getMethod("isBattleMode");
        Method enabled=type.getMethod("getShouldRender");
        Method choose=type.getMethod("setShouldRender",boolean.class);
        Consumer<E> listener=new Consumer<>(){
            private boolean unavailable;
            @Override public void accept(E event){
                if(unavailable||!ClientEvents.travelling())return;
                var mc=net.minecraft.client.Minecraft.getInstance();
                var player=mc.player;
                if(player==null||player.isSpectator()||player.isInvisible()||player.hurtTime>0||
                   player.swinging||player.isUsingItem()||!player.isAlive()||
                   !player.level().dimension().location().equals(FieldNames.MARCHES)||
                   Armoury.colors(player)==-2)return;
                try{
                    Object rig=patch.invoke(event);
                    if(rig!=null&&actor.invoke(rig)==player&&(boolean)enabled.invoke(event)&&
                        !(boolean)battle.invoke(rig)&&EmoteBridge.isPlaying(player))
                        choose.invoke(event,false);
                }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
                    unavailable=true;
                    patchFor=null;
                    LOG.warn("BlockCrown will leave player animation selection to Epic Fight",failure);
                }
            }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST,false,type,listener);
        LOG.info("BlockCrown connected voluntary travel emotes to Epic Fight");
    }
    private static <E extends Event> void register(Class<E> type)throws ReflectiveOperationException{
        EpicArmour layer=new EpicArmour(type);
        Consumer<E> receiver=layer::prepare;
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW,false,type,receiver);
    }
    private final Method entityPatch,original,renderer,poseStack,buffer,packedLight,partial,armature,matrices,export;
    private Object bound;
    private boolean broken;
    private final Rig rig=new Rig();

    private EpicArmour(Class<?> type)throws ReflectiveOperationException{
        entityPatch=type.getMethod("getEntityPatch");
        original=entityPatch.getReturnType().getMethod("getOriginal");
        renderer=type.getMethod("getRenderer");
        poseStack=type.getMethod("getPoseStack");
        buffer=type.getMethod("getBuffer");
        packedLight=type.getMethod("getPackedLight");
        partial=type.getMethod("getPartialTicks");
        armature=entityPatch.getReturnType().getMethod("getArmature");
        matrices=renderer.getReturnType().getMethod("getPoseMatrices",entityPatch.getReturnType(),armature.getReturnType(),
            float.class,boolean.class);
        Class<?> matrix=matrices.getReturnType().getComponentType();
        export=matrix.getMethod("exportToMojangMatrix",matrix);
        try{skins=new SkinPass(type,armature.getReturnType(),matrices.getReturnType());}
        catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            LOG.warn("BlockCrown could not attach the optional Epic Fight skin layer",ex);
        }
    }
    private Matrix4f matrix(Object source)throws ReflectiveOperationException{
        return (Matrix4f)export.invoke(null,source);
    }
    enum Joint {head,chest,torso,armR,armL,handR,handL,thighR,thighL,legR,legL}
    private static final Joint[] JOINTS=Joint.values();
    /** The adapter is render-thread only. Blend matrices transform a rest-space position
     * into the same posed model space in which Epic Fight draws the player skin. */
    static final class Rig {
        final int[] indices=new int[JOINTS.length];
        final Matrix4f[] poses=new Matrix4f[JOINTS.length];
        final Matrix3f normal=new Matrix3f();
        float xSign,neck;
        void apply(Joint joint,PoseStack stack,float x,float y){
            var transform=poses[joint.ordinal()];
            stack.mulPoseMatrix(transform);
            stack.last().normal().mul(normal.set(transform).normal());
            stack.translate(0,neck,0);
            stack.scale(xSign,-1,-xSign);
            stack.translate(x/16f,y/16f,0);
        }
    }
    private void bind(Object bones)throws ReflectiveOperationException{
        for(Joint slot:JOINTS){
            var joint=bones.getClass().getField(slot.name()).get(bones);
            int id=(int)joint.getClass().getMethod("getId").invoke(joint);
            rig.indices[slot.ordinal()]=id;
            if(slot==Joint.head||slot==Joint.armR){
                Matrix4f rest=matrix(joint.getClass().getMethod("getToOrigin").invoke(joint)).invert();
                if(slot==Joint.head)rig.neck=rest.m31();
                else rig.xSign=rest.m30()>0?-1:1;
            }
        }
        if(!Float.isFinite(rig.neck)||rig.neck<1.1f||rig.neck>1.8f)throw new IllegalArgumentException("Unexpected height "+rig.neck);
        bound=bones;
        LOG.info("BlockCrown fitted the Epic Fight armour layer (neck {}, right axis {})",rig.neck,rig.xSign);
    }
    // Epic Fight 20.9.7 posts PrepareModelEvent after applying skin visibility,
    // but the event is not cancellable. Draw the same articulated mesh with the
    // campaign texture once, then suppress the account-skin pass for this draw.
    // PlayerRenderer.Post restores every part we changed. Epic also resets all
    // visibility before preparing the next entity to use the shared mesh.
    private static final class SkinPass {
        private final Method mesh,all,hidden,hide,draw;
        private final Class<?> humanoid;
        private final java.util.ArrayList<Object> masked=new java.util.ArrayList<>(12);
        private AbstractClientPlayer wearer;
        private boolean unsupported;
        SkinPass(Class<?> event,Class<?> bones,Class<?> transforms)throws ReflectiveOperationException{
            mesh=event.getMethod("getMesh");
            humanoid=Class.forName(PREFIX+"client.mesh.HumanoidMesh");
            Class<?> part=Class.forName(PREFIX+"api.client.model.ModelPart");
            all=mesh.getReturnType().getMethod("getAllParts");
            hidden=part.getMethod("isHidden");
            hide=part.getMethod("setHidden",boolean.class);
            draw=mesh.getReturnType().getMethod("draw",PoseStack.class,MultiBufferSource.class,
                net.minecraft.client.renderer.RenderType.class,int.class,float.class,float.class,
                float.class,float.class,int.class,bones,transforms);
        }
        boolean replace(Event event,AbstractClientPlayer player,int code,Object bones,Object transforms,
                        PoseStack pose,MultiBufferSource src,int light){
            if(unsupported)return false;
            try{
                Object body=mesh.invoke(event);
                if(!humanoid.isInstance(body))return false;
                var parts=(java.util.Collection<?>)all.invoke(body);
                if(parts.isEmpty())return false;
                var type=net.minecraft.client.renderer.RenderType.entityTranslucent(VisageLook.epicSkin(player,code));
                int overlay=net.minecraft.client.renderer.entity.LivingEntityRenderer.getOverlayCoords(player,0);
                draw.invoke(body,pose,src,type,light,1f,1f,1f,1f,overlay,bones,transforms);
                wearer=player;
                for(Object p:parts)if(!(boolean)hidden.invoke(p)){
                    masked.add(p);
                    hide.invoke(p,true);
                }
                return true;
            }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
                restore(null);
                unsupported=true;
                LOG.warn("BlockCrown retained Epic Fight's default player skin",failure);
                return false;
            }
        }
        void restore(net.minecraft.world.entity.player.Player entity){
            if(wearer==null||entity!=null&&wearer!=entity)return;
            try{
                for(Object p:masked)hide.invoke(p,false);
            }catch(ReflectiveOperationException|RuntimeException failure){
                unsupported=true;
                LOG.warn("BlockCrown could not restore the Epic Fight player mesh",failure);
            }finally{
                wearer=null;
                masked.clear();
            }
        }
    }
    private static SkinPass skins;
    static void finished(net.minecraft.world.entity.player.Player player){
        if(skins!=null)skins.restore(player);
    }
    private void prepare(Event event){
        if(broken)return;
        try{
            Object patch=entityPatch.invoke(event);
            if(!(original.invoke(patch) instanceof AbstractClientPlayer player)||player.getId()<0&&player.getId()!=-16017||
                player.isInvisible()||player.isSpectator()||Armoury.colors(player)==-2)return;
            Object bones=armature.invoke(patch);
            if(bones!=bound)bind(bones);
            float pt=(float)partial.invoke(event);
            Object[] blend=(Object[])matrices.invoke(renderer.invoke(event),patch,bones,pt,true);
            for(int k=0;k<rig.indices.length;k++)rig.poses[k]=matrix(blend[rig.indices[k]]);
            PoseStack pose=(PoseStack)poseStack.invoke(event);
            MultiBufferSource src=(MultiBufferSource)buffer.invoke(event);
            int light=(int)packedLight.invoke(event),code=Armoury.visage(player);
            if(code!=0&&skins!=null&&!skins.unsupported){
                Object transforms=matrices.invoke(renderer.invoke(event),patch,bones,pt,false);
                if(!skins.replace(event,player,code,bones,transforms,pose,src,light))code=0;
            }else code=0;
            Regalia.articulated(player,rig,pose,src,light,pt,code);
        }catch(ReflectiveOperationException|RuntimeException|LinkageError ex){
            broken=true;
            LOG.warn("BlockCrown skipped an unsupported Epic Fight player rig",ex);
        }
    }
}
