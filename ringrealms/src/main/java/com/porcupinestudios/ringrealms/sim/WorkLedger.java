package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;

/**
 * The owed work of a site ({@code docs/plans/ring-realms-watch-parity.md}): the step fills it at the same rate whether
 * the colony is watched or not; unwatched, the step works it off in the world; watched, a body does a unit only while
 * one is owed and takes it off. So watching changes what is seen, never how much is done.
 */
public final class WorkLedger {
    private WorkLedger() {}

    /** The colony var holding a site's owed work for a kind of work, or null for work with no ledger. */
    public static String key(Site site, SiteTypeDef def, String work) {
        if (def.dig().isPresent()) {
            return "_dig:" + site.id;
        }
        if (def.herd().isPresent()) {
            return "_herd:" + work + ":" + site.id;
        }
        if (def.fish().isPresent() || def.hive().isPresent()) {
            return "_gather:" + site.id;
        }
        if (work.equals("farm") || work.equals("chop")) {
            return "_owed:" + site.id;
        }
        return null;
    }

    public static String key(Site site, JobDef job) {
        SiteTypeDef def = Defs.SITES.entries().get(site.type);
        return def == null ? null : key(site, def, job.work());
    }

    /** Whether a unit of this site's work is owed (work with no ledger is always free). */
    public static boolean owed(Colony colony, Site site, JobDef job) {
        String k = site == null ? null : key(site, job);
        return k == null || colony.vars.getOrDefault(k, 0.0) >= 1;
    }

    /** A body did a unit of the site's work. */
    public static void spend(Colony colony, Site site, JobDef job) {
        String k = site == null ? null : key(site, job);
        if (k != null) {
            colony.vars.put(k, Math.max(0, colony.vars.getOrDefault(k, 0.0) - 1));
        }
    }

    /**
     * Watched: how much of {@code owed} the step itself should work off now, leaving the bodies
     * {@code seen_backlog_days} of the site's daily rate.
     */
    public static int excess(double owed, double perDay) {
        double keep = Math.max(1, perDay * Defs.settings().work().seenBacklogDays());
        return (int) Math.max(0, Math.floor(owed - keep));
    }
}
