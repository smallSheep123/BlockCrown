package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.RoadDuty;
import cn.blockcrown.sim.RoadDuty.Offer;
import net.minecraft.client.gui.GuiGraphics;
import java.util.ArrayList;
import java.util.Locale;
import static cn.blockcrown.sim.RoadDuty.*;

/** A page inside the register. An inspection never spends a receipt, advances
 * a rider or starts an expedition. The confirmation echoes the quoted token. */
final class RoadBook {
    private static final int INK=0xff38281a, MUTE=0xff755133, RED=0xff883323, GREEN=0xff275433;
    private static final String[] TAB={"","原军令","截敌","押粮","交粮","补交","放弃送粮"};
    private final CampaignScreen book;
    private final Offer[] quotes=new Offer[DECLINE+1];
    private Campaign owner;
    private int page,mode,total,confirm;
    private boolean active;
    private record Row(String text,int color,String value,String note){
        Row(String text,int color){this(text,color,"","");}
    }
    private final ArrayList<Row> lines=new ArrayList<>();
    RoadBook(CampaignScreen book){this.book=book;}
    boolean active(){return active;}
    void close(){active=false;confirm=page=0;}
    boolean scroll(double amount){
        if(!active)return false;
        page=Math.max(0,Math.min(total-1,page-(int)Math.signum(amount)));
        return true;
    }
    private void pick(int choice){mode=choice;page=confirm=0;}
    private void cache(Campaign c){
        if(owner==c)return;
        owner=c;
        var duty=c.career.roads;
        java.util.Arrays.fill(quotes,null);
        if(duty.carrying()){
            quotes[DELIVER]=duty.receipt(c,false);
            quotes[DECLINE]=duty.receipt(c,true);
        }else if(RoadDuty.choices(c)){
            quotes[LOCAL]=duty.offer(c,LOCAL);
            if(quotes[LOCAL].available()){
                if(c.career.rank<5)quotes[FRONT]=duty.offer(c,FRONT);
                quotes[GRAIN]=duty.offer(c,GRAIN);
            }
        }
        if(!active)return;
        if(mode<=0||quotes[mode]==null||mode<=GRAIN&&!optional(c)&&!hungry(c))close();
        else if(confirm!=0&&confirm!=quotes[mode].token())confirm=page=0;
    }
    private boolean live(int i){return quotes[i]!=null&&quotes[i].available();}
    boolean optional(Campaign c){cache(c);return live(FRONT)||live(GRAIN);}
    boolean hungry(Campaign c){cache(c);return quotes[GRAIN]!=null&&quotes[GRAIN].site()>=0&&!live(GRAIN);}
    String shortage(Campaign c){
        cache(c);
        var q=quotes[GRAIN];
        return q==null?"":c.career.roads.briefing(c,q)+" "+q.blocked();
    }
    void inspect(Campaign c,int selection){
        cache(c);
        if(quotes[selection]==null)return;
        active=true;pick(selection);
    }
    /** Reflow actual advances in both campaign fonts. No clipped dialogue;
     * overflow is paged, not reduced to an unreadable point size. */
    private void wrap(String input,int width,int color){
        String s=input.strip();
        while(!s.isEmpty()){
            int cut=0;
            while(cut<s.length()){
                int next=cut+Character.charCount(s.codePointAt(cut));
                if(cut>0&&book.measure(s.substring(0,next))>width)break;
                cut=next;
            }
            while(cut>1&&cut<s.length()&&("，。！？：”）·".indexOf(s.charAt(cut))>=0||
                    "“（".indexOf(s.charAt(cut-1))>=0))cut--;
            lines.add(new Row(s.substring(0,cut).stripTrailing(),color));
            s=s.substring(cut).stripLeading();
        }
    }
    private String name(Campaign c,int id){
        if(id==DELIVER)return c.career.roads.phase()==SALVAGE?"补交":"交粮";
        return id==DECLINE?"放弃送粮":TAB[id];
    }
    private void tabs(GuiGraphics g,Campaign c,int x,int y,int w){
        int n=0;
        for(int i=1;i<=DECLINE;i++)if(quotes[i]!=null)n++;
        int slot=0;
        for(int i=1;i<=DECLINE;i++){
            Offer q=quotes[i];
            if(q==null)continue;
            int xx=x+slot*w/n,ww=x+(++slot)*w/n-xx-1,id=i;
            String label=name(c,id)+(q.available()||i==DELIVER?"":"（暂缺）");
            String hint=!q.available()?q.blocked():i>=DELIVER?c.career.roads.cost(c,i==DECLINE):
                    c.career.roads.description(c,q);
            book.button(g,xx,y,ww,17,label,mode==i,hint,()->pick(id));
        }
    }
    private void issue(Campaign c,RoadDuty d,Offer q,int width){
        if(confirm==0){
            wrap(d.introduction(c,quotes[GRAIN]),width,INK);
            wrap(d.briefing(c,q),width,q.available()?INK:RED);
        }else wrap(d.dutyName(c,q),width,INK);
        wrap(d.description(c,q),width,q.available()?GREEN:RED);
        if(!q.available())return;
        String terms="获胜基础军功 +"+q.credit()+" 点"+(mode==GRAIN?"，车上面包 "+c.cargo[0]+" 份，每日消耗 "+c.dailyFood()+" 份":"");
        wrap(terms,width,MUTE);
        if(q.site()>=0){
            var site=c.sites.get(q.site());
            wrap(site.name+ "粮道，到拦截处约 "+q.hours()+" 小时"+
                (mode==GRAIN?"，当地面包 "+site.stock[0]+" 份":""),width,MUTE);
        }
        wrap(String.format(Locale.ROOT,"我军战力 %.2f 点，敌方战力 %.2f 点（浮动 %.2f–%.2f 点）",
                RoadDuty.own(c),RoadDuty.enemy(q),RoadDuty.low(q),RoadDuty.high(q)),width,INK);
    }
    private void entry(String label,String value){entry(label,value,"",INK);}
    private void entry(String label,String value,String hint,int color){
        lines.add(new Row(label,color,value,hint));
    }
    private void receive(Campaign c,RoadDuty d,Offer q,int width){
        boolean shortLoad=d.shortfall(c)>0;
        if(mode==DELIVER&&!q.available()){
            wrap(c.here==d.destination()?d.atStore(c):d.introduction(c),width,INK);
            wrap(q.blocked(),width,shortLoad||d.left(c)<=0?RED:MUTE);
        }
        var site=c.sites.get(d.destination());
        entry("送到",site.name);
        if(mode==DELIVER)entry("要交","面包 "+LOAVES+" 份");
        entry("车上","面包 "+c.cargo[0]+" 份",mode==DELIVER&&d.boughtHere(c)>0?"本地购入的不能交":"",shortLoad?RED:INK);
        if(mode==DELIVER)entry("自己留",c.dailyFood()+" 份，够吃一天");
        entry("期限","还剩 "+d.remaining(c),"",d.left(c)<=0?RED:INK);
        if(mode==DECLINE){
            wrap(d.cost(c,true),width,RED);
            if(!q.available())wrap(q.blocked(),width,RED);
            return;
        }
        if(!q.available())return;
        int old=c.war.morale(q.site()),rise=d.recovery(c),pay=d.reward();
        String gain=pay>0?"+"+pay+" 点":"不变";
        entry("守军士气",rise>0?"+"+rise+" 点":"不变",site.guards()>0?
                rise>0?"从 "+old+" 点升至 "+(old+rise)+" 点":"现有 "+old+" 点":"此地没有守军",rise>0?GREEN:MUTE);
        entry("军功",gain,"用于晋升",pay>0?GREEN:MUTE);
        entry("威望",gain,"可用于调兵。声望不变。",pay>0?GREEN:MUTE);
        
            
            
            
            
        
        
        
            
            
            
        
    }
    boolean draw(GuiGraphics g,Campaign c,int x,int y,int w,int h){
        if(!active)return false;
        cache(c);
        if(!active)return false;
        var d=c.career.roads;
        Offer q=quotes[mode];
        tabs(g,c,x,y,w);
        boolean shipping=mode>=DELIVER,decline=mode==DECLINE;
        int top=y+20,bottom=y+h-18,width=w-10,area=bottom-top-2;
        int n=Math.max(1,area/(shipping?10:12));
        lines.clear();
        if(shipping)receive(c,d,q,width);else issue(c,d,q,width);
        total=Math.max(1,(lines.size()+n-1)/n);
        page=Math.max(0,Math.min(page,total-1));
        int start=page*n,used=Math.min(n,lines.size()-start),pitch=Math.min(18,area/Math.max(1,used));
        int yy=top+(area-used*pitch)/2+(pitch-10)/2;
        g.fill(x+2,top-1,x+w-2,top,0x60825430);
        for(int i=0;i<used;i++){
            Row line=lines.get(start+i);
            int baseline=yy+i*pitch;
            if(line.value().isEmpty()){
                book.text(g,line.text(),x+5,baseline,line.color());
                continue;
            }
            int span=Math.min(width,384),a=x+(w-span)/2,b=a+span;
            int end=b-4-book.measure(line.value());
            if((i&1)==0)g.fill(a,baseline-1,b,baseline+Math.min(10,pitch-1),0x16745127);
            book.text(g,line.text(),a+4,baseline,MUTE);
            book.text(g,line.value(),end,baseline,line.color());
            if(!line.note().isEmpty()){
                int note=a+Math.max(49,book.measure(line.text())+12);
                if(note+book.measure(line.note())+5<=end)book.text(g,line.note(),note,baseline,MUTE);
                else book.info(a,baseline,span,10,line.text()+" "+line.value(),line.note());
            }
        }
        g.fill(x+2,bottom-2,x+w-2,bottom-1,0x60825430);
        boolean last=page==total-1;
        int back=w>=380?84:67,next=x+back+3;
        String cancel=confirm!=0?"重看":shipping?"返回军籍":"我再看看";
        book.button(g,x,bottom,back,17,cancel,false,shipping?"不扣面包":"不领军令，今日仍可再来",()->{
            if(confirm==0)close();else pick(mode);
        });
        if(total>1){
            int bw=Math.min(73,w/4);
            book.button(g,next,bottom,bw,17,(page>0?"上页 ":"下页 ")+(page+1)+"/"+total,false,
                    "滚动鼠标逐页阅读",()->page=page==0?1:page-1);
            next+=bw+3;
        }
        if(!last){
            book.button(g,next,bottom,x+w-next,17,"继续阅读",true,null,()->page++);
        }else if(!q.available()){
            boolean travel=shipping&&q.site()>=0&&c.here!=q.site()&&c.career.attached<0;
            book.button(g,next,bottom,x+w-next,17,travel?"前往"+c.sites.get(q.site()).name:"返回",travel,q.blocked(),
                    ()->{close();if(travel)book.go(q.site());});
        }else{
            String label=confirm!=0?decline?"确认放弃":shipping?"确认交粮":"确认领令":
                decline?TAB[DECLINE]:shipping?"交面包 5 份":d.dutyName(c,q);
            int chosen=mode,agreed=confirm;
            book.button(g,next,bottom,x+w-next,17,label,!decline,
                    shipping?d.cost(c,decline):d.description(c,q),()->{
                if(owner!=c||!active||mode!=chosen)return;
                if(agreed==0){confirm=q.token();page=0;return;}
                if(agreed!=q.token()||agreed!=confirm)return;
                close();book.showPage(CampaignScreen.MAP);Net.send("road",q.mode(),q.token());
            });
        }
        return true;
    }
}
