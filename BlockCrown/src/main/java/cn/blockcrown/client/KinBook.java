package cn.blockcrown.client;

import cn.blockcrown.sim.BookRows;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Honour;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Relations;
import cn.blockcrown.sim.Stories;
import net.minecraft.client.gui.GuiGraphics;
import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.client.PeopleBook.*;
import static cn.blockcrown.sim.FamilyPages.*;

/** A read-only margin inside P. Links open the same live sheet as the U
 * directory and never send its answer, start a march or create an appointment. */
final class KinBook {
    private record Link(int page,String label,String hint,boolean active){}
    private record Fact(String words,int ink){}
    private final CampaignScreen book;
    private final PeopleBook people;
    private Campaign source;
    private int who=-1;
    private final List<Fact> facts=new ArrayList<>();
    private final List<Link> links=new ArrayList<>();
    private final List<Fact> rows=new ArrayList<>();
    private Link primary,other;
    private String priority="";
    private String heading;
    private int wrapped,inkWidth;
    private boolean serif;
    private boolean news;

    KinBook(CampaignScreen screen,PeopleBook owner){book=screen;people=owner;}

    private void add(String words,int ink){facts.add(new Fact(words,ink));}
    private void link(int page,String label,String hint,boolean active){
        links.add(new Link(page,label,hint,active));
    }
    private void jump(Link target){
        if(target.page()<0)book.showPage(-target.page());
        else book.familyPage(target.page());
    }
    private static Council.Entry entry(List<Council.Entry> all,int page){
        for(var item:all)if(item.id()==page)return item;
        return null;
    }

