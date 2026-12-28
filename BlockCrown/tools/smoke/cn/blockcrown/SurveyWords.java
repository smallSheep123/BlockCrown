package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.sim.WarCouncil.*;
import static org.lwjgl.glfw.GLFW.*;

/** Open the sealed report through U and compare the exact visible speech
 * against the authority packet. Rank changes only in this disposable world. */
final class SurveyWords {
    private static int reports,pages,quiet;
    private static String speech;
    private static boolean selected(View v,int id){
        return tab(v.map,"REALM")&&number(v.court,"landPage")==3&&
            Integer.valueOf(id).equals(read(v.council,"selected"))&&"LETTER".equals(read(v.council,"view").toString());
    }
    private static String text(View v){
        var seen=new StringBuilder();
        for(var row:v.ink)seen.append(row.text());
        return seen.toString();
    }
    private static void look(int rank,String image){
        act("hear council "+rank,v->{
            check(v.c.career.rank==rank&&selected(v,200),"report not retained");
            var sheet=Council.page(v.c,200);
            String said=sheet.lines()[0];
            String voice=(String)read(v.council,"voice");
            String current=(String)read("ConversationPortrait","sentence");
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&actor.face()==8&&actor.side()==0,"ruler sitting in for someone else");
            if(rank==1){
                check(voice.isEmpty()&&current.isEmpty()&&!said.contains("“"),"raw recruit overheard council");
            }else{
                check(!voice.isBlank()&&said.contains(voice)&&voice.equals(current)&&
                    said.startsWith(Dominion.LORDS[0]+"：“")&&!said.contains("{"),"wrong mouth "+current+" / "+said);
                if(v.map.width>=700)check(text(v).contains(said),"missing words "+said+" / "+text(v));
                speech=said;
            }
            Survey.trace("WORDS_REPORT rank="+rank+" leaves="+number(v.council,"leaves")+" portrait="+actor.face()+" first="+said);
            photo(image);reports++;
        });
    }
    private static int loyaltySeen,wearSeen;
    private static boolean returning;
    private static void inspectNumbers(){
        act("first page",v->{loyaltySeen=wearSeen=0;returning=false;});
        waitFor("look at individual rows",v->{
            int page=number(v.council,"leaf"),count=number(v.council,"leaves");
            if(returning){
                if(page==0)return true;
                v.click(v.find("上页")!=null?"上页":"<");return false;
            }
            for(var r:v.ink){
                String line=r.text().trim().replaceAll(" +"," ");
                if(line.equals("忠诚 "+v.c.war.nations[0].loyalty+" 点"))loyaltySeen++;
                if(line.equals("厌战 "+v.c.war.nations[0].wear+" 点"))wearSeen++;
            }
            if(page+1<count){v.click(v.find("下页")!=null?"下页":">");return false;}
            check(loyaltySeen==1&&wearSeen==1,"orphan or duplicate numbers "+loyaltySeen+"/"+wearSeen+" "+text(v));
            returning=true;
            return count==1;
        });
    }
    private static void plan(){
        reports=pages=quiet=0;speech="";
        size(false,false);
        change("a recruit at the village",c->{
            c.command("oath",0,0);
            var oath=Council.page(c,MusterRoll.OATH);
            for(var o:oath.options())if((o.packet()&31)==1&&o.available()){c.command("council",MusterRoll.OATH,o.packet());break;}
            check(c.here==0&&c.career.rank==1&&c.career.realm==0,"wrong oath");
            c.war.proposal(c,0,RAID,9,21);
            check(c.war.nations[0].raid==9,"raid must have a destination");
        });
        SurveyWrits.policy(200,null);
        look(1,"private");
        change("commission",c->{c.career.rank=3;c.career.rankDay=c.day();});
        look(3,"raid");inspectNumbers();
        size(true,true);
        look(3,"raid-small");inspectNumbers();
        waitFor("read all notes behind the folio",v->{
            int page=number(v.council,"leaf"),count=number(v.council,"leaves");
            check(count>1&&page==pages,"bad pagination "+page+"/"+count);
            String said=(String)read("ConversationPortrait","sentence");
            String voice=(String)read(v.council,"voice");
            check(said.equals(voice),"stale voice "+said+" / "+voice);
            if(said.isEmpty())quiet++;
            if(page==count-1){
                check(quiet>0&&said.isEmpty()&&!text(v).contains(speech),"voice played over figures");
                photo("quiet");
            }
            pages++;
            if(page==count-1)return true;
            v.click(v.find("下页")!=null?"下页":">");
            return false;
        });
        size(false,false);
        act("open mail",v->v.click("消息"));
        waitFor("choose the first muster",v->{
            var item=Council.entries(v.c,5).stream().filter(e->e.faction()==0&&e.title().equals("集结"))
                .findFirst().orElseThrow();
            if(selected(v,item.id()))return true;
            v.click(item.title());return false;
        });
        act("verify costs and timing",v->{
            int id=number(v.council,"selected");var sheet=Council.page(v.c,id);
            String line=sheet.lines()[0];
            check(line.contains("白桦驿")&&line.endsWith("天出发。")&&line.contains("粮")&&
                text(v).replace(" ","").contains(line.replace(" ","")),"missing reason "+line);
            photo("muster");
        });
        change("requesting peace after a week",c->{
            c.time+=7*Campaign.PER_DAY;c.war.nations[0].food=18;
            c.war.proposal(c,0,PEACE,-1,21);
        });
        act("read peace",v->v.click(v.c.country(0)+"想停战"));
        act("evidence of shortage",v->{
            check(text(v).contains("扫不出几袋"),"peace mail missing");
            photo("petition");v.click(Council.TABS[Council.POLICY]);
        });
        waitFor("council reopened",v->{
            if(selected(v,200))return true;
            v.click(v.c.country(0));return false;
        });
        look(3,"peace");
        act("close",v->v.click("×"));
    }
    static void tick(Minecraft mc){
        run(mc,"words",SurveyWords::plan,()->"reports="+reports+" pages="+pages+" quiet="+quiet);
    }
}
