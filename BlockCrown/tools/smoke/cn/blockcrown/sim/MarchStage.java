package cn.blockcrown.sim;

import java.util.Arrays;

import static cn.blockcrown.sim.Campaign.PER_DAY;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** Single-player survey fixtures. Issue real national orders and resolve the
 * siege through its owners; never construct a council or write its answers. */
public final class MarchStage {
    private MarchStage(){}
    public enum Scene {
        BREAD(1), CAMP(2), OPENED(2), RETURN(2), SCOUT(3), BARRIER(3), TOMORROW(3), ROUT(3),
        KING(4), WHEEL(4), SUCCESSION(4), MISSING(4), PASS(4),
        RESERVES(5), TERMS(6), CROWNED(7);
        public final int rank;
        Scene(int grade){rank=grade;}
    }
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void begin(Campaign c,Scene scene){
        boolean royal=scene==Scene.CROWNED,pass=scene==Scene.PASS;
        int side=royal?CROWN:pass?1:0;
        int chief=pass?2:scene==Scene.KING||scene==Scene.WHEEL?0:1;
        int site=pass?21:scene.rank==3&&scene!=Scene.ROUT||scene.rank>=6?8:9;
        if(!pass){
            c.command("oath",0,0);
            var signature=Council.page(c,MusterRoll.OATH).options()[0];
            check(signature.available(),signature.blocked());
            c.command("council",MusterRoll.OATH,signature.packet());
            check(c.career.rank==1&&c.career.realm==0,"no enlistment");
        }
        c.career.rank=scene.rank;c.career.realm=side;c.gear.color=side;c.career.influence=20;
        // A staged veteran should not still see a recruit's transient enlistment toast.
        // Keep the actual log (and any later live dispatch) untouched.
        if(scene.rank>1)c.message="";
        var n=c.war.nations[side];n.food=100;
        var p=lord(c,chief);p.count=22;
        if(royal){
            c.sites.get(0).faction=side;c.sites.get(0).lord=HOLDER;
            p.faction=side;c.war.breach(c,side,c.sites.get(site).faction);
        }
        if(pass)c.sites.get(17).faction=4;
        c.war.lead(c,chief,c.sites.get(site).town?SIEGE:TAKE,site,7);
        check(n.general==chief&&n.target==site&&n.muster==c.day()+7&&CampaignCouncil.of(c).attention(c),
            "no muster "+scene+" "+n.general+" "+n.target+" "+n.muster);
        if(scene==Scene.BREAD)c.cargo[0]=6;
        if(scene.rank==3&&scene!=Scene.ROUT){
            var fort=c.sites.get(site);
            boolean strong=scene==Scene.BARRIER;
            fort.watch=new int[]{strong?40:2,0,0,0};fort.wall=strong?42:16;
            n.morale=strong?28:96;
        }
        if(scene==Scene.RESERVES||scene==Scene.TERMS){
            var home=c.sites.get(1);
            p.x=home.x;p.y=home.y;p.count=23;
            home.watch=new int[]{scene==Scene.RESERVES?5:39,0,0,0};home.recruits=5;
            if(scene==Scene.RESERVES){c.renown=40;c.gold=360;n.treasury=100;}
        }
        if(scene==Scene.CROWNED)c.career.influence=4;
        var card=Council.page(c,CampaignCouncil.TENT);
        check(card!=null&&card.options().length==(scene==Scene.RESERVES?5:3),"wrong card "+scene);
        if(pass)check(words(c,CampaignCouncil.TENT).contains("关丢了"),"lost pass ignored");
    }
    private static String words(Campaign c,int id){
        var sheet=Council.page(c,id);
        return sheet==null?"":String.join("",sheet.lines());
    }
    private static void arrive(Campaign c,int site){
        var t=Realm.PLACES[site];c.setFoot(t.bx(),t.bz(),true);
        check(c.here==site,"lost arrival "+site);
    }
    /** Use the on-foot arrival hook twice, as happens after walking and
     * returning to M. The second update must not add merit or shift the date. */
    public static void scout(Campaign c,Scene scene){
        var n=c.war.nations[c.career.realm];
        boolean strong=scene==Scene.BARRIER,late=scene==Scene.TOMORROW;
        int date=n.muster,expiry=n.decreeUntil,merit=c.career.merit;
        int shift=strong?3:late?-1:-2;
        c.time+=(late?5:1)*PER_DAY;
        arrive(c,n.target);arrive(c,n.target);
        String text=words(c,CampaignCouncil.TENT);
        check(c.career.merit==merit+1&&n.muster==date+shift&&n.decreeUntil==expiry+shift&&
            text.contains(c.sites.get(n.target).guards()+" 名守军")&&
            text.contains(strong?"晚三天":late?"明天就走":"提前两天走"),"wrong scout "+text);
        var posts=new java.util.ArrayList<Council.Entry>();
        c.compact.bulletins.list(c,posts);
        check(posts.stream().filter(e->e.title().contains("改期")).count()==1,"changed date not announced once");
    }
    /** Let the NPC army attack, without a player encounter or an invented
     * eyewitness. The council has to recognise defeat, succession and recall. */
    public static void orders(Campaign c,Scene scene){
        var n=c.war.nations[0];
        var p=lord(c,n.general);
        int king=Relations.trust(c,0),chief=Relations.trust(c,1);
        if(scene==Scene.MISSING){
            p.count=0;CampaignCouncil.of(c).day(c);
        }else if(scene==Scene.RETURN){
            c.time+=36*PER_DAY;CampaignCouncil.of(c).day(c);
        }else if(scene==Scene.OPENED){
            c.time=(n.muster+1)*PER_DAY+60;
            c.sites.get(9).watch=new int[4];
            c.domain.conquer(c,9,0,n.general,3,Dispatches.Entry.VACANT);
        }else{
            c.time=(n.muster+1)*PER_DAY+60;
            if(scene==Scene.SUCCESSION)n.ruler=1;
            var village=c.sites.get(9);
            village.watch=new int[]{scene==Scene.KING?36:3,0,0,0};
            p.x=village.x;p.y=village.y;p.camp=9;p.readyAt=c.time;
            c.domain.commander(c,p);
        }
        String result=words(c,CampaignCouncil.AFTER);
        check(!result.isEmpty()&&Council.page(c,CampaignCouncil.AFTER).options().length==0&&
            !result.contains("参战")&&c.battles==0&&king==Relations.trust(c,0)&&chief==Relations.trust(c,1),
            "unexpected eyewitness or credit "+scene+" "+result);
        check(switch(scene){
            case CAMP->result.contains("没去成")&&result.contains(Homecoming.CALL[2][0])&&
                result.contains(Homecoming.CALL[2][1])&&!result.contains("我就站在最前头");
            case OPENED->c.sites.get(9).faction==0&&result.contains("攻下（围开）")&&
                result.contains(Homecoming.CALL[1][0])&&result.contains(Homecoming.CALL[1][1]);
            case RETURN->c.sites.get(9).faction!=0&&result.contains("    撤回")&&
                ComradeLook.present(c,0)&&result.contains(Homecoming.SOUP[1].replace("{炊事者}",ComradeLook.name(0)))&&
                !result.contains("未攻下")&&!result.contains("{炊事者}");
            case KING,WHEEL->result.contains("军需官：")&&result.contains("车轴")&&result.contains("未攻下")==(scene==Scene.KING);
            case SUCCESSION->result.contains(LORDS[n.ruler]+"：")&&!result.contains("我记得")&&!result.contains("交情");
            case MISSING->result.contains("来不了")&&!result.contains("未攻下");
            default->false;
        },"wrong account "+scene+" "+result);
    }
    public static void siege(Campaign c,boolean storm){
        var n=c.war.nations[c.career.realm];int site=n.target;
        c.time=(n.muster+5)*PER_DAY+60;arrive(c,site);
        var place=c.sites.get(site);
        place.watch=new int[]{storm?7:2,0,0,0};place.stock[0]=0;place.wall=place.town?28:0;
        c.domain.begin(c);
        check(c.domain.siege==site,"camp not set "+c.message);
        c.domain.invested=c.time-6*PER_DAY;
        if(!storm){
            check(Council.page(c,Relations.GATES)!=null&&c.battles==0,"no surrender hearing");
            return;
        }
        c.domain.storm(c);
        check(c.encounter>=0&&c.parties.get(c.encounter).kind==GATE,"no breach");
        boolean won=c.career.rank==5;
        c.finishBattle(won,new int[4],1,0,null,new FieldDeeds(1,1,0,0,-1,-1));
        if(!won){
            check(c.battles==1&&words(c,CampaignCouncil.AFTER).contains("未攻下（参战）")&&
                CampaignCouncil.of(c).rememberedCity().equals(place.name),"lost the field retreat");
            return;
        }
        check(c.battles==1&&c.roll.rollPending()&&c.company.prisoners>0&&
            words(c,CampaignCouncil.AFTER).contains("攻下（参战）")&&
            CampaignCouncil.of(c).rememberedCity().equals(place.name),"missing assault report");
        c.time=17*PER_DAY+60;n.food=100;
        c.war.lead(c,1,SIEGE,8,7);
        check(ServicePath.dispatches(c).size()==2&&ServicePath.dispatches(c).stream().allMatch(Council.Entry::hot),
              "second vote displaced the notice");
    }
    public static void settled(Campaign c){
        String result=words(c,CampaignCouncil.AFTER);
        check(c.battles==0&&c.roll.battles==0&&c.domain.siege<0&&
            c.sites.get(8).faction==c.career.realm&&CampaignCouncil.of(c).rememberedCity().isEmpty()&&
            result.contains("攻下（劝降）")&&!result.contains("参战")&&!result.contains("没回来的人")&&!result.contains("折损"),
            "bloodless surrender counted as combat "+result);
        if(c.career.rank==7)check(result.contains("名册我先收着")&&Council.page(c,CampaignCouncil.AFTER).options().length==0,
            "royal roll after surrender "+result);
        else check(c.relations.gates.promised(c,8)&&Arrays.stream(Council.page(c,CampaignCouncil.AFTER).options())
            .anyMatch(o->(o.packet()&31)==3&&o.available()),"no promise or signature");
    }
}
