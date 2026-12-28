package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Barracks;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Company;
import cn.blockcrown.sim.Payroll;
import cn.blockcrown.sim.Payroll.Offer;
import cn.blockcrown.sim.Payroll.Supply;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Roster.Man;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Comparator;
import java.util.List;
import static cn.blockcrown.sim.Campaign.UNITS;
import static cn.blockcrown.client.PeopleBook.*;

/** Two rolls, one person per signed order. A changed quotation can never
 * redirect the second click to the next soldier in the freshly sorted list. */
final class PayrollBook {
    private static final int BALANCE=0,RETIRE=1,REHIRE=2;
    private static final String[] TAB={"粮饷","按名退役","重雇旧部","返回"};
    private final CampaignScreen book;
    private final ArmyBook army;
    private Campaign c;
    private GuiGraphics g;
    private List<Man> pool=List.of();
    private Man person;
    private Offer q;
    private Supply now;
    private String estate="";
    private int mode=-1,selected,generation,x,y,w,bh,top,bottom,rows,left,base,pitch;
    private long sent;
    private boolean review,changed,receipt;
    PayrollBook(CampaignScreen book,ArmyBook army){this.book=book;this.army=army;}
    boolean active(){return mode>=0;}
    void close(){reset();mode=-1;c=null;pool=List.of();person=null;q=null;}
    void open(Campaign state,int id,boolean recall){
        close();selected=id;mode=recall?REHIRE:BALANCE;snapshot(state);
    }
    private void reset(){review=changed=receipt=false;sent=0;generation++;}
    private int index(){
        for(int i=0;i<pool.size();i++)if(pool.get(i).id==selected)return i;
        return -1;
    }
    private void choose(int id){
        reset();selected=id;int n=index();
        person=n>=0?pool.get(n):pool.isEmpty()?null:pool.get(0);
        if(person!=null)selected=person.id;
        q=Payroll.quote(c,person);
    }
    private void list(int tab){
        mode=tab;
        if(tab==BALANCE){reset();return;}
        pool=tab==RETIRE?c.roster.people(c):c.roster.history(c);
        if(tab==RETIRE)pool.removeIf(m->m.member>=0||m.status!=Roster.READY);
        else{
            pool.removeIf(m->!m.waiting(c));
            pool.sort(Comparator.comparingInt((Man m)->m.restSite()==c.here?0:1)
                .thenComparingInt(Man::deadline).thenComparingInt(m->m.id));
        }
        choose(selected);
    }
    private void snapshot(Campaign state){
        if(state==c){
            if(sent!=0&&Util.getMillis()-sent>5000){list(mode);changed=true;}
            return;
        }
        c=state;now=Payroll.current(c);estate=Payroll.estates(c);
        boolean pending=sent!=0,checking=review;
        if(pending){
            var m=c.roster.get(c,selected);
            if(m!=null&&(q.recall()?m.status==Roster.READY&&m.rejoined()==c.day():
                m.status==Roster.LEFT&&m.left==c.day())){
                person=m;reset();receipt=true;return;
            }
        }
        var prior=q;
        list(mode);
        if(pending||checking){
            review=!pending&&prior!=null&&prior.equals(q)&&q.available();changed=!review;
        }
    }
    void step(int d){
        if(d==0||mode<=BALANCE||sent!=0||review||receipt||pool.isEmpty())return;
        choose(pool.get(Math.floorMod(index()+d,pool.size())).id);
    }
    private Runnable safe(Runnable task){
        int stamp=generation;
        return ()->{if(generation==stamp&&sent==0){generation++;task.run();}};
    }
    private void button(int a,int b,int width,String label,boolean on,String hint,boolean enabled,Runnable act){
        boolean ok=enabled&&sent==0;
        book.button(g,a,b,width,bh,label,on&&ok,hint,ok?safe(act):()->{});
        if(!ok)g.fill(a+1,b+1,a+width-1,b+bh-1,0x540e0804);
    }
    private void line(String s,int a,int b,int span,int color){
        String shown=book.measure(s)>span?s.replace(" ",""):s;
        book.text(g,book.fit(shown,span),a,b,color);
        if(book.measure(s)>span)book.info(a,b,span,11,s);
    }
    private void row(int i,String s,int color){line(s,left,base+i*pitch,x+w-left-2,color);}
    private static String payDays(Supply s){return s.wages()==0?"免饷":s.payDays()+" 天";}
    static String duration(Supply s){
        return "余 "+s.silver()+" 银，军饷可付 "+payDays(s)+"，口粮可用 "+s.foodDays()+" 天";
    }
    static String warning(Campaign c,int qty){
        int n=Payroll.reserved(c);
        return n>0&&c.company.occupied(c)+qty+n>c.limit()?"被俘同袍 "+n+" 人，归队兵额不足":"";
    }
    static String warningSuffix(Campaign c,int qty){
        String risk=warning(c,qty);
        return risk.isEmpty()?"":"。"+risk;
    }
    private void balance(){
        int mid=x+w/2,span=w/2-11;
        int available=bottom-top-3,pace=Math.min(24,available/8);
        int a=top+(available-8*pace)/3;
        int n=Payroll.reserved(c);
        for(int k=0;k<2;k++){
            boolean men=k==0;
            int from=men?x+3:mid+6;
            String value=(men?"编制 ":"押俘 ")+(men?c.company.occupied(c):c.company.prisoners)+" 人";
            String cap="上限 "+(men?c.limit():c.company.escort(c))+" 人";
            String others=men?"伤员 "+c.company.injured(c)+" 人":"待救 "+n+" 人";
            int gap=span-book.measure(others);
            line(value,from,a+1,gap-3,INK);
            line(cap,from,a+1+pace,gap-3,BROWN);
            line(others,from+gap,a+1,span-gap,!men&&n>0?RED:INK);
        }
        book.info(x,a,w,pace*2,"在队 "+c.count()+" 人、伤员 "+c.company.injured(c)+" 人",
            "待救同袍 "+n+" 人。被俘同袍每人归队需一个空位。换人、赎回请看军旅名册。");
        a+=pace;
        g.fill(x,a+pace-1,x+w,a+pace*5,0x1c724326);
        g.fill(mid,a+pace,mid+1,a+5*pace-1,0x686d4929);
        for(int i=0;i<2;i++){
            boolean cash=i==0;int from=i==0?x:mid;
            String[] lines=cash?new String[]{"自备军饷","现有 "+now.silver()+" 银","日付 "+now.wages()+" 银",now.wages()==0?"免饷":"可付 "+payDays(now)}:
                new String[]{"自备口粮","面包 "+now.bread()+" 份","日耗 "+now.daily()+" 份","可用 "+now.foodDays()+" 天"};
            int days=cash?now.payDays():now.foodDays();
            for(int k=0;k<4;k++){
                int color=k==0?BROWN:k==3?days<2?RED:PINE:INK;
                book.middle(g,book.fit(lines[k],span),from+w/4,a+(k+1)*pace+(pace-10)/2,color);
            }
            book.info(from,a+pace,w/2,4*pace,cash?Payroll.remit(c):Payroll.rations(c),
                cash?"以全队日饷计算，已计装备、同袍和随行减免。":"伤员与俘虏也吃口粮，随行减免已计入。",
                cash?"普通伤兵养伤期间免饷，重伤同袍仍领饷。":"不计途中新购、狩猎和城镇接济。",
                "自备天数只算现有银粮，不计日后拨付、欠饷或还债。");
        }
        int below=a+5*pace+Math.max(1,(pace-10)/2);
        String issue=warning(c,0);
        line(!issue.isEmpty()?issue:c.career.stipend(c)>0?Payroll.remit(c):
            "按当前队伍估算，不含接济、欠饷和伤员归队。",x+3,below,w-6,!issue.isEmpty()?RED:BROWN);
        line(estate.isEmpty()?"退役须在友好城镇，可重雇 "+Payroll.waiting(c)+" 人，上限 "+Payroll.PLACES+" 人":
            estate,x+3,below+pace,w-6,INK);
        boolean owes=c.roll.owed()>0;
        String due=owes?c.roll.payStatus():c.career.debts>0?Payroll.oldDebt(c):c.roll.payStatus();
        int jump=Math.min(90,Math.max(62,w/4));
        line(due,x+3,bottom+(bh-10)/2,w-jump-7,owes?RED:BROWN);
        button(x+w-jump,bottom,jump,owes?"查看欠饷":"收支明细",owes,
            "军旅名册，"+due,true,()->book.service(c.roll.paySheet()));
    }
    private void roster(){
        int span=Math.min(w*36/100,162),depth=bottom-top-3;
        left=x+span+9;
        g.fill(left-5,top,left-4,bottom+bh,0x5e603f27);
        rows=Math.max(1,Math.min(8,depth/(bh+1)));
        int offset=index()/rows*rows,step=Math.min(29,depth/rows);
        for(int i=0;i<rows&&i+offset<pool.size();i++){
            Man m=pool.get(i+offset);
            int b=top+i*step;boolean active=m==person;
            boolean hover=book.link(x,b,span,step-1,safe(()->choose(m.id)));
            if(active||hover)g.fill(x,b,x+span,b+step-1,active?0xff59412d:0x40614227);
            String label=m.name+"（"+UNITS[m.role]+"）";
            line(book.measure(label)>span-6?m.name:label,x+3,b+(step-10)/2,span-6,active?CREAM:INK);
            if(hover)book.tip(label+"，参战 "+m.fights+" 场",Barracks.worn(c,m),
                mode==REHIRE?c.sites.get(m.restSite()).name+"，至第 "+m.deadline()+" 日":"军籍编号 "+m.id);
        }
        int edge=Math.min(22,span/5);
        int total=(pool.size()+rows-1)/rows,page=offset/rows;
        button(x,bottom,edge,"<",false,"上一页",total>1,()->choose(pool.get(Math.floorMod(page-1,total)*rows).id));
        button(x+span-edge,bottom,edge,">",false,"下一页",total>1,()->choose(pool.get((page+1)%total*rows).id));
        book.middle(g,(page+1)+"/"+total,x+span/2,bottom+(bh-9)/2,BROWN);
    }
    private String kit(){
        boolean issued=person.issued(c);
        int mode=q.recall()?person.recallMode(c):person.fitting();
        return (mode==0?"随队":"个人")+(issued?Company.ISSUE[person.role]:"常装");
    }
    private String name(){return person.name+"（"+UNITS[person.role]+"）参战 "+person.fights+" 场";}
    private String loss(){
        if(person.fights<Barracks.VETERAN)return "未满 3 战，退役后不可重雇";
        if(person.retired()!=0)return "已重雇一次，再退役不可重雇";
        return "留城名额已满，退役后不可重雇";
    }
    private String here(){return q.site()<0?"途中":c.sites.get(q.site()).name;}
    private String cost(){return q.price()+" 银、"+q.loaves()+" 份面包";}
    private String pay(){return "日饷 "+now.wages()+" 银 → "+q.after().wages()+" 银";}
    private String food(){return "日粮 "+now.daily()+" 份 → "+q.after().daily()+" 份";}
    // The confirmation compares each projected total with its corresponding
    // limit. A rehire actually consumes bread, so even the load can change.
    private void capacity(int row,boolean projected,boolean staff){
        int position=base+row*pitch,w0=x+w-left-2;
        int edge=book.measure("归队后")+5,columns=staff?3:2;
        int load=projected?c.load()-q.loaves():c.load();
        int limit=projected?q.capacity():c.capacity();
        int prisoners=c.company.prisoners,escort=projected?q.escort():c.company.escort(c);
        int divide=(w0-edge)/2;
        if(!staff){
            int cargo=book.measure("载重"+load+"份")+3;
            int guard=book.measure("押俘"+prisoners+"人")+3;
            divide=Math.max(divide,Math.min(cargo,w0-edge-guard));
        }
        String title=projected?q.recall()?"归队后":"离队后":"现有";
        g.fill(left-1,position-1,left+w0,position+pitch-1,0x1c724326);
        line(title,left,position,edge-2,BROWN);
        line("上限",left,position+pitch,edge-2,BROWN);
        for(int i=0;i<columns;i++){
            int start=left+edge+i*(w0-edge)/columns,end=left+edge+(i+1)*(w0-edge)/columns;
            if(!staff){if(i==0)end=left+edge+divide;else start=left+edge+divide;}
            String label=i==0?"载重":i==1?"押俘":"编制",unit=i==0?" 份":" 人";
            int total=i==0?load:i==1?prisoners:projected?q.occupied():c.company.occupied(c);
            int cap=i==0?limit:i==1?escort:c.limit();
            String amount=label+" "+total+unit,ceiling=cap+unit;
            int room=end-start-3;
            if(book.measure(amount)>room)amount=amount.replace(" ","");
            book.middle(g,book.fit(amount,room),(start+end)/2,position,total>cap?RED:INK);
            book.middle(g,book.fit(ceiling,room),(start+end)/2,position+pitch,BROWN);
            book.info(start,position,end-start,pitch*2,title,label+" "+total+unit,"上限 "+ceiling);
        }
    }
    private void preview(){
        roster();
        row(0,name(),RED);
        row(1,kit(),INK);
        row(2,pay(),INK);
        row(3,q.recall()?here()+"，至第 "+q.end()+" 日":food(),INK);
        if(q.recall())row(4,"重雇 "+cost(),INK);
        else capacity(4,true,false);
        int tail=q.recall()?5:6;
        row(tail,q.recall()?"归队后自备 "+q.after().days()+" 天":q.kept()?"可在原城重雇一次":"永久离队",q.recall()&&q.after().days()<1||!q.recall()&&!q.kept()?RED:PINE);
        String state=!q.available()?q.blocked():changed?"名册有变，请重核":q.recall()?"保留战历与原装":
            q.kept()?"留城 "+Payroll.DAYS+" 日，退甲入库":loss();
        row(tail+1,state,q.available()&&!changed?BROWN:RED);
        button(left,bottom,x+w-left,q.recall()?"核对重雇":"核对退役",true,
            q.available()?name()+"，"+state:q.blocked(),q.available(),()->{review=true;changed=false;});
    }
    private void sign(){
        left=x+3;
        row(0,(q.recall()?"重雇":"退役人员")+name(),RED);
        row(1,pay()+"，"+food(),INK);
        capacity(2,true,true);
        row(4,duration(q.after()),q.after().days()<1?RED:PINE);
        if(q.recall()){
            row(5,"恢复 "+kit()+"，保留专修与战历",INK);
            row(6,"雇费 "+Campaign.HIRE+" 银，另付 "+(c.day()-person.retired())+" 天军饷，每 3 天补 1 份面包",BROWN);
            row(7,"合计 "+cost()+"。再退不可重雇",RED);
        }else{
            row(5,"交回 "+kit()+"，不返银币或经验",INK);
            row(6,q.kept()?here()+"，明日起至第 "+q.end()+" 日可重雇一次":loss(),q.kept()?PINE:RED);
            row(7,q.kept()?"重雇 "+Campaign.HIRE+" 银，另付每日 "+q.billet()+" 银，每 3 日补 1 份面包":"兵历归入旧部，无法召回。",BROWN);
        }
        int l=(w-4)/2;
        button(x,bottom,l,"返回修改",false,"撤销本次选择",true,this::reset);
        int id=person.id,packet=q.ticket();
        String label=sent!=0?"等待确认":q.recall()?"确认重雇":"确认退役";
        button(x+l+4,bottom,w-l-4,label,true,q.recall()?"支付 "+cost():"此人将离队",true,()->{
            sent=Util.getMillis();Net.send("payroll",id,packet);
        });
    }
    private void result(){
        left=x+3;
        row(0,(q.recall()?"已归队，":"已退役，")+name(),PINE);
        row(1,q.recall()?"已付 "+cost():"退甲入库，旧部留档",INK);
        row(2,q.recall()?Barracks.worn(c,person):q.kept()?here()+"，可重雇至第 "+q.end()+" 日":"不可再雇",INK);
        row(3,"全队日饷 "+c.wages()+" 银，日粮 "+c.dailyFood()+" 份",INK);
        row(4,duration(now),now.days()<1?RED:PINE);
        capacity(5,false,true);
        int l=(w-4)/2;
        button(x,bottom,l,"继续选人",false,"回到刚才的名单",true,()->list(mode));
        int id=person.id;
        button(x+l+4,bottom,w-l-4,q.recall()?"查看军籍":"查看旧部",true,person.name,true,()->army.file(id,!q.recall()));
    }
    void draw(GuiGraphics graphics,Campaign state,int a,int b,int width,int height){
        snapshot(state);g=graphics;x=a;y=b;w=width;bh=height<185?15:19;
        top=y+bh+4;bottom=y+height-bh;
        int lines=!receipt&&(review||mode==RETIRE)?8:7;
        pitch=Math.min(21,(bottom-top-2)/lines);base=top+(bottom-top-lines*pitch)/2+(pitch-10)/2;
        ConversationActor.dismiss();
        for(int i=0;i<TAB.length;i++){
            int k=i,from=x+i*w/4,to=x+(i+1)*w/4;
            button(from,y,to-from-2,TAB[i],k==mode,i==3?"返回军伍":TAB[i],true,()->{if(k==3)close();else list(k);});
        }
        if(mode==BALANCE)balance();
        else if(receipt)result();
        else if(review)sign();
        else if(person!=null)preview();
        else{
            left=x+3;
            row(1,mode==RETIRE?"暂无可退役的普通士兵":"暂无留城等候的旧部",RED);
            row(2,mode==RETIRE?"须在友好城镇，伤员须先归队。":"满 3 战的士兵首次退役，可留城 "+Payroll.DAYS+" 日。",INK);
            row(3,mode==RETIRE?"三名同袍的去留请看军旅名册。":"限 "+Payroll.PLACES+" 人，次日起回原城可重雇一次。",BROWN);
        }
    }
}
