package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Council;
import cn.blockcrown.sim.Household;
import cn.blockcrown.sim.Relations;
import cn.blockcrown.sim.Stories;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import static cn.blockcrown.client.PeopleBook.*;

/** A visit, correspondence with a lord and an encounter all use the same
 * signed sheet. The active voice belongs to the sheet, not the directory. */
final class ParleyBook {
    private static final int FIRST_FAMILY=710,FIRST_LORD=800,ASK_OATH=5,LEAVE=30;
    private final CampaignScreen book;
    private final PeopleBook people;
    private final KinBook ties;
    private record Row(String text,int ink,String voice,String value){
        Row(String text,int ink,String voice){this(text,ink,voice,"");}
    }
    private Campaign source;
    private Council.Sheet sheet;
    private String concern="";
    private int address=-1,leaf,optionPage,reviewPage;
    private boolean listing,contacts;
    private int contactPage;
    private int leaves;
    private Stories.Option choice;
    private long sent;
    private GuiGraphics g;
    private int left,right,top,bottom,body,span,foot,button,pitch,edge;
    private boolean small;
    ParleyBook(CampaignScreen screen,PeopleBook owner){book=screen;people=owner;ties=new KinBook(screen,owner);}

    private void rewind(){
        leaf=optionPage=reviewPage=0;choice=null;listing=false;sent=0;leaves=0;
        contacts=false;contactPage=0;
    }
    boolean scroll(int delta){
        if(sent!=0||leaves<1)return true;
        if(contacts)contactPage=clamp(contactPage+delta,leaves);
        else if(choice!=null)reviewPage=clamp(reviewPage+delta,leaves);
        else if(listing)optionPage=clamp(optionPage+delta,leaves);
        else if(leaves>1)leaf=clamp(leaf+delta,leaves);
        else if(!field()&&sheet!=null&&(family()||Arrays.stream(sheet.options()).noneMatch(o->(o.packet()&31)==LEAVE)))return false;
        return true;
    }
    void reset(){source=null;sheet=null;address=-1;rewind();}
    private boolean family(){return address>=FIRST_FAMILY&&address<FIRST_FAMILY+8;}
    private boolean local(){return family()&&source.household.present(source,address-FIRST_FAMILY);}
    private boolean field(){return address==Relations.FIELD||address==Relations.RAMPART;}
    private boolean eligible(){return !family()||local();}
    private boolean blocked(){return source.domain.siege>=0||source.naval.sailing()||!field()&&source.encounter>=0;}
    private void bind(Campaign c,int id){
        if(source==c&&address==id){
            if(sent!=0&&Util.getMillis()-sent>5000)rewind();
            return;
        }
        var next=Council.page(c,id);
        // Repricing an unrelated offer should not close a matching individual
        // receipt. The chosen action itself must still match, down to its seal.
        boolean sameOffer=next!=null&&address==id&&choice!=null&&
            (id>=FIRST_LORD&&id<FIRST_LORD+16||id==Relations.FIELD)&&Arrays.asList(next.options()).contains(choice);
        // Never keep a confirmation across a change of speaker, destination,
        // terms, or access. A routine clock packet need not turn the page.
        if(address!=id||sheet==null||next==null||sent!=0||sheet.speaker()!=next.speaker()||
           sheet.place()!=next.place()||!next.title().equals(sheet.title())||
           !sameOffer&&!Arrays.equals(sheet.options(),next.options())||
           family()&&local()!=c.household.present(c,id-FIRST_FAMILY))rewind();
        else if(!Arrays.equals(sheet.lines(),next.lines()))leaf=0;
        source=c;address=id;sheet=next;
        concern="";
        if(family()&&sheet!=null){
            int person=id-FIRST_FAMILY;
            ties.bind(c,person,sheet);
            if(sheet.speaker()==24+person)for(String line:sheet.lines()){
                String words=quote(line,Household.name(person));
                if(Household.serious(person,words)){concern=words;break;}
            }
        }
        if(!eligible()||blocked())choice=null;
    }

