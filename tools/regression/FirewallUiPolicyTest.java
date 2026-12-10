package com.sockc.unicomhook;

import java.io.IOException;

public final class FirewallUiPolicyTest {
    static int checks;
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);checks++;}
    public static void main(String[] args)throws Exception{
        int uid=10341;
        String base="-P OUTPUT ACCEPT\n";
        FirewallPolicy.Family empty=FirewallPolicy.parse(base);
        FirewallPolicy.Family one=FirewallPolicy.parse(base+"-A OUTPUT "+FirewallPolicy.rule(uid));
        FirewallUiPolicy.ViewState unknown=new FirewallUiPolicy.ViewState(null,null);
        check(unknown.app(uid,true,true)==FirewallUiPolicy.AppState.UNKNOWN,"missing observation is not no-rule");
        check(!unknown.canChange(FirewallUiPolicy.AppState.NO_RULE,false),"unknown cannot mutate");
        FirewallPolicy.Diagnosis half=new FirewallPolicy.Diagnosis(one,null,null,new IOException("IPv6 missing"));
        FirewallUiPolicy.ViewState partial=new FirewallUiPolicy.ViewState(null,new FirewallPolicy.InspectionFailure(half));
        check(partial.root==FirewallUiPolicy.Root.VERIFIED&&partial.ipv4==FirewallUiPolicy.Family.VERIFIED&&partial.ipv6==FirewallUiPolicy.Family.FAILED,"independent status");
        check(partial.app(uid,true,true)==FirewallUiPolicy.AppState.PARTIAL,"observed partial");
        check(partial.app(uid+1,true,true)==FirewallUiPolicy.AppState.UNKNOWN,"unseen UID remains unknown");
        check(!partial.canChange(FirewallUiPolicy.AppState.PARTIAL,false),"partial inspection cannot mutate");
        FirewallUiPolicy.ViewState full=new FirewallUiPolicy.ViewState(new FirewallPolicy.Snapshot(one,one),null);
        check(full.app(uid,true,true)==FirewallUiPolicy.AppState.BLOCKED,"verified owned block");
        check(full.app(uid,true,false)==FirewallUiPolicy.AppState.UNOWNED,"unknown ownership");
        check(full.app(uid,false,true)==FirewallUiPolicy.AppState.UNOWNED,"protected UID with rule");
        check(!full.canChange(FirewallUiPolicy.AppState.UNOWNED,false),"use global recovery");
        check(full.app(uid+1,false,false)==FirewallUiPolicy.AppState.PROTECTED,"protected no-rule UID");
        check(full.app(uid+1,true,false)==FirewallUiPolicy.AppState.NO_RULE,"verified no rule");
        check(full.canChange(FirewallUiPolicy.AppState.NO_RULE,false)&&!full.canChange(FirewallUiPolicy.AppState.NO_RULE,true),"busy guard");
        FirewallUiPolicy.ViewState actualPartial=new FirewallUiPolicy.ViewState(new FirewallPolicy.Snapshot(one,empty),null);
        check(actualPartial.app(uid,true,true)==FirewallUiPolicy.AppState.PARTIAL&&actualPartial.canChange(FirewallUiPolicy.AppState.PARTIAL,false),"verified partial can recover");
        FirewallPolicy.Family duplicates=FirewallPolicy.parse(base+"-A OUTPUT "+FirewallPolicy.rule(uid)+"\n-A OUTPUT "+FirewallPolicy.rule(uid));
        check(new FirewallUiPolicy.ViewState(new FirewallPolicy.Snapshot(duplicates,one),null).app(uid,true,true)==FirewallUiPolicy.AppState.PARTIAL,"duplicate not healthy");
        RootCommandRunner.Failure denied=new RootCommandRunner.Failure(RootCommandRunner.Reason.SU_NOT_FOUND,"no su",null);
        FirewallUiPolicy.ViewState deniedState=new FirewallUiPolicy.ViewState(null,new FirewallPolicy.InspectionFailure(new FirewallPolicy.Diagnosis(null,null,denied,denied)));
        check(deniedState.root==FirewallUiPolicy.Root.NOT_VERIFIED,"root not available");
        System.out.println("PASS "+checks+" firewall UI policy cases");
    }
}
