package cn.blockcrown.sim;

/** Slot names shared by the supplementary family manuscripts. */
final class FamilyText {
    private FamilyText(){}
    static final String PERSON=slot('人'), SITE=slot('地'), DAY=slot('日'), CHILD=slot('孩'),
        YEARS=slot('岁'), COUNT=slot('次'), TUTOR=slot('师'), CRAFT=slot('业'), ROLE=slot('职');
    private static String slot(char c){return "{" + c + "}";}
}
