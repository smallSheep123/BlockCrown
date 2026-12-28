package cn.blockcrown.sim;

/** This is a greeting from one travelling companion, never a court-wide response.
 * No extra state. Read the public decision, restitution and completed story only. */
final class CrownMemories {
    private CrownMemories() {}

    private static final String[] OPEN = {
        SideWords.OLD_OPEN_0, SideWords.OLD_OPEN_1, SideWords.OLD_OPEN_2, SideWords.OLD_OPEN_3,
        SideWords.OLD_OPEN_4, SideWords.OLD_OPEN_5, SideWords.OLD_OPEN_6, SideWords.OLD_OPEN_7
    };
    private static final String[] DEAL = {
        SideWords.OLD_DEAL_0, SideWords.OLD_DEAL_1, SideWords.OLD_DEAL_2, SideWords.OLD_DEAL_3,
        SideWords.OLD_DEAL_4, SideWords.OLD_DEAL_5, SideWords.OLD_DEAL_6, SideWords.OLD_DEAL_7
    };
    // The boatman has no restitution action. The surveyor published her data.
    private static final String[] AMENDS = {
        SideWords.OLD_AMENDS_0, null, SideWords.OLD_AMENDS_2, SideWords.OLD_AMENDS_3,
        SideWords.OLD_AMENDS_4, SideWords.OLD_AMENDS_5, SideWords.OLD_AMENDS_6, SideWords.OLD_AMENDS_7
    };

    static String greeting(Campaign c, int id, Roadfolk.Camp fallback) {
        if (id == 0 && c.stories.choice(0, 3) == 3 && !c.stories.failed(0, 3))
            return SideWords.OLD_WITNESS;
        int decision = c.tales.links[id].outcome;
        if (decision == Tales.PUBLIC) return OPEN[id];
        if (decision == Tales.SELL) {
            if (AMENDS[id] != null && c.stories.refunded(id)) return AMENDS[id];
            return DEAL[id];
        }
        return fallback.crown();
    }
}
