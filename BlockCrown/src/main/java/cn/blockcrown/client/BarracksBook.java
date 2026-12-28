package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Barracks;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Company;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Lineup;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Roster.Man;
import cn.blockcrown.sim.TroopKit;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static cn.blockcrown.client.PeopleBook.*;
import static cn.blockcrown.sim.Campaign.UNITS;
import static cn.blockcrown.sim.Barracks.*;

/** One permanent roster entry and one portrait. Every preview is local. */
final class BarracksBook {
    private static final int CAREER=0,KIT=1,BRANCH=2,STUDY=3;
    private static final String[] TAB={"生涯","个人军械","兵种路线","兵种专修","返回名册"};
    private static final String[] STATUS={"在队","养伤","被俘","返乡","阵亡","驻防","离队"};
    private record Event(int day,String line){}
    private final List<Event> history=new ArrayList<>();
    private final ArmyBook army;
    private final CampaignScreen book;
    private GuiGraphics g;
    private Campaign c;
    private Man man;
    private int id,section,mode,branch,study,review=-1,generation,leaf,leaves;
    private int fx,fy,fw,fh,x,y,w,bottom,bh,pitch;
    private long pending;
    private boolean timeline,changed,compact,live;
    private float angle;
    BarracksBook(CampaignScreen book,ArmyBook army){this.book=book;this.army=army;}
    boolean active(){return id!=0;}
    void close(){id=0;c=null;man=null;pending=0;review=-1;generation++;}
    void open(Campaign state,Man m){
        close();id=m.id;section=CAREER;timeline=changed=false;angle=0;leaf=0;leaves=1;
        refresh(state,m);
    }
    void branch(Campaign state,Man m,int target,boolean learn){
        open(state,m);
        section=learn?STUDY:BRANCH;
        if(!learn)branch=target;
    }
    private void refresh(Campaign state,Man m){
        if(c==state&&man==m){
            if(pending!=0&&Util.getMillis()-pending>5000){pending=0;changed=true;}
            return;
        }
        boolean first=man==null,settled=pending!=0;
        c=state;man=m;live=m.status==Roster.READY;
        if(first||settled){
            mode=m.fitting();
            branch=m.role>0?m.role:Math.max(1,TroopKit.wish(m));
            study=Math.max(1,m.study());
        }
        if(review>=0&&review!=ticket(c,m,order())){review=-1;changed=true;}
        pending=0;history.clear();
        add(m.enlistedAtPost,"编入驻军");
        add(m.joined,"入伍地 "+(m.origin>=0&&m.origin<c.sites.size()?c.sites.get(m.origin).name:m.sourceLabel()));
        add(m.promoted,m.previousRole()>0?"民兵晋升":"晋升"+UNITS[m.role]);
        if(m.transferred()>0)add(m.transferred(),"从"+UNITS[m.previousRole()]+"转为"+UNITS[m.role]);
        if(m.study()!=0)add(m.studiedAt(),"习得专修"+Discipline.name(Discipline.stored(m)));
        add(m.lastBattle,"最近参战");
        add(m.lastWound,"最近负伤");
        add(m.lastRecovery,"最近伤愈归队");
        if(m.retired()>0)add(m.retired(),"退役暂留"+c.sites.get(m.restSite()).name);
        if(m.rejoined()>0)add(m.rejoined(),"重雇归队");
        if(m.lastReturn>Math.max(m.lastRecovery,m.rejoined()))add(m.lastReturn,"最近归队");
        if(m.left>0&&(m.left!=m.retired()||m.rejoined()>0))add(m.left,STATUS[m.status]);
        if(m.member>=0&&m.status==Roster.WOUNDED)add(c.roll.cohort.until[m.member],"预计归队");
        history.sort(Comparator.comparingInt(Event::day));
    }
    private void add(int day,String s){if(day>0)history.add(new Event(day,s));}
    private int order(){return section==KIT?mode:section==STUDY?STUDY_A+study-1:training(branch);}
    private void cancel(){review=-1;changed=false;generation++;}
    private void select(int n){cancel();if(section==KIT)mode=n;else if(section==STUDY)study=n;else branch=n;}
    void spin(int d){angle=(angle+30*d)%360;}
    void step(int d){
        if(pending!=0)return;
        if(section==KIT)select(Math.floorMod(mode+d,3));
        else if(section==BRANCH)select(Math.floorMod(branch-1+d,3)+1);
        else if(section==STUDY&&man.role>0)select(3-study);
        else if(timeline)leaf=Math.floorMod(leaf+d,leaves);
    }
    void scroll(double a,double b,double d){
        if(a>=fx&&a<fx+fw&&b>=fy&&b<fy+fh)spin(d>0?1:-1);else step(d>0?-1:1);
    }
    private void line(String s,int a,int b,int width,int color){
        book.text(g,book.fit(s,width),a,b,color);
        if(book.measure(s)>width)book.info(a,b,width,11,s);
    }
    private void action(int a,int b,int width,String text,boolean on,String tip,boolean enabled,Runnable apply){
        int stamp=generation;
        boolean ok=enabled&&pending==0;
        book.button(g,a,b,width,bh,text,on&&ok,tip,()->{
            if(stamp==generation&&pending==0&&ok){generation++;apply.run();}
        });
        if(!ok)g.fill(a+1,b+1,a+width-1,b+bh-1,0x4e160d08);
    }
    private void portrait(){
        int to=section==CAREER||!live?man.role:role(man,order());
        boolean outfit=section==CAREER||!live?man.issued(c):preview(c,man,order());
        boolean station=man.status==Roster.POSTED;
        if(live||station){
            ConversationPortrait.inspect(g,c,man,to,outfit,fx,fy,fw,fh,angle,"");
            book.info(fx,fy,fw,fh,"滚轮或左右键转身",UNITS[to]+"，持"+TroopKit.weapon(to,outfit),
                TroopKit.head(to,outfit,man.face(c))+"和"+TroopKit.body(to,outfit));
            action(fx,bottom,18,"‹",false,"向左转身",true,()->spin(-1));
            action(fx+fw-18,bottom,18,"›",false,"向右转身",true,()->spin(1));
            String style=station?"驻防":man.role!=to||outfit!=man.issued(c)?"试穿":outfit?"契约装":"常装";
            book.middle(g,book.fit(style,fw-38),fx+fw/2,bottom+(bh-10)/2,BROWN);
        }else{
            ConversationActor.dismiss();
            int mid=fy+(fh+bh)/2;
            g.fill(fx,fy,fx+fw,bottom+bh,0x4b483321);
            Heraldries.shield(g,fx+fw/2,mid-12,man.hasUniform()?man.uniformSide():c.gear.color,Math.min(fh/3,42));
            book.middle(g,STATUS[man.status],fx+fw/2,mid+18,RED);
        }
    }
    private void career(){
        int group=Lineup.group(man.role),grade=TroopKit.grade(man.fights);
        int a=y+(compact?14:21);
        if(timeline){
            int rows=Math.max(1,(bottom-a-2)/pitch);
            leaves=Math.max(1,(history.size()+rows-1)/rows);leaf=Math.min(leaves-1,leaf);
            if(history.isEmpty())line("旧册未记日期",x,a,w,BROWN);
            int jump=Math.min(w/3,65);
            for(int i=0;i<rows&&leaf*rows+i<history.size();i++){
                var row=history.get(leaf*rows+i);
                int b=a+i*pitch;
                line("第 "+row.day+" 日",x,b,jump-2,BROWN);
                line(row.line,x+jump,b,w-jump,row.day>c.day()?PINE:INK);
            }
            int edge=18;
            action(x,bottom,w/2,"返回生涯",false,"查看战绩与历练",true,()->timeline=false);
            if(leaves>1){
                int left=x+w/2+4;
                action(left,bottom,edge,"‹",false,"上页",true,()->step(-1));
                book.middle(g,(leaf+1)+" / "+leaves,(left+x+w)/2,bottom+(bh-10)/2,BROWN);
                action(x+w-edge,bottom,edge,"›",false,"下页",true,()->step(1));
            }
            return;
        }
        line("参战 "+man.fights+" 场，击倒 "+man.kills+" 人，负伤 "+man.wounds+" 次，归队 "+man.returns+" 次",x,a,w,INK);
        int y0=a+pitch+2,band=compact?15:21;
        for(int i=0;i<3;i++){
            int from=x+i*w/3,to=x+(i+1)*w/3-2;
            boolean earned=i<=grade;
            g.fill(from,y0,to,y0+band,earned?0x303c693c:0x23664a2b);
            g.fill(from,y0+band-2,to,y0+band,earned?0xaf395a39:SHADOW);
            String name=(i==0?"":i==1?VETERAN+" 仗 ":OLD_HAND+" 仗 ")+TroopKit.training(i==0?0:i==1?VETERAN:OLD_HAND);
            book.middle(g,book.fit(name,to-from-2),(from+to)/2,y0+(band-10)/2,earned?PINE:BROWN);
        }
        int start=y0+band+(compact?4:9);
        int leader=leader(c,man);
        String office=leader>0?Lineup.division(leader)+"队长":grade>0?"可任队长":"未满 3 场";
        String progress=grade==0?"再战 "+(VETERAN-man.fights)+" 场可领队，生命 +1 点":
            grade==1?"再战 "+(OLD_HAND-man.fights)+" 场可成老手，生命再 +1 点":"历练已满，生命 +2 点";
        String gear=(c.governor.serves(man)?"总督，":"")+worn(c,man);
        String path=man.study()>0?discipline(man):man.role==0?"民兵可晋升步兵、射手或骑兵。":"参战满 3 场可选兵种专修。";
        int i=0;
        for(String text:List.of(live?progress:STATUS[man.status]+"，"+TroopKit.training(man.fights)+"，生命 +"+grade+" 点",
            live?office+"，"+gear:gear,path,
            "转训保留战历，清除专修。", "同行作战 "+man.together+" 场，总计 "+man.fights+" 场")){
            if(start+i*pitch+10>bottom-1)break;
            line(text,x,start+i*pitch,w,i==0?PINE:BROWN);i++;
        }
        int half=(w-3)/2;
        action(x,bottom,half,"查看年表",false,"入伍、晋升与最近战事",true,()->{timeline=true;leaf=0;});
        if(live){
            boolean nominate=Lineup.eligible(man,group)&&leader==0;
            action(x+half+3,bottom,w-half-3,nominate?"预选领队":"野战布阵",nominate,
                nominate?"只在布阵页预选，确认部署后才生效":"查看开局军令和队长",true,()->army.commander(man));
        }else if(man.member>=0){
            action(x+half+3,bottom,w-half-3,"军旅记事",true,"查看同袍去留",true,()->book.service(350+man.member));
        }else if(man.status==Roster.WOUNDED){
            action(x+half+3,bottom,w-half-3,"前往医帐",true,"按名救治",true,()->army.treat(man));
        }else if(man.status==Roster.POSTED){
            action(x+half+3,bottom,w-half-3,c.governor.serves(man)?"总督差遣":"总督任免",true,
                "查看这处封地的驻防与差遣",true,()->book.governors(man.post,man.id));
        }else action(x+half+3,bottom,w-half-3,"返回旧部",false,"返回军籍",true,this::close);
    }
    private String discipline(Man m){
        int code=Discipline.stored(m);
        return Discipline.name(code)+"，"+Discipline.effect(code);
    }
    private void specialty(){
        int arm=man.role,start=y+(compact?14:20);
        if(arm==0){
            line("先晋升兵种，参战满 3 场可二选一。",x,start,w,BROWN);
            for(int i=1;i<=3;i++){
                int target=i;
                String l=Discipline.name(Discipline.sample(i,1,false)),r=Discipline.name(Discipline.sample(i,2,false));
                action(x,start+pitch+3+(i-1)*(bh+3),w,UNITS[i]+"可选"+l+"或"+r,false,
                    "预览"+UNITS[i]+"晋升条件",true,()->{section=BRANCH;select(target);});
            }
            action(x,bottom,w,"看生涯",false,"查看成长和战绩",true,this::careerTab);
            return;
        }
        int cell=(w-3)/2;
        for(int i=1;i<=2;i++){
            int pick=i,code=Discipline.sample(arm,i,false);
            String tag=Discipline.name(code)+(i==man.study()?"（已学）":"");
            action(x+(i-1)*(cell+3),start,i==1?cell:w-cell-3,tag,study==i,
                "熟手 "+Discipline.effect(code)+"，老手 "+Discipline.effect(code+6),true,()->select(pick));
        }
        int code=Discipline.sample(arm,study,false),n=order(),row=start+bh+(compact?4:7),slots=(bottom-row)/pitch;
        boolean learned=man.study()==study,old=man.fights>=OLD_HAND;
        String why=block(c,man,n);
        boolean ok=why.isEmpty();
        String price=Discipline.SILVER+" 银、"+Discipline.XP+" 点部队经验";
        String message=learned?(old?"已达最高阶":"再战 "+(OLD_HAND-man.fights)+" 场自动进阶"):
            !ok?why:changed?"情况有变，请重新核对":"二选一，转训清除专修。";
        int r=0;
        line("参战满 "+VETERAN+" 场，"+Discipline.effect(code),x,row+r++*pitch,w,learned&&!old?PINE:INK);
        line("参战满 "+OLD_HAND+" 场，"+Discipline.effect(code+6),x,row+r++*pitch,w,learned&&old?PINE:INK);
        line((arm==3?"骑战":"自动指挥")+"战力从 +0.08 点升至 +0.14 点",x,row+r++*pitch,w,BROWN);
        if(slots>=6)line(arm==3?"步战无骑术加成":"专修不改配装和日饷",x,row+r++*pitch,w,BROWN);
        if(slots>=7)line("现有 "+c.gold+" 银，"+c.xp+" 点部队经验",x,row+r++*pitch,w,BROWN);
        line(learned?"第 "+man.studiedAt()+" 日习得，参战 "+man.fights+" 场":"专修 "+price,x,row+r++*pitch,w,learned||ok?PINE:BROWN);
        line(message,x,row+r*pitch,w,learned||ok&&!changed?INK:RED);
        int left=Math.min(95,(w-3)*42/100);
        if(review>=0)action(x,bottom,left,"返回修改",false,"撤回本次选择",true,this::cancel);
        else action(x,bottom,left,"看生涯",false,"查看成长和战绩",true,this::careerTab);
        String label=learned?"已习得":"暂不可用";
        String tip=man.name+"专修"+Discipline.name(code)+"需 "+price+"。仅此人习得，转训后清除专修";
        submit(n,left,ok,label,"核对专修","确认专修",ok?tip:why);
    }
    private void careerTab(){section=CAREER;timeline=false;cancel();}
    private void choices(){
        int start=y+(compact?14:20),cell=(w-6)/3;
        boolean kit=section==KIT;
        int selected=kit?mode:branch;
        for(int i=0;i<3;i++){
            int v=kit?i:i+1;
            String name=kit?kit(v):UNITS[v];
            String hint=kit?v==FOLLOW?"按本兵种集体换装":v==PLAIN?"固定使用常装":"固定使用此兵种的契约装":
                UNITS[v]+"需 "+c.trainingPrice(v)+" 银、"+Campaign.XP[v]+" 点部队经验";
            action(x+i*(cell+3),start,i<2?cell:w-2*(cell+3),name,selected==v,hint,true,()->select(v));
        }
        int n=order(),to=role(man,n);
        boolean upgraded=preview(c,man,n),first=man.role==0,same=to==man.role;
        boolean needsContract=live&&kit&&mode==ISSUE&&!c.company.owns(man.role);
        boolean changing=!kit&&!same;
        int fee=changing?c.trainingPrice(to):0,xp=changing?Campaign.XP[to]:0;
        String why=block(c,man,n);
        boolean ok=why.isEmpty();
        int after=wages(c,man,n),load=loadChange(man,n);
        int armour=TroopKit.armour(to,upgraded)+(same?Discipline.armour(Discipline.stored(man)):0);
        String health="生命 "+TroopKit.health(to,upgraded,man.fights)+" 点，护甲 "+armour+
            " 点，日饷 "+TroopKit.pay(to,upgraded)+" 银";
        String weapon=TroopKit.weapon(to,upgraded)+"，"+TroopKit.body(to,upgraded);
        String pay="全队日饷从 "+c.wages()+" 银变为 "+after+" 银";
        String effect=mode==FOLLOW?"随全队换装":mode==PLAIN?"保留常装，不随队换发":"保留契约装，不随队卸下";
        String terms=load!=0?"，载重 "+(load>0?"+":"")+load+" 份":"";
        String price=fee+" 银、"+xp+" 点经验";
        boolean wish=first&&TroopKit.wish(man)==to;
        String plan=kit?effect:!changing?"现役兵种":(first?"晋升 ":"转训 ")+price+
            (wish&&load==0?"，合乎志愿":"");
        if(needsContract)plan="整队签约 "+Company.COST[to]+" 银、"+Company.TRAIN[to]+" 点经验";
        String notice=!ok?why:changed?"情况有变，请重新核对":
            kit?"只改此人，不另扣银币或经验。":
            man.study()>0?"清除"+Discipline.name(Discipline.stored(man))+"，随新队领装。":
            first&&wish?"士气 +"+Math.max(0,Math.min(3,100-c.morale))+" 点，随新队领装":
            "战历保留，随新队领装。";
        int row=start+bh+(compact?4:7),slots=(bottom-row)/pitch;
        if(!live){
            line(why,x,row,w,RED);
            line("军籍 "+UNITS[man.role]+"，"+TroopKit.training(man.fights),x,row+pitch,w,INK);
            line("个人装备与转训仅限在队士兵。",x,row+pitch*2,w,BROWN);
        }else{
            int r=0;
            line(weapon,x,row+r++*pitch,w,INK);
            line(health,x,row+r++*pitch,w,BROWN);
            if(slots>=6)line("头盔 "+TroopKit.head(to,upgraded,man.face(c)),x,row+r++*pitch,w,BROWN);
            if(slots>=7)line("现有 "+c.gold+" 银，"+c.xp+" 点部队经验",x,row+r++*pitch,w,BROWN);
            if(slots>=8)line("当前军械 "+worn(c,man),
                x,row+r++*pitch,w,BROWN);
            line(plan,x,row+r++*pitch,w,PINE);
            line(pay+terms,x,row+r++*pitch,w,ok?PINE:BROWN);
            line(notice,x,row+r*pitch,w,!ok||changed?RED:INK);
        }
        int left=Math.min(95,(w-3)*42/100);
        if(review>=0){
            action(x,bottom,left,"返回修改",false,"撤回本次选择",true,this::cancel);
        }else if(kit){
            action(x,bottom,left,"整队契约",needsContract,"查看契约及整队默认换装，另行确认",true,()->army.contract(man.role));
        }else if(leader(c,man)>0&&live){
            action(x,bottom,left,"改任队长",false,"打开布阵页，先解除领队职务",true,()->army.commander(man));
        }else action(x,bottom,left,"看生涯",false,"查看成长和战绩",true,this::careerTab);
        String title=kit?"换装":first?"晋升":"转训";
        String confirm=kit?(mode==FOLLOW?"恢复随队":mode==PLAIN?"确认常装":"确认契约装"):"确认"+title;
        String locked=live&&(kit?mode==man.fitting():same)?(kit?"当前配装":"现役兵种"):"暂不可用";
        String hint=ok?man.name+"，"+plan+"，"+pay+terms+(changing?"。"+notice+"归还旧装，不返还原费用":"")+
            "。"+PayrollBook.duration(cn.blockcrown.sim.Payroll.after(c,fee,0,after,0)):why;
        submit(n,left,ok,locked,"核对"+title,confirm,hint);
    }
    private void submit(int n,int left,boolean ok,String locked,String first,String confirm,String hint){
        String label=pending!=0?"等候回执":!ok?locked:review>=0?confirm:first;
        int packet=ticket(c,man,n),person=man.id;
        boolean approved=packet==review;
        action(x+left+3,bottom,w-left-3,label,ok,hint,ok,()->{
            if(!approved){review=packet;changed=false;return;}
            review=-1;pending=Util.getMillis();Net.send("soldier",person,packet);
        });
    }
    void draw(GuiGraphics gui,Campaign state,Man m,int a,int b,int width,int height){
        g=gui;refresh(state,m);generation++;
        compact=height<166;bh=compact?15:height<212?17:20;pitch=compact?12:height<212?15:17;
        int span=(width-12)/5;
        for(int i=0;i<5;i++){
            int k=i;
            action(a+i*(span+3),b,i==4?width-4*(span+3):span,TAB[i],section==i,TAB[i],true,()->{
                if(k==4){close();return;}
                cancel();section=k;timeline=false;
            });
        }
        int gap=compact?5:9;
        fw=Math.min(163,width*29/100);fx=a;fy=y=b+bh+gap;
        x=a+fw+gap;w=a+width-x;bottom=b+height-bh;fh=bottom-y-3;
        portrait();
        String heading=m.name+"（"+UNITS[m.role]+"）"+STATUS[m.status]+"，"+TroopKit.training(m.fights);
        if(m.study()!=0){
            String extended=heading+"，专修"+Discipline.name(Discipline.stored(m));
            if(book.measure(extended)<=w)heading=extended;
        }
        line(heading,x,y+1,w,live?RED:BROWN);
        if(section==CAREER)career();else if(section==STUDY)specialty();else choices();
    }
}