    // Only surface conditions that have already appeared in the public
    // personal sheet. In particular an unasked parent gets no acceptance score.
    private static Stories.Option offer(Council.Sheet sheet,int action){
        if(sheet!=null)for(var option:sheet.options())if((option.packet()&31)==action)return option;
        return null;
    }
    private static boolean offered(Council.Sheet sheet,int action){
        return offer(sheet,action)!=null;
    }
    /** Use the same live offers as U. An invitation, signing the wedding
     * contract and paying the bill are different steps, even on the same day. */
    private static String ceremony(Campaign c,Council.Sheet wedding){
        if(wedding==null)return "";
        if(c.domain.siege>=0)return "围城期间只能查看";
        if(c.naval.sailing())return "航行途中请先靠港";
        var delay=offer(wedding,8);
        if(delay!=null)return delay.available()?"地点有变，可改期或另选地方":delay.blocked();
        /* @retired 4079 */
        if(c.household.openDate())return cn.blockcrown.sim.SideWords.UNHURRIED;
        var contract=offer(wedding,12);
        var quiet=offer(wedding,20);
        if(quiet!=null&&quiet.available()&&contract!=null&&!contract.available())return cn.blockcrown.sim.SideWords.WED_AT;
        if(contract==null)return c.household.feast()>0?"重选席面":cn.blockcrown.sim.SideWords.NO_GUESTS /* @retired 4081 */;
        if(contract.available())return contract.label();
        if(c.household.feast()>c.gold){
            String shortfall="尚缺 "+(c.household.feast()-c.gold)+" 银";
            return offered(wedding,9)?shortfall+"，可另选席面":shortfall;
        }
        int site=wedding.place();
        if(site>=0&&site<c.sites.size()&&c.domain.hostile(c.career.realm,c.sites.get(site).faction)
                &&!c.compact.decrees.passage(c,c.sites.get(site).faction))return "等"+c.sites.get(site).name+"恢复通行";
        return contract.blocked();
    }
    private void captive(Campaign c,Council.Sheet home){
        var ransom=offer(home,10);var swap=offer(home,11);
        if(ransom==null||swap==null)return;
        String term=home.lines()[home.lines().length-1];
        add(term,RED);
        add(BookRows.line(ransom.label(),ransom.hint()),BROWN);
        add(BookRows.line(swap.label(),swap.hint()),BROWN);
        if(c.domain.siege>=0)priority="围城期间只能查看";
        else if(c.naval.sailing())priority="航行途中请先靠港";
        else if(!ransom.available()&&!swap.available())priority=term;
        else priority=(ransom.available()?ransom.label()+" "+ransom.hint():"")+
            (ransom.available()&&swap.available()?"，或":"")+(swap.available()?swap.hint()+"换俘":"");
    }
    private static Stories.Option remote(Council.Sheet sheet){
        Stories.Option letter=null;
        for(var option:sheet.options())if(option.available()){
            if((option.packet()&31)==3)letter=option;
            else return option;
        }
        return letter;
    }
    private void background(Campaign c,int i,Council.Sheet sheet,Household.Progress p){
        var h=c.household;
        int parent=Household.parent(i),trust=c.audience.bonds[parent].trust;
        boolean married=h.married(i),friend=h.friend(i);
        String state=h.stage(c,i);
        heading=Household.name(i)+"（"+state+"）";
        if(!p.met()&&p.closed()){
            add("公事往来不受影响",BROWN);
        }else if(!p.met()){
            add(p.metGate()?"相识条件已满足":BookRows.line("相识所需声望",Household.MEET_RENOWN+" 点"),p.metGate()?PINE:INK);
            if(!p.metGate())add(BookRows.line("声望",c.renown+" 点"),INK);
            if(!p.metGate())add("担任本国队正或办完家长第一章也可相识。",BROWN);
        }else{
            add(BookRows.line("情分",h.fondnessPoints(i)),PINE);
            if(married)add(BookRows.line("婚后相处",h.closenessPoints()),PINE);
            else if(!p.closed())add(BookRows.line(cn.blockcrown.sim.SideWords.FRIEND_LABEL,p.jobs()+" 件"),PINE);
            
            String wish=h.wishStatus(c,i);
            if(married){
                add(BookRows.line("成婚天数",(c.day()-p.marriage()+1)+" 天"),INK);
                add(BookRows.line("现在何处",h.where(c,i)),INK);
            }else if(i==h.partner()&&h.openDate()){
                add(cn.blockcrown.sim.SideWords.WAITING_DATE,PINE);
            }else if(i==h.partner()&&h.weddingDay()>0){
                int until=h.weddingDay()-c.day();
                add(BookRows.line("婚期",until>0?"还剩 "+until+" 天":until==0?"今天":"已过 "+(-until)+" 天"),until<=3?RED:INK);
                    add(BookRows.line("婚礼地点",h.venue()>=0?c.sites.get(h.venue()).name:"未定"),INK);
            }else if(friend){
                if(wish.isEmpty()&&!offered(sheet,6)){
                    int next=p.disputed()+28;
                    add("第 "+next+" 日起，情分满 14 点可问起心愿。",c.day()>=next&&h.fondness(i)>=14?PINE:BROWN);
                }
                add("只做朋友，不再求婚。",BROWN);
            }else if(!p.closed()){
                if(offered(sheet,17)){
                    add(BookRows.line("家长态度",p.score()+" 点"),p.score()>=50?PINE:p.score()<25?RED:INK);
                    for(String reason:h.parentReasons(c,i))add(reason,BROWN);
                    add("满 50 点赞成，25 至 49 点会提条件，低于 25 点反对。",INK);
                }else if(offered(sheet,14)){
                    int trait=p.regard(),value=c.honour.value(c,trait);
                    add(p.choice()==0?cn.blockcrown.sim.SideWords.KNOW_EACH_OTHER:"情分满 13 点可说明心意。",INK);
                    add(BookRows.line(Honour.VALUES[trait],value+" 点"),value<=-8?RED:INK);
                    add(Honour.VALUES[trait]+"不高于 −8 点时，她会拒绝。",value<=-8?RED:BROWN);
                }else if(offered(sheet,4)&&h.partner()<0&&Math.max(p.retry(),p.reconsider())<=c.day())
                    add("情分满 "+(p.jobs()==0?3:6)+" 点可一起办下一件差事。",BROWN);
                if(offered(sheet,9)&&h.partner()<0&&Math.max(p.retry(),p.reconsider())<=c.day())
                    add("情分满 9 点可谈分歧。",BROWN);
                else if(offered(sheet,22))add("情分满 16 点可定婚期。",BROWN);
                else if(h.partner()<0&&Math.max(p.retry(),p.reconsider())>c.day())
                    add("第 "+Math.max(p.retry(),p.reconsider())+" 日再谈婚事",BROWN);
            }
            if(!wish.isEmpty())add(BookRows.line("心愿",wish),p.wish()==2?PINE:BROWN);
            if(!p.closed()&&(offered(sheet,5)||offered(sheet,6)||offered(sheet,28))&&sheet.place()>=0)
                add(BookRows.line("差事地点",c.sites.get(sheet.place()).name),INK);
        }
        add(Household.kin(i),BROWN);
        add(BookRows.line("家长交情",Relations.standing(trust)+"（"+trust+" 点）"),BROWN);
    }

