package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.client.VisagePaint.*;

/** A disposable, paused campaign. Ranks, days and locations are staged.
 * Invitations go through the actual choice token and the P page is painted
 * before we check the text and the local 3D actor. The final return starts
 * with the signed four-chapter manuscript replay instead of a hand-set flag. */
final class SurveyGrowth {
    private static final String[] TAG={"invite","senior","command","general","crown","home"};
    private static int checked,replies;
    private static void select(Campaign c,int k,int code){
        var link=c.tales.links[k];int old=link.revision;
        c.command("talk",k,Tales.token(link,code));
        check(link.revision>old,"unavailable response "+k+" "+code+" "+c.message);
    }
    private static void begin(Campaign c,int k){
        if(c.tales.companion>=0)select(c,c.tales.companion,Tales.PART);
        c.gold=3500;c.cargo[0]=32;c.career.rank=0;c.career.realm=Dominion.FREE;
        var who=Roadfolk.ALL[k];
        c.cargo[who.good()]+=who.amount();
        travel(c,who.home());select(c,k,Tales.VILLAGE);
        travel(c,who.refuge());select(c,k,Tales.PROOF);select(c,k,Tales.PUBLIC);
        check(c.tales.links[k].outcome==Tales.PUBLIC&&c.tales.companion<0,"no verdict "+k);
    }
    private static void prepare(Campaign c,int k,int phase){
        if(phase==0){
            begin(c,k);
            String today=c.tales.scene(c,k).speech();
            check(!today.isBlank()&&!today.contains(SurveyVoices.growth(k,0))&&
                c.chronicle.pages.get(0).detail.equals(today),"verdict replaced by invitation "+k);
            c.time+=Campaign.PER_DAY;return;
        }
        if(phase==2)select(c,k,Tales.INVITE);
        c.time+=phase==5?7*240:240;
        c.career.rank=switch(phase){case 2->3;case 1,3->5;default->7;};
        c.career.realm=phase>=4?Dominion.CROWN:c.sites.get(Roadfolk.ALL[k].refuge()).faction;
        if(phase!=5)c.career.rankDay=c.day();
        if(phase==5)travel(c,Roadfolk.ALL[k].home());
    }
    private static void visible(View v,int id,String phrase,int choice){
        var scene=v.c.tales.scene(v.c,id);
        check(tab(v.map,"PEOPLE")&&number(v.people,"id")==id&&v.c.tales.present(v.c,id)
            &&!v.c.tales.narrated(v.c,id)&&!scene.title().isBlank(),"not speaking to "+id);
        v.require(scene.title());
        check(java.util.Arrays.stream(scene.options()).anyMatch(r->r.code()==choice),
            "wrong conversation controls "+id+"/"+choice);
        StringBuilder visible=new StringBuilder();
        for(var row:v.ink)visible.append(row.text());
        check(scene.speech().endsWith(phrase)&&visible.toString().contains("“"+scene.speech()+"”"),
            "wrong or clipped conversation "+id+" expected "+phrase+" got "+visible);
    }
    /** Inspect the cue, every scheduled syllable, and the pose that was
     * actually passed to VisageLook before that frame's preview was released. */
    private static int expression(View v,int id,String expected,int motion,boolean sober){
        String actor="ConversationPortrait";
        String said=(String)read(actor,"sentence");
        check(number(actor,"lastFace")==24+id&&read(actor,"delivery").toString().equals(expected)&&
            (boolean)read(actor,"serious")==sober&&number(actor,"gesture")==motion,
            "direction "+id+" "+read(actor,"delivery")+" expected "+expected);
        boolean mute=expected.equals("SILENT");
        check(mute?said.isBlank():said.equals(v.c.tales.scene(v.c,id).speech()),"speaker mismatch "+expected);
        int shown=number(actor,"renderedMouth"),rest=number(actor,"tone");
        int low=number("VisagePaint","LOW_VOWEL"),blink=number("VisagePaint","QUIET_BLINK");
        if(!sober){
            check(rest==REST&&shown!=CONCERN&&shown!=SOFT_REPLY&&shown!=low&&shown!=blink,"old grief "+expected);
            return shown;
        }
        check(rest==CONCERN&&(shown==rest||shown==blink||shown==SOFT_REPLY||shown==low),
            "unexpected teeth or smile "+expected+"/"+shown);
        long start=(long)read(actor,"began"),end=(long)read(actor,"until");
        if(mute){
            check(start==end&&(shown==rest||shown==blink),"silence was voiced");
            return shown;
        }
        int[] frames=(int[])read(actor,"accent");
        int length=(int)((end-start)/50)-4,pauses=0,spoken=0;
        check(length>0&&length<=frames.length,"voice clock "+length);
        for(int i=0;i<length;i++){
            if(frames[i]==rest)pauses++;
            else{
                check(frames[i]==low||frames[i]==SOFT_REPLY,"wrong syllable "+i+" in "+expected);
                spoken++;
            }
        }
        check(spoken>0&&pauses>0,"no pause or no vowel "+expected);
        return shown;
    }
    private static void view(int k,int p){
        String tag=TAG[p]+"-"+k;
        change(tag,c->prepare(c,k,p));
        act("address "+tag,v->v.map.showPage(12+k));
        act("quote "+tag,v->{
            String phrase=SurveyVoices.growth(k,p);
            check(v.c.tales.with(k)==(p>=2)&&v.c.tales.links[k].outcome==Tales.PUBLIC,"wrong growth beat "+tag);
            visible(v,k,phrase,p<2?Tales.INVITE:Tales.PART);
            var model=(Soldier)read("ConversationActor","current");
            check(model!=null&&!model.isAddedToWorld()&&model.getId()<0&&model.face()==24+k,
                "wrong portrait "+tag);
            expression(v,k,p==4?"PUBLIC_MEMORY":"TALK",Motion.GREET,false);
            checked++;
            photo(tag);
            Survey.trace("GROWTH_READ "+tag+" day="+v.c.day()+" name="+Roadfolk.ALL[k].name()+" words="+phrase);
        });
    }
    private static void priorDecision(int code, int id){
        loadReturn(code);
        change("prior decision "+code,c->{
            travel(c,10);
            c.time+=8*Campaign.PER_DAY;
            c.career.rankDay=c.day();c.career.rank=7;c.career.realm=Dominion.CROWN;
            c.cargo[0]=32;
            if(c.company.injured(c)>0)c.command("treat",0,0);
            check(c.tales.with(id)&&c.company.injured(c)==0,"wrong companion "+code);
            check(code==33?c.stories.choice(0,3)==3&&!c.stories.failed(0,3):
                c.tales.links[id].outcome==Tales.SELL&&!c.stories.refunded(id),"wrong past "+code);
        });
        act("old choice "+code,v->v.map.showPage(12+id));
        waitFor("old friend "+code,v->{
            visible(v,id,SurveyVoices.prior(code),Tales.PART);
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&actor.face()==24+id,"wrong friend "+code);
            int mouth=expression(v,id,code==33?"WITNESS":"REGRET",Motion.CALM,true);
            if(mouth==CONCERN||mouth==number("VisagePaint","QUIET_BLINK"))return false;
            photo("decision-"+code);replies++;return true;
        });
        waitFor("held pause "+code,v->{
            if(expression(v,id,code==33?"WITNESS":"REGRET",Motion.CALM,true)!=CONCERN)return false;
            photo("decision-"+code+"-pause");return true;
        });
        loadReturn(-1);
    }
    private static void history(){
        loadReturn(42);
        change("after coronation",c->{
            travel(c,10);
            c.time+=240;c.career.rankDay=c.day();c.career.rank=7;c.career.realm=Dominion.CROWN;
        });
        act("the fourth chapter",v->v.map.showPage(12));
        act("care before ceremony",v->{
            String hurt=SurveyVoices.hurt();
            check(v.c.company.injured(v.c)==1&&v.c.tales.scene(v.c,0).speech().equals(hurt),"wound ignored");
            visible(v,0,hurt,Tales.PART);
            expression(v,0,"CARE",Motion.COMFORT,true);
            photo("wounded");replies++;
        });
        change("physician",c->{
            int money=c.gold;
            c.command("treat",0,0);
            check(c.gold==money-9&&c.company.injured(c)==0,"healing blocked "+c.message);
        });
        act("the first week",v->{
            visible(v,0,SurveyVoices.growth(0,4),Tales.PART);
            check(v.c.tales.scene(v.c,0).speech().equals(SurveyVoices.growth(0,4)),"coronation "+v.c.tales.scene(v.c,0).speech());
            expression(v,0,"PUBLIC_MEMORY",Motion.GREET,false);
            photo("crowned");replies++;});
        int[] food={0};
        change("empty packs",c->{food[0]=c.cargo[0];c.cargo[0]=0;});
        act("hunger takes precedence",v->{
            check(v.c.foodDays()<2&&!v.c.tales.scene(v.c,0).speech().equals(SurveyVoices.growth(0,4)),
                "greeting ignored empty packs");
            visible(v,0,v.c.tales.scene(v.c,0).speech(),Tales.PART);
            expression(v,0,"CARE",Motion.COMFORT,true);
            photo("hungry");
        });
        change("eighth day",c->{c.cargo[0]=food[0];c.time+=7*240;});
        act("fresh news",v->{
            String recent=v.c.stories.recent(0);
            check(!recent.isEmpty()&&v.c.tales.scene(v.c,0).speech().equals(recent)&&v.c.stories.stage(0)==4,
                "chapter did not return "+recent);
            visible(v,0,recent,Tales.PART);
            expression(v,0,"TALK",Motion.GREET,false);
            photo("eighth");replies++;
        });
        change("return home",c->travel(c,0));
        act("home after crown",v->{
            check(v.c.tales.scene(v.c,0).speech().equals(SurveyVoices.growth(0,5)),"hometown");
            visible(v,0,SurveyVoices.growth(0,5),Tales.PART);
            photo("reunion");replies++;
        });
        loadReturn(-1);
    }
    private static void plan(){
        checked=replies=0;
        size(false,false);
        for(int i=0;i<8;i++){
            if(i==4)size(false,true);
            for(int stage=0;stage<TAG.length;stage++)view(i,stage);
        }
        size(false,false);
        history();
        priorDecision(33,0);
        priorDecision(422,4);
        loadReturn(342);
        act("visit the smith",v->v.map.showPage(15));
        act("silent smith",v->{
            check(tab(v.map,"PEOPLE")&&number(v.people,"id")==3&&v.c.stories.silent(3),"wrong silent role");
            expression(v,3,"SILENT",Motion.CALM,true);
            var actor=(Soldier)read("ConversationActor","current");
            check(actor!=null&&actor.face()==27&&actor.gesture()==Motion.CALM,"greeting after silence");
            photo("silent");
        });
        loadReturn(-1);
    }
    static void tick(Minecraft mc){
        run(mc,"growth",SurveyGrowth::plan,()->"portraits="+checked+" notices="+replies);
    }
}
