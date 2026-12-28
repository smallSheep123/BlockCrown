package cn.blockcrown;

import cn.blockcrown.sim.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import static cn.blockcrown.SurveyChapters.*;
import static cn.blockcrown.SurveyFaces.read;
import static cn.blockcrown.Survey.trace;
import static org.lwjgl.glfw.GLFW.*;

/** Isolated Survey world only. Start with the manuscript replay of 742, park
 * the messenger, then sign all four of Wen's chapters in that same campaign.
 * Travel, trust, clock, holding and volunteers are fixtures. The later low
 * morale and two named casualty slots are staged, never the resulting records. */
final class SurveyRepost {
    private static final int WEN=1,WUDAI=7,HOME=0;
    private static final String HIRE="征 1 人，付 "+Campaign.HIRE+" 银";
    private static int id,joined,face,flag,bunks,pay,care,patient,receipts,archives;
    private static String name;
    private static Campaign before;

    private static void talk(Campaign c,int id,int reply){
        var link=c.tales.links[id];
        int prior=link.revision;
        c.command("talk",id,Tales.token(link,reply));
        check(link.revision>prior,"blocked reply "+id+"/"+reply+" "+c.message);
    }
    private static void sign(Campaign c,int index){
        var page=c.stories.page(c,WEN);
        check(index<page.options().length&&page.options()[index].available(),"cannot sign "+page.guide());
        c.command("story",WEN,page.options()[index].packet());
    }
    private static void prepare(Campaign c){
        check(c.tales.with(WUDAI)&&c.stories.choice(WUDAI,4)==2&&c.stories.partyRole(c,WUDAI),"lost 742");
        travel(c,HOME);
        talk(c,WUDAI,Tales.PART);
        var p=Roadfolk.ALL[WEN];
        travel(c,p.home());
        talk(c,WEN,Tales.VILLAGE);
        travel(c,p.refuge());
        talk(c,WEN,Tales.PROOF);talk(c,WEN,Tales.PUBLIC);talk(c,WEN,Tales.INVITE);
        c.tales.links[WEN].trust=20;
        int[] hours={12,24,24,0};
        for(int i=0;i<4;i++){
            if(i>0)c.time+=3*240;
            travel(c,i<2?19:21);
            sign(c,i<3?0:1);
            for(int step=0;step<hours[i]*10;step++){c.time++;c.stories.tick(c);}
            if(i<3)sign(c,0);
            check(c.stories.stage(WEN)==i+1,"Wen chapter "+(i+1)+" "+c.message);
        }
        travel(c,HOME);
        var s=c.sites.get(HOME);
        s.lord=Dominion.HOLDER;
        s.recruits=Math.max(3,s.recruits);
        // A second guard lets us check selection and a full silver of upkeep despite rounding.
        var guard=c.roster.people(c).stream().filter(m->m.member<0&&m.status==Roster.READY&&m.role==0)
            .findFirst().orElseThrow();
        c.command("post",guard.id,1);
        check(guard.status==Roster.POSTED,"existing watch");
        check(c.stories.partyRole(c,WEN)&&c.stories.serving(WUDAI)&&c.tales.where(WUDAI)==HOME,"not co-located");
        check(s.freeBunks()>0&&c.company.friendly(c)&&c.limit()>c.company.occupied(c),"blocked home");
        check(c.gold>=Campaign.HIRE+Company.COST[0]&&c.xp>=Company.TRAIN[0],"unfunded");
    }
    private static void injury(Campaign c,int patient){
        var ordinary=c.roster.get(c,patient);
        var member=c.roster.get(c,2);
        int pay=c.wages(),start=c.company.occupied(c);
        check(c.company.injured(c)==0&&ordinary.status==Roster.READY&&member.status==Roster.READY&&
            member.role==0&&ordinary.role==0,"missing militia for injury fixture");
        int[] pair={patient,member.id};
        c.roster.field(pair,pair,null);
        c.roll.operationLoss(c,true,new int[]{2,0,0,0},1<<member.member);
        check(ordinary.status==Roster.WOUNDED&&member.status==Roster.WOUNDED&&
            c.company.occupied(c)==start&&c.wages()==pay-TroopKit.pay(0,c.company.uses(0)),"wrong casualty pay");
    }
    private static Object page(View v,int number){
        check(tab(v.map,"ARMY"),"not on B");
        var book=read(v.map,"army");
        check(number(book,"page")==number,"wrong B page "+number(book,"page"));
        return book;
    }
    private static Roster.Man selected(View v,int page){
        var m=v.c.roster.get(v.c,number(page(v,page),"selected"));
        check(m!=null,"empty row");return m;
    }
    private static void command(String label){
        act(label,v->{before=v.c;v.click(label);});
        waitFor(label+" server reply",v->{
            if(before==v.c)return false;
            receipts++;return true;
        });
    }
    private static void ink(View v,String phrase){
        StringBuilder words=new StringBuilder();
        for(var row:v.ink)words.append(row.text());
        check(words.toString().replace(" ","").contains(phrase.replace(" ","")),"missing "+phrase+" in "+words);
    }
    private static void card(View v,int who){
        var cards=(java.util.List<?>)read(page(v,0),"companionCards");
        var cached=Roadfolk.card(v.c,who);
        String label=who==WEN?"老温（水路官）":"乌岱（传令长）";
        check(cards.equals(Roadfolk.cards(v.c))&&cards.contains(cached)&&cached.id()==who&&cached.label().equals(label)&&
            cards.size()==(who==WEN?1:2)&&v.c.stories.partyRole(v.c,who),"wrong companions "+cards);
        v.button(label);
        if(who==WEN){v.require(cached.chapter());ink(v,"提高 15%");}
        else{
            v.button("老温（水路官）");
            check(cards.get(0).equals(Roadfolk.card(v.c,WEN))&&cards.get(1).equals(cached)&&
                Roadfolk.card(v.c,WEN).talent().contains("提高 15%"),"lost water officer after second invitation");
        }
        check(who==WEN?!cached.talent().contains("8%"):cached.talent().contains("协防 3 天")&&
            !cached.talent().contains("15%"),"old office leaked");
    }
    private static void uniform(View v,boolean posted){
        var m=selected(v,posted?4:0);
        check(m.id==id&&m.member<0&&m.role==0&&m.joined==joined&&m.origin==HOME&&m.name.equals(name)&&
            m.visage(v.c)==face&&!m.hasUniform()&&m.status==(posted?Roster.POSTED:Roster.READY),"identity changed");
        var model=(Soldier)read("ConversationActor","current");
        check(model!=null&&model.getId()==-16400&&!model.isAddedToWorld()&&model.visage()==face&&model.unitClass()==0&&
            model.side()==(posted?v.c.sites.get(HOME).faction:flag)&&model.equipped()!=posted&&
            model.getMainHandItem().is(posted?Items.WOODEN_SWORD:Items.STONE_SWORD),"wrong field kit");
        v.require("兵器   "+TroopKit.weapon(0,!posted));
        if(posted){
            ink(v,"驻地供养");ink(v,"驻军常装");v.button("召回队中");
        }else v.button("调驻封地");
        var home=v.c.sites.get(HOME);
        check(home.freeBunks()==bunks-(posted?1:0)&&Dominion.upkeep(home)==care+(posted?1:0)&&
            v.c.wages()==pay-(posted?TroopKit.pay(0,true):0),"garrison/party payroll");
    }
    private static void retired(Campaign c){
        var m=c.roster.get(c,id);
        check(m!=null&&m.status==Roster.LEFT&&m.post==-1&&m.hasUniform()&&m.uniformIssued()&&
            m.uniformSide()==flag&&m.returns==1&&m.joined==joined&&m.lastReturn==joined&&m.left==joined+1&&
            m.visage(c)==face&&m.name.equals(name)&&c.roster.people(c).stream().noneMatch(n->n.id==id)&&
            c.roster.history(c).stream().filter(n->n.id==id).count()==1,"lost archived uniform or dates");
    }
    private static void archive(View v){
        retired(v.c);
        check(selected(v,4).id==id&&v.find("召回队中")==null&&v.find("交谈")==null,"wrong old row");
        v.require("退役时穿"+Company.ISSUE[0]);ink(v,"已离编");v.require("兵器   "+TroopKit.weapon(0,true));
        archives++;
    }
    private static Campaign load(Campaign c){
        return CampaignData.load(new CampaignData(c).save(new CompoundTag())).state;
    }
    private static void checkSave(Campaign c){
        Campaign saved=load(c);
        check(Roadfolk.cards(c).equals(Roadfolk.cards(saved))&&saved.tales.seats()==2&&saved.stories.partyRole(saved,WEN)&&
            saved.stories.partyRole(saved,WUDAI)&&saved.wages()==c.wages(),"saved offices or payroll");
        retired(saved);
        var m=saved.roster.get(saved,patient);
        check(m.status==Roster.READY&&m.wounds==1&&m.lastRecovery==saved.day()&&m.returns==1&&
            saved.roster.get(saved,2).status==Roster.WOUNDED&&saved.company.injured(saved)==1&&
            saved.company.injured()==0&&!saved.company.uses(0),"saved patients");
    }
    private static void plan(){
        receipts=archives=id=patient=0;name="";before=null;
        size(false,false);
        loadReturn(742);
        change("signed 142 with 742 at home",SurveyRepost::prepare);
        act("open B",v->press(v.map,GLFW_KEY_B));
        act("water officer",v->card(v,WEN));
        command(HIRE);
        act("volunteer",v->{
            var m=selected(v,0);
            check(m.member<0&&m.joined==v.c.day()&&m.origin==HOME&&before.roster.get(before,m.id)==null&&
                v.c.count()==before.count()+1&&v.c.gold==before.gold-Campaign.HIRE,"wrong recruit");
            id=m.id;name=m.name;joined=m.joined;face=m.visage(v.c);flag=v.c.gear.color;
            v.click("试穿军械");
        });
        command("签约换发");
        act("contract",v->{
            check(selected(v,2).id==id&&v.c.company.uses(0)&&v.c.gold==before.gold-Company.COST[0]&&
                v.c.xp==before.xp-Company.TRAIN[0],"contract cost");
            pay=v.c.wages();bunks=v.c.sites.get(HOME).freeBunks();care=Dominion.upkeep(v.c.sites.get(HOME));
            v.click("花名册");
        });
        act("field uniform",v->{uniform(v,false);card(v,WEN);photo("wen");});
        command("调驻封地");
        act("posted",v->{
            uniform(v,true);photo("posted");
            trace("REPOST_WATCH id="+id+" day="+joined+" wages="+pay+"->"+v.c.wages()+
                " upkeep="+care+"->"+Dominion.upkeep(v.c.sites.get(HOME)));
            press(v.map,GLFW_KEY_P);
        });
        act("P directory",v->{check(tab(v.map,"PEOPLE"),"P ignored");v.click("名录");});
        act("choose messenger",v->{
            String label=Stories.role(v.c,WUDAI)+" "+Roadfolk.ALL[WUDAI].name();
            v.click(v.find(label)==null?Roadfolk.ALL[WUDAI].name():label);
        });
        act("review invitation",v->{
            check(number(v.people,"id")==WUDAI&&v.c.tales.with(WEN),"wrong invitation");
            var scene=v.c.tales.scene(v.c,WUDAI);
            var invite=java.util.Arrays.stream(scene.options()).filter(o->o.code()==Tales.INVITE).toList();
            check(invite.size()==1&&invite.get(0).available()&&!invite.get(0).label().isBlank(),"missing invitation");
            ink(v,"1 点威望，协防 3 天");v.button(invite.get(0).label());
            photo("invite");
        });
        act("invite messenger",v->{
            var options=v.c.tales.scene(v.c,WUDAI).options();
            var r=java.util.Arrays.stream(options).filter(o->o.code()==Tales.INVITE&&o.available()).findFirst().orElseThrow();
            check(number(v.people,"id")==WUDAI&&v.c.tales.seats()==1,"stale invitation");
            before=v.c;v.click(r.label());
        });
        waitFor("invitation receipt",v->{
            if(before==v.c)return false;
            check(v.c.tales.links[WUDAI].revision==before.tales.links[WUDAI].revision+1,"wrong invitation receipt");
            receipts++;return true;
        });
        act("new officer",v->{
            check(v.c.stories.partyRole(v.c,WUDAI)&&v.c.stories.partyRole(v.c,WEN)&&
                v.c.tales.companion==WEN&&v.c.tales.seats()==2&&before.wages()+1==v.c.wages()&&
                number(v.people,"confirm")==-1,"wrong appointment or double retainer");
            pay++;
            ink(v,"1 点威望，协防 3 天");press(v.map,GLFW_KEY_B);
        });
        act("B still on old page",v->uniform(v,true));
        command("召回队中");
        act("recall packet",v->{
            uniform(v,false);card(v,WUDAI);
            var m=selected(v,0);
            check(m.returns==1&&m.lastReturn==joined&&m.post<0&&v.c.wages()==pay,"lost service");
            photo("returned");
            trace("REPOST_RETURN id="+id+" officers="+v.c.tales.names()+" wages="+pay+" returns="+m.returns);
            v.click("乌岱（传令长）");
        });
        act("card opens right person",v->{
            check(tab(v.map,"PEOPLE")&&number(v.people,"id")==WUDAI&&!(boolean)read(v.people,"nobles"),"stale card link");
            ink(v,"1 点威望，协防 3 天");photo("messenger");press(v.map,GLFW_KEY_B);
        });
        change("low morale at day boundary",c->{
            c.morale=1;c.time=c.day()*240-1;c.advanceOnFoot();
            retired(c);
        });
        act("find departed",v->{card(v,WUDAI);v.click("驻防旧部");});
        act("personal archive",v->{archive(v);v.click("军械换装");});
        command("全队卸下");
        act("change active uniform",v->{check(!v.c.company.uses(0),"still issued");v.click("驻防旧部");});
        act("original kit survives",v->{
            archive(v);photo("archive");
            trace("REPOST_ARCHIVE id="+id+" issued="+v.c.roster.get(v.c,id).uniformIssued()+" side="+flag);
            v.click("回到名册");
        });
        command(HIRE);
        act("new patient",v->{
            var m=selected(v,0);patient=m.id;
            check(patient>id&&m.member<0&&m.status==Roster.READY,"reused departed identity");
        });
        change("operation casualties",c->injury(c,patient));
        act("ordinary patient",v->{
            check(selected(v,0).id==patient&&v.c.company.injured(v.c)==2&&v.c.company.injured()==1,"wrong patient");
            ink(v,"养伤免饷");photo("ordinary");v.click("前往医帐");
        });
        act("medical tent",v->{page(v,3);ink(v,"伤员 2 人，普通兵 1 人，同袍 1 人");v.button("重伤同袍");});
        act("review cost",v->v.click("核对救治"));
        command("医治 1 人，付 9 银");
        act("ordinary recovered",v->{
            check(v.c.gold==before.gold-9&&v.c.wages()==before.wages()+TroopKit.pay(0,false)&&
                v.c.roster.get(v.c,patient).lastRecovery==v.c.day()&&v.c.company.injured(v.c)==1,"wrong treatment");
            v.click("重伤同袍");
        });
        act("comrade still paid",v->{
            var m=selected(v,0);
            check(m.id==2&&m.status==Roster.WOUNDED&&v.c.company.paid(v.c,0)==v.c.troops[0]+1,"lost comrade pay");
            ink(v,"留饷 "+TroopKit.pay(0,false)+" 银");ink(v,"休养期间照领军饷");
            photo("comrade");
            trace("REPOST_INJURY ordinary="+patient+" paidRest="+m.id+" wages="+before.wages()+"->"+v.c.wages());
            press(v.map,GLFW_KEY_B);
        });
        change("NBT archived and recovering",SurveyRepost::checkSave);
        loadReturn(-1);
        act("original campaign",v->{
            check(v.c.count()==3&&v.c.gold==200&&v.c.tales.companion<0&&v.c.roster.history(v.c).isEmpty()&&
                v.c.stories.stage(WEN)==0&&v.c.stories.stage(WUDAI)==0&&receipts==8&&archives==2,"incomplete reset");
            before=null;
        });
    }
    static void tick(Minecraft mc){
        run(mc,"repost",SurveyRepost::plan,()->"receipts="+receipts+" archives="+archives+" recruit="+id+" patient="+patient);
    }
}
