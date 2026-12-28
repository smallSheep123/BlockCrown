package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Company;
import cn.blockcrown.sim.Discipline;
import cn.blockcrown.sim.Roadfolk;
import cn.blockcrown.sim.MusterRoll;
import cn.blockcrown.sim.Payroll;
import cn.blockcrown.sim.Roster;
import cn.blockcrown.sim.Roster.Man;
import cn.blockcrown.sim.TroopKit;
import cn.blockcrown.sim.Terrain;
import cn.blockcrown.sim.TradeGuide;
import cn.blockcrown.sim.TrainingRoll;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.List;
import static cn.blockcrown.sim.Campaign.UNITS;

/** The roster follows a person, never an index in a formation. A preview may
 * model a future contract, but neither a preview nor a page turn equips it. */
final class ArmyBook {
    private static final int ROLL=0,TRAIN=1,KIT=2,WARD=3,OLD=4,LINEUP=6;
    private static final String[] TABS={"花名册","征兵升级","军械换装","伤兵俘虏","驻防旧部","军旅名册","野战布阵"};
    private static final String[] BRIEF={"名册","征兵升级","换装","伤俘","旧部","军旅","布阵"};
    private static final String[] STATE={"在队","负伤","被俘","返乡","阵亡","驻防","离队"};
    private static final int INK=0xff3b291a,MUTED=0xff5c3f28,RED=0xff852e24,GREEN=0xff2b5036,
        GOLD=0xffffd482,IVORY=0xffffedc6,LINE=0x706b4528;
    private final ItemStack[] insignia={new ItemStack(Items.WOODEN_SWORD),new ItemStack(Items.IRON_SWORD),
        new ItemStack(Items.BOW),new ItemStack(Items.SADDLE)};
    private final CampaignScreen book;
    private final LineupBook lineup;
    private final WardBook ward;
    private final BarracksBook barracks;
    private final TrainingBook training;
    private final PayrollBook payroll;
    private final ArmyIndex index;
    private Campaign c,loaded;
    private GuiGraphics g;
    private List<Man> men=List.of();
    private int page,selected=1,division,offset,rows,mode=-1,display=-1;
    private int x,w,top,end,space,photo,pw,detail,dw,faceTop,faceH;
    private float angle;
    private boolean narrow,shortPage,compare,speaking,asking,technique,companionStrip,findSelection=true;
    private int awaiting,afterId,activeId=1,archivedId,direct;
    private List<Roadfolk.Card> companionCards=List.of();
    ArmyBook(CampaignScreen book){
        this.book=book;lineup=new LineupBook(book);ward=new WardBook(book,this);
        barracks=new BarracksBook(book,this);
        training=new TrainingBook(book);
        payroll=new PayrollBook(book,this);
        index=new ArmyIndex(book,this);
    }
    private int fromEvent=-1;
    void muster(int event,boolean train){
        fromEvent=event;
        switchTo(train?TRAIN:ROLL);
    }
    void clearEvent(){
        index.close();
        payroll.close();
        training.close();
        if(fromEvent<0)return;
        fromEvent=-1;
        // The event's recruiting shortcut is temporary. The next B should
        // inspect the selected soldier, not leave the player on a sample kit.
        switchTo(ROLL);
    }
    void focus(int id){file(id,false);direct=id;}
    void file(int id,boolean old){switchTo(old?OLD:ROLL);choose(id);mode=-1;}
    void chooseIndex(Man m,int branch,boolean learn){
        file(m.id,m.status==Roster.POSTED);
        if(branch!=0||learn)barracks.branch(c,m,branch,learn);
    }
    void enlist(){switchTo(TRAIN);division=0;}
    void medical(){switchTo(WARD);}
    void treat(Man m){medical();ward.open(m.id);}
    void commander(Man m){switchTo(LINEUP);lineup.consider(m);}
    void contract(int role){switchTo(KIT);selectArm(role);}
    private void choose(int id){
        barracks.close();
        selected=id;angle=0;display=-1;speaking=asking=technique=false;findSelection=true;
    }
    private void switchTo(int dest){
        direct=0;
        index.close();
        payroll.close();
        barracks.close();
        training.close();
        if(dest==5){book.service(fromEvent>=0?fromEvent:c.roll.rollPending()?MusterRoll.ROLL:MusterRoll.SERVICE);return;}
        if(dest==OLD&&page!=OLD){activeId=selected;selected=archivedId;}
        if(dest!=OLD&&page==OLD){archivedId=selected;selected=activeId;}
        if(dest==TRAIN)division=0;
        if(dest==LINEUP)lineup.open(c,selected);
        if(dest==WARD)ward.open(0);
        if(dest==KIT){
            Man m=c==null?null:c.roster.get(c,selected);
            if(m!=null)division=m.role;
            compare=c!=null&&!c.company.uses(division);
        }
        page=dest;display=-1;findSelection=true;offset=0;speaking=asking=technique=false;angle=0;
    }
    private void selectArm(int role){
        division=role;angle=0;compare=!c.company.uses(role);
    }
    void spin(int d){
        if(index.active())index.spin(d);
        else if(payroll.active())payroll.step(d);
        else if(training.active())training.spin(d);
        else if(barracks.active())barracks.spin(d);
        else if(page==LINEUP)lineup.spin(d);
        else angle=(angle+30*d)%360;
    }
    void step(int d){
        if(index.active()){index.step(d);return;}
        if(payroll.active()){payroll.step(d);return;}
        if(training.active()){training.step(d);return;}
        if(barracks.active()){barracks.step(d);return;}
        if(page==LINEUP){lineup.step(d);return;}
        if(page==WARD){ward.step(d);return;}
        if(display>=0){display=Math.floorMod(display+d,3);return;}
        if(page==TRAIN||page==KIT){selectArm(Math.floorMod(division+d,4));return;}
        if(men.isEmpty())return;
        choose(men.get(Math.floorMod(index()+d,men.size())).id);
    }
    void scroll(double a,double b,double amount){
        if(index.active()){index.step(amount>0?-1:1);return;}
        if(payroll.active()){payroll.step(amount>0?-1:1);return;}
        if(training.active()){training.step(amount>0?-1:1);return;}
        if(barracks.active()){barracks.scroll(a,b,amount);return;}
        if(page==LINEUP){lineup.scroll(a,b,amount);return;}
        if(display>=0||a>=photo&&a<photo+pw&&b>=faceTop&&b<faceTop+faceH&&page!=WARD)spin(amount>0?1:-1);
        else step(amount>0?-1:1);
    }
    private int index(){
        for(int i=0;i<men.size();i++)if(men.get(i).id==selected)return i;
        return -1;
    }
    private List<Man> register(){
        if(page==OLD)return c.roster.history(c);
        var result=c.roster.people(c);
        if(page==ROLL){
            result.sort(java.util.Comparator.comparingInt(m->m.status==Roster.READY?(m.member>=0?0:1):2));
        }
        return result;
    }
    private void companion(int a,int b,int width,int height){
        int count=companionCards.size(),baseline=b+(height-10)/2;
        if(count>1&&width>=245){
            String header="同车 "+count+"/"+cn.blockcrown.sim.Tales.SEATS;
            int margin=book.measure(header)+9;
            line(header,a+1,baseline,margin-4,MUTED);
            a+=margin;width-=margin;
        }
        for(int i=0;i<count;i++){
            Roadfolk.Card card=companionCards.get(i);
            int id=card.id(),x0=a+i*width/count,span=a+(i+1)*width/count-x0-(i+1<count?2:0);
            String label=card.label(),talent=card.talent(),chapter=card.chapter();
            boolean hover=book.link(x0,b,span,height,()->book.showPage(12+id));
            g.fill(x0,b,x0+span,b+height,hover?0x506a4926:0x206a4926);
            g.fill(x0,b,x0+1,b+height,hover?RED:LINE);
            int labelSize=book.measure(label);
            if(count==1&&span>=labelSize+book.measure(talent)+book.measure(chapter)+28){
                int mark=x0+labelSize+12;
                line(label,x0+4,baseline,labelSize,GREEN);
                line(talent,mark,baseline,span-labelSize-book.measure(chapter)-24,INK);
                line(chapter,x0+span-book.measure(chapter)-4,baseline,book.measure(chapter),RED);
            }else{
                String title=labelSize<=span-6?label:Roadfolk.ALL[id].name();
                int left=book.measure(title);
                String trust="信任 "+c.tales.links[id].trust;
                String detail=count<3&&book.measure(chapter)+left+16<=span?chapter:trust;
                int need=book.measure(detail);
                if(span>=left+need+14){
                    line(title,x0+4,baseline,left,GREEN);
                    line(detail,x0+span-need-4,baseline,need,detail.equals(chapter)?RED:MUTED);
                }else center(title,x0,baseline,span,GREEN);
            }
            if(hover)book.tip("旅伴"+label+"，不占兵额",talent,chapter,"点击进入人物簿");
        }
    }
    private void load(){
        if(loaded==c&&mode==page)return;
        if(direct>0){
            // A field report or an actual garrison soldier can point here.
            // Resolve the correct roll against this packet, not a stale tab.
            Man m=c.roster.get(c,direct);direct=0;
            if(m!=null&&m.member<0&&m.status!=Roster.READY&&m.status!=Roster.WOUNDED)
                file(m.id,true);
        }
        boolean refreshed=loaded!=c;
        loaded=c;mode=page;
        men=register();
        if(refreshed&&awaiting!=0){
            Man m=c.roster.get(c,Math.abs(awaiting));
            if(m!=null&&((awaiting>0&&m.status==Roster.POSTED)||(awaiting<0&&m.status==Roster.READY))){
                switchTo(awaiting>0?OLD:ROLL);choose(m.id);mode=page;
                men=register();
            }
            awaiting=0;
        }
        if(refreshed&&afterId>0){
            for(Man m:c.roster.people(c))if(m.id>afterId){
                if(page!=ROLL&&page!=TRAIN){
                    switchTo(ROLL);mode=page;men=register();
                }
                choose(m.id);break;
            }
            afterId=0;
        }
        if(index()<0)choose(men.isEmpty()?0:men.get(0).id);
        // A recall can switch OLD to ROLL in this very packet.
        companionCards=page==ROLL?Roadfolk.cards(c):List.of();
    }
    private void line(String s,int a,int b,int limit,int color){
        book.text(g,book.fit(s,limit),a,b,color);
        if(book.measure(s)>limit)book.info(a,b,limit,11,s);
    }
    private void center(String s,int a,int b,int limit,int color){
        book.middle(g,book.fit(s,limit),a+limit/2,b,color);
    }
    private void rule(int a,int b,int width){
        g.fill(a,b,a+width,b+1,LINE);g.fill(a,b+1,a+width,b+2,0x52fff4c9);
    }
    private void button(int a,int b,int width,int height,String title,boolean lit,String hint,Runnable act){
        book.button(g,a,b,width,height,title,lit,hint,act);
    }
    private void action(int a,int b,int width,int height,String title,String cause,String hint,Runnable act){
        boolean ready=cause.isEmpty();
        button(a,b,width,height,title,ready,ready?hint:cause,ready?act:()->{});
        if(!ready)g.fill(a+1,b+1,a+width-1,b+height-1,0x460d0c0b);
    }
    void draw(GuiGraphics graphics,Campaign campaign,int a,int b,int width,int height){
        g=graphics;c=campaign;
        int r=a+width,bottom=b+height;
        narrow=width<456;shortPage=height<230;
        x=a+9;w=width-18;
        top=b+(shortPage?25:31);end=bottom-(shortPage?25:32);space=end-top;
        g.fill(a-2,b-2,r+2,bottom+2,0xf1372416);
        Heraldries.vellum(g,a,b,width,height);
        Heraldries.wood(g,a,b,width,top-b-4);
        g.renderOutline(a,b,width,height,0xff9b743e);
        load();
        int extra=narrow?12:0,nav=(width-28-extra)/TABS.length;
        for(int i=0;i<TABS.length;i++){
            int dest=i;
            boolean back=i==5&&fromEvent>=0;
            boolean roll=i==5&&!back&&c.roll.rollPending();
            String label=back?fromEvent==MusterRoll.ROLL?(narrow?"回点名":"返回点名"):(narrow?"回军旅":"返回军旅"):
                roll?(narrow?"点名":"首次点名"):(narrow?BRIEF:TABS)[i];
            button(a+4+nav*i+(i>TRAIN?extra:0),b+4,nav-2+(i==TRAIN?extra:0),top-b-12,label,page==i||roll,
                back?"回到刚才的军旅内容":roll?"第一次点名尚待答复":i==5?"同袍、点名与军中事件":TABS[i],()->switchTo(dest));
        }
        button(r-22,b+4,18,top-b-12,"×",false,"回到舆图",()->book.showPage(0));
        if(index.active()){index.draw(g,c,x,top,w,bottom-top-5);return;}
        if(payroll.active()){payroll.draw(g,c,x,top,w,bottom-top-5);return;}
        if(page==LINEUP){lineup.draw(g,c,x,top,w,bottom-top-5);return;}
        if(page==WARD){ward.draw(g,c,x,top,w,bottom-top-5);return;}
        if(page==TRAIN&&training.active()){training.draw(g,c,x,top,w,bottom-top-5);return;}
        if(barracks.active()&&index()>=0){
            barracks.draw(g,c,men.get(index()),x,top,w,bottom-top-5);
            return;
        }
        companionStrip=!companionCards.isEmpty()&&(men.isEmpty()||space>=137);
        if(companionStrip){
            companion(x,top,w,shortPage?14:18);
            top+=shortPage?17:23;space=end-top;
            shortPage=space<196;
        }
        int left=narrow?0:Math.min(137,w/4);
        pw=narrow?Math.max(68,w/4):Math.min(150,(w-left)*38/100);
        photo=x+left+(narrow?2:12);detail=photo+pw+(narrow?8:13);dw=x+w-detail;
        if(display>=0&&(page==TRAIN||page==KIT)){catalogue();return;}
        if(!narrow){
            int dx=x+left+5;
            g.fill(dx,top,dx+1,end,LINE);g.fill(dx+1,top,dx+2,end,0x6efff0bc);
        }
        if(page==ROLL||page==OLD)roll(left);
        else training(left);
        foot(end+5,height<230?15:20);
    }
    private String status(Man m){
        if(m.waiting(c))return "留在"+c.sites.get(m.restSite()).name;
        if(m.status==Roster.POSTED&&m.post>=0)return "驻守"+c.sites.get(m.post).name;
        if(m.member>=0&&m.status==Roster.WOUNDED)return "伤至第"+c.roll.cohort.until[m.member]+"日";
        if(m.member>=0&&m.status==Roster.CAPTURED)return "被俘至第"+c.roll.cohort.until[m.member]+"日";
        return STATE[m.status];
    }
    private String joined(Man m){
        if(m.enlistedAtPost>0){
            String where=m.origin>=0?c.sites.get(m.origin).name:"驻地";
            return "第 "+m.enlistedAtPost+" 日在"+where+"入册，"+(m.joined==0?"未随军":"第 "+m.joined+" 日追随");
        }
        return m.joined==0?"旧册未记追随日期":"第 "+m.joined+" 日追随，"+
            (m.origin>=0?c.sites.get(m.origin).name+" ":"")+m.sourceLabel();
    }
    private String record(Man m){
        return "参战 "+m.fights+" 场，击倒 "+m.kills+" 人，负伤 "+m.wounds+" 次，归队 "+m.returns+" 次";
    }
    private String dates(Man m){
        var events=new java.util.StringJoiner("，");
        if(m.promoted>0)events.add("第 "+m.promoted+" 日晋升");
            if(m.lastBattle>0)events.add("第 "+m.lastBattle+" 日出战");
            if(m.lastWound>0)events.add("第 "+m.lastWound+" 日负伤");
        if(m.lastReturn>0)events.add("第 "+m.lastReturn+" 日归队");
        if(m.left>0)events.add("第 "+m.left+" 日"+STATE[m.status]);
        return events.length()==0?"尚无个人战历":events.toString();
    }
    private void row(int a,int b,int width,int height,Man m,int role,boolean chosen,Runnable pick){
        boolean hover=book.link(a,b,width,height,pick);
        if(chosen||hover)g.fillGradient(a,b,a+width,b+height,chosen?0xff5e432e:0x4ea5713b,chosen?0xff493221:0x31a67337);
        else g.fill(a,b+height-1,a+width,b+height,0x29684627);
        if(chosen)g.fill(a,b,a+2,b+height,0xffd9a95b);
        g.renderItem(insignia[role],a+5,b+(height-16)/2);
        boolean two=height>=25;
        int base=b+(height-(two?22:10))/2;
        String label=m==null?UNITS[role]+" "+c.troops[role]+" 人":m.name;
        String sub=m==null?(page==KIT?Company.ISSUE[role]:role==0?"招募 "+c.hirePrice()+" 银":
            c.trainingPrice(role)+" 银、"+Campaign.XP[role]+" 点经验"):UNITS[role]+" "+status(m);
        if(!two&&m!=null)label+=" "+(m.status==Roster.READY?UNITS[role]:STATE[m.status]);
        line(label,a+25,base,width-28,chosen?IVORY:INK);
        if(two)line(sub,a+25,base+12,width-27,chosen?GOLD:m!=null&&m.status!=Roster.READY?RED:MUTED);
        if(m!=null&&m.member>=0&&two)Heraldries.shine(g,a+width-8,base+5,2,chosen?GOLD:RED);
        if(hover){
            if(m!=null)book.tip(m.name+"（"+sub+"）",joined(m),record(m));
            else book.tip(label,sub);
        }
    }
    private void pager(int a,int b,int width,int current,int count,int jump){
        int edge=width<90?15:19;
        button(a,b,edge,15,"<",false,"上一页",()->step(-jump));
        center((current+1)+"/"+count,a+edge,b+3,width-2*edge,INK);
        button(a+width-edge,b,edge,15,">",false,"下一页",()->step(jump));
    }
    private void roster(int width){
        int area=space-(shortPage?17:36);
        rows=Math.max(1,Math.min(8,area/(shortPage?19:25)));
        int pos=index(),pages=(men.size()+rows-1)/rows;
        if(findSelection||pos<offset||pos>=offset+rows)offset=pos/rows*rows;
        findSelection=false;
        int b=top;
        if(!shortPage){
            line((page==OLD?"驻防与旧部":"随军名册")+" "+men.size()+" 人",x+2,b+2,width-3,RED);
            rule(x,b+15,width);b+=19;
        }
        int pitch=Math.min(33,area/rows);
        for(int i=offset;i<Math.min(men.size(),offset+rows);i++){
            Man m=men.get(i);
            row(x,b,width,pitch,m,m.role,m.id==selected,()->choose(m.id));b+=pitch;
        }
        if(pages>1){
            int p=offset/rows;
            button(x,end-15,19,15,"<",false,"上一页",()->choose(men.get(Math.floorMod(p-1,pages)*rows).id));
            center((p+1)+" / "+pages,x+20,end-12,width-40,MUTED);
            button(x+width-19,end-15,19,15,">",false,"下一页",()->choose(men.get((p+1)%pages*rows).id));
        }else center("1 / 1",x,end-12,width,MUTED);
    }

