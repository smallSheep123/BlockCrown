package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.Visage;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static cn.blockcrown.Survey.*;

/** Development-only. All changes pass through the chart's actual mouse and keyboard handlers.
 * Reflection only observes the resulting state, including the rendered clickable rectangles. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyFaces {
    private static final String[] EXPRESSIONS={"preset","talk","frown","smile","grin","sad","doubt","surprise"};
    private static int stage,age,time,frames,photos,custom,random,errors;
    private static int width,height,scale,gold;
    private static int[] worn;
    private static ListTag inventory;
    private static boolean originalFont;
    private static long switchTime;
    private static volatile String proof;
    private static final List<int[]> expressions=new ArrayList<>();

    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event){
        if(event.phase==TickEvent.Phase.END&&frames<2)frames++;
    }
    private static void require(boolean ok,String why){
        if(!ok)throw new AssertionError(why);
    }
    static Object read(Object self,String name){
        try{
            boolean shared=self instanceof String;
            Class<?> type=shared?Class.forName("cn.blockcrown.client."+self):self.getClass();
            var field=type.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(shared?null:self);
        }catch(ReflectiveOperationException ex){throw new AssertionError(name,ex);}
    }
    private static int number(Object target,String key){return (int)read(target,key);}
    private static boolean serif(){return (boolean)read("CampaignType","book");}
    private static Campaign data(CampaignScreen map){return (Campaign)read(map,"c");}
    private static Object editor(CampaignScreen map){
        Object editor=read(map,"editor");
        require(editor!=null,"editor did not open");
        return editor;
    }
    private static void key(CampaignScreen map,int key){
        require(map.keyPressed(key,0,0),"key "+key);
        map.keyReleased(key,0,0);
    }
    private static void click(CampaignScreen map,int x,int y){
        require(x>=0&&y>=0&&x<map.width&&y<map.height,"click outside viewport");
        require(map.mouseClicked(x,y,0),"missed button "+x+","+y);
        map.mouseReleased(x,y,0);
    }
    private static void shot(String name){capture("faces-"+name);photos++;}
    // Only compare the actual eyes and mouth, excluding the button text, skin
    // selector, animated world and mouse. Sample once per logical GUI pixel.
    private static boolean distinct(Minecraft mc,int cx,int top,int index){
        int[] pixels=new int[80*120];
        try(var frame=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            int pos=0;
            for(int v=top+44;v<top+164;v++)for(int u=cx-40;u<cx+40;u++)
                pixels[pos++]=frame.getPixelRGBA(2*u,2*v)&0xffffff;
        }
        int least=pixels.length;
        for(int[] other:expressions){
            int changed=0;
            for(int k=0;k<pixels.length;k++)if(pixels[k]!=other[k])changed++;
            least=Math.min(least,changed);
        }
        boolean second=index==1&&expressions.size()==2;
        if(second&&least<25&&age<25)return false;
        if(least<25)errors++;
        trace("FACES_PIXELS "+(second?"vowel":EXPRESSIONS[index])+" changed="+least);
        expressions.add(pixels);
        // The two speaking frames should change without another user action.
        return index!=1||second;
    }
    private static void resolution(Minecraft mc,int w,int h,int guiScale){
        // Only resize the disposable client's framebuffer. This leaves the host
        // window and desktop untouched and still exercises the real scissor scale.
        mc.getWindow().setWidth(w);
        mc.getWindow().setHeight(h);
        mc.options.guiScale().set(guiScale);
        mc.resizeDisplay();
    }
    private static void wardrobe(CampaignScreen map,int code){
        require(number(map,"tab")==5&&read(map,"editor")==null,"expected wardrobe");
        require(data(map).gear.visage==code,"wrong snapshot after return");
        var model=(LivingEntity)read(map,"mannequin");
        require(model!=null&&model.getId()==-16017&&Armoury.visage(model)==code,"stale outfit model");
    }
    private static void open(CampaignScreen map,int code){
        wardrobe(map,code);
        var panel=new Rect(read(map,"panel"));
        Rect target=null;
        for(Object button:(List<?>)read(map,"actions")){
            Rect box=new Rect(read(button,"box"));
            if(box.y==panel.y+3&&box.w==52&&box.h==15){
                require(target==null&&panel.contains(box),"overlapping face tools");
                target=box;
            }
        }
        require(target!=null,"missing editor button in wardrobe");
        click(map,target.x+target.w/2,target.y+target.h/2);
        require(number(editor(map),"draft")==code,"editor ignored saved face");
    }
    private record Rect(int x,int y,int w,int h){
        Rect(Object r){this(number(r,"x"),number(r,"y"),number(r,"w"),number(r,"h"));}
        boolean contains(Rect other){
            return x<=other.x&&y<=other.y&&other.x+other.w<=x+w&&other.y+other.h<=y+h;
        }
        boolean hits(Rect other){
            return x<other.x+other.w&&other.x<x+w&&y<other.y+other.h&&other.y<y+h;
        }
    }
    private static void layout(CampaignScreen map,int code){
        var form=editor(map);
        require(number(form,"draft")==code,"wrong draft "+number(form,"draft")+" expected "+code);
        var sitter=(Soldier)read(form,"sitter");
        require(sitter!=null&&sitter.getId()==-16017&&sitter.visage()==code,"wrong portrait");
        require(sitter.level().getEntity(-16017)==null,"preview actor escaped into the world");
        require(read("VisageLook","preview")==null,"expression leaked outside the preview");
        int w=Math.min(506,map.width-12),h=Math.min(334,map.height-12);
        Rect panel=new Rect((map.width-w)/2,(map.height-h)/2,w,h);
        var boxes=new ArrayList<Rect>();
        int nested=0;
        for(Object action:(List<?>)read(map,"actions")){
            Rect box=new Rect(read(action,"box"));
            require(panel.contains(box)&&box.w>=12&&box.h>=12,"invalid control "+box);
            for(Rect prior:boxes)if(prior.hits(box)){
                // Each row has two distinct arrow controls within its own hit area.
                require(prior.contains(box)&&box.y==prior.y&&box.h==prior.h&&box.w<prior.w/3,
                    "overlapping controls "+prior+" "+box);
                nested++;
            }
            boxes.add(box);
        }
        require(boxes.size()==(code==0?40:41)&&nested==20,"incomplete button set "+boxes.size()+"/"+nested);
        trace("FACES_LAYOUT "+map.width+"x"+map.height+" buttons="+boxes.size()+" serif="+serif()+" code="+code);
    }
    private static void saveProof(Minecraft mc,int expected){
        proof=null;
        SurveyTowns.drive(mc,p->{
            try{
                var live=CampaignData.get(p);
                var restored=CampaignData.load(live.save(new CompoundTag())).state;
                require(live.state.gear.visage==expected&&restored.gear.visage==expected,"server or save mismatch");
                require(restored.gold==gold&&Arrays.equals(restored.gear.worn,worn),"gold or armour changed");
                require(inventory.equals(p.getInventory().save(new ListTag())),"survival inventory changed");
                trace("FACES_SAVE server="+live.state.gear.visage+" loaded="+restored.gear.visage+" gold="+gold);
                proof="ok";
            }catch(RuntimeException|AssertionError ex){proof=ex.toString();}
        });
    }
    private static boolean verified(){
        if(proof==null)return false;
        require("ok".equals(proof),proof);
        return true;
    }
    private static void pressM(){KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_M));}
    private static boolean run(Minecraft mc){
        if(stage==1||stage==21){
            require(mc.screen==null,"M did not close the chart");
            pressM();
            return true;
        }
        if(!(mc.screen instanceof CampaignScreen map))return false;
        int w=Math.min(506,map.width-12),h=Math.min(334,map.height-12);
        int x=(map.width-w)/2,y=(map.height-h)/2,step=(h-58)/10,pw=(w-22)*42/100;
        int next=x+w-17,top=y+26+step/2,bottom=y+h-16;
        switch(stage){
            case 0 -> {
                require(scratch!=null&&scratch.startsWith("Survey")&&mc.hasSingleplayerServer(),"not a test world");
                require(data(map).gear.visage==0,"unexpected new game appearance");
                for(String word:new String[]{"战死","死在","病死","阵亡","没回来","抱歉","对不起","伤着","受伤","伤员","我怕","别怕","血"})
                    require(Soldier.speechMotion(word+"？")==Motion.COMFORT,"tone "+word);
                require(Soldier.speechMotion("人多怕什么？人多才热闹！")==Motion.PONDER,"rhetorical");
                for(String words:new String[]{"跑死马我也认","缝死了，还得满处找剪子","家里"})
                    require(Soldier.speechMotion(words)==Motion.GREET,"false concern "+words);
                // Keep the live player's book untouched while checking the
                // event row shared by army portraits and local comrades.
                for(int lost=0;lost<2;lost++){
                    var book=Campaign.create(143748);
                    book.roll.cohort.status[lost]=cn.blockcrown.sim.Cohort.DEAD;
                    book.troops[0]--;
                    book.roster.get(book,lost+1).left=book.day();
                    for(int id=0;id<3;id++)if(id!=lost){
                        var m=book.roster.get(book,id+1);
                        String text=cn.blockcrown.sim.TroopKit.talk(book,m);
                        require(!text.isBlank()&&Soldier.speechMotion(text)==Motion.COMFORT,"bereavement "+id);
                    }
                }
                width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();scale=mc.options.guiScale().get();
                originalFont=serif();
                gold=data(map).gold;worn=data(map).gear.worn.clone();
                inventory=mc.player.getInventory().save(new ListTag());
                resolution(mc,1440,900,2);
                key(map,GLFW.GLFW_KEY_M);
            }
            case 2 -> {
                require(map.width==720&&map.height==450&&number(map,"tab")==0,"large M map");
                key(map,GLFW.GLFW_KEY_I);
            }
            case 3 -> open(map,0);
            case 4 -> {
                layout(map,0);shot("skin");
                for(int i=0;i<=Visage.PRESETS+1;i++){
                    click(map,next,top);
                    require(number(editor(map),"draft")==Visage.preset(i%Visage.PRESETS),"preset "+i);
                }
                trace("FACES_PRESETS count="+Visage.PRESETS+" wrapped=true");
            }
            case 5,6,7,8,9,10,11,12 -> {
                int expression=stage-5;
                if(!distinct(mc,x+8+pw/2,y+26,expression))return false;
                layout(map,Visage.preset(1));
                require(number(editor(map),"expression")==expression,"expression "+expression);
                shot(EXPRESSIONS[expression]);
                click(map,x+8+pw/2+14,y+26+step*10-9);
            }
            case 13 -> {
                require(number(editor(map),"expression")==0,"expression did not wrap");
                key(map,GLFW.GLFW_KEY_LEFT);
                int code=Visage.preset(0);
                require(number(editor(map),"draft")==code,"backward preset");
                for(int field=0;field<Visage.FIELDS;field++){
                    click(map,next,top+(field+1)*step);
                    code=Visage.set(code,field,(Visage.get(code,field)+1)%Visage.count(field));
                    require(number(editor(map),"draft")==code,"wrong "+Visage.label(field));
                }
                custom=code;
                trace("FACES_FIELDS changed="+Visage.FIELDS+" code="+custom);
            }
            case 14 -> {
                layout(map,custom);shot("custom");
                int start=x+32,dy=y+h/2,dx=pw/6;
                require(map.mouseClicked(start,dy,0)&&map.mouseDragged(start+dx,dy,0,dx,0)&&
                    map.mouseReleased(start+dx,dy,0),"portrait drag");
                require(Math.abs((float)read(editor(map),"yaw")-30)<2,"wrong portrait turn");
            }
            case 15 -> {
                shot("turn");
                require(data(map).gear.visage==0,"preview mutated campaign");
                click(map,x+96,bottom);
                random=number(editor(map),"draft");
                require(Visage.valid(random)&&random!=0&&random!=custom,"random face");
            }
            case 16 -> {
                layout(map,random);shot("random");
                click(map,x+w-100,bottom);
                saveProof(mc,0);
            }
            case 17 -> {
                if(!verified())return false;
                open(map,0);
            }
            case 18 -> {
                // Repeat edits via the keyboard. Saving must transmit the exact same code.
                key(map,GLFW.GLFW_KEY_RIGHT);
                for(int i=0;i<Visage.FIELDS;i++){
                    key(map,GLFW.GLFW_KEY_DOWN);
                    key(map,GLFW.GLFW_KEY_RIGHT);
                }
                require(number(editor(map),"draft")==custom,"keyboard edits");
                click(map,x+w-37,bottom);
                require(read(map,"editor")==null,"save did not return to wardrobe");
            }
            case 19 -> {
                if(data(map).gear.visage!=custom||number(map,"previewVisage")!=custom)return false;
                wardrobe(map,custom);
                shot("kit");
                saveProof(mc,custom);
            }
            case 20 -> {
                if(!verified())return false;
                key(map,GLFW.GLFW_KEY_M);
            }
            case 22 -> {
                require(data(map).gear.visage==custom,"M lost saved face");
                resolution(mc,640,480,2);
                require(map.width==320&&map.height==240,"small framebuffer");
                key(map,GLFW.GLFW_KEY_I);
            }
            case 23 -> open(map,custom);
            case 24 -> {
                layout(map,custom);shot("tiny");
                key(map,GLFW.GLFW_KEY_F7);
                switchTime=Util.getMillis();
            }
            case 25 -> {
                if(Util.getMillis()-switchTime<300)return false;
                require(serif()!=originalFont,"F7 did not switch fonts");
                layout(map,custom);shot("tiny-serif");
                click(map,x+w-51,y+10);
                require(serif()==originalFont,"font button did not restore original font");
            }
            case 26 -> {
                click(map,x+36,bottom);
                require(number(editor(map),"draft")==0,"original skin button");
                key(map,GLFW.GLFW_KEY_ESCAPE);
            }
            case 27 -> open(map,custom);
            case 28 -> {
                click(map,x+36,bottom);
                require(number(editor(map),"draft")==0,"restore skin");
                click(map,x+w-37,bottom);
            }
            case 29 -> {
                if(data(map).gear.visage!=0||number(map,"previewVisage")!=0)return false;
                saveProof(mc,0);
                open(map,0);
            }
            case 30 -> {
                if(!verified())return false;
                layout(map,0);shot("tiny-skin");
                key(map,GLFW.GLFW_KEY_ESCAPE);
            }
            case 31 -> {
                wardrobe(map,0);
                require(inventory.equals(mc.player.getInventory().save(new ListTag())),"client inventory changed");
                key(map,GLFW.GLFW_KEY_M);
                require(mc.screen==null,"closing M");
                finish(mc);
            }
            default -> throw new AssertionError("invalid stage "+stage);
        }
        return true;
    }
    private static void finish(Minecraft mc){
        if(width>0)resolution(mc,width,height,scale);
        trace("FACES_END errors="+errors+" photos="+photos+" ticks="+time);
        Survey.complete(mc);
    }
    static void tick(Minecraft mc){
        try{
            require(++time<=800,"timeout");
            if(++age<5||frames<2)return;
            if(!run(mc))return;
            stage++;age=frames=0;
        }catch(RuntimeException|AssertionError ex){
            errors++;
            trace("FACES_ERROR stage="+stage+" "+ex);
            finish(mc);
        }
    }
}
