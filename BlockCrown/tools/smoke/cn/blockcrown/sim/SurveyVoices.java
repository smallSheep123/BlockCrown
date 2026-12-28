package cn.blockcrown.sim;

/** Independent script slots for the desktop surveys. The test specifies the
 * actor, beat and answer. Read their authored words, never the rendered page,
 * the live packet, or the result of the choice that is being verified. */
public final class SurveyVoices {
    private SurveyVoices(){}

    public static String prior(int choice) {
        return switch(choice){
            case 33 -> SideWords.OLD_WITNESS;
            case 422 -> SideWords.OLD_DEAL_4;
            default -> throw new AssertionError(choice);
        };
    }
    public static String growth(int id,int phase){
        var row=Roadfolk.GROWTH[id];
        return text(switch(phase){
            case 0 -> row.invite();
            case 1 -> row.senior();
            case 2 -> row.command();
            case 3 -> row.general();
            case 4 -> (String)field(SideWords.class,"OLD_OPEN_"+id);
            case 5 -> row.home();
            default -> throw new AssertionError("unknown growth beat "+phase);
        });
    }
    /** Heya leaves on day zero. Away on day one we remember the farewell,
     * then the third and eighteenth days are two different conversations. */
    public static String farewell(Campaign c,int days){
        int left=c.tales.links[4].parted;
        if(left<=0||(c.time-left+1)/Campaign.PER_DAY!=days)throw new AssertionError("wrong interval "+days);
        int slot=switch(days){
            case 0,1 -> 0;
            case 3 -> 1;
            case 18 -> 2;
            default -> throw new AssertionError("untested interval "+days);
        };
        String words=text(CampVoices.FAREWELL[4][slot]);
        if(days==18&&!words.contains("{天数}"))throw new AssertionError("missing day placeholder");
        return words.replace("{天数}",Integer.toString(days));
    }
    public static String firstChapter(int key){return text(StoryText.ALL[key].chapters()[0].title());}
    public static String hurt(){return text(Roadfolk.CAMP[0].hurt());}
    public static String hearing(){return text(RoadVoices.decide(0));}
    public static String first(){return slot(Courtesy.class,"VOICES",0,"first");}
    public static String parcel(){return slot(Courtesy.class,"VOICES",0,"road");}
    public static String dayOfVerdict(){return text(RoadVoices.together(0));}
    public static String remembered(){return slot(Courtesy.class,"VOICES",0,"publicMemory");}

    public static String cover(){return slot(Aftermath.class,"REMARKS",0,"cover");}
    public static String title(){return slot(Aftermath.class,"STORIES",0,"title");}
    public static String question(){return slot(Aftermath.class,"STORIES",0,"question");}
    public static String ask(){return slot(Aftermath.class,"STORIES",0,"call");}
    public static String thanks(){return slot(Aftermath.class,"STORIES",0,"aid","words");}
    public static String echo(){return slot(Aftermath.class,"STORIES",0,"aid","echo");}
    public static String escort(){return text(Homecoming.OLD_ESCORT);}
    public static String rollTitle(int id){return text(MusterRoll.subject(id));}

    /** MOVES has separate rows for temporary leave, permanent leave and recall.
     * Identical original lines in other rows need not have identical revisions. */
    public static String move(int member,int row){
        return text(((String[][])field(RanksTalk.class,"MOVES"))[row][member]);
    }
    public static String recruit(){return text(((String[][])field(TroopKit.class,"WORDS"))[5][0]);}
    public static String promotion(){return text(((String[][])field(TroopKit.class,"PROMOTION"))[0][1]);}

    // A few source tables have private record types. Stay independent of the
    // runtime branch selectors without making production fields public.
    private static String slot(Class<?> owner,String table,int id,String... fields){
        Object value=((Object[])field(owner,table))[id];
        for(String name:fields)value=field(value,name);
        return text((String)value);
    }
    private static Object field(Object value,String name){
        boolean table=value instanceof Class<?>;
        try{
            var f=(table?(Class<?>)value:value.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(table?null:value);
        }catch(ReflectiveOperationException err){throw new AssertionError("missing script field "+name,err);}
    }
    private static String text(String value){
        if(value==null||value.isBlank())throw new AssertionError("blank script slot");
        return value;
    }

    /** Check table dimensions and private record names without loading a world. */
    public static void main(String[] args){
        int count=0;
        for(int i=0;i<8;i++)for(int phase=0;phase<6;phase++){growth(i,phase);count++;}
        for(int i=0;i<24;i++){firstChapter(i);count++;}
        for(int member=0;member<3;member++)for(int row=0;row<3;row++){move(member,row);count++;}
        String[] fixed={hurt(),hearing(),first(),parcel(),dayOfVerdict(),remembered(),
            cover(),title(),question(),ask(),thanks(),echo(),escort(),rollTitle(MusterRoll.ROLL),
            rollTitle(MusterRoll.OATH),recruit(),promotion()};
        System.out.println("SURVEY_VOICES_OK slots="+(count+fixed.length));
    }
}
