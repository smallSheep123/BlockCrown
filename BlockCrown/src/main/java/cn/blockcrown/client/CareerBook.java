package cn.blockcrown.client;

import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Career;
import cn.blockcrown.sim.ServicePath;
import net.minecraft.client.gui.GuiGraphics;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import static cn.blockcrown.client.PeopleBook.*;

/** The seven commissions, read directly from the active campaign. Buttons on
 * this sheet only navigate. Existing order and petition pages do the signing. */
final class CareerBook {
    private final CampaignScreen book;
    private ServicePath.Card card;
    private Campaign owner;
    private GuiGraphics g;
    CareerBook(CampaignScreen screen){book=screen;}
    private void line(String text,int x,int y,int room,int ink){
        book.text(g,book.fit(text,room),x,y,ink);
        if(book.measure(text)>room)book.info(x,y,room,11,text);
    }
    private void meter(ServicePath.Meter m,int x,int y,int w,int h){
        int bar=y+h-3,ink=m.met()?PINE:RED;
        int fill=(int)((long)w*Math.min(m.have(),m.need())/m.need());
        g.fill(x,bar,x+w,bar+2,0x4c66412b);
        g.fill(x,bar,x+fill,bar+2,ink);
        String label=m.text();
        if(book.measure(label)>w&&m.met())label=m.label()+"达标";
        book.middle(g,book.fit(label,w),x+w/2,y+(h-13)/2,ink);
        String tip=switch(m.stat()){
            case SIEGES->"攻城、守城与远征的合计，主动撤军不计";
            case BATTLES->"实战或自动指挥，主动撤军不计";
            case MERIT->"每战最多 9 点。亲手击倒每 3 人多 1 点，至多 2 点。截刀护援另计。";
            case STANDING->"当前声望与受衔门槛";
        };
        book.info(x,y,w,h,m.label()+"已有 "+m.have()+m.unit()+"，要求 "+m.need()+m.unit()+(m.met()?"，已达成":"，还差 "+(m.need()-m.have())+m.unit()),tip);
    }
    private void link(ServicePath.Link action,int x,int y,int width,int height,boolean primary,Consumer<ServicePath.Link> select){
        var snapshot=card;
        book.button(g,x,y,width,height,action.title(),primary,action.hint(),()->{
            if(card==snapshot)select.accept(action);
        });
    }
    void draw(GuiGraphics gui,Campaign c,int x,int y,int w,int h,int grade,IntConsumer choose,
              Consumer<ServicePath.Link> select){
        g=gui;
        if(c!=owner||card==null||card.grade()!=grade){owner=c;card=ServicePath.read(c,grade);}
        int tab=h<125?15:h<157?17:20,bh=h<125?15:h<157?17:20;
        int bottom=y+h-bh;
        for(int i=0;i<7;i++){
            int n=i+1,left=x+i*w/7,right=x+(i+1)*w/7-1;
            boolean current=n==c.career.rank&&!c.career.rebel();
            book.button(g,left,y,right-left,tab,Career.RANK[n],grade==n,
                current? "现职为"+Career.RANK[n]:"查看"+Career.RANK[n]+"的条件与权限",()->choose.accept(n));
            if(current)g.fill(left+2,y+tab-2,right-2,y+tab,grade==n?GOLD:PINE);
        }
        int top=y+tab+2,room=bottom-top-2;
        int unit=room/5;
        int titleY=top+(unit-9)/2;
        String label=Career.RANK[grade]+"（"+card.status()+"）";
        int width=book.measure(label)+6;
        line(label,x+1,titleY,w/2-3,PINE);
        line(card.pay(),Math.max(x+width,x+w-book.measure(card.pay())-1),titleY,w-width-2,BROWN);
        int count=card.marks().size(),meterY=top+unit;
        if(count==0){
            g.fill(x,meterY,x+w,meterY+unit,0x1e79512e);
            line(card.condition(),x+3,meterY+(unit-9)/2,w-6,INK);
        }else for(int i=0;i<count;i++){
            int left=x+i*w/count,right=x+(i+1)*w/count;
            meter(card.marks().get(i),left+2,meterY,right-left-4,unit);
        }
        int rights=top+2*unit+(unit-9)/2;
        line(card.rights(),x+2,rights,w-4,INK);
        line(card.award(),x+2,rights+unit,w-4,BROWN);
        int foot=top+4*unit;
        g.fill(x,foot,x+w,bottom-2,0x23785430);
        line(card.note(),x+3,foot+(bottom-foot-11)/2,w-6,PINE);
        int b=w/3;
        link(card.next(),x,bottom,b-2,bh,true,select);
        link(card.duty(),x+b,bottom,b-2,bh,false,select);
        link(card.history(),x+2*b,bottom,w-2*b,bh,false,select);
    }
}