    /** Direct shortcut from the ordinary audience. Only start asking about
     * recruitment here. No payment, appeal or oath can be signed by this path. */
    void inquire(Campaign c,int hero){
        bind(c,FIRST_LORD+hero);
        if(sheet==null||blocked())return;
        // During mediation 5 also means the fifth possible addressee. Every
        // already-open negotiation offers LEAVE and must be resumed unchanged.
        if(Arrays.stream(sheet.options()).anyMatch(o->(o.packet()&31)==LEAVE))return;
        for(var offer:sheet.options())if((offer.packet()&31)==ASK_OATH&&offer.available()){
            submit(offer);return;
        }
    }
    private void submit(Stories.Option offer){
        if(sent!=0||blocked()||!eligible()||!offer.available())return;
        var live=Council.page(source,address);
        if(live==null||Arrays.stream(live.options()).noneMatch(offer::equals)){rewind();return;}
        rewind();sent=Util.getMillis();
        Net.send("council",address,offer.packet());
    }

    void draw(GuiGraphics gui,Campaign c,int id,int x,int y,int w,int h){
        bind(c,id);g=gui;
        small=w<380||h<195;
        int margin=small?10:14;
        left=x+margin;right=x+w-margin;top=y+(small?29:35);
        button=small?15:18;foot=y+h-button-(small?6:9);bottom=foot-(small?6:8);
        edge=Math.min(142,(right-left-102)/2);
        pitch=small?11:h<235?13:14;
        if(sheet==null){
            ConversationActor.dismiss();
            people.middle("此事已了",x+w/2,y+h/2,w-30,BROWN);
            if(family())leftButton("查看" + Council.TABS[Council.KINSHIP],"打开天下的" + Council.TABS[Council.KINSHIP] + "页",()->book.familyAffairs(id-FIRST_FAMILY));
            else if(!field())leftButton("返回接见","返回交谈",()->people.open(true,id-FIRST_LORD));
            return;
        }
        int actor=sheet.speaker();
        if(actor<8||actor>=32||actor>=24&&!c.household.present(c,actor-24))actor=-1;
        int card=actor<0?0:Math.min(164,Math.min(bottom-top-11,(right-left)/3));
        body=left+(card==0?0:card+(small?12:17));span=right-body;
        g.fill(left,foot-4,right,foot-3,0x80825d33);
        g.fill(left,foot-3,right,foot-2,0x72fff9da);
        String name=actor<0?"":actor>=24?Household.name(actor-24):Stories.name(actor);
        String voice="";
        if(contacts&&family())contacts();
        else if(choice!=null)review();
        else if(listing)options();
        else voice=read(name);
        if(actor<0)ConversationActor.dismiss();
        else portrait(actor,name,voice,card);
    }

    private void portrait(int actor,String name,String voice,int width){
        int height=bottom-top-(small?16:21),cx=left+width/2;
        int divider=(left+width+body)/2;
        g.fill(divider,top,divider+1,bottom-1,0x64805636);
        g.fill(divider+1,top,divider+2,bottom-1,0x64fff9da);
        if(actor>=24)ConversationPortrait.household(g,source,actor-24,left,top,width,height,voice,
            !concern.isEmpty()&&(listing||choice!=null));
        else ConversationPortrait.draw(g,source,true,actor-8,left,top,width,height,voice);
        int side=sheet.faction();
        if(actor<24){
            var lord=cn.blockcrown.sim.Dominion.lord(source,actor-8);
            if(lord!=null)side=lord.faction;
        }
        int badge=Math.min(22,Math.min(width,height)/5);
        if(side>=0)ConversationPortrait.emblem(g,left+2+badge/2,top+height-1-badge/2,side,badge);
        people.middle(name,cx,bottom-(small?11:14),width,INK);
        if(family()&&actor<24)book.info(left,top,width,bottom-top,name,Household.kin(address-FIRST_FAMILY));
        else book.info(left,top,width,bottom-top,name,sheet.subtitle());
    }

    private int heading(String title){
        return heading(title,span);
    }
    private int heading(String title,int width){
        people.line(title,body,top,width,PINE);
        int rule=top+(small?12:14);
        g.fill(body,rule,right,rule+1,0x92825d33);
        Heraldries.shine(g,right-3,rule,2,BRASS);
        if(book.measure(title)>width)book.info(body,top,width,rule-top+2,title);
        return rule+(small?4:6);
    }

