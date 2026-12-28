package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Dominion;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.Strategy;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

import static cn.blockcrown.client.PeopleBook.*;

/** The signed choices and the words that led to them share the ordinary portrait folio.
 * Only the server advances a story. Leaf, review and memory are local reading positions. */
final class StoryBook {
    private final CampaignScreen book;
    private final PeopleBook people;
    private int review=-1,memory=-1,leaf,leaves,bookmark;
    private boolean expanded,inPerson;
    private Stories.Option signature;
    private Campaign pending,snapshot;
    private Stories.Page page;
    private int pendingKey,reader=-1;
    private long sent;
    private record Row(String words,int color,boolean spoken){}

    StoryBook(CampaignScreen screen,PeopleBook owner){book=screen;people=owner;}
    void reset(){review=memory=-1;leaf=bookmark=0;expanded=false;signature=null;snapshot=null;}
    private void back(){int line=bookmark;reset();leaf=line;}
    // A stale quote cannot be signed after the packet or any displayed
    // terms change. This compares the whole offer, not a fragment of a line.
    private boolean same(Stories.Option o){return o.equals(signature);}

    void draw(GuiGraphics g,Campaign c,boolean nobles,int id,int key,int x,int y,int w,int h){
        // The client receives whole campaign snapshots. Histories, route checks and
        // costs only need to be rebuilt on an incoming packet or a change of speaker.
        if(snapshot!=c||reader!=key){
            page=c.stories.page(c,key);snapshot=c;reader=key;
            inPerson=c.stories.inPerson(c,key,page,pendingKey==key?pending:null);
        }
        var options=page.options();
        var past=page.history();
        if(pending!=null&&(pending!=c||Util.getMillis()-sent>4000))pending=null;
        boolean waiting=pending!=null&&pendingKey==key;
        if(memory>=past.length||review>=options.length||review>=0&&!same(options[review]))reset();
        var answer=review<0?null:options[review];
        boolean missing=!nobles&&c.stories.vanished(id);
        boolean envoy=!nobles&&id==5&&memory<0&&c.stories.tasks.talks();
        boolean sair=key==13&&memory<0&&c.routes.pauseQuestion();
        int source=memory>=0?key:c.stories.replySpeaker(key,page);
        boolean guest=sair||source>=0&&source!=key;
        int person=nobles&&source>=8?source-8:id;
        int site=missing?-1:page.place();
        boolean place=site>=0&&site<c.sites.size();
        boolean tiny=h<195||w<380;
        int top=y+(tiny?29:34),end=y+h-(tiny?7:10),step=tiny?16:h<230?20:23;
        int chapterY=top+(tiny?13:17),textY=chapterY+(tiny?17:21);
        // A short screen should still have room to read the speaker. If necessary, unfold
        // all replies together, without favouring the first two or reducing their type.
        boolean tray=options.length>2&&end-textY-options.length*step-1<(tiny?11:14)*4;
        if(!tray||answer!=null||memory>=0||waiting)expanded=false;
        int left=x+9,card=Math.min(w*3/10,h-70),right=left+card+14,body=x+w-right-10;
        g.fill(right-8,top,right-7,end,0x64896637);
        g.fill(right-7,top,right-6,end,0x6affffdf);
        boolean route=answer==null&&memory<0&&!waiting&&!guest&&(place||nobles);
        int under=end-step*(route?2:1);
        String entry=missing?c.stories.recent(id):page.speech();
        String spoken=source<0?"":page.reading().spoken();
        String words=!inPerson||memory>=0||answer!=null||expanded?"":spoken;
        String note=!nobles&&!envoy&&c.stories.retired(id)?c.tales.status(c,id):"";
        int trust=nobles?c.audience.bonds[id].trust:c.tales.links[id].trust;
        String relation=(envoy?"弥罗的信任 ":nobles?"交情 ":"信任 ")+trust+" 点";
        if(guest)relation=Stories.name(key)+"的"+relation;
        int stat=book.measure(relation),span=body-stat-8;
        people.line(page.title(),right,top,span,PINE);
        people.line(relation,right+body-stat,top,stat,trust<0?RED:BROWN);
        boolean longTitle=book.measure(page.title())>span;
        if(longTitle)book.info(right,top,span,11,page.title());
        g.fill(right,chapterY-2,right+body,chapterY-1,0x91825d33);
        Heraldries.shine(g,right+body-stat-4,chapterY-2,1,BRASS);
        int bottom=end-step*(waiting?0:answer!=null||memory>=0||tray?1:options.length);

        var rows=new ArrayList<Row>();
        String chapter=page.chapter();
        if(longTitle)append(rows,page.title(),body,PINE);
        if(memory>=0){
            chapter="往事  "+(memory+1)+" / "+past.length;
            append(rows,past[memory],body,INK);
        }else if(answer!=null){
            chapter=answer.available()?"你的答复":"尚不能答复";
            append(rows,answer.label(),body,INK);
            append(rows,answer.hint(),body,PINE);
            if(!answer.blocked().isBlank())append(rows,answer.blocked(),body,RED);
            if(!page.guide().equals(answer.hint())&&!page.guide().equals(answer.blocked()))
                append(rows,page.guide(),body,BROWN);
            append(rows,"声望    "+c.renown+" 点",body,BROWN);
            append(rows,"现银    "+c.gold+" 银",body,BROWN);
        }else{
            if(!entry.isBlank()){
                if(spoken.isBlank())append(rows,entry,body,INK);
                else{
                    append(rows,page.reading().before(),body,BROWN);
                    append(rows,"“"+spoken+"”",body,INK,true);
                    append(rows,page.reading().after(),body,BROWN);
                }
            }
            append(rows,page.guide(),body,PINE);
            if(place&&!page.guide().contains(c.sites.get(site).name))
                append(rows,(site==c.here?"已到":"前往")+c.sites.get(site).name,body,BROWN);
        }
        if(expanded){
            people.line("可选答复 "+options.length+" 项",right,chapterY+2,body-60,RED);
            people.act(right+body-55,chapterY,55,14,"返回原话",false,"继续阅读本章",()->expanded=false);
            int stride=Math.min(25,(end-textY)/options.length);
            for(int i=0;i<options.length;i++)choice(g,options[i],i,right,textY+i*stride,body,stride-2);
        }else if(!read(g,chapter,rows,right,chapterY,textY,body,bottom,tiny))words="";
        String addressee=people.speaker(left,top,card,under,words,note,
            sair?Speaker.SAIR:envoy?Speaker.ENVOY:Speaker.PERSON,person);
        int tail=end-step;
        if(waiting){
            people.middle("等待回音",left+card/2,tail+2,card,BROWN);
        }else if(answer!=null){
            // The seal is on the opposite side of the fold from both choices.
            // A double click can therefore back out, but never sign a choice.
            if(answer.available()&&leaf==leaves-1){
                people.act(left,tail,card,step-2,"确认答复",true,"确认给"+addressee+"的答复",()->{
                    pending=c;pendingKey=key;sent=Util.getMillis();reset();
                    Net.send("story",key,answer.packet());
                });
            }else people.middle(answer.available()?"请读下页":"条件未足",left+card/2,tail+(step-12)/2,card,RED);
            people.act(right,tail,body,step-2,"返回本章",false,"不作选择，回到当前章节",this::back);
        }else if(memory>=0){
            people.act(left,tail,card,step-2,"返回本章",true,"回到当前章节",this::back);
            if(past.length>1){
                int half=(body-3)/2;
                entry(right,tail,half,step-2,-1,past.length);
                entry(right+half+3,tail,body-half-3,step-2,1,past.length);
            }
        }else{
            if(past.length>0)
                people.act(left,under,card,step-2,"往事 "+past.length,false,"重读已定下的选择与回话",()->{bookmark=leaf;memory=past.length-1;leaf=0;});
            else people.middle("暂无往事",left+card/2,under+(step-12)/2,card,BROWN);
            if(route)destination(c,nobles,id,place?site:-1,left,tail,card,step-2);
            if(!expanded){
                if(tray)people.act(right,tail,body,step-2,"查看答复 "+options.length,true,"展开全部答复与条件",()->expanded=true);
                else for(int i=0;i<options.length;i++)choice(g,options[i],i,right,bottom+i*step,body,step-2);
            }
        }
    }

