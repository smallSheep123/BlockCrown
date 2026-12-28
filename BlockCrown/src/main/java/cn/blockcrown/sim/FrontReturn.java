package cn.blockcrown.sim;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Council.*;
import static cn.blockcrown.sim.FrontEvents.treaty;
import static cn.blockcrown.sim.FrontTreaties.*;

/** One reading per new war. The opening day follows the war, not its flags,
 * so a new ruler or a resumed hearing cannot grant another reading. */
final class FrontReturn {
    static final int FIRST=116;
    private static final String TITLE="旧约重读";
    private static final String[] INTRO={
        "和约还贴在驿站门上，字都没褪色，旁边已经钉了一支新箭。",
        "河上的绞盘又响了。船夫一听就明白，什么也没问，把船掉了头。",
        "两国又翻开了那本账。页码这回是齐的，上次来的人却少了几个。",
        "井边的木牌还在，只是有人把写日子的那面转了过去，冲着沙地。"
    };
    static String opening(int f,int term){
        if(f==1&&term==1)return "沉在河底的铁链又被捞了起来。船夫望了一眼，没再往前撑，调转船头靠了岸。";
        if(f==2&&term==3)return "上回那份契约早烧成了灰。两国又各拿出一本账，厚薄还是差一指。";
        if(f==3&&term==2)return "盖了印的皮纸还在牧人手里，可羊群走到界上，又被赶了回来。";
        if(f==3&&term==3)return "赭岩驿的井边又站了兵。来打水的人得先说自己是哪边的。";
        return INTRO[f];
    }
    private static final String[] ECHO={
        "没人再提旧约，书记官把它收回匣子里。匣子没上锁，说不定还用得着。",
        "你当众念旧约，念到第三条，后排有人跟着念了起来。",
        "旧约又摊开压平了。折痕还在，字也看得清，两边答应照旧办。",
        "这回先把实情写在前头，条件写在后头，两边都签了字。"
    };
    private int opened,until,revision,site=-1,choice;
    private boolean asked;
    boolean valid(){
        return opened>=0&&until>=0&&revision>=0&&site>=-1&&site<Realm.PLACES.length&&choice>=0&&choice<=4&&
            (until==0||site>=0&&revision>0&&opened>0&&until>=opened+14);
    }
    private static int onset(Campaign c,int f){
        int start=c.war.opened(a(c,f),b(c,f));
        // A legacy declaration made before individual wars tracked their
        // opening date has no finer timestamp than the last signed terms.
        return start>0?start:c.fronts.deals[f].day;
    }
    boolean active(Campaign c,int f){
        return choice==0&&until>0&&c.day()<until&&c.fronts.signed(f)&&!c.compact.finalPeace()
            &&c.domain.hostile(a(c,f),b(c,f))&&opened==onset(c,f);
    }
    private boolean wantsPeace(Campaign c,int f){
        var x=c.war.nations[a(c,f)];var y=c.war.nations[b(c,f)];
        return asked||x.policy==WarCouncil.PEACE||y.policy==WarCouncil.PEACE||x.wear>=60&&y.wear>=60;
    }
    void tick(Campaign c,int f,boolean petition){
        int left=a(c,f),right=b(c,f);
        if(!c.fronts.signed(f)||!c.domain.hostile(left,right)||c.compact.finalPeace())return;
        int start=onset(c,f);
        if(start!=opened){
            opened=start;until=choice=0;site=-1;asked=false;revision++;
        }
        asked|=petition;
        if(c.day()<start+7)return;
        FrontTreaties terms=c.fronts.deals[f];
        if(until==0){
            until=c.day()+7;site=terms.meeting(c,f);revision++;
            c.compact.news(c,left,site,TITLE,opening(f,terms.term));
        }
        if(c.day()<until){
            int next=terms.meeting(c,f);
            if(site!=next&&choice==0){site=next;revision++;}
            return;
        }
        if(choice==0){
            // Keep the last venue for the later peace, even after a timeout.
            revision++;choice=4;
            c.compact.news(c,left,site,TITLE,ECHO[0]);
        }
        if(wantsPeace(c,f))terms.restore(c,f);
    }
    void list(Campaign c,int f,List<Entry> out){
        if(active(c,f))out.add(new Entry(FIRST+f,TITLE,WAR[f]+"，剩余 "+(until-c.day())+" 日",a(c,f),true));
    }
    private String standing(Campaign c,int f){
        int side=c.career.realm;
        if(side!=a(c,f)&&side!=b(c,f))return c.renown>=60?"":"中立调停需声望 60 点";
        if(c.career.rank<3)return "本国代表须队正以上";
        return c.compact.proposal(c,side,false)>=50?"":"提案值未达 50 点";
    }
    private String lock(Campaign c,int f,int act){
        int current=c.fronts.deals[f].meeting(c,f);
        if(site!=current||!here(c,current))return "请到"+c.sites.get(current).name;
        if(!usable(c,current))return "当地受围或焚毁";
        if(act==1)return "";
        String why=standing(c,f);
        if(!why.isEmpty())return why;
        if(act==3&&!c.compact.publicCase(f))return "须先公开对证";
        FrontTreaties terms=c.fronts.deals[f];
        boolean accepted=act==2?terms.accepts(c,f,terms.term):terms.best(c,f,false);
        return accepted?"":"双方接受值须各达 50 点";
    }
    Sheet page(Campaign c,int f){
        if(!active(c,f))return null;
        int id=FIRST+f,n=treaty(f),left=a(c,f),right=b(c,f);
        var d=c.fronts.deals[f];
        List<String> lines=new ArrayList<>();
        lines.add(opening(f,d.term));
        lines.add(BookRows.line("会场",c.sites.get(site).name));
        lines.add(BookRows.line("答复期限","第 "+until+" 日前"));
        lines.add(BookRows.line("剩余时间",(until-c.day())+" 日"));
        lines.add(BookRows.line(FrontReport.TITLE[n],FrontReport.LABEL[n][d.term-1]));
        lines.add("交战期间暂停旧约收益。");
        lines.add(c.country(left)+"和"+c.country(right)+"的接受值均须达到 50 点。");
        if(c.career.realm==left||c.career.realm==right)lines.addAll(c.compact.proposalRows(c,c.career.realm,false));
        var options=new Stories.Option[]{
            option(id,revision,1,"当众念旧约","双方厌战 +5 点，声望 +2 点",lock(c,f,1)),
            option(id,revision,2,"提议恢复旧约","停战 16 周，"+acceptance(c,f,d.term),lock(c,f,2)),
            option(id,revision,3,"改签最佳和约",FrontReport.LABEL[n][0]+"，"+acceptance(c,f,1),lock(c,f,3))
        };
        return new Sheet(TITLE,WAR[f],lines.toArray(String[]::new),site,left,-1,
            c.fronts.mission>=0?NONE:options);
    }
    private String acceptance(Campaign c,int f,int term){
        var d=c.fronts.deals[f];
        return c.country(a(c,f))+"接受值 "+d.acceptance(c,f,term,true)+" 点，"+c.country(b(c,f))+"接受值 "+d.acceptance(c,f,term,false)+" 点";
    }
    void choose(Campaign c,int f,int packet){
        int act=packet&31;
        if(act<1||act>3||!active(c,f)||seal(FIRST+f,revision,act)!=packet)return;
        String why=lock(c,f,act);
        if(!why.isEmpty()){c.message=why;return;}
        int left=a(c,f),right=b(c,f);
        switch(act){
            case 1->{
                var x=c.war.nations[left];var y=c.war.nations[right];
                x.wear=bound(x.wear+5);y.wear=bound(y.wear+5);c.gainRenown(2);
            }
            case 2->c.fronts.deals[f].restore(c,f);
            case 3->{if(!c.fronts.deals[f].best(c,f,true))return;}
        }
        choice=act;revision++;
        c.compact.news(c,left,site,TITLE,ECHO[act]);
        c.note(RanksTalk.plus(TITLE,ECHO[act]));
    }
}
