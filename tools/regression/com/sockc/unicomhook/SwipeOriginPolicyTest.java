package com.sockc.unicomhook;

public final class SwipeOriginPolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("swipe origin "+(n+1));n++;}
    public static void main(String[] args){
        String a=SwipeOriginPolicy.COLOR_OS,b=SwipeOriginPolicy.ONE_UI;
        check(SwipeOriginPolicy.candidate(a,a,36));
        check(SwipeOriginPolicy.candidate(b,b,35));
        check(!SwipeOriginPolicy.candidate(a,a,28));
        check(!SwipeOriginPolicy.candidate(a,a+":other",36));
        check(!SwipeOriginPolicy.candidate(b,a,36));
        check(!SwipeOriginPolicy.candidate("android","android",36));
        check(!SwipeOriginPolicy.candidate("com.spotify.music","com.spotify.music",36));
        check(!SwipeOriginPolicy.candidate(null,null,36));
        check(SwipeOriginPolicy.single(19031,true,false));
        check(!SwipeOriginPolicy.single(-1,true,false));
        check(!SwipeOriginPolicy.single(19031,false,false));
        check(!SwipeOriginPolicy.single(19031,true,true));
        check(SwipeOriginPolicy.clearAll(false));
        check(!SwipeOriginPolicy.clearAll(true));
        check(!SwipeOriginPolicy.authorizeMutation());
        System.out.println("PASS "+n+" launcher-origin diagnostic and no-mutation cases");
    }
}
