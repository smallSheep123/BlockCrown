package cn.blockcrown.client;

import cn.blockcrown.Soldier;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Motion;
import cn.blockcrown.sim.MusterRoll;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import static cn.blockcrown.client.VisagePaint.*;

/** The same rig, layered clothes and face as a speaker in the field. Kept apart from
 * the world, its local clock can continue while travel or the integrated server is paused. */
final class ConversationPortrait {
    private static final int CONCERNED=-2,VOW=-3;
    private ConversationPortrait(){}
    private static int lastFace=-1,gesture,tone,turn;
    private static boolean serious;
    private static long began,seen,until;
    private static String sentence="";
    private static final int[] accent=new int[1024];
    private static CompanionDelivery delivery=CompanionDelivery.OTHER;
    private static java.lang.ref.WeakReference<Campaign> snapshot=new java.lang.ref.WeakReference<>(null);
    private static int renderedMouth=REST;

    // Build this once per line, never once per frame. Punctuation is a real closed-mouth pause.
    private static void read(String speech,int face,long now,CompanionDelivery cue){
        delivery=cue;
        sentence=speech;lastFace=face;began=now;
        serious=cue.quiet()||Soldier.isHousehold(face)&&Household.serious(face-Soldier.HOUSE_FACE,speech);
        gesture=cue!=CompanionDelivery.OTHER?cue.motion:serious?(speech.indexOf('？')>=0?Motion.PONDER:Motion.CALM):Soldier.speechMotion(speech);
        boolean question=gesture==Motion.PONDER,quiet=serious||gesture==Motion.COMFORT;
        tone=quiet?CONCERN:question?QUESTION:REST;
        turn=face*31+speech.hashCode();
        int length=0;
        for(int i=0;i<speech.length()&&length<accent.length-6;i++){
            char ch=speech.charAt(i);
            int hold="。！？……".indexOf(ch)>=0?5:"，、； ·".indexOf(ch)>=0?3:0;
            int mouth=cue.quiet()?cue.syllable(i):quiet?SOFT_REPLY:question&&i>=speech.length()-4?ASK:
                ((ch+face+i)%3==0?VOWEL:SPEAK);
            int duration=hold>0?hold:3+(ch&1);
            for(int tick=0;tick<duration;tick++)
                accent[length++]=hold>0||tick==duration-1&&i%3!=1?tone:mouth;
        }
        until=length==0?now:now+(4L+length)*50;
    }
    static boolean finished(String words){
        return words.equals(sentence)&&Util.getMillis()>=until+480;
    }
    private static float wave(float degrees){return (float)Math.sin(degrees);}
    private static float ease(float t){t=Math.min(1,Math.max(0,t));return t*t*(3-2*t);}
    private static int animate(Soldier actor,boolean small,long now,float clock,String speech,int posture,CompanionDelivery cue){
        // Two recruits can share a head shape. Their speech clocks must still remain separate.
        int face=actor.kinPreview()?56+Soldier.KIN_PREVIEW-actor.getId():posture>=0?40+actor.face():actor.comrade()>=0?32+actor.comrade():actor.face();
        boolean still=actor.getId()==-16400&&speech.isEmpty()&&posture==-1;
        if(cue!=delivery||!speech.equals(sentence)||!still&&(face!=lastFace||now-seen>1600))read(speech,face,now,cue);
        seen=now;
        float t=still?clock+face*13+28:(now-began)*.02f;
        float voice=speech.isBlank()?0:ease((t-2)/5f)*ease((until-now)/380f);
        float look=ease((t-1)/4f)*(1-ease((t-13)/7f));
        float lean=wave(.085f*clock+face);
        boolean court=face<24;
        float idle=court?.75f:1.25f;
        float shoulder=180+(small?14:21)+idle*lean;
        float glance=switch(face){
            case 26,31,10,13,20,23->-6;
            case 29,18,19->6;
            case 48,53->5;
            case 49,55->-7;
            case 50,54->-3;
            default->2;
        };
        float nod=switch(face){
            case 24,28,17,19,21->5;
            case 25,14,15->3*wave((t-4)*.37f);
            case 27,8,12,16,22->-3;
            case 48,50->3.7f;
            case 49,55->-2;
            case 51->1.8f*wave((t-2)*.56f);
            case 52,53->2*wave((t-3)*.43f);
            default->1.5f;
        };
        float head=180+7+idle*wave(.046f*clock+face)+glance*look;
        float pitch=(court?-1:1)+.75f*lean+look*nod+voice*wave(.41f*t)*1.25f;
        if(cue.quiet()){
            // More of a glance down than a greeting. Leave the idle breath
            // and the speaker's habitual nod visible even without a hand cue.
            pitch+=cue.lower*(.70f+.30f*look);
            head-=cue.lower*look;
        }
        if(posture>=0){
            // The two envoys sit across the table. No meter is shown.
            float direction=actor.getId()==-16501?-1f:1f;
            shoulder=180+direction*(16+3*lean);
            head=180+direction*(6+look*4)+lean;
            pitch=switch(posture){
                case 0->2+look*6+1.5f*lean;
                case 1->-2+voice*wave(t*.42f)*1.7f;
                default->-4+look*9+voice*wave(t*.44f);
            };
        }
        actor.tickCount=(int)clock;
        actor.yBodyRotO=actor.yBodyRot=shoulder;
        actor.yHeadRotO=actor.yHeadRot=head;
        actor.yRotO=head;actor.setYRot(head);
        actor.xRotO=pitch;actor.setXRot(pitch);
        if(posture==CONCERNED){
            actor.previewGesture(Motion.CALM,0);
            return CONCERN;
        }
        int elapsed=(int)t-5;
        int motion=posture==1?Motion.CRAFT:posture>=0?Motion.CALM:gesture;
        boolean gestureNow=(!small||posture==1||actor.houseId()>=0||actor.kinPreview())&&!speech.isBlank()&&elapsed>=0&&elapsed<Motion.duration(motion);
        actor.previewGesture(gestureNow?motion:Motion.CALM,Math.max(0,elapsed));
        // A dispute keeps its own expression through pauses and the end of
        // the line, even if it happens on the day of a feast.
        if(serious&&actor.houseId()>=0)
            return t<4||now>=until?CONCERN:accent[Math.min(accent.length-1,(int)t-4)];
        int beat=54+Math.floorMod(still?face*31:turn,49);
        boolean blink=(int)t%beat==beat-1||(int)t%beat==beat-2;
        if(cue.quiet()){
            if(blink||t<4||now>=until||speech.isBlank())return cue.pause(blink);
            return accent[Math.min(accent.length-1,(int)t-4)];
        }
        if(blink)return BLINK;
        if(posture==VOW&&(speech.isBlank()||t<4||now>=until))return SMILE;
        if(posture<0&&speech.isBlank())return REST;
        if(face==25&&t>=2&&t<4)return BLINK;
        if(posture>0&&(t<4||now>=until))return posture==2?FIGHT:CONCERN;
        if(t<4||now>=until)return now>=until+800?REST:tone;
        int lip=accent[Math.min(accent.length-1,Math.max(0,(int)t-4))];
        if(posture==1||posture==2)return lip==tone?(posture==2?FIGHT:CONCERN):SOFT_REPLY;
        return posture==VOW&&lip==tone?SMILE:lip;
    }
    static void draw(GuiGraphics g,Campaign c,boolean nobles,int id,int x,int y,int w,int h,String speech){
        draw(g,c,nobles,id,x,y,w,h,speech,false);
    }
    static void draw(GuiGraphics g,Campaign c,boolean nobles,int id,int x,int y,int w,int h,String speech,boolean personal){
        if(w<6||h<6)return;
        String voice=!nobles&&c.stories.silent(id)?"":speech;
        CompanionDelivery cue=CompanionDelivery.OTHER;
        if(personal&&!nobles){
            // One choice per visible line or incoming campaign snapshot. Do
            // not rescan the chronicle or hold a departed world in memory.
            if(snapshot.get()==c&&lastFace==24+id&&sentence.equals(voice)&&delivery!=CompanionDelivery.OTHER)
                cue=delivery;
            else{
                cue=CompanionDelivery.current(c,id);
                if(snapshot.get()!=c)snapshot=new java.lang.ref.WeakReference<>(c);
            }
        }
        render(g,c,ConversationActor.preview(c,nobles,id),nobles,x,y,w,h,voice,-1,cue);
    }
    static void household(GuiGraphics g,Campaign c,int id,int x,int y,int w,int h,String speech){
        household(g,c,id,x,y,w,h,speech,false);
    }
    static void household(GuiGraphics g,Campaign c,int id,int x,int y,int w,int h,String speech,boolean waiting){
        if(w<6||h<6)return;
        Soldier actor=ConversationActor.household(c,id);
        boolean wedding=actor!=null&&actor.houseDress()==HousePattern.FEAST&&c.household.partner()==id&&
            c.household.ceremony(c,c.here)&&c.household.present(c,id);
        if(actor!=null)render(g,c,actor,actor.houseDress()!=HousePattern.ROAD,x,y,w,h,speech,waiting?CONCERNED:wedding?VOW:-1);
    }
    // Compact council glyph, separate from the full portrait directory.
    static void householdIcon(GuiGraphics g,int id,int x,int y,int size){
        if(id<0||id>=Soldier.HOUSE_COUNT||size<=0)return;
        g.blit(SoldierRenderer.still(Soldier.HOUSE_FACE+id),x,y,size,size,16f,16f,16,16,SIZE,SIZE);
    }
    static void relativeIcon(GuiGraphics g,cn.blockcrown.sim.KinPortrait who,int x,int y,int size){
        if(size>0)g.blit(VisageLook.texture(who.features()),x,y,size,size,16f,16f,16,16,SIZE,SIZE);
    }
    static void relative(GuiGraphics g,Campaign c,cn.blockcrown.sim.KinPortrait who,
                      boolean court,int x,int y,int w,int h,String speech){
        if(w<6||h<6)return;
        render(g,c,ConversationActor.relative(who,court),court,x,y,w,h,speech,-1);
    }
    static void envoy(GuiGraphics g,Campaign c,boolean second,int x,int y,int w,int h,String speech){
        if(w<6||h<6)return;
        render(g,c,ConversationActor.envoy(c,second),true,x,y,w,h,speech,c.stories.tasks.posture());
    }
    static void sair(GuiGraphics g,Campaign c,int x,int y,int w,int h,String speech){
        if(w<6||h<6)return;
        render(g,c,ConversationActor.sair(c),false,x,y,w,h,speech,-1);
    }
    static void comrade(GuiGraphics g,Campaign c,int id,int x,int y,int w,int h,String speech){
        comrade(g,c,id,x,y,w,h,speech,-1);
    }
    static void comrade(GuiGraphics g,Campaign c,int id,int x,int y,int w,int h,String speech,int page){
        if(w<6||h<6)return;
        boolean concerned=page==MusterRoll.ROLL||page==MusterRoll.REAR||page==MusterRoll.MAIL||page==MusterRoll.ACCOUNT;
        render(g,c,ConversationActor.comrade(c,id),false,x,y,w,h,concerned?"":speech,concerned?CONCERNED:-1);
    }
    static void inspect(GuiGraphics g,Campaign c,cn.blockcrown.sim.Roster.Man entry,int role,boolean kit,
                        int x,int y,int w,int h,float angle,String speech){
        Soldier actor=ConversationActor.soldier(c,entry,role,kit);
        if(actor==null||w<28||h<48)return;
        g.fill(x-2,y-2,x+w+2,y+h+2,0xff533d29);
        g.fill(x-1,y-1,x+w+1,y+h+1,0xffd8b470);
        g.enableScissor(x,y,x+w,y+h);
        var pose=g.pose();pose.pushPose();
        try{
            backdrop(g,x,y,w,h,actor.side(),false,c.hour()>=19||c.hour()<6,h<120);
            // Tent linen behind the figure, inside the two existing timber jambs.
            int a=x+w/5+1,b=x+w-w/5-1;
            g.fillGradient(a,y,b,y+h,0x67cab388,0x227c674b);
            for(int fold=a+5;fold<b;fold+=Math.max(7,w/9)){
                g.fill(fold,y,fold+1,y+h,0x13fff1bd);
                g.fill(fold+1,y,fold+2,y+h,0x1232291f);
            }
            int cx=x+w/2,ground=y+h-9;
            for(int i=-3;i<=3;i++){
                int ww=(int)(w*(.34-.016*i*i));
                g.fill(cx-ww,ground+i,cx+ww,ground+i+1,0x500e0907);
            }
            long now=Util.getMillis();float clock=Math.floorMod(now,3600000L)*.02f;
            int mouth=animate(actor,h<105,now,clock,speech,-1,CompanionDelivery.OTHER);
            if(Math.abs(angle)>1){
                actor.yBodyRotO=actor.yBodyRot=actor.yBodyRot+angle;
                actor.yHeadRotO=actor.yHeadRot=actor.yHeadRot+angle;
                actor.yRotO=actor.yHeadRot;actor.setYRot(actor.yHeadRot);
            }
            VisageLook.previewPose(actor,mouth);
            float scale=Math.min(w/(role==3?2.08f:1.75f),
                (h-12)/((role==3?2.72f:Regalia.crestOffice(actor)>=0?2.40f:2.20f)*SoldierRenderer.height(actor.face())));
            pose.translate(cx,ground,153);
            pose.mulPoseMatrix(new Matrix4f().scaling(scale,scale,-scale));
            pose.mulPose(new Quaternionf().rotateZ((float)Math.PI));
            Lighting.setupForEntityInInventory();
            var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(actor);
            RenderSystem.runAsFancy(()->renderer.render(actor,0,clock-(int)clock,pose,g.bufferSource(),LightTexture.FULL_BRIGHT));
            g.flush();
        }finally{
            VisageLook.previewPose(actor,REST);pose.popPose();
            Lighting.setupFor3DItems();g.disableScissor();
        }
    }
    private static float crown(Soldier actor){
        if(Regalia.crestOffice(actor)>=0)return actor.unitClass()==3?2.42f:2.36f;
        return actor.houseId()>=0?HousePattern.headroom(actor.houseId(),actor.houseDress()):
            actor.face()==12?2.23f:2.105f;
    }

