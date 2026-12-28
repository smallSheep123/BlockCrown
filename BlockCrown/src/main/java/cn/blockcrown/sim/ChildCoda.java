package cn.blockcrown.sim;

import static cn.blockcrown.sim.FamilyGrowth.*;

/** A small, immutable record of individual outcomes on the day of the roll.
 * Never read a current household while reciting an earlier volume. Identity
 * is the address at the time, not a pointer into the current list of names.
 * Captured towns and dismissed officials cannot rewrite these lines. */
record ChildCoda(int address,int years,int craft,int trade,int kind,String town,int date) {
    private static final int YOUNG=1, STUDY=2, STAY=3, ROAD=4, LETTER=5, BACK=6, WAIT=7,
        START=8, TRADE=9, OUT=10, OFFICE=11, SUSPENDED=12, REFUGE=13;
    static boolean needed(Campaign c,Household h,boolean apart){
        for(int n=0;n<h.issue;n++){
            var k=h.growth.children[n];
            if(h.mother[n]<0||h.mother[n]!=h.mother[0]||k.hereByChoice||k.moved>0||
                k.refuge>0||k.job>0||k.craft>0||k.waitTo>0||apart&&ChildResidence.present(c,h,n))return true;
        }
        return false;
    }
    static ChildCoda[] capture(Campaign c,Household h,int keeper){
        var out=new ChildCoda[h.issue-(keeper>=0?1:0)];
        int index=0;
        for(int i=0;i<h.issue;i++){
            int n=byAge(h,i);
            if(n!=keeper)out[index++]=captureOne(c,h,n);
        }
        return out;
    }
    private static ChildCoda captureOne(Campaign c,Household h,int n){
        var k=h.growth.children[n];
        int day=c.day(),age=FamilyGrowth.years(c,h,n),state=YOUNG,date=0,place=-1;
        if(k.working(day)){
            place=ChildResidence.place(c,h,n);
            if(k.post!=0)state=operating(c,place)?OFFICE:SUSPENDED;
            else state=place>=0&&!Household.accessible(c,place)?OUT:TRADE;
        }else if(k.job>0){state=START;date=k.job;}
        else if(k.refuge>0){state=REFUGE;place=k.refuge-1;}
        else if(k.travelling(day)){state=k.letter>0?LETTER:ROAD;date=k.returnDay();}
        else if(k.waitTo>day){state=WAIT;date=k.waitTo;}
        else if(k.trip>0)state=BACK;
        else if(k.homeStudy)state=STAY;
        else if(k.craft>0)state=STUDY;
        return new ChildCoda(h.growth.frozenAddress(h,n),age,k.craft,k.job>0?k.vocation():0,
            state,place<0?"":Folio.site(c,place),date);
    }
    boolean valid(Campaign c,int oldest,int total){
        if(address<1||address>YOUNGEST||address==YOUNGEST&&total!=2||years<0||years>oldest||
           craft<0||craft>3||craft>0&&years<9||trade<0||trade>3||trade>0&&years<16||
           town==null||town.length()>32||!town.isEmpty()&&(town.isBlank()||town.indexOf('\n')>=0||town.indexOf('\r')>=0)||
           date<0||(long)date>c.day()+(long)Household.YEAR)return false;
        if((trade>0)!=(kind>=START&&kind<=SUSPENDED)||
           (date>0)!=(kind==START||kind==LETTER||kind==ROAD||kind==WAIT)||
           (kind==OUT||kind==OFFICE||kind==SUSPENDED||kind==REFUGE)&&town.isEmpty()||
           kind!=TRADE&&kind!=OUT&&kind!=OFFICE&&kind!=SUSPENDED&&kind!=REFUGE&&!town.isEmpty())return false;
        return switch(kind){
            case YOUNG->craft==0;
            case STUDY->craft>0;
            case STAY,ROAD,LETTER,BACK->craft>0&&years>=14;
            case WAIT->years>=16;
            case START,TRADE,OUT,OFFICE,SUSPENDED,REFUGE->true;
            default->false;
        };
    }
    String say(){
        String line=switch(kind){
            case STUDY->SideWords.END_STUDY;
            case STAY->SideWords.END_HAND;
            case ROAD->SideWords.END_ROAD;
            case LETTER->SideWords.END_WRITTEN;
            case BACK->SideWords.END_REST;
            case WAIT->craft==0?SideWords.END_BUSINESS:SideWords.END_WAIT;
            case START->SideWords.END_DATE;
            case TRADE->town.isEmpty()?SideWords.END_WHO:SideWords.END_JOB;
            case OUT->SideWords.END_OUT;
            case OFFICE->SideWords.END_FIEF;
            case SUSPENDED->SideWords.END_TRANSFER;
            case REFUGE->SideWords.END_AWAY;
            default->years<1?SideWords.END_FAMILY:years<6?SideWords.END_OTHER:years==6?SideWords.END_PART:
                years<12?SideWords.END_SMALL:years<16?SideWords.END_TEEN:SideWords.END_ADULT;
        };
        return line.replace(FamilyText.CHILD,savedName(address)).replace(FamilyText.CRAFT,CRAFT[craft])
            .replace(FamilyText.ROLE,FamilyGrowth.occupation(trade)).replace(FamilyText.DAY,Integer.toString(date))
            .replace(FamilyText.SITE,town);
    }
}
