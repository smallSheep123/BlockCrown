package cn.blockcrown.client;

import cn.blockcrown.Armoury;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static cn.blockcrown.client.VisagePaint.*;

/** Read Emotecraft's own player, never the whole player-animation stack (also used by combat mods). */
public final class EmoteBridge {
    private EmoteBridge(){}

    // Resolve public interfaces on first client use. Nothing in this class links a mod type.
    private static final class Access {
        final Class<?> player;
        final Method playing,current,data,tick,uuid;
        final Field metadata;
        WeakReference<Object> last=new WeakReference<>(null);
        Gesture gesture=Gesture.OTHER;
        Access() throws ReflectiveOperationException {
            player=Class.forName("io.github.kosmx.emotes.executor.emotePlayer.IEmotePlayerEntity",false,
                    EmoteBridge.class.getClassLoader());
            playing=player.getMethod("isPlayingEmote");
            current=player.getMethod("getEmote");
            Class<?> emote=current.getReturnType();
            data=emote.getMethod("getData");tick=emote.getMethod("getTick");
            Class<?> clip=data.getReturnType();
            uuid=clip.getMethod("getUuid");
            Field extra;
            try{extra=clip.getField("extraData");}catch(NoSuchFieldException ignored){extra=null;}
            metadata=extra;
        }
        static Access load(){
            try{return ModList.get().isLoaded("emotecraft")?new Access():null;}
            catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){return null;}
        }
        Gesture identify(Object active) throws ReflectiveOperationException {
            Object clip=data.invoke(active);
            if(clip==null)return Gesture.OTHER;
            if(last.get()!=clip){
                Object id=uuid.invoke(clip);
                gesture=id instanceof UUID key?BUILTIN.getOrDefault(key,Gesture.OTHER):Gesture.OTHER;
                if(gesture==Gesture.OTHER&&metadata!=null&&metadata.get(clip) instanceof Map<?,?> extra
                        &&extra.get("name") instanceof String name)gesture=byName(name);
                last=new WeakReference<>(clip);
            }
            return gesture;
        }
    }
    private static Access access=Access.load();

    /** This signal also lets the render adapter distinguish a real emote from an attack or dodge. */
    public static boolean isPlaying(LivingEntity actor){
        if(access==null||!(actor instanceof AbstractClientPlayer)||actor.getId()<0||!access.player.isInstance(actor))return false;
        try{return (boolean)access.playing.invoke(actor);}
        catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){access=null;return false;}
    }
    private static boolean inField(LivingEntity actor){
        return access!=null&&actor instanceof AbstractClientPlayer&&actor.getId()>=0&&
                actor.level().dimension().location().equals(FieldNames.MARCHES);
    }
    public static int pose(LivingEntity actor){
        if(!inField(actor)||Armoury.visage(actor)==0||!isPlaying(actor))return REST;
        try{
            Object active=access.current.invoke(actor);
            return active==null?REST:at(access.identify(active),Math.max(0,(int)access.tick.invoke(active)));
        }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){access=null;return REST;}
    }
    /** Non-visual reactions also work for campaign players who keep their Minecraft skin. */
    public static int signal(LivingEntity actor){
        if(!inField(actor)||!isPlaying(actor))return 0;
        try{
            Object active=access.current.invoke(actor);
            if(active==null)return 0;
            return switch(access.identify(active)){
                case SALUTE -> 1;
                case WAVE -> 2;
                case CLAP -> 3;
                case RALLY,POINT,HERE -> 4;
                case CRY -> 5;
                case PALM -> 6;
                default -> 0;
            };
        }catch(ReflectiveOperationException|RuntimeException|LinkageError unavailable){access=null;return 0;}
    }

    private enum Gesture {SALUTE,WAVE,CLAP,RALLY,CRY,PALM,POINT,HERE,FLIP,SMILE,OTHER}
    // UUIDs identify the bundled choices even after a translation or a local rename.
    private static final Map<UUID,Gesture> BUILTIN=Map.ofEntries(
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330003"),Gesture.WAVE),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330004"),Gesture.CLAP),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330005"),Gesture.POINT),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330006"),Gesture.HERE),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330007"),Gesture.PALM),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330008"),Gesture.CRY),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330001"),Gesture.SALUTE),
            Map.entry(UUID.fromString("477fa301-869a-4c5f-9a70-a9d341330002"),Gesture.RALLY),
            Map.entry(UUID.fromString("33b912f8-0aa0-45e6-a2d4-9b5677e6f35c"),Gesture.WAVE),
            Map.entry(UUID.fromString("96506a5e-a69c-4a18-9add-d43dfd272fa6"),Gesture.CLAP),
            Map.entry(UUID.fromString("a2969c42-520f-4c5c-a024-a7d0a2b7b4d1"),Gesture.CRY),
            Map.entry(UUID.fromString("0de63fbe-2f20-44e0-8969-479b76ceeb6b"),Gesture.PALM),
            Map.entry(UUID.fromString("931b2bda-a25e-4e55-957a-88c46f5e9a7b"),Gesture.POINT),
            Map.entry(UUID.fromString("3045b335-12ca-4ddb-aca5-0aef450a5e4c"),Gesture.HERE),
            Map.entry(UUID.fromString("ebfb1e69-330a-4970-8bca-f5625c90681a"),Gesture.FLIP));
    private static Gesture byName(String raw){
        // Metadata can be a translated JSON string. Avoid treating "somewhere" or "checkpoint" as commands.
        String name=" "+raw.substring(0,Math.min(120,raw.length())).toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}]+"," ")+" ";
        if(name.contains("抚胸礼")||name.contains(" salute "))return Gesture.SALUTE;
        if(name.contains("集结号令")||name.contains(" rally "))return Gesture.RALLY;
        if(name.contains(" waving ")||name.contains(" wave ")||name.contains("挥手"))return Gesture.WAVE;
        if(name.contains(" clap")||name.contains(" applau")||name.contains("鼓掌"))return Gesture.CLAP;
        if(name.contains(" cry ")||name.contains(" crying ")||name.contains(" sob")||name.contains("哭"))return Gesture.CRY;
        if(name.contains("facepalm")||name.contains("face palm")||name.contains("捂脸")||name.contains("扶额"))return Gesture.PALM;
        if(name.contains(" point ")||name.contains(" pointing ")||name.contains("指向"))return Gesture.POINT;
        if(name.contains(" here ")||name.contains(" beckon")||name.contains("过来")||name.contains("招手"))return Gesture.HERE;
        if(name.contains("flip")||name.contains("空翻"))return Gesture.FLIP;
        if(name.contains("dance")||name.contains("laugh")||name.contains("笑")||name.contains("舞"))return Gesture.SMILE;
        return Gesture.OTHER;
    }
    private static int at(Gesture gesture,int tick){
        return switch(gesture){
            case SALUTE -> GRIN;
            case WAVE,SMILE -> tick%78>=75?BLINK:GRIN;
            case CLAP -> tick%32<5?SURPRISE:GRIN;
            case RALLY -> tick>=10&&tick<17?VOWEL:tick>=17&&tick<23?SPEAK:FIGHT;
            case CRY -> tick%26<5?HURT:SAD;
            case PALM -> tick<11?QUESTION:tick<16||tick>=27&&tick<=30?BLINK:tick<36?CONCERN:QUESTION;
            case POINT -> tick<10||tick>=19&&tick<24?SPEAK:tick<17?VOWEL:QUESTION;
            case HERE -> tick%18<5?VOWEL:tick%18<12?SPEAK:GRIN;
            case FLIP -> SURPRISE;
            case OTHER -> REST;
        };
    }
}