    private void portrait(Man m,int role,boolean kit,String words,boolean present){
        faceTop=top+3;faceH=space-(narrow||!shortPage?25:7);
        if(present){
            ConversationPortrait.inspect(g,c,m,role,kit,photo,faceTop,pw,faceH,angle,words);
            book.info(photo,faceTop,pw,faceH,"滚轮或左右键转身","上下键查看下一人或兵种");
        }else{
            g.fill(photo,faceTop,photo+pw,faceTop+faceH,0x473c2916);
            g.renderOutline(photo,faceTop,pw,faceH,0x9e674122);
            int mid=faceTop+faceH/2;
            if(m.hasUniform()||m.status==Roster.WOUNDED)Heraldries.shield(g,photo+pw/2,mid-9,
                m.hasUniform()?m.uniformSide():c.gear.color,Math.min(35,faceH/3));
            else center(m.name,photo,mid-11,pw-6,MUTED);
            center(status(m),photo,mid+15,pw,RED);
        }
        if(narrow){
            if(page==ROLL||page==OLD)pager(photo,end-15,pw,index(),men.size(),1);
            else pager(photo,end-15,pw,division,4,1);
        }else if(!shortPage){
            if(present){
                button(photo,end-16,19,16,"<",false,"向左转身",()->spin(-1));
                button(photo+pw-19,end-16,19,16,">",false,"向右转身",()->spin(1));
            }
            center(!present?(m.status==Roster.WOUNDED?"养伤":"留档"):
                page==KIT&&kit!=c.company.uses(role)?"试穿预览":kit?"已换装":"常装",photo+20,end-13,pw-40,MUTED);
        }
    }
    static String stats(int role,boolean kit,int experience){
        return stats(role,kit,experience,0);
    }
    private static String stats(int role,boolean kit,int experience,int skill){
        return "生命 "+TroopKit.health(role,kit,experience)+" 点，护甲 "+(TroopKit.armour(role,kit)+Discipline.armour(skill))+
            " 点，日饷 "+TroopKit.pay(role,kit)+" 银";
    }
    private void statistics(Man m,int role,boolean kit,int b,boolean interactive){
        int height=shortPage?13:20,fights=m==null?0:m.fights;
        boolean roll=page==ROLL||page==OLD;
        boolean posted=roll&&m.status==Roster.POSTED,ward=roll&&m.status==Roster.WOUNDED;
        boolean archived=roll&&!posted&&!ward&&m.status!=Roster.READY;
        int skill=m!=null&&m.role==role?Discipline.stored(m):0;
        String details=stats(role,kit,fights,skill);
        if(archived||posted||ward){
            String pay=archived?"已离编":posted?"驻地供养":m.member>=0?"留饷 "+TroopKit.pay(role,kit)+" 银":"养伤免饷";
            details="生命 "+TroopKit.health(role,kit,fights)+" 点，护甲 "+(TroopKit.armour(role,kit)+Discipline.armour(skill))+" 点，"+pay;
        }
        int button=interactive?(shortPage?28:36):0;
        int available=dw-button;
        g.fill(detail,b,detail+dw,b+height,0x27755322);
        center(book.measure(details)>available?details.replace(" ",""):details,detail,b+(height-10)/2,available,INK);
        if(book.over(detail,b,available,height)){
            String sample=m==null?"兵种样例":m.name;
            String health=sample+"的基础生命 "+TroopKit.health(role,kit,0)+" 点，历练加成 +"+TroopKit.grade(fights)+" 点";
            String context=archived?"离队时编装存档":posted?"驻地常装，军饷由封地支付":
                ward?m.member>=0?"重伤同袍休养期间照领军饷":"普通伤员休养期间不领军饷":
                !roll?"预览按此兵历练计算，其他士兵保留各自战历":"在队时每日领取军饷";
            String training=skill==0?"参战满 3 场加 1 点生命，满 10 场共加 2 点。":Discipline.name(skill)+"，"+Discipline.effect(skill);
            book.tip(health,details,context,training);
        }
        if(interactive)button(detail+available,b,button,height,technique?"装备":"战法",technique,
            technique?"查看兵器、衣甲与披挂":"查看亲战招式与自动指挥战力",()->technique=!technique);
    }
    private void equipment(Man m,int role,boolean kit,int b,int step,boolean longList){
        if(technique){
            var notes=UnitNotes.get(role,kit,m!=null&&m.role==role?Discipline.stored(m):0);
            line(notes.attack(),detail,b,dw,INK);
            line(notes.trait(),detail,b+step,dw,MUTED);
            if(longList)line(notes.command(),detail,b+2*step,dw,GREEN);
            book.info(detail,b,dw,(longList?3:2)*step,notes.help());
            return;
        }
        int face=m==null?Terrain.hash(c.seed,11,role)%8:m.face(c);
        String weapon=TroopKit.weapon(role,kit),helm=TroopKit.head(role,kit,face),coat=TroopKit.body(role,kit);
        String boots=TroopKit.feet(role,kit),cloak=TroopKit.wrap(role,kit);
        if(longList){
            int cell=dw/2;
            line("兵器   "+weapon,detail,b,dw,INK);
            line("头盔   "+helm,detail,b+step,cell,MUTED);
            line("身甲   "+coat,detail+cell,b+step,dw-cell,MUTED);
            line("护胫   "+boots,detail,b+step*2,cell,MUTED);
            line("披挂   "+cloak,detail+cell,b+step*2,dw-cell,MUTED);
        }else{
            line(weapon+"、"+helm+"、"+coat,detail,b,dw,INK);
            line(boots+"、"+cloak+"，"+(kit?Company.ISSUE[role]:"常装"),detail,b+step,dw,MUTED);
            book.info(detail,b,dw,step*2,"兵器 "+weapon,"头盔 "+helm+"，身甲 "+coat,"护胫 "+boots+"，披挂 "+cloak,
                kit?Company.ISSUE[role]:"常装");
        }
    }
    private String armed(int role){
        return UNITS[role]+"，持"+TroopKit.weapon(role,c.company.uses(role));
    }
    private String price(int role){return c.trainingPrice(role)+" 银、"+Campaign.XP[role]+" 点经验";}
    /** Keep both currencies and their units when a four-column card is narrow. */
    private String charge(String price,int span){
        if(book.measure(price)<=span)return price;
        String tight=price.replace(" 银、","银 ").replace(" 点经验","点经验");
        return book.measure(tight)<=span?tight:tight.replace("银 ","银");
    }
    private String need(int role){
        int silver=c.trainingPrice(role)-c.gold,xp=Campaign.XP[role]-c.xp;
        return silver>0?"差 "+silver+" 银"+(xp>0?"、"+xp+" 点经验":""):xp>0?"差 "+xp+" 点经验":"";
    }
    private String reason(Man m,int role){
        String why=c.roster.reason(c,m.id,role);
        return !why.isEmpty()&&TrainingRoll.individual(c,m,role).isEmpty()?need(role):why;
    }
    private void promote(int a,int b,int width,int height,Man m,int role,boolean full){
        String why=reason(m,role);
        boolean wish=TroopKit.wish(m)==role;
        String title=full?m.name+"升为"+UNITS[role]:(width>=43?"升为":"")+UNITS[role];
        String hint=m.name+"升为"+armed(role)+"，花费 "+price(role)+(wish?"。合乎志愿，士气 +"+Math.max(0,Math.min(3,100-c.morale))+" 点":"")+
            (m.fitting()!=0?"。改按兵种默认领装":"")+"。全队日饷从 "+c.wages()+" 银变为 "+
            cn.blockcrown.sim.Barracks.wages(c,m,cn.blockcrown.sim.Barracks.training(role))+" 银";
        if(why.isEmpty())hint+="。"+PayrollBook.duration(Payroll.after(c,c.trainingPrice(role),0,
            cn.blockcrown.sim.Barracks.wages(c,m,cn.blockcrown.sim.Barracks.training(role)),0));
        action(a,b,width,height,title,why.isEmpty()?"":hint+"。"+why,hint,
            ()->Net.send("promote",m.id,role));
    }
    private void roll(int left){
        if(men.isEmpty()){
            center(page==OLD?"尚无调驻、阵亡或离队的旧部":"队伍暂无士兵",x,top+space/2-17,w,INK);
            button(x+(w-100)/2,top+space/2,100,17,page==OLD?"查看随军名册":"征兵与升级",true,null,
                ()->switchTo(page==OLD?ROLL:TRAIN));
            return;
        }
        if(!narrow)roster(left);
        Man m=men.get(index());
        boolean live=m.status==Roster.READY,posted=m.status==Roster.POSTED;
        boolean wounded=m.status==Roster.WOUNDED,retired=!live&&!posted&&!wounded;
        boolean issued=m.issued(c);
        int wish=TroopKit.wish(m);
        String words=live&&speaking?(asking&&wish>0?TroopKit.wishTalk(m):TroopKit.talk(c,m)):"";
        portrait(m,m.role,issued,words,live||posted);
        int xp=m.fights;
        String title=m.name+"（"+UNITS[m.role]+"）"+(c.governor.serves(m)?"总督 ":"")+status(m)+"，"+
            (m.study()>0?Discipline.name(Discipline.stored(m)):TroopKit.training(xp));
        int service=dw>=239?56:30;
        line(title,detail,top+1,dw-service-3,live?RED:MUTED);
        button(detail+dw-service,top-1,service,shortPage?13:15,service>30?"个人兵历":"兵历",true,
            "查看生涯、个人军械、兵种路线与专修",()->barracks.open(c,m));
        boolean mini=space<134;
        int u=top+(shortPage?13:19),pitch=shortPage?12:16;
        if(!shortPage)rule(detail,u-4,dw);
        String want=wish>0?"志愿当"+UNITS[wish]:"";
        if(wish>0&&(mini||speaking||space<216)){
            int reserve=book.measure(want)+6;
            line(joined(m),detail,u,dw-reserve,MUTED);
            line(want,detail+dw-reserve+6,u,reserve,GREEN);
        }else line(joined(m),detail,u,dw,MUTED);
        book.info(detail,u,dw,11,joined(m),dates(m),wish>0?want+"，单独升为"+UNITS[wish]+"，士气最多 +3 点":"旧册未记的战历从更新后开始累计");
        u+=pitch;
        if(!words.isEmpty()){
            statistics(m,m.role,issued,u,false);u+=shortPage?15:26;
            var lines=book.spokenLines("“"+words+"”",dw-14);
            int stride=shortPage?12:15,needed=18+(lines.size()-1)*stride;
            // Keep a gap above the action row. Give long answers the equipment area first.
            int stop=end-(shortPage?18:22);
            if(space>=150&&stop-u-3*pitch-3>=needed){
                equipment(m,m.role,issued,u,pitch,false);u+=2*pitch;
                line(record(m),detail,u,dw,INK);u+=pitch+3;
            }
            int speechHeight=Math.min(stop-u,Math.max(shortPage?41:61,needed+6));
            g.fill(detail,u,detail+dw,u+speechHeight,0x257b5528);
            g.fill(detail,u,detail+2,u+speechHeight,0xa4852e24);
            int visible=Math.min(lines.size(),Math.max(0,Math.floorDiv(speechHeight-18,stride)+1));
            int base=u+(speechHeight>=needed+6?7:4);
            for(int i=0;i<visible;i++){
                String s=lines.get(i);
                if(i==visible-1&&visible<lines.size())s+="…";
                line(s,detail+7,base,dw-14,INK);base+=stride;
            }
            if(visible<lines.size())book.info(detail,u,dw,speechHeight,m.name,words);
            else if(base+18<u+speechHeight)line("—— "+m.name,detail+7,base+7,dw-14,RED);
        }else if(retired&&!m.hasUniform()){
            rule(detail,u,dw);
            line(record(m),detail,u+6,dw,INK);
            u+=pitch+9;
            for(String s:book.lines(dates(m),dw)){
                if(u+pitch>end-36)break;
                line(s,detail,u,dw,MUTED);u+=pitch;
            }
            if(u+12<end-18)line("旧册未记当时衣装",detail,u,dw,RED);
            book.info(detail,top+32,dw,Math.max(16,space-56),record(m),dates(m),"旧册未记当时衣装");
        }else{
            statistics(m,m.role,issued,u,live||posted);u+=shortPage?15:26;
            boolean longList=!shortPage&&dw>=195;
            equipment(m,m.role,issued,u,pitch,longList);
            u+=(longList?3:2)*pitch;
            if(!shortPage){rule(detail,u+1,dw);u+=8;}
            line(record(m),detail,u,dw,INK);
            book.info(detail,u,dw,11,record(m),dates(m),"击杀只计亲战中本人击倒的敌兵");
            u+=pitch;
            if((live||posted)&&!mini&&u+11<end-(shortPage?36:65)){
                String detailText=xp>=10?"老手，亲战生命 +2 点":
                    xp>=3?"熟手，亲战生命 +1 点，再战 "+(10-xp)+" 场成为老手":
                    "生手，再战 "+(3-xp)+" 场成为熟手";
                line(detailText,detail,u,dw,MUTED);u+=pitch;
            }
            if(wish>0&&space>=216&&end-u>=73){
                line(want+"，单独晋升士气最多 +3 点",detail,u,dw,GREEN);u+=pitch;
            }
            if(live&&m.role>0&&end-u>=54){
                rule(detail,u+1,dw);
                line(dates(m),detail,u+9,dw,MUTED);
                book.info(detail,u+9,dw,11,dates(m));
                if(end-u>=68)line(issued?"军械 "+Company.ISSUE[m.role]:"军械 "+UNITS[m.role]+"常装",detail,u+25,dw,MUTED);
            }
            if(live&&m.role==0&&end-u>=(shortPage?34:43)){
                int gap=3,each=(dw-2*gap)/3;
                int height=shortPage?15:19,start=end-(shortPage?34:44);
                for(int i=0;i<3;i++){
                    int a=detail+i*(each+gap),role=i+1;
                    if(start-u>=13){
                        String cost=price(role),shown=charge(cost,each);
                        int ink=wish==role?GREEN:MUTED;
                        if(book.measure(shown)<=each)center(shown,a,start-13,each,ink);
                        else if(start-u>=24){
                            center(c.trainingPrice(role)+" 银",a,start-24,each,ink);
                            center(Campaign.XP[role]+" 点经验",a,start-13,each,ink);
                        }else center("晋升费用",a,start-13,each,ink);
                        book.info(a,start-13,each,11,"晋升"+UNITS[role]+"需 "+cost);
                    }
                    promote(a,start,each,height,m,role,false);
                }
            }else if(!live&&end-u>=(shortPage?30:38)){
                String condition=retired?"退役时穿"+(issued?Company.ISSUE[m.role]:"常装"):
                    posted?status(m)+"，驻军常装":
                    m.member>=0?status(m)+"，休养期间照领军饷":"医帐养伤，归队后恢复军饷";
                line(condition,detail,u+2,dw,RED);
                if(end-u>=(shortPage?45:56))line(dates(m),detail,u+pitch+3,dw,MUTED);
            }
        }
        int b=end-(shortPage?15:19),bh=end-b;
        int slots=live?3:2,cell=(dw+3)/slots;
        if(live){
            boolean next=speaking&&wish>0&&!asking;
            button(detail,b,cell-3,bh,next?"问志愿":speaking?"看装备":"交谈",true,
                next?"询问"+m.name+"想去哪一队":speaking?"返回个人装备":"和"+m.name+"说句话",()->{
                    if(next)asking=true;
                    else{speaking=!speaking;asking=technique=false;}
                });
        }
        int a=detail+(slots-2)*cell;
        if(m.member>=0){
            button(a,b,cell-3,bh,"军旅记事",false,"查看"+m.name+"的军旅与去留",()->book.service(350+m.member));
        }else if(c.governor.serves(m)){
            button(a,b,cell-3,bh,"总督任免",true,"查看差遣、卸任或召回",()->book.governors(m.post,m.id));
        }else if(live||m.status==Roster.POSTED){
            String why=c.roster.postReason(c,m.id,live);
            action(a,b,cell-3,bh,live?"调驻封地":"召回队中",why,live?"派此人驻守当地":"将此人调回随军名册",()->{
                awaiting=live?m.id:-m.id;Net.send("post",m.id,live?1:-1);
            });
        }else if(m.status==Roster.WOUNDED)button(a,b,cell-3,bh,"前往医帐",true,"救治伤员",()->{
            switchTo(WARD);if(m.member<0)ward.open(m.id);
        });
        else if(m.waiting(c))button(a,b,cell-3,bh,"重雇旧部",true,
            status(m)+"，至第 "+m.deadline()+" 日可重雇一次",()->payroll.open(c,m.id,true));
        else button(a,b,cell-3,bh,"回到名册",false,"查看随军名册",()->switchTo(ROLL));
        boolean train=live&&m.role==0&&(mini||space<150);
        button(a+cell,b,detail+dw-a-cell,bh,train?"升级":live?"试穿军械":"查看兵种",live,
            train?"选择此人的晋升兵种":"查看军械与所属兵种",()->{switchTo(train?TRAIN:KIT);selectArm(train?1:m.role);});
    }

