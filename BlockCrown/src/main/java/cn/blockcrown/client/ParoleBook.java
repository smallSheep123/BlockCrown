package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.Parole;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import static cn.blockcrown.client.PeopleBook.*;

/** The escort has its own identity sequence. No roster slot is created until
 * a second confirmation has been accepted on the server. */
final class ParoleBook {
    private final CampaignScreen book;
    private final ArmyBook army;
    private Campaign c;
    private GuiGraphics g;
    private List<Parole.Entry> people=List.of();
    private Parole.Offer offer;
    private int index,id,edition,review=-1,admitted;
    private long pending;
    private boolean changed,accepted;
    private int x,y,w,bh,step,bottom;
    ParoleBook(CampaignScreen book,ArmyBook army){this.book=book;this.army=army;}
    void reset(){
        c=null;offer=null;people=List.of();id=index=admitted=0;review=-1;
        changed=accepted=false;pending=0;edition++;
    }
    private void snapshot(Campaign state){
        if(c==state){
            if(pending!=0&&Util.getMillis()-pending>5000){pending=0;changed=true;}
            return;
        }
        var ledger=state.company.parole;
        if(c!=null&&offer!=null&&pending!=0){
            var old=offer.person();
            var who=ledger.last>0?state.roster.get(state,ledger.last):null;
            if(offer.join()&&ledger.entered==c.company.parole.entered+1&&who!=null&&who.name.equals(old.name())){
                admitted=who.id;
            }else if(!offer.join()&&ledger.entries().stream().anyMatch(e->e.id()==old.id()&&e.treated())){
                accepted=true;
            }else changed=true;
        }
        c=state;pending=0;
        people=ledger.entries();
        if(people.isEmpty()){index=id=0;offer=null;review=-1;return;}
        index=Math.min(index,people.size()-1);
        for(int i=0;i<people.size();i++)if(people.get(i).id()==id){index=i;break;}
        refresh();
    }
    private void refresh(){
        id=people.get(index).id();
        offer=c.company.parole.offer(c,id);
        if(review>=0&&review!=offer.ticket()){review=-1;changed=true;}
    }
    private void cancel(){changed=accepted=false;review=-1;edition++;}
    void step(int d){
        if(pending!=0||people.isEmpty()||admitted!=0)return;
        cancel();index=Math.floorMod(index+d,people.size());refresh();
    }
    private void button(int a,int b,int width,String text,boolean active,String hint,boolean enabled,Runnable action){
        int epoch=edition;boolean allow=enabled&&pending==0;
        book.button(g,a,b,width,bh,text,active&&allow,hint,()->{
            if(allow&&pending==0&&epoch==edition){edition++;action.run();}
        });
        if(!allow)g.fill(a+1,b+1,a+width-1,b+bh-1,0x55160d08);
    }
    private void text(int row,String s,int color,String... tip){
        int b=y+row*step;
        book.text(g,book.fit(s,w-9),x+5,b,color);
        if(tip.length>0)book.info(x,b,w,11,tip);
        else if(book.measure(s)>w-9)book.info(x,b,w,11,s);
    }
    private void link(int left,int width,int ally,int need){
        if(ally>=0)button(left,bottom,width,"军旅换人",false,"查看被俘同袍",true,()->book.service(350+ally));
        else if(need>0)button(left,bottom,width,cn.blockcrown.sim.Council.familyPrisoner(),false,"查看扣留与交换条件",true,()->book.familyPage(732));
        else{
            int last=c.company.parole.last;
            boolean found=last>0&&c.roster.get(c,last)!=null&&c.roster.get(c,last).status<=1;
            button(left,bottom,width,found?"上次入伍":"花名册",false,"查看军籍",true,()->army.focus(found?last:1));
        }
    }
    private void finish(int hostage,int need){
        var m=admitted>0?c.roster.get(c,admitted):null;
        int a=w/2-2;
        if(m!=null){
            text(0,m.name+"已入伍，任民兵",PINE);
            text(1,m.sourceLabel(),BROWN);
            text(2,"支付 "+Parole.SIGN+" 银，全队日饷 "+c.wages()+" 银",INK);
            text(3, "编制 "+c.company.occupied(c)+" / "+c.limit()+" 人，余俘 "+c.company.prisoners+" 人",INK);
            button(x,bottom,a,"继续查看",false,"回到押队",true,()->{cancel();admitted=0;});
            button(x+a+4,bottom,w-a-4,"查看军籍",true,m.name+"的生涯和装备",true,()->army.focus(m.id));
        }else{
            text(0,"押队中暂无俘虏",INK);
            text(1,"战后收俘，补给每人 1 份面包和 "+Parole.MEAL+" 银。",BROWN);
            text(2,"被俘满两日且补给满一日，可查意愿。",BROWN);
            text(3,"自愿者在友好聚落入伍，每人 "+Parole.SIGN+" 银。",BROWN);
            link(x,bottomWidth(),hostage,need);
        }
    }
    private int bottomWidth(){return Math.min(125,w/3);}
    private static String signed(int n){return n>0?"+"+n:""+n;}
    private void chooser(int top){
        int edge=Math.min(78,w/4),free=w-2*edge-8;
        boolean several=people.size()>1;
        button(x,top,edge,"上一人",false,"查看上一名俘虏",several,()->step(-1));
        button(x+w-edge,top,edge,"下一人",false,"查看下一名俘虏",several,()->step(1));
        var e=offer.person();
        String s=e.name()+"（"+(index+1)+"/"+people.size()+" 人）";
        book.middle(g,book.fit(s,free),x+w/2,top+(bh-10)/2,RED);
        book.info(x+edge+4,top,free,bh,e.name()+"来自"+e.source(),"上下键或滚轮逐名查看");
    }
    private void body(int rows){
        var e=offer.person();
        boolean treatment=!offer.join();
        int i=0;
        String origin=(e.legacy()?"第 "+e.day()+" 日起登记":"第 "+e.day()+" 日被俘")+"，来自"+e.source();
        text(i++,origin,BROWN);
        String terms=(treatment?"补给 1 份面包、"+Parole.MEAL+" 银":"签约 "+Parole.SIGN+" 银")+"，现有 "+c.gold+" 银、"+c.cargo[0]+" 份面包";
        String morale="士气 "+c.morale+" 点，守信与体恤 "+signed(offer.honour())+" 点";
        String provision="余银 "+signed(offer.purse())+" 点，在押时长 "+signed(offer.days())+" 点";
        String target=offer.willing()?"自愿入伍":treatment?"尚未补给":offer.waitHours()>0?"已补给":"不愿入伍";
        String result=treatment?"补给后仍可交换，入伍另付 "+Parole.SIGN+" 银":
                offer.waitHours()>0?"已补给，还须等 "+offer.waitHours()+" 小时":
                target+"，意愿 "+offer.will()+" 点，入伍需 "+offer.threshold()+" 点";
        String when="在押满两日，补给满一日，断粮顺延。";
        String cost="收编后全队日饷 "+offer.pay()+" 银，占 1 个兵额";
        String guards="空额 "+Math.max(0,offer.spaces())+" 人，营救须留 "+offer.reserve()+" 人";
        text(i++,result,treatment?BROWN:offer.willing()?PINE:INK,result,when,morale,provision,
            "入伍意愿计入士气、守信、体恤、余银和在押时长。签约后余银够付七天军饷加 8 点，三天加 4 点，不足一天减 8 点。",
            "在押满两天后，每多一天加 2 点，最多加 10 点。");
        if(rows>=7){
            text(i++,morale,INK);
            text(i++,provision,INK);
        }else if(rows==6){
            String parts=morale+"，"+provision;
            text(i++,book.measure(parts)>w-9?parts.replace(" ",""):parts,INK,morale,provision);
        }
        if(rows>=8)text(i++,guards,BROWN);
        text(i++,terms,INK,terms,"未补给者优先离开押队，同情况下按被俘先后。");
        text(i++,treatment?when:cost,BROWN,cost,guards,"新兵从民兵做起，不计赎金或宽释。");
        boolean locked=!offer.available();
        String status=changed?"押队或开支有变，请再核对":locked?offer.blocked():
                treatment?"不保证入伍，补给只收一次。":"入伍后从押队中移除，按民兵领饷。";
        if(!treatment&&offer.waitHours()>0&&!changed&&status.equals("还须等 "+offer.waitHours()+" 小时"))
            status=accepted?"补给已付，仍计入押队":"等待期间仍可交换或宽释。";
        boolean hungry=treatment&&c.cargo[0]<=c.dailyFood();
        boolean broke=!treatment&&c.gold-Parole.SIGN<offer.pay();
        boolean warn=!changed&&!locked&&(hungry||broke);
        if(warn)status=hungry?"补给后全队口粮不足一天。":"入伍后余银不足一日军饷。";
        text(i,status,changed||warn||locked&&offer.waitHours()==0?RED:PINE);
    }
    private void sign(int hostage,int need){
        int left=bottomWidth();
        if(review>=0)button(x,bottom,left,"返回修改",false,"撤销核对，尚未支付",true,this::cancel);
        else link(x,left,hostage,need);
        boolean consent=review==offer.ticket()&&review>=0;
        String label=pending!=0?"等候回执":!offer.available()?"暂不可用":consent?
            (offer.join()?"确认入伍 "+Parole.SIGN+" 银":"确认补给 "+Parole.MEAL+" 银"):offer.join()?"核对入伍":"核对补给";
        String hint=offer.available()?offer.person().name()+"，"+(offer.join()?"自愿入伍，收编后不能再用于交换":
            "1 份面包和 "+Parole.MEAL+" 银，补给不保证入伍"):offer.blocked();
        button(x+left+4,bottom,w-left-4,label,offer.available(),hint,offer.available(),()->{
            if(!consent){changed=false;review=offer.ticket();return;}
            int packet=review;review=-1;pending=Util.getMillis();Net.send("parole",id,packet);
        });
    }
    void draw(GuiGraphics graphics,Campaign state,int a,int top,int width,int footer,int height,int hostage,int need){
        snapshot(state);edition++;g=graphics;x=a;w=width;bh=height;bottom=footer;
        if(people.isEmpty()||admitted>0){
            step=Math.min(22,(bottom-top)/4);y=top+(bottom-top-4*step)/2+(step-10)/2;
            finish(hostage,need);return;
        }
        chooser(top);
        int room=bottom-top-bh-4;
        int rows=Math.max(5,Math.min(8,room/14));
        step=Math.min(21,room/rows);
        y=top+bh+2+(room-rows*step)/2+Math.max(0,(step-10)/2);
        g.fill(x,y+(rows-3)*step-1,x+w,y+(rows-1)*step+11,review>=0?0x39598048:0x177e5233);
        body(rows);sign(hostage,need);
    }
}