    private void destination(Campaign c,boolean nobles,int id,int site,int x,int y,int w,int h){
        int half=(w-2)/2,other=x+half+2,remaining=w-half-2;
        if(site>=0){
            String name=c.sites.get(site).name;
            people.act(x,y,half,h,"定位",false,"在舆图上查看"+name,()->book.locate(site));
            if(c.here!=site&&c.domain.siege<0)people.act(other,y,remaining,h,"前往",true,"率队前往"+name,()->book.go(site));
            else people.middle(c.here==site?"已抵达":"围城中",other+remaining/2,y+(h-10)/2,remaining,PINE);
        }else if(nobles){
            var lord=Dominion.lord(c,id);
            if(lord==null)return;
            if(!PeopleBook.inField(c,lord)){
                people.middle(Strategy.plan(c,lord),x+w/2,y+(h-10)/2,w,BROWN);
                return;
            }
            int party=c.parties.indexOf(lord);
            people.act(x,y,half,h,"察看",false,"实地察看军团",()->Net.send("inspect",party,0));
            if(c.domain.siege>=0)people.act(other,y,remaining,h,"定位",false,"在舆图上查看军团",()->book.locateParty(party));
            else people.act(other,y,remaining,h,"追踪",true,"追踪军团，敌对时会遭遇战斗",()->{book.showPage(0);Net.send("chase",party,0);});
        }
    }

