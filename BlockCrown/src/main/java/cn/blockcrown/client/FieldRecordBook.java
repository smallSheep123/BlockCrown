package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Company;
import cn.blockcrown.sim.Spoils;
import cn.blockcrown.sim.FieldRecord;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Smithy;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.Wardrobe;
import net.minecraft.client.gui.GuiGraphics;
import java.util.HashSet;
import java.util.List;
import static cn.blockcrown.client.PeopleBook.*;

/** Three immutable record tabs and a separate, server-verified distribution. */
final class FieldRecordBook {
    private static final String[] TABS={"战况","本队名册","收支明细","分配残械"};
    private static final String[] STATUS={"归队","负伤","被俘","返乡","阵亡","驻防","离队"};
    private final CampaignScreen book;
    private final HashSet<Integer> present=new HashSet<>();
    private int section,leaf,pages=1,edition;
    private GuiGraphics g;
    private Campaign c;
    private FieldRecord report;
    private int left,wide,step;
    FieldRecordBook(CampaignScreen book){this.book=book;}
    void open(){preview(Spoils.PACK);section=leaf=0;pages=1;edition++;}
    void turn(int d){leaf=Math.max(0,Math.min(pages-1,leaf+d));edition++;}
    private Runnable once(Runnable action){
        int current=edition;
        return ()->{if(current==edition){edition++;action.run();}};
    }
    private void line(String text,int x,int y,int room,int ink){
        book.text(g,book.fit(text,room),x,y,ink);
        if(book.measure(text)>room)book.info(x,y,room,10,text);
    }
    private void button(int x,int y,int w,int h,String text,boolean active,String hint,Runnable click){
        book.button(g,x,y,w,h,text,active,hint,once(click));
    }
    private void stripe(int y,int i){
        if((i&1)==0)g.fill(left,y,left+wide,y+step,0x23905e2e);
    }
    private void openItem(FieldRecord.Piece item){
        if(c!=null&&Wardrobe.valid(item.slot(),item.item())&&c.gear.owns(item.slot(),item.item()))
            book.inspectLoot(item.slot(),item.item());
    }
    private int start(int length,int count){
        pages=Math.max(1,(length+count-1)/count);
        leaf=Math.min(leaf,pages-1);
        return leaf*count;
    }
    private void summary(int top,int count){
        int inset=wide<357?35:57;
        int room=wide-inset-5;
        var lines=report.wrap(c,s->book.spokenLines(cn.blockcrown.sim.BookRows.align(s,room,book::measure),room));
        int at=start(lines.size(),count);
        Heraldries.shield(g,left+inset/2,top+inset/2+2,report.flag(),inset-3);
        book.middle(g,report.title(),left+inset/2,top+inset+4,report.won()||report.repulsed()?PINE:RED);
        for(int i=0;i<count&&at+i<lines.size();i++){
            var row=lines.get(at+i);
            String text=row.text();
            int id=row.page();
            if(id>=0){
                int x=left+inset+4,y=top+i*step,span=wide-inset-5;
                boolean hover=book.link(x,y,span,step,once(()->book.service(id)));
                g.fill(x,y,x+span,y+step,hover?0x4a395429:0x1b395429);
                book.text(g,text,x,y+(step-9)/2,PINE);
                if(book.measure(text)+book.measure("前往")+8<=span)
                    book.text(g,"前往",x+span-book.measure("前往")-3,y+(step-9)/2,BROWN);
                book.info(x,y,span,step,text,"打开军旅待办");
                continue;
            }
            book.text(g,text,left+inset+4,top+i*step+(step-9)/2,
                text.startsWith("行装新增")||text.contains("熟练")&&text.contains("+")||text.startsWith("军功 ")||text.contains("就近传令")||
                text.contains("先动 ")||text.contains("稳住 ")?PINE:text.startsWith("本队阵亡")?RED:INK);
        }
    }
    private void column(int x,int y,int width,String label,String value,int ink){
        line(value,x,y,width-3,ink);
        book.info(x,y,width-3,11,label+"为"+value);
    }
    private static String grade(int n){return TroopKit.training(n>1?10:n==1?3:0);}
    private void names(int top,int capacity){
        int count=capacity-1;
        var roll=report.roll();int at=start(roll.size(),count);
        int[] tab={0,wide*28/100,wide*44/100,wide*61/100,wide*77/100,wide};
        String[] columns={"姓名","兵种","战后","击倒","历练"};
        for(int i=0;i<columns.length;i++)
            line(columns[i],left+tab[i]+3,top+1,tab[i+1]-tab[i]-5,BROWN);
        if(roll.isEmpty())line("本战无本队兵员出战。",left+3,top+step+3,wide-6,INK);
        for(int i=0;i<count&&at+i<roll.size();i++){
            var m=roll.get(at+i);
            int u=top+(i+1)*step,y=u+(step-9)/2;
            stripe(u,i);
            boolean live=present.contains(m.id());
            boolean hover=live&&book.link(left,u,wide,step,once(()->book.inspect(m.id())));
            if(hover)g.fill(left,u,left+wide,u+step,0x307a6028);
            // A final battle counts towards the career total, but a fallen
            // soldier is never presented as newly available for promotion.
            boolean advanced=m.status()!=Roster.DEAD&&m.gradeAfter()>m.gradeBefore();
            var command=report.command(m.id());
            if(command!=null)Heraldries.shine(g,left+5,y+4,3,command.acting()?BROWN:0xffa7752c);
            String status=STATUS[m.status()];
            String[] cells={m.name(),Campaign.UNITS[m.role()],status,report.personal()?Integer.toString(m.kills()):"—",
                (advanced?"升为":"")+grade(m.gradeAfter())};
            for(int col=0;col<cells.length;col++){
                int ink=col==0&&live||col==4&&advanced?PINE:col==2&&m.status()!=Roster.READY?RED:INK;
                int gap=col==0&&command!=null?8:0;
                line(cells[col],left+tab[col]+3+gap,y,tab[col+1]-tab[col]-5-gap,ink);
            }
            String name=m.name()+"（"+cells[1]+"），"+status;
            String training=(advanced?grade(m.gradeBefore())+" → ":"")+grade(m.gradeAfter())+
                (report.personal()?"，本仗击倒 "+m.kills()+" 人":"，自动指挥不记个人击倒");
            String hint=live?"点开此人当前的军籍":"此处保留战后记录";
            if(command==null)book.info(left,u,wide,step,name,training,hint);
            else book.info(left,u,wide,step,name,training,command.post()+"，"+command.result(),
                "先动指开局提前响应军令的兵员。","就近传令按看见手势的本队人数计，不重复计人。",hint);
        }
    }
    private void accounts(int top,int capacity){
        List<FieldRecord.Change> amounts=report.changes();
        var items=report.acquired();
        int count=capacity-1,total=amounts.size()+items.size();
        int at=start(total,count);
        String[] columns={"项目","战前","战后","增减"};
        int cell=wide/4;
        for(int i=0;i<4;i++)line(columns[i],left+cell*i+3,top+1,cell-4,BROWN);
        if(total==0)line("本战没有收支变动。",left+3,top+step+3,wide-6,INK);
        for(int i=0;i<count&&at+i<total;i++){
            int u=top+(i+1)*step,y=u+(step-9)/2;
            stripe(u,i);
            if(at+i<amounts.size()){
                var row=amounts.get(at+i);int delta=row.delta();
            String[] cells={row.label(),String.valueOf(row.before()),String.valueOf(row.after()),
                    (delta>0?"+":"")+delta};
                for(int k=0;k<4;k++)column(left+cell*k+3,y,cell-2,columns[k],cells[k],
                    k==3?row.name().startsWith("每日")?BROWN:delta>0?PINE:RED:INK);
            }else{
                var piece=items.get(at+i-amounts.size());
                if(book.link(left,u,wide,step,once(()->openItem(piece))))g.fill(left,u,left+wide,u+step,0x45614a23);
                line("新装备（"+piece.name()+"），点击试穿",left+3,y,wide-6,PINE);
                book.info(left,u,wide,step,"已收入行装，点击试穿");
            }
        }
    }
    private static final String[] ROUTES={"拆料装车","拨给驻地","分给弟兄"};
    private int request=Spoils.PACK;
    private Spoils.Proposal quote;
    private void preview(int n){request=n;quote=null;}
    private final Roster.Man[] wearers=new Roster.Man[4];
    private int displayPitch,detailRoom;
    private void outfit(int arm,int y,int bottom){
        int height=bottom-y-5;
        int w=Math.min(99,height*3/4);
        int x=left+wide-w-3;
        var soldier=wearers[arm];int rank=soldier==null?0:soldier.fights;
        int bonus=Discipline.armour(Discipline.code(soldier));
        ConversationPortrait.inspect(g,c,soldier,arm,true,x,y+2,w,height-3,-16,"");
        book.info(x,y,w,height,(soldier==null?"样装":soldier.name+"（"+Campaign.UNITS[arm]+"）")+"，"+Company.ISSUE[arm],
            TroopKit.head(arm,true)+"、"+TroopKit.body(arm,true)+"、"+TroopKit.weapon(arm,true));
        detailRoom=wide-w-16;
        if(bottom-y>=5*displayPitch+10){
            int n=y+3*displayPitch;
            g.fill(left+3,n-5,left+detailRoom,n-4,0x716d4523);
            line((soldier==null?"样装":soldier.name+"（"+Campaign.UNITS[arm]+"）")+"，"+
                TroopKit.weapon(arm,true)+"、"+TroopKit.body(arm,true),left+3,n,detailRoom,PINE);
            String stats="生命 "+TroopKit.health(arm,false,rank)+" 点 → "+TroopKit.health(arm,true,rank)+
                 " 点，护甲 "+(TroopKit.armour(arm,false)+bonus)+" 点 → "+(TroopKit.armour(arm,true)+bonus)+
                 " 点，日饷 "+TroopKit.pay(arm,false)+" 银 → "+TroopKit.pay(arm,true)+" 银";
            if(book.measure(stats)<=detailRoom)line(stats,left+3,n+displayPitch,detailRoom,INK);
            else{
                String[] parts=stats.split("，");
                String whole=parts[0]+"，"+parts[1];
                line(whole,left+3,n+displayPitch,detailRoom,INK);
                if(n+2*displayPitch+10<=bottom)line(parts[2],left+3,n+displayPitch*2,detailRoom,INK);
                book.info(left+3,n,detailRoom,2*displayPitch,parts);
            }
        }
    }
    private static final int[] GOODS={Smithy.IRON,Smithy.WOOD,Smithy.HIDE};
    private static final ItemStack[] ITEMS={new ItemStack(Items.IRON_INGOT),new ItemStack(Items.OAK_LOG),new ItemStack(Items.LEATHER)};
    private final String[] currentStock=new String[GOODS.length],futureStock=new String[GOODS.length];
    /** Keep all three recovered quantities directly above the relevant stock.
     * A locked transfer shows what is there now, never a prospective receipt. */
    private void materials(int top,int pitch){
        var s=c.spoils;
        boolean stock=request==Spoils.STORE,show=stock||request==Spoils.PACK;
        boolean known=!stock||c.here>=0&&c.here<c.sites.size();
        String source=stock?"当地库存":"随军行囊";
        String date="第 "+s.expires(report)+" 日止";
        int dateLeft=left+wide-book.measure(date)-3;
        int start=left+9+Math.max(book.measure(source),book.measure("可回收"));
        int span=dateLeft-5-start,y=top+(pitch-10)/2+(show?0:pitch/2);
        book.info(left,top,wide,pitch*2,"这批残械只分一次，到期或新一战结算时作废","完好装备已收入行装，不在此列");
        book.text(g,date,dateLeft,y,RED);
        book.text(g,"可回收",left+3,y,INK);
        if(show)book.text(g,source,left+3,y+pitch,BROWN);
        int inset=span/GOODS.length>=108&&pitch>=14?24:4;
        int room=span/GOODS.length-inset-4;
        int[] recovered={s.iron(report),s.wood(report),s.hides(report)};
        boolean projections=show&&known&&quote.enabled();
        // The row has a single meaning across all three goods. When space
        // is tight the before/after pair stays in the individual tooltip.
        if(show)for(int i=0;i<GOODS.length;i++){
            int slot=GOODS[i],n=!known?0:stock?c.sites.get(c.here).stock[slot]:c.cargo[slot];
            currentStock[i]=known?n+" 份":"—";
            futureStock[i]=known&&quote.enabled()&&recovered[i]>0?
                currentStock[i]+" → "+(n+recovered[i])+" 份":currentStock[i];
            if(book.measure(futureStock[i])>room)projections=false;
        }
        for(int i=0;i<GOODS.length;i++){
            int a=start+span*i/GOODS.length,b=start+span*(i+1)/GOODS.length;
            g.fill(a+1,top,b-1,top+2*pitch,0x1e915227);
            String name=Campaign.GOODS[GOODS[i]],quantity=name+" "+recovered[i]+" 份";
            if(inset>4)g.renderItem(ITEMS[i],a+5,top+pitch-8);
            line(quantity,a+inset,y,room,INK);
            if(!show)continue;
            line(projections?futureStock[i]:currentStock[i],a+inset,y+pitch,room,BROWN);
            book.info(a,top,b-a,pitch*2,"可回收 "+quantity,known?source+"中的"+name+" "+futureStock[i]:quote.lock());
        }
    }
    private void salvage(int top,int bottom,int bh,boolean small){
        pages=1;leaf=0;
        var s=c.spoils;
        int pitch=Math.min(22,Math.max(13,(bottom-top-bh*2-8)/3));
        if(!s.pending(c)){
            int y=top+3;
            if(s.choice()!=0){
                line("第 "+s.day()+" 日，"+Spoils.label(s.choice()),left+3,y,wide-6,PINE);
                line(s.receipt(c),left+3,y+pitch,wide-6,INK);
                line("本战所获的残械已分完。",left+3,y+pitch*2,wide-6,BROWN);
            }else line(s.reason(c),left+3,y,wide-6,RED);
            int w=(wide-6)/3;
            button(left,bottom,w,bh,"军伍",false,"查看新军械和日饷",()->book.showPage(CampaignScreen.ARMY));
            button(left+w+3,bottom,w,bh,"锻造",false,"在工坊用铁、木和皮革开炉",()->book.showPage(CampaignScreen.FORGE));
            button(left+2*(w+3),bottom,w,bh,"行装",false,"本战缴获的完好装备已放入行装",()->book.showPage(CampaignScreen.GEAR));
            return;
        }
        if(quote==null)quote=s.offer(c,request);
        var q=quote;
        int gap=small?2:5,row=bh+gap;
        int spare=bottom-top-2*row-2;
        int header=Math.min(17,Math.max(11,spare/4));
        int slot=top+2*header+1;
        pitch=Math.min(22,Math.max(11,(spare-2*header)/2));
        int w=(wide-2*gap)/3;
        materials(top,header);
        for(int i=0;i<3;i++){
            int target=i+1;
            button(left+i*(w+gap),slot,w,bh,ROUTES[i],target==request,
                switch(i){case 0->"作为材料带走，可出售或用来锻造";case 1->"送入所在封地的仓库";default->"把残械分给队伍，提振士气";},
                ()->preview(target));
        }
        w=(wide-3*gap)/4;
        for(int i=0;i<4;i++){
            int target=Spoils.KIT+i;
            button(left+i*(w+gap),slot+row,w,bh,"换发"+Campaign.UNITS[i],target==request,
                Company.ISSUE[i]+"，用残械抵 "+s.discount(report,i)+" 银，签约后全队该兵种默认配发",()->preview(target));
        }
        int y=slot+row*2+1;
        String detail,terms="";
        if(request==Spoils.PACK){
            detail="材料占 "+s.burden(report)+" 格，行囊已用 "+c.load()+" 格，容量 "+c.capacity()+" 格";
            terms="带走的材料可以卖掉，也能留着锻造。";
        }else if(request==Spoils.STORE){
            detail="运入"+(c.here<0?"本地":c.sites.get(c.here).name)+"仓库，不收银币";
            terms="物资留在驻地，可供本地买卖。";
        }else if(request==Spoils.SHARE){
            detail="全队士气 "+c.morale+" 点 → "+(c.morale+q.morale())+" 点";
            terms="弟兄们分走这批军械，行囊里不留余料。";
        }else{
            int arm=request-Spoils.KIT;
            detail=Company.ISSUE[arm]+ "，抵扣 "+s.discount(report,arm)+" 银，另付 "+q.silver()+" 银、"+q.experience()+" 点部队经验";
            terms="日饷 "+c.wages()+" 银 → "+c.wagesWith(c.company.defaultPaid(c,arm))+" 银，保留个人指定的装备";
        }
        detailRoom=wide-6;displayPitch=pitch;
        if(wide>=378&&bottom-y>=85&&request>=Spoils.KIT)outfit(request-Spoils.KIT,y,bottom);
        line(detail,left+3,y,detailRoom,INK);
        line(q.enabled()?terms:q.lock(),left+3,y+pitch,detailRoom,q.enabled()?PINE:RED);
        if(bottom-y>=pitch*3+1)line("只能选一项。下一仗打完，余下的残械便不再保留。",left+3,y+pitch*2,detailRoom,BROWN);
        int confirm=small?85:112;
        line("持有 "+c.gold+" 银，部队经验 "+c.xp+" 点",left+3,bottom+(bh-9)/2,wide-confirm-9,BROWN);
        if(q.enabled())button(left+wide-confirm,bottom,confirm,bh,"确认分配",true,Spoils.label(request)+"，交割后不能更改",
            ()->Net.send("spoils",q.action(),q.seal()));
        else line("无法分配",left+wide-confirm+10,bottom+(bh-9)/2,confirm-12,RED);
    }
    void draw(GuiGraphics gui,Campaign state,int x,int y,int w,int h){
        g=gui;edition++;
        if(c!=state){
            c=state;report=c.fieldRecord;quote=null;
            present.clear();
            java.util.Arrays.fill(wearers,null);
            for(var m:c.roster.people(c)){
                present.add(m.id);
                if(m.status==Roster.READY&&m.fitting()==0&&wearers[m.role]==null)wearers[m.role]=m;
            }
            // A newly posted soldier has moved to the watch ledger. Keep
            // the receipt link by identity, even after a second transfer.
            for(var m:c.roster.history(c))if(m.status==Roster.POSTED)present.add(m.id);
        }
        boolean small=h<204||w<381;
        int margin=small?8:14;
        left=x+margin;wide=w-2*margin;
        g.fill(x+2,y+3,x+w+3,y+h+3,SHADOW);
        Heraldries.vellum(g,x,y,w,h);Heraldries.wood(g,x,y,w,23);
        book.text(g,"本战清册",left,y+7,GOLD);
        int date=left+book.measure("本战清册")+10;
        if(report.present()){
            line(report.date()+"，"+report.theatre(),date,y+7,left+wide-date-109,CREAM);
            button(left+wide-103,y+4,46,16,"军阶",false,"查看当前军功和晋升条件",book::careerPath);
        }
        button(left+wide-53,y+4,53,16,"战报",false,"返回战报",()->book.showPage(CampaignScreen.LOG));
        if(!report.present()){
            book.middle(g,"还没有可查的战斗。",x+w/2,y+h/2-8,INK);
            book.middle(g,"下次野战或攻守城结束后，在这里查看。",x+w/2,y+h/2+7,BROWN);
            section=leaf=0;pages=1;return;
        }
        int tabs=y+(small?27:30),bh=small?16:19,tab=(wide-9)/4;
        for(int i=0;i<4;i++){
            int n=i;
            button(left+i*(tab+3),tabs,tab,bh,TABS[i],i==section,
                i==3?c.spoils.pending(c)? "残械待分，"+c.spoils.contents(report):c.spoils.reason(c):i==1?"仅记本队战后状态，绿字姓名可查看当前军籍":i==2?"仅列有变动的收支和新入手的装备":"最近一战",
                ()->{section=n;leaf=0;});
        }
        if(section!=3&&c.spoils.pending(c))g.fill(left+3*(tab+3)+2,tabs+bh-2,left+4*tab+6,tabs+bh,0xffebae4c);
        int top=tabs+bh+(small?4:8),bottom=y+h-margin-bh;
        if(section==3){salvage(top,bottom,bh,small);return;}
        step=small?13:h<252?16:19;
        int rows=Math.max(2,(bottom-top-4)/step);
        if(section==0)summary(top,rows);
        else if(section==1)names(top,rows);
        else accounts(top,rows);
        int mid=x+w/2;
        button(left,bottom,small?62:88,bh,"伤兵俘虏",false,"查看当前伤员和俘虏",book::medical);
        if(leaf>0)button(mid-57,bottom,33,bh,"上页",false,"上一页",()->turn(-1));
        book.middle(g,(leaf+1)+"/"+pages,mid,bottom+(bh-10)/2,INK);
        if(leaf+1<pages)button(mid+24,bottom,33,bh,"下页",false,"下一页",()->turn(1));
        int width=small?77:109;
        if(report.acquired().isEmpty())button(left+wide-width,bottom,width,bh,"行装",false,"查看自己的行装",
            ()->book.showPage(CampaignScreen.GEAR));
        else{
            var item=report.acquired().get(0);
            button(left+wide-width,bottom,width,bh,"试穿"+item.name(),true,
                "已收入行装，点击试穿",()->openItem(item));
        }
    }
}
