package cn.blockcrown;

import cn.blockcrown.sim.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static org.lwjgl.glfw.GLFW.*;

/** Walk a letter from the interpreter's first reply through a real acceptance
 * and a saved receipt. Developer fixtures supply travel and world states only. */
final class SurveyDispatch {
    private static int originals,signed,full,shortPay,reports,marks,gold,fee,daylight;
    private static Campaign before;
    // Select a reproducible fixture from the day, station and actual delivery
    // address. The receipt below checks the independent monetary outcome.
    // Never decide which branch we tested by matching the translator's words.
    private static boolean signedTerms(Campaign c,boolean wet){
        if(c.questTo<0||c.here<0)return false;
        int draw=Terrain.hash(c.seed^0x4d494c4fL,c.day(),c.here);
        boolean border=c.domain.hostile(c.career.realm,c.sites.get(c.questTo).faction)||
            c.domain.siege==c.questTo||c.domain.besieger(c,c.questTo)>=0;
        return (draw&3)==0&&(draw>>>2)%(border?3:2)==(wet?1:0);
    }
    private static int offerCell(Campaign c,boolean wet){
        for(int i=0;i<c.sites.size();i++){
            var s=c.sites.get(i);
            int draw=Terrain.hash(c.seed^0x4d494c4fL,c.day(),i);
            if((draw&3)!=0||(draw>>>2)%6!=(wet?1:0)||c.domain.hostile(c.career.realm,s.faction))continue;
            return i;
        }
        return -1;
    }
    private static void offer(Campaign c,boolean wet){
        int site=offerCell(c,wet);
        if(site<0){
            for(int i=0;i<c.sites.size();i++){
                var s=c.sites.get(i);
                if(c.domain.hostile(c.career.realm,s.faction))continue;
                int draw=Terrain.hash(c.seed^0x4d494c4fL,c.day(),i);
                if((draw&3)!=0)continue;
                var p=Realm.PLACES[i];c.setFoot(p.bx(),p.bz(),false);
                var test=CampaignData.load(new CampaignData(c).save(new net.minecraft.nbt.CompoundTag())).state;
                if(test.post()==null)continue;
                test.command("quest",test.post().packet(),0);
                if(signedTerms(test,wet)){site=i;break;}
            }
        }
        check(site>=0,"no suitable posting house");
        travel(c,site);
        check(c.post()!=null&&c.questTo<0,"no offer "+c.message);
    }
    private static void readPage(View v,boolean abbreviated,boolean after,boolean wet){
        check(tab(v.map,"QUEST"),"not viewing the letter");
        var p=v.c.post();
        check(p!=null&&p.canAsk()==abbreviated&&after==(v.c.questTo>=0),"unexpected clause "+p);
        if(after)check(signedTerms(v.c,wet),"wrong signed offer");
        StringBuilder body=new StringBuilder();
        for(var ink:v.ink)body.append(ink.text());
        v.require(p.title());
        check(body.toString().contains(p.speech())&&body.toString().contains(p.effect()),"hidden terms "+body);
        if(abbreviated){
            check(p.effect().isEmpty(),"premature reveal");
            check(!p.button().isBlank(),"missing interpreter action");
            v.button(p.button());
        }else{
            check(!p.effect().isBlank(),"undisclosed clause "+p);
            if(!wet&&after)check(p.effect().contains(Integer.toString(v.c.questReward)),"missing late fee");
            originals++;
        }
    }
    private static void sign(boolean ask){
        String label=ask?"request translation":"sign";
        act(label,v->{before=v.c;v.click(ask?v.c.post().button():"接下委托");});
        waitFor("server "+label,v->v.c!=before);
    }
    private static void deliver(boolean reduced,boolean wet){
        change("save, load and deliver",c->{
            check(c.questTo>=0&&c.time==daylight,"letter consumed time");
            var restored=CampaignData.load(new CampaignData(c).save(new net.minecraft.nbt.CompoundTag())).state;
            check(c.post().equals(restored.post()),"post state changed in NBT");
            travel(c,c.questTo);
        });
        act("verify payment",v->{
            int expected=reduced?fee-fee/2:fee;
            check(v.c.questTo<0&&v.c.gold==gold+expected&&v.c.post()==null,
                "paid "+(v.c.gold-gold)+" expected "+expected+" "+v.c.message);
            if(reduced)shortPay++;else full++;
            if(wet&&reduced)photo("receipt");
            v.click("×");
        });
    }
    private static void round(int code,boolean early,boolean wet,boolean small){
        boolean direct=code==511;
        String tag=direct?"direct":early?"before":"after";
        loadReturn(code);
        change("select real offer",c->offer(c,wet));
        size(small,small);
        act("open desk",v->{
            check(v.c.stories.choice(5,1)==code%10&&v.c.tales.with(5),"lost interpreter");
            gold=v.c.gold;daylight=v.c.time;v.map.showPage(3);
        });
        act("draft "+tag,v->{
            readPage(v,!direct,false,wet);
            if(direct||early)photo(direct?small?"literal-small":"literal":"gist");
        });
        if(early&&!direct){
            sign(true);
            act("ask first",v->{
                readPage(v,false,false,wet);
                check(v.c.gold==gold&&v.c.time==daylight,"paid to ask");photo("unsealed");
            });
        }
        sign(false);
        act("committed "+tag,v->{
            readPage(v,!direct&&!early,true,wet);
            fee=v.c.questReward;signed++;
            check(v.c.gold==gold&&v.c.time==daylight&&fee>1,"invalid signing");
            if(!direct&&early)photo("signed");
        });
        if(!early&&!direct){
            sign(true);
            act("ask late",v->{
                readPage(v,false,true,wet);
                check(v.c.questReward==fee&&v.c.post().effect().contains(Integer.toString(fee-fee/2)),"rewrote the terms");
                var report=v.c.chronicle.pages.get(0);
                check(report.answerRole==Chronicle.WITNESS&&!report.detail.isBlank()&&v.c.message.contains(report.detail)&&
                    report.answer.equals(v.c.post().speech()),"did not report late question");
                photo("late");reports++;
            });
        }
        deliver(!direct&&!early,wet);
    }
    private static void markers(){
        size(false,false);
        change("load ship",c->{
            travel(c,TradeRoutes.startSite(TradeRoutes.SHIP));
            check(c.routes.start(c,TradeRoutes.SHIP),"no ship");
        });
        act("centre map",v->{
            v.map.showPage(0);press(v.map,GLFW_KEY_F);
        });
        mark(2,"sail");
        change("load cargo",c->{
            travel(c,TradeRoutes.startSite(TradeRoutes.WHEAT));
            check(c.routes.start(c,TradeRoutes.WHEAT),"no cargo");
            travel(c,0);check(c.routes.patrols()>=3,"no scouts");
        });
        act("zoom out",v->{
            v.map.mouseScrolled(v.map.width/2.,v.map.height/2.,-18);
        });
        mark(3,"sightings");
        act("switch to relief",v->press(v.map,GLFW_KEY_V));
        waitFor("relief",v->(boolean)read(v.map,"raised"));
        mark(3,"relief");act("flat",v->press(v.map,GLFW_KEY_V));
    }
    private static void mark(int sign,String picture){
        act("map mark "+picture,v->{
            check(tab(v.map,"MAP"),"not on chart");
            int found=0;
            for(Object m:(List<?>)read(v.map,"waymarks")){
                if(number(m,"sign")!=sign)continue;
                double x=(double)read(m,"x"),y=(double)read(m,"y");
                if(sign==2)check(x==v.c.routes.shipX()&&y==v.c.routes.shipY(),"ship moved");
                else{
                    boolean seen=false;
                    for(int i=0;i<v.c.routes.patrols();i++)
                        seen|=x==v.c.routes.seenX(i)&&y==v.c.routes.seenY(i);
                    check(seen,"scout position was not observed");
                }
                var box=new Box(read(m,"box"));
                for(Object p:(List<?>)read(v.map,"units"))
                    check(!box.overlaps(new Box(read(p,"box"))),"icon on a party");
                found++;
            }
            check(found>0,"absent pin "+picture);
            marks+=found;photo(picture);
        });
    }
    private static void plan(){
        originals=signed=full=shortPay=reports=marks=0;
        round(511,true,false,false);
        round(512,true,true,false);
        round(512,false,true,true);
        round(511,true,true,true);
        markers();loadReturn(-1);
    }
    static void tick(Minecraft mc){
        run(mc,"dispatch",SurveyDispatch::plan,()->"originals="+originals+" accepted="+signed+
            " full="+full+" half="+shortPay+" followUps="+reports+" mapMarks="+marks);
    }
}
