package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.Stories;
import cn.blockcrown.sim.Tales;
import cn.blockcrown.sim.Wagon;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static cn.blockcrown.client.PeopleBook.*;

/** The wagon's night ledger. A page turn is entirely local. Only an explicit
 * second press can send one of the options read from the last snapshot. */
final class WagonBook {
    private final CampaignScreen book;
    private final PeopleBook owner;
    private Campaign source;
    private List<Wagon.Page> pages=List.of();
    private Wagon.Page page;
    private int preferred=-1,memory=-1,slot,episode=-1;
    private int actor=-1,leaf,leaves,paragraph;
    private boolean replies,outcome,changed,mute;
    private Stories.Option review;
    private int pending=-1;
    private long sent,next;
    private record Part(int who,String voice,List<String> text,int color){}
    private List<List<Part>> paper=List.of();
    private int usedWidth,maxRows;
    private boolean bookType;

    WagonBook(CampaignScreen screen,PeopleBook people){book=screen;owner=people;}
    private static String name(int id){return Roadfolk.ALL[id].name();}
    private static String pair(Wagon.Page p){return name(p.first())+"、"+name(p.second());}
    private static boolean ready(Wagon.Page p){return p.day()<=0&&p.blocked().isBlank()&&p.options().length>0;}
    private static String hint(Wagon.Page p){
        return "《"+p.title()+"》"+pair(p)+(p.day()>0?"（第 "+p.day()+" 日）":p.blocked().isEmpty()?"":"，"+p.blocked());
    }
    private void read(Campaign c){
        if(c==source)return;
        source=c;pages=c.wagon.pages(c);
        preferred=c.wagon.preferred(c);memory=-1;
        int last=0;
        for(var p:pages)if(p.day()>last){memory=p.id();last=p.day();}
    }
    boolean attention(Campaign c){read(c);return preferred>=0;}
    boolean hasPages(Campaign c){read(c);return !pages.isEmpty();}
    private int first(){
        return preferred>=0?preferred:memory>=0?memory:pages.isEmpty()?-1:pages.get(0).id();
    }

    /** The eight portraits above remain direct links. Put the occupied
     * seats and the titles they can read on one line below the grid. */
    void strip(GuiGraphics g,Campaign c,int left,int top,int width,int height){
        read(c);
        int mid=top+(height-10)/2,right=left+width;
        g.fill(left,top,right,top+height,0x26694d2b);
        String seats="同车 "+c.tales.seats()+"/"+Tales.SEATS;
        int a=left+book.measure(seats)+9;
        book.text(g,seats,left+4,mid,PINE);
        var names=c.tales.names();
        String shortNames=names.replace('、',' ');
        String current=c.tales.seats()==0?"":shortNames;
        int available=right-a-book.measure(shortNames)-5;
        int step=height;
        if(memory>=0){
            int span=Math.max(31,book.measure("回看")+8);
            right-=span;available-=span+2;
            owner.act(right,top,span,step,"回看",false,"回看"+Wagon.label(memory),()->owner.openWagon(memory));
            right-=2;
        }
        int total=0,minimal=0;
        for(var p:pages)if(ready(p)){total++;minimal=Math.max(minimal,book.measure(p.title())+5);}
        if(total>0){
            int min=book.measure("夜话")+5;
            int room=(available-min)/total;
            if(room<minimal){
                int span=book.measure("夜话 "+total)+9;
                right-=span;
                owner.act(right,top,span,step,"夜话 "+total,true,Wagon.label(preferred),()->owner.openWagon(preferred));
                right-=3;
            }else{
                for(int i=pages.size()-1;i>=0;i--){
                    var p=pages.get(i);
                    if(!ready(p))continue;
                    int span=Math.min(room-2,book.measure(p.title())+10);
                    right-=span;
                    owner.act(right,top,span,step,p.title(),true,hint(p),()->owner.openWagon(p.id()));
                    right-=2;
                }
                right-=min;book.text(g,"夜话",right+1,mid,RED);
            }
        }else if(!pages.isEmpty()&&memory<0){
            int span=Math.max(36,book.measure("夜话")+9);
            right-=span;
            owner.act(right,top,span,step,"夜话",false,hint(pages.get(0)),()->owner.openWagon(-1));
            right-=3;
        }
        if(book.measure(names)<=right-a-3)current=names;
        owner.line(current,a,mid,right-a-3,INK);
        book.info(left,top,right-left,height,seats,names,"同车的旅伴不占兵额。");
    }
    void open(int id){
        episode=id;slot=0;page=null;actor=-1;
        reset();
    }
    private void reset(){
        review=null;changed=outcome=replies=false;
        clear();
    }
    private void clear(){paper=List.of();leaf=leaves=paragraph=0;next=0;}
    private int position(int id){
        for(int i=0;i<pages.size();i++)if(pages.get(i).id()==id)return i;
        return -1;
    }
    void rotate(int delta){
        if(pages.size()>1&&pending<0)open(pages.get(Math.floorMod(slot+delta,pages.size())).id());
    }
    void scroll(int delta){
        if(replies||pending>=0)return;
        int target=Math.min(leaves-1,Math.max(0,leaf+delta));
        if(target<0||target==leaf)return;
        leaf=target;paragraph=0;next=0;
    }
    private void snapshot(Campaign c){
        read(c);
        if(pages.isEmpty()){
            if(pending>=0&&Util.getMillis()-sent>5000)pending=-1;
            page=null;return;
        }
        slot=position(episode);
        if(slot<0)slot=Math.max(0,position(first()));
        Wagon.Page p=pages.get(slot);
        boolean fresh=page==null||p.id()!=episode||p.day()!=page.day();
        if(fresh){
            reset();
            outcome=p.day()>0;
            actor=p.first();
        }else if(p!=page){
            if(page.choice()!=p.choice()||!Arrays.equals(page.lines(),p.lines())||!Arrays.equals(page.after(),p.after())||
                !p.blocked().equals(page.blocked())||!Arrays.equals(page.options(),p.options())){
                boolean wasChoosing=review!=null||replies;
                reset();changed=wasChoosing;
            }
        }
        episode=p.id();page=p;
        if(pending>=0){
            int i=position(pending);
            if(i>=0&&pages.get(i).day()>0)pending=-1;
            else if(Util.getMillis()-sent>5000){changed=episode==pending;pending=-1;}
        }
    }

