package com.sockc.unicomhook;

/** Boot recovery is an opt-in, not a watchdog or a way to override a stop. */
final class FreezeRunPolicy {
    private FreezeRunPolicy(){}
    static boolean restore(boolean optIn,boolean requested,boolean unlocked,boolean notifications,boolean hasRules){
        return optIn&&requested&&unlocked&&notifications&&hasRules;
    }
    static boolean requestedAfterStop(boolean userStop,boolean failure,boolean previouslyRequested){
        return !userStop&&!failure&&previouslyRequested;
    }
}