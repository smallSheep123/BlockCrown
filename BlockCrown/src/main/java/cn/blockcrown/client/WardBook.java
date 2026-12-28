package cn.blockcrown.client;

import cn.blockcrown.sim.Council;
import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Company;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Roster.Man;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.StringJoiner;

import static cn.blockcrown.client.PeopleBook.*;
import static cn.blockcrown.sim.Campaign.UNITS;
import static cn.blockcrown.sim.Company.*;

/** A quote is attached to a patient's number or an exact batch. Changing a
 * tab, amount, town, or the contents of the escort invalidates the review. */
final class WardBook {
    private static final int PAROLE=4;
    private static final String[] TAB={"医帐","按名救治","收取赎金","宽释俘虏","自愿入伍"};
    private static final String[] REVIEW={"核对救治","核对救治","核对赎金","核对宽释"};
    private final CampaignScreen book;
    private final ArmyBook army;
    private final ParoleBook parole;
    private final ArrayList<Man> patients=new ArrayList<>();
    private Campaign c;
    private Company unit;
    private GuiGraphics g;
    private int kind,amount,patient,edition,review=-1,first,hostage,need;
    private int ticket,maximum;
    private String comrades="",wounded="",deny="",total="";
    private boolean dirty=true;
    private long pending;
    private boolean changed;
    WardBook(CampaignScreen book,ArmyBook army){this.book=book;this.army=army;parole=new ParoleBook(book,army);}

