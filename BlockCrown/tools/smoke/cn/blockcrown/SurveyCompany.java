package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.Survey.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Two readings of the eight post-battle conversations in one disposable development world.
 * The first goes through P and both page keys, the second through an actual
 * crosshair interaction. Every decision is clicked at 320 x 240. The published
 * questions and both replies use the same framing and Minecraft typeface. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyCompany {
    private static final int N=Roadfolk.ALL.length;
    private static final boolean FULL=Boolean.parseBoolean(System.getProperty("blockcrown.company.full","true"));
    private static int width,height,scale,run,age,time,stable,uses,clicks,shots,compactNotes,clipped,errors;
    private static int revision,px=-1,py=-1,portraits,returns;
    private static volatile int archived;
    private static CompoundTag opening;
    private static boolean recording,originalSerif;
    private static String question,title;
    private record Offer(int trust,int morale,List<Tales.Reply> choices){}
    private static final Offer[] offers=new Offer[N];
    private record Likeness(int face,int side,int job,int arm,int visage){
        Likeness(Soldier s){this(s.face(),s.side(),s.occupation(),s.unitClass(),s.visage());}
    }
    private static Likeness met;

    // Export just the words we saw and the two clicks we made for the optional
    // offline comparison. No save data, paths, timestamps or player identity.
    private record ReadingChoice(String label,String hint,String reply,String note){}
    private record ReadingPair(String name,String title,String speech,String aside,ReadingChoice[] choices){}
    private static final ReadingPair[] recorded=new ReadingPair[N];
    private static String caption,cost;
    private static void writeBook(Minecraft mc){
        for(var row:recorded){
            check(row!=null&&row.choices()[0]!=null&&row.choices()[1]!=null,"missing branch");
            var a=row.choices()[0];var b=row.choices()[1];
            check(!a.label().equals(b.label())&&!a.reply().equals(b.reply())&&!a.note().equals(b.note()),
                "identical branches for "+row.name());
        }
        var preview=mc.gameDirectory.toPath().resolve("screenshots").resolve("v3-company.json");
        try{
            java.nio.file.Files.writeString(preview,new com.google.gson.Gson().toJson(recorded)+"\n");
        }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
    }
    private static volatile String fault;
    private static Page drawing;
    private static Rect target;
    private static String hover;
    private enum Step { START,STAGE,OPEN,READ,NEIGHBOUR,BACK,STREET,SMALL,HINT,CLICK,REPLY,NOTE,FINAL,STORY,RETURN,RESTORE }
    private static Step step=Step.START;
    private static void go(Step next){
        step=next;age=stable=0;drawing=null;px=py=-1;
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static int num(Object o,String field){return (int)read(o,field);}
    private static int id(){return run%N;}
    private static boolean second(){return run>=N;}
    private static int answer(){return second()?Tales.ALTERNATIVE:Tales.AID;}
    private static boolean serif(){return (boolean)read("CampaignType","book");}
    private static boolean book(CampaignScreen map){return read(map,"tab").equals(read("CampaignScreen","PEOPLE"));}
    private static void key(CampaignScreen map,int code){
        check(map.keyPressed(code,0,0),"key ignored "+code);
        map.keyReleased(code,0,0);
    }
    private static void resize(Minecraft mc,int w,int h,int gui){
        var window=mc.getWindow();
        window.setWidth(w);window.setHeight(h);mc.options.guiScale().set(gui);
        mc.resizeDisplay();
    }
    private static void shoot(String suffix){
        var buffer=Minecraft.getInstance().getMainRenderTarget();
        boolean small=suffix.startsWith("-serif")||suffix.startsWith("-small");
        if(!suffix.startsWith("-stall"))check(buffer.width==(small?640:1440)&&buffer.height==(small?480:900),
            "wrong image dimensions "+buffer.width+"x"+buffer.height);
        capture("company-"+id()+suffix);shots++;
    }

    private static void travel(Campaign c,int site){
        var at=Realm.PLACES[site];
        c.setFoot(at.bx(),at.bz(),true);
        check(c.here==site,"wrong site "+site);
    }
    // Read the actual save format after each complete set of decisions, including
    // the seven companions who have since left the active party.
    private static void archive(CampaignData data,int branch){
        var saved=CampaignData.load(data.save(new CompoundTag())).state;
        for(int i=0;i<N;i++){
            var page=recorded[i];
            var memory=Aftermath.journal(saved,i);
            var answer=saved.tales.links[i].aftermath;
            check(answer!=null&&answer.choice==(branch==0?Tales.AID:Tales.ALTERNATIVE)&&
                memory!=null&&memory.name().equals(page.name())&&memory.title().equals(page.title())&&
                memory.event().equals(page.aside())&&memory.note().equals(page.choices()[branch].note()),
                "lost after-battle record "+i);
        }
        archived+=N;
        trace("COMPANY_SAVED branch="+branch+" records="+N);
    }
    private static void arrange(ServerPlayer player,int round){
        try{
            var server=player.getServer();
            check("company".equals(System.getProperty("blockcrown.survey"))&&scratch!=null&&scratch.startsWith("Survey")&&
                server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString().equals(scratch)&&
                player.level()==server.overworld()&&!player.getPersistentData().contains(Battle.BACKUP),"not a scratch overworld");
            var data=CampaignData.get(player);
            var c=data.state;
            int prior=round==0?0:(round-1)%N+1;
            check(c.seed==143748L&&c.battles==prior&&c.encounter<0&&c.paused,"unexpected campaign");
            if(round==0)opening=data.save(new CompoundTag());
            if(round==N||round==2*N){
                archive(data,round/N-1);
                if(round==2*N)return;
                // Stories tracks the first shared battle independently of Tales.
                // Roll back only the in-memory fixture in this verified scratch
                // world so both routes start with the same trust and roster.
                var storage=server.overworld().getDataStorage();
                String key="blockcrown_"+player.getStringUUID();
                check(storage.get(CampaignData::load,key)==data,"unexpected scratch ledger");
                data=CampaignData.load(opening.copy());c=data.state;
                check(c.battles==0&&c.seed==143748L,"wrong opening ledger");
                storage.set(key,data);
                opening=null;
            }
            int who=round%N;
            // Keep each paired reading a one-passenger journey. An invitation
            // no longer dismisses the previous passenger on a four-seat wagon.
            if(who>0){
                int prev=who-1,home=Roadfolk.ALL[prev].home();
                var before=c.tales.links[prev];
                check(c.tales.seats()==1&&c.tales.with(prev)&&before.aftermath!=null&&
                    before.aftermath.choice==(round<N?Tales.AID:Tales.ALTERNATIVE),"wrong returning passenger "+prev);
                travel(c,home);
                c.command("talk",prev,Tales.token(before,Tales.PART));
                check(c.tales.seats()==0&&c.tales.where(prev)==home&&Aftermath.journal(c,prev)!=null,
                    "could not leave previous passenger "+prev+" at home: "+c.message);
            }
            var person=Roadfolk.ALL[who];
            var link=c.tales.links[who];
            c.cargo=new int[]{12,0,3,2,3,2};
            c.cargo[person.good()]+=person.amount();
            c.troops=new int[]{3,1,1,0};c.morale=65;
            travel(c,person.home());
            c.command("talk",who,Tales.token(link,Tales.VILLAGE));
            travel(c,person.refuge());
            for(int action:new int[]{Tales.PROOF,Tales.PUBLIC,Tales.INVITE})
                c.command("talk",who,Tales.token(link,action));
            check(c.tales.seats()==1&&c.tales.with(who)&&c.stories.ever(who)&&link.phase==Tales.FRIEND&&
                link.outcome==Tales.PUBLIC&&link.aftermath==null,"could not recruit "+person.name()+": "+c.message);
            travel(c,0);
            var foe=c.parties.stream().filter(p->p.kind==1).skip(who).findFirst().orElseThrow();
            foe.x=c.x;foe.y=c.y;foe.inactiveUntil=0;foe.count=4+who%3;foe.camp=-1;
            c.meet(c.parties.indexOf(foe));
            check(c.encounter>=0,"missing encounter");
            var deeds=switch(who%3){
                case 0->new FieldDeeds(0,0,0,1,-1,-1);
                case 1->new FieldDeeds(1,1,0,0,-1,-1);
                default->new FieldDeeds(0,0,1,0,-1,-1);
            };
            // The three militia seats now have named identities. Put the single
            // casualty in the ordinary infantry seat, like a reported field loss.
            c.roll.fieldLoss(0);
            c.finishBattle(true,new int[]{0,1,0,0},1,0,null,deeds);
            check(c.tales.waiting()==who&&c.battles==who+1&&link.aftermath.injured==1&&
                link.aftermath.dead==0&&c.stories.stage(who)==0,"missing settled story");
            data.setDirty();Net.sendView(player,c,0);
        }catch(AssertionError|RuntimeException ex){fault=ex.toString();}
    }

    private record Rect(int x,int y,int w,int h){
        Rect(Object o){this(num(o,"x"),num(o,"y"),num(o,"w"),num(o,"h"));}
        boolean contains(Rect r){return x<=r.x&&y<=r.y&&r.x+r.w<=x+w&&r.y+r.h<=y+h;}
        boolean intersects(Rect r){return r.x<x+w&&x<r.x+r.w&&r.y<y+h&&y<r.y+r.h;}
        int cx(){return x+w/2;}
        int cy(){return y+h/2;}
        void click(CampaignScreen map){
            check(map.mouseClicked(cx(),cy(),0),"missed "+this);
            map.mouseReleased(cx(),cy(),0);
        }
    }
    private record Ink(String words,Rect box){}
    private record Page(CampaignScreen map,Campaign state,int who,List<Ink> ink,List<Rect> clips){}
    // Record what CampaignType actually submitted, including ellipses and the
    // selected font's advances. Draw with the same renderer and buffer, once.
    private static final class Reader extends GuiGraphics {
        final List<Ink> ink=new ArrayList<>();
        final List<Rect> clips=new ArrayList<>();
        Reader(GuiGraphics parent){
            super(Minecraft.getInstance(),parent.bufferSource());
            pose().last().pose().set(parent.pose().last().pose());
            pose().last().normal().set(parent.pose().last().normal());
        }
        @Override public int drawString(Font f,String s,int x,int y,int color,boolean shadow){
            if(s!=null&&!s.isBlank())ink.add(new Ink(s,new Rect(x,y,f.width(s),f.lineHeight)));
            return super.drawString(f,s,x,y,color,shadow);
        }
        @Override public int drawString(Font f,Component s,int x,int y,int color,boolean shadow){
            if(!s.getString().isBlank())ink.add(new Ink(s.getString(),new Rect(x,y,f.width(s),f.lineHeight)));
            return super.drawString(f,s,x,y,color,shadow);
        }
        @Override public void enableScissor(int x,int y,int right,int bottom){
            clips.add(new Rect(x,y,right-x,bottom-y));
            super.enableScissor(x,y,right,bottom);
        }
    }
    @SubscribeEvent public static void page(ScreenEvent.Render.Pre e){
        if(!recording||!(e.getScreen() instanceof CampaignScreen map)||!book(map))return;
        var g=new Reader(e.getGuiGraphics());
        // A logical pointer permits repeatable hover checks without moving the desktop mouse.
        e.setCanceled(true);
        map.render(g,px,py,e.getPartialTick());
        g.flush();
        drawing=new Page(map,(Campaign)read(map,"c"),num(read(map,"people"),"id"),g.ink,g.clips);
    }

    private static Ink text(List<Ink> rows,String words){
        return rows.stream().filter(i->i.words.equals(words)).findFirst().orElse(null);
    }
    private static Rect button(List<Rect> buttons,Ink label,String expected){
        check(label!=null,"missing or cropped control "+expected);
        var found=buttons.stream().filter(b->b.contains(label.box)).toList();
        check(found.size()==1,"unreachable control "+label);
        return found.get(0);
    }
    private record Sheet(List<Ink> rows,List<Rect> controls,Rect portrait){
        Rect control(String label){return button(controls,text(rows,label),label);}
    }
    private static Sheet sheet(CampaignScreen map,int person,boolean story){
        var people=read(map,"people");
        check(book(map)&&drawing.who==person&&!(boolean)read(people,"index")&&
            !(boolean)read(people,"nobles")&&(boolean)read(people,"story")==story,"wrong person or tab");
        var panel=new Rect(read(map,"panel"));
        var view=new Rect(0,0,map.width,map.height);
        check(view.contains(panel),"off-screen panel");
        var controls=new ArrayList<Rect>();
        for(Object action:(List<?>)read(map,"actions")){
            var box=new Rect(read(action,"box"));
            if(!box.intersects(panel))continue;
            check(panel.contains(box)&&box.w>=12&&box.h>=12,"invalid button "+box);
            for(var previous:controls)check(!box.intersects(previous),"overlapping controls "+box+" "+previous);
            controls.add(box);
        }
        // Discard the labels drawn on the map underneath the parchment.
        var start=drawing.ink.stream().filter(i->i.box.y==panel.y+7&&i.words.equals("旅伴")).findFirst().orElse(null);
        check(start!=null,"missing heading");
        var rows=drawing.ink.subList(drawing.ink.indexOf(start),drawing.ink.size());
        for(int i=0;i<rows.size();i++){
            Ink ink=rows.get(i);
            check(panel.contains(ink.box),"off-page text "+ink);
            for(int j=0;j<i;j++)check(!ink.box.intersects(rows.get(j).box),"text overlap "+ink+" "+rows.get(j));
        }
        var label=text(rows,Roadfolk.ALL[person].name());
        check(label!=null,"missing speaker name "+person);
        // Only the live actor is scissored above its name. A cached face from a
        // prior page or a directory thumbnail cannot satisfy both checks.
        var frames=drawing.clips.stream().filter(r->panel.contains(r)&&r.x<label.box.x&&
            r.x+r.w>=label.box.x+label.box.w&&r.y+r.h<=label.box.y&&r.w>=65&&r.h>=58).toList();
        check(frames.size()==1,"missing 3D speaker frame "+person+" clips="+drawing.clips);
        Rect frame=frames.get(0);
        for(var control:controls)check(!frame.intersects(control),"button over portrait "+control);
        for(var row:rows)check(!frame.intersects(row.box),"text over portrait "+row);
        var actor=(Soldier)read("ConversationActor","current");
        var level=Minecraft.getInstance().level;
        check(actor!=null&&actor.level()==level&&!actor.isRemoved()&&actor.getId()<0&&
            level.getEntity(actor.getId())==null&&actor.comrade()<0&&actor.isNoAi()&&
            actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty(),"not a detached speaker "+person);
        var look=new Likeness(actor);
        check(look.equals(new Likeness(24+person,person,6,0,0))&&
            num("ConversationPortrait","lastFace")==actor.face(),"wrong 3D identity "+look);
        if(second()&&person==id()&&met!=null)check(met.equals(look),"changed faces after use "+met+" -> "+look);
        var sheet=new Sheet(rows,controls,frame);
        sheet.control(story?"交谈":"人物线");
        portraits++;
        return sheet;
    }
    // Give the renderer time to turn toward the player. Use its real speech
    // clock, which can pause during the trip back from the field.
    private static boolean speaking(String words,long elapsed){
        check(words.equals(read("ConversationPortrait","sentence")),"portrait speaking another line");
        return (long)read("ConversationPortrait","seen")-(long)read("ConversationPortrait","began")>=elapsed;
    }
    private static boolean framed(String words,long elapsed){
        if(!speaking(words,elapsed))return false;
        // The stargazer shades her eyes and the scout raises both fists. Let
        // those two greetings finish while the spoken line is still playing.
        if(!FULL||(step==Step.READ&&second())||(id()!=6&&id()!=7))return true;
        var actor=(Soldier)read("ConversationActor","current");
        check(actor!=null,"missing speaker");
        return actor.gesture()!=Motion.GREET;
    }
    private record Reading(Rect choice,Rect expand,String detail){}
    private static Reading examine(CampaignScreen map,Campaign c,boolean small,boolean after){
        check(map.width==(small?320:720)&&map.height==(small?240:450),"size "+map.width+"x"+map.height);
        var sheet=sheet(map,id(),false);
        var rows=sheet.rows;
        var controls=sheet.controls;
        var link=c.tales.links[id()];
        var scene=c.tales.scene(c,id());
        var who=Roadfolk.ALL[id()].name();
        check(text(rows,who)!=null&&text(rows,scene.title())!=null&&text(rows,"信任 "+link.trust+" 点")!=null,
            "heading cut "+who+" / "+scene.title()+" / 信任 "+link.trust+" 点");
        var options=scene.options();
        check(options.length==(after?1:3),"unexpected answer count");
        var buttons=new ArrayList<Rect>();
        for(var option:options){
            check(option.available(),"disabled "+option.label()+" "+option.blocked());
            var box=button(controls,text(rows,option.label()),option.label());
            if(!buttons.isEmpty())check(box.y>buttons.get(buttons.size()-1).y,"answer order");
            buttons.add(box);
        }
        check(after?options[0].code()==Tales.PART:
            options[0].code()==Tales.AID&&options[1].code()==Tales.ALTERNATIVE&&options[2].code()==Tales.LATER,
            "wrong choices");
        sheet.control("步行相见");
        var first=buttons.get(0);
        int top=text(rows,scene.title()).box.y+10;
        String owner=who+"的同行记";
        var journal=text(rows,owner);
        var lines=new StringBuilder();
        var memory=new StringBuilder();
        Rect body=null;
        boolean notes=false;
        for(Ink line:rows){
            Rect b=line.box;
            if(b.x<first.x||b.y<top||b.y>=first.y)continue;
            check(b.y+b.h<=first.y&&b.x+b.w<=first.x+first.w,"text crossed answer margin "+line);
            if(line==journal)notes=true;
            if(notes)memory.append(line.words);
            else{
                if(body==null)body=b;
                lines.append(line.words);
            }
        }
        String words="“"+scene.speech()+"”";
        check(lines.toString().startsWith(words),"speech cut "+lines+" expected "+words);
        Rect expand=null;
        String detail="";
        boolean aside=lines.toString().equals(words+scene.aside());
        if(!aside){
            check(small&&!after&&lines.toString().endsWith("…"),"missing aside "+lines);
            clipped++;expand=body;detail=scene.speech()+scene.aside();
        }
        if(after){
            var m=Aftermath.journal(c,id());
            check(m!=null&&m.name().equals(who)&&m.title().equals(title)&&!m.note().isBlank(),"missing journal");
            String quote=scene.speech().contains(m.quote())||m.quote().isBlank()?"":"“"+m.quote()+"”";
            String full=owner+m.title()+m.event()+m.note()+quote;
            if(!memory.toString().equals(full)){
                // Compact pages may omit optional history or display an excerpt.
                // If an excerpt is printed its hover text must contain the full entry.
                check(small,"incomplete wide entry "+memory+" expected "+full);
                compactNotes++;
                if(journal!=null){expand=journal.box;detail=owner+m.title()+m.event()+m.note()+quote;}
            }
        }
        trace("COMPANY_READ id="+id()+" person="+who+" size="+map.width+"x"+map.height+
            " serif="+serif()+" after="+after+" controls="+controls.size()+" portrait="+sheet.portrait+" aside="+aside+
            " text="+lines+" journal="+memory);
        return new Reading(buttons.get(!after&&second()?1:0),expand,detail);
    }
    private static void hover(Step next,Rect rect,String detail){
        go(next);px=rect.cx();py=rect.cy();hover=detail;
    }
    private static void tooltip(CampaignScreen map,String expected){
        String[] tip=(String[])read(map,"tip");
        check(tip!=null&&String.join("",tip).equals(expected),"missing hover text "+expected);
        StringBuilder shown=new StringBuilder();
        var view=new Rect(0,0,map.width,map.height);
        for(int n=drawing.ink.size()-1;n>=0&&shown.length()<expected.length();n--){
            var line=drawing.ink.get(n);
            check(view.contains(line.box),"tooltip off screen "+line);
            shown.insert(0,line.words);
        }
        check(shown.toString().equals(expected),"tooltip cut "+shown);
        trace("COMPANY_EXPAND id="+id()+" full="+shown);
    }

    private static void halt(Minecraft mc){
        mc.options.keyLeft.setDown(false);mc.options.keyRight.setDown(false);
        mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);
    }
    private static void street(Minecraft mc){
        if(!live(mc))return;
        halt(mc);
        var p=mc.player;
        var group=mc.level.getEntitiesOfClass(Soldier.class,p.getBoundingBox().inflate(22),
            s->s.isAlive()&&s.occupation()==6&&s.face()==24+id());
        if(group.isEmpty()||age<18)return;
        check(group.size()==1,"duplicate travel companion");
        var s=group.get(0);
        double x=s.getX()-p.getX(),z=s.getZ()-p.getZ(),y=p.getEyeY()-s.getY()-s.getBbHeight()*.81;
        look(mc,(float)-Math.toDegrees(Math.atan2(x,z)),(float)Math.toDegrees(Math.atan2(y,Math.hypot(x,z))));
        double gap=p.distanceTo(s);
        if(gap>2.5){stable=0;mc.options.keyUp.setDown(true);return;}
        if(gap<1.35){stable=0;mc.options.keyDown.setDown(true);return;}
        if(!(mc.hitResult instanceof EntityHitResult hit&&hit.getEntity()==s&&p.hasLineOfSight(s))){
            stable=0;
            if(age>34&&age%21<6)(age%63<21?mc.options.keyRight:mc.options.keyLeft).setDown(true);
            return;
        }
        if(++stable<5)return;
        check(!mc.options.keyUse.isUnbound(),"use unbound");
        met=new Likeness(s);
        check(s.comrade()<0&&met.side==id()&&s.getName().getString().contains(Roadfolk.ALL[id()].name()),
            "wrong field target "+met);
        trace("COMPANY_USE id="+id()+" target="+s.getId()+" gap="+gap+" actor="+met);
        KeyMapping.click(mc.options.keyUse.getKey());uses++;go(Step.SMALL);
    }

    private static void enlarge(Minecraft mc,CampaignScreen map){
        if(serif())key(map,GLFW_KEY_F7);
        resize(mc,1440,900,2);go(Step.FINAL);
    }
    private static void finish(Minecraft mc){
        recording=false;
        drawing=null;opening=null;met=null;
        halt(mc);
        if(mc.screen instanceof CampaignScreen map&&serif()!=originalSerif)key(map,GLFW_KEY_F7);
        if(width>0)resize(mc,width,height,scale);
        trace("COMPANY_END errors="+errors+" answers="+clicks+" uses="+uses+" photos="+shots+
            " asideClips="+clipped+" compactNotes="+compactNotes+" portraits="+portraits+
            " storyReturns="+returns+" saved="+archived+" ticks="+time);
        Survey.complete(mc);
    }
    private static void run(Minecraft mc){
        if(step==Step.STREET){street(mc);return;}
        if(!(mc.screen instanceof CampaignScreen map)||age<4)return;
        if(mc.getOverlay()!=null)return;
        Campaign c=(Campaign)read(map,"c");
        if(step==Step.START){
            check(mc.hasSingleplayerServer()&&scratch!=null&&scratch.startsWith("Survey")&&
                "company".equals(System.getProperty("blockcrown.survey"))&&N==8&&c.battles==0,"not a fresh company run");
            width=mc.getWindow().getWidth();height=mc.getWindow().getHeight();scale=mc.options.guiScale().get();
            originalSerif=serif();
            recording=true;mc.getToasts().clear();
            resize(mc,1440,900,2);go(Step.STAGE);return;
        }
        if(step==Step.RESTORE){
            if(archived!=2*N)return;
            check(uses==N&&clicks==2*N&&run==2*N&&returns==2*N&&shots==(FULL?7:4)*N,"incomplete readings");
            if(serif()!=originalSerif){key(map,GLFW_KEY_F7);return;}
            if(FULL)writeBook(mc);
            finish(mc);return;
        }
        if(step==Step.STAGE){
            check(!book(map),"still reading prior page");
            if(serif()!=second()){key(map,GLFW_KEY_F7);return;}
            met=null;
            int round=run;
            SurveyTowns.drive(mc,p->arrange(p,round));
            go(Step.OPEN);return;
        }
        int who=id();
        var link=c.tales.links[who];
        var scene=c.tales.scene(c,who);
        if(step==Step.OPEN){
            if(c.battles!=who+1)return;
            check(c.tales.waiting()==who&&c.tales.preferred(c)==who&&c.stories.stage(who)==0,"no question");
            title=scene.title();question=scene.speech();revision=link.revision;
            key(map,GLFW_KEY_P);go(Step.READ);return;
        }
        // Wait for a paint of this server snapshot, including after a dimension
        // return, key, resize or reply. Never click on the previous frame.
        if(drawing==null||drawing.map!=map||drawing.state!=c)return;
        boolean largeReply=step==Step.FINAL||step==Step.STORY||step==Step.RETURN;
        if(largeReply&&serif()){key(map,GLFW_KEY_F7);drawing=null;return;}
        check(serif()==(second()&&!largeReply),"wrong font");
        switch(step){
            case READ->{
                if(!framed(question,370))return;
                examine(map,c,false,false);
                var offer=new Offer(link.trust,c.morale,List.of(scene.options()));
                if(!second()){
                    offers[who]=offer;
                    recorded[who]=new ReadingPair(Roadfolk.ALL[who].name(),title,question,scene.aside(),new ReadingChoice[2]);
                    if(FULL)shoot("");
                }else{
                    var first=recorded[who];
                    check(first.title().equals(title)&&first.speech().equals(question)&&first.aside().equals(scene.aside())&&
                        offers[who].equals(offer),"different starting conditions for "+who+" "+offer+" vs "+offers[who]);
                }
                key(map,GLFW_KEY_RIGHT);go(Step.NEIGHBOUR);
            }
            case NEIGHBOUR->{
                int next=(who+1)%N;
                sheet(map,next,false);
                boolean report=c.tales.narrated(c,next)||c.stories.silent(next);
                speaking(report?"":c.tales.scene(c,next).speech(),0);
                key(map,GLFW_KEY_LEFT);go(Step.BACK);
            }
            case BACK->{
                var back=sheet(map,who,false);
                check(text(back.rows,title)!=null&&link.revision==revision,"left key");
                if(second())back.control("步行相见").click(map);
                resize(mc,640,480,2);go(second()?Step.STREET:Step.SMALL);
            }
            case SMALL->{
                check(c.tales.waiting()==who&&link.revision==revision&&question.equals(scene.speech())&&
                      title.equals(scene.title())&&(!second()||met!=null)&&
                      offers[who].equals(new Offer(link.trust,c.morale,List.of(scene.options()))),
                      "wrong question after navigation");
                if(!speaking(question,310))return;
                var page=examine(map,c,true,false);
                shoot(second()?"-serif":"-small");
                target=page.choice;
                if(page.expand!=null)hover(Step.HINT,page.expand,page.detail);
                else hover(Step.CLICK,target,"");
            }
            case HINT->{
                tooltip(map,hover);
                hover(Step.CLICK,target,"");
            }
            case CLICK->{
                var reply=scene.options()[second()?1:0];
                check(reply.code()==answer()&&reply.available()&&link.revision==revision,"stale choice");
                caption=reply.label();cost=reply.hint();
                if(read(map,"tip")!=null)tooltip(map,reply.label()+reply.hint());
                else check(text(drawing.ink,reply.hint())!=null,"missing inline hint "+reply.hint());
                trace("COMPANY_CLICK id="+who+" size="+map.width+"x"+map.height+" choice="+reply.label()+" box="+target);
                target.click(map);clicks++;go(Step.REPLY);
            }
            case REPLY->{
                if(link.revision==revision)return;
                check(link.revision==revision+1&&link.aftermath!=null&&link.aftermath.choice==answer()
                    &&!scene.speech().equals(question)&&!scene.speech().isBlank()&&c.tales.waiting()<0&&
                    c.stories.stage(who)==0,"answer not applied or changed the personal story");
                if(!speaking(scene.speech(),310))return;
                var page=examine(map,c,true,true);
                shoot(second()?"-serif-after":"-small-after");
                if(page.expand!=null){hover(Step.NOTE,page.expand,page.detail);return;}
                enlarge(mc,map);
            }
            case NOTE->{
                tooltip(map,hover);
                enlarge(mc,map);
            }
            case FINAL->{
                if(!framed(scene.speech(),590))return;
                examine(map,c,false,true);
                var diary=Aftermath.journal(c,who);
                check(diary!=null&&diary.title().equals(title),"journal issue "+who);
                recorded[who].choices()[second()?1:0]=new ReadingChoice(caption,cost,scene.speech(),diary.note());
                if(FULL)shoot(second()?"-other":"-after");
                sheet(map,who,false).control("人物线").click(map);go(Step.STORY);
            }
            case STORY->{
                var story=sheet(map,who,true);
                speaking(c.stories.page(c,who).speech(),0);
                story.control("交谈").click(map);go(Step.RETURN);
            }
            case RETURN->{
                var back=sheet(map,who,false);
                var branch=recorded[who].choices()[second()?1:0];
                check(text(back.rows,Roadfolk.ALL[who].name()+"的同行记")!=null&&
                    link.revision==revision+1&&scene.speech().equals(branch.reply())&&
                    c.stories.stage(who)==0&&speaking(branch.reply(),0),"reply lost after opening story");
                returns++;
                key(map,GLFW_KEY_P);
                run++;
                if(run==N*2)SurveyTowns.drive(mc,p->arrange(p,2*N));
                go(run==N*2?Step.RESTORE:Step.STAGE);
            }
            default->throw new AssertionError("unexpected step "+step);
        }
    }
    static void tick(Minecraft mc){
        try{
            check(fault==null,fault);
            check(++time<5200&&++age<480,"timeout "+mc.screen);
            run(mc);
        }catch(AssertionError|RuntimeException ex){
            errors++;trace("COMPANY_ERROR step="+step+" run="+run+" age="+age+" "+ex);
            if(recording&&mc.screen instanceof CampaignScreen)shoot("-stall-"+run);
            finish(mc);
        }
    }
}