    /** A still, waist-up miniature. Only the gold seal in the directory
     * denotes news. No dialogue clock, blinking or talking is started here. */
    static void card(GuiGraphics g,Soldier actor,int x,int y,int size){
        g.fill(x-2,y-2,x+size+2,y+size+2,0xff593f28);
        g.fill(x-1,y-1,x+size+1,y+size+1,0xffe0c081);
        g.fillGradient(x,y,x+size,y+size,0xff95846b,0xff322b24);
        g.enableScissor(x,y,x+size,y+size);
        var pose=g.pose();
        pose.pushPose();
        try{
            float height=SoldierRenderer.height(actor.face());
            float s=Math.min(.93f,.87f/height)*size;
            model(g,actor,x+size*.5f,y+Math.max(1,size*.048f)+s*height*crown(actor),s,0);
        }finally{
            pose.popPose();
            Lighting.setupFor3DItems();
            g.disableScissor();
        }
    }

    private static void model(GuiGraphics g,Soldier actor,float x,float feet,float s,float partial){
        var pose=g.pose();
        pose.translate(x,feet,156);
        pose.mulPoseMatrix(new Matrix4f().scaling(s,s,-s));
        pose.mulPose(new Quaternionf().rotateZ((float)Math.PI));
        Lighting.setupForEntityInInventory();
        var renderer=Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(actor);
        // Direct render preserves the active camera, shadows and hit boxes.
        RenderSystem.runAsFancy(()->renderer.render(actor,0,partial,pose,g.bufferSource(),LightTexture.FULL_BRIGHT));
        g.flush();
    }

