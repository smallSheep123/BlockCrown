package cn.blockcrown.client;

import cn.blockcrown.sim.Barracks;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Roster.Man;
import cn.blockcrown.sim.TrainingRoll;
import cn.blockcrown.sim.TroopKit;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static cn.blockcrown.client.PeopleBook.*;
import static cn.blockcrown.sim.Campaign.UNITS;

/** A view of the existing roll. Branch selectors are preview filters, never
 * orders. The original record ID follows the person across every tab. */
final class ArmyIndex {
    private static final int TEAM=0,UP=1,STUDY=2,WISH=3,POST=4;
    private static final String[] TOP={"本队","晋升","待专修","志愿","驻防","返回"};
    private static final String[] WHY={
        "在队士兵和伤员，按兵种查找。点名字查看本人军籍。",
        "按晋升去向找民兵。点名字预览路线，需另行确认。",
        "已满三战且本兵种尚未专修。点名字预览两种专修。",
        "尚为民兵且有明确兵种志愿。点名字可查看对应路线。",
        "查看各地有军籍的守军。点名字查看驻地、装备与战绩。","回到军伍"
    };
    private final CampaignScreen book;
    private final ArmyBook army;
    private final ArrayList<Man> list=new ArrayList<>();
    private final ArrayList<Integer> posts=new ArrayList<>();
    private final int[] filters={-1,-1,-1,-1,-1};
    private Campaign c;
    private GuiGraphics g;
    private boolean open;
    private int tab,selected,rows,generation,x,y,w,bh,top,bottom;