    private void add(List<Row> rows,String words,int color,String voice){
        for(String part:words.split("\n")){
            // Keep numeric offers aligned with their ledger column, even in the compact book.
            int split=part.indexOf("    ");
            if(voice.isEmpty()&&address>=FIRST_LORD&&address<FIRST_LORD+16&&split>0&&
                !part.contains("“")&&(part.endsWith(" 点")||part.endsWith(" 银"))){
                String name=part.substring(0,split),value=part.substring(split+4);
                if(book.measure(name)+book.measure(value)+12<=span-4){
                    rows.add(new Row(name,color,"",value));
                    continue;
                }
            }
            if(voice.isEmpty()&&(field()||family())&&split>0)
                part=cn.blockcrown.sim.BookRows.align(part,span-4,book::measure);
            var lines=voice.isEmpty()&&!family()?book.lines(part,span-4):book.spokenLines(part,span-4);
            for(String line:lines)rows.add(new Row(line,color,voice));
        }
    }
    private void drawRow(Row row,int y){
        book.text(g,row.text(),body+2,y,row.ink());
        if(!row.value().isEmpty())book.text(g,row.value(),right-2-book.measure(row.value()),y,PINE);
    }
    private void add(List<Row> rows,String words,int color){add(rows,words,color,"");}
    private static int clamp(int page,int pages){return Math.max(0,Math.min(pages-1,page));}
    private static int pages(int count,int rows){return Math.max(1,(count+rows-1)/rows);}
    private void paging(int page,int total,IntConsumer go){
        leaves=total;
        if(total<2)return;
        int mid=(left+right)/2;
        if(page>0)people.act(mid-48,foot,29,button,"上页",false,"上一页",()->go.accept(page-1));
        people.middle((page+1)+"/"+total,mid,foot+(button-10)/2,36,INK);
        if(page+1<total)people.act(mid+19,foot,29,button,"下页",true,"下一页",()->go.accept(page+1));
    }
    private void leftButton(String label,String hint,Runnable visit){
        int width=Math.min(edge,Math.max(small?44:60,book.measure(label)+14));
        people.act(left,foot,width,button,label,false,hint,visit);
    }
    private void rightButton(String label,String hint,Runnable visit){
        int width=Math.min(edge,Math.max(small?62:82,book.measure(label)+16));
        people.act(right-width,foot,width,button,label,true,hint,visit);
    }
    private void footnote(String note,int ink){
        people.middle(note,right-edge/2,foot+(button-10)/2,edge,ink);
    }

    /** Keep the original quote associated with all of its wrapped lines. A
     * letter, an earlier meeting or a reported remark has no speaking actor. */
    private static String quote(String words,String speaker){
        if(speaker.isEmpty())return "";
        String mark=speaker+"：“";
        if(!words.startsWith(mark))return "";
        int end=words.indexOf('”',mark.length());
        return end>mark.length()?words.substring(mark.length(),end):"";
    }
    private String read(String speaker){
        var rows=new ArrayList<Row>();
        String title=sheet.title(),sub=sheet.subtitle();
        int badge=family()&&sent==0?(small?35:46):0;
        int room=span-(badge==0?0:badge+7);
        boolean joinable=!sub.isBlank()&&!sub.contains("    ")&&!sub.contains("\n");
        if(speaker.equals(title)&&joinable&&book.measure(sub)<=room){
            title=sub;sub="";
        }else if(joinable&&book.measure(title+"，"+sub)<=room){
            title+="，"+sub;sub="";
        }
        int begin=heading(title,room);
        if(badge!=0)people.act(right-badge,top-2,badge,small?13:15,"来往",ties.hot(),
            "查看关系进展、家人和荣誉",()->{contacts=true;contactPage=0;});
        if(book.measure(title)>room)add(rows,title,PINE);
        if(!sub.isBlank())add(rows,sub,BROWN);
        for(String line:sheet.lines()){
            String words=quote(line,speaker);
            add(rows,line,words.isEmpty()?BROWN:INK,words);
        }
        // Reserve the next step on every leaf. A long letter must not hide
        // the wedding link behind the arrows used to finish reading it.
        boolean priority=family()&&sent==0&&!ties.priority().isEmpty();
        int leadWidth=priority?Math.max(small?43:68,book.measure(ties.label())+15):0;
        List<String> guide=priority?book.lines(ties.priority(),span-leadWidth-13):List.of();
        int lead=priority?Math.max(button+4,guide.size()*pitch+5)+4:0;
        int capacity=Math.max(1,(bottom-begin-lead)/pitch);
        int pages=pages(rows.size(),capacity);
        leaf=clamp(leaf,pages);
        int first=leaf*capacity,stop=Math.min(rows.size(),first+capacity),base=begin;
        String voice="",previous="";
        for(int i=first;i<stop;i++){
            var row=rows.get(i);
            drawRow(row,base);base+=pitch;
            // A family decision has a specific delivery, unlike a lord's
            // continuous address. Keep each quotation intact through wraps.
            if(!row.voice().isEmpty()&&!previous.equals(row.voice())){
                if(!family())voice+=row.voice();
                else if(voice.isEmpty()||row.voice().equals(concern))voice=row.voice();
            }
            previous=row.voice();
        }
        paging(leaf,pages,n->leaf=n);
        route();
        if(family()&&local()&&!priority&&sent==0&&pages==1&&ties.shortcut()){
            int width=Math.min(84,Math.max(54,book.measure(ties.label())+13));
            people.act((left+right-width)/2,foot,width,button,ties.label(),ties.hot(),ties.hint(),ties::go);
        }
        var options=sheet.options();
        int controlTop=bottom;
        if(sent!=0)footnote("等候答复",BROWN);
        else if(!eligible()){
            if(!priority)rightButton(ties.label(),ties.hint(),ties::go);
            else if(!ties.secondary().isEmpty())rightButton(ties.secondary(),ties.otherHint(),ties::correspondence);
        }
        else if(options.length>0){
            if(leaf==pages-1)controlTop=inline(options,base+lead);
            rightButton("选项 "+options.length,"查看选项、条件和代价",()->{optionPage=0;listing=true;});
        }
        if(priority)eventLink(guide,controlTop-lead+2,lead-4,leadWidth);
        return voice;
    }

