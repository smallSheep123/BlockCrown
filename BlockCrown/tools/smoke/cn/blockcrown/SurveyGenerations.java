package cn.blockcrown;

import cn.blockcrown.sim.GenerationStage;
import cn.blockcrown.sim.KinPortrait;
import cn.blockcrown.sim.Council;
import static cn.blockcrown.SurveyFaces.read;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyTable.*;
import static cn.blockcrown.sim.FamilyPages.*;

/** Both children keep their register slots as the book order and names change. */
final class SurveyGenerations {
    private static void plan(){
        reset();
        size(false,false);stage(Save.OPEN,GenerationStage::born);
        show(GROWTH,"first");reply(GROWTH,7,"named");
        size(true,true);stage(Save.NEXT,GenerationStage::second);
        show(YOUNGER,"second");reply(YOUNGER,8,"sister");
        size(true,false);stage(Save.NEXT,c->GenerationStage.at(c,0,9));
        show(758,"nine-small");reply(758,10,"tuition");
        size(false,true);stage(Save.NEXT,c->GenerationStage.at(c,0,12));
        show(GROWTH,"quiet");
        act("meet",v->v.click(childTab(764)));
        act("open up",v->v.click(cn.blockcrown.sim.FamilyTalk.label(4)));
        act("hear the parent",v->{
            check(number(v.council,"question")==4&&number(v.council,"selected")==764,"wrong worry");
            photo("twelve");
        });
        reply(764,12,"confession");
        stage(Save.NEXT,c->GenerationStage.at(c,0,14));
        show(760,"parting");reply(760,15,"farewell");
        stage(Save.NEXT,c->{GenerationStage.days(c,28);GenerationStage.letter(c);});
        show(760,"letter");
        size(false,false);stage(Save.NEXT,c->GenerationStage.at(c,0,16));
        show(762,"sixteen");reply(762,18,"capital");
        stage(Save.NEXT,c->GenerationStage.days(c,1));show(762,"independent");reply(762,25,"at-town");
        stage(Save.NEXT,c->GenerationStage.days(c,6));show(762,"working");reply(762,21,"visit");
        size(true,true);stage(Save.NEXT,GenerationStage::ready);
        show(SEAL,"seal-small");reply(SEAL,1,"authority");
        size(false,false);stage(Save.NEXT,GenerationStage::authority);
        show(SEAL,"deputy");reply(SEAL,7,"returned");
        stage(Save.NEXT,c->GenerationStage.at(c,1,16));
        show(763,"homegrown");reply(763,24,"self-funded");
        stage(Save.NEXT,c->GenerationStage.days(c,168));
        show(SEAL,"two-heirs");
        waitFor("turn to younger candidate",v->{
            var meeting=Council.page(v.c,SEAL);
            check(java.util.Arrays.stream(meeting.lines()).filter(s->KinPortrait.speaking(v.c,SEAL,s)>=0).count()==2,
                "expected two candidates");
            var q=read(v.council,"reading");
            if((boolean)read(v.council,"anotherVoice")){
                if((int)read(v.council,"utterance")==0)return false;
            }else if(q==null||(int)read(q,"id")!=KinPortrait.FIRST+1){
                if(number(v.council,"leaf")+1<number(v.council,"leaves")){
                    v.click(v.find("下页")==null?">":"下页");return false;
                }
            }
            check(q!=null&&(int)read(q,"id")==KinPortrait.FIRST+1,"speaker did not change");
            checkRelative(v,SEAL,KinPortrait.FIRST+1);
            photo("younger-speaks");return true;
        });
        reply(SEAL,4,"second-appointment");
        stage(Save.FINISH,c->{});
        act("restored",v->check(v.c.household.partner()<0&&v.c.household.children()==0&&v.c.time==60&&
            signatures==12&&loads==14,"expected 12 answers and 14 loads, got "+signatures+" "+loads));
    }
    static void tick(Minecraft mc){
        run(mc,"generations",SurveyGenerations::plan,()->"decisions="+signatures+" nbt="+loads+" turns="+turns);
    }
}