    ArmyIndex(CampaignScreen book,ArmyBook army){this.book=book;this.army=army;}
    boolean active(){return open;}
    void close(){generation++;open=false;c=null;list.clear();posts.clear();}
    void open(Campaign state,int id){
        open=true;selected=id;read(state);
    }
    private int index(){
        for(int i=0;i<list.size();i++)if(list.get(i).id==selected)return i;
        return -1;
    }
    private void read(Campaign state){
        c=state;generation++;
        list.clear();posts.clear();
        int filter=filters[tab];
        if(tab==POST){
            for(Man m:c.roster.history(c))if(m.status==Roster.POSTED){
                if(!posts.contains(m.post))posts.add(m.post);
                list.add(m);
            }
            posts.sort(Integer::compare);
            if(!posts.contains(filter))filters[tab]=-1;
            else list.removeIf(m->m.post!=filter);
            list.sort(Comparator.comparingInt((Man m)->m.post).thenComparingInt(m->m.role));
        }else for(Man m:c.roster.people(c)){
            boolean ready=m.status==Roster.READY;
            if(switch(tab){
                case TEAM->(ready||m.status==Roster.WOUNDED)&&(filter<0||filter==m.role);
                case UP->ready&&m.role==0;
                case STUDY->ready&&m.role>0&&m.fights>=Barracks.VETERAN&&m.study()==0&&
                    (filter<0||filter==m.role);
                case WISH->TroopKit.wish(m)>0&&(filter<0||TroopKit.wish(m)==filter);
                default->false;
            })list.add(m);
        }
        if(tab==UP||tab==STUDY)list.sort(Comparator
            .comparingInt((Man m)->block(m).isEmpty()?0:1)
            .thenComparingInt(m->tab==UP&&TroopKit.wish(m)==target(m)?0:1)
            .thenComparing(Comparator.comparingInt((Man m)->m.fights).reversed()));
        if(index()<0&&!list.isEmpty())selected=list.get(0).id;
    }
    private int target(Man m){
        if(tab==WISH)return TroopKit.wish(m);
        if(tab!=UP)return m.role;
        if(filters[tab]>0)return filters[tab];
        int wish=TroopKit.wish(m);
        if(wish>0&&TrainingRoll.reason(c,m,wish).isEmpty())return wish;
        for(int k=1;k<4;k++)if(TrainingRoll.reason(c,m,k).isEmpty())return k;
        return Math.max(1,wish);
    }
    private String block(Man m){
        return tab==STUDY?Barracks.block(c,m,Barracks.STUDY_A):
            tab==WISH||tab==UP?TrainingRoll.reason(c,m,target(m)):"";
    }
    private void filter(int value){filters[tab]=value;read(c);}
    private void move(int value){generation++;selected=list.get(value).id;}
    void step(int d){
        if(!list.isEmpty()&&d!=0)move(Math.floorMod(index()+d,list.size()));
    }
    void spin(int d){
        if(tab==POST){
            int n=Math.floorMod(posts.indexOf(filters[tab])+1+d,posts.size()+1);
            filter(n==0?-1:posts.get(n-1));
        }else{
            int first=tab==TEAM?0:1;
            int n=Math.floorMod((filters[tab]<0?0:filters[tab]-first+1)+d,5-first);
            filter(n==0?-1:n-1+first);
        }
    }
    private void button(int a,int b,int width,String label,boolean on,String tip,Runnable act){
        int stamp=generation;
        book.button(g,a,b,width,bh,label,on,tip,()->{if(stamp==generation)act.run();});
    }
    private void line(String s,int left,int b,int span,int ink){
        book.text(g,book.fit(s,span),left,b,ink);
    }
    private void headings(){
        for(int i=0;i<TOP.length;i++){
            int k=i,from=x+i*w/TOP.length,to=x+(i+1)*w/TOP.length;
            button(from,y,to-from-2,TOP[i],i==tab,WHY[i],()->{
                if(k==TOP.length-1){close();return;}
                tab=k;read(c);
            });
        }
        int b=y+bh+3;
        if(tab==POST){
            int current=filters[tab],edge=Math.min(69,w/4);
            button(x,b,edge,"上一处",false,"切换驻地",()->spin(-1));
            button(x+w-edge,b,edge,"下一处",false,"切换驻地",()->spin(1));
            button(x+edge+3,b,w-2*edge-6,current<0?"全部驻地 "+posts.size()+" 处":c.sites.get(current).name,current>=0,
                "点击恢复全部驻地",()->filter(-1));
            return;
        }
        int n=tab==TEAM?5:4;
        for(int i=0;i<n;i++){
            int k=i==0?-1:tab==TEAM?i-1:i,from=x+i*w/n,to=x+(i+1)*w/n;
            String label=k<0?(tab==UP?"可选去向":"全兵种"):(tab==UP?"升":tab==WISH?"愿当":"")+UNITS[k];
            button(from,b,to-from-2,label,k==filters[tab],WHY[tab],()->filter(k));
        }
    }
    private String status(Man m,int branch,String lock){
        if(tab==POST)return c.sites.get(m.post).name+(c.governor.serves(m)?"总督":"驻军");
        if(tab==UP||tab==WISH)return (!lock.isEmpty()?"暂缓升":branch==TroopKit.wish(m)?"愿当":"升为")+UNITS[branch];
        if(tab==STUDY)return lock.isEmpty()?"可选专修":"暂不可学";
        if(m.status==Roster.WOUNDED)return "养伤中";
        if(Barracks.leader(c,m)>0)return "队长";
        if(m.study()>0)return Discipline.name(Discipline.stored(m));
        return TroopKit.training(m.fights);
    }
    private void row(Man m,int b,int height){
        int stamp=generation,branch=target(m);
        boolean track=tab==UP||tab==WISH,learn=tab==STUDY;
        var lock=block(m);
        String description=status(m,branch,lock);
        boolean hover=book.link(x,b,w,height-1,()->{
            if(stamp==generation)army.chooseIndex(m,track?branch:0,learn);
        });
        boolean selectedRow=m.id==selected;
        if(hover||selectedRow)g.fill(x,b,x+w,b+height-1,selectedRow?0xff57402b:0x4264381e);
        else g.fill(x,b+height-1,x+w,b+height,0x24613c1b);
        int a=x+4,y0=b+(height-10)/2,b1=x+w*27/100,b2=x+w*45/100,b3=x+w*63/100;
        int main=selectedRow?CREAM:INK,muted=selectedRow?GOLD:BROWN;
        line(m.name,a,y0,b1-a-3,main);
        line(UNITS[m.role],b1,y0,b2-b1-3,muted);
        line("参战 "+m.fights+" 场",b2,y0,b3-b2-3,muted);
        int color=selectedRow?GOLD:!lock.isEmpty()||m.status==Roster.WOUNDED?RED:PINE;
        line(description,b3,y0,x+w-b3-3,color);
        if(hover)book.tip(m.name+"（"+UNITS[m.role]+"）"+description,
            "参战 "+m.fights+" 场，击倒 "+m.kills+" 人，"+Barracks.worn(c,m),
            lock.isEmpty()?WHY[tab]:lock+"，可先查看条件");
    }
    private void results(){
        int depth=bottom-top-3;
        rows=Math.max(1,Math.min(9,depth/(bh+1)));
        if(list.isEmpty()){
            String missing=switch(tab){
                case TEAM->"本队暂无这类士兵";
                case UP->"须有在队民兵才能晋升";
                case STUDY->"本兵种未专修者须参战满三场";
                case WISH->"暂无持此志愿的在队民兵";
                default->"暂无有名册的驻军";
            };
            book.middle(g,missing,x+w/2,top+depth/2-6,BROWN);
            book.info(x,top,w,depth,WHY[tab]);return;
        }
        int page=index()/rows,first=page*rows,total=1+(list.size()-1)/rows;
        int gap=Math.min(26,depth/rows);
        for(int j=0;j<rows&&first+j<list.size();j++)row(list.get(first+j),top+j*gap,gap);
        int edge=Math.min(66,w/5);
        if(total>1){
            button(x,bottom,edge,"上一页",false,"按页查找",()->move(Math.floorMod(page-1,total)*rows));
            button(x+w-edge,bottom,edge,"下一页",false,"按页查找",()->move((page+1)%total*rows));
        }
        String act=tab==STUDY?"看专修":tab==WISH||tab==UP?"看路线":"看军籍";
        String count="共 "+list.size()+" 人，第 "+(page+1)+"/"+total+" 页。点名"+act;
        book.middle(g,book.fit(count,w-2*edge-5),x+w/2,bottom+(bh-10)/2,INK);
        book.info(x+edge,bottom,w-2*edge,bh,WHY[tab],"上下键选人，左右键切换筛选，点姓名查看。");
    }
    void draw(GuiGraphics graphics,Campaign state,int a,int b,int width,int height){
        if(c!=state)read(state);
        g=graphics;x=a;y=b;w=width;bh=height<186?15:19;
        top=y+2*bh+6;bottom=y+height-bh;
        ConversationActor.dismiss();
        headings();results();
    }
}