    void bind(Campaign c,int i,Council.Sheet sheet){
        if(source==c&&who==i)return;
        source=c;who=i;wrapped=-1;news=false;priority="";other=null;
        facts.clear();links.clear();
        var h=c.household;
        var progress=h.progress(c,i);
        background(c,i,sheet,progress);
        var all=Council.entries(c,Council.KINSHIP);
        var homes=Council.entries(c,Council.HOMES);
        boolean mine=h.partner()==i;
        var wish=entry(all,WISHES+i);
        var card=progress.met()?entry(all,KIN+i):null;
        var task=card==null||h.present(c,i)?null:remote(sheet);
        int parent=Household.parent(i);
        Link kin=new Link(-20-parent,"查看家长","在人物簿查看"+Household.kin(i),false);
        Link own=new Link(KIN+i,"亲友事务","按 U 打开" + Council.TABS[Council.KINSHIP] + "，查看"+Household.name(i)+"的来信和差事。",card!=null&&card.hot());
        Link work=task==null?own:new Link(KIN+i,switch(task.packet()&31){
            case 3->"去写信";
            case 17->"征询家人";
            default->"去办事";
        },
            "按 U 打开" + Council.TABS[Council.KINSHIP] + "，选择「"+task.label()+"」后再确认。",true);
        Link ceremony=mine&&entry(all,WEDDING)!=null?new Link(WEDDING,"婚礼","按 U 打开" + Council.TABS[Council.KINSHIP] + "，筹办婚礼。",true):null;
        Link home=mine&&entry(all,HOME_LIFE)!=null?new Link(HOME_LIFE,"家中近况","按 U 打开" + Council.TABS[Council.KINSHIP] + "，查看"+Household.name(i)+"的近况。",true):null;
        Link request=wish==null?null:new Link(wish.id(),"心愿",wish.title()+"（"+wish.status()+"）",wish.hot());
        primary=ceremony!=null?ceremony:home!=null?home:task!=null&&(task.packet()&31)!=3?work:
            request!=null&&request.active()?request:card!=null?work:kin;
        if(ceremony!=null){
            priority=ceremony(c,Council.page(c,WEDDING));
            if(!priority.isEmpty())add(priority,PINE);
        }else if(home!=null&&entry(all,HOME_LIFE).hot())captive(c,Council.page(c,HOME_LIFE));
        if(!priority.isEmpty()&&card!=null)other=work;
        news=ceremony!=null||request!=null&&request.active()||card!=null&&card.hot()||home!=null&&entry(all,HOME_LIFE).hot();
        if(mine&&home!=null){
            for(int page:new int[]{SHELTER,WAR,VISIT,CORONATION,QUESTION,COUNSEL,ELDER}){
                var entry=entry(page==QUESTION?homes:all,page);
                if(entry!=null){link(page,entry.title(),entry.status(),entry.hot());news|=entry.hot();}
            }
        }
        if(request!=null&&request!=primary)links.add(request);
        if(primary!=kin)links.add(kin);
        if(card!=null&&primary!=work)links.add(work);
        if(entry(homes,LETTERS)!=null)link(LETTERS,Council.kinArchive(),"按 U 打开" + Council.TABS[Council.HOMES] + "，查看最近二十四则" + Council.kinArchive() + "。",false);
        if(home!=null){
            var child=entry(homes,CHILDREN);
            if(child!=null)link(CHILDREN,child.title(),child.status(),child.hot());
            if(entry(all,IN_LAWS)!=null)link(IN_LAWS,"姻亲","按 U 打开" + Council.TABS[Council.KINSHIP] + "，查看姻亲。",false);
        }
        link(REPUTATION,Council.TABS[Council.HONOUR],"U 键查看" + Council.TABS[Council.HONOUR] + "。"+c.honour.summary(c),false);
        link(DEEDS,"事迹","U 键查看" + Council.TABS[Council.HONOUR] + "。当前称呼为"+c.honour.nickname(c)+"。",false);
    }

    boolean hot(){return news;}
    String priority(){return priority;}
    String secondary(){return other==null?"":other.label();}
    String otherHint(){return other==null?"":other.hint();}
    void correspondence(){if(other!=null)jump(other);}
    boolean shortcut(){return primary.page()==WEDDING||primary.page()==HOME_LIFE||
        primary.page()==WISHES+who&&primary.active();}
    String heading(){return heading;}
    String label(){return primary.label();}
    String hint(){return primary.hint();}
    void go(){jump(primary);}

    /** Each page has a continuous block of facts followed by paired links.
     * Whole rows move, so a link and its hit area always fit together. */
    int draw(GuiGraphics g,int x,int y,int width,int height,int pitch,int button,int leaf){
        // Re-measure on GUI scaling or font changes. No word-count truncation.
        int probe=book.measure(Household.name(who)+source.household.fondnessPoints(who));
        if(wrapped!=width||inkWidth!=probe||serif!=CampaignType.book()){
            rows.clear();wrapped=width;inkWidth=probe;serif=CampaignType.book();
            for(var item:facts){
                String aligned=BookRows.align(item.words(),width-4,book::measure);
                for(var line:book.lines(aligned,width-4))rows.add(new Fact(line,item.ink()));
            }
        }
        int step=button+2;
        int page=0,at=0;
        for(var row:rows){
            if(at+pitch>height){page++;at=0;}
            if(page==leaf)book.text(g,row.words(),x+2,y+at,row.ink());
            at+=pitch;
        }
        at+=2;
        // At the smallest scale a third column can keep the last button on
        // this page. Fit its actual typeface and never leave a lone third row.
        int count=links.size(),columns=2;
        if(width>=267||count>=5&&at+(count+1)/2*step-2>height){
            columns=3;
            for(var item:links)if(book.measure(item.label())+10>width/3){columns=2;break;}
        }
        for(int j=0;j<count;){
            if(at+button>height){page++;at=0;}
            int cells=columns==3&&count-j==4?2:Math.min(count-j,columns);
            if(page==leaf){
                for(int k=0;k<cells;k++){
                    var item=links.get(j+k);
                    int left=x+k*width/cells,end=x+(k+1)*width/cells;
                    people.act(left+1,y+at,end-left-2,button,item.label(),item.active(),item.hint(),()->jump(item));
                }
            }
            at+=step;j+=cells;
        }
        return page+1;
    }
}
