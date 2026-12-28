package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Deployment;
import cn.blockcrown.sim.Lineup;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import static cn.blockcrown.client.PeopleBook.*;

/** Encounter-local draft, independent of the standing orders in B. */
final class BattleBrief {
    private static final int[][] CHOICES={{},
        {Lineup.CHARGE,Lineup.FOLLOW,Lineup.WALL,Lineup.HOLD,Lineup.LOOSE},
        {Lineup.CHARGE,Lineup.FOLLOW,Lineup.HOLD,Lineup.LOOSE},
        {Lineup.CHARGE,Lineup.FOLLOW,Lineup.HOLD,Lineup.WHEEL}};
    private final CampaignScreen book;
    private final String[] officers=new String[4];
    private Campaign c;
    private Deployment.Brief view;
    private GuiGraphics g;
    private long sent;
    private int draft,revision,x,span,button,right;
    BattleBrief(CampaignScreen book){this.book=book;}
    boolean available(Campaign state){return Deployment.available(state);}
    boolean active(Campaign state){
        if(c==null)return false;
        if(c!=state||!available(state)){close();return false;}
        return true;
    }
    void close(){view=null;c=null;sent=0;revision++;}
    void open(Campaign state){
        close();view=Deployment.preview(state);
        if(view==null)return;
        c=state;draft=Deployment.defaults(c,view);
        for(int k=1;k<=3;k++){
            var officer=c.lineup.leading(c,k);
            officers[k]=officer==null?"亲领":officer.name+(officer.id==c.lineup.leader(k)?"领队":"代领");
        }
    }
    private void line(String s,int a,int b,int width,int color){
        book.text(g,book.fit(s,width),a,b,color);
        if(book.measure(s)>width)book.info(a,b,width,11,s);
    }
    private void action(int a,int b,int width,int height,String label,boolean active,boolean allowed,String hint,Runnable call){
        int stamp=revision;
        boolean ok=allowed&&sent==0;
        book.button(g,a,b,width,height,label,ok&&active,hint,()->{
            if(stamp!=revision||!ok||sent!=0)return;
            revision++;call.run();
        });
        if(!ok)g.fill(a+1,b+1,a+width-1,b+height-1,0x5f251812);
    }
    private static String count(String label,int n){return label+" "+n+" 人";}
    private String own(int role){return count(Campaign.UNITS[role],c.troops[role]);}
    private boolean mixed(){return c.troops[0]>0&&c.troops[1]>0;}
    private int reserve(int room){
        int ordinary=Math.min(132,room*31/100);
        if(!mixed())return ordinary;
        int need=book.measure(own(1))+book.measure(own(0))+16;
        int label=0;
        for(int order:CHOICES[Lineup.FOOT])label=Math.max(label,book.measure(Lineup.name(order)));
        // Leave the whole order label clickable, even with the widest font.
        return Math.min(Math.max(ordinary,need),room+2-CHOICES[Lineup.FOOT].length*(label+6));
    }
    /** Each count occupies its own column. Keep the number next to its unit
     * and shrink only the padding if a resource pack uses unusually wide digits. */
    private int columns(int from,int end,int y,int firstInk,String... cells){
        int n=cells.length,room=end-from;
        int ink=0;
        for(String cell:cells)ink+=book.measure(cell);
        if(ink+6*(n-1)>room){
            ink=0;
            for(int i=0;i<n;i++){
                cells[i]=cells[i].replace(" ","");
                ink+=book.measure(cells[i]);
            }
        }
        int gap=room-ink,last=from,at=from;
        for(int i=0;i<n;i++){
            int width=book.measure(cells[i]);
            if(gap<3*(n-1)){
                at=from+room*i/n;width=room/n-3;
            }else if(i>0)at=last+gap*i/(n-1)-gap*(i-1)/(n-1);
            if(i>0){
                int rule=(at+last)/2;
                g.fill(rule,y,rule+1,y+9,0x735f3b23);
            }
            line(cells[i],at,y,width,i==n-1?INK:firstInk);
            last=at+width;
        }
        return at;
    }
    private void orders(int group,int b,int bar){
        int n=Lineup.count(c,group);
        g.fill(x,b,right,b+bar-1,group%2==0?0x15714b27:0x22714b27);
        int offset=(bar-22)/2;
        if(group==Lineup.FOOT&&mixed())columns(x+3,x+span-4,b+offset,INK,own(1),own(0));
        else{
            int role=group==Lineup.FOOT&&c.troops[0]>0?0:group;
            line(own(role),x+3,b+offset,span-7,n==0?BROWN:INK);
        }
        line(n==0?"无人":officers[group],x+3,b+offset+11,span-7,n==0?BROWN:PINE);
        int start=x+span,total=right-start+2,len=CHOICES[group].length;
        int height=Math.min(22,bar-5);
        for(int j=0;j<len;j++){
            int choice=CHOICES[group][j],a=start+total*j/len,to=start+total*(j+1)/len;
            boolean ok=n>0&&Deployment.permits(c,view,group,choice);
            String reason=n==0?"本队无人":!ok?"狭道下马，不能包抄":Lineup.detail(choice);
            action(a,b+(bar-height)/2,to-a-2,height,Lineup.name(choice),
                Deployment.order(draft,group)==choice,ok,Lineup.division(group)+"，"+reason,()->{
                    int shift=3*(group-1);
                    draft=(draft&~(7<<shift))|(choice<<shift);
                });
        }
    }
    void draw(GuiGraphics graphics,Campaign state,int a,int b,int w,int h){
        if(!active(state))return;
        g=graphics;x=a+7;right=a+w-7;span=reserve(right-x);
        if(sent!=0&&Util.getMillis()-sent>5000)sent=0;
        Heraldries.vellum(g,a,b,w,h);
        g.renderOutline(a,b,w,h,0xff9b743e);
        g.fill(a+1,b+1,a+w-1,b+21,RED);
        book.text(g,"临阵布置",x+2,b+6,CREAM);
        boolean narrow=view.field().choke();
        String terrain=narrow?"狭道，骑兵下马":view.field().files()<=5?"坡地，窄阵":"开阔地";
        int marker=x+Math.max(84,book.measure("临阵布置")+12);
        int once=right-book.measure("仅此一战")-3;
        line(terrain,marker,b+6,once-marker-6,GOLD);
        book.text(g,"仅此一战",once,b+6,GOLD);
        int support=c.career.support(c),enemyY=b+(h<198?25:30);
        book.text(g,"敌军",x+3,enemyY,RED);
        int at=columns(x+10+book.measure("敌军"),right-3,enemyY,RED,
            count(Lineup.division(Lineup.FOOT),view.enemyFoot()),count(Lineup.division(Lineup.BOW),view.enemyArchers()),
            count(Lineup.division(Lineup.HORSE),view.enemyHorse()),support>0?count("援兵",support):count("本队",c.count()));
        if(support>0){
            var wing=c.career.reinforcement(c);
            String ranks=c.parties.get(c.career.attached).name+" "+c.career.vanguard(c)+" 人";
            if(wing!=null)ranks+="，"+wing.name+" "+Math.min(8,wing.count)+" 人";
            book.info(at,enemyY,right-at,11,ranks,"开局军令只给本队。援兵仍听原有指挥。");
        }
        button=h<198?15:20;
        int bottom=b+h-button-6,gap=h<198?4:7;
        int split=bottom-button-gap,first=enemyY+(h<198?13:19),area=split-first-gap;
        for(int k=1;k<=3;k++){
            int y=first+(k-1)*area/3;
            orders(k,y,first+k*area/3-y);
        }
        boolean separate=Deployment.rear(draft),allowed=Deployment.split(c);
        int size=Math.min((right-x)*34/100,110);
        String tip="民兵留后守住出发点，仍会交战和受伤。首道步卒或全军手令后合队。";
        action(x,split,size,button,separate?"民兵留后":"民兵随队",separate,allowed,
            allowed?tip:"须同时有步兵和民兵才能分兵",()->draft=Deployment.toggleRear(draft));
        String hint=!allowed?"分兵须有步兵和民兵":separate?"步卒或全军受令后合队":"可分兵守住后方";
        line(hint,x+size+7,split+(button-9)/2,right-x-size-9,separate?PINE:BROWN);
        if(allowed)book.info(x+size+5,split,right-x-size-5,button,tip);
        int unit=(right-x-6)/3;
        action(x,bottom,unit,button,"返回",false,true,"不改常令，回到遭遇",this::close);
        action(x+unit+3,bottom,unit,button,"恢复常令",false,true,"恢复军伍中保存的部署",
            ()->draft=Deployment.defaults(c,view));
        int atRight=x+(unit+3)*2;
        int seal=Deployment.ticket(c,view,draft),packed=draft;
        action(atRight,bottom,right-atRight,button,sent==0?"部署上阵":"正在集结",true,seal>=0,
            "按本页军令亲自上阵。军伍中的常令不变。",()->{sent=Util.getMillis();Net.send("sortie",packed,seal);});
    }
}