    private static void render(GuiGraphics g,Campaign c,Soldier actor,boolean nobles,int x,int y,int w,int h,String speech,int posture){
        render(g,c,actor,nobles,x,y,w,h,speech,posture,CompanionDelivery.OTHER);
    }
    private static void render(GuiGraphics g,Campaign c,Soldier actor,boolean nobles,int x,int y,int w,int h,String speech,int posture,CompanionDelivery cue){
        if(actor==null)return;
        boolean small=h<103||w<94;
        int desk=y+h-Math.max(7,h/7);
        boolean night=c.hour()>=19||c.hour()<6;
        g.fill(x-2,y-2,x+w+2,y+h+2,0xff533d29);
        g.fill(x-1,y-1,x+w+1,y+h+1,0xffd8b470);
        g.enableScissor(x,y,x+w,y+h);
        var pose=g.pose();
        pose.pushPose();
        try{
            backdrop(g,x,y,w,h,actor.side(),nobles,night,small);
            long now=Util.getMillis();
            float clock=Math.floorMod(now,3600000L)*.02f;
            String voice=speech==null?"":speech;
            renderedMouth=animate(actor,small,now,clock,voice,posture,cue);
            VisageLook.previewPose(actor,renderedMouth);
            float height=SoldierRenderer.height(actor.face());
            float s=Math.min(w/(small?1.005f:1.09f),h/(small?1.055f:1.28f)/height);
            // Anchor by the new crown of the head. Retain more of a
            // younger speaker's body inside the same frame.
            float young=actor.kinYouth();
            float top=(crown(actor)+.085f*young)*(1-.235f*young);
            float feet=y+Math.max(1,h*.048f)+s*height*top;

            if(posture>=0){
                // Anchor the envoy to a fixed tabletop when rising.
                s=Math.min(w/1.04f,h/(1.61f*height));
                float rise=posture==2&&!voice.isBlank()?1-ease(((now-began)*.02f-1)/8):0;
                feet=desk+s*(.77f*height+.31f*rise);
            }
            model(g,actor,x+w*.47f,feet,s,clock-(int)clock);

        }finally{
            VisageLook.previewPose(actor,REST);
            pose.popPose();
            Lighting.setupFor3DItems();
            g.disableScissor();
        }
        if(posture>=0)table(g,x,desk,w,y+h);
        for(int edge=0;edge<2;edge++){
            int px=edge==0?x-1:x+w;
            Heraldries.shine(g,px,y-1,1,0xff9b743e);
            Heraldries.shine(g,px,y+h,1,0xff9b743e);
        }
    }

