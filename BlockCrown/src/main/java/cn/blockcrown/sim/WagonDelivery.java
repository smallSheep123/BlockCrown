package cn.blockcrown.sim;

/** Presentation metadata only. Keys are scene index, saved choice (0 = opening)
 * and source paragraph. Never infer an actor from the order of names in prose. */
final class WagonDelivery {
    private WagonDelivery(){}

    enum Cue {
        STAGE, A, B, READ_A, WRITTEN_B, REPORT_A;
        int speaker(int first,int second){
            return switch(this){
                case A,READ_A -> first;
                case B -> second;
                case STAGE,WRITTEN_B,REPORT_A -> -1;
            };
        }
    }

    private static final Cue A=Cue.A,B=Cue.B,N=Cue.STAGE;
    private static final Cue[][][] CAST={
        {{N,A,B,A,B,A},{A,B,A},{A,B}},                     // 0
        {{A,N,A},{B,A,N},{A,B},{A,B}},
        {{A,B,A,B},{A,N,B},{B,A}},
        {{N,A,B,A,B,A,B},{A,B,N},{B,A},{B,N,A}},
        {{A,B},{A,B},{B,A}},
        {{N,A,B,A,B},{A,A,N},{A,B},{A,A}},                 // 5
        {{A,B,A},{B,A,A},{A}},                             // 6/1/2 is the optional tide-table addendum
        {{N,A,B,A,B},{N,B,Cue.REPORT_A},{A,B,N},{B,N}},
        {{A,N},{A,B},{A,B}},
        {{N,A,B,A,B,A},{N,B,A},{N,A}},
        {{N,A,B,A,B},{A,B},{B,A,N}},                       // 10
        {{N,A,B,A,B,A},{B,A},{A,B,A,B}},
        {{N,B,A,B,A},{N,B,A},{A,B,N}},
        {{N,A,B,A,B,A},{B,A},{N,A,B}},
        {{N,A,B,A,B},{A,N},{B,N}},
        {{N,Cue.READ_A,B,A,B},{Cue.WRITTEN_B,N},{N,B,A,B}}, // 15
        {{N,A,B,A,B},{Cue.REPORT_A,B},{B,N,A}}
    };

    static Cue cue(int scene,int answer,int paragraph){
        if(scene<0||scene>=CAST.length||answer<0||answer>=CAST[scene].length)return N;
        Cue[] rows=CAST[scene][answer];
        return paragraph<0||paragraph>=rows.length?N:rows[paragraph];
    }

    // Delimiters only trim stage directions. Punctuation can never select a
    // speaker or turn a silent stage direction / written message into dialogue.
    static String words(String line){
        String open="“「『«\"„",close="”」』»\"“";
        StringBuilder voice=new StringBuilder();
        for(int start=0;start<line.length();start++){
            int style=open.indexOf(line.charAt(start));
            if(style<0)continue;
            int end=line.indexOf(close.charAt(style),start+1);
            if(end<0)break;
            if(end>start+1){
                if(!voice.isEmpty())voice.append(' ');
                voice.append(line,start+1,end);
            }
            start=end;
        }
        return voice.toString();
    }
}
