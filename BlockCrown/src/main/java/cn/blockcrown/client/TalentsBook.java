package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.BlockCrown;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.LanceRun;
import cn.blockcrown.sim.Talents;
import cn.blockcrown.sim.Professions;
import cn.blockcrown.sim.Wardrobe;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.client.PeopleBook.*;
import static cn.blockcrown.sim.Talents.*;

/** Personal training record, separate from the company's enlistment ledger. */
final class TalentsBook {
    private final CampaignScreen book;
    private int track,choice,leaf,edition;
    private final ItemStack sword=new ItemStack(Items.IRON_SWORD),bow=new ItemStack(Items.BOW);
    private long sent;
    private Campaign offered;
    private GuiGraphics g;
    private Campaign c;
    private Talents skills;
    private boolean small;
    private boolean fieldWork;
    private final ItemStack[] tools={new ItemStack(Items.EMERALD),new ItemStack(Items.HONEY_BOTTLE),
        new ItemStack(Items.IRON_AXE),new ItemStack(Items.WRITABLE_BOOK)};
    private String name(int i){return fieldWork?Professions.name(i):Talents.name(i);}
    private String name(int i,int pick){return fieldWork?Professions.name(i,pick):Talents.name(i,pick);}
    private int level(int i){return fieldWork?c.professions.level(i):skills.level(i);}
    private int selected(int i){return fieldWork?c.professions.selected(i):skills.selected(i);}
    private int points(int i){return fieldWork?c.professions.points(i):skills.points(i);}
    private boolean ready(int i){return fieldWork?c.professions.ready(i):skills.ready(i);}
    private int ticket(int i,int pick){return fieldWork?c.professions.ticket(i,pick):skills.ticket(i,pick);}
    private void changeBook(){
        if(offered!=null)return;
        fieldWork=!fieldWork;
        int k=0;
        while(k<COUNT&&!ready(k))k++;
        select(k==COUNT?0:k);
    }
    private String workEffect(int pick){
        return switch(track){
            case Professions.TRADE->pick==1?"全队可再多装 8 件货":"陆路车费减免 25%，只减整银";
            case Professions.HEALING->pick==1?"每人求医再省 2 银":"有粮时每日多照料 1 名普通伤员";
            case Professions.WORKS->pick==1?"造撞车和投石车少用 2 小时，云梯和火罐少用 1 小时":"修墙用时减半，一次修复 40 点城防";
            default->pick==1?"面谈时交涉分再加 4 点":"写信时交涉分再加 4 点，也适用于敌国";
        };
    }
    private static String seconds(int ticks){
        int hundredths=ticks*5;
        return hundredths/100+(hundredths%100==0?"":hundredths%10==0?"."+hundredths%100/10:"."+hundredths%100)+" 秒";
    }
    /** A label and its value stay on the same line, including on the
     * smallest supported window. Never shorten a price or a condition. */
    private void pair(List<Row> rows,String label,String value){
        if(book.measure(label)+book.measure(value)+16<=span)
            rows.add(new Row(label,PINE,value,false));
        else add(rows,label+"为"+value+"。",PINE);
    }
    private void workActive(List<Row> rows){
        var p=c.professions;
        switch(track){
            case Professions.TRADE->{
                pair(rows,"经商增加的载重",p.pack()+" 件");
                pair(rows,"全队载货上限",c.capacity()+" 件");
                if(p.selected(track)==2)pair(rows,"陆路运费","减免 25%");
            }
            case Professions.HEALING->{
                pair(rows,"每名伤员诊金",p.doctor()+" 银");
                pair(rows,"此处有粮时","每天可治好 "+c.company.recovery(c)+" 人");
            }
            case Professions.WORKS->{
                pair(rows,"雇人造投石车","每架 "+p.buildingCost(1)+" 银");
                pair(rows,"每架工期",p.hours(1)+" 小时");
                pair(rows,"每次修墙","恢复 "+p.repair()+" 点城防");
            }
            default->{
                pair(rows,"当面谈判","交涉分 +"+p.influence(true));
                pair(rows,"书信往来","交涉分 +"+p.influence(false));
            }
        }
    }
    private void workDetails(List<Row> rows){
        var p=c.professions;
        if(level(track)<TOP){
            int got=p.today(c,track);
            add(rows,"今日已得 "+got+" 点熟练度，"+(got==Professions.DAY_MAX?"今天已到上限。":"还可再得 "+(Professions.DAY_MAX-got)+" 点。"),BROWN);
        }
        switch(track){
            case Professions.TRADE->{
                add(rows,"亲自卖货、结算陆路货车或在港口售货，每收回 "+Professions.TURNOVER+" 银货款，熟练度增加 1 点。",INK);
                if(level(track)<TOP&&p.today(c,track)<Professions.DAY_MAX)
                    add(rows,"分批卖也算。再收 "+(Professions.TURNOVER-p.remainder())+" 银可得下一点。",PINE);
                add(rows,"每升一阶，全队多装 2 件货。",BROWN);
            }
            case Professions.HEALING->{
                add(rows,"普通伤员在医帐养好一人，医术熟练度增加 2 点。付诊金治好一人得 1 点。",INK);
                add(rows,"每升一阶，诊金少付 1 银。重伤同袍的归队日在军旅名册里。",BROWN);
            }
            case Professions.WORKS->{
                add(rows,"造好投石车或撞车，熟练度增加 4 点。",INK);
                add(rows,"修墙、备齐守具或制成云梯、火罐各得 2 点。",INK);
                add(rows,"每升一阶，雇工费减去原价的 5%，只减整银。自备工料用量不变。",BROWN);
            }
            default->{
                add(rows,"同一位领主、同一件事，初次谈成得 4 点。",INK);
                add(rows,"从上回谈成并获得熟练度那天算，不足 28 天，再谈成不计。相隔 28 至 55 天得 2 点，满 56 天得 4 点。",INK);
                add(rows,"谈崩另算，每 28 天最多得 1 点。中途告辞不计。",INK);
                add(rows,"请领主替你和另一人说和，算另一件事。",BROWN);
                add(rows,"每升一阶，交涉分增加 1 点。交情、品性和所提条件都影响结果。",BROWN);
            }
        }
        if(p.lastDay(track)>0&&p.lastDay(track)!=c.day())
            add(rows,"上次在第 "+p.lastDay(track)+" 日获得 "+p.recent(track)+" 点熟练度。",BROWN);
        special(rows);
        if(selected(track)>0)add(rows,workEffect(selected(track)),PINE);
    }
    private void special(List<Row> rows){
        int pick=selected(track);
        add(rows,pick!=0?"已学会"+name(track,pick)+"，已放弃"+name(track,3-pick)+"。":
            ready(track)?"可选一项专长，选定后不能更改。":"熟练度满 "+need(SPECIAL)+" 点可选一项专长。",PINE);
    }
    private int top,end,start,span;
    TalentsBook(CampaignScreen book){this.book=book;}
    void turn(int direction){select(Math.floorMod(track+direction,COUNT));}
    void open(){select(track);offered=null;}
    private void select(int k){track=k;choice=leaf=0;edition++;}
    private Runnable guard(Runnable run){
        int current=edition;
        return ()->{if(edition==current){edition++;run.run();}};
    }
    void draw(GuiGraphics gui,Campaign state,int x,int y,int w,int h){
        g=gui;c=state;skills=c.talents;edition++;
        if(offered!=null&&(offered!=state||Util.getMillis()-sent>5000)){
            offered=null;select(track);
        }
        small=w<380||h<195;
        top=y+(small?29:35);end=y+h-(small?6:10);
        int margin=small?8:13,left=x+margin,nav=Math.min(147,(w-2*margin)*30/100);
        start=left+nav+(small?10:17);span=x+w-margin-start;
        g.fill(x+2,y+3,x+w+3,y+h+3,SHADOW);
        g.fill(x,y,x+w,y+h,0xffb3945d);
        Heraldries.vellum(g,x+1,y+1,w-2,h-2);
        Heraldries.wood(g,x+1,y+1,w-2,23);
        book.text(g,"主角成长",x+10,y+7,GOLD);
        int here=x+21+book.measure("主角成长"),room=x+w-124-here;
        String who=c.playerName+"（"+c.career.position()+"）",standing=who+"   声望 "+c.renown;
        String stats=standing+"   军功 "+c.career.merit;
        book.text(g,book.fit(book.measure(stats)<=room?stats:book.measure(standing)<=room?standing:who,room),here,y+7,CREAM);
        book.info(here,y+3,room,17,stats,c.honour.summary(c),"部队经验 "+c.xp+" 点，可用于兵员晋升与契约");
        boolean more=fieldWork?skills.available():c.professions.available();
        book.button(g,x+w-116,y+4,51,16,fieldWork?"武艺":"实务",more,
            fieldWork?"查看近战、射术、骑枪和行军":"查看经商、医术、营造和交涉",guard(this::changeBook));
        if(more)Heraldries.shine(g,x+w-69,y+5,3,GOLD);
        book.button(g,x+w-61,y+4,53,16,"行装",false,"返回行装",guard(()->book.showPage(CampaignScreen.GEAR)));
        drawRecord(left,nav);
    }
    private static String stage(int n){return n==TOP?"满阶":n+" 阶";}
    private static String percent(double value){
        int n=(int)Math.round(value*10);
        return (n%10==0?String.valueOf(n/10):n/10+".5")+"%";
    }
    private void icon(int i,int x,int y){
        if(fieldWork)g.renderItem(tools[i],x,y);
        else if(i==BLADE||i==BOW)g.renderItem(i==BLADE?sword:bow,x,y);
        else g.blit(BlockCrown.id("textures/item/"+(i==RIDE?"lance":"kit_2_2")+".png"),
            x,y,16,16,0,0,32,32,32,32);
    }
    private void tile(int i,int x,int y,int w,int h){
        boolean hot=book.link(x,y,w,h,guard(()->select(i))),active=i==track;
        int n=level(i),p=points(i),pick=selected(i);
        int prev=need(n),next=need(n+1);
        boolean ready=ready(i);
        String status=pick!=0?name(i,pick):ready?"可选专长":"差 "+(next-p)+" 点升阶";
        int middle=y+(h-4)/2,label=x+25,wide=w-30;
        g.fill(x,y,x+w,y+h,active?0xff755738:hot?0xffa78252:0x5c8a6335);
        g.fill(x+1,y+1,x+w-1,y+h-1,active?0xff354e43:hot?0xffefd6a0:0xffdfc798);
        int ink=active?CREAM:INK,gilt=active?GOLD:BROWN;
        icon(i,x+5,middle-8);
        int line=middle-(h>=39?11:5);
        book.text(g,name(i),label,line,ink);
        String level=stage(n);
        book.text(g,level,x+w-6-book.measure(level),line,gilt);
        if(h>=39)book.text(g,book.fit(status,wide),label,line+13,ready?active?GOLD:RED:gilt);
        int total=w-12,filled=n==TOP?total:total*(p-prev)/(next-prev);
        int b=y+h-6;
        g.fill(x+6,b,x+w-6,b+2,active?0xff24352f:0x745b422a);
        if(filled>0)g.fill(x+6,b,x+6+filled,b+2,active?GOLD:PINE);
        if(ready){
            Heraldries.shine(g,x+w-7,b,4,INK);
            Heraldries.shine(g,x+w-7,b,3,GOLD);
        }
        if(hot)book.tip(name(i)+"   "+stage(n),"熟练度 "+p+" 点"+(n<TOP?"，升阶需 "+next+" 点":"，已满阶"),pick!=0?"已学会"+name(i,pick):
            ready?"可选专长":"累积 "+need(SPECIAL)+" 点可选专长","左右方向键或滚轮切换");
    }
    private String effect(int pick){
        if(fieldWork)return workEffect(pick);
        return switch(track){
            case BLADE->pick==1?"剑斧伤害 +"+HEAVY+"%":"架开后还击伤害 +"+REPLY+"%";
            case BOW->(pick==1?"不足 ":"至少 ")+RANGE+" 格时箭伤 +"+AIM+"%";
            case RIDE->pick==1?"冲锋命中伤害 +"+IMPACT+"%":
                "命中后等 "+seconds(LanceRun.RECOVERY-QUICK)+" 即可再冲，比原来快 "+seconds(QUICK);
            default->pick==1?"行军速度 +"+PACE+"%":"编制多 "+LIMIT+" 人，超过 40 人后，每个多余的名额改为多带 "+PACK+" 件货";
        };
    }
    private void active(List<Row> rows){
        if(fieldWork){workActive(rows);return;}
        switch(track){
            case BLADE->{
                pair(rows,"剑斧伤害","+"+skills.percent(BLADE,0,false)+"%");
                pair(rows,"架开后还击伤害","+"+skills.percent(BLADE,0,true)+"%");
            }
            case BOW->{
                pair(rows,"不足 "+RANGE+" 格的箭伤","+"+skills.percent(BOW,0,false)+"%");
                pair(rows,"至少 "+RANGE+" 格的箭伤","+"+skills.percent(BOW,RANGE,false)+"%");
            }
            case RIDE->{
                pair(rows,"骑枪冲锋伤害","+"+skills.percent(RIDE,0,false)+"%");
                pair(rows,"再次冲锋需等",seconds(skills.recovery()));
            }
            default->{
                pair(rows,"行军速度","+"+percent((skills.pace()-1)*100));
                pair(rows,"全队编制上限",c.limit()+" 人");
                if(skills.pack(c)>0)pair(rows,"多出的载重",skills.pack(c)+" 件");
            }
        }
    }
    private record Row(String text,int ink,String value,boolean continuation){}
    private void add(List<Row> paragraphs,String line,int ink){
        boolean more=false;
        for(String part:book.spokenLines(line,span-4)){
            paragraphs.add(new Row(part,ink,"",more));more=true;
        }
    }
    private void details(List<Row> rows){
        int level=level(track);
        active(rows);
        int p=points(track);
        add(rows,"熟练度 "+p+" 点，"+(level<TOP?"再得 "+(need(level+1)-p)+" 点升阶。":"已达最高阶。"),BROWN);
        if(fieldWork){workDetails(rows);return;}
        switch(track){
            case BLADE->{
                add(rows,"剑斧命中、架开、还击各得 1 点熟练度。",INK);
                add(rows,"架开与还击每场各计两次。",BROWN);
            }
            case BOW->{
                add(rows,"近射命中得 1 点熟练度，远射得 2 点。",INK);
                add(rows,"箭中目标时相距至少 "+RANGE+" 格算远射。",BROWN);
            }
            case RIDE->{
                add(rows,"持骑枪直线冲刺，蓄满后命中得 2 点熟练度。",INK);
                add(rows,"原地刺击和撞盾受阻不计。",BROWN);
            }
            default->{
                add(rows,"亲率部下在舆图上每走 "+PER_ACTION+" 格得 1 点熟练度。",INK);
                if(level<TOP)add(rows,"本段已走 "+skills.distance()+" 格。",BROWN);
                add(rows,"随军、步行探访与海航不计。",BROWN);
            }
        }
        if(track!=MARCH){
            add(rows,"亲历野战或攻守战，每场至多 "+PER_FIGHT+" 点。",BROWN);
            if(skills.lastDay()>0)add(rows,"第 "+skills.lastDay()+" 日亲战，"+name(track)+"熟练度增加 "+skills.lastGain(track)+" 点。",PINE);
        }
        special(rows);
        if(track!=MARCH){
            pair(rows,"当前兵刃",c.smithy.weaponName(c));
            add(rows,"命中伤害至少 "+THRESHOLD+" 才计，每个对手每类计前两次。",BROWN);
            add(rows,"每升一阶，伤害增加 1%，每击最多额外造成 "+DAMAGE_CAP+" 点伤害。",BROWN);
        }else add(rows,"每升一阶，行军速度提高 0.5%。",BROWN);
        add(rows,"部队经验 "+c.xp+" 点。个人成长不消耗部队经验。",BROWN);
    }
    private String lock(){
        if(offered!=null)return "等候确认";
        if(selected(track)>0)return selected(track)==choice?"已选定":"已放弃";
        if(!ready(track))return "还差 "+(need(SPECIAL)-points(track))+" 点";
        if(c.domain.siege>=0)return "围城中";
        if(fieldWork&&c.naval.sailing())return "请先靠港";
        if(c.encounter>=0||c.mission.active())return "交战中";
        return "";
    }
    private void compare(List<Row> rows){
        int pick=selected(track);
        add(rows,"选「"+name(track,choice)+"」   "+effect(choice),PINE);
        add(rows,"选「"+name(track,3-choice)+"」   "+effect(3-choice),BROWN);
        if(fieldWork)workActive(rows);
        else if(track==MARCH){
            int room=Math.max(0,40-(20+c.renown/10+c.career.rank*2)),extra=Math.min(LIMIT,room);
            add(rows,"以当前军衔与声望，统御可增加 "+extra+" 人编制，行囊可多带 "+((LIMIT-extra)*PACK)+" 件货。",INK);
        }else add(rows,"按护甲减伤后计算，每击最多加 "+DAMAGE_CAP+"。",INK);
        if(pick==0){
            add(rows,"确认后永久选定"+name(track,choice)+"，放弃"+name(track,3-choice)+"。",RED);
            add(rows,"不扣银币或部队经验，装备不变。",BROWN);
        }else add(rows,"已选定"+name(track,pick)+"，已放弃"+name(track,3-pick)+"。",RED);
    }
    private void explain(int n,int x,int y,int width,int height){
        int selected=selected(track);
        String label=name(track,n);
        if(selected>0)label+=selected==n?"（已选）":"（放弃）";
        boolean enabled=(selected==n||selected==0&&ready(track))&&offered==null;
        book.button(g,x,y,width,height,label,enabled,effect(n),guard(()->{
            if(offered==null){choice=n;leaf=0;}
        }));
    }
    private void footer(int y,int height,boolean last){
        int gap=small?3:6,half=(span-gap)/2,x=start+half+gap;
        if(choice==0){
            explain(1,start,y,half,height);explain(2,x,y,half,height);
            return;
        }
        book.button(g,start,y,half,height,"返回",false,"返回"+name(track),guard(()->{choice=leaf=0;}));
        String why=lock();
        if(!last)why="请读至末页";
        if(!why.isBlank()){
            book.middle(g,why,x+half/2,y+(height-10)/2,BROWN);
            return;
        }
        int k=track,packet=ticket(k,choice);
        String warning="选定"+name(k,choice)+"，放弃"+name(k,3-choice);
        book.button(g,x,y,half,height,"确认专长",true,warning,guard(()->{
            if(packet<0||!lock().isEmpty()||ticket(k,choice)!=packet)return;
            offered=c;sent=Util.getMillis();Net.send(fieldWork?"profession":"talent",k,packet);
        }));
    }
    private void drawRecord(int left,int nav){
        int room=end-top,gap=small?2:4;
        for(int i=0;i<COUNT;i++){
            int a=top+room*i/COUNT,b=top+room*(i+1)/COUNT;
            tile(i,left,a,nav,b-a-(i==COUNT-1?0:gap));
        }
        int divider=(left+nav+start)/2;
        g.fill(divider,top,divider+1,end,0x5d896637);
        g.fill(divider+1,top,divider+2,end,0x64ffffdf);
        int height=small?16:20,button=end-height,begin=top+(small?17:22);
        int step=small?11:room<200?13:15;
        var rows=new ArrayList<Row>();
        if(choice>0)compare(rows);else details(rows);
        int available=button-begin-(small?4:8),count=Math.max(1,available/step);
        var cuts=new ArrayList<Integer>();
        for(int at=0;at<rows.size();){
            cuts.add(at);
            int next=Math.min(rows.size(),at+count);
            if(next<rows.size()&&rows.get(next).continuation()){
                int clause=next;
                while(clause>at&&rows.get(clause).continuation())clause--;
                if(clause>at)next=clause;
            }
            at=next;
        }
        int pages=cuts.size();
        cuts.add(rows.size());
        leaf=Math.min(leaf,pages-1);
        String heading=name(track)+"  "+(choice>0?name(track,choice):stage(level(track)));
        int right=start+span;
        book.text(g,heading,start+1,top+1,INK);
        if(pages>1){
            int current=leaf;
            if(leaf>0)book.button(g,right-92,top-1,29,14,"上页",false,"上一页",guard(()->leaf=current-1));
            book.middle(g,(leaf+1)+"/"+pages,right-46,top+1,INK);
            if(leaf+1<pages)book.button(g,right-29,top-1,29,14,"下页",false,"下一页",guard(()->leaf=current+1));
        }else{
            String mark=choice==0?"专长 "+(selected(track)>0?name(track,selected(track)):
                ready(track)?"可选":"未选"):"专长对照";
            if(book.measure(mark)+book.measure(heading)+9<=span)
                book.text(g,mark,right-book.measure(mark),top+1,BROWN);
        }
        g.fill(start,begin-4,right,begin-3,0x99805f35);
        int first=cuts.get(leaf),shown=cuts.get(leaf+1)-first;
        int pitch=shown<2?step:Math.min(step+(small?1:3),(available-10)/(shown-1));
        for(int i=0;i<shown;i++){
            Row line=rows.get(first+i);
            int at=begin+pitch*i;
            if(!line.value().isEmpty()){
                g.fill(start,at-1,right,at+10,i%2==0?0x248b652c:0x148b652c);
                int vx=right-4-book.measure(line.value());
                book.text(g,line.text(),start+2,at,INK);
                book.text(g,line.value(),vx,at,line.ink());
            }else book.text(g,line.text(),start+2,at,line.ink());
        }
        footer(button,height,leaf+1==pages);
    }
}
