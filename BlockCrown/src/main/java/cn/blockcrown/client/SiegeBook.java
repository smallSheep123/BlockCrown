package cn.blockcrown.client;

import cn.blockcrown.Net;
import cn.blockcrown.sim.Campaign;
import cn.blockcrown.sim.SiegeTrain;
import net.minecraft.client.gui.GuiGraphics;

import static cn.blockcrown.sim.SiegeTrain.*;

/** A single leaf in the realm ledger, scoped to one site and one side. */
final class SiegeBook {
    private static final int INK=0xff402b19,FAINT=0xff80522f,DONE=0xff33542c;
    private int site=-1;
    private boolean siege,drill;

    void close(){site=-1;}
    void open(int id,boolean attacking){site=id;siege=attacking;drill=false;}
    int hours(Campaign c){
        return c.domain.ram==1?Math.max(1,(c.domain.buildUntil-c.time+9)/10):c.domain.siegeTrain.left(c);
    }
    String report(Campaign c){
        var train=c.domain.siegeTrain;
        String date="已围城 "+(c.time-c.domain.invested)/10+" 小时，";
        if(hours(c)>0)return date+(c.domain.ram==1?"撞车":name(train.building()))+"还需 "+hours(c)+" 小时";
        var ready=new java.util.StringJoiner("、");
        if(c.domain.ram==2)ready.add("撞车");
        for(int i=ENGINE;i<=POTS;i++)if(train.has(i))ready.add(name(i));
        return date+(ready.length()==0?"在军械营置办攻城器械":"已备好"+ready+
                (train.assaultPlan()==BALANCED?"":"。布阵为"+planName(train.assaultPlan())));
    }
    private static String ramLock(Campaign c,int pay){
        if(c.domain.ram!=0||c.domain.siegeTrain.building()!=0)return "工匠正忙";
        if(pay==0)return c.cargo[2]<6||c.cargo[5]<2?"工料不足":"";
        return c.gold<c.professions.buildingCost(0)?"银币不足":"";
    }
    boolean draw(CampaignScreen b,Campaign c,GuiGraphics g,int x,int y,int w,int end){
        if(site<0)return false;
        var train=c.domain.siegeTrain;
        if(site!=c.here||site>=c.sites.size()||c.encounter>=0||
            (siege?c.domain.siege!=site:!train.canSupply(c))){close();return false;}
        final int id=site;
        int plan=siege?train.assaultPlan():train.defencePlan(id);
        String title=c.sites.get(id).name+(drill?"布阵":siege?"军械营":"城防");
        String budget="原木 "+c.cargo[2]+" 份，铁锭 "+c.cargo[5]+" 份，余银 "+c.gold+" 银";
        if(drill)budget="近战部下 "+(c.troops[0]+c.troops[1]+c.troops[3])+" 人，"+planName(plan);
        int split=Math.min(w*2/5,b.measure(title)+7);
        b.text(g,b.fit(title,split),x,y+2,INK);
        int available=w-split-1;
        String shown=!drill&&b.measure(budget)>available?"原木 "+c.cargo[2]+"、铁锭 "+c.cargo[5]+"，余 "+c.gold+" 银":budget;
        b.text(g,b.fit(shown,available),x+split+1,y+2,FAINT);
        if(!shown.equals(budget)||b.measure(shown)>available)b.info(x+split+1,y,available,13,budget);
        if(!drill)b.info(x,y,split,13,title,train.supply.brief(c,id),
            siege?"围城已断内运，现有守具仍能使用":"市场 → 商行 → 军需，查看城防征购与调拨");
        g.fill(x,y+14,x+w,y+15,0x77795432);
        if(drill){
            formation(b,c,g,x,y+17,w,end,plan);
            return true;
        }
        int yy=y+17;
        int height=Math.max(15,Math.min(41,(end-20-yy)/4));
        int col=Math.max(55,Math.min(100,w/3)),first=w-col*2-4;
        for(int i=siege?0:MAGAZINE;i<=(siege?POTS:REPAIR);i++){
            final int kit=i;
            boolean ram=kit==0,repair=kit==REPAIR;
            String label=ram?"撞车":name(kit);
            String tip=ram?"随军推至正门，加快破门。":repair?c.professions.hours(kit)+" 小时修复 "+Math.min(c.professions.repair(),100-c.sites.get(id).wall)+" 点城防。围城时停工，失守取消":effect(kit);
            boolean ready=ram?c.domain.ram==2:siege?train.has(kit):repair?c.sites.get(id).wall>=100:train.fortified(site);
            boolean work=ram?c.domain.ram==1:repair?train.workSite()>=0:train.building()==kit;
            int cost=c.professions.buildingCost(kit),time=c.professions.hours(kit);
            int h=Math.min(19,height-1),mid=yy+(h-10)/2;
            if((i&1)!=0)g.fill(x-1,yy-1,x+w+1,yy+height-1,0x12814b17);
            String tag=label+(time==0||ready||work?"":"需 "+time+" 小时");
            if(first>=83&&b.measure(tag)<=first-20){
                sigil(g,kit,x+8,mid+4);
                b.text(g,b.fit(tag,first-20),x+19,mid,INK);
            }else b.text(g,b.fit(tag,first),x,mid,INK);
            if(b.measure(tag)>first||height<32)b.info(x,yy,first,h,tag,tip);
            if(ready||work){
                String status=work?"筹备中，还需 "+hours(c)+" 小时":"已备妥";
                if(repair){
                    int left=train.hoursToRepair(c);
                    status=!work?"城防完好":c.sites.get(train.workSite()).name+
                            (left==0?"围城停工":"还需 "+left+" 小时");
                    if(work&&left>0&&c.career.attached<0&&c.domain.besieger(c,id)<0){
                        b.button(g,x+w-col,yy,col,h,"等候 "+left+" 小时",false,"等候修缮完工",()->{
                            if(site!=id)return;close();Net.send("wait",left,0);
                        });
                        status=c.sites.get(train.workSite()).name+"修缮中";
                    }
                }
                b.text(g,b.fit(status,(repair&&work?col:w-first)-5),x+first+5,mid,ready?DONE:FAINT);
            }else for(int payment=0;payment<2;payment++){
                final int pay=payment;
                String lock=ram?ramLock(c,pay):train.blocked(c,kit,pay);
                String price=pay==0?(ram?"原木 6、铁锭 2":materials(kit)):cost+" 银";
                String method=pay==0?"交付工料":"付银雇工";
                String button=b.measure(price)<=col-7?price:price.replace(" ","");
                b.button(g,x+first+2+pay*(col+2),yy,col,h,button,lock.isEmpty(),
                    lock.isEmpty()?method+"，耗费 "+price+"。"+tip:lock+"。"+method+"需要 "+price,()->{
                        if(!lock.isEmpty()||site!=id)return;
                        close();
                        if(ram)Net.send("ram",pay,0);
                        else Net.send("siegeTrain",kit,id*2+pay);
                    });
            }
            if(height>=32)b.text(g,b.fit(tip,w-6),x+4,yy+h+2,FAINT);
            yy+=height;
        }
        if(siege&&yy+13<end-18){
            String stored=train.fortified(id)?"守具齐备，自动守城战力提高 15%":"未加备守具";
            b.text(g,b.fit("围城断运。"+stored,w),x,yy+2,INK);
            if(yy+28<end-18&&train.fortified(id))
                b.text(g,b.fit("亲战增配投石车、石弹 "+WALL_STONES+" 枚和火罐 "+WALL_POTS+" 只",w),x,yy+17,FAINT);
        }
        if(!siege&&yy+13<end-18){
            b.text(g,b.fit("城防 "+c.sites.get(id).wall+"%，每次最多修 "+c.professions.repair()+" 点。守具只够用一战",w),x,yy+2,INK);
            if(yy+28<end-18)b.text(g,b.fit("守具备妥后，门楼绞盘可用备料抢修一次",w),x,yy+17,FAINT);
            if(yy+43<end-18)b.text(g,b.fit("商行军需，"+train.supply.brief(c,id),w),x,yy+32,FAINT);
        }
        int back=Math.min(63,w/4),mode=Math.min(124,w/2);
        b.button(g,x,end-18,back,17,"返回",false,"返回城防",this::close);
        b.text(g,b.fit(siege?"撤围弃械":"战后耗尽",w-back-mode-8),x+back+4,end-14,FAINT);
        b.button(g,x+w-mode,end-18,mode,17,"布阵（"+planName(plan)+"）",true,"调整亲战部署",()->drill=true);
        return true;
    }