    // A narrow table edge keeps the striking hand visible. Render at the same
    // foreground depth as the corner shield, before placing that shield.
    private static void table(GuiGraphics g,int x,int y,int w,int bottom){
        var p=g.pose();p.pushPose();
        try{
            p.translate(0,0,424);
            Heraldries.wood(g,x,y,w,bottom-y);
            int lip=Math.max(2,(bottom-y)/4),a=x+w/3,b=x+2*w/3;
            g.fill(x,y,x+w,y+1,0xffba9060);
            g.fill(x,bottom-lip,x+w,bottom,0xff493221);
            g.fill(x,bottom-lip,x+w,bottom-lip+1,0xff9c6f43);
            g.fill(a,y+2,b,bottom-lip-1,0xffd8bf87);
            g.fill(a+2,y+3,a+(b-a)/2,y+4,0xff805f42);
            g.fill(b-4,y+3,b-2,y+5,0xff8b4027);
            g.flush();
        }finally{p.popPose();}
    }

    // Entity rendering writes depth in front of the normal HUD plane. Keep the
    // little shield above the sleeve without clearing other GUI depth buffers.
    static void emblem(GuiGraphics g,int x,int y,int side,int size){
        var p=g.pose();
        p.pushPose();
        try{
            p.translate(0,0,460);
            Heraldries.shield(g,x,y,side,size);
            g.flush();
        }finally{p.popPose();}
    }