    private void append(List<Row> rows,String text,int width,int color){
        append(rows,text,width,color,false);
    }
    private void append(List<Row> rows,String text,int width,int color,boolean spoken){
        if(text.isBlank())return;
        for(String part:text.split("\n")){
            String laid=spoken?part:cn.blockcrown.sim.BookRows.align(part,width-4,book::measure);
            for(String line:spoken?book.spokenLines(laid,width-4):book.lines(laid,width-4))rows.add(new Row(line,color,spoken));
        }
    }

    /** Keep signatures and old replies in view, even at the very last leaf. */
    boolean scroll(int delta){
        if(expanded||pending!=null&&pendingKey==reader)return true;
        if(leaves<=1&&memory<0&&review<0)return false;
        leaf=Math.max(0,Math.min(leaves-1,leaf+delta));
        return true;
    }
    private boolean read(GuiGraphics g,String chapter,List<Row> rows,int x,int heading,int y,int w,int end,boolean tiny){
        int pitch=tiny?11:14,capacity=Math.max(1,(end-y-1)/pitch);
        int edge=tiny?25:30,bw=2*edge+32;
        if(book.measure(chapter)>(rows.size()>capacity?w-bw-4:w)){
            var titleRows=new ArrayList<Row>();
            append(titleRows,chapter,w,RED);
            rows.addAll(0,titleRows);
            chapter="本章";
        }
        leaves=Math.max(1,(rows.size()+capacity-1)/capacity);
        leaf=Math.min(leaf,leaves-1);
        int span=w;
        if(leaves>1){
            span-=bw+4;
            int a=x+w-bw;
            if(leaf>0)people.act(a,heading,edge,14,"上页",false,"阅读上一页",()->leaf--);
            else people.middle("上页",a+edge/2,heading+2,edge,BROWN);
            people.middle((leaf+1)+"/"+leaves,a+edge+16,heading+2,32,INK);
            if(leaf<leaves-1)people.act(x+w-edge,heading,edge,14,"下页",true,"继续阅读",()->leaf++);
            else people.middle("下页",x+w-edge/2,heading+2,edge,BROWN);
        }
        people.line(chapter,x,heading+2,span,RED);
        if(book.measure(chapter)>span)book.info(x,heading,span,14,chapter);
        int from=leaf*capacity,to=Math.min(rows.size(),from+capacity);
        int free=end-y-(to-from)*pitch-1;
        boolean visible=false;
        for(int n=from;n<to;n++){
            Row row=rows.get(n);
            if(row.spoken())visible=true;
            // Separate the speaker's voice from travel instructions and costs only
            // when there is room. A flourish must never displace a line of text.
            if(n>from&&row.color()!=rows.get(n-1).color()&&free>=5){
                int gap=Math.min(free,tiny?5:9);
                int rule=y+gap/2-1;
                g.fill(x+2,rule,x+36,rule+1,0x83825d33);
                Heraldries.shine(g,x+36,rule,1,BRASS);
                y+=gap;free-=gap;
            }
            book.text(g,row.words(),x+2,y,row.color());
            y+=pitch;
        }
        return visible;
    }

    private void entry(int x,int y,int w,int h,int direction,int count){
        people.act(x,y,w,h,direction<0?"上一则":"下一则",false,"翻阅往事",()->{
            memory=Math.floorMod(memory+direction,count);leaf=0;
        });
    }

    private void choice(GuiGraphics g,Stories.Option option,int n,int x,int y,int width,int height){
        boolean active=option.available();
        boolean hover=book.link(x,y,width,height,people.guarded(()->{
            bookmark=leaf;review=n;signature=option;leaf=0;expanded=false;
        }));
        g.fill(x,y,x+width,y+height,active?hover?0xffbb8b43:0xff90704a:0x79836b4f);
        g.fill(x+1,y+1,x+width-1,y+height-1,hover?0xff57412a:active?0xffe9d6a9:0xffd5c49f);
        if(!hover&&active)g.fill(x+1,y+1,x+width-1,y+2,0x87fff8cd);
        Heraldries.shine(g,x+8,y+height/2,3,hover?GOLD:active?PINE:RED);
        if(!active)Heraldries.shine(g,x+8,y+height/2,1,hover?INK:CREAM);
        people.line(option.label(),x+17,y+(height-10)/2,width-21,hover?CREAM:active?INK:BROWN);
        if(hover)book.tip(option.label(),active?option.hint():option.blocked());
    }
}