    private void eventLink(List<String> guide,int y,int height,int width){
        int start=body+width+8,mid=y+height/2;
        g.fillGradient(body+width-1,y,right,y+height,0x29426542,0x1627513a);
        g.fill(body+width,y,right,y+1,0x70fff7de);
        people.act(body,y,width,height,ties.label(),true,ties.hint(),ties::go);
        int line=mid-guide.size()*pitch/2+(pitch-10)/2;
        for(String s:guide){book.text(g,s,start,line,PINE);line+=pitch;}
        book.info(body+width,y,span-width,height,ties.priority(),ties.hint());
    }

    private void contacts(){
        int start=heading(ties.heading());
        int count=ties.draw(g,body,start,span,bottom-start,pitch,button,contactPage);
        if(contactPage>=count){
            contactPage=count-1;
            ties.draw(g,body,start,span,bottom-start,pitch,button,contactPage);
        }
        paging(contactPage,count,n->contactPage=n);
        leftButton("返回","回到人物页",()->contacts=false);
        rightButton(ties.label(),ties.hint(),ties::go);
    }

    private void route(){
        if(field())return;
        int site=sheet.place();
        if(family()&&!local()&&(!known(site)||site==source.here))site=source.household.place(source,address-FIRST_FAMILY);
        if(known(site)&&site!=source.here){
            int target=site;
            String name=source.sites.get(site).name;
            if(blocked()||family()&&!source.household.visible(source,address-FIRST_FAMILY)&&
                site==source.household.place(source,address-FIRST_FAMILY)){
                leftButton("定位","在舆图上查看"+name,()->book.locate(target));return;
            }
            int half=edge-(small?33:42);
            String label="去"+name;
            people.act(left,foot,half,button,book.measure(label)<=half-4?label:"前往",true,"前往"+name,()->book.go(target));
            people.act(left+half+2,foot,edge-half-2,button,"定位",false,"在舆图上查看"+name,()->book.locate(target));
        }else if(local()&&source.here>=0){
            leftButton("步行相见","进入实地，右键交谈",()->Net.send("enter",0,0));
        }else if(!family()){
            int hero=address-FIRST_LORD;
            var lord=cn.blockcrown.sim.Dominion.lord(source,hero);
            if(inField(source,lord)){
                int at=source.parties.indexOf(lord);
                int link=Math.min(47,Math.max(30,book.measure("定位")+12)),back=edge-link-3;
                people.act(left,foot,back,button,book.measure("返回接见")<=back-4?"返回接见":"返回",false,
                    "返回领主接见",()->people.open(true,hero));
                people.act(left+back+3,foot,link,button,"定位",false,
                    near(source,lord)+"。只查看军团位置，不追击。",()->book.locateParty(at));
            }else leftButton("返回接见","返回领主接见",()->people.open(true,hero));
        }
    }
    private boolean known(int site){return site>=0&&site<source.sites.size();}