    // Timber and tent cloth are underpainted with the campaign's original desk texture.
    private static void backdrop(GuiGraphics g,int x,int y,int w,int h,int side,boolean court,boolean night,boolean small){
        Heraldries.wood(g,x,y,w,h);
        g.fillGradient(x,y,x+w,y+h,night?0xd41a2432:0xba413529,night?0xdf161923:0xd5202828);
        int r=x+w,step=Math.max(1,w/42),slot=w/5,edge=r-slot;
        int color=Heraldries.color(side)&0xffffff;
        // Hanging banner with a sewn seam and a timber jamb on the shaded side.
        g.fill(edge-step,y,r,y+h,0x9016110e);
        g.fill(edge,y,r-step,y+h,0x93000000|color);
        g.fill(edge+step,y,edge+step*2,y+h,0x42f2cd80);
        g.fill(edge+step*3,y,edge+step*5,y+h,0x30281818);
        if(!small){
            g.fill(x,y,x+step*2,y+h,0x66110c08);
            int left=x+step*3,window=x+slot,base=y+h*2/3;
            int warm=night?0xff615544:0xffbaa277;
            if(court){
                g.fill(left-step,y+h/6,window+step,base+step,0xff392e26);
                g.fillGradient(left,y+h/6,window,base,night?0xff42536a:warm,night?0xff20273b:0xff655947);
                int mullion=(window+left)/2;
                g.fill(mullion,y+h/6,mullion+step,base,0xff48392c);
                g.fill(left,y+h/3,window,y+h/3+step,0xff48392c);
                g.fill(left-2*step,base,window+2*step,base+step,0xff796043);
            }else{
                g.fillGradient(left,y,window,base,night?0x67485b6f:0x92c19e69,0x22201814);
                g.fill(left,y,left+step,y+h,0x55dbc28c);
                g.fill(window,y,window+step,y+h,0x560d1414);
            }
        }
        g.fillGradient(x,y+h/2,x+w,y+h,0x00171518,0x8b170f0d);
    }
}
