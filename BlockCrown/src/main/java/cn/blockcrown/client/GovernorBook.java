package cn.blockcrown.client;

import java.util.List;
import cn.blockcrown.Net;
import cn.blockcrown.sim.*;
import cn.blockcrown.sim.Roster.Man;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import static cn.blockcrown.sim.Governor.*;

/** View a real post in the fief. A preview only reads one signed snapshot.
 * A different candidate, office, price, day or packet voids the review. */
final class GovernorBook {
    private static final int OFFICE=0, WORK=1, FAMILY=2, LEDGER=3;
    private static final String[] TABS={"总督任免","差遣","家人照应","收支","返回封地"};
    private static final int INK=0xff3c2b1d,MUTED=0xff755535,RED=0xff852e24,PINE=0xff2e5739;
    private final CampaignScreen book;
    private GuiGraphics g;
    private Campaign c;
    private Campaign.Site s;
    private List<Man> roster=List.of();
    private Man officer,selected;
    private Job job;
    private final Quote[] orders=new Quote[RECALL+1];
    private int site=-1,section,task,person,index,revision,review=-1,reviewTask;
    private int x,y,w,top,bottom,bh,pitch;
    private long pending;
    private boolean changed;
    GovernorBook(CampaignScreen screen){book=screen;}
    boolean active(){return site>=0;}
    void open(int site,int candidate){
        this.site=site;person=candidate;task=MUSTER;section=OFFICE;
        c=null;pending=0;reset();
    }
    private void reset(){review=-1;changed=false;revision++;}
    private void leave(){
        site=-1;pending=0;roster=List.of();c=null;selected=officer=null;s=null;
        ConversationActor.dismiss();reset();
    }
    private void page(int id){
        if(id==TABS.length-1){leave();return;}
        reset();section=id;
    }
    private void choose(int offset){
        reset();index=Math.floorMod(index+offset,roster.size());
        selected=roster.get(index);person=selected.id;
        orders[APPOINT]=c.governor.offer(c,site,APPOINT,person);
    }
    boolean turn(double amount){
        if(!active())return false;
        if(pending==0&&section==OFFICE&&!roster.isEmpty())choose(amount>0?-1:1);
        else if(pending==0&&section==WORK&&job==null){
            reset();task=MUSTER+Math.floorMod(task-MUSTER+(amount>0?-1:1),3);
        }
        return true;
    }
    private void snapshot(Campaign state){
        if(c==state){
            if(pending!=0&&Util.getMillis()-pending>5000){pending=0;reset();changed=true;}
            return;
        }
        boolean cancel=pending!=0&&job!=null;
        pending=0;c=state;revision++;
        s=c.sites.get(site);var gov=c.governor;
        roster=gov.candidates(c,site);officer=gov.officer(c,site);job=gov.job(site);
        if(s.lord!=Dominion.HOLDER){section=LEDGER;review=-1;}
        if(job!=null)task=job.task();
        selected=null;index=0;
        for(Man m:roster)if(m.id==person){selected=m;break;}
        if(selected==null&&!roster.isEmpty()){
            selected=officer!=null?officer:roster.stream().filter(m->m.fights>=Barracks.VETERAN).findFirst().orElse(roster.get(0));
        }
        if(selected!=null){person=selected.id;index=roster.indexOf(selected);}
        else person=0;
        for(int i=APPOINT;i<=RECALL;i++)orders[i]=gov.offer(c,site,i,person);
        if(review>=0){
            var now=orders[reviewTask];
            if(!now.available()||now.packet()!=review){review=-1;changed=true;}
        }
        if(cancel&&section==WORK&&job==null)section=LEDGER;
    }
    private void line(String text,int left,int b,int span,int color){
        book.text(g,book.fit(text,span),left,b,color);
        if(book.measure(text)>span)book.info(left,b,span,11,text);
    }
    private void row(String text,int b,int color){line(text,x+3,b,w-6,color);}
    /** Labels on the left, amounts and their units flush right. Keep the
     * actionable numbers visible even if an old character name runs long. */
    private void item(int a,int b,int span,String label,String value,int color){
        int edge=a+span-book.measure(value);
        if(edge-a>=book.measure(label)+5){
            book.text(g,label,a,b,MUTED);
            book.text(g,value,edge,b,color);
            return;
        }
        line(value,a,b,span,color);
        book.info(a,b,span,10,label,value);
    }
    private void item(int b,String label,String value,int color){
        item(x+3,b,w-6,label,value,color);
    }
    private void pair(int b,String first,String left,String second,String right){
        int span=(w-20)/2;
        item(x+3,b,span,first,left,INK);
        item(x+w-3-span,b,span,second,right,INK);
        g.fill(x+w/2,b-1,x+w/2+1,b+9,0x986e552b);
    }
    private void button(int a,int b,int width,String label,boolean on,String hint,boolean enabled,Runnable call){
        int stamp=revision;boolean ok=enabled&&pending==0;
        book.button(g,a,b,width,bh,label,on&&ok,hint,()->{
            if(stamp!=revision||pending!=0||!enabled)return;
            revision++;call.run();
        });
        if(!ok)g.fill(a+1,b+1,a+width-1,b+bh-1,0x550f0805);
    }
    private void instruction(int left,int width,int action,String label,String confirm){
        Quote q=orders[action];boolean accept=q.packet()==review&&review>=0;
        String text=pending!=0?"等候回执":accept?confirm:label;
        String hint=q.available()?(accept?confirm:"核对"+name(action)):q.blocked();
        button(left,bottom,width,text,q.available(),hint,q.available(),()->{
            if(!accept){review=q.packet();reviewTask=action;changed=false;return;}
            review=-1;pending=Util.getMillis();Net.send("governor",site,q.packet());
        });
    }
    private void back(int left,int width){
        button(left,bottom,width,"返回核对",false,"不下令",true,this::reset);
    }
    private void locate(int left,int width){
        if(c.here!=site)button(left,bottom,width,"定位封地",false,"地图定位，不出发",true,()->book.locate(site));
        else button(left,bottom,width,"打开军伍",false,"在花名册中按名调驻",true,()->book.showPage(CampaignScreen.ARMY));
    }
    void draw(GuiGraphics graphics,Campaign state,int a,int b,int width,int height){
        g=graphics;x=a;y=b;w=width;
        bh=height>=175?19:16;top=y+bh+6;bottom=y+height-bh;
        pitch=Math.min(19,(bottom-top)/7);
        if(site<0||site>=state.sites.size()){leave();return;}
        snapshot(state);
        for(int i=0;i<TABS.length;i++){
            int k=i,from=x+i*w/TABS.length,to=x+(i+1)*w/TABS.length;
            boolean allowed=s.lord==Dominion.HOLDER||i>=LEDGER;
            button(from,y,to-from-2,TABS[i],section==i,allowed?null:"已失去这处封地",allowed,()->page(k));
        }
        switch(section){
            case OFFICE->office();
            case WORK->duty();
            case FAMILY->family();
            default->ledger();
        }
    }
    private int picture(){
        int width=Math.min(w/3,Math.max(71,(bottom-top)*3/5));
        return Math.min(width,w-191);
    }
    private String post(){
        return s.name+(officer==null?"总督空缺":"总督"+officer.name);
    }
    private String work(){
        return job==null?"暂无差遣":name(job.task())+"已办 "+job.progress()+"/"+DAYS+" 日";
    }
    private void office(){
        if(selected==null){
            ConversationActor.dismiss();
            int gap=(bottom-top)/6;
            row(post(),top+gap/2,RED);
            row("在军伍花名册里派一名老兵驻守此地。",top+gap/2+gap,INK);
            row("任命须亲临封地，守军至少参战 "+Barracks.VETERAN+" 场。",top+gap/2+2*gap,INK);
            row("总督仍守城，军费照旧。",top+gap/2+3*gap,MUTED);
            row("可按次补兵、备粮或巡行安民。",top+gap/2+4*gap,PINE);
            locate(x,w);return;
        }
        int portrait=picture(),left=x+portrait+9,span=w-portrait-9;
        ConversationPortrait.inspect(g,c,selected,selected.role,false,x+2,top+1,portrait-3,bottom-top-6,0,"");
        book.info(x,top,portrait,bottom-top,selected.name+"驻防于"+s.name,"滚轮切换驻军");
        if(roster.size()>1){
            button(x,bottom,18,"‹",false,"上一名驻军",true,()->choose(-1));
            button(x+portrait-18,bottom,18,"›",false,"下一名驻军",true,()->choose(1));
        }
        book.middle(g,(index+1)+"/"+roster.size(),x+portrait/2,bottom+(bh-10)/2,MUTED);
        int step=Math.min((bottom-top)/6,22),b=top+(bottom-top-6*step)/3;
        boolean current=selected==officer,recall=review>=0&&orders[RECALL].packet()==review;
        int chosen=current?(recall?RECALL:RELEASE):APPOINT;
        line(post(),left,b,span,INK);
        item(left,b+step,span,selected.name+"（"+Campaign.UNITS[selected.role]+"）","参战 "+selected.fights+" 场",INK);
        if(current)item(left,b+step*2,span,"第 "+c.governor.since(site)+" 日就任",work(),PINE);
        else line("须参战满 "+Barracks.VETERAN+" 场。任职仍算驻军，不加饷。",left,b+step*2,span,MUTED);
        String detail=current?job==null?"卸任后仍守城，召回后归队":"召回终止差遣，退回 "+job.amount()+" 银":
            officer==null?"在本地任命，可从友方聚落传令":"接任后，前任仍在本地驻防";
        line(detail,left,b+step*3,span,MUTED);
        if(current)item(left,b+step*4,span,"召回后全队日饷",c.wages()+" 银 → "+recalledPay(c,selected)+" 银",INK);
        else{
        int half=(span-9)/2;
            item(left,b+step*4,half,"守军",s.guards()+"/"+c.guardLimit(s)+" 人",INK);
            item(left+half+9,b+step*4,span-half-9,"驻防日费",Dominion.upkeep(s)+" 银",INK);
        }
        String reason=!current?orders[APPOINT].blocked():!orders[RECALL].available()?orders[RECALL].blocked():"";
        String note=changed?"名册已更新，请重新核对":review>=0?"确认"+name(chosen)+selected.name:
            !reason.isEmpty()?reason:current?"可在差遣页下令":"任命后可按次下令";
        line(note,left,b+5*step,span,changed||!reason.isEmpty()?RED:PINE);
        int half=(span-3)/2,other=left+half+3,rest=span-half-3;
        if(review>=0){
            back(left,half);
            instruction(other,rest,chosen,"",recall?"确认召回":current?"确认卸任":"确认任命");
        }else if(current){
            if(job!=null)button(left,bottom,half,"查看差遣",false,work(),true,()->page(WORK));
            else instruction(left,half,RELEASE,"解除职务","确认卸任");
            instruction(other,rest,RECALL,"卸任并召回","确认召回");
        }else{
            locate(left,half);
            instruction(other,rest,APPOINT,officer==null?"任命总督":"更换总督","确认任命");
        }
    }
    private void route(int action,int from,int count,int y,int step){
        switch(action){
            case FOOD->{
                item(y,"从"+(from<0?"相邻本国市场":c.sites.get(from).name)+"运往"+s.name,"最多 "+count+" 份面包",INK);
                item(y+step,"按交货日行情结算","供方至少留 "+RESERVE+" 份",MUTED);
            }
            case MUSTER->{
                pair(y,"当地志愿兵",s.recruits+" 人","守军",s.guards()+"/"+c.guardLimit(s)+" 人");
                item(y+step,"增募 1 名民兵后，驻防日费",Dominion.upkeep(s)+" 银 → "+afterMuster(s)+" 银",INK);
            }
            default->{
                item(y,"当地现有面包 "+s.stock[0]+" 份","需用 2 份",INK);
                int trust=c.war.loyalty(site),support=c.compact.popularity(site);
                pair(y+step,"忠诚",trust+" → "+(trust+loyalty(c,site))+" 点",
                        "民心",support+" → "+(support+goodwill(c,site))+" 点");
            }
        }
    }
    private void charge(int b,int fee,int amount,int helper){
        g.fill(x,b-1,x+w,b+10,0x1c745634);
        pair(b,"传令费不退",fee+" 银","预留",amount+" 银");
        book.info(x,b,w,10,(helper<0?"":assistance(helper)+"协办，传令费省 2 银。")+"传令费不退。余款退回，办完即止。");
    }
    private void duty(){
        ConversationActor.dismiss();
        int half=(w-3)/2,right=x+half+3,rest=w-half-3;
        if(job!=null){
            int step=Math.min((bottom-top)/7,21),start=top+(bottom-top-7*step)/3;
            item(start,post(),work(),INK);
            route(job.task(),job.origin(),job.count(),start+step,step);
            charge(start+3*step,job.fee(),job.amount(),job.helper());
            pair(start+4*step,"下令","第 "+job.start()+" 日","最迟结清","第 "+job.expires()+" 日");
            String status=pause(c,site);
            if(status.isEmpty())item(start+5*step,"办完退回余款","还需 "+(DAYS-job.progress())+" 个安定日",PINE);
            else row("差遣暂停，"+status,start+5*step,RED);
            String block=orders[CANCEL].blocked();
            if(!block.isEmpty())row(block,start+6*step,RED);
            else item(start+6*step,"撤销只退预留款","退回 "+job.amount()+" 银",review>=0?RED:INK);
            if(review>=0)back(x,half);
            else button(x,bottom,half,"查看收支",false,"最近五笔",true,()->page(LEDGER));
            instruction(right,rest,CANCEL,"撤销差遣","确认撤销");return;
        }
        for(int i=MUSTER;i<=PATROL;i++){
            int k=i,lo=x+(i-MUSTER)*w/3,hi=x+(i-MUSTER+1)*w/3;
            button(lo,top,hi-lo-2,name(k),task==k,orders[k].blocked().isEmpty()?benefit(c,site,k):orders[k].blocked(),
                true,()->{reset();task=k;});
        }
        int head=top+bh+4,step=Math.min((bottom-head)/5,21);
        int start=head+(bottom-head-5*step)/3;
        Quote q=orders[task];
        if(officer==null){
            row(post(),start,RED);
            row("任命总督后可在安全的友方聚落传令。",start+step,INK);
            row(benefit(c,site,task),start+2*step,INK);
            row("每次预付，办完即止，未用的银币退回。",start+3*step,MUTED);
            item(start+4*step,"需 "+DAYS+" 个安定日","最长 "+TERM+" 日",MUTED);
            button(x,bottom,w,"前往任免",true,"从当地驻军中选任",true,()->page(OFFICE));return;
        }
        item(start,post(),"需 "+DAYS+" 个安定日，限 "+TERM+" 日",INK);
        route(task,q.origin(),q.count(),start+step,step);
        charge(start+3*step,q.fee(),q.amount(),q.helper());
        if(!q.available()||changed)row(!q.available()?q.blocked():"报价已变，请重新核对",start+4*step,RED);
            else item(start+4*step,(q.helper()>=0?assistance(q.helper())+"协办，":"")+"余款退回，办完即止。","预付 "+q.total()+" 银",PINE);
        if(review>=0)back(x,half);
        else button(x,bottom,half,"查看收支",false,"最近五笔",true,()->page(LEDGER));
        instruction(right,rest,task,"核对差遣","确认付 "+q.total()+" 银");
    }
    private void family(){
        Household family=c.household;
        int id=family.partner();
        boolean married=family.married(id),present=married&&family.present(c,id);
        String care=married?household(c,site):work();
        int keep=Math.max(202,book.measure(care));
        int width=present?Math.max(59,Math.min(picture(),w-keep-13)):0,move=present?width+10:3;
        if(present)ConversationPortrait.household(g,c,id,x+2,top+2,width-4,bottom-top-7,"");
        else ConversationActor.dismiss();
        int left=x+move,span=w-move-3,step=Math.min((bottom-top)/6,21);
        int start=top+(bottom-top-6*step)/3;
        line(post(),left,start,span,RED);
        line(married?Household.name(id)+"（"+Household.trade(id)+"）":"成婚后可在" + Council.TABS[Council.KINSHIP] + "页安排照应封地。",left,start+step,span,INK);
        line(care,left,start+2*step,span,PINE);
        line("家人照应不占总督一职。",left,start+3*step,span,MUTED);
        String helper="";
        for(int i=MUSTER;i<=PATROL;i++)if(orders[i].helper()>=0){
            helper=assistance(orders[i].helper())+"协办"+name(i)+"，传令省 2 银";break;
        }
        if(job!=null&&job.helper()>=0)helper=assistance(job.helper())+"协办"+name(job.task())+"，传令已省 2 银";
        line(helper.isEmpty()?"任职旅伴可在封地协办。":helper,left,start+4*step,span,INK);
        line("协办只减传令费，须与旅伴到场。",left,start+5*step,span,MUTED);
        int half=(w-3)/2;
        button(x,bottom,half,"查看差遣",false,work(),true,()->page(WORK));
        button(x+half+3,bottom,w-half-3,married?"前往" + Council.TABS[Council.KINSHIP]:"查看亲友",true,married?"按 U 看" + Council.TABS[Council.KINSHIP]:"按 P 看亲友",
            true,()->{if(married)book.familyPage(FamilyPages.HOME_LIFE);else book.familyContacts();});
    }
    private void ledger(){
        ConversationActor.dismiss();
        boolean own=s.lord==Dominion.HOLDER;
        int b=top+(bottom-top-7*pitch)/3;
        item(b,s.name,own?"最近五笔":"已失去封地",own?INK:RED);
        var entries=c.governor.statements(site);
        for(int i=0;i<entries.size();i++){
            int a=b+(i+1)*pitch;
            if(i%2==0)g.fill(x,a-1,x+w,a+pitch-1,0x16745634);
            row(entries.get(i),a,i==0?PINE:INK);
        }
        if(entries.isEmpty())row("尚无收支记录",b+pitch,MUTED);
        if(job==null)row("没有未结预款",b+6*pitch,MUTED);
        else item(b+6*pitch,work(),"在账 "+job.amount()+" 银",INK);
        if(own)button(x,bottom,w,"查看差遣",false,work(),true,()->page(WORK));
        else button(x,bottom,w,"返回领地",true,null,true,this::leave);
    }
}
