package cn.blockcrown;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.WarCouncil;
import net.minecraft.client.Minecraft;
import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.Survey.trace;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** The same disposable-world guard, measured Minecraft glyphs and real click queue as P.
 * Start on the second week. Only advance time in a paused world. No direct council commands. */
final class SurveyCouncil {
    private static final int NEAR=100,FAR=112;
    private static int reads,locks,wheels,regions,arrival,receipt;
    private static Campaign old;
    private static int field(View v,String key){return number(v.council,key);}
    private static boolean narrow(View v){return (boolean)read(v.council,"narrow");}
    private static boolean mode(View v,String key){return read(v.council,"view").toString().equals(key);}
    private static void section(View v,int tab){
        check(tab(v.map,"REALM")&&number(v.court,"landPage")==3&&field(v,"section")==tab,"wrong section "+tab);
        for(var label:Council.TABS)v.button(label);
    }
    private static int selected(View v){
        Object id=read(v.council,"selected");
        return id==null?-1:(int)id;
    }
    private static Council.Sheet page(View v){
        var sheet=Council.page(v.c,selected(v));
        check(sheet!=null,"missing page "+selected(v));return sheet;
    }
    private static boolean listed(Campaign c,int id){
        return Council.entries(c,0).stream().anyMatch(e->e.id()==id);
    }
    private static String actLabel(Council.Sheet page){
        long n=Arrays.stream(page.options()).filter(Stories.Option::available).count();
        return n==0?"查看条件":"可选 "+n+" 项";
    }
    private static void wheel(View v,int delta){
        var p=v.panel;
        check(v.map.mouseScrolled(p.x()+p.w()/2,p.y()+55,delta),"wheel not handled");wheels++;
    }
    private static void letter(String photo){text(-1,photo);}
    private static void text(int choice,String photo){
        int[] next={0};
        StringBuilder visible=new StringBuilder();
        waitFor("read "+choice+" "+photo,v->{
            check(mode(v,choice<0?"LETTER":"CHECK"),"wrong reader");
            var sheet=page(v);
            int leaf=field(v,"leaf"),total=field(v,"leaves");
            if(next[0]==0&&leaf>0){v.click("上页");return false;}
            check(leaf==next[0]&&leaf<total,"bad leaf "+leaf+"/"+total);
            if(leaf==0&&photo!=null)photo(photo);
            int a=narrow(v)?field(v,"x"):field(v,"split")+8;
            int top=field(v,"top"),start=top+(v.panel.h()<201?22:29);
            int end=field(v,"end")-(v.panel.h()<201?15:18);
            int speaker=choice<0?sheet.speaker():-1;
            if(speaker>=0){
                v.require(Stories.name(speaker));
                var actor=(Soldier)read("ConversationActor","current");
                check(actor!=null&&actor.getId()<0&&actor.face()==(speaker<8?24+speaker:speaker)&&
                      v.mc.level.getEntity(actor.getId())==null,"wrong council portrait "+speaker);
            }
            for(var row:v.ink){
                var b=row.box();
                if(b.x()<a||b.y()<top||b.y()>=end)continue;
                if(b.y()<start){if(leaf==0&&row.text().equals(sheet.title()))visible.append(row.text());continue;}
                if(speaker>=0&&row.text().equals(Stories.name(speaker)))continue;
                for(var button:v.buttons)check(!b.overlaps(button),"ink under control "+row);
                visible.append(row.text());
            }
            if(choice>=0){
                v.button("返回选项");
                if(sheet.options()[choice].available()&&leaf==total-1)v.button("确认执行");
                else check(v.find("确认执行")==null,"premature seal");
            }else{
                if(narrow(v))v.button("目录");
                if(sheet.place()>=0){v.button("定位");if(sheet.place()!=v.c.here)v.button("前往");}
                if(sheet.options().length>0)v.button(actLabel(sheet));
            }
            if(++next[0]<total){v.click("下页");return false;}
            // BookRows may pad the four-space gutter to the current font.
            // Preserve all digits, punctuation, labels and conversational spaces.
            String words=visible.toString().replaceAll(" {5,}","    ");
            for(var expected:List.of(sheet.title(),sheet.subtitle()))
                check(words.contains(expected.replace("\n","")),"missing "+expected+" in "+words);
            if(choice<0){
                for(var expected:sheet.lines())check(words.contains(expected.replace("\n","")),"cut line "+expected+" in "+words);
            }else{
                var offer=sheet.options()[choice];
                for(var expected:List.of(offer.label(),offer.hint(),offer.blocked()))
                    check(words.contains(expected.replace("\n","")),"cut offer "+expected+" in "+words);
                if(!offer.available())locks++;
            }
            reads++;
            trace("COUNCIL_READ id="+selected(v)+" choice="+choice+" pages="+total+
                  " size="+v.map.width+"x"+v.map.height+" serif="+serif()+" text="+words);
            return true;
        });
    }
    private static void actions(){act("open choices",v->v.click(actLabel(page(v))));}
    private static void review(int i,String screen){
        waitFor("choose "+i,v->{
            check(mode(v,"ACTIONS"),"not turning choices");
            var o=page(v).options()[i];
            if(v.find(o.label())==null&&field(v,"choicePage")+1<field(v,"choicePages")){
                int n=field(v,"choicePage");wheel(v,-1);
                check(field(v,"choicePage")==n+1,"action page did not move");
                return false;
            }
            v.option(o.label()).hit(v.map);return true;
        });
        text(i,screen);
    }
    private static void fronts(Campaign c){
        travel(c,9);
        c.time+=7*240;c.fronts.week(c);
        check(listed(c,NEAR)&&!listed(c,FAR)&&Council.attention(c),"wrong opening reports");
        var o=Council.page(c,NEAR).options();
        check(o.length==4&&o[2].available()&&!o[3].available(),"wrong opening choices");
        arrival=c.day()+(c.war.adjacent(c,c.sites.get(c.here).faction,7)?2:5);
    }
    private static void changes(){
        size(true,false);
        change("second week",SurveyCouncil::fronts);
        act("U",v->press(v.map,GLFW_KEY_U));
        act("prioritize nearby decision",v->{section(v,0);check(selected(v)==NEAR,"not actionable first");});
        letter("front-small");
        actions();
        act("three rows and a fourth",v->{
            check(field(v,"choicePages")>1,"small page did not split");
            photo("actions-small");wheel(v,-1);
        });
        act("old offer page",v->{check(field(v,"choicePage")==1,"wheel skipped a page");v.click("上页");});
        review(0,null);
        change("leave with a seal pending",c->travel(c,0));
        act("expired conditions",v->{
            v.require("已变更");check(v.find("确认执行")==null,"stale choice active");
            v.click("返回选项");
        });
        review(0,"place-small");
        act("back to offers",v->v.click("返回选项"));
        act("back to report",v->v.click("返回详情"));
        letter(null);
        change("back at the station",c->travel(c,9));
        actions();
        review(3,"rank-small");
        act("cancel rank lock",v->v.click("返回选项"));
        act("return to old leaf",v->v.click("返回详情"));
        size(false,false);letter("front");
        actions();review(2,"seal");
        act("switch before signing",v->{
            old=v.c;var stale=v.button("确认执行");v.click("消息");stale.hit(v.map);
        });
        act("old click ignored",v->{
            section(v,5);check(v.c==old&&!listed(v.c,FAR),"stale order sent");
            check(Council.entries(v.c,5).stream().noneMatch(e->e.faction()==7),"news leaked");
        });
        change("eve of news",c->c.time+=(arrival-1-c.day())*240);
        act("dispatch in transit",v->{
            check(v.c.day()==arrival-1&&!listed(v.c,FAR)&&
                  Council.entries(v.c,5).stream().noneMatch(e->e.faction()==7),"early dispatch");
        });
        change("dispatch arrives",c->c.time+=240);
        act("dispatch visible",v->{
            section(v,5);
            check(v.c.day()==arrival&&listed(v.c,FAR),"missing dispatch");
            var mail=Council.entries(v.c,5).stream().filter(e->e.faction()==7).findFirst().orElse(null);
            check(mail!=null&&mail.title().equals(Council.page(v.c,FAR).title()),"wrong dispatch");
            receipt=mail.id();v.click(mail.title());
        });
        act("read correct dispatch",v->check(receipt==selected(v),"wrong mail"));
        letter("dispatch");
        act("U again",v->press(v.map,GLFW_KEY_U));
        act("right seal",v->check(selected(v)==NEAR,"wrong front to sign"));
        actions();
        act("all four choices",v->{check(field(v,"choicePages")==1,"unexpected large paging");photo("actions");});
        review(2,null);
        act("one double click",v->{old=v.c;var seal=v.button("确认执行");seal.hit(v.map);seal.hit(v.map);});
        waitFor("server receipt",v->{
            if(v.c==old)return false;
            check(v.c.gold==old.gold+WarCouncil.S/2&&v.c.compact.profit==old.compact.profit+1,"wrong amount");
            check(!listed(v.c,NEAR)&&mode(v,"CLOSED")&&v.find("确认执行")==null,"receipt still signable");
            trace("COUNCIL_RECEIPT gold="+old.gold+"->"+v.c.gold+" report="+receipt);
            v.click("返回目录");return true;
        });
    }
    private static void politics(){
        size(true,true);
        act("choose nations",v->v.click(Council.TABS[Council.POLICY]));
        waitFor("small nation index",v->{
            section(v,1);check(narrow(v),"need narrow register");
            if(mode(v,"LETTER")){v.click("目录");return false;}
            check(mode(v,"LIST")&&field(v,"indexPages")>1,"no index paging");
            if(field(v,"indexPage")!=0){v.click("<");return false;}
            photo("nations-small");wheel(v,-1);return true;
        });
        act("return to first leaf",v->{check(field(v,"indexPage")==1,"wheel did not page");v.click("<");});
        for(int i=0;i<Dominion.CROWN;i++){
            int side=i;
            waitFor("read nation "+side,v->{
                section(v,1);
                check(mode(v,"LIST"),"missing list");
                var nation=Council.entries(v.c,1).stream().filter(e->e.id()==200+side).findFirst().orElse(null);
                check(nation!=null&&nation.faction()==side,"nation unavailable "+side);
                if(v.find(nation.title())!=null){v.click(nation.title());return true;}
                check(field(v,"indexPage")+1<field(v,"indexPages"),"missing nation in index "+nation);
                v.click(">");return false;
            });
            act("verify nation "+side,v->{
                check(selected(v)==200+side&&page(v).faction()==side,"wrong crest");regions++;
            });
            letter(side==6?"policy-small":null);
            act("return to register",v->v.click("目录"));
        }
        act("return to K",v->v.click("领地"));
        act("overview link",v->v.click("诸国战况"));
        act("K nation",v->{
            check(number(v.court,"landPage")==2,"not on the K roster");
            v.click(v.c.country(0)+"辖 "+v.c.domain.lands(v.c,0)+" 处");
        });
        act("direct policy",v->{section(v,1);check(selected(v)==200,"K did not open statecraft");});
        size(430,305,true);letter("joint");
        size(false,false);letter("policy");
        act("return to old K page",v->v.click("领地"));
        act("K fourth tab",v->{
            check(number(v.court,"landPage")==2,"K lost prior page");v.click("天下");
        });
        act("open treaties",v->v.click("盟约"));
        act("treaty book",v->{section(v,3);photo("accord");v.click("领地");});
        size(true,false);
        act("J",v->press(v.map,GLFW_KEY_J));
        act("J direct entry",v->{
            check(tab(v.map,"SERVICE"),"not in military ledger");v.click("军旅故事");
        });
        act("service dispatch",v->{section(v,2);photo("service-small");v.click("军役");});
        act("J return",v->{
            check(tab(v.map,"SERVICE"),"service shortcut lost J");v.button("军旅故事");press(v.map,GLFW_KEY_J);
        });
    }
    private static void expiration(){
        size(384,288,false);
        change("ride to remote front",c->travel(c,44));
        act("U at a different station",v->press(v.map,GLFW_KEY_U));
        act("select remote action",v->{section(v,0);check(selected(v)==FAR,"wrong distant front");});
        letter("front-compact");
        actions();review(2,null);
        act("before deadline",v->{v.button("确认执行");old=v.c;});
        change("seven day deadline",c->{c.time+=(15-c.day())*240;c.fronts.expire(c);});
        act("expired offer",v->{
            check(!listed(v.c,FAR)&&mode(v,"CLOSED")&&v.find("确认执行")==null&&v.c.gold==old.gold,
                  "expired option remained live");
            v.require("事项已更新");photo("expired");v.click("返回目录");
        });
        act("close",v->{check(mode(v,"LIST"),"cannot leave closed item");v.click("×");});
        act("on chart",v->check(tab(v.map,"MAP")&&regions==Dominion.CROWN&&locks>=2&&wheels>=2,
                                "incomplete council route"));
    }
    private static void plan(){
        reads=locks=wheels=regions=arrival=receipt=0;old=null;
        changes();politics();expiration();
    }
    static void tick(Minecraft mc){
        SurveyChapters.run(mc,"council",SurveyCouncil::plan,()->"letters="+reads+" locked="+locks+
            " nations="+regions+" wheels="+wheels+" mail="+receipt+" arrival="+arrival);
    }
}
