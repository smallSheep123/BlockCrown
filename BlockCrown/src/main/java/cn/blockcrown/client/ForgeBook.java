package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.SmithSteel;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Smithy;
import cn.blockcrown.sim.Wardrobe;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import static cn.blockcrown.client.PeopleBook.*;
import static cn.blockcrown.sim.Smithy.*;

/** All prices are server-recomputed. A confirmation remembers the exact
 * material split, stock quote, market period, location, and rack revision. */
final class ForgeBook {
    private static final String[] TABS={"开炉","委托","兵器架","账簿"};
    private final CampaignScreen book;
    private final ItemStack[] cache=new ItemStack[FORMS*3];
    private int mode,form,slot,leaf,edition,lastSent=-1;
    private int plan=-1,lastTown=-1;
    private long sent;
    private Quote confirming;
    private Campaign offered;
    private Campaign c;
    private Smithy smith;
    private GuiGraphics g;
    private boolean tiny;
    private int left,top,bottom,right,start,span,bay,line;
    ForgeBook(CampaignScreen book){this.book=book;}
    void open(){mode=0;leaf=0;slot=0;confirming=null;offered=null;plan=-1;}
    void rack(int seat){page(2);slot=Math.floorMod(seat,SLOTS);}
    void page(int n){
        mode=Math.floorMod(n,TABS.length);leaf=0;confirming=null;plan=-1;edition++;
    }
    void turn(int step){
        if(confirming!=null)return;
        if(mode==2)slot=Math.floorMod(slot+step,SLOTS);
        else if(mode==3)leaf=Math.max(0,leaf+step);
        else if(mode==0)form=Math.floorMod(form+step,FORMS);
        else page(mode+step);
    }
    private Runnable guard(Runnable run){
        int mark=edition;
        return ()->{if(mark==edition){edition++;run.run();}};
    }
    private void button(int x,int y,int w,int h,String label,boolean hot,String hint,Runnable run){
        book.button(g,x,y,w,h,label,hot,hint,guard(run));
    }
    private void print(String s,int x,int y,int room,int color){
        String line=book.measure(s)<=room?s:s.replace(" ","");
        book.text(g,book.fit(line,room),x,y,color);
        if(book.measure(line)>room)book.info(x,y,room,11,s);
    }
    private void centre(String s,int x,int y,int w,int color){
        book.middle(g,book.fit(s,w),x+w/2,y,color);
    }
    private static String dec(int v){return v/100+"."+(v%100<10?"0":"")+v%100;}
    private static String balance(int n){return n==0?"收支相抵":(n<0?"净付 ":"净收 ")+Math.abs(n)+" 银";}
    private static String stats(Weapon w){
        return "伤害 "+dec(w.damage())+" 点，每秒攻击 "+dec(w.speed())+" 次，攻击距离 "+dec(w.distance())+" 格";
    }
    private String compare(Weapon w){
        var held=smith.held();
        int type=smith.blade(c);
        if(type==3&&held==null)return "正佩带"+Wardrobe.PIECES[4][3]+"，弓与近战武器无法直接比较";
        int edge=held==null?new int[]{600,900,700}[type]:held.damage();
        int tempo=held==null?new int[]{160,90,110}[type]:held.speed();
        int reach=held==null?(type==2?460:300):held.distance();
        return "与"+smith.weaponName(c)+"相比\n伤害"+diff(w.damage()-edge," 点")+"\n每秒攻击"+diff(w.speed()-tempo," 次")+"\n攻击距离"+diff(w.distance()-reach," 格");
    }
    private String diff(int n,String unit){return n==0?"相同":(n<0?"减少 ":"增加 ")+dec(Math.abs(n))+unit;}
    private ItemStack preview(Weapon w){
        int index=w.grade()*FORMS+w.form();
        if(cache[index]==null)cache[index]=SmithSteel.issue(w);
        return cache[index];
    }
    void draw(GuiGraphics gui,Campaign state,int x,int y,int width,int height){
        g=gui;c=state;smith=c.smithy;edition++;
        if(offered!=null&&(offered!=state||Util.getMillis()-sent>4800)){
            if(offered!=state&&lastSent==MAKE&&smith.forged()>offered.smithy.forged()){
                slot=Math.max(0,offered.smithy.space());page(2);
            }
            offered=null;
        }
        tiny=width<430||height<261;
        int pad=tiny?6:11;
        left=x+pad;right=x+width-pad;top=y+(tiny?26:32);bottom=y+height-pad;
        line=tiny?13:17;
        bay=(right-left)*(tiny?30:32)/100;
        start=left+bay+pad;span=right-start;
        g.fill(x+3,y+3,x+width+3,y+height+3,SHADOW);
        g.fill(x,y,x+width,y+height,0xffaa8553);
        Heraldries.vellum(g,x+1,y+1,width-2,height-2);
        Heraldries.wood(g,x+1,y+1,width-2,21);
        int back=right-(tiny?36:48),col=tiny?39:53;
        for(int i=0;i<4;i++){
            int tab=i;
            button(left+i*col,y+3,col-2,16,TABS[i],i==mode,"铁匠铺（"+TABS[i]+"）",()->page(tab));
        }
        int a=left+4*col+3;
        String energy="体力 "+smith.heat(c)+" 点，上限 "+smith.limit()+" 点";
        String wallet="现银 "+c.gold+" 银，"+energy;
        String current="体力 "+smith.heat(c)+" 点";
        print(book.measure(wallet)<=back-a-3?wallet:book.measure(energy)<=back-a-3?energy:current,a,y+6,back-a-3,CREAM);
        book.info(a,y+1,back-a-3,20,wallet,"每三小时恢复 1 点体力，可在地图下方等待。",
            "手艺 "+smith.points()+" 点。"+(smith.next()==0?"已能百炼":"再积 "+smith.next()+" 点可提高锻造品级"));
        button(back,y+3,right-back,16,"行装",false,"回到军械与行装",()->book.showPage(CampaignScreen.GEAR));
        if(mode==3){ledger();return;}
        var job=smith.offer(c);
        if(mode==1&&job!=null&&(plan!=job.period()||lastTown!=c.here)){
            plan=job.period();lastTown=c.here;form=job.sample().form();confirming=null;
        }
        var item=mode==2?smith.get(slot):smith.preview(c,form);
        display(item);
        if(confirming!=null){confirm();return;}
        if(mode==0)forge();
        if(mode==1)order(job);
        if(mode==2)rack();
    }
    private void display(Weapon item){
        int y=bottom-top;
        g.fill(left,top,left+bay,bottom,0xff845e36);
        g.fillGradient(left+1,top+1,left+bay-1,bottom-1,0xff1a282b,0xff534437);
        int h=y-(tiny?32:54);
        if(item==null){
            centre("空位",left,top+y/2-4,bay,CREAM);return;
        }
        int size=Math.min(bay-11,h-4);
        float k=size/16f;
        var pose=g.pose();pose.pushPose();
        pose.translate(left+(bay-size)/2f,top+(tiny?15:21)+(h-size)/2f,0);
        pose.scale(k,k,1);
        g.renderItem(preview(item),0,0);
        pose.popPose();
        centre(item.name(),left+2,top+5,bay-4,GOLD);
        String note=mode==2?(slot==smith.worn()?"随身佩带":"存于架上"):"手艺 "+smith.points()+" 点";
        centre(note,left,bottom-(tiny?14:28),bay,CREAM);
        if(!tiny)centre(mode==2?"第 "+item.day()+" 日，"+c.sites.get(item.town()).name:
            smith.next()==0?"已能百炼":"再积 "+smith.next()+" 点升品",left+2,bottom-15,bay-4,GOLD);
        book.info(left,top,bay,y,item.name(),item.details(),stats(item),compare(item),
            "自动交战时，战力增加 "+dec(item.power())+" 点。");
    }
    private void metrics(int y,Weapon w){
        // Each unit belongs to its column. Even at 320 GUI pixels the column
        // headings remain visible and hovering reveals the full comparison.
        String[] labels={"伤害","每秒攻击","攻击距离"};
        String[] values={dec(w.damage())+" 点",dec(w.speed())+" 次",dec(w.distance())+" 格"};
        for(int i=0;i<3;i++){
            int x=start+i*span/3,end=start+(i+1)*span/3;
            if(i>0)g.fill(x,y+1,x+1,y+2*line-3,0x65826139);
            centre(labels[i],x,y,end-x,BROWN);
            centre(values[i],x,y+line,end-x,INK);
        }
        
        book.info(start,y-1,span,line*2,compare(w),"上表是基础值，不计天赋、蓄力、骑乘或其他模组加成。");
    }
    private void split(Weapon w,int part,int y,int size){
        String label=part==0?"锋刃":part==1?w.type()==2?"枪杆":"柄长":w.type()==0?"剑首":"握柄";
        int cap=tiny?29:46,n=(span-cap)/2;
        print(label,start,y+(size-10)/2,cap,BROWN);
        for(int q=0;q<2;q++){
            int shape=(form&~(1<<part))|q<<part;
            var v=smith.preview(c,shape);
            button(start+cap+n*q,y,n-2,size,v.part(part),shape==form,stats(v),()->form=shape);
        }
    }
    private void forge(){
        int tab=span/3,size=tiny?14:19,step=tiny?16:24;
        var w=smith.preview(c,form);
        for(int i=0;i<3;i++){
            int shape=i*8+(form&7);
            button(start+i*tab,top,tab-2,size,TYPE[i],i==w.type(),"保留当前配件选择",()->form=shape);
        }
        for(int i=0;i<3;i++)split(w,i,top+(i+1)*step+(tiny?1:4),size);
        int m=top+4*step+(tiny?3:10);
        metrics(m,w);
        var q=smith.quote(c,MAKE,form);
        int end=bottom-(tiny?16:21),where=m+line*2+(tiny?0:9);
        print(materials(w),start,where,span,BROWN);
        var b=smith.bill(c,w);
        String paid="炉钱 "+w.fee()+" 银，"+(b.shortage()?"本城缺料":"补料 "+b.silver()+" 银");
        if(!tiny&&where+2*line<end)print(paid,start,where+line,span,PINE);
        book.info(start,where,span,tiny?line:2*line,materials(w),stock(),paid,"带来的材料先用，缺额按本城逐件市价补足");
        prompt(q,"锻造需 "+q.cost()+" 银",start,end,span,bottom-end);
    }
    private static String materials(Weapon w){
        return "铁锭 "+w.iron()+" 份，原木 "+w.wood()+" 份，皮革 "+w.hide()+" 份，体力 "+w.heat()+" 点";
    }
    private String stock(){
        return "行囊有铁锭 "+c.cargo[IRON]+" 份、原木 "+c.cargo[WOOD]+" 份、皮革 "+c.cargo[HIDE]+" 份";
    }
    private void order(Offer job){
        if(job==null){
            print("到城镇的铁匠铺接活",start,top+7,span,INK);
            print("各城独立发单，五日换一批",start,top+7+line,span,BROWN);return;
        }
        var sample=job.sample();
        var item=smith.preview(c,form);
        var q=smith.quote(c,ORDER,form);
        String header=c.sites.get(c.here).name+"求购"+TYPE[sample.type()]+"，截至第 "+job.lastDay()+" 日";
        print(header,start,top+1,span,INK);
        String required="";
        for(int i=0;i<3;i++)if(i!=job.spare())required+=(required.isEmpty()?"":"、")+sample.part(i);
        print("指定"+required+"，其余自选",start,top+line+2,span,BROWN);
        int half=span/2,y=top+2*line+(tiny?3:10);
        for(int i=0;i<2;i++){
            int n=i==0?sample.form():job.alternate();
            var v=smith.preview(c,n);
            button(start+i*half,y,half-2,tiny?15:19,v.part(job.spare())+(i==0?"，多得 20 银":""),form==n,
                v.details()+"，酬金 "+job.pay(v)+" 银",()->form=n);
        }
        y+=tiny?18:28;
        print(materials(item),start,y,span,INK);
        boolean shortfall=smith.bill(c,item).shortage();
        print("酬金 "+q.pay()+" 银，"+(shortfall?"本城缺料":"先付 "+q.cost()+" 银"),start,y+line,span,PINE);
        print(shortfall?"补齐材料后才能核价":balance(q.pay()-q.cost())+"（自备料另计）",start,y+2*line,span,BROWN);
        book.info(start,y,span,line,materials(item),stock());
        if(!tiny){
            print(stock(),start,y+3*line+4,span,INK);
            print("也可从兵器架上交付成品",start,y+4*line+4,span,BROWN);
        }
        int h=tiny?16:21;
        prompt(q,job.closed()?"已交付":"锻好交货",start,bottom-h,span,h);
    }
    private void rack(){
        int size=tiny?16:21,width=span/SLOTS;
        for(int i=0;i<SLOTS;i++){
            int seat=i;
            var w=smith.get(i);
            button(start+i*width,top,width-2,size,w==null?"空":(i==smith.worn()?"◆":"")+TYPE[w.type()],
                i==slot,w==null?"空位":w.name()+"（"+w.details()+"）",()->slot=seat);
        }
        int y=top+size+(tiny?4:11);
        var item=smith.get(slot);
        if(item==null){
            print("这处还空着",start,y+4,span,INK);
            print("开炉打造一件，便可带上战场",start,y+line+6,span,BROWN);return;
        }
        print(item.details(),start,y,span,BROWN);
        metrics(y+line,item);
        y+=3*line+(tiny?2:11);
        print("正在佩带"+smith.weaponName(c),start,y,span,PINE);
        var job=smith.offer(c);
        int wear=slot==smith.worn()?PUT_BACK:CARRY;
        int half=span/2;
        var give=smith.quote(c,HAND_IN,slot);
        var melt=smith.quote(c,SMELT,slot);
        if(!tiny){
            print(job==null?"到了城镇再交货或拆解":"委托要求"+job.sample().details(),start,y+line+4,span,INK);
            print("拆解取回铁锭 "+item.recoverIron()+" 份、原木 "+item.recoverWood()+" 份",start,y+line*2+5,span,BROWN);
        }
        prompt(smith.quote(c,wear,slot),wear==CARRY?"佩带":"卸下",start,bottom-size*2-3,span,size);
        prompt(give,"交付得 "+give.pay()+" 银",start,bottom-size,half-1,size);
        prompt(melt,"拆解",start+half+1,bottom-size,span-half-1,size);
    }
    private static String action(int kind){
        return switch(kind){
            case MAKE->"锻造";case HAND_IN->"交付";case ORDER->"照单打造";
            case SMELT->"拆解";case PUT_BACK->"卸下";default->"佩带";
        };
    }
    private void prompt(Quote q,String label,int x,int y,int w,int h){
        boolean permitted=q.allowed()&&offered==null;
        String why=offered!=null?"正在核账":q.lock();
        boolean immediate=q.action()==CARRY||q.action()==PUT_BACK;
        String display=permitted?label:w>=span-1?why:action(q.action())+"（暂缓）";
        button(x,y,w,h,display,permitted,permitted?q.weapon().name()+"（"+label+"）":why,()->{
            if(!permitted)return;
            if(immediate)send(q);else confirming=q;
        });
    }
    private void send(Quote q){
        offered=c;lastSent=q.action();sent=Util.getMillis();confirming=null;
        Net.send("smith",q.packet(),q.seal());
    }
    private void material(String name,int held,int need,int buy,int y){
        String amount=name+"需 "+need+" 份，自带 "+(need-buy)+" 份，补买 "+buy+" 份";
        print(amount,start,y,span,buy==0?INK:BROWN);
        book.info(start,y,span,line,"行囊有"+name+" "+held+" 份",amount);
    }
    private void confirm(){
        var q=confirming;var w=q.weapon();
        var check=smith.quote(c,q.action(),q.arg());
        int step=tiny?13:21;
        int y=top;
        print(action(q.action())+w.name(),start,y,span,INK);
        print(w.details(),start,y+step,span,BROWN);
        boolean purchase=q.action()==MAKE||q.action()==ORDER;
        boolean ready=check!=null&&check.allowed()&&check.seal()==q.seal();
        if(!ready){
            print(check==null||check.lock().isEmpty()?"材料或报价有变，请重新核对":check.lock(),
                start,y+step*2,span,RED);
        }else if(purchase){
            var b=smith.bill(c,w);
            material("铁锭",c.cargo[IRON],w.iron(),b.iron(),y+step*2);
            material("原木",c.cargo[WOOD],w.wood(),b.wood(),y+step*3);
            material("皮革",c.cargo[HIDE],w.hide(),b.hide(),y+step*4);
            print("炉钱 "+w.fee()+" 银，补料 "+b.silver()+" 银，体力 "+q.fuel()+" 点",start,y+step*5,span,BROWN);
        }else{
            print("第 "+w.day()+" 日铸于"+c.sites.get(w.town()).name,start,y+step*2,span,BROWN);
            if(q.action()==SMELT){
                print("取回铁锭 "+w.recoverIron()+" 份、原木 "+w.recoverWood()+" 份",start,y+step*3,span,INK);
                print("消耗 1 点体力，拆解后兵刃消失",start,y+step*4,span,RED);
            }else print("交付后从架上取走这件兵刃",start,y+step*4,span,RED);
        }
        if(ready&&q.action()!=SMELT)
            print("支出 "+q.cost()+" 银，收入 "+q.pay()+" 银",start,y+step*(purchase?6:5),span,PINE);
        int h=tiny?16:21,half=span/2;
        String line=ready?"现银从 "+c.gold+" 银变为 "+(c.gold+q.pay()-q.cost())+" 银":"行情有变，请重新核价";
        print(line,start,bottom-h-(tiny?15:24),span,ready?PINE:RED);
        button(start,bottom-h,half-1,h,"返回",false,"保留这件式样",()->confirming=null);
        button(start+half+1,bottom-h,span-half-1,h,ready?"确认"+action(q.action()):"重新核价",ready,line,()->{
            if(ready&&offered==null)send(q);else confirming=null;
        });
    }
    private void ledger(){
        var entries=smith.history();
        print("手艺 "+smith.points()+" 点，锻成 "+smith.forged()+" 件，交付 "+smith.orders()+" 件",left,top+2,right-left,INK);
        int h=tiny?17:24,first=top+(tiny?18:26);
        int count=Math.max(1,(bottom-20-first)/h),pages=Math.max(1,(entries.size()+count-1)/count);
        leaf=Math.min(leaf,pages-1);
        if(entries.isEmpty())print("还没有开炉记录",left,first+4,right-left,BROWN);
        for(int i=leaf*count;i<Math.min(entries.size(),(leaf+1)*count);i++){
            int y=first+(i-leaf*count)*h;
            var e=entries.get(i);
            var w=new Weapon(e.form(),e.grade(),e.day(),e.town());
            String town=c.sites.get(e.town()).name;
            String amount=e.action()==SMELT?"铁锭 +"+w.recoverIron()+" 份，原木 +"+w.recoverWood()+" 份":
                balance(e.earned()-e.paid());
            if((i&1)==0)g.fill(left,y,right,y+h,0x236b3b18);
            g.renderItem(preview(w),left+1,y+(h-16)/2);
            int pay=right-book.measure(amount)-4;
            print("第 "+e.day()+" 日在"+town+action(e.action())+w.name(),left+20,y+(h-10)/2,pay-left-23,INK);
            book.text(g,amount,pay,y+(h-10)/2,e.earned()>=e.paid()?PINE:RED);
            book.info(left,y,right-left,h,"第 "+e.day()+" 日在"+town+action(e.action())+w.name(),w.details(),
                "支出 "+e.paid()+" 银，收入 "+e.earned()+" 银",amount,stats(w));
        }
        if(leaf>0)button(left,bottom-16,41,16,"上页",false,"向前翻",()->leaf--);
        if(leaf+1<pages)button(right-41,bottom-16,41,16,"下页",false,"向后翻",()->leaf++);
        centre("最近 12 笔（第 "+(leaf+1)+"/"+pages+" 页）",left+44,bottom-13,right-left-88,BROWN);
    }
}
