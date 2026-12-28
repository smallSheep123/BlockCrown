package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.MusterRoll.*;
import static org.lwjgl.glfw.GLFW.*;

/** One unbroken sequence in a disposable save. Every leave and recall goes
 * through the actual confirmation button, receipt and return to the roster. */
final class SurveyQuarters {
    private static Campaign previous;
    private static int letters,signs;
    private static String state(View v){return read(v.council,"view").toString();}
    private static String words(View v){
        var out=new StringBuilder();
        for(var line:v.ink)out.append(line.text());
        return out.toString();
    }
    private static void group(){
        act("U",v->press(v.map,GLFW_KEY_U));
        act("service register",v->v.click(Council.TABS[2]));
    }
    private static void open(int id,String title){
        waitFor("find "+title,v->{
            if(Integer.valueOf(id).equals(read(v.council,"selected"))&&state(v).equals("LETTER"))return true;
            for(var row:v.ink)if(row.text().equals(title)&&row.box().x()<v.map.width/2)
                for(var button:v.buttons)if(button.contains(row.box())){button.hit(v.map);return false;}
            if(v.find(SurveyCopy.text("CouncilBook","下页"))!=null){v.click(SurveyCopy.text("CouncilBook","下页"));return false;}
            throw new AssertionError("unlisted "+id+" "+words(v));
        });
    }
    private static void commit(int page,String name,int action,String tag){
        Stories.Option[] expected={null};
        act("choose "+name,v->{
            check(number(v.council,"selected")==page,"selected another person");
            var options=java.util.Arrays.stream(Council.page(v.c,page).options())
                .filter(o->(o.packet()&31)==action).toList();
            check(options.size()==1&&options.get(0).label().equals(name)&&options.get(0).available(),"missing action "+name);
            expected[0]=options.get(0);
            if(v.find(name)!=null){v.option(name).hit(v.map);return;}
            for(var line:v.ink)if(line.text().startsWith(SurveyCopy.text("CouncilBook","答复 "))){v.click(line.text());return;}
            v.click(SurveyCopy.text("CouncilBook","去留"));
        });
        waitFor("confirmation "+name,v->{
            if(state(v).equals("ACTIONS")){v.option(name).hit(v.map);return false;}
            if(!state(v).equals("CHECK"))return false;
            var choice=(Stories.Option)read(v.council,"review");
            check(number(v.council,"selected")==page&&expected[0].equals(choice)&&choice.available()&&(choice.packet()&31)==action,"unavailable "+name);
            if(v.find(SurveyCopy.text("CouncilBook","下页"))!=null){v.click(SurveyCopy.text("CouncilBook","下页"));return false;}
            if(!tag.isEmpty())photo(tag+"-terms");previous=v.c;v.click(SurveyCopy.text("CouncilBook","确认执行"));signs++;return true;
        });
    }
    private static void mate(int id,int action,String name,int beat,String tag){
        open(350+id,ComradeLook.name(id));
        act("stats "+tag,v->{
            if(action==1){
                var m=v.c.roster.get(v.c,id+1);
                check(m!=null&&m.member==id&&number(v.council,"selected")==350+id,"wrong record "+id);
                String record=words(v).replace(" ","");
                boolean kit=m.issued(v.c);
                String origin="第"+m.joined+"日"+(m.origin>=0?"在"+v.c.sites.get(m.origin).name+"入队":"入队（"+m.sourceLabel()+"）");
                int armour=TroopKit.armour(m.role,kit)+Discipline.armour(Discipline.stored(m));
                check(m.joined>0&&record.contains(origin)&&record.contains("兵种"+Campaign.UNITS[m.role])
                    &&record.contains("生命"+TroopKit.health(m.role,kit,m.fights)+"点")&&record.contains("护甲"+armour+"点"),
                    "missing soldier record "+words(v));
            }
            if(id==0&&action==1)photo(tag+"-record");
        });
        commit(350+id,SurveyCopy.text("Cohort",name),action,action==1?tag:"");
        waitFor("signature "+tag,v->{
            if(previous==v.c||read(v.council,"receipt")==null)return false;
            check(state(v).equals("CLOSED"),"open behind receipt");
            var answer=(Council.Sheet)read(v.council,"receipt");
            String line=answer.lines()[0];
            var recorded=v.c.chronicle.pages.get(0);
            String expected=SurveyVoices.move(id,beat);
            check(recorded.answerRole==Chronicle.WITNESS&&line.equals(recorded.answer)
                &&line.equals(ComradeLook.name(id)+"：“"+expected+"”")&&
                  words(v).contains(line),"signed line "+line+" vs "+words(v));
            check(number(v.council,"comrade")==id,"wrong actor "+id);
            String speech=(String)read("ConversationPortrait","sentence");
            check(expected.equals(speech),"actor speech "+speech+" expected "+expected);
            check(v.c.roll.status(id)==(action==1?Cohort.HOME:Cohort.READY),"bad seat");
            Survey.trace("QUARTERS_RECEIPT "+tag+" line="+line+" count="+v.c.count()+" pay="+v.c.wages());
            photo(tag);letters++;v.click(SurveyCopy.text("CouncilBook","返回目录"));return true;
        });
    }
    private static void plan(){
        signs=letters=0;
        size(false,false);
        change("free company",c->{
            check(c.here==0&&c.count()==3,"wrong start");
            var page=Council.page(c,INTRO);
            for(var o:page.options())if((o.packet()&31)==2){c.command("council",INTRO,o.packet());break;}
        });
        group();
        mate(0,1,"准许返乡",0,"cook-leave");
        mate(0,4,"召回",2,"cook-back");
        mate(0,1,"永久返乡",1,"cook-home");
        mate(1,1,"准许返乡",0,"lance-leave");
        mate(1,4,"召回",2,"lance-back");
        mate(2,1,"准许返乡",0,"scribe-leave");
        mate(2,4,"召回",2,"scribe-back");
        act("leave",v->v.click("×"));
        change("a dispossessed monarch applying in person",c->{
            check(c.roll.status(0)==Cohort.HOME&&c.count()==2,"roster");
            c.career.rank=5;c.career.realm=Dominion.FREE;c.command("oath",0,0);
        });
        group();open(OATH,SurveyCopy.text("MusterRoll","旧王投军"));
        act("name",v->{
            var p=Council.page(v.c,OATH);
            check(p.options().length==2&&p.lines().length==2&&p.lines()[1].equals(
                SurveyCopy.text("MusterRoll","募兵官：“这册子上从来没写过国王。写哪一栏，我还得去问。”"))
                &&words(v).contains(p.lines()[0]+p.lines()[1])&&java.util.Arrays.stream(p.options()).noneMatch(o->(o.packet()&31)==2)&&
                 !words(v).contains("逃兵"),"king asked to impersonate a deserter "+words(v));
            photo("old-king");
        });
        commit(OATH,SurveyCopy.text("MusterRoll","写名字就行"),1,"oath");
        waitFor("king's answer",v->{
            if(previous==v.c||!state(v).equals("LETTER"))return false;
            check(v.c.career.rank==5&&v.c.career.realm==0&&v.c.count()==2&&v.c.renown==1&&
                !v.c.roll.falseName()&&words(v).contains(SurveyCopy.text("MusterRoll",
                    "\n募兵官：“吴大槐那一灶归您管。他探路去了，开饭才回来。”").strip()),"wrong enlistment "+words(v));
            photo("soldier");v.click("×");return true;
        });
        change("sealed camp",c->{check(c.career.rank==5&&c.roll.valid(c),"invalid rolls");});
        act("rolls match",v->check(v.c.roster.valid(v.c)&&v.c.roll.status(0)==Cohort.HOME&&
            v.c.career.rank==5&&v.c.count()==2&&v.c.gold==200&&letters==7&&signs==8,"lost records"));
    }
    static void tick(Minecraft mc){
        run(mc,"quarters",SurveyQuarters::plan,()->"letters="+letters+" signs="+signs);
    }
}