    // One row per option on a wide page. The compact form keeps the whole
    // label interactive and uses the same review as the separate option list.
    private boolean release(Stories.Option option){return family()&&(option.packet()&31)==29;}
    private int inline(Stories.Option[] options,int after){
        // Ending a betrothal stays in the full list, with a named confirmation.
        // Do not put it in a quick-action slot next to the wedding link.
        int count=options.length;
        if(family())for(var option:options)if(release(option))count--;
        int min=small?16:19,room=bottom-after-3;
        if(count<1||room<count*min)return bottom;
        int step=Math.min(small?26:29,room/count);
        int start=bottom-step*count,pos=start;
        for(var option:options)if(!release(option)){entry(option,pos,step-2);pos+=step;}
        return start;
    }
    private String barrier(Stories.Option option){
        return source.naval.sailing()?"航行途中请先靠港":
            !option.available()?option.blocked():blocked()?"围城期间只能查看":"";
    }
    private void entry(Stories.Option option,int y,int height){
        String reason=barrier(option);
        boolean ready=reason.isEmpty();
        boolean hover=book.link(body,y,span,height,people.guarded(()->{choice=option;reviewPage=0;}));
        int mid=y+height/2,ink=ready&&!release(option)?PINE:RED;
        g.fill(body,y,right,y+height,hover?0xff543e2b:ready?0x2c95612e:0x1846311d);
        g.fill(body,y,body+2,y+height,ink);
        if(!hover)g.fill(body+2,y,right,y+1,0x53fffce2);
        Heraldries.shine(g,body+8,mid,2,hover?GOLD:ink);
        if(!ready)Heraldries.shine(g,body+8,mid,1,hover?INK:CREAM);
        boolean tall=height>=23;
        people.line(option.label(),body+15,tall?mid-10:mid-5,span-19,hover?CREAM:INK);
        if(tall)people.line(ready?option.hint():reason,body+15,mid+1,span-19,hover?GOLD:ink);
        if(hover)book.tip(option.label(),option.hint(),ready?"点击核对，确认后生效":reason);
    }
    private void options(){
        int begin=heading(sheet.title()+"（选项）");
        var all=sheet.options();
        int capacity=Math.max(1,(bottom-begin)/(small?26:29)),pages=pages(all.length,capacity);
        optionPage=clamp(optionPage,pages);
        int first=optionPage*capacity,step=Math.min(35,(bottom-begin)/capacity);
        for(int i=0;i<capacity&&first+i<all.length;i++)entry(all[first+i],begin+step*i,step-2);
        paging(optionPage,pages,n->optionPage=n);
        leftButton(field()?"返回正文":"返回","返回正文",()->listing=false);
        footnote("点击查看详情",BROWN);
    }
    private void review(){
        var offer=choice;
        String reason=barrier(offer);
        int begin=heading(sheet.title()+(reason.isEmpty()?"（核对）":"（条件）"));
        var rows=new ArrayList<Row>();
        // This is the player's proposed shout. The listener remains silent.
        if(field()){
            for(String line:book.spokenLines("你：“"+offer.label()+"”",span-4))rows.add(new Row(line,INK,""));
        }else add(rows,offer.label(),INK);
        if(!offer.hint().isBlank())add(rows,offer.hint(),release(offer)?RED:PINE);
        if(family()&&reason.isEmpty()){
            var detail=cn.blockcrown.sim.FamilyPages.review(source,address,offer);
            if(detail!=null)for(String line:detail)if(!line.equals(offer.hint()))add(rows,line,INK);
        }
        if(!reason.isEmpty())add(rows,reason,RED);
        int capacity=Math.max(1,(bottom-begin)/pitch),pages=pages(rows.size(),capacity);
        reviewPage=clamp(reviewPage,pages);
        int first=reviewPage*capacity;
        for(int i=0;i<capacity&&first+i<rows.size();i++){
            var row=rows.get(first+i);
            drawRow(row,begin+i*pitch);
        }
        paging(reviewPage,pages,n->reviewPage=n);
        leftButton(field()?"取消":"返回","不作决定",()->choice=null);
        if(reviewPage+1<pages)footnote("请翻至末页",BROWN);
        else if(reason.isEmpty())rightButton(release(offer)?"确认退婚":"确认",offer.label(),()->submit(offer));
        else footnote("条件未满足",RED);
    }
}