    private void formation(CampaignScreen b,Campaign c,GuiGraphics g,int x,int y,int w,int end,int plan){
        int id=site;
        int step=Math.min(40,Math.max(15,(end-y-20)/(siege?4:3)));
        int width=Math.min(w/3,108),height=Math.min(20,step-2);
        for(int n=siege?BALANCED:HOLD;n<=(siege?EAST:SORTIE);n++){
            final int pick=n;
            String lock=c.domain.siegeTrain.blocked(c,n,0);
            String detail=planDetail(n);
            b.button(g,x,y,width,height,planName(n),pick==plan,lock.isEmpty()?detail:lock,()->{
                if(site!=id||!lock.isEmpty())return;
                drill=false;Net.send("siegeTrain",pick,id*2);
            });
            b.text(g,b.fit(lock.isEmpty()?detail:lock,w-width-6),x+width+5,y+(height-9)/2,
                    lock.isEmpty()?pick==plan?DONE:INK:FAINT);
            y+=step;
        }
        if(!siege&&y+13<end-18)b.text(g,b.fit("侧门开启期间敌军也能进入，离城后取消出击",w),x,y,FAINT);
        int back=Math.min(74,w/3);
        b.button(g,x,end-18,back,17,"返回",false,"返回军械",()->drill=false);
        b.text(g,b.fit("仅亲战有效，不改变自动结算",w-back-7),x+back+5,end-14,FAINT);
    }