    void open(int id){
        parole.reset();
        c=null;kind=id>0?PATIENT:BULK;patient=id;amount=1;review=-1;pending=0;changed=false;edition++;
    }
    private void refresh(Campaign state){
        if(c==state){
            if(pending!=0&&Util.getMillis()-pending>5000){pending=0;changed=true;}
            return;
        }
        c=state;unit=c.company;pending=0;first=0;hostage=-1;need=unit.exchangeNeed(c);dirty=true;
        patients.clear();
        var names=new StringJoiner("、");var arms=new StringJoiner("、");
        for(var m:c.roster.people(c)){
            if(m.status==Roster.CAPTURED&&m.member>=0&&hostage<0)hostage=m.member;
            if(m.status!=Roster.WOUNDED)continue;
            if(m.member<0)patients.add(m);
            else{
                if(first==0)first=m.id;
                names.add(m.name+" 第 "+c.roll.cohort.until[m.member]+" 日");
            }
        }
        for(int k=3;k>=0;k--)if(unit.wounded[k]>0)arms.add(UNITS[k]+" "+unit.wounded[k]+" 人");
        comrades=names.toString();wounded=arms.toString();
        if(index()<0)patient=patients.isEmpty()?0:patients.get(0).id;
        amount=Math.max(1,Math.min(amount,count()));
    }
    // Client snapshots are immutable. Look up the stable roster id and
    // compute the payroll only when a snapshot or draft actually changes.
    private void quote(){
        if(!dirty)return;
        int id=value();
        ticket=unit.wardTicket(c,kind,id);
        if(review>=0&&review!=ticket){review=-1;changed=true;}
        maximum=unit.available(c,kind);
        deny=unit.wardBlock(c,kind,id);
        total=deny.isEmpty()?result(kind==PATIENT?1:amount):deny;
        dirty=false;
    }
    private int index(){
        for(int i=0;i<patients.size();i++)if(patients.get(i).id==patient)return i;
        return -1;
    }
    private boolean doctor(){return kind==BULK||kind==PATIENT;}
    private int count(){return doctor()?unit.injured():unit.prisoners;}
    private int value(){return kind==PATIENT?patient:amount;}
    private void adjust(int n){review=-1;changed=false;amount=Math.max(1,Math.min(count(),n));dirty=true;edition++;}
    void step(int d){
        if(c==null||pending!=0||d==0)return;
        if(kind==PAROLE){parole.step(d);return;}
        if(kind!=PATIENT)adjust(amount+d);
        else if(!patients.isEmpty()){
            patient=patients.get(Math.floorMod(index()+d,patients.size())).id;
            adjust(1);
        }
    }
    private void tab(int k){parole.reset();kind=k;adjust(1);}
    private void line(String s,int x,int y,int w,int color){
        book.text(g,book.fit(s,w),x,y,color);
        if(book.measure(s)>w)book.info(x,y,w,11,s);
    }
    private void button(int x,int y,int w,int h,String label,boolean on,String tooltip,boolean ok,Runnable action){
        int seen=edition;
        boolean enable=ok&&pending==0;
        book.button(g,x,y,w,h,label,on&&enable,tooltip,()->{
            if(enable&&pending==0&&edition==seen){edition++;action.run();}
        });
        if(!enable)g.fill(x+1,y+1,x+w-1,y+h-1,0x590e0a09);
    }
    private String heading(){
        if(kind==PAROLE)return "押送 "+unit.prisoners+" 人，上限 "+unit.escort(c)+" 人，营救预留 "+need+" 人";
        return doctor()?"伤员 "+unit.injured(c)+" 人，普通兵 "+unit.injured()+" 人，同袍 "+(unit.injured(c)-unit.injured())+" 人":
            "押送 "+unit.prisoners+"/"+unit.escort(c)+" 人，已赎 "+unit.ransomed+" 人，宽释 "+unit.pardoned+" 人";
    }
    private String detail(int row){
        if(doctor()){
            if(row==0){
                if(kind==PATIENT&&patient>0){
                    Man m=patients.get(index());
                    return UNITS[m.role]+m.name+"第 "+m.lastWound+" 日负伤，已参战 "+m.fights+" 场";
                }
                return wounded.isEmpty()?"普通伤员休养期间免饷，归队后恢复日饷。":"普通伤员有"+wounded;
            }
            if(row==1&&first>0)return "同袍归队日，"+comrades;
            if(row==1||row==2&&first>0)return "粮食充足时每日可归队 "+unit.recovery(c)+" 名普通伤员。";
            return kind==PATIENT?"按名救治一人。重伤同袍照领军饷，按期归队。":
                "医师每人收 "+c.professions.doctor()+" 银，依次救治骑兵、射手、步兵、民兵。";
        }
        if(row==0)return kind==REDEEM?
            "每人 "+RATE+" 银，"+(unit.town(c)?"城中余 "+c.sites.get(c.here).cash+" 银，可赎 "+maximum+" 人":"在未受围的友好城镇收取赎金"):
            "每宽释 3 人得 1 点声望，全部放完才加士气。";
        if(row==1)return need>0?"换回被俘者须留 "+need+" 人，在"+(hostage>=0?"军旅名册":Council.TABS[Council.KINSHIP])+"中办理":
            "全队每日耗粮 "+c.dailyFood()+" 份，缺粮或押队不足时有人逃走";
        if(row==2)return "已收赎金 "+unit.ransomed*RATE+" 银，已宽释 "+unit.pardoned+" 人";
        return "未补给者优先离开，同情况下按被俘先后。";
    }
    private void controls(int x,int y,int w,int h){
        if(kind==PATIENT){
            int edge=Math.min(78,w/4);
            boolean many=patients.size()>1;
            button(x,y,edge,h,"上一人",false,"上一名普通伤员",many,()->step(-1));
            button(x+w-edge,y,edge,h,"下一人",false,"下一名普通伤员",many,()->step(1));
            String label=patient==0?"暂无普通伤员":patients.get(index()).name+"（第 "+(index()+1)+" 人，共 "+patients.size()+" 人）";
            button(x+edge+3,y,w-2*edge-6,h,label,true,"查看此人的花名册",patient>0,()->army.focus(patient));
            return;
        }
        int cell=(w-12)/5;
        button(x,y,cell,h,"少一人",false,"减少一人",amount>1,()->step(-1));
        book.middle(g,(count()>0?amount:0)+" 人",x+cell+3+cell/2,y+(h-10)/2,INK);
        button(x+2*(cell+3),y,cell,h,"多一人",false,"增加一人",amount<count(),()->step(1));
        int max=maximum;
        button(x+3*(cell+3),y,cell,h,"最多",false,"当前最多可办 "+max+" 人",max>0,()->adjust(max));
        int keep=Math.max(1,need),left=Math.min(max,unit.prisoners-keep);
        if(doctor())button(x+4*(cell+3),y,w-4*(cell+3),h,"一人",false,"只救治第一人",count()>0,()->adjust(1));
        else button(x+4*(cell+3),y,w-4*(cell+3),h,"留 "+keep+" 人",false,
            (left>0?"最多送还 "+left+" 人":"没有多余俘虏")+"，其余留在押队用于交换",left>0,()->adjust(left));
    }
    private void ledger(int x,int y,int w){
        g.fill(x,y,x+w,y+26,0x166f452b);
        for(int i=0;i<4;i++){
            int left=x+w*i/4,right=x+w*(i+1)/4;
            if(i>0)g.fill(left,y+3,left+1,y+23,SHADOW);
            String title=doctor()?UNITS[i]+"可战 "+c.troops[i]+" 人":switch(i){case 0->"现银";case 1->"声望";case 2->"士气";default->"存粮";};
            String item=doctor()?"普通伤员 "+unit.wounded[i]+" 人":
                switch(i){case 0->c.gold+" 银";case 1->c.renown+" 点";case 2->c.morale+" 点";default->c.foodDays()+" 日";};
            int span=right-left-5;
            book.middle(g,book.fit(book.measure(title)>span?title.replace(" ",""):title,span),(left+right)/2,y+2,BROWN);
            book.middle(g,book.fit(book.measure(item)>span?item.replace(" ",""):item,span),(left+right)/2,y+14,INK);
            if(doctor())book.info(left,y,right-left,26,title+"，"+item,"重伤同袍另计，按归队日复职。");
            else if(book.measure(item)>span)book.info(left,y,right-left,26,title+" "+item);
        }
    }
    private String result(int n){
        if(doctor()){
            int pay=c.wagesWith(unit.restoredPay(c,kind,value()));
            return (kind==PATIENT&&patient>0?patients.get(index()).name:"普通伤员 "+n+" 人")+"，付 "+n*c.professions.doctor()+" 银，归队后全队日饷 "+pay+" 银";
        }
        String stay="余俘 "+(unit.prisoners-n)+" 人";
        if(kind==REDEEM)return "赎金 +"+n*RATE+" 银，"+stay;
        return "声望 +"+unit.releaseFame(c,n)+" 点，士气 +"+unit.releaseMorale(c,n)+" 点，"+stay;
    }
    private String advice(int n){
        if(changed)return "情况有变，请重新核对。";
        if(doctor())return "现有 "+c.gold+" 银，付后余 "+(c.gold-n*c.professions.doctor())+" 银，待治 "+(unit.injured()-n)+" 人";
        if(unit.prisoners-n<need)return "留人不足，换回全部被俘者需 "+need+" 名俘虏";
        if(kind==REDEEM)return "收款后有 "+(c.gold+n*RATE)+" 银，城中余 "+(c.sites.get(c.here).cash-n*RATE)+" 银";
        return n==unit.prisoners?"本次将放尽俘虏，此后无法再用于交换。":"分批宽释合计人数，留俘仍需押送。";
    }
    private void alternate(int x,int y,int w,int h){
        if(review>=0)button(x,y,w,h,"返回修改",false,"取消核对，未收付银钱",true,()->adjust(amount));
        else if(doctor()&&(first>0||need==0))button(x,y,w,h,"重伤同袍",false,first>0?"查看归队日，"+comrades:"暂无重伤同袍",first>0,()->army.focus(first));
        else if(hostage>=0)button(x,y,w,h,"军旅换人",false,"前往军旅名册，查看被俘同袍",true,()->book.service(350+hostage));
        else if(need>0)button(x,y,w,h,cn.blockcrown.sim.Council.familyPrisoner(),false,"前往" + Council.TABS[Council.KINSHIP] + "，查看扣留与交换条件",true,()->book.familyPage(732));
        else button(x,y,w,h,"返回医帐",false,"查看伤员与日饷",true,()->tab(BULK));
    }
    private void approval(int x,int y,int w,int h,String reason,int n){
        int id=value(),packet=ticket;
        boolean clear=reason.isEmpty(),checked=review>=0&&review==packet;
        String approve=doctor()?"医治 "+n+" 人，付 "+n*c.professions.doctor()+" 银":
            kind==REDEEM?"送还 "+n+" 人，收 "+n*RATE+" 银":"确认宽释 "+n+" 人";
        String label=pending!=0?"等候回执":!clear?"暂不可用":checked?approve:REVIEW[kind];
        button(x,y,w,h,label,clear,total,clear,()->{
            if(!checked){review=packet;changed=false;return;}
            review=-1;pending=Util.getMillis();
            Net.send("ward",id,packet);
        });
    }
    void draw(GuiGraphics gui,Campaign state,int x,int y,int w,int h){
        g=gui;refresh(state);if(kind!=PAROLE)quote();edition++;
        int bh=h<151?15:h<190?18:21,space=h<151?3:h<190?5:8,step=h<151?12:16;
        int right=Math.min(135,w*28/100);
        line(heading(),x,y+1,w-right-3,INK);
        String silver=doctor()?"俘虏 "+unit.prisoners+" 人":"现银 "+c.gold+" 银";
        line(silver,x+w-Math.min(right,book.measure(silver)),y+1,right,BROWN);
        int nav=y+11+space,cell=(w-12)/5;
        for(int i=0;i<5;i++){
            int k=i;
            button(x+i*(cell+3),nav,i<4?cell:w-4*(cell+3),bh,TAB[i],i==kind,TAB[i],true,()->tab(k));
        }
        int details=nav+bh+space+1,footer=y+h-bh,preview=footer-2*step-space-1;
        if(kind==PAROLE){parole.draw(g,c,x,details,w,footer,bh,hostage,need);return;}
        if(h>=228){ledger(x,details,w);details+=33;}
        int band=Math.min(doctor()&&first==0?3:4,Math.max(2,(preview-details-bh-space*2-1)/step));
        int controls=preview-bh-space-2;
        int start=details+Math.max(0,(controls-details-band*step)/2);
        for(int i=0;i<band;i++){
            line(detail(i),x,start+i*step,w,i==0?INK:BROWN);
        }
        controls(x,controls,w,bh);
        String reason=deny;
        int n=kind==PATIENT?1:amount;
        boolean ok=reason.isEmpty();
        String secondary=ok?advice(n):doctor()?"现有 "+c.gold+" 银，每人 "+c.professions.doctor()+" 银，同袍按期归队":
            "当前押队 "+unit.prisoners+" 人，最多押送 "+unit.escort(c)+" 人";
        g.fill(x,preview-2,x+w,preview+2*step-1,review>=0?0x3c598048:0x1e7e5233);
        line(total,x+4,preview,w-8,ok?PINE:RED);
        line(secondary,x+4,preview+step,w-8,!doctor()&&unit.prisoners-n<need||changed?RED:BROWN);
        int side=Math.min(w/3,146);
        alternate(x,footer,side,bh);
        approval(x+side+4,footer,w-side-4,bh,reason,n);
    }
}
