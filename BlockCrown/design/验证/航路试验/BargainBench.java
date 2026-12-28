package cn.blockcrown.sim;
import static cn.blockcrown.sim.Negotiation.*;
import static cn.blockcrown.sim.Relations.*;
import static cn.blockcrown.sim.Professions.PARLEY;
import java.util.*;
/* Use the published audience and council packets only. If the offer
 * expires, or no displayed price works, decline rather than writing a deal.
 * Seven-day snapshots exercise restoration of the in-progress ledgers. */
public class BargainBench extends MerchantCareers {
 enum Protocol{FIRST,GIFTS,CONVINCE,SHARE,LOAN,CREDIT,LATE,PAIR,STUBBORN}
 Protocol policy;
 int gifts,paid,repay,loans,failed,success,peace,turns,signs,refused,letters,visits,attempts,borrowed,paidBack,face,daysCovered,daySettled,atX7,atX14,atX28,atX56,dayAdvance;
 int[] npcs={1};
 BargainBench(long k, Protocol mode){super(k,Plan.WORK);policy=mode;
   if(mode==Protocol.FIRST||mode==Protocol.PAIR)npcs=new int[]{1,0};}
 Stories.Option button(int id,int op){
   var page=Council.page(c,HALL+id);if(page==null)return null;
   return Arrays.stream(page.options()).filter(o->o.available()&&(o.packet()&31)==op).findFirst().orElse(null);
 }
 boolean push(int id,int op){
   var b=button(id,op);if(b==null)return false;enter("council",HALL+id,b.packet());return true;
 }
 void supply(int id){
   var p=Dominion.lord(c,id);var b=c.audience.bonds[id];
   if(channel(c,p)==0||b.trust>=9||b.lastGift+7>c.day()||c.here<0)return;
   int item=Audience.good(id),amount=Audience.amount(item),from=c.gold;
   if(c.cargo[item]<amount)enter("buy",item,amount-c.cargo[item]);
   paid+=from-c.gold;
   var opt=Arrays.stream(c.audience.scene(c,id).options()).filter(x->x.code()==Audience.SUPPLY&&x.available()).findFirst();
   if(opt.isEmpty())return;int before=b.trust;
   enter("audience",id,Audience.ticket(c,id,Audience.SUPPLY));gifts++;
   if(b.trust<=before)throw new Error("failed gift to "+id);
 }
 void meet(int id){
   var p=Dominion.lord(c,id);
   int how=channel(c,p);if(how==0||how==ENEMY)return;
   if(policy!=Protocol.FIRST)supply(id);
   if(policy==Protocol.GIFTS)return;
   var d=c.relations.ties[id];
   if(d.loan>0){
     if(policy==Protocol.LATE)return;
     if(d.due>c.day()+1&&policy!=Protocol.CREDIT&&policy!=Protocol.PAIR)return;
     int before=c.gold;
     if(push(id,REPAY)){repay++;paidBack+=before-c.gold;}
     else return;
   }
   if(how==FACE&&push(id,VISIT))visits++;
   if(c.day()<d.next)return;
   if(policy!=Protocol.FIRST&&trust(c,id)<6)return;
   boolean loan=policy==Protocol.LOAN||policy==Protocol.CREDIT||policy==Protocol.LATE||policy==Protocol.PAIR;
   int subject=loan?LOAN:TRUCE;
   if(!ask(c,p,subject,how,-1).isEmpty()||!push(id,subject))return;
   int appeal=RIGHT;
   if(policy!=Protocol.FIRST&&policy!=Protocol.STUBBORN) {
     int top=-1000;appeal=-1;
     for(int a=0;a<4;a++){
       if(!c.relations.learned(c,id,a)||button(id,REASON_START+a)==null)continue;
       int s=score(c,p,subject,a,how);
       if(s>top){top=s;appeal=a;}
     }
   }
   if(policy==Protocol.STUBBORN)appeal=FRIEND;
   int initial=trust(c,id),points=c.professions.points(PARLEY),paidAt=c.gold;
   if(appeal<0||!push(id,REASON_START+appeal)){push(id,LEAVE);return;}
   attempts++;if(how==FACE)face++;else letters++;
   if(d.subject!=0){
      boolean ok=false;
      if(policy==Protocol.SHARE) for(int op=EXTRA;op<WORD&&!ok;op++)ok=push(id,op);
      if(!ok)ok=push(id,WORD);
      if(!ok){push(id,LEAVE);refused++;if(d.next>c.day())throw new Error("time on leave");return;}
      signs++;
   }
   if(d.next<=c.day())throw new Error("no cooldown");
   boolean resolved=d.next==c.day()+7;
   if(resolved){
      if(loan){loans++;borrowed+=c.gold-paidAt;if(c.relations.debt(id)<=0)throw new Error("no bank");}
      else {peace++;paid+=paidAt-c.gold;}
      success++;if(daySettled==0)daySettled=c.day();
   }else failed++;
   if(trace)System.err.println(policy+" D"+c.day()+" hero "+id+" trust="+initial+" marks="+points+"->"+c.professions.points(PARLEY)+" loan="+d.loan);
 }
 void run(int length){
   int lastTime=-1,timeouts=0;
   while(c.time<60+length*240){
     if(lastTime==c.time&&++timeouts>50)throw new Error("stalled "+c.time);
     if(c.time!=lastTime){lastTime=c.time;timeouts=0;}
     if(c.time>=60+7*240*(checks+1)){
       check();
       if(!c.relations.valid(c))throw new Error("invalid relations");
       int x=c.professions.points(PARLEY);switch(checks){case 1->atX7=x;case 2->atX14=x;case 4->atX28=x;case 8->atX56=x;}
     }
     if(c.paused&&c.encounter<0&&c.waitUntil<0&&turns!=c.day()){
       turns=c.day();
       for(int id:npcs)meet(id);
       if(c.professions.ready(PARLEY)){
         enter("profession",PARLEY,c.professions.ticket(PARLEY,2));
         dayAdvance=c.day();
       }
       if(c.relations.backing(c,c.sites.get(0).faction)>0)daysCovered++;
     }
     tick();
   }
   check();if(!c.relations.valid(c))throw new Error("invalid relations");if(checks==8)atX56=c.professions.points(PARLEY);
   Object[] fields={policy,seed,length,c.gold,paid,gifts,trust(c,1),trust(c,0),success,failed,loans,borrowed,repay,paidBack,c.relations.debt(1)+c.relations.debt(0),peace,daysCovered,letters,face,signs,refused,attempts,daySettled,dayAdvance,atX7,atX14,atX28,atX56,c.professions.points(PARLEY),c.professions.influence(false),c.professions.influence(true),c.honour.value(c,Honour.WORD),c.renown,c.count(),checks};
   System.out.println(String.join("\t",Arrays.stream(fields).map(String::valueOf).toList()));
 }
 public static void main(String[] args){
   int days=Integer.parseInt(args[0]),runs=Integer.parseInt(args[1]); String plans=args.length>2?args[2]:".*";
   trace=args.length>3;
   System.out.println("plan seed days cash expense gifts trust1 trust0 success fail loans borrowed paidBack moneyReturned outstanding truces kept letters meetings signs aborted attempts first unlock at7 at14 at28 at56 parley letter face word renown men checks".replace(" ","\t"));
   for(var p:Protocol.values())if(p.name().matches(plans))for(int i=0;i<runs;i++)new BargainBench(SEEDS[i],p).run(days);
 }
}
