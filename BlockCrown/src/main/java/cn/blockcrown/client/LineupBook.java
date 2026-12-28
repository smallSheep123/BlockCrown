package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Lineup;
import cn.blockcrown.sim.Roster.Man;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import java.util.List;
import static cn.blockcrown.sim.Lineup.*;
import static cn.blockcrown.client.PeopleBook.*;

/** A standing order is saved only with its captain, in one command. Each
 * division has its own draft so a portrait spin can never change the roster. */
final class LineupBook {
    private final CampaignScreen book;
    private final int[] nominee=new int[4],order=new int[4];
    private final List<List<Man>> candidates=new java.util.ArrayList<>(4);
    private final Man[] acting=new Man[4],original=new Man[4];
    private Campaign c;
    private GuiGraphics g;
    private int group=FOOT,edition,pending,fx,fy,fw,fh;
    private long sent;
    private float yaw;
    LineupBook(CampaignScreen book){this.book=book;}
    void open(Campaign state,int selected){
        c=null;pending=0;yaw=0;edition++;
        Man m=state.roster.get(state,selected);
        group=m==null?FOOT:group(m.role);
        refresh(state);
        if(eligible(m,group)&&nominee[group]==0)nominee[group]=m.id;
    }
    void consider(Man m){
        int post=cn.blockcrown.sim.Barracks.leader(c,m);
        if(post>0)group=post;
        else if(eligible(m,group))nominee[group]=m.id;
    }
    private void refresh(Campaign state){
        if(c==state){
            if(pending!=0&&Util.getMillis()-sent>5000)pending=0;
            return;
        }
        var prior=c;c=state;
        candidates.clear();candidates.add(List.of());
        for(int k=FOOT;k<=HORSE;k++){
            candidates.add(candidates(c,k));
            original[k]=c.roster.get(c,c.lineup.leader(k));
            acting[k]=c.lineup.leading(c,k);
            if(prior==null||k==pending||prior.lineup.leader(k)!=c.lineup.leader(k)||
                    prior.lineup.order(k)!=c.lineup.order(k)||
                    nominee[k]!=0&&nominee[k]!=c.lineup.leader(k)&&!eligible(c.roster.get(c,nominee[k]),k))reset(k);
        }
        pending=0;
    }
    private void reset(int k){nominee[k]=c.lineup.leader(k);order[k]=c.lineup.order(k);}
    private boolean draft(int k){return nominee[k]!=c.lineup.leader(k)||order[k]!=c.lineup.order(k);}
    private int position(){
        int index=0;
        for(Man m:candidates.get(group)){
            index++;
            if(m.id==nominee[group])return index;
        }
        return nominee[group]==0?0:-1;
    }
    private Runnable once(Runnable run){
        int version=edition;
        return ()->{if(version==edition&&pending==0){edition++;run.run();}};
    }
    void spin(int n){yaw=(yaw+30*n)%360;}
    void step(int n){
        if(c==null||pending!=0)return;
        List<Man> pool=candidates.get(group);
        int pos=position();
        int at=pos<0?0:Math.floorMod(pos+n,pool.size()+1);
        nominee[group]=at==0?0:pool.get(at-1).id;
        yaw=0;edition++;
    }
    void scroll(double a,double b,double amount){
        if(a>=fx&&a<fx+fw&&b>=fy&&b<fy+fh)spin(amount>0?1:-1);
        else step(amount>0?-1:1);
    }
    private void line(String s,int a,int b,int width,int color){
        book.text(g,book.fit(s,width),a,b,color);
        if(book.measure(s)>width)book.info(a,b,width,10,s);
    }
    private void middle(String s,int a,int b,int width,int color){
        book.middle(g,book.fit(s,width),a+width/2,b,color);
    }
    private void division(int k,int x,int y,int w,int h){
        boolean select=k==group;
        boolean hover=book.link(x,y,w,h,once(()->{group=k;yaw=0;}));
        g.fill(x,y,x+w,y+h,select?0xff745632:0x7675512b);
        g.fill(x+1,y+1,x+w-1,y+h-1,select?0xff354b43:hover?0xfff0d79f:0xffdcc393);
        int line=h>=53?3:2,pitch=Math.min(17,(h-4)/line);
        int start=y+(h-(line-1)*pitch-10)/2;
        middle(Lineup.division(k)+" "+count(c,k)+" 人",x+1,start,w-2,select?CREAM:INK);
        middle(name(c.lineup.order(k)),x+1,start+pitch,w-2,select?GOLD:BROWN);
        Man leader=acting[k];
        String command=leader==null?"亲领":leader.name+(leader==original[k]?"":"代领");
        if(line==3)middle(command,x+2,start+pitch*2,w-4,select?CREAM:INK);
        if(draft(k))Heraldries.shine(g,x+w-5,y+6,3,select?GOLD:RED);
        if(hover)book.tip(Lineup.division(k)+"共 "+count(c,k)+" 人，"+command,
            "当前命令为"+name(c.lineup.order(k)),draft(k)?"尚有改动未确认":"仅供亲自参加的野战",
            k==FOOT?"民兵和步兵同属步卒":"战中下令随时接替开局军令");
    }
    private void portrait(Man shown,boolean compact){
        if(shown!=null){
            ConversationPortrait.inspect(g,c,shown,shown.role,shown.issued(c),fx,fy,fw,fh,yaw,"");
            int bonus=Discipline.initiative(shown.fights),skill=Discipline.code(shown);
            book.info(fx,fy,fw,fh,shown.name+"（"+Campaign.UNITS[shown.role]+"）"+(skill==0?"":"，专修"+Discipline.name(skill)),
                "参战 "+shown.fights+" 场，击倒 "+shown.kills+" 人",
                "野战领队时，同队其他士兵提前 "+bonus+" 刻行动",
                "袖上一道为熟手，两道为老手，右肩纹记为专修。",
                "双肩金结为实授，单肩布结为代领。确认任命后佩戴。",
                "自动指挥时每名队友战力 +"+(bonus>1?"0.06":"0.03")+" 点，最多 4 人",
                "左右键转身，上下键更换人选");
        }else{
            g.fill(fx,fy,fx+fw,fy+fh,0xff6b512c);
            g.fill(fx+1,fy+1,fx+fw-1,fy+fh-1,0xff3c4134);
            int crest=Math.min(60,Math.min(fh-30,fw-14));
            Heraldries.shield(g,fx+fw/2,fy+(fh-17)/2,c.gear.color,crest);
            middle(count(c,group)>0?"亲领":"空缺",fx,fy+fh-16,fw,GOLD);
            book.info(fx,fy,fw,fh,"不任命队长时亲自带队","参战满 "+MIN_FIGHTS+" 场的在队兵员可领队");
        }
        int x=fx,y=fy+fh+3,a=compact?16:20,h=compact?16:18;
        int n=candidates.get(group).size(),at=position();
        if(n>0||at<0){
            book.button(g,x,y,a,h,"‹",false,"前一位，可切回亲领",once(()->step(-1)));
            middle(at<0?"代领":(at+1)+"/"+(n+1),x+a,y+(h-10)/2,fw-a*2,INK);
            book.button(g,x+fw-a,y,a,h,"›",false,"后一位，可切回亲领",once(()->step(1)));
        }else middle("无熟手",x,y+(h-10)/2,fw,BROWN);
    }
    private void option(int x,int y,int w,int h,int command){
        book.button(g,x,y,w,h,name(command),order[group]==command,detail(command),once(()->order[group]=command));
    }
    private void orders(int x,int y,int width,int height){
        int cell=(width-4)/3;
        option(x,y,cell,height,CHARGE);option(x+cell+2,y,cell,height,FOLLOW);
        option(x+2*cell+4,y,width-2*cell-4,height,HOLD);
        int lower=y+height+2;
        if(group==FOOT){
            int half=(width-2)/2;
            option(x,lower,half,height,WALL);option(x+half+2,lower,width-half-2,height,LOOSE);
        }else option(x,lower,width,height,group==BOW?LOOSE:WHEEL);
    }
    private void commit(int x,int y,int w,int h,String why){
        int k=group,id=nominee[k],plan=order[k];
        int reset=Math.max(40,w/3);
        book.button(g,x,y,reset,h,"还原",false,"撤回本队未确认的改动",once(()->reset(k)));
        String label=pending!=0?"等待确认":!draft(k)?"已部署":why.isEmpty()?"确认部署":"暂不可用";
        String tip=why.isEmpty()?"只改本队开局军令与队长，不耗军饷或经验":why;
        int packet=c.lineup.ticket(k,plan);
        book.button(g,x+reset+3,y,w-reset-3,h,label,why.isEmpty(),tip,once(()->{
            if(!why.isEmpty()||!c.lineup.blocked(c,k,id,plan).isEmpty()||c.lineup.ticket(k,plan)!=packet)return;
            pending=k;sent=Util.getMillis();Net.send("lineup",id,packet);
        }));
    }
    void draw(GuiGraphics gui,Campaign state,int x,int y,int w,int h){
        g=gui;refresh(state);edition++;
        boolean compact=h<171||w<397;
        int nav=Math.min(117,w*22/100),gap=compact?5:10;
        for(int k=FOOT;k<=HORSE;k++){
            int u=y+h*(k-1)/3,v=y+h*k/3;
            division(k,x,u,nav,v-u-(k==HORSE?0:3));
        }
        int n=group,bh=compact?16:19;
        fx=x+nav+gap;fw=Math.min(148,w/4);fy=y;fh=h-(compact?19:21);
        boolean reserved=nominee[n]!=0&&nominee[n]==c.lineup.leader(n)&&!eligible(original[n],n);
        int at=position();
        Man shown=reserved?acting[n]:at>0?candidates.get(n).get(at-1):null;
        portrait(shown,compact);
        int a=fx+fw+gap,b=y+2,d=x+w-a,step=compact?12:16;
        String title=Lineup.division(n)+" "+(shown==null?count(c,n)==0?"空缺":"亲领":shown.name+(reserved?"代领":""));
        String status=reserved?(original[n]==null?"原队长":original[n].name)+"，"+absence(original[n],n):
            shown==null?"参战满 "+MIN_FIGHTS+" 场可领队":"参战 "+shown.fights+" 场，部下提前 "+Discipline.initiative(shown.fights)+" 刻行动";
        line(title,a,b,d,INK);line(status,a,b+step,d,reserved?RED:BROWN);
        int cap=b+2*step+1;
        String plan="开局令为"+name(order[n])+(draft(n)?"（未确认）":"");
        line(plan,a,cap,d,PINE);
        int u=cap+step+1;
        orders(a,u,d,bh);
        int bottom=y+h-bh;
        int t=u+2*bh+(compact?5:9);
        String reason=c.lineup.blocked(c,n,nominee[n],order[n]);
        String info=draft(n)&&!reason.isEmpty()?reason:count(c,n)==0?"本队暂无在队兵员。":detail(order[n]);
        int rows=Math.max(1,(bottom-t-1)/step),i=0;
        for(String row:book.spokenLines(info,d)){
            if(i==rows)break;
            line(row,a,t+i*step,d,info.equals(reason)?RED:INK);i++;
        }
        if(i+2<=rows&&count(c,n)>0){
            line("领队站前列。缺席时由熟手代领。",a,t+i*step,d,BROWN);i++;
            line("战中军令优先，不改友军部署。",a,t+i*step,d,BROWN);i++;
        }
        if(i<rows&&shown!=null)
            line(n==FOOT?"野战可稳住两名动摇的步卒。":"战后可查就近传令人数。",a,t+i*step,d,BROWN);
        book.info(a,t,d,bottom-t,info,"队长在队时站前列。伤退或调防时，由同队战历最多的熟手代领。",
            n==FOOT?"开阔野战突击时，能行动的步卒队长可稳住 9 格内看得见的本队步卒。每 5 秒一次，每战最多两人。":
                "战后清册记录 12 格内看见本队长手势的兵员，同一人只计一次。",
            "无熟手时亲领。开局令仅用于亲自参加的野战，自动指挥只计队长加成。");
        commit(a,bottom,d,bh,reason);
    }
}
