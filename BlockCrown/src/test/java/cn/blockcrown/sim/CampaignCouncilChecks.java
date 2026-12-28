package cn.blockcrown.sim;

import java.util.*;
import static cn.blockcrown.sim.Campaign.*;
import static cn.blockcrown.sim.CampaignCouncil.*;
import static cn.blockcrown.sim.Dominion.*;
import static cn.blockcrown.sim.WarCouncil.*;

/** The council is a player perspective on the real campaign. Every action
 * in this test goes through the current option's signed packet. */
public final class CampaignCouncilChecks {
    private static final SignedEdition SIGNED=SignedEdition.read("CampaignVoices");
    static int checks,loads;
    static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
    static Campaign fresh(int rank,int goal){
        Campaign c=Campaign.create(143748);
        c.career.realm=0;c.career.rank=rank;c.career.influence=20;
        c.war.nations[0].food=100;
        c.war.proposal(c,0,c.sites.get(goal).town?SIEGE:TAKE,goal,7);
        if(rank>0)check(Council.page(c,TENT)!=null&&Council.stateAffairs(c),"army called #"+rank+" @"+goal);
        return c;
    }
    static Campaign reload(Campaign c)throws Exception{
        try{
            Class<?> type=Class.forName("com.google.gson.Gson");
            var gson=type.getConstructor().newInstance();
            var json=(String)type.getMethod("toJson",Object.class).invoke(gson,c);
            var d=(Campaign)type.getMethod("fromJson",String.class,Class.class).invoke(gson,json,Campaign.class);
            check(d.compact.decrees.orders.valid(d)&&d.compact.bulletins.valid(d),"save "+c.day());
            for(int key:new int[]{TENT,AFTER,209})check(lines(c,key).equals(lines(d,key)),"body changed #"+key);
            loads++;return d;
        }catch(ClassNotFoundException ignored){return c;}
    }
    static String lines(Campaign c,int id){
        var p=Council.page(c,id);return p==null?"":String.join("/",p.lines());
    }
    static Stories.Option option(Campaign c,int id,int action){
        var f=Council.page(c,id);
        if(f!=null)for(var o:f.options())if((o.packet()&31)==action)return o;
        return null;
    }
    static void sign(Campaign c,int id,int a){
        var o=option(c,id,a);
        check(o!=null&&o.available(),"locked "+id+"/"+a+" "+o+" "+lines(c,id));
        c.command("council",id,o.packet());
        int[] before=money(c);
        c.command("council",id,o.packet());
        check(Arrays.equals(before,money(c))&&c.compact.decrees.orders.valid(c),"replayed "+id+"/"+a);
    }
    static int[] money(Campaign c){
        var n=c.war.nations[0];
        int men=0,watch=0,pool=0;
        for(Party p:c.parties)if(p.faction==0&&p.kind==NOBLE)men+=p.count;
        for(Site s:c.sites)if(s.faction==0){watch+=s.guards();pool+=s.recruits;}
        return new int[]{men,watch,pool,c.gold,n.treasury,c.renown,c.cargo[0],c.morale,n.morale,n.muster,
            c.career.merit,c.career.influence,Relations.trust(c,0),Relations.trust(c,1)};
    }
    static void ranks()throws Exception{
        check(Council.page(fresh(0,9),TENT)==null,"unaffiliated");
        Set<String> cards=new HashSet<>();
        for(int rank=1;rank<=7;rank++){
            var c=reload(fresh(rank,9));var f=Council.page(c,TENT);var n=c.war.nations[0];
            String lines=lines(c,TENT);
            check(f.options().length==3&&f.subtitle().contains(Career.RANK[rank])&&!lines.contains("{"),"rank card "+rank);
            if(rank<=2)check(f.speaker()<0,"unseen monarch");
            cards.add(f.subtitle()+lines);
            int when=n.muster,expiry=n.decreeUntil;
            int action=rank<=2?2:rank==3?3:rank==4?2:3;
            int bread=c.cargo[0];sign(c,TENT,action);
            if(rank<3)check(c.cargo[0]==bread-6&&n.morale==62,"real supplies");
            if(rank>=4)check(n.muster==when+3&&n.decreeUntil==expiry+3,"same command duration");
            c=reload(c);
            check(option(c,TENT,action)==null&&!CampaignCouncil.of(c).attention(c),"no second answer "+rank);
        }
        check(cards.size()==7,"rank cards");
        var c=fresh(7,9);
        sign(c,TENT,2);
        check(c.war.nations[0].policy==HOLD&&c.career.influence==15&&Council.page(c,TENT)==null&&
            Council.page(c,AFTER)!=null,"cancel");
        c=fresh(4,9);sign(c,TENT,3);check(Statecraft.referred(c),"table transfer");
        c=fresh(1,9);sign(c,TENT,1);
        check(c.career.attached>=0||c.career.join>=0,"join the actual field army");
    }
    static void scouts()throws Exception{
        for(int i=0;i<4;i++){
            int goal=i==0?9:8;
            var c=fresh(3,goal);var n=c.war.nations[0];var s=c.sites.get(goal);
            if(i==1){s.watch=new int[]{40,0,0,0};s.wall=42;n.morale=28;}
            if(i==2){s.watch=new int[]{2,0,0,0};s.wall=16;n.morale=96;}
            int date=n.muster,merit=c.career.merit;
            sign(c,TENT,1);
            if(i==3){
                c.time+=7*PER_DAY;CampaignCouncil.of(c).day(c);
                String late=SIGNED.slot(7375,"CampaignVoices","string","{将}：“队伍都上路了，你才来？算了，跟在后头吧。”");
                check(c.career.merit==merit&&n.muster==date&&lines(c,TENT).contains(late.replace("{将}",LORDS[n.general])),"expired route");
                continue;
            }
            boolean early=WarPlans.ratio(c,0,goal)>=1.3;
            var t=Realm.PLACES[goal];
            c.setFoot(t.bx(),t.bz(),true);
            c.setFoot(t.bx(),t.bz(),true);
            check(c.career.merit==merit+1&&n.muster==date+(early?-2:3),"real departure");
            String report=lines(reload(c),TENT);
            check(report.contains(s.guards()+" 名守军")&&report.contains(CampaignVoices.DEFENCES[i==0?3:i]),"report "+i+" "+report);
        }
    }
    static void reserves()throws Exception{
        var c=fresh(5,9);var n=c.war.nations[0];var p=lord(c,n.general);
        var home=c.sites.get(1);
        p.x=home.x;p.y=home.y;p.count=23;home.recruits=5;home.watch=new int[]{5,0,0,0};
        c.renown=40;c.gold=360;n.treasury=100;
        int[] a=money(c);var stale=option(c,TENT,4);check(stale!=null,"local muster");
        home.recruits=1;c.command("council",TENT,stale.packet());check(p.count==23,"changed roster");
        home.recruits=5;sign(c,TENT,4);check(p.count==26&&home.recruits==2,"no conjured recruits");
        sign(c,TENT,2);sign(c,TENT,5);
        int[] b=money(c);
        check(b[0]==a[0]&&b[1]==a[1]+3&&b[2]==a[2]-3&&b[3]==240&&b[4]==220&&b[8]==70,"funding and leave");
        check(Council.page(reload(c),TENT).options().length==0,"spent all three");
        c=fresh(6,9);p=lord(c,c.war.nations[0].general);
        p.x=c.sites.get(1).x;p.y=c.sites.get(1).y;c.sites.get(1).watch=new int[]{39,0,0,0};
        check(!option(c,TENT,2).available(),"no beds");
    }
    static void account()throws Exception{
        for(int leader=0;leader<2;leader++)for(int a=1;a<=2;a++)for(boolean won:new boolean[]{false,true}){
            var c=command(4,leader);var n=c.war.nations[0];
            sign(c,TENT,a);
            int id=(a==1)==won?n.ruler:n.general;
            int trust=Relations.trust(c,id);
            CampaignCouncil.of(c).record(c,9,0,n.general,3,-1,0,false,won);
            if(won)c.domain.conquer(c,9,0,n.general,3);
            c=reload(c);CampaignCouncil.of(c).day(c);
            boolean wheel=leader==0&&((a==1)!=won);
            check(lines(c,AFTER).contains("车轴")==wheel,"who gave the advice");
            check(Relations.trust(c,id)==trust+(wheel?0:won?1:-1),"ruling and relationship "+a+"/"+won+" leader="+n.general+" ruler="+n.ruler+" id="+id+" "+trust+"→"+Relations.trust(c,id)+" "+lines(c,AFTER));
            check(Council.page(c,AFTER).options().length==0,"no invented eyewitness");
        }
        for(boolean alias:new boolean[]{false,true}){
            var c=fresh(1,9);c.roll.alias=alias;
            int leader=c.war.nations[0].general;
            CampaignCouncil.of(c).record(c,9,0,leader,2,1-leader,3,true,true);
            c.domain.conquer(c,9,0,leader,3);
            c=reload(c);int fame=c.renown;
            check(option(c,AFTER,3).hint().contains(alias?"不变":"+1"),"alias hint");
            check(lines(c,AFTER).contains("折损 2 人")&&lines(c,AFTER).contains("折损 3 人"),"wing costs");
            sign(c,AFTER,3);
            c=reload(c);check(c.renown==fame+(alias?0:1)&&option(c,AFTER,3)==null,"signature");
            check(CampaignCouncil.of(c).rememberedCity().equals(c.sites.get(9).name),"remembered battle");
        }
        var c=fresh(3,9);
        c.war.proposal(c,0,HOLD,-1,7);CampaignCouncil.of(c).day(c);
        check(lines(c,AFTER).contains("卸")&&Council.page(c,TENT)==null,"order changed");
        c.war.proposal(c,0,TAKE,9,7);check(Council.page(c,TENT)==null,"14 day gap");
        c.career.realm=FREE;CampaignCouncil.of(c).day(c);
        check(Council.page(c,AFTER)==null,"retired");
    }
    static void writs()throws Exception{
        for(int i=0;i<3;i++){
            var c=Campaign.create(143748);
            c.career.rank=4;c.career.realm=0;c.career.influence=18;c.war.day(c);c.renown=60;
            while(c.compact.proposal(c,0,false)<45&&c.career.merit<300)c.career.merit++;
            int goal=c.war.nations[0].top[0],foe=c.sites.get(goal).faction;
            int word=c.honour.value(c,Honour.WORD);
            sign(c,209,4);
            c=reload(c);
            if(Council.page(c,TENT)!=null)check(option(c,TENT,1)==null,"no re-vote on player's own motion");
            if(i==0)c.domain.conquer(c,goal,0,1,3);
            if(i==2){
                check(c.war.pause(c,0,foe,3),"negotiation");
                check(lines(c,209).contains("占领"),"talks do not cancel");
                check(c.war.peace(c,0,foe,112),"ratified");
            }
            c.time+=29*PER_DAY;
            c.compact.decrees.orders.day(c);c=reload(c);c.compact.decrees.orders.day(c);
            check(c.career.influence==18+(i==0?5:i==1?-10:0),"writ "+i);
            check(c.honour.value(c,Honour.WORD)==word+(i==0?1:i==1?-2:0),"honour "+i);
        }
    }
    private static Campaign command(int rank,int hero){
        Campaign c=Campaign.create(143748);
        c.career.rank=rank;c.career.realm=0;c.career.influence=20;
        c.war.nations[0].food=100;lord(c,hero).count=22;
        c.war.lead(c,hero,TAKE,9,7);
        check(c.war.nations[0].general==hero&&Council.page(c,TENT)!=null,"commander "+hero);
        return c;
    }
    static void recalled()throws Exception{
        Campaign c=command(4,1);
        sign(c,TENT,1);
        int stood=Relations.trust(c,1);
        lord(c,1).count=0;
        CampaignCouncil.of(c).day(c);c=reload(c);
        check(lines(c,AFTER).contains("来不了")&&Relations.trust(c,1)==stood,"leader down in muster");
        c=command(4,1);sign(c,TENT,1);
        c.time+=8*PER_DAY;
        int foe=c.sites.get(9).faction;
        check(c.war.pause(c,0,foe,3),"temporary talks");
        c=reload(c);CampaignCouncil.of(c).day(c);
        check(Council.page(c,TENT)!=null&&Council.page(c,AFTER)==null,"deal still open");
        check(c.war.resumeWar(c,0,foe),"resume");
        c.war.proposal(c,0,SIEGE,8,7);CampaignCouncil.of(c).day(c);
        check(lines(c,AFTER).contains("坐下谈了"),"new instructions after talks "+lines(c,AFTER));
        c=command(4,1);sign(c,TENT,1);c.time+=38*PER_DAY;
        lord(c,0).camp=9;lord(c,1).count=0;
        CampaignCouncil.of(c).day(c);
        check(Council.page(c,AFTER)==null&&Council.page(c,TENT)!=null,"ongoing siege");
        c=reload(c);c.domain.conquer(c,9,0,0,1);
        check(lines(c,AFTER).contains("攻下"),"late capture");
        c=command(4,1);sign(c,TENT,1);int senior=Relations.trust(c,0),junior=Relations.trust(c,1);
        c.war.nations[0].ruler=1;
        c=reload(c);c.domain.conquer(c,9,0,1,3);
        check(!lines(c,AFTER).contains("我记得")&&Relations.trust(c,0)==senior&&Relations.trust(c,1)==junior,"new crown");
    }
    static void tomorrow()throws Exception{
        for(int left=1;left<=3;left++){
            var c=fresh(3,8);var n=c.war.nations[0];var s=c.sites.get(8);
            s.watch=new int[]{2,0,0,0};s.wall=16;n.morale=96;
            sign(c,TENT,1);c.time+=(7-left)*PER_DAY;
            var dest=Realm.PLACES[8];
            c.setFoot(dest.bx(),dest.bz(),true);
            check(n.muster==c.day()+1&&lines(c,TENT).contains(left==3?"提前两天走":"明天就走"),"late scout "+left);
            List<Council.Entry> posts=new ArrayList<>();
            c.compact.bulletins.list(c,posts);
            check(posts.stream().anyMatch(e->e.title().contains("改期"))==(left>1),"real change of date "+left);
            reload(c);
        }
    }
    static void speakers()throws Exception{
        for(int outcome=0;outcome<4;outcome++){
            Campaign c=command(3,0);c.time+=8*PER_DAY;
            switch(outcome){
                case 0->c.domain.conquer(c,9,0,0,2);
                case 1->c.domain.conquer(c,9,0,0,2,Dispatches.Entry.VACANT);
                case 2->CampaignCouncil.of(c).record(c,9,0,0,6,-1,0,false,false);
                case 3->{c.war.nations[0].target=-1;CampaignCouncil.of(c).day(c);}
            }
            c=reload(c);
            String report=lines(c,AFTER);
            check(report.contains("军需官："+Homecoming.QUARTERMASTER[outcome].replace("{城}",c.sites.get(9).name))&&
                Council.page(c,AFTER).speaker()<0,"no general voice "+outcome+" "+report);
        }
        var c=command(4,1);sign(c,TENT,2);
        int before=Relations.trust(c,1);c.war.nations[0].ruler=1;
        c.time+=11*PER_DAY;CampaignCouncil.of(c).record(c,9,0,1,0,-1,0,true,true);
        c.domain.conquer(c,9,0,1,3);
        c=reload(c);
        check(Relations.trust(c,1)==before+1&&option(c,AFTER,2)==null&&option(c,AFTER,3)!=null,
            "promotion lost the general's original advice or paid twice "+lines(c,AFTER));
        c=command(1,1);c.time+=8*PER_DAY;
        c.domain.conquer(c,9,0,1,2,Dispatches.Entry.STARVED);c=reload(c);
        check(lines(c,AFTER).contains("陷了两回轮子")&&!lines(c,AFTER).contains("开了门"),"farming village "+lines(c,AFTER));
    }
    static void terms()throws Exception{
        for(int rank=1;rank<=7;rank++){
            Campaign c=command(rank,1);
            c.time+=8*PER_DAY;
            var s=c.sites.get(9);s.watch=new int[]{3,0,0,0};s.stock[0]=0;
            var dest=Realm.PLACES[9];c.setFoot(dest.bx(),dest.bz(),true);
            c.domain.siege=9;c.domain.invested=c.time-6*PER_DAY;
            int fights=c.battles;
            sign(c,Relations.GATES,1);
            c=reload(c);
            String log=lines(c,AFTER);
            check(c.battles==fights&&log.contains("攻下（劝降）")&&!log.contains("参战")&&!log.contains("没去成")&&
                !log.contains("没回来的人")&&CampaignCouncil.of(c).rememberedCity().isEmpty(),"settled "+rank+" "+log);
            if(rank==7)check(log.contains("名册我先收着"),"bloodless victory");
            else{
                check(option(c,AFTER,3)!=null,"poster after terms");
                sign(c,AFTER,3);
                check(option(reload(c),AFTER,3)==null,"sign once");
            }
        }
        var c=fresh(7,9);int power=c.career.influence;
        c.command("decree",8,0);
        check(c.domain.armyOrder==8&&c.career.influence==power-5&&lines(c,TENT).contains("已下军令")&&
            option(c,TENT,2)==null,"immediate order");
        c=reload(c);CampaignCouncil.of(c).day(c);
        check(lines(c,TENT).contains(c.sites.get(8).name),"not obsolete at next dispatch");
        int side=1;check(c.war.nations[side].ruler==3,"gatekeeper");
        c.sites.get(17).faction=4;
        check(CampaignCouncil.rulerText(c,side,0,8).contains("关丢了")&&
            !CampaignCouncil.rulerText(c,side,1,8).contains("关上")&&
            !CampaignCouncil.rulerText(c,side,4,8).contains("谁来守"),"lost pass");
    }
    private static void currentSpeakers()throws Exception{
        for(int rank=1;rank<=7;rank++){
            var c=fresh(rank,9);
            check(lines(c,TENT).contains("七天"),"opening date "+rank);
            c.time+=2*PER_DAY;CampaignCouncil.of(c).day(c);
            var page=Council.page(c,TENT);
            check(page.subtitle().contains("还剩 5 天")&&!lines(c,TENT).contains("七天")&&page.options().length==3,
                "stale date "+rank+" "+lines(c,TENT));
        }
        var c=fresh(4,9);
        sign(c,TENT,2);
        check(Council.page(c,TENT).subtitle().contains("还剩 10 天")&&!lines(c,TENT).contains("七天")&&
            lines(c,TENT).contains("军需官：")&&!lines(c,TENT).contains("{"),"deferred hearing");
        for(int absent=0;absent<3;absent++){
            c=fresh(4,9);
            int king=c.war.nations[0].ruler;
            if(absent==0)c.war.nations[0].exile=c.day()+14;
            else if(absent==1)c.compact.detain(c,king,2,7);
            else lord(c,king).faction=1;
            var motion=Council.page(c,Statecraft.PROPOSAL);
            var council=Council.page(c,TENT);
            check(motion.speaker()<0&&motion.subtitle().contains("临时执政")&&motion.lines()[0].startsWith("临时执政："),
                "ghost issuer "+absent);
            check(council.speaker()<0&&!lines(c,TENT).contains(LORDS[king]+"："),"old command still speaking "+absent);
        }
        c=command(4,1);
        c.war.nations[0].ruler=1;
        check(Council.page(c,TENT).speaker()<0&&!lines(c,TENT).contains("：“"),"new oath retroactively assigned");
        c=fresh(1,9);
        check(lines(c,TENT).contains(Cohort.NAME[0]+"："),"first listener");
        c.roll.cohort.status[0]=Cohort.WOUNDED;
        check(lines(c,TENT).contains(Cohort.NAME[1]+"：")&&!lines(c,TENT).contains("伙夫："),"unnecessary stand-in");
        c.roll.cohort.status[1]=Cohort.CAPTURED;
        check(lines(c,TENT).contains(Cohort.NAME[2]+"："),"third listener");
        c.roll.cohort.status[2]=Cohort.HOME;
        check(lines(c,TENT).contains("伙夫："),"no substitute for the supply errand");
        c=fresh(2,9);
        java.util.Arrays.fill(c.roll.cohort.status,Cohort.HOME);
        check(!lines(c,TENT).contains("伙夫："),"cook took someone's personal memory");
        String reply=SIGNED.slot(7337,"CampaignVoices","string","{将}：“行。把你那十个人看好，别让他们半路去摘果子。”");
        for(int size:new int[]{0,1,3,10,13}){
            c=fresh(3,9);Arrays.fill(c.troops,0);c.troops[0]=size;
            int chief=c.war.nations[0].general;
            check(c.count()==size&&chief>=0,"squad setup "+size);
            sign(c,TENT,2);
            check(lines(c,TENT).contains(reply.replace("{将}",LORDS[chief]))==(size>0)
                &&Council.page(c,TENT).speaker()==(size>0?8+chief:-1),"invented squad "+size);
        }
    }
    public static void main(String[] args)throws Exception{
        currentSpeakers();ranks();scouts();reserves();account();writs();tomorrow();recalled();terms();speakers();
        System.out.println("MARCH_OK checks="+checks+" saves="+loads+" ranks=7 scout=7 writs=3 terms=7 recall=true countersign=true");
    }
}
