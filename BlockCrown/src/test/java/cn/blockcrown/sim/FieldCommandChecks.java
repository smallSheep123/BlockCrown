package cn.blockcrown.sim;

import static cn.blockcrown.sim.ServiceMarks.*;

/** No game installation needed. Checks the legacy integer on the wire,
 * and distinguishes active officers from costume, loot and reserves. */
public final class FieldCommandChecks {
    private static int checks,loads;
    private static void check(boolean ok,String reason){
        checks++;
        if(!ok)throw new AssertionError(reason);
    }
    private static void packing(){
        // Exercise every legacy combination, including craft and household.
        for(int original=0;original<32768;original++){
            int kit=original|0x80a00000;
            check(read(kit)==0,"legacy insignia");
            for(int d=0;d<64;d++){
                int decorated=apply(kit,d);
                check(read(decorated)==d&&apply(decorated,0)==kit&&apply(decorated,~d)==apply(kit,63-d),
                    "KIT collision");
            }
        }
    }
    private static Campaign troops(){
        var c=Campaign.create(143748L);
        c.setFoot(Realm.PLACES[1].bx(),Realm.PLACES[1].bz(),true);
        c.troops=new int[]{3,3,3,3};
        c.company.contracts=15;c.company.issued=6;c.gold=500;c.xp=500;c.cargo[0]=30;
        int[] ids={1,4,5,7,8,10,11};
        for(int n=0;n<10;n++){
            c.roster.field(n<3?ids:new int[]{4,7,10},new int[0],null);
            c.roll.operationLoss(c,true,new int[4],0);c.battles++;
        }
        for(int g=1;g<=3;g++){
            int id=1+g*3;
            for(int k=0;k<2;k++){
                var m=c.roster.get(c,id+k);
                c.command("soldier",m.id,Barracks.ticket(c,m,k==0?Barracks.STUDY_A:Barracks.STUDY_B));
                check(m.study()==1+k&&m.role==g,"branch");
            }
            c.command("lineup",id,c.lineup.ticket(g,Lineup.CHARGE));
            check(c.lineup.leader(g)==id,"appointment");
        }
        check(c.roster.valid(c)&&c.lineup.valid(),"invalid muster");
        return c;
    }
    private static void dispatches(){
        var t=new FieldOrders.Tally(Lineup.FOOT,4);
        for(int n=0;n<20;n++)for(int k=0;k<5;k++){
            t.heard(5,1);t.heard(1,0);t.heard(6,2);t.heard(7,3);t.heard(0,0);t.heard(4,1);
        }
        check(t.relayed()==2&&t.missing(6,1)&&!t.missing(5,1),"replayed or cross-rank signals");
        for(int i=0;i<3;i++){
            t.opening(1,0,41,40,42);t.opening(5,1,45,40,42);
            t.opening(4,1,41,40,42);t.opening(6,2,41,40,42);
            t.opening(7,0,40,40,42);t.opening(8,1,46,40,42);
            t.opening(9,1,43,42,42);
        }
        check(t.advanced()==2,"opening outside of first accelerated slot");
        check(!t.steady(50,4,1)&&!t.steady(50,0,0)&&!t.steady(50,6,2),"non-recruit");
        check(t.steady(50,5,1)&&!t.steady(149,1,0)&&!t.steady(150,5,1),"cooldown");
        check(t.steady(150,1,0)&&!t.steady(10000,7,1)&&t.steadied()==2,"rally cap");
        for(int g=2;g<=3;g++){
            var wing=new FieldOrders.Tally(g,9);
            wing.heard(10,g);
            check(wing.relayed()==1&&!wing.steady(300,10,g),"bow or horse involuntary withdrawal");
        }
    }
    private static void insignia(){
        var c=troops();
        int gold=c.gold,xp=c.xp,pay=c.wages(),issue=c.company.issued;
        for(int g=1;g<=3;g++){
            int id=1+g*3;
            var lead=c.roster.get(c,id);
            var second=c.roster.get(c,id+1);
            int full=design(c,lead,g),under=design(c,second,g);
            check(rank(full)==APPOINTED&&grade(full)==2&&school(full)==1,"officer distinction");
            check(rank(under)==NONE&&grade(under)==1&&school(under)==2,"reserve distinction");
            check(design(c,c.roster.get(c,id+2),g)==0,"rookie");
            check(design(c,lead,0)==2&&design(c,null,g)==0,"trial of another arm");
        }
        check(design(c,c.roster.get(c,1),0)==1,"comrade");
        check(c.gold==gold&&c.xp==xp&&c.wages()==pay&&c.company.issued==issue,"inspection changed equipment");
        c.roster.field(new int[]{4},new int[]{4},null);
        c.roll.operationLoss(c,true,new int[]{0,1,0,0},0);c.battles++;
        var reserve=c.lineup.leading(c,1);
        check(c.roster.get(c,4).status==Roster.WOUNDED&&reserve.id==1&&
            rank(design(c,c.roster.get(c,4),1))==NONE&&rank(design(c,reserve,0))==ACTING&&
            rank(design(c,c.roster.get(c,5),1))==NONE,
            "wounded captain did not relinquish knot");
        check(c.roster.recoverOne(c,4),"wound could not heal");
        check(rank(design(c,c.roster.get(c,4),1))==APPOINTED&&rank(design(c,reserve,0))==NONE,
            "two commanders after treatment");
        c.command("lineup",0,c.lineup.ticket(1,Lineup.CHARGE));
        check(design(c,c.roster.get(c,4),1)==6,"dismissal removed veteran distinction or branch");
        c.sites.get(1).lord=Dominion.HOLDER;
        var archer=c.roster.get(c,7);
        var deputy=c.roster.get(c,8);
        check(archer.issued(c),"no field kit");
        c.command("post",7,1);
        // The fort issues the ordinary uniform but preserves the soldier's
        // battle braid and training. The contract resumes back on the road.
        check(archer.status==Roster.POSTED&&!archer.issued(c)&&design(c,archer,2)==6&&
            rank(design(c,deputy,2))==ACTING,"garrison kit or command drift: "+c.message);
        c.command("post",7,-1);
        check(archer.status==Roster.READY&&archer.issued(c)&&rank(design(c,archer,2))==APPOINTED&&
            rank(design(c,deputy,2))==NONE,"post recall did not restore rank: "+c.message);
        c.roster.field(new int[]{7},new int[]{7},null);
        c.roll.operationLoss(c,false,new int[]{0,0,1,0},0);c.battles++;
        check(archer.status==Roster.DEAD&&rank(design(c,archer,2))==NONE&&
            rank(design(c,deputy,2))==ACTING,"deceased commander retained the active knot");
        c.roster.recruit(c,2,1,1,"征兵");
        check(design(c,c.roster.get(c,13),2)==0&&rank(design(c,deputy,2))==ACTING,
            "new recruit inherited the previous officer's honours");
    }
    private static void intercept(Campaign c){
        for(int i=0;i<c.parties.size();i++)if(c.parties.get(i).kind==1&&c.parties.get(i).count>0){
            c.intercept(i);return;
        }
        throw new AssertionError("no encounter");
    }
    private static void ledger(boolean withdraw) throws ReflectiveOperationException{
        var c=troops();
        c.roster.field(new int[]{4},new int[]{4},null);
        c.roll.operationLoss(c,true,new int[]{0,1,0,0},0);c.battles++;
        int acting=c.lineup.leading(c,1).id;
        check(acting!=4,"no deputy");
        intercept(c);
        var ids=c.roster.people(c).stream().filter(m->m.status==Roster.READY).mapToInt(m->m.id).toArray();
        c.roster.field(ids,new int[0],null);
        c.finishBattle(!withdraw,new int[4],0,0,null,new FieldDeeds(0,0,0,0,-1,-1),withdraw);
        var book=c.fieldRecord;
        check(book.present()&&book.valid()&&book.commands().isEmpty()&&book.personal(),"missing receipt");
        int n=c.battles;
        var foot=new FieldRecord.Command(1,acting,true,2,2,3);
        check(!book.attest(n-1,foot)&&!book.attest(n+1,foot)&&!book.attest(n,new FieldRecord.Command(1,4,false,1,0)),
            "stale or absent officer");
        check(!book.attest(n,new FieldRecord.Command(1,6,false,1,0))&&!book.attest(n,new FieldRecord.Command(1,7,true,1,0)),
            "wrong role or rookie");
        check(!book.attest(n,new FieldRecord.Command(2,7,false,3,0))&&!book.attest(n,new FieldRecord.Command(2,7,false,2,1)),
            "extra or invented rescues");
        check(book.attest(n,foot)&&!book.attest(n,foot),"replacement counted twice");
        check(!book.attest(n,new FieldRecord.Command(2,7,false,2,0,3)),"phantom opening");
        check(book.attest(n,new FieldRecord.Command(2,7,false,2,0,2))&&
            book.attest(n,new FieldRecord.Command(3,10,false,0,0))&&book.valid(),"bad signatures");
        check(book.command(acting).steadied()==2&&book.command(4)==null&&book.command(7).relayed()==2,"wrong officer");
        var lines=book.summary();
        String leader=c.roster.get(c,acting).name;
        int first=lines.indexOf("步卒代领 "+leader);
        check(first>=0&&first+4<lines.size()&&lines.subList(first+1,first+4).equals(
                java.util.List.of("先动 3 人","就近传令 2 人","稳住 2 人"))&&
                lines.get(first+4).equals(book.command(7).post()+" "+c.roster.get(c,7).name),
            "missing or misattributed tally "+lines);
        check(book.rows().subList(first,first+4).equals(java.util.List.of(BookRows.line("步卒代领",leader),
            BookRows.line("先动","3 人"),BookRows.line("就近传令","2 人"),BookRows.line("稳住","2 人"))),"misaligned officer rows");
        check(c.roster.recoverOne(c,4)&&c.lineup.leading(c,1).id==4&&lines.equals(book.summary()),
            "present captain rewrote battle");
        try{
            Object gson=Class.forName("com.google.gson.Gson").getConstructor().newInstance();
            var writer=gson.getClass().getMethod("toJson",Object.class);
            var reader=gson.getClass().getMethod("fromJson",String.class,Class.class);
            String raw=(String)writer.invoke(gson,book);
            var same=(FieldRecord)reader.invoke(gson,raw,FieldRecord.class);loads++;
            check(same.valid()&&lines.equals(same.summary())&&same.command(acting).acting(),"lost report");
            var early=(FieldRecord)reader.invoke(gson,raw.replaceAll(",\"advanced\":[0-9]+",""),FieldRecord.class);loads++;
            check(early.valid()&&early.command(acting).advanced()==0&&early.command(acting).steadied()==2,
                "old relay report lost or invented early action");
            String old=raw.replaceFirst("\\\"commands\\\":\\[[^]]*\\],?","");
            var legacy=(FieldRecord)reader.invoke(gson,old,FieldRecord.class);loads++;
            check(!old.contains("\"commands\"")&&legacy.valid()&&legacy.commands().isEmpty()&&legacy.roll().equals(book.roll()),
                "legacy record");
            for(String bad:new String[]{raw.replace("\"advanced\":3","\"advanced\":-1"),
                raw.replace("\"steadied\":2","\"steadied\":3"),
                raw.replace("\"relayed\":2","\"relayed\":111"),raw.replace("\"group\":2","\"group\":1"),
                raw.replace("\"personal\":true","\"personal\":false"),raw.replace("\"commands\":[","\"commands\":[null,")}){
                check(!((FieldRecord)reader.invoke(gson,bad,FieldRecord.class)).valid(),"accepted invented officer");
                loads++;
            }
        }catch(ClassNotFoundException ignored){}
        intercept(c);c.finishBattle(true,new int[4]);
        check(book.valid()&&book.number()==n+1&&!book.personal()&&book.commands().isEmpty()&&!book.attest(n+1,foot),
            "auto battle retained field commanders");
    }
    public static void main(String[] args)throws ReflectiveOperationException{
        packing();dispatches();insignia();ledger(false);ledger(true);
        System.out.println("FIELD_COMMANDS_OK checks="+checks+" loads="+loads);
    }
}