    /** Ink sketches at one GUI pixel per mark. Coordinates are centred on the name row. */
    private static void sigil(GuiGraphics g,int kit,int x,int y){
        if(kit==LADDERS){
            for(int i=0;i<=12;i++){
                int px=x-6+i/2;
                g.fill(px,y+6-i,px+2,y+7-i,INK);
                g.fill(px+6,y+6-i,px+8,y+7-i,INK);
                if(i%3==1)g.fill(px+2,y+6-i,px+6,y+7-i,FAINT);
            }
        }else if(kit==POTS){
            g.fill(x-3,y-3,x+4,y+6,INK);g.fill(x-5,y-1,x+6,y+4,INK);
            g.fill(x-2,y-5,x+3,y-3,INK);g.fill(x-2,y,x,y+3,0xffb36c39);
            g.fill(x,y-7,x+2,y-5,0xffa33820);g.fill(x+2,y-8,x+3,y-6,0xffa33820);
        }else if(kit==MAGAZINE||kit==REPAIR){
            for(int i=-6;i<=6;i+=5)g.fill(x+i,y-5,x+i+3,y,INK);
            g.fill(x-6,y-2,x+7,y+6,INK);g.fill(x-1,y+1,x+2,y+6,0xffc49a61);
        }else{
            g.fill(x-6,y+1,x+6,y+3,INK);
            for(int p:new int[]{-4,3}){
                g.fill(x+p-1,y+2,x+p+2,y+6,INK);g.fill(x+p,y+3,x+p+1,y+5,0xffc49a61);
            }
            if(kit==ENGINE){
                g.fill(x-1,y-3,x+2,y+2,INK);
                for(int i=0;i<9;i++)g.fill(x+2-i,y+1-i,x+4-i,y+2-i,INK);
                g.fill(x-7,y-8,x-4,y-5,FAINT);
            }else{
                g.fill(x-7,y-4,x+7,y-2,INK);g.fill(x+4,y-5,x+7,y-1,INK);
                g.fill(x-4,y-2,x-2,y+1,INK);g.fill(x+2,y-2,x+4,y+1,INK);
            }
        }
    }
}