    /** Keep the manuscript intact on the page. Only quoted words belong
     * to the actor's mouth, including a second quote after stage directions. */
    private Part paragraph(String line,int width,int color,int row){
        String voice=row<0?"":page.voice(outcome,row,line);
        int who=voice.isBlank()?-1:page.speaker(outcome,row);
        return new Part(who,voice,book.spokenLines(line,width),who>=0?INK:color);
    }
    private void compose(int width,int rows){
        if(!paper.isEmpty()&&width==usedWidth&&rows==maxRows&&bookType==CampaignType.book())return;
        usedWidth=width;maxRows=rows;bookType=CampaignType.book();
        List<Part> parts=new ArrayList<>();
        if(review!=null){
            parts.add(paragraph(review.label(),width,INK,-1));
            if(!review.hint().isBlank())parts.add(paragraph(review.hint(),width,PINE,-1));
            if(!review.available())parts.add(paragraph(review.blocked(),width,RED,-1));
        }else if(page.day()<=0&&!page.blocked().isBlank()){
            parts.add(paragraph(pair(page),width,PINE,-1));
            parts.add(paragraph(page.blocked(),width,RED,-1));
        }else{
            if(outcome&&!page.selected().isBlank())
                parts.add(paragraph(page.selected(),width,PINE,-1));
            String[] lines=outcome?page.after():page.lines();
            for(int row=0;row<lines.length;row++)
                for(String line:lines[row].split("\\R"))if(!line.isBlank())parts.add(paragraph(line,width,BROWN,row));
        }
        // Never break across a turn of conversation when it could fit on
        // the next leaf. A longer turn still remains readable in full.
        List<List<Part>> built=new ArrayList<>();
        List<Part> sheet=new ArrayList<>();built.add(sheet);
        int filled=0;
        for(Part p:parts){
            int size=p.text().size();
            for(int start=0;start<size;start+=rows){
                int taken=Math.min(size-start,rows);
                if(filled+taken>rows){sheet=new ArrayList<>();built.add(sheet);filled=0;}
                if(taken==size)sheet.add(p);
                else sheet.add(new Part(p.who(),start==0?p.voice():"",p.text().subList(start,start+taken),p.color()));
                filled+=taken;
            }
        }
        paper=built;leaves=built.size();leaf=Math.min(leaf,leaves-1);paragraph=0;next=0;
    }
    private void focus(int which){paragraph=which;next=Long.MAX_VALUE;mute=true;}
    private String speak(List<Part> sheet){
        if(sheet.isEmpty())return "";
        long now=Util.getMillis();
        if(next>0&&now>=next&&paragraph+1<sheet.size()){paragraph++;next=0;}
        Part part=sheet.get(paragraph);
        if(next==0){
            int length=part.voice().length();
            if(length==0)for(String text:part.text())length+=text.length();
            next=now+Math.max(1450,part.who()>=0?length*181L+660:length*100L+480);
        }
        if(part.who()>=0)actor=part.who();
        if(mute){mute=false;return "";}
        return part.voice();
    }
    private String text(GuiGraphics g,int left,int top,int width,int height,boolean small){
        compose(width-12,height/(small?12:14));
        var sheet=paper.get(leaf);
        String voice=speak(sheet);
        int lines=0;
        for(Part p:sheet)lines+=p.text().size();
        if(lines==0)return "";
        int pitch=Math.min(small?14:16,height/lines);
        int gap=Math.min(small?4:8,(height-pitch*lines)/Math.max(1,sheet.size()-1));
        int inkHeight=lines*pitch+gap*(sheet.size()-1);
        // A two-line answer and a full exchange share the space beside
        // the face. Keep short excerpts near the actor's eye line.
        int start=top+(height-inkHeight)/3;
        for(int i=0;i<sheet.size();i++){
            var p=sheet.get(i);
            int turn=i,span=p.text().size()*pitch;
            boolean hover=p.who()>=0&&book.link(left,start,width,span,owner.guarded(()->focus(turn)));
            boolean current=i==paragraph&&p.who()>=0;
            if(current||hover)g.fill(left,start,left+width,start+span,hover?0x306b4928:0x197c5b2c);
            if(p.who()>=0){
                int colour=p.who()==page.first()?PINE:RED;
                if(current)g.fill(left,start+1,left+2,start+span-1,colour);
                Heraldries.shine(g,left+4,start+pitch/2,current?2:1,colour);
            }
            for(String row:p.text()){
                book.text(g,row,left+9,start+(pitch-10)/2,p.color());start+=pitch;
            }
            start+=gap;
        }
        return voice;
    }
    private void header(GuiGraphics g,int x,int y,int w){
        int primary=page==null?0:page.first();
        owner.act(x+6,y+4,31,16,"旅伴",false,"返回人物页",()->owner.open(false,primary));
        owner.act(x+39,y+4,31,16,"名录",false,"回到同车旅伴名录",owner::returnDirectory);
        owner.act(x+w-22,y+4,16,16,"×",false,"返回舆图",()->book.showPage(0));
        int start=x+76,right=x+w-27;
        if(pages.size()>1){
            int span=Math.max(36,book.measure("上一场")+6);
            owner.act(right-span,y+4,span,16,"下一场",false,hint(pages.get((slot+1)%pages.size())),()->rotate(1));
            right-=span+2;
            owner.act(right-span,y+4,span,16,"上一场",false,hint(pages.get(Math.floorMod(slot-1,pages.size()))),()->rotate(-1));
            right-=span+5;
        }
        String title=page==null?"同车夜话":Wagon.label(page.id());
        if(page!=null){
            String number=pages.size()>1?"  第 "+(slot+1)+"/"+pages.size()+" 场":"";
            String stamp=page.day()>0?"  第 "+page.day()+" 日":"";
            String full=title+"《"+page.title()+"》"+stamp+number;
            String shortTitle=page.title()+stamp+number;
            title=book.measure(full)<=right-start?full:book.measure(shortTitle)<=right-start?shortTitle:page.title()+number;
            book.info(start,y+4,right-start,16,hint(page),"点击原话重看，滚动鼠标翻页。");
        }
        owner.line(title,start,y+7,right-start,GOLD);
    }
    private void actor(GuiGraphics g,Campaign c,int left,int top,int width,int height,String voice){
        int labels=height>146&&page.day()<=0?32:17;
        int tall=height-labels;
        if(c.stories.vanished(actor)){
            ConversationActor.dismiss();
            owner.tracks(left,top,width,tall);
        }else ConversationPortrait.draw(g,c,false,actor,left,top,width,tall,voice);
        int baseline=top+tall+5;
        int a=page.first(),b=page.second(),half=width/2;
        for(int id:new int[]{a,b}){
            int x=left+(id==a?0:half),center=x+half/2;
            int color=id==a?PINE:RED;
            if(id==actor){
                g.fill(x+2,baseline-1,x+half-2,baseline+10,0x30a4793e);
                g.fill(x+2,baseline+10,x+half-2,baseline+11,color);
            }
            owner.middle(name(id),center,baseline,half-3,color);
            if(labels>20){
                String trust="信任 "+c.tales.links[id].trust;
                owner.middle(book.measure(trust)<=half-1?trust:Integer.toString(c.tales.links[id].trust),center,baseline+14,half-1,BROWN);
            }
        }
        book.info(left,top,width,height,hint(page));
    }
    private void options(GuiGraphics g,int left,int top,int width,int height){
        Stories.Option[] picks=page.options();
        if(picks.length==0)return;
        int step=Math.min(54,height/picks.length);
        int start=top+(height-step*picks.length)/2;
        for(int i=0;i<picks.length;i++){
            var answer=picks[i];
            int y=start+i*step,span=step-3;
            boolean hover=book.link(left,y,width,span,owner.guarded(()->{
                review=answer;replies=false;clear();
            }));
            boolean enabled=answer.available();
            int ink=enabled?INK:BROWN;
            g.fill(left,y,left+width,y+span,enabled?0x97674928:0x78674928);
            g.fill(left+1,y+1,left+width-1,y+span-1,!enabled?0xffdac8a6:hover?0xfff7dfb0:0xffebd7ac);
            Heraldries.shine(g,left+7,y+span/2,3,enabled?PINE:RED);
            var rows=book.spokenLines(answer.label(),width-18);
            String effect=enabled?answer.hint():answer.blocked();
            boolean details=!effect.isBlank()&&span>=rows.size()*12+16&&book.measure(effect)<=width-18;
            int n=y+(span-12*(rows.size()+(details?1:0)))/2+1;
            for(String row:rows){book.text(g,row,left+14,n,ink);n+=12;}
            if(details)book.text(g,effect,left+14,n,enabled?PINE:RED);
            if(hover)book.tip(answer.label(),answer.hint(),answer.blocked());
        }
    }
    private void navigation(int x,int y,int w,int h){
        int span=Math.max(26,book.measure("上页")+5);
        if(leaves>1){
            owner.act(x,y,span,h,"上页",false,"滚轮翻页",()->scroll(-1));
            owner.act(x+w-span,y,span,h,"下页",false,"滚轮翻页",()->scroll(1));
            owner.middle((leaf+1)+"/"+leaves,x+w/2,y+(h-10)/2,w-2*span-1,BROWN);
        }else{
            String tag=page.day()>0?"回看":page.blocked().isBlank()?Wagon.label(page.id()):"暂不可谈";
            owner.middle(tag,x+w/2,y+(h-10)/2,w,page.day()>0?BROWN:page.blocked().isBlank()?PINE:RED);
        }
    }
    private void bar(int left,int y,int card,int right,int width,int h){
        int base=y+(h-10)/2;
        if(review!=null&&leaf==leaves-1){
            Stories.Option answer=review;
            if(answer.available()){
                owner.act(left,y,card,h,"确认答复",true,answer.hint(),()->{
                    int target=episode;
                    pending=target;sent=Util.getMillis();reset();
                    Net.send("wagon",target,answer.packet());
                });
            }else owner.middle("条件未足",left+card/2,base,card,RED);
            owner.act(right,y,width,h,"返回选项",false,"不作选择",()->{replies=true;review=null;clear();});
        }else if(replies){
            owner.middle("你的答复",left+card/2,base,card,PINE);
            owner.act(right,y,width,h,"返回原话",false,"继续阅读",()->replies=false);
        }else if(pending>=0){
            owner.middle("等候回音",right+width/2,base,width,BROWN);
        }else{
            navigation(left,y,card,h);
            if(review!=null||leaf<leaves-1){
                owner.act(right,y,width,h,"继续",true,"阅读下一页",()->scroll(1));
            }else if(page.day()>0){
                String s=outcome?"重读前文":"查看回应";
                owner.act(right,y,width,h,s,true,hint(page),()->{outcome=!outcome;clear();});
            }else if(ready(page)){
                int leftSpace=changed?width/2:0;
                if(changed)owner.middle("请重新核对",right+leftSpace/2,base,leftSpace-3,RED);
                owner.act(right+leftSpace,y,width-leftSpace,h,"答复 "+page.options().length,true,
                    "查看所有答复",()->{changed=false;replies=true;});
            }else owner.act(right,y,width,h,"返回名录",false,page.blocked(),owner::returnDirectory);
        }
    }
    void draw(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        snapshot(c);
        header(g,x,y,w);
        if(page==null){
            ConversationActor.dismiss();
            owner.middle("暂无夜话",x+w/2,y+h/2,w-24,BROWN);
            owner.act(x+w/2-44,y+h-28,88,18,"返回名录",false,"",owner::returnDirectory);
            return;
        }
        boolean small=h<195||w<380;
        int top=y+(small?29:34),btn=small?16:19,base=y+h-(small?6:10)-btn;
        int left=x+10,card=Math.min(145,Math.max(90,w*29/100));
        int right=left+card+(small?11:16),width=x+w-right-10,body=base-top-(small?4:8);
        g.fill(right-6,top,right-5,top+body,0x5c674527);
        g.fill(right-5,top,right-4,top+body,0x74fff7d8);
        String voice="";
        if(replies)options(g,right,top,width,body);
        else voice=text(g,right,top,width,body,small);
        actor(g,c,left,top,card,body,voice);
        bar(left,base,card,right,width,btn);
    }
}
