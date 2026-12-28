package cn.blockcrown.sim;

/** Preview for a child or an adult in a conversation. No extra entity, save key or
 * network state. A soldier changing clothes, the parent leaving home or a
 * sibling being born must never give the speaker a new face. */
public record KinPortrait(int index,String name,int craft,int face,int features,int side,int age) {
    public static final int FIRST=32;
    private static final int[] MARKS={0,1,4,5},HAIR={2,3,4,5,6,7,9,10,11,12,13,14,15};
    public static boolean speaker(int id){return id>=FIRST&&id<FIRST+2;}
    public static KinPortrait of(Campaign c,int n){
        if(c==null||n<0||n>=2||c.household==null)return null;
        Household h=c.household;
        if(n>=h.issue||FamilyGrowth.years(c,h,n)<9)return null;
        int mother=h.mother[n];
        boolean adopted=FamilyGrowth.adopted(h,n);
        long identity=c.seed+0x71ec175dL*(h.births[n]+1L)+0x142ecf31L*(n+1L)+
            (adopted?0x4e2498b1L:0xa349ef03L*(1+mother));
        int code=Visage.random(identity);
        // Use a regular young adult face, without the veteran scar and age
        // options. Reserve the appearance even for unnamed or adopted members.
        code=Visage.set(code,Visage.BEARD,0);
        code=Visage.set(code,Visage.MARK,MARKS[Math.floorMod(identity>>>4,4)]);
        code=Visage.set(code,Visage.FACE,Visage.get(code,Visage.FACE)%7);
        code=Visage.set(code,Visage.DYE,Visage.get(code,Visage.DYE)%5);
        code=Visage.set(code,Visage.HAIR,HAIR[Math.floorMod(identity>>>11,13)]);
        int craft=h.growth.children[n].vocation();
        if(craft<1||craft>3)craft=0;
        int at=ChildResidence.place(c,h,n);
        int side=c.gear.color>=0?c.gear.color:mother>=0?h.side(c,mother):at>=0?c.sites.get(at).faction:0;
        return new KinPortrait(n,h.growth.title(c,h,n),craft,Math.floorMod(identity,8),code,side,
            FamilyGrowth.years(c,h,n));
    }
    public enum Location { ABSENT, FOLLOWING, HOUSE, MARKET }
    public int page(){return FamilyGrowth.page(index);}
    public static String nameOf(Campaign c,int n){
        return n<0||n>=c.household.issue?"":c.household.growth.title(c,c.household,n);
    }
    /** Only a meeting at the recorded address can open the private pages.
     * Travelling with a spouse and travelling as an apprentice are distinct. */
    public static Location where(Campaign c,int n,int site){
        var h=c.household;
        if(n<0||n>=h.issue||FamilyGrowth.years(c,h,n)<9||c.encounter>=0||c.naval.afloat()||
            c.mission.active()||c.domain.underArms())return Location.ABSENT;
        var k=h.growth.children[n];
        if(k.travelling(c.day())||ChildResidence.held(h,n))return Location.ABSENT;
        if(ChildResidence.follows(h,n)&&h.travelling(h.mother[n]))return Location.FOLLOWING;
        if(site<0||site!=c.here||!ChildResidence.present(c,h,n))return Location.ABSENT;
        if(h.settledAt(c,site)&&(k.hereByChoice||k.root!=0||h.sharing(c,site,h.mother[n])))return Location.HOUSE;
        return Location.MARKET;
    }
    public String greeting(Campaign c,Location location){
        var k=c.household.growth.children[index];
        if(location==Location.ABSENT)return "";
        if(location==Location.FOLLOWING)return age>=16?SideWords.WAY_OLD:
            index==0?SideWords.YOUNGER_ROAD:SideWords.WAY_SOON;
        if(k.refuge!=0)return SideWords.HELLO_F;
        if(k.working(c.day()))return switch(k.vocation()){
            case 1->SideWords.HELLO_1;
            case 2->SideWords.HELLO_2;
            default->SideWords.BUILD_A;
        };
        if(k.trip>0&&c.day()>=k.returnDay()&&c.day()<k.returnDay()+2)return SideWords.HELLO_E;
        if(age<12)return location==Location.HOUSE&&index==0?SideWords.HELLO_Y:SideWords.HELLO_C;
        if(age<16)return index==0?SideWords.HELLO_J:SideWords.HELLO_C;
        return SideWords.HELLO_A;
    }
    public float youth(){return Math.max(0,16-age)/7f;}
    /** Only a live meeting can display a speaker. Letters, history and the
     * archive can contain the same quoted words without a visitor in the room. */
    public static int speaking(Campaign c,int page,String text){
        if(!FamilyGrowth.handles(page)||text==null||!text.endsWith("”")||!text.contains("：“"))return -1;
        int slot=FamilyGrowth.child(page);
        for(int n=0;n<c.household.issue;n++){
            if(slot>=0&&slot!=n)continue;
            int age=FamilyGrowth.years(c,c.household,n);
            if(age<9||age<16&&slot<0)continue;
            if(slot>=0&&!ChildResidence.present(c,c.household,n)){
                // This is the answer on the signed departure page, not a
                // travelling child appearing in a new conversation.
                var k=c.household.growth.children[n];
                if(FamilyGrowth.topic(page)!=FamilyGrowth.ROAD||k.trip!=c.day()||
                    c.household.history().isEmpty())continue;
                var reply=c.household.history().get(0);
                if(reply.day()!=c.day()||reply.site()!=c.here||!text.equals(reply.words()))continue;
            }
            String name=c.household.growth.title(c,c.household,n);
            if(text.startsWith(name+"：“")&&text.length()>name.length()+3)return FIRST+n;
        }
        return -1;
    }
}
