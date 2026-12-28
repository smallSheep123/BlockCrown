package cn.blockcrown;

import cn.blockcrown.client.CampaignScreen;
import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Observe real chart glyphs in a disposable world. Only the field outcomes are staged. */
@Mod.EventBusSubscriber(modid=BlockCrown.ID,value=Dist.CLIENT)
public final class SurveyReports {
    private static final String LOSSES="本队阵亡 0 人，友军阵亡 2 人，驻军阵亡 8 人";
    private static boolean recording,hover;
    private static int rows,letters;
    private static Campaign before;
    private static Frame frame;
    private record Frame(CampaignScreen screen,Campaign c,boolean hover,boolean log,List<Ink> ink){}

    // SurveyChapters reads books. The chart and its log are separate views.
    private static final class Reader extends GuiGraphics {
        final List<Ink> ink=new ArrayList<>();
        Reader(GuiGraphics g){
            super(Minecraft.getInstance(),g.bufferSource());
            pose().last().pose().set(g.pose().last().pose());
            pose().last().normal().set(g.pose().last().normal());
        }
        @Override public int drawString(Font font,String s,int x,int y,int color,boolean shadow){
            if(s!=null&&!s.isBlank())ink.add(new Ink(s,new Box(x,y,font.width(s),font.lineHeight)));
            return super.drawString(font,s,x,y,color,shadow);
        }
        @Override public int drawString(Font font,Component s,int x,int y,int color,boolean shadow){
            if(!s.getString().isBlank())ink.add(new Ink(s.getString(),new Box(x,y,font.width(s),font.lineHeight)));
            return super.drawString(font,s,x,y,color,shadow);
        }
    }
    private static int row(CampaignScreen map){return map.height-number("CampaignScreen","FOOT")+5;}
    @SubscribeEvent public static void render(ScreenEvent.Render.Pre e){
        if(!recording||!"reports".equals(System.getProperty("blockcrown.survey"))||
           !(e.getScreen() instanceof CampaignScreen map)||(!tab(map,"MAP")&&!tab(map,"LOG")))return;
        Reader g=new Reader(e.getGuiGraphics());
        e.setCanceled(true);
        map.render(g,hover?map.width-32:-1,hover?row(map)+3:-1,e.getPartialTick());
        g.flush();
        frame=new Frame(map,(Campaign)read(map,"c"),hover,tab(map,"LOG"),g.ink);
    }
    private static boolean ready(View v,boolean log){
        return frame!=null&&frame.screen==v.map&&frame.c==v.c&&frame.hover==hover&&frame.log==log&&
            tab(v.map,log?"LOG":"MAP");
    }
    private static Ink printed(View v,String marker){
        int y=row(v.map);
        var found=frame.ink.stream().filter(t->t.box().y()==y&&t.text().contains(marker)).toList();
        check(found.size()==1,"footer marker "+marker+" "+found);
        var line=found.get(0);
        check(line.box().x()>0&&line.box().x()+line.box().w()<=v.map.width-7,"clipped footer "+line);
        for(var other:frame.ink)if(other!=line&&other.box().y()==y)
            check(!line.box().overlaps(other.box()),"footer overprint "+line+" "+other);
        rows++;
        Survey.trace("REPORTS_FOOT width="+v.map.width+" font="+serif()+" "+line);
        return line;
    }
    private static void enlist(Campaign c){
        check(c.battles==0&&c.career.realm<0,"not the opening roll");
        travel(c,0);
        c.command("oath",0,0);
        var item=Council.page(c,MusterRoll.OATH).options()[0];
        check(item.available(),"oath unavailable");
        c.command("council",MusterRoll.OATH,item.packet());
        check(c.career.rank==1&&c.career.realm==0,"not a recruit");
        travel(c,1);
        var chief=Dominion.lord(c,0);
        chief.x=c.x;chief.y=c.y;chief.readyAt=c.time+30;chief.path.clear();
        c.command("attach",0,0);
        check(c.career.attached==c.parties.indexOf(chief)&&c.career.support(c)>=4,"missing command");
    }
    private static void relief(Campaign c,boolean win){
        if(win)enlist(c);
        var ally=Dominion.lord(c,0);
        var foe=Dominion.lord(c,win?4:5);
        int support=ally.count;
        var keep=c.sites.get(1);
        check(c.here==1&&keep.guards()==(win?16:8)&&c.career.support(c)>=2,"unstaged watch");
        foe.camp=1;foe.count=24;foe.x=c.x;foe.y=c.y;foe.path.clear();
        c.command("relieve",1,0);
        check(c.defence()==1&&c.parties.get(c.encounter)==foe,"missing siege");
        int[] fallen=win?new int[]{3,4,1,0}:keep.watch.clone();
        c.finishBattle(win,new int[4],0,2,new Campaign.WallReport(fallen,28,5,true));
        check(ally.count==support-2&&c.count()==3&&keep.faction==(win?0:2),"settlement did not match losses");
        check(c.battleNotice()&&c.message.contains(LOSSES)&&c.roll.rollPending()==win,"bad report "+c.message);
        check(c.log.stream().filter(s->s.contains(LOSSES)).count()==(win?1:2),"duplicate battle report");
        check(c.chronicle.pages.stream().anyMatch(p->p.detail.startsWith(win?"击败":"战败")&&
            p.detail.contains("本队阵亡 0 人")&&p.detail.contains("友军阵亡 2 人，驻军阵亡 8 人")),"missing chronicle");
    }
    private static void footer(String image,boolean win,boolean narrow){
        waitFor(image,v->{
            if(!ready(v,false))return false;
            check(v.c.battleNotice(),"snapshot lost the report marker");
            Ink line=printed(v,win?Campaign.FIRST_CALL:"战败");
            if(narrow){
                check(v.map.width==320&&!line.text().contains("…")&&line.text().endsWith(Campaign.FIRST_CALL),
                    "cut call "+line);
            }else check(line.text().equals(v.c.message)&&line.text().contains(LOSSES),"incomplete report "+line);
            if(win)check(v.c.career.attached>=0&&v.c.roll.urgent()==MusterRoll.ROLL,"lost commander");
            else check(v.c.career.attached<0&&!line.text().contains(Campaign.FIRST_CALL),"repeated call");
            photo(image);return true;
        });
    }
    private static void plan(){
        rows=letters=0;frame=null;recording=true;hover=false;
        size(928,522,false);
        change("first relief",c->relief(c,true));
        act("center the town",v->press(v.map,GLFW_KEY_F));
        footer("win",true,false);
        size(true,false);
        footer("small",true,true);
        act("hover report",v->hover=true);
        waitFor("full report and march orders",v->{
            if(!ready(v,false))return false;
            var tip=(String[])read(v.map,"tip");
            var p=v.c.parties.get(v.c.career.attached);
            check(tip!=null&&tip.length>=3&&tip[0].equals(v.c.message)&&tip[1].contains(p.name)&&
                tip[1].contains(Strategy.plan(v.c,p)),"incomplete tooltip");
            photo("detail");hover=false;return true;
        });
        size(320,240,true);
        footer("small-book",true,true);
        size(false,false);
        change("march one clock tick",c->{
            int start=c.time;
            c.command("pause",0,0);
            check(!c.paused&&!c.battleNotice(),"report still pinned");
            for(int i=0;i<8&&c.time==start;i++)c.tick();
            if(!c.paused)c.command("pause",0,0);
            check(c.time>start&&!c.battleNotice()&&c.career.attached>=0,"march did not resume");
        });
        waitFor("ordinary formation restored",v->{
            if(!ready(v,false))return false;
            var p=v.c.parties.get(v.c.career.attached);
            check(printed(v,p.name).text().contains(Strategy.plan(v.c,p)),"missing orders");
            press(v.map,GLFW_KEY_J);return true;
        });
        act("open urgent record",v->{check(tab(v.map,"SERVICE"),"wrong service tab");v.click(SurveyCopy.text("CourtBook","军旅故事"));});
        act("read first call",v->{
            check(tab(v.map,"REALM")&&Integer.valueOf(MusterRoll.ROLL).equals(read(v.council,"selected")),"wrong petition");
            SurveyRoster.firstCall(v);
            photo("call");v.click(Council.page(v.c,MusterRoll.ROLL).options()[1].label());
        });
        act("confirm roll",v->{SurveyRoster.review(v,2);before=v.c;v.click(SurveyCopy.text("CouncilBook","确认执行"));});
        waitFor("single receipt",v->{
            if(v.c==before)return false;
            check(v.c.roll.rollDecision()==2&&!v.c.roll.rollPending()&&v.c.renown==before.renown+1&&
                v.c.career.merit==before.career.merit+2&&v.c.count()==before.count(),"false casualty");
            v.require(SurveyCopy.text(14340,"MusterRoll","声望 +1 点，军功 +2 点"));letters++;press(v.map,GLFW_KEY_K);return true;
        });
        size(928,522,false);
        change("second relief",c->relief(c,false));
        act("center the retreat",v->press(v.map,GLFW_KEY_F));
        footer("defeat",false,false);
        act("open log through footer",v->{
            int x=v.map.width-32,y=row(v.map)+3;
            check(v.map.mouseClicked(x,y,0),"unreachable report log");v.map.mouseReleased(x,y,0);
        });
        waitFor("read campaign log",v->{
            if(!ready(v,true))return false;
            var lines=new StringBuilder();
            for(var t:frame.ink)if(t.box().y()>40&&t.box().y()<row(v.map)-7)lines.append(t.text());
            check(lines.toString().replace(" ","").contains(v.c.message.replace(" ","")),"cut defeat in log");
            photo("ledger");letters++;recording=false;return true;
        });
    }
    static void tick(Minecraft mc){
        run(mc,"reports",SurveyReports::plan,()->{
            recording=false;frame=null;before=null;
            return "footers="+rows+" records="+letters;
        });
    }
}
