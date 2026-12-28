package cn.blockcrown;

import cn.blockcrown.client.ClientEvents;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

import static cn.blockcrown.Survey.*;

/** The brace variant of SurveyLance. Its only combat input is the physical R
 * binding. No attack packet, damage call or charge state is supplied by the test. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyBrace {
    private static SurveyBrace pending;
    private volatile double gap=Double.POSITIVE_INFINITY;
    private volatile int taps;
    private int readyFrames;
    private boolean photo,active,activePhoto,spent;
    private Net.Field ready;
    private String photoError;
    private Soldier spare;
    private float spareHealth,leftHealth,rightHealth;

    private static void require(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    void witness(Soldier soldier){
        spare=soldier;spareHealth=spare.getHealth();
    }
    // Called at LOWEST priority after the production player tick. Either dummy
    // can win the tie. All three enemies must otherwise keep their exact health.
    boolean contact(Battle field,Horse horse,Soldier left,Soldier right){
        gap=left.getZ()-horse.getZ();
        leftHealth=left.getHealth();rightHealth=right.getHealth();
        require(spare.getHealth()==spareHealth,"third enemy was hit");
        if(field.lanceHits==0){
            require(leftHealth==36&&rightHealth==36,"damage without charge");
            require(gap>-.5,"rode past both targets without braced contact");
            return false;
        }
        require(taps>0&&field.lanceHits==1&&field.lanceGauge()==0,"charge not spent exactly once");
        require((leftHealth<36)^(rightHealth<36),"expected exactly one injured target");
        require(gap>=.65-1.e-6&&gap<=3.5+1.e-6,"contact outside lance reach gap="+gap);
        trace(String.format(Locale.ROOT,"BRACE_HIT gap=%.2f damage=%.2f/%.2f hits=%d gauge=%d",
            gap,36-leftHealth,36-rightHealth,field.lanceHits,field.lanceGauge()));
        return true;
    }
    void checkCooldown(Soldier left,Soldier right){
        require(left.getHealth()==leftHealth&&right.getHealth()==rightHealth&&spare.getHealth()==spareHealth,
            "repeated R dealt additional damage");
    }
    private void tap(String when){
        ++taps;
        KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_R));
        trace("BRACE_KEY R "+when+" presses="+taps);
    }
    private static Object ribbon() throws ReflectiveOperationException {
        var field=ClientEvents.class.getDeclaredField("ribbon");
        field.setAccessible(true);
        return field.get(null);
    }
    private static String mission(Object hud) throws ReflectiveOperationException {
        var field=hud.getClass().getDeclaredField("mission");
        field.setAccessible(true);
        return (String)field.get(hud);
    }
    // Client ticks may run several times before a frame. Inspect the displayed
    // label at render END so the screenshot cannot show the previous ready bar.
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event){
        var test=pending;
        if(test==null||event.phase!=TickEvent.Phase.END)return;
        try{
            var mc=Minecraft.getInstance();
            if(!live(mc)||mc.options.hideGui||mc.options.renderDebug)return;
            var hud=ribbon();
            if(hud==null)return;
            String displayed=mission(hud);
            if(!displayed.startsWith("架枪中"))return;
            capture("brace-active");
            test.activePhoto=true;
            pending=null;
            trace("BRACE_PHOTO hud="+displayed);
        }catch(ReflectiveOperationException|RuntimeException ex){
            pending=null;test.photoError=ex.toString();
        }
    }
    // After all three physical R presses, replay the original ready packet
    // through an isolated FieldHud. Never replace the live ribbon or save options.
    private void checkRebind(){
        for(var binding:Minecraft.getInstance().options.keyMappings){
            if(!binding.getName().equals("key.blockcrown.bash"))continue;
            var key=binding.getKey();
            var modifier=binding.getKeyModifier();
            require(key.getValue()==GLFW.GLFW_KEY_R&&modifier==KeyModifier.NONE,"unexpected default brace key");
            try{
                Object previous=ribbon();
                var constructor=previous.getClass().getDeclaredConstructor(Net.Field.class,previous.getClass());
                constructor.setAccessible(true);
                String changed;
                try{
                    binding.setKeyModifierAndCode(KeyModifier.CONTROL,InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));
                    String label=binding.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
                    String plain=binding.getKey().getDisplayName().getString().toUpperCase(Locale.ROOT);
                    changed=mission(constructor.newInstance(ready,previous));
                    require(binding.getKeyModifier()==KeyModifier.CONTROL&&!label.equals(plain)&&label.contains(plain)&&
                        changed.equals(ready.task().replace("R 架枪",label+" 架枪")),
                        "rebound brace HUD "+changed+" expected "+label);
                    // Map the brace itself to J while the signal uses another key.
                    // A chained String.replace would show the signal's key twice.
                    var signal=java.util.Arrays.stream(Minecraft.getInstance().options.keyMappings)
                        .filter(k->k.getName().equals("key.blockcrown.signal")).findFirst().orElseThrow();
                    var signalKey=signal.getKey();
                    var signalModifier=signal.getKeyModifier();
                    try{
                        signal.setKeyModifierAndCode(KeyModifier.NONE,InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));
                        binding.setKeyModifierAndCode(KeyModifier.NONE,InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_J));
                        String j=binding.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
                        require(mission(constructor.newInstance(ready,null)).equals(ready.task().replace("R 架枪",j+" 架枪")),
                            "cross-bound brace remapped a second time");
                    }finally{
                        binding.setKeyModifierAndCode(modifier,key);
                        signal.setKeyModifierAndCode(signalModifier,signalKey);
                    }
                }finally{
                    binding.setKeyModifierAndCode(modifier,key);
                }
                require(binding.getKey().equals(key)&&binding.getKeyModifier()==modifier&&
                    mission(constructor.newInstance(ready,null)).equals(ready.task()),"default brace HUD not restored");
                trace("BRACE_REBIND hud="+changed+" restored=true");
                return;
            }catch(ReflectiveOperationException ex){throw new AssertionError("brace HUD inspection "+ex,ex);}
        }
        throw new AssertionError("brace binding missing");
    }
    void ride(Minecraft mc,Net.Field note,int gauge){
        if(note==null||note.mode()!=Net.Field.FIELD)return;
        String task=note.task();
        if(taps==0&&note.gauge()==100&&gauge==100&&task.contains("骑枪就绪")){
            require(!note.controls().braced(),"full gauge presented as braced");
            double ahead=gap;
            if(++readyFrames>=3&&!photo&&ahead<=10.5){
                require(task.contains("R 架枪"),"ready HUD missing R binding");
                ready=note;
                capture("brace-ready");photo=true;
                trace("BRACE_READY hud="+task+" gauge="+note.gauge());
            }
            if(ahead<=7.95){
                require(photo&&ahead>=5.8&&mc.options.keyUp.isDown(),"missed R window gap="+ahead);
                pending=this;
                tap(String.format(Locale.ROOT,"ready gap=%.2f",ahead));
            }
        }else if(!active&&task.contains("架枪中")){
            require(taps==1&&!spent&&note.controls().braced(),"wrong armed state after R");
            active=true;trace("BRACE_ACTIVE hud="+task+" gauge="+note.gauge());
            tap("armed");
        }else if(!spent&&note.gauge()==0&&task.contains("拨马再冲")){
            require(active&&taps==2,"did not receive the armed HUD before contact");
            require(!note.controls().braced(),"stale braced state after hit");
            require(task.contains("命中"),"charge shown as blocked instead of hit");
            spent=true;trace("BRACE_SPENT hud="+task+" gauge="+note.gauge());
            tap("cooldown");
        }
    }
    void finish(){
        pending=null;
        require(photo&&active&&spent&&taps==3,"missing ready, active or recovery HUD");
        require(activePhoto,"missing active brace frame"+(photoError==null?"":" "+photoError));
        checkRebind();
        spare=null;
    }
}