    private String hireBlock(){
        if(c.domain.siege>=0)return "先解围，才能征兵";
        if(c.here<0)return "先前往村庄或城镇";
        var s=c.sites.get(c.here);
        String closed=TradeGuide.block(c,c.here);
        if(!closed.isEmpty())return closed;
        if(c.compact.draftFrozen(c,c.here))return "当地暂停征兵";
        if(s.recruits<=0)return "当地暂无志愿者";
        int above=c.company.occupied(c)-c.limit();
        if(above>0)return "超编 "+above+" 人，暂停征兵";
        if(above==0)return "编制已满，伤员也占编制";
        return c.gold<c.hirePrice()?"差 "+(c.hirePrice()-c.gold)+" 银":"";
    }
    private int batch(){return Screen.hasShiftDown()?5:1;}
    private int willing(){
        return hireBlock().isEmpty()?Math.min(Math.min(c.limit()-c.company.occupied(c),c.gold/c.hirePrice()),c.sites.get(c.here).recruits):0;
    }
    private void hire(int a,int b,int width,int height){
        int count=Math.min(willing(),batch());
        String why=hireBlock();
        String label=count>0?"征 "+count+" 人，付 "+(count*c.hirePrice())+" 银":"暂不可征";
        if(width<80&&count>0)label="征"+count+"人，付"+count*c.hirePrice()+"银";
        String hint=c.hirePrice()+" 银一人，按住 Shift 一次最多征 5 人";
        if(count>0){
            var supply=Payroll.hires(c,count);
            hint="单击立即征兵。"+c.sites.get(c.here).name+"可征 "+willing()+" 人，"+hint+
                "。征后全队日饷 "+supply.wages()+" 银，日粮 "+supply.daily()+" 份。"+
                PayrollBook.duration(supply)+PayrollBook.warningSuffix(c,count);
        }
        action(a,b,width,height,label,why,hint,()->{
            if(afterId>0)return;
            afterId=1;
            for(Man m:c.roster.people(c))afterId=Math.max(afterId,m.id);
            Net.send("hire",count,0);
        });
    }
    private void foot(int b,int height){
        rule(x,b-4,w);
        String left=(narrow?"编制 ":"队伍编制 ")+c.company.occupied(c)+"/"+c.limit()+" 人，经验 "+c.xp+" 点";
        if(!narrow)left+="，日饷 "+c.wages()+" 银，日粮 "+c.dailyFood()+" 份";
        int span=narrow?Math.max(70,book.measure("征5人，付"+5*c.hirePrice()+"银")+4):97;
        boolean shared=!companionStrip&&!companionCards.isEmpty();
        String label=narrow?"粮饷":"粮饷退役",find=narrow?"筛兵":"兵员筛选";
        int button=book.measure(label)+10,lookup=book.measure(find)+10,budget=w-span-button-lookup-13;
        var supply=Payroll.current(c);
        String funds=(c.roll.owed()>0?c.roll.payStatus():"按名退役或重雇")+"。"+PayrollBook.duration(supply)+PayrollBook.warningSuffix(c,0);
        button(x,b,button,height,label,c.roll.owed()>0||supply.days()<2||Payroll.waiting(c)>0,funds,()->payroll.open(c,selected,false));
        button(x+button+4,b,lookup,height,find,false,"按兵种、晋升、专修、志愿或驻地找人",()->index.open(c,selected));
        int start=x+button+lookup+9;
        if(shared){
            // Short windows have no spare row above the soldier. Keep all
            // four names live in the footer; numbers remain in the hover.
            int spare=budget-32*companionCards.size()-6;
            if(book.measure(left)>spare)left="编制 "+c.company.occupied(c)+"/"+c.limit()+" 人";
            if(book.measure(left)>spare)left="编制"+c.company.occupied(c)+"/"+c.limit()+"人";
            if(book.measure(left)>spare)left="";
            int edge=left.isEmpty()?0:book.measure(left)+6;
            companion(start+edge,b,budget-edge,height);
            budget=spare;
        }else if(book.measure(left)>budget){
            left="编制 "+c.company.occupied(c)+"/"+c.limit()+" 人，经验 "+c.xp+" 点";
            if(book.measure(left)>budget)left="编制 "+c.company.occupied(c)+"/"+c.limit()+" 人";
        }
        if(!left.isEmpty())line(left,start,b+(height-10)/2,budget,c.company.occupied(c)>c.limit()?RED:INK);
        String where=c.here<0?"路上":c.sites.get(c.here).name;
        String local=where+"，"+(willing()>0?"可征 "+willing()+" 人":hireBlock());
        int place=start+book.measure(left)+10;
        if(!narrow&&!shared&&x+w-span-place>=book.measure(local)+5)line(local,place,b+(height-10)/2,x+w-span-place-5,MUTED);
        if(!left.isEmpty())book.info(start,b,Math.min(budget,book.measure(left)),height,"在队 "+c.count()+" 人，伤员 "+c.company.injured(c)+" 人，占用编制 "+c.company.occupied(c)+"/"+c.limit()+" 人",
            "日饷 "+c.wages()+" 银，日粮 "+c.dailyFood()+" 份，队伍经验 "+c.xp+" 点",
            "编制随声望和军阶提高，上限 40 人",local);
        hire(x+w-span,b,span,height);
    }
    private String catalogueCost(int role){
        if(page==KIT)return c.company.owns(role)?"已签约":"签约 "+Company.COST[role]+" 银、"+Company.TRAIN[role]+" 点经验";
        return role==0?"征兵每人 "+c.hirePrice()+" 银":"晋升 "+price(role);
    }
    /** Equipment and branch comparison. Opening a card is purely local. */
    private void catalogue(){
        int btn=shortPage?15:18;
        int base=shortPage?end+20:end;
        int start=top+btn+(shortPage?3:8),h=base-start;
        boolean thin=w<370,brief=h<164||thin;
        int edge=x+w,slot=thin?35:46;
        int choices=slot*5;
        line(shortPage?"兵种对照（免费）":thin?"兵种对照":"兵种对照 "+(page==TRAIN?"征兵与晋升":"军械契约"),x+2,
            top+(btn-10)/2,Math.max(20,w-choices-4),RED);
        for(int i=0;i<3;i++){
            int key=i;
            button(edge-choices+i*slot,top,slot-2,btn,i==0?"现役":i==1?"常装":thin?"契装":"契约装",display==i,
                i==0?"各兵种当前发装":i==1?"全员常装预览":"全员契约装备预览",()->display=key);
        }
        button(edge-2*slot,top,slot-2,btn,"转身",false,"左右键或滚轮也能转身",()->spin(1));
        button(edge-slot,top,slot,btn,"返回",false,"回到"+UNITS[division]+"详情",()->{display=-1;angle=0;});
        int gap=thin?4:8,cell=(w+gap)/4;
        boolean split=cell-gap<book.measure("生命 26 点，护甲 12 点")+3;
        int caption=brief?(split?11:13):18,row=brief?(split?10:11):14;
        boolean fees=h>=185;
        for(int role=0;fees&&role<4;role++)fees=book.measure(catalogueCost(role))<=cell-gap-4;
        int lines=(brief?2:3)+(split?1:0)+(fees?1:0);
        int portraitH=h-caption-row*lines-btn-(brief?(split?5:7):12);
        for(int i=0;i<4;i++){
            int role=i;
            int a=x+i*cell,l=cell-gap;
            boolean kit=display==0?c.company.uses(i):display==2;
            int ph=start+caption;
            boolean hover=book.link(a,start,l,h-btn,()->openSample(role));
            g.fill(a,start,a+l,base-btn,hover?0x58c08a46:i==division?0x3d80572e:0x16644124);
            String arm=page==KIT?(kit?Company.ISSUE[role]:"常装"):c.troops[i]+" 人";
            center(UNITS[i]+" "+arm,a,start+(caption-10)/2,l,RED);
            if(portraitH>=48)
                ConversationPortrait.inspect(g,c,null,i,kit,a+3,ph+2,l-6,portraitH,angle,"");
            else g.renderItem(insignia[i],a+l/2-8,ph+portraitH/2-6);
            int y=ph+portraitH+(brief?5:8);
            String health="生命 "+TroopKit.health(i,kit,0)+" 点";
            String armour="护甲 "+TroopKit.armour(i,kit)+" 点";
            String wages="日饷 "+TroopKit.pay(i,kit)+" 银";
            String vital=health+"，"+armour;
            if(split){
                center(health,a,y,l,INK);
                y+=row;
            }
            center(split?armour:vital,a,y,l,INK);
            center(wages,a,y+row,l,MUTED);
            UnitNotes notes=UnitNotes.get(i,kit);
            if(!brief){
                String specialty=switch(i){
                    case 2->"射程 "+TroopKit.BOW_NEAR+"–"+TroopKit.bowRange(false)+" 格";
                    case 3->{
                        String attack="冲锋伤害 "+TroopKit.charge(kit)+" 点";
                        String full=attack+"，增载 "+TroopKit.HORSE_LOAD+" 份";
                        yield book.measure(full)<=l?full:attack;
                    }
                    default->notes.attack().replace("可为同伴截刀","截刀").replace("可举盾自保","举盾");
                };
                center(specialty,a,y+2*row,l,GREEN);
            }
            String cost=catalogueCost(i);
            String detailHint=page==TRAIN?role==0?"查看民兵详情，在详情页右下角征兵":"按现役装备查看晋升条件":"查看"+UNITS[i]+"装备";
            if(hover)book.tip(UNITS[i]+"，"+(kit?Company.ISSUE[role]:"常装"),TroopKit.weapon(i,kit)+"，"+TroopKit.body(i,kit),
                health+"，"+armour+"，"+wages,notes.attack(),notes.trait(),notes.command(),cost+"。"+detailHint);
            if(fees)center(cost,a,y+3*row,l,INK);
            button(a,base-btn,l,btn,"查看"+UNITS[i],i==division,
                detailHint+"，"+cost+"。预览不扣费",()->openSample(role));
        }
        if(shortPage)return;
        rule(x,end+1,w);
        String help=thin?"点兵种看详情，预览免费":page==TRAIN?
            "各兵种以生手为例，预览免费。点立像看详情，在详情页右下角征兵。":
            "各兵种以生手为例，不含历练加成。点立像看装备详情，预览免费。";
        center(help,x,end+(shortPage?8:10),w,MUTED);
    }
    private void openSample(int role){
        int prior=display;
        display=-1;selectArm(role);
        if(page==KIT)compare=prior==0?c.company.uses(role):prior==2;
        technique=false;
    }
    private void training(int left){
        boolean kitPage=page==KIT;
        boolean tiny=space<137;
        int role=division;
        if(!narrow){
            int b=top;
            if(!shortPage){
                line(kitPage?"军械契约":"兵种与编制",x+1,b+2,left-2,RED);
                rule(x,b+15,left);b+=20;
            }
            int pitch=Math.min(42,(end-b)/4);
            for(int i=0;i<4;i++){
                int target=i;
                row(x,b,left,pitch,null,i,i==role,()->selectArm(target));b+=pitch;
            }
            if(end-b>34){
                line(kitPage?"整队默认换装":"民兵可选三种晋升",x+1,b+7,left-2,MUTED);
                line(kitPage?"新兵自动领装":"可点名 1 至 5 人",x+1,b+21,left-2,MUTED);
            }
        }
        Man m=index()<0?null:men.get(index());
        if(m!=null&&(m.status!=Roster.READY||(!kitPage&&(m.role!=0||role==0))||(kitPage&&m.role!=role)))m=null;
        if(m==null&&kitPage)for(Man candidate:men)if(candidate.status==Roster.READY&&candidate.role==role){m=candidate;break;}
        boolean issued=c.company.uses(role),kit=kitPage?compare:issued;
        portrait(m,role,kit,"",true);
        boolean isPreview=kitPage&&issued!=kit;
        int u=top;
        String title=UNITS[role]+" "+c.troops[role]+" 人，";
        title+=kitPage?(isPreview?"试穿":c.company.individual(c,role)>0?"默认":"现役")+(kit?Company.ISSUE[role]:"常装"):role==0?"征兵":m==null?"由民兵晋升":m.name+" 晋升预览";
        int width=dw>=205?54:32;
        line(title,detail,u+1,dw-width-3,RED);
        button(detail+dw-width,u-1,width,shortPage?13:15,width>34?"兵种对照":"对照",false,
            "对比四种兵员的装备、战法和军饷",()->{display=0;angle=0;});
        u+=shortPage?14:19;
        if(!shortPage)rule(detail,u-4,dw);
        statistics(m,role,kit,u,true);
        u+=shortPage?15:26;
        boolean longList=!shortPage&&dw>=195;
        int pitch=shortPage?12:16;
        equipment(m,role,kit,u,pitch,longList);
        u+=pitch*(longList?3:2);
        if(!shortPage){rule(detail,u+1,dw);u+=9;}
        int b=end-(shortPage?16:20),half=(dw-3)/2;
        if(kitPage){
            boolean owns=c.company.owns(role);
            String why=owns?"":!c.company.friendly(c)?"请到未受围的友好聚落签约":
                c.war.burned(c,c.here)?TradeGuide.block(c,c.here):
                c.gold<Company.COST[role]?"差 "+(Company.COST[role]-c.gold)+" 银":
                c.xp<Company.TRAIN[role]?"差 "+(Company.TRAIN[role]-c.xp)+" 点经验":"";
            String fee=Company.COST[role]+" 银、"+Company.TRAIN[role]+" 点经验";
            int custom=c.company.individual(c,role);
            String pricing=owns?Company.ISSUE[role]+"已签约":"签约 "+fee;
            if(custom>0)pricing+="，另配 "+custom+" 人";
            line(pricing,detail,u,dw,INK);
            u+=pitch;
            String sign=issued?"−":"+";
            int pay=Math.abs(TroopKit.pay(role,true)-TroopKit.pay(role,false));
            int count=c.company.defaultPaid(c,role);
            int after=c.wagesWith((issued?-pay:pay)*count);
            String effect="护甲 "+sign+(TroopKit.armour(role,true)-TroopKit.armour(role,false))+" 点"+
                "，生命 "+sign+(TroopKit.health(role,true,0)-TroopKit.health(role,false,0))+" 点，日饷 "+sign+pay+" 银";
            line(why.isEmpty()?effect:why,detail,u,dw,why.isEmpty()&&!issued?GREEN:RED);u+=pitch;
            if(!tiny&&b-u>=13){
                String extra=role==2?"强弓增伤":role==3?"冲锋增伤":role==0?"换发石剑":"换发札甲";
                line(custom>0?"保留个人军械，"+count+" 人随队领饷":why.isEmpty()?(issued?"恢复常装":extra)+"，"+count+" 人领饷":effect,detail,u,dw,MUTED);u+=pitch;
            }
            if(b-u>=14)line("换装后全队日饷 "+after+" 银",detail,u,dw,MUTED);
            button(detail,b,half,end-b,kit?"看常装":"试穿新装",isPreview,"只切换预览，不扣银币",()->compare=!compare);
            String what=custom>0?(issued?"默认常装":owns?"默认换发":"签约换发"):issued?"全队卸下":owns?"全队换发":"签约换发";
            String scope=custom==0?"整队":"默认装备，保留 "+custom+" 人个人军械";
            action(detail+half+3,b,dw-half-3,end-b,what,why,UNITS[role]+scope+"，"+(owns?"无需再次付费":fee)+"。每人"+effect+"。全队日饷 "+after+" 银，"+
                PayrollBook.duration(Payroll.after(c,owns?0:Company.COST[role],0,after,0)),()->{
                compare=!issued;Net.send("issue",role,issued?0:1);
            });
        }else if(role==0){
            String here=c.here<0?"尚未进城":c.sites.get(c.here).name+"，志愿者 "+c.sites.get(c.here).recruits+" 人";
            line(here+"，"+c.hirePrice()+" 银一人",detail,u,dw,INK);u+=pitch;
            String why=hireBlock();
            String ready="可征 "+willing()+" 人，点右下角征兵，Shift 最多征 5 人";
            if(book.measure(ready)>dw)ready="可征 "+willing()+" 人，右下角征兵";
            line(why.isEmpty()?ready:why,detail,u,dw,why.isEmpty()?GREEN:RED);
            u+=pitch;
            if(b-u>=13&&why.isEmpty()){
                int n=Math.min(batch(),willing());
                var offer=Payroll.hires(c,n);String risk=PayrollBook.warning(c,n);
                line(!risk.isEmpty()?risk:"征 "+n+" 人后，余粮饷可供 "+offer.days()+" 天",
                    detail,u,dw,!risk.isEmpty()||offer.days()<2?RED:GREEN);
                u+=pitch;
            }
            if(b-u>=14)line("新兵以民兵入伍，可晋升步兵、射手、骑兵。",detail,u,dw,MUTED);
            if(b-u>=31)line("晋升消耗银币和战斗获得的队伍经验。",detail,u+pitch,dw,MUTED);
            for(int i=1;i<=3;i++){
                int arm=i,each=(dw+3)/3;
                button(detail+(i-1)*each,b,each-3,end-b,"查看"+UNITS[i],false,armed(i)+"，晋升需 "+price(i)+"。查看不扣费",()->selectArm(arm));
            }
        }else{
            String inactive=TrainingRoll.camp(c);
            String why=!inactive.isEmpty()?inactive:c.troops[0]<=0?"没有可晋升的民兵":need(role);
            line("每人 "+price(role),detail,u,dw,INK);u+=pitch;
            boolean wished=TroopKit.wish(m)==role;
            line(!why.isEmpty()?why:wished?m.name+"的志愿，单独晋升士气最多 +3 点":"现有民兵 "+c.troops[0]+" 人",detail,u,dw,why.isEmpty()?GREEN:RED);
            u+=pitch;
            if(b-u>=14)line("Shift 点名可预选 5 人，签字才晋升。",detail,u,dw,MUTED);
            if(m!=null)promote(detail,b,half,end-b,m,role,true);
            else button(detail,b,half,end-b,"选定士兵",false,"在花名册中挑选一名在队民兵",()->switchTo(ROLL));
            button(detail+half+3,b,dw-half-3,end-b,"按名晋升",why.isEmpty(),"点名 1 至 5 人，核对费用与日饷后签字",
                ()->training.open(c,role,Screen.hasShiftDown()?TrainingRoll.MAX:0));
        }
    }

}
