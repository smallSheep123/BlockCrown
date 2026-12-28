package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Barracks;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Payroll;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Roster.Man;
import cn.blockcrown.sim.TrainingRoll;
import cn.blockcrown.sim.TrainingRoll.Offer;
import cn.blockcrown.sim.TroopKit;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import static cn.blockcrown.sim.Campaign.UNITS;

/** Recruit names are local choices until one exact, complete roll is signed. */
final class TrainingBook {
    private static final int INK=0xff392818, GREEN=0xff265238, RED=0xff812e24, MUTED=0xff6d4b2c;
    private final CampaignScreen book;
    private final ArrayList<Integer> selected=new ArrayList<>();
    private List<Man> pool=List.of();
    private GuiGraphics g;
    private Campaign c;
    private Offer q;
    private int role,revision,page,rows,x,y,w,top,bottom,bh,left;
    private long sent;
    private float angle;
    private boolean review,complete,changed;
    TrainingBook(CampaignScreen book){this.book=book;}
    boolean active(){return role!=0;}
    void close(){
        c=null;q=null;role=0;selected.clear();pool=List.of();
        revision++;sent=0;review=changed=complete=false;
    }
    void open(Campaign campaign,int target,int preselect){
        close();role=target;angle=0;page=0;snapshot(campaign);
        if(preselect>0)fill(preselect);
    }
    private void capture(){
        q=TrainingRoll.offer(c,role,selected);
        revision++;review=complete=changed=false;
    }
    private void snapshot(Campaign state){
        if(state==c){
            if(sent!=0&&Util.getMillis()-sent>5000){sent=0;capture();changed=true;}
            return;
        }
        var before=q;
        boolean asked=review||sent!=0,answer=sent!=0;
        c=state;revision++;sent=0;
        pool=TrainingRoll.roll(c);
        if(answer&&selected.stream().allMatch(id->{
            Man m=c.roster.get(c,id);return m!=null&&m.role==role&&m.status==Roster.READY;
        })){
            complete=true;review=false;page=0;return;
        }
        if(complete){selected.clear();page=0;complete=false;}
        boolean removed=selected.removeIf(id->find(id)==null);
        q=TrainingRoll.offer(c,role,selected);
        if(answer||removed||asked&&!q.equals(before)){review=false;changed=true;}
    }
    private Man find(int id){
        for(Man m:pool)if(m.id==id)return m;
        return null;
    }
    private void change(int target){
        if(complete)selected.clear();
        role=target;page=0;capture();
    }
    private void select(int id){
        if(!selected.remove(Integer.valueOf(id))&&selected.size()<TrainingRoll.MAX)selected.add(id);
        capture();
    }
    private void fill(int n){
        int limit=Math.min(n,TrainingRoll.affordable(c,role));
        for(Man m:pool){
            if(selected.size()>=limit)break;
            if(TrainingRoll.individual(c,m,role).isEmpty()&&!selected.contains(m.id))selected.add(m.id);
        }
        capture();
    }
    private int pages(){return rows<1?1:Math.max(1,(pool.size()+rows-1)/rows);}
    void step(int n){
        if(review||complete||sent!=0)return;
        page=Math.floorMod(page+n,pages());revision++;
    }
    void spin(int n){if(sent==0)angle=(angle+n*30)%360;}
    private void button(int a,int b,int width,int height,String label,boolean on,String hint,boolean enabled,Runnable call){
        int stamp=revision;boolean ok=enabled&&sent==0;
        book.button(g,a,b,width,height,label,on&&ok,hint,()->{
            if(stamp!=revision||sent!=0||!enabled)return;
            revision++;call.run();
        });
        if(!ok)g.fill(a+1,b+1,a+width-1,b+height-1,0x510f0b09);
    }
    private void line(String text,int left,int b,int span,int color){
        book.text(g,book.fit(text,span),left,b,color);
        if(book.measure(text)>span)book.info(left,b,span,11,text);
    }
    private String details(Man m){
        int wish=TroopKit.wish(m);
        return m.name+(m.member>=0?"（同袍）":"")+"，参战 "+m.fights+" 场"+
            (wish>0?"，志愿当"+UNITS[wish]:"")+"，"+Barracks.worn(c,m);
    }
    private void names(){
        int controls=bottom-bh-3,room=controls-top;
        rows=Math.min(8,Math.max(1,room/(bh+2)));
        int height=Math.min(25,room/rows)-2;
        page=Math.min(page,pages()-1);
        for(int i=0;i<rows;i++){
            int seat=page*rows+i;
            if(seat>=pool.size())break;
            var m=pool.get(seat);int id=m.id;
            boolean chosen=selected.contains(id);
            String why=TrainingRoll.individual(c,m,role);
            if(why.isEmpty()&&!chosen&&selected.size()==TrainingRoll.MAX)why="每次至多选 5 人";
            int wish=TroopKit.wish(m);
            String who=(chosen?"已选 ":"")+m.name;
            String suffix=wish>0?"，愿当"+UNITS[wish]:m.fights>0?"，参战 "+m.fights+" 场":"，新兵";
            if(!why.isEmpty()&&Barracks.leader(c,m)>0)suffix="，队长";
            String label=who+suffix;
            if(book.measure(label)>left-3)label=who;
            button(x,top+i*(height+2),left,height,label,chosen,
                why.isEmpty()?details(m):m.name+"，"+why,chosen||why.isEmpty(),()->select(id));
        }
        if(pool.isEmpty())line("没有待训民兵",x+3,top+3,left-6,RED);
        button(x,controls,20,bh,"‹",false,"上一页",pages()>1,()->step(-1));
        book.middle(g,(page+1)+" / "+pages(),x+left/2,controls+(bh-10)/2,MUTED);
        button(x+left-20,controls,20,bh,"›",false,"下一页",pages()>1,()->step(1));
        int half=(left-3)/2;
        button(x,bottom,half,bh,"补至5人",false,"依次补足可负担人数，普通民兵优先",selected.size()<5&&
            TrainingRoll.affordable(c,role)>selected.size()&&pool.size()>selected.size(),()->fill(TrainingRoll.MAX));
        button(x+half+3,bottom,left-half-3,bh,"清空",false,"取消全部勾选",!selected.isEmpty(),()->{selected.clear();capture();});
    }
    private void signatures(){
        int step=Math.min(29,(bottom-top)/TrainingRoll.MAX);
        for(int i=0;i<selected.size();i++){
            int id=selected.get(i),b=top+i*step;
            var m=complete?c.roster.get(c,id):find(id);
            if(m==null)continue;
            if(complete){
                button(x,b,left,step-2,m.name+"（"+UNITS[role]+"）",true,"查看军籍",true,()->book.inspect(id));
            }else{
                g.fill(x,b,x+left,b+step-2,0x28536d37);
                int wish=TroopKit.wish(m);
                String label=m.name+(wish>0?"，愿当"+UNITS[wish]:"，参战 "+m.fights+" 场");
                line(label,x+4,b+(step-12)/2,left-7,INK);
                book.info(x,b,left,step-2,details(m));
            }
        }
        button(x,bottom,left,bh,complete?"继续点名":"返回修改",false,
            complete?"选择下一批民兵":"不晋升，修改名单",true,()->{
                if(complete){selected.clear();page=0;}
                capture();
            });
    }
    private void summary(){
        int start=x+left+9,span=w-left-9,depth=bottom-top;
        int fee=c.trainingPrice(role),cost=Campaign.XP[role];
        boolean kit=c.company.uses(role),picked=!selected.isEmpty();
        int row=Math.min(21,depth/7),b=top+(depth-row*7)/3;
        if(span>=235&&depth>=132&&picked){
            int width=Math.min(113,Math.min(depth*3/5,span-155));
            var first=complete?c.roster.get(c,selected.get(0)):find(selected.get(0));
            ConversationPortrait.inspect(g,c,first,role,kit,start+2,top+2,width-4,depth-7,angle,"");
            book.info(start,top,width,depth,first.name+"（"+UNITS[role]+"）"+(complete?"现役":"预览"),
                TroopKit.weapon(role,kit)+"，"+TroopKit.body(role,kit),"左右键转身");
            start+=width+5;span-=width+5;
        }else ConversationActor.dismiss();
        if(!picked){
            line("按名晋升"+UNITS[role],start,b,span,RED);
            line("每人 "+fee+" 银、"+cost+" 点经验",start,b+row,span,INK);
            line("现有 "+c.gold+" 银",start,b+2*row,span,MUTED);
            line("部队经验 "+c.xp+" 点",start,b+3*row,span,MUTED);
            line("本队民兵 "+pool.size()+" 人",start,b+4*row,span,INK);
            line("每次选 1 至 5 人",start,b+5*row,span,GREEN);
            String why=TrainingRoll.camp(c);
            line(!why.isEmpty()?why:changed?"名册有变，重新选人":"点名字勾选",start,b+6*row,span,why.isEmpty()?MUTED:RED);
        }else{
            String progress=complete?"已升":review?"确认晋升":"已选";
            line(progress+" " +UNITS[role]+" "+q.qty()+" 人",start,b,span,RED);
            line((complete?"付 ":"共 ")+q.silver()+" 银、"+q.xp()+" 点经验",start,b+row,span,INK);
            line(complete?"全队日饷 "+c.wages()+" 银":"日饷 "+c.wages()+" 银 → "+q.wages()+" 银",start,b+2*row,span,INK);
            String wear=kit?"契约装":"常装";
            line(wear+(q.load()>0?"，载重 +"+q.load()+" 份":"，每人日饷 "+TroopKit.pay(role,kit)+" 银"),start,b+3*row,span,MUTED);
            line(q.uniforms()>0?q.uniforms()+" 人改随队领装":"按兵种默认领装",start,b+4*row,span,q.uniforms()>0?RED:MUTED);
            String morale=q.spirit()>0?"合乎志愿，士气 +"+q.spirit()+" 点":
                q.qty()>1&&q.wishes()>0?"合训不加志愿士气":"士气不变";
            line(morale,start,b+5*row,span,q.spirit()>0?GREEN:MUTED);
            var supply=Payroll.after(c,q.silver(),0,q.wages(),0);
            String last=complete?"点名字查阅军籍":!q.available()?q.blocked():changed?"费用或名册有变":review?"自备粮饷 "+supply.days()+" 天":
                selected.size()>=TrainingRoll.MAX?"本批已满，点名撤选":"再点已选者可撤选";
            line(last,start,b+6*row,span,changed||!q.available()||review&&supply.days()<2?RED:GREEN);
        }
        int action=x+left+6,width=w-left-6;
        if(complete){
            button(action,bottom,width,bh,"回到征兵",true,"返回兵种预览",true,this::close);
        }else{
            String label=sent!=0?"等候回执":review?"确认晋升 "+q.qty()+" 人":"核对名单";
            button(action,bottom,width,bh,label,true,q.available()?"按名单统一晋升，战历保留。"+
                PayrollBook.duration(Payroll.after(c,q.silver(),0,q.wages(),0)):q.blocked(),q.available(),()->{
                if(!review){review=true;changed=false;return;}
                sent=Util.getMillis();Net.send("training",q.slots(),q.ticket());
            });
        }
    }
    void draw(GuiGraphics graphics,Campaign state,int a,int b,int width,int height){
        snapshot(state);g=graphics;x=a;y=b;w=width;
        bh=height<185?16:19;top=y+bh+4;bottom=y+height-bh;
        left=Math.min(185,(w-6)/2);
        for(int i=0;i<4;i++){
            int target=i+1,from=x+i*w/4,to=x+(i+1)*w/4;
            button(from,y,to-from-2,bh,i==3?"返回征兵":UNITS[target],i<3&&role==target,
                i==3?"取消选择，返回征兵":"保留勾选，查看晋升条件",true,()->{if(target==4)close();else change(target);});
        }
        g.fill(x+left+2,top,x+left+3,bottom-2,0x68765530);
        if(review||complete)signatures();else names();
        summary();
    }
}
