package com.sockc.unicomhook;

/** Presentation policy: a missing observation is never treated as an absent rule. */
final class FirewallUiPolicy {
    enum Root { VERIFIED, NOT_VERIFIED, UNKNOWN }
    enum Family { VERIFIED, FAILED, UNKNOWN }
    enum AppState { BLOCKED, PARTIAL, UNOWNED, PROTECTED, NO_RULE, UNKNOWN }
    static final class ViewState {
        final FirewallPolicy.Snapshot snapshot;
        final FirewallPolicy.Diagnosis diagnosis;
        final Root root;
        final Family ipv4,ipv6;
        ViewState(FirewallPolicy.Snapshot snapshot,Exception failure){
            this.snapshot=snapshot;
            this.diagnosis=failure instanceof FirewallPolicy.InspectionFailure?
                    ((FirewallPolicy.InspectionFailure)failure).diagnosis:null;
            ipv4=snapshot!=null?Family.VERIFIED:diagnosis==null?Family.UNKNOWN:
                    diagnosis.v4!=null?Family.VERIFIED:Family.FAILED;
            ipv6=snapshot!=null?Family.VERIFIED:diagnosis==null?Family.UNKNOWN:
                    diagnosis.v6!=null?Family.VERIFIED:Family.FAILED;
            if(ipv4==Family.VERIFIED||ipv6==Family.VERIFIED||
                    diagnosis!=null&&(rootVerified(diagnosis.error4)||rootVerified(diagnosis.error6)))root=Root.VERIFIED;
            else if(rootDenied(failure)||diagnosis!=null&&rootDenied(diagnosis.error4)&&rootDenied(diagnosis.error6))root=Root.NOT_VERIFIED;
            else root=Root.UNKNOWN;
        }
        boolean observedRule(int uid){
            return snapshot!=null?snapshot.any(uid):diagnosis!=null&&
                    (diagnosis.v4!=null&&diagnosis.v4.count(uid)>0||diagnosis.v6!=null&&diagnosis.v6.count(uid)>0);
        }
        AppState app(int uid,boolean eligible,boolean owned){
            if(observedRule(uid)&&(!eligible||!owned))return AppState.UNOWNED;
            if(!eligible)return AppState.PROTECTED;
            if(snapshot==null)return observedRule(uid)?AppState.PARTIAL:AppState.UNKNOWN;
            if(!snapshot.any(uid))return AppState.NO_RULE;
            return snapshot.blocked(uid)&&snapshot.v4.count(uid)==1&&snapshot.v6.count(uid)==1?AppState.BLOCKED:AppState.PARTIAL;
        }
        boolean canChange(AppState s,boolean busy){
            return !busy&&snapshot!=null&&(s==AppState.NO_RULE||s==AppState.BLOCKED||s==AppState.PARTIAL);
        }
    }
    private static boolean rootVerified(Throwable e){
        return e instanceof RootCommandRunner.Failure&&((RootCommandRunner.Failure)e).reason==RootCommandRunner.Reason.COMMAND_FAILED;
    }
    private static boolean rootDenied(Throwable e){
        if(!(e instanceof RootCommandRunner.Failure))return false;
        RootCommandRunner.Reason r=((RootCommandRunner.Failure)e).reason;
        return r==RootCommandRunner.Reason.SU_NOT_FOUND||r==RootCommandRunner.Reason.ROOT_NOT_VERIFIED||r==RootCommandRunner.Reason.START_FAILED;
    }
    private FirewallUiPolicy(){}
}
